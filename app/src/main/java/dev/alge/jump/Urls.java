package dev.alge.jump;

import android.content.Context;
import android.net.Uri;

import java.util.Locale;
import java.util.regex.Pattern;

/** Address-bar text handling: decide between URL and search, and normalise the scheme. */
public final class Urls {
    private Urls() {
    }

    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}(:\\d+)?(/.*)?$");
    private static final Pattern HOST = Pattern.compile("^[A-Za-z0-9]([A-Za-z0-9._~%!$&'()*+,;=:@-]*[A-Za-z0-9])?(/.*)?$");
    private static final Pattern HAS_SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*:.*");

    public static boolean hasScheme(String s) {
        if (s == null) return false;
        if (s.startsWith("javascript:") || s.startsWith("data:") || s.startsWith("blob:")) return true;
        return HAS_SCHEME.matcher(s).matches() && !s.matches("^[^:/]+\\.\\d+:.*") && !looksLikeHostWithPort(s);
    }

    private static boolean looksLikeHostWithPort(String s) {
        int c = s.indexOf(':');
        if (c <= 0) return false;
        String rest = s.substring(c + 1);
        int slash = rest.indexOf('/');
        String port = slash >= 0 ? rest.substring(0, slash) : rest;
        return port.matches("\\d{1,5}") && s.substring(0, c).contains(".");
    }

    /** True when the text should be treated as an address rather than a search query. */
    public static boolean isAddress(String text) {
        if (text == null) return false;
        String s = text.trim();
        if (s.isEmpty() || s.contains(" ")) return false;
        if (hasScheme(s)) return true;
        String host = s;
        int slash = host.indexOf('/');
        if (slash >= 0) host = host.substring(0, slash);
        if (host.startsWith("localhost")) return true;
        if (IPV4.matcher(s).matches()) return true;
        if (host.startsWith("[") && host.contains("]")) return true; // IPv6
        int colon = host.lastIndexOf(':');
        if (colon > 0) host = host.substring(0, colon);
        if (!host.contains(".")) return false;
        int dot = host.lastIndexOf('.');
        String tld = host.substring(dot + 1);
        return tld.length() >= 2 && tld.matches("[A-Za-z]{2,}|xn--[A-Za-z0-9-]+");
    }

    /** Adds the right scheme to an address without one: http for IPs / single labels / explicit ports. */
    public static String normalizeAddress(String s) {
        String t = s.trim();
        if (hasScheme(t)) return t;
        String host = t;
        int slash = host.indexOf('/');
        if (slash >= 0) host = host.substring(0, slash);
        boolean explicitPort = host.matches(".*:\\d+$");
        boolean ip = IPV4.matcher(t).matches() || (host.startsWith("[") && host.contains("]"));
        boolean singleLabel = !host.contains(".");
        if (ip || singleLabel || explicitPort || host.startsWith("localhost")) {
            return "http://" + t;
        }
        return "https://" + t;
    }

    /** Turns raw address-bar input into the URL to load. */
    public static String toUrl(Context c, String text) {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) return "about:home";
        if (t.startsWith("javascript:")) return t;
        if (t.startsWith("jump://") || t.startsWith("v://") || t.startsWith("about:")) return t;
        if (isAddress(t)) return normalizeAddress(t);
        return Engines.searchUrl(c, Prefs.get(c).searchEngine(), t);
    }

    public static String host(String url) {
        try {
            Uri u = Uri.parse(url);
            String h = u.getHost();
            return h == null ? "" : h;
        } catch (Exception e) {
            return "";
        }
    }

    /** eTLD+1-ish key used for per-site rules and favicons. */
    public static String siteKey(String url) {
        String h = host(url);
        if (h == null) return "";
        h = h.toLowerCase(Locale.ROOT);
        if (h.startsWith("www.")) h = h.substring(4);
        return h;
    }

    public static String displayUrl(String url) {
        if (url == null) return "";
        if (url.startsWith("about:") || url.startsWith("jump://")) return url;
        try {
            Uri u = Uri.parse(url);
            if (u.getHost() == null) return url;
            String s = u.getHost();
            if (s.startsWith("www.")) s = s.substring(4);
            String path = u.getEncodedPath();
            if (path != null && !path.isEmpty() && !"/".equals(path)) s += path;
            return s;
        } catch (Exception e) {
            return url;
        }
    }

    public static String domain(String url) {
        String h = host(url);
        return h.startsWith("www.") ? h.substring(4) : h;
    }

    public static boolean isHttp(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    public static String scheme(String url) {
        int i = url == null ? -1 : url.indexOf("://");
        if (i > 0) return url.substring(0, i);
        int c = url == null ? -1 : url.indexOf(':');
        return c > 0 ? url.substring(0, c) : "";
    }

    public static String fileNameFromUrl(String url) {
        try {
            Uri u = Uri.parse(url);
            String last = u.getLastPathSegment();
            if (last != null && !last.isEmpty()) return last;
        } catch (Exception ignored) {
        }
        return "download";
    }

    public static String guessMime(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        if (u.endsWith(".pdf")) return "application/pdf";
        if (u.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (u.endsWith(".zip")) return "application/zip";
        if (u.endsWith(".png")) return "image/png";
        if (u.endsWith(".jpg") || u.endsWith(".jpeg")) return "image/jpeg";
        if (u.endsWith(".gif")) return "image/gif";
        if (u.endsWith(".webp")) return "image/webp";
        if (u.endsWith(".mp4")) return "video/mp4";
        if (u.endsWith(".mp3")) return "audio/mpeg";
        return "application/octet-stream";
    }
}
