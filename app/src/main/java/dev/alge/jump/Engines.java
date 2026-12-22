package dev.alge.jump;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Search engines, their query templates, suggestion endpoints and parsers. */
public final class Engines {
    private Engines() {
    }

    public static final int CUSTOM_ID = 0;

    public static final class Engine {
        public final int id;
        public final String key, name, searchUrl, suggestUrl;
        public final int color;

        Engine(int id, String key, String name, String searchUrl, String suggestUrl, int color) {
            this.id = id;
            this.key = key;
            this.name = name;
            this.searchUrl = searchUrl;
            this.suggestUrl = suggestUrl;
            this.color = color;
        }
    }

    private static final List<Engine> ALL = Arrays.asList(
            new Engine(-1, "google", "Google", "https://www.google.com/search?q=",
                    "https://suggestqueries.google.com/complete/search?client=firefox&hl=", 0xFF4285F4),
            new Engine(-3, "bing", "Bing", "https://www.bing.com/search?q=",
                    "https://api.bing.com/qsonhs.aspx?type=cb&cb=s&q=", 0xFF008373),
            new Engine(-10, "duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q=",
                    "https://duckduckgo.com/ac/?q=", 0xFFDE5833),
            new Engine(-2, "baidu", "Baidu", "https://m.baidu.com/s?word=",
                    "https://suggestion.baidu.com/su?wd=", 0xFF2932E1),
            new Engine(-5, "haosou", "360 Search", "https://m.so.com/s?q=",
                    "https://sug.so.360.cn/suggest?encodein=utf-8&encodeout=utf-8&format=json&word=", 0xFF19B955),
            new Engine(-6, "sougou", "Sogou", "https://wap.sogou.com/web/sl?keyword=",
                    "https://wap.sogou.com/web/searchList?s_from=index&keyword=", 0xFFFD6B2D),
            new Engine(-7, "yandex", "Yandex", "https://yandex.com/search/touch/?text=",
                    "https://suggest.yandex.com/suggest-ff.cgi?part=", 0xFFFC3F1D),
            new Engine(-8, "yahoo", "Yahoo", "https://search.yahoo.com/search?p=",
                    "https://search.yahoo.com/sugg/gossip/gossip-us-ura/?output=json&command=", 0xFF6001D2),
            new Engine(-9, "startpage", "Startpage", "https://startpage.com/do/search?query=", null, 0xFF6573FF),
            new Engine(-4, "shenma", "ShenMa", "https://yz.m.sm.cn/s?q=", null, 0xFFFF6A00),
            new Engine(-12, "metaso", "Metaso", "https://metaso.cn/?q=", null, 0xFF00A6A6),
            new Engine(-11, "toutiao", "Toutiao", "https://so.toutiao.com/search?keyword=", null, 0xFFF04142)
    );

    public static List<Engine> all() {
        return ALL;
    }

    /** Engines shown first for the current locale; the default is always Google (-1). */
    public static List<Engine> ordered() {
        String country = Locale.getDefault().getCountry();
        boolean cn = "CN".equalsIgnoreCase(country);
        List<Engine> out = new ArrayList<>();
        if (cn) add(out, -2);
        add(out, -1);
        if ("ru".equalsIgnoreCase(Locale.getDefault().getLanguage())) add(out, -7);
        if (!cn) add(out, -2);
        add(out, -3);
        add(out, -10);
        if (cn) {
            add(out, -6);
            add(out, -4);
            add(out, -5);
            add(out, -12);
        } else {
            add(out, -8);
            add(out, -9);
            add(out, -7);
            add(out, -6);
            add(out, -5);
            add(out, -12);
            add(out, -4);
        }
        add(out, -11);
        return out;
    }

    private static void add(List<Engine> out, int id) {
        Engine e = byId(id);
        if (e != null && !out.contains(e)) out.add(e);
    }

    public static Engine byId(int id) {
        for (Engine e : ALL) if (e.id == id) return e;
        return null;
    }

    public static String name(Context c, int id) {
        if (id == CUSTOM_ID) return "Custom";
        Engine e = byId(id);
        if (e != null) return e.name;
        if (id > 0) return Prefs.get(c).getString("custom_engine_name_" + id, "Custom");
        return "Google";
    }

