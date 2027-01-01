package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Class;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.databinding.AdapterTypeBinding;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

public class TypeAdapter extends RecyclerView.Adapter<TypeAdapter.ViewHolder> {

    /** 首页伪分类的 typeId：分类条上它不是站点真实分类。 */
    private static final String HOME_ID = "home";

    private final OnClickListener listener;
    private final List<Class> mItems;

    public TypeAdapter(OnClickListener listener) {
        this.listener = listener;
        this.mItems = new ArrayList<>();
    }

    public interface OnClickListener {

        void onItemClick(int position, Class item);
    }

    private Class home() {
        Class type = new Class();
        type.setTypeName(ResUtil.getString(R.string.vod_home));
        type.setTypeId(HOME_ID);
        return type;
    }

    public void clear() {
        mItems.clear();
        notifyDataSetChanged();
    }

    public void addAll(Result result) {
        List<Class> types = result.getTypes();
        // 同一批分类重复投递（缓存先顶上 + 后台静默刷新、或一次重建里两路事件）时忽略，
        // 否则「推荐」会被插两遍，分类条上出现两个推荐。
        if (sameTypes(types)) return;
        mItems.clear();
        mItems.addAll(types);
        if (!result.getList().isEmpty()) mItems.add(0, home());
        if (!mItems.isEmpty()) mItems.get(0).setSelected(true);
        notifyDataSetChanged();
    }

    /** 当前分类列表（跳过开头伪装的首页项）与即将加入的分类是否完全一致。 */
    private boolean sameTypes(List<Class> types) {
        int offset = !mItems.isEmpty() && HOME_ID.equals(mItems.get(0).getTypeId()) ? 1 : 0;
        if (mItems.size() - offset != types.size()) return false;
        for (int i = 0; i < types.size(); i++) {
            Class next = types.get(i);
            if (next == null || !next.getTypeId().equals(mItems.get(offset + i).getTypeId())) return false;
        }
        return true;
    }

    public void setSelected(int position) {
        // 分类数量随点播地址切换会变，pager 回调可能晚于数据变化带着旧下标进来，越界时直接忽略。
        if (position < 0 || position >= mItems.size()) return;
        for (Class item : mItems) item.setSelected(false);
        mItems.get(position).setSelected(true);
        notifyItemRangeChanged(0, mItems.size());
    }

    /** 取某个分类；越界返回 null，避免上层拿旧下标取分类时把进程带走。 */
    public Class get(int position) {
        return position < 0 || position >= mItems.size() ? null : mItems.get(position);
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterTypeBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Class item = mItems.get(position);
        holder.binding.text.setText(item.getTypeName());
        holder.binding.text.setSelected(item.isSelected());
        holder.binding.text.setOnClickListener(v -> listener.onItemClick(position, item));
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterTypeBinding binding;

        ViewHolder(@NonNull AdapterTypeBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}