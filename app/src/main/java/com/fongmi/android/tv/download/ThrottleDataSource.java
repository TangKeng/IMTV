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

/**
 * 下载限速数据源：包在真正的上游数据源外面，按「已读字节数 / 已耗时」对齐目标速率。
 *
 * <p>media3 的 {@code Downloader} 没有限速接口，这里用读后按差额休眠的方式削峰：
 * 不限速时（{@link DownloadSetting#getSpeedLimit()} 为 0）完全透传，零开销。
 * 每次 {@link #open(DataSpec)} 重置统计窗口，分片下载的每个分片各自计量。</p>
 */
@UnstableApi
public final class ThrottleDataSource implements DataSource {

    private final DataSource upstream;
    private long startMs;
    private long bytes;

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
        startMs = SystemClock.elapsedRealtime();
        bytes = 0;
        return upstream.open(dataSpec);
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int read = upstream.read(buffer, offset, length);
        if (read > 0) {
            bytes += read;
            throttle();
        }
        return read;
    }

    /** 超出目标速率时补睡差额，单次最多睡 200ms，避免拖住取消/暂停的响应。 */
    private void throttle() {
        long limit = DownloadSetting.getSpeedLimit() * 1024L;
        if (limit <= 0) return;
        long expectedMs = bytes * 1000 / limit;
        long elapsedMs = SystemClock.elapsedRealtime() - startMs;
        long sleepMs = expectedMs - elapsedMs;
        if (sleepMs <= 0) return;
        try {
            Thread.sleep(Math.min(sleepMs, 200));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
}
