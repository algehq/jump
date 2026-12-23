package dev.alge.jump.addon.scripts;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.Html;
import android.text.InputType;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Native userscript manager UI: list, editor, metadata hints, help and delete flows. */
public class ScriptsActivity extends Activity {
    private static final class Palette {
        int bg, text, sub, hint, divider, field, accent, red, icon, panel, border;
    }

    private static final class ModalBtn {
        final String label;
        final int color;
        final Runnable action;

        ModalBtn(String label, int color, Runnable action) {
            this.label = label;
            this.color = color;
            this.action = action;
        }
    }

    private Palette pal;
    private ScriptStore store;
    private List<UserScript> scripts = new ArrayList<>();
    private FrameLayout rootFrame;
    private View screen;
    private View modal;
    private UserScript current;
    private boolean isNew;
    private boolean editing;

    private TextView listCount;
    private TextView editorTitle;
    private TextView editorSub;
    private TextView metaBar;
    private TextView addMetaBtn;
    private TextView statsView;
    private TextView deleteBtn;
    private TextView gutter;
    private android.widget.EditText codeEdit;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String token = getIntent() == null ? null : getIntent().getStringExtra("token");
        if (!ScriptsAddonService.consumeUiToken(token)) {
            finish();
            return;
        }
        boolean night = getIntent() != null && getIntent().hasExtra("night")
                ? getIntent().getBooleanExtra("night", false)
                : (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        pal = palette(night);
        store = new ScriptStore(this);
        scripts = store.load();
        setupWindow(night);
        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(pal.bg);
        setContentView(rootFrame);
        showList();
    }

