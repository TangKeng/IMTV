package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import com.github.catvod.utils.Crypto;
import com.github.catvod.utils.Json;
import com.github.catvod.utils.Path;

import java.io.File;
import java.nio.charset.StandardCharsets;

/**
 * 点播配置内容缓存。
 *
 * <p>以配置地址为键缓存订阅返回的原始 JSON，有效期 12 小时。每次打开 App 时若缓存存在且未过期
 * 则直接使用缓存，否则重新获取；用户修改或切换地址时主动失效，保证一定重新拉取。
 *
 * <p>放在 {@code filesDir} 而非 {@code cacheDir}，避免系统在存储紧张时提前清掉缓存导致重复请求。
 */
final class ConfigCache {

    /** 缓存有效期：12 小时。 */
    private static final long MAX_AGE = 12L * 60 * 60 * 1000;

    private static final String DIR = "config-cache";

    private ConfigCache() {
    }

    /** 读取未过期且内容有效的缓存；不存在、已过期或损坏时返回 null。 */
    static String get(String url) {
        if (TextUtils.isEmpty(url)) return null;
        File file = getFile(url);
        if (!file.isFile()) return null;
        if (System.currentTimeMillis() - file.lastModified() > MAX_AGE) {
            file.delete();
            return null;
        }
        String json = Path.read(file);
        if (TextUtils.isEmpty(json)) return null;
        try {
            if (!Json.parse(json).isJsonObject()) return null;
        } catch (Exception e) {
            file.delete();
            return null;
        }
        return json;
    }

    /** 写入缓存，以当前时间作为缓存时间。 */
    static void put(String url, String json) {
        if (TextUtils.isEmpty(url) || TextUtils.isEmpty(json)) return;
        try {
            File file = getFile(url);
            Path.writeAtomically(file, json.getBytes(StandardCharsets.UTF_8));
            file.setLastModified(System.currentTimeMillis());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** 地址变更时清除缓存，强制下次重新获取。 */
    static void invalidate(String url) {
        if (TextUtils.isEmpty(url)) return;
        File file = getFile(url);
        if (file.exists()) file.delete();
    }

    private static File getFile(String url) {
        return new File(Path.files(DIR), Crypto.md5(url) + ".json");
    }
}
