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
        } catch (Throwable ignored) {
        }
    }

    /** Best-effort removal of cookies already stored for a URL (used by per-site cookie blocking). */
    public static void clearForUrl(String url) {
        try {
            if (url == null || !Urls.isHttp(url)) return;
            CookieManager cm = CookieManager.getInstance();
            String cookies = cm.getCookie(url);
            if (cookies == null || cookies.isEmpty()) return;
            UriParts parts = UriParts.of(url);
            for (String part : cookies.split(";")) {
                int eq = part.indexOf('=');
                String name = (eq > 0 ? part.substring(0, eq) : part).trim();
                if (name.isEmpty()) continue;
                if (parts.origin != null) cm.setCookie(parts.origin, name + "=; Max-Age=0; path=/");
                if (parts.wwwOrigin != null) cm.setCookie(parts.wwwOrigin, name + "=; Max-Age=0; path=/");
            }
            cm.flush();
        } catch (Throwable ignored) {
        }
    }

    private static final class UriParts {
        final String origin;
        final String wwwOrigin;

        private UriParts(String origin, String wwwOrigin) {
            this.origin = origin;
            this.wwwOrigin = wwwOrigin;
        }

        static UriParts of(String url) {
            try {
                android.net.Uri u = android.net.Uri.parse(url);
                String scheme = u.getScheme() == null ? "https" : u.getScheme();
                String host = u.getHost();
                if (host == null || host.isEmpty()) return new UriParts(null, null);
                String origin = scheme + "://" + host + "/";
                String www = host.startsWith("www.") ? scheme + "://" + host.substring(4) + "/" : scheme + "://www." + host + "/";
                return new UriParts(origin, www);
            } catch (Throwable ignored) {
                return new UriParts(null, null);
            }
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
