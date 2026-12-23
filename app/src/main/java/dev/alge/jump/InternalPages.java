package dev.alge.jump;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Generated in-app pages served from https://jump.internal/ (bookmarks, history, downloads, ...). */
public final class InternalPages {
    private InternalPages() {
    }

    private static final int MAX_SOURCES = 8;
    private static final Map<String, String> SOURCES = Collections.synchronizedMap(
            new LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    return size() > MAX_SOURCES;
                }
            });

    public static void putSource(String id, String html) {
        SOURCES.put(id, html);
    }

    private static String normalize(String target) {
        if (target == null) return "";
        String t = target.replace("v://", "jump://").replace("via://", "jump://")
                .replace("about:bookmarks", "jump://bookmarks").replace("about:links", "jump://bookmarks")
                .replace("about:downloads", "jump://downloads");
        int q = t.indexOf('?');
        String base = q >= 0 ? t.substring(0, q) : t;
        String suffix = q >= 0 ? t.substring(q) : "";
        if (base.equals("jump://favorites")) base = "jump://bookmarks";
        else if (base.equals("jump://downloader")) base = "jump://downloads";
        else if (base.equals("jump://offline")) base = "jump://saved";
        else if (base.equals("jump://res")) base = "jump://resources";
        return base + suffix;
    }

    private static String jumpPath(String target) {
        if (target == null || !target.startsWith("jump://")) return "";
        String r = target.substring("jump://".length());
        int end = r.length();
        int q = r.indexOf('?');
        if (q >= 0 && q < end) end = q;
        int h = r.indexOf('#');
        if (h >= 0 && h < end) end = h;
        int sl = r.indexOf('/');
        if (sl >= 0 && sl < end) end = sl;
        return r.substring(0, end);
    }

    public static boolean isInternalUrl(String url) {
        return url != null && (url.startsWith(BrowserTab.INTERNAL_BASE) || url.equals("https://jump.internal"));
    }

    public static String normalizeInternalUrl(String url) {
        if ("https://jump.internal".equals(url)) return BrowserTab.INTERNAL_BASE;
        return url;
    }

    public static boolean handles(String target) {
        if (target == null) return false;
        String p = jumpPath(normalize(target));
        return p.equals("bookmarks") || p.equals("history") || p.equals("downloads")
                || p.equals("saved") || p.equals("resources") || p.equals("log") || p.equals("source")
                || p.equals("redirect") || p.equals("addons");
    }

    /** Public address-bar form: jump:// for internal pages, about:home for the homepage. */
    public static String toPublicUrl(String target) {
        if (target == null) return null;
        String t = normalize(target);
        if (isInternalUrl(t)) {
            String rest = t.equals("https://jump.internal") ? "" : t.substring(BrowserTab.INTERNAL_BASE.length());
            int q = rest.indexOf('?');
            String query = q >= 0 ? rest.substring(q) : "";
            String path = q >= 0 ? rest.substring(0, q) : rest;
            int h = path.indexOf('#');
            if (h >= 0) path = path.substring(0, h);
            if (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
            switch (path) {
                case "":
                case "home":
                case "index.html":
                    return "about:home";
                case "bookmarks":
                case "favorites":
                    return "jump://bookmarks" + query;
                case "history":
                    return "jump://history" + query;
                case "downloads":
                case "downloader":
                    return "jump://downloads" + query;
                case "saved":
                case "offline":
                    return "jump://saved" + query;
                case "resources":
                case "res":
                    return "jump://resources" + query;
                case "log":
                    return "jump://log" + query;
                case "source":
                    return "jump://source" + query;
                case "addons":
                    return "jump://addons" + query;
                case "error":
                    return "about:blank";
                default:
                    return "jump://" + path + query;
            }
        }
        if (t.startsWith("jump://")) return t;
        if (t.startsWith("about:bookmarks") || t.startsWith("about:links")) return "jump://bookmarks";
        if (t.startsWith("about:downloads")) return "jump://downloads";
        return target;
    }

    /** True when the URL (public jump:// or internal synthetic origin) points at a page. */
    public static boolean isPageUrl(String url, String page) {
        if (url == null || page == null) return false;
        String name = page;
        if (name.equals("downloader")) name = "downloads";
        else if (name.equals("offline")) name = "saved";
        else if (name.equals("favorites")) name = "bookmarks";
        else if (name.equals("res")) name = "resources";
        String pub = isInternalUrl(url) ? toPublicUrl(url) : normalize(url);
        return jumpPath(pub).equals(name);
    }

    public static String toInternalUrl(String target) {
        String t = normalize(target);
        if (t.startsWith(BrowserTab.INTERNAL_BASE)) return t;
        if (isInternalUrl(t)) t = toPublicUrl(t);
        if (!t.startsWith("jump://")) return BrowserTab.INTERNAL_BASE + t;
        String rest = t.substring("jump://".length());
        return BrowserTab.INTERNAL_BASE + rest;
    }

    /** Serves a path under https://jump.internal/ (known pages; unknown paths get a 404 page). */
    public static String serve(Context ctx, BrowserTab tab, String pathAndQuery) {
        String path = pathAndQuery;
        String query = "";
        int q = pathAndQuery.indexOf('?');
        if (q >= 0) {
            query = pathAndQuery.substring(q + 1);
            path = pathAndQuery.substring(0, q);
        }
        String secret = JumpApp.bridgeSecret(ctx);
        switch (path) {
            case "":
            case "home":
                return HomePage.build(ctx, secret);
            case "bookmarks":
            case "favorites":
                return bookmarksPage(ctx, secret);
            case "history":
                return historyPage(ctx, secret);
            case "downloads":
            case "downloader":
                return downloadsPage(ctx, secret);
            case "saved":
            case "offline":
                return savedPage(ctx, secret);
            case "resources":
            case "res":
                return resourcesPage(ctx, tab, secret, query);
            case "log":
                return logPage(ctx, tab, secret);
            case "addons":
                return addonsPage(ctx, secret);
            case "source": {
                String id = Uri.parse("https://x/?" + query).getQueryParameter("id");
                String src = id == null ? null : SOURCES.get(id);
                return sourcePage(ctx, src == null ? "Nothing to show." : src, secret);
            }
            case "redirect": {
                String url = Uri.parse("https://x/?" + query).getQueryParameter("url");
                return redirectPage(url);
            }
            default:
                return errorPage("jump://" + path, 404, "Page not found");
        }
    }

    /** Handles non-page internal commands and jump:// links coming from pages, menus or the search page. */
    public static void handleSpecial(MainActivity a, BrowserTab tab, String action) {
        if (action == null) return;
        String act = normalize(action);
        try {
            if (act.startsWith("jump://open?")) {
                Uri u = Uri.parse(act);
                String url = u.getQueryParameter("url");
                if (url == null || url.isEmpty()) return;
                if ("1".equals(u.getQueryParameter("new"))) a.newTab(url, a.inIncognito, true);
                else if ("1".equals(u.getQueryParameter("bg"))) a.newTab(url, a.inIncognito, false);
                else if ("1".equals(u.getQueryParameter("incog"))) a.newTab(url, true, true);
                else tab.load(url);
                return;
            }
            if (act.startsWith("jump://openfile")) {
                Uri u = Uri.parse(act);
                String path = u.getQueryParameter("path");
                String mime = u.getQueryParameter("mime");
                if (path != null) Downloader.get(a).openFile(a, path, mime);
                return;
            }
            if (jumpPath(act).equals("savedfile")) {
                Uri u = Uri.parse(act);
                String name = u.getQueryParameter("name");
                if (name != null && name.matches("[A-Za-z0-9._ -]+")) {
                    java.io.File f = new java.io.File(new java.io.File(a.getFilesDir(), "saved"), name);
                    if (f.exists()) tab.load("file://" + f.getAbsolutePath());
                    else Ui.toast(a, "The file does not exist");
                }
                return;
            }
            if (jumpPath(act).equals("download")) {
                Uri u = Uri.parse(act);
                String url = u.getQueryParameter("url");
                if (url != null) Downloader.get(a).start(url, Ua.forTab(a, url, false), null, null, tab == null ? null : tab.currentUrl());
                return;
            }
            if (act.startsWith("jump://reload")) {
                tab.reload();
                return;
            }
            if (act.startsWith("jump://scan")) {
                a.startActivity(new android.content.Intent(a, QrScanActivity.class));
                return;
            }
            if (act.startsWith("intent:")) {
                try {
                    android.content.Intent i = android.content.Intent.parseUri(act, android.content.Intent.URI_INTENT_SCHEME);
                    if (i != null) {
                        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                        a.startActivity(i);
                    }
                } catch (Throwable t) {
                    String u = Uri.parse(act).getQueryParameter("browser_fallback_url");
                    if (u != null) tab.load(u);
                    else Ui.toast(a, "Unable to find associated app to open the link");
                }
                return;
            }
            if (act.startsWith("external:")) {
                String url = act.substring("external:".length());
                try {
                    android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url));
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    a.startActivity(i);
                } catch (Throwable t) {
                    Ui.toast(a, "Unable to find associated app to open the link");
                }
                return;
            }
            if (act.startsWith("close-window")) {
                a.closeTab(a.currentIndex());
                return;
            }
            String jp = jumpPath(act);
            if (InternalPages.handles(act)) {
                a.openInternalFrom(tab, InternalPages.toPublicUrl(act));
            } else if (act.equals("about:home") || jp.equals("home")) {
                tab.load("about:home");
            }
        } catch (Throwable ignored) {
        }
    }

    // ---- shared chrome ------------------------------------------------------------------
    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String js(String s) {
        if (s == null) return "''";
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "") + "'";
    }

    private static String page(Context ctx, String title, String body, String script) {
        return page(ctx, title, body, script, "");
    }

    private static String page(Context ctx, String title, String body, String script, String extraCss) {
        boolean night = Theme.isNight(ctx);
        String bg = night ? "#121212" : "#ffffff";
        String text = night ? "#dedede" : "#1b1b1b";
        String hint = night ? "#aaaaaa" : "#2b2b2b";
        String border = night ? "rgba(255,255,255,.1)" : "rgba(0,0,0,.1)";
        String field = night ? "#2d2d2d" : "#efefef";
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"color-scheme\" content=\"" + (night ? "dark" : "light") + "\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no\"><title>" + esc(title) + "</title><style>"
                + ":root{--bg:" + bg + ";--text:" + text + ";--hint:" + hint + ";--border:" + border + ";--field:" + field + ";}"
                + "*{padding:0;margin:0;box-sizing:border-box;-webkit-tap-highlight-color:transparent}"
                + "html{min-height:100%;background:var(--bg)}"
                + "body{min-height:100%;max-width:600px;width:100%;margin:0 auto;background:var(--bg);color:var(--text);font-family:-apple-system,system-ui,'Segoe UI',Roboto,sans-serif;font-size:15px;line-height:1.45;overscroll-behavior-y:none}"
                + "a{color:inherit;text-decoration:none}"
                + ".top{display:flex;align-items:center;gap:8px;padding:14px 10px 8px 20px}"
                + ".top h1{font-size:20px;font-weight:600;margin:0;flex:1}"
                + ".tbtn{appearance:none;border:0;background:transparent;color:var(--text);font:inherit;font-size:14px;padding:8px 10px;border-radius:8px;cursor:pointer}"
                + ".tbtn:active{background:var(--border)}"
                + ".searchwrap{padding:4px 16px 10px}"
                + ".search{display:flex;align-items:center;gap:10px;background:var(--field);border-radius:20px;padding:0 14px;height:40px}"
                + ".search .ic{width:18px;height:18px;flex:none;color:var(--hint)}"
                + ".search input{flex:1;min-width:0;border:0;outline:0;background:transparent;color:var(--text);font:inherit;font-size:14px;height:38px}"
                + ".search input::placeholder{color:var(--hint)}"
                + ".list{padding-bottom:24px}"
                + ".item{display:flex;align-items:center;padding:0 8px 0 16px;min-height:48px}"
                + ".item:active{background:var(--border)}"
                + ".row{display:flex;align-items:center;gap:14px;flex:1;min-width:0;padding:8px 0;color:inherit;text-decoration:none}"
                + ".fav{width:24px;height:24px;flex:none;position:relative;display:flex;align-items:center;justify-content:center;color:var(--hint)}"
                + ".fav svg{width:20px;height:20px;display:block}"
                + ".fav img{position:absolute;left:2px;top:2px;width:20px;height:20px;border-radius:4px;object-fit:cover;background:var(--bg)}"
                + ".txt{flex:1;min-width:0}"
                + ".t{font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}"
                + ".u{font-size:12px;color:var(--hint);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:2px}"
                + ".act{appearance:none;border:0;background:transparent;color:var(--hint);width:44px;height:44px;border-radius:50%;display:flex;align-items:center;justify-content:center;flex:none;cursor:pointer}"
                + ".act:active{background:var(--border)}"
                + ".act svg{width:20px;height:20px;display:block}"
                + ".group{padding:16px 20px 4px;font-size:12px;color:var(--hint)}"
                + ".section-head{padding:14px 20px 2px;font-size:12px;color:var(--hint)}"
                + ".empty{padding:70px 20px;text-align:center;color:var(--hint);font-size:14px}"
                + ".prog{height:2px;background:var(--border);overflow:hidden;margin-top:6px}"
                + ".prog i{display:block;height:100%;background:var(--hint)}"
                + ".pre{white-space:pre-wrap;word-break:break-word;font-family:ui-monospace,Menlo,Consolas,monospace;font-size:12px;padding:12px 16px 36px}"
                + (extraCss == null ? "" : extraCss)
                + "</style></head><body>" + body
                + "<script>var __JUMP_SECRET__=" + HomePage.jsString(JumpApp.bridgeSecret(ctx)) + ";"
                + "function post(o){try{window.jump.postMessage(__JUMP_SECRET__,JSON.stringify(o))}catch(e){}}"
                + "function act(kind,id,extra){var o={action:201,kind:kind,id:Number(id)};if(extra)for(var k in extra)o[k]=extra[k];post(o)}"
                + "function edit(kind,id){post({action:202,kind:kind,id:Number(id)})}"
                + "function req(kind,id,extra){var o={action:203,kind:kind};if(id!==undefined)o.id=Number(id);if(extra)for(var k in extra)o[k]=extra[k];post(o)}"
                + (script == null ? "" : script) + "</script></body></html>";
    }

    private static String fav(String url, String fallbackIcon) {
        String host = Urls.siteKey(url);
        String img = host.isEmpty() ? "" : "<img loading=\"lazy\" decoding=\"async\" src=\"https://" + esc(host) + "/favicon.ico\" onerror=\"this.style.display='none'\">";
        return "<span class=\"fav\">" + fallbackIcon + img + "</span>";
    }

    // ---- bookmarks ----------------------------------------------------------------------
    private static String bookmarksPage(Context ctx, String secret) {
        Data d = Data.get(ctx);
        List<Data.Bookmark> all = d.bookmarks(false);
        List<Data.Bookmark> favs = d.favorites();
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Bookmarks</h1>");
        body.append("<button class=\"tbtn\" onclick=\"req('add-bookmark')\">New</button></div>");
        body.append("<div class=\"list\" id=\"list\">");
        if (!favs.isEmpty()) {
            body.append("<div class=\"section-head\">Favorites</div>");
            for (Data.Bookmark b : favs) body.append(bookmarkRow(b));
        }
        if (!all.isEmpty()) {
            body.append("<div class=\"section-head\">Bookmarks</div>");
            for (Data.Bookmark b : all) body.append(bookmarkRow(b));
        }
        if (all.isEmpty() && favs.isEmpty()) {
            body.append("<div class=\"empty\">No bookmarks</div>");
        }
        body.append("</div>");
        return page(ctx, "Bookmarks", body.toString(), "");
    }

    private static String bookmarkRow(Data.Bookmark b) {
        String url = b.url == null ? "" : b.url;
        String open = "jump://open?url=" + Uri.encode(url);
        return "<div class=\"item\"><a class=\"row\" href=\"" + esc(open) + "\">"
                + fav(url, HtmlIcons.STAR) + "<div class=\"txt\"><div class=\"t\">"
                + esc(b.title == null || b.title.isEmpty() ? Urls.displayUrl(url) : b.title) + "</div>"
                + "<div class=\"u\">" + esc(Urls.displayUrl(url)) + (b.fav ? " · Favorite" : "") + "</div></div></a>"
                + "<button class=\"act\" onclick=\"edit('bookmark'," + b.id + ")\" aria-label=\"Edit\">" + HtmlIcons.EDIT + "</button>"
                + "<button class=\"act\" onclick=\"req('delete-bookmark'," + b.id + ",'' + JSON.stringify({url:" + js(url) + ",fav:" + (b.fav ? 1 : 0) + "}))\" aria-label=\"Delete\">" + HtmlIcons.TRASH + "</button></div>";
    }

    // ---- history ------------------------------------------------------------------------
    private static String historyPage(Context ctx, String secret) {
        Data d = Data.get(ctx);
        List<Data.HistoryItem> items = d.history(null);
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>History</h1>");
        if (!items.isEmpty()) body.append("<button class=\"tbtn\" onclick=\"req('clear-history')\">Clear</button>");
        body.append("</div>");
        if (!items.isEmpty()) {
            body.append("<div class=\"searchwrap\"><div class=\"search\"><span class=\"ic\">").append(HtmlIcons.SEARCH)
                    .append("</span><input id=\"q\" placeholder=\"Search\" oninput=\"filter(this.value)\"></div></div>");
        }
        body.append("<div class=\"list\" id=\"list\">");
        if (items.isEmpty()) {
            body.append("<div class=\"empty\">No history</div>");
        } else {
            String lastGroup = "";
            for (Data.HistoryItem h : items) {
                String g = dayGroup(h.time);
                if (!g.equals(lastGroup)) {
                    body.append("<div class=\"group\">").append(g).append("</div>");
                    lastGroup = g;
                }
                String url = h.url == null ? "" : h.url;
                String title = h.title == null || h.title.isEmpty() ? Urls.displayUrl(url) : h.title;
                body.append("<div class=\"item hist\" data-s=\"").append(esc((title + " " + url).toLowerCase(Locale.ROOT))).append("\">")
                        .append("<a class=\"row\" href=\"").append(esc("jump://open?url=" + Uri.encode(url))).append("\">")
                        .append(fav(url, HtmlIcons.CLOCK)).append("<div class=\"txt\"><div class=\"t\">").append(esc(title)).append("</div><div class=\"u\">")
                        .append(esc(Urls.displayUrl(url))).append("</div></div></a>")
                        .append("<button class=\"act\" onclick=\"req('delete-history',").append(h.id).append(")\" aria-label=\"Delete\">").append(HtmlIcons.TRASH).append("</button></div>");
            }
        }
        body.append("</div>");
        String script = "function filter(v){v=v.toLowerCase();var els=document.querySelectorAll('.hist');for(var i=0;i<els.length;i++){els[i].style.display=(!v||els[i].getAttribute('data-s').indexOf(v)>=0)?'':'none'}}";
        return page(ctx, "History", body.toString(), script);
    }

    private static String dayGroup(long time) {
        Calendar now = Calendar.getInstance();
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(time);
        SimpleDateFormat full = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
        if (sameDay(now, t)) return "Today";
        now.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(now, t)) return "Yesterday";
        return full.format(new Date(time));
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    // ---- downloads ----------------------------------------------------------------------
    private static final String DL_CSS = """
            .dl-top .tbtn{min-width:48px}
            .chips{display:flex;gap:8px;overflow-x:auto;padding:2px 16px 10px;scrollbar-width:none;-webkit-overflow-scrolling:touch}
            .chips::-webkit-scrollbar{display:none}
            .chip{appearance:none;flex:none;background:transparent;color:var(--text);border:1px solid var(--border);border-radius:999px;height:32px;padding:0 14px;font:inherit;font-size:13px;cursor:pointer;white-space:nowrap}
            .chip.on{border-color:var(--text);background:var(--field);font-weight:600}
            .dl-item{padding-right:6px}
            .dl-item.sel{background:var(--field)}
            .dl-prog{height:3px;border-radius:2px;background:var(--border);overflow:hidden;margin-top:7px;max-width:260px}
            .dl-prog i{display:block;height:100%;background:var(--hint)}
            .dl-more{width:44px;height:44px}
            .chk{width:22px;height:22px;border-radius:50%;border:2px solid var(--hint);flex:none;margin:0 13px 0 0;position:relative;box-sizing:border-box}
            .chk.on{background:var(--text);border-color:var(--text)}
            .chk.on:after{content:"";position:absolute;left:6px;top:2px;width:5px;height:10px;border:solid var(--bg);border-width:0 2px 2px 0;transform:rotate(45deg)}
            .dl-editbar{position:fixed;left:50%;bottom:0;transform:translateX(-50%);width:100%;max-width:600px;height:52px;background:var(--bg);border-top:1px solid var(--border);display:none;align-items:center;justify-content:space-between;padding:0 8px;z-index:40;box-sizing:border-box}
            .dl-editing .dl-editbar{display:flex}
            .dl-editing .list{padding-bottom:76px}
            .dl-editbar button{appearance:none;border:0;background:transparent;color:var(--text);font:inherit;font-size:14px;padding:10px 14px;border-radius:20px;cursor:pointer}
            .dl-editbar button:disabled{opacity:.38;cursor:default}
            .dl-scrim{position:fixed;inset:0;background:rgba(0,0,0,.42);opacity:0;pointer-events:none;transition:opacity .18s;z-index:60}
            .dl-scrim.on{opacity:1;pointer-events:auto}
            .dl-sheet{position:fixed;left:50%;bottom:0;transform:translateX(-50%) translateY(102%);width:100%;max-width:600px;background:var(--bg);border-radius:24px 24px 0 0;z-index:61;transition:transform .2s ease-out;padding-bottom:8px;box-sizing:border-box}
            .dl-sheet.on{transform:translateX(-50%) translateY(0)}
            .dl-sh-head{display:flex;align-items:center;gap:14px;padding:18px 20px 10px}
            .dl-sh-ic{width:24px;height:24px;flex:none;color:var(--hint)}
            .dl-sh-txt{flex:1;min-width:0}
            .dl-sh-title{font-size:15px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
            .dl-sh-sub{font-size:12px;color:var(--hint);margin-top:2px}
            .dl-sh-item{display:flex;align-items:center;gap:16px;min-height:48px;padding:0 20px;font-size:15px;cursor:pointer}
            .dl-sh-item:active{background:var(--field)}
            .dl-sh-item .fav{width:22px;height:22px;color:var(--hint)}
            .dl-empty-icon{width:56px;height:56px;margin:0 auto 12px;color:var(--hint);opacity:.6}
            .dl-sub{font-size:12px;color:var(--hint);margin-top:6px}
            """;

    private static final String DL_JS = """
            var DL_CATS=[[0,"All"],[6,"Documents"],[5,"Archives"],[3,"APK"],[7,"Images"],[2,"Video"],[1,"Audio"],[8,"Others"]];
            var dlCat=0,dlQuery="",dlEditing=false,dlSel={};
            function dlEsc(s){return String(s==null?"":s).replace(/[&<>"']/g,function(c){return {'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c];});}
            function dlById(id){id=Number(id);for(var i=0;i<DL.length;i++){if(Number(DL[i].id)===id)return DL[i];}return null;}
            function dlSameDay(a,b){return a.getFullYear()===b.getFullYear()&&a.getMonth()===b.getMonth()&&a.getDate()===b.getDate();}
            function dlDayGroup(t){
                var d=new Date(Number(t)||Date.now()),now=new Date();
                if(dlSameDay(d,now))return "Today";
                var y=new Date(now.getFullYear(),now.getMonth(),now.getDate()-1);
                if(dlSameDay(d,y))return "Yesterday";
                var months=["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"];
                return months[d.getMonth()]+" "+d.getDate()+", "+d.getFullYear();
            }
            function dlFiltered(){
                var q=dlQuery.replace(/^\\s+|\\s+$/g,"").toLowerCase(),out=[];
                for(var i=0;i<DL.length;i++){
                    var it=DL[i];
                    if(dlCat!==0&&Number(it.category)!==dlCat)continue;
                    if(q&&String(it.title||"").toLowerCase().indexOf(q)<0&&String(it.url||"").toLowerCase().indexOf(q)<0)continue;
                    out.push(it);
                }
                return out;
            }
            function dlMeta(it){return Number(it.status)===2?it.sizeText:(it.statusText+" · "+it.sizeText);}
            function dlRow(it){
                var cat=Number(it.category)||8,icon=ICONS[cat]||ICONS[8],sel=!!dlSel[it.id];
                var pct=Math.max(0,Math.min(100,Number(it.percent)||0));
                var h='<div class="item dl-item'+(sel?' sel':'')+'" data-id="'+it.id+'">';
                h+='<div class="row dl-row" onclick="dlRowClick('+it.id+')"><span class="fav">'+icon+'</span><div class="txt"><div class="t">'+dlEsc(it.title)+'</div><div class="u">'+dlEsc(dlMeta(it))+'</div>';
                if(Number(it.status)!==2)h+='<div class="dl-prog"><i style="width:'+pct.toFixed(0)+'%"></i></div>';
                h+='</div></div>';
                if(dlEditing)h+='<span class="chk'+(sel?' on':'')+'" onclick="dlRowClick('+it.id+')"></span>';
                else h+='<button class="act dl-more" onclick="dlOpenActions('+it.id+',event)" aria-label="More options">'+ICONS.more+'</button>';
                return h+'</div>';
            }
            function dlRender(){
                var items=dlFiltered(),list=document.getElementById("dl-list"),empty=document.getElementById("dl-empty");
                var filters=document.getElementById("dl-filters"),newBtn=document.getElementById("dl-new"),editBtn=document.getElementById("dl-edit");
                var hasAny=DL.length>0;
                if(!hasAny){dlEditing=false;dlSel={};}
                filters.style.display=hasAny?"":"none";
                newBtn.style.display=dlEditing?"none":"";
                editBtn.style.display=(hasAny&&!dlEditing)?"":"none";
                document.body.classList.toggle("dl-editing",dlEditing);
                var chips=document.querySelectorAll(".chip");
                for(var c=0;c<chips.length;c++){if(Number(chips[c].getAttribute("data-cat"))===dlCat)chips[c].classList.add("on");else chips[c].classList.remove("on");}
                if(!items.length){
                    list.innerHTML="";
                    empty.style.display="";
                    if(!hasAny)empty.innerHTML='<div class="dl-empty-icon">'+ICONS[8]+'</div>No downloads yet<div class="dl-sub">Downloaded files will appear here.</div>';
                    else if(dlQuery.replace(/^\\s+|\\s+$/g,""))empty.innerHTML='No matching downloads<div class="dl-sub">Try a different search or category.</div>';
                    else empty.innerHTML='No downloads in this category';
                }else{
                    empty.style.display="none";
                    var html="",lastGroup="";
                    for(var i=0;i<items.length;i++){
                        var it=items[i],g=dlDayGroup(it.time);
                        if(g!==lastGroup){html+='<div class="group">'+dlEsc(g)+'</div>';lastGroup=g;}
                        html+=dlRow(it);
                    }
                    list.innerHTML=html;
                }
                if(dlEditing){
                    var allSel=items.length>0;
                    for(var i=0;i<items.length;i++){if(!dlSel[items[i].id]){allSel=false;break;}}
                    var count=0;
                    for(var k in dlSel){if(dlSel[k]&&dlById(k))count++;}
                    document.getElementById("dl-selall").textContent=allSel?"Deselect all":"Select all";
                    var del=document.getElementById("dl-del");
                    del.disabled=(count===0);
                    del.textContent=count>0?"Delete ("+count+")":"Delete";
                }
            }
            function dlSetCat(c){c=Number(c);if(c===dlCat)return;dlCat=c;if(dlEditing)dlSel={};dlRender();}
            function dlSearch(v){dlQuery=String(v||"");if(dlEditing)dlSel={};dlRender();}
            function dlRowClick(id){
                id=Number(id);
                if(dlEditing){if(dlSel[id])delete dlSel[id];else dlSel[id]=true;dlRender();return;}
                var it=dlById(id);
                if(!it)return;
                if(Number(it.status)===2&&it.path)dlOpenFile(id);
                else dlOpenActions(id);
            }
            function dlToggleEdit(){if(!DL.length)return;dlEditing=!dlEditing;if(!dlEditing)dlSel={};dlRender();}
            function dlSelectAll(){
                var items=dlFiltered(),all=true;
                for(var i=0;i<items.length;i++){if(!dlSel[items[i].id]){all=false;break;}}
                for(var i=0;i<items.length;i++){if(all)delete dlSel[items[i].id];else dlSel[items[i].id]=true;}
                dlRender();
            }
            function dlDeleteSelected(){
                var ids=[];
                for(var k in dlSel){if(dlSel[k]&&dlById(k))ids.push(Number(k));}
                if(!ids.length)return;
                req("delete-downloads",0,{ids:ids.join(",")});
            }
            function dlNew(){req("new-download");}
            function dlCloseActions(){document.getElementById("dl-sheet").classList.remove("on");document.getElementById("dl-scrim").classList.remove("on");}
            function dlOpenFile(id){
                var it=dlById(id);if(!it||!it.path)return;
                dlCloseActions();
                location.href="jump://openfile?path="+encodeURIComponent(it.path)+"&mime="+encodeURIComponent(it.mime||"");
            }
            function dlRedownload(id){dlCloseActions();req("redownload-download",id);}
            function dlCopyLink(id){dlCloseActions();req("copy-download-link",id);}
            function dlShare(id){dlCloseActions();req("share-download",id);}
            function dlAskDelete(id){dlCloseActions();req("delete-download",id);}
            function dlAction(label,onclick){return '<div class="dl-sh-item" onclick="'+onclick+'"><span>'+label+'</span></div>';}
            function dlOpenActions(id){
                var it=dlById(id);if(!it)return;
                var cat=Number(it.category)||8,ic=ICONS[cat]||ICONS[8],st=Number(it.status);
                var h='<div class="dl-sh-head"><span class="dl-sh-ic">'+ic+'</span><div class="dl-sh-txt"><div class="dl-sh-title">'+dlEsc(it.title)+'</div><div class="dl-sh-sub">'+dlEsc(dlMeta(it))+'</div></div></div>';
                if(st===2&&it.path)h+=dlAction("Open","dlOpenFile("+it.id+")");
                if(it.url&&(st===2||st===3||st===4))h+=dlAction(st===2?"Re-download":"Retry download","dlRedownload("+it.id+")");
                if(it.url)h+=dlAction("Copy link","dlCopyLink("+it.id+")");
                if(st===2&&it.path)h+=dlAction("Share","dlShare("+it.id+")");
                h+=dlAction(st===2?"Delete":"Cancel download","dlAskDelete("+it.id+")");
                document.getElementById("dl-sheet").innerHTML=h;
                document.getElementById("dl-sheet").classList.add("on");
                document.getElementById("dl-scrim").classList.add("on");
            }
            window.__jumpUpdateDownloads=function(items){
                DL=items||[];
                if(!DL.length){dlEditing=false;dlSel={};}
                for(var k in dlSel){if(dlSel[k]&&!dlById(k))delete dlSel[k];}
                dlRender();
            };
            (function(){
                var chips=document.getElementById("dl-chips"),html="";
                for(var i=0;i<DL_CATS.length;i++)html+='<button class="chip" data-cat="'+DL_CATS[i][0]+'" onclick="dlSetCat('+DL_CATS[i][0]+')">'+DL_CATS[i][1]+'</button>';
                chips.innerHTML=html;
                dlRender();
            })();
            """;

    /** Serialises downloads for in-place page updates without reloading the WebView. */
    public static String downloadsJson(Context ctx) {
        JSONArray arr = new JSONArray();
        for (Data.DownloadItem it : Data.get(ctx).downloads()) {
            try {
                JSONObject o = new JSONObject();
                String name = it.title == null || it.title.isEmpty() ? Urls.fileNameFromUrl(it.url) : it.title;
                String mime = it.mime == null ? "" : it.mime;
                long total = it.total > 0 ? it.total : it.done;
                double pct = total > 0 ? Math.min(100.0, it.done * 100.0 / total) : 0;
                String statusText;
                switch (it.status) {
                    case 2: statusText = "Completed"; break;
                    case 3: statusText = "Failed"; break;
                    case 4: statusText = "Paused"; break;
                    case 0: statusText = "Queued"; break;
                    default: statusText = "Downloading…"; break;
                }
                String sizeText = it.status == 2
                        ? formatSize(it.total > 0 ? it.total : it.done)
                        : formatSize(it.done) + (it.total > 0 ? " / " + formatSize(it.total) : "");
                o.put("id", it.id);
                o.put("url", it.url == null ? "" : it.url);
                o.put("path", it.path == null ? "" : it.path);
                o.put("title", name);
                o.put("mime", mime);
                o.put("status", it.status);
                o.put("time", it.time);
                o.put("category", downloadCategory(name, mime));
                o.put("statusText", statusText);
                o.put("sizeText", sizeText);
                o.put("percent", pct);
                arr.put(o);
            } catch (Throwable ignored) {
            }
        }
        return arr.toString().replace("&", "\\u0026").replace("<", "\\u003c").replace(">", "\\u003e")
                .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    private static int downloadCategory(String name, String mime) {
        String fname = name == null ? "" : name.toLowerCase(Locale.ROOT);
        String lower = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        int dot = fname.lastIndexOf('.');
        String ext = dot >= 0 && dot < fname.length() - 1 ? fname.substring(dot + 1) : "";
        if (lower.isEmpty() || lower.equals("application/octet-stream")) {
            String guessed = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (guessed != null) lower = guessed.toLowerCase(Locale.ROOT);
        }
        if (lower.startsWith("audio/")) return 1;
        if (lower.startsWith("video/")) return 2;
        if (lower.startsWith("image/")) return 7;
        if (ext.equals("apk") || ext.equals("xapk")) return 3;
        if (lower.startsWith("text/")) return 6;
        if (!ext.isEmpty() && ",mht,docx,doc,xml,xul,xls,xlsx,json,jsonld,epub,js,pdf,ppt,pptx,ts,azw,rtf,odp,ods,odt,sh,php,py,".contains("," + ext + ",")) return 6;
        if (!ext.isEmpty() && ",zip,rar,gz,7z,tar,gtar,bz,bz2,xz,lzma,z,arj,cab,lzh,iso,jar,ace,tgz,".contains("," + ext + ",")) return 5;
        return 8;
    }

    private static String downloadsPage(Context ctx, String secret) {
        String body = "<div class=\"top dl-top\"><h1>Downloads</h1>"
                + "<button class=\"tbtn\" id=\"dl-new\" onclick=\"dlNew()\">New</button>"
                + "<button class=\"tbtn\" id=\"dl-edit\" onclick=\"dlToggleEdit()\">Edit</button></div>"
                + "<div id=\"dl-filters\"><div class=\"searchwrap\"><div class=\"search\"><span class=\"ic\">" + HtmlIcons.SEARCH + "</span>"
                + "<input id=\"dl-q\" placeholder=\"Search\" oninput=\"dlSearch(this.value)\"></div></div>"
                + "<div class=\"chips\" id=\"dl-chips\"></div></div>"
                + "<div class=\"list\" id=\"dl-list\"></div>"
                + "<div class=\"empty\" id=\"dl-empty\">No downloads yet</div>"
                + "<div class=\"dl-editbar\" id=\"dl-editbar\">"
                + "<button id=\"dl-selall\" onclick=\"dlSelectAll()\">Select all</button>"
                + "<button id=\"dl-del\" onclick=\"dlDeleteSelected()\" disabled>Delete</button>"
                + "<button id=\"dl-done\" onclick=\"dlToggleEdit()\">Done</button></div>"
                + "<div class=\"dl-scrim\" id=\"dl-scrim\" onclick=\"dlCloseActions()\"></div>"
                + "<div class=\"dl-sheet\" id=\"dl-sheet\"></div>";
        StringBuilder script = new StringBuilder();
        script.append("var DL=").append(downloadsJson(ctx)).append(";\n");
        script.append("var ICONS={0:").append(HomePage.jsString(HtmlIcons.DOWNLOAD));
        script.append(",1:").append(HomePage.jsString(HtmlIcons.AUDIO));
        script.append(",2:").append(HomePage.jsString(HtmlIcons.VIDEO));
        script.append(",3:").append(HomePage.jsString(HtmlIcons.APK));
        script.append(",5:").append(HomePage.jsString(HtmlIcons.ARCHIVE));
        script.append(",6:").append(HomePage.jsString(HtmlIcons.PAGE));
        script.append(",7:").append(HomePage.jsString(HtmlIcons.IMAGE));
        script.append(",8:").append(HomePage.jsString(HtmlIcons.FILE));
        script.append(",more:").append(HomePage.jsString(HtmlIcons.DOTS));
        script.append("};\n").append(DL_JS);
        return page(ctx, "Downloads", body, script.toString(), DL_CSS);
    }

    public static String formatSize(long bytes) {
        if (bytes <= 0) return "0 B";
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    // ---- saved pages --------------------------------------------------------------------
    private static String savedPage(Context ctx, String secret) {
        java.io.File dir = new java.io.File(ctx.getFilesDir(), "saved");
        List<java.io.File> files = new ArrayList<>();
        if (dir.isDirectory()) {
            java.io.File[] arr = dir.listFiles();
            if (arr != null) for (java.io.File f : arr) if (f.getName().endsWith(".html")) files.add(f);
        }
        files.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Saved pages</h1></div><div class=\"list\">");
        if (files.isEmpty()) {
            body.append("<div class=\"empty\">No saved pages</div>");
        } else {
            for (java.io.File f : files) {
                String name = f.getName().substring(0, f.getName().length() - 5);
                body.append("<div class=\"item\"><a class=\"row\" href=\"jump://savedfile?name=").append(Uri.encode(f.getName())).append("\">")
                        .append("<span class=\"fav\">").append(HtmlIcons.PAGE).append("</span><div class=\"txt\"><div class=\"t\">").append(esc(name))
                        .append("</div><div class=\"u\">").append(esc(formatSize(f.length()))).append(" &middot; ").append(esc(new SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(new Date(f.lastModified()))))
                        .append("</div></div></a><button class=\"act\" onclick=\"req('delete-saved',0,{name:").append(js(f.getName())).append("})\" aria-label=\"Delete\">").append(HtmlIcons.TRASH).append("</button></div>");
            }
        }
        body.append("</div>");
        return page(ctx, "Saved pages", body.toString(), "");
    }

    // ---- resources / log / source -------------------------------------------------------
    private static String resourcesPage(Context ctx, BrowserTab tab, String secret, String query) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Resources</h1></div><div class=\"list\">");
        List<String[]> sniffed = new ArrayList<>();
        String src = null;
        try {
            src = Uri.parse("https://x/?" + query).getQueryParameter("src");
        } catch (Throwable ignored) {
        }
        if (src != null && !src.isEmpty()) {
            sniffed.addAll(Data.get(ctx).sniffedForPage(src));
        }
        if (sniffed.isEmpty() && tab != null) {
            synchronized (tab.sniffed) {
                sniffed.addAll(tab.sniffed);
            }
        }
        if (sniffed.isEmpty()) {
            body.append("<div class=\"empty\">This site does not support resource sniffing</div>");
        } else {
            for (String[] r : sniffed) {
                String u = r[0];
                String t = r.length > 1 ? r[1] : "";
                body.append("<div class=\"item\"><a class=\"row\" href=\"").append(esc("jump://open?url=" + Uri.encode(u) + "&new=1")).append("\">")
                        .append("<span class=\"fav\">").append(HtmlIcons.GLOBE).append("</span><div class=\"txt\"><div class=\"t\">").append(esc(Urls.fileNameFromUrl(u)))
                        .append("</div><div class=\"u\">").append(esc(t)).append(" &middot; ").append(esc(Urls.displayUrl(u))).append("</div></div></a>")
                        .append("<a class=\"act\" href=\"").append(esc("jump://download?url=" + Uri.encode(u))).append("\" aria-label=\"Download\">").append(HtmlIcons.DOWNLOAD).append("</a></div>");
            }
        }
        body.append("</div>");
        return page(ctx, "Resources", body.toString(), "");
    }

    private static String logPage(Context ctx, BrowserTab tab, String secret) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Network log</h1></div>");
        if (tab == null || tab.networkLog.isEmpty()) {
            body.append("<div class=\"empty\">The page has no network log.</div>");
        } else {
            body.append("<div class=\"pre\">");
            synchronized (tab.networkLog) {
                for (String l : tab.networkLog) body.append(esc(l)).append('\n');
            }
            body.append("</div>");
        }
        return page(ctx, "Network log", body.toString(), "");
    }

    // ---- add-ons ------------------------------------------------------------------------
    private static String addonsPage(Context ctx, String secret) {
        AddonManager mgr = AddonManager.get(ctx);
        Data d = Data.get(ctx);
        List<Data.AddonRepo> repos = d.addonRepos();
        List<Data.Addon> installed = d.addons();
        Map<String, Data.Addon> byId = new LinkedHashMap<>();
        for (Data.Addon a : installed) byId.put(a.id, a);
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Add-ons</h1>");
        body.append("<button class=\"tbtn\" onclick=\"req('addon-add-repo')\">Add repo</button>");
        if (!repos.isEmpty()) body.append("<button class=\"tbtn\" onclick=\"req('addon-refresh')\">Refresh</button>");
        body.append("</div><div class=\"list\">");

        body.append("<div class=\"section-head\">Repositories</div>");
        if (repos.isEmpty()) {
            body.append("<div class=\"empty\" style=\"padding:26px 20px\">Add a GitHub repository URL or a direct <b>repo.json</b> URL.</div>");
        } else {
            for (Data.AddonRepo r : repos) {
                String remove = "req('addon-remove-repo',0,{url:" + js(r.url) + "})";
                body.append("<div class=\"item\"><div class=\"txt\"><div class=\"t\">").append(esc(r.name))
                        .append("</div><div class=\"u\">").append(esc(r.url)).append("</div></div>")
                        .append("<button class=\"act\" onclick=\"").append(esc(remove)).append("\" aria-label=\"Remove repository\">")
                        .append(HtmlIcons.TRASH).append("</button></div>");
            }
        }

        body.append("<div class=\"section-head\">Installed</div>");
        if (installed.isEmpty()) {
            body.append("<div class=\"empty\" style=\"padding:26px 20px\">No add-ons installed</div>");
        } else {
            for (Data.Addon a : installed) {
                boolean service = AddonManifest.TYPE_SERVICE.equals(a.type);
                String desc = "";
                try {
                    if (a.manifest != null && !a.manifest.isEmpty()) desc = AddonManifest.parse(a.manifest).description;
                } catch (Throwable ignored) {
                }
                String perms = a.permissions == null || a.permissions.trim().isEmpty() ? "No special permissions" : a.permissions.replace(",", ", ");
                body.append("<div class=\"item\" style=\"align-items:flex-start;padding-top:8px;padding-bottom:8px\"><div class=\"txt\">")
                        .append("<div class=\"t\">").append(esc(a.name)).append(" <span style=\"font-size:12px;color:var(--hint)\">v").append(esc(a.version)).append("</span></div>")
                        .append("<div class=\"u\">").append(service ? "Service" : "Extension").append(" · ").append(esc(perms)).append("</div>");
                if (!desc.isEmpty()) body.append("<div class=\"u\" style=\"white-space:normal\">").append(esc(desc)).append("</div>");
                if (service) {
                    if (!a.installed) {
                        body.append("<div class=\"u\" style=\"white-space:normal\">Finish installing in Android, then tap Refresh.</div>");
                    } else if (!a.enabled) {
                        body.append("<div class=\"u\">Disabled</div>");
                    } else {
                        String state = mgr.serviceState(a.id);
                        String err = mgr.serviceError(a.id);
                        boolean running = false;
                        String url = "";
                        String token = "";
                        try {
                            JSONObject so = new JSONObject(state == null || state.isEmpty() ? "{}" : state);
                            running = so.optBoolean("running", false);
                            url = so.optString("url", "");
                            token = so.optString("token", "");
                            if (err == null || err.isEmpty()) err = so.optString("error", "");
                        } catch (Throwable ignored) {
                        }
                        if (running && !url.isEmpty()) {
                            body.append("<div class=\"u\" style=\"white-space:normal;word-break:break-all\">Endpoint: ").append(esc(url)).append("</div>");
                            if (!token.isEmpty()) body.append("<div class=\"u\" style=\"white-space:normal;word-break:break-all\">Token: ").append(esc(token)).append("</div>");
                        } else if (err != null && !err.isEmpty()) {
                            body.append("<div class=\"u\" style=\"white-space:normal\">Error: ").append(esc(err)).append("</div>");
                        } else {
                            body.append("<div class=\"u\">Starting…</div>");
                        }
                    }
                }
                body.append("</div>");
                if (service && a.installed && a.enabled) {
                    String state = mgr.serviceState(a.id);
                    boolean running = false;
                    try {
                        JSONObject so = new JSONObject(state == null || state.isEmpty() ? "{}" : state);
                        running = so.optBoolean("running", false);
                    } catch (Throwable ignored) {
                    }
                    if (running) {
                        String copyUrl = "req('addon-copy',0,{id:" + js(a.id) + ",field:'url'})";
                        String copyToken = "req('addon-copy',0,{id:" + js(a.id) + ",field:'token'})";
                        body.append("<button class=\"tbtn\" onclick=\"").append(esc(copyUrl)).append("\">URL</button>")
                                .append("<button class=\"tbtn\" onclick=\"").append(esc(copyToken)).append("\">Token</button>");
                    }
                }
                if (a.installed) {
                    String toggle = "req('addon-toggle',0,{id:" + js(a.id) + ",enabled:" + (a.enabled ? "false" : "true") + "})";
                    body.append("<button class=\"tbtn\" onclick=\"").append(esc(toggle)).append("\">").append(a.enabled ? "Disable" : "Enable").append("</button>");
                }
                String uninstall = "req('addon-uninstall',0,{id:" + js(a.id) + "})";
                body.append("<button class=\"tbtn\" onclick=\"").append(esc(uninstall)).append("\">Uninstall</button></div>");
            }
        }

        if (!repos.isEmpty()) {
            body.append("<div class=\"section-head\">Store</div>");
            boolean anyStore = false;
            for (Data.AddonRepo r : repos) {
                AddonRepo.Index idx = mgr.parseIndex(r);
                if (idx.addons.isEmpty()) continue;
                anyStore = true;
                body.append("<div class=\"group\">").append(esc(idx.name)).append("</div>");
                for (AddonRepo.Addon ad : idx.addons) {
                    AddonRepo.Version latest = ad.latest();
                    if (latest == null) continue;
                    Data.Addon inst = byId.get(ad.id);
                    boolean service = AddonManifest.TYPE_SERVICE.equals(ad.type);
                    String perms = latest.permissions.isEmpty() ? "No special permissions" : AddonManager.joinPermissions(latest.permissions).replace(",", ", ");
                    body.append("<div class=\"item\" style=\"align-items:flex-start;padding-top:8px;padding-bottom:8px\"><div class=\"txt\">")
                            .append("<div class=\"t\">").append(esc(ad.name)).append(" <span style=\"font-size:12px;color:var(--hint)\">v").append(esc(latest.version)).append("</span></div>")
                            .append("<div class=\"u\">").append(service ? "Service" : "Extension").append(" · ").append(esc(perms)).append("</div>");
                    if (ad.description != null && !ad.description.isEmpty()) {
                        body.append("<div class=\"u\" style=\"white-space:normal\">").append(esc(ad.description)).append("</div>");
                    }
                    if (inst != null && !inst.installed) {
                        body.append("<div class=\"u\" style=\"white-space:normal\">Pending installer</div>");
                    }
                    body.append("</div>");
                    if (inst == null || !inst.installed || latest.versionCode > inst.versionCode) {
                        String install = "req('addon-install',0,{repo:" + js(r.url) + ",id:" + js(ad.id) + "})";
                        body.append("<button class=\"tbtn\" onclick=\"").append(esc(install)).append("\">")
                                .append(inst != null && inst.installed ? "Update" : "Install").append("</button>");
                    } else {
                        body.append("<span class=\"u\" style=\"padding:10px\">Installed</span>");
                    }
                    body.append("</div>");
                }
            }
            if (!anyStore) {
                body.append("<div class=\"empty\" style=\"padding:26px 20px\">No add-ons in the configured repositories</div>");
            }
        }
        body.append("</div>");
        return page(ctx, "Add-ons", body.toString(), "");
    }

    private static String sourcePage(Context ctx, String src, String secret) {
        String body = "<div class=\"top\"><h1>View source</h1></div><div class=\"pre\">" + esc(src) + "</div>";
        return page(ctx, "View source", body, "");
    }

    // ---- custom-tab redirect page -------------------------------------------------------
    private static String redirectPage(String url) {
        if (url == null || !Urls.isHttp(url)) return errorPage("jump://redirect", 400, "Invalid redirect URL");
        String safe = esc(url);
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<meta http-equiv=\"refresh\" content=\"0;url=" + safe + "\"><title>Redirecting</title>"
                + "<style>html,body{height:100%;margin:0;background:#121212;color:#dedede;font-family:system-ui,sans-serif}"
                + "body{display:flex;align-items:center;justify-content:center;text-align:center;padding:24px;box-sizing:border-box}"
                + "a{color:inherit;word-break:break-all}</style></head><body><div>Redirecting to <a href=\"" + safe + "\">" + safe + "</a>"
                + "<script>location.replace(" + js(url) + ");</script></div></body></html>";
    }

    // ---- error page ---------------------------------------------------------------------
    public static String errorPage(String url, int code, String desc) {
        String u = url == null ? "" : url;
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"color-scheme\" content=\"light dark\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>Error</title><style>"
                + ":root{--text:#dedede;--hint:#aaa;--border:rgba(255,255,255,.1);}@media (prefers-color-scheme:light){:root{--text:#1b1b1b;--hint:#2b2b2b;--border:rgba(0,0,0,.1);}}"
                + "*{padding:0;margin:0;box-sizing:border-box}html,body{min-height:100%;background:transparent;font-family:-apple-system,system-ui,sans-serif;color:var(--hint)}"
                + "body{max-width:600px;margin:auto;text-align:center}"
                + ".hint{padding:60px 24px;font-size:15px;line-height:1.8em;word-wrap:break-word}"
                + ".url{color:var(--text)}.code{font-size:12px;opacity:.8}"
                + "a{display:inline-block;margin-top:16px;padding:8px 18px;border:1px solid var(--border);border-radius:20px;color:var(--text);text-decoration:none;font-size:14px}"
                + "</style></head><body><div class=\"hint\">This page could not be loaded.<br><span class=\"url\">" + esc(u) + "</span><br><span class=\"code\">" + esc(desc) + " (" + code + ")</span><br>"
                + "<a href=\"jump://reload\">Reload</a></div></body></html>";
    }
}
