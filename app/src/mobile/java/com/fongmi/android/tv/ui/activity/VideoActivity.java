package com.fongmi.android.tv.ui.activity;

import static com.github.catvod.utils.Util.substring;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.style.ClickableSpan;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.C;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.ui.PlayerSeekView;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.transition.ChangeBounds;
import androidx.transition.TransitionManager;
import androidx.viewbinding.ViewBinding;

import com.bumptech.glide.request.transition.Transition;
import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.DanmakuApi;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Danmaku;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.History;
import com.fongmi.android.tv.bean.Keep;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Sub;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.ActivityVideoBinding;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.download.VodDownloadResolver;
import com.fongmi.android.tv.event.CastEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.CustomTarget;
import com.fongmi.android.tv.model.VideoViewModel;
import com.fongmi.android.tv.playback.ExternalPlayback;
import com.fongmi.android.tv.playback.PlaybackAction;
import com.fongmi.android.tv.playback.PlaybackIntent;
import com.fongmi.android.tv.playback.PlaybackOrientation;
import com.fongmi.android.tv.playback.PlaybackReset;
import com.fongmi.android.tv.playback.PlaybackResult;
import com.fongmi.android.tv.playback.vod.VodDetailResult;
import com.fongmi.android.tv.playback.vod.VodPlayRequest;
import com.fongmi.android.tv.playback.vod.VodPlaybackController;
import com.fongmi.android.tv.playback.vod.VodPlaybackHost;
import com.fongmi.android.tv.playback.vod.VodPlaybackMedia;
import com.fongmi.android.tv.player.media.MediaItemFactory;
import com.fongmi.android.tv.player.media.PlaySpec;
import com.fongmi.android.tv.service.PlaybackService;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.ThemeStyle;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.adapter.FlagAdapter;
import com.fongmi.android.tv.ui.adapter.QualityAdapter;
import com.fongmi.android.tv.ui.adapter.QuickAdapter;
import com.fongmi.android.tv.ui.adapter.SeasonAdapter;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.ui.custom.PinchScaleFeedback;
import com.fongmi.android.tv.ui.custom.TouchInput;
import com.fongmi.android.tv.ui.custom.TapSeekFeedback;
import com.fongmi.android.tv.ui.custom.CustomMovement;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.fongmi.android.tv.ui.dialog.CastDialog;
import com.fongmi.android.tv.ui.dialog.ChapterDialog;
import com.fongmi.android.tv.ui.dialog.DanmakuDialog;
import com.fongmi.android.tv.ui.dialog.DecoderSettingDialog;
import com.fongmi.android.tv.ui.dialog.EditionDialog;
import com.fongmi.android.tv.ui.dialog.EpisodeGridDialog;
import com.fongmi.android.tv.ui.dialog.EpisodeListDialog;
import com.fongmi.android.tv.ui.dialog.CacheEpisodeDialog;
import com.fongmi.android.tv.ui.dialog.InfoDialog;
import com.fongmi.android.tv.ui.dialog.ParseDialog;
import com.fongmi.android.tv.ui.dialog.PlayerEngineDialog;
import com.fongmi.android.tv.ui.dialog.PlayerSettingDialog;
import com.fongmi.android.tv.ui.dialog.PlayTrimDialog;
import com.fongmi.android.tv.ui.dialog.ReceiveDialog;
import com.fongmi.android.tv.ui.dialog.SpeedSettingDialog;
import com.fongmi.android.tv.ui.dialog.TrackDialog;
import com.fongmi.android.tv.utils.Clock;
import com.fongmi.android.tv.utils.EpisodeSeason;
import com.fongmi.android.tv.utils.FileChooser;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PiP;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Sniffer;
import com.fongmi.android.tv.utils.Timer;
import com.fongmi.android.tv.utils.Traffic;
import com.fongmi.android.tv.utils.Util;
import com.github.catvod.utils.UriUtil;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
public class VideoActivity extends PlaybackActivity implements Clock.Callback, TouchInput.Listener, PlayerSettingDialog.Listener, PlayTrimDialog.Listener, ParseDialog.Listener, VodPlaybackHost, FlagAdapter.OnClickListener, EpisodeAdapter.OnClickListener, QualityAdapter.OnClickListener, QuickAdapter.OnClickListener, CastDialog.Listener, InfoDialog.Listener, com.fongmi.android.tv.ui.activity.PlayerDialogHost {

    /** 播放页选集网格：每行 4 列、每页最多 5 行（20 集），超出部分由分页条翻页，不再横滑。 */
    private static final int EPISODE_COLUMN = 4;
    private static final int EPISODE_ROW = 5;
    private static final int EPISODE_PAGE = EPISODE_COLUMN * EPISODE_ROW;
    /**
     * 中控组（上一集 40 + 播放键左右留白 40×2 + 播放 56 + 下一集 40）的基准总宽，
     * 用来按播放器宽度反推中控按钮的最大缩放，避免竖屏时上下集按钮被挤出一屏之外。
     */
    private static final int CENTER_GROUP_WIDTH = 224;

    private ActivityVideoBinding mBinding;
    private VideoViewModel mViewModel;
    private VodPlaybackController mVod;
    private FlagAdapter mFlagAdapter;
    private SeasonAdapter mSeasonAdapter;
    private EpisodeAdapter mEpisodeAdapter;
    /** 当前线路的全部剧集（季标签行要按它切段，选集列表只铺当前季那一段）。 */
    private final List<Episode> mEpisodeItems = new ArrayList<>();
    /** 当前线路按季切出来的分段；为空表示切不开，选集退回整表显示。 */
    private List<EpisodeSeason.Group> mSeasonGroups = Collections.emptyList();
    private QualityAdapter mQualityAdapter;
    private QuickAdapter mQuickAdapter;
    private ViewGroup.LayoutParams mFrameParams;
    /** 上一次应用的中控按钮尺寸，避免布局监听里重复 requestLayout。 */
    private int mCenterPlaySize = -1;
    private ValueAnimator mAnimator;
    private TouchInput mInput;
    private PinchScaleFeedback mScaleFeedback;
    private TapSeekFeedback mSeekFeedback;
    private Clock mClock;
    private PiP mPiP;
    private Runnable mR1;
    private Runnable mR2;
    private Runnable mR3;
    private Runnable mR4;
    private History mHistory;
    private boolean fullscreen;
    private boolean portraitPlayer;
    /** 竖屏沉浸播放下是否已切换到横屏全屏（沉浸态本身仍保持 fullscreen=true 以显示控制栏）。 */
    private boolean portraitLandscape;
    private boolean webFullscreen;
    private boolean externalPlaybackCompleted;
    private boolean useParse;
    private boolean rotate;

    public static void push(FragmentActivity activity, String text) {
        if (TextUtils.isEmpty(text)) return;
        Uri uri = UriUtil.uri(text);
        if (FileChooser.isFileSource(uri)) file(activity, uri);
        else start(activity, Sniffer.getUrl(text));
    }

    public static void file(FragmentActivity activity, Uri fileUri) {
        if (fileUri == null || activity.isFinishing() || activity.isDestroyed()) return;
        start(activity, SiteApi.LOCAL, fileUri.toString(), FileUtil.getDisplayName(fileUri));
    }

    public static void cast(Activity activity, History history) {
        history = history.copy();
        history.setVodPic(ImgUtil.cache(history.getVodPic()));
        Intent intent = createIntent(activity, history.getSiteKey(), history.getVodId(), history.getVodName(), history.getVodPic());
        intent.putExtra("history", history.toString());
        activity.startActivity(intent);
    }

    public static void collect(Activity activity, String key, String id, String name, String pic) {
        start(activity, key, id, name, pic, null, true);
    }

    public static void collect(Activity activity, String key, Vod item) {
        Intent intent = createIntent(activity, key, item);
        intent.putExtra("collect", true);
        activity.startActivity(intent);
    }

    public static void start(Activity activity, String key, Vod item, String mark) {
        Intent intent = createIntent(activity, key, item);
        intent.putExtra("mark", item.getPlayId().isEmpty() ? mark : null);
        activity.startActivity(intent);
    }

    public static void start(Activity activity, String url) {
        start(activity, SiteApi.PUSH, url, url);
    }

    public static void start(Activity activity, String key, String id, String name) {
        start(activity, key, id, name, null);
    }

    public static void start(Activity activity, String key, String id, String name, String pic) {
        start(activity, key, id, name, pic, null);
    }

    public static void start(Activity activity, String key, String id, String name, String pic, String mark) {
        start(activity, key, id, name, pic, mark, false);
    }

    public static void start(Activity activity, String key, String id, String name, String pic, String mark, boolean collect) {
        Intent intent = createIntent(activity, key, id, name, pic);
        intent.putExtra("collect", collect);
        intent.putExtra("mark", mark);
        activity.startActivity(intent);
    }

    private static Intent createIntent(Activity activity, String key, Vod item) {
        Intent intent = createIntent(activity, key, item.getId(), item.getName(), item.getPic());
        intent.putExtra("playId", item.getPlayId());
        return intent;
    }

    /**
     * 竖屏沉浸播放：点击已下载项后不进入带详情的播放页，而是让播放器铺满整个竖屏，
     * 用下载任务保存的真实 uri + headers + format 直接对本地缓存播放（uri 与写入
     * SimpleCache 的 cacheKey 完全一致，无需站点详情/解析），通过 portrait_player
     * 标记隐藏详情布局并锁定竖屏方向。format 必须是标准 HLS/DASH MIME，否则会把
     * m3u8/mpd playlist 当成 progressive 文件读取，分片缓存永远命不中而一直加载。
     *
     * <p>播放入口仍然只有推送源这一个可播的「单集」，但观看记录要落在「这部剧」上，
     * 否则同一集在线看和从下载看会各留一条记录（名字、进度、线路全不一样）。下载任务
     * 的 meta 里已经存了站点 key / 剧集 id / 线路 / 原始剧集 url，这里一并用 extra 带过去，
     * 由 {@link #applyOfflineIdentity} 在保存观看记录时覆盖掉推送源那套临时身份。</p>
     */
    public static void startOfflinePortrait(Activity activity, String uri, String title, String pic, VodDownload.Meta meta) {
        String siteKey = meta == null || meta.siteKey == null ? "" : meta.siteKey;
        String vodId = meta == null || meta.vodId == null ? "" : meta.vodId;
        String episode = meta == null || meta.episodeName == null ? "" : meta.episodeName;
        String movie = TextUtils.isEmpty(title) ? episode : title;
        boolean identity = !TextUtils.isEmpty(siteKey) && !TextUtils.isEmpty(vodId);
        // 认得出是哪部剧就把剧名当页面名（记录也写剧名）；认不出（老任务缺剧集 id）时退回集名，
        // 免得同剧名、不同源的两条记录互相把对方覆盖掉。
        String name = identity || TextUtils.isEmpty(episode) ? movie : episode;
        Intent intent = createIntent(activity, SiteApi.PUSH, offlinePlaylist(uri, movie, meta), name, pic);
        ExternalPlayback.putHeaders(intent, meta == null ? null : meta.headers);
        intent.putExtra("offline", true);
        intent.putExtra("offline_format", meta == null ? "" : meta.format);
        intent.putExtra("portrait_player", true);
        // 剧名无论认不认得出剧身份都要带上：它是顶栏标题的唯一干净来源
        if (!TextUtils.isEmpty(movie)) intent.putExtra("offline_title", movie);
        // 点开的是哪一集就播哪一集：playId 走播放页既有的「按地址定位集」逻辑。
        intent.putExtra("playId", uri);
        if (identity) {
            intent.putExtra("offline_site", siteKey);
            intent.putExtra("offline_vod", vodId);
            intent.putExtra("offline_flag", meta.flag == null ? "" : meta.flag);
        }
        activity.startActivity(intent);
    }

