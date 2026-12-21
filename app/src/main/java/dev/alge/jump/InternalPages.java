package dev.alge.jump;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Generated in-app pages served from https://jump.internal/ (bookmarks, history, downloads, ...). */
public final class InternalPages {
    private InternalPages() {
    }

    private static final Map<String, String> SOURCES = new HashMap<>();

    public static void putSource(String id, String html) {
        SOURCES.put(id, html);
    }

    private static String normalize(String target) {
        return target.replace("v://", "jump://").replace("via://", "jump://")
                .replace("about:bookmarks", "jump://bookmarks").replace("about:links", "jump://bookmarks")
                .replace("about:downloads", "jump://downloader");
    }

    public static boolean handles(String target) {
        if (target == null) return false;
        String t = normalize(target);
        return t.startsWith("jump://bookmarks") || t.startsWith("jump://favorites") || t.startsWith("jump://history")
                || t.startsWith("jump://downloader") || t.startsWith("jump://offline") || t.startsWith("jump://res")
                || t.startsWith("jump://log") || t.startsWith("jump://source");
    }

    /** Hub pages (bookmarks, history, downloads, saved pages) open in a fresh tab. */
    public static boolean opensInNewTab(String target) {
        if (target == null) return false;
        String t = normalize(target);
        return t.startsWith("jump://bookmarks") || t.startsWith("jump://favorites")
                || t.startsWith("jump://history") || t.startsWith("jump://downloader")
                || t.startsWith("jump://downloads") || t.startsWith("jump://offline")
                || t.startsWith("jump://saved");
    }

    public static String toInternalUrl(String target) {
        String rest = normalize(target).substring("jump://".length());
        return BrowserTab.INTERNAL_BASE + rest;
    }

