package com.fongmi.android.tv.bean;

import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.impl.Diffable;
import com.github.catvod.utils.Task;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Entity
public class History implements Diffable<History> {

    public static final long AUTO_SKIP = -1L;

    @NonNull
    @PrimaryKey
    @SerializedName("key")
    private String key;
    @SerializedName("vodPic")
    private String vodPic;
    @SerializedName("vodName")
    private String vodName;
    @SerializedName("vodFlag")
    private String vodFlag;
    @SerializedName("vodRemarks")
    private String vodRemarks;
    @SerializedName("episodeUrl")
    private String episodeUrl;
    @SerializedName("revSort")
    private boolean revSort;
    @SerializedName("revPlay")
    private boolean revPlay;
    @SerializedName("createTime")
    private long createTime;
    @SerializedName("opening")
    private long opening;
    @SerializedName("ending")
    private long ending;
    @SerializedName("position")
    private long position;
    @SerializedName("duration")
    private long duration;
    @SerializedName("speed")
    private float speed;
    @SerializedName("scale")
    private int scale;
    @SerializedName("cid")
    private int cid;
    /**
     * 保存这条记录时的点播配置地址。
     *
     * <p>记录不再按配置隔离，多条点播地址的观看记录共用一份历史；点开记录时用这个字段
     * 判断它属于哪个站点 —— 与当前配置地址一致就直接进播放页，不一致就走搜索结果页
     * 重新找片（旧站点可能已经没有这个 id）。</p>
     *
     * <p>老数据没有这个字段（null），点击时退回「站源 key 在当前配置里是否存在」判断。</p>
     */
    @SerializedName("siteUrl")
    private String siteUrl;

    private transient long saveTime;

    public History() {
        this.speed = 1;
        this.scale = -1;
        this.ending = C.TIME_UNSET;
        this.opening = C.TIME_UNSET;
        this.position = C.TIME_UNSET;
        this.duration = C.TIME_UNSET;
    }

    public static History objectFrom(String str) {
        return App.gson().fromJson(str, History.class);
    }

    public static List<History> arrayFrom(String str) {
        Type listType = TypeToken.getParameterized(List.class, History.class).getType();
        List<History> items = App.gson().fromJson(str, listType);
        return items == null ? Collections.emptyList() : items;
    }

    public static List<History> get() {
        /*
         * 跨站点共用：不再按 cid 过滤，取所有点播地址下的记录。
         * 同名影片只保留最新一条（查询已按 createTime 倒序），避免同一部片在多个站点
         * 看过之后首页出现一串重复卡片。要判断某条记录属于哪个站点看 siteUrl。
         */
        List<History> items = AppDatabase.get().getHistoryDao().findSince(System.currentTimeMillis() - Constant.HISTORY_TIME);
        Map<String, History> unique = new LinkedHashMap<>();
        for (History item : items) if (!unique.containsKey(item.getVodName())) unique.put(item.getVodName(), item);
        return new ArrayList<>(unique.values());
    }

    public static List<History> get(int cid) {
        return AppDatabase.get().getHistoryDao().find(cid, System.currentTimeMillis() - Constant.HISTORY_TIME);
    }

    public static History find(String key) {
        return AppDatabase.get().getHistoryDao().find(VodConfig.getCid(), key);
    }

