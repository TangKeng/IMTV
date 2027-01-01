package com.fongmi.android.tv.ui.dialog;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogDownloadSettingBinding;
import com.fongmi.android.tv.databinding.ViewDownloadSettingBinding;
import com.fongmi.android.tv.download.VodDownload;
import com.fongmi.android.tv.setting.DownloadSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.utils.FileUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.Locale;

/**
 * 「下载设置」侧滑抽屉：下载管理页右上角设置按钮打开。
 *
 * <p>放 media3 {@code DownloadManager} 真正支持、且改完即时生效的控制项：
 * 存放位置（系统文件选择器选目录）、同时下载的集数（{@code setMaxParallelDownloads}）、
 * 单队列速度上限（{@code ThrottleDataSource} 削峰）、仅 Wi-Fi 下载（{@code setRequirements}）。
 * 标题栏另有「恢复默认设置」：全部控制项回默认，存放位置回到应用内部缓存目录。</p>
 */
public final class DownloadSettingDialog extends BaseSideSheetDialog {

    private static final int[] QUEUE_VALUES = {1, 2, 3, 4, 5, 6};
    /** 单队列速度档位，单位 KB/s；0 表示不限速。默认档位 3 MB/s。 */
    private static final int[] SPEED_VALUES = {1024, 2048, 3072, 5120, 10240, 0};
    /** 总速度档位（所有队列合计），单位 KB/s；0 表示不限速（默认）。 */
    private static final int[] TOTAL_VALUES = {0, 5120, 10240, 20480, 51200};

