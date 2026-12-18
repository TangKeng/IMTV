package com.fongmi.android.tv.ui.adapter;

import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.databinding.ItemThemeStyleBinding;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.ThemeStyle;
import com.fongmi.android.tv.utils.ResUtil;

public class ThemeStyleAdapter extends RecyclerView.Adapter<ThemeStyleAdapter.ViewHolder> {

    private final OnClickListener listener;
    private final ThemeStyle[] items = ThemeStyle.values();
    private final int selected;

    public ThemeStyleAdapter(OnClickListener listener) {
        this.listener = listener;
        this.selected = Setting.getThemeStyle();
    }

    public interface OnClickListener {

        void onItemClick(ThemeStyle style);
    }

    @Override
    public int getItemCount() {
        return items.length;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemThemeStyleBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        ThemeStyle style = items[position];
        holder.binding.name.setText(style.getNameRes());
        // 四色小色板：底色 / 表面色 / 强调色 / 墨色，一眼能看出这套风格的整体气质
        setDot(holder.binding.dotBackground, style.getBackground(), style.getInk());
        setDot(holder.binding.dotSurface, style.getSurface(), style.getInk());
        setDot(holder.binding.dotAccent, style.getAccent(), style.getInk());
        setDot(holder.binding.dotInk, style.getInk(), style.getInk());
        holder.binding.check.setVisibility(selected == position ? View.VISIBLE : View.INVISIBLE);
        holder.binding.getRoot().setOnClickListener(v -> listener.onItemClick(style));
    }

    private void setDot(View view, int color, int stroke) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        // 描边取该风格自己的墨色，浅底与深底的小圆点都能看清边界
        dot.setStroke(ResUtil.dp2px(1), (stroke & 0x00FFFFFF) | 0x40000000);
        view.setBackground(dot);
    }

    public class ViewHolder extends RecyclerView.ViewHolder {

        private final ItemThemeStyleBinding binding;

        ViewHolder(@NonNull ItemThemeStyleBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
