package com.fongmi.android.tv.utils;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Log;
import android.util.Rational;
import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.media3.ui.R;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.event.ActionEvent;
import com.fongmi.android.tv.receiver.ActionReceiver;
import com.fongmi.android.tv.setting.PlayerSetting;

import java.util.ArrayList;
import java.util.List;

public class PiP {

    private static final String TAG = "IMTV-PiP";

    /** 进入画中画的结果，失败原因要能落日志，否则入口链路上任何一步静默 return 都表现为「浮窗没出来且没提示」 */
    public enum Result {
        OK, IN_PIP, NO_PIP, DISABLED, REFUSED, ERROR
    }

    private PictureInPictureParams.Builder builder;
    private boolean autoEnter;

    public static boolean noPiP() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !App.get().getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    public PiP() {
        if (noPiP()) return;
        this.builder = new PictureInPictureParams.Builder();
    }

    @TargetApi(Build.VERSION_CODES.O)
    private RemoteAction buildRemoteAction(Activity activity, @DrawableRes int icon, @StringRes int title, String action) {
        return new RemoteAction(Icon.createWithResource(activity, icon), activity.getString(title), "", ActionReceiver.getPendingIntent(activity, action));
    }

    private RemoteAction getPlayPauseAction(Activity activity, boolean play) {
        if (play) return buildRemoteAction(activity, R.drawable.exo_icon_pause, R.string.exo_controls_pause_description, ActionEvent.PAUSE);
        return buildRemoteAction(activity, R.drawable.exo_icon_play, R.string.exo_controls_play_description, ActionEvent.PLAY);
    }

    public void update(Activity activity, View view) {
        try {
            if (noPiP()) return;
            Rect rect = new Rect();
            view.getGlobalVisibleRect(rect);
            builder.setSourceRectHint(rect);
            activity.setPictureInPictureParams(builder.build());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void update(Activity activity, boolean play) {
        try {
            if (noPiP()) return;
            List<RemoteAction> actions = new ArrayList<>();
            actions.add(buildRemoteAction(activity, com.fongmi.android.tv.R.drawable.ic_action_audio, R.string.exo_controls_hide, ActionEvent.AUDIO));
            actions.add(getPlayPauseAction(activity, play));
            actions.add(buildRemoteAction(activity, R.drawable.exo_icon_next, R.string.exo_controls_next_description, ActionEvent.NEXT));
            activity.setPictureInPictureParams(builder.setActions(actions).build());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** Android 12+ 是否已把「离开时自动进入画中画」交给系统；true 时调用方不要再手动 enter，否则会打断系统转场 */
    public boolean isAutoEnter() {
        return autoEnter;
    }

    /**
     * Android 12+ 的自动进入开关：准备好时打开，系统会在 onUserLeaveHint 之后自己完成转场，
     * 不依赖我们这一帧里读到的轨道/尺寸状态，因此不会因为「离开瞬间还没就绪」而整次丢掉。
     */
    public void setAutoEnter(Activity activity, boolean enable) {
        if (noPiP() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        if (autoEnter == enable) return;
        try {
            builder.setAutoEnterEnabled(enable);
            activity.setPictureInPictureParams(builder.build());
            autoEnter = enable;
        } catch (Exception e) {
            Log.w(TAG, "setAutoEnter(" + enable + ") 失败: " + e);
        }
    }

    public Result enter(Activity activity, int width, int height) {
        if (noPiP()) return log(Result.NO_PIP, width, height, null);
        if (activity.isInPictureInPictureMode()) return Result.IN_PIP;
        if (!PlayerSetting.isBackgroundPiP()) return log(Result.DISABLED, width, height, null);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) builder.setSeamlessResizeEnabled(true);
            builder.setAspectRatio(getRational(width, height));
            if (!activity.enterPictureInPictureMode(builder.build())) return log(Result.REFUSED, width, height, null);
            return Result.OK;
        } catch (Exception e) {
            return log(Result.ERROR, width, height, e);
        }
    }

    private Result log(Result result, int width, int height, Exception e) {
        if (e == null) Log.w(TAG, "进入画中画失败: " + result + " size=" + width + "x" + height + " background=" + PlayerSetting.getBackground());
        else Log.w(TAG, "进入画中画失败: " + result + " size=" + width + "x" + height, e);
        return result;
    }

    private Rational getRational(int width, int height) {
        if (width <= 0 || height <= 0) return new Rational(16, 9);
        Rational limitWide = new Rational(239, 100);
        Rational limitTall = new Rational(100, 239);
        Rational rational = new Rational(width, height);
        if (rational.isInfinite()) return new Rational(16, 9);
        if (rational.floatValue() > limitWide.floatValue()) return limitWide;
        if (rational.floatValue() < limitTall.floatValue()) return limitTall;
        return rational;
    }
}
