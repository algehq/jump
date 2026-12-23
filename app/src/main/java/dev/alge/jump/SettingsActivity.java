package dev.alge.jump;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Settings: category home with search + all sub pages with slide transitions. */
public class SettingsActivity extends FragmentActivity {
    private SwipeBackFrame container;
    private LinearLayout pageRoot;
    private String currentId = "home";
    private String currentArg = null;
    private int statusBar = 0;
    private boolean animating = false;
    private boolean finishing = false;
    private Object backToken;
    private android.app.Activity belowActivity;

    private Prefs p;

    private static final String[][] INDEX = {
            {"General", "general", ""}, {"Customization", "customization", ""}, {"Privacy", "privacy", ""},
            {"Advanced", "advanced", ""}, {"Scripts", "scripts", ""}, {"Add-ons", "addons", ""}, {"About", "about", ""},
            {"User-agent", "general", "General"}, {"Clear data", "general", "General"},
            {"Clear data on exit", "general", "General"},
            {"Ad blocking", "adblock", "General"}, {"Site configuration", "sites", "General"},
            {"Password manager", "passwords", "General"}, {"Passwords", "passwords", "General"}, {"Sites that never save passwords", "password_sites", "General"},
            {"Night mode", "night", "General"}, {"Reader mode", "reader", "General"}, {"Toolbars settings", "toolbars", "General"},
            {"Customize menu", "general", "General"}, {"Customize context menu", "general", "General"},
            {"Logo", "customization", "Customization"}, {"Search bar", "customization", "Customization"}, {"Background", "customization", "Customization"},
            {"Favorites", "customization", "Customization"}, {"Do not track", "privacy", "Privacy"}, {"Disable WebRTC", "privacy", "Privacy"},
            {"Do not sell or share data", "privacy", "Privacy"},
            {"Enable force zoom", "advanced", "Advanced"},
            {"Show sniffer button automatically", "advanced", "Advanced"},
            {"Enable search toolbar", "toolbars", "Toolbars settings"},
            {"Enable webpage debugging", "advanced", "Advanced"},
            {"Disable Custom Tabs", "advanced", "Advanced"},
            {"Skip redirect page when third-party apps open links via Custom Tabs", "advanced", "Advanced"},
            {"Ignore SSL certificate warnings", "advanced", "Advanced"},
            {"New script", "scripts", "Scripts"}, {"Debugging info", "about", "About"}, {"Terms of use", "about", "About"},
            {"Privacy policy", "about", "About"}, {"Open source licenses", "about", "About"}, {"Scripts", "scripts", "Scripts"},
            {"Toolbar UI mode", "toolbars", "General"}, {"Auto-hide toolbars", "toolbars", "Toolbars settings"}, {"Text size", "reader", "General"},
            {"Search engine", "general", "General"}, {"Long-press actions", "longpress", "General"},
            {"Long-press back", "longpress", "General"}, {"Long-press forward", "longpress", "General"},
            {"Long-press home", "longpress", "General"}, {"Long-press tab", "longpress", "General"},
            {"Long-press menu", "longpress", "General"}, {"Focus address bar", "longpress", "General"}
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
        container = new SwipeBackFrame(this);
        container.setListener(swipeListener);
        setContentView(container);
        container.setOnApplyWindowInsetsListener((v, insets) -> {
            statusBar = insets.getSystemWindowInsetTop();
            return insets;
        });
        String start = getIntent().getStringExtra("page");
        if (start != null && !start.isEmpty()) {
            currentId = "home";
            openPage("home", null, false);
            openPage(start, null, true);
            if (belowActivity != null) PageTransitions.startOpen(belowActivity);
        } else {
            openPage("home", null, false);
            if (belowActivity != null) {
                container.setTranslationX(Ui.screenWidth(this));
                animating = true;
                container.post(() -> {
                    if (finishing || isFinishing() || isDestroyed()) return;
                    PageTransitions.startOpen(belowActivity);
                    container.animate().translationX(0f).setDuration(220)
                            .setInterpolator(new DecelerateInterpolator(1.4f))
                            .withEndAction(() -> animating = false).start();
                });
            }
        }
        if (Build.VERSION.SDK_INT < 34) {
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    if (!goBack()) finishSlide();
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
                    if (!goBack()) finishSlide();
                }
            });
        }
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
        super.onDestroy();
    }

    public void finishSlide() {
        if (finishing) return;
        finishing = true;
        animating = true;
        PageTransitions.animateBelow(belowActivity, 1f, 220);
        if (pageRoot != null) {
            pageRoot.animate().cancel();
            pageRoot.animate().translationX(Ui.screenWidth(this)).setDuration(220)
                    .setInterpolator(new AccelerateInterpolator(1.3f))
                    .withEndAction(() -> {
                        animating = false;
                        finish();
                        overridePendingTransition(0, 0);
                    }).start();
        } else {
            finish();
            overridePendingTransition(0, 0);
        }
    }

    private final SwipeBackFrame.Listener swipeListener = new SwipeBackFrame.Listener() {
        @Override
        public boolean canSwipeBack() {
            return !animating && !finishing && pageRoot != null;
        }

        @Override
        public void onSwipeBackStart() {
            animating = true;
            if (pageRoot != null) pageRoot.animate().cancel();
            View below = belowView();
            if (below != null) below.animate().cancel();
            if (stack.size() <= 1) PageTransitions.cancelBelowAnimation(belowActivity);
        }

        @Override
        public void onSwipeBackProgress(float progress) {
            if (pageRoot == null) return;
            int w = Ui.screenWidth(SettingsActivity.this);
            pageRoot.setTranslationX(progress * w);
            if (stack.size() > 1) {
                View below = belowView();
                if (below != null) {
                    below.setTranslationX(-0.3f * w * (1f - progress));
                    below.setAlpha(0.6f + 0.4f * progress);
                }
            } else {
                PageTransitions.setBelow(belowActivity, progress);
            }
        }

        @Override
        public void onSwipeBackCancel() {
            final int w = Ui.screenWidth(SettingsActivity.this);
            final View top = pageRoot;
            if (top == null) {
                animating = false;
                return;
            }
            top.animate().translationX(0f).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator(1.4f))
                    .withEndAction(() -> animating = false).start();
            if (stack.size() > 1) {
                final View below = belowView();
                if (below != null) {
                    below.animate().translationX(-0.3f * w).alpha(0.6f).setDuration(180)
                            .setInterpolator(new DecelerateInterpolator(1.4f)).start();
                }
            } else {
                PageTransitions.animateBelow(belowActivity, 0f, 180);
            }
        }

        @Override
        public void onSwipeBackComplete() {
            final int w = Ui.screenWidth(SettingsActivity.this);
            final View top = pageRoot;
            if (top == null) {
                animating = false;
                return;
            }
            if (stack.size() > 1) {
                final View below = belowView();
                if (below != null) {
                    top.animate().translationX(w).setDuration(180)
                            .setInterpolator(new AccelerateInterpolator(1.3f))
                            .withEndAction(() -> {
                                container.removeView(top);
                                pageRoot = (LinearLayout) below;
                                below.setTranslationX(0f);
                                below.setAlpha(1f);
                                stack.remove(stack.size() - 1);
                                currentId = stack.isEmpty() ? "home" : stack.get(stack.size() - 1);
                                currentArg = null;
                                updateContainerBackground();
                                animating = false;
                            }).start();
                    below.animate().translationX(0f).alpha(1f).setDuration(180)
                            .setInterpolator(new DecelerateInterpolator(1.4f)).start();
                    return;
                }
            }
            finishing = true;
            PageTransitions.animateBelow(belowActivity, 1f, 180);
            top.animate().translationX(w).setDuration(180)
                    .setInterpolator(new AccelerateInterpolator(1.3f))
                    .withEndAction(() -> {
                        animating = false;
                        finish();
                        overridePendingTransition(0, 0);
                    }).start();
        }
    };

    private View belowView() {
        if (container == null || container.getChildCount() < 2) return null;
        return container.getChildAt(container.getChildCount() - 2);
    }

    private void updateContainerBackground() {
        if (container == null) return;
        container.setBackgroundColor(stack.size() > 1 ? Theme.bg(this) : 0x00000000);
    }

    private final List<String> stack = new ArrayList<>();

    private boolean goBack() {
        if (stack.size() > 1) {
            popPage();
            return true;
        }
        return false;
    }

    private void openPage(String id, String arg, boolean animate) {
        LinearLayout page = buildPage(id, arg);
        if (!animate || pageRoot == null) {
            container.removeAllViews();
            container.addView(page);
            pageRoot = page;
            currentId = id;
            currentArg = arg;
            stack.clear();
            stack.add(id);
            updateContainerBackground();
            animating = false;
            return;
        }
        final View old = pageRoot;
        currentId = id;
        currentArg = arg;
        stack.add(id);
        updateContainerBackground();
        pageRoot = page;
        container.addView(page);
        int w = Ui.screenWidth(this);
        page.setTranslationX(w);
        animating = true;
        page.animate().translationX(0).setDuration(220).setInterpolator(new DecelerateInterpolator(1.4f))
                .withEndAction(() -> animating = false).start();
        old.animate().translationX(-w * 0.3f).alpha(0.6f).setDuration(220).setInterpolator(new DecelerateInterpolator(1.4f)).start();
    }

    private void popPage() {
        if (stack.size() <= 1) return;
        animating = true;
        int w = Ui.screenWidth(this);
        if (container.getChildCount() < 2) {
            stack.remove(stack.size() - 1);
            currentId = stack.get(stack.size() - 1);
            currentArg = null;
            LinearLayout fresh = buildPage(currentId, null);
            container.removeAllViews();
            container.addView(fresh);
            pageRoot = fresh;
            fresh.setTranslationX(-w * 0.3f);
            fresh.setAlpha(0.6f);
            fresh.animate().translationX(0).alpha(1f).setDuration(220).setInterpolator(new DecelerateInterpolator(1.4f))
                    .withEndAction(() -> {
                        container.removeAllViews();
                        container.addView(pageRoot);
                        updateContainerBackground();
                        animating = false;
                    }).start();
            return;
        }
        View top = container.getChildAt(container.getChildCount() - 1);
        View below = container.getChildAt(container.getChildCount() - 2);
        below.animate().translationX(0).alpha(1f).setDuration(220).setInterpolator(new DecelerateInterpolator(1.4f)).start();
        top.animate().translationX(w).setDuration(200).setInterpolator(new AccelerateInterpolator(1.3f))
                .withEndAction(() -> {
                    container.removeView(top);
                    pageRoot = (LinearLayout) container.getChildAt(container.getChildCount() - 1);
                    below.setAlpha(1f);
                    below.setTranslationX(0);
                    updateContainerBackground();
                    animating = false;
                }).start();
        stack.remove(stack.size() - 1);
        currentId = stack.isEmpty() ? "home" : stack.get(stack.size() - 1);
        currentArg = null;
    }

    public void rebuild() {
        String id = currentId, arg = currentArg;
        LinearLayout fresh = buildPage(id, arg);
        container.removeAllViews();
        container.addView(fresh);
        pageRoot = fresh;
        updateContainerBackground();
        animating = false;
    }

    // ---- page scaffold ------------------------------------------------------------------
    private LinearLayout scaffold(String title, View content) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.bg(this));
        root.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setPadding(0, statusBar, 0, 0);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        ImageView back = new ImageView(this);
        back.setImageDrawable(Icons.get(this, Icons.ARROW_LEFT, Theme.icon(this), 24));
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        back.setContentDescription("Navigation up");
        back.setOnClickListener(v -> {
            if (!goBack()) finishSlide();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        blp.leftMargin = Ui.dp(this, 2);
        header.addView(back, blp);
        TextView tv = Ui.text(this, title, 18, Theme.text(this), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 2);
        header.addView(tv, tlp);
        root.addView(header);
        root.addView(Ui.line(this, Theme.divider(this), 1));

        if (content instanceof ScrollView) {
            root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        return root;
    }

    private ScrollView scroll(LinearLayout content) {
        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        sc.setFillViewport(true);
        sc.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return sc;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 32));
        return l;
    }

    // ---- row builders -------------------------------------------------------------------
    private View row(int icon, String title, String sub, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 60));
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        row.setBackground(Ui.rippleRect(this, Theme.ripple(this)));
        if (icon != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(Icons.get(this, icon, Theme.icon(this), 24));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
            ilp.rightMargin = Ui.dp(this, 22);
            row.addView(iv, ilp);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 14.5f, Theme.text(this));
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = Ui.text(this, sub, 12, Theme.subText(this));
            s.setPadding(0, Ui.dp(this, 3), 0, 0);
            s.setLineSpacing(Ui.dp(this, 2), 1f);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (onClick != null) row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private View section(String label) {
        TextView tv = Ui.text(this, label, 12.5f, Theme.subText(this));
        tv.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 6));
        return tv;
    }

    private View toggleRow(String title, String sub, BooleanSupplier getter, Consumer<Boolean> setter) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 58));
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 14.5f, Theme.text(this));
        texts.addView(t);
        TextView s = null;
        if (sub != null && !sub.isEmpty()) {
            s = Ui.text(this, sub, 12, Theme.subText(this));
            s.setPadding(0, Ui.dp(this, 3), 0, 0);
            s.setLineSpacing(Ui.dp(this, 2), 1f);
            texts.addView(s);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        SwitchView sw = new SwitchView(this);
        sw.snap(getter.getAsBoolean());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 22));
        slp.leftMargin = Ui.dp(this, 12);
        row.addView(sw, slp);
        final TextView subView = s;
        final String baseSub = sub == null ? "" : sub;
        row.setOnClickListener(v -> {
            boolean nv = !getter.getAsBoolean();
            setter.accept(nv);
            sw.animateTo(nv);
            if (subView != null && baseSub.endsWith("%s")) subView.setText(baseSub.replace("%s", nv ? "on" : "off"));
        });
        return row;
    }

    private void toast(String s) {
        Ui.toast(this, s);
    }

    // ---- page factory -------------------------------------------------------------------
    private LinearLayout buildPage(String id, String arg) {
        switch (id) {
            case "home":
                return buildHome();
            case "general":
                return buildGeneral();
            case "privacy":
                return buildPrivacy();
            case "advanced":
                return buildAdvanced();
            case "scripts":
                return buildScripts();
            case "about":
                return buildAbout();
            case "adblock":
                return buildAdBlock();
            case "sites":
                return buildSites();
            case "passwords":
                return buildPasswords();
            case "password_sites":
                return buildPasswordSites();
            case "night":
                return buildNight();
            case "reader":
                return buildReader();
            case "toolbars":
                return buildToolbars();
            case "longpress":
                return buildLongPress();
            default:
                return buildHome();
        }
    }

    // ---- home ---------------------------------------------------------------------------
    private LinearLayout buildHome() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.bg(this));
        root.setPadding(0, statusBar, 0, 0);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        ImageView back = new ImageView(this);
        back.setImageDrawable(Icons.get(this, Icons.ARROW_LEFT, Theme.icon(this), 24));
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        back.setContentDescription("Navigation up");
        back.setOnClickListener(v -> finishSlide());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        blp.leftMargin = Ui.dp(this, 2);
        header.addView(back, blp);
        TextView tv = Ui.text(this, "Settings", 18, Theme.text(this), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 2);
        header.addView(tv, tlp);
        root.addView(header);
        root.addView(Ui.line(this, Theme.divider(this), 1));

        EditText search = new EditText(this);
        search.setHint("Search");
        search.setHintTextColor(Theme.subText(this));
        search.setTextColor(Theme.text(this));
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setSingleLine(true);
        search.setBackground(Ui.round(Theme.fieldBg(this), Ui.dp(this, 22)));
        search.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        slp.leftMargin = Ui.dp(this, 14);
        slp.rightMargin = Ui.dp(this, 14);
        slp.topMargin = Ui.dp(this, 11);
        slp.bottomMargin = Ui.dp(this, 8);
        root.addView(search, slp);

        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 24));
        sc.addView(content);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Runnable fillCategories = () -> {
            content.removeAllViews();
            content.addView(row(Icons.WRENCH, "General", null, () -> openPage("general", null, true)));
            content.addView(row(Icons.PALETTE, "Customization", null, () -> MainActivity.startCustomize(this)));
            content.addView(row(Icons.SHIELD_CHECK, "Privacy", null, () -> openPage("privacy", null, true)));
            content.addView(row(Icons.SLIDERS, "Advanced", null, () -> openPage("advanced", null, true)));
            content.addView(row(Icons.SOURCE, "Scripts", null, () -> openPage("scripts", null, true)));
            content.addView(row(Icons.SCRIPTS, "Add-ons", null, this::openAddons));
            content.addView(row(Icons.INFO, "About", null, () -> openPage("about", null, true)));
        };
        fillCategories.run();

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                if (q.isEmpty()) {
                    fillCategories.run();
                    return;
                }
                content.removeAllViews();
                boolean any = false;
                for (String[] e : INDEX) {
                    if (e[0].toLowerCase(Locale.ROOT).contains(q)) {
                        any = true;
                        String label = e[0], page = e[1], sec = e[2];
                        content.addView(row(0, label, sec.isEmpty() ? null : sec, () -> openFromSearch(page, label)));
                    }
                }
                if (!any) {
                    TextView tv2 = Ui.text(SettingsActivity.this, "No results", 14, Theme.subText(SettingsActivity.this));
                    tv2.setPadding(Ui.dp(SettingsActivity.this, 16), Ui.dp(SettingsActivity.this, 24), 0, 0);
                    content.addView(tv2);
                }
            }
        });
        return root;
    }

    private void openAddons() {
        MainActivity.startAddons(this);
    }

    private void openFromSearch(String page, String label) {
        if ("customization".equals(page)) {
            MainActivity.startCustomize(this);
            return;
        }
        if ("addons".equals(page)) {
            openAddons();
            return;
        }
        if ("general".equals(page)) {
            openPage("general", null, true);
            return;
        }
        openPage(page, null, true);
    }

    // ---- general ------------------------------------------------------------------------
    private LinearLayout buildGeneral() {
        LinearLayout c = column();
        c.addView(row(0, "Search engine", Engines.name(this, p.searchEngine()), this::searchEngineDialog));
        c.addView(row(0, "User-agent", Ua.NAMES[Math.min(p.uaChoice(), Ua.NAMES.length - 1)], this::uaDialog));
        c.addView(row(0, "Clear data", null, this::clearDataDialog));
        c.addView(row(0, "Clear data on exit", clearOnExitSummary(), this::clearOnExitDialog));
        c.addView(row(0, "Ad blocking", p.adBlock() ? "Enabled" : "Disabled", () -> openPage("adblock", null, true)));
        c.addView(row(0, "Site configuration", null, () -> openPage("sites", null, true)));
        c.addView(row(0, "Password manager", null, () -> openPage("passwords", null, true)));
        c.addView(row(0, "Night mode", nightModeLabel(), () -> openPage("night", null, true)));
        c.addView(row(0, "Reader mode", null, () -> openPage("reader", null, true)));
        c.addView(row(0, "Toolbars settings", null, () -> openPage("toolbars", null, true)));
        c.addView(row(0, "Customize menu", null, this::customizeMenuDialog));
        c.addView(row(0, "Customize context menu", null, this::customizeCtxDialog));
        c.addView(toggleRow("Confirm before exit", "Ask before closing all tabs and exiting", p::exitConfirm, v -> {
            p.setExitConfirm(v);
        }));
        return scaffold("General", scroll(c));
    }

    private String nightModeLabel() {
        int m = p.nightMode();
        return m == 0 ? "Follow system" : (m == 1 ? "Off" : "On");
    }

    private void searchEngineDialog() {
        List<Engines.Engine> list = Engines.ordered();
        String[] names = new String[list.size() + 1];
        int checked = -1;
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).name;
            if (list.get(i).id == p.searchEngine()) checked = i;
        }
        names[list.size()] = "Custom search URL…";
        if (p.searchEngine() == Engines.CUSTOM_ID) checked = list.size();
        Dialogs.build(this).title("Search engine").items(names, checked, idx -> {
            if (idx < list.size()) {
                p.setSearchEngine(list.get(idx).id);
                rebuild();
            } else {
                Dialogs.build(this).title("Custom search URL")
                        .message("Enter the search URL. Use %s where the query goes, or it is appended at the end.")
                        .input("https://example.com/search?q=", p.searchUrl(), false, text -> {
                            if (text != null && !text.trim().isEmpty()) {
                                p.setSearchUrl(text.trim());
                                p.setSearchEngine(Engines.CUSTOM_ID);
                                rebuild();
                            }
                        }).positive("Save", null).negative("Cancel", null).show();
            }
        }).show();
    }

    private void uaDialog() {
        Dialogs.build(this).title("User-agent").items(Ua.NAMES, p.uaChoice(), idx -> {
            if (idx == 2) {
                Dialogs.build(this).title("Custom user-agent").input("User-agent", Ua.preset(this, 2), false, text -> {
                    if (text == null || text.trim().isEmpty()) {
                        toast("The user-agent can not be empty");
                        return;
                    }
                    p.setUaChoice(2);
                    p.setUaString(text.trim());
                    rebuild();
                }).positive("Save", null).negative("Cancel", null).show();
            } else {
                p.setUaChoice(idx);
                rebuild();
            }
        }).show();
    }

    private void clearDataDialog() {
        String[] items = {"Cache", "Form data", "History", "Web storage", "Cookies (Login status)", "App cache"};
        Dialogs.build(this).title("Clear data").checks(items, p.clearDataMask(), mask -> {
            p.setClearDataMask((int) mask);
            applyClearData((int) mask);
        }).positive("Clear", null).negative("Cancel", null).show();
    }

    private String clearOnExitSummary() {
        int mask = p.clearOnExit();
        if (mask == 0) return "Off";
        String[] names = {"Cache", "Form data", "History", "Web storage", "Cookies", "App cache", "Tabs"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(names[i]);
            }
        }
        return sb.toString();
    }

    private void clearOnExitDialog() {
        String[] items = {"Cache", "Form data", "History", "Web storage", "Cookies (Login status)", "App cache", "Tabs"};
        Dialogs.build(this).title("Clear data on exit").checks(items, p.clearOnExit(), mask -> {
            int m = (int) mask;
            p.setClearOnExit(m);
            if ((m & Prefs.CLEAR_ON_EXIT_TABS) != 0) {
                p.putString("last_session", "");
                p.putInt("last_incognito", 0);
            }
            rebuild();
        }).positive("Save", null).negative("Cancel", null).show();
    }

    private void applyClearData(int mask) {
        try {
            if ((mask & 1) != 0) {
                WebView w = null;
                try {
                    w = new WebView(this);
                    w.clearCache(true);
                } finally {
                    if (w != null) w.destroy();
                }
            }
            if ((mask & 2) != 0) android.webkit.WebViewDatabase.getInstance(this).clearFormData();
            if ((mask & 8) != 0) WebStorage.getInstance().deleteAllData();
            if ((mask & 16) != 0) {
                CookieManager.getInstance().removeAllCookies(null);
                CookieManager.getInstance().flush();
            }
            if ((mask & 32) != 0) {
                File cache = getCacheDir();
                File[] kids = cache.listFiles();
                if (kids != null) for (File k : kids) deleteRec(k);
            }
        } catch (Throwable ignored) {
        }
        if ((mask & 4) != 0) Data.get(this).clearHistory();
        toast("Data cleared");
    }

    private void deleteRec(File f) {
        if (f.isDirectory()) {
            File[] k = f.listFiles();
            if (k != null) for (File x : k) deleteRec(x);
        }
        f.delete();
    }

    private void customizeMenuDialog() {
        final List<Integer> displayed = p.displayedMenus();
        final int[] all = MenuActions.ALL_IDS;
        String[] names = new String[all.length];
        long mask = 0;
        List<Integer> hidden = p.hiddenMenus();
        for (int i = 0; i < all.length; i++) {
            names[i] = MenuActions.item(this, all[i], new SimpleState()).label;
            if (displayed.contains(all[i]) && !hidden.contains(all[i])) mask |= (1L << i);
        }
        Dialogs.build(this).title("Customize menu").message("Select the actions shown in the main menu.").checks(names, mask, m -> {
            List<Integer> nd = new ArrayList<>();
            for (int id : displayed) {
                int idx = -1;
                for (int i = 0; i < all.length; i++) if (all[i] == id) idx = i;
                if (idx >= 0 && (m & (1L << idx)) != 0 && !nd.contains(id)) nd.add(id);
            }
            for (int i = 0; i < all.length; i++) if ((m & (1L << i)) != 0 && !nd.contains(all[i])) nd.add(all[i]);
            p.setDisplayedMenus(nd);
        }).positive("OK", null).negative("Cancel", null).show();
    }

    private void customizeCtxDialog() {
        String[] names = {
                "Open in new tab", "Open in background", "Copy link", "Share link", "Download link",
                "Add to homepage", "Open with",
                "Open image in new tab", "Open image in background", "Save image", "Copy image",
                "Copy image link", "Share image link", "Search by image", "Mark as ad"
        };
        int[] ids = {
                MenuActions.CTX_NEW_TAB, MenuActions.CTX_OPEN_BG, MenuActions.CTX_COPY_LINK,
                MenuActions.CTX_SHARE_LINK, MenuActions.CTX_DOWNLOAD_LINK, MenuActions.CTX_ADD_TO_HOMEPAGE,
                MenuActions.CTX_OPEN_APP,
                MenuActions.CTX_OPEN_IMAGE_TAB, MenuActions.CTX_OPEN_IMAGE_BG, MenuActions.CTX_SAVE_IMAGE,
                MenuActions.CTX_COPY_IMAGE, MenuActions.CTX_COPY_IMAGE_URL, MenuActions.CTX_SHARE_IMAGE_URL,
                MenuActions.CTX_SEARCH_IMAGE, MenuActions.CTX_BLOCK_AD
        };
        List<Integer> hidden = p.hiddenCtxMenus();
        long mask = 0;
        for (int i = 0; i < ids.length; i++) if (!hidden.contains(ids[i])) mask |= (1L << i);
        Dialogs.build(this).title("Customize context menu").checks(names, mask, m -> {
            List<Integer> nh = new ArrayList<>();
            for (int i = 0; i < ids.length; i++) if ((m & (1L << i)) == 0) nh.add(ids[i]);
            p.setHiddenCtxMenus(nh);
        }).positive("OK", null).negative("Cancel", null).show();
    }

    private static final class SimpleState implements MenuActions.State {
        public boolean night() {
            return false;
        }

        public boolean incognito() {
            return false;
        }

        public boolean desktop() {
            return false;
        }

        public boolean bookmarked() {
            return false;
        }

        public boolean favorite() {
            return false;
        }

        public boolean imagesBlocked() {
            return false;
        }

        public int blockedCount() {
            return 0;
        }
    }

    // ---- privacy ------------------------------------------------------------------------
    private LinearLayout buildPrivacy() {
        LinearLayout c = column();
        c.addView(toggleRow("Do not track", null, p::dnt, v -> p.setDnt(v)));
        c.addView(toggleRow("Disable WebRTC", null, p::disableWebRtc, v -> p.setDisableWebRtc(v)));
        c.addView(toggleRow("Do not sell or share data", "Request the website not to sell or share my data to protect privacy (experimental)", p::doNotSell, v -> {
            p.setDoNotSell(v);
        }));
        return scaffold("Privacy", scroll(c));
    }

    // ---- advanced -----------------------------------------------------------------------
    private LinearLayout buildAdvanced() {
        LinearLayout c = column();
        c.addView(toggleRow("Enable force zoom", null, p::forceZoom, v -> p.setForceZoom(v)));
        c.addView(toggleRow("Show sniffer button automatically", null, p::autoSniffer, v -> p.setAutoSniffer(v)));
        c.addView(toggleRow("Enable webpage debugging", null, p::webDebug, v -> {
            p.setWebDebug(v);
            WebView.setWebContentsDebuggingEnabled(v);
        }));
        c.addView(toggleRow("Disable Custom Tabs", null, p::disableCustomTabs, v -> p.setDisableCustomTabs(v)));
        c.addView(toggleRow("Skip redirect page when third-party apps open links via Custom Tabs", null, p::skipRedirect, v -> p.setSkipRedirect(v)));
        c.addView(toggleRow("Ignore SSL certificate warnings", "Be careful, ignoring ssl certificate warnings may make connection to website insecure", p::ignoreSsl, v -> p.setIgnoreSsl(v)));
        return scaffold("Advanced", scroll(c));
    }

    // ---- scripts ------------------------------------------------------------------------
    private LinearLayout buildScripts() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.bg(this));
        root.setPadding(0, statusBar, 0, 0);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        ImageView back = new ImageView(this);
        back.setImageDrawable(Icons.get(this, Icons.ARROW_LEFT, Theme.icon(this), 24));
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        back.setOnClickListener(v -> {
            if (!goBack()) finishSlide();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        blp.leftMargin = Ui.dp(this, 2);
        header.addView(back, blp);
        TextView tv = Ui.text(this, "Scripts", 18, Theme.text(this), true);
        header.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView add = Ui.text(this, "NEW SCRIPT", 13, Theme.accent(this), true);
        add.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        add.setOnClickListener(v -> editScript(null));
        header.addView(add);
        root.addView(header);
        root.addView(Ui.line(this, Theme.divider(this), 1));

        ScrollView sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        List<Data.Script> scripts = Data.get(this).scripts();
        if (scripts.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 180), 0, 0);
            TextView face = Ui.text(this, "¯\\_(ツ)_/¯", 24, Theme.subText(this));
            face.setGravity(Gravity.CENTER);
            empty.addView(face);
            TextView e = Ui.text(this, "Empty", 15, Theme.subText(this));
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, Ui.dp(this, 8), 0, 0);
            empty.addView(e);
            content.addView(empty);
        } else {
            for (Data.Script s : scripts) {
                content.addView(row(0, s.name, (s.description == null || s.description.isEmpty() ? "" : s.description + " • ") + "v" + s.version, () -> editScript(s)));
            }
        }
        sc.addView(content);
        root.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void editScript(Data.Script existing) {
        Data.Script s = existing != null ? existing : new Data.Script();
        openScriptEditor(s, existing == null);
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value == null ? "" : value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        e.setTextColor(Theme.text(this));
        e.setHintTextColor(Theme.subText(this));
        e.setBackground(Ui.round(Theme.fieldBg(this), Ui.dp(this, 10)));
        e.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 8);
        e.setLayoutParams(lp);
        return e;
    }

    private void openScriptEditor(Data.Script s, boolean isNew) {
        LinearLayout c = column();
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 32));
        EditText name = field("Name", s.name);
        EditText desc = field("Description", s.description);
        EditText matches = field("Matches (e.g. *://*.example.com/*)", s.matches);
        EditText version = field("Version", s.version);
        EditText code = field("Code (JavaScript)", s.code);
        code.setSingleLine(false);
        code.setMinLines(10);
        code.setGravity(Gravity.TOP | Gravity.START);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        c.addView(name);
        c.addView(desc);
        c.addView(matches);
        c.addView(version);
        c.addView(code);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setPadding(0, Ui.dp(this, 18), 0, 0);
        TextView save = pillButton("SAVE", Theme.accent(this), true);
        save.setOnClickListener(v -> {
            s.name = name.getText().toString().trim().isEmpty() ? "New script" : name.getText().toString().trim();
            s.description = desc.getText().toString();
            s.matches = matches.getText().toString();
            s.version = version.getText().toString();
            s.code = code.getText().toString();
            Data.get(this).saveScript(s);
            popPage();
            rebuild();
        });
        btns.addView(save);
        if (!isNew) {
            TextView del = pillButton("DELETE", Theme.red(), false);
            del.setOnClickListener(v -> {
                Data.get(this).deleteScript(s.id);
                popPage();
                rebuild();
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = Ui.dp(this, 10);
            btns.addView(del, dlp);
        }
        c.addView(btns);
        pushCustom("Script", c);
    }

    private void pushCustom(String title, View content) {
        final View old = pageRoot;
        LinearLayout page = scaffold(title, scroll((LinearLayout) content));
        pageRoot = page;
        currentId = "script_edit";
        stack.add("script_edit");
        container.addView(page);
        int w = Ui.screenWidth(this);
        page.setTranslationX(w);
        page.animate().translationX(0).setDuration(220).setInterpolator(new DecelerateInterpolator(1.4f)).start();
        old.animate().translationX(-w * 0.3f).alpha(0.6f).setDuration(220).setInterpolator(new DecelerateInterpolator(1.4f)).start();
    }

    private TextView pillButton(String text, int color, boolean filled) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setPadding(Ui.dp(this, 18), Ui.dp(this, 11), Ui.dp(this, 18), Ui.dp(this, 11));
        if (filled) {
            tv.setTextColor(0xFFFFFFFF);
            tv.setBackground(Ui.rippleRound(this, 0x33FFFFFF, Ui.dp(this, 14)));
            tv.setBackground(Ui.rippleWithContent(Ui.round(color, Ui.dp(this, 14)), 0x33FFFFFF, Ui.dp(this, 14)));
        } else {
            tv.setTextColor(color);
            tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 14)));
        }
        return tv;
    }

    // ---- about --------------------------------------------------------------------------
    private LinearLayout buildAbout() {
        LinearLayout c = column();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(Ui.dp(this, 120), Ui.dp(this, 120));
        llp.topMargin = Ui.dp(this, 26);
        c.addView(logo, llp);
        TextView name = Ui.text(this, "Jump", 18, Theme.text(this), true);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(this, 12);
        c.addView(name, nlp);
        TextView ver = Ui.text(this, JumpApp.VERSION, 15, Theme.subText(this));
        ver.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = Ui.dp(this, 4);
        vlp.bottomMargin = Ui.dp(this, 26);
        c.addView(ver, vlp);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list.addView(row(0, "Debugging info", null, () -> {
            String ua = "";
            try {
                ua = android.webkit.WebSettings.getDefaultUserAgent(this);
            } catch (Throwable ignored) {
            }
            Dialogs.alert(this, "Debugging info", "App: Jump " + JumpApp.VERSION + " (dev.alge.jump)\nAndroid: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\nDevice: " + Build.MANUFACTURER + " " + Build.MODEL
                    + "\nWebView UA: " + ua + "\nPackage: " + getPackageName());
        }));
        list.addView(row(0, "GitHub", "github.com/mhs003/jump", () -> openUrl("https://github.com/mhs003/jump")));
        list.addView(row(0, "Terms of use", null, () -> Dialogs.alert(this, "Terms of use", "Jump is a web browser. You are responsible for the content you access and for complying with the laws that apply to you. The software is provided as-is, without warranty of any kind.")));
        list.addView(row(0, "Privacy policy", null, () -> Dialogs.alert(this, "Privacy policy", "Jump does not collect analytics or telemetry. Browsing history, bookmarks, downloads and settings stay on this device. Network requests are made only to the sites you visit, your chosen search engine, and the translation service when you explicitly use Translate.")));
        list.addView(row(0, "Open source licenses", null, () -> Dialogs.alert(this, "Open source licenses", "Jump Browser is licensed under the GNU General Public License v3.0 or later (see LICENSE in the source repository).\n\nAndroidX Core, Fragment, RecyclerView, ViewPager2 and WebKit (Apache License 2.0).\nZXing core (Apache License 2.0).\n\nJump's browser engine is the system Android WebView.")));
        c.addView(list);
        return scaffold("About", scroll(c));
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            toast("Operation failed");
        }
    }

    // ---- ad blocking --------------------------------------------------------------------
    private LinearLayout buildAdBlock() {
        LinearLayout c = column();
        c.addView(toggleRow("Ad blocking", null, p::adBlock, v -> p.setAdBlock(v)));
        c.addView(toggleRow("Enable built-in filters", "Built-in filters only block common ads", p::builtinFilters, v -> p.setBuiltinFilters(v)));
        c.addView(row(0, "Add filter", null, () -> addFilterDialog()));
        c.addView(row(0, "Add exclude", null, () -> addFilterDialogHint("Add exclude", "@@||example.com^")));
        c.addView(row(0, "Blocked list", AdBlock.get(this).customRules().size() + " custom filters", () -> showBlockedList()));
        c.addView(row(0, "Blocked", "Enabled: " + p.blockedTotal() + " ads blocked, " + AdBlock.summarizeSaved(this) + " saved", () -> {
            Dialogs.confirm(this, "Reset counter", "Reset the blocked ads counter?", "Reset", () -> {
                p.putInt("adblockedtimes", 0);
                p.putLong("adblockedbytes", 0);
                rebuild();
            });
        }));
        c.addView(row(0, "Supported filters", "Jump supports almost all Adblock Plus filters", () -> Dialogs.alert(this, "Ad blocking",
                "Supports almost all Adblock Plus filters.\nYou can block requests from example.com with a filter such as:\n||example.com^ (or simply: example.com)\n\nWildcard is acceptable such as:\n||example.com/js/ads_*.js\n\nFor webpage elements use a filter such as:\nexample.com###ad\n\nYou can unblock special requests with a filter such as:\n@@||example.com^")));
        return scaffold("Ad blocking", scroll(c));
    }

    private void addFilterDialog() {
        Dialogs.build(this).title("Add filter").input("Filter (one per line)", "", true, text -> {
            if (text == null) return;
            for (String line : text.split("\n")) {
                if (line.trim().isEmpty()) continue;
                String err = AdBlock.get(this).addRule(line.trim());
                if (err != null) toast(err);
            }
            rebuild();
        }).positive("Add", null).negative("Cancel", null).show();
    }

    private void addFilterDialogHint(String title, String hint) {
        Dialogs.build(this).title(title).input(hint, "", false, text -> {
            if (text == null || text.trim().isEmpty()) return;
            String err = AdBlock.get(this).addRule(text.trim());
            if (err != null) toast(err);
            rebuild();
        }).positive("Add", null).negative("Cancel", null).show();
    }

    private void showBlockedList() {
        List<String> rules = AdBlock.get(this).customRules();
        if (rules.isEmpty()) {
            Dialogs.alert(this, "Blocked list", "No custom filters");
            return;
        }
        String[] names = rules.toArray(new String[0]);
        Dialogs.build(this).title("Blocked list").items(names, -1, idx -> {
            final String rule = rules.get(idx);
            Dialogs.confirm(this, "Remove filter", rule, "Remove", () -> {
                AdBlock.get(this).removeRule(rule);
                rebuild();
            });
        }).show();
    }

    // ---- site configuration -------------------------------------------------------------
    private LinearLayout buildSites() {
        LinearLayout c = column();
        List<String> sites = Data.get(this).configuredSites();
        if (sites.isEmpty()) {
            c.addView(row(0, "No configuration", null, null));
            c.addView(row(0, "Add site exception", "Add a per-site rule from the browser's site panel (tap the lock icon in the address bar).", null));
        } else {
            for (String s : sites) {
                int f = Data.get(this).siteFlags(s);
                StringBuilder sb = new StringBuilder();
                if ((f & SiteConf.DESKTOP) != 0) sb.append("Desktop site · ");
                if ((f & SiteConf.JS_OFF) != 0) sb.append("JavaScript blocked · ");
                if ((f & SiteConf.ADBLOCK_OFF) != 0) sb.append("Ad blocking off · ");
                if ((f & SiteConf.IMAGES_BLOCK) != 0) sb.append("Images blocked · ");
                if ((f & SiteConf.COOKIES_BLOCK) != 0) sb.append("Cookies blocked · ");
                String sub = sb.length() == 0 ? "No changes" : sb.substring(0, sb.length() - 3);
                c.addView(row(0, s, sub, () -> Dialogs.confirm(this, "Site configuration", "This will reset the site settings for " + s + ".", "Reset", () -> {
                    Data.get(this).setSiteFlags(s, 0);
                    rebuild();
                })));
            }
        }
        return scaffold("Site configuration", scroll(c));
    }

    // ---- password manager ---------------------------------------------------------------
    private LinearLayout buildPasswords() {
        LinearLayout c = column();
        c.addView(toggleRow("Offer to save passwords", "Ask to save login details after submitting a form", p::savedPasswords, v -> p.setSavedPasswords(v)));
        List<Data.PasswordItem> list = Data.get(this).passwords();
        String sub = list.isEmpty() ? "No passwords" : list.size() + (list.size() == 1 ? " saved password" : " saved passwords");
        c.addView(row(0, "Passwords", sub, this::showPasswordsDialog));
        int never = p.neverSavePasswords().size();
        String neverSub = never == 0 ? "No sites" : never + (never == 1 ? " site" : " sites");
        c.addView(row(0, "Sites that never save passwords", neverSub, () -> openPage("password_sites", null, true)));
        return scaffold("Password manager", scroll(c));
    }

    private void showPasswordsDialog() {
        List<Data.PasswordItem> list = Data.get(this).passwords();
        if (list.isEmpty()) {
            Dialogs.alert(this, "Passwords", "No passwords");
            return;
        }
        List<Dialogs.Row> rows = new ArrayList<>();
        for (Data.PasswordItem item : list) {
            String user = item.username == null || item.username.isEmpty() ? "(no username)" : item.username;
            rows.add(new Dialogs.Row(Icons.LOCK, item.site, user));
        }
        Dialogs.build(this).title("Passwords").sheet().rows(rows, idx -> {
            if (idx >= 0 && idx < list.size()) showPasswordItemDialog(list.get(idx));
        }).show();
    }

    private void showPasswordItemDialog(Data.PasswordItem item) {
        String user = item.username == null || item.username.isEmpty() ? "(none)" : item.username;
        String msg = "Site: " + item.site + "\nUsername: " + user + "\nURL: " + item.url;
        Dialogs.build(this).title(item.site).message(msg)
                .positive("Copy password", () -> copyPassword(item.password))
                .neutral("Delete", () -> Dialogs.confirm(this, "Delete password",
                        "Delete the saved password for " + item.site + "?", "Delete", () -> {
                            Data.get(this).deletePassword(item.id);
                            rebuild();
                        }))
                .negative("Close", null).show();
    }

    private void copyPassword(String password) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("password", password == null ? "" : password));
            toast("Copied");
        } catch (Throwable ignored) {
        }
    }

    private LinearLayout buildPasswordSites() {
        LinearLayout c = column();
        c.addView(row(0, "Add site", "Enter a domain that should never save passwords", this::addNeverSaveSiteDialog));
        for (String s : p.neverSavePasswords()) {
            c.addView(row(0, s, "Tap to remove", () -> {
                p.removeNeverSavePassword(s);
                rebuild();
            }));
        }
        return scaffold("Sites that never save passwords", scroll(c));
    }

    private void addNeverSaveSiteDialog() {
        Dialogs.build(this).title("Add site").input("example.com", "", false, text -> {
            if (text == null || text.trim().isEmpty()) return;
            String site = Urls.siteKey(Urls.normalizeAddress(text.trim()));
            if (site.isEmpty()) {
                toast("Enter a valid domain");
                return;
            }
            p.addNeverSavePassword(site);
            rebuild();
        }).positive("Add", null).negative("Cancel", null).show();
    }

    // ---- night mode ---------------------------------------------------------------------
    private LinearLayout buildNight() {
        LinearLayout c = column();
        String[] opts = {"Follow system", "On", "Off"};
        int cur = p.nightMode() == 0 ? 0 : (p.nightMode() == 2 ? 1 : 2);
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            c.addView(row(0, opts[i], cur == i ? "Selected" : null, () -> {
                p.setNightMode(idx == 0 ? 0 : (idx == 1 ? 2 : 1));
                Intent intent = getIntent();
                if (!"home".equals(currentId)) intent.putExtra("page", currentId);
                else intent.removeExtra("page");
                recreate();
            }));
        }
        c.addView(section("Web content"));
        c.addView(row(0, "Night filter for web contents", "Dim brightness of web pages in night mode: " + p.getInt("nightfilter", Theme.isNight(this) ? 77 : 0), () -> {
            String[] vals = {"Off (0)", "Light (40)", "Medium (77)", "Strong (120)"};
            int[] nums = {0, 40, 77, 120};
            Dialogs.build(this).title("Night filter").items(vals, -1, idx -> {
                p.putInt("nightfilter", nums[idx]);
                rebuild();
            }).show();
        }));
        c.addView(toggleRow("Force dark operation for web contents", "When enabled, webpages will be forced to darken, which may cause some pages to behave abnormally.", p::forceDark, p::setForceDark));
        return scaffold("Night mode", scroll(c));
    }

    // ---- reader mode --------------------------------------------------------------------
    private LinearLayout buildReader() {
        LinearLayout c = column();
        c.addView(row(0, "Text size", p.readerTextSize() + "px", () -> {
            String[] vals = {"14px", "16px", "17px", "18px", "20px", "22px", "24px"};
            int[] nums = {14, 16, 17, 18, 20, 22, 24};
            int ch = 2;
            for (int i = 0; i < nums.length; i++) if (nums[i] == p.readerTextSize()) ch = i;
            Dialogs.build(this).title("Text size").items(vals, ch, idx -> {
                p.setReaderTextSize(nums[idx]);
                rebuild();
            }).show();
        }));
        c.addView(row(0, "Theme color", new String[]{"Default", "Light", "Sepia", "Dark"}[Math.min(3, p.readerTheme())], () -> {
            Dialogs.build(this).title("Theme color").items(new String[]{"Default", "Light", "Sepia", "Dark"}, p.readerTheme(), idx -> {
                p.setReaderTheme(idx);
                rebuild();
            }).show();
        }));
        c.addView(toggleRow("Require confirmation to show reader", "Show reader when clicking on the address bar's reader mode icon", p::readerConfirm, v -> p.setReaderConfirm(v)));
        c.addView(row(0, "Custom reader CSS", null, () -> Dialogs.build(this).title("Custom reader CSS").input("CSS", p.readerCss() == null ? "" : p.readerCss(), true, text -> {
            p.setReaderCss(text);
        }).positive("Save", null).negative("Cancel", null).show()));
        return scaffold("Reader mode", scroll(c));
    }

    // ---- toolbars -----------------------------------------------------------------------
    private LinearLayout buildToolbars() {
        LinearLayout c = column();
        String[] modes = {"Sandwich", "Toolbar at top", "Toolbar at bottom", "Two-row toolbar"};
        c.addView(row(0, "Toolbar UI mode", modes[Math.min(3, p.toolbarMode())], () -> Dialogs.build(this).title("Toolbar UI mode").items(modes, p.toolbarMode(), idx -> {
            p.setToolbarMode(idx);
            rebuild();
        }).show()));
        String[] hide = {"Always show", "Scroll to hide/show", "Press to hide/show"};
        c.addView(row(0, "Auto-hide toolbars", hide[Math.min(2, Math.max(0, p.autoHide()))], () -> Dialogs.build(this).title("Auto-hide toolbars").items(hide, Math.max(0, Math.min(2, p.autoHide())), idx -> {
            p.setAutoHide(idx);
            rebuild();
        }).show()));
        c.addView(row(0, "Full-screen", "Hide toolbars and system bars: " + (p.fullscreenMode() == 1 ? "On" : "Off"), () -> {
            p.setFullscreenMode(p.fullscreenMode() == 1 ? 0 : 1);
            rebuild();
        }));
        c.addView(row(0, "Orientation", new String[]{"System", "Auto", "Portrait", "Landscape"}[Math.min(3, p.orientation())], () -> Dialogs.build(this).title("Orientation").items(new String[]{"System", "Auto", "Portrait", "Landscape"}, p.orientation(), idx -> {
            p.setOrientation(idx);
            rebuild();
        }).show()));
        c.addView(row(0, "Long-press actions", "Configure Back, Forward, Home, Tab and Menu button shortcuts", () -> openPage("longpress", null, true)));
        c.addView(toggleRow("Enable search toolbar", "Show search engine shortcuts under the search field", p::searchToolbar, v -> p.setSearchToolbar(v)));
        return scaffold("Toolbars settings", scroll(c));
    }

    // ---- long-press actions -------------------------------------------------------------
    private LinearLayout buildLongPress() {
        LinearLayout c = column();
        c.addView(row(Icons.BACK, "Back button", "Long-press: " + LongPressActions.labelFor(p.keyBack()),
                () -> pickLongPress("Back button", p.keyBack(), p::setKeyBack)));
        c.addView(row(Icons.FORWARD, "Forward button", "Long-press: " + LongPressActions.labelFor(p.keyForward()),
                () -> pickLongPress("Forward button", p.keyForward(), p::setKeyForward)));
        c.addView(row(Icons.HOME, "Home button", "Long-press: " + LongPressActions.labelFor(p.keyHome()),
                () -> pickLongPress("Home button", p.keyHome(), p::setKeyHome)));
        c.addView(row(Icons.TAB, "Tab button", "Long-press: " + LongPressActions.labelFor(p.keyTab()),
                () -> pickLongPress("Tab button", p.keyTab(), p::setKeyTab)));
        c.addView(row(Icons.MENU, "Menu button", "Long-press: " + LongPressActions.labelFor(p.keyMenu()),
                () -> pickLongPress("Menu button", p.keyMenu(), p::setKeyMenu)));
        return scaffold("Long-press actions", scroll(c));
    }

    private void pickLongPress(String title, int current, IntConsumer setter) {
        Dialogs.build(this).title(title + " long-press")
                .items(LongPressActions.labels(), LongPressActions.indexOf(current), idx -> {
                    setter.accept(LongPressActions.idAt(idx));
                    rebuild();
                }).show();
    }
}
