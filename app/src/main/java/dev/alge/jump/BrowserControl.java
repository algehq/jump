package dev.alge.jump;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Executes browser-control commands from authorized service add-ons (e.g. the MCP add-on). */
public final class BrowserControl {
    private BrowserControl() {
    }

    private static final int MAX_TEXT = 120000;
    private static final int MAX_HTML = 200000;

    /** Commands that need the stricter browser.automation permission. */
    public static boolean isAutomationCommand(String name) {
        return name != null && name.startsWith("automation_");
    }

    public static String execute(String commandJson) {
        final JSONObject cmd;
        try {
            cmd = new JSONObject(commandJson == null ? "" : commandJson);
        } catch (Throwable t) {
            return error("Invalid command JSON");
        }
        final String[] result = new String[1];
        final CountDownLatch latch = new CountDownLatch(1);
        Handler main = new Handler(Looper.getMainLooper());
        main.post(() -> {
            try {
                runOnMain(cmd, res -> {
                    result[0] = res;
                    latch.countDown();
                });
            } catch (Throwable t) {
                result[0] = error(msg(t));
                latch.countDown();
            }
        });
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) return error("Browser command timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return error("Browser command interrupted");
        }
        return result[0] == null ? error("No result") : result[0];
    }

    private static void runOnMain(JSONObject cmd, Consumer<String> done) {
        MainActivity a = MainActivity.current();
        if (a == null) {
            done.accept(error("Jump browser is not open"));
            return;
        }
        String name = cmd.optString("cmd", "");
        BrowserTab tab = a.currentTab();
        switch (name) {
            case "list_tabs": {
                JSONArray arr = new JSONArray();
                List<BrowserTab> tabs = a.space();
                int active = a.currentIndex();
                for (int i = 0; i < tabs.size(); i++) {
                    BrowserTab t = tabs.get(i);
                    JSONObject o = new JSONObject();
                    try {
                        o.put("index", i);
                        o.put("active", i == active);
                        o.put("url", t.displayUrl());
                        o.put("title", t.title == null ? "" : t.title);
                        o.put("loading", t.loading);
                    } catch (Throwable ignored) {
                    }
                    arr.put(o);
                }
                JSONObject res = ok();
                try {
                    res.put("tabs", arr);
                    res.put("activeIndex", active);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "open_url":
            case "navigate": {
                String url = normalizeUrl(cmd.optString("url", "").trim());
                if (url.isEmpty()) {
                    done.accept(error("Missing url"));
                    return;
                }
                BrowserTab target = tab;
                if (cmd.has("index")) {
                    List<BrowserTab> tabs = a.space();
                    int idx = cmd.optInt("index", -1);
                    if (idx >= 0 && idx < tabs.size()) target = tabs.get(idx);
                }
                boolean newTab = "open_url".equals(name) && (cmd.optBoolean("newTab", false) || target == null);
                if (newTab) a.newTab(url, a.inIncognito, true);
                else if (target != null) target.load(url);
                JSONObject res = ok();
                try {
                    res.put("url", url);
                    res.put("newTab", newTab);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "new_tab": {
                String url = normalizeUrl(cmd.optString("url", "about:home").trim());
                if (url.isEmpty()) url = "about:home";
                boolean background = cmd.optBoolean("background", false);
                boolean incognito = cmd.optBoolean("incognito", a.inIncognito);
                BrowserTab t = a.newTab(url, incognito, !background);
                JSONObject res = ok();
                try {
                    res.put("url", url);
                    res.put("index", a.space().indexOf(t));
                    res.put("background", background);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "close_tab": {
                int idx = cmd.has("index") ? cmd.optInt("index", -1) : a.currentIndex();
                if (idx < 0 || idx >= a.space().size()) {
                    done.accept(error("Invalid tab index"));
                    return;
                }
                a.closeTab(idx);
                JSONObject res = ok();
                try {
                    res.put("closed", idx);
                    res.put("activeIndex", a.currentIndex());
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "activate_tab": {
                int idx = cmd.optInt("index", -1);
                if (idx < 0 || idx >= a.space().size()) {
                    done.accept(error("Invalid tab index"));
                    return;
                }
                a.selectTab(idx);
                JSONObject res = ok();
                try {
                    res.put("activeIndex", idx);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "open_settings": {
                String page = cmd.optString("page", "");
                MainActivity.startSettings(a, page.isEmpty() ? null : page);
                done.accept(ok().toString());
                return;
            }
            case "open_addons": {
                MainActivity.startAddons(a);
                done.accept(ok().toString());
                return;
            }
            case "open_internal": {
                String url = cmd.optString("url", "").trim();
                if (!url.startsWith("jump://")) {
                    done.accept(error("Internal URL must start with jump://"));
                    return;
                }
                a.openInternalPage(url);
                JSONObject res = ok();
                try {
                    res.put("url", url);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "back":
            case "forward":
            case "reload": {
                if (tab == null) {
                    done.accept(error("No active tab"));
                    return;
                }
                JSONObject res = ok();
                if ("back".equals(name)) {
                    boolean can = tab.canGoBack();
                    if (can) tab.goBack();
                    try {
                        res.put("moved", can);
                    } catch (Throwable ignored) {
                    }
                } else if ("forward".equals(name)) {
                    boolean can = tab.canGoForward();
                    if (can) tab.goForward();
                    try {
                        res.put("moved", can);
                    } catch (Throwable ignored) {
                    }
                } else {
                    tab.reload();
                }
                done.accept(res.toString());
                return;
            }
            case "get_page": {
                if (tab == null || tab.web == null) {
                    done.accept(error("No page loaded"));
                    return;
                }
                boolean includeHtml = cmd.optBoolean("includeHtml", false);
                String js = "(function(){try{return JSON.stringify({url:location.href,title:document.title,"
                        + "text:document.body?(document.body.innerText||''):'',"
                        + "html:document.documentElement?(document.documentElement.outerHTML||''):''});}"
                        + "catch(e){return JSON.stringify({error:String(e)});}})()";
                tab.evaluate(js, raw -> {
                    JSONObject page = parseJs(raw);
                    if (page == null) {
                        done.accept(error("Unable to read page"));
                        return;
                    }
                    JSONObject res = ok();
                    try {
                        String url = page.optString("url", tab.currentUrl());
                        String title = page.optString("title", tab.title == null ? "" : tab.title);
                        res.put("url", url);
                        res.put("title", title);
                        String text = page.optString("text", "");
                        boolean textTruncated = text.length() > MAX_TEXT;
                        if (textTruncated) text = text.substring(0, MAX_TEXT);
                        res.put("text", text);
                        res.put("textTruncated", textTruncated);
                        if (includeHtml) {
                            String html = page.optString("html", "");
                            boolean htmlTruncated = html.length() > MAX_HTML;
                            if (htmlTruncated) html = html.substring(0, MAX_HTML);
                            res.put("html", html);
                            res.put("htmlTruncated", htmlTruncated);
                        }
                    } catch (Throwable ignored) {
                    }
                    done.accept(res.toString());
                });
                return;
            }
            case "click": {
                if (tab == null || tab.web == null) {
                    done.accept(error("No page loaded"));
                    return;
                }
                String selector = cmd.optString("selector", "");
                String text = cmd.optString("text", "");
                if (selector.isEmpty() && text.isEmpty()) {
                    done.accept(error("Provide selector or text"));
                    return;
                }
                String js = "(function(sel,txt){try{var el=null;"
                        + "if(sel){el=document.querySelector(sel);}"
                        + "else if(txt){var all=document.querySelectorAll('a,button,[role=button],input[type=submit],input[type=button],[onclick]');"
                        + "for(var i=0;i<all.length;i++){var e=all[i];var s=(e.innerText||e.value||e.getAttribute('aria-label')||'').trim();if(s.indexOf(txt)>=0){el=e;break;}}"
                        + "if(!el){var all2=document.querySelectorAll('*');for(var j=0;j<all2.length;j++){var e2=all2[j];if(e2.children.length===0&&((e2.innerText||'').trim().indexOf(txt)>=0)){el=e2;break;}}}}"
                        + "if(!el)return JSON.stringify({ok:false,error:'Element not found'});"
                        + "el.scrollIntoView({block:'center'});if(el.focus)try{el.focus();}catch(e){};el.click();"
                        + "return JSON.stringify({ok:true,tag:el.tagName});}catch(e){return JSON.stringify({ok:false,error:String(e)});}})("
                        + JSONObject.quote(selector) + "," + JSONObject.quote(text) + ")";
                tab.evaluate(js, raw -> {
                    JSONObject r = parseJs(raw);
                    done.accept(r == null ? error("Click failed") : r.toString());
                });
                return;
            }
            case "type": {
                if (tab == null || tab.web == null) {
                    done.accept(error("No page loaded"));
                    return;
                }
                String selector = cmd.optString("selector", "");
                String text = cmd.optString("text", "");
                boolean submit = cmd.optBoolean("submit", false);
                if (selector.isEmpty()) {
                    done.accept(error("Missing selector"));
                    return;
                }
                String js = "(function(sel,val,submit){try{var el=document.querySelector(sel);if(!el)return JSON.stringify({ok:false,error:'Element not found'});"
                        + "if(el.focus)try{el.focus();}catch(e){};"
                        + "var proto=el.tagName==='TEXTAREA'?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;"
                        + "var desc=Object.getOwnPropertyDescriptor(proto,'value');if(desc&&desc.set)desc.set.call(el,val);else el.value=val;"
                        + "el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));"
                        + "if(submit){if(el.form){if(el.form.requestSubmit)el.form.requestSubmit();else el.form.submit();}"
                        + "else{el.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));}}"
                        + "return JSON.stringify({ok:true});}catch(e){return JSON.stringify({ok:false,error:String(e)});}})("
                        + JSONObject.quote(selector) + "," + JSONObject.quote(text) + "," + (submit ? "true" : "false") + ")";
                tab.evaluate(js, raw -> {
                    JSONObject r = parseJs(raw);
                    done.accept(r == null ? error("Type failed") : r.toString());
                });
                return;
            }
            case "eval": {
                if (tab == null || tab.web == null) {
                    done.accept(error("No page loaded"));
                    return;
                }
                String expr = cmd.optString("expression", "");
                if (expr.isEmpty()) {
                    done.accept(error("Missing expression"));
                    return;
                }
                String js = "(function(){try{var __r=(0,eval)(" + JSONObject.quote(expr) + ");"
                        + "return JSON.stringify({ok:true,value:__r===undefined?null:__r});}"
                        + "catch(e){return JSON.stringify({ok:false,error:String(e)});}})()";
                tab.evaluate(js, raw -> {
                    JSONObject r = parseJs(raw);
                    done.accept(r == null ? error("Evaluation failed") : r.toString());
                });
                return;
            }
            case "toast": {
                String text = cmd.optString("text", "").trim();
                if (text.isEmpty()) {
                    done.accept(error("Missing text"));
                    return;
                }
                if (text.length() > 300) text = text.substring(0, 300);
                Ui.toast(a, text);
                done.accept(ok().toString());
                return;
            }
            case "automation_start": {
                String mode = cmd.optString("mode", "visible").trim().toLowerCase();
                if (!"visible".equals(mode) && !"background".equals(mode)) {
                    done.accept(error("mode must be visible or background"));
                    return;
                }
                String url = normalizeUrl(cmd.optString("url", "").trim());
                BrowserTab t = a.startAutomation(mode, url);
                JSONObject res = ok();
                try {
                    res.put("active", true);
                    res.put("mode", mode);
                    res.put("index", a.space().indexOf(t));
                    res.put("url", t == null ? "" : t.currentUrl());
                    res.put("title", t == null || t.title == null ? "" : t.title);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "automation_stop": {
                a.stopAutomation();
                JSONObject res = ok();
                try {
                    res.put("active", false);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            case "automation_status": {
                BrowserTab t = a.currentTab();
                JSONObject res = ok();
                try {
                    res.put("active", a.automationOn());
                    res.put("mode", a.automationMode());
                    res.put("index", a.currentIndex());
                    res.put("url", t == null ? "" : t.currentUrl());
                    res.put("title", t == null || t.title == null ? "" : t.title);
                } catch (Throwable ignored) {
                }
                done.accept(res.toString());
                return;
            }
            default:
                done.accept(error("Unknown command: " + name));
        }
    }

    private static String normalizeUrl(String url) {
        if (url == null || url.isEmpty()) return "";
        if (!url.startsWith("http://") && !url.startsWith("https://")
                && !url.startsWith("about:") && !url.startsWith("jump://")) {
            url = "https://" + url;
        }
        return url;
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

    private static JSONObject parseJs(String raw) {
        if (raw == null) return null;
        try {
            Object v = new JSONTokener(raw).nextValue();
            if (v instanceof JSONObject) return (JSONObject) v;
            if (v instanceof String) {
                String s = (String) v;
                if (s.isEmpty() || "null".equals(s)) return null;
                return new JSONObject(s);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String msg(Throwable t) {
        if (t == null) return "Unknown error";
        String m = t.getMessage();
        return m == null || m.isEmpty() ? t.getClass().getSimpleName() : m;
    }
}
