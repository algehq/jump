package dev.alge.jump;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * Full-screen container that adds a swipe-right back gesture from anywhere on the screen.
 * The listener owns the visual transition so the same gesture works for stacked settings
 * pages, separate activities and dialogs.
 */
public final class SwipeBackFrame extends FrameLayout {
    public interface Listener {
        boolean canSwipeBack();

        void onSwipeBackStart();

        void onSwipeBackProgress(float progress);

        void onSwipeBackCancel();

        void onSwipeBackComplete();
    }

    private static final float COMMIT_FRACTION = 0.35f;
    private static final float FLING_DP_PER_SEC = 400f;
    private static final float FLING_MIN_FRACTION = 0.08f;

    private Listener listener;
    private float flingPxPerSec;
    private int touchSlop;
    private float swipeDistance;

    private boolean tracking;
    private boolean dragging;
    private int activePointer = MotionEvent.INVALID_POINTER_ID;
    private float downRawX;
    private float downRawY;
    private long downTime;

    public SwipeBackFrame(Context c) {
        super(c);
        float density = c.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
        flingPxPerSec = FLING_DP_PER_SEC * density;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setSwipeDistance(int px) {
        swipeDistance = px;
    }

    private float distance() {
        return swipeDistance > 0f ? swipeDistance : Math.max(1f, getWidth());
    }

    private float progressFor(float rawX) {
        return Math.max(0f, Math.min(1f, (rawX - downRawX) / distance()));
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (listener == null) return false;
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            resetTouch();
            if (!listener.canSwipeBack()) return false;
            tracking = true;
            activePointer = ev.getPointerId(0);
            downRawX = ev.getRawX();
            downRawY = ev.getRawY();
            downTime = ev.getEventTime();
            return false;
        }
        if (!tracking) return false;
        if (action == MotionEvent.ACTION_MOVE) {
            int idx = ev.findPointerIndex(activePointer);
            if (idx < 0) {
                resetTouch();
                return false;
            }
            float rawX = ev.getRawX();
            float rawY = ev.getRawY();
            float dx = rawX - downRawX;
            float dy = rawY - downRawY;
            if (!dragging) {
                if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx)) {
                    resetTouch();
                    return false;
                }
                if (dx < -touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    resetTouch();
                    return false;
                }
                if (dx > touchSlop && dx > Math.abs(dy) * 1.15f) {
                    dragging = true;
                    listener.onSwipeBackStart();
                    listener.onSwipeBackProgress(progressFor(rawX));
                    return true;
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            resetTouch();
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (listener == null || !tracking) return false;
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_MOVE) {
            if (!dragging) {
                if (ev.getRawX() - downRawX <= touchSlop) return true;
                dragging = true;
                listener.onSwipeBackStart();
            }
            listener.onSwipeBackProgress(progressFor(ev.getRawX()));
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            float rawX = ev.getRawX();
            float progress = progressFor(rawX);
            long dt = Math.max(1L, ev.getEventTime() - downTime);
            float vx = (rawX - downRawX) * 1000f / dt;
            boolean complete = progress >= COMMIT_FRACTION
                    || (vx >= flingPxPerSec && progress >= FLING_MIN_FRACTION);
            boolean wasDragging = dragging;
            resetTouch();
            if (wasDragging) {
                if (complete) listener.onSwipeBackComplete();
                else listener.onSwipeBackCancel();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            boolean wasDragging = dragging;
            resetTouch();
            if (wasDragging) listener.onSwipeBackCancel();
            return true;
        }
        return false;
    }

    private void resetTouch() {
        tracking = false;
        dragging = false;
        activePointer = MotionEvent.INVALID_POINTER_ID;
    }
}
