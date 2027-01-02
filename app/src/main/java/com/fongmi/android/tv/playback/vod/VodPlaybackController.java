package com.fongmi.android.tv.playback.vod;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.MediaMetadata;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.NoticePolicy;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Keep;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.SkipSegment;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.playback.PlaybackResult;
import com.fongmi.android.tv.player.extractor.Source;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.SourceUrl;
import com.github.catvod.utils.Trans;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class VodPlaybackController {

    private static final String PUSH_PREFIX = "push://";
    private static final String SEARCH_PREFIX = "msearch:";

    private final VodPlaybackHost host;
    private final VodDataSource dataSource;
    private final VodPlaybackState state;
    private final VodHistoryPolicy historyPolicy;
    private final VodFallbackPolicy fallbackPolicy;
    private final VodPreloader preloader;
    private History lastHistory;
    private SkipSegment activeSkip;
    private boolean manualEndingTriggered;
    /** 详情恢复期间是否抑制自动起播；只在 restoreDetail() 调用栈内为 true，不影响用户后续手动选集。 */
    private boolean autoPlayGate;
    /** 换线路后要不要保持「用户原本的暂停」：为 true 时新源起播后立刻暂停。 */
    private boolean keepPaused;
    /** 被抑制的自动起播请求，待用户点击剧照层后由 playDeferred() 真正发起。 */
    private VodPlayRequest deferredRequest;

    public VodPlaybackController(VodPlaybackHost host, VodDataSource dataSource, VodPlaybackState state) {
        this.host = host;
        this.dataSource = dataSource;
        this.state = state;
        this.historyPolicy = new VodHistoryPolicy();
        this.fallbackPolicy = new VodFallbackPolicy(this, state, host, dataSource);
        this.preloader = new VodPreloader(host, dataSource, state);
    }

    public void reset() {
        dataSource.cancelContent();
        preloader.clear();
        state.reset();
        clearSkipState();
        keepPaused = false;
        clearDeferred();
    }

    private void clearDeferred() {
        autoPlayGate = false;
        deferredRequest = null;
        host.showPlayGate(false);
    }

    /**
     * 用户在剧照点击层触发播放。仅在有被抑制的自动起播请求时真正起播，避免重复请求。
     */
    public void playDeferred() {
        VodPlayRequest request = deferredRequest;
        deferredRequest = null;
        host.showPlayGate(false);
        if (request == null || host.isHostFinishing()) return;
        state.setPendingRequest(request);
        dataSource.playerContent(request);
        host.onPlaybackRequested();
    }

    private void clearSkipState() {
        activeSkip = null;
        manualEndingTriggered = false;
    }

    /** 当前选中的线路，供离线缓存等播放页外的功能复用；无线路时返回 null。 */
    public Flag getSelectedFlag() {
        return state.hasFlags() ? state.getFlag() : null;
    }

    /** 是否使用内置源，供离线缓存解析时保持与播放一致。 */
    public boolean isBuiltin() {
        return state.isBuiltin();
    }

    public void checkId() {
        String id = resolveVodId();
        if (id.isEmpty() || id.startsWith(SEARCH_PREFIX)) detailEmpty(false);
        else if (!state.isDetailRequested(host.getVodKey(), id)) requestDetail();
    }

    private String resolveVodId() {
        String id = host.getVodId();
        if (!Source.isPush(id)) return id;
        host.usePushId(id);
        return host.getVodId();
    }

    public void requestDetail() {
        String key = host.getVodKey();
        String id = host.getVodId();
        state.setDetailRequest(key, id);
        state.setBuiltin(SiteApi.PUSH.equals(key) && Source.isBuiltin(id));
        dataSource.detailContent(key, id, state.isBuiltin());
    }

    public void onDetailResult(VodDetailResult detail) {
        if (detail == null || !detail.matches(host.getVodKey(), host.getVodId())) return;
        Result result = detail.result();
        if (result.getList().isEmpty()) detailEmpty(result.hasMsg());
        else detailLoaded(result.getVod());
        // 只静默站源播报，Result.hasMsg() 的错误判定与其它链路不变
        if (!NoticePolicy.shouldBlockStationMessage(result.getMsg())) host.showDetailMessage(result.getMsg());
    }

    private void updateVod(Vod item) {
        History history = state.getHistory();
        if (history == null) return;
        replaceVodId(history, item.getId());
        mergeFlags(item.getFlags());
        if (!item.getName().isEmpty()) item.checkName(history.getVodName());
        updateHistory(history, item);
        host.renderVodUpdate(item);
        publishActivePlaybackMetadata();
    }

    private void updateHistory(History history, Vod item) {
        String pic = item.getPic();
        String name = item.getName();
        boolean hasPic = !pic.isEmpty();
        boolean hasName = !name.isEmpty();
        if (hasPic) history.setVodPic(pic);
        if (hasName) history.setVodName(name);
        if (hasName || hasPic) historyPolicy.saveCurrent(history);
    }

    private void publishActivePlaybackMetadata() {
        Episode episode = findEpisode(state.getActiveRequest());
        if (episode != null) publishPlaybackMetadata(episode);
    }

    private void replaceVodId(History history, String id) {
        if (id.isEmpty()) return;
        if (Source.isPush(host.getVodId()) && !Source.isPush(id)) id = PUSH_PREFIX + id;
        if (id.equals(host.getVodId())) return;
        String oldKey = host.getHistoryKey();
        preloader.clear();
        host.setVodId(id);
        String newKey = host.getHistoryKey();
        history.replace(newKey);
        Keep.replace(oldKey, newKey);
    }

    public void onPlaybackResult(PlaybackResult<VodPlayRequest> playback) {
        if (playback == null || cannotApply(playback)) return;
        applyPlaybackResult(playback.result(), playback.request());
    }

    public boolean isCurrentResult(Result result) {
        return !host.isHostFinishing() && state.getPendingRequest() == null && state.getQuality() == result;
    }

    private boolean redirectPush(Result result) {
        if (result.hasMsg() || !Source.isPush(result.getUrl().v())) return false;
        redirectPush(result.getUrl().v());
        return true;
    }

    public void redirectPush(String url) {
        String target = url.substring(PUSH_PREFIX.length());
        dataSource.cancelContent();
        preloader.clear();
        state.clearPlayRequest();
        String id = host.getVodId();
        boolean sameVideo = SiteApi.PUSH.equals(host.getVodKey()) && Source.isPush(id) && id.substring(PUSH_PREFIX.length()).equals(target);
        if (target.isEmpty() || sameVideo) playbackError(ResUtil.getString(R.string.error_play_url));
        else host.openPush(target);
    }

    private void applyPlaybackResult(Result result, VodPlayRequest request) {
        Episode episode = findEpisode(request);
        if (episode == null) return;
        result.getUrl().set(request.getQualityPosition());
        if (redirectPush(result)) return;
        if (!result.getResolvedEpisodes().isEmpty()) {
            resolveEpisodes(result, request);
            return;
        }
        applyPlaybackState(result, request);
        renderPlaybackResult(result, episode);
        startPlayback(result, request.getStartPositionMs() == C.TIME_UNSET ? startPositionMs() : request.getStartPositionMs(), episode);
        preloader.update(result);
    }

    private void resolveEpisodes(Result result, VodPlayRequest request) {
        updateResolvedVod(result);
        Flag flag = state.findFlag(host.getVodKey(), request);
        Episode selected = updateResolvedEpisodes(flag, request.getId(), result.getResolvedEpisodes());
        selectResolvedEpisode(flag, selected);
        requestResolvedPlayback(flag, selected, result, request);
    }

    private void updateResolvedVod(Result result) {
        if (result.getList().isEmpty()) return;
        updateVod(result.getVod());
        result.setList(List.of());
    }

    private Episode updateResolvedEpisodes(Flag flag, String id, List<Episode> items) {
        List<Episode> episodes = new ArrayList<>(items);
        Episode selected = episodes.stream().filter(Episode::isSelected).findFirst().orElseThrow();
        if (state.getHistory().isRevSort()) Collections.reverse(episodes);
        replaceResolvedEpisodes(flag, SourceUrl.original(id), episodes);
        return selected;
    }

    private void requestResolvedPlayback(Flag flag, Episode episode, Result result, VodPlayRequest request) {
        VodPlayRequest next = request.withEpisode(episode);
        state.setPendingRequest(next);
        host.renderEpisodes(flag.getEpisodes());
        host.renderEpisodeSelection(episode);
        dataSource.resolveContent(next, result);
        host.onPlaybackRequested();
    }

    private void selectResolvedEpisode(Flag flag, Episode episode) {
        flag.toggle(true, episode);
        preloader.clear();
        History history = state.getHistory();
        long position = history.getPosition();
        long duration = history.getDuration();
        historyPolicy.updateEpisode(history, flag, episode);
        history.setPosition(position);
        history.setDuration(duration);
    }

    private void replaceResolvedEpisodes(Flag flag, String id, List<Episode> episodes) {
        List<Episode> current = flag.getEpisodes();
        int position = -1;
        for (int i = current.size() - 1; i >= 0; i--) {
            if (!SourceUrl.original(current.get(i).getUrl()).equals(id)) continue;
            position = i;
            current.remove(i);
        }
        if (position < 0) throw new IllegalStateException("Source episode is no longer selected");
        current.addAll(position, episodes);
    }

    private void renderPlaybackResult(Result result, Episode episode) {
        host.renderUseParse(state.isUseParse());
        host.renderQuality(result, result.getUrl().isMulti());
        if (result.hasDesc()) host.renderDescription(result.getDesc());
        if (result.hasArtwork()) host.renderArtwork(result.getArtwork());
        host.loadDanmaku(result, state.getHistory(), episode);
    }

    private void applyPlaybackState(Result result, VodPlayRequest request) {
        clearSkipState();
        state.setQuality(result);
        state.setPlayingRequest(request);
        state.setUseParse(result.isUseParse());
        state.setQualityPosition(request.getQualityPosition());
        if (request.getStartPositionMs() != C.TIME_UNSET) state.getHistory().setPosition(request.getStartPositionMs());
        else if (result.hasPosition()) state.getHistory().setPosition(result.getPosition());
        if (!result.getList().isEmpty()) updateVod(result.getVod());
    }

    private void startPlayback(Result result, long startPositionMs, Episode episode) {
        MediaMetadata metadata = publishPlaybackMetadata(episode);
        // 本集真实时长这会儿还没拿到，片尾先不下发；onTimeChanged 第一帧会按真实时长换算再推给播放器。
        host.setPlaybackEnding(0);
        host.startPlayback(result, state.isUseParse(), startPositionMs, metadata);
        if (!keepPaused) return;
        keepPaused = false;
        host.pausePlayback();
    }

    public void onSearchResult(Result result) {
        fallbackPolicy.onSearchResult(result);
    }

    public void selectFlag(Flag item) {
        selectFlag(item, false);
    }

    private void selectFlag(Flag item, boolean force) {
        if (!state.hasFlags()) return;
        Flag selected = resolveFlag(item);
        if (!force && selected.isSelected()) return;
        /*
         * 切线路只是「换一条源」，不该替用户按下播放键：
         * ① 详情页还没起播（没有选中集）时，只把线路与选集列表换过去，别自己播；
         * ② 用户本来是暂停的，换完线路继续停在暂停位，不要把声音放出来。
         * 只有「正在播放」或历史恢复（force）这两种情况才无缝续播。
         */
        boolean active = force || hasSelectedEpisode();
        boolean resume = force || host.isPlayerPlaying();
        preloader.clear();
        bindFlag(selected);
        seamless(selected, active, resume);
    }

    /** 当前线路里是否已经有被选中的集（有 = 用户已经起播过，换线路要接上同一集）。 */
    private boolean hasSelectedEpisode() {
        if (!state.hasEpisode()) return false;
        Episode episode = state.getEpisode();
        return episode != null && episode.isSelected();
    }

    private void bindFlag(Flag selected) {
        for (Flag flag : state.getFlags()) flag.setSelected(selected);
        host.renderFlagSelection(selected);
        host.renderEpisodes(selected.getEpisodes());
        host.renderQualityVisible(false);
    }

    public void selectEpisode(Episode item) {
        if (!state.hasFlags()) return;
        boolean explicit = !host.getVodPlayId().isEmpty();
        if (explicit) host.clearVodPlayId();
        if (preloader.seek(item)) return;
        saveCurrentHistory();
        Flag selected = state.getFlag();
        // 先清掉其它线路的选中标记，最后再标用户点的这一条：线路之间可能共用一个集列表，
        // 反过来的话后清的那次会把刚标好的选中态抹掉
        for (Flag flag : state.getFlags()) if (flag != selected) flag.toggle(false, item);
        selected.toggle(true, item);
        // 条目已经不在当前线路里（解析后集条目被换成新对象）就不要拿下标瞎播，只留页面状态
        if (!item.isSelected()) return;
        historyPolicy.updateEpisode(state.getHistory(), selected, item, explicit);
        host.renderEpisodeSelection(item);
        playEpisode(item);
    }

    public void onPreloadError(VodPlayRequest request) {
        preloader.onError(request);
    }

    public void onPreloadTransition(VodPlayRequest request, long oldPositionMs, long oldDurationMs) {
        VodPlaybackState.PreloadEntry preload = state.getPreload();
        if (preload == null || preload.isPending() || preload.request() != request) return;
        Flag selected = state.findFlag(host.getVodKey(), request);
        Episode episode = state.findEpisode(host.getVodKey(), selected, request);
        if (episode == null) return;
        saveHistory(false, System.currentTimeMillis(), oldPositionMs, oldDurationMs);
        state.consumePreload(host.getVodKey(), selected, episode);
        for (Flag flag : state.getFlags()) flag.toggle(flag == selected, episode);
        historyPolicy.updateEpisode(state.getHistory(), selected, episode);
        host.renderEpisodeSelection(episode);
        applyPlaybackState(preload.result(), request);
        renderPlaybackResult(preload.result(), episode);
        publishPlaybackMetadata(episode);
        preloader.update(preload.result());
    }

    private void playEpisode(Episode item) {
        VodPlaybackState.PreloadEntry preload = preloader.consume(item);
        host.stopPlaybackForRefresh();
        if (preload == null) {
            requestSelectedEpisode(item);
            return;
        }
        applyPlaybackResult(preload.result(), preload.request());
    }

    public void selectQuality(Result result) {
        if (!state.hasEpisode()) return;
        if (redirectPush(result)) return;
        long position = host.getPlayerPosition();
        saveCurrentHistory();
        state.setQualityPosition(result.getUrl().getPosition());
        preloader.clear();
        host.stopPlaybackForRefresh();
        requestPlayer(state.getFlag(), state.getEpisode(), position);
    }

    /**
     * 手动切换解析源并重播。
     *
     * <p>仅 mobile 播放页的「解析」弹窗会调用；leanback 播放页已移除该入口，
     * 解析只在 {@code ParseJob} 里按配置自动生效，不再有手动选择路径。
     */
    public void selectParse(Parse item) {
        VodConfig.get().setParse(item);
        refresh();
    }

    private void mergeFlags(List<Flag> items) {
        if (items.isEmpty()) return;
        if (state.hasFlags()) {
            Flag activated = state.getFlag();
            for (Flag item : items) mergeFlag(activated, item);
        } else {
            state.setFlags(items);
        }
        host.renderFlags(state.getFlags());
    }

    public void selectSource(Vod item) {
        switchSource(item, false);
    }

    void fallbackSource(Vod item) {
        switchSource(item, true);
    }

    private void switchSource(Vod item, boolean autoFallback) {
        state.setAutoFallback(autoFallback);
        saveCurrentHistory();
        preloader.clear();
        state.clearPlayRequest();
        host.prepareSource(item);
        requestDetail();
    }

    public void search(String keyword) {
        fallbackPolicy.search(keyword, false);
    }

    public void manualSwitchSource() {
        fallbackPolicy.manualSwitchSource();
    }

    public void playbackError(String msg) {
        preloader.clear();
        keepPaused = false;
        if (isResolvedPlayback()) cancelResolvedPlayback();
        host.resetPlaybackForError(msg);
        fallbackPolicy.playbackError();
    }

    private boolean isResolvedPlayback() {
        History history = state.getHistory();
        return history != null && SourceUrl.isResolved(history.getEpisodeUrl());
    }

    private void cancelResolvedPlayback() {
        dataSource.cancelContent();
        state.clearPlayRequest();
        Source.get().exit();
    }

    public void playbackEnded() {
        nextEpisode(true);
    }

    private boolean isPlaybackResolutionFailed() {
        Result result = state.getQuality();
        return result.hasMsg() && result.getUrl().isEmpty();
    }

    public void replay() {
        if (state.getHistory() != null) state.getHistory().setPosition(C.TIME_UNSET);
        if (isResolvedPlayback() || isPlaybackResolutionFailed()) reloadPlayback();
        else if (host.isPlayerEmpty()) refresh();
        else host.replay(startPositionMs());
    }

    public void refresh() {
        saveCurrentHistory();
        reloadPlayback();
    }

    private void reloadPlayback() {
        preloader.clear();
        host.stopPlaybackForRefresh();
        restorePlaybackSelection(state.getPlayingRequest());
        requestSelectedEpisode();
    }

    public void onPlaybackServiceReady() {
        MediaMetadata metadata = state.getPlaybackMetadata();
        if (metadata != null) host.renderPlaybackMetadata(metadata);
        VodPlayRequest request = state.getPlayingRequest();
        if (request == null) return;
        if (host.hasPlaybackSession()) {
            if (state.getPreload() == null) preloader.update(state.getQuality());
            return;
        }
        restorePlaybackSelection(request);
        requestSelectedEpisode();
    }

    private void requestSelectedEpisode() {
        requestSelectedEpisode(null);
    }

    /**
     * 有明确点选的那一集时直接播它，不要再用线路里的下标去取集：
     * 倒序、解析后集条目被替换都会让下标和用户点的那一集错位。
     */
    private void requestSelectedEpisode(@Nullable Episode explicit) {
        History history = state.getHistory();
        if (explicit != null) {
            requestPlayer(state.getFlag(), explicit, C.TIME_UNSET);
            return;
        }
        if (state.hasFlags() && history != null && SourceUrl.isResolved(history.getEpisodeUrl())) requestSavedEpisode(history);
        else if (state.hasEpisode()) requestPlayer(state.getFlag(), state.getEpisode(), C.TIME_UNSET);
    }

    public void nextEpisode(boolean notify) {
        boolean reversed = state.getHistory() != null && state.getHistory().isRevPlay();
        moveEpisode(reversed ? -1 : 1, notify, reversed);
    }

    public void prevEpisode(boolean notify) {
        boolean reversed = state.getHistory() != null && state.getHistory().isRevPlay();
        moveEpisode(reversed ? 1 : -1, notify, reversed);
    }

    private void moveEpisode(int offset, boolean notify, boolean reversed) {
        if (!state.hasEpisode()) return;
        Episode item = state.getRelativeEpisode(offset);
        if (!item.isSelected()) selectEpisode(item);
        else if (notify && offset > 0) host.showNoNext(reversed);
        else if (notify) host.showNoPrev(reversed);
    }

    public void reverseEpisode(boolean scroll) {
        if (!state.hasFlags()) return;
        for (Flag flag : state.getFlags()) reverseEpisodes(flag);
        host.renderReverseEpisodes(state.getFlag().getEpisodes(), scroll);
        if (state.getPlayingRequest() != null) preloader.update(state.getQuality());
    }

    private void reverseEpisodes(Flag flag) {
        List<Episode> episodes = flag.getEpisodes();
        int position = flag.getPosition();
        Collections.reverse(episodes);
        if (position >= 0 && position < episodes.size()) flag.setPosition(episodes.size() - position - 1);
    }

    private void saveCurrentHistory() {
        if (state.getPlayingRequest() == null || !host.canTrackPlaybackProgress()) historyPolicy.save(currentHistory());
        else saveHistory(false, System.currentTimeMillis(), host.getPlayerPosition(), host.getPlayerDuration());
    }

    public void saveHistory(boolean exit, long time, long position, long duration) {
        History history = exit ? historyForExit() : currentHistory();
        if (host.isLivePlayback()) historyPolicy.saveVisit(history, exit, time);
        else if (host.isIsoNavigationPlayback()) historyPolicy.saveDiscVisit(history, exit, time);
        else historyPolicy.saveProgress(history, exit, time, position, duration);
    }

    public void onPlayingChanged(boolean playing) {
        preloader.onPlayingChanged(playing);
    }

    public void onPlaybackSeek() {
        preloader.onPlayingChanged(host.isPlayerPlaying());
    }

    public void onTimeChanged(long time, long position, long duration) {
        VodPlayRequest request = state.getPlayingRequest();
        if (request == null) return;
        preloader.onTimeChanged();
        History history = currentHistory();
        // 旧数据（绝对位置）在拿到本集真实时长后自愈成「剩余时长」口径，之后播更长的集才对得上。
        if (history != null && duration > 0) history.normalizeEnding(duration);
        long ending = history == null ? C.TIME_UNSET : history.endingAt(duration);
        host.setPlaybackEnding(ending == C.TIME_UNSET || ending <= 0 ? 0 : ending);
        historyPolicy.updateProgress(history, time, position, duration);
        if (ending != C.TIME_UNSET && ending > 0 && position >= ending) {
            skipEnding(history, duration, request);
            return;
        }
        manualEndingTriggered = false;
        skipSegment(history, position, duration, request);
    }

    private void skipEnding(History history, long duration, VodPlayRequest request) {
        if (!host.isPlaybackEndingManaged() && !manualEndingTriggered) {
            boolean triggered = skipToEnd(history, duration);
            if (state.getPlayingRequest() == request) manualEndingTriggered = triggered;
        }
    }

    private void skipSegment(History history, long position, long duration, VodPlayRequest request) {
        SkipSegment segment = VodSkipPolicy.activeSegment(history, state.getQuality(), position);
        if (segment == null) {
            activeSkip = null;
            return;
        }
        if (segment == activeSkip) return;
        if (!segment.isToEnd()) {
            activeSkip = segment;
            host.seekPlayback(segment.getEnd());
            return;
        }
        if (skipToEnd(history, duration) && state.getPlayingRequest() == request) activeSkip = segment;
    }

    private boolean skipToEnd(History history, long duration) {
        if (!state.hasEpisode()) return false;
        boolean reversed = history != null && history.isRevPlay();
        if (!state.getRelativeEpisode(reversed ? -1 : 1).isSelected()) {
            nextEpisode(false);
            return true;
        }
        if (duration <= 0) return false;
        host.seekPlayback(duration);
        return true;
    }

    public long startPositionMs() {
        History history = state.getHistory();
        return VodSkipPolicy.startPositionMs(history, state.getQuality(), history == null ? C.TIME_UNSET : history.getPosition());
    }

    public long openingPositionMs() {
        return Math.max(0, VodSkipPolicy.startPositionMs(state.getHistory(), state.getQuality(), C.TIME_UNSET));
    }

    private History currentHistory() {
        History history = state.getHistory();
        if (history != null) lastHistory = history;
        return history;
    }

    private History historyForExit() {
        History history = currentHistory();
        return history == null ? lastHistory : history;
    }

    public void onPreloadResult(PlaybackResult<VodPlayRequest> preload) {
        preloader.onResult(preload);
    }

    public void setOpening(long opening) {
        if (state.getHistory() != null) state.getHistory().setOpening(opening);
        activeSkip = null;
        if (state.getPlayingRequest() != null) preloader.update(state.getQuality());
    }

    /** 片尾：参数是「离结尾还有多久」，0 表示取消片尾（落库按剩余时长编码，跨集复用）。 */
    public void setEndingRemaining(long remainingMs) {
        if (state.getHistory() != null) state.getHistory().setEndingRemaining(remainingMs);
        clearSkipState();
    }

    public void setScale(int scale) {
        if (state.getHistory() != null) state.getHistory().setScale(scale);
    }

    public void setRevSort(boolean revSort) {
        if (state.getHistory() != null) state.getHistory().setRevSort(revSort);
    }

    public void setRevPlay(boolean revPlay) {
        if (state.getHistory() != null) state.getHistory().setRevPlay(revPlay);
        if (state.getPlayingRequest() != null) preloader.update(state.getQuality());
    }

    private void detailEmpty(boolean shouldFinish) {
        if (!host.getVodPlayId().isEmpty()) {
            showMissingEpisode(state.getHistory(), R.string.error_episode_not_found);
            return;
        }
        if (shouldFinish || host.isFromCollect()) {
            host.finishVod();
            return;
        }
        String name = host.getVodName();
        if (name.isEmpty()) {
            host.renderEmptyDetail();
        } else {
            host.renderFallbackName(name);
            host.onDetailFallbackScheduled();
            fallbackPolicy.emptyDetail();
        }
    }

    private void detailLoaded(Vod item) {
        VodPlayRequest activeRequest = state.getActiveRequest();
        History history = applyDetail(item);
        if (state.hasFlags()) restoreDetail(activeRequest, history);
        else if (!host.getVodPlayId().isEmpty()) showMissingEpisode(history, R.string.error_episode_not_found);
        else fallbackPolicy.emptyFlag();
    }

    private History applyDetail(Vod item) {
        item.checkPic(host.getVodPic());
        item.checkName(host.getVodName());
        List<Flag> flags = item.getFlags();
        if (host.getVodPlayId().isEmpty()) for (Flag flag : flags) restoreExpandedEpisodes(flag);
        state.setFlags(flags);
        History history = findHistory(item);
        state.setHistory(history);
        restoreSavedEpisode(history);
        lastHistory = history;
        host.renderDetail(item, history);
        host.renderFlags(flags);
        host.renderHistory(history);
        host.onDetailFallbackCancelled();
        return history;
    }

    private History findHistory(Vod item) {
        String key = host.getHistoryKey();
        History history = host.takeCastHistory();
        History current = state.getHistory();
        if (history == null && current != null && key.equals(current.getKey())) history = current;
        String mark = host.getVodPlayId().isEmpty() ? host.getVodMark() : "";
        return historyPolicy.findOrCreate(key, mark, item, history);
    }

    private void restoreExpandedEpisodes(Flag flag) {
        Flag previous = findFlag(flag);
        if (previous == null || previous == flag) return;
        for (int i = flag.getEpisodes().size() - 1; i >= 0; i--) restoreExpandedEpisode(flag, previous, i);
    }

    private void restoreExpandedEpisode(Flag flag, Flag previous, int position) {
        String id = flag.getEpisodes().get(position).getUrl();
        if (SourceUrl.isResolved(id)) return;
        List<Episode> episodes = previous.getEpisodes().stream().filter(episode -> SourceUrl.isResolved(episode.getUrl()) && SourceUrl.original(episode.getUrl()).equals(id)).collect(Collectors.toCollection(ArrayList::new));
        if (episodes.isEmpty()) return;
        if (state.getHistory() != null && state.getHistory().isRevSort()) Collections.reverse(episodes);
        flag.getEpisodes().remove(position);
        flag.getEpisodes().addAll(position, episodes);
    }

    private void restoreSavedEpisode(History history) {
        if (!host.getVodPlayId().isEmpty() || !host.getVodMark().isEmpty()) return;
        String saved = history.getEpisodeUrl();
        Flag flag = state.getFlags().stream().filter(item -> item.getFlag().equals(history.getVodFlag())).findFirst().orElse(null);
        if (flag == null) return;
        for (int i = 0; i < flag.getEpisodes().size(); i++) if (restoreResolvedSelection(flag, history, saved, i)) return;
    }

    private boolean restoreResolvedSelection(Flag flag, History history, String saved, int position) {
        Episode episode = flag.getEpisodes().get(position);
        String selected = SourceUrl.restore(saved, episode.getUrl());
        if (selected == null) return false;
        history.setEpisodeUrl(selected);
        flag.getEpisodes().set(position, Episode.create(history.getVodRemarks(), episode.getDesc(), selected));
        return true;
    }

    private void restoreDetail(VodPlayRequest activeRequest, History history) {
        // 仅详情恢复期间置位：自动播放关闭且为在线流播时，先完成选集与渲染，把起播暂存起来等用户点击剧照。
        boolean suppress = !host.isAutoPlayEnabled();
        autoPlayGate = suppress;
        try {
            if (!host.getVodPlayId().isEmpty()) requestPlayId(history);
            else if (restorePlaybackSelection(activeRequest)) publishPlaybackMetadata(state.getEpisode());
            else if (host.getVodMark().isEmpty() && SourceUrl.isResolved(history.getEpisodeUrl())) requestSavedEpisode(history);
            else selectFlag(history.getFlag(), true);
            if (history.isRevSort()) reverseEpisode(true);
            if (state.getPlayingRequest() != null && !host.hasPlaybackSession()) requestSelectedEpisode();
        } finally {
            autoPlayGate = false;
        }
        if (suppress && state.hasEpisode()) {
            // 新剧集首次进入不会触发 requestPlayer，兜底构造指向当前选中集的待播请求。
            if (deferredRequest == null) deferredRequest = VodPlayRequest.create(host.getVodKey(), state.getFlag(), state.getEpisode(), state.isBuiltin(), state.getQualityPosition(), C.TIME_UNSET);
            host.showPlayGate(true);
        }
    }

    private void requestSavedEpisode(History history) {
        VodPlayRequest request = VodPlayRequest.create(host.getVodKey(), history.getFlag(), history.getEpisode());
        if (restorePlaybackSelection(request)) requestPlayer(state.getFlag(), state.getEpisode(), C.TIME_UNSET);
        else showMissingEpisode(history, R.string.error_episode_missing);
    }

    private void requestPlayId(History history) {
        String value = host.getVodPlayId();
        Flag preferred = resolveFlag(history.getFlag());
        if (requestPlayId(preferred, value, true)) return;
        if (requestPlayId(preferred, Trans.s2t(value), false)) return;
        showMissingEpisode(history, R.string.error_episode_not_found);
    }

    private boolean requestPlayId(Flag preferred, String value, boolean matchId) {
        if (selectPlayId(preferred, value, matchId)) return true;
        for (Flag flag : state.getFlags()) if (flag != preferred && selectPlayId(flag, value, matchId)) return true;
        return false;
    }

    private boolean selectPlayId(Flag flag, String value, boolean matchId) {
        Episode episode = matchId ? flag.getEpisodes().stream().filter(item -> item.getUrl().equals(value)).findFirst().orElse(null) : flag.findByName(value);
        if (episode == null) return false;
        bindFlag(flag);
        selectEpisode(episode);
        return true;
    }

    private void showMissingEpisode(History history, int message) {
        if (history != null && state.hasFlags()) bindFlag(resolveFlag(history.getFlag()));
        preloader.clear();
        cancelResolvedPlayback();
        host.resetPlaybackForError(ResUtil.getString(message));
    }

    private boolean restorePlaybackSelection(VodPlayRequest request) {
        Flag flag = state.findFlag(host.getVodKey(), request);
        Episode episode = state.findEpisode(host.getVodKey(), flag, request);
        if (flag == null || episode == null) return false;
        for (Flag item : state.getFlags()) item.setSelected(flag);
        for (Flag item : state.getFlags()) item.toggle(item == flag, episode);
        historyPolicy.updateEpisode(state.getHistory(), flag, episode);
        host.renderFlagSelection(flag);
        host.renderEpisodes(flag.getEpisodes());
        host.renderEpisodeSelection(episode);
        host.renderQualityVisible(state.getQuality().getUrl().isMulti());
        return true;
    }

    private void requestPlayer(Flag flag, Episode episode, long startPositionMs) {
        clearSkipState();
        historyPolicy.updateEpisode(state.getHistory(), flag, episode);
        VodPlayRequest request = VodPlayRequest.create(host.getVodKey(), flag, episode, state.isBuiltin(), state.getQualityPosition(), startPositionMs);
        state.setPendingRequest(request);
        publishPlaybackMetadata(episode);
        if (autoPlayGate) {
            // 详情恢复期间抑制自动起播：暂存请求，待用户点击剧照层后 playDeferred() 发起。
            deferredRequest = request;
            return;
        }
        dataSource.playerContent(request);
        host.onPlaybackRequested();
    }

    private Episode findEpisode(VodPlayRequest request) {
        return state.findEpisode(host.getVodKey(), request);
    }

    private MediaMetadata publishPlaybackMetadata(Episode episode) {
        VodPlaybackInfo.update(state.getHistory(), state.getFlag(), episode);
        MediaMetadata metadata = VodPlaybackMedia.metadata(state.getHistory(), episode);
        state.setPlaybackMetadata(metadata);
        host.renderPlaybackMetadata(metadata);
        return metadata;
    }

    /**
     * 换线路后接上同一集。
     *
     * @param load  是否要把同一集加载到新线路上；详情页还没起播时为 false，只换列表不动播放器。
     * @param resume 加载后是否自动起播；用户原本暂停时为 false，加载完保持暂停。
     */
    private void seamless(Flag flag, boolean load, boolean resume) {
        History history = state.getHistory();
        Episode episode = findHistoryEpisode(flag, history);
        host.renderQualityVisible(episode != null && episode.isSelected() && state.getQuality().getUrl().isMulti());
        if (episode == null || episode.isSelected() || !load) return;
        keepPaused = !resume;
        history.setVodRemarks(episode.getName());
        selectEpisode(episode);
    }

    private Episode findHistoryEpisode(Flag flag, History history) {
        if (history == null) return null;
        boolean strict = host.getVodMark().isEmpty();
        if (strict && flag.getFlag().equals(history.getVodFlag()) && SourceUrl.isResolved(history.getEpisodeUrl())) {
            Episode matched = flag.getEpisodes().stream().filter(episode -> episode.getUrl().equals(history.getEpisodeUrl())).findFirst().orElse(null);
            if (matched != null) return matched;
        }
        // 同站点续播保持原逻辑：名称匹配 → 当前选中位置 → 严格模式下不兜底。
        if (strict) return flag.find(history.getVodRemarks(), true);
        /*
         * 跨站点续播（mark 非空，来自搜索结果页带过来的旧记录）：
         * ① 先按集数名匹配 —— Episode.getScore 里本身就有一档「集数序号相同」（第12集 ↔ 12），
         *    所以这一步已经覆盖了「先名称后序号」；
         * ② 名字与序号都对不上（记录集数大于新片总集数）→ 回退播放第 1 集，
         *    倒序播放时列表本身是反的，第 1 集在末尾。
         */
        Episode episode = history.getVodRemarks().isEmpty() ? null : flag.findByName(history.getVodRemarks());
        if (episode != null) return episode;
        List<Episode> episodes = flag.getEpisodes();
        return episodes.isEmpty() ? null : episodes.get(history.isRevSort() ? episodes.size() - 1 : 0);
    }

    private void mergeFlag(Flag activated, Flag item) {
        Flag target = findFlag(item);
        if (target == null) {
            state.getFlags().add(item);
        } else {
            restoreExpandedEpisodes(item);
            target.mergeEpisodes(item.getEpisodes(), state.getHistory() != null && state.getHistory().isRevSort());
            if (target.equals(activated)) host.renderEpisodes(target.getEpisodes());
        }
    }

    private Flag resolveFlag(Flag item) {
        Flag flag = findFlag(item);
        return flag == null ? state.getFlags().get(0) : flag;
    }

    private Flag findFlag(Flag item) {
        if (item != null) for (Flag flag : state.getFlags()) if (flag.equals(item)) return flag;
        return null;
    }

    private boolean cannotApply(PlaybackResult<VodPlayRequest> playback) {
        VodPlayRequest pending = state.getPendingRequest();
        VodPlayRequest request = playback.request();
        if (host.isHostFinishing() || pending == null || request == null) return true;
        return pending != request || findEpisode(request) == null || !request.accepts(playback.result());
    }
}
