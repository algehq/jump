package dev.alge.jump;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/**
 * Full-screen dialog/sheet container. It cancels horizontal swipe gestures (so a sideways
 * swipe never clicks a row) and lets bottom sheets be dragged down to dismiss.
 */
final class SheetDragFrame extends FrameLayout {
    interface Listener {
        boolean canDrag();

        void onDragStart();

        void onDrag(float offsetY);

        void onDragCancel();

        void onDragComplete();
    }

    private static final float FLING_DP_PER_SEC = 400f;

    private Listener listener;
    private View panel;
    private View scrollable;
    private int touchSlop;
    private float flingPxPerSec;
    private boolean tracking;
    private boolean dragging;
    private boolean guarding;
    private int activePointer = MotionEvent.INVALID_POINTER_ID;
    private float downRawX;
    private float downRawY;
    private long downTime;

    SheetDragFrame(Context c) {
        super(c);
        float density = c.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
        flingPxPerSec = FLING_DP_PER_SEC * density;
    }

    void setListener(Listener l) {
        listener = l;
    }

    void setPanel(View p) {
        panel = p;
    }

    void setScrollable(View s) {
        scrollable = s;
    }

    private boolean insidePanel(float x, float y) {
        if (panel == null) return false;
        float top = panel.getTop() + panel.getTranslationY();
        float bottom = panel.getBottom() + panel.getTranslationY();
        return x >= panel.getLeft() && x <= panel.getRight() && y >= top && y <= bottom;
    }

    private boolean touchInScrollable(MotionEvent ev) {
        if (scrollable == null) return false;
        int[] loc = new int[2];
        scrollable.getLocationOnScreen(loc);
        float rawX = ev.getRawX();
        float rawY = ev.getRawY();
        return rawX >= loc[0] && rawX <= loc[0] + scrollable.getWidth()
                && rawY >= loc[1] && rawY <= loc[1] + scrollable.getHeight();
    }

    private boolean canStartDrag(MotionEvent ev) {
        if (touchInScrollable(ev) && scrollable.canScrollVertically(-1)) return false;
        return true;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            resetTouch();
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
            float dx = ev.getRawX() - downRawX;
            float dy = ev.getRawY() - downRawY;
            if (!dragging && !guarding) {
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    guarding = true;
                    return true;
                }
                if (dy > touchSlop && dy > Math.abs(dx)) {
                    if (listener != null && listener.canDrag()
                            && insidePanel(ev.getX(), ev.getY()) && canStartDrag(ev)) {
                        dragging = true;
                        listener.onDragStart();
                        listener.onDrag(dy);
                        return true;
                    }
                    if (!insidePanel(ev.getX(), ev.getY()) || listener == null || !listener.canDrag()) {
                        resetTouch();
                    } else if (!canStartDrag(ev)) {
                        resetTouch();
                    }
                    return false;
                }
                if (dy < -touchSlop && Math.abs(dy) > Math.abs(dx)) {
                    resetTouch();
                    return false;
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            resetTouch();
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!tracking) return super.onTouchEvent(ev);
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            return super.onTouchEvent(ev);
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (guarding) return true;
            if (!dragging) {
                if (listener == null || !insidePanel(ev.getX(), ev.getY())) {
                    return super.onTouchEvent(ev);
                }
                if (ev.getRawY() - downRawY <= touchSlop) return true;
                dragging = true;
                listener.onDragStart();
            }
            listener.onDrag(Math.max(0f, ev.getRawY() - downRawY));
            return true;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (guarding) {
                resetTouch();
                return true;
            }
            if (!dragging) {
                resetTouch();
                return super.onTouchEvent(ev);
            }
            float dy = Math.max(0f, ev.getRawY() - downRawY);
            long dt = Math.max(1L, ev.getEventTime() - downTime);
            float vy = dy * 1000f / dt;
            float panelHeight = panel == null ? 0f : panel.getHeight();
            boolean complete = dy > panelHeight * 0.25f
                    || (vy >= flingPxPerSec && dy > touchSlop * 2f);
            resetTouch();
            if (complete) listener.onDragComplete();
            else listener.onDragCancel();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            boolean wasDragging = dragging;
            resetTouch();
            if (wasDragging) listener.onDragCancel();
            return true;
        }
        return super.onTouchEvent(ev);
    }

    private void resetTouch() {
        tracking = false;
        dragging = false;
        guarding = false;
        activePointer = MotionEvent.INVALID_POINTER_ID;
    }
}
