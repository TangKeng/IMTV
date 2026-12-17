package com.fongmi.android.tv.ui.dialog;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogPlayerSettingBinding;
import com.fongmi.android.tv.impl.BufferListener;
import com.fongmi.android.tv.impl.UaListener;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;

/**
 * 「播放设置」对话框。
 *
 * <p>内容与设置页原「播放设置」页完全一致（公用 {@code view_setting_player}）：
 * 播放器里右上角设置按钮从右侧滑出，设置页里以对话框形式弹出。</p>
 */
public final class PlayerSettingDialog {

    private static final String EXTRA_IN_PLAYER = "in_player";

    /** 仍按页面存在的下级入口：解码设置 / 预加载设置。 */
    public interface Listener {

        void onDecode();

        void onPreload();
    }

    /** 侧滑面板与底部对话框的公共标记，用于避免同一套设置被重复打开。 */
    public interface Sheet {
    }

    private Listener listener;
    private boolean inPlayer;

    public static PlayerSettingDialog create() {
        return new PlayerSettingDialog();
    }

    public PlayerSettingDialog listener(Listener listener) {
        this.listener = listener;
        return this;
    }

    /** 播放器内使用：固定从右侧滑出，并收起只属于设置页的入口。 */
    public PlayerSettingDialog inPlayer() {
        this.inPlayer = true;
        return this;
    }

    /** 播放器场景：宿主是 Activity。 */
    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), inPlayer || Util.isFullscreenLand(activity) || Util.isLeanback());
    }

    /** 设置页场景：挂在页面的子 FragmentManager 上，重建后还能找回宿主回调。 */
    public void show(Fragment host) {
        show(host.getChildFragmentManager(), inPlayer || Util.isFullscreenLand(host.requireActivity()) || Util.isLeanback());
    }

    private void show(FragmentManager manager, boolean side) {
        if (manager.isStateSaved()) return;
        for (Fragment fragment : manager.getFragments()) if (fragment instanceof Sheet) return;
        Bundle args = new Bundle();
        args.putBoolean(EXTRA_IN_PLAYER, inPlayer);
        if (side) {
            SideSheet sheet = new SideSheet();
            sheet.setArguments(args);
            sheet.listener(listener);
            sheet.show(manager, null);
        } else {
            BottomSheet sheet = new BottomSheet();
            sheet.setArguments(args);
            sheet.listener(listener);
            sheet.show(manager, null);
        }
    }

    /** 视图重建后优先用调用方传入的回调，其次退回宿主页面 / Activity。 */
    static Listener resolve(Fragment fragment, Listener listener) {
        if (listener != null) return listener;
        if (fragment.getParentFragment() instanceof Listener parent) return parent;
        if (fragment.getActivity() instanceof Listener activity) return activity;
        return null;
    }

    /** 播放器 / 横屏 / 电视端：从右侧滑出。 */
    public static final class SideSheet extends BaseSideSheetDialog implements Sheet, BufferListener, UaListener {

        private Listener listener;
        private boolean inPlayer;
        private DialogPlayerSettingBinding binding;
        private PlayerSettingPanel panel;

        SideSheet listener(Listener listener) {
            this.listener = listener;
            return this;
        }

        @Override
        public void onCreate(@Nullable Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            if (getArguments() != null) inPlayer = getArguments().getBoolean(EXTRA_IN_PLAYER, false);
        }

        @Override
        protected int getWidth() {
            // 竖屏手机上不取半屏，否则只剩一百多 dp；横屏封顶 420dp
            return Math.min(ResUtil.dp2px(420), (int) (ResUtil.getScreenWidth() * 0.86f));
        }

        @Override
        protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
            return binding = DialogPlayerSettingBinding.inflate(inflater, container, false);
        }

        @Override
        protected void initView() {
            binding.close.setOnClickListener(view -> dismiss());
            panel = new PlayerSettingPanel(binding.content, this, resolve(this, listener), inPlayer);
            panel.bind();
        }

        @Override
        public void setBuffer(int times) {
            if (panel != null) panel.setBuffer(times);
        }

        @Override
        public void setUa(String ua) {
            if (panel != null) panel.setUa(ua);
        }

        @Override
        public void onDestroyView() {
            panel = null;
            binding = null;
            super.onDestroyView();
        }
    }

    /** 设置页：底部对话框。 */
    public static final class BottomSheet extends BaseBottomSheetDialog implements Sheet, BufferListener, UaListener {

        private Listener listener;
        private boolean inPlayer;
        private DialogPlayerSettingBinding binding;
        private PlayerSettingPanel panel;

        BottomSheet listener(Listener listener) {
            this.listener = listener;
            return this;
        }

        @Override
        public void onCreate(@Nullable Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            if (getArguments() != null) inPlayer = getArguments().getBoolean(EXTRA_IN_PLAYER, false);
        }

        @Override
        protected int getMaxHeight() {
            return ResUtil.getScreenHeight() * 2 / 3;
        }

        @Override
        protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
            return binding = DialogPlayerSettingBinding.inflate(inflater, container, false);
        }

        @Override
        protected void initView() {
            binding.close.setOnClickListener(view -> dismiss());
            panel = new PlayerSettingPanel(binding.content, this, resolve(this, listener), inPlayer);
            panel.bind();
        }

        @Override
        public void setBuffer(int times) {
            if (panel != null) panel.setBuffer(times);
        }

        @Override
        public void setUa(String ua) {
            if (panel != null) panel.setUa(ua);
        }

        @Override
        public void onDestroyView() {
            panel = null;
            binding = null;
            super.onDestroyView();
        }
    }
}
