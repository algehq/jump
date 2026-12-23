package dev.alge.jump;

import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.ComponentActivity;

import java.util.ArrayList;
import java.util.List;

/** Customization: live home page preview with Logo / Search bar / Background / Favorites / Advanced tabs. */
public class CustomizeActivity extends ComponentActivity {
    private Prefs p;
    private WebView preview;
    private LinearLayout root;
    private int statusBar;
    private int navBottom;
    private final String[] tabs = {"Logo", "Search bar", "Background", "Favorites", "Advanced"};
    private final TextView[] tabViews = new TextView[5];
    private int currentTab = 0;
    private boolean swipeAnimating;
    private boolean finishing;
    private Object backToken;
    private android.app.Activity belowActivity;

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
            root.setTranslationX(progress * Ui.screenWidth(CustomizeActivity.this));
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
            root.animate().translationX(Ui.screenWidth(CustomizeActivity.this)).setDuration(180)
                    .setInterpolator(new AccelerateInterpolator(1.3f))
                    .withEndAction(() -> {
                        swipeAnimating = false;
                        finish();
                        overridePendingTransition(0, 0);
                    }).start();
            PageTransitions.animateBelow(belowActivity, 1f, 180);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Theme.applyTranslucentActivityTheme(this);
        super.onCreate(savedInstanceState);
        Ui.edgeToEdge(this);
        Theme.makeWindowTranslucent(this);
        p = Prefs.get(this);
        belowActivity = PageTransitions.takeBelow();
        statusBar = Ui.statusBarHeight(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.bg(this));
        root.setPadding(0, statusBar, 0, navBottom);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        ImageView back = new ImageView(this);
        back.setImageDrawable(Icons.get(this, Icons.ARROW_LEFT, Theme.icon(this), 24));
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        back.setOnClickListener(v -> finishSlide());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        blp.leftMargin = Ui.dp(this, 2);
        header.addView(back, blp);
        TextView title = Ui.text(this, "Customization", 18, Theme.text(this), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 2);
        header.addView(title, tlp);
        root.addView(header);
        root.addView(Ui.line(this, Theme.divider(this), 1));

