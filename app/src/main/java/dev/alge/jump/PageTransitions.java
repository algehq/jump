package dev.alge.jump;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;

/**
 * Coordinates the "previous page" depth effect for separate activities: the launching
 * activity sits shifted left and faded over an opaque backdrop behind the new translucent
 * page, and follows the swipe-back gesture back to full size.
 */
final class PageTransitions {
    private static final float BELOW_OFFSET = 0.3f;
    private static final float BELOW_ALPHA = 0.6f;
    private static final long DURATION = 220L;
    private static final String BACKDROP_TAG = "jump_page_backdrop";

    private static WeakReference<Activity> pendingBelow;

    private PageTransitions() {
    }

    static void prepareBelow(Activity below) {
        if (below == null) return;
        pendingBelow = new WeakReference<>(below);
    }

    static void startOpen(Activity below) {
        if (below == null) return;
        ensureBackdrop(below);
        View child = mainChild(below);
        if (child == null) return;
        child.animate().cancel();
        child.animate()
                .translationX(-BELOW_OFFSET * Ui.screenWidth(below))
                .alpha(BELOW_ALPHA)
                .setDuration(DURATION)
                .setInterpolator(new DecelerateInterpolator(1.4f))
                .start();
    }

    static Activity takeBelow() {
        Activity below = pendingBelow == null ? null : pendingBelow.get();
        pendingBelow = null;
        return below;
    }

    static void cancelBelowAnimation(Activity below) {
        View child = mainChild(below);
        if (child != null) child.animate().cancel();
    }

    static void setBelow(Activity below, float progress) {
        if (below == null) return;
        ensureBackdrop(below);
        View child = mainChild(below);
        if (child == null) return;
        float p = clamp(progress);
        child.setTranslationX(-BELOW_OFFSET * Ui.screenWidth(below) * (1f - p));
        child.setAlpha(BELOW_ALPHA + (1f - BELOW_ALPHA) * p);
    }

    /** Restores the launching activity when a child page disappears without its slide-out. */
    static void resetBelow(Activity below) {
        if (below == null) return;
        View child = mainChild(below);
        if (child != null) {
            child.animate().cancel();
            child.setTranslationX(0f);
            child.setAlpha(1f);
        }
        removeBackdrop(below);
    }

    static void animateBelow(Activity below, float progress, long duration) {
        if (below == null) return;
        ensureBackdrop(below);
        View child = mainChild(below);
        if (child == null) return;
        float p = clamp(progress);
        child.animate().cancel();
        ViewPropertyAnimator anim = child.animate()
                .translationX(-BELOW_OFFSET * Ui.screenWidth(below) * (1f - p))
                .alpha(BELOW_ALPHA + (1f - BELOW_ALPHA) * p)
                .setDuration(duration)
                .setInterpolator(new DecelerateInterpolator(1.4f));
        if (p >= 1f) anim.withEndAction(() -> removeBackdrop(below));
        anim.start();
    }

    private static ViewGroup contentOf(Activity activity) {
        if (activity == null) return null;
        View v = activity.findViewById(android.R.id.content);
        return v instanceof ViewGroup ? (ViewGroup) v : null;
    }

    private static View mainChild(Activity activity) {
        ViewGroup content = contentOf(activity);
        if (content == null) return null;
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (!BACKDROP_TAG.equals(child.getTag())) return child;
        }
        return null;
    }

    private static void ensureBackdrop(Activity activity) {
        ViewGroup content = contentOf(activity);
        if (content == null) return;
        if (content.findViewWithTag(BACKDROP_TAG) != null) return;
        View backdrop = new View(activity);
        backdrop.setTag(BACKDROP_TAG);
        backdrop.setBackgroundColor(Theme.bg(activity));
        content.addView(backdrop, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private static void removeBackdrop(Activity activity) {
        ViewGroup content = contentOf(activity);
        if (content == null) return;
        View backdrop = content.findViewWithTag(BACKDROP_TAG);
        if (backdrop != null) content.removeView(backdrop);
    }

    private static float clamp(float p) {
        return Math.max(0f, Math.min(1f, p));
    }
}
