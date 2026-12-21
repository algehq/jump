package dev.alge.jump;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;

/**
 * In-app toast overlay modelled on the reference browser: a rounded dark pill with an icon
 * and message, added to the activity content root above the bottom chrome, animated in and
 * out over 180ms and replaced cleanly by newer toasts. No platform Toast is used.
 */
final class JumpToast {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static WeakReference<Activity> active;
    private static View current;
    private static Runnable hideTask;

    private JumpToast() {
    }

    static void resumed(Activity a) {
        active = new WeakReference<>(a);
    }

    static void paused(Activity a) {
        if (active != null && active.get() == a) active = null;
    }

    static void show(Context c, String message, long duration) {
        if (message == null || message.isEmpty()) return;
        MAIN.post(() -> showNow(c, message, duration));
    }

    private static Activity findActivity(Context c) {
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            Context base = ((ContextWrapper) c).getBaseContext();
            if (base == null || base == c) break;
            c = base;
        }
        return null;
    }

    private static void removeCurrent(boolean animateOut) {
        if (hideTask != null) {
            MAIN.removeCallbacks(hideTask);
            hideTask = null;
        }
        View v = current;
        current = null;
        if (v == null) return;
        ViewGroup parent = v.getParent() instanceof ViewGroup ? (ViewGroup) v.getParent() : null;
        if (parent == null) return;
        v.animate().cancel();
        if (animateOut) animateOut(v, parent);
        else parent.removeView(v);
    }

    private static void showNow(Context c, String message, long duration) {
        if (c == null) return;
        Activity a = findActivity(c);
        if (a == null && active != null) a = active.get();
        if (a == null || a.isFinishing() || (Build.VERSION.SDK_INT >= 17 && a.isDestroyed())) return;
        View content = a.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) return;
        ViewGroup root = (ViewGroup) content;
        removeCurrent(false);
        View toast = build(a, message);
        root.addView(toast);
        current = toast;
        toast.setAlpha(0f);
        toast.setTranslationY(20f);
        toast.animate().alpha(1f).translationY(0f).setDuration(180)
                .setInterpolator(new DecelerateInterpolator()).start();
        toast.postDelayed(() -> {
            try {
                toast.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED);
            } catch (Throwable ignored) {
            }
        }, 30);
        hideTask = () -> animateOut(toast, root);
        MAIN.postDelayed(hideTask, duration);
    }

    private static View build(Context c, String message) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setMinimumHeight(Ui.dp(c, 40));
        box.setPadding(Ui.dp(c, 16), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(Theme.toastBg());
        bg.setCornerRadius(Ui.dp(c, 30));
        box.setBackground(bg);

        ImageView icon = new ImageView(c);
        icon.setImageDrawable(Icons.get(c, Icons.INFO, Theme.toastText(), 22));
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22));
        ilp.rightMargin = Ui.dp(c, 8);
        box.addView(icon, ilp);

        TextView tv = Ui.text(c, message, 14, Theme.toastText());
        tv.setMaxWidth(Ui.dp(c, 360));
        box.addView(tv);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.leftMargin = Ui.dp(c, 16);
        lp.rightMargin = Ui.dp(c, 16);
        int base = Ui.dp(c, 120);
        lp.bottomMargin = base;
        box.setLayoutParams(lp);
        box.setOnApplyWindowInsetsListener((v, insets) -> {
            int ime;
            if (Build.VERSION.SDK_INT >= 30) ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
            else ime = insets.getSystemWindowInsetBottom();
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
            int mb = ime > 0 ? Math.min(base, Ui.dp(c, 32)) + ime : base;
            if (p.bottomMargin != mb) {
                p.bottomMargin = mb;
                v.setLayoutParams(p);
            }
            return insets;
        });
        return box;
    }

    private static void animateOut(View v, ViewGroup parent) {
        if (hideTask != null) {
            MAIN.removeCallbacks(hideTask);
            hideTask = null;
        }
        if (v.getParent() != parent) return;
        v.animate().alpha(0f).translationY(20f).setDuration(180)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    if (v.getParent() == parent) parent.removeView(v);
                    if (current == v) current = null;
                }).start();
    }
}
