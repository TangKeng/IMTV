package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.content.Context;
import android.graphics.RectF;
import android.media.AudioManager;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.media3.ui.PlayerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;

public final class TouchInput extends BaseInput<TouchInput.Listener> implements ScaleGestureDetector.OnScaleGestureListener {

    private static final int FLING_DISTANCE_PX = 100;

    private enum ScrollAction {PENDING, NONE, SEEK, BRIGHTNESS, VOLUME}

    private final ScaleGestureDetector scaleDetector;
    private final PinchScale pinchScale = new PinchScale();
    private final RectF pinchContentBounds = new RectF();
    private final AudioManager manager;
    private final Activity activity;
    private final PlayerView videoView;
    private final Runnable endScaleCooldown = () -> scaling = false;
    private ScrollAction scrollAction = ScrollAction.PENDING;
    private boolean scaling;
    /**
     * 双指缩放是否已生效。私有 media3 裁剪掉了 VideoTransform / PlayerView 缩放 API，
     * 画面无法放大，这里仅用本地状态保留「缩放按钮先复位」的语义与手势反馈。
     */
    private boolean scaled;
    private boolean doubleTap;
    private boolean multiTouch;
    private boolean animating;
    private boolean locked;
    private float pivotX;
    private float pivotY;
    private float translationX;
    private float translationY;
    private float initialBrightness;
    private float initialVolume;

    public static TouchInput create(Activity activity, PlayerView videoView, Listener listener) {
        return new TouchInput(activity, videoView, listener);
    }

