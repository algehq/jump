package dev.alge.jump;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Preferences. Key names and defaults follow the reference browser's own preference store
 * (recovered from its compiled preference class) so behaviour matches value for value.
 */
public final class Prefs {
    private static final String FILE = "jump_prefs";
    private static Prefs sInstance;
    private final SharedPreferences sp;

    private Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static synchronized Prefs get(Context c) {
        if (sInstance == null) sInstance = new Prefs(c);
        return sInstance;
    }

    public SharedPreferences raw() {
        return sp;
    }

    public boolean has(String key) {
        return sp.contains(key);
    }

    public int getInt(String key, int def) {
        return sp.getInt(key, def);
    }

    public void putInt(String key, int v) {
        sp.edit().putInt(key, v).apply();
    }

    public long getLong(String key, long def) {
        return sp.getLong(key, def);
    }

    public void putLong(String key, long v) {
        sp.edit().putLong(key, v).apply();
    }

    public boolean getBool(String key, boolean def) {
        return sp.getBoolean(key, def);
    }

    public void putBool(String key, boolean v) {
        sp.edit().putBoolean(key, v).apply();
    }

    public String getString(String key, String def) {
        return sp.getString(key, def);
    }

    public void putString(String key, String v) {
        sp.edit().putString(key, v).apply();
    }

    public void remove(String key) {
        sp.edit().remove(key).apply();
    }

    // ---- Search -------------------------------------------------------------------------
    /** Selected search engine id. Negative ids are built in; positive ids are custom engines. */
    public int searchEngine() {
        return getInt("search2", -1);
    }

    public void setSearchEngine(int id) {
        putInt("search2", id);
    }

    public String searchUrl() {
        return getString("searchurl", "https://www.google.com/search?q=");
    }

    public void setSearchUrl(String url) {
        putString("searchurl", url);
    }

    public int keyBack() { return getInt("keyback", 2); }
    public void setKeyBack(int v) { putInt("keyback", v); }
    public int keyForward() { return getInt("keyforward", 3); }
    public void setKeyForward(int v) { putInt("keyforward", v); }
    public int keyHome() { return getInt("keyhome", 4); }
    public void setKeyHome(int v) { putInt("keyhome", v); }
    public int keyTab() { return getInt("keytab", 5); }
    public void setKeyTab(int v) { putInt("keytab", v); }
    public int keyMenu() { return getInt("keymenu", 1); }
    public void setKeyMenu(int v) { putInt("keymenu", v); }

    public int searchSuggestion() {
        return getInt("searchsuggestion", 31);
    }

    public void setSearchSuggestion(int v) {
        putInt("searchsuggestion", v);
    }

    public String searchShortcuts() {
        return getString("searchshortcuts", "");
    }

    public String searchToolbarOrder() {
        return getString("searchtoolbarorder", "");
    }

    public String searchToolbarDisabled() {
        return getString("searchtoolbardisabled", smallScreen() ? "-1,-10" : null);
    }

    public boolean searchToolbar() {
        return getBool("search_toolbar", true);
    }

    public void setSearchToolbar(boolean v) {
        putBool("search_toolbar", v);
    }

    // ---- Home / appearance --------------------------------------------------------------
    public String home() {
        return getString("home", "about:home");
    }

    public void setHome(String v) {
        putString("home", v);
    }

    public boolean smallScreen() {
        return getString("screensize", null) != null || sp.getBoolean("is_small", false);
    }

    /**
     * nightmode2: 0 = follow system, 1 = day, 2 = night (the reference stores follow-system as
     * 2/3 depending on the system state; both collapse to "follow" here).
     */
    public int nightMode() {
        return getInt("nightmode2", 0);
    }

    public void setNightMode(int mode) {
        putInt("nightmode2", mode == 3 ? 0 : mode);
    }

    /** Reference nightcss toggle: allow WebView to force-dark light web content at night. */
    public boolean forceDark() {
        if (has("nightcss")) return getBool("nightcss", true);
        if (has("force_dark")) return getBool("force_dark", true);
        return true;
    }

    public void setForceDark(boolean v) {
        putBool("nightcss", v);
        remove("force_dark");
    }

    public int textSize() {
        int v = getInt("textsize", 100);
        if (v > 5) return v;
        int[] steps = {130, 115, 100, 85, 70};
        int i = Math.max(1, Math.min(5, v));
        return steps[i - 1];
    }

    public void setTextSize(int percent) {
        putInt("textsize", percent);
    }

    public int uaChoice() {
        return getInt("uachoice", 0);
    }

    public void setUaChoice(int v) {
        putInt("uachoice", v);
    }

    public String uaString() {
        return getString("uastring", null);
    }

    public void setUaString(String v) {
        putString("uastring", v);
    }

    public int duachoice() {
        return getInt("duachoice", 0);
    }

    public String duastring() {
        return getString("duastring", null);
    }

    /** 0 Sandwich, 1 Toolbar at top, 2 Toolbar at bottom, 3 Two-row toolbar. */
    public int toolbarMode() {
        return getInt("urlbox", 0);
    }

    public void setToolbarMode(int v) {
        putInt("urlbox", v);
    }

