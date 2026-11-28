package app.arifnurrohim.battery;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

final class GaugeView extends View {

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float stroke;
    private final float inset;

    private float level = 0f;
    private boolean hasLevel = false;

    private int arcColor;
    private int trackColor;
    private int holeColor;

    private ValueAnimator animator;

    GaugeView(Context context) {
        super(context);
        stroke = dp(13);
        inset = dp(4);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        haloPaint.setStyle(Paint.Style.STROKE);
        haloPaint.setStrokeCap(Paint.Cap.ROUND);

        dotPaint.setStyle(Paint.Style.FILL);
        holePaint.setStyle(Paint.Style.FILL);

        trackColor = 0xFF45475A;
        arcColor = 0xFFA6E3A1;
        holeColor = 0xFF1E1E2E;
    }

    void setColors(int arc, int track, int hole) {
        boolean changed = arc != arcColor || track != trackColor || hole != holeColor;
        arcColor = arc;
        trackColor = track;
        holeColor = hole;
        if (changed) {
            invalidate();
        }
    }

    void setLevel(float value, boolean animate) {
        float target = Math.max(0f, Math.min(100f, value));
        if (!hasLevel) {
            hasLevel = true;
            if (animate) {
                animateTo(0f, target, 900);
            } else {
                level = target;
                invalidate();
            }
            return;
        }
        if (Math.abs(target - level) < 0.05f) {
            return;
        }
        if (animate) {
            animateTo(level, target, 700);
        } else {
            cancelAnimation();
            level = target;
            invalidate();
        }
    }

    private void animateTo(float from, float to, long duration) {
        cancelAnimation();
        animator = ValueAnimator.ofFloat(from, to);
        animator.setDuration(duration);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            level = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void cancelAnimation() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelAnimation();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(getWidth(), getHeight()) / 2f - stroke - inset;
        if (radius <= 0) {
            return;
        }

        RectF oval = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);

        trackPaint.setStrokeWidth(stroke);
        trackPaint.setColor(trackColor);
        canvas.drawArc(oval, 0f, 360f, false, trackPaint);

        float sweep = 360f * level / 100f;
        if (sweep > 0.1f) {
            haloPaint.setStrokeWidth(stroke + dp(9));
            haloPaint.setColor(withAlpha(arcColor, 46));
            canvas.drawArc(oval, -90f, sweep, false, haloPaint);

            arcPaint.setStrokeWidth(stroke);
            arcPaint.setColor(arcColor);
            canvas.drawArc(oval, -90f, sweep, false, arcPaint);

            double radians = Math.toRadians(-90f + sweep);
            float ex = cx + radius * (float) Math.cos(radians);
            float ey = cy + radius * (float) Math.sin(radians);

            dotPaint.setColor(arcColor);
            canvas.drawCircle(ex, ey, stroke * 0.56f, dotPaint);

            holePaint.setColor(holeColor);
            canvas.drawCircle(ex, ey, stroke * 0.24f, holePaint);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
