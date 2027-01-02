package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityCacheManageBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.ui.adapter.CacheManageAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.dialog.CompletedEpisodeDialog;
import com.fongmi.android.tv.ui.dialog.DownloadManageDialog;
import com.fongmi.android.tv.ui.dialog.DownloadSettingDialog;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 下载管理页：标签页切换「已下载 / 下载中」，按「站点源 + 剧名」聚合下载项。 */
@UnstableApi
public class CacheManageActivity extends BaseActivity implements CacheManageAdapter.Listener {

    /** 删除缓存要清 media3 缓存分片，串行放到后台线程做，避免卡住界面。 */
    private static final ExecutorService DELETE_EXECUTOR = Executors.newSingleThreadExecutor();

    private ActivityCacheManageBinding mBinding;
    private CacheManageAdapter mAdapter;
    /** 「下载中」标签：队列数量气泡挂在它自带的 BadgeDrawable 上（帧布局浮在标题右上角，不占标题宽度）。 */
    private TabLayout.Tab tabOngoing;
    /** 气泡配色只配一次，刷新是每秒一次，不必反复取主题色。 */
    private boolean badgeStyled;
    private boolean showCompleted = true;
    /** 总速率采样：上一次采样的字节数与时间点。 */
    private long sampleBytes = -1;
    private long sampleTime;
    private long totalSpeed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private final DownloadManager.Listener listener = new DownloadManager.Listener() {
        @Override
        public void onDownloadChanged(DownloadManager manager, Download download, Exception error) {
            runOnUiThread(CacheManageActivity.this::refresh);
        }

        @Override
        public void onDownloadRemoved(DownloadManager manager, Download download) {
            runOnUiThread(CacheManageActivity.this::refresh);
        }
    };

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, CacheManageActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityCacheManageBinding.inflate(getLayoutInflater());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        setSupportActionBar(mBinding.toolbar);
        mBinding.recycler.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new CacheManageAdapter(this);
        mBinding.recycler.setAdapter(mAdapter);
        mBinding.tabs.addTab(mBinding.tabs.newTab().setText(R.string.download_tab_completed));
        // 标签回到默认的纯文本：TabLayout 自己把标题居中，气泡是浮在上面的 badge，不参与标题宽度计算。
        tabOngoing = mBinding.tabs.newTab().setText(R.string.download_tab_ongoing);
        mBinding.tabs.addTab(tabOngoing);
        mBinding.tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showCompleted = tab.getPosition() == 0;
                refresh();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
        mBinding.clearAll.setOnClickListener(v -> confirmClearAll());
        refresh();
    }

    /**
     * 「下载中」标签的队列数量气泡：按未完成（下载中 / 排队 / 暂停）任务累计，没有队列就隐藏。
     *
     * <p>气泡用 TabLayout 自带的 BadgeDrawable：它由帧布局浮在标签右上角，标题仍按标签居中，
     * 不会被数字撑偏；数字超过两位时由 Material 自己截断显示。</p>
     */
    private void updateBadge(List<VodDownload.Group> groups) {
        if (tabOngoing == null) return;
        int count = 0;
        for (VodDownload.Group group : groups) count += group.ongoingCount();
        if (count <= 0) {
            // 没有队列时连气泡都不建，只把已有的收起来，避免每秒新建对象。
            if (tabOngoing.getBadge() != null) tabOngoing.getBadge().setVisible(false);
            return;
        }
        BadgeDrawable badge = tabOngoing.getOrCreateBadge();
        if (!badgeStyled) {
            // 配色与位置只设一次：这是每秒都在跑的刷新，不必反复走主题取色。
            badge.setBackgroundColor(MaterialColors.getColor(mBinding.tabs, R.attr.palette_accent));
            badge.setBadgeTextColor(Color.WHITE);
            badge.setMaxCharacterCount(2);
            // 气泡锚在标签文字的右上角（TabLayout 就是这么摆的），默认位置压着标题：
            // Material 的水平偏移是「正值向左、负值向右」，所以往右挪要给负数。
            badge.setBadgeGravity(BadgeDrawable.TOP_END);
            badge.setHorizontalOffset(-ResUtil.dp2px(6));
            badgeStyled = true;
        }
        badge.setNumber(count);
        badge.setVisible(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        VodDownload.get().addListener(listener);
        refresh();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        VodDownload.get().removeListener(listener);
        super.onPause();
    }

    private void refresh() {
        // 删除/清空进行中不刷新：这会儿列表和索引正被后台改动，重读只会带来无谓的卡顿。
        if (isLoading()) return;
        List<Download> downloads = VodDownload.get().getAllLive();
        List<VodDownload.Group> groups = VodDownload.group(downloads);
        mAdapter.setGroups(groups, showCompleted, sampleSpeed(downloads), activeCount(downloads));
        updateBadge(groups);
        mBinding.empty.setVisibility(mAdapter.isEmpty() ? View.VISIBLE : View.GONE);
        updateSize();
    }

    private boolean isLoading() {
        return mBinding != null && mBinding.loading.getVisibility() == View.VISIBLE;
    }

    /**
     * 带遮罩执行耗时的删除/清空：先挂遮罩挡住触摸（下一帧再干活，保证遮罩先画出来），
     * 再交给后台线程跑 media3 的移除，完成后回主线程撤遮罩并刷新。
     */
    private void runLocked(int messageRes, Runnable work) {
        mBinding.loadingText.setText(messageRes);
        mBinding.loading.setVisibility(View.VISIBLE);
        mBinding.getRoot().post(() -> DELETE_EXECUTOR.execute(() -> {
            try {
                work.run();
            } finally {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    mBinding.loading.setVisibility(View.GONE);
                    refresh();
                });
            }
        }));
    }

    /**
     * 全部队列合计的实时速率。DownloadManager 只在状态变化时给回调，进度帧并不均匀，
     * 所以按自己的采样间隔算字节增量；间隔太短（<400ms）直接沿用上一次的结果，避免抖动。
     */
    private long sampleSpeed(List<Download> downloads) {
        long bytes = 0;
        for (Download item : downloads) if (item.state == Download.STATE_DOWNLOADING) bytes += Math.max(0, item.getBytesDownloaded());
        long now = System.currentTimeMillis();
        if (sampleBytes < 0) {
            sampleBytes = bytes;
            sampleTime = now;
            return 0;
        }
        long elapsed = now - sampleTime;
        if (elapsed < 400) return totalSpeed;
        if (elapsed > 0) totalSpeed = Math.max(0, (bytes - sampleBytes) * 1000L / elapsed);
        sampleBytes = bytes;
        sampleTime = now;
        return totalSpeed;
    }

    private int activeCount(List<Download> downloads) {
        int count = 0;
        for (Download item : downloads) if (item.state == Download.STATE_DOWNLOADING) count++;
        return count;
    }

    private void updateSize() {
        String used = FileUtil.byteCountToDisplaySize(VodDownload.get().occupiedBytes());
        String free = FileUtil.byteCountToDisplaySize(availableBytes());
        mBinding.sizeText.setText(getString(R.string.download_storage, used, free));
    }

    private long availableBytes() {
        try {
            StatFs stat = new StatFs(getFilesDir().getPath());
            return stat.getAvailableBytes();
        } catch (Exception e) {
            return 0;
        }
    }

    private void confirmClearAll() {
        new MaterialAlertDialogBuilder(this)
                .setMessage(R.string.cache_clear_confirm)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) ->
                        runLocked(R.string.download_clearing, () -> VodDownload.get().removeAll())).show();
    }

    @Override
    public void onManage(VodDownload.Group group) {
        DownloadManageDialog.create(group).show(this);
    }

    @Override
    public void onView(VodDownload.Group group) {
        CompletedEpisodeDialog.create(group).show(this);
    }

    @Override
    public void onDeleteGroup(VodDownload.Group group) {
        String name = group.title.isEmpty() ? getString(R.string.download_episodes_total, group.episodeTotal()) : group.title;
        new MaterialAlertDialogBuilder(this)
                .setMessage(getString(R.string.download_delete_one_confirm, name))
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    List<Download> snapshot = new ArrayList<>(group.items);
                    runLocked(R.string.download_deleting, () -> {
                        List<String> removed = new ArrayList<>();
                        for (Download item : snapshot) {
                            // 未完成的队列任务也要一起删：removeDownload 会先取消再移除，
                            // 否则确认删除后这些任务仍在后台跑，列表里也继续挂着。
                            removed.add(item.request.id);
                            VodDownload.get().remove(item.request.id);
                        }
                        // 缓存删干净了，最近观看里那条也一起清掉
                        VodDownload.clearHistoryIfEmpty(group, removed);
                    });
                }).show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_cache_manage, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        if (item.getItemId() == R.id.action_setting) {
            DownloadSettingDialog.show(this);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
