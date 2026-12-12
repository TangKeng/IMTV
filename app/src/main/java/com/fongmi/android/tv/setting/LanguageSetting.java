package com.fongmi.android.tv.setting;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;

import androidx.preference.PreferenceManager;

import com.fongmi.android.tv.App;
import com.github.catvod.utils.Prefers;

import java.util.Locale;

/**
 * 应用内语言设置。
 *
 * <p>默认简体中文：首次安装即使系统语言为英文也显示中文。语言偏好写入默认 SharedPreferences，
 * 在 {@link App#attachBaseContext(Context)} 与两端 BaseActivity#attachBaseContext 中包裹 Context，
 * 让 Application 与 Activity 的资源都使用所选 locale（ResUtil 走 Application 资源，必须一起处理）。
 *
 * <p>不依赖 AppCompatDelegate.setApplicationLocales：该 API 在 API 33+ 需要已存在的 Activity delegate，
 * 且存储要明确 opt-in；这里直接管理配置，双 flavor 行为一致。
 */
public final class LanguageSetting {

    /** 跟随系统。 */
    public static final String SYSTEM = "system";
    /** 简体中文（默认）。 */
    public static final String ZH_CN = "zh-CN";
    /** 繁體中文。 */
    public static final String ZH_TW = "zh-TW";
    /** English. */
    public static final String EN = "en";

    private static final String KEY = "language";
    private static final String[] CODES = {SYSTEM, ZH_CN, ZH_TW, EN};

    private LanguageSetting() {
    }

    private static String codeOf(Context context) {
        try {
            return normalize(PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, ZH_CN));
        } catch (Exception e) {
            return ZH_CN;
        }
    }

    private static String normalize(String code) {
        for (String item : CODES) if (item.equals(code)) return item;
        return ZH_CN;
    }

    public static String get() {
        return normalize(Prefers.getString(KEY, ZH_CN));
    }

    public static void put(int index) {
        if (index < 0 || index >= CODES.length) return;
        put(CODES[index]);
    }

    public static void put(String code) {
        Prefers.put(KEY, normalize(code));
        applyAppResources();
    }

    public static int getIndex() {
        String code = get();
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return i;
        return 1;
    }

    /** 把配置里的 locale 调整为所选语言；跟随系统时原样返回。 */
    public static Context wrap(Context context) {
        String code = codeOf(context);
        if (SYSTEM.equals(code)) return context;
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(code));
        return context.createConfigurationContext(config);
    }

    /** Application 上下文不会随 Activity 重建，切换语言后需单独更新，否则 ResUtil 仍取旧语言。 */
    public static void applyAppResources() {
        try {
            Resources resources = App.get().getResources();
            Configuration config = new Configuration(resources.getConfiguration());
            String code = get();
            config.setLocale(SYSTEM.equals(code) ? Locale.getDefault() : Locale.forLanguageTag(code));
            resources.updateConfiguration(config, resources.getDisplayMetrics());
        } catch (Throwable ignored) {
        }
    }

    /** 语言切换后重启到首页，确保所有已打开页面按新语言重建。 */
    public static void restart(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (intent == null) return;
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(intent);
        if (context instanceof Activity) {
            ((Activity) context).overridePendingTransition(0, 0);
            ((Activity) context).finish();
        }
    }
}
