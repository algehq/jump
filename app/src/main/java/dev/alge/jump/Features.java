package dev.alge.jump;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.text.TextUtils;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Implementations of the browser actions behind the menu, tools sheet and context menus. */
public final class Features {
    private Features() {
    }

    private static final ExecutorService POOL = Executors.newCachedThreadPool();
    private static TextToSpeech tts;
    private static boolean ttsReady;
    private static boolean speaking;
    private static String readerText;

    // ---- entry point for the main menu --------------------------------------------------
    public static void run(MainActivity a, int id) {
        BrowserTab tab = a.currentTab();
        switch (id) {
            case 1:
                a.toggleNight();
                break;
            case 2:
                openInternal(a, tab, "jump://bookmarks");
                break;
            case 3:
                openInternal(a, tab, "jump://history");
                break;
            case 4:
                openInternal(a, tab, "jump://downloads");
                break;
            case 5:
                a.toggleIncognito();
                break;
            case 6:
                share(a, tab);
                break;
            case 7:
                showBookmarkDialog(a, tab, null, false);
                break;
            case 8:
                if (tab != null) {
                    boolean on = !(tab.desktop || SiteConf.has(a, tab.currentUrl(), SiteConf.DESKTOP));
                    tab.setDesktop(on);
                }
                break;
            case 9:
                toolsSheet(a);
                break;
            case 10:
                MainActivity.startSettings(a, null);
                break;
            case 11:
                a.showFindBar();
                break;
            case 12:
                saveDialog(a);
                break;
            case 13:
                openInternal(a, tab, "jump://saved");
                break;
            case 14:
                translateDialog(a, tab);
                break;
            case 15:
                viewSource(a, tab);
                break;
            case 16:
                a.toggleFullscreen();
                break;
            case 17:
                if (tab != null) {
                    boolean block = !tab.imagesBlocked();
                    tab.setImagesBlocked(block);
                }
                break;
            case 18:
                sniff(a, tab);
                break;
            case 19:
                uaDialog(a);
                break;
            case 20:
                openInternal(a, tab, "jump://log");
                break;
            case 23:
                markAsAd(a, tab);
                break;
            case 24:
                if (tab != null) tab.reload();
                break;
            case 25:
                a.startActivity(new Intent(a, QrScanActivity.class));
                break;
            case 26:
                if (tab != null) SiteSheets.showSiteInfo(a, tab);
                break;
            case 27:
                MainActivity.startSettings(a, "scripts");
                break;
            case 28:
                if (tab != null) SiteSheets.showAdBlock(a, tab);
                break;
            case 29:
                textSizeDialog(a);
                break;
            case 30:
                orientationDialog(a);
                break;
            case 31:
                clearDataDialog(a);
                break;
            case 32:
                printPdf(a, tab);
                break;
            case 33:
                readAloud(a, tab);
                break;
            case 34:
                addToHomeScreen(a, tab);
                break;
            case 35:
                customizeMenuDialog(a);
                break;
            case 36:
                reader(a, tab);
                break;
            case 37:
                openWith(a, tab);
                break;
            case 38:
                toggleGameMode(a);
                break;
            case 39:
                aiDialog(a);
                break;
            case 40:
                showBookmarkDialog(a, tab, null, true);
                break;
            default:
                break;
        }
    }

    private static void openInternal(MainActivity a, BrowserTab tab, String url) {
        if (a.findVisible) a.hideFindBar();
        a.openInternalFrom(tab, url);
    }

    // ---- bookmarks / favorites ----------------------------------------------------------
    public static void showBookmarkDialog(MainActivity a, BrowserTab tab, Data.Bookmark existing, boolean fav) {
        if (tab == null && existing == null) return;
        String initUrl = existing != null ? existing.url : (tab.isHome() ? "" : tab.currentUrl());
        String initTitle = existing != null ? existing.title : (tab.isHome() ? "" : tab.title);
        String heading = existing != null ? (fav ? "Edit favorite" : "Edit bookmark") : (fav ? "Add favorite" : "Add bookmark");
        Dialogs.build(a).title(heading).input("URL", initUrl, false, url -> {
            if (url == null || url.trim().isEmpty()) {
                Ui.toast(a, "The URL is invalid.");
                return;
            }
            String u = url.trim();
            if (!Urls.hasScheme(u) && Urls.isAddress(u)) u = Urls.normalizeAddress(u);
            final String finalUrl = u;
            Dialogs.build(a).title("Title").input("Title (optional)", initTitle == null ? "" : initTitle, false, title -> {
                String finalTitle = title == null ? "" : title.trim();
                if (finalTitle.isEmpty()) finalTitle = Urls.displayUrl(finalUrl);
                Data d = Data.get(a);
                if (existing != null) {
                    d.updateBookmark(existing.id, finalTitle, finalUrl, existing.folder);
                } else {
                    d.addBookmark(finalTitle, finalUrl, fav, "");
                }
                Ui.toast(a, existing != null ? "Bookmark updated" : (fav ? "Favorite added" : "Bookmark added"));
                refreshLists(a, fav);
            }).positive("Save", null).negative("Cancel", null).show();
        }).positive("Next", null).negative("Cancel", null).show();
    }

    private static void refreshLists(MainActivity a, boolean fav) {
        BrowserTab t = a.currentTab();
        if (t == null) return;
        if (t.isInternal && t.url != null) {
            if (InternalPages.isPageUrl(t.url, "bookmarks")) t.reload();
        }
        if (t.isHome()) t.reload();
    }

