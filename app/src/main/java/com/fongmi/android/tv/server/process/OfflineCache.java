package com.fongmi.android.tv.server.process;

import android.net.Uri;
import android.text.TextUtils;

import androidx.media3.common.C;
import androidx.media3.common.MimeTypes;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.cache.CacheDataSource;

import com.fongmi.android.tv.player.exo.ExoMediaSourceFactory;
import com.fongmi.android.tv.server.Nano;
import com.fongmi.android.tv.server.Server;
import com.fongmi.android.tv.server.impl.Process;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;

/**
 * 本地下载缓存的 HTTP 转发端点（供 DLNA 投屏使用），路径 {@code /offline}。
 *
 * <p>地址形如 {@code /offline?u=<base64(url)>&f=<base64(mimeType)>}。本机从
 * {@link ExoMediaSourceFactory#getCache()} 读取真实缓存字节返回，投屏设备只与本机通信，
 * 既不依赖外网可达，也不需要携带鉴权头。
 *
 * <p>分片流（HLS/DASH）的 playlist 内引用分片绝对 URL，回放时 media3 把每个分片 URL 当作
 * 独立 cacheKey；这里把 playlist 里的分片 URL 逐个改写成同样的本地 /offline 地址，形成闭环。
 */
public class OfflineCache implements Process {

    private static final String PATH = "/offline";
    private static final Pattern ATTR_URI = Pattern.compile("URI=\"([^\"]+)\"");
    private static final Pattern BASE_URL = Pattern.compile("(<BaseURL[^>]*>)([^<]+)(</BaseURL>)");
    private static final Pattern DASH_ATTR = Pattern.compile("(media|sourceURL|initialization)=\"([^\"]+)\"");

    @Override
    public boolean isRequest(IHTTPSession session, String url) {
        return url.startsWith(PATH);
    }

    @Override
    public Response doResponse(IHTTPSession session, String url, Map<String, String> files) {
        Map<String, String> params = session.getParms();
        String uri = decode(params.get("u"));
        String format = decode(params.get("f"));
        if (TextUtils.isEmpty(uri)) return Nano.error(Status.BAD_REQUEST, "Missing cache url");
        try {
            if (isPlaylist(uri, format)) return servePlaylist(uri, format);
            return serveMedia(session, uri, format);
        } catch (Exception e) {
            return Nano.error(Status.NOT_FOUND, "Cache miss: " + e.getMessage());
        }
    }

    /** progressive 分片/整文件：按 Range 从缓存读取并输出，支持拖进度。 */
    private Response serveMedia(IHTTPSession session, String uri, String format) throws IOException {
        Range range = Range.parse(session.getHeaders().get("range"));
        // 先用 LENGTH_UNSET 探测缓存里该 key 的实际总长度。
        long total = length(uri);
        if (total <= 0) return Nano.error(Status.NOT_FOUND, "Not cached");

        long start = range == null ? 0 : Math.min(range.start(), Math.max(0, total - 1));
        long length = (range == null || range.end() < 0) ? total - start : Math.min(range.end() - start + 1, total - start);
        byte[] data = read(uri, start, length);
        if (data == null || data.length == 0) return Nano.error(Status.NOT_FOUND, "Not cached");

        Response response = NanoHTTPD.newFixedLengthResponse(range == null ? Status.OK : Status.PARTIAL_CONTENT, mime(uri, format), new ByteArrayInputStream(data), data.length);
        response.addHeader("Accept-Ranges", "bytes");
        response.addHeader("Content-Range", "bytes " + start + "-" + (start + data.length - 1) + "/" + total);
        return response;
    }

