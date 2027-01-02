package com.fongmi.android.tv.ui.dialog;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogPlayTrimBinding;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;

/**
 * 播放器的「片头 / 片尾」侧滑面板。
 *
 * <p>两条进度条都以本集总时长为量程：片头从左往右拖，片尾从右往左拖（滑块停在最右＝不设片尾）。
 * 拖动只是改预览值，不等于生效：值有变动时右上角按钮从「完成」变成高亮的「保存」，
 * 按下去还要过一次确认对话框才真正写进历史，改回原值时按钮自动退回「完成」。</p>
 */
public final class PlayTrimDialog extends BaseSideSheetDialog {

    /** 提交回调：值即视频时间轴上的毫秒位置，0 表示恢复默认（不跳过）。 */
    public interface Listener {

        void onTrimOpening(long positionMs);

        void onTrimEnding(long positionMs);
    }

    private static final String EXTRA_DURATION = "duration";
    private static final String EXTRA_OPENING = "opening";
    private static final String EXTRA_ENDING = "ending";

    private Listener listener;
    private DialogPlayTrimBinding binding;

    /** 总时长，毫秒；进度条按秒取值，毫秒级的 step 会让拖动完全不可控。 */
    private long durationMs;
    private int total;

    /** 打开面板时的原始设置（秒）：片头 0 表示未设置，片尾 = 总时长表示未设置。 */
    private int origOpening;
    private int origEnding;
    /** 当前预览值（秒），只有确认后才写到播放器。 */
    private int pendingOpening;
    private int pendingEnding;

    private ColorStateList actionTint;
    private ColorStateList actionTextColors;

    public static PlayTrimDialog create() {
        return new PlayTrimDialog();
    }

    public PlayTrimDialog listener(Listener listener) {
        this.listener = listener;
        return this;
    }

