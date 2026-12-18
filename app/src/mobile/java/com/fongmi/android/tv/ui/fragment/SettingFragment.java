package com.fongmi.android.tv.ui.fragment;

import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.BuildConfig;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.Updater;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.databinding.FragmentSettingBinding;
import com.fongmi.android.tv.db.BackupManager;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.setting.LanguageSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.ThemeStyle;
import com.fongmi.android.tv.setting.VodGroupSetting;
import com.fongmi.android.tv.ui.activity.HomeActivity;
import com.fongmi.android.tv.ui.activity.CacheManageActivity;
import com.fongmi.android.tv.ui.activity.VodGroupActivity;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.custom.GuideOverlay;
import com.fongmi.android.tv.ui.dialog.DecodeSettingDialog;
import com.fongmi.android.tv.ui.dialog.DeviceConnectDialog;
import com.fongmi.android.tv.ui.dialog.PlayerSettingDialog;
import com.fongmi.android.tv.ui.dialog.RestoreDialog;
import com.fongmi.android.tv.ui.dialog.ThemeStyleDialog;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.github.catvod.bean.Doh;
import com.github.catvod.net.OkHttp;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

public class SettingFragment extends BaseFragment implements ThemeStyleDialog.Listener, PlayerSettingDialog.Listener {

    /** 首页在没有点播地址时把用户送到这里，并要求对「点播地址」行做一次引导。 */
    private static boolean pendingGuide;

    private FragmentSettingBinding mBinding;
    private GuideOverlay guide;
    private String[] size;
    private String[] languages;
    /** 清缓存与备份都是耗时任务，处理期间屏蔽入口，避免重复点击叠加任务。 */
    private boolean clearingCache;
    private boolean backingUp;

    public static SettingFragment newInstance() {
        return new SettingFragment();
    }

    /** 由首页入口调用：切到设置页后对「点播地址」行播放一次引导动画。 */
    public static void requestGuide() {
        pendingGuide = true;
    }

    private String getThemeText() {
        return ThemeStyle.of(Setting.getThemeStyle()).getName(requireContext());
    }

    private int getDohIndex() {
        return Math.max(0, VodConfig.get().getDoh().indexOf(Doh.objectFrom(Setting.getDoh())));
    }

    private String[] getDohList() {
        List<String> list = new ArrayList<>();
        for (Doh item : VodConfig.get().getDoh()) list.add(item.getName());
        return list.toArray(new String[0]);
    }

    private HomeActivity getRoot() {
        return (HomeActivity) requireActivity();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentSettingBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        mBinding.versionText.setText(BuildConfig.VERSION_NAME);
        setOtherText();
        setCacheText();
        setVodGroupText();
    }

    private void setVodGroupText() {
        mBinding.vodGroupText.setText(getString(R.string.vod_group_count, VodGroupSetting.getAll().size()));
    }

    private void setOtherText() {
        mBinding.themeColorText.setText(getThemeText());
        mBinding.dohText.setText(getDohList()[getDohIndex()]);
        mBinding.incognitoText.setText(Setting.getSwitch(Setting.isIncognito()));
        setIncognitoIcon();
        mBinding.sizeText.setText((size = ResUtil.getStringArray(R.array.select_size))[PlayerSetting.getSize(PlayerSetting.SIZE_MOBILE)]);
        mBinding.languageText.setText((languages = ResUtil.getStringArray(R.array.select_language))[LanguageSetting.getIndex()]);
    }

    private void setCacheText() {
        FileUtil.getCacheSize(new Callback() {
            @Override
            public void success(String result) {
                mBinding.cacheText.setText(result);
            }
        });
    }

    @Override
    protected void initEvent() {
        mBinding.vodGroup.setOnClickListener(this::onVodGroup);
        mBinding.doh.setOnClickListener(this::setDoh);
        mBinding.size.setOnClickListener(this::setSize);
        mBinding.cache.setOnClickListener(this::onCache);
        mBinding.cacheManage.setOnClickListener(this::onCacheManage);
        mBinding.backup.setOnClickListener(this::onBackup);
        mBinding.player.setOnClickListener(this::onPlayer);
        // 模块管理入口已按产品要求隐藏（布局中 visibility="gone"），模块面板代码保留
        mBinding.restore.setOnClickListener(this::onRestore);
        mBinding.version.setOnClickListener(this::onVersion);
        mBinding.incognito.setOnClickListener(this::setIncognito);
        mBinding.themeColor.setOnClickListener(this::onThemeColor);
        mBinding.language.setOnClickListener(this::setLanguage);
        mBinding.settingToolbar.setOnMenuItemClickListener(this::onMenuItemClick);
    }

    private boolean onMenuItemClick(MenuItem item) {
        if (item.getItemId() != R.id.deviceConnect) return false;
        DeviceConnectDialog.show(requireActivity());
        return true;
    }

    private Callback getCallback() {
        return new Callback() {
            @Override
            public void start() {
                Notify.progress(requireActivity());
            }

            @Override
            public void success() {
                Notify.dismiss();
                setCacheText();
            }

            @Override
            public void error(String msg) {
                Notify.dismiss();
                Notify.show(msg);
            }
        };
    }

    /** 换主题风格：保存后走 THEME 事件，由首页重建活动来应用整套调色板。 */
    @Override
    public void setThemeStyle(ThemeStyle style) {
        if (Setting.getThemeStyle() == style.ordinal()) return;
        Setting.putThemeStyle(style.ordinal());
        mBinding.themeColorText.setText(getThemeText());
        RefreshEvent.theme();
    }

    private void onVodGroup(View view) {
        hideGuide();
        VodGroupActivity.start(requireActivity());
    }

