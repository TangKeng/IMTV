package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.os.Bundle;
import android.view.Gravity;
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
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        Window window = dialog.getWindow();
        if (window == null) return dialog;
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Util.isFullscreen(getActivity())) window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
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
        applyPlayerWindow();
        setSheet((BottomSheetDialog) requireDialog());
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
