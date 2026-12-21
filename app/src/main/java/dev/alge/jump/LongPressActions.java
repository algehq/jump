package dev.alge.jump;

import java.util.ArrayList;
import java.util.List;

/**
 * Toolbar long-press actions. Action ids match the reference browser's action table and
 * preference values (keyback/keyforward/keyhome/keytab/keymenu). Focus address bar opens the
 * native search/URL overlay; the remaining actions map to browser operations or Features.
 */
public final class LongPressActions {
    private LongPressActions() {
    }

    private static final int[] IDS = {
            0,
            4, 1, 5, 9, 16, 10, 11, 12, 13, 23, 27,
            2, 3, 17, 18,
            14, 15, 19, 20,
            6, 7, 8, 26, 28, 24, 25, 29
    };

    private static final String[] LABELS = {
            "None",
            "Focus address bar", "Reload", "New tab", "Close tab", "Close all tabs",
            "Previous tab", "Next tab", "Go back", "Go forward", "Show tabs panel",
            "Duplicate tab",
            "Scroll to top", "Scroll to bottom", "Page up", "Page down",
            "Find in page", "Translate", "Save page", "View source",
            "Add bookmark", "Open bookmarks", "Open history", "Open settings",
            "Open downloads", "Read aloud", "Reader mode", "Open AI panel"
    };

    public static String[] labels() {
        return LABELS.clone();
    }

    public static int idAt(int index) {
        return IDS[Math.max(0, Math.min(IDS.length - 1, index))];
    }

    public static int indexOf(int id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i] == id) return i;
        return 0;
    }

    public static String labelFor(int id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i] == id) return LABELS[i];
        return LABELS[0];
    }

    public static void run(MainActivity a, int id) {
        if (a == null) return;
        BrowserTab tab = a.currentTab();
        switch (id) {
            case 1:
                if (tab != null) tab.reload();
                break;
            case 2:
                scrollTo(tab, true);
                break;
            case 3:
                scrollTo(tab, false);
                break;
            case 4:
                a.openSearchFromChrome();
                break;
            case 5:
                a.newTab("about:home", a.inIncognito, true);
                break;
            case 6:
                Features.run(a, 7); // Add bookmark dialog
                break;
            case 7:
                Features.run(a, 2); // Bookmarks page
                break;
            case 8:
                Features.run(a, 3); // History page
                break;
            case 9:
                a.closeTab(a.currentIndex());
                break;
            case 10:
                cycleTab(a, -1);
                break;
            case 11:
                cycleTab(a, 1);
                break;
            case 12:
                a.goBackTab();
                break;
            case 13:
                a.goForwardTab();
                break;
            case 14:
                Features.run(a, 11); // Find in page
                break;
            case 15:
                Features.run(a, 14); // Translate
                break;
            case 16:
                a.closeAllTabs();
                break;
            case 17:
                pageScroll(tab, -0.85f);
                break;
            case 18:
                pageScroll(tab, 0.85f);
                break;
            case 19:
                Features.run(a, 12); // Save page
                break;
            case 20:
                Features.run(a, 15); // View source
                break;
            case 23:
                a.showTabPanel();
                break;
            case 24:
                Features.run(a, 33); // Read aloud
                break;
            case 25:
                Features.run(a, 36); // Reader mode
                break;
            case 26:
                Features.run(a, 10); // Open settings
                break;
            case 27:
                duplicateTab(a, tab);
                break;
            case 28:
                Features.run(a, 4); // Open downloads
                break;
            case 29:
                Features.run(a, 39); // Open AI panel
                break;
            default:
                break;
        }
    }

    private static void cycleTab(MainActivity a, int delta) {
        List<BrowserTab> list = new ArrayList<>(a.space());
        int size = list.size();
        if (size < 2) return;
        int idx = a.currentIndex();
        if (idx < 0) idx = 0;
        a.selectTab((idx + delta + size) % size);
    }

    private static void duplicateTab(MainActivity a, BrowserTab tab) {
        if (tab == null) return;
        String url = tab.loaded ? tab.currentUrl() : tab.pendingUrl;
        if (url == null || url.isEmpty()) url = "about:home";
        a.newTab(url, a.inIncognito, true);
    }

    private static void scrollTo(BrowserTab tab, boolean top) {
        if (tab == null || tab.web == null) return;
        String js = top
                ? "(function(){window.scrollTo(0,0);})()"
                : "(function(){window.scrollTo(0,Math.max(document.body?document.body.scrollHeight:0,document.documentElement?document.documentElement.scrollHeight:0));})()";
        try {
            tab.web.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
    }

    private static void pageScroll(BrowserTab tab, float factor) {
        if (tab == null || tab.web == null) return;
        String js = "(function(){window.scrollBy(0,Math.round(window.innerHeight*" + factor + "));})()";
        try {
            tab.web.evaluateJavascript(js, null);
        } catch (Throwable ignored) {
        }
    }
}
