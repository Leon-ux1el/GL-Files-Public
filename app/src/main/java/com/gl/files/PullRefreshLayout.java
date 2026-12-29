package com.gl.files;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import java.util.function.BooleanSupplier;

/** A single-child refresh container. Only takes a downward, single-finger drag at the top. */
final class PullRefreshLayout extends FrameLayout {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final int slop;
    private final Runnable refresh;
    private final BooleanSupplier enabled;
    private float startX, startY, offset;
    private boolean tracking, dragging, refreshing;
    private ValueAnimator settling;

    PullRefreshLayout(Context context, Runnable refresh, BooleanSupplier enabled) {
        super(context);
        this.refresh = refresh;
        this.enabled = enabled;
        density = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    private boolean canPull() {
        return !refreshing && enabled.getAsBoolean() && !scrolledUp(getChildAt(0));
    }

    private boolean scrolledUp(View view) {
        if (view == null || view.getVisibility() != VISIBLE) return false;
        if (view.canScrollVertically(-1)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                if (scrolledUp(group.getChildAt(i))) return true;
        }
        return false;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                tracking = canPull();
                dragging = false;
                startX = event.getX(); startY = event.getY();
                break;
            case MotionEvent.ACTION_MOVE:
                if (!tracking || event.getPointerCount() != 1) break;
                float dx = event.getX() - startX, dy = event.getY() - startY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) tracking = false;
                else if (dy < -slop || !canPull()) tracking = false;
                else if (dy > slop && dy > Math.abs(dx) * 1.4f) {
                    dragging = true;
                    if (settling != null) settling.cancel();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                }
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_UP:
                tracking = false;
                break;
        }
        return false;
    }

    @Override public void requestDisallowInterceptTouchEvent(boolean disallow) {
        // ScrollView must still allow the parent to inspect a pull begun at its top edge.
        if (disallow && tracking && canPull()) return;
        super.requestDisallowInterceptTouchEvent(disallow);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!dragging) return super.onTouchEvent(event);
        if (event.getPointerCount() > 1 || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            dragging = tracking = false;
            settle(0);
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            setOffset(Math.min(100 * density, Math.max(0, (event.getY() - startY - slop) * .5f)));
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            dragging = tracking = false;
            if (offset >= 64 * density && canPull()) {
                refreshing = true;
                settle(52 * density);
                refresh.run();
            } else settle(0);
        }
        return true;
    }

    void finishRefresh() {
        refreshing = false;
        dragging = tracking = false;
        settle(0);
    }

    private void setOffset(float value) {
        offset = value;
        if (getChildCount() > 0) getChildAt(0).setTranslationY(value);
        invalidate();
    }

    private void settle(float target) {
        if (settling != null) settling.cancel();
        if (offset == target) return;
        settling = ValueAnimator.ofFloat(offset, target);
        settling.setDuration(180);
        settling.addUpdateListener(animation -> setOffset((float) animation.getAnimatedValue()));
        settling.start();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (offset <= 0) return;
        float cx = getWidth() / 2f, cy = offset / 2f, radius = 15 * density;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.colors.surface);
        canvas.drawCircle(cx, cy, radius + 3 * density, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Ui.colors.accent);
        float progress = Math.min(1, offset / (64 * density));
        float angle = refreshing ? (SystemClock.uptimeMillis() % 900) * .4f : -90;
        float r = 10 * density;
        canvas.drawArc(new RectF(cx-r, cy-r, cx+r, cy+r), angle, refreshing ? 265 : 30 + progress * 300, false, paint);
        if (refreshing) postInvalidateOnAnimation();
    }

    @Override protected void onDetachedFromWindow() {
        if (settling != null) settling.cancel();
        refreshing = dragging = tracking = false;
        setOffset(0);
        super.onDetachedFromWindow();
    }
}