    private void setupWindow(boolean night) {
        Window w = getWindow();
        w.setStatusBarColor(pal.bg);
        w.setNavigationBarColor(pal.bg);
        int vis = w.getDecorView().getSystemUiVisibility();
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) light |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        if (night) vis &= ~light;
        else vis |= light;
        w.getDecorView().setSystemUiVisibility(vis);
    }

    private static Palette palette(boolean night) {
        Palette p = new Palette();
        if (night) {
            p.bg = 0xFF121212;
            p.panel = 0xFF1C1B1D;
            p.text = 0xFFDEDEDE;
            p.icon = 0xFFBCBCBC;
            p.hint = 0xFFAAAAAA;
            p.sub = 0xFFAAAAAA;
            p.divider = 0x14FFFFFF;
            p.border = 0xFF3F3F3F;
            p.field = 0xFF2D2D2D;
            p.accent = 0xFFE06B47;
            p.red = 0xFFCC0000;
        } else {
            p.bg = 0xFFFFFFFF;
            p.panel = 0xFFFFFFFF;
            p.text = 0xFF232323;
            p.icon = 0xFF232323;
            p.hint = 0xFF727272;
            p.sub = 0xFF8A8A8A;
            p.divider = 0x14000000;
            p.border = 0xFFC8C8C8;
            p.field = 0xFFEFEFEF;
            p.accent = 0xFFC43E18;
            p.red = 0xFFCC0000;
        }
        return p;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTextColor(color);
        tv.setTypeface(bold ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.DEFAULT);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private android.graphics.drawable.Drawable ripple(boolean borderless) {
        TypedValue out = new TypedValue();
        int attr = borderless ? android.R.attr.selectableItemBackgroundBorderless : android.R.attr.selectableItemBackground;
        if (getTheme().resolveAttribute(attr, out, true) && out.resourceId != 0) {
            android.graphics.drawable.Drawable d = getDrawable(out.resourceId);
            if (d != null) return d;
        }
        return null;
    }

    private ImageView iconView(int res, int color, String desc) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(res);
        iv.setImageTintList(ColorStateList.valueOf(color));
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setContentDescription(desc);
        iv.setBackground(ripple(true));
        iv.setClickable(true);
        return iv;
    }

    private TextView textAction(String label, int color, Runnable action) {
        TextView tv = text(label, 13, color, true);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMinHeight(dp(40));
        tv.setPadding(dp(12), 0, dp(12), 0);
        tv.setBackground(ripple(true));
        tv.setClickable(true);
        tv.setOnClickListener(v -> action.run());
        return tv;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(pal.divider);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2)));
        return v;
    }

    private void setScreen(View v) {
        dismissModal();
        if (screen != null) rootFrame.removeView(screen);
        screen = v;
        rootFrame.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            View f = getCurrentFocus();
            if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }

    private String genId() {
        return "s" + Long.toString(System.currentTimeMillis(), 36)
                + Long.toString((long) (Math.random() * 60466176L), 36);
    }

    // ---- list ---------------------------------------------------------------------------

    private void showList() {
        editing = false;
        current = null;
        isNew = false;
        codeEdit = null;
        gutter = null;
        editorTitle = null;
        editorSub = null;
        metaBar = null;
        addMetaBtn = null;
        statsView = null;
        deleteBtn = null;
        hideKeyboard();

        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(pal.bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        ImageView back = iconView(R.drawable.ic_arrow_left, pal.icon, "Navigation up");
        back.setOnClickListener(x -> finish());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(48), dp(48));
        blp.leftMargin = dp(2);
        header.addView(back, blp);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(text("Scripts", 18, pal.text, true));
        listCount = text("", 12, pal.sub, false);
        listCount.setPadding(0, dp(2), 0, 0);
        titles.addView(listCount);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(2);
        header.addView(titles, tlp);
        TextView add = textAction("NEW SCRIPT", pal.accent, this::newScript);
        header.addView(add, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        v.addView(header);
        v.addView(divider());

        TextView hint = text("Tampermonkey-style scripts run after page load on matching URLs. Tap a script to edit its metadata and code.", 12, pal.sub, false);
        hint.setLineSpacing(dp(2), 1f);
        hint.setPadding(dp(16), dp(8), dp(16), dp(10));
        v.addView(hint);
        v.addView(divider());

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(false);
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(4), 0, dp(24));
        renderList(list);
        sc.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        v.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setScreen(v);
    }

    private void renderList(LinearLayout list) {
        list.removeAllViews();
        listCount.setText(scripts.size() + (scripts.size() == 1 ? " script" : " scripts"));
        if (scripts.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(24), dp(96), dp(24), dp(24));
            TextView face = text("¯\\_(ツ)_/¯", 24, pal.sub, false);
            face.setGravity(Gravity.CENTER);
            empty.addView(face);
            TextView et = text("Empty", 15, pal.sub, false);
            et.setGravity(Gravity.CENTER);
            et.setPadding(0, dp(10), 0, 0);
            empty.addView(et);
            TextView es = text("Create a Tampermonkey-style userscript to modify pages that match its @match rules.", 12, pal.sub, false);
            es.setGravity(Gravity.CENTER);
            es.setLineSpacing(dp(2), 1f);
            es.setPadding(0, dp(8), 0, 0);
            empty.addView(es);
            TextView btn = textAction("NEW SCRIPT", pal.accent, this::newScript);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            blp.topMargin = dp(14);
            empty.addView(btn, blp);
            list.addView(empty);
            return;
        }
        for (UserScript s : scripts) list.addView(scriptRow(s));
    }

    private View scriptRow(UserScript s) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(16), dp(10), dp(8), dp(10));
        row.setBackground(ripple(false));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> openScript(s));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_code);
        icon.setImageTintList(ColorStateList.valueOf(pal.icon));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(24), dp(24));
        ilp.rightMargin = dp(22);
        row.addView(icon, ilp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(mid, mlp);

        TextView name = text(s.displayName(), 14.5f, pal.text, false);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        mid.addView(name);
        ScriptMeta meta = s.meta();
        String desc = s.description();
        String metaText = meta == null ? "No metadata block" : ((desc.isEmpty() ? "" : desc + " • ") + "v" + s.version());
        TextView mv = text(metaText, 12, pal.sub, false);
        mv.setSingleLine(true);
        mv.setEllipsize(TextUtils.TruncateAt.END);
        mv.setPadding(0, dp(3), 0, 0);
        mid.addView(mv);

        Switch sw = new Switch(this);
        sw.setShowText(false);
        sw.setChecked(s.enabled);
        sw.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
        sw.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{pal.accent, pal.border}));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            s.enabled = isChecked;
            store.save(scripts);
        });
        row.addView(sw, new LinearLayout.LayoutParams(dp(48), dp(48)));
        return row;
    }

    private void newScript() {
        UserScript s = new UserScript();
        s.id = genId();
        s.enabled = true;
        s.code = ScriptMeta.DEFAULT_TEMPLATE;
        long now = System.currentTimeMillis();
        s.created = now;
        s.updated = now;
        current = s;
        isNew = true;
        showEditor();
    }

    private void openScript(UserScript s) {
        current = s;
        isNew = false;
        showEditor();
    }

    // ---- editor -------------------------------------------------------------------------

    private void showEditor() {
        editing = true;
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackgroundColor(pal.bg);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        ImageView back = iconView(R.drawable.ic_arrow_left, pal.icon, "Back to scripts");
        back.setOnClickListener(x -> showList());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(48), dp(48));
        blp.leftMargin = dp(2);
        header.addView(back, blp);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        editorTitle = text("Script", 18, pal.text, true);
        editorTitle.setSingleLine(true);
        editorTitle.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(editorTitle);
        editorSub = text("", 12, pal.sub, false);
        editorSub.setPadding(0, dp(2), 0, 0);
        titles.addView(editorSub);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(2);
        header.addView(titles, tlp);
        ImageView help = iconView(R.drawable.ic_info, pal.icon, "Userscript help");
        help.setOnClickListener(x -> showHelp());
        header.addView(help, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView save = textAction("SAVE", pal.accent, this::saveCurrent);
        header.addView(save, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        v.addView(header);
        v.addView(divider());

        LinearLayout metaRow = new LinearLayout(this);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        metaRow.setPadding(dp(16), dp(8), dp(8), dp(8));
        metaBar = text("", 12, pal.sub, false);
        metaBar.setLineSpacing(dp(2), 1f);
        metaRow.addView(metaBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addMetaBtn = textAction("ADD METADATA", pal.accent, this::addMetadataBlock);
        addMetaBtn.setVisibility(View.GONE);
        metaRow.addView(addMetaBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36)));
        v.addView(metaRow);
        v.addView(divider());

        LinearLayout editorRow = new LinearLayout(this);
        editorRow.setOrientation(LinearLayout.HORIZONTAL);
        gutter = new TextView(this);
        gutter.setTypeface(Typeface.MONOSPACE);
        gutter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        gutter.setTextColor(pal.hint);
        gutter.setGravity(Gravity.TOP | Gravity.END);
        gutter.setIncludeFontPadding(false);
        gutter.setLineSpacing(0, 1.5f);
        gutter.setPadding(0, dp(12), dp(6), dp(24));
        gutter.setText("1");
        editorRow.addView(gutter, new LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.MATCH_PARENT));

        codeEdit = new android.widget.EditText(this);
        codeEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        codeEdit.setTypeface(Typeface.MONOSPACE);
        codeEdit.setTextColor(pal.text);
        codeEdit.setHintTextColor(pal.hint);
        codeEdit.setHint("// ==UserScript== ...");
        codeEdit.setBackground(null);
        codeEdit.setGravity(Gravity.TOP | Gravity.START);
        codeEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        codeEdit.setHorizontallyScrolling(true);
        codeEdit.setIncludeFontPadding(false);
        codeEdit.setLineSpacing(0, 1.5f);
        codeEdit.setPadding(dp(14), dp(12), dp(14), dp(24));
        codeEdit.setVerticalScrollBarEnabled(true);
        codeEdit.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        codeEdit.setText(current == null || current.code == null ? ScriptMeta.DEFAULT_TEMPLATE : current.code);
        codeEdit.setSelection(0);
        codeEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateEditorUi();
            }
        });
        codeEdit.setOnScrollChangeListener((v1, scrollX, scrollY, oldScrollX, oldScrollY) -> {
            if (gutter != null) gutter.scrollTo(0, scrollY);
        });
        codeEdit.setOnKeyListener((v1, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_TAB && !event.isCtrlPressed() && !event.isAltPressed() && !event.isMetaPressed()) {
                insertText("  ");
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_ENTER && !event.isShiftPressed() && !event.isCtrlPressed() && !event.isAltPressed() && !event.isMetaPressed()) {
                int start = codeEdit.getSelectionStart();
                int end = codeEdit.getSelectionEnd();
                if (start != end || start < 0) return false;
                String before = codeEdit.getText().toString().substring(0, start);
                int lineStart = before.lastIndexOf('\n') + 1;
                String line = before.substring(lineStart);
                StringBuilder indent = new StringBuilder();
                for (int i = 0; i < line.length(); i++) {
                    char ch = line.charAt(i);
                    if (ch == ' ' || ch == '\t') indent.append(ch);
                    else break;
                }
                String trimmed = before.replaceAll("[ \\t]+$", "");
                char prev = trimmed.isEmpty() ? 0 : trimmed.charAt(trimmed.length() - 1);
                if (prev == '{' || prev == '[' || prev == '(') indent.append("  ");
                insertText("\n" + indent);
                return true;
            }
            return false;
        });
        editorRow.addView(codeEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        v.addView(editorRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        v.addView(divider());

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setMinimumHeight(dp(44));
        footer.setPadding(dp(16), 0, dp(8), 0);
        statsView = text("", 12, pal.sub, false);
        footer.addView(statsView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        deleteBtn = textAction("DELETE", pal.red, this::deleteCurrent);
        deleteBtn.setVisibility(isNew ? View.GONE : View.VISIBLE);
        footer.addView(deleteBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
        v.addView(footer);
        setScreen(v);
        updateEditorUi();
        codeEdit.post(() -> {
            if (codeEdit != null) codeEdit.requestFocus();
        });
    }

    private void updateEditorUi() {
        if (codeEdit == null || gutter == null || metaBar == null) return;
        String text = codeEdit.getText().toString();
        int lines = text.split("\n", -1).length;
        StringBuilder nums = new StringBuilder();
        for (int i = 1; i <= lines; i++) {
            if (i > 1) nums.append('\n');
            nums.append(i);
        }
        gutter.setText(nums);
        gutter.scrollTo(0, codeEdit.getScrollY());
        ScriptMeta meta = ScriptMeta.parse(text);
        if (meta == null) {
            metaBar.setText("No metadata block yet. Add // ==UserScript== ... // ==/UserScript== before saving.");
            metaBar.setTextColor(pal.red);
            addMetaBtn.setVisibility(View.VISIBLE);
        } else {
            List<String> pos = meta.positives();
            String name = meta.name.isEmpty() ? "Unnamed script" : meta.name;
            String ver = meta.version.isEmpty() ? "0.1" : meta.version;
            String summary = name + " • v" + ver + " • " + pos.size() + " match rule" + (pos.size() == 1 ? "" : "s");
            if (pos.isEmpty()) {
                summary = name + " • v" + ver + " • no @match or @include rule";
                metaBar.setTextColor(pal.red);
            } else {
                metaBar.setTextColor(pal.sub);
            }
            metaBar.setText(summary);
            addMetaBtn.setVisibility(View.GONE);
        }
        if (editorTitle != null) {
            editorTitle.setText(meta != null && !meta.name.isEmpty() ? meta.name : (isNew ? "New script" : "Script"));
        }
        if (editorSub != null) {
            editorSub.setText(meta != null && !meta.version.isEmpty() ? "v" + meta.version : (isNew ? "Tampermonkey-style userscript" : ""));
        }
        if (statsView != null) {
            statsView.setText(lines + (lines == 1 ? " line" : " lines") + " · " + text.length() + " chars");
        }
        if (deleteBtn != null) deleteBtn.setVisibility(isNew ? View.GONE : View.VISIBLE);
    }

    private void insertText(String s) {
        if (codeEdit == null) return;
        int start = codeEdit.getSelectionStart();
        int end = codeEdit.getSelectionEnd();
        if (start < 0) start = 0;
        if (end < start) end = start;
        codeEdit.getText().replace(Math.min(start, codeEdit.getText().length()), Math.min(end, codeEdit.getText().length()), s);
    }

    private void addMetadataBlock() {
        if (codeEdit == null) return;
        String text = codeEdit.getText().toString();
        if (text.trim().isEmpty()) codeEdit.setText(ScriptMeta.DEFAULT_TEMPLATE);
        else codeEdit.setText(ScriptMeta.DEFAULT_METADATA + text);
        codeEdit.setSelection(0);
    }

    private void saveCurrent() {
        if (codeEdit == null || current == null) return;
        String text = codeEdit.getText().toString();
        ScriptMeta meta = ScriptMeta.parse(text);
        if (meta == null) {
            showModal("Script invalid",
                    "This script has no metadata block so it cannot be saved. Do you want to add a default metadata block to it?",
                    new ModalBtn("Cancel", pal.sub, this::dismissModal),
                    new ModalBtn("Add metadata block", pal.accent, () -> {
                        dismissModal();
                        addMetadataBlock();
                        saveCurrent();
                    }));
            return;
        }
        if (meta.positives().isEmpty()) {
            showModal("Missing match rule",
                    "Add at least one @match or @include line to the metadata block so the script knows where to run.",
                    new ModalBtn("OK", pal.accent, this::dismissModal));
            return;
        }
        UserScript s = current;
        if (s.id == null || s.id.isEmpty()) s.id = genId();
        s.code = text;
        long now = System.currentTimeMillis();
        if (s.created == 0) s.created = now;
        s.updated = now;
        int idx = -1;
        for (int i = 0; i < scripts.size(); i++) {
            UserScript x = scripts.get(i);
            if (x != null && s.id.equals(x.id)) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) scripts.set(idx, s);
        else scripts.add(0, s);
        store.save(scripts);
        Toast.makeText(this, "Script saved", Toast.LENGTH_SHORT).show();
        showList();
    }

    private void deleteCurrent() {
        if (current == null || isNew) return;
        final String id = current.id;
        final String name = current.displayName();
        showModal("Delete script", "Delete \"" + name + "\"? This cannot be undone.",
                new ModalBtn("Cancel", pal.sub, this::dismissModal),
                new ModalBtn("Delete", pal.red, () -> {
                    dismissModal();
                    List<UserScript> next = new ArrayList<>();
                    for (UserScript s : scripts) {
                        if (s != null && !id.equals(s.id)) next.add(s);
                    }
                    scripts = next;
                    store.save(scripts);
                    Toast.makeText(this, "Script deleted", Toast.LENGTH_SHORT).show();
                    showList();
                }));
    }

    // ---- help and modal -----------------------------------------------------------------

    private void showHelp() {
        String accent = String.format(Locale.US, "#%06X", pal.accent & 0xFFFFFF);
        String html = "<p>Scripts are Tampermonkey-style userscripts. The metadata block at the top tells Jump where and how to run the script; the rest of the file is ordinary JavaScript.</p>"
                + "<p><b><font color=\"" + accent + "\">Metadata block</font></b><br><tt>// ==UserScript==<br>"
                + "// @name         My script<br>// @namespace    https://jump.local/<br>// @version      0.1<br>"
                + "// @description  What the script does<br>// @author       You<br>// @match        *://*.example.com/*<br>"
                + "// @run-at       document-end<br>// @grant        none<br>// ==/UserScript==</tt></p>"
                + "<p><b><font color=\"" + accent + "\">Metadata keys</font></b></p>"
                + "<p>• <b>@name</b> — display name of the userscript.<br>"
                + "• <b>@namespace</b> — together with @name identifies the script.<br>"
                + "• <b>@version</b> — version shown in the list.<br>"
                + "• <b>@description</b> — short summary shown in the list.<br>"
                + "• <b>@author</b> — author name.<br>"
                + "• <b>@match / @include</b> — URL rules where the script runs. @match uses scheme://host/path with * wildcards; @include also accepts glob and /regex/ rules.<br>"
                + "• <b>@exclude-match / @exclude</b> — URL rules where the script must not run.<br>"
                + "• <b>@run-at</b> — document-end, document-idle or document-start; scripts are injected after page load in this version.<br>"
                + "• <b>@grant</b> — GM_* APIs requested by the script (informational).<br>"
                + "• <b>@noframes</b> — run only in the top-level page.<br>"
                + "• <b>@require, @resource, @icon, @license, @homepageURL, @supportURL, @downloadURL, @updateURL</b> — parsed and available in GM_info.script.</p>"
                + "<p><b><font color=\"" + accent + "\">Matching examples</font></b><br><tt>// @match        *://*/*<br>"
                + "// @match        https://example.com/*<br>// @match        *://*.example.com/path/*<br>"
                + "// @exclude-match *://*.example.com/private/*<br>// @include      https://example.org/*<br>"
                + "// @exclude      /^https?:\\/\\/example\\.org\\/admin/</tt></p>"
                + "<p>Use <tt>&lt;all_urls&gt;</tt> or <tt>*</tt> to match every http and https page. At least one @match or @include rule is required.</p>"
                + "<p><b><font color=\"" + accent + "\">Supported GM_* APIs</font></b><br>GM_getValue, GM_setValue, GM_deleteValue, GM_listValues, GM_addStyle, GM_addElement, GM_setClipboard, GM_xmlhttpRequest, GM_download, GM_info and unsafeWindow. GM values use page-local storage and GM_xmlhttpRequest uses fetch.</p>"
                + "<p><b><font color=\"" + accent + "\">Notes</font></b><br>• Scripts run only on http and https pages; internal jump:// pages are never modified.<br>"
                + "• Use the switch in the list to enable or disable a script without editing it.<br>"
                + "• Metadata is parsed on save. If a script has no metadata block, Jump offers to add the default block.<br>"
                + "• The Userscripts add-on stores scripts in its own app-private storage and injects them through Jump's permission-checked add-on service.</p>";
        Spanned sp = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY);
        showModal("Userscript help", sp, new ModalBtn("Close", pal.accent, this::dismissModal));
    }

    private void showModal(String title, CharSequence message, ModalBtn... buttons) {
        dismissModal();
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x66000000);
        overlay.setClickable(true);
        overlay.setOnClickListener(v -> dismissModal());
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(round(pal.panel, 20));
        panel.setPadding(dp(20), dp(14), dp(20), dp(12));
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        plp.setMargins(dp(20), dp(20), dp(20), dp(20));
        panel.setLayoutParams(plp);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = text(title, 16, pal.text, true);
        titleRow.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = text("×", 22, pal.icon, false);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(8), dp(4), dp(8), dp(4));
        close.setBackground(ripple(true));
        close.setClickable(true);
        close.setOnClickListener(v -> dismissModal());
        titleRow.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        panel.addView(titleRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaxHeightScrollView sv = new MaxHeightScrollView(this);
        sv.setMaxHeight((int) (getResources().getDisplayMetrics().heightPixels * 0.6f));
        sv.setVerticalScrollBarEnabled(false);
        TextView body = text("", 13, pal.text, false);
        body.setText(message);
        body.setLineSpacing(dp(3), 1f);
        body.setPadding(0, dp(8), 0, dp(8));
        sv.addView(body, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        if (buttons != null) {
            for (ModalBtn b : buttons) {
                if (b == null) continue;
                actions.addView(textAction(b.label, b.color, b.action), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
            }
        }
        panel.addView(actions, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        overlay.addView(panel);
        rootFrame.addView(overlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        modal = overlay;
    }

    private void dismissModal() {
        if (modal != null) {
            rootFrame.removeView(modal);
            modal = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (modal != null) {
            dismissModal();
            return;
        }
        if (editing) {
            showList();
            return;
        }
        super.onBackPressed();
    }

    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeight = -1;

        MaxHeightScrollView(Context c) {
            super(c);
        }

        void setMaxHeight(int px) {
            maxHeight = px;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeight > 0) {
                int mode = MeasureSpec.getMode(heightMeasureSpec);
                int size = MeasureSpec.getSize(heightMeasureSpec);
                if (mode == MeasureSpec.EXACTLY) {
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(Math.min(size, maxHeight), MeasureSpec.EXACTLY);
                } else {
                    int limit = mode == MeasureSpec.AT_MOST ? Math.min(size, maxHeight) : maxHeight;
                    heightMeasureSpec = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }
}
