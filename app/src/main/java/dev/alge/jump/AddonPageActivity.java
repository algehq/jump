package dev.alge.jump;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Full-screen native shell hosting an extension add-on's own HTML/JS page. */
public class AddonPageActivity extends ComponentActivity {
    private static final String LOCAL_HOST = "jump-addon.local";

    private String addonId;
    private Data.Addon addon;
    private AddonManifest manifest;
    private SwipeBackFrame swipeRoot;
    private LinearLayout root;
    private WebView web;
    private int statusBar;
    private int navBottom;
    private boolean finishing;
    private boolean swipeAnimating;
    private Object backToken;
    private android.app.Activity belowActivity;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Theme.applyTranslucentActivityTheme(this);
        super.onCreate(savedInstanceState);
        Ui.edgeToEdge(this);
        Theme.makeWindowTranslucent(this);
        addonId = getIntent() == null ? null : getIntent().getStringExtra("addon_id");
        Data.Addon a = addonId == null ? null : Data.get(this).addonById(addonId);
        if (a == null || !AddonManifest.TYPE_EXTENSION.equals(a.type) || !a.installed || !a.enabled) {
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        addon = a;
        try {
            manifest = AddonManifest.parse(a.manifest == null ? "" : a.manifest);
        } catch (Throwable t) {
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        if (manifest.optionsPage == null || manifest.optionsPage.isEmpty()) {
            finish();
            overridePendingTransition(0, 0);
            return;
        }
        belowActivity = PageTransitions.takeBelow();
        statusBar = Ui.statusBarHeight(this);
        buildLayout();
        if (Build.VERSION.SDK_INT < 34) {
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    handleBack();
                }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= 34 && backToken == null) {
            backToken = BackSwipe.register(this, new BackSwipe.Target() {
                @Override
                public boolean canSwipeBack() {
                    return swipeListener.canSwipeBack();
                }

                @Override
                public void onSwipeStart() {
                    swipeListener.onSwipeBackStart();
                }

                @Override
                public void onSwipeProgress(float progress) {
                    swipeListener.onSwipeBackProgress(progress);
                }

                @Override
                public void onSwipeCancel() {
                    swipeListener.onSwipeBackCancel();
                }

                @Override
                public void onSwipeComplete() {
                    swipeListener.onSwipeBackComplete();
                }

                @Override
                public void onBack() {
                    handleBack();
                }
            });
        }
        Data.Addon fresh = Data.get(this).addonById(addonId);
        if (fresh == null || !fresh.installed || !fresh.enabled) finishSlide();
    }

    @Override
    protected void onPause() {
        if (backToken != null) {
            BackSwipe.unregister(this, backToken);
            backToken = null;
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (backToken != null) {
            BackSwipe.unregister(this, backToken);
            backToken = null;
        }
        if (web != null) {
            try {
                web.stopLoading();
                web.destroy();
            } catch (Throwable ignored) {
            }
            web = null;
        }
        super.onDestroy();
    }

    private void handleBack() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        finishSlide();
    }

    private void finishSlide() {
        if (finishing) return;
        finishing = true;
        swipeAnimating = true;
        PageTransitions.animateBelow(belowActivity, 1f, 220);
        root.animate().cancel();
        root.animate().translationX(Ui.screenWidth(this)).setDuration(220)
                .setInterpolator(new AccelerateInterpolator(1.3f))
                .withEndAction(() -> {
                    swipeAnimating = false;
                    finish();
                    overridePendingTransition(0, 0);
                }).start();
    }

