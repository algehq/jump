package dev.alge.jump;

import android.animation.ValueAnimator;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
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
    /** Standard one-second minimum so the branding is readable even on fast starts. */
    private static final long MIN_VISIBLE_MS = 1000L;
    private static final long FADE_MS = 180L;

    private Splash() {
    }

    /** Adds the splash overlay above {@code root} and schedules its fade-out. */
    static View show(MainActivity activity, FrameLayout root, Runnable onRevealed) {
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

        TextView title = Ui.text(activity, "Jump Browser", 30, Theme.text(activity));
        title.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.01f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Ui.dp(activity, 2);
        group.addView(title, titleLp);

        Typeface fraunces;
        try {
            fraunces = activity.getResources().getFont(R.font.fraunces_semibold);
        } catch (Throwable ignored) {
            fraunces = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
        SpannableStringBuilder credit = new SpannableStringBuilder("From Alge.dev");
        credit.setSpan(new ForegroundColorSpan(Theme.subText(activity)),
                0, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        credit.setSpan(new ForegroundColorSpan(Theme.accent(activity)),
                5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        credit.setSpan(new FontSpan(fraunces),
                5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView from = Ui.text(activity, "", 14, Theme.subText(activity));
        from.setText(credit);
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

        final Runnable[] dismissTask = new Runnable[1];
        final boolean[] revealed = new boolean[1];
        final Runnable reveal = () -> {
            if (revealed[0] || overlay.getParent() != root) return;
            revealed[0] = true;
            if (dismissTask[0] != null) overlay.removeCallbacks(dismissTask[0]);
            Runnable task = () -> dismiss(activity, root, overlay);
            dismissTask[0] = task;
            overlay.postDelayed(task, MIN_VISIBLE_MS);
            if (onRevealed != null) root.postDelayed(onRevealed, 50L);
        };

        // Start the minimum visibility clock when the overlay is actually drawn. On Android 12+
        // take over the system splash exit so the overlay and its timer begin once it is gone.
        overlay.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (overlay.getViewTreeObserver().isAlive()) {
                    overlay.getViewTreeObserver().removeOnPreDrawListener(this);
                }
                if (Build.VERSION.SDK_INT >= 31) {
                    overlay.postDelayed(reveal, 250L);
                } else {
                    reveal.run();
                }
                return true;
            }
        });
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                android.window.SplashScreen systemSplash = activity.getSplashScreen();
                if (systemSplash != null) {
                    systemSplash.setOnExitAnimationListener(provider -> {
                        try {
                            provider.remove();
                        } catch (Throwable ignored) {
                        }
                        reveal.run();
                    });
                }
            } catch (Throwable ignored) {
            }
        }
        return overlay;
    }

    private static final class FontSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        FontSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            tp.setTypeface(typeface);
        }

        @Override
        public void updateMeasureState(TextPaint p) {
            p.setTypeface(typeface);
        }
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
