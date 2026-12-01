package com.zxhyper.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Compact live FPS sparkline graph rendered from real Choreographer measurements. */
public class FpsGraphView extends View {
    private static final int MAX_SAMPLES = 28;

    private final float[] samples = new float[MAX_SAMPLES];
    private int count = 0;

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path linePath = new Path();
    private final Path fillPath = new Path();
    private final float density;

    public FpsGraphView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(2.1f * density);
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setColor(0xFF22D3EE);

        fillPaint.setStyle(Paint.Style.FILL);

        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setColor(0x1E94A3B8);

        dotGlowPaint.setStyle(Paint.Style.FILL);
        dotGlowPaint.setColor(0x4422D3EE);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0xFF38BDF8);
    }

    public void addSample(float fps) {
        if (fps <= 0f || Float.isNaN(fps) || Float.isInfinite(fps)) return;
        if (count < MAX_SAMPLES) {
            samples[count++] = fps;
        } else {
            System.arraycopy(samples, 1, samples, 0, MAX_SAMPLES - 1);
            samples[MAX_SAMPLES - 1] = fps;
        }
        invalidate();
    }

    public void clear() {
        count = 0;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (h <= 0 || w <= 0) return;
        linePaint.setShader(new LinearGradient(
            0f, 0f, w, 0f,
            new int[]{0xFF22D3EE, 0xFF38BDF8, 0xFF60A5FA},
            null, Shader.TileMode.CLAMP));
        fillPaint.setShader(new LinearGradient(
            0f, 0f, 0f, h,
            new int[]{0x4D22D3EE, 0x183B82F6, 0x00090D16},
            new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;

        float padTop = 5f * density;
        float padBottom = 3f * density;
        float padEnd = 4f * density;
        float plotW = Math.max(1f, w - padEnd);
        float plotH = Math.max(1f, h - padTop - padBottom);
        float baseY = h - padBottom;

        // Subtle baseline when waiting for enough real samples
        canvas.drawLine(0f, baseY, plotW, baseY, gridPaint);
        if (count < 2) {
            return;
        }

        float minVal = Float.MAX_VALUE;
        float maxVal = 0f;
        for (int i = 0; i < count; i++) {
            if (samples[i] < minVal) minVal = samples[i];
            if (samples[i] > maxVal) maxVal = samples[i];
        }
        // Keep vertical scale realistic so steady 60/120fps has clean gentle micro-detail
        float span = Math.max(12f, (maxVal - minVal) * 2.2f);
        float low = Math.max(0f, ((minVal + maxVal) * 0.5f) - span * 0.58f);
        float high = low + span;

        linePath.reset();
        fillPath.reset();

        float stepX = plotW / (float) Math.max(1, count - 1);
        float lastX = 0f;
        float lastY = baseY;
        for (int i = 0; i < count; i++) {
            float x = i * stepX;
            float norm = Math.max(0f, Math.min(1f, (samples[i] - low) / (high - low)));
            float y = padTop + plotH * (1f - norm);
            if (i == 0) {
                linePath.moveTo(x, y);
                fillPath.moveTo(x, baseY);
                fillPath.lineTo(x, y);
            } else {
                linePath.lineTo(x, y);
                fillPath.lineTo(x, y);
            }
            lastX = x;
            lastY = y;
        }
        fillPath.lineTo(lastX, baseY);
        fillPath.close();

        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
        canvas.drawCircle(lastX, lastY, 4.2f * density, dotGlowPaint);
        canvas.drawCircle(lastX, lastY, 2.2f * density, dotPaint);
    }
}
