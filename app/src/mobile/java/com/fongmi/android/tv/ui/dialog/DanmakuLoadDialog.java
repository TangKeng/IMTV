package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.DialogDanmakuLoadBinding;
import com.fongmi.android.tv.databinding.ViewSettingDanmakuBinding;

/**
 * 「弹幕设置」（载入 / 接口 / 自动匹配 / 蜘蛛优先）对话框。
 *
 * <p>原先从「播放设置」里以内嵌 AlertDialog 弹出：弹层压在面板上方、样式与其它设置不一致，
 * 返回时还容易把播放设置一起收掉。改成同层对话框后与「解码设置」一致，
 * 播放设置面板保持打开，返回一次只收一层。</p>
 */
public final class DanmakuLoadDialog extends BaseBottomSheetDialog {

    private static final String TAG = "DanmakuLoadDialog";

    private DialogDanmakuLoadBinding binding;
    private ViewSettingDanmakuBinding content;

    /** 以宿主 fragment 的所在层级弹出：与「播放设置」面板平级，不会把它顶掉。 */
    public static void show(Fragment host) {
        if (host == null || !host.isAdded()) return;
        FragmentManager manager = host.getParentFragmentManager();
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) return;
        new DanmakuLoadDialog().show(manager, TAG);
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        binding = DialogDanmakuLoadBinding.inflate(inflater, container, false);
        content = binding.content;
        return binding;
    }

    @Override
    protected void initView() {
        binding.close.setOnClickListener(view -> dismiss());
        new DanmakuLoadPanel(content).bind();
    }

    @Override
    public void onDestroyView() {
        content = null;
        binding = null;
        super.onDestroyView();
    }
}