    /** 面板以「总时长 / 已设置的片头 / 已设置的片尾」为输入，单位毫秒。 */
    public PlayTrimDialog params(long duration, long opening, long ending) {
        Bundle args = new Bundle();
        args.putLong(EXTRA_DURATION, duration);
        args.putLong(EXTRA_OPENING, opening);
        args.putLong(EXTRA_ENDING, ending);
        setArguments(args);
        return this;
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected int getWidth() {
        return Math.min(ResUtil.dp2px(420), (int) (ResUtil.getScreenWidth() * 0.86f));
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return binding = DialogPlayTrimBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        Bundle args = getArguments();
        durationMs = Math.max(1000L, args == null ? 0 : args.getLong(EXTRA_DURATION, 0));
        total = (int) Math.max(1, Math.round(durationMs / 1000d));
        origOpening = seconds(args == null ? 0 : args.getLong(EXTRA_OPENING, 0));
        long ending = args == null ? 0 : args.getLong(EXTRA_ENDING, 0);
        // 片尾按「播到哪儿跳下一集」存；没设过时滑块停在最右端，也就是本集总时长处。
        origEnding = ending <= 0 ? total : Math.min(total, seconds(ending));
        pendingOpening = origOpening;
        pendingEnding = origEnding;

        binding.openingSlider.setValueTo(total);
        binding.endingSlider.setValueTo(total);
        binding.openingSlider.setValue(pendingOpening);
        binding.endingSlider.setValue(pendingEnding);

        binding.openingSlider.addOnChangeListener((bar, value, fromUser) -> {
            pendingOpening = Math.round(value);
            updateOpeningValue();
            updateAction();
        });
        binding.endingSlider.addOnChangeListener((bar, value, fromUser) -> {
            pendingEnding = Math.round(value);
            updateEndingValue();
            updateAction();
        });

        actionTint = binding.close.getBackgroundTintList();
        actionTextColors = binding.close.getTextColors();
        updateOpeningValue();
        updateEndingValue();
        updateAction();
    }

    @Override
    protected void initEvent() {
        binding.close.setOnClickListener(view -> onAction());
        binding.reset.setOnClickListener(view -> reset());
    }

    /** 毫秒转秒，负值（TIME_UNSET / AUTO_SKIP）与 0 一律当未设置。 */
    private int seconds(long ms) {
        return ms <= 0 ? 0 : (int) Math.min(Integer.MAX_VALUE, Math.round(ms / 1000d));
    }

    private void updateOpeningValue() {
        binding.openingValue.setText(valueText(pendingOpening));
    }

    private void updateEndingValue() {
        // 片尾滑块停在最右端即未设置；其余位置显示的是「播到哪儿跳下一集」的那个时间点。
        binding.endingValue.setText(pendingEnding >= total ? getString(R.string.play_trim_unset) : valueText(pendingEnding));
    }

    private String valueText(int seconds) {
        return seconds <= 0 ? getString(R.string.play_trim_unset) : Util.timeMs(seconds * 1000L);
    }

    private boolean dirty() {
        return pendingOpening != origOpening || pendingEnding != origEnding;
    }

    /** 有改动才把「完成」换成高亮的「保存」，改回原值就退回普通按钮；恢复按钮跟着一起显隐。 */
    private void updateAction() {
        boolean dirty = dirty();
        binding.reset.setVisibility(dirty ? View.VISIBLE : View.GONE);
        binding.close.setText(dirty ? R.string.play_trim_save : R.string.player_setting_done);
        if (dirty) {
            int accent = MaterialColors.getColor(binding.close, R.attr.palette_accent);
            binding.close.setBackgroundTintList(ColorStateList.valueOf(accent));
            binding.close.setTextColor(Color.WHITE);
        } else {
            binding.close.setBackgroundTintList(actionTint);
            binding.close.setTextColor(actionTextColors);
        }
    }

    /** 恢复重设：把两条进度条拉回打开面板时的值，改动标记随之清掉（不落库，等于取消改动）。 */
    private void reset() {
        binding.openingSlider.setValue(origOpening);
        binding.endingSlider.setValue(origEnding);
        pendingOpening = origOpening;
        pendingEnding = origEnding;
        updateOpeningValue();
        updateEndingValue();
        updateAction();
    }

    private void onAction() {
        // 没改动＝只是看完就走，直接关面板；有改动才走「确认→保存」。
        if (!dirty()) {
            dismiss();
            return;
        }
        if (!validate()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.play_trim_confirm_title)
                .setMessage(confirmMessage())
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> commit())
                .show();
    }

    /** 与播放器同一条校验：片头只能设在前 N 分钟，片尾只能设在结尾前 N 分钟，超了就只提示不改。 */
    private boolean validate() {
        long limit = Constant.getOpEdLimit(durationMs);
        if (pendingOpening > 0 && pendingOpening != origOpening && pendingOpening * 1000L > limit) {
            Notify.show(getString(R.string.play_op_limit, Util.timeMs(limit)));
            return false;
        }
        if (pendingEnding < total && pendingEnding != origEnding && durationMs - pendingEnding * 1000L > limit) {
            Notify.show(getString(R.string.play_ed_limit, Util.timeMs(limit)));
            return false;
        }
        return true;
    }

    /** 确认框只列真正变动的那几行，改了什么一眼能对上。 */
    private CharSequence confirmMessage() {
        StringBuilder text = new StringBuilder(getString(R.string.play_trim_confirm_note));
        if (pendingOpening != origOpening) {
            text.append('\n').append(getString(R.string.play_trim_confirm_op, valueText(pendingOpening)));
        }
        if (pendingEnding != origEnding) {
            text.append('\n').append(getString(R.string.play_trim_confirm_ed, pendingEnding >= total
                    ? getString(R.string.play_trim_unset) : valueText(pendingEnding)));
        }
        return text;
    }

    private void commit() {
        if (listener != null) {
            if (pendingOpening != origOpening) listener.onTrimOpening(pendingOpening <= 0 ? 0 : pendingOpening * 1000L);
            if (pendingEnding != origEnding) listener.onTrimEnding(pendingEnding >= total ? 0 : pendingEnding * 1000L);
        }
        dismiss();
    }
}