    /** 空配置引导：气泡 + 高亮圈，用户手动点了这一行或离屏就收掉。 */
    private void showGuide() {
        if (!pendingGuide || !isAdded() || getView() == null) return;
        pendingGuide = false;
        hideGuide();
        // 等切换动画与布局稳定后取控件坐标
        mBinding.vodGroup.postDelayed(() -> {
            if (!isAdded() || getView() == null) return;
            guide = GuideOverlay.show(requireActivity(), mBinding.vodGroup, getString(R.string.setting_guide_vod));
        }, 420);
    }

    private void hideGuide() {
        if (guide != null) {
            guide.dismiss();
            guide = null;
        }
    }

    /** 播放设置改为对话框：内容与播放器侧滑面板共用同一份布局。 */
    private void onPlayer(View view) {
        PlayerSettingDialog.create().listener(this).show(this);
    }

    /** 解码设置改成对话框弹出：与「播放设置」同层，改完直接完成，不再整页跳转。 */
    @Override
    public void onDecode() {
        DecodeSettingDialog.show(this);
    }

    @Override
    public void onPreload() {
        getRoot().change(4);
    }

    private void onModule(View view) {
        getRoot().change(6);
    }

    private void onThemeColor(View view) {
        ThemeStyleDialog.show(this);
    }

    private void onVersion(View view) {
        Updater.get().start(requireActivity(), true);
    }

    private void setIncognito(View view) {
        Setting.putIncognito(!Setting.isIncognito());
        mBinding.incognitoText.setText(Setting.getSwitch(Setting.isIncognito()));
        setIncognitoIcon();
    }

    /** 无痕开关与图标联动：关=睁眼（一切看得见），开=划掉的眼睛（隐身），图形取自当前风格。 */
    private void setIncognitoIcon() {
        int attr = Setting.isIncognito() ? R.attr.theme_icon_eye : R.attr.theme_icon_eye_on;
        int icon = ThemeStyle.drawable(requireContext(), attr);
        if (icon != 0) mBinding.incognitoIcon.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
    }

    private void setSize(View view) {
        new MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.setting_size).setNegativeButton(R.string.dialog_negative, null).setSingleChoiceItems(size, PlayerSetting.getSize(PlayerSetting.SIZE_MOBILE), (dialog, which) -> {
            mBinding.sizeText.setText(size[which]);
            PlayerSetting.putSize(which);
            RefreshEvent.size();
            dialog.dismiss();
        }).show();
    }

    private void setLanguage(View view) {
        new MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.setting_language).setNegativeButton(R.string.dialog_negative, null).setSingleChoiceItems(languages, LanguageSetting.getIndex(), (dialog, which) -> {
            dialog.dismiss();
            if (which == LanguageSetting.getIndex()) return;
            LanguageSetting.put(which);
            LanguageSetting.restart(requireActivity());
        }).show();
    }

    private void setDoh(View view) {
        new MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.setting_doh).setNegativeButton(R.string.dialog_negative, null).setSingleChoiceItems(getDohList(), getDohIndex(), (dialog, which) -> {
            setDoh(VodConfig.get().getDoh().get(which));
            dialog.dismiss();
        }).show();
    }

    private void setDoh(Doh doh) {
        OkHttp.dns().setDoh(doh);
        Setting.putDoh(doh.toString());
        mBinding.dohText.setText(doh.getName());
    }

    private void onCache(View view) {
        if (clearingCache) return;
        new MaterialAlertDialogBuilder(requireActivity())
                .setMessage(R.string.setting_cache_clear_confirm)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    clearingCache = true;
                    view.setEnabled(false);
                    FileUtil.clearCache(new Callback() {
                        @Override
                        public void success() {
                            if (!isAdded()) return;
                            clearingCache = false;
                            view.setEnabled(true);
                            setCacheText();
                        }

                        @Override
                        public void error() {
                            if (!isAdded()) return;
                            clearingCache = false;
                            view.setEnabled(true);
                        }
                    });
                }).show();
    }

    private void onCacheManage(View view) {
        CacheManageActivity.start(requireActivity());
    }

    private void onBackup(View view) {
        if (backingUp) return;
        PermissionUtil.requestFile(this, allGranted -> {
            // 没拿到存储权限就中止：此前的做法会继续写应用内部目录，卸载即随数据一起消失。
            if (!allGranted) {
                Notify.show(R.string.backup_access_denied);
                return;
            }
            backingUp = true;
            view.setEnabled(false);
            BackupManager.backup(new Callback() {
                @Override
                public void success() {
                    if (!isAdded()) return;
                    backingUp = false;
                    view.setEnabled(true);
                    Notify.show(R.string.backup_success);
                }

                @Override
                public void error() {
                    if (!isAdded()) return;
                    backingUp = false;
                    view.setEnabled(true);
                    Notify.show(R.string.backup_fail);
                }
            });
        });
    }

    private void onRestore(View view) {
        PermissionUtil.requestFile(this, allGranted -> {
            if (!allGranted) {
                Notify.show(R.string.backup_access_denied);
                return;
            }
            RestoreDialog.create().show(requireActivity(), new Callback() {
                @Override
                public void success() {
                    Notify.show(R.string.restore_success);
                    setOtherText();
                    initConfig();
                }

                @Override
                public void error() {
                    Notify.show(R.string.restore_fail);
                }
            });
        });
    }

    private void initConfig() {
        VodConfig.get().init().load(getCallback());
    }

    @Override
    public void onResume() {
        super.onResume();
        showGuide();
    }

    @Override
    public void onDestroyView() {
        hideGuide();
        super.onDestroyView();
    }

    @Override
    public void onPause() {
        hideGuide();
        super.onPause();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (hidden) {
            hideGuide();
            return;
        }
        setCacheText();
        setVodGroupText();
        showGuide();
    }
}