        // preview card
        FrameLayout cardWrap = new FrameLayout(this);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        wlp.leftMargin = Ui.dp(this, 10);
        wlp.rightMargin = Ui.dp(this, 10);
        wlp.topMargin = Ui.dp(this, 10);
        cardWrap.setLayoutParams(wlp);
        cardWrap.setBackgroundColor(Theme.chrome(this));
        cardWrap.setClipToOutline(true);
        cardWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(CustomizeActivity.this, 22));
            }
        });
        preview = new WebView(this);
        preview.setBackgroundColor(Theme.bg(this));
        WebSettings s = preview.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        preview.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, android.webkit.WebResourceRequest request) {
                return true;
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }
        });
        preview.addJavascriptInterface(new Object() {
            @android.webkit.JavascriptInterface
            public void postMessage(String secret, String json) {
            }
        }, "jump");
        cardWrap.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(cardWrap);

        // bottom tab strip
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(Theme.panel(this));
        float r = Ui.dp(this, 20);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        strip.setBackground(sbg);
        strip.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
        for (int i = 0; i < 5; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(tabs[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.dp(this, 54), 1f));
            tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 12)));
            tv.setOnClickListener(v -> {
                currentTab = idx;
                updateTabs();
                openSheet(idx);
            });
            tabViews[i] = tv;
            strip.addView(tv);
        }
        root.addView(strip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 54)));
        root.setPadding(0, statusBar, 0, navBottom);
        SwipeBackFrame swipeRoot = new SwipeBackFrame(this);
        swipeRoot.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        swipeRoot.setListener(swipeListener);
        swipeRoot.setOnApplyWindowInsetsListener((v, insets) -> {
            int nb = Ui.navBlockInset(insets);
            if (nb != navBottom) {
                navBottom = nb;
                root.setPadding(0, statusBar, 0, navBottom);
            }
            return insets;
        });
        setContentView(swipeRoot);
        updateTabs();
        reloadPreview();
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
        if (Build.VERSION.SDK_INT < 34) {
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    finishSlide();
                }
            });
        }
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

    private void updateTabs() {
        for (int i = 0; i < 5; i++) {
            tabViews[i].setTextColor(i == currentTab ? Theme.accent(this) : Theme.text(this));
        }
    }

    private void reloadPreview() {
        if (preview == null) return;
        p.putBool("home_dirty", true);
        preview.loadDataWithBaseURL("https://jump.internal/", HomePage.build(this, JumpApp.bridgeSecret(this)), "text/html", "utf-8", null);
    }

    // ---- option sheets ------------------------------------------------------------------
    private void openSheet(int tab) {
        List<Dialogs.Row> rows = new ArrayList<>();
        final Runnable[] actions = new Runnable[8];
        int n = 0;
        switch (tab) {
            case 0: { // Logo
                rows.add(new Dialogs.Row(Icons.IMAGE, "Logo style", logoStyleLabel()));
                actions[n++] = () -> {
                    Dialogs.build(this).title("Logo").items(new String[]{"Default logo", "Text", "HTML code", "None"}, -1, idx -> {
                        p.setHomeLogoChoice(idx == 0 ? 0 : idx + 1);
                        reloadPreview();
                    }).show();
                };
                rows.add(new Dialogs.Row(Icons.EDIT, "Logo text", p.homeLogoText()));
                actions[n++] = () -> Dialogs.build(this).title("Logo text").input("Text", p.homeLogoText(), false, text -> {
                    if (text != null && !text.trim().isEmpty()) {
                        p.setHomeLogoText(text.trim());
                        if (p.homeLogoChoice() == 0) p.setHomeLogoChoice(2);
                        reloadPreview();
                    }
                }).positive("Save", null).negative("Cancel", null).show();
                rows.add(new Dialogs.Row(Icons.CODE, "Logo HTML code", "Custom HTML shown as the logo"));
                actions[n++] = () -> Dialogs.build(this).title("Logo HTML code").input("<b>Jump</b>", p.getString("logohtml", "<b>Jump</b>"), true, text -> {
                    if (text != null && !text.trim().isEmpty()) {
                        p.putString("logohtml", text.trim());
                        p.setHomeLogoChoice(3);
                        reloadPreview();
                    }
                }).positive("Save", null).negative("Cancel", null).show();
                rows.add(new Dialogs.Row(Icons.ROTATE, "Reset logo", null));
                actions[n++] = () -> {
                    p.setHomeLogoChoice(0);
                    reloadPreview();
                };
                break;
            }
            case 1: { // Search bar
                rows.add(new Dialogs.Row(Icons.SEARCH, "Show search bar", p.showSearchBar() ? "On" : "Off", 0, p.showSearchBar()));
                actions[n++] = () -> {
                    p.setShowSearchBar(!p.showSearchBar());
                    reloadPreview();
                };
                rows.add(new Dialogs.Row(Icons.TUNE, "Search bar style", searchStyleLabel()));
                actions[n++] = () -> Dialogs.build(this).title("Search bar style").items(new String[]{"Rounded pill", "Rounded rectangle", "Underline"}, -1, idx -> {
                    int si = p.searchInfo();
                    if (idx == 2) {
                        si |= (1 << 24);
                    } else {
                        si &= ~(1 << 24);
                        p.remove("searchradius");
                    }
                    if (idx == 0) {
                        si = (si & ~127) | 100;
                    } else if (idx == 1) {
                        si = (si & ~127) | 30;
                    }
                    p.setSearchInfo(si);
                    reloadPreview();
                }).show();
                rows.add(new Dialogs.Row(Icons.CUSTOMIZE, "Corner radius", searchRadiusLabel()));
                actions[n++] = () -> Dialogs.build(this).title("Corner radius").items(new String[]{"0 px", "12 px", "24 px", "32 px"}, -1, idx -> {
                    int[] vals = {0, 12, 24, 32};
                    p.putInt("searchradius", vals[idx]);
                    reloadPreview();
                }).show();
                rows.add(new Dialogs.Row(Icons.COLOR_PLACEHOLDER, "Reset search bar", null));
                actions[n++] = () -> {
                    p.setShowSearchBar(true);
                    p.setSearchInfo(2490468);
                    p.remove("searchradius");
                    reloadPreview();
                };
                break;
            }
            case 2: { // Background
                rows.add(new Dialogs.Row(Icons.PALETTE, "Background color", p.homeBgColor() == 0 ? "Default" : String.format("#%06X", p.homeBgColor() & 0xFFFFFF)));
                actions[n++] = () -> Dialogs.build(this).title("Background color").items(new String[]{"Default", "Black", "Dark gray", "Navy", "Forest", "Plum", "White", "Cream"}, -1, idx -> {
                    int[] colors = {0, 0xFF000000, 0xFF1C1B1D, 0xFF101A3A, 0xFF113322, 0xFF3A1840, 0xFFFFFFFF, 0xFFF5EFE0};
                    p.setHomeBgColor(colors[idx]);
                    reloadPreview();
                }).show();
                rows.add(new Dialogs.Row(Icons.IMAGE, "Background image URL", p.homeBg() == null || p.homeBg().isEmpty() ? "None" : p.homeBg()));
                actions[n++] = () -> Dialogs.build(this).title("Background image URL").input("https://…/image.jpg", p.homeBg() == null ? "" : p.homeBg(), false, text -> {
                    p.setHomeBg(text == null || text.trim().isEmpty() ? null : text.trim());
                    reloadPreview();
                }).positive("Save", null).negative("Cancel", null).show();
                rows.add(new Dialogs.Row(Icons.ROTATE, "Reset background", null));
                actions[n++] = () -> {
                    p.setHomeBg(null);
                    p.setHomeBgColor(0);
                    reloadPreview();
                };
                break;
            }
            case 3: { // Favorites
                rows.add(new Dialogs.Row(Icons.FAVORITE, "Show favorites", p.showFavorites() ? "On" : "Off", 0, p.showFavorites()));
                actions[n++] = () -> {
                    p.setShowFavorites(!p.showFavorites());
                    reloadPreview();
                };
                rows.add(new Dialogs.Row(Icons.CUSTOMIZE, "Icon size", favWidth() + " px"));
                actions[n++] = () -> Dialogs.build(this).title("Icon size").items(new String[]{"40 px", "48 px", "56 px", "64 px"}, -1, idx -> {
                    int[] vals = {40, 48, 56, 64};
                    int fi = p.favInfo();
                    fi = (fi & ~(127 | (127 << 7))) | (vals[idx] & 127) | ((vals[idx] & 127) << 7);
                    p.setFavInfo(fi);
                    reloadPreview();
                }).show();
                rows.add(new Dialogs.Row(Icons.STAR, "Corner radius", null));
                actions[n++] = () -> Dialogs.build(this).title("Corner radius").items(new String[]{"Square", "Small", "Rounded", "Circle"}, -1, idx -> {
                    int[] vals = {0, 35, 70, 100};
                    int fi = p.favInfo();
                    fi = (fi & ~(127 << 14)) | ((vals[idx] & 127) << 14);
                    p.setFavInfo(fi);
                    reloadPreview();
                }).show();
                rows.add(new Dialogs.Row(Icons.IMAGE, "Icon style", (((p.favInfo() >> 21) & 1) == 1) ? "Text only" : "Icon first", 0, ((p.favInfo() >> 21) & 1) == 1));
                actions[n++] = () -> {
                    int fi = p.favInfo() ^ (1 << 21);
                    p.setFavInfo(fi);
                    reloadPreview();
                };
                rows.add(new Dialogs.Row(Icons.ROTATE, "Reset favorites", null));
                actions[n++] = () -> {
                    p.setShowFavorites(true);
                    p.setFavInfo(1638448);
                    reloadPreview();
                };
                break;
            }
            default: { // Advanced
                rows.add(new Dialogs.Row(Icons.CODE, "Custom CSS", "Appended to the home page stylesheet"));
                actions[n++] = () -> Dialogs.build(this).title("Custom CSS").input(".search_bar { … }", p.getString("home_css", ""), true, text -> {
                    p.putString("home_css", text == null ? "" : text);
                    reloadPreview();
                }).positive("Save", null).negative("Cancel", null).show();
                rows.add(new Dialogs.Row(Icons.ROTATE, "Restore default settings", "Reset all home page customizations"));
                actions[n++] = () -> {
                    p.setHomeLogoChoice(0);
                    p.setHomeLogoText("Jump");
                    p.setHomeBg(null);
                    p.setHomeBgColor(0);
                    p.setShowSearchBar(true);
                    p.setShowFavorites(true);
                    p.setFavInfo(1638448);
                    p.setSearchInfo(2490468);
                    p.remove("searchradius");
                    p.remove("logohtml");
                    p.putString("home_css", "");
                    reloadPreview();
                };
                break;
            }
        }
        final int count = n;
        Dialogs.build(this).title(tabs[tab]).header("Live preview — changes apply instantly", Icons.CUSTOMIZE).sheet().rows(rows, idx -> {
            if (idx < count && actions[idx] != null) {
                getWindow().getDecorView().postDelayed(actions[idx], 120);
            }
        }).show();
    }

    private String searchStyleLabel() {
        int si = p.searchInfo();
        if (((si >> 24) & 1) == 1) return "Underline";
        return effectiveSearchRadius() >= 20 ? "Rounded pill" : "Rounded rectangle";
    }

    private int effectiveSearchRadius() {
        int direct = p.getInt("searchradius", -1);
        if (direct >= 0) return direct;
        int si = p.searchInfo();
        return Math.round(48 * (si & 127) / 200f);
    }

    private String searchRadiusLabel() {
        return effectiveSearchRadius() + " px";
    }

    private String logoStyleLabel() {
        int c = p.homeLogoChoice();
        if (c == 2) return "Text";
        if (c == 3) return "HTML code";
        if (c == 4) return "None";
        return "Default logo";
    }

    private int favWidth() {
        int w = p.favInfo() & 127;
        return w == 0 ? 48 : w;
    }

    @Override
    protected void onPause() {
        if (backToken != null) {
            BackSwipe.unregister(this, backToken);
            backToken = null;
        }
        super.onPause();
        if (preview != null) preview.onPause();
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
                    finishSlide();
                }
            });
        }
        if (preview != null) preview.onResume();
    }

    @Override
    protected void onDestroy() {
        if (backToken != null) {
            BackSwipe.unregister(this, backToken);
            backToken = null;
        }
        if (preview != null) {
            preview.destroy();
            preview = null;
        }
        super.onDestroy();
    }
}
