package com.fongmi.android.tv.ui.dialog;

import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.DialogEpisodeListBinding;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.utils.EpisodeLabel;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;
import java.util.Set;

public class EpisodeListDialog extends BaseSideSheetDialog implements EpisodeAdapter.OnClickListener {

    /** 面板收起动画约 200ms，切集等它走完再执行，避免两件重活挤在同一批帧里。 */
    private static final long SWITCH_DELAY = 180;

    private DialogEpisodeListBinding binding;
    private EpisodeAdapter adapter;
    private List<Episode> episodes;
    /** 每行列数：取「播放设置 - 剧集列表列数」，默认两列，宽度按同值推算。 */
    private int span;
    /** 已交给播放页的点击标记：收起过程中重复点不会连切两集。 */
    private boolean handled;

    public static EpisodeListDialog create() {
        return new EpisodeListDialog();
    }

    public EpisodeListDialog episodes(List<Episode> episodes) {
        this.episodes = episodes;
        return this;
    }

    public void show(FragmentActivity activity) {
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) if (f instanceof EpisodeListDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    private int span() {
        if (span <= 0) span = PlayerSetting.getEpisodeColumn();
        return span;
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogEpisodeListBinding.inflate(inflater, container, false);
    }

    @Override
    protected int getWidth() {
        // 网格：先按最长一条剧集名算出单列宽度，再乘列数得到面板宽度，
        // 保证「第 xx 集」不被省略号截断的同时，一行至少放得下设定好的列数。
        // 整个列表只用一个 Paint 复用测量：旧实现对每条剧集 new Paint()，几百上千集的长剧集
        // 光弹出就要分配上千个对象，是列表卡顿的来源之一。
        int itemPadding = ResUtil.dp2px(10) * 2;   // 项内左右 padding
        int itemMargin = ResUtil.dp2px(6) * 2;     // 项左右 margin
        int recyclerPadding = ResUtil.dp2px(10) * 2;
        int column = ResUtil.dp2px(72);
        if (episodes != null && !episodes.isEmpty()) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            // 15sp + 安全余量：覆盖不同字体/字重，Paint 测量比 MaterialTextView 偏窄
            paint.setTextSize(ResUtil.sp2px(15));
            // 短名撞车时条目会带「·国语」后缀，测宽要按带后缀的文本算
            Set<String> duplicates = EpisodeLabel.duplicates(episodes);
            for (Episode item : episodes) {
                int text = (int) paint.measureText(EpisodeLabel.of(item, duplicates.contains(EpisodeLabel.of(item))));
                column = Math.max(column, text + itemPadding + ResUtil.dp2px(4));
            }
        }
        int width = recyclerPadding + span() * (column + itemMargin);
        int maxWidth = (int) (ResUtil.getScreenWidth() * 0.85f);
        return Math.min(width, maxWidth);
    }

    @Override
    protected void initView() {
        setRecyclerView();
        adapter.addAll(episodes);
        // 首次布局完成前滚动位置无效，放到下一帧，避免多一次整表 relayout
        binding.recycler.post(() -> binding.recycler.scrollToPosition(adapter.getPosition()));
    }

    private void setRecyclerView() {
        binding.recycler.setHasFixedSize(true);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setItemViewCacheSize(span() * 3);
        binding.recycler.setLayoutManager(new GridLayoutManager(requireContext(), span()));
        binding.recycler.setAdapter(adapter = new EpisodeAdapter(this, ViewType.GRID_POPUP));
    }

    @Override
    public void onItemClick(Episode item) {
        if (handled) return;
        handled = true;
        FragmentActivity activity = requireActivity();
        // 先收起面板再切集：切集要停旧引擎、拉新地址，和收起动画挤在同一批帧里会明显卡一下
        dismiss();
        App.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            ((EpisodeAdapter.OnClickListener) activity).onItemClick(item);
        }, SWITCH_DELAY);
    }
}