    private TouchInput(Activity activity, PlayerView videoView, Listener listener) {
        super(activity, listener);
        this.manager = (AudioManager) activity.getSystemService(Context.AUDIO_SERVICE);
        this.scaleDetector = new ScaleGestureDetector(activity, this);
        this.scaleDetector.setQuickScaleEnabled(false);
        this.videoView = videoView;
        this.activity = activity;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            finishSpeedPress();
            multiTouch = false;
            doubleTap = false;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) multiTouch = true;
        boolean handled = super.onTouchEvent(e);
        handled = scaleDetector.onTouchEvent(e) || handled;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) finishGesture(action == MotionEvent.ACTION_UP);
        return handled;
    }

    public void resetScale() {
        App.removeCallbacks(endScaleCooldown);
        scaling = false;
        scaled = false;
        pinchScale.reset();
        listener.onPinchScaleEnd();
    }

    public void setLock(boolean locked) {
        this.locked = locked;
        if (locked) cancelSeekTaps();
    }

    public boolean isScaled() {
        return scaled;
    }

    private boolean isMultiTouch(MotionEvent e) {
        return e.getPointerCount() > 1;
    }

    /**
     * 边缘判定必须基于接收触摸的视图自身尺寸与本地坐标，不能混用屏幕绝对坐标与
     * ResUtil.getScreenWidth()（后者按方向猜长/短边，全屏旋转后与实际视频宽度不符，
     * 会把整个右半屏误判为边缘而吞掉滑动）。
     */
    private boolean isEdgeTouch(MotionEvent e) {
        int width = videoView.getWidth();
        int height = videoView.getHeight();
        if (width <= 0 || height <= 0) return false;
        int edge = ResUtil.dp2px(24);
        return e.getX() < edge || e.getX() > width - edge || e.getY() < edge || e.getY() > height - edge;
    }

    /** 仅用于左右滑动切集的快速甩动判定，限制在两侧四分之一区域，避免误触。 */
    private boolean isOuterQuarter(MotionEvent e) {
        int width = videoView.getWidth();
        if (width <= 0) return false;
        int quarter = width / 4;
        return e.getX() <= quarter || e.getX() >= quarter * 3;
    }

    private void beginGesture() {
        resetSeekTime();
        scrollAction = ScrollAction.PENDING;
        initialBrightness = Util.getBrightness(activity);
        initialVolume = manager.getStreamVolume(AudioManager.STREAM_MUSIC);
    }

    private void finishGesture(boolean commitSeek) {
        finishSpeedPress();
        if (commitSeek && scrollAction == ScrollAction.SEEK) listener.onSeekEnd(consumeSeekTime());
        else resetSeekTime();
        listener.onTouchEnd();
        scrollAction = ScrollAction.PENDING;
        doubleTap = false;
        multiTouch = false;
    }

    @Override
    public boolean onDown(@NonNull MotionEvent e) {
        if (isMultiTouch(e) || isEdgeTouch(e) || scaling || locked) return true;
        beginGesture();
        return true;
    }

    @Override
    public void onLongPress(@NonNull MotionEvent e) {
        if (doubleTap || multiTouch || isEdgeTouch(e) || scaling || locked || isSeekTapActive()) return;
        beginSpeedPress();
    }

    @Override
    public boolean onScroll(MotionEvent e1, @NonNull MotionEvent e2, float distanceX, float distanceY) {
        if (multiTouch || isMultiTouch(e2) || isEdgeTouch(e1) || scaling || locked || isSpeedPressActive()) return true;
        float deltaX = e2.getX() - e1.getX();
        float deltaY = e1.getY() - e2.getY();
        if (scrollAction == ScrollAction.PENDING) scrollAction = selectScrollAction(Math.abs(deltaX), Math.abs(deltaY), e2);
        if (scrollAction == ScrollAction.SEEK) listener.onSeeking(setSeekTime((long) (deltaX * 50)));
        else if (scrollAction == ScrollAction.BRIGHTNESS) adjustBrightness(deltaY);
        else if (scrollAction == ScrollAction.VOLUME) adjustVolume(deltaY);
        return true;
    }

    @Override
    protected boolean acceptTap(MotionEvent e) {
        return !multiTouch && !isMultiTouch(e) && !isEdgeTouch(e) && !scaling;
    }

    @Override
    protected void onDoubleTapHandled() {
        doubleTap = true;
    }

    @Override
    protected boolean onSpeedPressBegin() {
        return listener.onSpeedPressStart();
    }

    @Override
    protected void onSpeedPressFinish() {
        listener.onSpeedPressEnd();
    }

    @Override
    public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
        if (multiTouch || isMultiTouch(e2) || isEdgeTouch(e1) || isOuterQuarter(e1) || scaling || hasScrollAction() || locked || animating) return true;
        animateVerticalFling(e1, e2);
        return true;
    }

    private boolean hasScrollAction() {
        return scrollAction != ScrollAction.PENDING && scrollAction != ScrollAction.NONE;
    }

    private ScrollAction selectScrollAction(float distanceX, float distanceY, MotionEvent event) {
        if ((float) Math.sqrt(distanceX * distanceX + distanceY * distanceY) < ResUtil.dp2px(20)) return ScrollAction.PENDING;
        if (distanceX >= distanceY) return ScrollAction.SEEK;
        // 整个播放器区域：左半屏上下滑调亮度，右半屏上下滑调音量。
        // 以接收触摸的视图自身宽度二分，避免全屏旋转后屏幕尺寸猜测值与实际视图不符。
        int width = videoView.getWidth();
        if (width <= 0) width = ResUtil.getScreenWidth(activity);
        return event.getX() > width / 2f ? ScrollAction.VOLUME : ScrollAction.BRIGHTNESS;
    }

    private void animateVerticalFling(MotionEvent e1, MotionEvent e2) {
        float dx = e2.getX() - e1.getX();
        float dy = e2.getY() - e1.getY();
        double angle = Math.toDegrees(Math.atan2(Math.abs(dy), Math.abs(dx)));
        if (angle > 70 && e1.getY() - e2.getY() > FLING_DISTANCE_PX) animateVerticalFling(-24, listener::onFlingUp);
        else if (angle > 70 && e2.getY() - e1.getY() > FLING_DISTANCE_PX) animateVerticalFling(24, listener::onFlingDown);
    }

    private void animateVerticalFling(int distance, Runnable action) {
        videoView.animate().translationYBy(ResUtil.dp2px(distance)).setDuration(150)
                .withStartAction(() -> animating = true)
                .withEndAction(() -> finishVerticalFling(action))
                .start();
    }

    private void finishVerticalFling(Runnable action) {
        videoView.animate().translationY(0).setDuration(100)
                .withStartAction(action)
                .withEndAction(() -> animating = false)
                .start();
    }

    private void adjustBrightness(float deltaY) {
        int height = videoView.getMeasuredHeight();
        float brightness = deltaY * 2.0f / height + initialBrightness;
        if (brightness < 0) brightness = 0f;
        if (brightness > 1.0f) brightness = 1.0f;
        WindowManager.LayoutParams attributes = activity.getWindow().getAttributes();
        attributes.screenBrightness = brightness;
        activity.getWindow().setAttributes(attributes);
        listener.onBright((int) (brightness * 100));
    }

    private void adjustVolume(float deltaY) {
        int height = videoView.getMeasuredHeight();
        int maxVolume = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        float deltaV = deltaY * 2.0f / height * maxVolume;
        float index = initialVolume + deltaV;
        if (index > maxVolume) index = maxVolume;
        if (index < 0) index = 0;
        manager.setStreamVolume(AudioManager.STREAM_MUSIC, (int) index, 0);
        listener.onVolume((int) (index / maxVolume * 100.0f));
    }

    @Override
    public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
        App.removeCallbacks(endScaleCooldown);
        if (!listener.isScaleEnabled() || hasScrollAction() || isSpeedPressActive() || locked || animating) return scaling = false;
        // 私有 media3 无 VideoTransform / getVideoBounds，画面缩放不可用；
        // 这里只初始化手势所需的几何与缩放基线，用于驱动缩放比例提示。
        pinchScale.setScale(1.0f, 1.0f);
        pinchContentBounds.set(0, 0, videoView.getWidth(), videoView.getHeight());
        pivotX = pinchContentBounds.centerX();
        pivotY = pinchContentBounds.centerY();
        translationX = 0;
        translationY = 0;
        setPinchPivot(detector);
        beginPinchScale();
        return scaling = true;
    }

    private void setPinchPivot(ScaleGestureDetector detector) {
        float focusX = detector.getFocusX() - videoView.getLeft();
        float focusY = detector.getFocusY() - videoView.getTop();
        if (PinchScale.useCenterPivot(multiTouch, focusX, focusY, videoView.getWidth(), videoView.getHeight())) {
            focusX = videoView.getWidth() / 2.0f;
            focusY = videoView.getHeight() / 2.0f;
        }
        float localPivotX = PinchScale.localFocus(focusX, translationX, pivotX, pinchScale.getVisualScaleX());
        float localPivotY = PinchScale.localFocus(focusY, translationY, pivotY, pinchScale.getVisualScaleY());
        translationX = focusX - localPivotX;
        translationY = focusY - localPivotY;
        pivotX = localPivotX;
        pivotY = localPivotY;
    }

    private void beginPinchScale() {
        RectF contentBounds = pinchContentBounds;
        float edgeScaleX = PinchScale.edgeContactScale(contentBounds.left, contentBounds.right, pivotX, videoView.getWidth(), translationX, pinchScale.getScaleX());
        float edgeScaleY = PinchScale.edgeContactScale(contentBounds.top, contentBounds.bottom, pivotY, videoView.getHeight(), translationY, pinchScale.getScaleY());
        pinchScale.begin(edgeScaleX, edgeScaleY);
    }

    @Override
    public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
        if (scaling && listener.isScaleEnabled()) scaled = pinchScale.getScaleX() > 1.0f || pinchScale.getScaleY() > 1.0f;
        pinchScale.end();
        listener.onPinchScaleEnd();
        App.post(endScaleCooldown, 500);
    }

    @Override
    public boolean onScale(@NonNull ScaleGestureDetector detector) {
        if (!scaling || !listener.isScaleEnabled()) return scaling = false;
        float factor = detector.getScaleFactor();
        float previousScaleX = pinchScale.getScaleX();
        float previousScaleY = pinchScale.getScaleY();
        float previousVisualScaleX = pinchScale.getVisualScaleX();
        float previousVisualScaleY = pinchScale.getVisualScaleY();
        pinchScale.update(factor);
        if (PinchScale.shouldConstrainTranslation(previousScaleX, previousVisualScaleX, pinchScale.getScaleX(), pinchScale.getVisualScaleX())) translationX = PinchScale.constrainTranslation(translationX, pinchContentBounds.left, pinchContentBounds.right, pivotX, pinchScale.getVisualScaleX(), videoView.getWidth());
        if (PinchScale.shouldConstrainTranslation(previousScaleY, previousVisualScaleY, pinchScale.getScaleY(), pinchScale.getVisualScaleY())) translationY = PinchScale.constrainTranslation(translationY, pinchContentBounds.top, pinchContentBounds.bottom, pivotY, pinchScale.getVisualScaleY(), videoView.getHeight());
        // 画面变换已移除，保留比例回调让缩放提示照常显示。
        listener.onPinchScale(pinchScale.getScaleX(), pinchScale.getScaleY());
        return true;
    }

    public interface Listener extends BaseInput.Listener {

        @Override
        void onDoubleTap();

        void onSeeking(long time);

        void onSeekEnd(long time);

        boolean onSpeedPressStart();

        void onSpeedPressEnd();

        void onBright(int progress);

        void onVolume(int progress);

        boolean isScaleEnabled();

        void onPinchScale(float scaleX, float scaleY);

        void onPinchScaleEnd();

        void onFlingUp();

        void onFlingDown();

        void onTouchEnd();
    }
}
