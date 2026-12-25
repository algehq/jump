package dev.alge.jump;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small view/drawing helpers shared by every screen. */
public final class Ui {
    private Ui() {
    }

    public static float density(Context c) {
        return c.getResources().getDisplayMetrics().density;
    }

    public static int dp(Context c, float v) {
        return Math.round(v * density(c));
    }

    public static int sp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static GradientDrawable roundRadii(int color, float[] radii) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadii(radii);
        return g;
    }

    public static GradientDrawable roundStroke(int fill, int strokeColor, float strokePx, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) g.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        return g;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Rectangular ripple with unbounded mask. */
    public static Drawable rippleRect(Context c, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null,
                new ColorDrawable(Color.BLACK));
    }

    /** Ripple clipped to a rounded rectangle. */
    public static Drawable rippleRound(Context c, int rippleColor, float radiusPx) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(radiusPx);
        mask.setColor(Color.BLACK);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
    }

    /** Ripple clipped to a circle. */
    public static Drawable rippleCircle(Context c, int rippleColor) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.BLACK);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask);
    }

    /**
     * Rounded ripple with persistent pressed / hovered / focused highlight states.
     * Hover and focus use [hoverColor], press uses [pressedColor].
     */
    public static Drawable rippleRoundStates(Context c, float radiusPx, int pressedColor, int hoverColor, int rippleColor) {
        float[] radii = new float[]{radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx};
        return rippleSegmentStates(c, radii, pressedColor, hoverColor, rippleColor);
    }

    /** Ripple and highlight states clipped to per-corner radii (segmented controls). */
    public static Drawable rippleSegmentStates(Context c, float[] radii, int pressedColor, int hoverColor, int rippleColor) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed, android.R.attr.state_enabled}, roundRadii(pressedColor, radii));
        states.addState(new int[]{android.R.attr.state_hovered, android.R.attr.state_enabled}, roundRadii(hoverColor, radii));
        states.addState(new int[]{android.R.attr.state_focused, android.R.attr.state_enabled}, roundRadii(hoverColor, radii));
        states.addState(new int[]{}, roundRadii(Color.TRANSPARENT, radii));
        GradientDrawable mask = roundRadii(Color.BLACK, radii);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), states, mask);
    }

    /** Ripple with a content drawable underneath. */
    public static Drawable rippleWithContent(Drawable content, int rippleColor, float radiusPx) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setCornerRadius(radiusPx);
        mask.setColor(Color.BLACK);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public static TextView text(Context c, String s, float spSize, int color) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize);
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static TextView text(Context c, String s, float spSize, int color, boolean bold) {
        TextView tv = text(c, s, spSize, color);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return tv;
    }

    public static View line(Context c, int color, int heightPx) {
        View v = new View(c);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, heightPx)));
        return v;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpMatch() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpMatch(int h) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h);
    }

    public static void toast(Context c, String s) {
        JumpToast.show(c, s, 1600L);
    }

    /** True when the platform itself draws a "Copied" confirmation for clipboard writes. */
    public static boolean systemConfirmsCopy() {
        return Build.VERSION.SDK_INT >= 33;
    }

    /**
     * Writes the clipboard. Android 13 and newer already show their own clipboard
     * confirmation, so the in-app toast is only used on older releases instead of being
     * displayed on top of the system one.
     */
    public static boolean copy(Context c, String label, CharSequence text, String toast) {
        boolean ok = false;
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                ok = true;
            }
        } catch (Throwable ignored) {
        }
        if (ok && toast != null && !toast.isEmpty() && !systemConfirmsCopy()) {
            JumpToast.show(c, toast, 1600L);
        }
        return ok;
    }

    public static void toastLong(Context c, String s) {
        JumpToast.show(c, s, 3500L);
    }

    /** Draws edge-to-edge and keeps system bars transparent with icon contrast following the palette. */
    public static void edgeToEdge(Activity a) {
        Window w = a.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 29) {
            // The platform otherwise paints a dark contrast scrim over a transparent bar.
            w.setNavigationBarContrastEnforced(false);
        }
        w.setBackgroundDrawable(new ColorDrawable(Theme.bg(a)));
        applySystemBarIcons(a);
        // The insets controller only accepts the appearance once the window is attached; calling
        // it in onCreate alone would leave the platform drawing light icons and its contrast
        // scrim over a transparent navigation bar.
        w.getDecorView().post(() -> {
            if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
            applySystemBarIcons(a);
        });
    }

    public static void applySystemBarIcons(Activity a) {
        applySystemBarIcons(a.getWindow(), Theme.isNight(a));
    }

    /** Applies bar icon contrast to any window (activities and dialog windows). */
    public static void applySystemBarIcons(Window w, boolean night) {
        if (w == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsetsController ctl = w.getInsetsController();
                if (ctl != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ctl.setSystemBarsAppearance(night ? 0 : mask, mask);
                }
            } catch (Throwable ignored) {
            }
        } else {
            int flags = w.getDecorView().getSystemUiVisibility();
            if (!night) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            w.getDecorView().setSystemUiVisibility(flags);
        }
    }

    public static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }

    /**
     * Bottom system-bar inset that intercepts taps: the navigation bar with 3-button
     * navigation, zero with gesture navigation (which can be drawn behind).
     */
    public static int navBlockInset(WindowInsets insets) {
        if (insets == null) return 0;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                android.graphics.Insets tap = insets.getInsets(WindowInsets.Type.tappableElement());
                return Math.max(0, Math.min(bars.bottom, tap.bottom));
            } catch (Throwable t) {
                return 0;
            }
        }
        return insets.getSystemWindowInsetBottom();
    }

    /** Full display height including the system bars (needed for full-bleed dialog windows). */
    public static int realScreenHeight(Context c) {
        try {
            android.view.WindowManager wm = (android.view.WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) return screenHeight(c);
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Rect b = wm.getCurrentWindowMetrics().getBounds();
                if (b.height() > 0) return b.height();
            }
            android.util.DisplayMetrics m = new android.util.DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(m);
            return m.heightPixels > 0 ? m.heightPixels : screenHeight(c);
        } catch (Throwable t) {
            return screenHeight(c);
        }
    }

    /** Bottom IME inset, 0 while the keyboard is hidden. */
    public static int imeBottom(WindowInsets insets) {
        if (insets == null) return 0;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                return Math.max(0, insets.getInsets(WindowInsets.Type.ime()).bottom);
            } catch (Throwable t) {
                return 0;
            }
        }
        return Math.max(0, insets.getSystemWindowInsetBottom() - navBlockInset(insets));
    }

    public static int navBarHeight(Context c) {
        int id = c.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : 0;
    }

    public static int screenWidth(Context c) {
        return c.getResources().getDisplayMetrics().widthPixels;
    }

    public static int screenHeight(Context c) {
        return c.getResources().getDisplayMetrics().heightPixels;
    }

    public static View spacer(Context c, int w, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        return v;
    }

    public static int blend(int from, int to, float t) {
        return Color.argb(
                (int) (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t),
                (int) (Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                (int) (Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                (int) (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }

    public static int parseColor(String s, int def) {
        try {
            return Color.parseColor(s);
        } catch (Exception e) {
            return def;
        }
    }

    public static void setSelectableBackground(View v, float radiusPx, boolean circle) {
        v.setBackground(circle ? rippleCircle(v.getContext(), Theme.ripple(v.getContext()))
                : rippleRound(v.getContext(), Theme.ripple(v.getContext()), radiusPx));
    }
}
