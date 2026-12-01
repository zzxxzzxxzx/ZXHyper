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
import com.zxhyper.app.R;
import com.zxhyper.app.util.UiHelper;

/** Open-bottom circular arc gauge displaying the target/effective refresh rate. */
public class RefreshRateGaugeView extends View {
    private static final float START_ANGLE = 135f;
    private static final float SWEEP_MAX = 270f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint captionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final Matrix shaderMatrix = new Matrix();

    private final float density;
    private final String caption;
    private SweepGradient sweepGradient;
    private int targetHz = 120;
    private int maxHz = 120;
    private float animatedFraction = 0.85f;
    private ValueAnimator animator;

    public RefreshRateGaugeView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        caption = ctx.getString(R.string.dash_refresh_rate);

        float stroke = 11f * density;
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(stroke);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setColor(0xFF1E283A);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(stroke * 1.55f);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);
        glowPaint.setAlpha(42);

        valuePaint.setTextSize(38f * density);
        valuePaint.setTypeface(UiHelper.TF_BOLD);
        valuePaint.setColor(UiHelper.COL_TEXT);

        unitPaint.setTextSize(15f * density);
        unitPaint.setTypeface(UiHelper.TF_MEDIUM);
        unitPaint.setColor(0xFFCBD5E1);

        captionPaint.setTextSize(11.5f * density);
        captionPaint.setTypeface(UiHelper.TF_REGULAR);
        captionPaint.setColor(UiHelper.COL_MUTED);
        captionPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setRefreshRate(int hz, int panelMaxHz, boolean animate) {
        this.targetHz = Math.max(hz, 0);
        this.maxHz = Math.max(panelMaxHz, Math.max(hz, 60));
        float desired = targetHz <= 0 ? 0f : Math.min(1f, Math.max(0.28f, (float) targetHz / (float) this.maxHz));
        // Keep 120Hz slightly open at the end of the track to echo the reference gauge arc
        if (targetHz == this.maxHz) {
            desired = 0.92f;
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
        animator.setDuration(420);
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
        float pad = 12f * density;
        float size = Math.min(w, h) - pad * 2f;
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        oval.set(left, top, left + size, top + size);

        float cx = w / 2f;
        float cy = h / 2f;
        int[] colors = {
            0xFF22D3EE, // Cyan
            0xFF38BDF8, // Sky Blue
            0xFF3B82F6, // Royal Blue
            0xFF818CF8, // Indigo/Purple highlight
            0xFF22D3EE
        };
        float[] positions = {0f, 0.28f, 0.56f, 0.80f, 1f};
        sweepGradient = new SweepGradient(cx, cy, colors, positions);
        shaderMatrix.setRotate(START_ANGLE - 10f, cx, cy);
        sweepGradient.setLocalMatrix(shaderMatrix);
        arcPaint.setShader(sweepGradient);
        glowPaint.setShader(sweepGradient);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (oval.width() <= 0f) return;

        canvas.drawArc(oval, START_ANGLE, SWEEP_MAX, false, trackPaint);

        float sweep = SWEEP_MAX * Math.max(0f, Math.min(1f, animatedFraction));
        if (sweep > 1f) {
            canvas.drawArc(oval, START_ANGLE, sweep, false, glowPaint);
            canvas.drawArc(oval, START_ANGLE, sweep, false, arcPaint);
        }

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        String numStr = targetHz > 0 ? String.valueOf(targetHz) : "--";
        String unitStr = " Hz";
        float numW = valuePaint.measureText(numStr);
        float unitW = unitPaint.measureText(unitStr);
        float totalW = numW + unitW;
        float startX = cx - totalW / 2f;
        float baselineY = cy + (6f * density);

        canvas.drawText(numStr, startX, baselineY, valuePaint);
        canvas.drawText(unitStr, startX + numW, baselineY, unitPaint);
        canvas.drawText(caption, cx, baselineY + 20f * density, captionPaint);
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