    /** 0 always show, 1 scroll to hide/show, 2 press to hide/show. */
    public int autoHide() {
        return getInt("appui2", 0);
    }

    public void setAutoHide(int v) {
        putInt("appui2", v);
    }

    public boolean tabBar() {
        return getBool("tabbar", false);
    }

    public void setTabBar(boolean v) {
        putBool("tabbar", v);
    }

    public int fullscreenMode() {
        return getInt("fullscreenmode", 0);
    }

    public void setFullscreenMode(int v) {
        putInt("fullscreenmode", v);
    }

    public int orientation() {
        return getInt("screenOrientation", 1);
    }

    public void setOrientation(int v) {
        putInt("screenOrientation", v);
    }

    // ---- Clear data ---------------------------------------------------------------------
    /** Extra bit in the clear-on-exit mask: remove saved tab session on exit. */
    public static final int CLEAR_ON_EXIT_TABS = 64;

    public int clearDataMask() {
        return getInt("cleardata2", 7);
    }

    public void setClearDataMask(int v) {
        putInt("cleardata2", v);
    }

    public int clearOnExit() {
        return getInt("cleardataonexit2", 0);
    }

    public void setClearOnExit(int v) {
        putInt("cleardataonexit2", v);
    }

    public boolean clearTabsOnExit() {
        return (clearOnExit() & CLEAR_ON_EXIT_TABS) != 0;
    }

    // ---- Privacy / web flags ------------------------------------------------------------
    public boolean dnt() {
        return getBool("dnt", false);
    }

    public void setDnt(boolean v) {
        putBool("dnt", v);
    }

    public boolean disableWebRtc() {
        return getBool("webrtc_off", false);
    }

    public void setDisableWebRtc(boolean v) {
        putBool("webrtc_off", v);
    }

    public boolean doNotSell() {
        return getBool("gpc", false);
    }

    public void setDoNotSell(boolean v) {
        putBool("gpc", v);
    }

    public boolean forceZoom() {
        return getBool("forcezoom", false);
    }

    public void setForceZoom(boolean v) {
        putBool("forcezoom", v);
    }

    public boolean autoSniffer() {
        return getBool("autosniffer", false);
    }

    public void setAutoSniffer(boolean v) {
        putBool("autosniffer", v);
    }

    public boolean webDebug() {
        return getBool("webdebug", false);
    }

    public void setWebDebug(boolean v) {
        putBool("webdebug", v);
    }

    public boolean disableCustomTabs() {
        return getBool("no_customtabs", false);
    }

    public void setDisableCustomTabs(boolean v) {
        putBool("no_customtabs", v);
    }

    public boolean skipRedirect() {
        return getBool("skip_redirect", false);
    }

    public void setSkipRedirect(boolean v) {
        putBool("skip_redirect", v);
    }

    public boolean ignoreSsl() {
        return getBool("ignoredsslwarning", false);
    }

    public void setIgnoreSsl(boolean v) {
        putBool("ignoredsslwarning", v);
    }

    // ---- Ad blocking --------------------------------------------------------------------
    public boolean adBlock() {
        return getBool("adblock", true);
    }

    public void setAdBlock(boolean v) {
        putBool("adblock", v);
    }

    public boolean builtinFilters() {
        return getBool("builtin_filters", true);
    }

    public void setBuiltinFilters(boolean v) {
        putBool("builtin_filters", v);
    }

    public int blockedTotal() {
        return getInt("adblockedtimes", 0);
    }

    public void addBlocked(int n) {
        addBlocked(n, 0);
    }

    public long blockedBytesSaved() {
        return getLong("adblockedbytes", 0);
    }

    public void addBlockedBytes(long n) {
        addBlocked(0, n);
    }

    /** Batches blocked-request counters into one preference write. */
    public void addBlocked(int count, long bytes) {
        if (count <= 0 && bytes <= 0) return;
        int total = blockedTotal() + Math.max(0, count);
        long saved = blockedBytesSaved() + Math.max(0, bytes);
        sp.edit().putInt("adblockedtimes", total).putLong("adblockedbytes", saved).apply();
    }

    // ---- Scripts ------------------------------------------------------------------------
    public boolean scriptsEnabled() {
        return getBool("scripts_enabled", true);
    }

    public void setScriptsEnabled(boolean v) {
        putBool("scripts_enabled", v);
    }

    // ---- Reader -------------------------------------------------------------------------
    public int readerTextSize() {
        return getInt("readertextsize", 17);
    }

    public void setReaderTextSize(int v) {
        putInt("readertextsize", v);
    }

    public int readerTheme() {
        return getInt("readerthemecolor", 0);
    }

    public void setReaderTheme(int v) {
        putInt("readerthemecolor", v);
    }

    public boolean readerConfirm() {
        return getBool("reader_confirm", false);
    }

    public void setReaderConfirm(boolean v) {
        putBool("reader_confirm", v);
    }

    public String readerCss() {
        return getString("readercustomcss", null);
    }

    public void setReaderCss(String v) {
        putString("readercustomcss", v);
    }

