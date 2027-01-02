package com.fongmi.android.tv.ui.adapter;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.offline.Download;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.AdapterCacheGroupBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.ui.custom.SwipeRevealLayout;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.ImgUtil;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;

/** 下载管理列表：以「站点源 + 剧名」为下载项，展示海报、已下载集数与容量。 */
@UnstableApi
public class CacheManageAdapter extends RecyclerView.Adapter<CacheManageAdapter.Holder> {

    public interface Listener {
        /** 下载中页：打开完整管理弹窗（含未完成项与继续下载）。 */
        void onManage(VodDownload.Group group);

        /** 已下载页：打开仅已完成项的查看弹窗。 */
        void onView(VodDownload.Group group);

        /** 已下载页左滑删除整部剧的入口。 */
        void onDeleteGroup(VodDownload.Group group);
    }

    private final Listener listener;
    private final List<VodDownload.Group> items = new ArrayList<>();
    private boolean showCompleted = true;
    /** 下载中标签页：全部队列合计的实时速率与参与下载的队列数。 */
    private long totalSpeed;
    private int activeCount;
    /** 当前左滑打开的剧组 id（按 id 而非位置，避免每秒刷新导致打开态错位/丢失）。 */
    private String openGroupId = "";

    public CacheManageAdapter(Listener listener) {
        this.listener = listener;
    }

    /** 按标签页筛选：已下载 / 下载中；总速率只在下载中标签页展示。 */
    public void setGroups(List<VodDownload.Group> groups, boolean showCompleted) {
        setGroups(groups, showCompleted, 0, 0);
    }

    public void setGroups(List<VodDownload.Group> groups, boolean showCompleted, long totalSpeed, int activeCount) {
        this.showCompleted = showCompleted;
        this.totalSpeed = totalSpeed;
        this.activeCount = activeCount;
        items.clear();
        for (VodDownload.Group group : groups) {
            boolean include = showCompleted ? group.doneCount() > 0 : group.ongoingCount() > 0;
            if (include) items.add(group);
        }
        // 切到下载中标签时没有左滑删除，清除残留打开态。
        if (!showCompleted) openGroupId = "";
        notifyDataSetChanged();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(AdapterCacheGroupBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(items.get(position), showCompleted);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class Holder extends RecyclerView.ViewHolder {
        private final AdapterCacheGroupBinding binding;

        Holder(AdapterCacheGroupBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(VodDownload.Group group, boolean completedTab) {
            String name = group.title.isEmpty() ? App.get().getString(R.string.download_episodes_total, group.episodeTotal()) : group.title;
            binding.name.setText(name);
            binding.summary.setText(progressSummary(group, completedTab, binding.summary));
            // 总速率挂在「已下载 X/Y」下面一行，只在下载中标签页、且有正在下载的队列时出现
            boolean showSpeed = !completedTab && activeCount > 0;
            binding.speed.setVisibility(showSpeed ? View.VISIBLE : View.GONE);
            if (showSpeed) binding.speed.setText(App.get().getString(R.string.download_total_speed, VodDownload.formatSpeed(totalSpeed), activeCount));
            ImgUtil.load(name, group.pic, binding.image);
            // 已下载页用「查看」icon 只看完成项；下载中页保留「管理」文字按钮。
            binding.manage.setVisibility(completedTab ? View.GONE : View.VISIBLE);
            binding.view.setVisibility(completedTab ? View.VISIBLE : View.GONE);
            // 海报不再单独接管点击：点图交给整行（查看 / 管理），避免误触直接开播
            binding.image.setOnClickListener(null);
            binding.image.setClickable(false);
            binding.manage.setOnClickListener(v -> listener.onManage(group));
            binding.view.setOnClickListener(v -> listener.onView(group));

            // 左滑删除仅已下载标签启用：静默恢复本项开关态，手势变化时统一互斥。
            SwipeRevealLayout swipe = (SwipeRevealLayout) binding.getRoot();
            swipe.setEnabled(completedTab);
            // 下载中标签页把整块删除面板藏掉：它压在同一位置，会替右侧「管理」按钮接住手滑点到的触摸。
            binding.deletePanel.setVisibility(completedTab ? View.VISIBLE : View.GONE);
            swipe.setOpen(completedTab && openGroupId.equals(group.id));
            swipe.setListener(completedTab ? open -> {
                String prev = openGroupId;
                openGroupId = open ? group.id : "";
                if (open && !prev.isEmpty() && !prev.equals(group.id)) {
                    int index = indexOf(prev);
                    if (index >= 0) notifyItemChanged(index);
                }
            } : null);
            binding.delete.setOnClickListener(v -> {
                swipe.setOpen(false);
                openGroupId = "";
                listener.onDeleteGroup(group);
            });
            binding.getRoot().setOnClickListener(v -> {
                if (swipe.isOpen()) {
                    swipe.setOpen(false);
                    openGroupId = "";
                } else if (completedTab) listener.onView(group);
                else listener.onManage(group);
            });
        }

        private int indexOf(String groupId) {
            for (int i = 0; i < items.size(); i++) if (items.get(i).id.equals(groupId)) return i;
            return -1;
        }

        /**
         * 「下载中」行：在「已下载 X/Y」右侧补一段红色的总进度百分比。
         *
         * <p>进度按该剧每条任务已下载百分比的平均值算（已完成的记 100%），拿不到条目时维持原文案。</p>
         */
        private CharSequence progressSummary(VodDownload.Group group, boolean completedTab, View colorSource) {
            String base = summary(group, completedTab);
            if (completedTab) return base;
            int percent = percentOf(group);
            if (percent < 0) return base;
            String tail = App.get().getString(R.string.download_progress_percent, percent);
            SpannableStringBuilder text = new SpannableStringBuilder(base).append(tail);
            int color = MaterialColors.getColor(colorSource, R.attr.palette_accent);
            text.setSpan(new ForegroundColorSpan(color), base.length(), text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return text;
        }

        private int percentOf(VodDownload.Group group) {
            if (group.items.isEmpty()) return -1;
            double sum = 0;
            for (Download item : group.items) sum += Math.max(0, Math.min(100, Math.round(item.getPercentDownloaded())));
            return (int) Math.round(sum / group.items.size());
        }

        private String summary(VodDownload.Group group, boolean completedTab) {
            String size = FileUtil.byteCountToDisplaySize(group.bytes());
            if (!completedTab) {
                // 下载中页：已下载 X / 总下载数量（已下载 + 下载中）。
                return App.get().getString(R.string.download_episodes_progress, group.doneCount(), group.doneCount() + group.ongoingCount());
            }
            if (group.allDone()) return App.get().getString(R.string.download_all_done) + " · " + size;
            return App.get().getString(R.string.download_episodes_done, group.doneCount()) + " · " + size;
        }
    }
}