    /**
     * 这部剧「已下载完成的集」按集号排成一条多集线路：每行 {@code 集名$缓存直链}。
     *
     * <p>推送源的详情支持按换行拆成多集、也认「集名$地址」这种带名字的行
     * （{@code SiteApi.directDetail}），所以离线播放不必只塞一集：把同剧已下载的集一并给过去，
     * 播放器原生的上一集 / 下一集按钮与自动连播就只在「本机已下载的那几集」里走动，
     * 不会跳到没下载的集。点开的那一集必须在线路里（并发删除或索引尚未落库时可能缺），补进去兜底。</p>
     */
    private static String offlinePlaylist(String uri, String title, VodDownload.Meta meta) {
        List<String> lines = new ArrayList<>();
        if (meta != null) {
            for (Download item : VodDownload.completedEpisodes(VodDownload.groupIdOf(meta))) {
                String name = VodDownload.meta(item.request.data).episodeName;
                lines.add((TextUtils.isEmpty(name) ? title : name) + "$" + item.request.uri);
            }
        }
        String current = (meta == null || TextUtils.isEmpty(meta.episodeName) ? title : meta.episodeName) + "$" + uri;
        if (!lines.contains(current)) lines.add(current);
        return TextUtils.join("\n", lines);
    }

    private static Intent createIntent(Activity activity, String key, String id, String name, String pic) {
        Intent intent = new Intent(activity, VideoActivity.class);
        intent.putExtra("name", name);
        intent.putExtra("key", key);
        intent.putExtra("id", id);
        putPic(intent, pic);
        return intent;
    }

    private static void putPic(Intent intent, String pic) {
        intent.removeExtra("pic");
        pic = ImgUtil.cache(pic);
        if (!TextUtils.isEmpty(pic)) intent.putExtra("pic", pic);
    }

    private String getName() {
        return Objects.toString(getIntent().getStringExtra("name"), "");
    }

    private String getPic() {
        return Objects.toString(getIntent().getStringExtra("pic"), "");
    }

    private String getMark() {
        return Objects.toString(getIntent().getStringExtra("mark"), "");
    }

    private String getKey() {
        return Objects.toString(getIntent().getStringExtra("key"), "");
    }

    private String getId() {
        return Objects.toString(getIntent().getStringExtra("id"), "");
    }

    private boolean isSameVideo(Intent intent) {
        String key = Objects.toString(intent.getStringExtra("key"), "");
        String id = Objects.toString(intent.getStringExtra("id"), "");
        return TextUtils.equals(key, getKey()) && TextUtils.equals(id, getId());
    }

    /**
     * 离线回放的播放身份：播放源是「推送源 + 缓存直链」（唯一能直接命中本地缓存的方式），
     * 但观看记录要挂在「这部剧」上，所以 key/id 换成下载任务里记下的站点与剧集 id。
     *
     * <p>这样同一集在线看和从已下载看写的是同一条记录：最近观看只有一条、进度共用、
     * 清缓存时按 siteKey + vodId 删记录也能命中。</p>
     */
    private boolean isOfflineIdentity() {
        return getIntent().getBooleanExtra("offline", false) && !getOfflineSite().isEmpty() && !getOfflineVod().isEmpty();
    }

    /** 是不是「从已下载进来的离线回放」：只决定显示口径（标题/剧照），与记录身份无关。 */
    private boolean isOfflinePlayback() {
        return getIntent().getBooleanExtra("offline", false);
    }

    private String getOfflineSite() {
        return Objects.toString(getIntent().getStringExtra("offline_site"), "");
    }

    private String getOfflineVod() {
        return Objects.toString(getIntent().getStringExtra("offline_vod"), "");
    }

    private String getOfflineTitle() {
        return Objects.toString(getIntent().getStringExtra("offline_title"), "");
    }

    private String getOfflineFlag() {
        return Objects.toString(getIntent().getStringExtra("offline_flag"), "");
    }

    /**
     * 把观看记录从「推送源的一次播放」改成「这部剧的这一集」。
     *
     * <p>剧名与线路名必须换掉：推送源给线路起的名字是「推送」、剧名位置一度是那条线路清单，
     * 直接落库会让最近观看里出现「推送」这种对用户毫无意义的线路名。
     * 集名与剧集地址不在这里改写：离线线路把「集名 + 本集缓存直链」成对写进了详情，
     * 选集逻辑本身就会按当前这集更新它们，改写反而会让上下集判断错位。</p>
     */
    private void applyOfflineIdentity(History history) {
        if (history == null || !isOfflineIdentity()) return;
        String title = getOfflineTitle();
        if (!TextUtils.isEmpty(title)) history.setVodName(title);
        // 剧照也必须按这部剧的真海报写：推送源那边的占位图会在详情渲染时覆盖掉记录里的图。
        String pic = getPic();
        if (!TextUtils.isEmpty(pic)) history.setVodPic(pic);
        String flag = getOfflineFlag();
        if (!TextUtils.isEmpty(flag)) history.setVodFlag(flag);
    }

    @Override
    public String getHistoryKey() {
        String key = isOfflineIdentity() ? getOfflineSite() : getKey();
        String id = isOfflineIdentity() ? getOfflineVod() : getId();
        return key.concat(AppDatabase.SYMBOL).concat(id).concat(AppDatabase.SYMBOL) + VodConfig.getCid();
    }

    @Override
    public History takeCastHistory() {
        Intent intent = getIntent();
        History history = History.objectFrom(intent.getStringExtra("history"));
        intent.removeExtra("history");
        return history;
    }

    private Site getSite() {
        return VodConfig.get().getSite(getKey());
    }

    /** mobile 不在起播时恢复解码浮层；需要临时查看时可从「播放器」弹窗的调试按钮开启。 */
    @Override
    protected boolean shouldRestoreDebugView() {
        return false;
    }

    private int getScale() {
        return mHistory != null && mHistory.getScale() != -1 ? Math.clamp(mHistory.getScale(), PlayerSetting.MIN_SCALE, PlayerSetting.MAX_SCALE) : PlayerSetting.MIN_SCALE;
    }

    private void setScale(int scale) {
        mVod.setScale(scale);
        mBinding.player.setResizeMode(PlayerSetting.getScaleMode(scale));
        String scaleText = ResUtil.getStringArray(R.array.select_scale)[scale];
        mBinding.control.action.scale.setImageResource(getScaleIcon(scale));
        mBinding.control.action.scale.setContentDescription(getString(R.string.play_scale) + " " + scaleText);
    }

    /** 0=原始(FIT) 1=填充/平铺(FILL) 2=裁剪(ZOOM)，图标随缩放模式切换，且取当前主题风格的线稿。 */
    private int getScaleIcon(int scale) {
        int fallback = scale == 1 ? R.drawable.ic_control_scale_fill : scale == 2 ? R.drawable.ic_control_scale_crop : R.drawable.ic_control_scale;
        int attr = scale == 1 ? R.attr.theme_icon_scale_fill : scale == 2 ? R.attr.theme_icon_scale_crop : R.attr.theme_icon_scale;
        int icon = ThemeStyle.drawable(this, attr);
        return icon != 0 ? icon : fallback;
    }

    @Override
    public boolean isFromCollect() {
        return getIntent().getBooleanExtra("collect", false);
    }

    private boolean isAutoRotate() {
        return Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
    }

    private boolean isLand() {
        return mBinding.getRoot().getTag().equals("land");
    }

    private boolean isPort() {
        return mBinding.getRoot().getTag().equals("port");
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityVideoBinding.inflate(getLayoutInflater());
    }

    @Override
    protected PlaybackService.NavigationCallback getNavigationCallback() {
        return mNavigationCallback;
    }

    @Override
    protected PlayerView getPlayerView() {
        return mBinding.player;
    }

    @Override
    protected PlayerSeekView getSeekView() {
        return mBinding.control.seek;
    }

