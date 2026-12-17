package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.DialogEpisodeListBinding;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

public class EpisodeListDialog extends BaseSideSheetDialog implements EpisodeAdapter.OnClickListener {

    private DialogEpisodeListBinding binding;
    private EpisodeAdapter adapter;
    private List<Episode> episodes;
    /** 每行列数：取「播放设置 - 剧集列表列数」，默认两列，宽度按同值推算。 */
    private int span;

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
        int itemPadding = ResUtil.dp2px(10) * 2;   // 项内左右 padding
        int itemMargin = ResUtil.dp2px(6) * 2;     // 项左右 margin
        int recyclerPadding = ResUtil.dp2px(10) * 2;
        int column = ResUtil.dp2px(72);
        if (episodes != null) {
            for (Episode item : episodes) {
                String text = item.getDesc().concat(item.getName());
                // 15sp + 安全余量：覆盖不同字体/字重，Paint 测量比 MaterialTextView 偏窄
                column = Math.max(column, ResUtil.getTextWidth(text, 15) + itemPadding + ResUtil.dp2px(4));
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
        binding.recycler.scrollToPosition(adapter.getPosition());
    }

    private void setRecyclerView() {
        binding.recycler.setHasFixedSize(true);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setLayoutManager(new GridLayoutManager(requireContext(), span()));
        binding.recycler.setAdapter(adapter = new EpisodeAdapter(this, ViewType.GRID_POPUP));
    }

    @Override
    public void onItemClick(Episode item) {
        ((EpisodeAdapter.OnClickListener) requireActivity()).onItemClick(item);
        dismiss();
    }
}
