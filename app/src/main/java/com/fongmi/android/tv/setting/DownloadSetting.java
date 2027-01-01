package com.fongmi.android.tv.setting;

import android.text.TextUtils;

import com.github.catvod.utils.Path;
import com.github.catvod.utils.Prefers;

import java.io.File;

/**
 * 离线下载的控制器偏好：存放位置、并发数、限速、是否只走 Wi-Fi。
 *
 * <p>存放位置默认落在应用私有的 {@link Path#exoCacheOffline()}；用户在下载设置里通过系统
 * 文件选择器指定目录后，改存该目录下的 {@code IMTV} 子目录（不与用户已有文件混在一起）。
 * 目录切换必须重建 media3 缓存，由 {@code VodDownload} 负责。</p>
 */
public class DownloadSetting {

    /** 同时下载的集数。 */
    public static final int DEFAULT_QUEUE = 3;
    public static final int MIN_QUEUE = 1;
    public static final int MAX_QUEUE = 6;

    /** 单队列限速默认 3 MB/s（单位 KB/s）；0 表示不限速。 */
    public static final int DEFAULT_SPEED_LIMIT = 3 * 1024;

    /** 全部队列合计的限速，默认不限（0）。 */
    public static final int DEFAULT_TOTAL_SPEED_LIMIT = 0;

    /** 用户选定目录下的子目录名：下载内容与用户在同一个位置存放的其它文件隔开。 */
    public static final String SUB_DIR = "IMTV";

    private static final String KEY_QUEUE = "download_queue";
    private static final String KEY_SPEED_LIMIT = "download_speed_limit";
    private static final String KEY_TOTAL_SPEED_LIMIT = "download_total_speed_limit";
    private static final String KEY_WIFI_ONLY = "download_wifi_only";
    private static final String KEY_DIR = "download_dir";
    private static final String KEY_TREE = "download_dir_tree";

    public static int getQueue() {
        return Math.min(MAX_QUEUE, Math.max(MIN_QUEUE, Prefers.getInt(KEY_QUEUE, DEFAULT_QUEUE)));
    }

    public static void putQueue(int value) {
        Prefers.put(KEY_QUEUE, Math.min(MAX_QUEUE, Math.max(MIN_QUEUE, value)));
    }

    /** 单队列限速值，单位 KB/s；0 表示不限速。每个下载任务各算，不是全局限速。 */
    public static int getSpeedLimit() {
        return Math.max(0, Prefers.getInt(KEY_SPEED_LIMIT, DEFAULT_SPEED_LIMIT));
    }

    public static void putSpeedLimit(int kbPerSecond) {
        Prefers.put(KEY_SPEED_LIMIT, Math.max(0, kbPerSecond));
    }

    /** 全部队列合计的限速，单位 KB/s；0 表示不限速（默认）。 */
    public static int getTotalSpeedLimit() {
        return Math.max(0, Prefers.getInt(KEY_TOTAL_SPEED_LIMIT, DEFAULT_TOTAL_SPEED_LIMIT));
    }

    public static void putTotalSpeedLimit(int kbPerSecond) {
        Prefers.put(KEY_TOTAL_SPEED_LIMIT, Math.max(0, kbPerSecond));
    }

    /** 只允许不计费的网络（Wi-Fi / 以太网）下载。 */
    public static boolean isWifiOnly() {
        return Prefers.getBoolean(KEY_WIFI_ONLY, false);
    }

    public static void putWifiOnly(boolean value) {
        Prefers.put(KEY_WIFI_ONLY, value);
    }

    /** 用户通过文件选择器指定的目录（原始选择，不含子目录）；未指定返回空串。 */
    public static String getChosenPath() {
        return Prefers.getString(KEY_DIR, "");
    }

    /** 记录用户选择的目录；传空串恢复默认的应用私有目录。 */
    public static void putChosenPath(String path) {
        if (TextUtils.isEmpty(path)) Prefers.remove(KEY_DIR);
        else Prefers.put(KEY_DIR, path);
    }

    /** 选择目录时的 SAF tree uri，仅用于「打开目录」时直接定位到该文件夹。 */
    public static String getTreeUri() {
        return Prefers.getString(KEY_TREE, "");
    }

    public static void putTreeUri(String uri) {
        if (TextUtils.isEmpty(uri)) Prefers.remove(KEY_TREE);
        else Prefers.put(KEY_TREE, uri);
    }

    /** 下载内容落盘目录：用户指定的位置下建 {@code IMTV} 子目录，不可用时回落到私有缓存目录。 */
    public static File getDir() {
        String path = getChosenPath();
        if (!TextUtils.isEmpty(path)) {
            File dir = new File(path, SUB_DIR);
            if (dir.exists() || dir.mkdirs()) {
                if (dir.isDirectory() && dir.canWrite()) return dir;
            }
        }
        return Path.exoCacheOffline();
    }

    public static String getDirPath() {
        return getDir().getAbsolutePath();
    }

    /**
     * 恢复全部下载控制项为默认值：存放位置回到应用私有缓存目录、同时下载 3 集、
     * 单队列 3 MB/s、总速度不限、关闭仅 Wi-Fi。
     *
     * @return 是否发生了目录变更（目录变了必须重建 media3 缓存，调用方负责）。
     */
    public static boolean reset() {
        boolean dirChanged = !TextUtils.isEmpty(getChosenPath()) || !TextUtils.isEmpty(getTreeUri());
        Prefers.remove(KEY_DIR);
        Prefers.remove(KEY_TREE);
        putQueue(DEFAULT_QUEUE);
        putSpeedLimit(DEFAULT_SPEED_LIMIT);
        putTotalSpeedLimit(DEFAULT_TOTAL_SPEED_LIMIT);
        putWifiOnly(false);
        return dirChanged;
    }
}
