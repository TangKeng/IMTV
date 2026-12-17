package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.VodGroup;
import com.fongmi.android.tv.databinding.ActivityVodGroupBinding;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.setting.VodGroupSetting;
import com.fongmi.android.tv.ui.adapter.VodGroupAdapter;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.activity.ScanActivity;
import com.fongmi.android.tv.ui.dialog.VodGroupEditDialog;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 点播地址切换管理组页面：查看/新增/编辑/删除命名分组，点击分组即应用其地址与切换配置。
 */
public class VodGroupActivity extends BaseActivity implements VodGroupAdapter.Listener {

    private ActivityVodGroupBinding mBinding;
    private VodGroupAdapter mAdapter;
    private VodGroupEditDialog editDialog;

    private final ActivityResultLauncher<Intent> scanLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        String content = result.getData().getStringExtra(ScanActivity.EXTRA_CONTENT);
        if (!TextUtils.isEmpty(content) && editDialog != null) editDialog.fillUrl(content.trim());
    });

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, VodGroupActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivityVodGroupBinding.inflate(getLayoutInflater());
    }

    @Override
    public void setSupportActionBar(@Nullable Toolbar toolbar) {
        super.setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        setSupportActionBar(mBinding.toolbar);
        mBinding.recycler.setLayoutManager(new LinearLayoutManager(this));
        mAdapter = new VodGroupAdapter(this);
        mBinding.recycler.setAdapter(mAdapter);
        mBinding.add.setOnClickListener(v -> onEdit(VodGroup.create()));
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        java.util.List<VodGroup> groups = VodGroupSetting.getAll();
        String currentUrl = VodConfig.getUrl();
        mAdapter.setItems(groups, currentUrl);
        mBinding.empty.setVisibility(mAdapter.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    @Override
    public void onApply(VodGroup group) {
        if (!group.isValid()) {
            Notify.show(R.string.vod_group_apply_invalid);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(group.getName())
                .setMessage(R.string.vod_group_apply_confirm)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> apply(group))
                .show();
    }

    private void apply(VodGroup group) {
        Config config = Config.find(group.getUrl(), group.getName(), Config.VOD);
        config.setHome(group.getHome());
        config.setParse(group.getParse());
        config.save();
        if (config.getUrl().startsWith("file")) PermissionUtil.requestFile(this, allGranted -> {
            if (allGranted) load(config);
        });
        else load(config);
    }

    private void load(Config config) {
        VodConfig.load(config, new Callback() {
            @Override
            public void start() {
                Notify.progress(VodGroupActivity.this);
            }

            @Override
            public void success() {
                Notify.dismiss();
                Notify.show(R.string.vod_group_applied);
                refresh();
            }

            @Override
            public void error(String msg) {
                Notify.dismiss();
                Notify.show(msg);
            }
        });
    }

    @Override
    public void onEdit(VodGroup group) {
        // 新增还是编辑：create() 已经带了新 id，只能按「是否已落盘」判断
        boolean created = VodGroupSetting.find(group.getId()) == null;
        editDialog = VodGroupEditDialog.create(this, group, saved -> {
            // 还没有任何地址在用：新增完直接生效，省掉「先关弹窗再点一次」的步骤
            boolean auto = created && TextUtils.isEmpty(VodConfig.getUrl());
            if (!auto) Notify.show(R.string.vod_group_saved);
            refresh();
            if (auto) apply(saved);
        });
        editDialog.setOnScan(() -> scanLauncher.launch(ScanActivity.create(this))).show();
    }

    @Override
    public void onDelete(VodGroup group) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(group.getName())
                .setMessage(R.string.vod_group_delete_confirm)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    if (VodGroupSetting.remove(group.getId())) {
                        Notify.show(R.string.vod_group_deleted);
                        refresh();
                    }
                }).show();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) finish();
        return super.onOptionsItemSelected(item);
    }
}
