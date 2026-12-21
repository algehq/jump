package dev.alge.jump;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native search page matching the reference: rounded search pill at the top (search-engine
 * icon, field, expand icon, chevron submit), monochrome live suggestions below and the
 * previous page tinted beneath a scrim. Tapping outside the pill cancels.
 */
public final class SearchOverlay {
    public interface Listener {
        void onSearch(String text);

        void onDismiss();
    }

    private final Activity act;
    private final Listener listener;
    private final FrameLayout root;
    private final LinearLayout content;
    private final LinearLayout header;
    private final FrameLayout engineBtn;
    private final EditText input;
    private final ImageView expandBtn;
    private final ImageView actionBtn;
    private final ScrollView scroll;
    private final LinearLayout suggestions;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private Runnable pending;
    private int seq;
    private int engineId;
    private boolean showing;
    private boolean programmatic;
    private boolean expanded;

    public SearchOverlay(Activity act, FrameLayout host, Listener listener) {
        this.act = act;
        this.listener = listener;
        root = new FrameLayout(act);
        root.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setVisibility(View.GONE);
        root.setClickable(true);
        root.setOnClickListener(v -> cancel());

        content = new LinearLayout(act);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(content);

        header = new LinearLayout(act);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClickable(true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48));
        content.addView(header, hlp);

