package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.AdapterEpisodeGridBinding;
import com.fongmi.android.tv.databinding.AdapterEpisodePopupBinding;
import com.fongmi.android.tv.ui.base.BaseEpisodeHolder;
import com.fongmi.android.tv.ui.base.ViewType;
import com.fongmi.android.tv.ui.holder.EpisodeGridHolder;
import com.fongmi.android.tv.ui.holder.EpisodePopupHolder;
import com.fongmi.android.tv.utils.EpisodeLabel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * 剧集列表适配器。除整表铺开（{@code pageSize <= 0}）外，还支持「按页只看一段」的分页模式：
 * 播放页的选集网格用固定每页条数（4 列 × 5 行 = 20）承载长剧集，避免整条列表横滑或一次
 * 绑定上百个条目。
 */
public class EpisodeAdapter extends RecyclerView.Adapter<BaseEpisodeHolder> {

    private final OnClickListener listener;
    private final List<Episode> mItems;
    private final int viewType;
    /** 本批剧集里短名撞车的标签（如两个「第1集」），命中时给条目补语言/季后缀。 */
    private Set<String> duplicates = Collections.emptySet();
    /** 已经有季标签行分季显示时置 false：同季内集号不会撞车，不必再给每格补「·第N季」。 */
    private boolean suffixEnabled = true;
    /** 每页条数：0 表示不分页，按整表条数铺开。 */
    private int pageSize;
    /** 当前页下标，从 0 开始。 */
    private int page;

    public EpisodeAdapter(OnClickListener listener, int viewType) {
        this(listener, viewType, new ArrayList<>());
    }

    public EpisodeAdapter(OnClickListener listener, int viewType, ArrayList<Episode> items) {
        this.listener = listener;
        this.viewType = viewType;
        this.mItems = items;
        // 构造时就带整批数据（选集弹窗）的场合，先把撞车表算出来，否则弹窗里两个「第1集」分不清
        this.duplicates = EpisodeLabel.duplicates(items);
    }

    public interface OnClickListener {

        void onItemClick(Episode item);
    }

    public void addAll(List<Episode> items) {
        mItems.clear();
        mItems.addAll(items);
        duplicates = EpisodeLabel.duplicates(mItems);
        page = Math.max(0, Math.min(page, getPageCount() - 1));
        notifyDataSetChanged();
    }

    /** 撞车表由外部算好传进来：弹窗按页切数据，单页看不到整批的重复，只能由弹窗统一给。 */
    public void setDuplicates(Set<String> items) {
        duplicates = items == null ? Collections.emptySet() : items;
        notifyDataSetChanged();
    }

    /** 开关「撞车时补后缀」；页面已用季标签行分季时关掉，格子只留「第N集」。 */
    public void setSuffixEnabled(boolean enabled) {
        if (suffixEnabled == enabled) return;
        suffixEnabled = enabled;
        notifyDataSetChanged();
    }

    /** 开启分页并回到第一页；{@code size <= 0} 关闭分页。 */
    public void setPageSize(int size) {
        pageSize = Math.max(size, 0);
        page = 0;
        notifyDataSetChanged();
    }

    public int getPage() {
        return page;
    }

    public int getPageCount() {
        if (pageSize <= 0 || mItems.isEmpty()) return 1;
        return (mItems.size() + pageSize - 1) / pageSize;
    }

    /** 切到指定页；越界压到首/末页，页码没变时什么都不刷。 */
    public void setPage(int index) {
        int target = Math.max(0, Math.min(index, getPageCount() - 1));
        if (target == page) return;
        page = target;
        notifyDataSetChanged();
    }

    /** 当前页第一项在整表里的下标。 */
    public int getPageStart() {
        return pageSize <= 0 ? 0 : page * pageSize;
    }

    /** 整表下标落在第几页。 */
    public int getPageOf(int position) {
        if (pageSize <= 0 || position < 0) return 0;
        return position / pageSize;
    }

    /** 整表下标换算成当前页内的下标（用于页内滚动定位）。 */
    public int getPagePosition(int position) {
        return Math.max(0, position - getPageStart());
    }

    /** 整表条数（不受分页影响，用于下载全剧等场景）。 */
    public int getTotalCount() {
        return mItems.size();
    }

    /** 当前选中项在整表里的下标，没有选中项时取 0。 */
    public int getPosition() {
        for (int i = 0; i < mItems.size(); i++) if (mItems.get(i).isSelected()) return i;
        return 0;
    }

    /** RecyclerView 需要的条数：分页时只给当前页这一段。 */
    @Override
    public int getItemCount() {
        if (pageSize <= 0) return mItems.size();
        return Math.max(0, Math.min(pageSize, mItems.size() - getPageStart()));
    }

    @Override
    public int getItemViewType(int position) {
        return viewType;
    }

    @Override
    public void onBindViewHolder(@NonNull BaseEpisodeHolder holder, int position) {
        int index = getPageStart() + position;
        if (index < 0 || index >= mItems.size()) return;
        Episode item = mItems.get(index);
        holder.initView(item, suffixEnabled && duplicates.contains(EpisodeLabel.of(item)));
    }

    @NonNull
    @Override
    public BaseEpisodeHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        if (viewType == ViewType.GRID_POPUP) {
            return new EpisodePopupHolder(AdapterEpisodePopupBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false), listener);
        } else {
            return new EpisodeGridHolder(AdapterEpisodeGridBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false), listener);
        }
    }
}