    @Override
    protected void onServiceConnected() {
        mVod.onPlaybackServiceReady();
        checkLand();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (TextUtils.isEmpty(intent.getStringExtra("id")) || (isSameVideo(intent) && !intent.hasExtra("history") && TextUtils.isEmpty(intent.getStringExtra("playId")))) return;
        externalPlaybackCompleted = false;
        mBinding.swipeLayout.setRefreshing(true);
        saveHistory(true);
        mVod.reset();
        setIntent(intent);
        renderFallbackName(getName());
        updateNavigationKey();
        checkControl();
        if (isPortraitPlayer()) setupPortraitPlayer();
        setOrient();
        checkId();
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        super.initView(savedInstanceState);
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (v, insets) -> setStatusBar(insets));
        mInput = TouchInput.create(this, mBinding.player, this);
        mScaleFeedback = new PinchScaleFeedback(mBinding.widget.scale);
        mSeekFeedback = new TapSeekFeedback(mBinding.video, mInput::cancelSeekTaps);
        mFrameParams = mBinding.video.getLayoutParams();
        mBinding.progressLayout.showProgress();
        mBinding.swipeLayout.setEnabled(false);
        mClock = Clock.create();
        mR1 = this::hideControl;
        mR2 = this::setTraffic;
        mR3 = this::setOrient;
        mR4 = this::showEmpty;
        mPiP = new PiP();
        checkDanmakuImg();
        setRecyclerView();
        setVideoView();
        setViewModel();
        showProgress();
        setAnimator();
        renderFallbackName(getName());
        // 指令按钮按产品要求隐藏，持久生效（后续状态变化不会改回显示）
        mBinding.control.action.commands.setHiddenByPolicy(true);
        if (isPortraitPlayer()) setupPortraitPlayer();
        checkId();
    }

    private boolean isPortraitPlayer() {
        return getIntent().getBooleanExtra("portrait_player", false);
    }

    /**
     * 竖屏沉浸播放：点击下载管理中已完成的剧集时进入。
     * 隐藏剧集详情区域，让播放器铺满整屏并锁定竖屏；复用全屏状态以继承已有的
     * 高度/方向保护逻辑，但屏蔽方向切换与「退出全屏」，返回键直接结束页面。
     */
    private void setupPortraitPlayer() {
        if (portraitPlayer) return;
        portraitPlayer = true;
        mBinding.swipeLayout.setVisibility(View.GONE);
        mBinding.statusBar.setVisibility(View.GONE);
        setVideoView(true);
        setFullscreen(true);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        mBinding.control.heading.setVisibility(View.VISIBLE);
        // 沉浸播放也支持全屏：全屏按钮保留，用于切换正常横屏全屏与竖屏沉浸。
        mBinding.control.fullscreen.setVisibility(View.VISIBLE);
        mBinding.control.right.rotate.setVisibility(View.GONE);
        mInput.resetScale();
        showControl();
    }

    @Override
    @SuppressLint("ClickableViewAccessibility")
    protected void initEvent() {
        mBinding.name.setOnClickListener(view -> onName());
        mBinding.more.setOnClickListener(view -> onMore());
        mBinding.episodeCache.setOnClickListener(view -> onCache());
        mBinding.actor.setOnClickListener(view -> onActor());
        mBinding.content.setOnClickListener(view -> onContent());
        mBinding.reverse.setOnClickListener(view -> onReverse());
        mBinding.director.setOnClickListener(view -> onDirector());
        mBinding.name.setOnLongClickListener(view -> onChange());
        mBinding.content.setOnLongClickListener(view -> onCopy());
        mBinding.control.back.setOnClickListener(view -> onBack());
        mBinding.control.cast.setOnClickListener(view -> onCast());
        mBinding.control.info.setOnClickListener(view -> onInfo());
        mBinding.control.keep.setOnClickListener(view -> onKeep());
        mBinding.control.play.setOnClickListener(view -> checkPlay());
        mBinding.control.next.setOnClickListener(view -> checkNext());
        mBinding.control.prev.setOnClickListener(view -> checkPrev());
        mBinding.control.setting.setOnClickListener(view -> onSetting());
        mBinding.control.heading.setOnLongClickListener(view -> onChange());
        mBinding.control.right.lock.setOnClickListener(view -> onLock());
        mBinding.control.right.rotate.setOnClickListener(view -> onRotate());
        mBinding.control.fullscreen.setOnClickListener(view -> onFullscreenToggle());
        mBinding.control.danmaku.setOnClickListener(view -> onDanmakuShow());
        mBinding.control.action.text.setOnClickListener(this::onTrack);
        mBinding.control.action.audio.setOnClickListener(this::onTrack);
        mBinding.control.action.video.setOnClickListener(this::onTrack);
        mBinding.control.action.scale.setOnClickListener(view -> onScale());
        mBinding.control.action.speed.setOnClickListener(view -> onSpeed());
        mBinding.control.action.reset.setOnClickListener(view -> onReset());
        mBinding.control.action.replay.setOnClickListener(view -> onReplay());
        mBinding.control.action.parse.setOnClickListener(view -> onParse());
        mBinding.control.action.player.setOnClickListener(view -> onPlayer());
        mBinding.control.action.decoder.setOnClickListener(view -> onDecoder());
        mBinding.control.action.repeat.setOnClickListener(view -> onRepeat());
        mBinding.control.action.danmaku.setOnClickListener(view -> onDanmaku());
        mBinding.control.action.edition.setOnClickListener(view -> onEdition());
        mBinding.control.action.chapter.setOnClickListener(view -> onChapter());
        mBinding.control.action.discMenu.setOnClickListener(this::onDiscMenu);
        mBinding.control.action.discMenu.setOnLongClickListener(this::onDiscMenuLong);
        mBinding.control.action.episodes.setOnClickListener(view -> onEpisodes());
        mBinding.control.action.cache.setOnClickListener(view -> onCache());
        mBinding.control.action.speed.setOnLongClickListener(view -> onSpeedLong());
        bindTrimGesture(mBinding.control.action.opening, true);
        bindTrimGesture(mBinding.control.action.ending, false);
        mBinding.video.setOnTouchListener((view, event) -> dispatchDiscMenuTouch(event) || mInput.onTouchEvent(event));
        mBinding.playGate.setOnClickListener(view -> onPlayGateClick());
        mBinding.control.action.getRoot().setOnTouchListener(this::onActionTouch);
        mBinding.swipeLayout.setOnRefreshListener(this::onSwipeRefresh);
    }

    private WindowInsetsCompat setStatusBar(WindowInsetsCompat insets) {
        int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
        ViewGroup.LayoutParams lp = mBinding.statusBar.getLayoutParams();
        lp.height = top;
        mBinding.statusBar.setLayoutParams(lp);
        return insets;
    }

    private void setRecyclerView() {
        mBinding.flag.setHasFixedSize(true);
        mBinding.flag.setItemAnimator(null);
        mBinding.flag.addItemDecoration(new SpaceItemDecoration(8));
        mBinding.flag.setAdapter(mFlagAdapter = new FlagAdapter(this));
        mBinding.season.setHasFixedSize(true);
        mBinding.season.setItemAnimator(null);
        // 季标签按 TabLayout 的观感排：标签彼此紧邻，间距交给标签自身的左右 12dp 内边距
        mBinding.season.setAdapter(mSeasonAdapter = new SeasonAdapter(this::onSeasonClick));
        mBinding.quick.setAdapter(mQuickAdapter = new QuickAdapter(this));
        // 分页时每页条数会变（末页更少），高度随之变化，不能声明固定尺寸
        mBinding.episode.setHasFixedSize(false);
        mBinding.episode.setItemAnimator(null);
        mBinding.episode.setLayoutManager(new GridLayoutManager(this, EPISODE_COLUMN));
        mBinding.episode.setAdapter(mEpisodeAdapter = new EpisodeAdapter(this, ViewType.GRID_POPUP));
        mEpisodeAdapter.setPageSize(EPISODE_PAGE);
        mBinding.episodePagePrev.setOnClickListener(view -> changeEpisodePage(-1));
        mBinding.episodePageNext.setOnClickListener(view -> changeEpisodePage(1));
        mBinding.quality.setHasFixedSize(true);
        mBinding.quality.setItemAnimator(null);
        mBinding.quality.addItemDecoration(new SpaceItemDecoration(8));
        mBinding.quality.setAdapter(mQualityAdapter = new QualityAdapter(this));
    }

    private void setVideoView() {
        mBinding.control.action.danmaku.setVisibility(DanmakuSetting.isLoad() ? View.VISIBLE : View.GONE);
        mBinding.video.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            mPiP.update(this, view);
            scaleCenterButtons();
        });
    }

    /**
     * 中控播放/上下集按钮随播放器尺寸等比变化：以播放器高度为基准，
     * 全屏（高度变大）时按钮放大，小窗保持紧凑尺寸，并限制在合理区间。
     */
    private void scaleCenterButtons() {
        int height = mBinding.video.getHeight();
        int width = mBinding.video.getWidth();
        if (height <= 0 || width <= 0) return;
        float base = ResUtil.dp2px(220);
        float scale = Math.max(1.0f, Math.min(2.6f, height / base));
        // 竖屏时播放器高度远大于宽度：只按高度放大，整组（上一集 + 播放 + 下一集 + 播放键左右留白）
        // 会比一屏还宽，两端被父布局裁掉，上下集按钮就"消失"了。再按整组基准宽度收一次。
        float group = ResUtil.dp2px(CENTER_GROUP_WIDTH);
        scale = Math.min(scale, Math.max(1.0f, width / group));
        int play = (int) (ResUtil.dp2px(56) * scale);
        int side = (int) (ResUtil.dp2px(40) * scale);
        int sidePad = (int) (ResUtil.dp2px(8) * scale);
        int gap = (int) (ResUtil.dp2px(40) * scale);
        int pad = (int) (ResUtil.dp2px(14) * scale);
        if (play == mCenterPlaySize) return;
        mCenterPlaySize = play;
        setButtonSize(mBinding.control.play, play, play, pad, gap);
        // 上下集按钮是纯图形（无底板），按同比例留出内边距，放大后图形不会顶满点击区
        setButtonSize(mBinding.control.prev, side, side, sidePad, 0);
        setButtonSize(mBinding.control.next, side, side, sidePad, 0);
    }

    private void setButtonSize(View view, int width, int height, int padding, int margin) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        lp.width = width;
        lp.height = height;
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).leftMargin = margin;
            ((ViewGroup.MarginLayoutParams) lp).rightMargin = margin;
        }
        view.setPadding(padding, padding, padding, padding);
        view.setLayoutParams(lp);
    }

    private void setVideoView(boolean expanded) {
        if (mAnimator.isRunning()) mAnimator.cancel();
        if (expanded) {
            mBinding.video.setLayoutParams(new RelativeLayout.LayoutParams(RelativeLayout.LayoutParams.MATCH_PARENT, RelativeLayout.LayoutParams.MATCH_PARENT));
        } else {
            mBinding.video.setLayoutParams(mFrameParams);
            if (isNativePlaybackCurrent()) changeHeight(player().getPlayer().getVideoSize());
        }
    }

    private void setAnimator() {
        mAnimator = new ValueAnimator();
        mAnimator.setInterpolator(new DecelerateInterpolator());
        mAnimator.addUpdateListener(animation -> {
            if (isLand() || isFullscreen() || isInPictureInPictureMode()) return;
            mFrameParams.height = (int) animation.getAnimatedValue();
            mBinding.video.setLayoutParams(mFrameParams);
        });
    }

    private void setViewModel() {
        mViewModel = new ViewModelProvider(this).get(VideoViewModel.class);
        mVod = mViewModel.createPlaybackController(this);
        observeWhenServiceReady(mViewModel.getDetail(), this::onDetailObserved);
        observeWhenServiceReady(mViewModel.getSearch(), this::onSearchObserved);
        observeWhenServiceReady(mViewModel.getPreload(), this::onPreloadObserved);
        observeWhenServiceReady(mViewModel.getPlayback(), this::onPlaybackObserved);
    }

    private void onDetailObserved(VodDetailResult result) {
        ExternalPlayback.applyTitle(result.result(), getIntent());
        mVod.onDetailResult(result);
    }

    private void onPlaybackObserved(PlaybackResult<VodPlayRequest> result) {
        mVod.onPlaybackResult(result);
    }

    private void onPreloadObserved(PlaybackResult<VodPlayRequest> result) {
        mVod.onPreloadResult(result);
    }

    private void onSearchObserved(Result result) {
        mVod.onSearchResult(result);
    }

    @Override
    public String getVodKey() {
        return getKey();
    }

    @Override
    public String getVodId() {
        return getId();
    }

    @Override
    public void setVodId(String id) {
        String oldKey = getHistoryKey();
        boolean owned = isPlaybackCurrent();
        getIntent().putExtra("id", id);
        if (owned) player().updateKey(oldKey, getHistoryKey());
    }

    @Override
    public String getVodName() {
        return getName();
    }

    @Override
    public String getVodPic() {
        return getPic();
    }

    @Override
    public String getVodMark() {
        return getMark();
    }

    @Override
    public String getVodPlayId() {
        return Objects.toString(getIntent().getStringExtra("playId"), "");
    }

    @Override
    public void clearVodPlayId() {
        getIntent().removeExtra("playId");
    }

    @Override
    public boolean isSiteChangeable() {
        // 离线回放播的是本机缓存，换源兜底既没意义，还会把本地缓存命中搞丢。
        if (getIntent().getBooleanExtra("offline", false)) return false;
        return getSite().isChangeable();
    }

    @Override
    public boolean isHostFinishing() {
        return isFinishing() || isDestroyed();
    }

    @Override
    public boolean isPlayerEmpty() {
        return !isWebPlaybackActive() && player().isEmpty();
    }

    @Override
    public boolean hasPlaybackSession() {
        return hasActivePlaybackSession();
    }

    @Override
    public boolean isLivePlayback() {
        return service() != null && isOwner() && player().isLive();
    }

    @Override
    public boolean canTrackPlaybackProgress() {
        return isWebPlaybackActive() ? canTrackActivePlaybackProgress() : isPlaybackCurrent() && player().isVod() && !isIsoNavigationPlayback();
    }

    @Override
    public boolean isIsoNavigationPlayback() {
        return super.isIsoNavigationPlayback();
    }

    @Override
    public boolean canPreloadNext() {
        return isPlaybackCurrent() && !ExternalPlayback.returnsResult(getIntent()) && player().canPreloadNext();
    }

    @Override
    public boolean isPlayerPlaying() {
        return isPlaybackCurrent() && !isWebPlaybackActive() && player().isPlaying();
    }

    /** 换线路但原本暂停：新源加载后立刻停住，不让声音自己出来。 */
    @Override
    public void pausePlayback() {
        onPaused();
    }

    @Override
    public long getPlayerPosition() {
        return getActivePlaybackPosition();
    }

    @Override
    public long getPlayerDuration() {
        return getActivePlaybackDuration();
    }

    @Override
    public void usePushId(String id) {
        getIntent().putExtra("key", SiteApi.PUSH).putExtra("id", id);
    }

    @Override
    public boolean isAutoPlayEnabled() {
        // 自动播放开关只约束在线流播；离线下载、本地文件始终直接起播。
        return PlayerSetting.isAutoPlay() || isLocalPlayback();
    }

    @Override
    public void showPlayGate(boolean show) {
        if (!isBindingOwner()) return;
        mBinding.playGate.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) ImgUtil.load(getName(), getPic(), mBinding.playGatePoster);
    }

    private void onPlayGateClick() {
        if (mVod != null) mVod.playDeferred();
    }

    @Override
    public void onPlaybackRequested() {
        showProgress();
    }

    @Override
    public void prepareSource(Vod item) {
        ExternalPlayback.clearOptions(getIntent());
        getIntent().putExtra("key", item.getSiteKey());
        getIntent().putExtra("id", item.getId());
        getIntent().putExtra("playId", item.getPlayId());
        if (!item.getPlayId().isEmpty()) getIntent().removeExtra("mark");
        mBinding.swipeLayout.setRefreshing(true);
        mBinding.swipeLayout.setEnabled(false);
        putPic(getIntent(), item.getPic());
        mBinding.scroll.scrollTo(0, 0);
        mClock.setCallback(null);
        updateNavigationKey();
        player().reset();
        player().stop();
        checkControl();
    }

    @Override
    public void stopPlaybackForRefresh() {
        if (!isBindingOwner()) return;
        stopWebPlayback();
        service().stopPlayback(getNavigationCallback());
        player().clear();
        mClock.setCallback(null);
        checkControl();
    }

    @Override
    public void resetPlaybackForError(String msg) {
        mBinding.swipeLayout.setEnabled(true);
        PlaybackReset.afterError(player(), () -> mClock.setCallback(null));
        showError(msg);
    }

    @Override
    public void replay(long position) {
        if (replayWebPlayback(position)) return;
        player().replay(position);
    }

    @Override
    public void seekPlayback(long position) {
        long current = getPlayerPosition();
        if (current >= 0) seekTo(position - current);
    }

    @Override
    protected long endingDurationMs() {
        if (mHistory == null) return 0;
        long ending = mHistory.endingAt(player().getDuration());
        return ending == C.TIME_UNSET ? 0 : Math.max(0, ending);
    }

    @Override
    public void setPlaybackEnding(long endingMs) {
        if (!isWebPlaybackActive() && isPlaybackCurrent()) player().setEnding(endingMs);
    }

    @Override
    public boolean isPlaybackEndingManaged() {
        return !isWebPlaybackActive() && isPlaybackCurrent() && player().isEndingManaged();
    }

    @Override
    public void startPlayback(Result result, boolean useParse, long startPositionMs, MediaMetadata metadata) {
        ExternalPlayback.apply(result, getIntent());
        // 离线回放的播放源是「本地多集线路」，同一部剧可能混有 HLS / DASH，容器格式要按
        // 正在播的这一集推断，不能沿用入口那集记下的 format：
        // 分片流的缓存命中完全依赖 mimeType 把 URI 识别成 HLS/DASH，否则会当普通 progressive 读取而一直加载。
        if (getIntent().getBooleanExtra("offline", false)) {
            result.setFormat(offlineFormat(result.getRealUrl()));
            result.setOffline(true);
            useParse = false;
            // 选集已经按推送源那套身份恢复完了，这时候再把记录改写成「这部剧的这一集」，
            // 之后播放中的进度保存、退出前那次保存都会落在这条正确的记录上。
            applyOfflineIdentity(mHistory);
        }
        startPositionMs = ExternalPlayback.takePosition(getIntent(), startPositionMs);
        if (startWebPlayback(mBinding.video, result)) return;
        startPlayer(getHistoryKey(), result, useParse, getSite().getTimeout(), startPositionMs, metadata);
    }

    @Override
    public boolean preloadPlayback(Result result, long startPositionMs, MediaMetadata metadata, VodPlayRequest request) {
        if (getIntent().getBooleanExtra("offline", false)) {
            result.setFormat(offlineFormat(result.getRealUrl()));
            result.setOffline(true);
        }
        return !isWebPlayback(result) && player().preload(PlaySpec.from(result, getHistoryKey(), metadata).setEnding(endingDurationMs()), startPositionMs, request);
    }

    /**
     * 离线回放的容器 mimeType：先按这一集的直链推断（HLS/DASH 的地址里都带 m3u8/mpd），
     * 推断不出时退回下载任务里记下的 format，避免把分片流当 progressive 读而永远命中不了缓存。
     */
    private String offlineFormat(String url) {
        String resolved = VodDownloadResolver.normalizeFormat(null, url);
        if (!TextUtils.isEmpty(resolved)) return resolved;
        return Objects.toString(getIntent().getStringExtra("offline_format"), "");
    }

    @Override
    public boolean seekToPreloaded(VodPlayRequest request) {
        return isBindingOwner() && player().seekToPreloaded(request);
    }

    @Override
    public void clearPreload() {
        if (service() != null && isOwner() && isBindingOwner()) player().clearPreload();
    }

    @Override
    public void loadDanmaku(Result result, History history, Episode episode) {
        VodPlaybackMedia.searchDanmaku(result, history, episode, () -> isNativePlaybackCurrent() && mVod.isCurrentResult(result), player()::setDanmaku, player()::addDanmaku);
    }

    @Override
    public void renderDetail(Vod item, History history) {
        mHistory = history;
        mBinding.swipeLayout.setRefreshing(false);
        mBinding.progressLayout.showContent();
        renderFallbackName(offlineName(item.getName()));
        App.removeCallbacks(mR4);
        // 推送源给剧集准备的是通用占位图（push_image），它会顶掉下载任务里带的真海报，
        // 而这张图会被 setArtwork() 写进观看记录。离线回放优先用入口带来的剧照。
        setArtwork(offlinePoster(item.getPic()));
        // 记录里的剧名/线路/海报要在起播前就换成本剧那套：播放器顶栏的标题取自
        // history.getVodName()，改晚了标题会先闪一遍推送源塞进来的那串「集名$直链」。
        applyOfflineIdentity(history);
        checkKeepImg();
        setText(item);
        updateKeep();
    }

    /** 离线回放用入口带来的剧照（下载任务里存的剧照/海报），拿不到时才退回详情图。 */
    private String offlinePoster(String fallback) {
        if (!isOfflinePlayback()) return fallback;
        String pic = getPic();
        return TextUtils.isEmpty(pic) ? fallback : pic;
    }

    /**
     * 离线回放的页面名同样取入口带来的剧名：推送源详情会把 id（一条多集线路清单）
     * 当成剧名，直接用会把整串「集名$直链」写进标题与观看记录。
     */
    private String offlineName(String fallback) {
        if (!isOfflinePlayback()) return fallback;
        String title = getOfflineTitle();
        return TextUtils.isEmpty(title) ? fallback : title;
    }

    @Override
    public void renderVodUpdate(Vod item) {
        if (!item.getId().isEmpty()) updateNavigationKey();
        renderVodMetadata(item.getName(), item.getPic());
        setText(item);
    }

    private void renderVodMetadata(String name, String pic) {
        if (name.isEmpty() && pic.isEmpty()) return;
        if (!name.isEmpty()) renderFallbackName(offlineName(name));
        if (!pic.isEmpty()) setArtwork();
        updateKeep();
    }

    @Override
    public void renderEmptyDetail() {
        showEmpty();
    }

    @Override
    public void renderFallbackName(String name) {
        getIntent().putExtra("name", name);
        mBinding.name.setText(name);
    }

    @Override
    public void renderFlags(List<Flag> items) {
        mBinding.flag.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        mFlagAdapter.addAll(items);
    }

    @Override
    public void renderEpisodes(List<Episode> items) {
        setEpisodeAdapter(items);
    }

    @Override
    public void renderFlagSelection(Flag item) {
        notifyItemChanged(mBinding.flag, mFlagAdapter);
        scrollToPosition(mBinding.flag, mFlagAdapter.getPosition());
    }

    @Override
    public void renderEpisodeSelection(Episode item) {
        // 选中集变了，上下集按钮能不能用也跟着变（第一集没有上一集、最后一集没有下一集）
        updatePrevNext();
        // 选了别的季的集：先把季标签切过去，再按下一页逻辑定位
        syncSeasonWithSelection();
        // 只刷当前页（最多 20 项）：以前对全部剧集做一次 range 变更，长剧集选中时会明显掉帧
        int index = mEpisodeAdapter.getPosition();
        mEpisodeAdapter.setPage(mEpisodeAdapter.getPageOf(index));
        updateEpisodePage();
        mBinding.episode.post(() -> {
            mEpisodeAdapter.notifyItemRangeChanged(0, mEpisodeAdapter.getItemCount());
            mBinding.episode.scrollToPosition(mEpisodeAdapter.getPagePosition(index));
        });
    }

    @Override
    public void renderReverseEpisodes(List<Episode> items, boolean scroll) {
        setEpisodeAdapter(items);
        if (scroll) scrollEpisodeSelection();
    }

    @Override
    public void renderQuality(Result result, boolean visible) {
        mBinding.swipeLayout.setRefreshing(false);
        mQualityAdapter.addAll(result);
        setQualityVisible(visible);
    }

    @Override
    public void renderQualityVisible(boolean visible) {
        setQualityVisible(visible);
    }

    @Override
    public void renderSources(List<Vod> items) {
        mQuickAdapter.addAll(items);
        mBinding.quick.setVisibility(mQuickAdapter.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override
    public void renderHistory(History history) {
        mHistory = history;
        mBinding.control.action.opening.setContentDescription(getString(R.string.play_op) + " " + openingText(history.getOpening()));
        mBinding.control.action.ending.setContentDescription(getString(R.string.play_ed) + " " + endingText(history.endingAt(player().getDuration())));
        setScale(getScale());
    }

    @Override
    public void renderUseParse(boolean useParse) {
        setUseParse(useParse);
        mBinding.control.action.parse.setVisibility(isUseParse() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void renderArtwork(String url) {
        setArtwork(url);
    }

    @Override
    public void renderDescription(String desc) {
        setText(mBinding.content, 0, desc);
    }

    @Override
    public void renderPlaybackMetadata(MediaMetadata metadata) {
        MediaMetadata shown = offlineMetadata(metadata);
        if (isPlaybackCurrent()) player().setMetadata(shown);
        mBinding.control.title.setText(MediaItemFactory.getDisplayTitle(shown));
        mBinding.control.title.setSelected(true);
        mBinding.control.subtitle.setText(shown == null ? "" : shown.subtitle);
        mBinding.control.subtitle.setVisibility(shown == null || TextUtils.isEmpty(shown.subtitle) ? View.GONE : View.VISIBLE);
    }

    /**
     * 离线回放的顶栏标题（以及系统通知里的标题）：播放身份借的是推送源，它那边的「剧名」
     * 就是那串「集名$缓存直链」，直接用会把 http 地址摆到标题上。这里统一换回入口带来的剧名，
     * 集名仍然走副标题。
     */
    private MediaMetadata offlineMetadata(MediaMetadata metadata) {
        if (metadata == null || !isOfflinePlayback()) return metadata;
        String title = getOfflineTitle();
        if (TextUtils.isEmpty(title) || title.contentEquals(metadata.title)) return metadata;
        return metadata.buildUpon().setTitle(title).build();
    }

    @Override
    public void onDetailFallbackScheduled() {
        App.post(mR4, 10000);
    }

    @Override
    public void onDetailFallbackCancelled() {
        App.removeCallbacks(mR4);
    }

    @Override
    public void onSearchStarted(String keyword) {
        mQuickAdapter.clear();
    }

    @Override
    public void onSearchResult() {
        App.removeCallbacks(mR4);
    }

    @Override
    public void showDetailMessage(String msg) {
        Notify.show(msg);
    }

    @Override
    public void showSwitchLine(Flag flag) {
        Notify.show(getString(R.string.play_switch_flag, flag.getFlag()));
    }

    @Override
    public void showSwitchSource(Vod item) {
        Notify.show(getString(R.string.play_switch_site, item.getSiteName()));
    }

    @Override
    public void showNoNext(boolean reversed) {
        Notify.show(reversed ? R.string.error_play_prev : R.string.error_play_next);
    }

    @Override
    public void showNoPrev(boolean reversed) {
        Notify.show(reversed ? R.string.error_play_next : R.string.error_play_prev);
    }

    @Override
    public void finishVod() {
        finish();
    }

    private void checkId() {
        mVod.checkId();
    }

    private void checkLand() {
        if (portraitPlayer) return;
        if (isPort() && ResUtil.isLand(this)) enterFullscreen();
    }

    private void showEmpty() {
        showError(getString(R.string.error_detail));
        mBinding.swipeLayout.setEnabled(true);
        mBinding.progressLayout.showEmpty();
    }

    private void setText(Vod item) {
        setText(mBinding.site, R.string.detail_site, getSite().getName());
        setText(mBinding.director, R.string.detail_director, item.getDirector());
        setText(mBinding.actor, R.string.detail_actor, item.getActor());
        setText(mBinding.content, 0, item.getContent());
        setText(mBinding.remark, 0, item.getRemarks());
        setOther(mBinding.other, item);
    }

    private void setText(TextView view, int resId, String text) {
        if (TextUtils.isEmpty(text) && !TextUtils.isEmpty(view.getText())) return;
        view.setText(Sniffer.buildClickable(resId > 0 ? getString(resId, text) : text, this::clickableSpan), TextView.BufferType.SPANNABLE);
        view.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        if (view == mBinding.content) setContentVisible();
        view.setLinkTextColor(Color.WHITE);
        CustomMovement.bind(view);
    }

    private void setContentVisible() {
        mBinding.contentLayout.setVisibility(mBinding.content.getVisibility());
    }

    private ClickableSpan clickableSpan(Result result) {
        return new ClickableSpan() {
            @Override
            public void onClick(@NonNull View view) {
                FolderActivity.start(getActivity(), getKey(), result);
                ((TextView) view).setMaxLines(Integer.MAX_VALUE);
                setRedirect(true);
            }
        };
    }

    private void setOther(TextView view, Vod item) {
        StringBuilder sb = new StringBuilder();
        if (!item.getYear().isEmpty()) sb.append(getString(R.string.detail_year, item.getYear())).append("  ");
        if (!item.getArea().isEmpty()) sb.append(getString(R.string.detail_area, item.getArea())).append("  ");
        if (!item.getTypeName().isEmpty()) sb.append(getString(R.string.detail_type, item.getTypeName())).append("  ");
        view.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
        view.setText(substring(sb.toString(), 2));
    }

    @Override
    public void onItemClick(Flag item) {
        mVod.selectFlag(item);
    }

    @Override
    public void onItemClick(Episode item) {
        if (shouldEnterFullscreen(item)) return;
        mVod.selectEpisode(item);
    }

    @Override
    public void onItemClick(Result result) {
        mVod.selectQuality(result);
    }

    @Override
    public void onItemClick(Vod item) {
        mVod.selectSource(item);
    }

    private void setEpisodeAdapter(List<Episode> items) {
        mBinding.control.action.episodes.setVisibility(items.size() < 2 ? View.GONE : View.VISIBLE);
        mBinding.reverse.setVisibility(items.size() < 2 ? View.GONE : View.VISIBLE);
        mBinding.episodePanel.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.more.setVisibility(items.size() < 10 ? View.GONE : View.VISIBLE);
        mBinding.episodeCache.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        mEpisodeItems.clear();
        mEpisodeItems.addAll(items);
        mSeasonGroups = EpisodeSeason.split(mEpisodeItems);
        mSeasonAdapter.addAll(mSeasonGroups);
        mBinding.season.setVisibility(mSeasonGroups.isEmpty() ? View.GONE : View.VISIBLE);
        // 默认停在当前选中集所在的那一季；没有选中集（刚打开详情）就从第一季开始
        int selected = groupOfSelection();
        mSeasonAdapter.setSelected(selected < 0 ? 0 : selected);
        applySeasonFilter();
        scrollEpisodeSelection();
        updatePrevNext();
    }

    /**
     * 上下集按钮按「能不能切」逐个决定可见性：整表只有一集时两个都藏起来，
     * 停在第一集时没有上一集、停在最后一集时没有下一集，不必让按钮点了只弹「没有下一集」。
     */
    private void updatePrevNext() {
        int size = mEpisodeItems.size();
        int index = -1;
        for (int i = 0; i < size; i++) {
            if (!mEpisodeItems.get(i).isSelected()) continue;
            index = i;
            break;
        }
        boolean ready = size >= 2 && index >= 0;
        mBinding.control.prev.setVisibility(ready && index > 0 ? View.VISIBLE : View.GONE);
        mBinding.control.next.setVisibility(ready && index < size - 1 ? View.VISIBLE : View.GONE);
    }

    /** 当前选中集落在第几段；没有选中集或切不开时返回 -1。 */
    private int groupOfSelection() {
        if (mSeasonGroups.isEmpty()) return -1;
        for (int i = 0; i < mEpisodeItems.size(); i++) {
            if (!mEpisodeItems.get(i).isSelected()) continue;
            return EpisodeSeason.groupOf(mSeasonGroups, i);
        }
        return -1;
    }

    /** 季标签点了之后：只把这一季的集铺进选集网格，页码回到第一页。 */
    private void onSeasonClick(int index) {
        if (index < 0 || index >= mSeasonGroups.size()) return;
        mSeasonAdapter.setSelected(index);
        applySeasonFilter();
        mEpisodeAdapter.setPage(0);
        updateEpisodePage();
        mBinding.episode.scrollToPosition(0);
    }

    /** 按当前选中的季给选集适配器喂数据；切不开时喂整表。 */
    private void applySeasonFilter() {
        if (mSeasonGroups.isEmpty()) {
            mEpisodeAdapter.setSuffixEnabled(true);
            mEpisodeAdapter.addAll(mEpisodeItems);
            return;
        }
        // 分季之后同季内集号不会撞车，格子只显示「第N集」，标签行负责区分季
        mEpisodeAdapter.setSuffixEnabled(false);
        EpisodeSeason.Group group = mSeasonGroups.get(mSeasonAdapter.getSelected());
        mEpisodeAdapter.addAll(mEpisodeItems.subList(group.getStart(), group.getEnd()));
    }

    /** 选中集换到别的季时，把季标签一起跟过去，否则选集里看不到当前集。 */
    private void syncSeasonWithSelection() {
        if (mSeasonGroups.isEmpty()) return;
        int group = groupOfSelection();
        if (group < 0 || group == mSeasonAdapter.getSelected()) return;
        mSeasonAdapter.setSelected(group);
        applySeasonFilter();
        updateEpisodePage();
    }

    /** 翻页：切到上一页/下一页，分页条与页首位置一起更新。 */
    private void changeEpisodePage(int delta) {
        mEpisodeAdapter.setPage(mEpisodeAdapter.getPage() + delta);
        updateEpisodePage();
        mBinding.episode.scrollToPosition(0);
    }

    /** 分页条只在一页放不下时出现，首末页对应的按钮置灰不可点。 */
    private void updateEpisodePage() {
        int pages = mEpisodeAdapter.getPageCount();
        boolean paged = pages > 1;
        mBinding.episodePage.setVisibility(paged ? View.VISIBLE : View.GONE);
        if (!paged) return;
        mBinding.episodePageText.setText(getString(R.string.play_episode_page, mEpisodeAdapter.getPage() + 1, pages));
        setPageButton(mBinding.episodePagePrev, mEpisodeAdapter.getPage() > 0);
        setPageButton(mBinding.episodePageNext, mEpisodeAdapter.getPage() < pages - 1);
    }

    private void setPageButton(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : 0.35f);
    }

    /** 跳到当前选中集所在页，并在页内滚到该项。 */
    private void scrollEpisodeSelection() {
        int index = mEpisodeAdapter.getPosition();
        mEpisodeAdapter.setPage(mEpisodeAdapter.getPageOf(index));
        updateEpisodePage();
        mBinding.episode.post(() -> mBinding.episode.scrollToPosition(mEpisodeAdapter.getPagePosition(index)));
    }

    private void setQualityVisible(boolean visible) {
        mBinding.qualityText.setVisibility(visible ? View.VISIBLE : View.GONE);
        mBinding.quality.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void onName() {
        String name = mBinding.name.getText().toString();
        Notify.show(getString(R.string.detail_search, name));
        mVod.search(name);
    }

    private void onMore() {
        // 弹窗拿整表：季标签行只管页面上的选集，对话框里用「第N集·第M季」兜底区分
        EpisodeGridDialog.create().reverse(mHistory.isRevSort()).episodes(mEpisodeItems).show(this);
    }

    private void onActor() {
        mBinding.actor.setMaxLines(mBinding.actor.getMaxLines() == 1 ? Integer.MAX_VALUE : 1);
    }

    private void onDirector() {
        mBinding.director.setMaxLines(mBinding.director.getMaxLines() == 1 ? Integer.MAX_VALUE : 1);
    }

    private void onContent() {
        mBinding.content.setMaxLines(mBinding.content.getMaxLines() == 3 ? Integer.MAX_VALUE : 3);
    }

    private void onReverse() {
        mVod.setRevSort(!mHistory.isRevSort());
        mVod.reverseEpisode(false);
    }

    private boolean onChange() {
        mVod.manualSwitchSource();
        return true;
    }

    private boolean onCopy() {
        Util.copy(mBinding.content.getText().toString());
        return true;
    }

    private void onBack() {
        if (portraitPlayer) finish();
        else if (isFullscreen()) exitFullscreen();
        else finish();
    }

    private void onCast() {
        CastDialog.create(player()).history(mHistory).show(this);
    }

    private void onInfo() {
        InfoDialog.create(player()).show(this);
    }

    private void onKeep() {
        Keep keep = Keep.find(getHistoryKey());
        Notify.show(keep != null ? R.string.keep_del : R.string.keep_add);
        if (keep != null) keep.delete();
        else createKeep();
        checkKeepImg();
        RefreshEvent.keep();
    }

    private void checkPlay() {
        setR1Callback();
        if (isPlayingForControls()) onPaused();
        else if (!isWebPlaybackActive() && player().isEmpty()) onRefresh();
        else onPlay();
    }

    private boolean isPlayingForControls() {
        if (isWebPlaybackActive()) return isWebPlaybackPlaying();
        return player().isPlaying() || ((isDiscMenuActive() || (isEnded() && isIsoPlaybackOngoing())) && controller().getPlayWhenReady());
    }

    private void checkNext() {
        checkNext(true);
    }

    private void checkNext(boolean notify) {
        setR1Callback();
        mVod.nextEpisode(notify);
    }

    private void checkPrev() {
        setR1Callback();
        mVod.prevEpisode(true);
    }

    /** 右上角设置按钮：从右侧滑出「播放设置」，与设置页共用同一份内容。 */
    private void onSetting() {
        PlayerSettingDialog.create().inPlayer().listener(this).show(this);
        hideControl();
    }

    /** 播放器内的解码设置继续用解码弹窗，不跳转到设置页。 */
    @Override
    public void onDecode() {
        DecoderSettingDialog.create().show(this);
    }

    /** 预加载属于设置页的全局项，播放器面板里不提供入口。 */
    @Override
    public void onPreload() {
    }

    private void onLock() {
        setLock(!isLock());
        setRequestedOrientation(getLockOrient());
        mInput.setLock(isLock());
        checkLockImg();
        showControl();
    }

    private void onRotate() {
        setR1Callback();
        setRotate(!isRotate());
        setRequestedOrientation(PlaybackOrientation.getRotateOrientation(this));
    }

    private void onTrack(View view) {
        TrackDialog.create().type(Integer.parseInt(view.getTag().toString())).show(this);
        hideControl();
    }

    private void onEdition() {
        EditionDialog.create().player(player()).show(this);
        hideControl();
    }

    private void onChapter() {
        ChapterDialog.create().show(this);
        hideControl();
    }

    private void onDiscMenu(View view) {
        openDiscMenu();
        hideControl();
    }

    private boolean onDiscMenuLong(View view) {
        if (openDiscPopupMenu()) hideControl();
        return true;
    }

    private void onDanmaku() {
        DanmakuDialog.create().show(this);
        hideControl();
    }

    private void onDanmakuShow() {
        DanmakuSetting.putShow(!DanmakuSetting.isShow());
        checkDanmakuImg();
        syncDanmakuEnabled();
    }

    private void onRepeat() {
        player().setRepeatOne(!player().isRepeatOne());
        mBinding.control.action.repeat.setSelected(player().isRepeatOne());
    }

    @Override
    public void onRepeatModeChanged(int repeatMode) {
        mBinding.control.action.repeat.setSelected(player().isRepeatOne());
    }

    private void onScale() {
        if (mInput.isScaled()) mInput.resetScale();
        else setScale((getScale() + 1) % ResUtil.getStringArray(R.array.select_scale).length);
        setR1Callback();
    }

    private void onSpeed() {
        SpeedSettingDialog.create().show(this);
        hideControl();
    }

    private boolean onSpeedLong() {
        PlaybackAction.toggleSpeed(player(), mBinding.widget.message);
        setR1Callback();
        return true;
    }

    private void onReset() {
        onRefresh();
    }

    private void onParse() {
        ParseDialog.create().show(this);
        hideControl();
    }

    private void onReplay() {
        mVod.replay();
    }

    @Override
    protected boolean onRefresh() {
        mVod.refresh();
        return true;
    }

    private boolean onEndingReset() {
        setR1Callback();
        setEndingRemaining(0);
        return true;
    }

    /**
     * 片尾统一按「离结尾还有多久」写入：面板给的是本集时间轴上的绝对位置，
     * 这里换算成剩余时长再落库，换到更长/更短的集时才按同一个片尾时长对齐。
     */
    private void setEndingRemaining(long remainingMs) {
        if (mVod == null) return;
        mVod.setEndingRemaining(remainingMs);
        long duration = player().getDuration();
        long at = remainingMs <= 0 || duration <= 0 ? 0 : Math.max(0, duration - remainingMs);
        String text = endingText(at);
        mBinding.control.action.ending.setContentDescription(getString(R.string.play_ed) + " " + text);
        Notify.show(getString(R.string.play_ed) + " " + text);
    }

    private String endingText(long ending) {
        return ending <= 0 ? getString(R.string.play_trim_unset) : Util.timeMs(ending);
    }

    private boolean onOpeningReset() {
        setR1Callback();
        setOpening(History.AUTO_SKIP);
        return true;
    }

    private void setOpening(long opening) {
        if (mVod == null) return;
        mVod.setOpening(opening);
        String text = openingText(opening);
        mBinding.control.action.opening.setContentDescription(getString(R.string.play_op) + " " + text);
        Notify.show(getString(R.string.play_op) + " " + text);
    }

    private String openingText(long opening) {
        return opening <= 0 ? getString(R.string.play_trim_unset) : Util.timeMs(opening);
    }

    /**
     * 片头 / 片尾按钮：单击看「已设置的提示」，未设置或双击才进设置面板。
     *
     * <p>双击与单击混在一个按钮上，必须交给 {@link GestureDetector} 区分，
     * 否则第二下会被当成「又设一次位置」。</p>
     */
    private void bindTrimGesture(View view, boolean opening) {
        GestureDetector detector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(@NonNull MotionEvent e) {
                onTrimTap(opening, false);
                return true;
            }

            @Override
            public boolean onDoubleTap(@NonNull MotionEvent e) {
                onTrimTap(opening, true);
                return true;
            }

            @Override
            public void onLongPress(@NonNull MotionEvent e) {
                // 长按仍是「清除」：老用户习惯保留，避免只能靠拖回最左端清空。
                if (opening) onOpeningReset();
                else onEndingReset();
            }
        });
        view.setOnTouchListener((v, event) -> {
            detector.onTouchEvent(event);
            return true;
        });
    }

    /** 单击：已设置就报时间，没设置才开面板；双击：无论是否设置都开面板。 */
    private void onTrimTap(boolean opening, boolean fromDouble) {
        setR1Callback();
        long value = 0;
        if (mHistory != null) value = opening ? mHistory.getOpening() : mHistory.endingAt(player().getDuration());
        if (!fromDouble && value > 0) {
            Notify.show(getString(opening ? R.string.play_op_saved : R.string.play_ed_saved, Util.timeMs(value)));
            return;
        }
        showTrimPanel();
    }

    /** 开面板前先暂停：改片头片尾时画面停在原地，才好对着位置拖。 */
    private void showTrimPanel() {
        long duration = player().getDuration();
        if (duration <= 0) {
            Notify.show(getString(R.string.play_trim_no_duration));
            return;
        }
        if (player().isPlaying()) controller().pause();
        long ending = mHistory == null ? 0 : mHistory.endingAt(duration);
        PlayTrimDialog.create()
                .params(duration,
                        mHistory == null ? 0 : mHistory.getOpening(),
                        ending == C.TIME_UNSET ? 0 : ending)
                .listener(this)
                .show(this);
    }

    @Override
    public void onTrimOpening(long positionMs) {
        // 面板把「拖回最左端」当清除，这里换成播放器认的 AUTO_SKIP，避免留下一个 0 秒的自定义片头。
        setOpening(positionMs <= 0 ? History.AUTO_SKIP : positionMs);
    }

    @Override
    public void onTrimEnding(long positionMs) {
        // 面板给的是本集时间轴上的结束点，换成「离结尾还有多久」再存。
        long duration = player().getDuration();
        if (positionMs <= 0 || duration <= 0 || positionMs >= duration) {
            setEndingRemaining(0);
            return;
        }
        setEndingRemaining(duration - positionMs);
    }

    private void onEpisodes() {
        EpisodeListDialog.create().episodes(mEpisodeItems).show(this);
    }

    private void onCache() {
        if (mVod == null || mEpisodeItems.isEmpty()) return;
        Flag flag = mVod.getSelectedFlag();
        String name = getVodName();
        CacheEpisodeDialog.create(getVodKey(), flag, mVod.isBuiltin(), name, getVodPic(), mEpisodeItems, getVodId(), mEpisodeItems.size()).show(this);
        hideControl();
    }

    private void onPlayer() {
        PlayerEngineDialog.show(this);
        hideControl();
    }

    private void onDecoder() {
        DecoderSettingDialog.create().show(this);
        hideControl();
    }

    private boolean onActionTouch(View v, MotionEvent e) {
        setR1Callback();
        return false;
    }

    private void onSwipeRefresh() {
        if (mBinding.progressLayout.isEmpty()) mVod.requestDetail();
        else mVod.refresh();
    }

    private boolean shouldEnterFullscreen(Episode item) {
        boolean enter = !isFullscreen() && item.isSelected();
        if (enter) enterFullscreen();
        return enter;
    }

    private void enterFullscreen() {
        if (isFullscreen()) return;
        if (portraitPlayer) return;
        setFullscreen(true);
        if (isLand() && !player().isPortrait()) setTransition();
        setVideoView(true);
        setRequestedOrientation(PlaybackOrientation.getEnterFullscreenOrientation(player().isPortrait()));
        mBinding.control.heading.setVisibility(View.VISIBLE);
        setRotate(player().isPortrait());
        mInput.resetScale();
        App.post(mR3, 2000);
        hideControl();
    }

    private void exitFullscreen() {
        if (!isFullscreen()) return;
        if (portraitPlayer) return;
        setFullscreen(false);
        mInput.cancelSeekTaps();
        mSeekFeedback.clear();
        if (isLand() && !player().isPortrait()) setTransition();
        setRequestedOrientation(PlaybackOrientation.getExitFullscreenOrientation(isPort()));
        mBinding.episode.postDelayed(this::scrollEpisodeSelection, 100);
        mBinding.control.heading.setVisibility(View.INVISIBLE);
        setVideoView(false);
        mInput.resetScale();
        App.post(mR3, 2000);
        setRotate(false);
        hideControl();
    }

    private void setTransition() {
        ChangeBounds transition = new ChangeBounds();
        transition.setDuration(150);
        ViewGroup parent = (ViewGroup) mBinding.video.getParent();
        TransitionManager.beginDelayedTransition(parent, transition);
    }

    private int getLockOrient() {
        return PlaybackOrientation.getLockOrientation(this, isLock(), isRotate(), isPort() && isAutoRotate());
    }

    private void showProgress() {
        mBinding.progress.getRoot().setVisibility(View.VISIBLE);
        App.post(mR2, 0);
        hideError();
    }

    private void hideProgress() {
        mBinding.progress.getRoot().setVisibility(View.GONE);
        App.removeCallbacks(mR2);
        Traffic.reset();
    }

    private void showError(String text) {
        PlaybackAction.hideSpeedHint(mBinding.widget.message);
        mBinding.widget.error.setVisibility(View.VISIBLE);
        mBinding.widget.error.setText(text);
        hideProgress();
    }

    private void hideError() {
        mBinding.widget.error.setVisibility(View.GONE);
        mBinding.widget.error.setText("");
    }

    private void syncDanmakuEnabled() {
        player().setDanmakuEnabled(DanmakuSetting.isShow());
    }

    private void hideDanmaku() {
        player().setDanmakuEnabled(false);
    }

    private void showControl() {
        if (service() == null || isInPictureInPictureMode()) return;
        if (isDiscMenuActive()) updatePlayControl(isPlayingForControls());
        updateDiscMenuVisibility();
        mBinding.control.danmaku.setVisibility(isLock() || !player().haveDanmaku() ? View.GONE : View.VISIBLE);
        // 设置入口在竖屏详情与全屏播放器里都保留，点击后侧滑出「播放设置」
        mBinding.control.setting.setVisibility(mHistory == null ? View.GONE : View.VISIBLE);
        mBinding.control.right.rotate.setVisibility(isFullscreen() && !isLock() && !portraitPlayer ? View.VISIBLE : View.GONE);
        mBinding.control.keep.setVisibility(mHistory == null || isFullscreen() ? View.GONE : View.VISIBLE);
        mBinding.control.action.getRoot().setVisibility(isFullscreen() ? View.VISIBLE : View.GONE);
        mBinding.control.right.lock.setVisibility(isFullscreen() ? View.VISIBLE : View.GONE);
        mBinding.control.action.parse.setVisibility(isUseParse() ? View.VISIBLE : View.GONE);
        mBinding.control.info.setVisibility(player().isEmpty() ? View.GONE : View.VISIBLE);
        mBinding.control.cast.setVisibility(player().isEmpty() ? View.GONE : View.VISIBLE);
        applyLocalPlaybackControls();
        mBinding.control.center.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.bottom.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.back.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.top.setVisibility(isLock() ? View.GONE : View.VISIBLE);
        mBinding.control.getRoot().setVisibility(View.VISIBLE);
        setR1Callback();
    }

    private void hideControl() {
        mBinding.control.getRoot().setVisibility(View.GONE);
        App.removeCallbacks(mR1);
    }

    /**
     * 本地资源（离线下载 / 本地文件）播放时，隐藏只对在线点播有意义的控制按钮：
     * 缓存、播放核心、刷新、片头、片尾、指令。这些操作要么依赖站点解析（无网必失败），
     * 要么会破坏本地缓存命中，因此在本地回放时一律隐藏。
     */
    private boolean isLocalPlayback() {
        return getIntent().getBooleanExtra("offline", false) || SiteApi.LOCAL.equals(getKey());
    }

    private void applyLocalPlaybackControls() {
        if (!isLocalPlayback()) return;
        mBinding.control.action.cache.setVisibility(View.GONE);
        mBinding.control.action.player.setVisibility(View.GONE);
        mBinding.control.action.reset.setVisibility(View.GONE);
        mBinding.control.action.opening.setVisibility(View.GONE);
        mBinding.control.action.ending.setVisibility(View.GONE);
        mBinding.control.action.commands.setVisibility(View.GONE);
    }

    @Override
    protected void onDiscMenuLongPress() {
        showControl();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (dispatchDiscMenuKey(event)) {
            hideControl();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void dismissDialogs() {
        for (Fragment fragment : getSupportFragmentManager().getFragments()) if (fragment instanceof DialogFragment dialog) dialog.dismiss();
    }

    private void setTraffic() {
        Traffic.setSpeed(mBinding.progress.traffic);
        App.post(mR2, 1000);
    }

    private void setOrient() {
        if (portraitPlayer) return;
        // 锁定后不再跟随重力/自动旋转，否则进场 2s 后的这次兜底会把锁定方向覆盖掉
        if (isLock()) return;
        if (isPort() && isAutoRotate()) setRequestedOrientation(PlaybackOrientation.getPortAutoRotateOrientation());
        if (isLand() && isAutoRotate()) setRequestedOrientation(PlaybackOrientation.getLandAutoRotateOrientation());
    }

    private void setR1Callback() {
        if (isScrubbing()) return;
        App.post(mR1, Constant.INTERVAL_HIDE);
    }

    @Override
    protected void onScrubbingChanged(boolean scrubbing) {
        if (scrubbing) App.removeCallbacks(mR1);
        else if (isVisible(mBinding.control.getRoot())) setR1Callback();
    }

    private void setArtwork(String url) {
        mHistory.setVodPic(url);
        setArtwork();
    }

    private void setArtwork() {
        ImgUtil.load(this, mHistory.getVodPic(), mArtworkTarget);
    }

    private final CustomTarget<Drawable> mArtworkTarget = new CustomTarget<>() {
        @Override
        public void onResourceReady(@NonNull Drawable resource, @Nullable Transition<? super Drawable> transition) {
            mBinding.player.setDefaultArtwork(resource);
        }

        @Override
        public void onLoadFailed(@Nullable Drawable errorDrawable) {
            mBinding.player.setDefaultArtwork(errorDrawable);
        }

        @Override
        public void onLoadCleared(@Nullable Drawable placeholder) {
            mBinding.player.setDefaultArtwork(null);
        }
    };

    private void saveHistory(boolean exit) {
        if (!isWebPlaybackActive() && !isPlaybackCurrent()) return;
        long position = getActivePlaybackPosition();
        long duration = getActivePlaybackDuration();
        applyOfflineIdentity(mHistory);
        if (mVod != null) mVod.saveHistory(exit, System.currentTimeMillis(), position, duration);
    }

    private void checkControl() {
        if (isVisible(mBinding.control.getRoot())) showControl();
    }

    private void checkKeepImg() {
        setStateIcon(mBinding.control.keep, R.attr.theme_icon_keep, Keep.find(getHistoryKey()) != null);
    }

    private void checkLockImg() {
        setStateIcon(mBinding.control.right.lock, R.attr.theme_icon_lock, isLock());
    }

    private void checkDanmakuImg() {
        setStateIcon(mBinding.control.danmaku, R.attr.theme_icon_chat, DanmakuSetting.isShow());
    }

    /**
     * 状态型图标（收藏 / 锁屏 / 弹幕）：图形始终取当前风格的那一个，
     * 开 / 关只差不透明度——避免为每个状态再各出一套图，也不会破坏同一套线条语言。
     */
    private void setStateIcon(android.widget.ImageView view, int attr, boolean on) {
        int icon = ThemeStyle.drawable(this, attr);
        if (icon != 0) view.setImageResource(icon);
        view.setImageAlpha(on ? 255 : 120);
    }

    private void createKeep() {
        Keep keep = new Keep();
        keep.setKey(getHistoryKey());
        keep.setCid(VodConfig.getCid());
        keep.setVodPic(mHistory.getVodPic());
        keep.setVodName(mHistory.getVodName());
        keep.setSiteName(getSite().getName());
        keep.setCreateTime(System.currentTimeMillis());
        keep.save();
    }

    private void updateKeep() {
        Keep keep = Keep.find(getHistoryKey());
        if (keep != null) {
            keep.setVodName(mHistory.getVodName());
            keep.setVodPic(mHistory.getVodPic());
            keep.save();
        }
    }

    private final PlaybackService.NavigationCallback mNavigationCallback = new PlaybackService.NavigationCallback() {

        @Override
        public Boolean isKept() {
            return mHistory == null ? null : Keep.find(getHistoryKey()) != null;
        }

        @Override
        public boolean onKeep() {
            if (mHistory == null) return false;
            VideoActivity.this.onKeep();
            return true;
        }

        @Override
        public void onSaveProgress() {
            saveHistory(true);
        }

        @Override
        public boolean onPush(String url) {
            if (isFinishing() || isDestroyed()) return false;
            mVod.redirectPush(url);
            return true;
        }

        @Override
        public boolean isExternalPlaybackActive() {
            return isWebPlaybackActive();
        }

        @Override
        public void onPlay() {
            VideoActivity.this.onPlay();
        }

        @Override
        public void onPause() {
            VideoActivity.this.onPaused();
        }

        @Override
        public void onNext() {
            checkNext();
        }

        @Override
        public void onPrev() {
            checkPrev();
        }

        @Override
        public void onStop() {
            finish();
        }

        @Override
        public void onReplay() {
            VideoActivity.this.onReplay();
        }

        @Override
        public void onAudio() {
            Util.moveToBackground(VideoActivity.this);
            setAudioOnly(true);
        }
    };

    @Override
    protected String getPlaybackKey() {
        return getHistoryKey();
    }

    @Override
    protected void onPrepare() {
        checkControl();
    }

    @Override
    protected void onDecodeChanged() {
    }

    @Override
    protected void onTracksChanged() {
        setTrackVisible();
        updatePiPAutoEnter();
    }

    @Override
    protected void onMediaOptionsChanged() {
        setMediaOptionVisible();
    }

    @Override
    protected void onError(String msg) {
        mVod.playbackError(msg);
    }

    @Override
    protected void onReclaim() {
        mVod.refresh();
    }

    private void updateDiscMenuVisibility() {
        mBinding.control.action.discMenu.setVisibility(hasDiscMenu() ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStateChanged(int state) {
        switch (state) {
            case Player.STATE_BUFFERING:
                if (isDiscMenuTransition()) hideProgress();
                else showProgress();
                mClock.setCallback(null);
                break;
            case Player.STATE_READY:
                hideProgress();
                checkControl();
                player().reset();
                mClock.setCallback(this);
                break;
            case Player.STATE_ENDED:
                hideProgress();
                mClock.setCallback(null);
                if (isWebPlaybackActive()) onPlaybackEnded();
                break;
        }
        updatePiPAutoEnter();
    }

    @Override
    protected void onPreloadError(Object tag) {
        if (tag instanceof VodPlayRequest request) mVod.onPreloadError(request);
    }

    @Override
    protected void onPreloadTransition(Object tag, long oldPositionMs, long oldDurationMs) {
        if (tag instanceof VodPlayRequest request) mVod.onPreloadTransition(request, oldPositionMs, oldDurationMs);
    }

    @Override
    protected void onPlaybackEnded() {
        if (ExternalPlayback.returnsResult(getIntent())) {
            externalPlaybackCompleted = true;
            finish();
            return;
        }
        setR1Callback();
        mVod.playbackEnded();
        updatePlayControl(false);
    }

    @Override
    public void finish() {
        if (ExternalPlayback.returnsResult(getIntent())) ExternalPlayback.setResult(this, externalPlaybackCompleted ? getActivePlaybackDuration() : getActivePlaybackPosition(), externalPlaybackCompleted);
        super.finish();
    }

    @Override
    protected void onPlayingChanged(boolean isPlaying) {
        mVod.onPlayingChanged(isPlaying && isPlayerPlaying());
        boolean playingForControls = isPlaying || (!isWebPlaybackActive() && (isDiscMenuActive() || (isEnded() && isIsoPlaybackOngoing())) && controller().getPlayWhenReady());
        if (playingForControls || isPaused() || isWebPlaybackActive()) updatePlayControl(playingForControls);
    }

    @Override
    public void onPositionDiscontinuity(Player.PositionInfo oldPosition, Player.PositionInfo newPosition, int reason) {
        if (isPlaybackCurrent() && oldPosition.mediaItemIndex == newPosition.mediaItemIndex && (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT)) mVod.onPlaybackSeek();
    }

    private void updatePlayControl(boolean isPlaying) {
        mBinding.control.play.setImageResource(isPlaying ? androidx.media3.ui.R.drawable.exo_icon_pause : androidx.media3.ui.R.drawable.exo_icon_play);
        mPiP.update(this, isPlaying);
    }

    @Override
    protected void onSizeChanged(VideoSize size) {
        changeHeight(size);
        checkOrientation(size);
        updatePiPAutoEnter();
    }

    @Override
    public void onTimeChanged(long time) {
        if (!canTrackPlaybackProgress()) return;
        long position = getPlayerPosition();
        long duration = getPlayerDuration();
        if (position < 0) return;
        mVod.onTimeChanged(time, position, duration);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onCastEvent(CastEvent event) {
        if (isRedirect()) return;
        ReceiveDialog.create().event(event).show(this);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshEvent(RefreshEvent event) {
        if (isRedirect()) return;
        if (event.getType() == RefreshEvent.Type.DETAIL) mVod.requestDetail();
        else if (event.getType() == RefreshEvent.Type.PLAYER) mVod.refresh();
        else if (event.getType() == RefreshEvent.Type.KEEP) checkKeepImg();
        else if (event.getType() == RefreshEvent.Type.SUBTITLE) player().setSub(Sub.from(event.getPath()));
        else if (event.getType() == RefreshEvent.Type.DANMAKU) player().setDanmaku(Danmaku.from(event.getPath()));
    }

    @Override
    protected long startPositionMs() {
        return mVod == null ? C.TIME_UNSET : mVod.startPositionMs();
    }

    private void checkOrientation(VideoSize size) {
        if (portraitPlayer) return;
        // 锁定期间不允许任何"自动适配"改方向，否则一次视频尺寸回调就会把锁定的横屏拽回竖屏
        if (isLock()) return;
        if (isFullscreen() && !isRotate() && size.height > size.width) {
            setRequestedOrientation(PlaybackOrientation.getPortraitVideoSizeOrientation());
            setRotate(true);
        } else if (isFullscreen() && isRotate() && size.width > size.height) {
            setRequestedOrientation(PlaybackOrientation.getLandscapeVideoSizeOrientation());
            setRotate(false);
        }
    }

    private void changeHeight(VideoSize size) {
        if (portraitPlayer) return;
        if (isLand() || isFullscreen() || isInPictureInPictureMode()) return;
        int videoWidth = size.width;
        int videoHeight = size.height;
        if (videoWidth == 0 || videoHeight == 0) return;
        int screenWidth = ResUtil.getScreenWidth();
        int screenHeight = ResUtil.getScreenHeight();
        int viewWidth = Math.min(screenWidth, screenHeight);
        int minHeight = ResUtil.dp2px(150);
        int maxHeight = Math.max(screenWidth, screenHeight) / 2;
        float aspectRatio = (videoWidth * size.pixelWidthHeightRatio) / videoHeight;
        int calculated = (int) (viewWidth / aspectRatio);
        int finalHeight = Math.clamp(calculated, minHeight, Math.max(minHeight, maxHeight));
        if (mAnimator.isRunning()) mAnimator.cancel();
        if (finalHeight == mFrameParams.height) return;
        mAnimator.setIntValues(mFrameParams.height, finalHeight);
        mAnimator.setDuration(300);
        mAnimator.start();
    }

    @Override
    protected boolean supportsWebSeek() {
        return true;
    }

    @Override
    protected void onWebProgressChanged(boolean visible) {
        if (visible) showProgress();
        else hideProgress();
    }

    @Override
    protected void onWebPlaybackChanged(boolean active) {
        PlaybackAction.setWebPlaybackMode(active, mBinding.control.action.player, mBinding.control.action.decoder, mBinding.control.action.reset, mBinding.control.action.replay, mBinding.control.action.repeat, mBinding.control.action.speed, mBinding.control.action.scale, mBinding.control.action.text, mBinding.control.action.audio, mBinding.control.action.video, mBinding.control.action.danmaku, mBinding.control.action.edition, mBinding.control.action.chapter, mBinding.control.action.opening, mBinding.control.action.ending);
        if (!active) {
                setTrackVisible();
            setMediaOptionVisible();
            mBinding.control.action.danmaku.setVisibility(DanmakuSetting.isLoad() ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    protected void onWebFullscreenChanged(boolean fullscreen) {
        if (fullscreen) {
            webFullscreen = !isFullscreen();
            if (webFullscreen) enterFullscreen();
        } else if (webFullscreen) {
            webFullscreen = false;
            if (isFullscreen()) exitFullscreen();
        }
    }

    private void setTrackVisible() {
        if (isWebPlaybackActive()) return;
        PlaybackAction.setTracks(player(), mBinding.control.action.text, mBinding.control.action.audio, mBinding.control.action.video);
    }

    private void setMediaOptionVisible() {
        if (isWebPlaybackActive()) return;
        PlaybackAction.setMediaOptions(player(), mBinding.control.action.edition, mBinding.control.action.chapter);
    }

    private void onPaused() {
        if (pauseWebPlayback()) return;
        controller().pause();
        if (isDiscMenuActive() || (isEnded() && isIsoPlaybackOngoing())) updatePlayControl(isPlayingForControls());
    }

    private void onPlay() {
        if (resumeWebPlayback()) return;
        if (mHistory != null && isEnded() && !isDiscMenuActive() && !isIsoPlaybackOngoing()) controller().seekTo(mVod.openingPositionMs());
        if (!player().isEmpty() && isIdle()) controller().prepare();
        if (isEnded() && isIsoPlaybackOngoing()) controller().setPlayWhenReady(true);
        else controller().play();
        if (isDiscMenuActive() || (isEnded() && isIsoPlaybackOngoing())) updatePlayControl(isPlayingForControls());
    }

    private boolean isFullscreen() {
        return fullscreen;
    }

    private void onFullscreenToggle() {
        if (portraitPlayer) togglePortraitLandscape();
        else if (isFullscreen()) exitFullscreen();
        else enterFullscreen();
    }

    /**
     * 竖屏沉浸播放下的全屏切换：在「竖屏沉浸（锁竖屏、铺满）」与「横屏全屏」之间切换。
     * 两者都保持 fullscreen=true 以复用得分栏与高度保护；仅切换方向、旋转与芯片视图。
     * 不退出沉浸模式，返回键依旧直接结束页面。
     */
    private void togglePortraitLandscape() {
        portraitLandscape = !portraitLandscape;
        if (portraitLandscape) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            setRotate(false);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        }
        mBinding.control.right.rotate.setVisibility(View.GONE);
        mInput.resetScale();
        showControl();
    }

    private void setFullscreen(boolean fullscreen) {
        Util.toggleFullscreen(this, this.fullscreen = fullscreen);
        mBinding.control.fullscreen.setImageResource(fullscreen ? R.drawable.ic_control_fullscreen_exit : R.drawable.ic_control_fullscreen);
        mBinding.control.fullscreen.setContentDescription(getString(fullscreen ? R.string.play_fullscreen_exit : R.string.play_fullscreen));
        int fullscreenIcon = ThemeStyle.drawable(this, R.attr.theme_icon_fullscreen);
        if (fullscreenIcon != 0) mBinding.control.fullscreen.setImageResource(fullscreenIcon);
    }

    public boolean isUseParse() {
        return useParse;
    }

    public void setUseParse(boolean useParse) {
        this.useParse = useParse;
    }

    public boolean isRotate() {
        return rotate;
    }

    public void setRotate(boolean rotate) {
        this.rotate = rotate;
        if (fullscreen && !rotate) setPadding(mBinding.control.getRoot());
        else noPadding(mBinding.control.getRoot());
    }

    private void notifyItemChanged(RecyclerView view, RecyclerView.Adapter<?> adapter) {
        view.post(() -> adapter.notifyItemRangeChanged(0, adapter.getItemCount()));
    }

    private void scrollToPosition(RecyclerView view, int position) {
        view.post(() -> view.scrollToPosition(position));
    }

    @Override
    public void onCasted() {
        player().stop();
    }

    @Override
    public void onParse(Parse item) {
        mVod.selectParse(item);
    }

    @Override
    public boolean onSpeedPressStart() {
        if (!player().isPlaying()) return false;
        return PlaybackAction.startSpeedPress(player(), mBinding.widget.message);
    }

    @Override
    public void onSpeedPressEnd() {
        PlaybackAction.endSpeedPress(player(), mBinding.widget.message);
    }

    @Override
    public void onBright(int progress) {
        mBinding.widget.bright.setVisibility(View.VISIBLE);
        mBinding.widget.brightProgress.setProgress(progress);
        if (progress < 35) mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_low);
        else if (progress < 70) mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_medium);
        else mBinding.widget.brightIcon.setImageResource(R.drawable.ic_widget_bright_high);
    }

    @Override
    public void onVolume(int progress) {
        mBinding.widget.volume.setVisibility(View.VISIBLE);
        mBinding.widget.volumeProgress.setProgress(progress);
        if (progress < 35) mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_low);
        else if (progress < 70) mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_medium);
        else mBinding.widget.volumeIcon.setImageResource(R.drawable.ic_widget_volume_high);
    }

    @Override
    public boolean isScaleEnabled() {
        return isFullscreen() && !isInPictureInPictureMode();
    }

    @Override
    public void onPinchScale(float scaleX, float scaleY) {
        if (!mScaleFeedback.isActive()) PlaybackAction.hideSpeedHint(mBinding.widget.message);
        mScaleFeedback.show(scaleX, scaleY);
    }

    @Override
    public void onPinchScaleEnd() {
        mScaleFeedback.hide();
    }

    @Override
    public void onFlingUp() {
        if (mEpisodeAdapter.getTotalCount() == 1) onRefresh();
        else mVod.nextEpisode(true);
    }

    @Override
    public void onFlingDown() {
        if (mEpisodeAdapter.getTotalCount() == 1) onRefresh();
        else mVod.prevEpisode(true);
    }

    @Override
    public void onSeeking(long time) {
        mBinding.widget.statusIcon.setImageResource(time > 0 ? R.drawable.ic_widget_forward : R.drawable.ic_widget_rewind);
        mBinding.widget.time.setText(player().getPositionTime(time));
        mBinding.widget.seek.setVisibility(View.VISIBLE);
        hideProgress();
    }

    @Override
    public void onSeekEnd(long time) {
        seekTo(time);
    }

    @Override
    public void onSingleTap() {
        if (isVisible(mBinding.control.getRoot())) hideControl();
        else showControl();
    }

    @Override
    public void onDoubleTap() {
        if (isLock()) return;
        if (!isFullscreen()) {
            enterFullscreen();
        } else if (isPlayingForControls()) {
            showControl();
            onPaused();
        } else {
            hideControl();
            onPlay();
        }
    }

    @Override
    public boolean isSeekTapArea(float x) {
        return isFullscreen() && !isLock() && mSeekFeedback.directionAt(x) != 0;
    }

    @Override
    public boolean onSeekTap(float x) {
        if (!isSeekTapArea(x) || !canTrackActivePlaybackProgress() || isDiscMenuActive()) return false;
        hideControl();
        long delta = mSeekFeedback.show(x);
        seekTo(delta);
        return true;
    }

    @Override
    public void onTouchEnd() {
        mBinding.widget.seek.setVisibility(View.GONE);
        mBinding.widget.bright.setVisibility(View.GONE);
        mBinding.widget.volume.setVisibility(View.GONE);
        PlaybackAction.hideSpeedHint(mBinding.widget.message);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && requestCode == 1001) PlaybackIntent.onExternalResult(data, service()::dispatchNext, controller()::seekTo);
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (isRedirect()) return;
        // 先按当前设置与播放状态同步一次自动进入开关，避免设置刚改过还在用旧值
        updatePiPAutoEnter();
        if (service() == null) return;
        // Android 12+ 已把自动进入交给系统，这里再调一次会打断系统转场
        if (mPiP.isAutoEnter()) return;
        if (hasWebMediaTarget()) mPiP.enter(this, getWebVideoWidth(), getWebVideoHeight());
        else if (!isWebPlaybackActive() && !isAudioOnly() && !isIdle()) mPiP.enter(this, player().getVideoWidth(), player().getVideoHeight());
    }

    /**
     * 媒体就绪时打开系统级「离开自动进入画中画」（Android 12+）。这样进入与否不取决于
     * onUserLeaveHint 那一帧读到的轨道/尺寸状态，离开途中切集、缓冲中离开都不会整次丢掉。
     */
    private void updatePiPAutoEnter() {
        if (mPiP == null) return;
        if (PiP.noPiP() || isInPictureInPictureMode()) {
            mPiP.setAutoEnter(this, false);
            return;
        }
        boolean ready = service() != null && !isAudioOnly() && !isIdle() && !isWebPlaybackActive();
        mPiP.setAutoEnter(this, ready && PlayerSetting.isBackgroundPiP());
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPictureInPictureMode, @NonNull Configuration newConfig) {
        super.onPictureInPictureModeChanged(inPictureInPictureMode, newConfig);
        if (!isBindingOwner()) return;
        if (inPictureInPictureMode) onEnterPictureInPicture();
        else onExitPictureInPicture();
    }

    private void onEnterPictureInPicture() {
        mPiP.setAutoEnter(this, false);
        if (!isFullscreen()) setVideoView(true);
        dismissDialogs();
        hideControl();
        hideDanmaku();
    }

    private void onExitPictureInPicture() {
        if (!isFullscreen()) setVideoView(false);
        syncDanmakuEnabled();
        if (isStop()) {
            finish();
            return;
        }
        // 锁定里的方向请求会打断画中画转场，所以不在离开时解锁；回到播放页再解锁，恢复重力跟随
        if (isLock()) App.post(this::onLock, 200);
        updatePiPAutoEnter();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (isWebPlaybackActive()) return;
        if (portraitPlayer) return;
        if (isAutoRotate() && isPort() && newConfig.orientation == Configuration.ORIENTATION_PORTRAIT && !isRotate() && !isLock()) exitFullscreen();
        if (isAutoRotate() && isPort() && newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE && !isLock()) enterFullscreen();
        if (isFullscreen()) Util.hideSystemUI(this);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (isFullscreen() && hasFocus && !Util.isFullscreen(this)) Util.hideSystemUI(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        mClock.stop().start();
        setAudioOnly(false);
        setStop(false);
        updatePiPAutoEnter();
    }

    @Override
    protected void onStop() {
        super.onStop();
        mInput.cancelSeekTaps();
        mSeekFeedback.clear();
        saveHistory(false);
        if (PlayerSetting.isBackgroundOff()) mClock.stop();
        if (!isAudioOnly()) setStop(true);
    }

    @Override
    protected void onBackInvoked() {
        if (handleWebViewNavigation()) {
            return;
        } else if (portraitPlayer) {
            finish();
        } else if (isVisible(mBinding.control.getRoot())) {
            hideControl();
        } else if (handleDiscMenuBack()) {
            return;
        } else if (isFullscreen() && !isLock()) {
            exitFullscreen();
        } else if (!isLock()) {
            mViewModel.stopSearch();
            if (isTaskRoot()) startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            super.onBackInvoked();
        }
    }

    @Override
    protected void onDestroy() {
        mClock.release();
        saveHistory(true);
        Timer.get().reset();
        if (isBindingOwner()) DanmakuApi.cancel();
        RefreshEvent.keep();
        App.removeCallbacks(mR1, mR2, mR3, mR4);
        super.onDestroy();
    }
}
