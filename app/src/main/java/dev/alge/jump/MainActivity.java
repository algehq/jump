package dev.alge.jump;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.net.http.SslError;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.PopupWindow;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.SslErrorHandler;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.ComponentActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single browser activity: hosts the chrome (address bar / navigation bar in four toolbar
 * layouts), the per-tab WebViews, the menu sheet, tab panel, native search page, find bar and
 * the JS bridge used by generated pages.
 */
public class MainActivity extends ComponentActivity implements BrowserTab.Host, MenuSheet.Listener,
        TabPanel.Listener, SearchOverlay.Listener, Downloader.Listener {

    // ---- sizes (dp) ---------------------------------------------------------------------
    public static final int BAR_H = 48;
    public static final int ICON = 24;

    // ---- views --------------------------------------------------------------------------
    FrameLayout root;
    FrameLayout webContainer;
    FrameLayout fullscreenContainer;
    LinearLayout topBar, navBar, findBar;
    ProgressBar progressBar;
    ImageView siteIcon, scanIcon, backBtn, fwdBtn, homeBtn, menuBtn, tabIcon, sniffButton;
    TextView titleView, tabCountView, findCount;
    FrameLayout tabBtn;
    EditText findInput;
    View findPrev, findNext, findClose;

    // ---- overlays -----------------------------------------------------------------------
    public MenuSheet menuSheet;
    public TabPanel tabPanel;
    public SearchOverlay searchOverlay;
    View tabPanelSpacer;
    private View splashView;
    private boolean tabsInitialized;
    private PopupWindow titlePopup;
    private int actionMode = -1;

    // ---- state --------------------------------------------------------------------------
    public final List<BrowserTab> normalTabs = new ArrayList<>();
    public final List<BrowserTab> incogTabs = new ArrayList<>();
    public boolean inIncognito = false;
    public boolean fullscreen = false;
    private boolean fullscreenFromSetting = false;
    public boolean gameMode = false;
    public boolean findVisible = false;
    public boolean memoMode = false; // "Mark as ad" pick mode
    int statusBarInset = 0;
    int navInset = 0;
    int imeInset = 0;
    /** Bottom navigation bar height that intercepts taps (0 on gesture navigation). */
    int navBlockInset = 0;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private View customView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int REQ_FILE = 4321;
    private long lastBackPress = 0;
    private boolean destroyed = false;
    private boolean clearedOnExit = false;
    private final Object blockedLock = new Object();
    private int pendingBlocked = 0;
    private boolean blockedFlushScheduled = false;
    private boolean toolbarsHidden = false;
    private float toolbarHideFraction = 0f;
    private ValueAnimator toolbarAnimator;
    private int autoHideAccum = 0;
    private int lastAutoHideMode = -1;
    private boolean customTabMode = false;
    private BrowserTab customTabPrevious;
    private boolean skipSessionSave = false;
    String passwordPromptKey = "";

    private static MainActivity sInstance;

    /** Current activity instance for the authorized browser-control service. */
    public static MainActivity current() {
        return sInstance;
    }

    /** Opens a link in Jump (new foreground tab), never in another browser. */
    public static void openInJump(Activity from, String url) {
        if (from == null || url == null || url.isEmpty()) return;
        try {
            Intent i = new Intent(from, MainActivity.class);
            i.setAction(Intent.ACTION_VIEW);
            i.setData(Uri.parse(url));
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            from.startActivity(i);
        } catch (Throwable t) {
            Ui.toast(from, "Operation failed");
        }
    }

    public final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService io = Executors.newCachedThreadPool();

    private final Runnable flushBlockedRunnable = () -> {
        int n;
        synchronized (blockedLock) {
            n = pendingBlocked;
            pendingBlocked = 0;
            blockedFlushScheduled = false;
        }
        if (n > 0) Prefs.get(this).addBlocked(n, n * 50L * 1024L);
    };

    private void flushBlockedNow() {
        ui.removeCallbacks(flushBlockedRunnable);
        flushBlockedRunnable.run();
    }

    private final OnBackPressedCallback backCallback = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            onBack();
        }
    };

    // ---- lifecycle ----------------------------------------------------------------------
    @Override
    protected void attachBaseContext(Context newBase) {
        // Make WebView colour-scheme queries and resource lookups follow Jump's own
        // day/night setting rather than the system value.
        try {
            android.content.res.Configuration cfg = new android.content.res.Configuration(newBase.getResources().getConfiguration());
            boolean night = Theme.isNight(newBase);
            cfg.uiMode = (cfg.uiMode & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                    | (night ? android.content.res.Configuration.UI_MODE_NIGHT_YES : android.content.res.Configuration.UI_MODE_NIGHT_NO);
            super.attachBaseContext(newBase.createConfigurationContext(cfg));
        } catch (Throwable t) {
            super.attachBaseContext(newBase);
        }
    }

    private int lastAppliedNight = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Theme.applyActivityTheme(this);
        super.onCreate(savedInstanceState);
        sInstance = this;
        Ui.edgeToEdge(this);
        statusBarInset = Ui.statusBarHeight(this);
        navInset = 0;
        buildUi();
        Downloader.get(this).setListener(this);
        Downloader.get(this).registerReceiver();
        getOnBackPressedDispatcher().addCallback(this, backCallback);

        final boolean fresh = savedInstanceState == null;
        final boolean launcherStart = isLauncherStart(getIntent());
        Features.applyOrientation(this, Prefs.get(this).orientation());
        if (Prefs.get(this).fullscreenMode() == 1) {
            fullscreen = true;
            fullscreenFromSetting = true;
        }
        if (!fresh) {
            initializeTabs(savedInstanceState, false);
        }
        applyTheme();
        if (fresh && launcherStart) {
            // Normal app-drawer/launcher start: show the branded splash over the browser.
            splashView = Splash.show(this, root, this::finishFreshLaunch);
        } else if (fresh) {
            // Opened by another app (link, share, search, custom tab): no splash at all.
            // Draw the browser chrome immediately and initialize the tab below it.
            root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (root.getViewTreeObserver().isAlive()) {
                        root.getViewTreeObserver().removeOnPreDrawListener(this);
                    }
                    root.post(() -> {
                        if (destroyed || tabsInitialized) return;
                        initializeTabs(null, true);
                        applyTheme();
                        updateChrome();
                    });
                    return true;
                }
            });
        }
        if (fullscreen) hideSystemBars();
        lastAppliedNight = Theme.isNight(this) ? 1 : 0;
        Downloader.get(this).resumePolling();
        getWindow().getDecorView().post(() -> applyInsets(getWindow().getDecorView().getRootWindowInsets()));
    }

    /** True only for a normal launcher/app-drawer start (not links, shares or explicit starts). */
    private static boolean isLauncherStart(Intent intent) {
        if (intent == null) return false;
        if (!Intent.ACTION_MAIN.equals(intent.getAction())) return false;
        if (intent.getData() != null) return false;
        Set<String> categories = intent.getCategories();
        return categories != null && categories.contains(Intent.CATEGORY_LAUNCHER);
    }

    private void finishFreshLaunch() {
        if (destroyed) return;
        initializeTabs(null, true);
        applyTheme();
        updateChrome();
    }

    /** Restores the bundle/intent/session or opens the homepage for the first tab. */
    private void initializeTabs(Bundle state, boolean fresh) {
        if (destroyed || tabsInitialized) return;
        if (!normalTabs.isEmpty() || !incogTabs.isEmpty()) {
            tabsInitialized = true;
            return;
        }
        if (state != null && state.containsKey("tabs_normal")) {
            restoreFromBundle(state);
        } else {
            boolean handled = handleIntent(getIntent(), fresh);
            if (!handled) {
                if (fresh && restoreLastSessionIfNeeded()) {
                    // restored from last session
                } else {
                    newTab("about:home", false, true);
                }
            }
        }
        tabsInitialized = true;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        PageTransitions.resetBelow(this);
        if (!tabsInitialized) {
            initializeTabs(null, true);
            applyTheme();
            updateChrome();
        }
        handleIntent(intent, true);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putStringArrayList("tabs_normal", urlsOf(normalTabs));
        outState.putStringArrayList("tabs_incog", urlsOf(incogTabs));
        outState.putInt("cur_normal", inIncognito ? 0 : currentIndex());
        outState.putInt("cur_incog", inIncognito ? currentIndex() : 0);
        outState.putBoolean("in_incognito", inIncognito);
    }

    private ArrayList<String> urlsOf(List<BrowserTab> tabs) {
        ArrayList<String> out = new ArrayList<>();
        for (BrowserTab t : tabs) out.add(t.loaded ? t.currentUrl() : (t.pendingUrl != null ? t.pendingUrl : "about:home"));
        return out;
    }

    private void restoreFromBundle(Bundle b) {
        ArrayList<String> normal = b.getStringArrayList("tabs_normal");
        ArrayList<String> incog = b.getStringArrayList("tabs_incog");
        int cn = b.getInt("cur_normal", 0), ci = b.getInt("cur_incog", 0);
        boolean inc = b.getBoolean("in_incognito", false);
        if (normal != null) for (String u : normal) addLazyTab(u == null ? "about:home" : u, false);
        if (incog != null) for (String u : incog) addLazyTab(u == null ? "about:home" : u, true);
        inIncognito = inc && !incogTabs.isEmpty();
        List<BrowserTab> list = inIncognito ? incogTabs : normalTabs;
        if (list.isEmpty()) {
            inIncognito = false;
            newTab("about:home", false, true);
        } else {
            selectTab(Math.max(0, Math.min(list.size() - 1, inIncognito ? ci : cn)));
        }
    }

    private void addLazyTab(String url, boolean incog) {
        BrowserTab t = new BrowserTab(this, incog);
        t.pendingUrl = url;
        t.title = "about:home".equals(url) ? "Homepage" : Urls.displayUrl(url);
        (incog ? incogTabs : normalTabs).add(t);
    }

    @Override
    protected void onResume() {
        super.onResume();
        PageTransitions.resetBelow(this);
        AddonManager.get(this).reconcileServices();
        AddonManager.get(this).startServiceHeartbeat();
        Features.applyOrientation(this, Prefs.get(this).orientation());
        boolean nowNight = Theme.isNight(this);
        if (lastAppliedNight != -1 && lastAppliedNight != (nowNight ? 1 : 0)) {
            // theme changed while away (e.g. Night mode in Settings or system dark mode toggled)
            recreate();
            return;
        }
        lastAppliedNight = nowNight ? 1 : 0;
        boolean wantFullscreen = Prefs.get(this).fullscreenMode() == 1;
        if (wantFullscreen && !fullscreen) {
            fullscreen = true;
            fullscreenFromSetting = true;
            hideSystemBars();
        } else if (!wantFullscreen && fullscreenFromSetting) {
            fullscreen = false;
            fullscreenFromSetting = false;
            restoreSystemBars();
        }
        int ahMode = Prefs.get(this).autoHide();
        if (ahMode != lastAutoHideMode) {
            lastAutoHideMode = ahMode;
            resetToolbarsImmediately();
        }
        if (ahMode == 0) resetToolbarsImmediately();
        applyTheme();
        updateChrome();
        BrowserTab activeTab = currentTab();
        if (activeTab != null) {
            activeTab.applyForceZoom();
            activeTab.applyAutoSniff();
            activeTab.applyPasswordTools();
        }
        if (Prefs.get(this).getBool("home_dirty", false)) {
            Prefs.get(this).putBool("home_dirty", false);
            BrowserTab t = currentTab();
            if (t != null && t.isHome()) t.reload();
        }
        if (menuSheet != null && menuSheet.isShowing()) menuSheet.dismiss();
    }

    @Override
    protected void onPause() {
        super.onPause();
        AddonManager.get(this).stopServiceHeartbeat();
        flushBlockedNow();
        saveSession();
    }

    @Override
    protected void onDestroy() {
        if (!isChangingConfigurations()) runClearOnExit();
        flushBlockedNow();
        destroyed = true;
        saveSession();
        if (splashView != null) {
            splashView.animate().cancel();
            if (root != null && splashView.getParent() == root) root.removeView(splashView);
            splashView = null;
        }
        if (titlePopup != null) {
            try {
                titlePopup.dismiss();
            } catch (Throwable ignored) {
            }
            titlePopup = null;
        }
        Downloader.get(this).setListener(null);
        cancelToolbarAnimator();
        if (searchOverlay != null) searchOverlay.release();
        for (BrowserTab t : normalTabs) t.destroy();
        for (BrowserTab t : incogTabs) t.destroy();
        io.shutdownNow();
        if (sInstance == this) sInstance = null;
        super.onDestroy();
    }

    /** Applies the "Clear data on exit" selection once the browser is really leaving. */
    private void runClearOnExit() {
        if (clearedOnExit) return;
        int mask = Prefs.get(this).clearOnExit();
        if (mask == 0) return;
        clearedOnExit = true;
        Prefs p = Prefs.get(this);
        if ((mask & Prefs.CLEAR_ON_EXIT_TABS) != 0) {
            p.putString("last_session", "");
            p.putInt("last_incognito", 0);
        }
        if ((mask & ~Prefs.CLEAR_ON_EXIT_TABS) != 0) {
            Features.applyClearData(this, mask, false);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Ui.applySystemBarIcons(this);
            applyImmersive();
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Ui.edgeToEdge(this);
        applyTheme();
        ui.postDelayed(() -> {
            applyInsets(getWindow().getDecorView().getRootWindowInsets());
            updateChrome();
        }, 60);
    }

    private void saveSession() {
        if (!tabsInitialized || customTabMode || skipSessionSave) return;
        try {
            Prefs p = Prefs.get(this);
            if (p.clearTabsOnExit()) {
                p.putString("last_session", "");
                p.putInt("last_incognito", 0);
                return;
            }
            List<BrowserTab> list = normalTabs;
            StringBuilder sb = new StringBuilder();
            for (BrowserTab t : list) {
                String u = t.loaded ? t.currentUrl() : t.pendingUrl;
                if (u == null || u.isEmpty() || u.startsWith("about:blank")) continue;
                if (sb.length() > 0) sb.append('\n');
                sb.append(u);
            }
            p.putString("last_session", sb.toString());
            p.putInt("last_incognito", inIncognito ? 1 : 0);
        } catch (Throwable ignored) {
        }
    }

    private boolean restoreLastSessionIfNeeded() {
        Prefs p = Prefs.get(this);
        if (p.clearTabsOnExit()) return false;
        String s = p.getString("last_session", "");
        if (s.trim().isEmpty()) return false;
        restoreSessionUrls(s);
        return true;
    }

    private void restoreSessionUrls(String s) {
        String[] urls = s.split("\n");
        List<String> valid = new ArrayList<>();
        for (String u : urls) if (u != null && !u.trim().isEmpty()) valid.add(u.trim());
        if (valid.isEmpty()) {
            newTab("about:home", false, true);
            return;
        }
        if (Prefs.get(this).incognitoNoticeShown() && Prefs.get(this).getInt("last_incognito", 0) == 1) {
            newTab("about:home", false, true);
            return;
        }
        for (String u : valid) addLazyTab(u, false);
        selectTab(0);
    }

    // ---- intents ------------------------------------------------------------------------
    private boolean handleIntent(Intent intent, boolean fresh) {
        if (intent == null) return false;
        String action = intent.getAction();
        if (Intent.ACTION_VIEW.equals(action)) {
            Uri data = intent.getData();
            if (data == null) return false;
            String url = data.toString();
            if (InternalPages.isPageUrl(url, "addons") || url.startsWith("jump://addons")
                    || url.startsWith("v://addons")) {
                if (normalTabs.isEmpty() && incogTabs.isEmpty()) newTab("about:home", false, true);
                startAddons(this, data);
                return true;
            }
            if (url.startsWith("jump://search")) {
                String q = data.getQueryParameter("q");
                if (q != null) loadOrSearch(q, true);
                else searchOverlay.show("", false);
                return true;
            }
            boolean customTabIntent = intent.hasExtra("android.support.customtabs.extra.SESSION")
                    || intent.hasExtra("androidx.browser.customtabs.extra.SESSION")
                    || intent.hasExtra("android.support.customtabs.extra.SESSION_ID")
                    || intent.hasExtra("androidx.browser.customtabs.extra.SESSION_ID");
            if (customTabIntent && Urls.isHttp(url) && !Prefs.get(this).disableCustomTabs()) {
                String target = url;
                if (!Prefs.get(this).skipRedirect()) {
                    target = "jump://redirect?url=" + Uri.encode(url);
                }
                customTabMode = true;
                customTabPrevious = fresh ? null : currentTabHolder;
                if (fresh) newTab(target, false, true);
                else newTab(target, inIncognito, true);
                applyCustomTabChrome();
                return true;
            }
            if (fresh) newTab(url, false, true);
            else newTab(url, inIncognito, true);
            return true;
        }
        if (Intent.ACTION_SEND.equals(action)) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
            if (text != null) {
                String url = extractUrl(text);
                if (url != null) {
                    if (fresh) newTab(url, false, true);
                    else newTab(url, inIncognito, true);
                } else {
                    searchOverlay.show(text, false);
                }
                return true;
            }
            return false;
        }
        if (Intent.ACTION_WEB_SEARCH.equals(action)) {
            String q = intent.getStringExtra("query");
            if (q == null) q = intent.getStringExtra(android.app.SearchManager.QUERY);
            if (q != null) {
                loadOrSearch(q, true);
                return true;
            }
            return false;
        }
        if (Intent.ACTION_PROCESS_TEXT.equals(action)) {
            CharSequence t = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
            if (t != null) {
                String q = t.toString().trim();
                if (!q.isEmpty()) {
                    if (fresh) newTab(Urls.toUrl(this, q), false, true);
                    else newTab(Urls.toUrl(this, q), inIncognito, true);
                }
                return true;
            }
        }
        return false;
    }

    private static String extractUrl(String text) {
        for (String w : text.split("\\s+")) {
            String t = w.trim();
            if (t.startsWith("http://") || t.startsWith("https://")) return t;
        }
        String t = text.trim();
        if (!t.contains(" ") && Urls.isAddress(t)) return Urls.normalizeAddress(t);
        return null;
    }

    // ---- UI construction ----------------------------------------------------------------
    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(Theme.bg(this));
        setContentView(root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            applyInsets(insets);
            return insets;
        });

        webContainer = new FrameLayout(this);
        webContainer.setBackgroundColor(Theme.bg(this));
        root.addView(webContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Theme.accent(this)));
        progressBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.TRANSPARENT));
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 3)));

        // top address bar
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Theme.bg(this));
        siteIcon = new ImageView(this);
        siteIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        siteIcon.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        siteIcon.setImageDrawable(Icons.get(this, Icons.SEARCH, Theme.icon(this), 22));
        siteIcon.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        siteIcon.setContentDescription("Site info");
        siteIcon.setOnClickListener(v -> onSiteIconTap());
        siteIcon.setOnLongClickListener(v -> {
            showSearchEnginePicker();
            return true;
        });
        topBar.addView(siteIcon, new LinearLayout.LayoutParams(Ui.dp(this, BAR_H), Ui.dp(this, BAR_H)));
        titleView = new TextView(this);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTextColor(Theme.text(this));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setGravity(Gravity.CENTER_VERTICAL);
        titleView.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 8), 0);
        titleView.setOnClickListener(v -> openSearchFromChrome());
        titleView.setOnLongClickListener(v -> {
            showTitlebarPopup();
            return true;
        });
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, Ui.dp(this, BAR_H), 1f));
        scanIcon = new ImageView(this);
        scanIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        scanIcon.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        scanIcon.setImageDrawable(Icons.get(this, Icons.SCAN, Theme.icon(this), 22));
        scanIcon.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        scanIcon.setContentDescription("Scan QR code");
        scanIcon.setOnClickListener(v -> onRightAction());
        scanIcon.setOnLongClickListener(v -> true);
        topBar.addView(scanIcon, new LinearLayout.LayoutParams(Ui.dp(this, BAR_H), Ui.dp(this, BAR_H)));
        root.addView(topBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // bottom navigation bar
        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(Theme.chrome(this));
        backBtn = navButton(Icons.BACK, "Go back", v -> goBackTab());
        backBtn.setOnLongClickListener(v -> runLongPressKey(Prefs.get(this).keyBack()));
        fwdBtn = navButton(Icons.FORWARD, "Go forward", v -> goForwardTab());
        fwdBtn.setOnLongClickListener(v -> runLongPressKey(Prefs.get(this).keyForward()));
        homeBtn = navButton(Icons.HOME, "Home", v -> goHome());
        homeBtn.setOnLongClickListener(v -> runLongPressKey(Prefs.get(this).keyHome()));
        tabBtn = new FrameLayout(this);
        tabIcon = new ImageView(this);
        tabIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        tabIcon.setImageDrawable(Icons.get(this, Icons.TAB, Theme.icon(this), 22));
        tabBtn.addView(tabIcon, new FrameLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
        tabCountView = new TextView(this);
        tabCountView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tabCountView.setTextColor(Theme.icon(this));
        tabCountView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        tabCountView.setGravity(Gravity.CENTER);
        tabCountView.setIncludeFontPadding(false);
        tabBtn.addView(tabCountView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        tabBtn.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 24)));
        tabBtn.setContentDescription("Tabs");
        tabBtn.setOnClickListener(v -> toggleTabPanel());
        tabBtn.setOnLongClickListener(v -> runLongPressKey(Prefs.get(this).keyTab()));
        navBar.addView(tabBtn, new LinearLayout.LayoutParams(0, Ui.dp(this, BAR_H), 1f));
        menuBtn = navButton(Icons.MENU, "Menu", v -> toggleMenu());
        menuBtn.setOnLongClickListener(v -> runLongPressKey(Prefs.get(this).keyMenu()));
        root.addView(navBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        sniffButton = new ImageView(this);
        sniffButton.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sniffButton.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        sniffButton.setImageDrawable(Icons.get(this, Icons.RESOURCE, Theme.icon(this), 22));
        sniffButton.setBackground(Ui.rippleWithContent(Ui.oval(Theme.chrome(this)), Theme.ripple(this), Ui.dp(this, 24)));
        sniffButton.setContentDescription("Resources");
        sniffButton.setVisibility(View.GONE);
        sniffButton.setOnClickListener(v -> {
            BrowserTab t = currentTab();
            if (t != null) openResources(t);
        });
        sniffButton.setOnLongClickListener(v -> {
            BrowserTab t = currentTab();
            if (t != null) t.sniffDismissed = true;
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            sniffButton.setVisibility(View.GONE);
            return true;
        });
        root.addView(sniffButton, new FrameLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));

        // fullscreen video container
        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);
        fullscreenContainer.setClickable(true);
        root.addView(fullscreenContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // find bar
        findBar = buildFindBar();
        root.addView(findBar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));

        menuSheet = new MenuSheet(this, root, menuState(), this);
        tabPanel = new TabPanel(this, root, Ui.dp(this, BAR_H), this);

        // search overlay is added after tab panel so it sits above it; the menu sheet stays on top of root order:
        // we need overlays to layer as: chrome < tabPanel < searchOverlay < menuSheet. Re-order:
        searchOverlay = new SearchOverlay(this, root, this);
        // Move menuSheet view to the top of the z-order.
        root.removeView(menuSheet.view());
        root.addView(menuSheet.view());
        root.removeView(tabPanel.view());
        root.addView(tabPanel.view(), root.indexOfChild(searchOverlay.view()));

        applyTheme();
    }

    private ImageView navButton(int icon, String desc, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13), Ui.dp(this, 13));
        iv.setImageDrawable(Icons.get(this, icon, Theme.icon(this), 22));
        iv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 24)));
        iv.setContentDescription(desc);
        iv.setOnClickListener(l);
        navBar.addView(iv, new LinearLayout.LayoutParams(0, Ui.dp(this, BAR_H), 1f));
        return iv;
    }

    private boolean runLongPressKey(int actionId) {
        if (tabPanel != null && tabPanel.isShowing()) tabPanel.dismiss();
        if (menuSheet != null && menuSheet.isShowing()) menuSheet.dismiss();
        LongPressActions.run(this, actionId);
        return true;
    }

    private String clipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return "";
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return "";
            CharSequence cs = clip.getItemAt(0).getText();
            return cs == null ? "" : cs.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private void copyText(String text) {
        if (text == null) text = "";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
        } catch (Throwable ignored) {
        }
        Ui.toast(this, "Copied");
    }

    private void showSearchEnginePicker() {
        List<Engines.Engine> list = Engines.ordered();
        String[] names = new String[list.size()];
        int checked = -1;
        int current = Prefs.get(this).searchEngine();
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).name;
            if (list.get(i).id == current) checked = i;
        }
        Dialogs.build(this).title("Search engine").items(names, checked, idx -> {
            Prefs.get(this).setSearchEngine(list.get(idx).id);
        }).show();
    }

    private void showTitlebarPopup() {
        if (titlePopup != null && titlePopup.isShowing()) {
            titlePopup.dismiss();
            return;
        }
        BrowserTab t = currentTab();
        if (t == null) return;
        boolean home = t.isHome();
        String url = home || t.currentUrl() == null ? "" : t.currentUrl();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(0, 0, 0, 0);
        float radius = Ui.dp(this, 24);
        box.setBackground(Ui.round(Theme.panel(this), radius));
        box.setForeground(Ui.roundStroke(Color.TRANSPARENT, Theme.border(this), Ui.dp(this, 1), radius));

        if (!url.isEmpty()) {
            addPopupItem(box, "Copy", v -> {
                if (titlePopup != null) titlePopup.dismiss();
                copyText(url);
            });
        }
        addPopupItem(box, "Paste", v -> {
            if (titlePopup != null) titlePopup.dismiss();
            String text = clipboardText();
            if (!text.isEmpty()) {
                if (searchOverlay.isShowing()) searchOverlay.hide();
                searchOverlay.show(text, true);
            }
        });
        addPopupItem(box, "Paste & Go", v -> {
            if (titlePopup != null) titlePopup.dismiss();
            pasteAndGo();
        });

        int count = box.getChildCount();
        for (int i = 0; i < count; i++) {
            boolean first = i == 0;
            boolean last = i == count - 1;
            float rl = first ? radius : 0f;
            float rr = last ? radius : 0f;
            float[] radii = new float[]{rl, rl, rr, rr, rr, rr, rl, rl};
            box.getChildAt(i).setBackground(Ui.rippleSegmentStates(this, radii,
                    Theme.pressed(this), Theme.hover(this), Theme.ripple(this)));
        }

        PopupWindow pw = new PopupWindow(box, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw.setOutsideTouchable(true);
        pw.setAnimationStyle(R.style.Anim_Jump_Dialog);
        pw.setElevation(0);
        titlePopup = pw;
        box.measure(View.MeasureSpec.makeMeasureSpec(Ui.screenWidth(this) - Ui.dp(this, 12), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(Ui.screenHeight(this), View.MeasureSpec.AT_MOST));
        int ph = box.getMeasuredHeight();
        int x = Ui.dp(this, 6);
        boolean topHalf = topBar.getTop() + topBar.getHeight() / 2 < root.getHeight() / 2;
        int y = topHalf ? topBar.getBottom() : topBar.getTop() - ph;
        pw.showAtLocation(root, Gravity.TOP | Gravity.START, x, Math.max(0, y));
    }

    private void addPopupItem(LinearLayout box, String label, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(Theme.text(this));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        tv.setSingleLine(true);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnHoverListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_HOVER_ENTER) v.setHovered(true);
            else if (action == MotionEvent.ACTION_HOVER_EXIT) v.setHovered(false);
            return false;
        });
        tv.setOnClickListener(click);
        box.addView(tv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 48)));
    }

    private void pasteAndGo() {
        String raw = clipboardText().trim();
        if (raw.isEmpty()) return;
        List<String> urls = new ArrayList<>();
        for (String w : raw.split("\s+")) {
            String tok = w.trim();
            while (tok.endsWith(".") || tok.endsWith(",") || tok.endsWith(";")) tok = tok.substring(0, tok.length() - 1);
            if (tok.isEmpty()) continue;
            if (tok.startsWith("http://") || tok.startsWith("https://") || Urls.isAddress(tok)) {
                if (!urls.contains(tok)) urls.add(tok);
            }
        }
        if (urls.size() > 1) {
            Dialogs.build(this).title("Open link").items(urls.toArray(new String[0]), -1, idx -> loadOrSearch(urls.get(idx), false)).show();
            return;
        }
        String target = urls.size() == 1 ? urls.get(0) : raw;
        loadOrSearch(target, false);
    }

    private LinearLayout buildFindBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.roundStroke(Theme.panel(this), Theme.divider(this), 1, Ui.dp(this, 0)));
        bar.setElevation(Ui.dp(this, 8));
        bar.setVisibility(View.GONE);
        bar.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        findInput = new EditText(this);
        findInput.setBackground(null);
        findInput.setHint("Find in page");
        findInput.setHintTextColor(Theme.subText(this));
        findInput.setTextColor(Theme.text(this));
        findInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        findInput.setSingleLine(true);
        findInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        findInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        bar.addView(findInput, new LinearLayout.LayoutParams(0, Ui.dp(this, 48), 1f));
        findCount = new TextView(this);
        findCount.setTextColor(Theme.subText(this));
        findCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        findCount.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        bar.addView(findCount, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        findPrev = findIconButton(Icons.UP, v -> findStep(false));
        bar.addView(findPrev, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        findNext = findIconButton(Icons.DOWN, v -> findStep(true));
        bar.addView(findNext, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        findClose = findIconButton(Icons.CLOSE, v -> hideFindBar());
        bar.addView(findClose, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        findInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                BrowserTab t = currentTab();
                if (t != null) t.findInPage(s.toString());
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        findInput.setOnEditorActionListener((v, actionId, event) -> {
            findStep(true);
            return true;
        });
        return bar;
    }

    private ImageView findIconButton(int icon, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, icon, Theme.icon(this), 20));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        iv.setOnClickListener(l);
        return iv;
    }

    // ---- theme & layout -----------------------------------------------------------------
    public void applyTheme() {
        boolean night = Theme.isNight(this);
        root.setBackgroundColor(Theme.bg(this));
        webContainer.setBackgroundColor(Theme.bg(this));
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Theme.bg(this)));
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        Ui.applySystemBarIcons(this);
        topBar.setBackgroundColor(isChromeAtTop() ? Theme.bg(this) : Theme.bg(this));
        navBar.setBackgroundColor(Theme.bg(this));
        if (sniffButton != null) {
            sniffButton.setImageDrawable(Icons.get(this, Icons.RESOURCE, Theme.icon(this), 22));
            sniffButton.setBackground(Ui.rippleWithContent(Ui.oval(Theme.chrome(this)), Theme.ripple(this), Ui.dp(this, 24)));
        }
        titleView.setTextColor(Theme.text(this));
        tabCountView.setTextColor(Theme.icon(this));
        for (int i = 0; i < navBar.getChildCount(); i++) {
            View c = navBar.getChildAt(i);
            if (c instanceof ImageView) {
                int id = c == backBtn ? Icons.BACK : c == fwdBtn ? Icons.FORWARD : c == homeBtn ? Icons.HOME : c == menuBtn ? Icons.MENU : Icons.TAB;
                ((ImageView) c).setImageDrawable(Icons.get(this, id, Theme.icon(this), 22));
            }
        }
        tabIcon.setImageDrawable(Icons.get(this, Icons.TAB, Theme.icon(this), 22));
        actionMode = -1;
        updateActionIcon(currentTab());
        for (BrowserTab t : allTabs()) {
            try {
                if (t.web == null) continue;
                t.web.setBackgroundColor(Theme.bg(this));
                t.applyPageSettings();
            } catch (Throwable ignored) {
            }
        }
        BrowserTab active = currentTab();
        if (active != null) active.applyNightFilter();
        layoutChrome();
        applyNavBarColor();
    }

    public boolean isChromeAtTop() {
        int mode = Prefs.get(this).toolbarMode();
        return mode == 0 || mode == 1 || mode == 3;
    }

    public boolean isChromeAtBottom() {
        int mode = Prefs.get(this).toolbarMode();
        return mode == 2;
    }

    public boolean inFullscreen() {
        return fullscreen || gameMode;
    }

    public void applyInsets(WindowInsets insets) {
        if (insets == null) return;        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars());
            android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
            statusBarInset = i.top;
            navInset = i.bottom;
            imeInset = ime.bottom;
            // Only the tappable part of the navigation bar (3-button navigation) forces the
            // bottom chrome and the page above it; gesture navigation has no tappable region
            // and keeps the edge-to-edge layout.
            try {
                android.graphics.Insets tap = insets.getInsets(WindowInsets.Type.tappableElement());
                navBlockInset = Math.max(0, Math.min(navInset, tap.bottom));
            } catch (Throwable t) {
                navBlockInset = navInset;
            }
        } else {
            statusBarInset = insets.getSystemWindowInsetTop();
            navInset = insets.getSystemWindowInsetBottom();
            imeInset = navInset;
            navBlockInset = navInset;
        }
        layoutChrome();
        applyNavBarColor();
    }

    /**
     * Keeps the system navigation bar transparent so the app's own background (and any
     * overlay or dialog dim drawn over it) shows through, with the platform contrast scrim
     * disabled. Painting an opaque colour here would leave the bar bright while overlays
     * and dialogs dim the rest of the screen.
     */
    private void applyNavBarColor() {
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
    }

    /** Places the address bar / nav bar rows according to the toolbar UI mode and insets. */
    public void layoutChrome() {
        if (customTabMode) {
            toolbarsHidden = false;
            toolbarHideFraction = 0f;
        }
        int mode = customTabMode ? 1 : Prefs.get(this).toolbarMode();
        boolean fs = inFullscreen();
        if (!fs && toolbarsHidden && Prefs.get(this).autoHide() == 0) {
            toolbarsHidden = false;
            toolbarHideFraction = 0f;
        }
        if (fs) {
            toolbarsHidden = false;
            toolbarHideFraction = 0f;
        }
        boolean addressAtTop = mode != 2;
        int barH = Ui.dp(this, BAR_H);
        int sb = statusBarInset;
        int nb = navBlockInset;

        int topChrome = 0, bottomChrome = 0;
        if (!fs) {
            if (mode == 0) {
                // Sandwich: address bar at the top, navigation bar at the bottom.
                FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) topBar.getLayoutParams();
                tlp.gravity = Gravity.TOP;
                tlp.height = sb + barH;
                tlp.bottomMargin = 0;
                tlp.topMargin = 0;
                topBar.setPadding(0, sb, 0, 0);
                topBar.setLayoutParams(tlp);
                topChrome = sb + barH;
                FrameLayout.LayoutParams nlp = (FrameLayout.LayoutParams) navBar.getLayoutParams();
                nlp.gravity = Gravity.BOTTOM;
                nlp.height = barH + nb;
                nlp.topMargin = 0;
                nlp.bottomMargin = 0;
                navBar.setPadding(0, 0, 0, nb);
                navBar.setLayoutParams(nlp);
                bottomChrome = barH + nb;
            } else if (addressAtTop) {
                topBar.setPadding(0, sb, 0, 0);
                FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) topBar.getLayoutParams();
                tlp.gravity = Gravity.TOP;
                tlp.height = sb + barH;
                tlp.bottomMargin = 0;
                tlp.topMargin = 0;
                topBar.setLayoutParams(tlp);
                topBar.setVisibility(View.VISIBLE);
                topChrome = sb + barH;
                FrameLayout.LayoutParams nlp = (FrameLayout.LayoutParams) navBar.getLayoutParams();
                nlp.gravity = Gravity.TOP;
                nlp.height = barH;
                nlp.bottomMargin = 0;
                nlp.topMargin = topChrome;
                navBar.setPadding(0, 0, 0, 0);
                navBar.setLayoutParams(nlp);
                topChrome += barH;
            } else {
                // both rows at the bottom: address bar above nav bar
                FrameLayout.LayoutParams nlp = (FrameLayout.LayoutParams) navBar.getLayoutParams();
                nlp.gravity = Gravity.BOTTOM;
                nlp.topMargin = 0;
                nlp.height = barH + nb;
                navBar.setPadding(0, 0, 0, nb);
                navBar.setLayoutParams(nlp);
                FrameLayout.LayoutParams tlp = (FrameLayout.LayoutParams) topBar.getLayoutParams();
                tlp.gravity = Gravity.BOTTOM;
                tlp.height = barH;
                tlp.topMargin = 0;
                tlp.bottomMargin = barH + nb;
                topBar.setPadding(0, 0, 0, 0);
                topBar.setLayoutParams(tlp);
                bottomChrome = barH * 2 + nb;
            }
            topBar.setVisibility(View.VISIBLE);
            navBar.setVisibility(View.VISIBLE);
            float frac = Prefs.get(this).autoHide() == 0 ? 0f : Math.max(0f, Math.min(1f, toolbarHideFraction));
            if (frac > 0f) {
                if (mode == 0) {
                    topBar.setTranslationY(-(sb + barH) * frac);
                    navBar.setTranslationY((barH + nb) * frac);
                } else if (mode == 1 || mode == 3) {
                    topBar.setTranslationY(-(sb + barH) * frac);
                    navBar.setTranslationY(-(sb + 2 * barH) * frac);
                } else {
                    topBar.setTranslationY((2 * barH + nb) * frac);
                    navBar.setTranslationY((barH + nb) * frac);
                }
                boolean topHasStatus = topChrome > 0;
                int topBars = topHasStatus ? Math.max(0, topChrome - sb) : 0;
                topChrome = (topHasStatus ? sb : 0) + Math.round(topBars * (1f - frac));
                bottomChrome = Math.round(bottomChrome * (1f - frac));
            } else {
                topBar.setTranslationY(0f);
                navBar.setTranslationY(0f);
            }
        } else {
            topBar.setVisibility(View.GONE);
            navBar.setVisibility(View.GONE);
            topBar.setTranslationY(0f);
            navBar.setTranslationY(0f);
            topChrome = 0;
            bottomChrome = 0;
        }
        if (customTabMode && !fs) {
            navBar.setVisibility(View.GONE);
            navBar.setTranslationY(0f);
            topBar.setVisibility(View.VISIBLE);
            topBar.setTranslationY(0f);
            topChrome = sb + barH;
            bottomChrome = 0;
        }

        int ime = Math.max(0, imeInset - nb);
        int contentBottom = Math.max(bottomChrome, nb) + ime;
        FrameLayout.LayoutParams wlp = (FrameLayout.LayoutParams) webContainer.getLayoutParams();
        wlp.topMargin = topChrome;
        wlp.bottomMargin = contentBottom;
        webContainer.setLayoutParams(wlp);

        FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) progressBar.getLayoutParams();
        plp.gravity = Gravity.TOP;
        plp.topMargin = topChrome;
        progressBar.setLayoutParams(plp);

        FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) findBar.getLayoutParams();
        flp.gravity = Gravity.BOTTOM;
        flp.height = barH;
        flp.bottomMargin = contentBottom;
        findBar.setLayoutParams(flp);

        if (sniffButton != null) {
            FrameLayout.LayoutParams slp = (FrameLayout.LayoutParams) sniffButton.getLayoutParams();
            slp.gravity = Gravity.BOTTOM | Gravity.END;
            slp.rightMargin = Ui.dp(this, 16);
            slp.bottomMargin = contentBottom + Ui.dp(this, 16);
            sniffButton.setLayoutParams(slp);
        }

        if (tabPanel != null) {
            tabPanel.setInsets(topChrome, bottomChrome);
        }
        if (menuSheet != null) {
            menuSheet.setBottomInset(fs ? 0 : nb);
        }
        if (searchOverlay != null) {
            searchOverlay.setInsets(statusBarInset, Math.max(imeInset, navInset));
        }
    }

    // ---- tabs ---------------------------------------------------------------------------
    public List<BrowserTab> space() {
        return inIncognito ? incogTabs : normalTabs;
    }

    public List<BrowserTab> allTabs() {
        List<BrowserTab> out = new ArrayList<>(normalTabs);
        out.addAll(incogTabs);
        return out;
    }

    public int currentIndex() {
        return space().indexOf(currentTabHolder);
    }

    private BrowserTab currentTabHolder;

    public BrowserTab currentTab() {
        List<BrowserTab> list = space();
        if (list.isEmpty()) return null;
        if (currentTabHolder != null && list.contains(currentTabHolder)) return currentTabHolder;
        currentTabHolder = list.get(Math.min(Math.max(0, currentTabHolderIndex), list.size() - 1));
        return currentTabHolder;
    }

    private int currentTabHolderIndex = 0;
    private boolean automationOn;
    private String automationMode = "";

    public boolean automationOn() {
        return automationOn;
    }

    public String automationMode() {
        return automationMode;
    }

    /** Marks an automation session active and returns the tab the agent should drive. */
    public BrowserTab startAutomation(String mode, String url) {
        automationOn = true;
        automationMode = mode == null ? "visible" : mode;
        BrowserTab t = currentTab();
        if (t == null) t = newTab("about:home", inIncognito, true);
        if (url != null && !url.isEmpty()) t.load(url);
        return t;
    }

    public void stopAutomation() {
        automationOn = false;
        automationMode = "";
    }

    public BrowserTab newTab(String url, boolean incognito, boolean foreground) {
        return newTab(url, incognito, foreground, null);
    }

    private BrowserTab newTab(String url, boolean incognito, boolean foreground, BrowserTab sniffSource) {
        BrowserTab opener = currentTabHolder;
        if (opener != null && !normalTabs.contains(opener) && !incogTabs.contains(opener)) opener = null;
        if (incognito && !inIncognito) enterIncognito(false);
        boolean incog = incognito || inIncognito;
        BrowserTab t = new BrowserTab(this, incog);
        t.opener = opener;
        t.pendingUrl = url == null || url.isEmpty() ? "about:home" : url;
        t.title = "about:home".equals(t.pendingUrl) ? "Homepage" : Urls.displayUrl(t.pendingUrl);
        if (sniffSource != null && t.pendingUrl.startsWith("jump://resources")) {
            synchronized (sniffSource.sniffed) {
                t.sniffed.addAll(sniffSource.sniffed);
            }
        }
        List<BrowserTab> list = incog ? incogTabs : normalTabs;
        list.add(t);
        if (foreground) {
            int idx = list.indexOf(t);
            attachTab(t, idx);
        }
        updateChrome();
        return t;
    }

    private void attachTab(BrowserTab t, int index) {
        BrowserTab old = currentTabHolder;
        if (old != null && old != t) {
            try {
                if (old.web != null) {
                    webContainer.removeView(old.web);
                    if (!automationOn) old.pause();
                }
                old.isForeground = false;
            } catch (Throwable ignored) {
            }
        }
        currentTabHolder = t;
        currentTabHolderIndex = index;
        t.isForeground = true;
        WebView w = t.ensureWeb();
        if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
        webContainer.removeAllViews();
        webContainer.addView(w, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        t.resume();
        if (t.loaded) t.applyNightFilter();
        t.ensureLoaded();
        if (toolbarsHidden || toolbarHideFraction > 0f) {
            resetToolbarsImmediately();
            layoutChrome();
        }
        updateChrome();
    }

    public void selectTab(int index) {
        selectTab(index, true);
    }

    private void selectTab(int index, boolean dismissPanel) {
        List<BrowserTab> list = space();
        if (index < 0 || index >= list.size()) return;
        if (dismissPanel && tabPanel != null && tabPanel.isShowing()) tabPanel.dismiss();
        if (findVisible) hideFindBar();
        attachTab(list.get(index), index);
    }

    public void selectTab(BrowserTab t) {
        List<BrowserTab> list = space();
        int idx = list.indexOf(t);
        if (idx >= 0) selectTab(idx);
    }

    public void closeTab(int index) {
        closeTab(index, false);
    }

    private void closeTab(int index, boolean keepTabPanel) {
        List<BrowserTab> list = space();
        if (index < 0 || index >= list.size()) return;
        BrowserTab t = list.remove(index);
        boolean wasCurrent = t == currentTabHolder;
        String label = t.title == null || t.title.isEmpty() ? Urls.displayUrl(t.currentUrl()) : t.title;
        forgetTab(t);
        t.destroy();
        if (list.isEmpty()) {
            if (inIncognito) {
                exitIncognitoClose();
            } else {
                newTab("about:home", false, true);
            }
        } else if (wasCurrent) {
            int ni = Math.min(index, list.size() - 1);
            currentTabHolder = null;
            selectTab(ni, !keepTabPanel);
        } else {
            currentTabHolderIndex = list.indexOf(currentTabHolder);
            updateChrome();
        }
    }

    public void goBackTab() {
        BrowserTab t = currentTab();
        if (t != null && t.canGoBack()) t.goBack();
    }

    public void goForwardTab() {
        BrowserTab t = currentTab();
        if (t != null && t.canGoForward()) t.goForward();
    }

    public void goHome() {
        BrowserTab t = currentTab();
        if (t != null) t.load("about:home");
    }

    public void showTabPanel() {
        if (menuSheet != null && menuSheet.isShowing()) menuSheet.dismiss();
        if (searchOverlay != null && searchOverlay.isShowing()) searchOverlay.hide();
        if (tabPanel != null && !tabPanel.isShowing() && !inFullscreen()) {
            tabPanel.show(space(), Math.max(0, currentIndex()));
        }
    }

    public void closeAllTabs() {
        List<BrowserTab> active = space();
        for (BrowserTab t : new ArrayList<>(active)) {
            forgetTab(t);
            t.destroy();
        }
        active.clear();
        currentTabHolder = null;
        currentTabHolderIndex = 0;
        if (inIncognito) {
            exitIncognitoClose();
        } else {
            newTab("about:home", false, true);
        }
    }

    private void forgetTab(BrowserTab closed) {
        if (closed == null) return;
        for (BrowserTab t : allTabs()) if (t.opener == closed) t.opener = null;
    }

    private void toggleTabPanel() {
        if (toolbarsHidden || toolbarHideFraction > 0f) {
            resetToolbarsImmediately();
            layoutChrome();
        }
        if (menuSheet.isShowing()) menuSheet.dismiss();
        if (searchOverlay.isShowing()) searchOverlay.hide();
        if (tabPanel.isShowing()) {
            tabPanel.dismiss();
        } else if (!inFullscreen()) {
            tabPanel.show(space(), Math.max(0, currentIndex()));
        }
    }

    // ---- incognito ----------------------------------------------------------------------
    /** Convert every open tab to incognito so enabling incognito keeps the current tabs. */
    private void enterIncognito(boolean ensureTab) {
        if (inIncognito) {
            if (ensureTab && incogTabs.isEmpty()) newTab("about:home", true, true);
            return;
        }
        BrowserTab current = currentTabHolder;
        int oldIndex = currentTabHolderIndex;
        List<BrowserTab> merged = new ArrayList<>();
        for (BrowserTab t : normalTabs) {
            t.setIncognito(true);
            merged.add(t);
        }
        for (BrowserTab t : incogTabs) {
            t.setIncognito(true);
            if (!merged.contains(t)) merged.add(t);
        }
        normalTabs.clear();
        incogTabs.clear();
        incogTabs.addAll(merged);
        inIncognito = true;
        if (!incogTabs.isEmpty()) {
            int idx = current != null ? incogTabs.indexOf(current) : -1;
            if (idx >= 0) {
                currentTabHolder = current;
                currentTabHolderIndex = idx;
                updateChrome();
            } else {
                int target = Math.min(Math.max(0, oldIndex), incogTabs.size() - 1);
                currentTabHolder = null;
                attachTab(incogTabs.get(target), target);
            }
        } else if (ensureTab) {
            newTab("about:home", true, true);
        } else {
            updateChrome();
        }
    }

    public void toggleIncognito() {
        if (inIncognito) {
            Dialogs.build(this).title("Exit incognito")
                    .message("Do you want to keep the current tabs after leaving incognito mode?")
                    .neutral("Cancel", null)
                    .negative("Close tabs", this::exitIncognitoClose)
                    .positive("Keep tabs", this::exitIncognitoKeep)
                    .show();
        } else {
            enterIncognito(true);
            if (!Prefs.get(this).incognitoNoticeShown()) {
                Ui.toastLong(this, "Tabs will not be restored when you are in \"Incognito mode\". History will not be recorded.");
                Prefs.get(this).setIncognitoNoticeShown(true);
            }
            updateChrome();
        }
    }

    /** Exit incognito and keep the current tabs in normal browsing mode. */
    public void exitIncognitoKeep() {
        BrowserTab current = currentTabHolder;
        int oldIndex = currentTabHolderIndex;
        List<BrowserTab> moved = new ArrayList<>(incogTabs);
        incogTabs.clear();
        for (BrowserTab t : moved) {
            t.setIncognito(false);
            normalTabs.add(t);
        }
        inIncognito = false;
        if (!normalTabs.isEmpty()) {
            int idx = current != null ? normalTabs.indexOf(current) : -1;
            if (idx >= 0) {
                currentTabHolder = current;
                currentTabHolderIndex = idx;
                updateChrome();
            } else {
                int target = Math.min(Math.max(0, oldIndex), normalTabs.size() - 1);
                currentTabHolder = null;
                attachTab(normalTabs.get(target), target);
            }
        } else {
            currentTabHolder = null;
            newTab("about:home", false, true);
        }
        Cookies.clearSession();
        updateChrome();
    }

    /** Exit incognito and close all current tabs, clearing cookies and opening a fresh home. */
    public void exitIncognitoClose() {
        for (BrowserTab t : new ArrayList<>(incogTabs)) {
            forgetTab(t);
            t.destroy();
        }
        incogTabs.clear();
        inIncognito = false;
        Cookies.clearAll();
        Cookies.clearSession();
        currentTabHolder = null;
        currentTabHolderIndex = 0;
        newTab("about:home", false, true);
        updateChrome();
    }

    // ---- chrome -------------------------------------------------------------------------
    public void updateChrome() {
        if (destroyed || root == null) return;
        BrowserTab t = currentTab();
        if (t == null) return;
        String label;
        if (t.isHome()) label = "Homepage";
        else if (t.title != null && !t.title.isEmpty()) label = t.title;
        else label = Urls.displayUrl(t.currentUrl());
        if (titleView != null) titleView.setText(label);
        if (tabCountView != null) tabCountView.setText(String.valueOf(Math.max(1, space().size())));
        if (backBtn != null) backBtn.setAlpha(t.canGoBack() ? 1f : 0.38f);
        if (fwdBtn != null) fwdBtn.setAlpha(t.canGoForward() ? 1f : 0.38f);
        if (siteIcon != null) {
            if (customTabMode) {
                siteIcon.setImageDrawable(Icons.get(this, Icons.CLOSE, Theme.icon(this), 22));
                siteIcon.setContentDescription("Close custom tab");
            } else {
                int ic;
                String cu = t.currentUrl() == null ? "" : t.currentUrl();
                if (t.isHome()) ic = Icons.SEARCH;
                else if (cu.startsWith(BrowserTab.INTERNAL_BASE) || t.isInternal || cu.startsWith("file://") || cu.startsWith("jump://")) ic = Icons.GLOBE;
                else if (cu.startsWith("https://")) ic = Icons.LOCK;
                else ic = Icons.INFO;
                siteIcon.setImageDrawable(Icons.get(this, ic, Theme.icon(this), 22));
                siteIcon.setContentDescription("Site info");
            }
        }
        updateActionIcon(t);
        updateSniffButton(t);
        if (progressBar != null) {
            if (t.loading) {
                progressBar.setVisibility(View.VISIBLE);
                progressBar.setProgress(Math.max(5, t.progress));
            } else {
                progressBar.setVisibility(View.INVISIBLE);
            }
        }
    }

    private void updateSniffButton(BrowserTab t) {
        if (sniffButton == null) return;
        boolean show = t != null && Prefs.get(this).autoSniffer() && !inFullscreen()
                && t.isHttpPage() && !t.sniffed.isEmpty() && !t.sniffDismissed;
        sniffButton.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void onSiteIconTap() {
        BrowserTab t = currentTab();
        if (t == null) return;
        if (customTabMode) {
            closeCustomTab();
            return;
        }
        if (t.isHome()) {
            if (tabPanel.isShowing()) tabPanel.dismiss();
            if (menuSheet.isShowing()) menuSheet.dismiss();
            searchOverlay.show("", false);
            return;
        }
        SiteSheets.showSiteInfo(this, t);
    }

    private void applyCustomTabChrome() {
        resetToolbarsImmediately();
        layoutChrome();
        updateChrome();
    }

    private void closeCustomTab() {
        BrowserTab cur = currentTab();
        List<BrowserTab> list = space();
        if (cur != null) {
            cur.destroy();
            list.remove(cur);
        }
        BrowserTab prev = customTabPrevious;
        customTabPrevious = null;
        customTabMode = false;
        if (prev != null && space().contains(prev)) {
            currentTabHolder = null;
            selectTab(space().indexOf(prev));
            layoutChrome();
            updateChrome();
        } else if (!space().isEmpty()) {
            currentTabHolder = null;
            selectTab(0);
            layoutChrome();
            updateChrome();
        } else {
            skipSessionSave = true;
            finish();
        }
    }

    private void updateActionIcon(BrowserTab t) {
        if (scanIcon == null || t == null) return;
        int mode = t.loading ? 2 : (t.isHome() ? 0 : 1);
        if (mode == actionMode && scanIcon.getDrawable() != null) return;
        actionMode = mode;
        int icon = mode == 2 ? Icons.CLOSE : mode == 0 ? Icons.SCAN : Icons.RELOAD;
        String desc = mode == 2 ? "Stop" : mode == 0 ? "Scan QR code" : "Reload";
        scanIcon.setImageDrawable(Icons.get(this, icon, Theme.icon(this), 22));
        scanIcon.setContentDescription(desc);
    }

    private void onRightAction() {
        BrowserTab t = currentTab();
        if (t == null) return;
        if (actionMode == 2) {
            t.stopLoading();
            updateChrome();
        } else if (actionMode == 0) {
            startActivity(new Intent(this, QrScanActivity.class));
        } else {
            t.reload();
        }
    }

    public void openSearchFromChrome() {
        BrowserTab t = currentTab();
        if (t == null) return;
        if (toolbarsHidden || toolbarHideFraction > 0f) {
            resetToolbarsImmediately();
            layoutChrome();
        }
        if (tabPanel.isShowing()) tabPanel.dismiss();
        if (menuSheet.isShowing()) menuSheet.dismiss();
        String initial = "";
        if (!t.isHome()) {
            String query = Engines.searchQuery(this, t.currentUrl());
            initial = query != null ? query : t.currentUrl();
        }
        searchOverlay.show(initial, true);
    }

    // ---- menu ---------------------------------------------------------------------------
    public MenuActions.State menuState() {
        return new MenuActions.State() {
            @Override
            public boolean night() {
                return Theme.isNight(MainActivity.this);
            }

            @Override
            public boolean incognito() {
                return inIncognito;
            }

            @Override
            public boolean desktop() {
                BrowserTab t = currentTab();
                return t != null && (t.desktop || SiteConf.has(MainActivity.this, t.currentUrl(), SiteConf.DESKTOP));
            }

            @Override
            public boolean bookmarked() {
                BrowserTab t = currentTab();
                return t != null && Data.get(MainActivity.this).findBookmark(t.currentUrl()) != null;
            }

            @Override
            public boolean favorite() {
                BrowserTab t = currentTab();
                return t != null && Data.get(MainActivity.this).findFavorite(t.currentUrl()) != null;
            }

            @Override
            public boolean imagesBlocked() {
                BrowserTab t = currentTab();
                return t != null && t.imagesBlocked();
            }

            @Override
            public int blockedCount() {
                BrowserTab t = currentTab();
                return t == null ? 0 : t.blockedCount.get();
            }
        };
    }

    public void toggleMenu() {
        if (toolbarsHidden || toolbarHideFraction > 0f) {
            resetToolbarsImmediately();
            layoutChrome();
        }
        if (menuSheet.isShowing()) {
            menuSheet.dismiss();
            return;
        }
        if (tabPanel.isShowing()) tabPanel.dismiss();
        if (searchOverlay.isShowing()) searchOverlay.hide();
        menuSheet.show();
    }

    @Override
    public void onAction(int id) {
        Features.run(this, id);
    }

    @Override
    public void onExit() {
        if (Prefs.get(this).exitConfirm()) {
            String msg = Prefs.get(this).clearTabsOnExit()
                    ? "All open tabs will be deleted and cannot be restored, are you sure you want to exit app?"
                    : "Open tabs will be restored next time. Are you sure you want to exit app?";
            Dialogs.confirm(this, "Exit", msg, "Exit", this::performExit);
        } else {
            performExit();
        }
    }

    public void performExit() {
        saveSession();
        runClearOnExit();
        // close all tabs and leave: the reference exits the whole task
        try {
            finishAndRemoveTask();
        } catch (Throwable t) {
            finishAffinity();
        }
    }

    @Override
    public void onDismiss() {
    }

    // ---- TabPanel.Listener --------------------------------------------------------------
    @Override
    public void onSelect(int index) {
        selectTab(index);
    }

    @Override
    public void onClose(int index) {
        closeTab(index, true);
        if (tabPanel.isShowing()) {
            if (space().isEmpty()) tabPanel.dismiss();
            else tabPanel.show(space(), Math.max(0, currentIndex()));
        }
    }

    @Override
    public void onNewTab() {
        if (tabPanel.isShowing()) tabPanel.dismiss();
        newTab("about:home", inIncognito, true);
    }

    @Override
    public void onLongPress(int index) {
        List<BrowserTab> list = space();
        if (index < 0 || index >= list.size()) return;
        final BrowserTab tab = list.get(index);
        final String url = tab.loaded ? tab.currentUrl() : tab.pendingUrl;
        final boolean home = url == null || "about:home".equals(url);
        List<Dialogs.Row> rows = new ArrayList<>();
        final List<Integer> codes = new ArrayList<>();
        if (list.size() > 1) {
            rows.add(new Dialogs.Row(Icons.CLOSE, "Close all tabs"));
            codes.add(0);
            rows.add(new Dialogs.Row(Icons.CLOSE, "Close other tabs"));
            codes.add(1);
        }
        if (index > 0 && index < list.size() - 1) {
            rows.add(new Dialogs.Row(Icons.CLOSE, "Close tabs to the top"));
            codes.add(2);
            rows.add(new Dialogs.Row(Icons.CLOSE, "Close tabs to the bottom"));
            codes.add(3);
        }
        if (Urls.isHttp(url)) {
            rows.add(new Dialogs.Row(Icons.COPY, "Duplicate tab"));
            codes.add(4);
        }
        if (!home) {
            rows.add(new Dialogs.Row(Icons.COPY, "Copy link"));
            codes.add(5);
        }
        if (rows.isEmpty()) return;
        Dialogs.build(this).title(tab.title == null || tab.title.isEmpty() ? Urls.displayUrl(url) : tab.title)
                .sheet().rows(rows, which -> {
                    int code = codes.get(which);
                    List<BrowserTab> curList = space();
                    if (code == 0) {
                        for (BrowserTab bt : new ArrayList<>(curList)) {
                            forgetTab(bt);
                            bt.destroy();
                            curList.remove(bt);
                        }
                        currentTabHolder = null;
                        if (tabPanel.isShowing()) tabPanel.dismiss();
                        newTab("about:home", inIncognito, true);
                    } else if (code == 1) {
                        BrowserTab keep = tab;
                        for (int i = curList.size() - 1; i >= 0; i--) {
                            if (curList.get(i) != keep) {
                                BrowserTab closed = curList.get(i);
                                forgetTab(closed);
                                closed.destroy();
                                curList.remove(i);
                            }
                        }
                        currentTabHolder = null;
                        selectTab(0);
                        if (tabPanel.isShowing()) tabPanel.show(space(), 0);
                    } else if (code == 2) {
                        for (int i = index - 1; i >= 0; i--) {
                            BrowserTab closed = curList.get(i);
                            forgetTab(closed);
                            closed.destroy();
                            curList.remove(i);
                        }
                        currentTabHolder = null;
                        if (tabPanel.isShowing()) tabPanel.dismiss();
                        selectTab(0);
                    } else if (code == 3) {
                        for (int i = curList.size() - 1; i > index; i--) {
                            BrowserTab closed = curList.get(i);
                            forgetTab(closed);
                            closed.destroy();
                            curList.remove(i);
                        }
                        currentTabHolder = null;
                        selectTab(Math.min(index, curList.size() - 1));
                        if (tabPanel.isShowing()) tabPanel.show(space(), Math.max(0, currentIndex()));
                    } else if (code == 4) {
                        if (tabPanel.isShowing()) tabPanel.dismiss();
                        newTab(url, inIncognito, true);
                    } else if (code == 5) {
                        copyText(url);
                    }
                }).show();
    }

    // ---- SearchOverlay.Listener ---------------------------------------------------------
    @Override
    public void onSearch(String text) {
        BrowserTab t = currentTab();
        if (t == null) return;
        if (text == null) return;
        String q = text.trim();
        if (q.isEmpty()) return;
        if (q.startsWith("jump://") || q.startsWith("about:") || q.startsWith("v://")) {
            InternalPages.handleSpecial(this, t, q);
            return;
        }
        if (Urls.isAddress(q)) {
            t.load(Urls.normalizeAddress(q));
        } else {
            String url = Engines.searchUrl(this, Prefs.get(this).searchEngine(), q);
            if (!inIncognito) Prefs.get(this).putString("search_last", q);
            t.load(url);
        }
    }

    @Override
    public boolean shouldShowEngineBar(String text) {
        if (!Prefs.get(this).searchToolbar()) return false;
        BrowserTab t = currentTab();
        if (t == null || t.isHome()) return true;
        if (!t.isInternal && Engines.searchQuery(this, t.currentUrl()) != null) return true;
        String s = text == null ? "" : text.trim();
        if (s.isEmpty()) return true;
        if (Urls.isAddress(s)) return Engines.isSearchEngineUrl(this, s);
        return true;
    }

    public void loadOrSearch(String text, boolean fresh) {
        String q = text.trim();
        if (q.isEmpty()) return;
        if (q.startsWith("jump://") || q.startsWith("about:")) {
            BrowserTab t = currentTab();
            if (t == null) newTab(q, false, true);
            else InternalPages.handleSpecial(this, t, q);
            return;
        }
        String url = Urls.toUrl(this, q);
        if (fresh) newTab(url, false, true);
        else {
            BrowserTab t = currentTab();
            if (t != null) t.load(url);
        }
    }

    // ---- BrowserTab.Host ----------------------------------------------------------------
    @Override
    public Context context() {
        return this;
    }

    private String lastFindKey = "";

    @Override
    public void onTabState(BrowserTab tab) {
        if (Looper.myLooper() == Looper.getMainLooper()) handleTabState(tab);
        else ui.post(() -> handleTabState(tab));
    }

    private void handleTabState(BrowserTab tab) {
        if (destroyed) return;
        if (tab == currentTab()) {
            updateChrome();
            if (findVisible && !TextUtils.isEmpty(findInput.getText())) {
                String q = findInput.getText().toString();
                String key = System.identityHashCode(tab) + "|" + tab.currentUrl() + "|" + q;
                if (!key.equals(lastFindKey)) {
                    lastFindKey = key;
                    tab.findInPage(q);
                }
            }
        }
    }

    /** Reloads the current tab if it is showing the internal page with the given name. */
    public void refreshInternal(String page) {
        BrowserTab t = currentTab();
        if (t != null && InternalPages.isPageUrl(t.url, page) && !t.loading) {
            t.reload();
        }
    }

    @Override
    public void onTabProgress(BrowserTab tab, int p) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            ui.post(() -> onTabProgress(tab, p));
            return;
        }
        if (destroyed || tab != currentTab() || progressBar == null) return;
        if (p >= 100) {
            progressBar.setVisibility(View.INVISIBLE);
        } else {
            progressBar.setVisibility(View.VISIBLE);
            progressBar.setProgress(Math.max(5, p));
        }
        updateActionIcon(tab);
    }

    @Override
    public void onBlocked(BrowserTab tab, String url) {
        boolean schedule = false;
        synchronized (blockedLock) {
            pendingBlocked++;
            if (!blockedFlushScheduled) {
                blockedFlushScheduled = true;
                schedule = true;
            }
        }
        if (schedule) ui.postDelayed(flushBlockedRunnable, 400);
    }

    @Override
    public void onInternalAction(BrowserTab tab, String action, String data) {
        ui.post(() -> InternalPages.handleSpecial(this, tab, action));
    }

    @Override
    public void openInternalPage(String url) {
        ui.post(() -> openInternalFrom(currentTab(), url));
    }

    /**
     * Internal pages replace the current tab only when it is still the homepage; from a
     * loaded website (or another internal page) they open in a new foreground tab.
     */
    private void openResources(BrowserTab tab) {
        if (tab == null) return;
        String url = "jump://resources";
        String page = tab.isHttpPage() ? tab.currentUrl() : null;
        if (page != null && !page.isEmpty()) url += "?src=" + Uri.encode(page);
        openInternalFrom(tab, url);
    }

    public void openInternalFrom(BrowserTab tab, String url) {
        if (tab == null) tab = currentTab();
        if (tab != null && tab.isHome()) tab.load(url);
        else newTab(url, inIncognito, true, url != null && url.startsWith("jump://resources") ? tab : null);
    }

    @Override
    public void openSearch(BrowserTab tab, String query, boolean fromAddressBar) {
        ui.post(() -> {
            if (tab != currentTab()) selectTab(tab);
            searchOverlay.show(query == null ? "" : query, false);
        });
    }

    @Override
    public void requestNewTab(BrowserTab source, String url, boolean background, boolean incognito, boolean fromWindow, Message resultMsg) {
        ui.post(() -> {
            BrowserTab opener = source != null ? source : currentTab();
            if (incognito && !inIncognito) enterIncognito(false);
            boolean incog = incognito || inIncognito;
            BrowserTab t = new BrowserTab(this, incog);
            t.opener = opener;
            t.pendingUrl = url == null ? "about:blank" : url;
            t.title = "about:blank".equals(t.pendingUrl) ? "New tab" : Urls.displayUrl(t.pendingUrl);
            List<BrowserTab> list = incog ? incogTabs : normalTabs;
            list.add(t);
            if (fromWindow && resultMsg != null) {
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(t.ensureWeb());
                resultMsg.sendToTarget();
                t.loaded = true;
                if (background && !automationOn) t.pause();
            }
            if (!background) {
                if (space().contains(t)) {
                    attachTab(t, list.indexOf(t));
                }
            }
            updateChrome();
        });
    }

    @Override
    public void onDownloadRequested(BrowserTab tab, String url, String userAgent, String contentDisposition, String mime) {
        ui.post(() -> Features.handleDownloadRequest(this, tab, url, userAgent, contentDisposition, mime));
    }

    @Override
    public void onSslError(BrowserTab tab, SslErrorHandler handler, SslError error) {
        ui.post(() -> {
            if (Prefs.get(this).ignoreSsl()) {
                handler.proceed();
                return;
            }
            String msg = "Connection to " + (error != null && error.getUrl() != null ? Urls.host(error.getUrl()) : "this site")
                    + " is not secure: " + (error != null ? sslReason(error.getPrimaryError()) : "certificate error") + "\nProceed anyway?";
            Dialogs.build(this).title("Be careful").message(msg + "\n\nBe careful, ignoring ssl certificate warnings may make connection to website insecure.")
                    .negative("Go back", () -> {
                        try {
                            handler.cancel();
                        } catch (Throwable ignored) {
                        }
                    }).positive("Continue", () -> {
                        try {
                            handler.proceed();
                        } catch (Throwable ignored) {
                        }
                    }).cancelable(false).show();
        });
    }

    private static String sslReason(int e) {
        switch (e) {
            case SslError.SSL_EXPIRED:
                return "Certificate is expired";
            case SslError.SSL_IDMISMATCH:
                return "Domain in certificate does not match the site domain";
            case SslError.SSL_NOTYETVALID:
                return "Certificate is not yet valid";
            case SslError.SSL_UNTRUSTED:
                return "Certificate is not trusted";
            case SslError.SSL_DATE_INVALID:
                return "Date of certificate is invalid";
            default:
                return "Certificate is invalid";
        }
    }

    @Override
    public void onShowFileChooser(BrowserTab tab, ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params) {
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
        }
        filePathCallback = callback;
        try {
            Intent intent = params.createIntent();
            if (params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            startActivityForResult(Intent.createChooser(intent, "File chooser"), REQ_FILE);
        } catch (Exception e) {
            filePathCallback = null;
            callback.onReceiveValue(null);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE) {
            if (filePathCallback != null) {
                Uri[] results = null;
                if (resultCode == Activity.RESULT_OK && data != null) {
                    if (data.getClipData() != null) {
                        int n = data.getClipData().getItemCount();
                        results = new Uri[n];
                        for (int i = 0; i < n; i++) results[i] = data.getClipData().getItemAt(i).getUri();
                    } else if (data.getData() != null) {
                        results = new Uri[]{data.getData()};
                    }
                }
                filePathCallback.onReceiveValue(results);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    public void onCustomView(BrowserTab tab, View view, WebChromeClient.CustomViewCallback callback) {
        ui.post(() -> {
            if (customView != null) {
                try {
                    callback.onCustomViewHidden();
                } catch (Throwable ignored) {
                }
                return;
            }
            customView = view;
            customViewCallback = callback;
            fullscreenContainer.removeAllViews();
            if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
            fullscreenContainer.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
            fullscreenContainer.setVisibility(View.VISIBLE);
            fullscreenContainer.bringToFront();
            hideSystemBars();
        });
    }

    @Override
    public void onHideCustomView(BrowserTab tab) {
        ui.post(this::exitCustomView);
    }

    public void exitCustomView() {
        if (customView == null) return;
        fullscreenContainer.removeAllViews();
        fullscreenContainer.setVisibility(View.GONE);
        customView = null;
        try {
            if (customViewCallback != null) customViewCallback.onCustomViewHidden();
        } catch (Throwable ignored) {
        }
        customViewCallback = null;
        restoreSystemBars();
        Ui.applySystemBarIcons(this);
    }

    @Override
    public void onFindResult(BrowserTab tab, int matches, int current) {
        ui.post(() -> {
            if (!findVisible) return;
            findCount.setText(matches <= 0 ? "0/0" : (current + 1) + "/" + matches);
        });
    }

    @Override
    public void onPermissionRequest(BrowserTab tab, PermissionRequest request) {
        ui.post(() -> {
            if (request == null) return;
            try {
                boolean ok = true;
                for (String r : request.getResources()) {
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                        ok &= checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
                    } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                        ok &= checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
                    }
                }
                if (ok) request.grant(request.getResources());
                else request.deny();
            } catch (Throwable ignored) {
            }
        });
    }

    @Override
    public void onRenderGone(BrowserTab tab) {
        ui.post(() -> {
            try {
                boolean wasCurrent = tab == currentTab();
                tab.recreate();
                if (wasCurrent && tab.web != null) {
                    webContainer.removeAllViews();
                    webContainer.addView(tab.web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                }
            } catch (Throwable ignored) {
            }
        });
    }

    @Override
    public void onDownloadsChanged() {
        String json = InternalPages.downloadsJson(this);
        String js = "(function(){if(window.__jumpUpdateDownloads)window.__jumpUpdateDownloads(" + json + ");})()";
        for (BrowserTab t : allTabs()) {
            if (t == null || t.url == null || !t.loaded) continue;
            if (InternalPages.isPageUrl(t.url, "downloads")) t.evaluate(js, null);
        }
    }

    // ---- find bar -----------------------------------------------------------------------
    public void showFindBar() {
        if (findBar == null) return;
        findVisible = true;
        findBar.setVisibility(View.VISIBLE);
        findBar.setAlpha(0f);
        findBar.animate().alpha(1f).setDuration(160).start();
        findInput.requestFocus();
        findInput.postDelayed(() -> {
            try {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(findInput, InputMethodManager.SHOW_IMPLICIT);
            } catch (Throwable ignored) {
            }
        }, 80);
        BrowserTab t = currentTab();
        if (t != null && !TextUtils.isEmpty(findInput.getText())) t.findInPage(findInput.getText().toString());
    }

    public void hideFindBar() {
        findVisible = false;
        lastFindKey = "";
        BrowserTab t = currentTab();
        if (t != null) t.exitFind();
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(findInput.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        findBar.animate().alpha(0f).setDuration(140).withEndAction(() -> findBar.setVisibility(View.GONE)).start();
        findInput.setText("");
        findCount.setText("");
    }

    private void findStep(boolean forward) {
        BrowserTab t = currentTab();
        if (t == null || TextUtils.isEmpty(findInput.getText())) return;
        t.findNext(forward);
    }

    // ---- fullscreen / system bars -------------------------------------------------------
    public void toggleFullscreen() {
        fullscreen = !fullscreen;
        fullscreenFromSetting = false;
        resetToolbarsImmediately();
        layoutChrome();
        if (fullscreen) {
            hideSystemBars();
            if (tabPanel != null && tabPanel.isShowing()) tabPanel.dismiss();
        } else {
            restoreSystemBars();
            Ui.applySystemBarIcons(this);
        }
    }

    private void applyImmersive() {
        if (inFullscreen() || customView != null) hideSystemBars();
    }

    public void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    public void restoreSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) c.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
        applyInsets(getWindow().getDecorView().getRootWindowInsets());
    }

    // ---- night mode / recreate ----------------------------------------------------------
    public void setNightMode(int mode) {
        Prefs.get(this).setNightMode(mode);
        recreate();
    }

    public void toggleNight() {
        setNightMode(Theme.isNight(this) ? 1 : 2);
    }

    // ---- back handling ------------------------------------------------------------------
    public void onBack() {
        if (customView != null) {
            exitCustomView();
            return;
        }
        if (gameMode) {
            gameMode = false;
            fullscreen = false;
            layoutChrome();
            restoreSystemBars();
            Ui.applySystemBarIcons(this);
            return;
        }
        if (fullscreen) {
            toggleFullscreen();
            return;
        }
        if (findVisible) {
            hideFindBar();
            return;
        }
        if (searchOverlay.isShowing()) {
            searchOverlay.hide();
            return;
        }
        if (menuSheet.isShowing()) {
            menuSheet.dismiss();
            return;
        }
        if (tabPanel.isShowing()) {
            tabPanel.dismiss();
            return;
        }
        if (memoMode) {
            memoMode = false;
            return;
        }
        if (customTabMode) {
            BrowserTab ct = currentTab();
            if (ct != null && ct.canGoBack()) ct.goBack();
            else closeCustomTab();
            return;
        }
        BrowserTab t = currentTab();
        if (t != null && t.canGoBack()) {
            t.goBack();
            return;
        }
        if (t != null && t.opener != null && t.opener != t && space().contains(t.opener)) {
            BrowserTab opener = t.opener;
            lastBackPress = 0;
            int idx = currentIndex();
            if (idx >= 0) closeTab(idx);
            if (space().contains(opener)) selectTab(opener);
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackPress < 2200) {
            onExit();
        } else {
            lastBackPress = now;
            Ui.toast(this, "Press one more time to exit");
        }
    }

    // ---- JS bridge ----------------------------------------------------------------------
    @Override
    public void onBridgeMessage(BrowserTab tab, String json) {
        ui.post(() -> handleBridge(tab, json));
    }

    @Override
    public void onContextLink(BrowserTab tab, String url) {
        ui.post(() -> {
            if (menuSheet.isShowing()) menuSheet.dismiss();
            SiteSheets.showLinkMenu(this, tab, url);
        });
    }

    @Override
    public void onContextImage(BrowserTab tab, String imageUrl) {
        ui.post(() -> {
            if (menuSheet.isShowing()) menuSheet.dismiss();
            SiteSheets.showImageMenu(this, tab, imageUrl);
        });
    }

    @Override
    public void onContextLinkImage(BrowserTab tab, String linkUrl, String imageUrl) {
        ui.post(() -> {
            if (menuSheet.isShowing()) menuSheet.dismiss();
            SiteSheets.showLinkImageMenu(this, tab, linkUrl, imageUrl);
        });
    }

    @Override
    public void onPageScrolled(BrowserTab tab, int scrollY, int deltaY) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            ui.post(() -> onPageScrolled(tab, scrollY, deltaY));
            return;
        }
        if (destroyed || tab != currentTab() || inFullscreen() || toolbarAnimator != null) return;
        if (scrollY <= 0 && toolbarsHidden) {
            autoHideAccum = 0;
            setToolbarsHidden(false);
            return;
        }
        int mode = Prefs.get(this).autoHide();
        if (mode != 1 || deltaY == 0) return;
        if (findVisible || (searchOverlay != null && searchOverlay.isShowing())
                || (tabPanel != null && tabPanel.isShowing())
                || (menuSheet != null && menuSheet.isShowing())) return;
        if ((deltaY > 0) != (autoHideAccum > 0)) autoHideAccum = 0;
        autoHideAccum += deltaY;
        if (toolbarsHidden) {
            if (autoHideAccum < -20) {
                autoHideAccum = 0;
                setToolbarsHidden(false);
            }
        } else if (autoHideAccum > 20 && scrollY > 0) {
            autoHideAccum = 0;
            setToolbarsHidden(true);
        }
    }

    @Override
    public void onPageTapped(BrowserTab tab) {
        ui.post(() -> {
            if (destroyed || tab != currentTab() || inFullscreen() || toolbarAnimator != null) return;
            if (Prefs.get(this).autoHide() != 2) return;
            if (findVisible || (searchOverlay != null && searchOverlay.isShowing())
                    || (tabPanel != null && tabPanel.isShowing())
                    || (menuSheet != null && menuSheet.isShowing())) return;
            setToolbarsHidden(!toolbarsHidden);
        });
    }

    @Override
    public void onSniffed(BrowserTab tab) {
        ui.post(() -> {
            if (destroyed || tab != currentTab()) return;
            updateSniffButton(tab);
        });
    }

    private void setToolbarsHidden(boolean hidden) {
        if (toolbarsHidden == hidden && toolbarAnimator == null
                && Math.abs(toolbarHideFraction - (hidden ? 1f : 0f)) < 0.001f) return;
        toolbarsHidden = hidden;
        autoHideAccum = 0;
        float target = hidden ? 1f : 0f;
        cancelToolbarAnimator();
        if (Math.abs(toolbarHideFraction - target) < 0.001f) {
            toolbarHideFraction = target;
            layoutChrome();
            return;
        }
        ValueAnimator anim = ValueAnimator.ofFloat(toolbarHideFraction, target);
        anim.setDuration(260);
        anim.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
        anim.addUpdateListener(a -> {
            if (toolbarAnimator == a) {
                toolbarHideFraction = (float) a.getAnimatedValue();
                layoutChrome();
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                if (toolbarAnimator == anim) {
                    toolbarAnimator = null;
                    toolbarHideFraction = target;
                    layoutChrome();
                }
            }
        });
        toolbarAnimator = anim;
        anim.start();
    }

    private void cancelToolbarAnimator() {
        ValueAnimator a = toolbarAnimator;
        toolbarAnimator = null;
        if (a != null) {
            a.removeAllUpdateListeners();
            a.removeAllListeners();
            a.cancel();
        }
    }

    private void resetToolbarsImmediately() {
        cancelToolbarAnimator();
        toolbarsHidden = false;
        toolbarHideFraction = 0f;
        autoHideAccum = 0;
    }

    private void handleBridge(BrowserTab tab, String json) {
        try {
            JSONObject o = new JSONObject(json);
            int action = o.optInt("action", 0);
            switch (action) {
                case 106:
                    onSuggestionQuery(tab, o.optString("text", ""));
                    break;
                case 201:
                case 202:
                case 203:
                    Features.onInternalAction(this, tab, action, o);
                    break;
                case 301: {
                    if (tab.isHttpPage()) Data.get(this).clearSniffed(tab.currentUrl());
                    synchronized (tab.sniffed) {
                        tab.sniffed.clear();
                    }
                    JSONArray arr = o.optJSONArray("items");
                    if (arr != null) {
                        for (int i = 0; i < arr.length() && tab.sniffed.size() < 200; i++) {
                            JSONObject it = arr.optJSONObject(i);
                            if (it != null) {
                                String u = it.optString("u", "");
                                if (!u.isEmpty()) tab.addSniffed(u, it.optString("t", ""));
                            }
                        }
                    }
                    if (tab.sniffed.isEmpty()) Ui.toast(this, "This site does not support resource sniffing");
                    else openResources(tab);
                    break;
                }
                case 302:
                    Features.onMarkAdResult(this, tab, o);
                    break;
                case 800:
                    Passwords.handleSubmit(this, tab, o);
                    break;
                case 801:
                    Passwords.handleFill(this, tab);
                    break;
                case 303: {
                    JSONArray arr = o.optJSONArray("items");
                    if (arr != null) {
                        for (int i = 0; i < arr.length() && tab.sniffed.size() < 200; i++) {
                            JSONObject it = arr.optJSONObject(i);
                            if (it == null) continue;
                            String u = it.optString("u", "");
                            if (u.isEmpty()) continue;
                            tab.addSniffed(u, it.optString("t", ""));
                        }
                    }
                    if (tab == currentTab()) updateSniffButton(tab);
                    break;
                }
                case 350:
                    if (!o.optBoolean("ok", true)) {
                        Ui.toast(this, o.optString("msg", "It cannot work on this site."));
                    } else {
                        tab.readerOn = true;
                    }
                    break;
                case 501:
                    Features.saveBase64Download(this, o.optString("name", "download"), o.optString("mime", "application/octet-stream"), o.optString("b64", ""));
                    break;
                case 601:
                    Features.copyImageFromBase64(this, o.optString("b64", ""));
                    break;
                case 701:
                    Features.onTranslateText(this, tab, o);
                    break;
                default:
                    break;
            }
        } catch (Throwable ignored) {
        }
    }

    private void onSuggestionQuery(BrowserTab tab, String text) {
        final Prefs p = Prefs.get(this);
        final int engine = p.searchEngine();
        final String q = text == null ? "" : text.trim();
        if (q.isEmpty() || p.searchSuggestion() == 0) return;
        io.execute(() -> {
            List<String> out = new ArrayList<>();
            try {
                String url = Engines.suggestUrl(MainActivity.this, engine, q);
                if (url != null) {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(3500);
                    c.setReadTimeout(3500);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");
                    if (c.getResponseCode() == 200) {
                        StringBuilder sb = new StringBuilder();
                        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                            String l;
                            while ((l = r.readLine()) != null) sb.append(l);
                        }
                        out.addAll(Engines.parseSuggestions(engine, sb.toString()));
                    }
                    c.disconnect();
                }
            } catch (Throwable ignored) {
            }
            final List<String> res = out.size() > 10 ? new ArrayList<>(out.subList(0, 10)) : out;
            ui.post(() -> {
                if (tab.isHome() && tab == currentTab()) {
                    JSONArray arr = new JSONArray();
                    for (String s : res) arr.put(s);
                    tab.evaluate("window.OpenSuggestion&&window.OpenSuggestion.pushSuggestions(" + arr + ");", null);
                }
            });
        });
    }

    // ---- theme helper for child activities ----------------------------------------------
    public static void startSettings(Activity a, String page) {
        Intent i = new Intent(a, SettingsActivity.class);
        if (page != null) i.putExtra("page", page);
        PageTransitions.prepareBelow(a);
        a.startActivity(i);
        a.overridePendingTransition(0, 0);
    }

    public static void startCustomize(Activity a) {
        PageTransitions.prepareBelow(a);
        a.startActivity(new Intent(a, CustomizeActivity.class));
        a.overridePendingTransition(0, 0);
    }

    public static void startAddons(Activity a) {
        startAddons(a, null);
    }

    public static void startAddons(Activity a, Uri uri) {
        PageTransitions.prepareBelow(a);
        Intent i = new Intent(a, AddonsActivity.class);
        if (uri != null) i.setData(uri);
        a.startActivity(i);
        a.overridePendingTransition(0, 0);
    }


    public static void finishSlide(Activity a) {
        a.finish();
        a.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
