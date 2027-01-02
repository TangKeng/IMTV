package com.fongmi.android.tv.download;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;

import androidx.media3.common.util.UnstableApi;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.offline.DefaultDownloadIndex;
import androidx.media3.exoplayer.offline.DefaultDownloaderFactory;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadCursor;
import androidx.media3.exoplayer.offline.DownloadIndex;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.media3.exoplayer.offline.DownloadRequest;
import androidx.media3.exoplayer.offline.DownloadService;
import androidx.media3.exoplayer.scheduler.Requirements;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.player.exo.ExoMediaSourceFactory;
import com.fongmi.android.tv.setting.DownloadSetting;
import com.fongmi.android.tv.utils.EpisodeLabel;
import com.github.catvod.net.OkHttp;
import com.github.catvod.utils.Auth;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 剧集离线缓存的核心：基于 media3 {@link DownloadManager}。
 *
 * <p>写入离线专用缓存 {@link ExoMediaSourceFactory#getOfflineCache()}，与在线预加载缓存隔离，
 * 下载内容不受 LRU 淘汰；离线回放读取同一缓存，因此播放同一 uri 会直接命中缓存。
 * cacheKey 采用 media3 默认的 uri 值，下载与播放只要使用相同的 url 即可对齐。
 *
 * <p>不接入 {@link DownloadService}：避免前台服务与通知权限，进程内存活期间下载，进程退出后
 * 状态写入 {@link DownloadIndex}，下次进入管理页可继续（{@link #resume()}）。
 */
@UnstableApi
public final class VodDownload {

    private static volatile VodDownload instance;

    private final DownloadManager manager;

    private VodDownload(Context context) {
        DefaultDownloadIndex index = new DefaultDownloadIndex(new StandaloneDatabaseProvider(context));
        manager = new DownloadManager(context, index, new DefaultDownloaderFactory(createCacheFactory()));
        // 直接构造 DownloadManager 时默认处于暂停状态（正常由 DownloadService 恢复），
        // 不显式恢复会让所有任务永远停在 STATE_QUEUED。
        manager.resumeDownloads();
        applySettings();
    }

    /**
     * 应用下载控制项（并发数 / 网络要求），改动后调用即可实时生效。
     *
     * <p>网络要求：默认 {@code new Requirements(0)}（任何网络都下载）。
     * 部分 ROM / VPN 下 ConnectivityManager 无 VALIDATED capability，默认的 NETWORK
     * 要求会被误判为不满足而持续排队；「仅 Wi-Fi」才显式要求不计费网络。</p>
     */
    public void applySettings() {
        manager.setMaxParallelDownloads(DownloadSetting.getQueue());
        manager.setRequirements(DownloadSetting.isWifiOnly() ? new Requirements(Requirements.NETWORK_UNMETERED) : new Requirements(0));
    }

    public static synchronized VodDownload get() {
        if (instance == null) instance = new VodDownload(App.get());
        return instance;
    }

    /**
     * 换下载存放位置后重建整套下载环境。
     *
     * <p>media3 的缓存目录绑定在 {@code SimpleCache} 与 {@code DownloadManager} 上，改目录只能
     * 整体重建：先暂停并清空旧任务（索引里指向旧缓存，留着就会显示「已完成」却播不出来），
     * 释放旧缓存目录，再按新目录重建。</p>
     */
    public static synchronized void switchCacheDir() {
        if (instance != null) {
            try {
                instance.manager.pauseDownloads();
                instance.manager.removeAllDownloads();
            } catch (Exception ignored) {
            }
            try {
                instance.manager.release();
            } catch (Exception ignored) {
            }
            instance = null;
        }
        ExoMediaSourceFactory.releaseOfflineCache();
        get();
    }

    /**
     * 缓存数据源：读缓存走本地文件，写缓存走带请求头的上游（下载任务专用）。
     * 上游再套一层 {@link ThrottleDataSource}，让「单队列速度上限」对分片下载同样生效。
     */
    private static CacheDataSource.Factory createCacheFactory() {
        HttpDataSource.Factory upstream = new OkHttpDataSource.Factory(OkHttp.player(null));
        DataSource.Factory dataSourceFactory = new DefaultDataSource.Factory(App.get(), upstream);
        return new CacheDataSource.Factory()
                .setCache(ExoMediaSourceFactory.getOfflineCache())
                .setUpstreamDataSourceFactory(ThrottleDataSource.wrap(dataSourceFactory))
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR);
    }

    /**
     * 加入一个下载任务。
     *
     * @param id          任务 id，须全局唯一（用站点 key + 剧集 url 的摘要）
     * @param url         解析后的真实可播放地址（未经 auth 变形）
     * @param headers     播放所需请求头
     * @param auth        uri 变形上下文，可为 null
     * @param title       剧名（缓存管理按此分组）
     * @param episodeName 集名（组内展示）
     * @param siteKey     站点 key（离线播放用）
     * @param flag        线路（离线播放用）
     * @param episodeUrl  爬虫剧集原始 url（离线播放用）
     * @param format      容器格式（m3u8/mpd 等），让下载器选用分片下载
     * @param pic         剧照/海报地址（分组展示用）
     * @param siteName    来源站点名称（分组展示用）
     */
    public void add(String id, String url, Map<String, String> headers, Auth.Context auth, String title, String episodeName, String siteKey, String flag, String episodeUrl, String format, String pic, String siteName) {
        add(id, url, headers, auth, title, episodeName, siteKey, flag, episodeUrl, format, pic, siteName, "", false, 0);
    }

    /**
     * 完整签名：额外绑定剧集详情 id、是否内置源与总集数，供下载管理「去观看 / 继续下载」使用。
     */
    public void add(String id, String url, Map<String, String> headers, Auth.Context auth, String title, String episodeName, String siteKey, String flag, String episodeUrl, String format, String pic, String siteName, String vodId, boolean builtin, int total) {
        if (TextUtils.isEmpty(url)) return;
        String uri = auth == null ? url : auth.getUrl(url, headers == null ? Map.of() : headers);
        // 统一成标准 MIME，否则 DownloadManager 会把 HLS/DASH 当 progressive，只缓存 playlist。
        String mime = VodDownloadResolver.normalizeFormat(format, uri);
        DownloadRequest.Builder builder = new DownloadRequest.Builder(id, Uri.parse(uri));
        if (!TextUtils.isEmpty(mime)) builder.setMimeType(mime);
        builder.setData(encodeMeta(title, episodeName, siteKey, flag, episodeUrl, pic, siteName, vodId, builtin, total, mime, headers));
        manager.addDownload(builder.build());
    }

    /** 兼容旧调用：不带集名、剧照与来源。 */
    public void add(String id, String url, Map<String, String> headers, Auth.Context auth, String title, String siteKey, String flag, String episodeUrl, String format) {
        add(id, url, headers, auth, title, title, siteKey, flag, episodeUrl, format, "", "");
    }

    /** 兼容旧调用：不带集名。 */
    public void add(String id, String url, Map<String, String> headers, Auth.Context auth, String title, String siteKey, String flag, String episodeUrl, String format, String pic, String siteName) {
        add(id, url, headers, auth, title, title, siteKey, flag, episodeUrl, format, pic, siteName);
    }

    /** 下载任务附带的元数据。 */
    public static final class Meta {
        public final String title;
        public final String episodeName;
        public final String siteKey;
        public final String flag;
        public final String episodeUrl;
        public final String pic;
        public final String siteName;
        /** 剧集详情 id，供「继续下载」从绑定站点源重新解析完整剧集列表。 */
        public final String vodId;
        /** 是否内置源。 */
        public final boolean builtin;
        /** 添加时的总集数，0 表示未知。 */
        public final int total;
        /** 下载解析出的容器 mimeType（HLS/DASH 等），离线回放必须带上才能按分片命中缓存。 */
        public final String format;
        public final Map<String, String> headers;

        Meta(String title, String episodeName, String siteKey, String flag, String episodeUrl, String pic, String siteName, String vodId, boolean builtin, int total, String format, Map<String, String> headers) {
            this.title = title;
            this.episodeName = episodeName;
            this.siteKey = siteKey;
            this.flag = flag;
            this.episodeUrl = episodeUrl;
            this.pic = pic;
            this.siteName = siteName;
            this.vodId = vodId;
            this.builtin = builtin;
            this.total = total;
            this.format = format;
            this.headers = headers;
        }
    }

    /** 解析 DownloadRequest.data 中的元数据。 */
    public static Meta meta(byte[] data) {
        String title = "", episodeName = "", siteKey = "", flag = "", episodeUrl = "", pic = "", siteName = "", vodId = "", format = "";
        boolean builtin = false;
        int total = 0;
        Map<String, String> headers = new HashMap<>();
        if (data == null || data.length == 0) return new Meta(title, episodeName, siteKey, flag, episodeUrl, pic, siteName, vodId, builtin, total, format, headers);
        String[] lines = new String(data, java.nio.charset.StandardCharsets.UTF_8).split("\n");
        for (String line : lines) {
            int index = line.indexOf('=');
            if (index < 0) continue;
            String k = line.substring(0, index);
            String v = decode(line.substring(index + 1));
            switch (k) {
                case "t" -> title = v;
                case "a" -> episodeName = v;
                case "k" -> siteKey = v;
                case "f" -> flag = v;
                case "e" -> episodeUrl = v;
                case "p" -> pic = v;
                case "n" -> siteName = v;
                case "d" -> vodId = v;
                case "b" -> builtin = "1".equals(v);
                case "c" -> {
                    try {
                        total = Integer.parseInt(v);
                    } catch (NumberFormatException ignored) {
                    }
                }
                case "m" -> format = v;
                default -> headers.put(decode(k), v);
            }
        }
        return new Meta(title, episodeName, siteKey, flag, episodeUrl, pic, siteName, vodId, builtin, total, format, headers);
    }

    private static byte[] encodeMeta(String title, String episodeName, String siteKey, String flag, String episodeUrl, String pic, String siteName, String vodId, boolean builtin, int total, String format, Map<String, String> headers) {
        StringBuilder builder = new StringBuilder();
        builder.append("t=").append(encode(title == null ? "" : title)).append('\n');
        builder.append("a=").append(encode(episodeName == null ? "" : episodeName)).append('\n');
        builder.append("k=").append(encode(siteKey == null ? "" : siteKey)).append('\n');
        builder.append("f=").append(encode(flag == null ? "" : flag)).append('\n');
        builder.append("e=").append(encode(episodeUrl == null ? "" : episodeUrl)).append('\n');
        builder.append("p=").append(encode(pic == null ? "" : pic)).append('\n');
        builder.append("n=").append(encode(siteName == null ? "" : siteName)).append('\n');
        builder.append("d=").append(encode(vodId == null ? "" : vodId)).append('\n');
        builder.append("b=").append(encode(builtin ? "1" : "0")).append('\n');
        builder.append("c=").append(encode(String.valueOf(total))).append('\n');
        builder.append("m=").append(encode(format == null ? "" : format)).append('\n');
        if (headers != null) for (Map.Entry<String, String> entry : headers.entrySet()) {
            builder.append(encode(entry.getKey())).append('=').append(encode(entry.getValue())).append('\n');
        }
        return builder.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String encode(String value) {
        return java.util.Base64.getEncoder().encodeToString(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static String decode(String value) {
        try {
            return new String(java.util.Base64.getDecoder().decode(value), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** 重新加入失败任务：setStopReason(0) 只恢复 STOPPED，FAILED 必须重新 add 才能回到队列。 */
    public void retry(String id) {
        Download download = find(id);
        if (download != null) manager.addDownload(download.request);
    }

    /** 暂停单个任务（stopReason 非零即暂停）。 */
    public void pause(String id) {
        manager.setStopReason(id, 1);
    }

    /** 恢复单个任务。 */
    public void resume(String id) {
        manager.setStopReason(id, 0);
    }

    /** 暂停全部任务。 */
    public void pauseAll() {
        manager.pauseDownloads();
    }

    /** 恢复全部被暂停的任务。 */
    public void resumeAll() {
        manager.resumeDownloads();
    }

    /** 删除单个任务及其缓存内容。 */
    public void remove(String id) {
        manager.removeDownload(id);
    }

    /** 删除全部任务及缓存内容（不可逆，调用方需二次确认）。 */
    public void removeAll() {
        manager.removeAllDownloads();
    }

    /**
     * 缓存被删除后调用：该剧一份缓存都不剩时，把对应的「最近观看」记录一并清掉。
     *
     * <p>DownloadManager 的下架是异步的，刚请求删除的任务可能还留在索引里，所以要把本次
     * 已请求删除的 id 传进来按「已删除」处理，否则会误判成还有缓存而不清历史。</p>
     *
     * @param group   被删除的下载项，提供站点源与剧集 id
     * @param removed 本次已请求删除的任务 id
     */
    public static void clearHistoryIfEmpty(Group group, Collection<String> removed) {
        if (group == null) return;
        // 一行可能横跨多个站点源，逐个源判断：某个源一份缓存都不剩，才清它那一条观看记录。
        Map<String, String> sources = new LinkedHashMap<>();
        for (Download item : group.items) {
            Meta meta = meta(item.request.data);
            if (TextUtils.isEmpty(meta.vodId)) continue;
            sources.put(meta.siteKey == null ? "" : meta.siteKey, meta.vodId);
        }
        if (sources.isEmpty()) return;
        for (Download download : get().getAllLive()) {
            if (removed != null && removed.contains(download.request.id)) continue;
            Meta meta = meta(download.request.data);
            String key = meta.siteKey == null ? "" : meta.siteKey;
            if (meta.vodId.equals(sources.get(key))) sources.remove(key);
            if (sources.isEmpty()) return;
        }
        for (Map.Entry<String, String> entry : sources.entrySet()) History.clear(entry.getKey(), entry.getValue());
    }

    /** 查询全部任务（含已完成），按添加时间倒序。 */
    public List<Download> getAll() {
        List<Download> result = new ArrayList<>();
        try (DownloadCursor cursor = manager.getDownloadIndex().getDownloads()) {
            while (cursor.moveToNext()) result.add(cursor.getDownload());
        } catch (Exception e) {
            e.printStackTrace();
        }
        result.sort((a, b) -> Long.compare(b.startTimeMs, a.startTimeMs));
        return result;
    }

    /** 按 id 查询任务，不存在返回 null。 */
    public Download find(String id) {
        try {
            return manager.getDownloadIndex().getDownload(id);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 查询内存中的实时任务（含下载进度）。DownloadIndex 仅在状态变化时落库，
     * 直接 find() 读到的是旧进度，UI 刷新必须用这个方法。
     */
    public Download findLive(String id) {
        for (Download download : manager.getCurrentDownloads()) {
            if (download.request.id.equals(id)) return download;
        }
        return find(id);
    }

    /**
     * 返回全部任务（含已完成），并用内存中的实时对象覆盖同 id 的进度。
     * 不能只返回 getCurrentDownloads()：它仅含进行中的任务，会把已完成项丢掉，
     * 导致「已下载」标签页在同时存在下载中任务时看不到已完成剧集。
     */
    public List<Download> getAllLive() {
        List<Download> result = getAll();
        Map<String, Download> live = new HashMap<>();
        for (Download download : manager.getCurrentDownloads()) live.put(download.request.id, download);
        for (int i = 0; i < result.size(); i++) {
            Download replacement = live.get(result.get(i).request.id);
            if (replacement != null) result.set(i, replacement);
        }
        return result;
    }

    /** 已完成任务数量。 */
    public int completedCount() {
        int count = 0;
        for (Download item : getAll()) if (item.state == Download.STATE_COMPLETED) count++;
        return count;
    }

    /** 缓存总字节数（只统计已完成任务）。 */
    public long totalBytes() {
        long bytes = 0;
        for (Download item : getAll()) if (item.state == Download.STATE_COMPLETED) bytes += item.contentLength;
        return bytes;
    }

    /** 注册下载事件监听。 */
    public void addListener(DownloadManager.Listener listener) {
        manager.addListener(listener);
    }

    /** 移除下载事件监听。 */
    public void removeListener(DownloadManager.Listener listener) {
        manager.removeListener(listener);
    }

    /** 由站点 key 与剧集 url 生成稳定且唯一的任务 id。 */
    public static String idOf(String key, String episodeUrl) {
        return com.github.catvod.utils.Crypto.md5((key == null ? "" : key) + "|" + (episodeUrl == null ? "" : episodeUrl));
    }

    /** 集号的数字形式：{@code 第12集 → 12}，名字里抠不出集号时返回 -1（排序时排最后）。 */
    public static int episodeNumber(String episodeName) {
        int number = EpisodeLabel.numberOf("", episodeName);
        return number > 0 ? number : -1;
    }

    /**
     * 某部剧已经下载完成的集，按集号升序排列（集号取不到的排在最后，同号按入队先后）。
     *
     * <p>离线播放把这一组集当成一条「只有本地直链」的线路交给播放器，上下集与自动连播
     * 就都落在「本机已下载的那几集」范围内，不会跳出到没下载的集。</p>
     */
    public static List<Download> completedEpisodes(String groupId) {
        List<Download> result = new ArrayList<>();
        for (Download item : get().getAllLive()) {
            if (item.state != Download.STATE_COMPLETED) continue;
            if (!groupIdOf(meta(item.request.data)).equals(groupId)) continue;
            result.add(item);
        }
        result.sort((a, b) -> {
            int left = episodeNumber(meta(a.request.data).episodeName);
            int right = episodeNumber(meta(b.request.data).episodeName);
            if (left < 0 && right < 0) return Long.compare(a.startTimeMs, b.startTimeMs);
            if (left < 0) return 1;
            if (right < 0) return -1;
            if (left != right) return Integer.compare(left, right);
            return Long.compare(a.startTimeMs, b.startTimeMs);
        });
        return result;
    }

    /**
     * 分组 id：剧名（去首尾空白、连续空白压成一个）。
     *
     * <p>同一部剧可能先后从不同站点源下过（换点播地址、某个源缺集再换源补），
     * 这些集在本机是不同任务，但对用户就是同一部剧，列表里必须只占一行，
     * 所以分组键不再带站点源。源信息仍留在每个任务自己的 meta 里：
     * 播放、删除、大小统计都按单集走，「继续下载」这类需要整季列表的动作再由
     * {@link Group#electPrimary()} 选出的主源承担。</p>
     */
    public static String groupIdOf(Meta meta) {
        String title = normalizeTitle(meta.title);
        if (!title.isEmpty()) return title;
        // 没有剧名的任务（极少见）退回「站点源 + 剧集 id」，避免把所有无名任务并成一组
        String key = meta.siteKey == null || meta.siteKey.isEmpty() ? meta.siteName : meta.siteKey;
        return "?|" + (key == null ? "" : key) + "|" + (meta.vodId == null ? "" : meta.vodId);
    }

    /** 剧名归一：全角空格按半角处理，去掉首尾空白并压缩中间连续空白。 */
    private static String normalizeTitle(String title) {
        if (title == null || title.isEmpty()) return "";
        return title.replace('\u3000', ' ').trim().replaceAll("\\s+", " ");
    }

    /** 缓存占用字节数：统计所有已完成任务的实际写入量。 */
    public long occupiedBytes() {
        long bytes = 0;
        for (Download item : getAll()) if (item.state == Download.STATE_COMPLETED) bytes += Math.max(item.contentLength, item.getBytesDownloaded());
        return bytes;
    }

    /** 下载速率的统一文案：B/s、KB/s、MB/s 三档，列表与队列行共用一套写法。 */
    public static String formatSpeed(long bytesPerSecond) {
        if (bytesPerSecond <= 0) return "0 KB/s";
        if (bytesPerSecond < 1024) return bytesPerSecond + " B/s";
        if (bytesPerSecond < 1024L * 1024) return String.format(java.util.Locale.getDefault(), "%.1f KB/s", bytesPerSecond / 1024.0);
        return String.format(java.util.Locale.getDefault(), "%.1f MB/s", bytesPerSecond / (1024.0 * 1024.0));
    }

    /**
     * 下载项分组：以「剧名」为 ID，把同剧各集聚合到一起（跨站点源合并成一行）。
     */
    public static final class Group {
        public final String id;
        public final String title;
        public String siteName;
        public String pic;
        public String siteKey;
        public String vodId;
        public boolean builtin;
        public String flag;
        public int total;
        public final List<Download> items = new ArrayList<>();

        Group(Meta meta) {
            this.id = groupIdOf(meta);
            this.title = meta.title;
            this.siteName = meta.siteName;
            this.pic = meta.pic;
            this.siteKey = meta.siteKey;
            this.vodId = meta.vodId;
            this.builtin = meta.builtin;
            this.flag = meta.flag;
            this.total = meta.total;
        }

        /**
         * 跨源合并后要挑一个「主源」：集数最多的那个源。它只服务于需要重新拉整季列表的动作
         * （下载到本地 / 继续下载），播放、删除、统计都不依赖它。
         */
        void electPrimary() {
            Map<String, Integer> counts = new LinkedHashMap<>();
            Map<String, Meta> metas = new HashMap<>();
            for (Download item : items) {
                Meta meta = meta(item.request.data);
                String key = (meta.siteKey == null ? "" : meta.siteKey) + "|" + (meta.vodId == null ? "" : meta.vodId);
                counts.merge(key, 1, Integer::sum);
                metas.putIfAbsent(key, meta);
            }
            String best = null;
            for (Map.Entry<String, Integer> entry : counts.entrySet()) {
                if (best == null || entry.getValue() > counts.get(best)) best = entry.getKey();
            }
            Meta meta = best == null ? null : metas.get(best);
            if (meta == null) return;
            this.siteKey = meta.siteKey;
            this.siteName = meta.siteName;
            this.vodId = meta.vodId;
            this.flag = meta.flag;
            this.builtin = meta.builtin;
            if (this.pic == null || this.pic.isEmpty()) this.pic = meta.pic;
            this.total = Math.max(this.total, meta.total);
        }

        public int doneCount() {
            int done = 0;
            for (Download item : items) if (item.state == Download.STATE_COMPLETED) done++;
            return done;
        }

        public int ongoingCount() {
            int count = 0;
            for (Download item : items) if (item.state != Download.STATE_COMPLETED) count++;
            return count;
        }

        public boolean allDone() {
            return !items.isEmpty() && doneCount() == items.size();
        }

        public long bytes() {
            long bytes = 0;
            for (Download item : items) if (item.state == Download.STATE_COMPLETED) bytes += Math.max(item.contentLength, item.getBytesDownloaded());
            return bytes;
        }

        /** 剧集总数：优先用添加时记录的总集数，其次用已入队集数。 */
        public int episodeTotal() {
            return Math.max(total, items.size());
        }
    }

    /** 按「剧名」把下载任务聚合成下载项，同一部剧不论来自几个站点源都只出一行。 */
    public static List<Group> group(List<Download> downloads) {
        Map<String, Group> map = new LinkedHashMap<>();
        for (Download download : downloads) {
            Meta meta = meta(download.request.data);
            Group group = map.get(groupIdOf(meta));
            if (group == null) {
                group = new Group(meta);
                map.put(group.id, group);
            }
            group.items.add(download);
        }
        for (Group group : map.values()) group.electPrimary();
        return new ArrayList<>(map.values());
    }
}
