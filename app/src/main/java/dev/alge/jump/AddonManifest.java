package dev.alge.jump;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Parsed add-on manifest shared by extension ZIPs and service add-ons. */
public final class AddonManifest {
    public static final int SCHEMA = 1;
    public static final int API_VERSION = 2;
    public static final String TYPE_EXTENSION = "extension";
    public static final String TYPE_SERVICE = "service";

    public String id = "";
    public String name = "";
    public String type = "";
    public String version = "0.0.0";
    public int versionCode = 1;
    public int apiVersion = API_VERSION;
    public int schema = SCHEMA;
    public String description = "";
    public String minJumpVersion = "";
    public final List<String> permissions = new ArrayList<>();
    public final List<ContentScript> contentScripts = new ArrayList<>();
    public String settingsEntry = "";
    public String settingsSub = "";
    public String uiActivity = "";
    public String icon = "";
    public String raw = "";

    public static final class ContentScript {
        public final List<String> matches = new ArrayList<>();
        public final List<String> js = new ArrayList<>();
        public final List<String> css = new ArrayList<>();
        public String runAt = "document_end";
    }

    public static AddonManifest parse(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        AddonManifest m = new AddonManifest();
        m.raw = json;
        m.schema = o.optInt("schema", SCHEMA);
        m.id = o.optString("id", "").trim();
        m.name = o.optString("name", m.id).trim();
        m.type = o.optString("type", "").trim().toLowerCase(Locale.ROOT);
        m.version = o.optString("version", "0.0.0").trim();
        m.versionCode = o.optInt("versionCode", 1);
        m.apiVersion = o.optInt("apiVersion", API_VERSION);
        m.description = o.optString("description", "");
        m.minJumpVersion = o.optString("minJumpVersion", "");
        if (m.name.isEmpty()) m.name = m.id;
        if (!m.id.matches("[A-Za-z0-9._-]{1,128}")) throw new IllegalArgumentException("Invalid add-on id");
        if (!TYPE_EXTENSION.equals(m.type) && !TYPE_SERVICE.equals(m.type)) {
            throw new IllegalArgumentException("Unsupported add-on type");
        }
        if (m.version.isEmpty()) m.version = "0.0.0";
        if (m.versionCode < 1) m.versionCode = 1;
        if (m.apiVersion < 1) m.apiVersion = 1;
        JSONArray perms = o.optJSONArray("permissions");
        if (perms != null) {
            for (int i = 0; i < perms.length(); i++) {
                String p = perms.optString(i, "").trim();
                if (!p.isEmpty() && !m.permissions.contains(p)) m.permissions.add(p);
            }
        }
        m.settingsEntry = o.optString("settings_entry", "").trim();
        m.settingsSub = o.optString("settings_sub", "").trim();
        m.uiActivity = o.optString("ui_activity", "").trim();
        if (!m.uiActivity.isEmpty() && !m.uiActivity.matches("[A-Za-z0-9_.$]{1,200}")) m.uiActivity = "";
        m.icon = o.optString("icon", "").trim();
        if (!m.icon.isEmpty() && !m.icon.matches("[A-Za-z0-9_-]{1,40}")) m.icon = "";
        JSONArray scripts = o.optJSONArray("content_scripts");
        if (scripts != null) {
            for (int i = 0; i < scripts.length(); i++) {
                JSONObject so = scripts.optJSONObject(i);
                if (so == null) continue;
                ContentScript cs = new ContentScript();
                cs.runAt = so.optString("run_at", "document_end");
                readStrings(so.optJSONArray("matches"), cs.matches);
                if (cs.matches.isEmpty()) cs.matches.add("*://*/*");
                readStrings(so.optJSONArray("js"), cs.js);
                readStrings(so.optJSONArray("css"), cs.css);
                for (String p : cs.js) validateRelativePath(p);
                for (String p : cs.css) validateRelativePath(p);
                if (!cs.js.isEmpty() || !cs.css.isEmpty()) m.contentScripts.add(cs);
            }
        }
        return m;
    }

    private static void readStrings(JSONArray arr, List<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "").trim();
            if (!s.isEmpty()) out.add(s);
        }
    }

    public static void validateRelativePath(String p) {
        if (p == null || p.isEmpty()) throw new IllegalArgumentException("Empty add-on file path");
        String norm = p.replace('\\', '/');
        if (norm.startsWith("/") || norm.contains("../") || norm.equals("..") || norm.matches("^[A-Za-z]:.*")) {
            throw new IllegalArgumentException("Unsafe add-on file path");
        }
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    public boolean matches(String url) {
        if (url == null) return false;
        for (ContentScript cs : contentScripts) {
            for (String pat : cs.matches) {
                if (matchesUrl(pat, url)) return true;
            }
        }
        return false;
    }

    public static boolean matchesAny(List<String> patterns, String url) {
        if (url == null) return false;
        for (String pat : patterns) if (matchesUrl(pat, url)) return true;
        return false;
    }

    /** Small match-pattern implementation compatible with user scripts. */
    public static boolean matchesUrl(String pattern, String url) {
        if (pattern == null || url == null) return false;
        String pat = pattern.trim();
        if (pat.isEmpty()) return false;
        if (pat.equals("*") || pat.equals("<all_urls>") || pat.equals("*://*/*") || pat.equals("*://*")) return true;
        if (pat.matches("\\*://\\*/\\.?")) return true;
        Uri u = Uri.parse(url);
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.ROOT);
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
        if (host.isEmpty()) return false;
        String rest = pat;
        String pscheme = "*";
        int i = pat.indexOf("://");
        if (i > 0) {
            pscheme = pat.substring(0, i).toLowerCase(Locale.ROOT);
            rest = pat.substring(i + 3);
        }
        if (!pscheme.equals("*")) {
            if (pscheme.equals("http") && !scheme.equals("http")) return false;
            if (pscheme.equals("https") && !scheme.equals("https")) return false;
            if (!pscheme.equals("http") && !pscheme.equals("https")) return false;
        }
        int slash = rest.indexOf('/');
        String phost = slash >= 0 ? rest.substring(0, slash) : rest;
        String ppath = slash >= 0 ? rest.substring(slash) : "/*";
        int colon = phost.indexOf(':');
        if (colon >= 0) phost = phost.substring(0, colon);
        phost = phost.toLowerCase(Locale.ROOT);
        if (phost.startsWith("*.")) {
            String base = phost.substring(2);
            if (!(host.equals(base) || host.endsWith("." + base))) return false;
        } else if (!phost.equals("*") && !host.equals(phost)) {
            return false;
        }
        String path = u.getEncodedPath();
        if (path == null || path.isEmpty()) path = "/";
        StringBuilder rx = new StringBuilder("^");
        for (int k = 0; k < ppath.length(); k++) {
            char ch = ppath.charAt(k);
            if (ch == '*') rx.append(".*");
            else if (ch == '?') rx.append('.');
            else if ("\\.^$|()[]{}+".indexOf(ch) >= 0) rx.append('\\').append(ch);
            else rx.append(ch);
        }
        rx.append('$');
        try {
            return path.matches(rx.toString());
        } catch (Throwable t) {
            return false;
        }
    }
}