    private final SwipeBackFrame.Listener swipeListener = new SwipeBackFrame.Listener() {
        @Override
        public boolean canSwipeBack() {
            return !swipeAnimating && !finishing && root != null;
        }

        @Override
        public void onSwipeBackStart() {
            swipeAnimating = true;
            root.animate().cancel();
            PageTransitions.cancelBelowAnimation(belowActivity);
        }

        @Override
        public void onSwipeBackProgress(float progress) {
            root.setTranslationX(progress * Ui.screenWidth(AddonPageActivity.this));
            PageTransitions.setBelow(belowActivity, progress);
        }

        @Override
        public void onSwipeBackCancel() {
            root.animate().translationX(0f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(1.4f))
                    .withEndAction(() -> swipeAnimating = false).start();
            PageTransitions.animateBelow(belowActivity, 0f, 180);
        }

        @Override
        public void onSwipeBackComplete() {
            finishing = true;
            root.animate().translationX(Ui.screenWidth(AddonPageActivity.this)).setDuration(180)
                    .setInterpolator(new AccelerateInterpolator(1.3f))
                    .withEndAction(() -> {
                        swipeAnimating = false;
                        finish();
                        overridePendingTransition(0, 0);
                    }).start();
            PageTransitions.animateBelow(belowActivity, 1f, 180);
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    private void buildLayout() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.bg(this));
        root.setPadding(0, statusBar, 0, navBottom);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            statusBar = insets.getSystemWindowInsetTop();
            navBottom = insets.getSystemWindowInsetBottom();
            root.setPadding(0, statusBar, 0, navBottom);
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        ImageView back = actionIcon(Icons.ARROW_LEFT, "Navigation up", v -> handleBack());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        blp.leftMargin = Ui.dp(this, 2);
        header.addView(back, blp);
        TextView title = Ui.text(this, addon.name == null || addon.name.isEmpty() ? addon.id : addon.name, 18, Theme.text(this), true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 2);
        header.addView(title, tlp);
        ImageView reload = actionIcon(Icons.RELOAD, "Reload add-on page", v -> loadPage());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        rlp.rightMargin = Ui.dp(this, 2);
        header.addView(reload, rlp);
        root.addView(header);
        root.addView(Ui.line(this, Theme.divider(this), 1));

        web = new WebView(this);
        web.setBackgroundColor(Theme.bg(this));
        web.setVerticalScrollBarEnabled(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setTextZoom(100);
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, false);
            }
        } catch (Throwable ignored) {
        }
        web.addJavascriptInterface(new AddonBridge(this), "JumpAddonHost");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request == null ? null : request.getUrl();
                if (uri == null) return null;
                String scheme = uri.getScheme();
                String host = uri.getHost();
                if ("https".equals(scheme) && LOCAL_HOST.equals(host)) return intercept(uri);
                if ("http".equals(scheme) || "https".equals(scheme) || "file".equals(scheme) || "content".equals(scheme)) {
                    return forbidden();
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request == null ? null : request.getUrl();
                if (uri == null) return true;
                String host = uri.getHost();
                if (LOCAL_HOST.equals(host)) return false;
                String scheme = uri.getScheme();
                if ("http".equals(scheme) || "https".equals(scheme) || "jump".equals(scheme) || "about".equals(scheme)) {
                    try {
                        Intent i = new Intent(AddonPageActivity.this, MainActivity.class);
                        i.setAction(Intent.ACTION_VIEW);
                        i.setData(uri);
                        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                        startActivity(i);
                    } catch (Throwable ignored) {
                    }
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                view.setBackgroundColor(Theme.bg(AddonPageActivity.this));
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        swipeRoot = new SwipeBackFrame(this);
        swipeRoot.setListener(swipeListener);
        swipeRoot.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(swipeRoot);
        if (belowActivity != null) {
            root.setTranslationX(Ui.screenWidth(this));
            swipeAnimating = true;
            root.post(() -> {
                if (finishing || isFinishing() || isDestroyed()) return;
                PageTransitions.startOpen(belowActivity);
                root.animate().translationX(0f).setDuration(220)
                        .setInterpolator(new DecelerateInterpolator(1.4f))
                        .withEndAction(() -> swipeAnimating = false).start();
            });
        }
        loadPage();
    }

    private ImageView actionIcon(int icon, String desc, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, icon, Theme.icon(this)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        iv.setContentDescription(desc);
        iv.setOnClickListener(l);
        return iv;
    }

    private void loadPage() {
        if (web == null || manifest == null || manifest.optionsPage.isEmpty()) return;
        web.loadUrl("https://" + LOCAL_HOST + "/" + Uri.encode(manifest.optionsPage, "/"));
    }

    private WebResourceResponse intercept(Uri uri) {
        if (uri == null || !"https".equals(uri.getScheme()) || !LOCAL_HOST.equals(uri.getHost())) return null;
        String path = uri.getPath();
        if (path == null || path.isEmpty() || "/".equals(path)) path = manifest.optionsPage;
        else {
            while (path.startsWith("/")) path = path.substring(1);
            path = Uri.decode(path);
        }
        try {
            AddonManifest.validateRelativePath(path);
            File dir = AddonManager.addonDir(this, addon);
            if (dir == null || !dir.isDirectory()) return notFound();
            File file = new File(dir, path);
            String rootPath = dir.getCanonicalPath();
            if (!file.getCanonicalPath().startsWith(rootPath + File.separator) || !file.isFile()) return notFound();
            String mime = mimeOf(path);
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-cache");
            if (mime.startsWith("text/html")) {
                String html = readText(file);
                String boot = "<script>" + AddonBridge.pageBootstrap(this, addon.id) + "</script>";
                int idx = indexOfIgnoreCase(html, "</head>");
                if (idx >= 0) html = html.substring(0, idx) + boot + html.substring(idx);
                else html = boot + html;
                return new WebResourceResponse("text/html", "utf-8", 200, "OK", headers,
                        new ByteArrayInputStream(html.getBytes(StandardCharsets.UTF_8)));
            }
            String encoding = mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json")
                    || mime.contains("xml") || mime.contains("svg") ? "utf-8" : null;
            return new WebResourceResponse(mime, encoding, 200, "OK", headers, new FileInputStream(file));
        } catch (Throwable t) {
            return notFound();
        }
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", new HashMap<>(),
                new ByteArrayInputStream("Not found".getBytes(StandardCharsets.UTF_8)));
    }

    private static WebResourceResponse forbidden() {
        return new WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", new HashMap<>(),
                new ByteArrayInputStream("Blocked by Jump add-on page policy".getBytes(StandardCharsets.UTF_8)));
    }

    private static String readText(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 2 * 1024 * 1024) throw new IOException("File is too large");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static int indexOfIgnoreCase(String s, String needle) {
        if (s == null || needle == null) return -1;
        return s.toLowerCase(Locale.ROOT).indexOf(needle.toLowerCase(Locale.ROOT));
    }

    private static String mimeOf(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        if (p.endsWith(".js") || p.endsWith(".mjs")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".svg")) return "image/svg+xml";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".gif")) return "image/gif";
        if (p.endsWith(".webp")) return "image/webp";
        if (p.endsWith(".ico")) return "image/x-icon";
        if (p.endsWith(".woff")) return "font/woff";
        if (p.endsWith(".woff2")) return "font/woff2";
        if (p.endsWith(".ttf")) return "font/ttf";
        if (p.endsWith(".wasm")) return "application/wasm";
        if (p.endsWith(".txt") || p.endsWith(".md")) return "text/plain";
        return "application/octet-stream";
    }
}
