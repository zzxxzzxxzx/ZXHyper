package com.zxhyper.app.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import com.zxhyper.app.util.UiHelper;

/** Open-bottom circular arc gauge displaying the target Display Refresh Rate (Hz). */
public class RefreshRateGaugeView extends View {
    private static final float START_ANGLE = 135f;
    private static final float SWEEP_MAX = 270f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Matrix shaderMatrix = new Matrix();

    private final float density;
    private SweepGradient sweepGradient;
    private int targetHz = 120;
    private int maxHz = 120;
    private float animatedFraction = 0.85f;
    private ValueAnimator animator;

    public RefreshRateGaugeView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;

        float stroke = 10.5f * density;
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(stroke);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(0xFF1D2A44);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        valuePaint.setTextSize(38f * density);
        valuePaint.setTypeface(UiHelper.TF_BOLD);
        valuePaint.setColor(UiHelper.COL_TEXT);
        valuePaint.setTextAlign(Paint.Align.CENTER);

        unitPaint.setTextSize(18f * density);
        unitPaint.setTypeface(UiHelper.TF_MEDIUM);
        unitPaint.setColor(0xFFCBD5E1);
        unitPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setRefreshRate(int hz, int panelMaxHz, boolean animate) {
        this.targetHz = Math.max(hz, 0);
        this.maxHz = Math.max(panelMaxHz, Math.max(hz, 60));
        float desired = targetHz <= 0 ? 0f : Math.min(1f, Math.max(0.32f, (float) targetHz / (float) this.maxHz));
        if (targetHz == this.maxHz) {
            desired = 0.94f;
        }
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!animate) {
            animatedFraction = desired;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(animatedFraction, desired);
        animator.setDuration(400);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            animatedFraction = (Float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float minDim = Math.max(1f, Math.min(w, h));
        float stroke = Math.max(7f * density, minDim * 0.088f);
        trackPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeWidth(stroke);
        valuePaint.setTextSize(minDim * 0.305f);
        unitPaint.setTextSize(minDim * 0.142f);

        float pad = stroke * 0.65f + 3f * density;
        float size = minDim - pad * 2f;
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        oval.set(left, top, left + size, top + size);

        float cx = w / 2f;
        float cy = h / 2f;
        int[] colors = {
            0xFF06B6D4, // Cyan
            0xFF22D3EE, // Bright Cyan
            0xFF3B82F6, // Electric Blue
            0xFF8B5CF6, // Purple
            0xFF06B6D4
        };
        float[] positions = {0f, 0.28f, 0.56f, 0.82f, 1f};
        sweepGradient = new SweepGradient(cx, cy, colors, positions);
        shaderMatrix.setRotate(START_ANGLE - 12f, cx, cy);
        sweepGradient.setLocalMatrix(shaderMatrix);
        arcPaint.setShader(sweepGradient);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (oval.width() <= 0f) return;

        canvas.drawArc(oval, START_ANGLE, SWEEP_MAX, false, trackPaint);

        float sweep = SWEEP_MAX * Math.max(0f, Math.min(1f, animatedFraction));
        if (sweep > 1f) {
            canvas.drawArc(oval, START_ANGLE, sweep, false, arcPaint);
        }

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float minDim = Math.min(getWidth(), getHeight());

        String numStr = targetHz > 0 ? String.valueOf(targetHz) : "--";
        canvas.drawText(numStr, cx, cy + (minDim * 0.045f), valuePaint);
        canvas.drawText("Hz", cx, cy + (minDim * 0.225f), unitPaint);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }
}
