package com.fongmi.android.tv.ui.dialog;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.DialogDownloadManageBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.download.VodDownloadResolver;
import com.fongmi.android.tv.ui.activity.VideoActivity;
import com.fongmi.android.tv.utils.EpisodeLabel;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 下载项的「我的下载」管理弹窗：以队列形式展示每集进度、速率，并支持暂停/继续与删除。 */
@UnstableApi
public class DownloadManageDialog extends BaseBottomSheetDialog {

    /** 删除队列任务要清 media3 缓存分片，串行放到后台线程做，期间用遮罩锁住界面。 */
    private static final ExecutorService DELETE_EXECUTOR = Executors.newSingleThreadExecutor();

    private DialogDownloadManageBinding binding;
    private VodDownload.Group group;
    private Adapter adapter;
    private boolean editing;
    /** 仅已完成模式：已下载页「查看」入口，只看完成项，不提供暂停/继续下载等未完成操作。 */
    private boolean completedOnly;
    private final Set<String> selected = new HashSet<>();
    /** 本剧里短名撞车的集标签（国语第1集 / 粤语第1集），命中时补「·国语」这类后缀。 */
    private Set<String> episodeDuplicates = Collections.emptySet();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (binding != null && isAdded()) refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private final DownloadManager.Listener listener = new DownloadManager.Listener() {
        @Override
        public void onDownloadChanged(DownloadManager manager, Download download, Exception error) {
            postRefresh();
        }

        @Override
        public void onDownloadRemoved(DownloadManager manager, Download download) {
            postRefresh();
        }
    };

    /** 下载回调来自后台线程：统一转到主线程，弹窗已经不在前台时直接丢掉，别在回调里碰 Activity。 */
    private void postRefresh() {
        if (binding == null) return;
        handler.post(() -> {
            if (binding != null && isAdded()) refresh();
        });
    }

    public static DownloadManageDialog create(VodDownload.Group group) {
        DownloadManageDialog dialog = new DownloadManageDialog();
        dialog.group = group;
        return dialog;
    }

