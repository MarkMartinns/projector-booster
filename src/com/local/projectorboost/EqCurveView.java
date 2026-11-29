package com.local.projectorboost;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

public class EqCurveView extends View {
    private static final int COLOR_PANEL = Color.parseColor("#121215");
    private static final int COLOR_BORDER = Color.parseColor("#26262C");
    private static final int COLOR_GRID = Color.parseColor("#222228");
    private static final int COLOR_ZERO = Color.parseColor("#383842");
    private static final int COLOR_ACCENT = Color.parseColor("#FF0033");
    private static final int COLOR_INACTIVE = Color.parseColor("#5C5C66");
    private static final int COLOR_LABEL = Color.parseColor("#8A8A96");

    private final Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zeroPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scalePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF panelRect = new RectF();
    private final Path curvePath = new Path();
    private final Path fillPath = new Path();

    private int[] freqsHz = new int[]{60, 230, 910, 3600, 14000};
    private short[] levelsMb = new short[]{0, 0, 0, 0, 0};
    private short minMb = -1500;
    private short maxMb = 1500;
    private boolean active = false;

    public EqCurveView(Context context) {
        super(context);
        float d = context.getResources().getDisplayMetrics().density;

        panelPaint.setColor(COLOR_PANEL);
        panelPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(COLOR_BORDER);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1f * d);

        gridPaint.setColor(COLOR_GRID);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * d);

        zeroPaint.setColor(COLOR_ZERO);
        zeroPaint.setStyle(Paint.Style.STROKE);
        zeroPaint.setStrokeWidth(1f * d);
        zeroPaint.setPathEffect(new DashPathEffect(new float[]{5f * d, 4f * d}, 0f));

        curvePaint.setStyle(Paint.Style.STROKE);
        curvePaint.setStrokeWidth(2.6f * d);
        curvePaint.setStrokeCap(Paint.Cap.ROUND);
        curvePaint.setStrokeJoin(Paint.Join.ROUND);

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(7f * d);
        glowPaint.setStrokeCap(Paint.Cap.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);

        dotOuterPaint.setStyle(Paint.Style.FILL);
        dotInnerPaint.setColor(Color.WHITE);
        dotInnerPaint.setStyle(Paint.Style.FILL);

        labelPaint.setColor(COLOR_LABEL);
        labelPaint.setTextSize(10f * d);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.DEFAULT_BOLD);

        scalePaint.setColor(Color.parseColor("#646470"));
        scalePaint.setTextSize(9f * d);
        scalePaint.setTextAlign(Paint.Align.LEFT);
    }

    public void setData(int[] freqsHz, short[] levelsMb, short minMb, short maxMb, boolean active) {
        if (freqsHz != null && freqsHz.length > 0) {
            this.freqsHz = freqsHz;
        }
        if (levelsMb != null && levelsMb.length > 0) {
            this.levelsMb = levelsMb;
        }
        this.minMb = minMb;
        this.maxMb = maxMb;
        this.active = active;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float d = getResources().getDisplayMetrics().density;
        float corner = 14f * d;

        panelRect.set(0.5f * d, 0.5f * d, w - 0.5f * d, h - 0.5f * d);
        canvas.drawRoundRect(panelRect, corner, corner, panelPaint);
        canvas.drawRoundRect(panelRect, corner, corner, borderPaint);

        float padLeft = 30f * d;
        float padRight = 18f * d;
        float padTop = 14f * d;
        float padBottom = 24f * d;
        float graphW = Math.max(1f, w - padLeft - padRight);
        float graphH = Math.max(1f, h - padTop - padBottom);

        float range = Math.max(1f, (float) (maxMb - minMb));
        float zeroNorm = (0f - minMb) / range;
        float zeroY = padTop + graphH * (1f - zeroNorm);

        // Horizontal guides (+max, 0, -max)
        canvas.drawLine(padLeft, padTop, w - padRight, padTop, gridPaint);
        canvas.drawLine(padLeft, padTop + graphH, w - padRight, padTop + graphH, gridPaint);
        canvas.drawLine(padLeft, zeroY, w - padRight, zeroY, zeroPaint);

        int maxDb = Math.round(maxMb / 100f);
        int minDb = Math.round(minMb / 100f);
        canvas.drawText("+" + maxDb, 6f * d, padTop + 4f * d, scalePaint);
        canvas.drawText("0", 11f * d, zeroY + 3.5f * d, scalePaint);
        canvas.drawText(String.valueOf(minDb), 6f * d, padTop + graphH + 3f * d, scalePaint);

        int n = Math.min(freqsHz.length, levelsMb.length);
        if (n <= 0) return;

        float[] xs = new float[n];
        float[] ys = new float[n];

        for (int i = 0; i < n; i++) {
            float frac = (n == 1) ? 0.5f : (i / (float) (n - 1));
            xs[i] = padLeft + frac * graphW;
            float norm = (levelsMb[i] - minMb) / range;
            norm = Math.max(0f, Math.min(1f, norm));
            ys[i] = padTop + graphH * (1f - norm);

            // Vertical band guide + bottom frequency label
            canvas.drawLine(xs[i], padTop, xs[i], padTop + graphH, gridPaint);
            canvas.drawText(EqPreset.formatFreqShort(freqsHz[i]), xs[i], h - 7f * d, labelPaint);
        }

        // Build smooth Bezier curve across bands
        curvePath.reset();
        curvePath.moveTo(xs[0], ys[0]);
        for (int i = 0; i < n - 1; i++) {
            float midX = (xs[i] + xs[i + 1]) * 0.5f;
            curvePath.cubicTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1]);
        }

        // Fill region between curve and 0 dB baseline
        fillPath.reset();
        fillPath.addPath(curvePath);
        fillPath.lineTo(xs[n - 1], zeroY);
        fillPath.lineTo(xs[0], zeroY);
        fillPath.close();

        int mainColor = active ? COLOR_ACCENT : COLOR_INACTIVE;
        int fillTop = active ? Color.argb(85, 255, 0, 51) : Color.argb(36, 130, 130, 145);
        int fillBottom = Color.argb(0, 255, 0, 51);
        fillPaint.setShader(new LinearGradient(0, padTop, 0, padTop + graphH, fillTop, fillBottom, Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);

        if (active) {
            glowPaint.setColor(Color.argb(65, 255, 0, 51));
            canvas.drawPath(curvePath, glowPaint);
        }

        curvePaint.setColor(mainColor);
        canvas.drawPath(curvePath, curvePaint);

        // Band points
        dotOuterPaint.setColor(mainColor);
        dotInnerPaint.setColor(active ? Color.WHITE : Color.parseColor("#A0A0AA"));
        float outerR = 4.5f * d;
        float innerR = 2.0f * d;
        for (int i = 0; i < n; i++) {
            canvas.drawCircle(xs[i], ys[i], outerR, dotOuterPaint);
            canvas.drawCircle(xs[i], ys[i], innerR, dotInnerPaint);
        }
    }
}