    /** playlist：读取缓存文本，把其中分片 URL 改写成走本机 /offline 的绝对地址。 */
    private Response servePlaylist(String uri, String format) throws IOException {
        byte[] raw = read(uri, 0, C.LENGTH_UNSET);
        if (raw == null || raw.length == 0) return Nano.error(Status.NOT_FOUND, "Playlist not cached");
        String text = new String(raw, StandardCharsets.UTF_8);
        boolean hls = MimeTypes.APPLICATION_M3U8.equals(format) || uri.toLowerCase(Locale.ROOT).contains(".m3u8");
        String mime = hls ? "application/vnd.apple.mpegurl" : "application/dash+xml";
        String rewritten = hls ? rewriteHls(text, uri) : rewriteDash(text, uri);
        byte[] out = rewritten.getBytes(StandardCharsets.UTF_8);
        Response response = NanoHTTPD.newFixedLengthResponse(Status.OK, mime, new ByteArrayInputStream(out), out.length);
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    /** HLS：#EXT-X-KEY/MAP 的 URI 属性与每个分片/子 playlist 行都改成本地转发地址。 */
    private String rewriteHls(String text, String base) {
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                sb.append(line).append('\n');
                continue;
            }
            if (trimmed.startsWith("#")) {
                Matcher matcher = ATTR_URI.matcher(line);
                StringBuffer replaced = new StringBuffer();
                while (matcher.find()) {
                    String absolute = resolve(base, matcher.group(1));
                    matcher.appendReplacement(replaced, Matcher.quoteReplacement("URI=\"" + localUrl(absolute) + "\""));
                }
                matcher.appendTail(replaced);
                sb.append(replaced).append('\n');
            } else {
                sb.append(localUrl(resolve(base, trimmed))).append('\n');
            }
        }
        return sb.toString();
    }

    /** DASH：BaseURL 节点与 SegmentURL/@media、@sourceURL、@initialization 属性改成本地转发。 */
    private String rewriteDash(String text, String base) {
        Matcher baseUrl = BASE_URL.matcher(text);
        StringBuffer tmp = new StringBuffer();
        while (baseUrl.find()) {
            String absolute = resolve(base, baseUrl.group(2).trim());
            baseUrl.appendReplacement(tmp, Matcher.quoteReplacement(baseUrl.group(1) + localUrl(absolute) + baseUrl.group(3)));
        }
        baseUrl.appendTail(tmp);
        Matcher attr = DASH_ATTR.matcher(tmp.toString());
        StringBuffer out = new StringBuffer();
        while (attr.find()) {
            String absolute = resolve(base, attr.group(2));
            attr.appendReplacement(out, Matcher.quoteReplacement(attr.group(1) + "=\"" + localUrl(absolute) + "\""));
        }
        attr.appendTail(out);
        return out.toString();
    }

    private String resolve(String base, String ref) {
        try {
            return URI.create(base).resolve(ref).toString();
        } catch (Exception e) {
            return ref;
        }
    }

    private String localUrl(String uri) {
        String u = Base64.getUrlEncoder().withoutPadding().encodeToString(uri.getBytes(StandardCharsets.UTF_8));
        return Server.get().getAddress() + PATH + "?u=" + u + "&f=";
    }

    private boolean isPlaylist(String uri, String format) {
        if (MimeTypes.APPLICATION_M3U8.equals(format) || MimeTypes.APPLICATION_MPD.equals(format)) return true;
        String lower = uri.toLowerCase(Locale.ROOT);
        return lower.contains(".m3u8") || lower.contains(".mpd");
    }

    private String mime(String uri, String format) {
        if (!TextUtils.isEmpty(format)) return format;
        return MimeTypes.VIDEO_MP4;
    }

    /** 探测缓存中该 uri 的总字节数。 */
    private long length(String uri) throws IOException {
        DataSource source = createSource();
        try {
            return source.open(new DataSpec.Builder().setUri(uri).build());
        } finally {
            source.close();
        }
    }

    private DataSource createSource() {
        return new CacheDataSource.Factory()
                .setCache(ExoMediaSourceFactory.getCache())
                .setCacheWriteDataSinkFactory(null)
                .setUpstreamDataSourceFactory(OfflineCache::unavailable)
                .setFlags(0)
                .createDataSource();
    }

    /** 只读缓存：缓存未命中时立即失败，绝不回源网络。 */
    private static DataSource unavailable() {
        return new BaseDataSource(false) {
            @Override
            public long open(DataSpec dataSpec) throws IOException {
                throw new IOException("offline cache miss");
            }

            @Override
            public int read(byte[] buffer, int offset, int length) {
                return C.RESULT_END_OF_INPUT;
            }

            @Override
            public Uri getUri() {
                return null;
            }

            @Override
            public void close() {
            }
        };
    }

    /** 从缓存读指定区间字节；length 为 C.LENGTH_UNSET 时读到结尾。 */
    private byte[] read(String uri, long position, long length) throws IOException {
        DataSource source = createSource();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            DataSpec spec = new DataSpec.Builder().setUri(uri).setPosition(position).setLength(length).build();
            source.open(spec);
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = source.read(buffer, 0, buffer.length)) != C.RESULT_END_OF_INPUT) out.write(buffer, 0, n);
        } finally {
            source.close();
        }
        return out.toByteArray();
    }

    private String decode(String value) {
        if (TextUtils.isEmpty(value)) return "";
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private record Range(long start, long end) {
        static Range parse(String header) {
            if (TextUtils.isEmpty(header) || !header.startsWith("bytes=")) return null;
            String[] parts = header.substring(6).trim().split("-", 2);
            try {
                long start = Long.parseLong(parts[0].trim());
                long end = parts.length > 1 && !parts[1].trim().isEmpty() ? Long.parseLong(parts[1].trim()) : -1;
                return new Range(start, end);
            } catch (Exception e) {
                return null;
            }
        }
    }
}
