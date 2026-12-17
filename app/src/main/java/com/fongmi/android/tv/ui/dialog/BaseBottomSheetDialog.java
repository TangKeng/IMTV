package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.activity.ComponentDialog;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.ui.activity.PlayerDialogHost;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.sidesheet.SideSheetDialog;

/**
 * 底部弹出对话框的基类。
 *
 * <p>播放器里弹出的面板统一改成右侧滑出（{@link SideSheetDialog}）：播放画面常驻横屏，
 * 底部弹层会压住字幕和进度条，右侧滑出只在右边占一条，观感与「播放设置」一致。
 * 判定沿用 {@link #isPlayerDialog()}（mobile 播放器内 + player_dialog_margin 开关），
 * 因此同一批对话框在设置页等其它位置仍是底部弹层。</p>
 */
public abstract class BaseBottomSheetDialog extends BottomSheetDialogFragment {

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            onBackInvoked();
        }
    };

    protected abstract ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container);

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        if (useSideSheet()) return createSideSheet();
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        Window window = dialog.getWindow();
        if (window == null) return dialog;
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Util.isFullscreen(getActivity())) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        return dialog;
    }

    /** 播放器内的弹窗走右侧滑出，其它场景保持底部弹层。 */
    private boolean useSideSheet() {
        return isPlayerDialog();
    }

    private SideSheetDialog createSideSheet() {
        SideSheetDialog dialog = new SideSheetDialog(requireContext());
        dialog.getBehavior().setDraggable(false);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            if (Util.isFullscreen(getActivity())) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        // SideSheetDialog 不是 ComponentDialog，拿不到它的 OnBackPressedDispatcher；
        // 需要多级返回的弹窗（选集分页、搜索步骤等）在这里拦一次返回键。
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_BACK || event.getAction() != KeyEvent.ACTION_UP) return false;
            if (!backCallback.isEnabled()) return false;
            onBackInvoked();
            return true;
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return getBinding(inflater, container).getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        setupBackDispatcher();
        initView();
        initEvent();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (getDialog() instanceof SideSheetDialog) {
            applySideWidth();
            return;
        }
        applyPlayerWindow();
        setSheet((BottomSheetDialog) requireDialog());
    }

    /** 播放器侧滑抽屉宽度：与「播放设置」面板一致，竖屏也不取半屏。 */
    protected int getSideWidth() {
        return Math.min(ResUtil.dp2px(420), (int) (ResUtil.getScreenWidth(requireContext()) * 0.86f));
    }

    /** 侧滑宽度：抽屉行为可能在布局后重设宽度，故布局完成再应用一次。 */
    private void applySideWidth() {
        FrameLayout sheet = getDialog() == null ? null : getDialog().findViewById(com.google.android.material.R.id.m3_side_sheet);
        if (sheet == null) return;
        final int width = getSideWidth();
        ViewGroup.LayoutParams params = sheet.getLayoutParams();
        params.width = width;
        sheet.setLayoutParams(params);
        sheet.post(() -> {
            if (!isResumed() || getDialog() == null) return;
            ViewGroup.LayoutParams lp = sheet.getLayoutParams();
            if (lp.width != width) {
                lp.width = width;
                sheet.setLayoutParams(lp);
            }
        });
    }

    /**
     * 播放器弹窗：把对话框窗口本身设为屏高 90% 并靠底部对齐，
     * 顶部即稳定留出 10% 空隙。比只设置 BottomSheetBehavior.maxHeight 更可靠
     * （后者会被 WindowInsets/导航栏重新计算，导致实际上边距偏小）。
     */
    private void applyPlayerWindow() {
        if (!isPlayerDialog() || getDialog() == null) return;
        Window window = getDialog().getWindow();
        if (window == null) return;
        int height = (int) (ResUtil.getScreenHeight(requireContext()) * 0.9f);
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, height);
        window.setGravity(Gravity.BOTTOM);
    }

    protected void initView() {
    }

    protected void initEvent() {
    }

    protected void onBackInvoked() {
    }

    protected final void setBackCallbackEnabled(boolean enabled) {
        backCallback.setEnabled(enabled);
    }

    protected int getMaxHeight() {
        return 0;
    }

    private void setSheet(BottomSheetDialog dialog) {
        FrameLayout sheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (sheet == null) return;
        applyPlayerMargin(sheet);
        BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(sheet);
        setHeight(sheet, behavior);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setSkipCollapsed(true);
    }

    /** 是否为播放器弹出的对话框（需应用统一边距）。 */
    private boolean isPlayerDialog() {
        return getActivity() instanceof PlayerDialogHost && getResources().getBoolean(com.fongmi.android.tv.R.bool.player_dialog_margin);
    }

    /** 播放器弹出的对话框左右各留 10% 边距；其它页面及 leanback 保持原样。 */
    private void applyPlayerMargin(FrameLayout sheet) {
        if (!isPlayerDialog()) return;
        int margin = (int) (ResUtil.getScreenWidth(requireContext()) * 0.1f);
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) sheet.getLayoutParams();
        params.leftMargin = margin;
        params.rightMargin = margin;
        sheet.setLayoutParams(params);
    }

    private void setHeight(FrameLayout sheet, BottomSheetBehavior<FrameLayout> behavior) {
        // 播放器弹窗的上边距由窗口高度（90%）+ 底部对齐决定，这里不再压缩内容高度。
        if (isPlayerDialog()) return;
        int maxHeight = getMaxHeight();
        if (maxHeight <= 0) return;
        final int finalMaxHeight = maxHeight;
        behavior.setMaxHeight(finalMaxHeight);
        ViewGroup.LayoutParams params = sheet.getLayoutParams();
        params.height = ViewGroup.LayoutParams.MATCH_PARENT;
        sheet.setLayoutParams(params);
        ViewCompat.setOnApplyWindowInsetsListener(requireView(), (view, insets) -> {
            int keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            int navigation = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            int height = finalMaxHeight + Math.max(0, keyboard - navigation);
            if (behavior.getMaxHeight() != height) {
                behavior.setMaxHeight(height);
                sheet.requestLayout();
            }
            return insets;
        });
        ViewCompat.requestApplyInsets(requireView());
    }

    private void setupBackDispatcher() {
        if (requireDialog() instanceof ComponentDialog dialog) dialog.getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), backCallback);
    }

    @Override
    public void onDestroyView() {
        backCallback.setEnabled(false);
        super.onDestroyView();
    }
}
