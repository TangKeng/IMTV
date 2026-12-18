package com.fongmi.android.tv.ui.dialog;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ViewSettingDanmakuBinding;
import com.fongmi.android.tv.setting.DanmakuSetting;
import com.fongmi.android.tv.setting.Setting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;

/**
 * 「弹幕设置」内容面板：载入开关、弹幕接口、自动匹配、蜘蛛优先。
 * 布局为公有的 {@code view_setting_danmaku}，由 {@link DanmakuLoadDialog} 承载弹出。
 */
final class DanmakuLoadPanel {

    private final ViewSettingDanmakuBinding binding;

    DanmakuLoadPanel(ViewSettingDanmakuBinding binding) {
        this.binding = binding;
    }

    void bind() {
        binding.danmakuLoad.setOnClickListener(view -> setLoad());
        binding.danmakuApi.setOnClickListener(view -> editApi());
        binding.danmakuAuto.setOnClickListener(view -> setAuto());
        binding.danmakuSpider.setOnClickListener(view -> setSpider());
        refresh();
    }

    private void refresh() {
        Context context = context();
        binding.danmakuLoadText.setText(Setting.getSwitch(DanmakuSetting.isLoad()));
        binding.danmakuApiText.setText(context.getString(hasApi() ? R.string.yes : R.string.none));
        binding.danmakuAutoText.setText(Setting.getSwitch(DanmakuSetting.isAuto()));
        binding.danmakuSpiderText.setText(Setting.getSwitch(DanmakuSetting.isSpiderFirst()));
        binding.danmakuApi.setVisibility(DanmakuSetting.isLoad() ? View.VISIBLE : View.GONE);
        binding.danmakuAuto.setVisibility(canAuto() ? View.VISIBLE : View.GONE);
        binding.danmakuSpider.setVisibility(canAuto() && DanmakuSetting.isAuto() ? View.VISIBLE : View.GONE);
    }

    private boolean hasApi() {
        return !TextUtils.isEmpty(DanmakuSetting.getEffectiveApiUrl());
    }

    private boolean canAuto() {
        return DanmakuSetting.isLoad() && hasApi();
    }

    private void setLoad() {
        DanmakuSetting.putLoad(!DanmakuSetting.isLoad());
        refresh();
    }

    private void setAuto() {
        DanmakuSetting.putAuto(!DanmakuSetting.isAuto());
        refresh();
    }

    private void setSpider() {
        DanmakuSetting.putSpiderFirst(!DanmakuSetting.isSpiderFirst());
        refresh();
    }

    private void editApi() {
        Context context = context();
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_single_input, null);
        TextInputEditText text = view.findViewById(R.id.text);
        text.setText(DanmakuSetting.getEffectiveApiUrl());
        text.setSelection(text.length());
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.danmaku_api)
                .setView(view)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    DanmakuSetting.putApiUrl(text.getText().toString().trim());
                    refresh();
                })
                .show();
    }

    private Context context() {
        return binding.getRoot().getContext();
    }
}
