package dev.alge.jump;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.fragment.app.FragmentActivity;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Native add-on manager: Installed / Store tabs, extension and service lists, provider groups. */
public class AddonsActivity extends FragmentActivity implements AddonManager.Listener {
    private static final int TAB_INSTALLED = 0;
    private static final int TAB_STORE = 1;
    private static final int KIND_EXTENSION = 0;
    private static final int KIND_SERVICE = 1;

    private AddonManager mgr;
    private Data data;
    private int statusBar;
    private int navBottom;
    private int currentTab = TAB_INSTALLED;
    private int installedKind = KIND_EXTENSION;
    private boolean resumed;
    private final Set<String> busy = new HashSet<>();
    private final int[] scrollPositions = new int[2];

    private LinearLayout root;
    private ScrollView scrollView;
    private LinearLayout content;
    private TextView tabInstalled;
    private TextView tabStore;
    private View tabIndicator;
    private LinearLayout installedSubBar;
    private TextView subExtensions;
    private TextView subServices;
    private ImageView refreshBtn;
    private ImageView addRepoBtn;

    private static final class ServiceInfo {
        boolean running;
        String url = "";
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

    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private static void medium(TextView tv) {
        tv.setTypeface(MEDIUM);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Theme.applyActivityTheme(this);
        super.onCreate(savedInstanceState);
        Ui.edgeToEdge(this);
        mgr = AddonManager.get(this);
        data = Data.get(this);
        statusBar = Ui.statusBarHeight(this);
        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("tab", TAB_INSTALLED);
            installedKind = savedInstanceState.getInt("kind", KIND_EXTENSION);
        }
        buildLayout();
        mgr.addListener(this);
        render();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishSlide();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
        outState.putInt("kind", installedKind);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        mgr.startServiceHeartbeat();
        mgr.reconcileServices();
        renderPreservingScroll();
    }

    @Override
    protected void onPause() {
        resumed = false;
        mgr.stopServiceHeartbeat();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mgr.removeListener(this);
        super.onDestroy();
    }

    @Override
    public void onAddonsChanged() {
        runOnUiThread(() -> {
            if (resumed) renderPreservingScroll();
        });
    }

