package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.VodGroup;
import com.fongmi.android.tv.databinding.AdapterVodGroupBinding;

import java.util.ArrayList;
import java.util.List;

/** 管理组列表：命名、地址、切换配置摘要，以及编辑/删除与「当前使用」标记。 */
public class VodGroupAdapter extends RecyclerView.Adapter<VodGroupAdapter.Holder> {

    public interface Listener {
        void onApply(VodGroup group);

        void onEdit(VodGroup group);

        void onDelete(VodGroup group);
    }

    private final Listener listener;
    private final List<VodGroup> items = new ArrayList<>();
    private String currentUrl;

    public VodGroupAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setItems(List<VodGroup> groups, String currentUrl) {
        this.currentUrl = currentUrl;
        items.clear();
        items.addAll(groups);
        notifyDataSetChanged();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(AdapterVodGroupBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class Holder extends RecyclerView.ViewHolder {
        private final AdapterVodGroupBinding binding;

        Holder(AdapterVodGroupBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(VodGroup group) {
            binding.name.setText(group.getDesc());
            binding.url.setText(group.getUrl());
            binding.homeTag.setText(App.get().getString(R.string.vod_group_home_tag, homeOf(group)));
            binding.parseTag.setText(App.get().getString(R.string.vod_group_parse_tag, parseOf(group)));
            boolean current = !group.getUrl().isEmpty() && group.getUrl().equals(currentUrl);
            binding.current.setVisibility(current ? View.VISIBLE : View.GONE);
            // 左侧竖条：使用中的显示主题朱砂色，其余显示中性灰
            binding.getRoot().setBackgroundResource(current ? R.drawable.shape_current_card : R.drawable.shape_group_card);
            binding.edit.setOnClickListener(v -> listener.onEdit(group));
            binding.delete.setOnClickListener(v -> listener.onDelete(group));
            // 点整行直接应用切换，编辑/删除按钮不触发（子 View 的点击不会向下传递）。
            binding.getRoot().setOnClickListener(v -> listener.onApply(group));
        }

        private String homeOf(VodGroup group) {
            return group.getHome().isEmpty() ? App.get().getString(R.string.vod_group_default) : group.getHome();
        }

        private String parseOf(VodGroup group) {
            return group.getParse().isEmpty() ? App.get().getString(R.string.vod_group_default) : group.getParse();
        }
    }
}