        engineBtn = new FrameLayout(act);
        engineBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        engineBtn.setContentDescription("Search engine");
        ImageView searchIcon = new ImageView(act);
        searchIcon.setImageDrawable(Icons.get(act, Icons.SEARCH, Theme.icon(act), 24));
        engineBtn.addView(searchIcon, new FrameLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24), Gravity.CENTER));
        header.addView(engineBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
        engineBtn.setOnClickListener(v -> pickEngine());

        input = new EditText(act);
        input.setBackground(null);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        input.setTextColor(Theme.text(act));
        input.setHintTextColor(Theme.icon(act));
        input.setHint("Search");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setPadding(Ui.dp(act, 4), 0, Ui.dp(act, 4), 0);
        header.addView(input, new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1f));

        expandBtn = new ImageView(act);
        expandBtn.setImageDrawable(Icons.get(act, Icons.EXPAND, Theme.icon(act), 24));
        expandBtn.setScaleType(ImageView.ScaleType.CENTER);
        expandBtn.setContentDescription("Expand text");
        expandBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        header.addView(expandBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
        expandBtn.setOnClickListener(v -> toggleExpand());

        actionBtn = new ImageView(act);
        actionBtn.setImageDrawable(Icons.get(act, Icons.FORWARD, Theme.icon(act), 24));
        actionBtn.setScaleType(ImageView.ScaleType.CENTER);
        actionBtn.setContentDescription("Search");
        actionBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        header.addView(actionBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
        actionBtn.setOnClickListener(v -> submit());

        scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        suggestions = new LinearLayout(act);
        suggestions.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(suggestions);
        content.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (programmatic) return;
                scheduleSuggestions(s.toString());
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                submit();
                return true;
            }
            return false;
        });

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Ui.statusBarHeight(act);
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
                android.graphics.Insets nav = insets.getInsets(WindowInsets.Type.navigationBars());
                bottom = Math.max(ime.bottom, nav.bottom);
            } else {
                bottom = insets.getSystemWindowInsetBottom();
            }
            content.setPadding(Ui.dp(act, 8), top + Ui.dp(act, 4), Ui.dp(act, 8), 0);
            v.setPadding(0, 0, 0, bottom);
            return insets;
        });

        host.addView(root);
    }

    public boolean isShowing() {
        return showing;
    }

    public View view() {
        return root;
    }

    public void show(String initial, boolean selectAll) {
        engineId = Prefs.get(act).searchEngine();
        ensureTheme();
        setExpanded(false);
        showing = true;
        root.setVisibility(View.VISIBLE);
        root.setAlpha(0f);
        content.setTranslationY(Ui.dp(act, 14));
        content.setScaleX(0.97f);
        content.setScaleY(0.97f);
        root.animate().alpha(1f).setDuration(200).start();
        content.animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f)).start();
        programmatic = true;
        input.setText(initial == null ? "" : initial);
        programmatic = false;
        input.requestFocus();
        if (selectAll && initial != null && !initial.isEmpty()) input.setSelection(0, initial.length());
        else if (initial != null && !initial.isEmpty()) input.setSelection(initial.length());
        input.postDelayed(() -> {
            if (!showing) return;
            try {
                InputMethodManager imm = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
            } catch (Throwable ignored) {
            }
        }, 120);
        if (initial != null && !initial.isEmpty()) scheduleSuggestions(initial);
        else renderSuggestions(new ArrayList<>());
    }

    private void ensureTheme() {
        root.setBackgroundColor(0x33999999);
        boolean night = Theme.isNight(act);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Theme.bg(act));
        g.setCornerRadius(Ui.dp(act, 24));
        header.setBackground(g);
        input.setTextColor(Theme.text(act));
        input.setHintTextColor(Theme.icon(act));
    }

    private void cancel() {
        if (!showing) return;
        hide();
        listener.onDismiss();
    }

    public void hide() {
        if (!showing) return;
        showing = false;
        hideKeyboard();
        content.animate().translationY(Ui.dp(act, 10)).alpha(0f).setDuration(160)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.3f)).withEndAction(() -> {
                    if (!showing) {
                        root.setVisibility(View.GONE);
                        content.setAlpha(1f);
                        content.setTranslationY(0);
                    }
                }).start();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    private void submit() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        hide();
        listener.onSearch(text);
    }

    private void toggleExpand() {
        setExpanded(!expanded);
        input.requestFocus();
        input.setSelection(input.getText().length());
    }

    private void setExpanded(boolean on) {
        expanded = on;
        input.setSingleLine(!on);
        input.setMaxLines(on ? 4 : 1);
        input.setMinLines(on ? 3 : 1);
        ViewGroup.LayoutParams lp = header.getLayoutParams();
        int h = Ui.dp(act, on ? 104 : 48);
        if (lp.height != h) {
            lp.height = h;
            header.setLayoutParams(lp);
        }
    }

    private void pickEngine() {
        List<Engines.Engine> list = Engines.ordered();
        String[] names = new String[list.size() + 1];
        int checked = -1;
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).name;
            if (list.get(i).id == engineId) checked = i;
        }
        names[list.size()] = "Custom search URL…";
        final int[] choice = {-1};
        Dialogs.D d = Dialogs.build(act).title("Search engine").items(names, checked, idx -> {
            if (idx < list.size()) {
                setEngine(list.get(idx).id);
            } else {
                choice[0] = idx;
            }
        }).show();
        d.dialog().setOnDismissListener(x -> {
            if (choice[0] == list.size()) {
                Dialogs.build(act).title("Custom search URL").message("Enter the search URL. Use %s where the query goes, or it is appended at the end.")
                        .input("https://example.com/search?q=", Prefs.get(act).searchUrl(), false, text -> {
                            if (text != null && !text.trim().isEmpty()) {
                                Prefs.get(act).setSearchUrl(text.trim());
                                scheduleSuggestions(input.getText().toString());
                            }
                        }).positive("Save", null).negative("Cancel", null).show();
            }
        });
    }

    private void setEngine(int id) {
        engineId = id;
        Prefs.get(act).setSearchEngine(id);
        scheduleSuggestions(input.getText().toString());
    }

    private void scheduleSuggestions(String q) {
        if (pending != null) ui.removeCallbacks(pending);
        final int mySeq = ++seq;
        final String query = q == null ? "" : q.trim();
        if (query.isEmpty()) {
            renderSuggestions(new ArrayList<>());
            return;
        }
        pending = () -> pool.execute(() -> {
            List<String> list = fetchSuggestions(query);
            ui.post(() -> {
                if (mySeq != seq || !showing) return;
                if (input.getText().toString().trim().equals(query)) renderSuggestions(list);
            });
        });
        ui.postDelayed(pending, 170);
    }

    private List<String> fetchSuggestions(String q) {
        List<String> out = new ArrayList<>();
        try {
            String url = Engines.suggestUrl(act, engineId, q);
            if (url == null) return out;
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(3500);
            c.setReadTimeout(3500);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept-Language", Locale.getDefault().toString().replace('_', '-'));
            if (c.getResponseCode() != 200) return out;
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String l;
                while ((l = r.readLine()) != null) sb.append(l);
            }
            c.disconnect();
            out.addAll(Engines.parseSuggestions(engineId, sb.toString()));
            if (out.size() > 10) out = new ArrayList<>(out.subList(0, 10));
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void renderSuggestions(List<String> list) {
        suggestions.removeAllViews();
        if (list == null || list.isEmpty()) return;
        for (String s : list) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48)));
            row.setPadding(Ui.dp(act, 16), 0, Ui.dp(act, 16), 0);
            row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
            ImageView ic = new ImageView(act);
            ic.setImageDrawable(Icons.get(act, Icons.SEARCH_LIGHT, Theme.icon(act), 20));
            row.addView(ic, new LinearLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20)));
            TextView tv = new TextView(act);
            tv.setText(s);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tv.setTextColor(Theme.text(act));
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Ui.dp(act, 16);
            row.addView(tv, tlp);
            row.setOnClickListener(v -> {
                programmatic = true;
                input.setText(s);
                input.setSelection(s.length());
                programmatic = false;
                submit();
            });
            suggestions.addView(row);
        }
    }
}
