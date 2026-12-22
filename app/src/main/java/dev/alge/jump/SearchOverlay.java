package dev.alge.jump;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
 * Native search / URL overlay matching the reference browser:
 * a full-width rounded panel that replaces the address bar (anchored to the top or bottom
 * chrome, 48dp row, 16sp text, 22dp icons), monochrome suggestions inside the growing panel,
 * a tinted #40808080 scrim that dismisses on outside tap, a 240ms cross-fade in/out and a
 * full-height multi-line editor animated with ChangeBounds.
 */
public final class SearchOverlay {
    public interface Listener {
        void onSearch(String text);

        void onDismiss();

        /** Whether the optional engine shortcut row should be visible for the current page/text. */
        boolean shouldShowEngineBar(String text);
    }

    private final Activity act;
    private final Listener listener;
    private final FrameLayout root;
    private final LinearLayout panel;
    private final LinearLayout row;
    private final HorizontalScrollView singleScroll;
    private final EditText input;
    private final EditText multiInput;
    private final ImageView engineBtn;
    private final ImageView clearBtn;
    private final ImageView expandBtn;
    private final ImageView actionBtn;
    private final HorizontalScrollView engineScroll;
    private final LinearLayout engineRow;
    private final MaxScroll scroll;
    private final LinearLayout suggestions;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private volatile HttpURLConnection activeConnection;
    private volatile boolean released;
    private Runnable pending;
    private int seq;
    private volatile int engineId;
    private int statusInset;
    private int bottomInset;
    private boolean showing;
    private boolean programmatic;
    private boolean expanded;
    private boolean top;
    private int engineBarEngineId = Integer.MIN_VALUE;

    public SearchOverlay(Activity act, FrameLayout host, Listener listener) {
        this.act = act;
        this.listener = listener;
        root = new FrameLayout(act);
        root.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setVisibility(View.GONE);
        root.setClickable(true);
        root.setContentDescription("Cancel");
        root.setOnClickListener(v -> cancel());
        root.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> updateScrollLimit());

        panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setClipToOutline(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(panel, plp);

        row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48)));

        engineBtn = iconButton(Icons.SEARCH, "Search engine");
        engineBtn.setOnClickListener(v -> pickEngine());
        row.addView(engineBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

        singleScroll = new HorizontalScrollView(act);
        singleScroll.setHorizontalScrollBarEnabled(false);
        singleScroll.setFillViewport(true);
        singleScroll.setHorizontalFadingEdgeEnabled(true);
        singleScroll.setFadingEdgeLength(Ui.dp(act, 12));
        input = new EditText(act);
        input.setBackground(null);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        input.setTextColor(Theme.text(act));
        input.setHintTextColor(Theme.text(act));
        input.setHint("Search");
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setPadding(0, 0, 0, 0);
        input.setGravity(Gravity.CENTER_VERTICAL);
        singleScroll.addView(input, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(act, 48)));
        row.addView(singleScroll, new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1f));

        clearBtn = iconButton(Icons.CLOSE, "Clear text");
        clearBtn.setVisibility(View.GONE);
        clearBtn.setOnClickListener(v -> clearText());
        row.addView(clearBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

        expandBtn = iconButton(Icons.EXPAND, "Expand text");
        expandBtn.setOnClickListener(v -> toggleExpand());
        row.addView(expandBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

        actionBtn = iconButton(Icons.FORWARD, "Search");
        actionBtn.setOnClickListener(v -> submit());
        row.addView(actionBtn, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

        engineScroll = new HorizontalScrollView(act);
        engineScroll.setHorizontalScrollBarEnabled(false);
        engineScroll.setFillViewport(false);
        engineScroll.setHorizontalFadingEdgeEnabled(true);
        engineScroll.setFadingEdgeLength(Ui.dp(act, 12));
        engineRow = new LinearLayout(act);
        engineRow.setOrientation(LinearLayout.HORIZONTAL);
        engineRow.setGravity(Gravity.CENTER_VERTICAL);
        engineRow.setPadding(Ui.dp(act, 8), 0, Ui.dp(act, 8), 0);
        engineScroll.addView(engineRow, new HorizontalScrollView.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(act, 40)));
        panel.addView(engineScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 40)));

        scroll = new MaxScroll(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        suggestions = new LinearLayout(act);
        suggestions.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(suggestions, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        multiInput = new EditText(act);
        multiInput.setBackground(null);
        multiInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        multiInput.setTextColor(Theme.text(act));
        multiInput.setHintTextColor(Theme.text(act));
        multiInput.setHint("Search");
        multiInput.setSingleLine(false);
        multiInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        multiInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        multiInput.setGravity(Gravity.TOP | Gravity.START);
        multiInput.setLineSpacing(0, 1.2f);
        multiInput.setVisibility(View.GONE);
        panel.addView(multiInput, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextWatcher singleWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateClear();
                if (programmatic) return;
                renderEngineBar();
                if (!expanded) scheduleSuggestions(s.toString());
            }
        };
        input.addTextChangedListener(singleWatcher);
        multiInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateClear();
            }
        });
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                submit();
                return true;
            }
            return false;
        });
        multiInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                submit();
                return true;
            }
            return false;
        });

        statusInset = Ui.statusBarHeight(act);
        root.setPadding(0, statusInset, 0, 0);
        host.addView(root);
    }

    private ImageView iconButton(int icon, String desc) {
        ImageView iv = new ImageView(act);
        iv.setPadding(Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageDrawable(Icons.get(act, icon, Theme.icon(act), 22));
        iv.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        iv.setContentDescription(desc);
        return iv;
    }

    public boolean isShowing() {
        return showing;
    }

    public View view() {
        return root;
    }

    /** Updates the panel insets: status bar above and IME / navigation bar below. */
    public void setInsets(int topPx, int bottomPx) {
        statusInset = Math.max(0, topPx);
        bottomInset = Math.max(0, bottomPx);
        int curTop = root.getPaddingTop();
        int curBottom = root.getPaddingBottom();
        if (curTop != statusInset || curBottom != bottomInset) {
            root.setPadding(0, statusInset, 0, bottomInset);
        }
        updateScrollLimit();
    }

    private void updateScrollLimit() {
        int h = root.getHeight();
        if (h <= 0) h = Ui.screenHeight(act);
        int avail = Math.max(0, h - statusInset - bottomInset);
        int rowH = Ui.dp(act, 48);
        int engineH = engineScroll != null && engineScroll.getVisibility() == View.VISIBLE ? Ui.dp(act, 40) : 0;
        int panelMax = Math.min(avail, Math.max(rowH, avail - Ui.dp(act, 72)));
        scroll.maxHeight = Math.max(0, panelMax - rowH - engineH);
    }

    public void show(String initial, boolean selectAll) {
        engineId = Prefs.get(act).searchEngine();
        top = Prefs.get(act).toolbarMode() != 2;
        ensureTheme();
        resetCollapsed();
        renderEngineBar();
        showing = true;
        root.setVisibility(View.VISIBLE);
        root.animate().cancel();
        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(240).setInterpolator(new AccelerateDecelerateInterpolator()).start();
        programmatic = true;
        input.setText(initial == null ? "" : initial);
        multiInput.setText("");
        programmatic = false;
        updateClear();
        renderEngineBar();
        input.requestFocus();
        int len = input.getText().length();
        if (selectAll && len > 0) input.setSelection(0, len);
        else if (len > 0) input.setSelection(len);
        ui.postDelayed(() -> {
            if (!showing) return;
            showKeyboard(expanded ? multiInput : input);
        }, 120);
        if (initial != null && !initial.isEmpty()) scheduleSuggestions(initial);
        else renderSuggestions(new ArrayList<>());
    }

    private void ensureTheme() {
        root.setBackgroundColor(0x40808080);
        panel.setBackground(Ui.round(Theme.bg(act), Ui.dp(act, 16)));
        input.setTextColor(Theme.text(act));
        input.setHintTextColor(Theme.text(act));
        multiInput.setTextColor(Theme.text(act));
        multiInput.setHintTextColor(Theme.text(act));
        multiInput.setPadding(Ui.dp(act, 16), Ui.dp(act, top ? 6 : 12), Ui.dp(act, 16), Ui.dp(act, 16));
        int icon = Theme.icon(act);
        engineBtn.setImageDrawable(Icons.get(act, Icons.SEARCH, icon, 22));
        clearBtn.setImageDrawable(Icons.get(act, Icons.CLOSE, icon, 22));
        expandBtn.setImageDrawable(Icons.get(act, expanded ? Icons.COLLAPSE : Icons.EXPAND, icon, 22));
        actionBtn.setImageDrawable(Icons.get(act, Icons.FORWARD, icon, 22));
        engineBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        clearBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        expandBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        actionBtn.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
        renderEngineBar();
    }

    private String currentInputText() {
        EditText cur = expanded ? multiInput : input;
        return cur.getText() == null ? "" : cur.getText().toString();
    }

    /** Builds the optional search-engine shortcut row under the search field. */
    private void renderEngineBar() {
        if (engineRow == null || engineScroll == null) return;
        boolean show = !expanded && listener.shouldShowEngineBar(currentInputText());
        if (!show) {
            if (engineScroll.getVisibility() != View.GONE) {
                engineScroll.setVisibility(View.GONE);
                engineRow.removeAllViews();
                engineBarEngineId = Integer.MIN_VALUE;
                updateScrollLimit();
            }
            return;
        }
        if (engineScroll.getVisibility() == View.VISIBLE
                && engineBarEngineId == engineId && engineRow.getChildCount() > 0) {
            return;
        }
        engineScroll.setVisibility(View.VISIBLE);
        engineRow.removeAllViews();
        engineBarEngineId = engineId;
        for (Engines.Engine e : Engines.ordered()) {
            boolean selected = e.id == engineId;
            TextView chip = new TextView(act);
            chip.setText(e.name);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTextColor(selected ? 0xFFFFFFFF : Theme.text(act));
            chip.setGravity(Gravity.CENTER);
            chip.setSingleLine(true);
            chip.setPadding(Ui.dp(act, 12), 0, Ui.dp(act, 12), 0);
            if (selected) {
                chip.setBackground(Ui.rippleWithContent(Ui.round(Theme.accent(act), Ui.dp(act, 16)), Theme.ripple(act), Ui.dp(act, 16)));
            } else {
                chip.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 16)));
            }
            chip.setContentDescription(e.name + " search");
            chip.setOnClickListener(v -> setEngine(e.id));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(act, 32));
            lp.rightMargin = Ui.dp(act, 4);
            engineRow.addView(chip, lp);
        }
        updateScrollLimit();
    }

    private void resetCollapsed() {
        expanded = false;
        input.setVisibility(View.VISIBLE);
        multiInput.setVisibility(View.GONE);
        multiInput.setAlpha(1f);
        scroll.setVisibility(View.VISIBLE);
        expandBtn.setImageDrawable(Icons.get(act, Icons.EXPAND, Theme.icon(act), 22));
        expandBtn.setContentDescription("Expand text");
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.gravity = (top ? Gravity.TOP : Gravity.BOTTOM);
        panel.setLayoutParams(lp);
        panel.setTranslationY(0);
        panel.setAlpha(1f);
        renderEngineBar();
    }

    private void cancel() {
        if (!showing) return;
        hide();
        listener.onDismiss();
    }

    private void cancelActiveConnection() {
        HttpURLConnection c = activeConnection;
        activeConnection = null;
        if (c != null) {
            try {
                c.disconnect();
            } catch (Throwable ignored) {
            }
        }
    }

    public void release() {
        released = true;
        if (pending != null) ui.removeCallbacks(pending);
        pending = null;
        seq++;
        cancelActiveConnection();
        ui.removeCallbacksAndMessages(null);
        pool.shutdownNow();
    }

    public void hide() {
        if (!showing) return;
        showing = false;
        if (pending != null) {
            ui.removeCallbacks(pending);
            pending = null;
        }
        seq++;
        cancelActiveConnection();
        hideKeyboard();
        root.animate().cancel();
        root.animate().alpha(0f).setDuration(240).setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(() -> {
                    if (!showing) {
                        root.setVisibility(View.GONE);
                        root.setAlpha(1f);
                        resetCollapsed();
                        input.setText("");
                        multiInput.setText("");
                        renderSuggestions(new ArrayList<>());
                    }
                }).start();
    }

    private void clearText() {
        EditText cur = expanded ? multiInput : input;
        programmatic = true;
        input.setText("");
        multiInput.setText("");
        programmatic = false;
        updateClear();
        renderEngineBar();
        renderSuggestions(new ArrayList<>());
        if (!expanded) scheduleSuggestions("");
        cur.requestFocus();
        cur.setSelection(0);
        showKeyboard(cur);
    }

    private void updateClear() {
        EditText cur = expanded ? multiInput : input;
        int len = cur.getText() == null ? 0 : cur.getText().length();
        clearBtn.setVisibility(len == 0 ? View.GONE : View.VISIBLE);
    }

    private void submit() {
        EditText cur = expanded ? multiInput : input;
        String text = cur.getText().toString().trim();
        if (text.isEmpty()) return;
        hide();
        listener.onSearch(text);
    }

    private void toggleExpand() {
        final boolean toExpand = !expanded;
        final EditText oldEdit = expanded ? multiInput : input;
        final String text = oldEdit.getText().toString();
        final int selStart = oldEdit.getSelectionStart();
        final int selEnd = oldEdit.getSelectionEnd();

        if (panel.isLaidOut()) {
            ChangeBounds cb = new ChangeBounds();
            cb.addTarget(panel);
            cb.setDuration(toExpand ? 220 : 180);
            cb.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
            TransitionManager.beginDelayedTransition(root, cb);
        }

        expanded = toExpand;
        if (toExpand) {
            programmatic = true;
            multiInput.setText(text);
            programmatic = false;
            input.setVisibility(View.INVISIBLE);
            multiInput.setVisibility(View.VISIBLE);
            multiInput.setAlpha(0f);
            scroll.setVisibility(View.GONE);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
            lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            lp.gravity = Gravity.TOP;
            panel.setLayoutParams(lp);
            expandBtn.setImageDrawable(Icons.get(act, Icons.COLLAPSE, Theme.icon(act), 22));
            expandBtn.setContentDescription("Collapse text");
            multiInput.animate().alpha(1f).setDuration(150).start();
            multiInput.requestFocus();
            int len = multiInput.getText().length();
            if (selStart >= 0 && selEnd >= 0 && selEnd <= len) multiInput.setSelection(Math.min(selStart, len), Math.min(selEnd, len));
            else multiInput.setSelection(len);
            ui.postDelayed(() -> {
                if (showing) showKeyboard(multiInput);
            }, 50);
        } else {
            programmatic = true;
            input.setText(text);
            programmatic = false;
            multiInput.setVisibility(View.GONE);
            multiInput.setAlpha(1f);
            input.setVisibility(View.VISIBLE);
            scroll.setVisibility(View.VISIBLE);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.gravity = (top ? Gravity.TOP : Gravity.BOTTOM);
            panel.setLayoutParams(lp);
            expandBtn.setImageDrawable(Icons.get(act, Icons.EXPAND, Theme.icon(act), 22));
            expandBtn.setContentDescription("Expand text");
            input.requestFocus();
            int len = input.getText().length();
            if (selStart >= 0 && selEnd >= 0 && selEnd <= len) input.setSelection(Math.min(selStart, len), Math.min(selEnd, len));
            else input.setSelection(len);
            updateClear();
            scheduleSuggestions(text);
            ui.postDelayed(() -> {
                if (showing) showKeyboard(input);
            }, 50);
        }
        updateClear();
        renderEngineBar();
        updateScrollLimit();
    }

    private void showKeyboard(View v) {
        try {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
        } catch (Throwable ignored) {
        }
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        input.clearFocus();
        multiInput.clearFocus();
    }

    private void pickEngine() {
        List<Engines.Engine> list = Engines.ordered();
        String[] names = new String[list.size() + 1];
        int checked = -1;
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).name;
            if (list.get(i).id == engineId) checked = i;
        }
        if (engineId == Engines.CUSTOM_ID) checked = list.size();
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
                                setEngine(Engines.CUSTOM_ID);
                            }
                        }).positive("Save", null).negative("Cancel", null).show();
            }
        });
    }

    private void setEngine(int id) {
        engineId = id;
        Prefs.get(act).setSearchEngine(id);
        renderEngineBar();
        scheduleSuggestions(expanded ? multiInput.getText().toString() : input.getText().toString());
    }

    private void scheduleSuggestions(String q) {
        if (released) return;
        if (pending != null) ui.removeCallbacks(pending);
        final int mySeq = ++seq;
        final int id = engineId;
        final String query = q == null ? "" : q.trim();
        if (query.isEmpty() || expanded) {
            renderSuggestions(new ArrayList<>());
            return;
        }
        cancelActiveConnection();
        pending = () -> pool.execute(() -> {
            if (mySeq != seq || released) return;
            List<String> list = fetchSuggestions(query, id, mySeq);
            ui.post(() -> {
                if (released || mySeq != seq || !showing || expanded) return;
                if (input.getText().toString().trim().equals(query)) renderSuggestions(list);
            });
        });
        ui.postDelayed(pending, 170);
    }

    private List<String> fetchSuggestions(String q, int id, int mySeq) {
        List<String> out = new ArrayList<>();
        HttpURLConnection c = null;
        try {
            String url = Engines.suggestUrl(act, id, q);
            if (url == null) return out;
            if (mySeq != seq || released) return out;
            c = (HttpURLConnection) new URL(url).openConnection();
            activeConnection = c;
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
            if (mySeq != seq || released) return out;
            out.addAll(Engines.parseSuggestions(id, sb.toString()));
            if (out.size() > 10) out = new ArrayList<>(out.subList(0, 10));
        } catch (Throwable ignored) {
        } finally {
            if (activeConnection == c) activeConnection = null;
            if (c != null) {
                try {
                    c.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
        return out;
    }

    private void renderSuggestions(List<String> list) {
        suggestions.removeAllViews();
        if (list == null || list.isEmpty()) return;
        for (String s : list) {
            LinearLayout r = new LinearLayout(act);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 56)));
            r.setPadding(0, Ui.dp(act, 4), 0, Ui.dp(act, 4));
            r.setBackground(Ui.rippleRect(act, Theme.ripple(act)));

            ImageView ic = new ImageView(act);
            ic.setPadding(Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13));
            ic.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ic.setImageDrawable(Icons.get(act, Icons.SEARCH_LIGHT, Theme.icon(act), 22));
            ic.setContentDescription("Suggestion");
            r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

            TextView tv = new TextView(act);
            tv.setText(s);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setTextColor(Theme.text(act));
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView fill = new ImageView(act);
            fill.setPadding(Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13));
            fill.setScaleType(ImageView.ScaleType.FIT_CENTER);
            fill.setImageDrawable(Icons.get(act, Icons.FILL_URL, Theme.icon(act), 22));
            fill.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
            fill.setContentDescription("Fill in text");
            if (!top) fill.setRotation(-90f);
            fill.setOnClickListener(v -> {
                programmatic = true;
                input.setText(s);
                input.setSelection(s.length());
                programmatic = false;
                updateClear();
                renderEngineBar();
                scheduleSuggestions(s);
            });
            r.addView(fill, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

            r.setOnClickListener(v -> {
                hide();
                listener.onSearch(s);
            });
            suggestions.addView(r);
        }
        updateScrollLimit();
    }

    private static final class MaxScroll extends ScrollView {
        int maxHeight = Integer.MAX_VALUE;

        MaxScroll(Activity a) {
            super(a);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeight > 0 && maxHeight < Integer.MAX_VALUE) {
                heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
