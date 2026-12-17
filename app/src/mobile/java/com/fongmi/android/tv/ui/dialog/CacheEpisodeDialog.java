package com.fongmi.android.tv.ui.dialog;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.fragment.app.FragmentActivity;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.databinding.AdapterCacheEpisodeBinding;
import com.fongmi.android.tv.databinding.DialogCacheEpisodeBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.download.VodDownloadResolver;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.ui.activity.CacheManageActivity;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 播放页的「下载到本地」选集弹窗：30 集一组分页，格子右下角圆圈颜色随下载进度变化。
 */
@UnstableApi
public class CacheEpisodeDialog extends BaseBottomSheetDialog {

    private static final int PAGE_SIZE = 30;

    private DialogCacheEpisodeBinding binding;
    private final Set<String> selected = new HashSet<>();
    private Adapter adapter;

    private String key;
    private Flag flag;
    private boolean builtin;
    private String title;
    private String pic;
    private String vodId;
    private int total;
    private List<Episode> episodes;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (adapter != null) adapter.notifyDataSetChanged();
            handler.postDelayed(this, 1000);
        }
    };

    private final DownloadManager.Listener listener = new DownloadManager.Listener() {
        @Override
        public void onDownloadChanged(DownloadManager manager, Download download, Exception error) {
            if (adapter != null) adapter.notifyDataSetChanged();
        }
    };

    public static CacheEpisodeDialog create(String key, Flag flag, boolean builtin, String title, String pic, List<Episode> episodes, String vodId, int total) {
        CacheEpisodeDialog dialog = new CacheEpisodeDialog();
        dialog.key = key;
        dialog.flag = flag;
        dialog.builtin = builtin;
        dialog.title = title;
        dialog.pic = pic;
        dialog.vodId = vodId == null ? "" : vodId;
        dialog.total = total;
        dialog.episodes = episodes == null ? new ArrayList<>() : episodes;
        return dialog;
    }

    public void show(FragmentActivity activity) {
        if (episodes.isEmpty()) return;
        show(activity.getSupportFragmentManager(), "cache_episode");
    }

    @Override
    protected int getMaxHeight() {
        return (int) (ResUtil.getScreenHeight() * 0.92f);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogCacheEpisodeBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        // 列数取「播放设置 - 下载列表列数」，默认六列
        binding.recycler.setLayoutManager(new GridLayoutManager(requireContext(), PlayerSetting.getDownloadColumn()));
        binding.recycler.setAdapter(adapter = new Adapter());
        setTabs();
        updateAddText();
    }

    private void setTabs() {
        int pages = (int) Math.ceil(episodes.size() * 1f / PAGE_SIZE);
        for (int i = 0; i < pages; i++) {
            int start = i * PAGE_SIZE + 1;
            int end = Math.min((i + 1) * PAGE_SIZE, episodes.size());
            TabLayout.Tab tab = binding.tabs.newTab();
            tab.setText(getString(R.string.episode_range, start, end));
            binding.tabs.addTab(tab);
        }
        binding.tabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                ((GridLayoutManager) binding.recycler.getLayoutManager()).scrollToPositionWithOffset(tab.getPosition() * PAGE_SIZE, 0);
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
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
        binding.collapse.setOnClickListener(v -> dismiss());
        binding.selectAll.setOnClickListener(v -> toggleSelectAll());
        binding.add.setOnClickListener(v -> addSelected());
        binding.mine.setOnClickListener(v -> CacheManageActivity.start(requireActivity()));
    }

    private void toggleSelectAll() {
        boolean all = selected.size() == availableCount();
        if (all) selected.clear();
        else for (Episode e : episodes) if (!isQueued(e)) selected.add(e.getUrl());
        adapter.notifyDataSetChanged();
        updateAddText();
    }

    private int availableCount() {
        int count = 0;
        for (Episode e : episodes) if (!isQueued(e)) count++;
        return count;
    }

    private boolean isQueued(Episode e) {
        return VodDownload.get().findLive(VodDownload.idOf(key, e.getUrl())) != null;
    }

    private void updateAddText() {
        binding.add.setText(getString(R.string.download_selected, selected.size()));
        binding.add.setEnabled(!selected.isEmpty());
    }

    private void addSelected() {
        List<Episode> targets = new ArrayList<>();
        for (Episode e : episodes) if (selected.contains(e.getUrl())) targets.add(e);
        if (targets.isEmpty()) return;
        binding.add.setEnabled(false);
        Notify.show(getString(R.string.cache_adding, targets.size()));
        final int[] done = {0};
        final int[] failed = {0};
        for (Episode episode : targets) {
            VodDownloadResolver.resolve(key, flag, episode, builtin, new VodDownloadResolver.Callback() {
                @Override
                public void onSuccess(String url, Map<String, String> headers, com.github.catvod.utils.Auth.Context auth, String format) {
                    String id = VodDownload.idOf(key, episode.getUrl());
                    String siteName = getSiteName();
                    VodDownload.get().add(id, url, headers, auth, title, episode.getName(), key,
                            flag == null ? "" : flag.getFlag(), episode.getUrl(), format,
                            pic == null ? "" : pic, siteName, vodId, builtin, episodes.size());
                    finishOne(targets.size(), done, failed);
                }

                @Override
                public void onError(String message) {
                    failed[0]++;
                    finishOne(targets.size(), done, failed);
                }
            });
        }
    }

    private String getSiteName() {
        try {
            String name = VodConfig.get().getSite(key).getName();
            return name == null ? "" : name;
        } catch (Exception e) {
            return "";
        }
    }

    private void finishOne(int totalTargets, int[] done, int[] failed) {
        done[0]++;
        if (done[0] < totalTargets) return;
        String msg = failed[0] == 0
                ? getString(R.string.cache_added, totalTargets)
                : getString(R.string.cache_failed, String.valueOf(failed[0]));
        Notify.show(msg);
        dismiss();
    }

    private class Adapter extends androidx.recyclerview.widget.RecyclerView.Adapter<Adapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.adapter_cache_episode, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Episode item = episodes.get(position);
            Download download = VodDownload.get().findLive(VodDownload.idOf(key, item.getUrl()));
            boolean queued = download != null;
            boolean checked = queued || selected.contains(item.getUrl());
            holder.text.setText(String.valueOf(position + 1));

            // 圆形 checkbox：仅在选中或已入队时显示
            holder.check.setVisibility(checked ? View.VISIBLE : View.GONE);

            // 外边框颜色随下载进度变化：未入队用默认描边，下载中从描边色渐变到主题色
            if (queued && download.state != Download.STATE_COMPLETED) {
                int percent = Math.max(0, Math.min(100, Math.round(download.getPercentDownloaded())));
                int base = com.google.android.material.color.MaterialColors.getColor(holder.itemView, com.google.android.material.R.attr.colorOnSurfaceVariant);
                int primary = com.google.android.material.color.MaterialColors.getColor(holder.itemView, android.R.attr.colorPrimary);
                GradientDrawable border = new GradientDrawable();
                border.setShape(GradientDrawable.RECTANGLE);
                border.setCornerRadius(ResUtil.dp2px(8));
                border.setStroke(ResUtil.dp2px(2), ColorUtils.blendARGB(base, primary, percent / 100f));
                border.setColor(Color.TRANSPARENT);
                holder.progressBorder.setBackground(border);
                holder.progressBorder.setVisibility(View.VISIBLE);
            } else if (queued) {
                GradientDrawable border = new GradientDrawable();
                border.setShape(GradientDrawable.RECTANGLE);
                border.setCornerRadius(ResUtil.dp2px(8));
                border.setStroke(ResUtil.dp2px(2), com.google.android.material.color.MaterialColors.getColor(holder.itemView, android.R.attr.colorPrimary));
                border.setColor(Color.TRANSPARENT);
                holder.progressBorder.setBackground(border);
                holder.progressBorder.setVisibility(View.VISIBLE);
            } else {
                holder.progressBorder.setVisibility(View.GONE);
            }

            holder.itemView.setOnClickListener(v -> {
                if (queued) return;
                if (selected.contains(item.getUrl())) selected.remove(item.getUrl());
                else selected.add(item.getUrl());
                notifyItemChanged(position);
                updateAddText();
            });
        }

        @Override
        public int getItemCount() {
            return episodes.size();
        }

        class Holder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            final com.google.android.material.textview.MaterialTextView text;
            final View progressBorder;
            final android.widget.ImageView check;

            Holder(@NonNull View itemView) {
                super(itemView);
                AdapterCacheEpisodeBinding item = AdapterCacheEpisodeBinding.bind(itemView);
                text = item.text;
                progressBorder = item.progressBorder;
                check = item.check;
            }
        }
    }
}
