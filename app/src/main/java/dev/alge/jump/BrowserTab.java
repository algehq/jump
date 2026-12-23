package dev.alge.jump;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Message;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** One browser tab: a WebView plus its clients, state and page-level injections. */
public final class BrowserTab {
    public static final String INTERNAL_BASE = "https://jump.internal/";

    public interface Host {
        Context context();

        void onTabState(BrowserTab tab);

        void onTabProgress(BrowserTab tab, int progress);

        void onInternalAction(BrowserTab tab, String action, String data);

        void openInternalPage(String url);

        void openSearch(BrowserTab tab, String query, boolean fromAddressBar);

        void requestNewTab(BrowserTab source, String url, boolean background, boolean incognito, boolean foregroundFromWindow, Message resultMsg);

        void onDownloadRequested(BrowserTab tab, String url, String userAgent, String contentDisposition, String mime);

        void onSslError(BrowserTab tab, SslErrorHandler handler, SslError error);

        void onShowFileChooser(BrowserTab tab, ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params);

        void onCustomView(BrowserTab tab, View view, WebChromeClient.CustomViewCallback callback);

        void onHideCustomView(BrowserTab tab);

        void onFindResult(BrowserTab tab, int matches, int current);

        void onPermissionRequest(BrowserTab tab, PermissionRequest request);

        void onRenderGone(BrowserTab tab);

        void onBlocked(BrowserTab tab, String url);

        void onBridgeMessage(BrowserTab tab, String json);

        void onContextLink(BrowserTab tab, String url);

        void onContextImage(BrowserTab tab, String imageUrl);

        void onPageScrolled(BrowserTab tab, int scrollY, int deltaY);

        void onPageTapped(BrowserTab tab);

        void onSniffed(BrowserTab tab);
    }

    public WebView web;
    public boolean incognito;
    public boolean desktop;
    public String url = "about:home";
    public String title = "Homepage";
    public int progress;
    public final AtomicInteger blockedCount = new AtomicInteger();
    public boolean imagesBlocked;
    public boolean isInternal;
    public boolean loading;
    public boolean loaded;
    public String pendingUrl;
    public boolean readerOn;
    public long createdAt = System.currentTimeMillis();
    public boolean isForeground;
    public BrowserTab opener;
    public boolean sniffDismissed;
    public final List<String> networkLog = Collections.synchronizedList(new ArrayList<>());
    public final List<String[]> sniffed = Collections.synchronizedList(new ArrayList<>());
    private final Host host;
    private boolean failed;
    private boolean errorPage;
    private String failedUrl;
    private int cachedSiteFlags = 0;
    private String settingsSite = "";
    private static final Pattern MEDIA_URL = Pattern.compile("(?i)\\.(mp4|m4v|webm|mkv|mov|avi|flv|m3u8|mp3|m4a|aac|ogg|oga|wav|flac)(?:[?#]|$)");

    public BrowserTab(Host host, boolean incognito) {
        this.host = host;
        this.incognito = incognito;
    }

    /** Creates the tab's WebView on demand so lazy tabs cost no renderer memory. */
    public WebView ensureWeb() {
        if (web == null) {
            web = createWebView();
            applyPageSettings();
        }
        return web;
    }

    public boolean hasWeb() {
        return web != null;
    }

    public Context ctx() {
        return host.context();
    }

