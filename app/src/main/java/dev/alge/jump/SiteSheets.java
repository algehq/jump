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
        rows.add(new Dialogs.Row(Icons.SHIELD, "Ad blocking", (SiteConf.has(a, url, SiteConf.ADBLOCK_OFF) ? "Off for this site" : "On for this site") + " • " + (tab == null ? 0 : tab.blockedCount) + " blocked", 0, !SiteConf.has(a, url, SiteConf.ADBLOCK_OFF)));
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
                Ui.toast(a, !desktop ? "Desktop site" : "Mobile site");
                break;
            }
            case 1: {
                boolean off = SiteConf.has(a, url, SiteConf.ADBLOCK_OFF);
                SiteConf.setFlag(a, url, SiteConf.ADBLOCK_OFF, !off);
                tab.reload();
                Ui.toast(a, !off ? "Ad blocking disabled for this site" : "Ad blocking enabled for this site");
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
        final int blocked = tab == null ? 0 : tab.blockedCount;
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
            Ui.toast(a, p.adBlock() ? "Ad blocking enabled" : "Ad blocking disabled");
        } else if (!site.isEmpty() && which == idx++) {
            SiteConf.setFlag(a, url, SiteConf.ADBLOCK_OFF, !siteOff);
            if (tab != null) tab.reload();
            Ui.toast(a, !siteOff ? "Ad blocking disabled for this site" : "Ad blocking enabled for this site");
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
                .input("Filter", "", false, text -> {
                    if (text == null || text.trim().isEmpty()) return;
                    String err = AdBlock.get(a).addRule(text.trim());
                    if (err != null) Ui.toast(a, err);
                    else {
                        Ui.toast(a, "Filter added");
                        if (tab != null && tab.isHttpPage()) tab.reload();
                    }
                }).positive("Add", null).negative("Cancel", null).show();
    }

    private static void showBlockedList(MainActivity a, BrowserTab tab) {
        final List<String> rules = AdBlock.get(a).customRules();
        List<Dialogs.Row> rows = new ArrayList<>();
        for (String r : rules) rows.add(new Dialogs.Row(Icons.SHIELD, r, r.startsWith("@@") ? "Exception" : (r.contains("##") ? "Element hiding" : "Block")));
        rows.add(new Dialogs.Row(Icons.PLUS, "Add filter"));
        if (rules.isEmpty()) {
            rows.add(new Dialogs.Row(Icons.INFO, "No custom filters", "Built-in filters are " + (Prefs.get(a).builtinFilters() ? "enabled" : "disabled")));
        }
        Dialogs.build(a).title("Blocked list").header("Long-press a row to remove it", Icons.SHIELD).sheet().rows(rows, idx -> {
            if (idx == rules.size()) {
                addFilterDialog(a, tab, Urls.siteKey(tab == null ? "" : tab.currentUrl()));
            } else {
                final String rule = rules.get(idx);
                Dialogs.confirm(a, "Remove filter", rule, "Remove", () -> {
                    AdBlock.get(a).removeRule(rule);
                    if (tab != null && tab.isHttpPage()) tab.reload();
                });
            }
        }).show();
    }

    // ---- long-press context menus -------------------------------------------------------
    public static void showLinkMenu(MainActivity a, BrowserTab tab, String url) {
        String host = Urls.domain(url);
        List<Dialogs.Row> rows = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.OPEN_TAB, "Open in new tab"));
        rows.add(new Dialogs.Row(Icons.PLUS_CIRCLE, "Open in background"));
        rows.add(new Dialogs.Row(Icons.INCOGNITO, "Open in incognito"));
        rows.add(new Dialogs.Row(Icons.COPY, "Copy link"));
        rows.add(new Dialogs.Row(Icons.SHARE, "Share link"));
        rows.add(new Dialogs.Row(Icons.DOWNLOAD, "Download link"));
        rows.add(new Dialogs.Row(Icons.FAVORITE, "Add to homepage"));
        rows.add(new Dialogs.Row(Icons.EXTERNAL, "Open with"));
        Dialogs.build(a).title(host.isEmpty() ? "Link" : host).header(url, Icons.LINK).sheet().rows(rows, idx -> {
            switch (idx) {
                case 0:
                    a.newTab(url, a.inIncognito, true);
                    break;
                case 1:
                    a.newTab(url, a.inIncognito, false);
                    break;
                case 2:
                    a.newTab(url, true, true);
                    break;
                case 3:
                    copy(a, url, "Link copied successfully");
                    break;
                case 4:
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType("text/plain");
                    s.putExtra(Intent.EXTRA_TEXT, url);
                    a.startActivity(Intent.createChooser(s, "Share link"));
                    break;
                case 5:
                    Features.handleDownloadRequest(a, tab, url, Ua.forTab(a, url, false), null, Urls.guessMime(url));
                    break;
                case 6: {
                    String title = Urls.displayUrl(url);
                    Data.get(a).addBookmark(title, url, true, "");
                    Ui.toast(a, "Favorite added");
                    if (tab != null && tab.isHome()) tab.web.reload();
                    break;
                }
                case 7:
                    try {
                        a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)), "Open with"));
                    } catch (Throwable t) {
                        Ui.toast(a, "Unable to find associated app to open the link");
                    }
                    break;
                default:
                    break;
            }
        }).show();
    }

    public static void showImageMenu(MainActivity a, BrowserTab tab, String imageUrl) {
        String host = Urls.domain(imageUrl);
        List<Dialogs.Row> rows = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.OPEN_TAB, "Open image in new tab"));
        rows.add(new Dialogs.Row(Icons.PLUS_CIRCLE, "Open image in background"));
        rows.add(new Dialogs.Row(Icons.DOWNLOAD, "Save image"));
        rows.add(new Dialogs.Row(Icons.COPY, "Copy image"));
        rows.add(new Dialogs.Row(Icons.LINK, "Copy image link"));
        rows.add(new Dialogs.Row(Icons.SHARE, "Share image link"));
        rows.add(new Dialogs.Row(Icons.SEARCH, "Search by image"));
        rows.add(new Dialogs.Row(Icons.SHIELD, "Mark as ad"));
        Dialogs.build(a).title(host.isEmpty() ? "Image" : host).header(imageUrl, Icons.IMAGE).sheet().rows(rows, idx -> {
            switch (idx) {
                case 0:
                    a.newTab(imageUrl, a.inIncognito, true);
                    break;
                case 1:
                    a.newTab(imageUrl, a.inIncognito, false);
                    break;
                case 2:
                    Features.handleDownloadRequest(a, tab, imageUrl, Ua.forTab(a, imageUrl, false), null, Urls.guessMime(imageUrl));
                    break;
                case 3:
                    copyImageViaJs(a, tab, imageUrl);
                    break;
                case 4:
                    copy(a, imageUrl, "Link copied successfully");
                    break;
                case 5: {
                    Intent s = new Intent(Intent.ACTION_SEND);
                    s.setType("text/plain");
                    s.putExtra(Intent.EXTRA_TEXT, imageUrl);
                    a.startActivity(Intent.createChooser(s, "Share image"));
                    break;
                }
                case 6: {
                    String lens = "https://lens.google.com/uploadbyurl?url=" + android.net.Uri.encode(imageUrl);
                    a.newTab(lens, a.inIncognito, true);
                    break;
                }
                case 7:
                    Features.markAsAd(a, tab);
                    break;
                default:
                    break;
            }
        }).show();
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