    public float readAloudSpeed() {
        int v = getInt("readaloudspeed", 100);
        return Math.max(0.25f, Math.min(5.0f, v / 100f));
    }

    public void setReadAloudSpeed(float f) {
        putInt("readaloudspeed", (int) (Math.max(0.25f, Math.min(5.0f, f)) * 100f));
    }

    // ---- Menus --------------------------------------------------------------------------
    private static final int[] DEFAULT_MENU = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20,
            25, 34, 33, 39, 30, 28, 23, 29, 31, 35};

    public List<Integer> displayedMenus() {
        String s = getString("displayedmenus", null);
        List<Integer> out = new ArrayList<>();
        if (s == null) {
            out.addAll(box(DEFAULT_MENU));
            return out;
        }
        if (s.isEmpty()) return out;
        for (String p : s.split(",")) {
            try {
                out.add(Integer.parseInt(p.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    public void setDisplayedMenus(List<Integer> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ids.get(i));
        }
        putString("displayedmenus", sb.toString());
    }

    public List<Integer> hiddenMenus() {
        return parseCsv(getString("hiddenmenus", ""));
    }

    public List<Integer> hiddenCtxMenus() {
        return parseCsv(getString("hiddenctxmenus", ""));
    }

    public void setHiddenCtxMenus(List<Integer> ids) {
        putString("hiddenctxmenus", joinCsv(ids));
    }

    public interface SiteFlag {
        int JS = 1, IMAGES = 2, ADBLOCK = 4, DESKTOP = 8, COOKIES = 16;
    }

    public static String joinCsv(List<Integer> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ids.get(i));
        }
        return sb.toString();
    }

    public static List<Integer> parseCsv(String s) {
        List<Integer> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String p : s.split(",")) {
            try {
                out.add(Integer.parseInt(p.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static List<Integer> box(int[] a) {
        List<Integer> l = new ArrayList<>();
        for (int v : a) l.add(v);
        return l;
    }

    // ---- Home design --------------------------------------------------------------------
    public int homeLogoChoice() {
        return getInt("logochioce", 0);
    }

    public void setHomeLogoChoice(int v) {
        putInt("logochioce", v);
    }

    public String homeLogoText() {
        return getString("logotext", "Jump");
    }

    public void setHomeLogoText(String v) {
        putString("logotext", v);
    }

    public String homeBg() {
        return getString("bghome", null);
    }

    public void setHomeBg(String v) {
        putString("bghome", v);
    }

    public int homeBgColor() {
        return getInt("bghome_color", 0);
    }

    public void setHomeBgColor(int v) {
        putInt("bghome_color", v);
    }

    /** FavoritesDesignInfo packed int, default 1638448. */
    public int favInfo() {
        return getInt("favinfo", 1638448);
    }

    public void setFavInfo(int v) {
        putInt("favinfo", v);
    }

    /** LogoDesignInfo packed int, default 193766400. */
    public int logoInfo() {
        return getInt("logoinfo2", 193766400);
    }

    public void setLogoInfo(int v) {
        putInt("logoinfo2", v);
    }

    /** SearchDesignInfo packed int, default 2490468. */
    public int searchInfo() {
        return getInt("searchinfo", 2490468);
    }

    public void setSearchInfo(int v) {
        putInt("searchinfo", v);
    }

    public boolean showSearchBar() {
        return getBool("show_searchbar", true);
    }

    public void setShowSearchBar(boolean v) {
        putBool("show_searchbar", v);
    }

    public boolean showFavorites() {
        return getBool("show_favorites", true);
    }

    public void setShowFavorites(boolean v) {
        putBool("show_favorites", v);
    }

    // ---- Misc ---------------------------------------------------------------------------
    public boolean incognitoNoticeShown() {
        return getBool("incognito_notice", false);
    }

    public void setIncognitoNoticeShown(boolean v) {
        putBool("incognito_notice", v);
    }

    public boolean exitConfirm() {
        return getBool("exit_confirm", false);
    }

    public void setExitConfirm(boolean v) {
        putBool("exit_confirm", v);
    }

    public boolean savedPasswords() {
        return getBool("save_passwords", true);
    }

    public void setSavedPasswords(boolean v) {
        putBool("save_passwords", v);
    }

    public List<String> neverSavePasswords() {
        List<String> out = new ArrayList<>();
        String s = getString("never_save_passwords", "");
        if (s == null || s.isEmpty()) return out;
        for (String part : s.split(",")) {
            String t = part.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    public void addNeverSavePassword(String site) {
        if (site == null || site.trim().isEmpty()) return;
        String t = site.trim();
        List<String> list = neverSavePasswords();
        if (!list.contains(t)) list.add(t);
        putString("never_save_passwords", joinStringCsv(list));
    }

    public void removeNeverSavePassword(String site) {
        List<String> list = neverSavePasswords();
        list.remove(site);
        putString("never_save_passwords", joinStringCsv(list));
    }

    private static String joinStringCsv(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }

    public void setLanguage(String lang) {
        if (lang == null) remove("language");
        else putString("language", lang);
    }

    public String fontFamily() {
        return getString("uifont", "");
    }
}
