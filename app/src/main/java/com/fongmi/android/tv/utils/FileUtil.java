package com.fongmi.android.tv.utils;

import android.content.ContentResolver;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.TextUtils;

import androidx.core.content.FileProvider;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.TmdbApi;
import com.fongmi.android.tv.db.AppDatabase;
import com.fongmi.android.tv.db.BackupFiles;
import com.fongmi.android.tv.impl.Callback;
import com.github.catvod.net.Download;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Task;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.net.URLConnection;
import java.text.DecimalFormat;

public class FileUtil {

    public static void openFile(File file) {
        openFile(file, getMimeType(file.getName()));
    }

    public static void openFile(File file, String mimeType) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setDataAndType(getShareUri(file), mimeType);
        App.get().startActivity(intent);
    }

    public static String getDisplayName(Uri uri) {
        return getDisplayName(uri, uri.toString());
    }

    public static String getDisplayName(Uri uri, String fallback) {
        String name = ContentResolver.SCHEME_CONTENT.equalsIgnoreCase(uri.getScheme()) ? queryDisplayName(uri) : null;
        if (!TextUtils.isEmpty(name)) return name;
        name = uri.getLastPathSegment();
        return TextUtils.isEmpty(name) ? fallback : name;
    }

    private static String queryDisplayName(Uri uri) {
        String[] projection = {OpenableColumns.DISPLAY_NAME};
        try (Cursor cursor = App.get().getContentResolver().query(uri, projection, null, null, null)) {
            return cursor == null || !cursor.moveToFirst() ? null : cursor.getString(0);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 设置里的统一缓存清理：外部缓存目录 + 本项目新增功能放在内部 files 目录的缓存。
     * 影片刮削设置页不再单独提供清理入口，避免同一件事有两个入口、清完一处另一处还在。
     * 刮削黑名单也在这个目录里 —— 它同样是「可以重新判定」的派生数据，
     * 因此移除黑名单条目的唯一入口就是这里。
     * 刮削日志属于排查记录，不随缓存清理删除。
     *
     * <p>历史与收藏存在 Room 数据库 databases/tv，不在缓存目录内；这里额外把整棵 databases/
     * 列为保留项，防止日后清理范围调整时误删用户数据。历史/收藏卡片依赖的剧照等 TMDB 素材
     * 由 TmdbApi.clearCache() 保留（只清黑名单 / 冷却等状态），不随缓存删除。注意只清可再生缓存。</p>
     */
    public static void clearCache(Callback callback) {
        Task.execute(() -> {
            try {
                // 下载/离线分片在 cache()/exo_offline，在线播放缓存在 cache()/exo；
                // 历史/收藏在 databases/tv。三者都列为保留项，清缓存时整棵子树跳过。
                File databases = App.get().getDatabasePath(AppDatabase.NAME).getParentFile();
                try (Closeable retained = Download.retain(Path.exoCache());
                     Closeable retainedOffline = Download.retain(Path.exoCacheOffline());
                     Closeable retainedDb = databases == null ? null : Download.retain(databases)) {
                    Download.clearCache(Path.cache());
                }
                TmdbApi.clearCache();
                DoubanHot.clearCache();
                RankLatest.clearCache();
                HomeBoard.clearCache();
                // tmdb/ 目录里的黑名单与失败记录已随 clearCache 删除（剧照素材保留），这里同步清掉内存状态与待抓队列。
                ArtSource.reset();
                App.post(callback::success);
            } catch (Exception e) {
                // 失败也必须回调 error，否则调用方屏蔽的点击入口会永远无法恢复。
                App.post(() -> {
                    Notify.show(e.getMessage());
                    callback.error();
                });
            }
        });
    }

    /** 统计口径与清理口径保持一致：内部 files 里的缓存算进显示值，但排除下载/离线分片的 cache()/exo。 */
    public static void getCacheSize(Callback callback) {
        Task.execute(() -> {
            long usage = cacheSize() + BackupFiles.size();
            App.post(() -> callback.success(byteCountToDisplaySize(usage)));
        });
    }

    /** cache() 总大小减去下载/离线分片与在线缓存目录，保证「缓存」显示值不含已下载内容。 */
    private static long cacheSize() {
        return Math.max(0, Path.size(Path.cache()) - Path.size(Path.exoCache()) - Path.size(Path.exoCacheOffline()));
    }

    public static Uri getShareUri(String path) {
        return getShareUri(new File(path.replace("file://", "")));
    }

    public static Uri getShareUri(File file) {
        return FileProvider.getUriForFile(App.get(), App.get().getPackageName() + ".provider", file);
    }

    private static String getMimeType(String fileName) {
        String mimeType = URLConnection.guessContentTypeFromName(fileName);
        return TextUtils.isEmpty(mimeType) ? "*/*" : mimeType;
    }

    public static String byteCountToDisplaySize(long size) {
        if (size <= 0) return ResUtil.getString(R.string.none);
        String[] units = new String[]{"bytes", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(size) / Math.log10(1024));
        return new DecimalFormat("#,##0.#").format(size / Math.pow(1024, digitGroups)) + " " + units[digitGroups];
    }
}
