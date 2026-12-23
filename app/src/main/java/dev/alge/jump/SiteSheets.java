package dev.alge.jump;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Per-site configuration sheets, ad-blocking sheet and long-press link/image menus. */
public final class SiteSheets {
    private SiteSheets() {
    }

    public static void showSiteInfo(MainActivity a, BrowserTab tab) {
        if (tab == null) return;
        final String url = tab.currentUrl();
        final String site = Urls.siteKey(url);
        if (site.isEmpty()) {
            Dialogs.alert(a, "Page info", url);
            return;
        }
        final Dialogs.D[] dRef = new Dialogs.D[1];
        dRef[0] = Dialogs.build(a).title(site).header(url, url.startsWith("https://") ? Icons.LOCK : Icons.GLOBE)
                .sheet().rows(siteInfoRows(a, tab), which -> onSiteInfoRow(dRef[0], a, tab, which))
                .autoDismiss(false).show();
    }

    private static List<Dialogs.Row> siteInfoRows(MainActivity a, BrowserTab tab) {
        String url = tab == null ? "" : tab.currentUrl();
        boolean desktop = tab != null && (tab.desktop || SiteConf.has(a, url, SiteConf.DESKTOP));
        boolean jsOn = !SiteConf.has(a, url, SiteConf.JS_OFF);
        boolean imagesBlocked = tab != null && tab.imagesBlocked();
        boolean cookiesOff = SiteConf.has(a, url, SiteConf.COOKIES_BLOCK);
        List<Dialogs.Row> rows = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.DESKTOP, "Desktop site", desktop ? "On" : "Off", 0, desktop));
        rows.add(new Dialogs.Row(Icons.SHIELD, "Ad blocking", (SiteConf.has(a, url, SiteConf.ADBLOCK_OFF) ? "Off for this site" : "On for this site") + " • " + (tab == null ? 0 : tab.blockedCount.get()) + " blocked", 0, !SiteConf.has(a, url, SiteConf.ADBLOCK_OFF)));
        rows.add(new Dialogs.Row(Icons.SCRIPTS, "JavaScript", jsOn ? "On" : "Off", 0, jsOn));
        rows.add(new Dialogs.Row(Icons.IMAGE, "Block images", imagesBlocked ? "On" : "Off", 0, imagesBlocked));
        rows.add(new Dialogs.Row(Icons.LOCK, "Block cookies", cookiesOff ? "On" : "Off", 0, cookiesOff));
        rows.add(new Dialogs.Row(Icons.INFO, "Page info", url));
        return rows;
    }

    private static void onSiteInfoRow(Dialogs.D d, MainActivity a, BrowserTab tab, int which) {
        if (tab == null) return;
        String url = tab.currentUrl();
        switch (which) {
            case 0: {
                boolean desktop = tab.desktop || SiteConf.has(a, url, SiteConf.DESKTOP);
                SiteConf.setFlag(a, url, SiteConf.DESKTOP, !desktop);
                tab.desktop = !desktop;
                tab.applyPageSettings();
                tab.reload();
                break;
            }
            case 1: {
                boolean off = SiteConf.has(a, url, SiteConf.ADBLOCK_OFF);
                SiteConf.setFlag(a, url, SiteConf.ADBLOCK_OFF, !off);
                tab.reload();
                break;
            }
            case 2: {
                boolean jsOn = !SiteConf.has(a, url, SiteConf.JS_OFF);
                SiteConf.setFlag(a, url, SiteConf.JS_OFF, jsOn);
                tab.applyPageSettings();
                tab.reload();
                break;
            }
            case 3: {
                boolean blocked = tab.imagesBlocked();
                SiteConf.setFlag(a, url, SiteConf.IMAGES_BLOCK, !blocked);
                tab.applyPageSettings();
                tab.reload();
                break;
            }
            case 4: {
                boolean off = SiteConf.has(a, url, SiteConf.COOKIES_BLOCK);
                SiteConf.setFlag(a, url, SiteConf.COOKIES_BLOCK, !off);
                if (!off) Cookies.clearForUrl(url);
                tab.applyPageSettings();
                tab.reload();
                break;
            }
            case 5:
                Dialogs.alert(a, "Page info", "URL: " + url + "\nTitle: " + (tab.title == null ? "" : tab.title));
                return;
            default:
                return;
        }
        d.updateRows(siteInfoRows(a, tab), next -> onSiteInfoRow(d, a, tab, next));
    }

    public static void showAdBlock(MainActivity a, BrowserTab tab) {
        final String url = tab == null ? "" : tab.currentUrl();
        final String site = Urls.siteKey(url);
        final Dialogs.D[] dRef = new Dialogs.D[1];
        dRef[0] = Dialogs.build(a).title("Ad blocking").header(site.isEmpty() ? "All sites" : site, Icons.SHIELD)
                .sheet().rows(adBlockRows(a, tab, site), which -> onAdBlockRow(dRef[0], a, tab, site, which))
                .autoDismiss(false).show();
    }

    private static List<Dialogs.Row> adBlockRows(MainActivity a, BrowserTab tab, String site) {
        final Prefs p = Prefs.get(a);
        final String url = tab == null ? "" : tab.currentUrl();
        final boolean siteOff = tab != null && SiteConf.has(a, url, SiteConf.ADBLOCK_OFF);
        final int blocked = tab == null ? 0 : tab.blockedCount.get();
        List<Dialogs.Row> rows = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.SHIELD, "Ad blocking", p.adBlock() ? "Enabled" : "Disabled", 0, p.adBlock()));
        if (!site.isEmpty()) rows.add(new Dialogs.Row(Icons.GLOBE, site, siteOff ? "Disabled for this site" : "Enabled for this site", 0, !siteOff));
        rows.add(new Dialogs.Row(Icons.INFO, "Enabled: " + blocked + " ads blocked, " + AdBlock.summarizeSaved(a) + " saved"));
        rows.add(new Dialogs.Row(Icons.SHIELD_CHECK, "Built-in filters only block common ads", p.builtinFilters() ? "On" : "Off", 0, p.builtinFilters()));
        rows.add(new Dialogs.Row(Icons.LIST, "Blocked list"));
        rows.add(new Dialogs.Row(Icons.PLUS, "Add filter"));
        return rows;
    }

    private static void onAdBlockRow(Dialogs.D d, MainActivity a, BrowserTab tab, String site, int which) {
        final Prefs p = Prefs.get(a);
        final String url = tab == null ? "" : tab.currentUrl();
        final boolean siteOff = SiteConf.has(a, url, SiteConf.ADBLOCK_OFF);
        int idx = 0;
        if (which == idx++) {
            p.setAdBlock(!p.adBlock());
            if (tab != null) tab.reload();
        } else if (!site.isEmpty() && which == idx++) {
            SiteConf.setFlag(a, url, SiteConf.ADBLOCK_OFF, !siteOff);
            if (tab != null) tab.reload();
        } else if (which == idx++) {
            // info row
        } else if (which == idx++) {
            p.setBuiltinFilters(!p.builtinFilters());
            if (tab != null) tab.reload();
        } else if (which == idx++) {
            showBlockedList(a, tab);
            return;
        } else {
            addFilterDialog(a, tab, site);
            return;
        }
        d.updateRows(adBlockRows(a, tab, site), next -> onAdBlockRow(d, a, tab, site, next));
    }

    private static void addFilterDialog(MainActivity a, BrowserTab tab, String site) {
        Dialogs.build(a).title("Add filter").message("One filter per line. Examples:\n||example.com^\n/ads/banner.js\n" + (site.isEmpty() ? "example.com" : site) + "##.ad-box\n@@||example.com^")
                .input("Filter (one per line)", "", true, text -> {
                    if (text == null || text.trim().isEmpty()) return;
                    for (String line : text.split("\n")) {
                        if (line.trim().isEmpty()) continue;
                        String err = AdBlock.get(a).addRule(line.trim());
                        if (err != null) Ui.toast(a, err);
                    }
                    if (tab != null && tab.isHttpPage()) tab.reload();
                }).positive("Add", null).negative("Cancel", null).show();
    }

    private static void showBlockedList(MainActivity a, BrowserTab tab) {
        final List<String> rules = AdBlock.get(a).customRules();
        List<Dialogs.Row> rows = new ArrayList<>();
        for (String r : rules) rows.add(new Dialogs.Row(Icons.SHIELD, r, r.startsWith("@@") ? "Exception" : (r.contains("##") ? "Element hiding" : "Block")));
        int addIndex = rows.size();
        rows.add(new Dialogs.Row(Icons.PLUS, "Add filter"));
        if (rules.isEmpty()) {
            rows.add(new Dialogs.Row(Icons.INFO, "No custom filters", "Built-in filters are " + (Prefs.get(a).builtinFilters() ? "enabled" : "disabled")));
        }
        Dialogs.build(a).title("Blocked list").header("Tap a row to remove it", Icons.SHIELD).sheet().rows(rows, idx -> {
            if (idx == addIndex) {
                addFilterDialog(a, tab, Urls.siteKey(tab == null ? "" : tab.currentUrl()));
            } else if (idx < rules.size()) {
                final String rule = rules.get(idx);
                Dialogs.confirm(a, "Remove filter", rule, "Remove", () -> {
                    AdBlock.get(a).removeRule(rule);
                    if (tab != null && tab.isHttpPage()) tab.reload();
                });
            }
        }).show();
    }

    // ---- long-press context menus -------------------------------------------------------
    private static String menuHost(String url) {
        if (url == null || url.startsWith("data:")) return "";
        return Urls.domain(url);
    }

    private static String menuSubtitle(String url) {
        if (url == null) return "";
        if (url.startsWith("data:image/")) return "Embedded image";
        if (url.startsWith("data:")) return "Embedded data";
        if (url.length() > 160) return url.substring(0, 157) + "...";
        return url;
    }

    private static void addCtxRow(MainActivity a, List<Dialogs.Row> rows, List<Integer> ids, List<Integer> hidden, int id, Dialogs.Row row) {
        if (hidden.contains(id)) return;
        rows.add(row);
        ids.add(id);
    }

    private static void addLinkRows(MainActivity a, List<Dialogs.Row> rows, List<Integer> ids, List<Integer> hidden) {
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_NEW_TAB, new Dialogs.Row(Icons.OPEN_TAB, "Open in new tab"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_OPEN_BG, new Dialogs.Row(Icons.PLUS_CIRCLE, "Open in background"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_COPY_LINK, new Dialogs.Row(Icons.COPY, "Copy link"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_SHARE_LINK, new Dialogs.Row(Icons.SHARE, "Share link"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_DOWNLOAD_LINK, new Dialogs.Row(Icons.DOWNLOAD, "Download link"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_ADD_TO_HOMEPAGE, new Dialogs.Row(Icons.FAVORITE, "Add to homepage"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_OPEN_APP, new Dialogs.Row(Icons.EXTERNAL, "Open with"));
    }

    private static void addImageRows(MainActivity a, List<Dialogs.Row> rows, List<Integer> ids, List<Integer> hidden) {
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_OPEN_IMAGE_TAB, new Dialogs.Row(Icons.OPEN_TAB, "Open image in new tab"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_OPEN_IMAGE_BG, new Dialogs.Row(Icons.PLUS_CIRCLE, "Open image in background"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_SAVE_IMAGE, new Dialogs.Row(Icons.DOWNLOAD, "Save image"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_COPY_IMAGE, new Dialogs.Row(Icons.COPY, "Copy image"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_COPY_IMAGE_URL, new Dialogs.Row(Icons.LINK, "Copy image link"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_SHARE_IMAGE_URL, new Dialogs.Row(Icons.SHARE, "Share image link"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_SEARCH_IMAGE, new Dialogs.Row(Icons.SEARCH, "Search by image"));
        addCtxRow(a, rows, ids, hidden, MenuActions.CTX_BLOCK_AD, new Dialogs.Row(Icons.SHIELD, "Mark as ad"));
    }

    public static void showLinkMenu(MainActivity a, BrowserTab tab, String url) {
        if (url == null || url.isEmpty()) return;
        String host = menuHost(url);
        List<Integer> hidden = Prefs.get(a).hiddenCtxMenus();
        List<Dialogs.Row> rows = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        addLinkRows(a, rows, ids, hidden);
        if (rows.isEmpty()) return;
        Dialogs.build(a).title(host.isEmpty() ? "Link" : host).header(menuSubtitle(url), Icons.LINK).sheet().rows(rows, idx -> {
            handleCtxAction(a, tab, url, "", ids.get(idx));
        }).show();
    }

    public static void showImageMenu(MainActivity a, BrowserTab tab, String imageUrl) {
        if (imageUrl == null || imageUrl.isEmpty()) return;
        String host = menuHost(imageUrl);
        List<Integer> hidden = Prefs.get(a).hiddenCtxMenus();
        List<Dialogs.Row> rows = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        addImageRows(a, rows, ids, hidden);
        if (rows.isEmpty()) return;
        Dialogs.build(a).title(host.isEmpty() ? "Image" : host).header(menuSubtitle(imageUrl), Icons.IMAGE).sheet().rows(rows, idx -> {
            handleCtxAction(a, tab, "", imageUrl, ids.get(idx));
        }).show();
    }

    public static void showLinkImageMenu(MainActivity a, BrowserTab tab, String linkUrl, String imageUrl) {
        boolean hasLink = linkUrl != null && !linkUrl.isEmpty();
        boolean hasImage = imageUrl != null && !imageUrl.isEmpty();
        if (!hasLink && !hasImage) return;
        if (!hasImage) {
            showLinkMenu(a, tab, linkUrl);
            return;
        }
        if (!hasLink) {
            showImageMenu(a, tab, imageUrl);
            return;
        }
        String host = menuHost(linkUrl);
        List<Integer> hidden = Prefs.get(a).hiddenCtxMenus();
        List<Dialogs.Row> rows = new ArrayList<>();
        List<Integer> ids = new ArrayList<>();
        addLinkRows(a, rows, ids, hidden);
        addImageRows(a, rows, ids, hidden);
        if (rows.isEmpty()) return;
        Dialogs.build(a).title(host.isEmpty() ? "Link and image" : host).header(menuSubtitle(linkUrl), Icons.LINK).sheet().rows(rows, idx -> {
            handleCtxAction(a, tab, linkUrl, imageUrl, ids.get(idx));
        }).show();
    }

    private static void handleCtxAction(MainActivity a, BrowserTab tab, String linkUrl, String imageUrl, int id) {
        switch (id) {
            case MenuActions.CTX_NEW_TAB:
                if (linkUrl != null && !linkUrl.isEmpty()) a.newTab(linkUrl, a.inIncognito, true);
                break;
            case MenuActions.CTX_OPEN_BG:
                if (linkUrl != null && !linkUrl.isEmpty()) a.newTab(linkUrl, a.inIncognito, false);
                break;
            case MenuActions.CTX_COPY_LINK:
                if (linkUrl != null && !linkUrl.isEmpty()) copy(a, linkUrl, "Link copied successfully");
                break;
            case MenuActions.CTX_SHARE_LINK:
                if (linkUrl != null && !linkUrl.isEmpty()) {
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType("text/plain");
                    s.putExtra(Intent.EXTRA_TEXT, linkUrl);
                    a.startActivity(Intent.createChooser(s, "Share link"));
                }
                break;
            case MenuActions.CTX_DOWNLOAD_LINK:
                if (linkUrl != null && !linkUrl.isEmpty()) {
                    Features.handleDownloadRequest(a, tab, linkUrl, Ua.forTab(a, linkUrl, false), null, Urls.guessMime(linkUrl));
                }
                break;
            case MenuActions.CTX_ADD_TO_HOMEPAGE:
                if (linkUrl != null && !linkUrl.isEmpty()) {
                    String title = Urls.displayUrl(linkUrl);
                    Data.get(a).addBookmark(title, linkUrl, true, "");
                    Ui.toast(a, "Favorite added");
                    if (tab != null && tab.isHome()) tab.reload();
                }
                break;
            case MenuActions.CTX_OPEN_APP:
                if (linkUrl != null && !linkUrl.isEmpty()) {
                    try {
                        a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(linkUrl)), "Open with"));
                    } catch (Throwable t) {
                        Ui.toast(a, "Unable to find associated app to open the link");
                    }
                }
                break;
            case MenuActions.CTX_OPEN_IMAGE_TAB:
                if (imageUrl != null && !imageUrl.isEmpty()) a.newTab(imageUrl, a.inIncognito, true);
                break;
            case MenuActions.CTX_OPEN_IMAGE_BG:
                if (imageUrl != null && !imageUrl.isEmpty()) a.newTab(imageUrl, a.inIncognito, false);
                break;
            case MenuActions.CTX_SAVE_IMAGE:
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    Features.handleDownloadRequest(a, tab, imageUrl, Ua.forTab(a, imageUrl, false), null, Urls.guessMime(imageUrl));
                }
                break;
            case MenuActions.CTX_COPY_IMAGE:
                if (imageUrl != null && !imageUrl.isEmpty()) copyImageViaJs(a, tab, imageUrl);
                break;
            case MenuActions.CTX_COPY_IMAGE_URL:
                if (imageUrl != null && !imageUrl.isEmpty()) copy(a, imageUrl, "Link copied successfully");
                break;
            case MenuActions.CTX_SHARE_IMAGE_URL:
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType("text/plain");
                    s.putExtra(Intent.EXTRA_TEXT, imageUrl);
                    a.startActivity(Intent.createChooser(s, "Share image"));
                }
                break;
            case MenuActions.CTX_SEARCH_IMAGE:
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    String lens = "https://lens.google.com/uploadbyurl?url=" + android.net.Uri.encode(imageUrl);
                    a.newTab(lens, a.inIncognito, true);
                }
                break;
            case MenuActions.CTX_BLOCK_AD:
                Features.markAsAd(a, tab);
                break;
            default:
                break;
        }
    }

    private static void copyImageViaJs(MainActivity a, BrowserTab tab, String imageUrl) {
        if (imageUrl.startsWith("data:")) {
            try {
                int comma = imageUrl.indexOf(',');
                Features.copyImageFromBase64(a, imageUrl.substring(comma + 1));
            } catch (Throwable ignored) {
            }
            return;
        }
        String js = "(function(){try{var img=new Image();img.crossOrigin='anonymous';img.onload=function(){try{var c=document.createElement('canvas');c.width=img.naturalWidth;c.height=img.naturalHeight;c.getContext('2d').drawImage(img,0,0);var d=c.toDataURL('image/png');window.jump.postMessage(__JUMP_SECRET__,JSON.stringify({action:601,b64:d.substring(d.indexOf(',')+1)}));}catch(e){window.__jumpPost({action:350,ok:false,msg:'Operation failed'});}};img.onerror=function(){window.__jumpPost({action:350,ok:false,msg:'Operation failed'});};img.src=" + HomePage.jsString(imageUrl) + ";}catch(e){}})();";
        tab.evaluate(js, null);
    }

    private static void copy(MainActivity a, String text, String toast) {
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
        Ui.toast(a, toast);
    }
}
