package com.fongmi.android.tv.ui.dialog;

import android.content.DialogInterface;
import android.text.TextUtils;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.VodGroup;
import com.fongmi.android.tv.databinding.DialogVodGroupEditBinding;
import com.fongmi.android.tv.setting.VodGroupSetting;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * 管理组新增/编辑弹窗：名称与地址必填，首页站点与解析可留空（表示用目标配置默认值），
 * 也可从当前配置已加载的站点/解析里选。保存前做完整校验与重名检查。
 */
public class VodGroupEditDialog {

    public interface Listener {
        void onSaved(VodGroup group);
    }

    private final FragmentActivity activity;
    private final VodGroup origin;
    private final Listener listener;
    private DialogVodGroupEditBinding binding;
    private AlertDialog alertDialog;
    private String[] siteKeys;
    private String[] siteNames;
    private String[] parseNames;
    private Runnable onScan;

    private VodGroupEditDialog(FragmentActivity activity, VodGroup origin, Listener listener) {
        this.activity = activity;
        this.origin = origin;
        this.listener = listener;
    }

    public static VodGroupEditDialog create(FragmentActivity activity, VodGroup origin, Listener listener) {
        return new VodGroupEditDialog(activity, origin, listener);
    }

    /** 由宿主 Activity 注入扫码启动器（Activity 才能 registerForActivityResult）。 */
    public VodGroupEditDialog setOnScan(Runnable onScan) {
        this.onScan = onScan;
        return this;
    }

    /** 扫码结果回填到地址框，清除残留校验错误，光标移到末尾。 */
    public void fillUrl(String url) {
        if (binding == null || url == null) return;
        binding.url.setText(url);
        binding.url.setSelection(binding.url.getText().length());
        binding.urlLayout.setError(null);
    }

    public void show() {
        binding = DialogVodGroupEditBinding.inflate(activity.getLayoutInflater());
        loadChoices();
        binding.name.setText(origin.getName());
        binding.url.setText(origin.getUrl());
        binding.home.setText(origin.getHome());
        binding.parse.setText(origin.getParse());
        if (onScan != null) binding.urlLayout.setEndIconOnClickListener(v -> onScan.run());
        binding.homeLayout.setEndIconOnClickListener(v -> pickSite());
        binding.parseLayout.setEndIconOnClickListener(v -> pickParse());
        // 新增还是编辑：create() 已经带了新 id，只能按「是否已落盘」判断
        boolean edit = VodGroupSetting.find(origin.getId()) != null;
        alertDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(edit ? R.string.vod_group_edit : R.string.vod_group_add)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, null)
                .create();
        alertDialog.setOnShowListener(dialog -> alertDialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> save()));
        alertDialog.show();
    }

    private void loadChoices() {
        List<Site> sites = VodConfig.get().getSites();
        siteKeys = new String[sites.size()];
        siteNames = new String[sites.size()];
        for (int i = 0; i < sites.size(); i++) {
            siteKeys[i] = sites.get(i).getKey();
            siteNames[i] = sites.get(i).getName();
        }
        List<Parse> parses = VodConfig.get().getParses();
        parseNames = new String[parses.size()];
        for (int i = 0; i < parses.size(); i++) parseNames[i] = parses.get(i).getName();
    }

    private void pickSite() {
        String[] names = new String[siteNames.length + 1];
        names[0] = activity.getString(R.string.vod_group_default);
        System.arraycopy(siteNames, 0, names, 1, siteNames.length);
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.vod_group_home_select).setNegativeButton(R.string.dialog_negative, null)
                .setItems(names, (dialog, which) -> binding.home.setText(which == 0 ? "" : siteKeys[which - 1])).show();
    }

    private void pickParse() {
        String[] names = new String[parseNames.length + 1];
        names[0] = activity.getString(R.string.vod_group_default);
        System.arraycopy(parseNames, 0, names, 1, parseNames.length);
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.vod_group_parse_select).setNegativeButton(R.string.dialog_negative, null)
                .setItems(names, (dialog, which) -> binding.parse.setText(which == 0 ? "" : parseNames[which - 1])).show();
    }

    private void save() {
        String name = text(binding.name);
        String url = text(binding.url);
        VodGroup draft = origin.copy();
        draft.setName(name);
        draft.setUrl(url);
        draft.setHome(text(binding.home));
        draft.setParse(text(binding.parse));
        if (TextUtils.isEmpty(name)) {
            binding.nameLayout.setError(activity.getString(R.string.vod_group_name_required));
            return;
        }
        binding.nameLayout.setError(null);
        if (TextUtils.isEmpty(url)) {
            binding.urlLayout.setError(activity.getString(R.string.vod_group_url_required));
            return;
        }
        String lower = url.toLowerCase();
        if (!(lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("file://") || lower.startsWith("assets://"))) {
            binding.urlLayout.setError(activity.getString(R.string.vod_group_url_invalid));
            return;
        }
        binding.urlLayout.setError(null);
        if (VodGroupSetting.nameExists(name, draft.getId())) {
            binding.nameLayout.setError(activity.getString(R.string.vod_group_name_duplicate));
            return;
        }
        binding.nameLayout.setError(null);
        VodGroupSetting.put(draft);
        listener.onSaved(draft);
        alertDialog.dismiss();
    }

    private String text(EditText edit) {
        return edit.getText() == null ? "" : edit.getText().toString().trim();
    }
}
