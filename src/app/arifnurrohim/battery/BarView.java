package app.arifnurrohim.battery;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

final class BarView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private int trackColor = 0xFF585B70;
    private int fillColor = 0xFFA6E3A1;
    private float fraction = 0f;
    private ValueAnimator animator;

    BarView(Context context) {
        super(context);
    }

    void setColors(int fill, int track) {
        fillColor = fill;
        trackColor = track;
        invalidate();
    }

    void setFraction(float target, boolean animate) {
        target = Math.max(0f, Math.min(1f, target));
        if (Math.abs(target - fraction) < 0.001f) {
            return;
        }
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (!animate) {
            fraction = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(fraction, target);
        animator.setDuration(700);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            fraction = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float radius = getHeight() / 2f;
        rect.set(0f, 0f, getWidth(), getHeight());
        paint.setColor(trackColor);
        canvas.drawRoundRect(rect, radius, radius, paint);

        if (fraction <= 0.001f) {
            return;
        }

        float width = Math.max(getHeight(), getWidth() * fraction);
        width = Math.min(width, getWidth());
        rect.set(0f, 0f, width, getHeight());
        paint.setColor(fillColor);
        canvas.drawRoundRect(rect, radius, radius, paint);
    }
}
