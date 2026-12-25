package dev.alge.jump;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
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
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.ComponentActivity;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Native add-on manager: Installed / Store tabs, extension and service lists, provider groups. */
public class AddonsActivity extends ComponentActivity implements AddonManager.Listener {
    private static final int TAB_INSTALLED = 0;
    private static final int TAB_STORE = 1;
    private static final int REQ_INSTALL_ZIP = 4101;
    private static final int KIND_EXTENSION = 0;
    private static final int KIND_SERVICE = 1;
    private static final int STORE_FILTER_ALL = 0;
    private static final int STORE_FILTER_EXTENSION = 1;
    private static final int STORE_FILTER_SERVICE = 2;

    private AddonManager mgr;
    private Data data;
    private int statusBar;
    private int navBottom;
    private int currentTab = TAB_INSTALLED;
    private int installedKind = KIND_EXTENSION;
    private boolean resumed;
    private boolean firstResume = true;
    private boolean refreshing;
    private boolean addingRepo;
    private boolean installingFromFile;
    private Uri pendingDeepLink;
    private boolean swipeAnimating;
    private boolean finishing;
    private Object backToken;
    private android.app.Activity belowActivity;
    private final Set<String> busy = new HashSet<>();
    private final int[] scrollPositions = new int[2];

    private SwipeBackFrame swipeRoot;
    private LinearLayout root;
    private ScrollView scrollView;
    private LinearLayout content;
    private TextView tabInstalled;
    private TextView tabStore;
    private View tabIndicator;
    private LinearLayout installedSubBar;
    private TextView subExtensions;
    private TextView subServices;

    private LinearLayout installedHeader;
    private EditText installedSearch;
    private ImageView installedSearchClear;
    private LinearLayout storeHeader;
    private EditText storeSearch;
    private ImageView storeSearchClear;
    private TextView storeTypeAll;
    private TextView storeTypeExtensions;
    private TextView storeTypeServices;
    private LinearLayout storeSourceChip;
    private TextView storeSourceLabel;
    private CompactButton storeAddButton;
    private CompactButton storeInstallButton;
    private ImageView storeRefreshIcon;
    private ProgressBar storeRefreshProgress;
    private String installedQuery = "";
    private boolean suppressInstalledSearch;
    private String storeQuery = "";
    private int storeTypeFilter = STORE_FILTER_ALL;
    private String storeRepoFilter = "";
    private boolean suppressStoreSearch;
    private final Set<String> collapsedRepos = new HashSet<>();

    private static final class ServiceInfo {
        boolean running;
        String url = "";
        String lanUrl = "";
        String token = "";
        String error = "";
    }

    private static final class Status {
        final String label;
        final int color;
        final boolean error;

        Status(String label, int color) {
            this(label, color, false);
        }

        Status(String label, int color, boolean error) {
            this.label = label;
            this.color = color;
            this.error = error;
        }
    }

    private static final class CompactButton {
        final LinearLayout view;
        final TextView label;

        CompactButton(LinearLayout view, TextView label) {
            this.view = view;
            this.label = label;
        }
    }

    private static final class StoreGroup {
        final Data.AddonRepo repo;
        final AddonRepo.Index index;
        final List<AddonRepo.Addon> addons = new ArrayList<>();
        int total;

