package com.fongmi.android.tv.download;

import android.net.Uri;
import android.os.SystemClock;

import androidx.annotation.Nullable;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import com.fongmi.android.tv.setting.DownloadSetting;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 下载限速数据源：包在真正的上游数据源外面，按「已读字节数 / 已耗时」对齐目标速率。
 *
 * <p>media3 的 {@code Downloader} 没有限速接口，这里用读后按差额休眠的方式削峰；
 * 不限速时（{@link DownloadSetting#getSpeedLimit()} 为 0）完全透传，零开销。</p>
 *
 * <p>计量口径是「单队列 + 总速」两档：单队列上限以 uri 为键，同一个下载任务的分片请求共享
 * 一个窗口，因此分片切换不会把已读字节清零、速度不会在分片边界上冲高；总速度上限则是一条
 * 全局窗口，所有队列共用，两个上限同时生效时取更严格的那个。</p>
 */
@UnstableApi
public final class ThrottleDataSource implements DataSource {

    /** 统计窗口超过这个时长就重开，避免累计字节数无限膨胀。 */
    private static final long WINDOW_MS = 5000;
    /** 同时跟踪的队列数上限，超出后淘汰最久未用的窗口。 */
    private static final int MAX_QUEUES = 16;
    /** 单次补睡上限，避免拖住取消/暂停的响应。 */
    private static final int MAX_SLEEP_MS = 200;

    private static final Map<String, Window> WINDOWS = new LinkedHashMap<String, Window>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Window> eldest) {
            return size() > MAX_QUEUES;
        }
    };

    /** 全部队列共用的总窗口：对应「总速度上限」。 */
    private static final Window TOTAL = new Window(SystemClock.elapsedRealtime());

    private final DataSource upstream;
    private String key;

    public ThrottleDataSource(DataSource upstream) {
        this.upstream = upstream;
    }

    /** 给任意工厂套一层限速。 */
    public static DataSource.Factory wrap(DataSource.Factory factory) {
        return () -> new ThrottleDataSource(factory.createDataSource());
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {
        upstream.addTransferListener(transferListener);
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        key = dataSpec.uri.toString();
        return upstream.open(dataSpec);
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int read = upstream.read(buffer, offset, length);
        if (read > 0) throttle(read);
        return read;
    }

    /** 超出目标速率时按队列窗口与总窗口各自补睡差额，取更严格的那个。 */
    private void throttle(int read) {
        long perQueue = DownloadSetting.getSpeedLimit() * 1024L;
        long total = DownloadSetting.getTotalSpeedLimit() * 1024L;
        if (key == null || (perQueue <= 0 && total <= 0)) return;
        long sleepMs = 0;
        if (perQueue > 0) sleepMs = Math.max(sleepMs, account(windowOf(key), read, perQueue));
        if (total > 0) sleepMs = Math.max(sleepMs, account(TOTAL, read, total));
        if (sleepMs <= 0) return;
        try {
            // 睡在锁外：同队列的下一次 read 会用真实耗时重新结算，不会重复补睡。
            Thread.sleep(Math.min(sleepMs, MAX_SLEEP_MS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static long account(Window window, int read, long limit) {
        synchronized (window) {
            long now = SystemClock.elapsedRealtime();
            if (now - window.startMs > WINDOW_MS) {
                window.startMs = now;
                window.bytes = 0;
            }
            window.bytes += read;
            return window.bytes * 1000 / limit - (now - window.startMs);
        }
    }

    private static Window windowOf(String key) {
        synchronized (WINDOWS) {
            Window window = WINDOWS.get(key);
            if (window == null) {
                window = new Window(SystemClock.elapsedRealtime());
                WINDOWS.put(key, window);
            }
            return window;
        }
    }

    @Nullable
    @Override
    public Uri getUri() {
        return upstream.getUri();
    }

    @Override
    public void close() throws IOException {
        upstream.close();
    }

    private static final class Window {

        long startMs;
        long bytes;

        Window(long startMs) {
            this.startMs = startMs;
        }
    }
}