    /** Tabs keep their WebView when entering/leaving incognito; only the privacy flag flips. */
    public void setIncognito(boolean value) {
        incognito = value;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private WebView createWebView() {
        Context c = ctx();
        WebView w = new WebView(c);
        w.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        w.setBackgroundColor(Theme.bg(c));
        w.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        w.setVerticalScrollBarEnabled(true);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadsImagesAutomatically(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setGeolocationEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)) {
                WebSettingsCompat.setBackForwardCacheEnabled(s, true);
            }
        } catch (Throwable ignored) {
        }
        s.setTextZoom(Prefs.get(c).textSize());
        s.setUserAgentString(Ua.preset(c, Prefs.get(c).uaChoice()));
        if (Prefs.get(c).webDebug()) WebView.setWebContentsDebuggingEnabled(true);
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            try {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, Theme.isNight(c) && Prefs.get(c).forceDark());
            } catch (Throwable ignored) {
            }
        }
        Cookies.applyToWebView(c, w);
        w.setWebViewClient(new TabClient());
        w.setWebChromeClient(new TabChrome());
        w.addJavascriptInterface(new Bridge(), "jump");
        w.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) ->
                host.onDownloadRequested(BrowserTab.this, url, userAgent, contentDisposition, mimetype));
        w.setOnScrollChangeListener((v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            if (scrollY != oldScrollY) host.onPageScrolled(BrowserTab.this, scrollY, scrollY - oldScrollY);
        });
        final float[] down = new float[2];
        final long[] downTime = new long[1];
        w.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                down[0] = ev.getX();
                down[1] = ev.getY();
                downTime[0] = System.currentTimeMillis();
            } else if (action == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - down[0];
                float dy = ev.getY() - down[1];
                if (System.currentTimeMillis() - downTime[0] < 350 && dx * dx + dy * dy < 144f) {
                    try {
                        WebView.HitTestResult r = w.getHitTestResult();
                        int type = r == null ? WebView.HitTestResult.UNKNOWN_TYPE : r.getType();
                        if (type == WebView.HitTestResult.UNKNOWN_TYPE) host.onPageTapped(BrowserTab.this);
                    } catch (Throwable ignored) {
                    }
                }
            }
            return false;
        });
        w.setOnLongClickListener(v -> {
            try {
                WebView.HitTestResult r = w.getHitTestResult();
                if (r == null) return false;
                int type = r.getType();
                String extra = r.getExtra();
                if (type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE && extra != null) {
                    if (isHome() && extra.startsWith("data:image/")) return true;
                    host.onContextImage(BrowserTab.this, extra);
                    return true;
                }
                if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE && extra != null) {
                    if (isHome() && "jump://bookmarks".equals(extra)) return true;
                    host.onContextLink(BrowserTab.this, extra);
                    return true;
                }
                if (type == WebView.HitTestResult.IMAGE_TYPE && extra != null) {
                    if (isHome() && extra.startsWith("data:image/")) return true;
                    host.onContextImage(BrowserTab.this, extra);
                    return true;
                }
                if (type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
                    return true;
                }
            } catch (Throwable ignored) {
            }
            return false;
        });
        return w;
    }

    /** Lazy tabs are only created when first shown. */
    public void ensureLoaded() {
        if (loaded) return;
        String target = pendingUrl;
        pendingUrl = null;
        load(target == null ? "about:home" : target);
    }

    private final class Bridge {
        @android.webkit.JavascriptInterface
        public void postMessage(String secret, String json) {
            try {
                if (secret == null || !secret.equals(JumpApp.bridgeSecret(ctx()))) return;
                host.onBridgeMessage(BrowserTab.this, json);
            } catch (Throwable ignored) {
            }
        }
    }

    /** Recreates the WebView after a renderer crash and reloads the last URL. */
    public void recreate() {
        String last = url;
        boolean desk = desktop;
        ViewGroup parent = web != null && web.getParent() instanceof ViewGroup ? (ViewGroup) web.getParent() : null;
        int idx = parent != null ? parent.indexOfChild(web) : -1;
        if (web != null) {
            if (parent != null) parent.removeView(web);
            try {
                web.stopLoading();
                web.destroy();
            } catch (Throwable ignored) {
            }
            web = null;
        }
        web = createWebView();
        desktop = desk;
        applyPageSettings();
        if (parent != null) {
            parent.addView(web, Math.min(Math.max(0, idx), parent.getChildCount()),
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (last == null || InternalPages.isInternalUrl(last) || last.startsWith("jump://")) last = "about:home";
        load(last);
    }

    public void destroy() {
        try {
            if (web != null) {
                if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
                web.stopLoading();
                web.destroy();
            }
        } catch (Throwable ignored) {
        }
        web = null;
    }

    public void pause() {
        if (web != null) {
            try {
                web.onPause();
            } catch (Throwable ignored) {
            }
        }
    }

    public void resume() {
        if (web != null) {
            try {
                web.onResume();
            } catch (Throwable ignored) {
            }
        }
    }

    public void load(String target) {
        if (target == null || target.isEmpty()) target = "about:home";
        if (InternalPages.isPageUrl(target, "addons")) {
            host.onInternalAction(this, "jump://addons", null);
            return;
        }
        if ((target.startsWith("jump://") || target.startsWith("v://"))
                && !target.equals("jump://home") && !target.equals("v://home")
                && !InternalPages.isInternalUrl(target) && !InternalPages.handles(target)) {
            // non-page internal commands
            host.onInternalAction(this, target, null);
            return;
        }
        ensureWeb();
        loaded = true;
        failed = false;
        errorPage = false;
        failedUrl = null;
        readerOn = false;
        if (target.equals("about:home") || target.equals("jump://home") || target.equals("v://home")) {
            isInternal = true;
            url = "about:home";
            title = "Homepage";
            desktop = false;
            loading = true;
            progress = 0;
            applyPageSettings();
            web.loadUrl(INTERNAL_BASE + "home");
            host.onTabState(this);
            return;
        }
        if (InternalPages.isInternalUrl(target)) {
            String publicUrl = InternalPages.toPublicUrl(target);
            if ("about:home".equals(publicUrl)) {
                load("about:home");
                return;
            }
            isInternal = true;
            url = publicUrl;
            loading = true;
            progress = 0;
            applyPageSettings();
            web.loadUrl(InternalPages.normalizeInternalUrl(target));
            host.onTabState(this);
            return;
        }
        if (InternalPages.handles(target)) {
            isInternal = true;
            String publicUrl = InternalPages.toPublicUrl(target);
            url = publicUrl;
            loading = true;
            progress = 0;
            applyPageSettings();
            web.loadUrl(InternalPages.toInternalUrl(publicUrl));
            host.onTabState(this);
            return;
        }
        isInternal = false;
        url = target;
        loading = true;
        progress = 0;
        applyPageSettings();
        Map<String, String> headers = new HashMap<>();
        if (Prefs.get(ctx()).dnt()) headers.put("DNT", "1");
        if (Prefs.get(ctx()).doNotSell()) {
            headers.put("Sec-GPC", "1");
            headers.put("X-GPC", "1");
        }
        web.loadUrl(target, headers);
        host.onTabState(this);
    }

    public void reload() {
        if (web == null) return;
        if (errorPage) {
            String retry = failedUrl != null && !failedUrl.isEmpty() ? failedUrl : url;
            if (retry != null && !retry.isEmpty()) load(retry);
            return;
        }
        if (isInternal || (url != null && (url.startsWith("about:") || url.startsWith("jump://") || InternalPages.isInternalUrl(url)))) {
            if ("about:home".equals(url) || "jump://home".equals(url)) {
                load("about:home");
            } else {
                loading = true;
                progress = 0;
                web.reload();
                host.onTabState(this);
            }
        } else {
            loading = true;
            progress = 0;
            web.reload();
            host.onTabState(this);
        }
    }

    public void stopLoading() {
        try {
            if (web != null) web.stopLoading();
        } catch (Throwable ignored) {
        }
        loading = false;
        progress = 100;
        host.onTabState(this);
    }

    public boolean canGoBack() {
        return web != null && web.canGoBack();
    }

    public boolean canGoForward() {
        return web != null && web.canGoForward();
    }

    public void goBack() {
        if (web != null && web.canGoBack()) web.goBack();
    }

    public void goForward() {
        if (web != null && web.canGoForward()) web.goForward();
    }

    public void findNext(boolean forward) {
        if (web != null) web.findNext(forward);
    }

    public String currentUrl() {
        if (isInternal && "about:home".equals(url)) return "about:home";
        return url == null ? "" : url;
    }

    /** Public-facing URL (internal pages use clean about:/jump:// schemes). */
    public String displayUrl() {
        if (url == null) return "";
        if (InternalPages.isInternalUrl(url)) return InternalPages.toPublicUrl(url);
        return url;
    }

    public boolean isHome() {
        return "about:home".equals(url) || "jump://home".equals(url)
                || (url != null && url.startsWith(INTERNAL_BASE + "home"));
    }

    public boolean isBookmarksPage() {
        return InternalPages.isPageUrl(url, "bookmarks");
    }

    /** Re-applies UA, JS, text zoom, image blocking and dark mode for the current page. */
    public void applyPageSettings() {
        applyPageSettings(url == null ? "" : url);
    }

    private void applyPageSettings(String target) {
        if (web == null) return;
        Context c = ctx();
        Prefs p = Prefs.get(c);
        WebSettings s = web.getSettings();
        cachedSiteFlags = SiteConf.flags(c, target);
        settingsSite = Urls.siteKey(target);
        boolean js = (cachedSiteFlags & SiteConf.JS_OFF) == 0;
        s.setJavaScriptEnabled(js);
        s.setTextZoom(p.textSize());
        s.setUserAgentString(Ua.forTab(c, target, desktop));
        boolean noImages = (imagesBlocked || (cachedSiteFlags & SiteConf.IMAGES_BLOCK) != 0) && Urls.isHttp(target);
        s.setLoadsImagesAutomatically(!noImages);
        s.setBlockNetworkImage(noImages);
        if ((cachedSiteFlags & SiteConf.COOKIES_BLOCK) != 0 && Urls.isHttp(target)) {
            Cookies.clearForUrl(target);
        }
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, Theme.isNight(c) && Prefs.get(c).forceDark());
            }
        } catch (Throwable ignored) {
        }
    }

    private boolean siteAdBlockOff() {
        return (cachedSiteFlags & SiteConf.ADBLOCK_OFF) != 0;
    }

    /** Applies the optional night brightness filter to the current page and removes it in day mode. */
    public void applyNightFilter() {
        if (web == null || !isHttpPage()) return;
        Context c = ctx();
        boolean night = Theme.isNight(c);
        int filter = Prefs.get(c).getInt("nightfilter", night ? 77 : 0);
        if (night && filter > 0 && filter < 255) {
            String js = "(function(){try{var e=document.getElementById('__jump_night_filter');if(!e){e=document.createElement('style');e.id='__jump_night_filter';(document.head||document.documentElement).appendChild(e);}e.textContent='html{filter:brightness(" + (1.0f - filter / 255f) + ");}';}catch(e){}})();";
            evaluate(js, null);
        } else {
            evaluate("(function(){var e=document.getElementById('__jump_night_filter');if(e)e.remove();})();", null);
        }
    }

    /** Injects login capture and the saved-password fill chip on HTTP pages. */
    public void applyPasswordTools() {
        if (web == null || !isHttpPage() || incognito) return;
        Prefs p = Prefs.get(ctx());
        if (!p.savedPasswords()) return;
        String site = Urls.siteKey(url);
        if (!Passwords.neverSave(ctx(), site)) evaluate(Passwords.CAPTURE_JS, null);
        if (!Data.get(ctx()).passwordsForSite(site).isEmpty()) evaluate(Passwords.FILL_CHIP_JS, null);
    }

    /** Runs the automatic media scan when the auto-sniffer setting is enabled. */
    public void applyAutoSniff() {
        if (web == null || !isHttpPage()) return;
        if (Prefs.get(ctx()).autoSniffer()) evaluate(Js.AUTO_SNIFF, null);
    }

    /** Applies or restores viewport zoom restrictions for the force-zoom setting. */
    public void applyForceZoom() {
        if (web == null || !isHttpPage()) return;
        evaluate(Js.forceZoom(Prefs.get(ctx()).forceZoom()), null);
    }

    public void setDesktop(boolean on) {
        desktop = on;
        if (web == null) return;
        applyPageSettings();
        web.reload();
    }

    public void setTextZoom() {
        if (web != null) web.getSettings().setTextZoom(Prefs.get(ctx()).textSize());
    }

    public void setImagesBlocked(boolean blocked) {
        imagesBlocked = blocked;
        if (web == null) return;
        applyPageSettings();
        web.reload();
    }

    public boolean imagesBlocked() {
        return imagesBlocked || SiteConf.has(ctx(), url, SiteConf.IMAGES_BLOCK);
    }

    public void evaluate(String js, ValueCallback<String> cb) {
        if (web == null) return;
        try {
            web.evaluateJavascript(js, cb);
        } catch (Throwable ignored) {
        }
    }

    public void injectCss(String css) {
        if (css == null || css.isEmpty()) return;
        String js = "(function(){var s=document.getElementById('__jump_style');if(!s){s=document.createElement('style');s.id='__jump_style';(document.head||document.documentElement).appendChild(s);}s.textContent+=" + HomePage.jsString(css) + ";})();";
        evaluate(js, null);
    }

    public void injectJs(String code) {
        if (code == null || code.isEmpty()) return;
        evaluate("(function(){" + code + "\n})();", null);
    }

    /** Injects a stylesheet owned by an extension add-on (one style element per add-on). */
    public void injectAddonCss(String styleId, String css) {
        if (css == null || css.isEmpty()) return;
        String id = styleId == null ? "__jump_addon_css" : styleId;
        String js = "(function(){try{var s=document.getElementById(" + org.json.JSONObject.quote(id)
                + ");if(!s){s=document.createElement('style');s.id=" + org.json.JSONObject.quote(id)
                + ";(document.head||document.documentElement).appendChild(s);}s.textContent=" + org.json.JSONObject.quote(css)
                + ";}catch(e){}})();";
        evaluate(js, null);
    }

    /** Injects extension add-on JavaScript wrapped so one add-on cannot break the page. */
    public void injectAddonJs(String code) {
        if (code == null || code.isEmpty()) return;
        evaluate("(function(){try{\n" + code
                + "\n}catch(e){try{console.error('Jump addon error:',e);}catch(_){}}})();", null);
    }

    /** Scripts, cosmetic filters and per-site CSS to run once a page finishes. */
    void onPageReady() {
        Context c = ctx();
        if (!Urls.isHttp(url) && !isInternal) {
            // still allow cosmetic css on internal pages? no
        }
        if (Prefs.get(c).adBlock() && isHttpPage() && !AdBlock.siteDisabled(c, url)) {
            String css = AdBlock.get(c).cosmeticCss(url);
            if (!css.isEmpty()) injectCss(css);
        }
        if (isHttpPage()) {
            if (Prefs.get(c).scriptsEnabled()) injectUserScripts();
            Inject.applyNightAndMedia(this);
            AddonManager.get(c).injectExtensions(this);
            applyForceZoom();
            applyAutoSniff();
            applyPasswordTools();
        }
        evaluate("window.__jumpApply && window.__jumpApply();", null);
    }

    public boolean isHttpPage() {
        return url != null && (url.startsWith("http://") || url.startsWith("https://")) && !InternalPages.isInternalUrl(url);
    }

    private void injectUserScripts() {
        String host = Urls.host(url);
        for (Data.Script s : Data.get(ctx()).scripts()) {
            if (!s.enabled) continue;
            if (!matchesScript(s, url, host)) continue;
            String wrapped = "(function(){\n" + s.code + "\n})();";
            evaluate(wrapped, null);
        }
    }

    private static boolean matchesScript(Data.Script s, String url, String host) {
        String m = s.matches == null || s.matches.trim().isEmpty() ? "*://*/*" : s.matches;
        for (String line : m.split("[\\n,]+")) {
            String pat = line.trim();
            if (pat.isEmpty()) continue;
            if (pat.equals("*") || pat.equals("*://*/*") || pat.equals("<all_urls>")) return true;
            if (pat.equals("*://*/*") || pat.equals("*://*")) return true;
            String p = pat;
            if (p.matches("\\*://\\*/\\.?")) return true;
            // very small match-pattern implementation: scheme://host/path
            String rest = p;
            String scheme = "*";
            int i = p.indexOf("://");
            if (i > 0) {
                scheme = p.substring(0, i);
                rest = p.substring(i + 3);
            }
            if (scheme.equals("http") && !url.startsWith("http://")) continue;
            if (scheme.equals("https") && !url.startsWith("https://")) continue;
            int slash = rest.indexOf('/');
            String phost = slash >= 0 ? rest.substring(0, slash) : rest;
            String ppath = slash >= 0 ? rest.substring(slash) : "/*";
            if (phost.startsWith("*.")) {
                String base = phost.substring(2);
                if (!(host.equals(base) || host.endsWith("." + base))) continue;
            } else if (!phost.equals("*") && !host.equalsIgnoreCase(phost)) {
                continue;
            }
            String regex = ("^" + ppath.replace(".", "\\.").replace("*", ".*") + "$");
            String path = Uri.parse(url).getEncodedPath();
            if (path == null || path.isEmpty()) path = "/";
            if (path.matches(regex)) return true;
        }
        return false;
    }

    public void findInPage(String q) {
        if (web == null) return;
        web.setFindListener((activeMatchOrdinal, numberOfMatches, isDoneCounting) -> host.onFindResult(this, numberOfMatches, activeMatchOrdinal));
        if (q == null || q.isEmpty()) {
            web.clearMatches();
            host.onFindResult(this, 0, 0);
        } else {
            web.findAllAsync(q);
        }
    }

    public void clearFind() {
        if (web != null) web.clearMatches();
    }

    public void exitFind() {
        try {
            if (web != null) {
                web.clearMatches();
                web.setFindListener(null);
            }
        } catch (Throwable ignored) {
        }
    }

    // ---- Clients ------------------------------------------------------------------------
    private class TabClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleNavigation(request.getUrl().toString(), request.isForMainFrame());
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean shouldOverrideUrlLoading(WebView view, String target) {
            return handleNavigation(target, true);
        }

        @Override
        public void onPageStarted(WebView view, String target, Bitmap favicon) {
            super.onPageStarted(view, target, favicon);
            if (errorPage) {
                isInternal = true;
                loading = false;
                host.onTabState(BrowserTab.this);
                return;
            }
            loading = true;
            failed = false;
            boolean internalTarget = target != null && (InternalPages.isInternalUrl(target) || target.startsWith("jump://"));
            if (!internalTarget) {
                synchronized (sniffed) {
                    sniffed.clear();
                }
                sniffDismissed = false;
                if (Urls.isHttp(target)) {
                    List<String[]> saved = Data.get(ctx()).sniffedForPage(target);
                    if (!saved.isEmpty()) {
                        synchronized (sniffed) {
                            sniffed.addAll(saved);
                        }
                    }
                }
            }
            if (target != null) {
                boolean internal = InternalPages.isInternalUrl(target) || target.startsWith("jump://");
                if (internal) {
                    isInternal = true;
                    url = InternalPages.toPublicUrl(target);
                    if ("about:home".equals(url)) title = "Homepage";
                } else if (target.startsWith("about:")) {
                    isInternal = true;
                    url = target;
                } else {
                    isInternal = false;
                    url = target;
                }
                if (isHttpPage() && !Urls.siteKey(url).equals(settingsSite)) applyPageSettings(url);
            }
            host.onTabState(BrowserTab.this);
            host.onPageScrolled(BrowserTab.this, 0, -1);
        }

        private boolean matchesCurrent(String target) {
            if (target == null) return false;
            String cur = url == null ? "" : url;
            if (target.equals(cur)) return true;
            if (InternalPages.isInternalUrl(target) || target.startsWith("jump://")) {
                String pub = InternalPages.toPublicUrl(target);
                if (pub.equals(cur)) return true;
                if ("about:home".equals(cur) && "about:home".equals(pub)) return true;
            }
            return cur.startsWith(INTERNAL_BASE) && target.startsWith(INTERNAL_BASE);
        }

        @Override
        public void onPageCommitVisible(WebView view, String target) {
            super.onPageCommitVisible(view, target);
            // A back-forward-cache restore reports onPageStarted and onPageCommitVisible
            // but does not emit onPageFinished; clear the loading state here.
            if (loading && !failed && progress >= 100 && target != null && matchesCurrent(target)) {
                loading = false;
                host.onTabState(BrowserTab.this);
            }
        }

        @Override
        public void onPageFinished(WebView view, String target) {
            super.onPageFinished(view, target);
            if (errorPage) {
                loading = false;
                host.onTabState(BrowserTab.this);
                return;
            }
            // Ignore late onPageFinished events from a navigation we already replaced.
            if (loading && !failed && target != null && !matchesCurrent(target)) {
                return;
            }
            loading = false;
            if (target != null) {
                if (InternalPages.isInternalUrl(target) || target.startsWith("jump://")) {
                    url = InternalPages.toPublicUrl(target);
                    isInternal = true;
                } else {
                    url = target;
                }
                if (isHttpPage() && !Urls.siteKey(url).equals(settingsSite)) applyPageSettings(url);
            }
            if (failed) return;
            onPageReady();
            if ((cachedSiteFlags & SiteConf.COOKIES_BLOCK) != 0 && Urls.isHttp(url)) {
                Cookies.clearForUrl(url);
            }
            if (!incognito && !isInternal && Urls.isHttp(url)) {
                Data.get(ctx()).recordHistory(title, url);
            }
            host.onTabState(BrowserTab.this);
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String target, boolean isReload) {
            if (errorPage) return;
            if (target != null) {
                if (InternalPages.isInternalUrl(target) || target.startsWith("jump://")) {
                    url = InternalPages.toPublicUrl(target);
                    isInternal = true;
                } else if (!target.startsWith(INTERNAL_BASE)) {
                    if (url == null || !url.equals(target)) {
                        url = target;
                        isInternal = target.startsWith("about:");
                    }
                }
                if (isHttpPage() && !Urls.siteKey(url).equals(settingsSite)) applyPageSettings(url);
            }
            host.onTabState(BrowserTab.this);
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                String failedTarget = targetOf(request);
                if (failedTarget.isEmpty()) failedTarget = url == null ? "" : url;
                failed = true;
                errorPage = true;
                failedUrl = failedTarget;
                loading = false;
                int code = error != null ? error.getErrorCode() : 0;
                String desc = error != null && error.getDescription() != null ? error.getDescription().toString() : "Connection error";
                String shown = InternalPages.isInternalUrl(failedTarget) ? InternalPages.toPublicUrl(failedTarget) : failedTarget;
                String html = InternalPages.errorPage(shown, code, desc);
                isInternal = true;
                url = failedTarget;
                title = "Oops";
                web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
                host.onTabState(BrowserTab.this);
            }
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            if (Prefs.get(ctx()).ignoreSsl()) {
                handler.proceed();
            } else {
                host.onSslError(BrowserTab.this, handler, error);
            }
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            if (request == null || request.getUrl() == null) return null;
            String u = request.getUrl().toString();
            if (u.startsWith(INTERNAL_BASE)) {
                String prefix = INTERNAL_BASE;
                String path = u.substring(prefix.length());
                if (path.startsWith("favicon.ico") || path.startsWith("robots.txt")) {
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                }
                String html = null;
                try {
                    html = InternalPages.serve(ctx(), BrowserTab.this, path);
                } catch (Throwable t) {
                    android.util.Log.e("JumpBrowser", "internal page failed: " + path, t);
                }
                if (html != null) {
                    Map<String, String> headers = new HashMap<>();
                    headers.put("Cache-Control", "no-store");
                    WebResourceResponse r = new WebResourceResponse("text/html", "utf-8", 200, "OK", headers, new ByteArrayInputStream(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
                    return r;
                }
            }
            if (isHttpPage() && Prefs.get(ctx()).autoSniffer() && "GET".equalsIgnoreCase(request.getMethod())
                    && MEDIA_URL.matcher(u).find()) {
                if (recordSniffed(u, "media")) host.onSniffed(BrowserTab.this);
            }
            if (isHttpPage() && Prefs.get(ctx()).adBlock()) {
                if (AdBlock.get(ctx()).shouldBlock(u, url, siteAdBlockOff())) {
                    if (!request.isForMainFrame()) {
                        blockedCount.incrementAndGet();
                        host.onBlocked(BrowserTab.this, u);
                        addNetworkLog("BLOCK " + u);
                        return new WebResourceResponse("text/plain", "utf-8", 200, "OK", new HashMap<>(), new ByteArrayInputStream(new byte[0]));
                    }
                } else if (request.isForMainFrame() || "GET".equalsIgnoreCase(request.getMethod())) {
                    addNetworkLog((request.isForMainFrame() ? "DOC " : "REQ ") + request.getMethod() + " " + u);
                }
            }
            return null;
        }

        @Override
        public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
            host.onRenderGone(BrowserTab.this);
            return true;
        }
    }

    /** Adds a sniffed resource to this page's list and persists it for later visits. */
    public boolean addSniffed(String url, String type) {
        if (url == null || url.isEmpty()) return false;
        String page = isHttpPage() ? this.url : null;
        synchronized (sniffed) {
            for (String[] r : sniffed) {
                if (url.equals(r[0])) return false;
            }
            if (sniffed.size() >= 200) return false;
            sniffed.add(new String[]{url, type == null ? "" : type});
        }
        if (page != null) Data.get(ctx()).addSniffed(page, url, type == null ? "" : type);
        return true;
    }

    private boolean recordSniffed(String url, String type) {
        return addSniffed(url, type);
    }

    private void addNetworkLog(String line) {
        synchronized (networkLog) {
            networkLog.add(line);
            while (networkLog.size() > 200) networkLog.remove(0);
        }
    }

    private static String targetOf(WebResourceRequest r) {
        try {
            return r.getUrl().toString();
        } catch (Exception e) {
            return "";
        }
    }

    private boolean handleNavigation(String target, boolean mainFrame) {
        if (target == null) return false;
        String scheme = Urls.scheme(target).toLowerCase(Locale.ROOT);
        if (mainFrame && (scheme.equals("http") || scheme.equals("https"))) {
            String site = Urls.siteKey(target);
            if (!site.equals(settingsSite)) applyPageSettings(target);
        }
        if (target.startsWith("jump://") || target.startsWith("v://")) {
            if (target.startsWith("jump://open?")) {
                host.onInternalAction(this, target, null);
                return true;
            }
            if (target.startsWith("jump://reload")) {
                if (isInternal) reload();
                else web.reload();
                return true;
            }
            if (target.startsWith("jump://openfile") || target.startsWith("jump://savedfile") || target.startsWith("jump://download")) {
                host.onInternalAction(this, target, null);
                return true;
            }
            if (target.startsWith("jump://search")) {
                String q = Uri.parse(target).getQueryParameter("q");
                host.openSearch(this, q == null ? "" : q, false);
                return true;
            }
            if (target.startsWith("jump://home")) {
                load("about:home");
                return true;
            }
            if (target.startsWith("jump://reader")) {
                web.loadUrl(target);
                return true;
            }
            if (InternalPages.handles(target)) {
                String pub = InternalPages.toPublicUrl(target);
                if (isHome()) load(pub);
                else host.openInternalPage(pub);
                return true;
            }
            host.onInternalAction(this, target, null);
            return true;
        }
        if (target.startsWith("about:home") || target.equals("about:blank#home")) {
            load("about:home");
            return true;
        }
        if (target.startsWith("intent://")) {
            host.onInternalAction(this, "intent:" + target, null);
            return true;
        }
        if (!scheme.isEmpty() && !scheme.equals("http") && !scheme.equals("https") && !scheme.equals("file")
                && !scheme.equals("content") && !scheme.equals("about") && !scheme.equals("data")
                && !scheme.equals("javascript") && !scheme.equals("blob")) {
            host.onInternalAction(this, "external:" + target, null);
            return true;
        }
        return false;
    }

    private class TabChrome extends WebChromeClient {
        @Override
        public void onProgressChanged(WebView view, int newProgress) {
            progress = newProgress;
            host.onTabProgress(BrowserTab.this, newProgress);
        }

        @Override
        public void onReceivedTitle(WebView view, String t) {
            if (t != null && !t.isEmpty()) {
                if (!isHome()) title = t;
                host.onTabState(BrowserTab.this);
            }
        }

        @Override
        public void onReceivedIcon(WebView view, Bitmap icon) {
            // Favicons are not stored per tab; keeping decoded bitmaps for every tab wastes memory.
        }

        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
            host.requestNewTab(BrowserTab.this, null, !isUserGesture, incognito, true, resultMsg);
            return true;
        }

        @Override
        public void onCloseWindow(WebView window) {
            host.onInternalAction(BrowserTab.this, "close-window", null);
        }

        @Override
        public boolean onShowFileChooser(WebView webView, ValueCallback<Uri[]> filePathCallback, FileChooserParams fileChooserParams) {
            host.onShowFileChooser(BrowserTab.this, filePathCallback, fileChooserParams);
            return true;
        }

        @Override
        public void onPermissionRequest(PermissionRequest request) {
            host.onPermissionRequest(BrowserTab.this, request);
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
            boolean granted = ctx().checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED;
            callback.invoke(origin, granted, false);
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            host.onCustomView(BrowserTab.this, view, callback);
        }

        @Override
        public void onHideCustomView() {
            host.onHideCustomView(BrowserTab.this);
        }

        @Override
        public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
            return true;
        }
    }
}