        StoreGroup(Data.AddonRepo repo, AddonRepo.Index index) {
            this.repo = repo;
            this.index = index;
        }
    }

    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private static void medium(TextView tv) {
        tv.setTypeface(MEDIUM);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Theme.applyTranslucentActivityTheme(this);
        super.onCreate(savedInstanceState);
        Ui.edgeToEdge(this);
        Theme.makeWindowTranslucent(this);
        mgr = AddonManager.get(this);
        data = Data.get(this);
        belowActivity = PageTransitions.takeBelow();
        statusBar = Ui.statusBarHeight(this);
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("tab", TAB_INSTALLED);
            installedKind = savedInstanceState.getInt("kind", KIND_EXTENSION);
            scrollPositions[TAB_INSTALLED] = savedInstanceState.getInt("scroll_installed", 0);
            scrollPositions[TAB_STORE] = savedInstanceState.getInt("scroll_store", 0);
        }
        buildLayout();
        mgr.addListener(this);
        Uri link = getIntent() == null ? null : addonsLink(getIntent().getData());
        if (link != null) pendingDeepLink = link;
        if (Build.VERSION.SDK_INT < 34) {
            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    finishSlide();
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scrollView != null) scrollPositions[currentTab] = scrollView.getScrollY();
        outState.putInt("tab", currentTab);
        outState.putInt("kind", installedKind);
        outState.putInt("scroll_installed", scrollPositions[TAB_INSTALLED]);
        outState.putInt("scroll_store", scrollPositions[TAB_STORE]);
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
        resumed = true;
        mgr.startServiceHeartbeat();
        mgr.reconcileServices();
        if (firstResume) {
            firstResume = false;
            renderAndRestoreScroll(scrollPositions[currentTab]);
            Uri link = pendingDeepLink;
            pendingDeepLink = null;
            if (link != null) handleDeepLink(link);
        } else {
            renderPreservingScroll();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Uri link = intent == null ? null : addonsLink(intent.getData());
        if (link == null) return;
        if (resumed && !isFinishing() && !isDestroyed()) handleDeepLink(link);
        else pendingDeepLink = link;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_INSTALL_ZIP && resultCode == Activity.RESULT_OK
                && data != null && data.getData() != null) {
            installExtensionFile(data.getData());
        }
    }

    @Override
    protected void onPause() {
        if (backToken != null) {
            BackSwipe.unregister(this, backToken);
            backToken = null;
        }
        resumed = false;
        mgr.stopServiceHeartbeat();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (backToken != null) {
            BackSwipe.unregister(this, backToken);
            backToken = null;
        }
        mgr.removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onAddonsChanged() {
        runOnUiThread(() -> {
            if (resumed && !isFinishing() && !isDestroyed()) renderPreservingScroll();
        });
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
            root.setTranslationX(progress * Ui.screenWidth(AddonsActivity.this));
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
            root.animate().translationX(Ui.screenWidth(AddonsActivity.this)).setDuration(180)
                    .setInterpolator(new AccelerateInterpolator(1.3f))
                    .withEndAction(() -> {
                        swipeAnimating = false;
                        finish();
                        overridePendingTransition(0, 0);
                    }).start();
            PageTransitions.animateBelow(belowActivity, 1f, 180);
        }
    };

    // ---- layout -------------------------------------------------------------------------

    private void buildLayout() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.bg(this));
        root.setPadding(0, statusBar, 0, 0);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            statusBar = insets.getSystemWindowInsetTop();
            navBottom = insets.getSystemWindowInsetBottom();
            root.setPadding(0, statusBar, 0, 0);
            if (content != null) applyContentPadding();
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 56)));
        ImageView back = actionIcon(Icons.ARROW_LEFT, "Navigation up", v -> finishSlide());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        blp.leftMargin = Ui.dp(this, 2);
        header.addView(back, blp);
        TextView title = Ui.text(this, "Add-ons", 18, Theme.text(this), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 2);
        header.addView(title, tlp);
        root.addView(header);
        root.addView(Ui.line(this, Theme.divider(this), 1));

        FrameLayout tabsWrap = new FrameLayout(this);
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabInstalled = tabView("Installed", () -> switchTab(TAB_INSTALLED));
        tabStore = tabView("Store", () -> switchTab(TAB_STORE));
        tabRow.addView(tabInstalled, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        tabRow.addView(tabStore, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        tabsWrap.addView(tabRow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tabIndicator = new View(this);
        tabIndicator.setBackground(Ui.round(Theme.accent(this), Ui.dp(this, 1)));
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                Math.max(1, Ui.screenWidth(this) / 2), Ui.dp(this, 2), Gravity.BOTTOM);
        tabsWrap.addView(tabIndicator, ilp);
        root.addView(tabsWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46)));
        root.addView(Ui.line(this, Theme.divider(this), 1));

        installedSubBar = new LinearLayout(this);
        installedSubBar.setOrientation(LinearLayout.HORIZONTAL);
        installedSubBar.setGravity(Gravity.CENTER_VERTICAL);
        installedSubBar.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 4));
        subExtensions = segTab(() -> switchInstalledKind(KIND_EXTENSION));
        subServices = segTab(() -> switchInstalledKind(KIND_SERVICE));
        LinearLayout.LayoutParams slp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
        slp1.rightMargin = Ui.dp(this, 20);
        installedSubBar.addView(subExtensions, slp1);
        installedSubBar.addView(subServices, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40)));
        root.addView(installedSubBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 48)));

        buildInstalledHeader();
        root.addView(installedHeader, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildStoreHeader();
        root.addView(storeHeader, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(false);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        applyContentPadding();
        scrollView.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        swipeRoot = new SwipeBackFrame(this);
        swipeRoot.setListener(swipeListener);
        swipeRoot.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(swipeRoot);
        updateChrome(false);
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
    }

    private void applyContentPadding() {
        if (content == null) return;
        content.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 32) + navBottom);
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

    private TextView tabView(String label, Runnable onClick) {
        TextView tv = Ui.text(this, label, 15, Theme.subText(this));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setBackground(Ui.rippleRect(this, Theme.ripple(this)));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private TextView segTab(Runnable onClick) {
        TextView tv = Ui.text(this, "", 13.5f, Theme.subText(this));
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        tv.setSingleLine(true);
        tv.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
        tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 12)));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void updateChrome(boolean animate) {
        boolean installed = currentTab == TAB_INSTALLED;
        tabInstalled.setTextColor(installed ? Theme.accent(this) : Theme.subText(this));
        tabStore.setTextColor(installed ? Theme.subText(this) : Theme.accent(this));
        tabInstalled.setTypeface(installed ? MEDIUM : Typeface.DEFAULT);
        tabStore.setTypeface(installed ? Typeface.DEFAULT : MEDIUM);
        float target = currentTab * tabIndicator.getLayoutParams().width;
        if (animate) {
            tabIndicator.animate().translationX(target).setDuration(180).start();
        } else {
            tabIndicator.animate().cancel();
            tabIndicator.setTranslationX(target);
        }
        installedSubBar.setVisibility(installed ? View.VISIBLE : View.GONE);
        if (installedHeader != null) installedHeader.setVisibility(installed ? View.VISIBLE : View.GONE);
        if (storeHeader != null) storeHeader.setVisibility(installed ? View.GONE : View.VISIBLE);
        if (installed) updateSubTabs();
        else updateStoreHeader();
    }

    private void updateSubTabs() {
        int ext = 0, svc = 0;
        for (Data.Addon a : mgr.installed()) {
            if (AddonManifest.TYPE_EXTENSION.equals(a.type)) ext++;
            else if (AddonManifest.TYPE_SERVICE.equals(a.type)) svc++;
        }
        subExtensions.setText("Extensions (" + ext + ")");
        subServices.setText("Services (" + svc + ")");
        styleSeg(subExtensions, installedKind == KIND_EXTENSION);
        styleSeg(subServices, installedKind == KIND_SERVICE);
    }

    private void styleSeg(TextView tv, boolean selected) {
        tv.setTextColor(selected ? Theme.accent(this) : Theme.subText(this));
        tv.setTypeface(selected ? MEDIUM : Typeface.DEFAULT);
        tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 12)));
    }

    private void switchTab(int tab) {
        if (tab == currentTab) return;
        scrollPositions[currentTab] = scrollView.getScrollY();
        hideSoftInput();
        currentTab = tab;
        updateChrome(true);
        renderAndRestoreScroll(scrollPositions[currentTab]);
    }

    private void switchInstalledKind(int kind) {
        if (kind == installedKind) return;
        installedKind = kind;
        scrollPositions[TAB_INSTALLED] = 0;
        updateSubTabs();
        renderAndRestoreScroll(0);
    }

    private void render() {
        if (content == null) return;
        applyContentPadding();
        if (currentTab == TAB_INSTALLED) updateSubTabs();
        content.removeAllViews();
        if (currentTab == TAB_INSTALLED) {
            if (installedKind == KIND_EXTENSION) {
                renderInstalled(AddonManifest.TYPE_EXTENSION, Icons.SCRIPTS, "extensions", "Extensions");
            } else {
                renderInstalled(AddonManifest.TYPE_SERVICE, Icons.WRENCH, "services", "Services");
            }
        } else {
            updateStoreHeader();
            renderStore();
        }
    }

    private void renderPreservingScroll() {
        renderAndRestoreScroll(scrollView.getScrollY());
    }

    private void renderAndRestoreScroll(final int y) {
        if (isFinishing() || isDestroyed() || content == null || scrollView == null) return;
        render();
        scrollView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                ViewTreeObserver obs = scrollView.getViewTreeObserver();
                if (obs.isAlive()) obs.removeOnPreDrawListener(this);
                if (scrollView.isAttachedToWindow()) {
                    int max = Math.max(0, content.getHeight() - scrollView.getHeight());
                    scrollView.scrollTo(0, Math.max(0, Math.min(y, max)));
                }
                return true;
            }
        });
    }

    // ---- installed tab ------------------------------------------------------------------

    private void renderInstalled(String type, int iconId, String lower, String title) {
        String q = installedQuery == null ? "" : installedQuery.trim().toLowerCase(Locale.ROOT);
        List<Data.Addon> items = new ArrayList<>();
        for (Data.Addon a : mgr.installed()) {
            if (!type.equals(a.type)) continue;
            if (!q.isEmpty() && !matchesInstalled(a, q)) continue;
            items.add(a);
        }
        if (items.isEmpty()) {
            if (!q.isEmpty()) {
                content.addView(emptyState(Icons.SEARCH, "No add-ons match",
                        "Try a different search for installed " + lower + ".",
                        "Clear search", this::clearInstalledSearch));
            } else {
                content.addView(emptyState(iconId, "No " + lower + " installed",
                        "Browse the Store to install " + lower + ".", "Open Store", () -> switchTab(TAB_STORE)));
            }
            return;
        }
        for (Data.Addon a : items) content.addView(installedCard(a));
    }

    private boolean matchesInstalled(Data.Addon a, String q) {
        StringBuilder hay = new StringBuilder();
        hay.append(safe(a.name, "")).append(' ')
                .append(safe(a.id, "")).append(' ')
                .append(safe(a.version, "")).append(' ')
                .append(safe(a.type, "")).append(' ')
                .append(safe(a.permissions, "")).append(' ')
                .append(descriptionOf(a));
        return hay.toString().toLowerCase(Locale.ROOT).contains(q);
    }

    private void clearInstalledSearch() {
        suppressInstalledSearch = true;
        if (installedSearch != null) installedSearch.setText("");
        suppressInstalledSearch = false;
        installedQuery = "";
        updateInstalledHeader();
        renderAndRestoreScroll(0);
    }

    private void updateInstalledHeader() {
        if (installedSearchClear != null) {
            installedSearchClear.setVisibility(installedQuery == null || installedQuery.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private View installedCard(Data.Addon a) {
        boolean service = AddonManifest.TYPE_SERVICE.equals(a.type);
        boolean pending = service && !a.installed;
        ServiceInfo si = service ? serviceInfo(a) : null;
        Status status = statusOf(a, si);

        LinearLayout card = row();
        card.setOnClickListener(v -> openInstalledSheet(a));
        ImageView icon = addonIcon(iconId(AddonManager.parseManifest(a), service));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
        ilp.rightMargin = Ui.dp(this, 22);
        card.addView(icon, ilp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.addView(mid, mlp);

        TextView name = Ui.text(this, safe(a.name, a.id), 14.5f, Theme.text(this));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name);
        TextView meta = Ui.text(this, "v" + safe(a.version, "?") + " · " + (service ? "Service" : "Extension"), 12, Theme.subText(this));
        meta.setPadding(0, Ui.dp(this, 3), 0, 0);
        mid.addView(meta);
        String desc = descriptionOf(a);
        if (!desc.isEmpty()) {
            TextView dv = Ui.text(this, desc, 12, Theme.subText(this));
            dv.setMaxLines(2);
            dv.setEllipsize(TextUtils.TruncateAt.END);
            dv.setLineSpacing(Ui.dp(this, 2), 1f);
            dv.setPadding(0, Ui.dp(this, 4), 0, 0);
            mid.addView(dv);
        }
        TextView st = Ui.text(this, status.label, 12, status.error ? Theme.red() : status.color);
        st.setPadding(0, Ui.dp(this, 6), 0, 0);
        st.setSingleLine(true);
        st.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(st);

        if (a.restricted) {
            TextView unrestrict = pillButton("Unrestrict", true, () -> confirmUnrestrict(a));
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 44));
            ulp.leftMargin = Ui.dp(this, 4);
            card.addView(unrestrict, ulp);
        } else if (pending) {
            TextView check = pillButton("Check", true, () -> {
                mgr.reconcileServices();
                renderPreservingScroll();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 44));
            clp.leftMargin = Ui.dp(this, 4);
            card.addView(check, clp);
        } else {
            FrameLayout wrap = switchControl(a.enabled, a.name, () -> {
                boolean next = !a.enabled;
                a.enabled = next;
                mgr.setEnabled(a.id, next);
                st.setText(next ? "Enabled" : "Disabled");
                st.setTextColor(Theme.subText(this));
            });
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
            wlp.leftMargin = Ui.dp(this, 4);
            card.addView(wrap, wlp);
        }
        return card;
    }

    private FrameLayout switchControl(boolean enabled, String name, Runnable action) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        wrap.setContentDescription((enabled ? "Disable " : "Enable ") + (name == null ? "add-on" : name));
        SwitchView sw = new SwitchView(this);
        sw.snap(enabled);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 22), Gravity.CENTER);
        wrap.addView(sw, slp);
        wrap.setOnClickListener(v -> {
            sw.animateTo(!enabled);
            action.run();
        });
        return wrap;
    }

    private void openInstalledSheet(Data.Addon ref) {
        Data.Addon a = mgr.addon(ref.id);
        if (a == null) return;
        boolean service = AddonManifest.TYPE_SERVICE.equals(a.type);
        ServiceInfo si = service ? serviceInfo(a) : null;
        Status status = statusOf(a, si);
        String perms = permsOf(a);
        StringBuilder detail = new StringBuilder();
        String desc = descriptionOf(a);
        if (!desc.isEmpty()) detail.append(desc).append("\n\n");
        detail.append("ID: ").append(a.id).append('\n');
        if (a.restricted) {
            detail.append("Source: Not installed from a repository. Restricted until you unrestrict it.\n");
        }
        detail.append("Permissions:\n").append(permissionsDetail(AddonManager.permissionsOf(a.permissions))).append('\n');
        detail.append("Status: ").append(status.label).append('\n');
        if (service && si.running) {
            if (!si.url.isEmpty()) detail.append("Endpoint: ").append(si.url).append('\n');
            if (!si.lanUrl.isEmpty()) detail.append("Network endpoint: ").append(si.lanUrl).append('\n');
            if (!si.token.isEmpty()) detail.append("Token: ").append(si.token).append('\n');
        }
        if (service && si.error != null && !si.error.isEmpty()) {
            detail.append("Error: ").append(si.error).append('\n');
        }

        List<Dialogs.Row> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        AddonManifest am = service ? AddonManager.parseManifest(a) : null;
        if (service && a.installed && a.enabled && am != null && !am.settingsEntry.isEmpty()) {
            addRow(rows, actions, Icons.EXTERNAL, "Open add-on", "Open its native UI", 0, () -> openServiceUi(a));
        }
        if (service && si.running) {
            if (!si.url.isEmpty()) {
                addRow(rows, actions, Icons.COPY, "Copy endpoint", si.url, 0,
                        () -> copy("Endpoint", si.url));
            }
            if (!si.lanUrl.isEmpty()) {
                addRow(rows, actions, Icons.COPY, "Copy network endpoint", si.lanUrl, 0,
                        () -> copy("Network endpoint", si.lanUrl));
            }
            if (!si.token.isEmpty()) {
                addRow(rows, actions, Icons.COPY, "Copy token", null, 0,
                        () -> copy("Token", si.token));
            }
        }
        if (service && !a.installed) {
            addRow(rows, actions, Icons.RELOAD, "Check installation", "Finish installing in Android, then check again", 0, () -> {
                mgr.reconcileServices();
                renderPreservingScroll();
            });
        }
        if (a.restricted) {
            addRow(rows, actions, Icons.SHIELD_CHECK, "Unrestrict add-on",
                    "Trust this add-on and enable it", 0, () -> confirmUnrestrict(a));
        } else if (a.installed) {
            final boolean serviceType = service;
            addRow(rows, actions, Icons.POWER, a.enabled ? "Disable" : "Enable", null, 0,
                    () -> {
                        mgr.setEnabled(a.id, !a.enabled);
                        if (!serviceType) renderPreservingScroll();
                    });
        }
        AddonRepo.Addon store = findStoreAddon(a.id);
        AddonRepo.Version latest = store == null ? null : store.latest();
        if (latest != null && latest.versionCode > a.versionCode) {
            addRow(rows, actions, Icons.DOWNLOAD, "Update to v" + latest.version, null, 0,
                    () -> startInstall(store.repoUrl, a.id));
        }
        addRow(rows, actions, Icons.TRASH, "Uninstall",
                service ? "Opens Android's uninstaller" : "Removes add-on files", 0,
                () -> confirmUninstall(a));

        Dialogs.build(this).sheet()
                .header((service ? "Service" : "Extension") + " · v" + safe(a.version, "?"), iconId(am, service))
                .title(safe(a.name, a.id))
                .message(detail.toString().trim())
                .rows(rows, idx -> {
                    if (idx >= 0 && idx < actions.size()) content.post(actions.get(idx));
                })
                .show();
    }

    private void openServiceUi(Data.Addon a) {
        if (a == null) return;
        if (!mgr.openServiceUi(this, a.id)) Ui.toast(this, "Add-on is not ready yet");
    }

    private void confirmUnrestrict(Data.Addon a) {
        String name = safe(a.name, a.id);
        String message = name + " was not installed from a repository. Jump cannot verify where it came from or that it is safe.\n\nOnly unrestrict add-ons you trust.";
        Dialogs.confirm(this, "Unrestrict add-on", message, "Unrestrict", () -> {
            mgr.unrestrict(a.id);
            Ui.toast(this, "Add-on unrestricted");
            renderPreservingScroll();
        });
    }

    private void confirmUninstall(Data.Addon a) {
        Dialogs.confirm(this, "Uninstall add-on", "Uninstall " + safe(a.name, a.id) + "?", "Uninstall", () -> {
            mgr.uninstall(a.id, (ok, msg) -> {
                if (!ok) Ui.toast(this, msg);
                renderPreservingScroll();
            });
        });
    }

    // ---- store tab ----------------------------------------------------------------------

    private void buildInstalledHeader() {
        installedHeader = new LinearLayout(this);
        installedHeader.setOrientation(LinearLayout.VERTICAL);
        installedHeader.setBackgroundColor(Theme.bg(this));
        installedHeader.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 2));

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(Ui.roundStroke(Theme.fieldBg(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 12)));
        searchBox.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageDrawable(Icons.get(this, Icons.SEARCH, Theme.hint(this)));
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));

        installedSearch = new EditText(this);
        installedSearch.setBackground(null);
        installedSearch.setHint("Search installed add-ons");
        installedSearch.setHintTextColor(Theme.hint(this));
        installedSearch.setTextColor(Theme.text(this));
        installedSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        installedSearch.setSingleLine(true);
        installedSearch.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        installedSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        installedSearch.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        installedSearch.setContentDescription("Search installed add-ons");
        searchBox.addView(installedSearch, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f));

        installedSearchClear = new ImageView(this);
        installedSearchClear.setImageDrawable(Icons.get(this, Icons.CLOSE, Theme.subText(this)));
        installedSearchClear.setScaleType(ImageView.ScaleType.CENTER);
        installedSearchClear.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        installedSearchClear.setContentDescription("Clear search");
        installedSearchClear.setVisibility(View.GONE);
        searchBox.addView(installedSearchClear, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        installedSearchClear.setOnClickListener(v -> {
            if (installedSearch != null) {
                installedSearch.setText("");
                installedSearch.requestFocus();
            }
        });

        installedSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressInstalledSearch) return;
                String q = s == null ? "" : s.toString();
                if (q.equals(installedQuery)) return;
                installedQuery = q;
                updateInstalledHeader();
                if (currentTab == TAB_INSTALLED && !isFinishing() && !isDestroyed()) {
                    renderAndRestoreScroll(0);
                }
            }
        });

        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        sbLp.leftMargin = Ui.dp(this, 16);
        sbLp.rightMargin = Ui.dp(this, 16);
        installedHeader.addView(searchBox, sbLp);
        updateInstalledHeader();
    }

    private void buildStoreHeader() {
        storeHeader = new LinearLayout(this);
        storeHeader.setOrientation(LinearLayout.VERTICAL);
        storeHeader.setBackgroundColor(Theme.bg(this));
        storeHeader.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));

        LinearLayout searchBox = new LinearLayout(this);
        searchBox.setOrientation(LinearLayout.HORIZONTAL);
        searchBox.setGravity(Gravity.CENTER_VERTICAL);
        searchBox.setBackground(Ui.roundStroke(Theme.fieldBg(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 12)));
        searchBox.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 4), 0);

        ImageView searchIcon = new ImageView(this);
        searchIcon.setImageDrawable(Icons.get(this, Icons.SEARCH, Theme.hint(this)));
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBox.addView(searchIcon, new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)));

        storeSearch = new EditText(this);
        storeSearch.setBackground(null);
        storeSearch.setHint("Search add-ons");
        storeSearch.setHintTextColor(Theme.hint(this));
        storeSearch.setTextColor(Theme.text(this));
        storeSearch.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        storeSearch.setSingleLine(true);
        storeSearch.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        storeSearch.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        storeSearch.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        storeSearch.setContentDescription("Search add-ons");
        searchBox.addView(storeSearch, new LinearLayout.LayoutParams(0, Ui.dp(this, 44), 1f));

        storeSearchClear = new ImageView(this);
        storeSearchClear.setImageDrawable(Icons.get(this, Icons.CLOSE, Theme.subText(this)));
        storeSearchClear.setScaleType(ImageView.ScaleType.CENTER);
        storeSearchClear.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        storeSearchClear.setContentDescription("Clear search");
        storeSearchClear.setVisibility(View.GONE);
        searchBox.addView(storeSearchClear, new LinearLayout.LayoutParams(Ui.dp(this, 32), Ui.dp(this, 32)));
        storeSearchClear.setOnClickListener(v -> {
            if (storeSearch != null) {
                storeSearch.setText("");
                storeSearch.requestFocus();
            }
        });

        storeSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressStoreSearch) return;
                String q = s == null ? "" : s.toString();
                if (q.equals(storeQuery)) return;
                storeQuery = q;
                if (storeSearchClear != null) {
                    storeSearchClear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                }
                if (currentTab == TAB_STORE && !isFinishing() && !isDestroyed()) {
                    updateStoreHeader();
                    renderAndRestoreScroll(0);
                }
            }
        });

        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44));
        sbLp.leftMargin = Ui.dp(this, 16);
        sbLp.rightMargin = Ui.dp(this, 16);
        storeHeader.addView(searchBox, sbLp);

        HorizontalScrollView filterScroll = new HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        filterScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout filters = new LinearLayout(this);
        filters.setOrientation(LinearLayout.HORIZONTAL);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filters.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);

        storeSourceChip = new LinearLayout(this);
        storeSourceChip.setOrientation(LinearLayout.HORIZONTAL);
        storeSourceChip.setGravity(Gravity.CENTER_VERTICAL);
        storeSourceChip.setMinimumHeight(Ui.dp(this, 36));
        storeSourceChip.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 8), 0);
        storeSourceLabel = Ui.text(this, "All repositories", 13, Theme.subText(this));
        storeSourceLabel.setSingleLine(true);
        storeSourceLabel.setEllipsize(TextUtils.TruncateAt.END);
        storeSourceLabel.setMaxWidth(Ui.dp(this, 150));
        storeSourceChip.addView(storeSourceLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ImageView sourceChevron = new ImageView(this);
        sourceChevron.setImageDrawable(Icons.get(this, Icons.CHEVRON_DOWN, Theme.subText(this)));
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
        sclp.leftMargin = Ui.dp(this, 2);
        storeSourceChip.addView(sourceChevron, sclp);
        storeSourceChip.setOnClickListener(v -> showRepoPicker());
        filters.addView(storeSourceChip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36)));

        View sep = new View(this);
        sep.setBackgroundColor(Theme.divider(this));
        LinearLayout.LayoutParams seplp = new LinearLayout.LayoutParams(Ui.dp(this, 1), Ui.dp(this, 18));
        seplp.leftMargin = Ui.dp(this, 8);
        seplp.rightMargin = Ui.dp(this, 4);
        filters.addView(sep, seplp);

        storeTypeAll = typeChip("All", STORE_FILTER_ALL);
        storeTypeExtensions = typeChip("Extensions", STORE_FILTER_EXTENSION);
        storeTypeServices = typeChip("Services", STORE_FILTER_SERVICE);
        addFilterChip(filters, storeTypeAll);
        addFilterChip(filters, storeTypeExtensions);
        addFilterChip(filters, storeTypeServices);

        filterScroll.addView(filters, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40)));
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40));
        hslp.topMargin = Ui.dp(this, 4);
        storeHeader.addView(filterScroll, hslp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);

        storeAddButton = compactButton(Icons.PLUS, "Add repository", this::showAddRepoDialog);
        storeInstallButton = compactButton(Icons.FOLDER, "Install file", this::pickExtensionZip);
        actions.addView(storeAddButton.view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36)));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36));
        ilp.leftMargin = Ui.dp(this, 2);
        actions.addView(storeInstallButton.view, ilp);
        actions.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        FrameLayout refreshBox = new FrameLayout(this);
        refreshBox.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        refreshBox.setContentDescription("Refresh repositories");
        storeRefreshIcon = new ImageView(this);
        storeRefreshIcon.setImageDrawable(Icons.get(this, Icons.RELOAD, Theme.icon(this)));
        storeRefreshIcon.setScaleType(ImageView.ScaleType.CENTER);
        refreshBox.addView(storeRefreshIcon, new FrameLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        storeRefreshProgress = new ProgressBar(this);
        storeRefreshProgress.setIndeterminate(true);
        storeRefreshProgress.setIndeterminateTintList(ColorStateList.valueOf(Theme.accent(this)));
        storeRefreshProgress.setVisibility(View.GONE);
        refreshBox.addView(storeRefreshProgress, new FrameLayout.LayoutParams(
                Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));
        refreshBox.setOnClickListener(v -> doRefresh());
        actions.addView(refreshBox, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
        storeHeader.addView(actions, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40)));

        updateStoreHeader();
    }

    private TextView typeChip(String label, int filter) {
        TextView tv = Ui.text(this, label, 13, Theme.subText(this));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMinimumHeight(Ui.dp(this, 36));
        tv.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        tv.setOnClickListener(v -> {
            if (storeTypeFilter == filter) return;
            storeTypeFilter = filter;
            updateStoreHeader();
            renderAndRestoreScroll(0);
        });
        return tv;
    }

    private void addFilterChip(LinearLayout row, TextView chip) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36));
        lp.leftMargin = Ui.dp(this, 4);
        row.addView(chip, lp);
    }

    private void styleFilterChip(TextView tv, boolean selected) {
        tv.setTextColor(selected ? Theme.accent(this) : Theme.subText(this));
        tv.setTypeface(selected ? MEDIUM : Typeface.DEFAULT);
        float r = Ui.dp(this, 18);
        if (selected) {
            tv.setBackground(Ui.rippleWithContent(
                    Ui.round(Theme.alpha(Theme.accent(this), 0.12f), r),
                    Theme.ripple(this), r));
        } else {
            tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), r));
        }
    }

    private CompactButton compactButton(int iconId, String label, Runnable action) {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setMinimumHeight(Ui.dp(this, 36));
        view.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 12), 0);
        view.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 12)));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Icons.get(this, iconId, Theme.accent(this)));
        view.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16)));
        TextView text = Ui.text(this, label, 13, Theme.accent(this));
        medium(text);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Ui.dp(this, 6);
        view.addView(text, tlp);
        view.setOnClickListener(v -> action.run());
        view.setContentDescription(label);
        return new CompactButton(view, text);
    }

    private void updateStoreHeader() {
        if (storeHeader == null) return;
        if (storeSearchClear != null) {
            storeSearchClear.setVisibility(storeQuery == null || storeQuery.isEmpty() ? View.GONE : View.VISIBLE);
        }
        styleFilterChip(storeTypeAll, storeTypeFilter == STORE_FILTER_ALL);
        styleFilterChip(storeTypeExtensions, storeTypeFilter == STORE_FILTER_EXTENSION);
        styleFilterChip(storeTypeServices, storeTypeFilter == STORE_FILTER_SERVICE);

        String source = "All repositories";
        boolean scoped = false;
        if (!storeRepoFilter.isEmpty()) {
            Data.AddonRepo r = data.addonRepo(storeRepoFilter);
            if (r == null) {
                storeRepoFilter = "";
            } else {
                AddonRepo.Index idx = mgr.parseIndex(r);
                source = idx.name == null || idx.name.trim().isEmpty() ? safe(r.name, "Repository") : idx.name.trim();
                scoped = true;
            }
        }
        storeSourceLabel.setText(source);
        storeSourceLabel.setTextColor(scoped ? Theme.accent(this) : Theme.subText(this));
        storeSourceLabel.setTypeface(scoped ? MEDIUM : Typeface.DEFAULT);
        float r = Ui.dp(this, 18);
        if (scoped) {
            storeSourceChip.setBackground(Ui.rippleWithContent(
                    Ui.round(Theme.alpha(Theme.accent(this), 0.12f), r),
                    Theme.ripple(this), r));
        } else {
            storeSourceChip.setBackground(Ui.rippleRound(this, Theme.ripple(this), r));
        }

        if (storeAddButton != null) {
            storeAddButton.label.setText(addingRepo ? "Adding…" : "Add repository");
            storeAddButton.view.setAlpha(addingRepo ? 0.5f : 1f);
            storeAddButton.view.setContentDescription(addingRepo ? "Adding repository" : "Add repository");
        }
        if (storeInstallButton != null) {
            storeInstallButton.label.setText(installingFromFile ? "Installing…" : "Install file");
            storeInstallButton.view.setAlpha(installingFromFile ? 0.5f : 1f);
            storeInstallButton.view.setContentDescription(installingFromFile ? "Installing extension" : "Install file");
        }
        if (storeRefreshIcon != null) {
            storeRefreshIcon.setAlpha(refreshing ? 0.35f : 1f);
            storeRefreshProgress.setVisibility(refreshing ? View.VISIBLE : View.GONE);
        }
    }

    private void showRepoPicker() {
        List<Data.AddonRepo> repos = data.addonRepos();
        List<Dialogs.Row> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        rows.add(new Dialogs.Row(Icons.LIST, "All repositories",
                repos.size() + (repos.size() == 1 ? " repository" : " repositories"), 0, storeRepoFilter.isEmpty()));
        actions.add(() -> {
            storeRepoFilter = "";
            updateStoreHeader();
            renderAndRestoreScroll(0);
        });
        for (Data.AddonRepo r : repos) {
            AddonRepo.Index idx = mgr.parseIndex(r);
            String name = idx.name == null || idx.name.trim().isEmpty() ? safe(r.name, "Add-on repository") : idx.name.trim();
            int count = idx.addons.size();
            rows.add(new Dialogs.Row(Icons.FOLDER, name,
                    count + (count == 1 ? " add-on · " : " add-ons · ") + safe(r.url, ""),
                    0, r.url.equals(storeRepoFilter)));
            actions.add(() -> {
                storeRepoFilter = r.url;
                updateStoreHeader();
                renderAndRestoreScroll(0);
            });
        }
        Dialogs.build(this).sheet()
                .header("Filter by provider", Icons.FOLDER)
                .title("Repositories")
                .rows(rows, idx -> {
                    if (idx >= 0 && idx < actions.size()) content.post(actions.get(idx));
                })
                .show();
    }

    private void clearStoreFilters() {
        storeTypeFilter = STORE_FILTER_ALL;
        storeRepoFilter = "";
        suppressStoreSearch = true;
        if (storeSearch != null) storeSearch.setText("");
        suppressStoreSearch = false;
        storeQuery = "";
        updateStoreHeader();
        renderAndRestoreScroll(0);
    }

    private void hideSoftInput() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && root != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
            if (storeSearch != null) storeSearch.clearFocus();
            if (installedSearch != null) installedSearch.clearFocus();
        } catch (Throwable ignored) {
        }
    }

    private void renderStore() {
        List<Data.AddonRepo> repos = data.addonRepos();
        if (!storeRepoFilter.isEmpty()) {
            boolean found = false;
            for (Data.AddonRepo r : repos) {
                if (r.url.equals(storeRepoFilter)) {
                    found = true;
                    break;
                }
            }
            if (!found) storeRepoFilter = "";
        }
        updateStoreHeader();
        if (repos.isEmpty()) {
            content.addView(emptyState(Icons.FOLDER, "No repositories yet",
                    "Add a repository or install an extension ZIP from your device to get started.",
                    "Add repository", this::showAddRepoDialog));
            return;
        }
        Map<String, Data.Addon> installed = new HashMap<>();
        for (Data.Addon a : mgr.installed()) installed.put(a.id, a);
        String q = storeQuery == null ? "" : storeQuery.trim().toLowerCase(Locale.ROOT);
        boolean typeFiltering = storeTypeFilter != STORE_FILTER_ALL;
        boolean filtering = !q.isEmpty() || typeFiltering || !storeRepoFilter.isEmpty();
        List<StoreGroup> groups = new ArrayList<>();
        int scopedTotal = 0;
        int visibleCount = 0;
        int repoCount = 0;
        for (Data.AddonRepo r : repos) {
            if (!storeRepoFilter.isEmpty() && !r.url.equals(storeRepoFilter)) continue;
            AddonRepo.Index idx = mgr.parseIndex(r);
            StoreGroup group = new StoreGroup(r, idx);
            for (AddonRepo.Addon ad : idx.addons) {
                if (ad.latest() == null) continue;
                group.total++;
                scopedTotal++;
                if (matchesStoreFilter(ad, idx, q)) {
                    group.addons.add(ad);
                    visibleCount++;
                }
            }
            if (!q.isEmpty() || typeFiltering) {
                if (group.addons.isEmpty()) continue;
            }
            groups.add(group);
            repoCount++;
        }

        if (visibleCount == 0) {
            TextView count = Ui.text(this, "0 of " + scopedTotal
                    + (scopedTotal == 1 ? " add-on" : " add-ons"), 12, Theme.subText(this));
            count.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), 0);
            content.addView(count);
            content.addView(emptyState(Icons.SEARCH, "No add-ons match",
                    "Try a different search, add-on type or repository filter.",
                    filtering ? "Clear filters" : null, filtering ? this::clearStoreFilters : null));
            return;
        }

        StringBuilder summary = new StringBuilder();
        if (!q.isEmpty() || typeFiltering) summary.append(visibleCount).append(" of ").append(scopedTotal);
        else summary.append(scopedTotal);
        summary.append(scopedTotal == 1 ? " add-on" : " add-ons");
        if (storeRepoFilter.isEmpty()) {
            summary.append(" · ").append(repoCount).append(repoCount == 1 ? " repository" : " repositories");
        }
        TextView count = Ui.text(this, summary.toString(), 12, Theme.subText(this));
        count.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 4));
        content.addView(count);

        for (int gi = 0; gi < groups.size(); gi++) {
            StoreGroup g = groups.get(gi);
            if (gi > 0) {
                View div = Ui.line(this, Theme.divider(this), 1);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 1));
                dlp.leftMargin = Ui.dp(this, 16);
                dlp.rightMargin = Ui.dp(this, 16);
                content.addView(div, dlp);
            }
            boolean collapsed = collapsedRepos.contains(g.repo.url);
            content.addView(providerHeader(g.repo, g.index, g.addons.size(), g.total, collapsed));
            if (collapsed) continue;
            if (g.index.addons.isEmpty()) {
                content.addView(storeGroupNote("No add-ons in this repository"));
                continue;
            }
            if (g.addons.isEmpty()) {
                content.addView(storeGroupNote("No add-ons match in this repository"));
                continue;
            }
            for (AddonRepo.Addon ad : g.addons) {
                content.addView(storeCard(ad, ad.latest(), installed.get(ad.id)));
            }
        }
    }

    private boolean matchesStoreFilter(AddonRepo.Addon ad, AddonRepo.Index idx, String q) {
        if (storeTypeFilter == STORE_FILTER_EXTENSION && !AddonManifest.TYPE_EXTENSION.equals(ad.type)) return false;
        if (storeTypeFilter == STORE_FILTER_SERVICE && !AddonManifest.TYPE_SERVICE.equals(ad.type)) return false;
        if (q == null || q.isEmpty()) return true;
        AddonRepo.Version latest = ad.latest();
        StringBuilder hay = new StringBuilder();
        hay.append(safe(ad.name, "")).append(' ')
                .append(ad.id).append(' ')
                .append(safe(ad.type, "")).append(' ')
                .append(safe(ad.description, "")).append(' ')
                .append(safe(ad.icon, "")).append(' ')
                .append(safe(idx.name, ""));
        for (String p : ad.permissions) hay.append(' ').append(p);
        if (latest != null) {
            hay.append(' ').append(safe(latest.version, ""));
            for (String p : latest.permissions) hay.append(' ').append(p);
        }
        return hay.toString().toLowerCase(Locale.ROOT).contains(q);
    }

    private TextView storeGroupNote(String text) {
        TextView empty = Ui.text(this, text, 13, Theme.subText(this));
        empty.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 12));
        return empty;
    }

    private View providerHeader(Data.AddonRepo r, AddonRepo.Index idx, int matchingCount, int totalCount, boolean collapsed) {
        String name = idx.name == null || idx.name.trim().isEmpty() ? safe(r.name, "Add-on repository") : idx.name.trim();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setMinimumHeight(Ui.dp(this, 52));
        head.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        head.setBackground(Ui.rippleRect(this, Theme.ripple(this)));
        head.setContentDescription((collapsed ? "Expand " : "Collapse ") + name);

        ImageView chevron = new ImageView(this);
        chevron.setImageDrawable(Icons.get(this,
                collapsed ? Icons.CHEVRON_RIGHT : Icons.CHEVRON_DOWN, Theme.subText(this)));
        chevron.setScaleType(ImageView.ScaleType.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
        clp.rightMargin = Ui.dp(this, 8);
        head.addView(chevron, clp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView tv = Ui.text(this, name, 14.5f, Theme.text(this));
        medium(tv);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(tv);
        String countText = matchingCount < totalCount
                ? matchingCount + " of " + totalCount
                : String.valueOf(totalCount);
        countText += totalCount == 1 ? " add-on" : " add-ons";
        TextView sub = Ui.text(this, countText + " · " + safe(r.url, ""), 12, Theme.subText(this));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(sub);
        head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView remove = new ImageView(this);
        remove.setImageDrawable(Icons.get(this, Icons.TRASH, Theme.subText(this)));
        remove.setScaleType(ImageView.ScaleType.CENTER);
        remove.setBackground(Ui.rippleCircle(this, Theme.ripple(this)));
        remove.setContentDescription("Remove repository");
        remove.setOnClickListener(v -> confirmRemoveRepo(r, name));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        rlp.leftMargin = Ui.dp(this, 4);
        head.addView(remove, rlp);

        head.setOnClickListener(v -> {
            if (collapsedRepos.contains(r.url)) collapsedRepos.remove(r.url);
            else collapsedRepos.add(r.url);
            renderPreservingScroll();
        });
        return head;
    }

    private View storeCard(AddonRepo.Addon ad, AddonRepo.Version latest, Data.Addon inst) {
        boolean service = AddonManifest.TYPE_SERVICE.equals(ad.type);
        boolean busyNow = busy.contains(ad.id);
        boolean installedCurrent = inst != null && inst.installed && !inst.restricted && inst.versionCode >= latest.versionCode;
        LinearLayout card = row();
        card.setOnClickListener(v -> openStoreSheet(ad, latest, inst == null ? "" : inst.repoUrl));
        ImageView icon = addonIcon(storeIconId(ad, inst, service));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24));
        ilp.rightMargin = Ui.dp(this, 22);
        card.addView(icon, ilp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.addView(mid, mlp);

        TextView name = Ui.text(this, safe(ad.name, ad.id), 14.5f, Theme.text(this));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name);
        String metaText = "v" + safe(latest.version, "?") + " · " + (service ? "Service" : "Extension");
        if (inst != null && !inst.installed) metaText += " · Pending";
        else if (inst != null && inst.restricted) metaText += " · Restricted";
        TextView meta = Ui.text(this, metaText, 12, Theme.subText(this));
        meta.setPadding(0, Ui.dp(this, 3), 0, 0);
        mid.addView(meta);
        if (ad.description != null && !ad.description.trim().isEmpty()) {
            TextView dv = Ui.text(this, ad.description.trim(), 12, Theme.subText(this));
            dv.setMaxLines(2);
            dv.setEllipsize(TextUtils.TruncateAt.END);
            dv.setLineSpacing(Ui.dp(this, 2), 1f);
            dv.setPadding(0, Ui.dp(this, 4), 0, 0);
            mid.addView(dv);
        }

        if (busyNow) {
            ProgressBar pb = new ProgressBar(this);
            pb.setIndeterminate(true);
            pb.setIndeterminateTintList(ColorStateList.valueOf(Theme.accent(this)));
            FrameLayout box = new FrameLayout(this);
            box.addView(pb, new FrameLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
            blp.leftMargin = Ui.dp(this, 4);
            card.addView(box, blp);
        } else if (installedCurrent) {
            LinearLayout tag = new LinearLayout(this);
            tag.setOrientation(LinearLayout.HORIZONTAL);
            tag.setGravity(Gravity.CENTER_VERTICAL);
            tag.setPadding(Ui.dp(this, 4), 0, 0, 0);
            ImageView check = new ImageView(this);
            check.setImageDrawable(Icons.get(this, Icons.CHECK, Theme.accent(this)));
            tag.addView(check, new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16)));
            TextView tv = Ui.text(this, "Installed", 12, Theme.subText(this));
            LinearLayout.LayoutParams tvlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvlp.leftMargin = Ui.dp(this, 5);
            tag.addView(tv, tvlp);
            LinearLayout.LayoutParams tglp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
            tglp.leftMargin = Ui.dp(this, 4);
            card.addView(tag, tglp);
        } else {
            boolean update = inst != null && inst.installed && !inst.restricted;
            TextView btn = pillButton(update ? "Update" : "Install", true, () -> startInstall(ad.repoUrl, ad.id));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
            tlp.leftMargin = Ui.dp(this, 4);
            card.addView(btn, tlp);
        }
        return card;
    }

    private void openStoreSheet(AddonRepo.Addon ad, AddonRepo.Version latest, String fallbackRepoUrl) {
        Data.Addon inst = mgr.addon(ad.id);
        String repoUrl = ad.repoUrl == null || ad.repoUrl.isEmpty() ? fallbackRepoUrl : ad.repoUrl;
        boolean service = AddonManifest.TYPE_SERVICE.equals(ad.type);
        boolean installedCurrent = inst != null && inst.installed && !inst.restricted && inst.versionCode >= latest.versionCode;
        String provider = "";
        for (Data.AddonRepo r : data.addonRepos()) {
            if (r.url.equals(repoUrl)) {
                provider = mgr.parseIndex(r).name;
                break;
            }
        }
        StringBuilder detail = new StringBuilder();
        if (ad.description != null && !ad.description.trim().isEmpty()) {
            detail.append(ad.description.trim()).append("\n\n");
        }
        if (!provider.isEmpty()) detail.append("Repository: ").append(provider).append('\n');
        detail.append("Version: ").append(safe(latest.version, "?")).append('\n');
        detail.append("Permissions:\n").append(permissionsDetail(latest.permissions)).append('\n');
        if (latest.size > 0) detail.append("Size: ").append(InternalPages.formatSize(latest.size)).append('\n');
        if (latest.changelog != null && !latest.changelog.trim().isEmpty()) {
            detail.append('\n').append(latest.changelog.trim());
        }

        List<Dialogs.Row> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!installedCurrent) {
            boolean update = inst != null && inst.installed && !inst.restricted;
            addRow(rows, actions, Icons.DOWNLOAD, update ? "Update to v" + latest.version : "Install",
                    "v" + safe(latest.version, "?") + (latest.size > 0 ? " · " + InternalPages.formatSize(latest.size) : ""), 0,
                    () -> startInstall(repoUrl, ad.id));
        }
        if (inst != null && !inst.installed) {
            addRow(rows, actions, Icons.RELOAD, "Check installation", "Finish installing in Android, then check again", 0, () -> {
                mgr.reconcileServices();
                renderPreservingScroll();
            });
        }
        if (inst != null) {
            addRow(rows, actions, Icons.INFO, "Manage add-on",
                    inst.installed ? "Enable, disable or uninstall" : "Check install state or remove record", 0,
                    () -> openInstalledSheet(inst));
        }
        if (ad.source != null && !ad.source.trim().isEmpty()) {
            addRow(rows, actions, Icons.LINK, "Copy source link", ad.source.trim(), 0,
                    () -> copy("Source link", ad.source.trim()));
        }

        Dialogs.build(this).sheet()
                .header((service ? "Service" : "Extension") + " · v" + safe(latest.version, "?"), storeIconId(ad, inst, service))
                .title(safe(ad.name, ad.id))
                .message(detail.toString().trim())
                .rows(rows, idx -> {
                    if (idx >= 0 && idx < actions.size()) content.post(actions.get(idx));
                })
                .show();
    }

    private void confirmRemoveRepo(Data.AddonRepo r, String name) {
        Dialogs.confirm(this, "Remove repository", "Remove \"" + name + "\"?\n" + safe(r.url, ""), "Remove", () -> {
            mgr.removeRepo(r.url);
            renderPreservingScroll();
        });
    }

    private void showAddRepoDialog() {
        showAddRepoDialog("");
    }

    private void showAddRepoDialog(String initial) {
        if (addingRepo) return;
        Dialogs.build(this).title("Add repository")
                .input("GitHub repo or repo.json URL", initial == null ? "" : initial, false, text -> {
                    String url = text == null ? "" : text.trim();
                    if (url.isEmpty()) {
                        Ui.toast(this, "Repository URL is empty");
                        showAddRepoDialog("");
                        return;
                    }
                    if (addingRepo) return;
                    addingRepo = true;
                    renderPreservingScroll();
                    mgr.addRepo(url, (ok, msg) -> {
                        addingRepo = false;
                        if (!ok) {
                            Ui.toast(this, msg);
                            showAddRepoDialog(url);
                        }
                        renderPreservingScroll();
                    });
                })
                .positive("Add", null).negative("Cancel", null).show();
    }

    private void doRefresh() {
        if (refreshing) return;
        mgr.reconcileServices();
        if (data.addonRepos().isEmpty()) {
            Ui.toast(this, "No repositories to refresh");
            return;
        }
        refreshing = true;
        renderPreservingScroll();
        mgr.refreshRepos((ok, msg) -> {
            refreshing = false;
            if (!ok) Ui.toast(this, msg);
            renderPreservingScroll();
        });
    }

    private static Uri addonsLink(Uri uri) {
        if (uri == null) return null;
        String scheme = uri.getScheme();
        if (!"jump".equalsIgnoreCase(scheme) && !"v".equalsIgnoreCase(scheme)) return null;
        if (!"addons".equalsIgnoreCase(uri.getHost())) return null;
        return uri;
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private void handleDeepLink(Uri uri) {
        if (uri == null) return;
        String path = uri.getPath() == null ? "" : uri.getPath();
        while (path.endsWith("/")) path = path.substring(0, path.length() - 1);
        if (path.equals("/install") || path.equals("install")) {
            handleInstallLink(uri);
            return;
        }
        String repo = "";
        if (path.equals("/repo") || path.equals("repo")) {
            repo = trim(uri.getQueryParameter("url"));
        } else if (path.isEmpty()) {
            repo = trim(uri.getQueryParameter("repo"));
        }
        if (!repo.isEmpty()) handleRepoLink(repo);
    }

    private void handleRepoLink(String repo) {
        if (repo.isEmpty()) {
            Ui.toast(this, "Invalid repository link");
            return;
        }
        currentTab = TAB_STORE;
        updateChrome(false);
        clearStoreFilters();
        if (data.addonRepo(repo) != null) {
            Ui.toast(this, "Repository already added");
            return;
        }
        Dialogs.confirm(this, "Add repository", "Add this repository to Jump?\n\n" + repo, "Add", () -> {
            if (addingRepo) return;
            addingRepo = true;
            renderPreservingScroll();
            mgr.addRepo(repo, (ok, msg) -> {
                addingRepo = false;
                if (isFinishing() || isDestroyed()) return;
                if (!ok) Ui.toast(this, msg);
                currentTab = TAB_STORE;
                updateChrome(false);
                renderAndRestoreScroll(0);
            });
        });
    }

    private void handleInstallLink(Uri uri) {
        final String repo = trim(uri.getQueryParameter("repo"));
        final String id = trim(uri.getQueryParameter("id"));
        if (repo.isEmpty() || id.isEmpty()) {
            Ui.toast(this, "Invalid add-on install link");
            return;
        }
        if (busy.contains(id)) return;
        busy.add(id);
        currentTab = TAB_STORE;
        updateChrome(false);
        clearStoreFilters();
        final Dialogs.D loading = Dialogs.build(this)
                .title("Install add-on")
                .message("Fetching add-on from repository…")
                .noPositive().cancelable(false).show();
        mgr.resolveFromRepo(repo, id, (ok, addon, ver, message) -> {
            busy.remove(id);
            try {
                loading.dismiss();
            } catch (Throwable ignored) {
            }
            if (isFinishing() || isDestroyed()) return;
            if (!ok || addon == null || ver == null) {
                Ui.toast(this, "Install failed: " + safe(message, "Add-on not found"));
                renderPreservingScroll();
                return;
            }
            renderPreservingScroll();
            showResolvedInstallConfirm(addon, ver);
        });
    }

    private void showResolvedInstallConfirm(AddonRepo.Addon ad, AddonRepo.Version latest) {
        Data.Addon existing = mgr.addon(ad.id);
        boolean update = existing != null && existing.installed && !existing.restricted;
        String message = "This add-on requests:\n\n"
                + permissionsDetail(latest.permissions)
                + "\n\n" + (update ? "Update " : "Install ") + safe(ad.name, ad.id) + "?";
        Dialogs.confirm(this, update ? "Update add-on" : "Install add-on", message,
                update ? "Update" : "Install", () -> {
                    if (busy.contains(ad.id)) return;
                    busy.add(ad.id);
                    final Dialogs.D installing = Dialogs.build(this)
                            .title(update ? "Updating add-on" : "Installing add-on")
                            .message("Downloading and verifying " + safe(ad.name, ad.id) + "…")
                            .noPositive().cancelable(false).show();
                    mgr.installResolved(ad, latest, (ok, msg) -> {
                        busy.remove(ad.id);
                        try {
                            installing.dismiss();
                        } catch (Throwable ignored) {
                        }
                        if (isFinishing() || isDestroyed()) return;
                        if (!ok) {
                            Ui.toast(this, msg);
                            renderPreservingScroll();
                            return;
                        }
                        openInstalledKind(AddonManifest.TYPE_SERVICE.equals(ad.type) ? KIND_SERVICE : KIND_EXTENSION);
                    });
                });
    }

    private void pickExtensionZip() {
        if (installingFromFile) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, REQ_INSTALL_ZIP);
        } catch (Throwable t) {
            Ui.toast(this, "Unable to open file picker");
        }
    }

    private void installExtensionFile(Uri uri) {
        if (installingFromFile) return;
        installingFromFile = true;
        renderPreservingScroll();
        mgr.installExtensionFromUri(uri, (ok, msg) -> {
            installingFromFile = false;
            if (isFinishing() || isDestroyed()) return;
            if (!ok) {
                Ui.toast(this, msg);
                renderPreservingScroll();
                return;
            }
            Ui.toast(this, msg);
            openInstalledKind(KIND_EXTENSION);
        });
    }

    private void openInstalledKind(int kind) {
        installedKind = kind;
        currentTab = TAB_INSTALLED;
        scrollPositions[TAB_INSTALLED] = 0;
        updateChrome(false);
        renderAndRestoreScroll(0);
    }

    private void startInstall(String repoUrl, String addonId) {
        if (repoUrl == null || repoUrl.isEmpty() || addonId == null || addonId.isEmpty()) return;
        if (busy.contains(addonId)) return;
        AddonRepo.Addon store = findStoreAddon(addonId);
        AddonRepo.Version latest = store == null ? null : store.latest();
        Data.Addon existing = mgr.addon(addonId);
        boolean update = existing != null && existing.installed;
        String name = store == null ? addonId : safe(store.name, addonId);
        String message = "This add-on requests:\n\n"
                + permissionsDetail(latest == null ? null : latest.permissions)
                + "\n\n" + (update ? "Update " : "Install ") + name + "?";
        Dialogs.confirm(this, update ? "Update add-on" : "Install add-on", message, update ? "Update" : "Install",
                () -> doStartInstall(repoUrl, addonId));
    }

    private void doStartInstall(String repoUrl, String addonId) {
        if (busy.contains(addonId)) return;
        busy.add(addonId);
        renderPreservingScroll();
        mgr.installFromRepo(repoUrl, addonId, (ok, msg) -> {
            busy.remove(addonId);
            if (isFinishing() || isDestroyed()) return;
            if (!ok) Ui.toast(this, msg);
            renderPreservingScroll();
        });
    }

    // ---- shared views -------------------------------------------------------------------

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(true);
        row.setMinimumHeight(Ui.dp(this, 60));
        row.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        row.setBackground(Ui.rippleRect(this, Theme.ripple(this)));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private int iconId(AddonManifest am, boolean service) {
        int icon = am == null ? 0 : Icons.byName(am.icon);
        return icon == 0 ? (service ? Icons.WRENCH : Icons.SCRIPTS) : icon;
    }

    private int storeIconId(AddonRepo.Addon ad, Data.Addon inst, boolean service) {
        if (inst != null) {
            // Pending services and installed services awaiting their first bind have no
            // persisted manifest yet; fall back to the repository icon instead of crashing.
            AddonManifest am = AddonManager.parseManifest(inst);
            int icon = am == null ? 0 : Icons.byName(am.icon);
            if (icon != 0) return icon;
        }
        int icon = ad == null ? 0 : Icons.byName(ad.icon);
        return icon == 0 ? (service ? Icons.WRENCH : Icons.SCRIPTS) : icon;
    }

    private ImageView addonIcon(int iconId) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, iconId, Theme.icon(this)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        return iv;
    }

    private View emptyState(int iconId, String title, String sub, String buttonText, Runnable action) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 32), Ui.dp(this, 64), Ui.dp(this, 32), Ui.dp(this, 32));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, iconId, Theme.hint(this)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        box.addView(iv, new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
        TextView tv = Ui.text(this, title, 14.5f, Theme.text(this));
        medium(tv);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 16);
        box.addView(tv, tlp);
        TextView sv = Ui.text(this, sub, 12, Theme.subText(this));
        sv.setGravity(Gravity.CENTER);
        sv.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 6);
        box.addView(sv, slp);
        if (buttonText != null && action != null) {
            TextView btn = pillButton(buttonText, true, action);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
            blp.topMargin = Ui.dp(this, 14);
            box.addView(btn, blp);
        }
        return box;
    }

    private TextView pillButton(String text, boolean filled, Runnable action) {
        TextView tv = Ui.text(this, text, 13, Theme.accent(this));
        medium(tv);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMinHeight(Ui.dp(this, 44));
        tv.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 12)));
        tv.setOnClickListener(v -> action.run());
        return tv;
    }

    private void addRow(List<Dialogs.Row> rows, List<Runnable> actions, int icon, String label, String sub, int color, Runnable action) {
        rows.add(new Dialogs.Row(icon, label, sub, color, false));
        actions.add(action);
    }

    // ---- data helpers -------------------------------------------------------------------

    private ServiceInfo serviceInfo(Data.Addon a) {
        ServiceInfo si = new ServiceInfo();
        String state = mgr.serviceState(a.id);
        String err = mgr.serviceError(a.id);
        try {
            JSONObject so = new JSONObject(state == null || state.isEmpty() ? "{}" : state);
            si.running = so.optBoolean("running", false);
            si.url = so.optString("url", "");
            si.lanUrl = so.optString("lanUrl", "");
            si.token = so.optString("token", "");
            if (err == null || err.isEmpty()) err = so.optString("error", "");
        } catch (Throwable ignored) {
        }
        si.error = err == null ? "" : err;
        return si;
    }

    private Status statusOf(Data.Addon a, ServiceInfo si) {
        boolean service = AddonManifest.TYPE_SERVICE.equals(a.type);
        if (a.restricted) {
            return new Status("Restricted · not from a repository", Theme.accent(this));
        }
        if (service && !a.installed) {
            return new Status("Install pending", Theme.subText(this));
        }
        if (!a.enabled) return new Status("Disabled", Theme.subText(this));
        if (!service) return new Status("Enabled", Theme.subText(this));
        if (si != null && si.error != null && !si.error.isEmpty() && !si.running) {
            return new Status("Error: " + si.error, Theme.red(), true);
        }
        if (si != null && si.running) {
            String label = "Running";
            if (!si.url.isEmpty()) {
                String host = Uri.parse(si.url).getAuthority();
                if (host != null && !host.isEmpty()) label += " · " + host;
            }
            return new Status(label, Theme.subText(this));
        }
        return new Status("Starting…", Theme.subText(this));
    }

    private AddonRepo.Addon findStoreAddon(String id) {
        for (Data.AddonRepo r : data.addonRepos()) {
            AddonRepo.Index idx = mgr.parseIndex(r);
            for (AddonRepo.Addon ad : idx.addons) {
                if (ad.id.equals(id)) return ad;
            }
        }
        return null;
    }

    private String descriptionOf(Data.Addon a) {
        if (a.manifest != null && !a.manifest.isEmpty()) {
            try {
                String d = AddonManifest.parse(a.manifest).description;
                if (d != null && !d.trim().isEmpty()) return d.trim();
            } catch (Throwable ignored) {
            }
        }
        AddonRepo.Addon store = findStoreAddon(a.id);
        if (store != null && store.description != null) return store.description.trim();
        return "";
    }

    private static String permissionsDetail(java.util.List<String> perms) {
        if (perms == null || perms.isEmpty()) return "No special permissions";
        StringBuilder sb = new StringBuilder();
        for (String p : perms) {
            if (p == null || p.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append("• ").append(p.trim()).append(" — ").append(permissionDescription(p.trim()));
        }
        return sb.length() == 0 ? "No special permissions" : sb.toString();
    }

    private static String permissionDescription(String p) {
        switch (p) {
            case "storage": return "Store add-on data on this device";
            case "ui": return "Show in-app toasts and add-on UI";
            case "clipboard": return "Read and write the clipboard";
            case "tabs": return "List, open, close and switch tabs";
            case "browser.control": return "Read and control browser tabs and pages";
            case "browser.automation": return "Run visible or background browser automation sessions";
            case "settings": return "Read and change browser preferences";
            case "network": return "Make network requests";
            case "page.scripts": return "Inject scripts into matching web pages";
            default: return "Add-on capability";
        }
    }

    private static String permsOf(Data.Addon a) {
        if (a.permissions == null || a.permissions.trim().isEmpty()) return "No special permissions";
        return a.permissions.replace(",", ", ");
    }

    private static String safe(String s, String fallback) {
        return s == null || s.isEmpty() ? fallback : s;
    }

    private void copy(String label, String value) {
        if (value == null || value.isEmpty()) {
            Ui.toast(this, "Not available");
            return;
        }
        Ui.copy(this, label, value, "Copied");
    }
}
