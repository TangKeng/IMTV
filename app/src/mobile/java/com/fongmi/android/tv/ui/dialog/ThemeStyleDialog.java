package com.fongmi.android.tv.ui.dialog;

import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogThemeStyleBinding;
import com.fongmi.android.tv.setting.ThemeStyle;
import com.fongmi.android.tv.ui.adapter.ThemeStyleAdapter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** 主题风格选择：每行一套完整调色板的色板预览，点选即整站换色。 */
public class ThemeStyleDialog extends BaseAlertDialog implements ThemeStyleAdapter.OnClickListener {

    private DialogThemeStyleBinding binding;

    public static void show(Fragment fragment) {
        new ThemeStyleDialog().show(fragment.getChildFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogThemeStyleBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder().setTitle(R.string.setting_theme_style).setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        binding.recycler.setAdapter(new ThemeStyleAdapter(this));
    }

    @Override
    public void onItemClick(ThemeStyle style) {
        // 先拿到宿主再关窗：关窗时宿主可能已经开始拆除
        Fragment parent = getParentFragment();
        dismiss();
        if (parent instanceof Listener) ((Listener) parent).setThemeStyle(style);
    }

    public interface Listener {

        void setThemeStyle(ThemeStyle style);
    }
}
