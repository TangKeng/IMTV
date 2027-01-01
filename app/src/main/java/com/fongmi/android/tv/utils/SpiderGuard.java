package com.fongmi.android.tv.utils;

import android.content.SharedPreferences;
import android.util.Log;

import androidx.preference.PreferenceManager;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.exception.SpiderLoadException;
import com.github.catvod.utils.Crypto;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 解析器（spider）加载崩溃保护。
 *
 * <p>第三方 csp jar 会把自带原生库解到 cache 目录后再执行，原生段一旦 SIGSEGV，进程会被系统直接杀掉，
 * Java 层的 try/catch 拦不住。典型表现：设置某个点播地址后 App 闪退，重启再进还是闪退，因为每次进首页
 * 都会重新实例化同一个解析器。
 *
 * <p>做法是"先埋点、成功再撤销"：实例化解析器（含 init）之前，把 jar 指纹同步写进 pending 槽；
 * 实例化成功后清掉。下次启动时 pending 还留着，说明上一个进程就是死在这个 jar 上，于是把该 jar
 * 记进黑名单，之后不再实例化它里面的解析器——相关站点退化成一次普通的加载失败，不会再把整个进程带走。
 *
 * <p>按 jar 而不是按类拉黑，是因为 {@code com.github.catvod.spider.Init.getSpider} 这个原生入口由 jar 内
 * 所有 spider 共用，一个类崩了其它类大概率一样崩，按类拉黑只会让用户重启几十次。
 *
 * <p>黑名单以 jar 指纹为键，所以换点播地址或作者更新了 jar，旧记录自动失效，不用手工清理。
 */
public final class SpiderGuard {

    private static final String TAG = "SpiderGuard";
    private static final String KEY_PENDING = "spider_guard_pending";
    private static final String KEY_BLOCKED = "spider_guard_blocked";
    private static final String SEP = "|";

    private static volatile Set<String> blocked;
    private static volatile boolean restored;

    private SpiderGuard() {
    }

    /**
     * jar 指纹，空 jar（内置 spider 或非 jar 站点）返回空串，这类不参与保护。
     */
    public static String jarKey(String jar) {
        if (jar == null || jar.isEmpty()) return "";
        try {
            String md5 = Crypto.md5(jar);
            return md5 == null || md5.length() < 12 ? String.valueOf(jar.hashCode()) : md5.substring(0, 12);
        } catch (RuntimeException e) {
            return String.valueOf(jar.hashCode());
        }
    }

    /**
     * App 启动时调用：把上次进程留下的 pending 转成黑名单。幂等。
     */
    public static synchronized void restore() {
        if (restored) return;
        restored = true;
        SharedPreferences prefs = prefs();
        Set<String> set = new LinkedHashSet<>();
        try {
            Set<String> saved = prefs.getStringSet(KEY_BLOCKED, null);
            if (saved != null) set.addAll(saved);
            String pending = prefs.getString(KEY_PENDING, null);
            if (pending != null && !pending.isEmpty()) {
                String jar = pending.split("\\" + SEP)[0];
                if (!jar.isEmpty()) {
                    set.add(jar);
                    Log.w(TAG, "disabled spider jar after native crash: " + pending);
                }
            }
            if (pending == null && set.isEmpty()) {
                blocked = Collections.emptySet();
                return;
            }
            SharedPreferences.Editor editor = prefs.edit().remove(KEY_PENDING);
            if (set.isEmpty()) editor.remove(KEY_BLOCKED);
            else editor.putStringSet(KEY_BLOCKED, new HashSet<>(set));
            editor.commit();
        } catch (RuntimeException e) {
            Log.w(TAG, "restore failed", e);
        }
        blocked = Collections.unmodifiableSet(set);
    }

    /**
     * 已拉黑的 jar 直接抛异常，避免再次触发原生崩溃。
     */
    public static void require(String jarKey, String api) {
        if (!isBlocked(jarKey)) return;
        throw new SpiderLoadException(new IllegalStateException("该点播源在加载时崩溃过，已自动禁用（" + api + "），换一个点播地址或更新配置后会自动恢复"));
    }

    public static boolean isBlocked(String jarKey) {
        if (jarKey == null || jarKey.isEmpty()) return false;
        restore();
        Set<String> set = blocked;
        return set != null && set.contains(jarKey);
    }

    /**
     * 实例化前埋点，必须同步落盘：进程若在这里被原生崩溃杀掉，下次启动才读得到。
     */
    public static void arm(String jarKey, String api) {
        if (jarKey == null || jarKey.isEmpty()) return;
        try {
            prefs().edit().putString(KEY_PENDING, jarKey + SEP + api).commit();
        } catch (RuntimeException e) {
            Log.w(TAG, "arm failed", e);
        }
    }

    /**
     * 实例化成功（或只是普通异常）后撤销埋点。
     */
    public static void done() {
        try {
            prefs().edit().remove(KEY_PENDING).commit();
        } catch (RuntimeException e) {
            Log.w(TAG, "done failed", e);
        }
    }

    /**
     * 清空黑名单，给被禁用的 jar 再一次机会。
     */
    public static synchronized void clear() {
        try {
            prefs().edit().remove(KEY_PENDING).remove(KEY_BLOCKED).commit();
        } catch (RuntimeException e) {
            Log.w(TAG, "clear failed", e);
        }
        blocked = Collections.emptySet();
        restored = true;
    }

    private static SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(App.get());
    }
}