    private final ActivityResultLauncher<Uri> dirPicker = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), this::onDirPicked);

    private DialogDownloadSettingBinding binding;
    private ViewDownloadSettingBinding content;

    public static void show(FragmentActivity activity) {
        if (activity == null || activity.isFinishing()) return;
        new DownloadSettingDialog().show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected int getWidth() {
        return Math.min(ResUtil.dp2px(340), (int) (ResUtil.getScreenWidth(requireContext()) * 0.86f));
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        binding = DialogDownloadSettingBinding.inflate(inflater, container, false);
        content = binding.content;
        return binding;
    }

    @Override
    protected void initView() {
        binding.close.setOnClickListener(view -> dismiss());
        binding.reset.setOnClickListener(view -> resetAll());
        refresh();
    }

    @Override
    protected void initEvent() {
        content.openDir.setOnClickListener(view -> openDir());
        content.dir.setOnClickListener(view -> pickDir());
        content.queue.setOnClickListener(view -> chooseQueue());
        content.speed.setOnClickListener(view -> chooseSpeed());
        content.total.setOnClickListener(view -> chooseTotal());
        content.wifi.setOnClickListener(view -> toggleWifi());
    }

    private void refresh() {
        content.dirText.setText(DownloadSetting.getDirPath());
        content.queueText.setText(String.valueOf(DownloadSetting.getQueue()));
        content.speedText.setText(formatSpeed(DownloadSetting.getSpeedLimit()));
        content.totalText.setText(formatSpeed(DownloadSetting.getTotalSpeedLimit()));
        content.wifiText.setText(Setting.getSwitch(DownloadSetting.isWifiOnly()));
    }

    private String formatSpeed(int kb) {
        if (kb <= 0) return getString(R.string.download_setting_speed_none);
        String value = kb % 1024 == 0 ? String.valueOf(kb / 1024) : String.format(Locale.US, "%.1f", kb / 1024f);
        return getString(R.string.download_setting_speed_value, value);
    }

    private void chooseQueue() {
        String[] items = new String[QUEUE_VALUES.length];
        for (int i = 0; i < QUEUE_VALUES.length; i++) items[i] = String.valueOf(QUEUE_VALUES[i]);
        int checked = indexOf(QUEUE_VALUES, DownloadSetting.getQueue());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.download_setting_queue)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    dialog.dismiss();
                    DownloadSetting.putQueue(QUEUE_VALUES[which]);
                    VodDownload.get().applySettings();
                    refresh();
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .show();
    }

    private void chooseSpeed() {
        String[] items = new String[SPEED_VALUES.length];
        for (int i = 0; i < SPEED_VALUES.length; i++) items[i] = formatSpeed(SPEED_VALUES[i]);
        int checked = nearestIndexOf(SPEED_VALUES, DownloadSetting.getSpeedLimit());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.download_setting_speed)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    dialog.dismiss();
                    DownloadSetting.putSpeedLimit(SPEED_VALUES[which]);
                    refresh();
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .show();
    }

    private void chooseTotal() {
        String[] items = new String[TOTAL_VALUES.length];
        for (int i = 0; i < TOTAL_VALUES.length; i++) items[i] = formatSpeed(TOTAL_VALUES[i]);
        int checked = nearestIndexOf(TOTAL_VALUES, DownloadSetting.getTotalSpeedLimit());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.download_setting_total_speed)
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    dialog.dismiss();
                    DownloadSetting.putTotalSpeedLimit(TOTAL_VALUES[which]);
                    refresh();
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .show();
    }

    private void toggleWifi() {
        DownloadSetting.putWifiOnly(!DownloadSetting.isWifiOnly());
        VodDownload.get().applySettings();
        refresh();
    }

    private int indexOf(int[] values, int target) {
        for (int i = 0; i < values.length; i++) if (values[i] == target) return i;
        return 0;
    }

    /** 旧版本可能存了已下线的档位（如 512 KB/s），落到最近的一档而不是首档。 */
    private int nearestIndexOf(int[] values, int target) {
        int best = 0;
        int diff = Integer.MAX_VALUE;
        for (int i = 0; i < values.length; i++) {
            int delta = Math.abs(values[i] - target);
            if (delta < diff) {
                diff = delta;
                best = i;
            }
        }
        return best;
    }

    /**
     * 恢复默认设置：目录、并发、单队列限速、仅 Wi-Fi 全部回默认。
     *
     * <p>目录回默认会重建 media3 缓存并作废旧任务，先二次确认再执行。</p>
     */
    private void resetAll() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.download_setting_reset_title)
                .setMessage(R.string.download_setting_reset_message)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    boolean dirChanged = DownloadSetting.reset();
                    if (dirChanged) VodDownload.switchCacheDir();
                    else VodDownload.get().applySettings();
                    refresh();
                    Notify.show(R.string.download_setting_reset_done);
                })
                .show();
    }

    /**
     * 选存放位置：交由系统文件管理器的目录选择器（SAF）。
     *
     * <p>media3 缓存只认 {@code java.io.File}，必须先把选中的目录解析成真实路径，
     * 再靠「所有文件访问」权限写入公共目录；没授权就先引导去系统设置授权。</p>
     */
    private void pickDir() {
        FragmentActivity activity = requireActivity();
        if (PermissionUtil.needsAllFiles(activity)) {
            Intent intent = PermissionUtil.allFilesIntent(activity);
            if (intent == null) {
                Notify.show(R.string.download_setting_dir_invalid);
                return;
            }
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.download_setting_dir)
                    .setMessage(R.string.download_setting_dir_permission)
                    .setNegativeButton(R.string.dialog_negative, null)
                    .setPositiveButton(R.string.download_setting_dir_grant, (dialog, which) -> {
                        try {
                            startActivity(intent);
                        } catch (Exception e) {
                            Notify.show(R.string.download_setting_dir_invalid);
                        }
                    })
                    .show();
            return;
        }
        try {
            dirPicker.launch(null);
        } catch (Exception e) {
            Notify.show(R.string.download_setting_dir_invalid);
        }
    }

    private void onDirPicked(Uri uri) {
        if (uri == null) return;
        String path = resolvePath(uri);
        if (TextUtils.isEmpty(path)) {
            Notify.show(R.string.download_setting_dir_invalid);
            return;
        }
        File dir = new File(path);
        File target = new File(dir, DownloadSetting.SUB_DIR);
        if (!dir.isDirectory() || (!target.exists() && !target.mkdirs()) || !target.canWrite()) {
            Notify.show(R.string.download_setting_dir_invalid);
            return;
        }
        try {
            requireContext().getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        String tree = uri.toString();
        if (path.equals(DownloadSetting.getChosenPath())) {
            DownloadSetting.putTreeUri(tree);
            refresh();
            return;
        }
        confirmChange(path, tree);
    }

    /** 换目录会重建 media3 缓存：原有任务的缓存指向旧目录，只能作废后重新下载。 */
    private void confirmChange(String path, String tree) {
        String message = getString(R.string.download_setting_dir_change_message, new File(path, DownloadSetting.SUB_DIR).getAbsolutePath());
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.download_setting_dir_change_title)
                .setMessage(message)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    DownloadSetting.putChosenPath(path);
                    DownloadSetting.putTreeUri(tree);
                    VodDownload.switchCacheDir();
                    refresh();
                    Notify.show(R.string.download_setting_dir_changed);
                })
                .show();
    }

    /**
     * SAF tree uri → 真实路径。只处理本机存储（primary / SD 卡卷），
     * 网盘、SAF 虚拟卷没有文件系统路径，直接判为不可用。
     */
    private String resolvePath(Uri uri) {
        try {
            String docId = DocumentsContract.getTreeDocumentId(uri);
            int colon = docId.indexOf(':');
            if (colon < 0) return "";
            String volume = docId.substring(0, colon);
            String sub = docId.substring(colon + 1);
            File root;
            if ("primary".equalsIgnoreCase(volume) || "home".equalsIgnoreCase(volume)) {
                root = Environment.getExternalStorageDirectory();
            } else {
                root = new File("/storage/" + volume);
            }
            if (!root.isDirectory()) return "";
            return TextUtils.isEmpty(sub) ? root.getAbsolutePath() : new File(root, sub).getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 打开下载目录：有 SAF 目录 uri 时交给系统文件管理器直接定位；
     * 落在应用私有目录（没有 uri）时改为展示目录概况并允许复制路径。
     */
    private void openDir() {
        File dir = DownloadSetting.getDir();
        if (openByTree()) return;
        showDirInfo(dir);
    }

    private boolean openByTree() {
        String tree = DownloadSetting.getTreeUri();
        if (TextUtils.isEmpty(tree)) return false;
        Uri treeUri;
        try {
            treeUri = Uri.parse(tree);
        } catch (Exception e) {
            return false;
        }
        // 优先定位到「选定目录/IMTV」这个子目录本身；部分机型只认 document uri，不认 tree uri。
        if (viewDir(buildChildUri(treeUri, DownloadSetting.SUB_DIR))) return true;
        return viewDir(treeUri);
    }

    /** 把 tree uri 下的子目录拼成 document uri；解析失败返回 null。 */
    private Uri buildChildUri(Uri treeUri, String child) {
        try {
            String docId = DocumentsContract.getTreeDocumentId(treeUri);
            if (TextUtils.isEmpty(docId) || TextUtils.isEmpty(child)) return null;
            return DocumentsContract.buildDocumentUriUsingTree(treeUri, docId + "/" + child);
        } catch (Exception e) {
            return null;
        }
    }

    /** 交给系统文件管理器打开目录；先点名系统文件管理器，避免弹出无关的分享类应用。 */
    private boolean viewDir(Uri uri) {
        if (uri == null) return false;
        Context context = requireContext();
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            intent.setPackage("com.android.documentsui");
            context.startActivity(intent);
            return true;
        } catch (Exception ignored) {
            intent.setPackage(null);
            try {
                context.startActivity(intent);
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }

    private void showDirInfo(File dir) {
        int count = 0;
        long bytes = 0;
        File[] files = dir == null ? null : dir.listFiles();
        if (files != null) {
            count = files.length;
            for (File file : files) bytes += file.length();
        }
        String message = getString(R.string.download_setting_dir_info, dir == null ? "" : dir.getAbsolutePath(), count, FileUtil.byteCountToDisplaySize(bytes));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.download_setting_dir)
                .setMessage(message)
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.download_setting_copy_path, (dialog, which) -> copyPath(dir))
                .show();
    }

    private void copyPath(File dir) {
        if (dir == null) return;
        try {
            Context context = requireContext();
            ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("download_dir", dir.getAbsolutePath()));
            Notify.show(R.string.download_setting_path_copied);
        } catch (Exception e) {
            Notify.show(R.string.download_setting_open_failed);
        }
    }

    @Override
    public void onDestroyView() {
        content = null;
        binding = null;
        super.onDestroyView();
    }
}
