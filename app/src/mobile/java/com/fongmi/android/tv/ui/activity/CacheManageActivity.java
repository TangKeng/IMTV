package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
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
        mBinding.tabs.addTab(mBinding.tabs.newTab().setText(R.string.download_tab_ongoing));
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
        mAdapter.setGroups(VodDownload.group(downloads), showCompleted, sampleSpeed(downloads), activeCount(downloads));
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
                            if (item.state != Download.STATE_COMPLETED) continue;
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
