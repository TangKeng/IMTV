package com.fongmi.android.tv.ui.holder;

import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.databinding.AdapterEpisodePopupBinding;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.base.BaseEpisodeHolder;
import com.fongmi.android.tv.utils.EpisodeLabel;

public class EpisodePopupHolder extends BaseEpisodeHolder {

    private final EpisodeAdapter.OnClickListener listener;
    private final AdapterEpisodePopupBinding binding;
    private Episode item;

    public EpisodePopupHolder(@NonNull AdapterEpisodePopupBinding binding, EpisodeAdapter.OnClickListener listener) {
        super(binding.getRoot());
        this.binding = binding;
        this.listener = listener;
        // 点击回调在构造时挂一次，避免每次绑定都新建一个监听器
        binding.text.setOnClickListener(v -> {
            if (item != null) listener.onItemClick(item);
        });
    }

    @Override
    public void initView(Episode item) {
        initView(item, false);
    }

    @Override
    public void initView(Episode item, boolean distinct) {
        this.item = item;
        binding.text.setSelected(item.isSelected());
        String text = EpisodeLabel.of(item, distinct);
        // 滚动复用同一 holder 时文本多半没变，省掉一次 setText 触发的重排
        if (!TextUtils.equals(text, binding.text.getText())) binding.text.setText(text);
    }
}