    // ---- share / open with --------------------------------------------------------------
    public static void share(MainActivity a, BrowserTab tab) {
        if (tab == null) return;
        String url = tab.isHome() ? "" : tab.currentUrl();
        if (url.isEmpty()) {
            Ui.toast(a, "Nothing to share");
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, tab.title == null ? "" : tab.title);
        i.putExtra(Intent.EXTRA_TEXT, url);
        try {
            a.startActivity(Intent.createChooser(i, "Share"));
        } catch (Throwable ignored) {
        }
    }

    public static void openWith(MainActivity a, BrowserTab tab) {
        if (tab == null || tab.isHome()) {
            Ui.toast(a, "It can only work with \"http\" or \"https\" URLs.");
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(tab.currentUrl()));
            a.startActivity(Intent.createChooser(i, "Open with"));
        } catch (Throwable t) {
            Ui.toast(a, "Unable to find associated app to open the link");
        }
    }

    // ---- tools / save sheets ------------------------------------------------------------
    private static void toolsSheet(MainActivity a) {
        List<Dialogs.Row> rows = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.FIND, "Find in page"));
        rows.add(new Dialogs.Row(Icons.TRANSLATE, "Translate"));
        rows.add(new Dialogs.Row(Icons.CODE, "View source"));
        rows.add(new Dialogs.Row(Icons.SPEAKER, "Read aloud"));
        rows.add(new Dialogs.Row(Icons.READER, "Reader mode"));
        rows.add(new Dialogs.Row(Icons.RESOURCE, "Resource sniffer"));
        rows.add(new Dialogs.Row(Icons.NETLOG, "Network log"));
        rows.add(new Dialogs.Row(Icons.FULLSCREEN, "Full-screen"));
        rows.add(new Dialogs.Row(Icons.PRINT, "Print/PDF"));
        rows.add(new Dialogs.Row(Icons.QR, "Scan QR code"));
        rows.add(new Dialogs.Row(Icons.ROTATE, "Orientation"));
        rows.add(new Dialogs.Row(Icons.MARK_AD, "Mark as ad"));
        int[] ids = {11, 14, 15, 33, 36, 18, 20, 16, 32, 25, 30, 23};
        Dialogs.build(a).title("Tools").sheet().rows(rows, idx -> run(a, ids[idx])).show();
    }

    private static void saveDialog(MainActivity a) {
        List<Dialogs.Row> rows = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.PAGE, "Save page"));
        rows.add(new Dialogs.Row(Icons.PRINT, "Save as PDF"));
        rows.add(new Dialogs.Row(Icons.ADD_HOME, "Add to home screen"));
        rows.add(new Dialogs.Row(Icons.STAR_ADD, "Add bookmark"));
        Dialogs.build(a).title("Save").sheet().rows(rows, idx -> {
            switch (idx) {
                case 0:
                    savePage(a, a.currentTab());
                    break;
                case 1:
                    printPdf(a, a.currentTab());
                    break;
                case 2:
                    addToHomeScreen(a, a.currentTab());
                    break;
                default:
                    showBookmarkDialog(a, a.currentTab(), null, false);
                    break;
            }
        }).show();
    }

    // ---- reader -------------------------------------------------------------------------
    public static void reader(MainActivity a, BrowserTab tab) {
        if (tab == null || !tab.isHttpPage()) {
            Ui.toast(a, "It cannot work on this site.");
            return;
        }
        if (tab.readerOn) {
            tab.reload();
            tab.readerOn = false;
            return;
        }
        Runnable apply = () -> tab.evaluate(Js.reader(Prefs.get(a).readerTextSize(), Prefs.get(a).readerTheme(), Prefs.get(a).readerCss()), null);
        if (Prefs.get(a).readerConfirm()) {
            Dialogs.build(a).title("Reader mode").message("Show reader mode for this page?")
                    .negative("Cancel", null).positive("Show", apply).show();
        } else {
            apply.run();
        }
    }

    // ---- read aloud (TTS) ---------------------------------------------------------------
    public static void readAloud(MainActivity a, BrowserTab tab) {
        if (speaking) {
            stopSpeaking();
            return;
        }
        if (tab == null || !tab.isHttpPage()) {
            Ui.toast(a, "It can only work with \"http\" or \"https\" URLs.");
            return;
        }
        tab.evaluate(Js.EXTRACT_TEXT, value -> {
            String text = unquote(value);
            if (text == null || text.trim().length() < 10) {
                Ui.toast(a, "Cannot read this page aloud");
                return;
            }
            speak(a, text, tab.title);
        });
    }

    private static volatile String lastUtteranceId;

    private static void ensureTts(MainActivity a) {
        if (tts != null) return;
        tts = new TextToSpeech(a.getApplicationContext(), status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) {
                try {
                    tts.setLanguage(Locale.getDefault());
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void speak(MainActivity a, String text, String title) {
        ensureTts(a);
        if (tts == null) {
            Ui.toast(a, "TTS engine could not be initialized");
            return;
        }
        if (!ttsReady) {
            // give the engine a moment to initialise
            a.ui.postDelayed(() -> {
                if (ttsReady) speak(a, text, title);
                else Ui.toast(a, "TTS engine could not be initialized");
            }, 500);
            return;
        }
        try {
            tts.setSpeechRate(Prefs.get(a).readAloudSpeed());
            tts.setLanguage(Locale.getDefault());
            tts.stop();
            String clean = text.replaceAll("\\s+", " ").trim();
            int max = 3200;
            int start = 0;
            boolean first = true;
            String lastId = null;
            while (start < clean.length()) {
                int end = Math.min(clean.length(), start + max);
                if (end < clean.length()) {
                    int cut = clean.lastIndexOf(". ", end);
                    if (cut < start + max / 2) cut = clean.lastIndexOf(' ', end);
                    if (cut > start) end = cut + 1;
                }
                String chunk = clean.substring(start, end);
                String utteranceId = "jump" + start;
                tts.speak(chunk, first ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, utteranceId);
                lastId = utteranceId;
                first = false;
                start = end;
            }
            lastUtteranceId = lastId;
            speaking = true;
            tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                @Override
                public void onStart(String utteranceId) {
                }

                @Override
                public void onDone(String utteranceId) {
                    if (utteranceId != null && utteranceId.equals(lastUtteranceId)) speaking = false;
                }

                @Override
                public void onError(String utteranceId) {
                    if (utteranceId != null && utteranceId.equals(lastUtteranceId)) speaking = false;
                }
            });
        } catch (Throwable t) {
            speaking = false;
            Ui.toast(a, "TTS engine could not be initialized");
        }
    }

    public static void stopSpeaking() {
        speaking = false;
        if (tts != null) {
            try {
                tts.stop();
            } catch (Throwable ignored) {
            }
        }
    }

    // ---- save page / print / shortcuts --------------------------------------------------
    public static void savePage(MainActivity a, BrowserTab tab) {
        if (tab == null || tab.isHome()) {
            Ui.toast(a, "It cannot work on this site.");
            return;
        }
        tab.evaluate(Js.EXTRACT_SOURCE, value -> {
            String html = unquote(value);
            if (html == null || html.isEmpty()) {
                Ui.toast(a, "Operation failed");
                return;
            }
            try {
                File dir = new File(a.getFilesDir(), "saved");
                if (!dir.exists()) dir.mkdirs();
                String name = (tab.title == null || tab.title.trim().isEmpty() ? "page" : tab.title.trim());
                name = name.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", " ").trim();
                if (name.length() > 60) name = name.substring(0, 60);
                name = name + "-" + (System.currentTimeMillis() / 1000) + ".html";
                File f = new File(dir, name);
                String base = "<base href=\"" + tab.currentUrl() + "\">";
                String out = html.contains("<head>") ? html.replaceFirst("<head>", "<head>" + base) : base + html;
                try (FileOutputStream fo = new FileOutputStream(f)) {
                    fo.write(out.getBytes(StandardCharsets.UTF_8));
                }
                Ui.toast(a, "Webpage has been saved to: Bookmarks > Saved pages");
            } catch (Throwable t) {
                Ui.toast(a, "Operation failed");
            }
        });
    }

    public static void printPdf(MainActivity a, BrowserTab tab) {
        if (tab == null || tab.web == null) return;
        try {
            PrintManager pm = (PrintManager) a.getSystemService(Context.PRINT_SERVICE);
            if (pm == null) return;
            String name = tab.title == null || tab.title.isEmpty() ? "Jump" : tab.title;
            pm.print(name, tab.web.createPrintDocumentAdapter(name), new PrintAttributes.Builder().build());
        } catch (Throwable t) {
            Ui.toast(a, "Operation failed");
        }
    }

    public static void addToHomeScreen(MainActivity a, BrowserTab tab) {
        if (tab == null || tab.isHome()) {
            Ui.toast(a, "It can only work with \"http\" or \"https\" URLs.");
            return;
        }
        try {
            ShortcutManager sm = (ShortcutManager) a.getSystemService(Context.SHORTCUT_SERVICE);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                Ui.toast(a, "Permission denied. Please go to settings and turn on \"Create home screen shortcuts\" permission for this app.");
                return;
            }
            String title = tab.title == null || tab.title.isEmpty() ? Urls.displayUrl(tab.currentUrl()) : tab.title;
            ShortcutInfo info = new ShortcutInfo.Builder(a, "jump_" + Math.abs(tab.currentUrl().hashCode()))
                    .setShortLabel(title.length() > 24 ? title.substring(0, 24) : title)
                    .setLongLabel(title)
                    .setIcon(Icon.createWithResource(a, R.mipmap.ic_launcher))
                    .setIntent(new Intent(a, MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse(tab.currentUrl())))
                    .build();
            sm.requestPinShortcut(info, null);
        } catch (Throwable t) {
            Ui.toast(a, "Operation failed");
        }
    }

    // ---- find / UA / text size / orientation / clear data -------------------------------
    public static void textSizeDialog(MainActivity a) {
        String[] items = {"70%", "85%", "100%", "115%", "130%"};
        int[] vals = {70, 85, 100, 115, 130};
        int current = Prefs.get(a).textSize();
        int checked = 2;
        for (int i = 0; i < vals.length; i++) if (vals[i] == current) checked = i;
        Dialogs.build(a).title("Text size").items(items, checked, idx -> {
            Prefs.get(a).setTextSize(vals[idx]);
            for (BrowserTab t : a.allTabs()) t.setTextZoom();
        }).show();
    }

    public static void uaDialog(MainActivity a) {
        int cur = Prefs.get(a).uaChoice();
        Dialogs.build(a).title("User-agent").items(Ua.NAMES, cur, idx -> {
            if (idx == 2) {
                Dialogs.build(a).title("Custom user-agent").input("User-agent", Ua.preset(a, 2), false, text -> {
                    if (text == null || text.trim().isEmpty()) {
                        Ui.toast(a, "The user-agent can not be empty");
                        return;
                    }
                    Prefs.get(a).setUaChoice(2);
                    Prefs.get(a).setUaString(text.trim());
                    BrowserTab t = a.currentTab();
                    if (t != null) {
                        t.applyPageSettings();
                        t.reload();
                    }
                }).positive("Save", null).negative("Cancel", null).show();
            } else {
                Prefs.get(a).setUaChoice(idx);
                BrowserTab t = a.currentTab();
                if (t != null) {
                    t.applyPageSettings();
                    t.reload();
                }
            }
        }).show();
    }

    public static void orientationDialog(MainActivity a) {
        String[] items = {"System", "Auto", "Portrait", "Landscape"};
        Dialogs.build(a).title("Orientation").items(items, Prefs.get(a).orientation(), idx -> {
            Prefs.get(a).setOrientation(idx);
            applyOrientation(a, idx);
        }).show();
    }

    public static void applyOrientation(Activity a, int idx) {
        switch (idx) {
            case 0:
                a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
                break;
            case 2:
                a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
                break;
            case 3:
                a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
                break;
            default:
                a.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
                break;
        }
    }

    public static void clearDataDialog(MainActivity a) {
        String[] items = {"Cache", "Form data", "History", "Web storage", "Cookies (Login status)", "App cache"};
        Dialogs.build(a).title("Clear data").checks(items, Prefs.get(a).clearDataMask(), mask -> {
            Prefs.get(a).setClearDataMask((int) mask);
            applyClearData(a, (int) mask);
        }).positive("Clear", null).negative("Cancel", null).show();
    }

    public static void applyClearData(MainActivity a, int mask) {
        applyClearData(a, mask, true);
    }

    /** Clears the selected browsing data (1 cache, 2 form data, 4 history, 8 web storage, 16 cookies, 32 app cache). */
    public static void applyClearData(MainActivity a, int mask, boolean feedback) {
        if (a == null || mask == 0) return;
        for (BrowserTab t : a.allTabs()) {
            try {
                if (t.web == null) continue;
                if ((mask & 1) != 0) t.web.clearCache(true);
                if ((mask & 2) != 0) t.web.clearFormData();
            } catch (Throwable ignored) {
            }
        }
        try {
            if ((mask & 2) != 0) android.webkit.WebViewDatabase.getInstance(a).clearFormData();
            if ((mask & 8) != 0) {
                android.webkit.WebStorage.getInstance().deleteAllData();
                android.webkit.WebViewDatabase db = android.webkit.WebViewDatabase.getInstance(a);
                if (db != null) db.clearFormData();
            }
        } catch (Throwable ignored) {
        }
        if ((mask & 4) != 0) Data.get(a).clearHistory();
        if ((mask & 16) != 0) {
            Cookies.clearAll();
            try {
                CookieManager.getInstance().removeAllCookies(null);
            } catch (Throwable ignored) {
            }
        }
        if ((mask & 32) != 0) {
            try {
                File c = a.getCacheDir();
                deleteRecursive(c);
            } catch (Throwable ignored) {
            }
        }
        if (feedback) {
            Ui.toast(a, "Data cleared");
            a.refreshInternal("history");
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }

    // ---- view source / translate --------------------------------------------------------
    public static void viewSource(MainActivity a, BrowserTab tab) {
        if (tab == null || !tab.isHttpPage()) {
            Ui.toast(a, "It can only work with \"http\" or \"https\" URLs.");
            return;
        }
        final String url = tab.currentUrl();
        final String ua = Ua.forTab(a, url, tab.desktop);
        final String cookie = Cookies.cookiesFor(url);
        POOL.execute(() -> {
            String html = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(12000);
                c.setReadTimeout(12000);
                c.setRequestProperty("User-Agent", ua);
                if (cookie != null && !cookie.isEmpty()) c.setRequestProperty("Cookie", cookie);
                c.setInstanceFollowRedirects(true);
                if (c.getResponseCode() >= 200 && c.getResponseCode() < 400) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                        String l;
                        while ((l = r.readLine()) != null) sb.append(l).append('\n');
                    }
                    html = sb.toString();
                }
                c.disconnect();
            } catch (Throwable ignored) {
            }
            final String result = html;
            a.ui.post(() -> {
                if (result == null) {
                    Ui.toast(a, "Operation failed");
                    return;
                }
                String id = "src" + System.currentTimeMillis();
                InternalPages.putSource(id, result);
                openInternal(a, tab, "jump://source?id=" + id);
            });
        });
    }

    private static final String[] TRANS_LANGS = {"English", "Bengali", "Chinese (Simplified)", "Hindi", "Spanish", "Arabic", "French", "Japanese", "Russian", "Portuguese", "Indonesian", "German"};
    private static final String[] TRANS_CODES = {"en", "bn", "zh-CN", "hi", "es", "ar", "fr", "ja", "ru", "pt", "id", "de"};

    private static int defaultTargetIndex() {
        String lang = Locale.getDefault().getLanguage();
        for (int i = 0; i < TRANS_CODES.length; i++) if (TRANS_CODES[i].equals(lang)) return i == 0 ? 4 : 0;
        return 0;
    }

    public static void translateDialog(MainActivity a, BrowserTab tab) {
        if (tab == null || !tab.isHttpPage()) {
            Ui.toast(a, "It cannot work on this site.");
            return;
        }
        int target = Prefs.get(a).getInt("translate_target", defaultTargetIndex());
        if (target < 0 || target >= TRANS_CODES.length) target = 0;
        Dialogs.build(a).title("Translate web page").items(TRANS_LANGS, target, idx -> {
            Prefs.get(a).putInt("translate_target", idx);
            translate(a, tab, TRANS_CODES[idx]);
        }).show();
    }

    private static final String COLLECT_TEXT_JS =
            "(function(){try{var walk=document.createTreeWalker(document.body,NodeFilter.SHOW_TEXT,null);var out=[],nodes=[];var n;var skip={SCRIPT:1,STYLE:1,NOSCRIPT:1,TEXTAREA:1,CODE:1,PRE:1};" +
                    "while(n=walk.nextNode()){var p=n.parentNode;if(!p||skip[p.nodeName])continue;var t=n.nodeValue;if(!t)continue;var s=t.replace(/\\s+/g,' ').trim();if(s.length<2)continue;if(!p.offsetParent&&p.nodeName!=='BODY'&&getComputedStyle(p).display==='none')continue;out.push(s);nodes.push(n);}" +
                    "window.__jumpTransNodes=nodes;window.__jumpPost({action:701,count:out.length,text:out.join('\\n')});}catch(e){window.__jumpPost({action:350,ok:false,msg:'Translation failed. Please try again later.'});}})();";

    public static void translate(MainActivity a, BrowserTab tab, String targetLang) {
        tab.evaluate(COLLECT_TEXT_JS, null);
    }

    /** Bridge action 701: text collected from the page; translate it and write it back. */
    public static void onTranslateText(MainActivity a, BrowserTab tab, JSONObject o) {
        final String text = o.optString("text", "");
        final int count = o.optInt("count", 0);
        if (text.isEmpty() || count == 0) {
            Ui.toast(a, "It cannot work on this site.");
            return;
        }
        int ti = Prefs.get(a).getInt("translate_target", defaultTargetIndex());
        if (ti < 0 || ti >= TRANS_CODES.length) ti = 0;
        final String tl = TRANS_CODES[ti];
        final String sl = Locale.getDefault().getLanguage();
        POOL.execute(() -> {
            List<String> translated = new ArrayList<>();
            boolean ok = true;
            try {
                String[] chunks = splitChunks(text, 3500);
                for (String chunk : chunks) {
                    String r = fetchTranslation(chunk, sl, tl);
                    if (r == null) {
                        ok = false;
                        break;
                    }
                    translated.add(r);
                }
            } catch (Throwable t) {
                ok = false;
            }
            final boolean success = ok;
            final String joined = TextUtils.join("\n", translated);
            a.ui.post(() -> {
                if (!success) {
                    Ui.toast(a, "Translation failed. Please try again later.");
                    return;
                }
                tab.evaluate("(function(lines){try{var nodes=window.__jumpTransNodes||[];for(var i=0;i<nodes.length&&i<lines.length;i++){var t=nodes[i].nodeValue||'';var lead=(t.match(/^\\s*/)||[''])[0];var trail=(t.match(/\\s*$/)||[''])[0];nodes[i].nodeValue=lead+lines[i]+trail;}}catch(e){}})(" + jsonStringArray(joined) + ");", null);
            });
        });
    }

    private static String[] splitChunks(String text, int max) {
        List<String> out = new ArrayList<>();
        String[] lines = text.split("\n", -1);
        StringBuilder cur = new StringBuilder();
        for (String line : lines) {
            if (cur.length() + line.length() + 1 > max && cur.length() > 0) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append('\n');
            cur.append(line);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out.toArray(new String[0]);
    }

    private static String fetchTranslation(String text, String sl, String tl) {
        try {
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=" + URLEncoder.encode(sl, "UTF-8")
                    + "&tl=" + URLEncoder.encode(tl, "UTF-8") + "&q=" + URLEncoder.encode(text, "UTF-8");
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");
            if (c.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l);
            }
            c.disconnect();
            JSONArray root = new JSONArray(sb.toString());
            JSONArray segs = root.optJSONArray(0);
            if (segs == null) return null;
            StringBuilder translated = new StringBuilder();
            for (int i = 0; i < segs.length(); i++) {
                JSONArray s = segs.optJSONArray(i);
                if (s != null) translated.append(s.optString(0));
            }
            return translated.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    private static String jsonStringArray(String lines) {
        String[] arr = lines.split("\n", -1);
        JSONArray a = new JSONArray();
        for (String s : arr) a.put(s);
        return a.toString();
    }

    // ---- resource sniffer / mark as ad / AI / report ------------------------------------
    public static void sniff(MainActivity a, BrowserTab tab) {
        if (tab == null || !tab.isHttpPage()) {
            Ui.toast(a, "This site does not support resource sniffing");
            return;
        }
        tab.evaluate(Js.SNIFF, null);
    }

    private static final String MARK_AD_JS =
            "(function(){if(window.__jumpMarkHandler){document.removeEventListener('click',window.__jumpMarkHandler,true);}" +
                    "function path(el){var parts=[];while(el&&el.nodeType===1&&parts.length<5){var s=el.tagName.toLowerCase();if(el.id){s+='#'+el.id;parts.unshift(s);break;}var cls=(el.getAttribute('class')||'').trim().split(/\\s+/).filter(Boolean);if(cls.length)s+='.'+cls[0];var p=el.parentNode;if(p){var same=0;for(var i=0;i<p.children.length;i++){if(p.children[i].tagName===el.tagName)same++;if(p.children[i]===el)break;}if(same>1)s+=':nth-of-type('+same+')';}parts.unshift(s);el=p;}return parts.join(' > ');}" +
                    "window.__jumpMarkHandler=function(e){e.preventDefault();e.stopPropagation();var el=e.target;if(!el||!el.tagName)return;document.removeEventListener('click',window.__jumpMarkHandler,true);window.__jumpMarkHandler=null;window.__jumpPost({action:302,selector:path(el),tag:el.tagName});};" +
                    "document.addEventListener('click',window.__jumpMarkHandler,true);})();";

    public static void markAsAd(MainActivity a, BrowserTab tab) {
        if (tab == null || !tab.isHttpPage()) {
            Ui.toast(a, "It cannot work on this site.");
            return;
        }
        a.memoMode = true;
        Ui.toast(a, "Please click on the ad area to mark it");
        tab.evaluate(MARK_AD_JS, null);
    }

    public static void onMarkAdResult(MainActivity a, BrowserTab tab, JSONObject o) {
        a.memoMode = false;
        String selector = o.optString("selector", "");
        if (selector.isEmpty()) return;
        String site = Urls.siteKey(tab.currentUrl());
        String rule = site + "##" + selector;
        String err = AdBlock.get(a).addRule(rule);
        if (err == null) {
            tab.evaluate("(function(){try{document.querySelectorAll(" + HomePage.jsString(selector) + ").forEach(function(e){e.style.setProperty('display','none','important')});}catch(e){}})();", null);
        } else {
            Ui.toast(a, err);
        }
    }

    public static void aiDialog(MainActivity a) {
        Dialogs.build(a).title("AI").message("Send a prompt to an AI assistant in a new tab.").input("Ask anything…", "", true, text -> {
            if (text == null || text.trim().isEmpty()) return;
            String q = text.trim();
            try {
                String enc = URLEncoder.encode(q, "UTF-8");
                String[] providers = {"ChatGPT", "DeepSeek", "Perplexity", "Claude", "Grok", "Gemini"};
                String[] urls = {"https://chatgpt.com/?q=" + enc, "https://chat.deepseek.com/?q=" + enc,
                        "https://www.perplexity.ai/search?q=" + enc, "https://claude.ai/new?q=" + enc,
                        "https://grok.com/?q=" + enc, "https://gemini.google.com/app"};
                Dialogs.build(a).title("AI service provider").items(providers, 0, idx -> a.newTab(urls[idx], a.inIncognito, true)).show();
            } catch (Throwable ignored) {
            }
        }).positive("Continue", null).negative("Cancel", null).show();
    }

    public static void customizeMenuDialog(MainActivity a) {
        final List<Integer> displayed = Prefs.get(a).displayedMenus();
        final int[] all = MenuActions.ALL_IDS;
        String[] names = new String[all.length];
        long mask = 0;
        List<Integer> hidden = Prefs.get(a).hiddenMenus();
        for (int i = 0; i < all.length; i++) {
            MenuActions.Item it = MenuActions.item(a, all[i], a.menuState());
            names[i] = it.label;
            boolean visible = displayed.contains(all[i]) && !hidden.contains(all[i]);
            if (visible) mask |= (1L << i);
        }
        final long finalMask = mask;
        Dialogs.build(a).title("Customize menu").message("Select the actions shown in the main menu.").checks(names, finalMask, m -> {
            List<Integer> newDisplayed = new ArrayList<>();
            for (int id : displayed) {
                int idx = -1;
                for (int i = 0; i < all.length; i++) if (all[i] == id) idx = i;
                if (idx >= 0 && (m & (1L << idx)) != 0 && !newDisplayed.contains(id)) newDisplayed.add(id);
            }
            for (int i = 0; i < all.length; i++) {
                if ((m & (1L << i)) != 0 && !newDisplayed.contains(all[i])) newDisplayed.add(all[i]);
            }
            Prefs.get(a).setDisplayedMenus(newDisplayed);
        }).positive("OK", null).negative("Cancel", null).show();
    }

    public static void toggleGameMode(MainActivity a) {
        a.gameMode = !a.gameMode;
        if (a.gameMode) {
            a.layoutChrome();
            a.hideSystemBars();
            if (a.tabPanel != null && a.tabPanel.isShowing()) a.tabPanel.dismiss();
            Ui.toast(a, "Game mode is on, press the back key twice to exit game mode");
        } else {
            a.layoutChrome();
            a.restoreSystemBars();
            Ui.applySystemBarIcons(a);
        }
    }

    // ---- downloads ----------------------------------------------------------------------
    private static Data.DownloadItem findDownload(MainActivity a, long id) {
        for (Data.DownloadItem it : Data.get(a).downloads()) if (it.id == id) return it;
        return null;
    }

    private static void showNewDownloadDialog(MainActivity a, BrowserTab tab) {
        Dialogs.build(a).title("New download").input("https://", "https://", false, text -> {
            String u = text == null ? "" : text.trim();
            if (!Urls.isHttp(u)) {
                Ui.toast(a, "Enter a valid http or https URL");
                return;
            }
            Downloader.get(a).start(u, Ua.forTab(a, u, false), null, null, tab == null ? null : tab.currentUrl());
        }).positive("Download", null).negative("Cancel", null).show();
    }

    private static void confirmDeleteDownloads(MainActivity a, List<Data.DownloadItem> targets) {
        if (targets == null || targets.isEmpty()) return;
        boolean single = targets.size() == 1;
        Data.DownloadItem first = targets.get(0);
        boolean active = first.status == 0 || first.status == 1 || first.status == 4;
        String title, message, positive, negative;
        if (single) {
            String name = first.title == null || first.title.isEmpty() ? Urls.fileNameFromUrl(first.url) : first.title;
            if (active) {
                title = "Cancel download";
                message = "Stop this download and delete the partial file?\n\n" + name;
                positive = "Cancel download";
                negative = "Keep";
            } else {
                title = "Delete download";
                message = "Delete this download and its downloaded file?\n\n" + name;
                positive = "Delete";
                negative = "Cancel";
            }
        } else {
            title = "Delete downloads";
            message = "Delete " + targets.size() + " downloads and their downloaded files?";
            positive = "Delete";
            negative = "Cancel";
        }
        Dialogs.build(a).title(title).message(message).negative(negative, null)
                .positive(positive, () -> Downloader.get(a).deleteAll(targets, true)).show();
    }

    private static void shareDownload(MainActivity a, Data.DownloadItem item) {
        if (item.path == null || item.path.isEmpty()) {
            Ui.toast(a, "The file does not exist");
            return;
        }
        File f = new File(item.path);
        if (!f.exists()) {
            Ui.toast(a, "The file does not exist");
            return;
        }
        try {
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".provider", f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(item.mime == null || item.mime.isEmpty() ? Urls.guessMime(item.path) : item.mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(i, "Share"));
        } catch (Throwable t) {
            Ui.toast(a, "Unable to share this file");
        }
    }

    public static void handleDownloadRequest(MainActivity a, BrowserTab tab, String url, String ua, String cd, String mime) {
        if (url == null) return;
        if (url.startsWith("blob:")) {
            String name = "download";
            String js = "(function(){try{fetch(" + HomePage.jsString(url) + ").then(function(r){return r.blob()}).then(function(b){var fr=new FileReader();fr.onload=function(){var s=fr.result;var i=s.indexOf(',');window.jump.postMessage(__JUMP_SECRET__,JSON.stringify({action:501,name:" + HomePage.jsString(name) + ",mime:b.type||'application/octet-stream',b64:s.substring(i+1)}));};fr.readAsDataURL(b);}).catch(function(){window.__jumpPost({action:350,ok:false,msg:'Blob download failed'});});}catch(e){}})();";
            tab.evaluate(js, null);
            return;
        }
        if (url.startsWith("data:")) {
            try {
                int comma = url.indexOf(',');
                String meta = url.substring(5, comma);
                String data = url.substring(comma + 1);
                String m = meta.contains(";") ? meta.substring(0, meta.indexOf(';')) : meta;
                if (meta.contains("base64")) saveBase64Download(a, "download", m.isEmpty() ? "application/octet-stream" : m, data);
                else saveBase64Download(a, "download", m.isEmpty() ? "application/octet-stream" : m, Base64.encodeToString(Uri.decode(data).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
            } catch (Throwable ignored) {
            }
            return;
        }
        if (!Urls.isHttp(url)) {
            Ui.toast(a, "It can be downloaded only from \"http\" or \"https\" URLs.");
            return;
        }
        String name = Downloader.guessName(cd, url, mime);
        Dialogs.build(a).title("Download").message("Would you like to download this file?\n\n" + name)
                .negative("Cancel", null).positive("Download", () -> Downloader.get(a).start(url, ua, cd, mime, tab == null ? null : tab.currentUrl())).show();
    }

    public static void saveBase64Download(MainActivity a, String name, String mime, String b64) {
        try {
            byte[] data = Base64.decode(b64, Base64.DEFAULT);
            File saved = null;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                v.put(MediaStore.Downloads.MIME_TYPE, mime);
                v.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = a.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri != null) {
                    try (OutputStream os = a.getContentResolver().openOutputStream(uri)) {
                        if (os != null) os.write(data);
                    }
                    v.clear();
                    v.put(MediaStore.Downloads.IS_PENDING, 0);
                    a.getContentResolver().update(uri, v, null, null);
                    saved = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name);
                }
            }
            if (saved == null) {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists()) dir.mkdirs();
                saved = new File(dir, name);
                try (FileOutputStream fo = new FileOutputStream(saved)) {
                    fo.write(data);
                }
            }
            long id = Data.get(a).addDownload("", saved.getAbsolutePath(), name, mime);
            Data.get(a).updateDownload(id, saved.getAbsolutePath(), name, mime, data.length, data.length, 2);
            a.onDownloadsChanged();
        } catch (Throwable t) {
            Ui.toast(a, "Download failed");
        }
    }

    public static void copyImageFromBase64(MainActivity a, String b64) {
        try {
            byte[] data = Base64.decode(b64, Base64.DEFAULT);
            File f = new File(a.getCacheDir(), "copied_image.png");
            try (FileOutputStream fo = new FileOutputStream(f)) {
                fo.write(data);
            }
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".provider", f);
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newUri(a.getContentResolver(), "image", uri));
            }
            Ui.toast(a, "Image copied successfully");
        } catch (Throwable t) {
            Ui.toast(a, "Operation failed");
        }
    }

    // ---- internal page bridge actions ---------------------------------------------------
    public static void onInternalAction(MainActivity a, BrowserTab tab, int action, JSONObject o) {
        String kind = o.optString("kind", "");
        long id = o.optLong("id", 0);
        if (action == 203) {
            switch (kind) {
                case "delete-bookmark": {
                    Data.get(a).deleteBookmark(id);
                    if (InternalPages.isPageUrl(tab.url, "bookmarks")) tab.reload();
                    if (tab.isHome()) tab.reload();
                    return;
                }
                case "delete-history": {
                    Data.get(a).deleteHistory(id);
                    if (InternalPages.isPageUrl(tab.url, "history")) tab.reload();
                    return;
                }
                case "clear-history": {
                    Dialogs.confirm(a, "Clear history", "Are you sure you want to clear browsing history?", "Clear", () -> {
                        Data.get(a).clearHistory();
                        if (InternalPages.isPageUrl(tab.url, "history")) tab.reload();
                    });
                    return;
                }
                case "new-download": {
                    showNewDownloadDialog(a, tab);
                    return;
                }
                case "redownload-download": {
                    Data.DownloadItem target = findDownload(a, id);
                    if (target == null) return;
                    if (target.url == null || !Urls.isHttp(target.url)) {
                        Ui.toast(a, "Cannot re-download this file");
                        return;
                    }
                    Downloader.get(a).start(target.url, Ua.forTab(a, target.url, false), null, target.mime, tab == null ? null : tab.currentUrl());
                    return;
                }
                case "copy-download-link": {
                    Data.DownloadItem target = findDownload(a, id);
                    if (target == null || target.url == null || target.url.isEmpty()) {
                        Ui.toast(a, "No link available");
                        return;
                    }
                    ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("link", target.url));
                    Ui.toast(a, "Link copied");
                    return;
                }
                case "share-download": {
                    Data.DownloadItem target = findDownload(a, id);
                    if (target == null) return;
                    shareDownload(a, target);
                    return;
                }
                case "delete-download": {
                    Data.DownloadItem target = findDownload(a, id);
                    if (target == null) {
                        Data.get(a).deleteDownload(id);
                        a.onDownloadsChanged();
                        return;
                    }
                    List<Data.DownloadItem> one = new ArrayList<>();
                    one.add(target);
                    confirmDeleteDownloads(a, one);
                    return;
                }
                case "delete-downloads": {
                    List<Data.DownloadItem> all = Data.get(a).downloads();
                    List<Data.DownloadItem> targets = new ArrayList<>();
                    String csv = o.optString("ids", "");
                    if (!csv.isEmpty()) {
                        for (String part : csv.split(",")) {
                            try {
                                long wanted = Long.parseLong(part.trim());
                                for (Data.DownloadItem it : all) if (it.id == wanted) {
                                    targets.add(it);
                                    break;
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    confirmDeleteDownloads(a, targets);
                    return;
                }
                case "clear-downloads": {
                    confirmDeleteDownloads(a, Data.get(a).downloads());
                    return;
                }
                case "delete-saved": {
                    String name = o.optString("name", "");
                    if (name.matches("[A-Za-z0-9._ -]+")) {
                        File f = new File(new File(a.getFilesDir(), "saved"), name);
                        if (f.exists()) f.delete();
                    }
                    if (InternalPages.isPageUrl(tab.url, "saved")) tab.reload();
                    return;
                }
                case "addon-add-repo": {
                    Dialogs.build(a).title("Add repository").input("GitHub repo or repo.json URL", "", false, text -> {
                        String url = text == null ? "" : text.trim();
                        if (url.isEmpty()) {
                            Ui.toast(a, "Repository URL is empty");
                            return;
                        }
                        AddonManager.get(a).addRepo(url, (ok, msg) -> Ui.toast(a, msg));
                    }).positive("Add", null).negative("Cancel", null).show();
                    return;
                }
                case "addon-refresh": {
                    AddonManager mgr = AddonManager.get(a);
                    mgr.reconcileServices();
                    mgr.refreshRepos((ok, msg) -> Ui.toast(a, msg));
                    return;
                }
                case "addon-remove-repo": {
                    String url = o.optString("url", "");
                    if (url.isEmpty()) return;
                    Dialogs.confirm(a, "Remove repository", "Remove " + url + "?", "Remove", () -> {
                        AddonManager.get(a).removeRepo(url);
                        Ui.toast(a, "Repository removed");
                    });
                    return;
                }
                case "addon-install": {
                    String repo = o.optString("repo", "");
                    String addonId = o.optString("id", "");
                    if (repo.isEmpty() || addonId.isEmpty()) return;
                    AddonManager.get(a).installFromRepo(repo, addonId, (ok, msg) -> Ui.toast(a, msg));
                    return;
                }
                case "addon-toggle": {
                    String addonId = o.optString("id", "");
                    boolean enabled = o.optBoolean("enabled", false) || o.optInt("enabled", 0) != 0;
                    if (addonId.isEmpty()) return;
                    AddonManager.get(a).setEnabled(addonId, enabled);
                    Ui.toast(a, enabled ? "Enabled" : "Disabled");
                    return;
                }
                case "addon-uninstall": {
                    String addonId = o.optString("id", "");
                    Data.Addon addon = AddonManager.get(a).addon(addonId);
                    if (addon == null) return;
                    Dialogs.confirm(a, "Uninstall add-on", "Uninstall " + addon.name + "?", "Uninstall", () -> {
                        AddonManager.get(a).uninstall(addonId, (ok, msg) -> Ui.toast(a, msg));
                    });
                    return;
                }
                case "addon-copy": {
                    String addonId = o.optString("id", "");
                    String field = o.optString("field", "");
                    String state = AddonManager.get(a).serviceState(addonId);
                    try {
                        JSONObject so = new JSONObject(state == null || state.isEmpty() ? "{}" : state);
                        String value = so.optString(field, "");
                        if (value.isEmpty()) {
                            Ui.toast(a, "Not available");
                            return;
                        }
                        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(field, value));
                        Ui.toast(a, "Copied");
                    } catch (Throwable t) {
                        Ui.toast(a, "Not available");
                    }
                    return;
                }
                case "add-bookmark":
                    showBookmarkDialog(a, tab, null, false);
                    return;
                case "add-favorite":
                    showBookmarkDialog(a, tab, null, true);
                    return;
                default:
                    return;
            }
        }
        if (action == 202 && "bookmark".equals(kind)) {
            Data.Bookmark b = Data.get(a).findBookmarkById(id);
            if (b != null) showBookmarkDialog(a, tab, b, b.fav);
        }
    }

    static String unquote(String jsonValue) {
        if (jsonValue == null || jsonValue.equals("null")) return null;
        try {
            Object o = new JSONTokener(jsonValue).nextValue();
            return o instanceof String ? (String) o : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
