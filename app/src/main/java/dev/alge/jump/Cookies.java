package dev.alge.jump;

import android.content.Context;
import android.webkit.CookieManager;

/** Cookie policy wrapper (first/third-party policy, clearing, listing). */
public final class Cookies {
    private Cookies() {
    }

    public static boolean thirdPartyBlocked(Context c) {
        return Prefs.get(c).getBool("block_third_party_cookies", false);
    }

    public static boolean jsCookiesBlocked(Context c) {
        return Prefs.get(c).getBool("block_js_cookies", false);
    }

    public static void applyPolicy(Context c) {
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
        } catch (Throwable ignored) {
        }
    }

    /** Must be called with a live WebView (the platform API dereferences it). */
    public static void applyToWebView(Context c, android.webkit.WebView w) {
        try {
            CookieManager.getInstance().setAcceptCookie(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, !thirdPartyBlocked(c));
            CookieManager.getInstance().setAcceptThirdPartyCookies(w, !thirdPartyBlocked(c));
        } catch (Throwable ignored) {
        }
    }

    public static void clearAll() {
        CookieManager cm = CookieManager.getInstance();
        cm.removeAllCookies(null);
        cm.flush();
    }

    public static void clearSession() {
        try {
            CookieManager.getInstance().removeSessionCookies(null);
            CookieManager.getInstance().flush();
        } catch (Throwable ignored) {
        }
    }

    public static String cookiesFor(String url) {
        try {
            String s = CookieManager.getInstance().getCookie(url);
            return s == null ? "" : s;
        } catch (Exception e) {
            return "";
        }
    }

    public static void setCookie(String url, String value) {
        try {
            CookieManager.getInstance().setCookie(url, value);
            CookieManager.getInstance().flush();
        } catch (Exception ignored) {
        }
    }
}
