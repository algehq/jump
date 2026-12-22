package dev.alge.jump;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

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
