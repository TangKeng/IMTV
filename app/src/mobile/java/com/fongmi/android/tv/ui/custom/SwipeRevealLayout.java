package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * 左滑露出右侧删除按钮的列表项容器（纯触摸实现，不依赖额外库）。
 *
 * <p>约定：第一个子 View 是删除面板（底层、靠右、固定宽度），第二个子 View 是内容层
 * （覆盖在上层，须为不透明背景）。只拦截水平手势，垂直方向交回 RecyclerView 正常滚动。
 *
 * <p>手势判定统一放在 {@link #dispatchTouchEvent(MotionEvent)}：它是所有触摸事件的必经入口，
 * 无论手指落在可点击的子 View（图片/按钮）还是不可点击的文本/空白区域都能捕获，
 * 保证整行任意位置都能左滑。同一时刻只允许一个打开由 Adapter 统一管理。
 */
public class SwipeRevealLayout extends FrameLayout {

    public interface Listener {
        /** 用户手势把面板滑开后回调，参数即当前是否打开。 */
        void onSwipe(boolean open);
    }

    private final int touchSlop;
    private View content;
    private View deletePanel;
    private int deleteWidth;
    private float downX;
    private float downY;
    private float startX;
    private boolean deciding;
    private boolean dragging;
    private boolean open;
    private Listener listener;

    public SwipeRevealLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        if (getChildCount() >= 2) {
            deletePanel = getChildAt(0);
            content = getChildAt(1);
        }
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (deletePanel != null) deleteWidth = deletePanel.getWidth();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /**
     * 在分发层判定手势：若不这样做，落在不可点击区域时 DOWN 无人消费，
     * ViewGroup 会跳过 onInterceptTouchEvent 直接走 onTouchEvent，导致滑动只在可点击的子 View 上生效。
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (content == null || !isEnabled()) return super.dispatchTouchEvent(ev);
        int action = ev.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                deciding = true;
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (deciding) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        // 水平手势：接管后续事件，先给可能收到 DOWN 的子 View 补发 CANCEL，
                        // 清掉按压高亮并避免滑动结束时误触发子 View 的点击。
                        deciding = false;
                        dragging = true;
                        startX = content.getTranslationX();
                        requestDisallowInterceptTouchEvent(true);
                        cancelChildTouch(ev);
                    } else if (Math.abs(dy) > touchSlop) {
                        // 垂直手势：交回 RecyclerView 正常滚动。
                        deciding = false;
                    }
                }
                break;
        }
        if (dragging) {
            if (action == MotionEvent.ACTION_MOVE) {
                float x = startX + ev.getX() - downX;
                content.setTranslationX(Math.max(-deleteWidth, Math.min(0, x)));
            } else if (action == MotionEvent.ACTION_UP) {
                dragging = false;
                apply(content.getTranslationX() < -deleteWidth / 2f, true);
            } else if (action == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                apply(open, true);
            }
            // 自己消费，不再分发给子 View（子 View 收不到 UP，就不会触发点击）。
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    /** 向已收到 DOWN 的子 View 补发 CANCEL，清掉按压态，避免滑动后残留选中高亮。 */
    private void cancelChildTouch(MotionEvent source) {
        MotionEvent cancel = MotionEvent.obtain(source);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
    }

    /** 更新开关状态并做位移动画；notify=false 用于绑定/复用时静默归位。 */
    private void apply(boolean open, boolean notify) {
        float target = open ? -deleteWidth : 0;
        if (this.open == open && content.getTranslationX() == target) return;
        this.open = open;
        if (notify) {
            content.animate().translationX(target).setDuration(200).start();
            if (listener != null) listener.onSwipe(open);
        } else {
            content.animate().cancel();
            content.setTranslationX(target);
        }
    }

    /** 供 Adapter 绑定时静默设置状态（无动画、不回调，避免 notify 递归）。 */
    public void setOpen(boolean open) {
        apply(open, false);
    }

    public boolean isOpen() {
        return open;
    }

    @Override
    protected void onDetachedFromWindow() {
        // 回收时静默归位，避免复用的 View 残留位移。
        apply(false, false);
        super.onDetachedFromWindow();
    }
}
