package com.fongmi.android.tv.ui.base;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.bean.Episode;

public abstract class BaseEpisodeHolder extends RecyclerView.ViewHolder {

    public BaseEpisodeHolder(@NonNull View itemView) {
        super(itemView);
    }

    public abstract void initView(Episode item);

    /**
     * 同一批剧集里短名撞车（如「国语第1集 / 粤语第1集」都压成「第1集」）时，
     * 适配器传 {@code distinct=true}，holder 据此给这一条补区分后缀。
     */
    public void initView(Episode item, boolean distinct) {
        initView(item);
    }
}
