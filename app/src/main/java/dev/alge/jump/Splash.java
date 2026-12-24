package dev.alge.jump;

import android.animation.ValueAnimator;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Fast branded launch splash: the Jump mark with a "From Alge.dev" line, drawn over the
 * already-built browser for a short moment on a fresh launch and then faded away.
 */
final class Splash {
    private static final long HOLD_MS = 550L;
    private static final long FADE_MS = 180L;

    private Splash() {
    }

    /** Adds the splash overlay above {@code root} and schedules its fade-out. */
    static View show(MainActivity activity, FrameLayout root) {
        if (activity == null || root == null || activity.isFinishing()) return null;

        FrameLayout overlay = new FrameLayout(activity);
        overlay.setBackgroundColor(Theme.bg(activity));
        overlay.setClickable(true);
        overlay.setFocusable(true);
        overlay.setContentDescription("Jump, from Alge.dev");

        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setGravity(Gravity.CENTER_HORIZONTAL);

        ImageView mark = new ImageView(activity);
        mark.setImageResource(R.drawable.ic_launcher_foreground);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        group.addView(mark, new LinearLayout.LayoutParams(Ui.dp(activity, 120), Ui.dp(activity, 120)));

        TextView title = Ui.text(activity, "Jump", 30, Theme.text(activity));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.01f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Ui.dp(activity, 2);
        group.addView(title, titleLp);

        TextView from = Ui.text(activity, "From Alge.dev", 14, Theme.subText(activity));
        from.setGravity(Gravity.CENTER);
        from.setLetterSpacing(0.01f);
        LinearLayout.LayoutParams fromLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fromLp.topMargin = Ui.dp(activity, 7);
        group.addView(from, fromLp);

        FrameLayout.LayoutParams groupLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        overlay.addView(group, groupLp);

        root.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        overlay.postDelayed(() -> dismiss(activity, root, overlay), HOLD_MS);
        return overlay;
    }

    private static void dismiss(MainActivity activity, FrameLayout root, FrameLayout overlay) {
        if (overlay.getParent() != root) return;
        if (activity.isFinishing() || activity.isDestroyed()
                || !ValueAnimator.areAnimatorsEnabled()) {
            root.removeView(overlay);
            return;
        }
        overlay.animate()
                .alpha(0f)
                .setDuration(FADE_MS)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    if (overlay.getParent() == root) root.removeView(overlay);
                })
                .start();
    }
}
