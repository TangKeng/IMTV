package com.fongmi.android.tv.ui.adapter;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.databinding.ItemHomeHeroBinding;
import com.fongmi.android.tv.utils.ArtSource;
import com.fongmi.android.tv.utils.ImgUtil;
import com.google.android.material.textview.MaterialTextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 首页 Hero 横滑卡片：展示首页结果的前 1-5 条影片。
 *
 * <p>大图优先用 TMDB 横版剧照（{@link ArtSource#backdropUrl}），拿不到才退回站源竖版海报；
 * 刮削落库后由页面调用 {@link #notifyArtChanged()} 就地补图。</p>
 *
 * <p>多条影片时无限循环：页数用 {@link Integer#MAX_VALUE} 撑开，位置对条目数取模，
 * 起始页落在中段，因此滑到第 4 个或第 1 个都不会撞墙。只有一条时退回单页。</p>
 */
public class HeroAdapter extends RecyclerView.Adapter<HeroAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<Vod> mItems;

    public HeroAdapter(OnClickListener listener) {
        this.listener = listener;
        this.mItems = new ArrayList<>();
    }

    public interface OnClickListener {

        void onHeroClick(Vod item);
    }

    public void setItems(List<Vod> items) {
        mItems.clear();
        if (items != null) mItems.addAll(items);
        notifyDataSetChanged();
    }

    public int size() {
        return mItems.size();
    }

    /**
     * 是否处于无限循环模式。循环时 {@link #getItemCount()} 返回 {@link Integer#MAX_VALUE}，
     * 页面位置会被撑到十亿量级；宿主改动条目后若从循环退化成单页/空列表，计数会骤降，
     * 必须先把 pager 的位置收回合法区间再改数据，否则 RecyclerView 会按旧位置取条目而越界。
     */
    public boolean isLoop() {
        return mItems.size() > 1;
    }

    /** 页位置换算成条目下标（无限循环时取模）。 */
    public int index(int position) {
        if (mItems.isEmpty()) return 0;
        return isLoop() ? Math.floorMod(position, mItems.size()) : Math.min(position, mItems.size() - 1);
    }

    /** 无限循环时的起始页：落在中段且对齐第 0 条，左右都能一直滑。 */
    public int getStartPosition() {
        if (!isLoop()) return 0;
        int middle = Integer.MAX_VALUE / 2;
        return middle - Math.floorMod(middle, mItems.size());
    }

    /** 横版剧照 / 卡片图补到位后刷新，图片按 hover 顺序重新加载。 */
    public void notifyArtChanged() {
        if (mItems.isEmpty()) return;
        // 无限循环时每个条目对应多个页位置，只能整体刷新
        if (isLoop()) notifyDataSetChanged();
        else notifyItemRangeChanged(0, mItems.size(), Boolean.TRUE);
    }

    private String getImage(Vod item) {
        String backdrop = ArtSource.backdropUrl(item.getName());
        return TextUtils.isEmpty(backdrop) ? item.getDisplayPic() : backdrop;
    }

    /** 「类型 · 年份 · 备注」，缺项自动跳过。 */
    public static String getMeta(Vod item) {
        StringBuilder meta = new StringBuilder();
        if (!TextUtils.isEmpty(item.getTypeName())) meta.append(item.getTypeName());
        if (!TextUtils.isEmpty(item.getYear())) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(item.getYear());
        }
        if (!TextUtils.isEmpty(item.getRemarks())) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append(item.getRemarks());
        }
        return meta.toString();
    }

    @Override
    public int getItemCount() {
        if (mItems.isEmpty()) return 0;
        return isLoop() ? Integer.MAX_VALUE : mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemHomeHeroBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Vod item = mItems.get(index(position));
        ImgUtil.load(item.getName(), getImage(item), holder.binding.heroPic, true);
        bindName(holder.binding.heroName, item.getName());
        holder.binding.heroMeta.setText(getMeta(item));
        holder.binding.getRoot().setOnClickListener(v -> listener.onHeroClick(item));
        holder.binding.heroPlay.setOnClickListener(v -> listener.onHeroClick(item));
    }

    /**
     * 片名最多两行：仍放不下的长片名先缩字号再交给省略号，
     * 免得只剩一两个字的标题，也免得长标题被下方按钮压住。
     */
    private void bindName(MaterialTextView view, String name) {
        int length = name == null ? 0 : name.length();
        float size = length > 26 ? 15f : length > 20 ? 18f : 22f;
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        view.setText(name);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemHomeHeroBinding binding;

        ViewHolder(@NonNull ItemHomeHeroBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
