package dev.alge.jump;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Host bridge for extension add-ons. Content scripts and add-on UI pages call
 * {@code JumpAddonHost.invoke(addonId, token, method, paramsJson)}. Every call is bound to
 * an installed, enabled extension add-on and its per-add-on token, then checked against the
 * permissions declared in its manifest.
 */
public final class AddonBridge {
    private static final int MAX_TEXT = 2 * 1024 * 1024;

    private final Context ctx;
    private final Activity activity;

    public AddonBridge(Context c) {
        Context app = c == null ? null : c.getApplicationContext();
        ctx = app == null ? c : app;
        activity = c instanceof Activity ? (Activity) c : null;
    }

    @android.webkit.JavascriptInterface
    public String invoke(String addonId, String token, String method, String paramsJson) {
        try {
            if (ctx == null || addonId == null || method == null) return error("Invalid request");
            Data.Addon a = Data.get(ctx).addonById(addonId);
            if (a == null || !AddonManifest.TYPE_EXTENSION.equals(a.type) || !a.installed || !a.enabled) {
                return error("Add-on is not installed or enabled");
            }
            if (token == null || !token.equals(AddonManager.bridgeToken(ctx, addonId))) {
                return error("Not authorized");
            }
            JSONObject p;
            try {
                p = new JSONObject(paramsJson == null || paramsJson.isEmpty() ? "{}" : paramsJson);
            } catch (Throwable t) {
                return error("Invalid parameters");
            }
            return handle(a, method, p);
        } catch (Throwable t) {
            return error(msg(t));
        }
    }

