package com.nodieu.videonotebook;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * A soft, premium rainbow sphere: a slowly turning pastel rainbow with a glassy
 * highlight and a breathing glow. Can carry a small number badge (1, 2, 3).
 */
public class RainbowSphereView extends View {

    private static final int[] RAINBOW = {
            0xFFFF7AA8, 0xFFFFB27A, 0xFFFFE680, 0xFF8AF0A8,
            0xFF70D6FF, 0xFF7F8CFF, 0xFFC487FF, 0xFFFF7AA8
    };

    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint soften = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix spin = new Matrix();
    private SweepGradient sweep;

    private ValueAnimator anim;
    private float angle, breath;
    private int number;
    private boolean breathe = true;
    private long period = 9000;

    public RainbowSphereView(Context c) {
        super(c);
        rim.setStyle(Paint.Style.STROKE);
        rim.setColor(0x66FFFFFF);
        badgeFill.setColor(0xFFFFFFFF);
        badgeStroke.setStyle(Paint.Style.STROKE);
        badgeStroke.setColor(0xFF1F1E1D);
        badgeText.setColor(0xFF1F1E1D);
        badgeText.setTextAlign(Paint.Align.CENTER);
        badgeText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    }

    public void setNumber(int n) { number = n; invalidate(); }

    public void setBreathing(boolean on) { breathe = on; }

    /** Faster spin while the menu is open, calm spin otherwise. */
    public void setFast(boolean fast) {
        long p = fast ? 3200 : 9000;
        if (p == period) return;
        period = p;
        if (anim != null) {
            float f = anim.getAnimatedFraction();
            anim.setDuration(period);
            anim.setCurrentPlayTime((long) (f * period));
        }
    }

    private float dpx(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(period);
        anim.setRepeatCount(ValueAnimator.INFINITE);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator a) {
                float f = (Float) a.getAnimatedValue();
                angle = f * 360f;
                breath = (float) (0.5 + 0.5 * Math.sin(f * Math.PI * 4));
                invalidate();
            }
        });
        anim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (anim != null) { anim.cancel(); anim = null; }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float cx = w / 2f, cy = h / 2f, r = radius(w, h);
        float g = Math.min(w, h) / 2f;
        glow.setShader(new RadialGradient(cx, cy + r * 0.12f, g,
                new int[]{0x99C084FC, 0x55FF7AB6, 0x00FF7AB6}, new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        sweep = new SweepGradient(cx, cy, RAINBOW, null);
        fill.setShader(sweep);
        soften.setShader(new RadialGradient(cx, cy, r,
                new int[]{0x8CFFFFFF, 0x26FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        shine.setShader(new RadialGradient(cx - r * 0.36f, cy - r * 0.42f, r * 0.7f,
                new int[]{0xE6FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        edge.setShader(new RadialGradient(cx, cy, r,
                new int[]{0x00000000, 0x00000000, 0x4D2A1458}, new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        rim.setStrokeWidth(dpx(1));
        badgeStroke.setStrokeWidth(dpx(1.5f));
    }

    private float radius(int w, int h) { return Math.min(w, h) * 0.34f; }

    @Override
    protected void onDraw(Canvas c) {
        if (sweep == null) return;
        int w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float r = radius(w, h) * (breathe ? 1f + 0.025f * breath : 1f);

        glow.setAlpha((int) (150 + 105 * breath));
        c.drawCircle(cx, cy, Math.min(w, h) / 2f, glow);

        spin.setRotate(angle, cx, cy);
        sweep.setLocalMatrix(spin);
        c.drawCircle(cx, cy, r, fill);
        c.drawCircle(cx, cy, r, soften);
        c.drawCircle(cx, cy, r, edge);
        c.drawCircle(cx, cy, r, shine);
        c.drawCircle(cx, cy, r - dpx(0.5f), rim);

        if (number > 0) {
            float br = Math.max(dpx(9), r * 0.34f);
            float bx = cx + r * 0.74f, by = cy + r * 0.74f;
            c.drawCircle(bx, by, br, badgeFill);
            c.drawCircle(bx, by, br, badgeStroke);
            badgeText.setTextSize(br * 1.15f);
            Paint.FontMetrics fm = badgeText.getFontMetrics();
            c.drawText(String.valueOf(number), bx, by - (fm.ascent + fm.descent) / 2f, badgeText);
        }
    }
}
