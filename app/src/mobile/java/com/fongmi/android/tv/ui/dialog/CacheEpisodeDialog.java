package com.fongmi.android.tv.ui.dialog;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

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
import com.fongmi.android.tv.utils.EpisodeLabel;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.tabs.TabLayout;

import java.util.ArrayList;
import java.util.HashMap;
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
    private static final String TAG = "TV-Download";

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
    /**
     * 下载任务的下标：同时按任务 id 与剧集 url 记一份。
     *
     * <p>任务 id 是 md5(站点key + 剧集url)，只要站点 key 或线路 url 变过（换线路、
     * 重新解析、从「继续下载」进入）就对不上了；补一份 url 索引，队列怎么加的都能认出来。</p>
     */
    private final Map<String, Download> index = new HashMap<>();
    /** 剧集 id + 线路 + 集名 的兜底索引，url 带时效签名时只有集名稳定。 */
    private final Map<String, Download> nameIndex = new HashMap<>();
    /** 集名 → 该集名的全部任务，用来判断这个名字是否撞车。 */
    private final Map<String, List<Download>> byLabel = new HashMap<>();
    /** 排障日志只打一次，避免每秒刷新刷屏。 */
    private boolean loggedMiss;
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
            rebuildIndex();
            if (adapter != null) adapter.notifyDataSetChanged();
        }

        @Override
        public void onDownloadRemoved(DownloadManager manager, Download download) {
            rebuildIndex();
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
        rebuildIndex();
        logIndex();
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
        rebuildIndex();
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
        return lookup(e) != null;
    }

    /**
     * 重建下载索引：每次下载事件或打开弹窗时重读一遍，比逐格去 DownloadIndex 里捞更稳。
     *
     * <p>三级兜底，因为「同一条集」对不上的原因不止一种：</p>
     * <ol>
     *   <li>任务 id：正常情况下完全相等；</li>
     *   <li>剧集 url：站点重新解析后 id 里的摘要变了，但 url 没变；</li>
     *   <li>剧集 id + 线路 + 集名：站点给的是带时效签名的直链，url 每次解析都不同，
     *       只有「哪部剧的第几集」是稳定的。</li>
     * </ol>
     */
    private void rebuildIndex() {
        index.clear();
        nameIndex.clear();
        byLabel.clear();
        for (Download download : VodDownload.get().getAllLive()) {
            VodDownload.Meta meta = VodDownload.meta(download.request.data);
            index.put(download.request.id, download);
            if (!meta.episodeUrl.isEmpty()) index.putIfAbsent(meta.episodeUrl, download);
            String fullName = meta.episodeName;
            String label = EpisodeLabel.of("", fullName);
            if (meta.vodId.isEmpty() || label.isEmpty()) continue;
            nameIndex.put(meta.vodId + "|" + meta.flag + "|" + label, download);
            nameIndex.putIfAbsent(meta.vodId + "|" + meta.flag + "|" + fullName, download);
            nameIndex.putIfAbsent(meta.vodId + "|" + label, download);
            // 同一剧里集名可能撞车（国语第 1 集 / 粤语第 1 集），撞车的标签不参与兜底，宁可不显示也不张冠李戴。
            byLabel.computeIfAbsent(label, k -> new ArrayList<>()).add(download);
        }
    }

    /** 排障用：下载每秒都在回调，索引本身不打印，只在弹窗打开时记一行，看队列到底认出了几条。 */
    private void logIndex() {
        Log.i(TAG, "cache dialog index: byId=" + index.size() + " byName=" + nameIndex.size()
                + " labels=" + byLabel.size() + " vodId=" + vodId + " key=" + key);
    }

    /** 依次按任务 id → 剧集 url → 剧集 id/线路/集名 找同一条集。 */
    private Download lookup(Episode episode) {
        Download download = index.get(VodDownload.idOf(key, episode.getUrl()));
        if (download != null) return download;
        download = index.get(episode.getUrl());
        if (download != null) return download;
        String label = EpisodeLabel.of("", episode.getName());
        if (vodId.isEmpty() || label.isEmpty()) return null;
        String flagValue = flag == null ? "" : flag.getFlag();
        download = nameIndex.get(vodId + "|" + flagValue + "|" + episode.getName());
        if (download != null) return download;
        download = nameIndex.get(vodId + "|" + flagValue + "|" + label);
        if (download != null) return download;
        download = nameIndex.get(vodId + "|" + label);
        if (download != null) return download;
        List<Download> same = byLabel.get(label);
        if (same != null && same.size() == 1) return same.get(0);
        if (!loggedMiss) {
            loggedMiss = true;
            Log.i(TAG, "no match: name=" + episode.getName() + " label=" + label + " url=" + episode.getUrl());
        }
        return null;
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

    /** 从当前主题取图标资源：六套主题各有自己的勾 / 下载图标，不能写死 drawable。 */
    private int themed(View view, int attr) {
        TypedValue value = new TypedValue();
        view.getContext().getTheme().resolveAttribute(attr, value, true);
        return value.resourceId;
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
            Download download = lookup(item);
            boolean queued = download != null;
            boolean completed = queued && download.state == Download.STATE_COMPLETED;
            boolean selectedOnly = !queued && selected.contains(item.getUrl());
            holder.text.setText(String.valueOf(position + 1));
            bindCell(holder, selectedOnly);

            // 角标只表达下载状态：队列中＝下载图标，已完成＝勾；仅选中时不占角标位。
            int mark = completed ? themed(holder.itemView, R.attr.theme_icon_check)
                    : queued ? themed(holder.itemView, R.attr.theme_icon_download) : 0;
            holder.check.setVisibility(mark != 0 ? View.VISIBLE : View.GONE);
            if (mark != 0) holder.check.setImageResource(mark);
            applyBadgeSize(holder.itemView, holder.check);

            holder.itemView.setOnClickListener(v -> {
                if (queued) {
                    // 已经进队列 / 已下好的格子不可再选，给一句话说明，别让点击看起来没反应。
                    Notify.show(getString(completed ? R.string.cache_downloaded_already : R.string.cache_queued_already,
                            EpisodeLabel.of("", item.getName())));
                    return;
                }
                if (selected.contains(item.getUrl())) selected.remove(item.getUrl());
                else selected.add(item.getUrl());
                notifyItemChanged(position);
                updateAddText();
            });
        }

        /**
         * 角标边长跟格子宽高走：取格子宽、高里较小的一边乘 0.28，再夹在 10–22dp。
         * 列数多（格子窄）时不会被压成一小坨看不清，列数少（格子宽）或平板上也不会顶到数字；
         * 右下边距同样由边长推出来（边长 / 3，至少 3dp），所以不管角标多大，跟块面描边之间始终留一条缝。
         */
        private void applyBadgeSize(View cell, ImageView check) {
            int size = badgeSize(cell);
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) check.getLayoutParams();
            if (params.width == size && params.height == size) return;
            int margin = Math.max(ResUtil.dp2px(3), size / 3);
            params.width = size;
            params.height = size;
            params.setMarginEnd(margin);
            params.bottomMargin = margin;
            check.setLayoutParams(params);
            int padding = Math.max(ResUtil.dp2px(2), size / 6);
            check.setPadding(padding, padding, padding, padding);
        }

        private int badgeSize(View cell) {
            int span = 1;
            androidx.recyclerview.widget.RecyclerView.LayoutManager manager = binding.recycler.getLayoutManager();
            if (manager instanceof GridLayoutManager) span = Math.max(1, ((GridLayoutManager) manager).getSpanCount());
            int listWidth = binding.recycler.getWidth() - binding.recycler.getPaddingLeft() - binding.recycler.getPaddingRight();
            // 首帧还没量出格子尺寸，先按「列表宽 / 列数」估一个，下一次绑定会拿到真实宽高自动收敛
            int width = cell.getWidth() > 0 ? cell.getWidth() : listWidth > 0 ? listWidth / span : 0;
            int height = cell.getHeight() > 0 ? cell.getHeight() : ResUtil.dp2px(56);
            int base = width > 0 ? Math.min(width, height) : height;
            return Math.max(ResUtil.dp2px(10), Math.min(ResUtil.dp2px(22), Math.round(base * 0.28f)));
        }

        /**
         * 块面只表达「选没选」：未选 / 下载中 / 已下载 一律用同一套中性块面（淡底 + 1dp 分割线描边 + 墨色数字），
         * 只有选中才染主题色（淡染 + 2dp 主色描边 + 主色数字）。下载状态与进度只由角标表达，
         * 否则下载中的描边颜色变化会跟选中态抢视觉。色值全取六套主题自己的 palette_*。
         */
        private void bindCell(Holder holder, boolean selectedOnly) {
            View cell = holder.itemView;
            int accent = MaterialColors.getColor(cell, R.attr.palette_accent);
            int line = MaterialColors.getColor(cell, R.attr.palette_line);
            int ink = MaterialColors.getColor(cell, R.attr.palette_ink);
            int surface2 = MaterialColors.getColor(cell, R.attr.palette_surface_2);
            int fill = ColorUtils.setAlphaComponent(surface2, 30);
            int stroke = line;
            int width = ResUtil.dp2px(1);
            int textColor = ink;
            if (selectedOnly) {
                fill = ColorUtils.setAlphaComponent(accent, 36);
                stroke = accent;
                width = ResUtil.dp2px(2);
                textColor = accent;
            }
            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setCornerRadius(ResUtil.dp2px(8));
            shape.setColor(fill);
            shape.setStroke(width, stroke);
            // 水波纹的遮罩跟格子同圆角，否则点按时波纹会跑到圆角外面。
            GradientDrawable mask = new GradientDrawable();
            mask.setShape(GradientDrawable.RECTANGLE);
            mask.setCornerRadius(ResUtil.dp2px(8));
            mask.setColor(Color.WHITE);
            int ripple = MaterialColors.getColor(cell, android.R.attr.colorControlHighlight);
            cell.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple), shape, mask));
            holder.text.setTextColor(textColor);
        }

        @Override
        public int getItemCount() {
            return episodes.size();
        }

        class Holder extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
            final com.google.android.material.textview.MaterialTextView text;
            final android.widget.ImageView check;

            Holder(@NonNull View itemView) {
                super(itemView);
                AdapterCacheEpisodeBinding item = AdapterCacheEpisodeBinding.bind(itemView);
                text = item.text;
                check = item.check;
            }
        }
    }
}
