package dev.alge.jump;

import android.content.Context;
import android.net.Uri;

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

    public static boolean handles(String target) {
        if (target == null) return false;
        String t = target.replace("v://", "jump://").replace("about:bookmarks", "jump://bookmarks")
                .replace("about:links", "jump://bookmarks").replace("about:downloads", "jump://downloader");
        return t.startsWith("jump://bookmarks") || t.startsWith("jump://favorites") || t.startsWith("jump://history")
                || t.startsWith("jump://downloader") || t.startsWith("jump://offline") || t.startsWith("jump://res")
                || t.startsWith("jump://log") || t.startsWith("jump://source");
    }

    public static String toInternalUrl(String target) {
        String t = target.replace("v://", "jump://").replace("about:bookmarks", "jump://bookmarks")
                .replace("about:links", "jump://bookmarks").replace("about:downloads", "jump://downloader");
        String rest = t.substring("jump://".length());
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
                tab.load("jump://bookmarks");
            } else if (act.startsWith("jump://history")) {
                tab.load("jump://history");
            } else if (act.startsWith("jump://downloader") || act.equals("about:downloads")) {
                tab.load("jump://downloader");
            } else if (act.startsWith("jump://offline")) {
                tab.load("jump://offline");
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
        String sub = night ? "#9e9e9e" : "#6f6f6f";
        String line = night ? "rgba(255,255,255,.08)" : "rgba(0,0,0,.08)";
        String field = night ? "#2a2a2c" : "#efefef";
        String accent = "#6f8de1";
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"color-scheme\" content=\"" + (night ? "dark" : "light") + "\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no\"><title>" + esc(title) + "</title><style>"
                + ":root{--bg:" + bg + ";--text:" + text + ";--sub:" + sub + ";--line:" + line + ";--field:" + field + ";--accent:" + accent + ";}"
                + "*{box-sizing:border-box;-webkit-tap-highlight-color:transparent}"
                + "html,body{margin:0;padding:0;background:var(--bg);color:var(--text);font-family:-apple-system,system-ui,'Segoe UI',Roboto,sans-serif;font-size:15px;line-height:1.4;overscroll-behavior-y:none}"
                + ".top{display:flex;align-items:center;gap:8px;padding:14px 16px 6px 20px}"
                + ".top h1{font-size:21px;font-weight:700;margin:0;flex:1;letter-spacing:-.2px}"
                + ".tbtn{appearance:none;border:0;background:transparent;color:var(--text);font:inherit;font-size:14px;padding:8px 10px;border-radius:10px;display:inline-flex;align-items:center;gap:6px;cursor:pointer}"
                + ".tbtn:active{background:rgba(128,128,128,.18)}"
                + ".tbtn.primary{color:var(--accent);font-weight:600}"
                + ".tbtn:disabled{opacity:.4}"
                + ".searchwrap{padding:8px 16px 10px}"
                + ".search{display:flex;align-items:center;background:var(--field);border-radius:22px;padding:0 14px;height:42px}"
                + ".search svg{width:18px;height:18px;flex:none;opacity:.65;margin-right:8px}"
                + ".search input{flex:1;min-width:0;border:0;outline:0;background:transparent;color:var(--text);font:inherit;font-size:14px;height:40px}"
                + ".search input::placeholder{color:var(--sub)}"
                + ".list{padding-bottom:28px}"
                + ".item{display:flex;align-items:center;gap:12px;padding:11px 16px 11px 20px;text-decoration:none;color:inherit;position:relative}"
                + ".item:active{background:rgba(128,128,128,.12)}"
                + ".item+.item::before{content:'';position:absolute;left:68px;right:0;top:0;height:1px;background:var(--line)}"
                + ".fav{width:34px;height:34px;border-radius:10px;flex:none;display:flex;align-items:center;justify-content:center;font-weight:700;font-size:15px;color:#fff}"
                + ".ic{width:36px;height:36px;border-radius:50%;background:var(--field);flex:none;display:flex;align-items:center;justify-content:center}"
                + ".ic svg{width:20px;height:20px}"
                + ".txt{flex:1;min-width:0}"
                + ".t{font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}"
                + ".u{font-size:12px;color:var(--sub);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:2px}"
                + ".u2{font-size:11.5px;color:var(--sub);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:2px}"
                + ".act{appearance:none;border:0;background:transparent;color:var(--sub);width:38px;height:38px;border-radius:50%;display:flex;align-items:center;justify-content:center;flex:none;cursor:pointer}"
                + ".act:active{background:rgba(128,128,128,.2)}"
                + ".act svg{width:19px;height:19px}"
                + ".group{padding:16px 20px 6px;font-size:12.5px;font-weight:600;color:var(--sub);letter-spacing:.2px}"
                + ".empty{padding:90px 24px;text-align:center;color:var(--sub);font-size:14px}"
                + ".empty .big{font-size:40px;margin-bottom:10px;opacity:.7}"
                + ".section-head{display:flex;align-items:center;padding:14px 20px 6px;color:var(--sub);font-size:12.5px;font-weight:600;letter-spacing:.2px}"
                + ".section-head span{flex:1}"
                + ".del{color:var(--sub)}"
                + ".toast{position:fixed;left:50%;bottom:26px;transform:translateX(-50%);background:#333;color:#fff;padding:9px 16px;border-radius:10px;font-size:13px;opacity:0;transition:opacity .2s;pointer-events:none;z-index:50}"
                + ".toast.show{opacity:.95}"
                + ".fab{position:fixed;right:18px;bottom:22px;width:52px;height:52px;border-radius:18px;background:var(--accent);color:#fff;border:0;display:flex;align-items:center;justify-content:center;box-shadow:0 6px 18px rgba(0,0,0,.28);cursor:pointer}"
                + ".fab svg{width:24px;height:24px}"
                + ".prog{height:3px;border-radius:2px;background:var(--line);overflow:hidden;margin-top:6px}"
                + ".prog i{display:block;height:100%;background:var(--accent)}"
                + ".chip{display:inline-block;font-size:11px;padding:1px 7px;border-radius:8px;background:var(--field);color:var(--sub);margin-left:6px;vertical-align:1px}"
                + ".pre{white-space:pre-wrap;word-break:break-word;font-family:ui-monospace,Menlo,Consolas,monospace;font-size:12px;padding:14px 18px 40px;color:var(--text)}"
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

    private static final String I_STAR = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6-5.4-3-5.4 3 1.2-6L3.3 9.3l6.1-.7z\"/></svg>";
    private static final String I_TRASH = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6\"/></svg>";
    private static final String I_EDIT = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M4 20h4L19 9l-4-4L4 16zM13 7l4 4\"/></svg>";
    private static final String I_GLOBE = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M3 12h18M12 3c3 3.4 3 14.6 0 18M12 3c-3 3.4-3 14.6 0 18\"/></svg>";
    private static final String I_CLOCK = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><circle cx=\"12\" cy=\"12\" r=\"9\"/><path d=\"M12 7v5l3 2\"/></svg>";
    private static final String I_DL = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M12 4v11M7 11l5 5 5-5M5 20h14\"/></svg>";
    private static final String I_PLUS = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.8\" stroke-linecap=\"round\"><path d=\"M12 5v14M5 12h14\"/></svg>";
    private static final String I_SEARCH = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.8\" stroke-linecap=\"round\"><circle cx=\"10.5\" cy=\"10.5\" r=\"6.5\"/><path d=\"M15.5 15.5L21 21\"/></svg>";
    private static final String I_PAGE = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.6\" stroke-linecap=\"round\" stroke-linejoin=\"round\"><path d=\"M6 3h8l4 4v14H6zM14 3v4h4\"/></svg>";
    private static final String I_CLOSE = "<svg viewBox=\"0 0 24 24\" fill=\"none\" stroke=\"currentColor\" stroke-width=\"1.8\" stroke-linecap=\"round\"><path d=\"M6 6l12 12M18 6L6 18\"/></svg>";

    private static int colorFor(String key) {
        int h = key == null ? 0 : key.hashCode();
        int[] palette = {0xFF6F8DE1, 0xFF4CAF93, 0xFFE1A14C, 0xFFD9646B, 0xFF8E6FD8, 0xFF3E9BC9, 0xFFB5763E, 0xFF5C8A57};
        return palette[Math.floorMod(h, palette.length)];
    }

    private static String fav(String title, String url) {
        String t = title == null || title.isEmpty() ? Urls.displayUrl(url) : title;
        String letter = t.isEmpty() ? "?" : t.substring(0, 1).toUpperCase(Locale.ROOT);
        int c = colorFor(Urls.siteKey(url));
        return "<div class=\"fav\" style=\"background:#" + String.format("%06x", c & 0xFFFFFF) + "\">" + esc(letter) + "</div>";
    }

    // ---- bookmarks ----------------------------------------------------------------------
    private static String bookmarksPage(Context ctx, String secret) {
        Data d = Data.get(ctx);
        List<Data.Bookmark> all = d.bookmarks(false);
        List<Data.Bookmark> favs = d.favorites();
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Bookmarks</h1>");
        body.append("<button class=\"tbtn primary\" onclick=\"req('add-bookmark')\">New</button></div>");
        body.append("<div class=\"list\" id=\"list\">");
        if (!favs.isEmpty()) {
            body.append("<div class=\"section-head\"><span>Favorites</span></div>");
            for (Data.Bookmark b : favs) body.append(bookmarkRow(b));
        }
        if (!all.isEmpty()) {
            body.append("<div class=\"section-head\"><span>Bookmarks</span></div>");
            for (Data.Bookmark b : all) body.append(bookmarkRow(b));
        }
        if (all.isEmpty() && favs.isEmpty()) {
            body.append("<div class=\"empty\"><div class=\"big\">&#9734;</div>No bookmarks</div>");
        }
        body.append("</div>");
        body.append("<button class=\"fab\" onclick=\"req('add-bookmark')\" aria-label=\"Add bookmark\">" + I_PLUS + "</button>");
        return page(ctx, "Bookmarks", body.toString(), "");
    }

    private static String bookmarkRow(Data.Bookmark b) {
        String url = b.url == null ? "" : b.url;
        String open = "jump://open?url=" + Uri.encode(url);
        return "<div class=\"item\"><a href=\"" + esc(open) + "\" style=\"display:flex;align-items:center;gap:12px;flex:1;min-width:0;color:inherit;text-decoration:none\">"
                + fav(b.title, url) + "<div class=\"txt\"><div class=\"t\">" + esc(b.title == null || b.title.isEmpty() ? Urls.displayUrl(url) : b.title) + "</div>"
                + "<div class=\"u\">" + esc(Urls.displayUrl(url)) + (b.fav ? "<span class=\"chip\">Favorite</span>" : "") + "</div></div></a>"
                + "<button class=\"act\" onclick=\"edit('bookmark'," + b.id + ")\" aria-label=\"Edit\">" + I_EDIT + "</button>"
                + "<button class=\"act del\" onclick=\"req('delete-bookmark'," + b.id + ",'' + JSON.stringify({url:" + js(url) + ",fav:" + (b.fav ? 1 : 0) + "}))\" aria-label=\"Delete\">" + I_TRASH + "</button></div>";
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
            body.append("<div class=\"searchwrap\"><div class=\"search\">").append(I_SEARCH)
                    .append("<input id=\"q\" placeholder=\"Search history\" oninput=\"filter(this.value)\"></div></div>");
        }
        body.append("<div class=\"list\" id=\"list\">");
        if (items.isEmpty()) {
            body.append("<div class=\"empty\"><div class=\"big\">&#128337;</div>No history</div>");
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
                        .append("<a href=\"").append(esc("jump://open?url=" + Uri.encode(url))).append("\" style=\"display:flex;align-items:center;gap:12px;flex:1;min-width:0;color:inherit;text-decoration:none\">")
                        .append(fav(title, url)).append("<div class=\"txt\"><div class=\"t\">").append(esc(title)).append("</div><div class=\"u\">")
                        .append(esc(Urls.displayUrl(url))).append("</div></div></a>")
                        .append("<button class=\"act del\" onclick=\"req('delete-history',").append(h.id).append(")\" aria-label=\"Delete\">").append(I_TRASH).append("</button></div>");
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
    private static String downloadsPage(Context ctx, String secret) {
        Data d = Data.get(ctx);
        List<Data.DownloadItem> items = d.downloads();
        StringBuilder body = new StringBuilder();
        body.append("<div class=\"top\"><h1>Downloads</h1>");
        if (!items.isEmpty()) body.append("<button class=\"tbtn\" onclick=\"req('clear-downloads')\">Clear</button>");
        body.append("</div><div class=\"list\">");
        if (items.isEmpty()) {
            body.append("<div class=\"empty\"><div class=\"big\">&#8681;</div>No downloads</div>");
        } else {
            for (Data.DownloadItem it : items) {
                String status = it.status == 2 ? "Completed" : it.status == 3 ? "Failed" : it.status == 4 ? "Paused" : "Downloading…";
                long total = it.total > 0 ? it.total : it.done;
                double pct = total > 0 ? Math.min(100.0, it.done * 100.0 / total) : 0;
                String size = formatSize(it.done) + (it.total > 0 ? " / " + formatSize(it.total) : "");
                body.append("<div class=\"item\">");
                if (it.status == 2 && it.path != null && !it.path.isEmpty()) {
                    body.append("<a href=\"jump://openfile?path=").append(Uri.encode(it.path)).append("&mime=").append(Uri.encode(it.mime == null ? "" : it.mime))
                            .append("\" style=\"display:flex;align-items:center;gap:12px;flex:1;min-width:0;color:inherit;text-decoration:none\">");
                } else {
                    body.append("<div style=\"display:flex;align-items:center;gap:12px;flex:1;min-width:0\">");
                }
                body.append("<div class=\"ic\">").append(I_DL).append("</div><div class=\"txt\"><div class=\"t\">")
                        .append(esc(it.title == null || it.title.isEmpty() ? Urls.fileNameFromUrl(it.url) : it.title)).append("</div><div class=\"u\">")
                        .append(esc(status)).append(" &middot; ").append(esc(size)).append("</div>");
                if (it.status != 2) {
                    body.append("<div class=\"prog\"><i style=\"width:").append(String.format(Locale.US, "%.0f", pct)).append("%\"></i></div>");
                }
                body.append("</div>");
                body.append(it.status == 2 && it.path != null && !it.path.isEmpty() ? "</a>" : "</div>");
                body.append("<button class=\"act del\" onclick=\"req('delete-download',").append(it.id).append(",{path:").append(js(it.path == null ? "" : it.path)).append(",done:").append(it.status == 2 ? 1 : 0).append("})\" aria-label=\"Delete\">").append(I_TRASH).append("</button></div>");
            }
        }
        body.append("</div>");
        return page(ctx, "Downloads", body.toString(), "");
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
            body.append("<div class=\"empty\"><div class=\"big\">&#128196;</div>No saved pages</div>");
        } else {
            for (java.io.File f : files) {
                String name = f.getName().substring(0, f.getName().length() - 5);
                body.append("<div class=\"item\"><a href=\"jump://savedfile?name=").append(Uri.encode(f.getName())).append("\" style=\"display:flex;align-items:center;gap:12px;flex:1;min-width:0;color:inherit;text-decoration:none\">")
                        .append("<div class=\"ic\">").append(I_PAGE).append("</div><div class=\"txt\"><div class=\"t\">").append(esc(name))
                        .append("</div><div class=\"u\">").append(esc(formatSize(f.length()))).append(" &middot; ").append(esc(new SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(new Date(f.lastModified()))))
                        .append("</div></div></a><button class=\"act del\" onclick=\"req('delete-saved',0,{name:").append(js(f.getName())).append("})\" aria-label=\"Delete\">").append(I_TRASH).append("</button></div>");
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
            body.append("<div class=\"empty\"><div class=\"big\">&#128225;</div>This site does not support resource sniffing</div>");
        } else {
            for (String[] r : tab.sniffed) {
                String u = r[0];
                String t = r.length > 1 ? r[1] : "";
                body.append("<div class=\"item\"><a href=\"").append(esc("jump://open?url=" + Uri.encode(u))).append("\" style=\"display:flex;align-items:center;gap:12px;flex:1;min-width:0;color:inherit;text-decoration:none\">")
                        .append("<div class=\"ic\">").append(I_GLOBE).append("</div><div class=\"txt\"><div class=\"t\">").append(esc(Urls.fileNameFromUrl(u)))
                        .append("</div><div class=\"u\">").append(esc(t)).append(" &middot; ").append(esc(Urls.displayUrl(u))).append("</div></div></a>")
                        .append("<a class=\"act\" href=\"").append(esc("jump://download?url=" + Uri.encode(u))).append("\" aria-label=\"Download\">").append(I_DL).append("</a></div>");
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
        return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>Oops</title><style>"
                + "*{box-sizing:border-box}html,body{margin:0;height:100%;font-family:-apple-system,system-ui,sans-serif;background:transparent;color:#bcbcbc}"
                + "@media (prefers-color-scheme: light){html,body{color:#555}}"
                + ".wrap{display:flex;flex-direction:column;align-items:center;justify-content:center;min-height:100vh;padding:32px;text-align:center}"
                + ".face{font-size:64px;line-height:1;margin-bottom:18px;opacity:.85}"
                + "h1{font-size:20px;margin:0 0 8px;font-weight:600}"
                + "p{font-size:14px;opacity:.7;margin:0 0 6px;max-width:420px;word-break:break-word}"
                + ".code{font-size:12px;opacity:.45;margin-top:4px}"
                + "button{margin-top:26px;border:0;border-radius:22px;padding:11px 26px;font-size:14px;font-weight:600;background:#6f8de1;color:#fff}"
                + "</style></head><body><div class=\"wrap\"><div class=\"face\">&#128533;</div><h1>Oops</h1>"
                + "<p>This page could not be loaded.</p><p>" + esc(u) + "</p><p class=\"code\">" + esc(desc) + " (" + code + ")</p>"
                + "<button onclick=\"location.href=" + js("jump://reload") + "\">Reload</button></div></body></html>";
    }
}
