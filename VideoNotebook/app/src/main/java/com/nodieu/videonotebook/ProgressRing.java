package com.nodieu.videonotebook;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** A round progress ring with the percentage in the middle. Fills in with a short animation. */
public class ProgressRing extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private int[] colors = {0xFFC084FC, 0xFF22D3EE};
    private float stroke;
    private float target, shown;

    public ProgressRing(Context c, float strokeDp, float textSp) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        stroke = strokeDp * d;
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(stroke);
        track.setColor(0x1FFFFFFF);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(stroke);
        arc.setStrokeCap(Paint.Cap.ROUND);
        label.setColor(0xFFFFFFFF);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        label.setTextSize(textSp * c.getResources().getDisplayMetrics().scaledDensity);
    }

    /** One color, or two for a gradient. */
    public void setColors(int... c) {
        colors = c.length == 1 ? new int[]{c[0], c[0]} : c;
        updateShader();
        invalidate();
    }

    /** 0 to 100. */
    public void setProgress(int percent, boolean animate) {
        target = Math.max(0, Math.min(100, percent));
        if (!animate) { shown = target; invalidate(); return; }
        ValueAnimator a = ValueAnimator.ofFloat(0f, target);
        a.setDuration(800);
        a.setStartDelay(150);
        a.setInterpolator(new DecelerateInterpolator(1.6f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override public void onAnimationUpdate(ValueAnimator v) {
                shown = (Float) v.getAnimatedValue();
                invalidate();
            }
        });
        a.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        float s = Math.min(w, h);
        box.set((w - s) / 2f + stroke / 2f, (h - s) / 2f + stroke / 2f, (w + s) / 2f - stroke / 2f, (h + s) / 2f - stroke / 2f);
        updateShader();
    }

    private void updateShader() {
        if (getWidth() == 0) return;
        SweepGradient g = new SweepGradient(getWidth() / 2f, getHeight() / 2f, colors, null);
        Matrix m = new Matrix();
        m.setRotate(-90, getWidth() / 2f, getHeight() / 2f);
        g.setLocalMatrix(m);
        arc.setShader(g);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawOval(box, track);
        if (shown > 0.5f) c.drawArc(box, -90, 360 * shown / 100f, false, arc);
        Paint.FontMetrics fm = label.getFontMetrics();
        c.drawText(Math.round(shown) + "%", getWidth() / 2f, getHeight() / 2f - (fm.ascent + fm.descent) / 2f, label);
    }
}
