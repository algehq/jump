package dev.alge.jump;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Colour tokens for the two palettes (light / dark), taken from the reference style tables. */
public final class Theme {
    private Theme() {
    }

    public static boolean systemNight(Context c) {
        return (c.getApplicationContext().getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    public static boolean isNight(Context c) {
        int m = Prefs.get(c).nightMode();
        if (m == 1) return false;
        if (m == 2) return true;
        return systemNight(c);
    }

    public static void applyActivityTheme(android.app.Activity a) {
        boolean night = isNight(a);
        a.setTheme(night ? R.style.Theme_Jump : R.style.Theme_Jump_Light);
    }

    public static int bg(Context c) {
        return isNight(c) ? 0xFF121212 : 0xFFFFFFFF;
    }

    public static int chrome(Context c) {
        return isNight(c) ? 0xFF1C1B1D : 0xFFFFFFFF;
    }

    public static int panel(Context c) {
        return isNight(c) ? 0xFF1C1B1D : 0xFFFFFFFF;
    }

    public static int card(Context c) {
        return isNight(c) ? 0xFF242326 : 0xFFF1F1F1;
    }

    public static int text(Context c) {
        return isNight(c) ? 0xFFDEDEDE : 0xFF232323;
    }

    public static int icon(Context c) {
        return isNight(c) ? 0xFFBCBCBC : 0xFF232323;
    }

    public static int hint(Context c) {
        return isNight(c) ? 0xFFAAAAAA : 0xFF727272;
    }

    public static int subText(Context c) {
        return isNight(c) ? 0xFFAAAAAA : 0xFF8A8A8A;
    }

    public static int divider(Context c) {
        return isNight(c) ? 0x14FFFFFF : 0x14000000;
    }

    /** Visible outline used where a surface needs a boundary without relying on shadows. */
    public static int border(Context c) {
        return isNight(c) ? 0xFF3F3F3F : 0xFFC8C8C8;
    }

    /** Theme accent follows the reference palette (darker in night mode). */
    public static int accent(Context c) {
        return isNight(c) ? 0xFF617AC1 : 0xFF6F8DE1;
    }

    /** Fixed accent used by dialog action buttons in both themes. */
    public static int accentFixed() {
        return 0xFF6F8DE1;
    }

    public static int pressed(Context c) {
        return isNight(c) ? 0x33FFFFFF : 0x1F000000;
    }

    public static int hover(Context c) {
        return isNight(c) ? 0x26FFFFFF : 0x14000000;
    }

    public static int ripple(Context c) {
        return isNight(c) ? 0x33FFFFFF : 0x25808080;
    }

    public static int fieldBg(Context c) {
        return isNight(c) ? 0xFF2D2D2D : 0xFFEFEFEF;
    }

    /** Reference in-app toast pill: translucent dark surface with near-white content in both themes. */
    public static int toastBg() {
        return 0xCC1E1E1E;
    }

    public static int toastText() {
        return 0xFFFFFFFF;
    }

    public static int red() {
        return 0xFFCC0000;
    }

    public static int alpha(int color, float a) {
        return Color.argb((int) (255 * a), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static boolean isLightColor(int color) {
        double y = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return y > 0.6;
    }
}
