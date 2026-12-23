package dev.alge.jump;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Repository index parsing and download helpers for add-ons. */
public final class AddonRepo {
    private AddonRepo() {
    }

    public static final class Index {
        public String name = "";
        public String homepage = "";
        public String repoUrl = "";
        public final List<Addon> addons = new ArrayList<>();
    }

    public static final class Addon {
        public String id = "";
        public String name = "";
        public String type = "";
        public String description = "";
        public String source = "";
        public String repoUrl = "";
        public String icon = "";
        public final List<String> permissions = new ArrayList<>();
        public final List<Version> versions = new ArrayList<>();

        public Version latest() {
            Version best = null;
            for (Version v : versions) {
                if (best == null || v.versionCode > best.versionCode) best = v;
            }
            return best;
        }
    }

    public static final class Version {
        public String version = "";
        public int versionCode = 1;
        public int apiVersion = AddonManifest.API_VERSION;
        public String minJumpVersion = "";
        public String url = "";
        public String sha256 = "";
        public long size = 0;
        public String changelog = "";
        public final List<String> permissions = new ArrayList<>();
    }

    private static final Pattern GITHUB_REPO = Pattern.compile("^https?://github\\.com/([^/]+)/([^/#?]+?)(?:\\.git)?/?$");

    public static final class Fetched {
        public final String json;
        public final String url;

        Fetched(String json, String url) {
            this.json = json;
            this.url = url;
        }
    }

    public static Fetched fetch(String repoUrl) throws Exception {
        String raw = repoUrl == null ? "" : repoUrl.trim();
        if (raw.isEmpty()) throw new IllegalArgumentException("Repository URL is empty");
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) raw = "https://" + raw;
        Matcher m = GITHUB_REPO.matcher(raw);
        if (m.matches()) {
            String base = "https://raw.githubusercontent.com/" + m.group(1) + "/" + m.group(2) + "/";
            Exception last = null;
            for (String ref : new String[]{"HEAD", "main", "master"}) {
                String url = base + ref + "/repo.json";
                try {
                    return new Fetched(download(url), url);
                } catch (Exception e) {
                    last = e;
                }
            }
            throw last == null ? new IllegalArgumentException("Unable to fetch repository") : last;
        }
        return new Fetched(download(raw), raw);
    }

    public static String download(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "JumpBrowser/" + JumpApp.VERSION);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalArgumentException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                int max = 512 * 1024;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > max) throw new IllegalArgumentException("Repository index is too large");
                }
                return out.toString(StandardCharsets.UTF_8.name());
            }
        } finally {
            c.disconnect();
        }
    }

    public static Index parse(String json, String repoUrl) throws Exception {
        JSONObject root = new JSONObject(json);
        int schema = root.optInt("schema", 1);
        if (schema != 1) throw new IllegalArgumentException("Unsupported repository schema");
        Index idx = new Index();
        idx.repoUrl = repoUrl == null ? "" : repoUrl;
        idx.name = root.optString("name", "Add-on repository").trim();
        if (idx.name.isEmpty()) idx.name = "Add-on repository";
        idx.homepage = root.optString("homepage", "");
        JSONArray addons = root.optJSONArray("addons");
        if (addons == null) throw new IllegalArgumentException("Repository has no add-ons list");
        for (int i = 0; i < addons.length(); i++) {
            JSONObject ao = addons.optJSONObject(i);
            if (ao == null) continue;
            Addon a = new Addon();
            a.id = ao.optString("id", "").trim();
            if (!a.id.matches("[A-Za-z0-9._-]{1,128}")) throw new IllegalArgumentException("Invalid add-on id");
            a.name = ao.optString("name", a.id).trim();
            if (a.name.isEmpty()) a.name = a.id;
            a.type = ao.optString("type", "").trim().toLowerCase(Locale.ROOT);
            if (!AddonManifest.TYPE_EXTENSION.equals(a.type) && !AddonManifest.TYPE_SERVICE.equals(a.type)) {
                throw new IllegalArgumentException("Invalid add-on type for " + a.id);
            }
            a.description = ao.optString("description", "");
            a.source = ao.optString("source", "");
            a.repoUrl = idx.repoUrl;
            a.icon = ao.optString("icon", "").trim();
            if (!a.icon.isEmpty() && !a.icon.matches("[A-Za-z0-9_-]{1,40}")) a.icon = "";
            readStrings(ao.optJSONArray("permissions"), a.permissions);
            JSONArray versions = ao.optJSONArray("versions");
            if (versions == null || versions.length() == 0) continue;
            for (int j = 0; j < versions.length(); j++) {
                JSONObject vo = versions.optJSONObject(j);
                if (vo == null) continue;
                Version v = new Version();
                v.version = vo.optString("version", "").trim();
                if (v.version.isEmpty()) throw new IllegalArgumentException("Missing add-on version for " + a.id);
                v.versionCode = vo.optInt("versionCode", 1);
                if (v.versionCode < 1) v.versionCode = 1;
                v.apiVersion = vo.optInt("apiVersion", AddonManifest.API_VERSION);
                v.minJumpVersion = vo.optString("minJumpVersion", "");
                v.url = resolveUrl(repoUrl, vo.optString("url", "").trim());
                if (!v.url.startsWith("http://") && !v.url.startsWith("https://")) {
                    throw new IllegalArgumentException("Invalid add-on URL for " + a.id);
                }
                v.sha256 = vo.optString("sha256", "").trim().toLowerCase(Locale.ROOT);
                if (!v.sha256.matches("[0-9a-f]{64}")) {
                    throw new IllegalArgumentException("Missing or invalid SHA-256 for " + a.id);
                }
                v.size = vo.optLong("size", 0);
                v.changelog = vo.optString("changelog", "");
                readStrings(vo.optJSONArray("permissions"), v.permissions);
                if (v.permissions.isEmpty()) v.permissions.addAll(a.permissions);
                a.versions.add(v);
            }
            if (!a.versions.isEmpty()) idx.addons.add(a);
        }
        return idx;
    }

    private static void readStrings(JSONArray arr, List<String> out) {
        if (arr == null) return;
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "").trim();
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
    }

    public static String resolveUrl(String base, String rel) {
        if (rel == null || rel.isEmpty()) return "";
        if (rel.startsWith("http://") || rel.startsWith("https://")) return rel;
        if (base == null || base.isEmpty()) return rel;
        try {
            return new URL(new URL(base), rel).toString();
        } catch (Throwable t) {
            return rel;
        }
    }
}