    /** 仅显示已完成下载的查看模式。 */
    public static DownloadManageDialog createCompleted(VodDownload.Group group) {
        DownloadManageDialog dialog = new DownloadManageDialog();
        dialog.group = group;
        dialog.completedOnly = true;
        return dialog;
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), "download_manage");
    }

    @Override
    protected int getMaxHeight() {
        return (int) (ResUtil.getScreenHeight() * 0.9f);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogDownloadManageBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        binding.recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new Adapter();
        binding.recycler.setAdapter(adapter);
        String name = group.title.isEmpty() ? getString(R.string.download_episodes_total, group.episodeTotal()) : group.title;
        binding.name.setText(name);
        ImgUtil.load(name, group.pic, binding.image);
        binding.stats.setText(getString(R.string.download_episodes_total, group.episodeTotal()) + "  |  "
                + getString(R.string.download_episodes_done, group.doneCount()));
        binding.delete.setVisibility(View.GONE);
        binding.bulkToggle.setVisibility(View.GONE);
        if (completedOnly) {
            binding.title.setText(R.string.download_tab_completed);
            binding.edit.setVisibility(View.GONE);
            binding.continueDownload.setVisibility(View.GONE);
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        VodDownload.get().addListener(listener);
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000);
    }

    @Override
    public void onStop() {
        handler.removeCallbacks(ticker);
        VodDownload.get().removeListener(listener);
        super.onStop();
    }

    @Override
    protected void initEvent() {
        binding.back.setOnClickListener(v -> dismiss());
        binding.watch.setOnClickListener(v -> watch());
        binding.edit.setOnClickListener(v -> toggleEdit());
        binding.delete.setOnClickListener(v -> confirmDeleteSelected());
        binding.continueDownload.setOnClickListener(v -> continueDownload());
        binding.bulkToggle.setOnClickListener(v -> toggleBulk());
    }

    private void watch() {
        if (group.vodId.isEmpty()) {
            Notify.show(getString(R.string.download_no_source));
            return;
        }
        dismiss();
        VideoActivity.start(requireActivity(), group.siteKey, group.vodId, group.title, group.pic);
    }

    /**
     * 编辑态：行内的暂停 / 删除、以及「继续下载」都让位给批量操作，
     * 否则一手点多集选中、一手又点出单集暂停，很容易误触。
     */
    private void toggleEdit() {
        editing = !editing;
        selected.clear();
        binding.edit.setText(editing ? R.string.download_done : R.string.download_edit);
        binding.delete.setVisibility(editing ? View.VISIBLE : View.GONE);
        // 剧名区右侧那一个动作位：编辑态换成「全部开始/全部暂停」，普通态还原「继续下载」。
        binding.bulkToggle.setVisibility(editing ? View.VISIBLE : View.GONE);
        binding.continueDownload.setVisibility(editing ? View.GONE : View.VISIBLE);
        updateBulkToggle();
        adapter.notifyDataSetChanged();
    }

    /** 本剧是否还有在跑的任务（没被暂停、也没完成）。 */
    private boolean hasRunning() {
        for (Download snapshot : group.items) {
            Download item = VodDownload.get().findLive(snapshot.request.id);
            if (item == null || item.state == Download.STATE_COMPLETED) continue;
            if (item.stopReason == 0 && (item.state == Download.STATE_DOWNLOADING || item.state == Download.STATE_QUEUED)) return true;
        }
        return false;
    }

    /** 同一个按钮两副面孔：还有在跑的就显示「全部暂停」，全停了才显示「全部开始」。 */
    private void updateBulkToggle() {
        if (binding == null) return;
        binding.bulkToggle.setText(hasRunning() ? R.string.download_pause_all : R.string.download_resume_all);
    }

    private void toggleBulk() {
        if (hasRunning()) pauseAll();
        else resumeAll();
    }

    /** 全部开始：本剧里所有未完成的任务都往队列里推，已完成的跳过。 */
    private void resumeAll() {
        for (Download snapshot : group.items) {
            // 快照里的 state 可能是上一秒的，按实时任务判断才不会对已完成项动手。
            Download item = VodDownload.get().findLive(snapshot.request.id);
            if (item == null || item.state == Download.STATE_COMPLETED) continue;
            if (item.state == Download.STATE_FAILED) VodDownload.get().retry(item.request.id);
            else VodDownload.get().resume(item.request.id);
        }
        refresh();
    }

    /** 全部暂停：只停本剧未完成的任务，别把其他剧的队列一起停掉。 */
    private void pauseAll() {
        for (Download snapshot : group.items) {
            Download item = VodDownload.get().findLive(snapshot.request.id);
            if (item == null || item.state == Download.STATE_COMPLETED) continue;
            VodDownload.get().pause(item.request.id);
        }
        refresh();
    }

    private void confirmDeleteSelected() {
        if (selected.isEmpty()) return;
        int count = selected.size();
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.download_delete_confirm, count))
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    List<String> removed = new ArrayList<>(selected);
                    selected.clear();
                    deleteLocked(removed);
                }).show();
    }

    private void confirmDeleteOne(Download item, String name) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.download_delete_one_confirm, name))
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) ->
                        deleteLocked(Collections.singletonList(item.request.id))).show();
    }

    /**
     * 带遮罩删除队列任务：先挂遮罩挡住触摸（下一帧再干活，保证遮罩先画出来），
     * media3 的移除与缓存清理放到后台线程，完成后回主线程撤遮罩并刷新。
     */
    private void deleteLocked(List<String> ids) {
        if (binding == null || ids.isEmpty()) return;
        binding.loadingText.setText(R.string.download_deleting);
        binding.loading.setVisibility(View.VISIBLE);
        binding.getRoot().post(() -> DELETE_EXECUTOR.execute(() -> {
            try {
                for (String id : ids) VodDownload.get().remove(id);
                // 这是该剧最后一份缓存时，最近观看里那条也一起清掉
                VodDownload.clearHistoryIfEmpty(group, ids);
            } finally {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (binding == null) return;
                    binding.loading.setVisibility(View.GONE);
                    refresh();
                });
            }
        }));
    }

    /** 从绑定的站点源重新解析完整剧集列表，再打开下载选集弹窗。 */
    private void continueDownload() {
        if (group.vodId.isEmpty()) {
            Notify.show(getString(R.string.download_no_source));
            return;
        }
        Notify.show(getString(R.string.download_continue_hint));
        VodDownloadResolver.detail(group.siteKey, group.vodId, group.builtin, group.flag, new VodDownloadResolver.DetailCallback() {
            @Override
            public void onSuccess(Flag flag, List<Episode> episodes) {
                if (!isAdded()) return;
                dismiss();
                CacheEpisodeDialog.create(group.siteKey, flag, group.builtin, group.title, group.pic,
                        episodes, group.vodId, episodes.size()).show(requireActivity());
            }

            @Override
            public void onError(String message) {
                if (!isAdded()) return;
                Notify.show(getString(R.string.download_parse_fail, message));
            }
        });
    }

    private void refresh() {
        // 删除进行中不刷新：这会儿索引正被后台改动，重读只会带来无谓的卡顿。
        if (binding == null || binding.loading.getVisibility() == View.VISIBLE) return;
        List<Download> downloads = VodDownload.get().getAllLive();
        List<Download> matched = new ArrayList<>();
        for (Download download : downloads) {
            VodDownload.Meta meta = VodDownload.meta(download.request.data);
            if (!VodDownload.groupIdOf(meta).equals(group.id)) continue;
            if (completedOnly && download.state != Download.STATE_COMPLETED) continue;
            matched.add(download);
        }
        // 弹窗内的任务被删光后本剧再无列项，直接关闭，避免停留在一个空列表弹窗上。
        // 删除走 DownloadManager 异步移除：removeDownload 完成后会再次回调本方法，
        // 届时 DownloadIndex 已更新、matched 为空，在这里统一收口单集删除/批量删除/外部删除。
        if (matched.isEmpty()) {
            dismiss();
            return;
        }
        group.items.clear();
        group.items.addAll(matched);
        List<String> names = new ArrayList<>();
        for (Download download : matched) {
            VodDownload.Meta meta = VodDownload.meta(download.request.data);
            if (!meta.episodeName.isEmpty()) names.add(meta.episodeName);
        }
        episodeDuplicates = EpisodeLabel.duplicatesOfNames(names);
        binding.stats.setText(getString(R.string.download_episodes_total, group.episodeTotal()) + "  |  "
                + getString(R.string.download_episodes_done, group.doneCount()));
        updateBulkToggle();
        adapter.notifyDataSetChanged();
    }

    private void toggleDownload(Download item) {
        if (item.state == Download.STATE_FAILED) VodDownload.get().retry(item.request.id);
        else if (item.state == Download.STATE_STOPPED) VodDownload.get().resume(item.request.id);
        else VodDownload.get().pause(item.request.id);
        // 立即重读最新状态，保证暂停/启动图标、速率、文案当场联动。
        refresh();
    }

    /** 由相邻两次采样的字节差计算实时速率。DownloadManager.Listener 触发间隔不稳定，自己按时间差算更可靠。 */
    private static final class Sample {
        long bytes;
        long time;
        long speed;

        Sample(long bytes, long time) {
            this.bytes = bytes;
            this.time = time;
        }
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.Holder> {

        private final Map<String, Sample> samples = new HashMap<>();

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_download_queue, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Download snapshot = group.items.get(position);
            // 重读实时任务：快照里 state/bytes 可能是暂停/完成前的旧值，直接绑定会 UI 不同步。
            Download live = VodDownload.get().findLive(snapshot.request.id);
            final Download item = live != null ? live : snapshot;
            VodDownload.Meta meta = VodDownload.meta(item.request.data);
            // 队列行只有半屏宽，长集名会被省略号吃掉集号：展示用短标签，删除确认仍用完整集名。
            String fullName = meta.episodeName.isEmpty() ? group.title : meta.episodeName;
            String shortName = meta.episodeName.isEmpty() ? group.title : EpisodeLabel.of("", meta.episodeName);
            String name = meta.episodeName.isEmpty() ? group.title
                    : EpisodeLabel.of("", meta.episodeName, episodeDuplicates.contains(shortName));
            boolean done = item.state == Download.STATE_COMPLETED;
            // setStopReason 后 state 未必立刻变 STOPPED，用 stopReason 判断才能真正即时联动。
            boolean play = item.stopReason != 0 || item.state == Download.STATE_STOPPED || item.state == Download.STATE_FAILED;

            holder.name.setText(name);
            int percent = done ? 100 : Math.max(0, Math.min(100, Math.round(item.getPercentDownloaded())));
            holder.percent.setText(percent + "%");
            holder.progress.setProgress(percent);

            if (done) holder.speed.setText(R.string.download_all_done);
            else if (item.state == Download.STATE_FAILED) holder.speed.setText(R.string.download_state_failed);
            else if (item.stopReason != 0 || item.state == Download.STATE_STOPPED) holder.speed.setText(R.string.download_state_paused);
            else if (item.state == Download.STATE_QUEUED) holder.speed.setText(R.string.download_state_queued);
            else holder.speed.setText(VodDownload.formatSpeed(speed(item)));

            holder.toggle.setImageResource(play ? R.drawable.ic_download_play : R.drawable.ic_download_pause);
            holder.toggle.setContentDescription(getString(play ? R.string.download_resume : R.string.download_pause));
            // 编辑态整行只用来勾选，单行的暂停 / 删除先收起来，避免和批量操作抢点击。
            holder.toggle.setVisibility(editing || done ? View.GONE : View.VISIBLE);
            holder.delete.setVisibility(editing ? View.GONE : View.VISIBLE);
            holder.itemView.setAlpha(editing && selected.contains(item.request.id) ? 0.6f : 1f);

            holder.toggle.setOnClickListener(v -> toggleDownload(item));
            holder.delete.setOnClickListener(v -> confirmDeleteOne(item, fullName));
            holder.itemView.setOnClickListener(v -> {
                if (editing) {
                    if (selected.contains(item.request.id)) selected.remove(item.request.id);
                    else selected.add(item.request.id);
                    notifyItemChanged(position);
                } else if (done) {
                    watchEpisode(item);
                }
            });
        }

        private long speed(Download item) {
            long bytes = Math.max(0, item.getBytesDownloaded());
            long now = System.currentTimeMillis();
            Sample sample = samples.get(item.request.id);
            if (sample == null) {
                samples.put(item.request.id, new Sample(bytes, now));
                return 0;
            }
            long elapsed = now - sample.time;
            if (item.state != Download.STATE_DOWNLOADING || elapsed < 250) return sample.speed;
            sample.speed = Math.max(0, (bytes - sample.bytes) * 1000L / elapsed);
            sample.bytes = bytes;
            sample.time = now;
            return sample.speed;
        }

        @Override
        public int getItemCount() {
            return group.items.size();
        }

        class Holder extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView percent;
            final TextView speed;
            final LinearProgressIndicator progress;
            final AppCompatImageButton toggle;
            final AppCompatImageButton delete;

            Holder(@NonNull View itemView) {
                super(itemView);
                name = itemView.findViewById(R.id.queueName);
                percent = itemView.findViewById(R.id.queuePercent);
                speed = itemView.findViewById(R.id.queueSpeed);
                progress = itemView.findViewById(R.id.queueProgress);
                toggle = itemView.findViewById(R.id.queueToggle);
                delete = itemView.findViewById(R.id.queueDelete);
            }
        }
    }

    private void watchEpisode(Download item) {
        VodDownload.Meta meta = VodDownload.meta(item.request.data);
        if (item.state != Download.STATE_COMPLETED) {
            if (group.vodId.isEmpty() || group.siteKey.isEmpty()) {
                Notify.show(getString(R.string.download_no_source));
                return;
            }
            dismiss();
            Vod vod = new Vod();
            vod.setId(group.vodId);
            vod.setName(group.title);
            vod.setPic(group.pic);
            vod.setPlayId(meta.episodeUrl);
            VideoActivity.start(requireActivity(), group.siteKey, vod, null);
            return;
        }
        dismiss();
        VideoActivity.startOfflinePortrait(requireActivity(), item.request.uri.toString(), group.title, group.pic, meta);
    }
}
