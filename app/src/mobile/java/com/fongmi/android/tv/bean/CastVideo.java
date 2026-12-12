package com.fongmi.android.tv.bean;

import android.text.TextUtils;

import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.server.Server;
import com.github.catvod.utils.Path;
import com.github.catvod.utils.Util;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

public record CastVideo(String name, String url, long position, Map<String, String> headers) {

    /** 投屏本地转发的 URL 前缀，由 Nano 的 OfflineCache Process 处理。 */
    private static final String LOCAL_CACHE_PATH = "/offline";

    public static CastVideo create(PlayerManager player, long position) {
        String url = player.getUrl();
        Map<String, String> headers = player.getHeaders();
        // 本地缓存回放：把投屏地址改造成手机本地 HTTP 转发端点。
        // DLNA 设备拿到的是 http://<手机IP>:<端口>/offline?... ，由本机从 SimpleCache 读取真实分片，
        // 既避开无网外网地址不可达，也不依赖设备携带鉴权请求头。
        if (player.isOffline() && !TextUtils.isEmpty(url)) {
            String uri = TextUtils.isEmpty(player.getPlayUri()) ? url : player.getPlayUri();
            String format = player.getFormat();
            url = localCacheUrl(uri, format);
            // 本地转发由本机读缓存，原始鉴权头不再需要发给 DLNA 设备。
            headers = new LinkedHashMap<>();
        }
        return new CastVideo(player.getMediaTitle(), url, position, headers);
    }

    /** 构造一个带原始 uri 与 mimeType 的本地缓存转发地址；参数用 URL-safe Base64 编码。 */
    private static String localCacheUrl(String uri, String format) {
        String u = Base64.getUrlEncoder().withoutPadding().encodeToString(uri.getBytes(StandardCharsets.UTF_8));
        String f = TextUtils.isEmpty(format) ? "" : Base64.getUrlEncoder().withoutPadding().encodeToString(format.getBytes(StandardCharsets.UTF_8));
        return Server.get().getAddress() + LOCAL_CACHE_PATH + "?u=" + u + "&f=" + f;
    }

    public CastVideo {
        headers = new LinkedHashMap<>(headers);
        if (url.startsWith("file")) url = Server.get().getAddress() + "/" + url.replace(Path.rootPath(), "").replace("://", "");
        if (url.contains("127.0.0.1")) url = url.replace("127.0.0.1", Util.getIp());
    }
}
