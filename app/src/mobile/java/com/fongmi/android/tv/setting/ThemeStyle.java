package com.fongmi.android.tv.setting;

import android.content.Context;
import android.util.TypedValue;

import androidx.annotation.ColorInt;
import androidx.annotation.StringRes;
import androidx.annotation.StyleRes;

import com.fongmi.android.tv.R;

/**
 * 主题风格（仅 mobile）。
 *
 * <p>每种风格对应 styles.xml 里的一套 palette_* 调色板，界面颜色全部走 ?attr/palette_*，
 * 所以换风格等于换一整套底色 / 墨色 / 强调色，而不只是换一个主色。
 * 这里额外带上几个代表色，供设置页的风格选择弹窗画小色板。</p>
 */
public enum ThemeStyle {

    PAPER(R.string.theme_style_paper, R.style.Theme_App, 0xFFF1EEE6, 0xFFFAF8F3, 0xFFE9E5DA, 0xFFB23A2B, 0xFF1B1A18, false),
    CYBER(R.string.theme_style_cyber, R.style.Theme_Palette_Cyber, 0xFF07060D, 0xFF12101C, 0xFF1C1930, 0xFFFF2D78, 0xFFF0EBFF, true),
    DIGITAL(R.string.theme_style_digital, R.style.Theme_Palette_Digital, 0xFF080E14, 0xFF101A22, 0xFF17262F, 0xFF2FA8FF, 0xFFE4F4FF, true),
    ART(R.string.theme_style_art, R.style.Theme_Palette_Art, 0xFFF2EDF7, 0xFFFAF7FE, 0xFFE6DDF0, 0xFF7A45C9, 0xFF1E1A26, false),
    METAL(R.string.theme_style_metal, R.style.Theme_Palette_Metal, 0xFF0C0D0E, 0xFF16181A, 0xFF212427, 0xFFC3CED8, 0xFFEDEFF1, true),
    CASUAL(R.string.theme_style_casual, R.style.Theme_Palette_Casual, 0xFFEFF5F0, 0xFFF9FCF9, 0xFFE0EDE3, 0xFF12A26B, 0xFF16211B, false);

    private final int name;
    private final int theme;
    private final int background;
    private final int surface;
    private final int surface2;
    private final int accent;
    private final int ink;
    private final boolean dark;

    ThemeStyle(@StringRes int name, @StyleRes int theme, @ColorInt int background, @ColorInt int surface, @ColorInt int surface2, @ColorInt int accent, @ColorInt int ink, boolean dark) {
        this.name = name;
        this.theme = theme;
        this.background = background;
        this.surface = surface;
        this.surface2 = surface2;
        this.accent = accent;
        this.ink = ink;
        this.dark = dark;
    }

    public static ThemeStyle of(int index) {
        ThemeStyle[] values = values();
        return values[Math.min(Math.max(index, 0), values.length - 1)];
    }

    /**
     * 取当前主题里某个 drawable 属性指向的资源 id（如 R.attr.theme_icon_vod）。
     * 用于菜单图标这类无法在 XML 里写 ?attr/ 的位置。
     */
    public static int drawable(Context context, int attr) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(attr, value, true)) return value.resourceId;
        return 0;
    }

    public String getName(Context context) {
        return context.getString(name);
    }

    @StringRes
    public int getNameRes() {
        return name;
    }

    @StyleRes
    public int getTheme() {
        return theme;
    }

    @ColorInt
    public int getBackground() {
        return background;
    }

    @ColorInt
    public int getSurface() {
        return surface;
    }

    @ColorInt
    public int getSurface2() {
        return surface2;
    }

    @ColorInt
    public int getAccent() {
        return accent;
    }

    @ColorInt
    public int getInk() {
        return ink;
    }

    public boolean isDark() {
        return dark;
    }
}