    /** Serves a path under https://jump.internal/ ; returns null for unknown paths. */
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
            case "res":
                return resourcesPage(ctx, tab, secret);
            case "log":
                return logPage(ctx, tab, secret);
            case "source": {
                String id = Uri.parse("https://x/?" + query).getQueryParameter("id");
                String src = id == null ? null : SOURCES.get(id);
                return sourcePage(ctx, src == null ? "Nothing to show." : src, secret);
            }
            default:
                return null;
        }
    }

    /** Handles non-page internal commands and jump:// links coming from pages, menus or the search page. */
    public static void handleSpecial(MainActivity a, BrowserTab tab, String action) {
        if (action == null) return;
        String act = action.replace("v://", "jump://").replace("via://", "jump://");
        try {
            if (act.startsWith("jump://open?")) {
                Uri u = Uri.parse(act);
                String url = u.getQueryParameter("url");
                if (url == null || url.isEmpty()) return;
                if ("1".equals(u.getQueryParameter("new"))) a.newTab(url, false, true);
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
            if (act.startsWith("jump://savedfile")) {
                Uri u = Uri.parse(act);
                String name = u.getQueryParameter("name");
                if (name != null && name.matches("[A-Za-z0-9._ -]+")) {
                    java.io.File f = new java.io.File(new java.io.File(a.getFilesDir(), "saved"), name);
                    if (f.exists()) tab.load("file://" + f.getAbsolutePath());
                    else Ui.toast(a, "The file does not exist");
                }
                return;
            }
            if (act.startsWith("jump://download")) {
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
            if (act.startsWith("jump://bookmarks") || act.equals("about:bookmarks") || act.equals("about:links")) {
                a.newTab("jump://bookmarks", a.inIncognito, true);
            } else if (act.startsWith("jump://favorites")) {
                a.newTab("jump://favorites", a.inIncognito, true);
            } else if (act.startsWith("jump://history")) {
                a.newTab("jump://history", a.inIncognito, true);
            } else if (act.startsWith("jump://downloader") || act.startsWith("jump://downloads") || act.equals("about:downloads")) {
                a.newTab("jump://downloader", a.inIncognito, true);
            } else if (act.startsWith("jump://offline") || act.startsWith("jump://saved")) {
                a.newTab("jump://offline", a.inIncognito, true);
            } else if (act.startsWith("jump://log")) {
                tab.load("jump://log");
            } else if (act.startsWith("jump://res")) {
                tab.load("jump://res");
            } else if (act.equals("about:home") || act.startsWith("jump://home")) {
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
                + ".toast{position:fixed;left:50%;bottom:20px;transform:translateX(-50%);background:var(--field);color:var(--text);border:1px solid var(--border);padding:8px 14px;border-radius:8px;font-size:13px;opacity:0;transition:opacity .2s;pointer-events:none;z-index:50}"
                + ".toast.show{opacity:1}"
                + "</style></head><body>" + body
                + "<div class=\"toast\" id=\"toast\"></div>"
                + "<script>var __JUMP_SECRET__=" + HomePage.jsString(JumpApp.bridgeSecret(ctx)) + ";"
                + "function post(o){try{window.jump.postMessage(__JUMP_SECRET__,JSON.stringify(o))}catch(e){}}"
                + "function toast(m){var t=document.getElementById('toast');t.textContent=m;t.classList.add('show');setTimeout(function(){t.classList.remove('show')},1600)}"
                + "function act(kind,id,extra){var o={action:201,kind:kind,id:Number(id)};if(extra)for(var k in extra)o[k]=extra[k];post(o)}"
                + "function edit(kind,id){post({action:202,kind:kind,id:Number(id)})}"
                + "function req(kind,id,extra){var o={action:203,kind:kind};if(id!==undefined)o.id=Number(id);if(extra)for(var k in extra)o[k]=extra[k];post(o)}"
                + (script == null ? "" : script) + "</script></body></html>";
    }

    private static String fav(String url, String fallbackIcon) {
        String host = Urls.siteKey(url);
        String img = host.isEmpty() ? "" : "<img src=\"https://" + esc(host) + "/favicon.ico\" onerror=\"this.style.display='none'\">";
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

    private static String downloadsPage(Context ctx, String secret) {
        Data d = Data.get(ctx);
        List<Data.DownloadItem> items = d.downloads();
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Downloads</h1>");
        if (!items.isEmpty()) body.append("<button class=\"tbtn\" onclick=\"req('clear-downloads')\">Clear</button>");
        body.append("</div><div class=\"list\" id=\"dl-list\">");
        if (items.isEmpty()) {
            body.append("<div class=\"empty\">No downloads</div>");
        } else {
            for (Data.DownloadItem it : items) {
                String status = it.status == 2 ? "Completed" : it.status == 3 ? "Failed" : it.status == 4 ? "Paused" : "Downloading…";
                long total = it.total > 0 ? it.total : it.done;
                double pct = total > 0 ? Math.min(100.0, it.done * 100.0 / total) : 0;
                String size = it.status == 2 ? formatSize(it.total > 0 ? it.total : it.done)
                        : formatSize(it.done) + (it.total > 0 ? " / " + formatSize(it.total) : "");
                body.append("<div class=\"item\" data-id=\"").append(it.id).append("\">");
                if (it.status == 2 && it.path != null && !it.path.isEmpty()) {
                    body.append("<a class=\"row\" href=\"jump://openfile?path=").append(Uri.encode(it.path)).append("&mime=").append(Uri.encode(it.mime == null ? "" : it.mime)).append("\">");
                } else {
                    body.append("<div class=\"row\">");
                }
                body.append("<span class=\"fav\">").append(HtmlIcons.DOWNLOAD).append("</span><div class=\"txt\"><div class=\"t\">")
                        .append(esc(it.title == null || it.title.isEmpty() ? Urls.fileNameFromUrl(it.url) : it.title)).append("</div><div class=\"u\">")
                        .append(esc(status)).append(" &middot; ").append(esc(size)).append("</div>");
                if (it.status != 2) {
                    body.append("<div class=\"prog\"><i style=\"width:").append(String.format(Locale.US, "%.0f", pct)).append("%\"></i></div>");
                }
                body.append("</div>");
                body.append(it.status == 2 && it.path != null && !it.path.isEmpty() ? "</a>" : "</div>");
                body.append("<button class=\"act\" onclick=\"req('delete-download',").append(it.id).append(",{path:").append(js(it.path == null ? "" : it.path)).append(",done:").append(it.status == 2 ? 1 : 0).append("})\" aria-label=\"Delete\">").append(HtmlIcons.TRASH).append("</button></div>");
            }
        }
        body.append("</div>");
        String script = "var __dl=" + downloadsJson(ctx) + ";"
                + "window.__jumpUpdateDownloads=function(items){var rows=document.querySelectorAll('#dl-list .item');"
                + "if(rows.length!==items.length){location.reload();return;}"
                + "for(var i=0;i<items.length;i++){var it=items[i];var row=document.querySelector('#dl-list .item[data-id=\"'+it.id+'\"]');"
                + "if(!row){location.reload();return;}"
                + "if(it.status===2&&row.querySelector('.prog')){location.reload();return;}"
                + "var u=row.querySelector('.u');if(u)u.textContent=it.statusText+' · '+it.sizeText;"
                + "var bar=row.querySelector('.prog i');if(bar)bar.style.width=Math.max(0,Math.min(100,it.percent))+'%';}};";
        return page(ctx, "Downloads", body.toString(), script);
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
    private static String resourcesPage(Context ctx, BrowserTab tab, String secret) {
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Resources</h1></div><div class=\"list\">");
        if (tab == null || tab.sniffed.isEmpty()) {
            body.append("<div class=\"empty\">This site does not support resource sniffing</div>");
        } else {
            for (String[] r : tab.sniffed) {
                String u = r[0];
                String t = r.length > 1 ? r[1] : "";
                body.append("<div class=\"item\"><a class=\"row\" href=\"").append(esc("jump://open?url=" + Uri.encode(u))).append("\">")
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
            for (String l : tab.networkLog) body.append(esc(l)).append('\n');
            body.append("</div>");
        }
        return page(ctx, "Network log", body.toString(), "");
    }

    private static String sourcePage(Context ctx, String src, String secret) {
        String body = "<div class=\"top\"><h1>View source</h1></div><div class=\"pre\">" + esc(src) + "</div>";
        return page(ctx, "View source", body, "");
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
