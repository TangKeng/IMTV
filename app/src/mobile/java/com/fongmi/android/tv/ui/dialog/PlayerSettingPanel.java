package com.fongmi.android.tv.ui.dialog;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;

import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ViewSettingDanmakuBinding;
import com.fongmi.android.tv.databinding.ViewSettingPlayerBinding;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 「播放设置」内容面板的绑定逻辑。
 *
 * <p>界面只有一份 {@code view_setting_player}：设置页对话框与播放器侧滑面板复用同一套
 * 状态刷新与点击处理，宿主只负责容器（对话框 / 侧滑）；解码与预加载仍按场景分流到子页，
 * 定时关闭与预加载各自只在有意义的场景显示。</p>
 */
final class PlayerSettingPanel {

    private final ViewSettingPlayerBinding binding;
    private final Fragment host;
    private final PlayerSettingDialog.Listener listener;
    private final boolean inPlayer;
    private String[] background;

    PlayerSettingPanel(ViewSettingPlayerBinding binding, Fragment host, PlayerSettingDialog.Listener listener, boolean inPlayer) {
        this.binding = binding;
        this.host = host;
        this.listener = listener;
        this.inPlayer = inPlayer;
    }

    void bind() {
        // 预加载是设置页的全局项，播放器内没有对应子页，直接不展示该行
        binding.preload.setVisibility(inPlayer ? View.GONE : View.VISIBLE);
        // 定时关闭需要播放上下文，只在播放器里出现
        binding.timer.setVisibility(inPlayer ? View.VISIBLE : View.GONE);
        binding.render.setOnClickListener(view -> setRender());
        binding.decode.setOnClickListener(view -> onDecode());
        binding.autoPlay.setOnClickListener(view -> setAutoPlay());
        binding.preload.setOnClickListener(view -> onPreload());
        binding.adblock.setOnClickListener(view -> setAdblock());
        binding.background.setOnClickListener(view -> setBackground());
        binding.libass.setOnClickListener(view -> setLibass());
        binding.buffer.setOnClickListener(view -> BufferDialog.show(host));
        binding.ua.setOnClickListener(view -> UaDialog.show(host));
        binding.danmaku.setOnClickListener(view -> showDanmaku());
        binding.timer.setOnClickListener(view -> onTimer());
        bindColumn(binding.episodeColumnInput, "episode_column", PlayerSetting.DEFAULT_EPISODE_COLUMN, PlayerSetting.MAX_EPISODE_COLUMN);
        bindColumn(binding.downloadColumnInput, "download_column", PlayerSetting.DEFAULT_DOWNLOAD_COLUMN, PlayerSetting.MAX_DOWNLOAD_COLUMN);
        refresh();
    }

    /**
     * 列数设置就地编辑：输入即写回偏好，清空写入 0（各列表读到时回落默认值）。
     *
     * <p>输入框的占位文案直接显示该列表的默认列数（剧集 2 / 下载 5），不留「默认」这种虚词；
     * 输入超过上限时立刻回填成上限，界面上的数字始终等于实际生效的列数。</p>
     */
    private void bindColumn(EditText input, String key, int def, int max) {
        input.setHint(String.valueOf(def));
        input.setText(PlayerSetting.getColumnText(key, max));
        input.addTextChangedListener(new TextWatcher() {

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String text = s.toString().trim();
                int column = PlayerSetting.putColumnText(key, text, max);
                // 超上限按上限显示；填 0 与非法输入等于「用默认」，清空让占位数字露出来
                String display = column > 0 ? String.valueOf(column) : "";
                if (!display.equals(text)) {
                    input.setText(display);
                    input.setSelection(display.length());
                }
            }
        });
    }

    void setBuffer(int times) {
        binding.bufferText.setText(String.valueOf(times));
        PlayerSetting.putBuffer(times);
    }

    void setUa(String ua) {
        Setting.putUa(ua);
    }

    private void refresh() {
        binding.adblockText.setText(Setting.getSwitch(Setting.isAdblock()));
        binding.libassText.setText(Setting.getSwitch(PlayerSetting.isLibass()));
        binding.autoPlayText.setText(Setting.getSwitch(PlayerSetting.isAutoPlay()));
        binding.bufferText.setText(String.valueOf(PlayerSetting.getBuffer()));
        background = ResUtil.getStringArray(R.array.select_background);
        binding.backgroundText.setText(background[PlayerSetting.getBackground()]);
        setRenderText();
    }

    private void setRender() {
        PlayerSetting.putRender((PlayerSetting.getRender() + 1) % ResUtil.getStringArray(R.array.select_render).length);
        setRenderText();
    }

    private void setRenderText() {
        String[] render = ResUtil.getStringArray(R.array.select_render);
        binding.renderText.setText(render[PlayerSetting.getRender()]);
    }

    private void setAutoPlay() {
        PlayerSetting.putAutoPlay(!PlayerSetting.isAutoPlay());
        binding.autoPlayText.setText(Setting.getSwitch(PlayerSetting.isAutoPlay()));
    }

    private void setAdblock() {
        Setting.putAdblock(!Setting.isAdblock());
        binding.adblockText.setText(Setting.getSwitch(Setting.isAdblock()));
    }

    private void setLibass() {
        PlayerSetting.putLibass(!PlayerSetting.isLibass());
        binding.libassText.setText(Setting.getSwitch(PlayerSetting.isLibass()));
    }

    private void setBackground() {
        new MaterialAlertDialogBuilder(context()).setTitle(R.string.player_background).setNegativeButton(R.string.dialog_negative, null).setSingleChoiceItems(background, PlayerSetting.getBackground(), (dialog, which) -> {
            binding.backgroundText.setText(background[which]);
            PlayerSetting.putBackground(which);
            dialog.dismiss();
        }).show();
    }

    /** 弹幕设置以对话框形式展开，内容与弹幕设置页一致，不再跳页。 */
    private void showDanmaku() {
        ViewSettingDanmakuBinding danmaku = ViewSettingDanmakuBinding.inflate(LayoutInflater.from(context()));
        new DanmakuLoadPanel(danmaku).bind();
        new MaterialAlertDialogBuilder(context())
                .setTitle(R.string.setting_danmaku)
                .setView(danmaku.getRoot())
                .setPositiveButton(R.string.player_setting_done, null)
                .show();
    }

    private void onDecode() {
        // 先收起当前面板，再由宿主决定进入解码设置页还是播放器内的解码弹窗
        dismissHost();
        if (listener != null) listener.onDecode();
    }

    private void onPreload() {
        dismissHost();
        if (listener != null) listener.onPreload();
    }

    /** 定时关闭沿用播放器原来的入口：先开定时弹窗，再收起当前面板。 */
    private void onTimer() {
        if (host.getActivity() instanceof FragmentActivity activity) TimerDialog.create().show(activity);
        dismissHost();
    }

    private void dismissHost() {
        if (host instanceof DialogFragment dialog) dialog.dismiss();
    }

    private Context context() {
        return binding.getRoot().getContext();
    }
}
