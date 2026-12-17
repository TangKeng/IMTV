package com.fongmi.android.tv.ui.custom;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * 首次配置引导层：在目标控件外画一圈朱砂描边高亮，并在它下方挂一颗会呼吸浮动的提示气泡。
 *
 * <p>整层（含子控件）都不可点击，触摸直接穿透到下面真正的那一行，用户可以边看提示边点。
 * 页面切换、面板隐藏或 6 秒超时都会自动移除，不需要调用方额外管理生命周期。</p>
 */
public class GuideOverlay extends FrameLayout {

    private static final long AUTO_DISMISS_MS = 6000L;

    private final View ring;
    private final TextView label;
    private final ObjectAnimator pulse;
    private final ObjectAnimator bob;
    private final Runnable autoDismiss = this::dismiss;

    private GuideOverlay(Context context) {
        super(context);
        setClickable(false);
        ring = new View(context);
        ring.setClickable(false);
        ring.setBackgroundResource(R.drawable.shape_guide_ring);
        addView(ring);
        label = new TextView(context);
        label.setClickable(false);
        label.setBackgroundResource(R.drawable.shape_guide_bubble);
        label.setTextColor(ContextCompat.getColor(context, R.color.white));
        label.setTextSize(13);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setPadding(dp(14), dp(7), dp(14), dp(7));
        label.setElevation(dp(6));
        addView(label);
        pulse = ObjectAnimator.ofFloat(ring, View.ALPHA, 1f, 0.32f);
        pulse.setDuration(850);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        bob = ObjectAnimator.ofFloat(label, View.TRANSLATION_Y, 0f, -dp(6));
        bob.setDuration(760);
        bob.setRepeatCount(ValueAnimator.INFINITE);
        bob.setRepeatMode(ValueAnimator.REVERSE);
    }

    /** 在 Activity 窗口最上层挂一层引导，指向 target；返回值可用于提前收掉。 */
    public static GuideOverlay show(Activity activity, View target, CharSequence text) {
        ViewGroup root = activity == null ? null : activity.findViewById(android.R.id.content);
        if (root == null || target == null) return null;
        GuideOverlay overlay = new GuideOverlay(activity);
        root.addView(overlay, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // 等这一帧布局完成再取坐标，目标可能刚随页面切换滚到位
        overlay.post(() -> overlay.bind(target, text));
        return overlay;
    }

    private void bind(View target, CharSequence text) {
        if (getParent() == null) return;
        label.setText(text);
        if (getWidth() == 0) {
            post(() -> bind(target, text));
            return;
        }
        layoutOn(target);
        pulse.start();
        bob.start();
        removeCallbacks(autoDismiss);
        postDelayed(autoDismiss, AUTO_DISMISS_MS);
    }

    /** 目标与整层都按窗口坐标计算，滚动容器里也不会偏。 */
    private void layoutOn(View target) {
        int[] from = new int[2];
        int[] origin = new int[2];
        target.getLocationInWindow(from);
        getLocationInWindow(origin);
        int left = from[0] - origin[0];
        int top = from[1] - origin[1];
        int width = target.getWidth();
        int height = target.getHeight();
        int inset = dp(5);

        LayoutParams ringParams = new LayoutParams(width + inset * 2, height + inset * 2);
        ringParams.leftMargin = left - inset;
        ringParams.topMargin = top - inset;
        ring.setLayoutParams(ringParams);

        label.measure(MeasureSpec.makeMeasureSpec(Math.max(0, getWidth() - dp(24)), MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int labelWidth = label.getMeasuredWidth();
        LayoutParams labelParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        labelParams.leftMargin = Math.max(dp(12), Math.min(left + (width - labelWidth) / 2, getWidth() - labelWidth - dp(12)));
        labelParams.topMargin = top + height + dp(10);
        label.setLayoutParams(labelParams);
    }

    public void dismiss() {
        removeCallbacks(autoDismiss);
        pulse.cancel();
        bob.cancel();
        if (getParent() instanceof ViewGroup parent) parent.removeView(this);
    }

    private int dp(int value) {
        return ResUtil.dp2px(value);
    }
}