    public static List<History> findByName(String name) {
        try {
            return AppDatabase.get().getHistoryDao().findByName(VodConfig.getCid(), name);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public static void delete(int cid) {
        AppDatabase.get().getHistoryDao().delete(cid);
    }

    public static void clear(int cid) {
        Task.executeSerial(() -> delete(cid));
    }

    /** 清空全部点播地址下的观看记录（首页最近观看已跨站点共用，清空要对得上看到的内容）。 */
    public static void clearAll() {
        Task.executeSerial(() -> AppDatabase.get().getHistoryDao().delete());
    }

    /**
     * 清掉某部剧的观看记录：离线缓存被删除后调用，避免首页「最近观看」残留一部已经没有缓存的片。
     *
     * <p>首页最近观看跨站点共用，所以不按 cid 过滤，而是按 siteKey + vodId 精确匹配；
     * siteKey 为空时只按 vodId 匹配（兼容早期没有站点 key 的记录）。</p>
     */
    public static void clear(String siteKey, String vodId) {
        if (TextUtils.isEmpty(vodId)) return;
        Task.executeSerial(() -> {
            for (History history : AppDatabase.get().getHistoryDao().findAll()) {
                if (!vodId.equals(history.getVodId())) continue;
                if (!TextUtils.isEmpty(siteKey) && !siteKey.equals(history.getSiteKey())) continue;
                history.delete();
            }
        });
    }

    public static void sync(List<History> targets) {
        targets.forEach(History::sync);
    }

    private void sync() {
        List<History> items = findByName(getVodName());
        if (items.isEmpty()) {
            cid(VodConfig.getCid()).save();
        } else {
            long latestTime = items.stream().mapToLong(History::getCreateTime).max().orElse(0L);
            if (getCreateTime() > latestTime) cid(VodConfig.getCid()).mergeFrom(items, true).save();
        }
    }

    @NonNull
    public String getKey() {
        return key;
    }

    public void setKey(@NonNull String key) {
        this.key = key;
    }

    public String getVodPic() {
        return vodPic;
    }

    public void setVodPic(String vodPic) {
        this.vodPic = vodPic;
    }

    public String getVodName() {
        return vodName;
    }

    public void setVodName(String vodName) {
        this.vodName = vodName;
    }

    public String getVodFlag() {
        return vodFlag;
    }

    public void setVodFlag(String vodFlag) {
        this.vodFlag = vodFlag;
    }

    public String getVodRemarks() {
        return vodRemarks == null ? "" : vodRemarks;
    }

    public void setVodRemarks(String vodRemarks) {
        this.vodRemarks = vodRemarks;
    }

    public String getEpisodeUrl() {
        return episodeUrl == null ? "" : episodeUrl;
    }

    public void setEpisodeUrl(String episodeUrl) {
        this.episodeUrl = episodeUrl;
    }

    public boolean isRevSort() {
        return revSort;
    }

    public void setRevSort(boolean revSort) {
        this.revSort = revSort;
    }

    public boolean isRevPlay() {
        return revPlay;
    }

    public void setRevPlay(boolean revPlay) {
        this.revPlay = revPlay;
    }

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public void markSaveScheduled() {
        saveTime = System.currentTimeMillis();
    }

    public long getOpening() {
        return opening;
    }

    public static boolean isAutoSkip(long value) {
        return value == C.TIME_UNSET || value == AUTO_SKIP;
    }

    public void setOpening(long opening) {
        this.opening = opening;
    }

    /**
     * Room / 序列化要用的原始值：{@code >0} 是旧版本留下的绝对位置，{@code < -1} 是剩余时长编码，
     * {@code -1} 与 {@link C#TIME_UNSET} 表示未设置。业务代码一律走下面这组语义方法，别再直接读写。
     */
    @Deprecated
    public long getEnding() {
        return ending;
    }

    @Deprecated
    public void setEnding(long ending) {
        this.ending = ending;
    }

    /**
     * 片尾存的是「离结尾还有多久」，不是「时间轴上的某个点」。
     *
     * <p>同一部剧各集时长可能差很多（30 分钟的短剧和 100 分钟的正片混在一起），
     * 用户在面板上拖到 25:00 想表达的是「片尾 5 分钟」，所以这里把剩余毫秒取负落库
     * （-300000），播放时按当前集的时长换算成绝对位置。旧版本按绝对位置存的正数继续兼容。
     * {@link #AUTO_SKIP} 与 {@link C#TIME_UNSET} 仍然表示未设置。</p>
     *
     * <p>字段只有这一组语义方法能碰：原始值不要再往外暴露，免得有人按老口径直接读。</p>
     */
    public boolean hasEnding() {
        return TrimEnding.isSet(ending);
    }

    /** 换算成本集时间轴上的结束位置；未设置或本集时长未知时返回 {@link C#TIME_UNSET}。 */
    public long endingAt(long durationMs) {
        return TrimEnding.endAt(ending, durationMs);
    }

    /** 片尾时长（剩余毫秒）：面板与文案都用它，未设置返回 0。 */
    public long getEndingRemaining(long durationMs) {
        return TrimEnding.remaining(ending, durationMs);
    }

    public void setEndingRemaining(long remainingMs) {
        ending = TrimEnding.encode(remainingMs);
    }

    public void clearEnding() {
        ending = AUTO_SKIP;
    }

    /**
     * 旧数据自愈：以前按绝对位置存下的片尾，在拿到本集真实时长后改写成剩余时长的口径，
     * 之后播更长的集也能按「结尾前 N 分钟」对齐。返回是否发生了改写。
     */
    public boolean normalizeEnding(long durationMs) {
        long next = TrimEnding.normalize(ending, durationMs);
        if (next == ending) return false;
        ending = next;
        return true;
    }

    public long getPosition() {
        return position;
    }

    public void setPosition(long position) {
        this.position = position;
    }

    public long getDuration() {
        return duration;
    }

    public void setDuration(long duration) {
        this.duration = duration;
    }

    public float getSpeed() {
        return speed;
    }

    public void setSpeed(float speed) {
        this.speed = speed;
    }

    public int getScale() {
        return scale;
    }

    public void setScale(int scale) {
        this.scale = scale;
    }

    public int getCid() {
        return cid;
    }

    public void setCid(int cid) {
        this.cid = cid;
    }

    public String getSiteUrl() {
        return siteUrl == null ? "" : siteUrl;
    }

    public void setSiteUrl(String siteUrl) {
        this.siteUrl = siteUrl;
    }

    /**
     * 本站播放成功后，删掉<b>其它点播地址</b>下同名的旧记录。
     *
     * <p>没有它，同一个片名每换一个站点点开一次就会多一条记录；跨站点共用后要求
     * 「替换原有记录而不是新增」。同一配置内的去重仍由 {@link #merge()} 按播放进度
     * 判断，这里只清理换了配置的那批。</p>
     */
    public History replaceOthers() {
        // 片名为空时无法判定「同名」，宁可不清也不能误删整张表。
        if (TextUtils.isEmpty(getVodName())) return this;
        AppDatabase.get().getHistoryDao().deleteOthers(getVodName(), getKey(), getSiteUrl());
        return this;
    }

    public History cid(int cid) {
        setKey(getSiteKey().concat(AppDatabase.SYMBOL).concat(getVodId()).concat(AppDatabase.SYMBOL) + cid);
        setCid(cid);
        return this;
    }

    public String getSiteName() {
        return VodConfig.get().getSite(getSiteKey()).getName();
    }

    public String getSiteKey() {
        return getKey().split(AppDatabase.SYMBOL)[0];
    }

    public String getVodId() {
        return getKey().split(AppDatabase.SYMBOL)[1];
    }

    public Flag getFlag() {
        return Flag.create(getVodFlag());
    }

    public Episode getEpisode() {
        return Episode.create(getVodRemarks(), getEpisodeUrl());
    }

    public int getSiteVisible() {
        return TextUtils.isEmpty(getSiteName()) ? View.GONE : View.VISIBLE;
    }

    public int getRevPlayText() {
        return isRevPlay() ? R.string.play_backward : R.string.play_forward;
    }

    public int getRevPlayHint() {
        return isRevPlay() ? R.string.play_backward_hint : R.string.play_forward_hint;
    }

    private boolean shouldMerge(History item, boolean force) {
        if (!force && getKey().equals(item.getKey())) return false;
        if (getDuration() <= 0 || item.getDuration() <= 0) return false;
        return Math.abs(getDuration() - item.getDuration()) <= TimeUnit.MINUTES.toMillis(10);
    }

    private void copyTo(History item) {
        if (hasEnding()) item.ending = ending;
        if (getOpening() != C.TIME_UNSET) item.setOpening(getOpening());
    }

    public boolean canSave() {
        return getPosition() >= 0 && getDuration() > 0;
    }

    public boolean canScheduleSave() {
        return System.currentTimeMillis() - saveTime > TimeUnit.SECONDS.toMillis(5);
    }

    public History copy() {
        History item = new History();
        item.key = key;
        item.vodPic = vodPic;
        item.vodName = vodName;
        item.vodFlag = vodFlag;
        item.vodRemarks = vodRemarks;
        item.episodeUrl = episodeUrl;
        item.revSort = revSort;
        item.revPlay = revPlay;
        item.createTime = createTime;
        item.opening = opening;
        item.ending = ending;
        item.position = position;
        item.duration = duration;
        item.speed = speed;
        item.scale = scale;
        item.cid = cid;
        item.siteUrl = siteUrl;
        return item;
    }

    public History merge() {
        return merge(false);
    }

    private History merge(boolean force) {
        return mergeFrom(findByName(getVodName()), force);
    }

    private History mergeFrom(List<History> items, boolean force) {
        List<History> matches = items.stream().filter(item -> item.shouldMerge(this, force)).toList();
        if (matches.isEmpty()) return this;
        if (!hasEnding()) ending = matches.get(0).ending;
        if (getOpening() == C.TIME_UNSET) setOpening(matches.get(0).getOpening());
        matches.forEach(History::delete);
        return this;
    }

    public void replace(String key) {
        delete();
        setKey(key);
    }

    public History save(int cid) {
        return cid(cid).merge(true).save();
    }

    public History save() {
        saveTime = System.currentTimeMillis();
        AppDatabase.get().getHistoryDao().insertOrUpdate(this);
        return this;
    }

    public History delete() {
        AppDatabase.get().getHistoryDao().delete(getCid(), getKey());
        AppDatabase.get().getTrackDao().delete(getKey());
        return this;
    }

    public void findEpisode(List<Flag> flags) {
        if (flags.isEmpty()) return;
        setVodFlag(flags.get(0).getFlag());
        if (!flags.get(0).getEpisodes().isEmpty()) setVodRemarks(flags.get(0).getEpisodes().get(0).getName());
        for (History item : findByName(getVodName())) {
            if (getPosition() >= 0) break;
            findEpisode(item, flags);
        }
    }

    private void findEpisode(History item, List<Flag> flags) {
        for (Flag flag : flags) {
            Episode episode = flag.find(item.getVodRemarks(), true);
            if (episode == null) continue;
            applyEpisode(item, flag, episode);
            return;
        }
    }

    private void applyEpisode(History item, Flag flag, Episode episode) {
        item.copyTo(this);
        setVodFlag(flag.getFlag());
        setPosition(item.getPosition());
        setEpisodeUrl(episode.getUrl());
        setVodRemarks(episode.getName());
    }

    @Override
    public boolean equals(@Nullable Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof History it)) return false;
        return Objects.equals(getKey(), it.getKey());
    }

    @Override
    public int hashCode() {
        return Objects.hash(getKey());
    }

    @NonNull
    @Override
    public String toString() {
        return App.gson().toJson(this);
    }

    @Override
    public boolean isSameItem(History other) {
        return equals(other);
    }

    @Override
    public boolean isSameContent(History other) {
        return getVodName().equals(other.getVodName()) && getVodPic().equals(other.getVodPic()) && getCreateTime() == other.getCreateTime();
    }
}