    private void finishSlide() {
        finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }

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
        TextView title = Ui.text(this, "Add-ons", 19, Theme.text(this), true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 4);
        header.addView(title, tlp);
        refreshBtn = actionIcon(Icons.RELOAD, "Refresh repositories", v -> doRefresh());
        addRepoBtn = actionIcon(Icons.PLUS, "Add repository", v -> showAddRepoDialog());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        header.addView(refreshBtn, rlp);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        alp.rightMargin = Ui.dp(this, 2);
        header.addView(addRepoBtn, alp);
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
        tabIndicator.setBackground(Ui.round(Theme.text(this), Ui.dp(this, 1)));
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                Math.max(1, Ui.screenWidth(this) / 2), Ui.dp(this, 2), Gravity.BOTTOM);
        tabsWrap.addView(tabIndicator, ilp);
        root.addView(tabsWrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 46)));
        root.addView(Ui.line(this, Theme.divider(this), 1));

        installedSubBar = new LinearLayout(this);
        installedSubBar.setOrientation(LinearLayout.HORIZONTAL);
        installedSubBar.setGravity(Gravity.CENTER_VERTICAL);
        installedSubBar.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 4));
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        seg.setBackground(Ui.round(Theme.fieldBg(this), Ui.dp(this, 11)));
        subExtensions = segTab(() -> switchInstalledKind(KIND_EXTENSION));
        subServices = segTab(() -> switchInstalledKind(KIND_SERVICE));
        seg.addView(subExtensions, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        seg.addView(subServices, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        installedSubBar.addView(seg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 40)));
        root.addView(installedSubBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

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
        setContentView(root);
        updateChrome(false);
    }

    private void applyContentPadding() {
        if (content == null) return;
        content.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 28) + navBottom);
    }

    private ImageView actionIcon(int icon, String desc, View.OnClickListener l) {
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, icon, Theme.icon(this)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 10)));
        iv.setContentDescription(desc);
        iv.setOnClickListener(l);
        return iv;
    }

    private TextView tabView(String label, Runnable onClick) {
        TextView tv = Ui.text(this, label, 14, Theme.subText(this));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setBackground(Ui.rippleRect(this, Theme.ripple(this)));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private TextView segTab(Runnable onClick) {
        TextView tv = Ui.text(this, "", 12.5f, Theme.subText(this));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 9)));
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void updateChrome(boolean animate) {
        boolean installed = currentTab == TAB_INSTALLED;
        tabInstalled.setTextColor(installed ? Theme.text(this) : Theme.subText(this));
        tabStore.setTextColor(installed ? Theme.subText(this) : Theme.text(this));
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
        addRepoBtn.setVisibility(installed ? View.GONE : View.VISIBLE);
        if (installed) updateSubTabs();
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
        tv.setTextColor(selected ? Theme.text(this) : Theme.subText(this));
        tv.setTypeface(selected ? MEDIUM : Typeface.DEFAULT);
        if (selected) {
            tv.setBackground(Ui.rippleWithContent(
                    Ui.roundStroke(Theme.panel(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 9)),
                    Theme.ripple(this), Ui.dp(this, 9)));
        } else {
            tv.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 9)));
        }
    }

    private void switchTab(int tab) {
        if (tab == currentTab) return;
        scrollPositions[currentTab] = scrollView.getScrollY();
        currentTab = tab;
        updateChrome(true);
        render();
        int targetY = scrollPositions[currentTab];
        scrollView.post(() -> scrollView.scrollTo(0, targetY));
    }

    private void switchInstalledKind(int kind) {
        if (kind == installedKind) return;
        installedKind = kind;
        scrollPositions[TAB_INSTALLED] = 0;
        updateSubTabs();
        render();
        scrollView.post(() -> scrollView.scrollTo(0, 0));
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
            renderStore();
        }
    }

    private void renderPreservingScroll() {
        int y = scrollView.getScrollY();
        render();
        scrollView.post(() -> {
            int max = Math.max(0, content.getHeight() - scrollView.getHeight());
            scrollView.scrollTo(0, Math.min(y, max));
        });
    }

    // ---- installed tab ------------------------------------------------------------------

    private void renderInstalled(String type, int iconId, String lower, String title) {
        List<Data.Addon> items = new ArrayList<>();
        for (Data.Addon a : mgr.installed()) {
            if (type.equals(a.type)) items.add(a);
        }
        if (items.isEmpty()) {
            content.addView(emptyState(iconId, "No " + lower + " installed",
                    "Browse the Store to install " + lower + ".", "Open Store", () -> switchTab(TAB_STORE)));
            return;
        }
        for (Data.Addon a : items) content.addView(installedCard(a));
    }

    private View installedCard(Data.Addon a) {
        boolean service = AddonManifest.TYPE_SERVICE.equals(a.type);
        boolean pending = service && !a.installed;
        ServiceInfo si = service ? serviceInfo(a) : null;
        Status status = statusOf(a, si);

        LinearLayout card = card();
        card.setOnClickListener(v -> openInstalledSheet(a));
        card.addView(addonTile(service ? Icons.WRENCH : Icons.SCRIPTS, 42));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(this, 12);
        card.addView(mid, mlp);

        TextView name = Ui.text(this, safe(a.name, a.id), 14.5f, Theme.text(this));
        medium(name);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name);
        TextView meta = Ui.text(this, "v" + safe(a.version, "?") + " · " + (service ? "Service" : "Extension"), 11.5f, Theme.hint(this));
        meta.setPadding(0, Ui.dp(this, 2), 0, 0);
        mid.addView(meta);
        String desc = descriptionOf(a);
        if (!desc.isEmpty()) {
            TextView dv = Ui.text(this, desc, 12.5f, Theme.subText(this));
            dv.setMaxLines(2);
            dv.setEllipsize(TextUtils.TruncateAt.END);
            dv.setLineSpacing(Ui.dp(this, 1.5f), 1f);
            dv.setPadding(0, Ui.dp(this, 5), 0, 0);
            mid.addView(dv);
        }
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(0, Ui.dp(this, 8), 0, 0);
        View dot = new View(this);
        dot.setBackground(Ui.oval(status.color));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 6), Ui.dp(this, 6));
        dlp.rightMargin = Ui.dp(this, 6);
        statusRow.addView(dot, dlp);
        TextView st = Ui.text(this, status.label, 11.5f, status.error ? Theme.red() : Theme.subText(this));
        medium(st);
        st.setSingleLine(true);
        st.setEllipsize(TextUtils.TruncateAt.END);
        statusRow.addView(st, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        mid.addView(statusRow);

        if (pending) {
            TextView check = pillButton("Check", false, () -> {
                mgr.reconcileServices();
                renderPreservingScroll();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32));
            clp.leftMargin = Ui.dp(this, 6);
            card.addView(check, clp);
        } else {
            FrameLayout wrap = switchControl(a.enabled, a.name, () -> mgr.setEnabled(a.id, !a.enabled));
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
            wlp.leftMargin = Ui.dp(this, 4);
            card.addView(wrap, wlp);
        }
        return card;
    }

    private FrameLayout switchControl(boolean enabled, String name, Runnable action) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 10)));
        wrap.setContentDescription((enabled ? "Disable " : "Enable ") + (name == null ? "add-on" : name));
        SwitchView sw = new SwitchView(this, true);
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
        detail.append("Permissions: ").append(perms).append('\n');
        detail.append("Status: ").append(status.label).append('\n');
        if (service && si.running) {
            if (!si.url.isEmpty()) detail.append("Endpoint: ").append(si.url).append('\n');
            if (!si.token.isEmpty()) detail.append("Token: ").append(si.token).append('\n');
        }
        if (service && si.error != null && !si.error.isEmpty()) {
            detail.append("Error: ").append(si.error).append('\n');
        }

        List<Dialogs.Row> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (service && si.running) {
            if (!si.url.isEmpty()) {
                addRow(rows, actions, Icons.COPY, "Copy endpoint", si.url, 0,
                        () -> copy("Endpoint", si.url));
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
        if (a.installed) {
            addRow(rows, actions, Icons.POWER, a.enabled ? "Disable" : "Enable", null, 0,
                    () -> mgr.setEnabled(a.id, !a.enabled));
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
                .header((service ? "Service" : "Extension") + " · v" + safe(a.version, "?"), service ? Icons.WRENCH : Icons.SCRIPTS)
                .title(safe(a.name, a.id))
                .message(detail.toString().trim())
                .rows(rows, idx -> {
                    if (idx >= 0 && idx < actions.size()) content.post(actions.get(idx));
                })
                .show();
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

    private void renderStore() {
        List<Data.AddonRepo> repos = data.addonRepos();
        if (repos.isEmpty()) {
            content.addView(emptyState(Icons.FOLDER, "No repositories yet",
                    "Add a GitHub repository or a direct repo.json link to browse add-ons.",
                    "Add repository", this::showAddRepoDialog));
            return;
        }
        Map<String, Data.Addon> installed = new HashMap<>();
        for (Data.Addon a : mgr.installed()) installed.put(a.id, a);
        for (Data.AddonRepo r : repos) {
            AddonRepo.Index idx = mgr.parseIndex(r);
            content.addView(providerHeader(r, idx));
            if (idx.addons.isEmpty()) {
                TextView empty = Ui.text(this, "No add-ons in this repository", 13, Theme.subText(this));
                empty.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), Ui.dp(this, 16), Ui.dp(this, 12));
                content.addView(empty);
                continue;
            }
            for (AddonRepo.Addon ad : idx.addons) {
                AddonRepo.Version latest = ad.latest();
                if (latest == null) continue;
                content.addView(storeCard(ad, latest, installed.get(ad.id)));
            }
        }
    }

    private View providerHeader(Data.AddonRepo r, AddonRepo.Index idx) {
        String name = idx.name == null || idx.name.trim().isEmpty() ? safe(r.name, "Add-on repository") : idx.name;
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 4));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Icons.get(this, Icons.FOLDER, Theme.hint(this)));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 16));
        ilp.rightMargin = Ui.dp(this, 8);
        head.addView(icon, ilp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView tv = Ui.text(this, name, 13.5f, Theme.text(this));
        medium(tv);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(tv);
        int count = idx.addons.size();
        TextView sub = Ui.text(this, count + (count == 1 ? " add-on · " : " add-ons · ") + safe(r.url, ""), 11.5f, Theme.hint(this));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        sub.setPadding(0, Ui.dp(this, 2), 0, 0);
        texts.addView(sub);
        head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView remove = new ImageView(this);
        remove.setImageDrawable(Icons.get(this, Icons.TRASH, Theme.hint(this)));
        remove.setScaleType(ImageView.ScaleType.CENTER);
        remove.setBackground(Ui.rippleRound(this, Theme.ripple(this), Ui.dp(this, 8)));
        remove.setContentDescription("Remove repository");
        remove.setOnClickListener(v -> confirmRemoveRepo(r, name));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40));
        rlp.leftMargin = Ui.dp(this, 4);
        head.addView(remove, rlp);
        return head;
    }

    private View storeCard(AddonRepo.Addon ad, AddonRepo.Version latest, Data.Addon inst) {
        boolean service = AddonManifest.TYPE_SERVICE.equals(ad.type);
        boolean busyNow = busy.contains(ad.id);
        boolean installedCurrent = inst != null && inst.installed && inst.versionCode >= latest.versionCode;
        LinearLayout card = card();
        card.setOnClickListener(v -> openStoreSheet(ad, latest, inst == null ? "" : inst.repoUrl));
        card.addView(addonTile(service ? Icons.WRENCH : Icons.SCRIPTS, 42));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(this, 12);
        card.addView(mid, mlp);

        TextView name = Ui.text(this, safe(ad.name, ad.id), 14.5f, Theme.text(this));
        medium(name);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name);
        String metaText = "v" + safe(latest.version, "?") + " · " + (service ? "Service" : "Extension");
        if (inst != null && !inst.installed) metaText += " · Pending";
        TextView meta = Ui.text(this, metaText, 11.5f, Theme.hint(this));
        meta.setPadding(0, Ui.dp(this, 2), 0, 0);
        mid.addView(meta);
        if (ad.description != null && !ad.description.trim().isEmpty()) {
            TextView dv = Ui.text(this, ad.description.trim(), 12.5f, Theme.subText(this));
            dv.setMaxLines(2);
            dv.setEllipsize(TextUtils.TruncateAt.END);
            dv.setLineSpacing(Ui.dp(this, 1.5f), 1f);
            dv.setPadding(0, Ui.dp(this, 5), 0, 0);
            mid.addView(dv);
        }

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32));
        tlp.leftMargin = Ui.dp(this, 8);
        if (busyNow) {
            ProgressBar pb = new ProgressBar(this);
            pb.setIndeterminate(true);
            pb.setIndeterminateTintList(ColorStateList.valueOf(Theme.text(this)));
            FrameLayout box = new FrameLayout(this);
            box.addView(pb, new FrameLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18), Gravity.CENTER));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36));
            blp.leftMargin = Ui.dp(this, 6);
            card.addView(box, blp);
        } else if (installedCurrent) {
            LinearLayout tag = new LinearLayout(this);
            tag.setOrientation(LinearLayout.HORIZONTAL);
            tag.setGravity(Gravity.CENTER_VERTICAL);
            tag.setPadding(Ui.dp(this, 7), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
            tag.setBackground(Ui.roundStroke(Theme.fieldBg(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 7)));
            ImageView check = new ImageView(this);
            check.setImageDrawable(Icons.get(this, Icons.CHECK, Theme.subText(this)));
            tag.addView(check, new LinearLayout.LayoutParams(Ui.dp(this, 13), Ui.dp(this, 13)));
            TextView tv = Ui.text(this, "Installed", 11.5f, Theme.subText(this));
            medium(tv);
            LinearLayout.LayoutParams tvlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tvlp.leftMargin = Ui.dp(this, 4);
            tag.addView(tv, tvlp);
            card.addView(tag, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 28)));
        } else {
            boolean update = inst != null && inst.installed;
            TextView btn = pillButton(update ? "Update" : "Install", true, () -> startInstall(ad.repoUrl, ad.id));
            card.addView(btn, tlp);
        }
        return card;
    }

    private void openStoreSheet(AddonRepo.Addon ad, AddonRepo.Version latest, String fallbackRepoUrl) {
        Data.Addon inst = mgr.addon(ad.id);
        String repoUrl = ad.repoUrl == null || ad.repoUrl.isEmpty() ? fallbackRepoUrl : ad.repoUrl;
        boolean service = AddonManifest.TYPE_SERVICE.equals(ad.type);
        boolean installedCurrent = inst != null && inst.installed && inst.versionCode >= latest.versionCode;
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
        detail.append("Permissions: ").append(latest.permissions.isEmpty() ? "No special permissions"
                : AddonManager.joinPermissions(latest.permissions).replace(",", ", ")).append('\n');
        if (latest.size > 0) detail.append("Size: ").append(InternalPages.formatSize(latest.size)).append('\n');
        if (latest.changelog != null && !latest.changelog.trim().isEmpty()) {
            detail.append('\n').append(latest.changelog.trim());
        }

        List<Dialogs.Row> rows = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!installedCurrent) {
            boolean update = inst != null && inst.installed;
            addRow(rows, actions, Icons.DOWNLOAD, update ? "Update to v" + latest.version : "Install",
                    "v" + safe(latest.version, "?") + (latest.size > 0 ? " · " + InternalPages.formatSize(latest.size) : ""), 0,
                    () -> startInstall(repoUrl, ad.id));
        }
        if (inst != null && inst.installed) {
            addRow(rows, actions, Icons.INFO, "Manage installed", "Enable, disable or uninstall", 0,
                    () -> openInstalledSheet(inst));
        }
        if (ad.source != null && !ad.source.trim().isEmpty()) {
            addRow(rows, actions, Icons.LINK, "Copy source link", ad.source.trim(), 0,
                    () -> copy("Source link", ad.source.trim()));
        }

        Dialogs.build(this).sheet()
                .header((service ? "Service" : "Extension") + " · v" + safe(latest.version, "?"), service ? Icons.WRENCH : Icons.SCRIPTS)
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
        Dialogs.build(this).title("Add repository")
                .input("GitHub repo or repo.json URL", "", false, text -> {
                    String url = text == null ? "" : text.trim();
                    if (url.isEmpty()) {
                        Ui.toast(this, "Repository URL is empty");
                        return;
                    }
                    mgr.addRepo(url, (ok, msg) -> {
                        if (!ok) Ui.toast(this, msg);
                        renderPreservingScroll();
                    });
                })
                .positive("Add", null).negative("Cancel", null).show();
    }

    private void doRefresh() {
        refreshBtn.animate().cancel();
        refreshBtn.setRotation(0);
        refreshBtn.animate().rotation(360).setDuration(650).withEndAction(() -> refreshBtn.setRotation(0)).start();
        mgr.reconcileServices();
        if (data.addonRepos().isEmpty()) {
            renderPreservingScroll();
            return;
        }
        mgr.refreshRepos((ok, msg) -> {
            if (!ok) Ui.toast(this, msg);
            renderPreservingScroll();
        });
    }

    private void startInstall(String repoUrl, String addonId) {
        if (repoUrl == null || repoUrl.isEmpty() || addonId == null || addonId.isEmpty()) return;
        if (busy.contains(addonId)) return;
        busy.add(addonId);
        renderPreservingScroll();
        mgr.installFromRepo(repoUrl, addonId, (ok, msg) -> {
            busy.remove(addonId);
            if (!ok) Ui.toast(this, msg);
            renderPreservingScroll();
        });
    }

    // ---- shared views -------------------------------------------------------------------

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClickable(true);
        card.setFocusable(true);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 12), Ui.dp(this, 13));
        card.setBackground(Ui.rippleWithContent(
                Ui.roundStroke(Theme.panel(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 12)),
                Theme.ripple(this), Ui.dp(this, 12)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(this, 16);
        lp.rightMargin = Ui.dp(this, 16);
        lp.topMargin = Ui.dp(this, 4);
        lp.bottomMargin = Ui.dp(this, 4);
        card.setLayoutParams(lp);
        return card;
    }

    private FrameLayout addonTile(int iconId, int sizeDp) {
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(Ui.roundStroke(Theme.fieldBg(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 10)));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, iconId, Theme.hint(this)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        tile.addView(iv, new FrameLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, sizeDp), Ui.dp(this, sizeDp));
        tile.setLayoutParams(lp);
        return tile;
    }

    private View emptyState(int iconId, String title, String sub, String buttonText, Runnable action) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(Ui.dp(this, 32), Ui.dp(this, 72), Ui.dp(this, 32), Ui.dp(this, 32));
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(Ui.roundStroke(Theme.panel(this), Theme.divider(this), Ui.dp(this, 1), Ui.dp(this, 14)));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Icons.get(this, iconId, Theme.hint(this)));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        circle.addView(iv, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24), Gravity.CENTER));
        box.addView(circle, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        TextView tv = Ui.text(this, title, 15.5f, Theme.text(this));
        medium(tv);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 16);
        box.addView(tv, tlp);
        TextView sv = Ui.text(this, sub, 12.5f, Theme.subText(this));
        sv.setGravity(Gravity.CENTER);
        sv.setLineSpacing(Ui.dp(this, 2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 6);
        box.addView(sv, slp);
        if (buttonText != null && action != null) {
            TextView btn = pillButton(buttonText, true, action);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36));
            blp.topMargin = Ui.dp(this, 20);
            box.addView(btn, blp);
        }
        return box;
    }

    private TextView pillButton(String text, boolean filled, Runnable action) {
        TextView tv = Ui.text(this, text, 12.5f, filled ? Theme.bg(this) : Theme.text(this));
        medium(tv);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMinHeight(Ui.dp(this, 32));
        tv.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        if (filled) {
            tv.setBackground(Ui.rippleWithContent(Ui.round(Theme.text(this), Ui.dp(this, 8)), Theme.ripple(this), Ui.dp(this, 8)));
        } else {
            tv.setBackground(Ui.rippleWithContent(
                    Ui.roundStroke(Theme.panel(this), Theme.border(this), Ui.dp(this, 1), Ui.dp(this, 8)),
                    Theme.ripple(this), Ui.dp(this, 8)));
        }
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
            si.token = so.optString("token", "");
            if (err == null || err.isEmpty()) err = so.optString("error", "");
        } catch (Throwable ignored) {
        }
        si.error = err == null ? "" : err;
        return si;
    }

    private Status statusOf(Data.Addon a, ServiceInfo si) {
        boolean service = AddonManifest.TYPE_SERVICE.equals(a.type);
        if (service && !a.installed) {
            return new Status("Finish installing in Android", Theme.subText(this));
        }
        if (!a.enabled) return new Status("Disabled", Theme.hint(this));
        if (!service) return new Status("Enabled", Theme.accent(this));
        if (si != null && si.error != null && !si.error.isEmpty() && !si.running) {
            return new Status("Error: " + si.error, Theme.red(), true);
        }
        if (si != null && si.running) {
            String label = "Running";
            if (!si.url.isEmpty()) {
                String host = Uri.parse(si.url).getAuthority();
                if (host != null && !host.isEmpty()) label += " · " + host;
            }
            return new Status(label, Theme.accent(this));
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
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, value));
        Ui.toast(this, "Copied");
    }
}
