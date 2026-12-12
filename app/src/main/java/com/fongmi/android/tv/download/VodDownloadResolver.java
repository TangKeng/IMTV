package com.fongmi.android.tv.download;

import android.text.TextUtils;

import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.impl.ParseCallback;
import com.fongmi.android.tv.player.parse.ParseJob;
import com.github.catvod.utils.Auth;
import com.github.catvod.utils.Task;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 把爬虫的剧集地址解析成可直接下载的真实播放地址。
 *
 * <p>复用与播放完全一致的链路：{@link SiteApi#playerContent} 拿 Result，
 * 需要二次解析时走 {@link ParseJob}，最终回调真实 url 与请求头。
 */
@UnstableApi
public final class VodDownloadResolver {

    private VodDownloadResolver() {
    }

    /** 解析结果回调，均在主线程执行。 */
    public interface Callback {
        void onSuccess(String url, Map<String, String> headers, Auth.Context auth, String format);

        void onError(String message);
    }

    /**
     * 异步解析一集。
     *
     * @param key      站点 key
     * @param flag     线路（可空）
     * @param episode  剧集
     * @param builtin  是否内置源
     */
    public static void resolve(String key, Flag flag, Episode episode, boolean builtin, Callback callback) {
        Task.execute(() -> {
            try {
                String flagName = flag == null ? "" : flag.getFlag();
                Result result = SiteApi.playerContent(key, flagName, episode.getUrl(), builtin);
                if (result == null || result.hasMsg() || TextUtils.isEmpty(result.getRealUrl())) {
                    fail(callback, result == null ? "" : result.getMsg());
                    return;
                }
                boolean useParse = result.isUseParse();
                if (!result.needParse() && !useParse) {
                    done(result, callback);
                    return;
                }
                ParseJob.create(new ParseCallback() {
                    @Override
                    public void onParseSuccess(Map<String, String> headers, String url, String from) {
                        if (TextUtils.isEmpty(url)) {
                            fail(callback, null);
                            return;
                        }
                        Map<String, String> safe = new HashMap<>(headers == null ? Map.of() : headers);
                        safe.remove("Range");
                        String format = normalizeFormat(result.getFormat(), url);
                        App.post(() -> callback.onSuccess(url, safe, result.getAuth(), format));
                    }

                    @Override
                    public void onParseError() {
                        fail(callback, null);
                    }
                }).start(result, useParse);
            } catch (Throwable e) {
                fail(callback, e.getMessage());
            }
        });
    }

    private static void done(Result result, Callback callback) {
        Map<String, String> headers = new HashMap<>(result.getHeader());
        String url = result.getRealUrl();
        String format = normalizeFormat(result.getFormat(), url);
        App.post(() -> callback.onSuccess(url, headers, result.getAuth(), format));
    }

    /**
     * 把蜘蛛返回的 format 归一化为 media3 认识的标准 MIME。
     *
     * <p>蜘蛛常写 "hls" / "m3u8" / "dash" 这类简称，而 {@code DownloadRequest.mimeType} 与
     * {@code MediaItem.mimeType} 只认标准 MIME。若传了非标准值，DownloadManager 会把 HLS/DASH
     * 当成 progressive 下载，只缓存一份 playlist；离线回放时分片全部 cache miss，表现为一直加载。
     * format 为空时再从 url 推断，兼容老配置与未声明 format 的站点。
     */
    public static String normalizeFormat(String format, String url) {
        String value = format == null ? "" : format.trim().toLowerCase(java.util.Locale.ROOT);
        String target = url == null ? "" : url.toLowerCase(java.util.Locale.ROOT);
        if (value.contains("mpd") || value.contains("dash") || target.contains("/proxy/mpd/") || target.endsWith(".mpd")) return MimeTypes.APPLICATION_MPD;
        if (value.contains("m3u8") || value.contains("hls") || target.contains("m3u8")) return MimeTypes.APPLICATION_M3U8;
        return format;
    }

    private static void fail(Callback callback, String message) {
        App.post(() -> callback.onError(TextUtils.isEmpty(message) ? "" : message));
    }

    /** 从绑定站点源重新解析完整剧集列表的结果。 */
    public interface DetailCallback {
        void onSuccess(Flag flag, List<Episode> episodes);

        void onError(String message);
    }

    /**
     * 从绑定的站点源重新拉取剧集详情，供下载管理「继续下载」使用。
     *
     * @param key      站点 key
     * @param vodId    剧集详情 id
     * @param builtin  是否内置源
     * @param flagName 期望的线路名，为空则取第一条线路
     */
    public static void detail(String key, String vodId, boolean builtin, String flagName, DetailCallback callback) {
        if (TextUtils.isEmpty(key) || TextUtils.isEmpty(vodId)) {
            App.post(() -> callback.onError(""));
            return;
        }
        Task.execute(() -> {
            try {
                Result result = SiteApi.detailContent(key, vodId, builtin);
                if (result == null || result.hasMsg() || result.getVod().getFlags().isEmpty()) {
                    failDetail(callback, result == null ? "" : result.getMsg());
                    return;
                }
                List<Flag> flags = result.getVod().getFlags();
                Flag selected = flags.get(0);
                if (!TextUtils.isEmpty(flagName)) {
                    for (Flag item : flags) if (item.getFlag().equals(flagName)) {
                        selected = item;
                        break;
                    }
                }
                final Flag chosen = selected;
                List<Episode> episodes = new ArrayList<>(chosen.getEpisodes());
                App.post(() -> callback.onSuccess(chosen, episodes));
            } catch (Throwable e) {
                failDetail(callback, e.getMessage());
            }
        });
    }

    private static void failDetail(DetailCallback callback, String message) {
        App.post(() -> callback.onError(TextUtils.isEmpty(message) ? "" : message));
    }
}
