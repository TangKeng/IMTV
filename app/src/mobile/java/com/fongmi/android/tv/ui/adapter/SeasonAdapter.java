package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.databinding.AdapterSeasonBinding;
import com.fongmi.android.tv.utils.EpisodeSeason;

import java.util.ArrayList;
import java.util.List;

/**
 * 选集上方的季标签行：一条线路里混了多季时，点哪季只看哪季。
 * 只在 {@link EpisodeSeason#split} 能可靠切开时才出现，否则整行隐藏、选集照旧整表显示。
 */
public class SeasonAdapter extends RecyclerView.Adapter<SeasonAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final List<EpisodeSeason.Group> mItems = new ArrayList<>();
    private int selected = 0;

    public SeasonAdapter(OnClickListener listener) {
        this.listener = listener;
    }

    public interface OnClickListener {

        void onItemClick(int index);
    }

    public void addAll(List<EpisodeSeason.Group> items) {
        mItems.clear();
        mItems.addAll(items);
        selected = Math.max(0, Math.min(selected, mItems.size() - 1));
        notifyDataSetChanged();
    }

    public void setSelected(int index) {
        int target = Math.max(0, Math.min(index, Math.max(mItems.size() - 1, 0)));
        if (target == selected) return;
        selected = target;
        notifyItemRangeChanged(0, mItems.size());
    }

    public int getSelected() {
        return selected;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterSeasonBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        EpisodeSeason.Group item = mItems.get(position);
        boolean active = position == selected;
        // 和下载管理页的 TabLayout 一个观感：字色/下划线都由各自的 selected 状态驱动，
        // 三个 view 都要跟着走，否则点一下只有字变色、下划线不动
        holder.binding.getRoot().setSelected(active);
        holder.binding.text.setText(item.label());
        holder.binding.text.setSelected(active);
        holder.binding.indicator.setSelected(active);
        holder.binding.getRoot().setOnClickListener(v -> listener.onItemClick(holder.getBindingAdapterPosition()));
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterSeasonBinding binding;

        ViewHolder(@NonNull AdapterSeasonBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