    /** Template used to search; honours the user's custom search URL when the custom engine is chosen. */
    public static String template(Context c, int id) {
        Prefs p = Prefs.get(c);
        if (id == CUSTOM_ID) {
            String custom = p.searchUrl();
            if (custom != null && !custom.trim().isEmpty()) {
                custom = custom.trim();
                if (custom.contains("%s") || custom.contains("%@")) return custom;
                if (custom.startsWith("http://") || custom.startsWith("https://")) {
                    return custom + (custom.endsWith("=") || custom.endsWith("?") ? "" : (custom.contains("?") ? "&q=" : "?q="));
                }
            }
            return "https://www.google.com/search?q=";
        }
        Engine e = byId(id);
        if (e != null) return e.searchUrl;
        if (id > 0) {
            String u = p.getString("custom_engine_url_" + id, null);
            if (u != null && !u.isEmpty()) return u;
        }
        return "https://www.google.com/search?q=";
    }

    public static String searchUrl(Context c, int id, String query) {
        return build(template(c, id), query);
    }

    public static String build(String template, String query) {
        String q;
        try {
            q = URLEncoder.encode(query, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            q = query;
        }
        if (template.equals("%s") || template.equals("%@")) return q;
        if (template.contains("%s")) return template.replace("%s", q);
        if (template.contains("%@")) return template.replace("%@", q);
        return template + q;
    }

    /**
     * Returns the searched text when the URL is a results page of a known search engine
     * (including image/video/news verticals), or null otherwise.
     */
    public static String searchQuery(Context c, String url) {
        if (url == null) return null;
        String u = url.trim();
        if (!Urls.isHttp(u)) return null;
        Uri uri;
        try {
            uri = Uri.parse(u);
        } catch (Exception e) {
            return null;
        }
        String host = uri.getHost();
        if (host == null) return null;
        host = host.toLowerCase(Locale.ROOT);
        String path = uri.getPath();
        if (path == null) path = "";
        path = path.toLowerCase(Locale.ROOT);
        String q;
        if (isGoogleHost(host) && path.startsWith("/search")) {
            q = queryParam(u, "q");
        } else if (isDomain(host, "bing.com")
                && (path.contains("/search") || path.startsWith("/shop") || path.startsWith("/maps"))) {
            q = queryParam(u, "q");
        } else if (isDomain(host, "duckduckgo.com")) {
            q = queryParam(u, "q");
        } else if (isDomain(host, "baidu.com")
                && (path.startsWith("/s") || path.contains("search"))) {
            q = queryParam(u, "word", "wd", "q");
        } else if (isDomain(host, "so.com")
                && (path.startsWith("/s") || path.contains("search") || path.startsWith("/i") || path.contains("image"))) {
            q = queryParam(u, "q");
        } else if (isDomain(host, "sogou.com")
                && (path.startsWith("/web") || path.contains("search") || path.contains("/sl")
                || path.startsWith("/pics") || path.startsWith("/pic"))) {
            q = queryParam(u, "keyword", "query");
        } else if (isYandexHost(host)
                && (path.startsWith("/search") || path.startsWith("/images") || path.startsWith("/video"))) {
            q = queryParam(u, "text");
        } else if (isYahooHost(host) && path.contains("search")) {
            q = queryParam(u, "p");
        } else if (isDomain(host, "startpage.com")
                && (path.contains("search") || path.startsWith("/sp/"))) {
            q = queryParam(u, "query", "q");
        } else if (isDomain(host, "sm.cn") && path.startsWith("/s")) {
            q = queryParam(u, "q");
        } else if (isDomain(host, "metaso.cn")
                && (path.isEmpty() || path.equals("/") || path.contains("search"))) {
            q = queryParam(u, "q");
        } else if (isDomain(host, "toutiao.com") && path.contains("search")) {
            q = queryParam(u, "keyword");
        } else {
            q = queryFromCustomTemplates(c, u, host, path);
        }
        if (q == null || q.trim().isEmpty()) return null;
        return q.trim();
    }

    /** True when the text looks like a URL for any available search engine. */
    public static boolean isSearchEngineUrl(Context c, String text) {
        if (text == null) return false;
        String t = text.trim();
        if (t.isEmpty()) return false;
        if (searchQuery(c, t) != null) return true;
        String candidate = Urls.hasScheme(t) ? t : "https://" + t;
        String host = Urls.host(candidate);
        if (host == null || host.isEmpty()) return false;
        host = host.toLowerCase(Locale.ROOT);
        if (isKnownSearchHost(c, host)) return true;
        return false;
    }

    private static boolean isKnownSearchHost(Context c, String host) {
        if (isGoogleHost(host) || isYandexHost(host) || isYahooHost(host)) return true;
        String[] domains = {"bing.com", "duckduckgo.com", "baidu.com", "so.com", "sogou.com",
                "startpage.com", "sm.cn", "metaso.cn", "toutiao.com"};
        for (String d : domains) if (isDomain(host, d)) return true;
        for (String tpl : customTemplates(c)) {
            String th = templateHost(tpl);
            if (th != null && hostMatches(host, th)) return true;
        }
        return false;
    }

    private static boolean isDomain(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    private static boolean isGoogleHost(String host) {
        if (host.equals("google.com") || host.endsWith(".google.com")) return true;
        // Regional Google domains such as google.co.uk, google.com.bd, google.de.
        String[] labels = host.split("\\.");
        for (int i = 0; i < labels.length - 1; i++) {
            if (!"google".equals(labels[i])) continue;
            String rest = host.substring(host.indexOf("google.") + 7);
            return rest.matches("[a-z]{2,3}(\\.[a-z]{2})?");
        }
        return false;
    }

    private static boolean isYandexHost(String host) {
        if (host.equals("yandex.com") || host.endsWith(".yandex.com")) return true;
        String[] labels = host.split("\\.");
        for (int i = 0; i < labels.length - 1; i++) {
            if (!"yandex".equals(labels[i])) continue;
            String rest = host.substring(host.indexOf("yandex.") + 7);
            return rest.matches("[a-z]{2,3}(\\.[a-z]{2})?");
        }
        return false;
    }

    private static boolean isYahooHost(String host) {
        return host.matches("(^|\\.)yahoo\\.[a-z]{2,3}(\\.[a-z]{2})?$");
    }

    private static String queryParam(String url, String... names) {
        String query;
        try {
            query = Uri.parse(url).getEncodedQuery();
        } catch (Exception e) {
            return null;
        }
        if (query == null || query.isEmpty()) return null;
        for (String name : names) {
            for (String part : query.split("&")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                String key;
                try {
                    key = URLDecoder.decode(part.substring(0, eq), "UTF-8");
                } catch (Exception e) {
                    key = part.substring(0, eq);
                }
                if (!name.equals(key)) continue;
                String value;
                try {
                    value = URLDecoder.decode(part.substring(eq + 1), "UTF-8");
                } catch (Exception e) {
                    value = part.substring(eq + 1);
                }
                if (!value.trim().isEmpty()) return value;
            }
        }
        return null;
    }

    private static List<String> customTemplates(Context c) {
        List<String> out = new ArrayList<>();
        try {
            Prefs p = Prefs.get(c);
            String current = template(c, p.searchEngine());
            if (current != null && !current.trim().isEmpty()) out.add(current.trim());
            Map<String, ?> all = p.raw().getAll();
            if (all != null) {
                for (Map.Entry<String, ?> e : all.entrySet()) {
                    if (!e.getKey().startsWith("custom_engine_url_")) continue;
                    Object v = e.getValue();
                    if (v instanceof String && !((String) v).trim().isEmpty() && !out.contains(((String) v).trim())) {
                        out.add(((String) v).trim());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String queryFromCustomTemplates(Context c, String url, String host, String path) {
        for (String tpl : customTemplates(c)) {
            String q = queryFromTemplate(url, host, path, tpl);
            if (q != null) return q;
        }
        return null;
    }

    private static String queryFromTemplate(String url, String host, String path, String template) {
        if (template == null) return null;
        String tpl = template.trim();
        if (tpl.isEmpty()) return null;
        String marker = "__jumpq__";
        if (tpl.contains("%s")) tpl = tpl.replace("%s", marker);
        else if (tpl.contains("%S")) tpl = tpl.replace("%S", marker);
        else if (tpl.contains("%@")) tpl = tpl.replace("%@", marker);
        else tpl = tpl + marker;
        Uri tu;
        try {
            tu = Uri.parse(tpl);
        } catch (Exception e) {
            return null;
        }
        String th = tu.getHost();
        if (th == null || th.isEmpty()) return null;
        th = th.toLowerCase(Locale.ROOT);
        if (!hostMatches(host, th)) return null;
        String tp = tu.getPath();
        if (tp == null) tp = "";
        tp = tp.toLowerCase(Locale.ROOT);
        if (!tp.isEmpty() && !tp.equals("/") && !path.startsWith(tp)) return null;
        String tq = tu.getEncodedQuery();
        if (tq == null || tq.isEmpty()) return null;
        for (String part : tq.split("&")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String key = part.substring(0, eq);
            String val = part.substring(eq + 1);
            if (!val.contains(marker)) continue;
            try {
                key = URLDecoder.decode(key, "UTF-8");
            } catch (Exception ignored) {
            }
            String q = queryParam(url, key);
            if (q != null) return q;
        }
        return null;
    }

    private static String templateHost(String template) {
        try {
            String tpl = template.trim();
            if (tpl.contains("%s")) tpl = tpl.replace("%s", "x");
            if (tpl.contains("%S")) tpl = tpl.replace("%S", "x");
            if (tpl.contains("%@")) tpl = tpl.replace("%@", "x");
            String h = Uri.parse(tpl).getHost();
            return h == null || h.isEmpty() ? null : h.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean hostMatches(String host, String templateHost) {
        String th = templateHost.startsWith("www.") ? templateHost.substring(4) : templateHost;
        if (host.equals(th) || host.endsWith("." + th)) return true;
        if (th.equals("google.com") && isGoogleHost(host)) return true;
        if (th.equals("yandex.com") && isYandexHost(host)) return true;
        return false;
    }

    public static String suggestUrl(Context c, int id, String query) {
        Prefs p = Prefs.get(c);
        if (id == CUSTOM_ID) return null;
        if (id <= 0) {
            Engine e = byId(id);
            if (e != null && e.suggestUrl != null) {
                String q = enc(query);
                if (id == -1) return e.suggestUrl + Locale.getDefault().getLanguage() + "&q=" + q;
                return e.suggestUrl + q;
            }
            return null;
        }
        String custom = p.getString("custom_engine_suggest_" + id, null);
        return custom == null || custom.isEmpty() ? null : custom + enc(query);
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    /** Parses the various suggestion payloads (Google array, Bing JSONP, Baidu JSONP, DDG, ...) . */
    public static List<String> parseSuggestions(int id, String body) {
        List<String> out = new ArrayList<>();
        if (body == null) return out;
        try {
            String s = body.trim();
            if (id == -1) {
                JSONArray a = new JSONArray(s);
                JSONArray list = a.optJSONArray(1);
                if (list != null) for (int i = 0; i < list.length(); i++) out.add(list.optString(i));
            } else if (id == -3) {
                int b = s.indexOf('{');
                if (b >= 0) {
                    JSONObject o = new JSONObject(s.substring(b, s.lastIndexOf('}') + 1));
                    JSONArray arr = o.optJSONObject("AS").optJSONObject("Results").optJSONArray("Result");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONArray sug = arr.optJSONObject(i).optJSONArray("Suggests");
                            if (sug != null)
                                for (int j = 0; j < sug.length(); j++)
                                    out.add(sug.optJSONObject(j).optString("Txt"));
                        }
                    }
                }
            } else if (id == -10) {
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) {
                    Object o = a.opt(i);
                    if (o instanceof JSONObject) out.add(((JSONObject) o).optString("phrase"));
                    else out.add(String.valueOf(o));
                }
            } else if (id == -2) {
                int b = s.indexOf('{');
                if (b >= 0) {
                    JSONObject o = new JSONObject(s.substring(b, s.lastIndexOf('}') + 1));
                    JSONArray arr = o.optJSONArray("s");
                    if (arr != null) for (int i = 0; i < arr.length(); i++) out.add(arr.optString(i));
                }
            } else if (id == -5 || id == -6) {
                JSONArray a = new JSONArray(s);
                for (int i = 0; i < a.length(); i++) {
                    Object o = a.opt(i);
                    if (o instanceof JSONArray) {
                        JSONArray row = (JSONArray) o;
                        String v = row.optString(0);
                        if (!v.isEmpty() && row.length() > 1) out.add(v);
                    }
                }
            } else if (id == -8) {
                int b = s.indexOf('{');
                if (b >= 0) {
                    JSONObject o = new JSONObject(s.substring(b, s.lastIndexOf('}') + 1));
                    JSONArray arr = o.optJSONArray("gossip").optJSONObject(0).optJSONArray("results");
                    if (arr != null)
                        for (int i = 0; i < arr.length(); i++) out.add(arr.optJSONObject(i).optString("key"));
                }
            } else if (id == -7) {
                JSONArray a = new JSONArray(s);
                JSONArray arr = a.optJSONArray(1);
                if (arr != null) for (int i = 0; i < arr.length(); i++) out.add(arr.optString(i));
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