    private String handle(Data.Addon a, String method, JSONObject p) throws Exception {
        switch (method) {
            case "app.info":
                return appInfo(a);
            case "storage.get": {
                require(a, "storage");
                String key = p.optString("key", "");
                if (key.isEmpty()) return error("Missing key");
                String v = Data.get(ctx).addonStorageGet(a.id, key);
                JSONObject r = ok();
                r.put("found", v != null);
                r.put("value", v == null ? JSONObject.NULL : v);
                return r.toString();
            }
            case "storage.set": {
                require(a, "storage");
                String key = p.optString("key", "");
                if (key.isEmpty()) return error("Missing key");
                if (key.length() > 256) return error("Key is too long");
                String value = p.isNull("value") ? "" : String.valueOf(p.opt("value"));
                if (value.length() > MAX_TEXT) return error("Value is too large");
                Data.get(ctx).addonStorageSet(a.id, key, value);
                return ok().toString();
            }
            case "storage.remove": {
                require(a, "storage");
                Data.get(ctx).addonStorageRemove(a.id, p.optString("key", ""));
                return ok().toString();
            }
            case "storage.clear": {
                require(a, "storage");
                Data.get(ctx).addonStorageClear(a.id);
                return ok().toString();
            }
            case "storage.keys": {
                require(a, "storage");
                JSONArray arr = new JSONArray();
                for (String k : Data.get(ctx).addonStorageKeys(a.id)) arr.put(k);
                JSONObject r = ok();
                r.put("keys", arr);
                return r.toString();
            }
            case "addon.readFile": {
                String path = p.optString("path", "");
                String text = AddonManager.readAddonText(ctx, a, path);
                JSONObject r = ok();
                r.put("text", text);
                return r.toString();
            }
            case "ui.toast": {
                require(a, "ui");
                String message = p.optString("message", "");
                if (!message.isEmpty()) Ui.toast(ctx, message);
                return ok().toString();
            }
            case "ui.close": {
                return runOnMain(() -> {
                    if (activity != null) {
                        activity.finish();
                        return ok().toString();
                    }
                    return error("No add-on page is open");
                });
            }
            case "clipboard.write": {
                require(a, "clipboard");
                String text = p.optString("text", "");
                return runOnMain(() -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm == null) return error("Clipboard unavailable");
                    cm.setPrimaryClip(ClipData.newPlainText("addon", text));
                    return ok().toString();
                });
            }
            case "clipboard.read": {
                require(a, "clipboard");
                return runOnMain(() -> {
                    ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                    String text = "";
                    if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                            && cm.getPrimaryClip().getItemCount() > 0) {
                        CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(ctx);
                        if (cs != null) text = cs.toString();
                    }
                    JSONObject r = ok();
                    r.put("text", text);
                    return r.toString();
                });
            }
            case "tabs.list":
                require(a, "tabs");
                return browserCommand("list_tabs", null);
            case "tabs.create": {
                require(a, "tabs");
                JSONObject c = new JSONObject();
                c.put("url", p.optString("url", "about:home"));
                c.put("background", p.optBoolean("background", false));
                c.put("incognito", p.optBoolean("incognito", false));
                return browserCommand("new_tab", c);
            }
            case "tabs.close": {
                require(a, "tabs");
                JSONObject c = new JSONObject();
                if (p.has("index")) c.put("index", p.optInt("index", 0));
                return browserCommand("close_tab", c);
            }
            case "tabs.activate": {
                require(a, "tabs");
                JSONObject c = new JSONObject();
                c.put("index", p.optInt("index", 0));
                return browserCommand("activate_tab", c);
            }
            case "tabs.navigate": {
                require(a, "tabs");
                JSONObject c = new JSONObject();
                c.put("url", p.optString("url", ""));
                if (p.has("index")) c.put("index", p.optInt("index", 0));
                return browserCommand("navigate", c);
            }
            case "tabs.reload":
                require(a, "tabs");
                return browserCommand("reload", null);
            case "tabs.back":
                require(a, "tabs");
                return browserCommand("back", null);
            case "tabs.forward":
                require(a, "tabs");
                return browserCommand("forward", null);
            case "browser.open": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("url", p.optString("url", ""));
                c.put("newTab", p.optBoolean("newTab", false));
                return browserCommand("open_url", c);
            }
            case "browser.navigate": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("url", p.optString("url", ""));
                if (p.has("index")) c.put("index", p.optInt("index", 0));
                return browserCommand("navigate", c);
            }
            case "browser.getPage": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("includeHtml", p.optBoolean("includeHtml", false));
                return browserCommand("get_page", c);
            }
            case "browser.eval": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("expression", p.optString("expression", ""));
                return browserCommand("eval", c);
            }
            case "browser.click": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("selector", p.optString("selector", ""));
                c.put("text", p.optString("text", ""));
                return browserCommand("click", c);
            }
            case "browser.type": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("selector", p.optString("selector", ""));
                c.put("text", p.optString("text", ""));
                c.put("submit", p.optBoolean("submit", false));
                return browserCommand("type", c);
            }
            case "browser.back":
                require(a, "browser.control");
                return browserCommand("back", null);
            case "browser.forward":
                require(a, "browser.control");
                return browserCommand("forward", null);
            case "browser.reload":
                require(a, "browser.control");
                return browserCommand("reload", null);
            case "browser.openSettings": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("page", p.optString("page", ""));
                return browserCommand("open_settings", c);
            }
            case "browser.openInternal": {
                require(a, "browser.control");
                JSONObject c = new JSONObject();
                c.put("url", p.optString("url", ""));
                return browserCommand("open_internal", c);
            }
            case "prefs.get": {
                require(a, "settings");
                String key = p.optString("key", "");
                if (key.isEmpty()) return error("Missing key");
                if (isSensitivePref(key)) return error("Preference is not accessible to add-ons");
                SharedPreferences sp = Prefs.get(ctx).raw();
                JSONObject r = ok();
                if (!sp.contains(key)) {
                    r.put("found", false);
                    r.put("value", JSONObject.NULL);
                } else {
                    r.put("found", true);
                    r.put("value", jsonValue(sp.getAll().get(key)));
                }
                return r.toString();
            }
            case "prefs.set": {
                require(a, "settings");
                String key = p.optString("key", "");
                if (key.isEmpty()) return error("Missing key");
                if (isSensitivePref(key)) return error("Preference is not accessible to add-ons");
                SharedPreferences sp = Prefs.get(ctx).raw();
                Object old = sp.contains(key) ? sp.getAll().get(key) : null;
                Object v = p.isNull("value") ? null : p.opt("value");
                SharedPreferences.Editor ed = sp.edit();
                if (v == null) {
                    ed.remove(key);
                } else if (old instanceof Boolean) {
                    ed.putBoolean(key, truthy(v));
                } else if (old instanceof Integer) {
                    ed.putInt(key, toInt(v));
                } else if (old instanceof Long) {
                    ed.putLong(key, toLong(v));
                } else if (old instanceof Float) {
                    ed.putFloat(key, (float) toDouble(v));
                } else if (v instanceof Boolean) {
                    ed.putBoolean(key, (Boolean) v);
                } else if (v instanceof Integer) {
                    ed.putInt(key, (Integer) v);
                } else if (v instanceof Long) {
                    ed.putLong(key, (Long) v);
                } else if (v instanceof Number) {
                    double d = ((Number) v).doubleValue();
                    if (d == Math.rint(d) && d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE) {
                        ed.putInt(key, (int) d);
                    } else {
                        ed.putLong(key, (long) d);
                    }
                } else {
                    ed.putString(key, String.valueOf(v));
                }
                ed.apply();
                return ok().toString();
            }
            case "prefs.remove": {
                require(a, "settings");
                String key = p.optString("key", "");
                if (key.isEmpty()) return error("Missing key");
                if (isSensitivePref(key)) return error("Preference is not accessible to add-ons");
                Prefs.get(ctx).raw().edit().remove(key).apply();
                return ok().toString();
            }
            case "http.fetch": {
                require(a, "network");
                return httpFetch(p);
            }
            default:
                return error("Unknown method: " + method);
        }
    }

    private String appInfo(Data.Addon a) throws Exception {
        JSONObject r = ok();
        r.put("id", a.id);
        r.put("name", a.name);
        r.put("version", a.version);
        r.put("apiVersion", AddonManifest.API_VERSION);
        r.put("jumpVersion", JumpApp.VERSION);
        r.put("night", Theme.isNight(ctx));
        r.put("bg", cssColor(Theme.bg(ctx)));
        r.put("chrome", cssColor(Theme.chrome(ctx)));
        r.put("panel", cssColor(Theme.panel(ctx)));
        r.put("card", cssColor(Theme.card(ctx)));
        r.put("text", cssColor(Theme.text(ctx)));
        r.put("icon", cssColor(Theme.icon(ctx)));
        r.put("hint", cssColor(Theme.hint(ctx)));
        r.put("subText", cssColor(Theme.subText(ctx)));
        r.put("divider", cssColor(Theme.divider(ctx)));
        r.put("border", cssColor(Theme.border(ctx)));
        r.put("accent", cssColor(Theme.accent(ctx)));
        r.put("fieldBg", cssColor(Theme.fieldBg(ctx)));
        r.put("red", cssColor(Theme.red()));
        return r.toString();
    }

    private String httpFetch(JSONObject p) throws Exception {
        String rawUrl = p.optString("url", "").trim();
        if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
            return error("URL must start with http:// or https://");
        }
        String method = p.optString("method", "GET").trim().toUpperCase(Locale.US);
        if (method.isEmpty()) method = "GET";
        HttpURLConnection c = (HttpURLConnection) new URL(rawUrl).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setInstanceFollowRedirects(true);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", "JumpBrowser/" + JumpApp.VERSION);
            JSONObject headers = p.optJSONObject("headers");
            if (headers != null) {
                JSONArray names = headers.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String name = names.optString(i, "");
                        if (!name.isEmpty()) c.setRequestProperty(name, headers.optString(name, ""));
                    }
                }
            }
            String body = p.isNull("body") ? null : p.optString("body", null);
            if (body != null) {
                c.setDoOutput(true);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = c.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (in != null) {
                try (InputStream stream = in) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = stream.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > MAX_TEXT) return error("Response is too large");
                    }
                }
            }
            JSONObject r = ok();
            r.put("status", status);
            r.put("body", out.toString(StandardCharsets.UTF_8.name()));
            r.put("url", c.getURL().toString());
            return r.toString();
        } finally {
            c.disconnect();
        }
    }

    private String browserCommand(String cmd, JSONObject args) {
        try {
            JSONObject o = new JSONObject();
            o.put("cmd", cmd);
            if (args != null) {
                JSONArray names = args.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String name = names.optString(i, "");
                        if (!name.isEmpty()) o.put(name, args.opt(name));
                    }
                }
            }
            return BrowserControl.execute(o.toString());
        } catch (Throwable t) {
            return error(msg(t));
        }
    }

    private String runOnMain(Callable<String> task) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return task.call();
            } catch (Throwable t) {
                return error(msg(t));
            }
        }
        final String[] result = new String[1];
        final CountDownLatch latch = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                result[0] = task.call();
            } catch (Throwable t) {
                result[0] = error(msg(t));
            } finally {
                latch.countDown();
            }
        });
        try {
            if (!latch.await(12, TimeUnit.SECONDS)) return error("Operation timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return error("Operation interrupted");
        }
        return result[0] == null ? error("No result") : result[0];
    }

    private static boolean isSensitivePref(String key) {
        return "last_session".equals(key) || "last_incognito".equals(key);
    }

    private static void require(Data.Addon a, String permission) {
        if (!AddonManager.csvContains(a.permissions, permission)) {
            throw new SecurityException("Permission denied: " + permission);
        }
    }

    private static Object jsonValue(Object v) {
        if (v instanceof java.util.Set) {
            JSONArray arr = new JSONArray();
            for (Object o : (java.util.Set<?>) v) arr.put(String.valueOf(o));
            return arr;
        }
        return v == null ? JSONObject.NULL : v;
    }

    private static boolean truthy(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).doubleValue() != 0;
        return "true".equalsIgnoreCase(String.valueOf(v));
    }

    private static int toInt(Object v) {
        if (v instanceof Number) return ((Number) v).intValue();
        try {
            return Integer.parseInt(String.valueOf(v));
        } catch (Throwable t) {
            return truthy(v) ? 1 : 0;
        }
    }

    private static long toLong(Object v) {
        if (v instanceof Number) return ((Number) v).longValue();
        try {
            return Long.parseLong(String.valueOf(v));
        } catch (Throwable t) {
            return toInt(v);
        }
    }

    private static double toDouble(Object v) {
        if (v instanceof Number) return ((Number) v).doubleValue();
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String cssColor(int color) {
        return "rgba(" + android.graphics.Color.red(color) + "," + android.graphics.Color.green(color) + ","
                + android.graphics.Color.blue(color) + "," + String.format(Locale.US, "%.3f",
                android.graphics.Color.alpha(color) / 255f) + ")";
    }

    private static JSONObject ok() {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", true);
        } catch (Throwable ignored) {
        }
        return o;
    }

    private static String error(String message) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", false);
            o.put("error", message == null ? "Error" : message);
        } catch (Throwable ignored) {
        }
        return o.toString();
    }

    private static String msg(Throwable t) {
        if (t == null) return "Unknown error";
        String m = t.getMessage();
        return m == null || m.isEmpty() ? t.getClass().getSimpleName() : m;
    }

    /** JavaScript expression that builds the add-on API object for the given add-on token. */
    public static String apiExpression(String addonId, String token) {
        String id = JSONObject.quote(addonId);
        String tok = JSONObject.quote(token);
        return "(function(){\n"
                + "  var __id=" + id + ", __token=" + tok + ";\n"
                + "  function __invoke(method, params){\n"
                + "    var raw=window.JumpAddonHost.invoke(__id,__token,method,JSON.stringify(params||{}));\n"
                + "    var res=JSON.parse(raw);\n"
                + "    if(!res||res.ok===false)throw new Error((res&&res.error)||'Add-on host error');\n"
                + "    return res;\n"
                + "  }\n"
                + "  function __get(method, params){\n"
                + "    try{return __invoke(method,params);}catch(e){return {ok:false,error:String(e&&e.message?e.message:e)};}\n"
                + "  }\n"
                + "  return {\n"
                + "    id: __id,\n"
                + "    app: {\n"
                + "      info: function(){return __invoke('app.info',{});},\n"
                + "      version: function(){return __invoke('app.info',{}).jumpVersion;}\n"
                + "    },\n"
                + "    storage: {\n"
                + "      get: function(key, def){var r=__invoke('storage.get',{key:String(key)});return r.found?r.value:(def===undefined?null:def);},\n"
                + "      set: function(key, value){__invoke('storage.set',{key:String(key),value:value==null?null:String(value)});return true;},\n"
                + "      getJSON: function(key, def){var v=this.get(key,null);if(v==null)return def===undefined?null:def;try{return JSON.parse(v);}catch(e){return def===undefined?null:def;}},\n"
                + "      setJSON: function(key, value){return this.set(key,JSON.stringify(value));},\n"
                + "      remove: function(key){__invoke('storage.remove',{key:String(key)});return true;},\n"
                + "      clear: function(){__invoke('storage.clear',{});return true;},\n"
                + "      keys: function(){return __invoke('storage.keys',{}).keys;}\n"
                + "    },\n"
                + "    tabs: {\n"
                + "      list: function(){return __invoke('tabs.list',{});},\n"
                + "      active: function(){var r=__invoke('tabs.list',{});var a=r.tabs||[];for(var i=0;i<a.length;i++)if(a[i].active)return a[i];return a.length?a[0]:null;},\n"
                + "      create: function(opts){opts=opts||{};return __invoke('tabs.create',{url:opts.url||'about:home',background:!!opts.background,incognito:!!opts.incognito});},\n"
                + "      close: function(index){return __invoke('tabs.close',index===undefined?{}:{index:index});},\n"
                + "      activate: function(index){return __invoke('tabs.activate',{index:index});},\n"
                + "      navigate: function(index, url){var p={url:String(url)};if(index!==undefined&&index!==null)p.index=index;return __invoke('tabs.navigate',p);},\n"
                + "      reload: function(){return __invoke('tabs.reload',{});},\n"
                + "      back: function(){return __invoke('tabs.back',{});},\n"
                + "      forward: function(){return __invoke('tabs.forward',{});}\n"
                + "    },\n"
                + "    browser: {\n"
                + "      open: function(url, opts){opts=opts||{};return __invoke('browser.open',{url:String(url),newTab:!!opts.newTab});},\n"
                + "      navigate: function(url, index){var p={url:String(url)};if(index!==undefined&&index!==null)p.index=index;return __invoke('browser.navigate',p);},\n"
                + "      getPage: function(opts){opts=opts||{};return __invoke('browser.getPage',{includeHtml:!!opts.includeHtml});},\n"
                + "      eval: function(expression){var r=__invoke('browser.eval',{expression:String(expression)});return r.value;},\n"
                + "      click: function(opts){return __invoke('browser.click',opts||{});},\n"
                + "      type: function(selector, text, submit){return __invoke('browser.type',{selector:String(selector),text:String(text),submit:!!submit});},\n"
                + "      back: function(){return __invoke('browser.back',{});},\n"
                + "      forward: function(){return __invoke('browser.forward',{});},\n"
                + "      reload: function(){return __invoke('browser.reload',{});},\n"
                + "      openSettings: function(page){return __invoke('browser.openSettings',{page:page||''});},\n"
                + "      openInternal: function(url){return __invoke('browser.openInternal',{url:String(url)});}\n"
                + "    },\n"
                + "    ui: {\n"
                + "      toast: function(msg){__invoke('ui.toast',{message:String(msg)});},\n"
                + "      close: function(){var r=__get('ui.close',{});if(!r.ok)throw new Error(r.error||'Unable to close');}\n"
                + "    },\n"
                + "    clipboard: {\n"
                + "      write: function(text){__invoke('clipboard.write',{text:String(text)});return true;},\n"
                + "      read: function(){return __invoke('clipboard.read',{}).text;}\n"
                + "    },\n"
                + "    prefs: {\n"
                + "      get: function(key, def){var r=__invoke('prefs.get',{key:String(key)});return r.found?r.value:(def===undefined?null:def);},\n"
                + "      set: function(key, value){__invoke('prefs.set',{key:String(key),value:value});return true;},\n"
                + "      remove: function(key){__invoke('prefs.remove',{key:String(key)});return true;}\n"
                + "    },\n"
                + "    http: {\n"
                + "      request: function(opts){return __invoke('http.fetch',opts||{});}\n"
                + "    },\n"
                + "    addon: {\n"
                + "      readFile: function(path){return __invoke('addon.readFile',{path:String(path)}).text;}\n"
                + "    }\n"
                + "  };\n"
                + "})()";
    }

    public static String pageBootstrap(Context ctx, String addonId) {
        String token = AddonManager.bridgeToken(ctx, addonId);
        return "window.jumpAddon=" + apiExpression(addonId, token) + ";";
    }

    public static String wrapContentScript(Context ctx, String addonId, String code) {
        String token = AddonManager.bridgeToken(ctx, addonId);
        return "(function(jumpAddon){\n"
                + "try{\n" + (code == null ? "" : code) + "\n}"
                + "catch(e){try{console.error('Jump addon error:',e);}catch(_){}}\n"
                + "})(" + apiExpression(addonId, token) + ");";
    }
}
