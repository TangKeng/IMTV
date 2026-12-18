package com.fongmi.android.tv.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.color.MaterialColors;

/**
 * Hero 轮播指示块：正方形、略大于常见圆点，选中项使用朱砂渐变，未选中为半透明白。
 * 实测在 ViewPager2 上方用子 View 逐个绘制会不生效，这里改为自绘整排方块，保证任何层级下都能显示。
 */
public class HeroDotsView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int count;
    private int selected;

    private int size;
    private int gap;
    private float radius;

    private int onStart;
    private int onCenter;
    private int off;

    public HeroDotsView(@NonNull Context context) {
        this(context, null);
    }

    public HeroDotsView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public HeroDotsView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        size = ResUtil.dp2px(10);
        gap = ResUtil.dp2px(6);
        radius = ResUtil.dp2px(3);
        // 颜色跟随当前主题风格：选中项用强调色渐变，未选中为半透明白
        onStart = MaterialColors.getColor(context, R.attr.palette_accent_light, Color.WHITE);
        onCenter = MaterialColors.getColor(context, R.attr.palette_accent, Color.WHITE);
        off = MaterialColors.getColor(context, R.attr.palette_dot_off, Color.WHITE);
    }

    public void setDots(int count, int selected) {
        this.count = Math.max(count, 0);
        this.selected = Math.min(Math.max(selected, 0), Math.max(this.count - 1, 0));
        setVisibility(this.count > 1 ? VISIBLE : GONE);
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = count > 0 ? count * size + (count - 1) * gap : 0;
        setMeasuredDimension(width + getPaddingLeft() + getPaddingRight(), size + getPaddingTop() + getPaddingBottom());
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        float top = getPaddingTop();
        float left = getPaddingLeft();
        for (int i = 0; i < count; i++) {
            rect.set(left, top, left + size, top + size);
            if (i == selected) {
                paint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom, new int[]{onStart, onCenter}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            } else {
                paint.setShader(null);
                paint.setColor(off);
            }
            canvas.drawRoundRect(rect, radius, radius, paint);
            left += size + gap;
        }
        paint.setShader(null);
    }
}
