package com.fongmi.android.tv.playback;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.view.Display;
import android.view.Surface;

import com.fongmi.android.tv.utils.ResUtil;

public final class PlaybackOrientation {

    public static int getRotateOrientation(Context context) {
        if (ResUtil.isLand(context)) return ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
        return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    }

    public static int getEnterFullscreenOrientation(boolean portraitVideo) {
        if (portraitVideo) return ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
        return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    }

    public static int getExitFullscreenOrientation(boolean portMode) {
        if (portMode) return ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
        return ActivityInfo.SCREEN_ORIENTATION_FULL_USER;
    }

    public static int getLockOrientation(Context context, boolean lock, boolean rotate) {
        return lock ? getSideOrientation(context) : getPlayerOrientation(context, rotate);
    }

    public static int getLockOrientation(Context context, boolean lock, boolean rotate, boolean allowFullUser) {
        if (lock) return getSideOrientation(context);
        if (!rotate && allowFullUser) return ActivityInfo.SCREEN_ORIENTATION_FULL_USER;
        if (rotate) return getPlayerOrientation(context, true);
        return getUnlockOrientation(context);
    }

    /**
     * 解锁后回到「跟随重力」，但只在当前所处的这一侧内跟随。
     *
     * <p>侧别只看 <b>屏幕此刻的实际旋转</b>（{@link Display#getRotation()}），不看 resources 的
     * {@code orientation}：这个播放页在竖屏沉浸 / 全屏之间切换时，resources 可能是旧的
     * （实测横屏全屏时 {@code ResUtil.isLand()} 仍返回 false），按它算就会把「横屏解锁」算成竖屏。</p>
     *
     * <p>之前横屏解锁走的是 {@link ActivityInfo#SCREEN_ORIENTATION_SENSOR_LANDSCAPE}，它还要问传感器：
     * 手机平放或系统开了旋转锁时传感器给 0 度，系统就把请求落成竖屏——「横屏解锁后自己跳回竖屏」。
     * 换成 {@code USER_LANDSCAPE} / {@code USER_PORTRAIT}：仍可随重力在 90° / 270° 之间翻转，
     * 但不会跨到另一侧。</p>
     */
    public static int getUnlockOrientation(Context context) {
        boolean land = false;
        Display display = ResUtil.getDisplay(context);
        if (display != null) {
            int rotation = display.getRotation();
            land = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270;
        }
        return land ? ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE : ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
    }

    public static int getPortAutoRotateOrientation() {
        return ActivityInfo.SCREEN_ORIENTATION_FULL_USER;
    }

    public static int getLandAutoRotateOrientation() {
        return ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
    }

    public static int getPortraitVideoSizeOrientation() {
        return ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
    }

    public static int getLandscapeVideoSizeOrientation() {
        return ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE;
    }

    public static int getPlayerOrientation(Context context, boolean rotate) {
        if (rotate || !ResUtil.isLand(context)) return ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT;
        return ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
    }

    /**
     * 锁屏方向 = 「钉住此刻的显示方向」，横屏锁完还是横屏、竖屏锁完还是竖屏。
     *
     * <p>用 {@link ActivityInfo#SCREEN_ORIENTATION_LOCKED}（API 18+）而不是具体的一侧：
     * 之前返回 {@code SENSOR_LANDSCAPE}，这个值仍要交给传感器判定，手机平放桌上或竖着拿而画面被
     * 强制横屏时，传感器推荐的是 0 度，系统就把锁定请求落成了竖屏——「全屏横屏点锁定却跳竖屏」的成因。
     * {@code LOCKED} 不再询问传感器，直接沿用当前显示旋转。</p>
     */
    private static int getSideOrientation(Context context) {
        return ActivityInfo.SCREEN_ORIENTATION_LOCKED;
    }
}
