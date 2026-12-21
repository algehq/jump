package dev.alge.jump;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Custom rounded dialogs and bottom sheets, matching the reference dialog motion and metrics. */
public final class Dialogs {
    private Dialogs() {
    }

    public static final class Row {
        public final int icon;
        public final String label;
        public final String sub;
        public final int color; // 0 = default, else explicit
        public final boolean checked;

        public Row(int icon, String label) {
            this(icon, label, null, 0, false);
        }

        public Row(int icon, String label, String sub) {
            this(icon, label, sub, 0, false);
        }

        public Row(int icon, String label, String sub, int color, boolean checked) {
            this.icon = icon;
            this.label = label;
            this.sub = sub;
            this.color = color;
            this.checked = checked;
        }
    }

    public static final class D {
        private final Activity act;
        private String title, message;
        private String[] items;
        private int checked = -1;
        private IntConsumer onItem;
        private boolean[] checks;
        private IntConsumer onChecks;
        private String inputHint, inputInitial;
        private boolean multiline, numeric, password;
        private Consumer<String> onInput;
        private String positiveText, negativeText, neutralText;
        private Runnable onPositive, onNegative, onNeutral;
        private boolean cancelable = true, sheet = false, hidePositive = false;
        private List<Row> rows;
        private Consumer<Integer> onRow;
        private String headerSub;
        private int headerIcon;
        private boolean autoDismiss = true;
        private Dialog dialog;

        private D(Activity a) {
            this.act = a;
        }

        public D title(String t) {
            title = t;
            return this;
        }

        public D message(String m) {
            message = m;
            return this;
        }

        public D items(String[] it, int checkedIndex, IntConsumer cb) {
            items = it;
            checked = checkedIndex;
            onItem = cb;
            return this;
        }

        public D checks(String[] it, int mask, IntConsumer cb) {
            items = it;
            checks = new boolean[it.length];
            for (int i = 0; i < it.length; i++) checks[i] = (mask & (1 << i)) != 0;
            onChecks = cb;
            return this;
        }

        public D input(String hint, String initial, boolean multi, Consumer<String> cb) {
            inputHint = hint;
            inputInitial = initial;
            multiline = multi;
            onInput = cb;
            return this;
        }

        public D numeric(boolean n) {
            numeric = n;
            return this;
        }

        public D password(boolean p) {
            password = p;
            return this;
        }

        public D positive(String text, Runnable cb) {
            positiveText = text;
            onPositive = cb;
            return this;
        }

        public D negative(String text, Runnable cb) {
            negativeText = text;
            onNegative = cb;
            return this;
        }

        public D neutral(String text, Runnable cb) {
            neutralText = text;
            onNeutral = cb;
            return this;
        }

        public D noPositive() {
            hidePositive = true;
            return this;
        }

        public D cancelable(boolean c) {
            cancelable = c;
            return this;
        }

        public D sheet() {
            sheet = true;
            return this;
        }

        public D rows(List<Row> r, Consumer<Integer> cb) {
            rows = r;
            onRow = cb;
            return this;
        }

        public D header(String sub, int icon) {
            headerSub = sub;
            headerIcon = icon;
            return this;
        }

        public D autoDismiss(boolean b) {
            autoDismiss = b;
            return this;
        }

        public Dialog dialog() {
            return dialog;
        }

        public void dismiss() {
            if (dialog != null && dialog.isShowing()) dialog.dismiss();
        }

        public D show() {
            Dialog d = new Dialog(act);
            dialog = d;
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);
            boolean night = Theme.isNight(act);
            int panelColor = sheet ? Theme.panel(act) : Theme.panel(act);
            LinearLayout panel = new LinearLayout(act);
            panel.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(panelColor);
            float radius = Ui.dp(act, 24);
            if (sheet) bg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
            else bg.setCornerRadius(radius);
            panel.setBackground(bg);
            panel.setElevation(Ui.dp(act, 12));
            panel.setClickable(true);

            if (sheet) panel.setPadding(0, Ui.dp(act, 8), 0, Ui.dp(act, 8));
            else panel.setPadding(Ui.dp(act, 24), Ui.dp(act, 22), Ui.dp(act, 24), Ui.dp(act, 12));
            if (!sheet && title != null) panel.setClipToPadding(false);

            // header for sheets with icon + title + sub
            if (sheet && (headerIcon != 0 || title != null)) {
                LinearLayout head = new LinearLayout(act);
                head.setOrientation(LinearLayout.HORIZONTAL);
                head.setGravity(Gravity.CENTER_VERTICAL);
                head.setPadding(Ui.dp(act, 20), Ui.dp(act, 10), Ui.dp(act, 20), Ui.dp(act, 12));
                if (headerIcon != 0) {
                    ImageView iv = new ImageView(act);
                    iv.setImageDrawable(Icons.get(act, headerIcon, Theme.icon(act)));
                    head.addView(iv, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
                    View sp = new View(act);
                    head.addView(sp, new LinearLayout.LayoutParams(Ui.dp(act, 12), 1));
                }
                LinearLayout texts = new LinearLayout(act);
                texts.setOrientation(LinearLayout.VERTICAL);
                if (title != null) {
                    TextView t = Ui.text(act, title, 16, Theme.text(act), true);
                    t.setSingleLine(true);
                    t.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                    texts.addView(t);
                }
                if (headerSub != null) {
                    TextView s = Ui.text(act, headerSub, 12.5f, Theme.subText(act));
                    s.setSingleLine(true);
                    s.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                    s.setPadding(0, Ui.dp(act, 3), 0, 0);
                    texts.addView(s);
                }
                head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                panel.addView(head);
            } else if (!sheet && title != null) {
                TextView t = Ui.text(act, title, 18, Theme.text(act), true);
                t.setPadding(0, 0, 0, message != null ? Ui.dp(act, 10) : Ui.dp(act, 4));
                panel.addView(t);
            }

            if (message != null) {
                TextView m = Ui.text(act, message, 14, Theme.subText(act));
                m.setLineSpacing(Ui.dp(act, 3), 1f);
                if (sheet) m.setPadding(Ui.dp(act, 20), 0, Ui.dp(act, 20), Ui.dp(act, 10));
                else m.setPadding(0, 0, 0, Ui.dp(act, 12));
                panel.addView(m);
            }

            // plain rows (sheets / lists)
            if (rows != null) {
                ScrollView sc = new ScrollView(act);
                sc.setVerticalScrollBarEnabled(false);
                LinearLayout list = new LinearLayout(act);
                list.setOrientation(LinearLayout.VERTICAL);
                list.setPadding(0, Ui.dp(act, 2), 0, Ui.dp(act, 6));
                for (int i = 0; i < rows.size(); i++) {
                    Row r = rows.get(i);
                    final int idx = i;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(Ui.dp(act, 50));
                    int padL = sheet ? 20 : 4;
                    row.setPadding(Ui.dp(act, padL), Ui.dp(act, 8), Ui.dp(act, sheet ? 20 : 4), Ui.dp(act, 8));
                    row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
                    if (r.icon != 0) {
                        ImageView iv = new ImageView(act);
                        int ic = r.color != 0 ? r.color : (r.checked ? Theme.accent(act) : Theme.icon(act));
                        iv.setImageDrawable(Icons.get(act, r.icon, ic));
                        row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
                        View sp = new View(act);
                        row.addView(sp, new LinearLayout.LayoutParams(Ui.dp(act, 16), 1));
                    }
                    LinearLayout tx = new LinearLayout(act);
                    tx.setOrientation(LinearLayout.VERTICAL);
                    TextView tv = Ui.text(act, r.label, 15, r.color != 0 ? r.color : Theme.text(act));
                    tx.addView(tv);
                    if (r.sub != null && !r.sub.isEmpty()) {
                        TextView sv = Ui.text(act, r.sub, 12, Theme.subText(act));
                        sv.setPadding(0, Ui.dp(act, 2), 0, 0);
                        sv.setSingleLine(true);
                        sv.setEllipsize(TextUtils.TruncateAt.END);
                        tx.addView(sv);
                    }
                    row.addView(tx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    if (r.checked) {
                        ImageView ck = new ImageView(act);
                        ck.setImageDrawable(Icons.get(act, Icons.CHECK, Theme.accent(act), 20));
                        row.addView(ck, new LinearLayout.LayoutParams(Ui.dp(act, 20), Ui.dp(act, 20)));
                    }
                    row.setOnClickListener(v -> {
                        if (onRow != null) onRow.accept(idx);
                        if (autoDismiss) dismiss();
                    });
                    list.addView(row);
                }
                sc.addView(list);
                panel.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, isSheetLike() ? ViewGroup.LayoutParams.WRAP_CONTENT : ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            // choice items (single / multi)
            if (items != null && checks == null) {
                LinearLayout list = new LinearLayout(act);
                list.setOrientation(LinearLayout.VERTICAL);
                if (!sheet) list.setPadding(0, Ui.dp(act, 4), 0, Ui.dp(act, 4));
                final ImageView[] radios = new ImageView[items.length];
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(Ui.dp(act, 48));
                    row.setPadding(Ui.dp(act, sheet ? 20 : 0), Ui.dp(act, 6), Ui.dp(act, sheet ? 20 : 0), Ui.dp(act, 6));
                    row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
                    TextView tv = Ui.text(act, items[i], 15, Theme.text(act));
                    row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    ImageView radio = new ImageView(act);
                    radios[i] = radio;
                    row.addView(radio, new LinearLayout.LayoutParams(Ui.dp(act, 22), Ui.dp(act, 22)));
                    row.setOnClickListener(v -> {
                        if (checked >= 0) checked = idx;
                        for (int k = 0; k < radios.length; k++) paintRadio(radios[k], k == checked);
                        if (onItem != null) onItem.accept(idx);
                        if (autoDismiss) dismiss();
                    });
                    list.addView(row);
                }
                for (int k = 0; k < radios.length; k++) paintRadio(radios[k], k == checked);
                panel.addView(list);
            }

            if (checks != null) {
                LinearLayout list = new LinearLayout(act);
                list.setOrientation(LinearLayout.VERTICAL);
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(Ui.dp(act, 46));
                    row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
                    row.setPadding(0, Ui.dp(act, 4), 0, Ui.dp(act, 4));
                    final ImageView cb = new ImageView(act);
                    paintCheck(cb, checks[i]);
                    row.addView(cb, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
                    View sp = new View(act);
                    row.addView(sp, new LinearLayout.LayoutParams(Ui.dp(act, 14), 1));
                    TextView tv = Ui.text(act, items[i], 15, Theme.text(act));
                    row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    row.setOnClickListener(v -> {
                        checks[idx] = !checks[idx];
                        paintCheck(cb, checks[idx]);
                    });
                    list.addView(row);
                }
                panel.addView(list);
            }

            // text input
            final EditText[] editRef = new EditText[1];
            if (onInput != null) {
                EditText edit = new EditText(act);
                editRef[0] = edit;
                edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                edit.setTextColor(Theme.text(act));
                edit.setHintTextColor(Theme.subText(act));
                edit.setHint(inputHint == null ? "" : inputHint);
                if (inputInitial != null) edit.setText(inputInitial);
                edit.setSingleLine(!multiline);
                if (multiline) {
                    edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                    edit.setMinLines(4);
                    edit.setGravity(Gravity.TOP | Gravity.START);
                } else if (numeric) {
                    edit.setInputType(InputType.TYPE_CLASS_NUMBER);
                } else if (password) {
                    edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                } else {
                    edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                }
                edit.setBackground(Ui.round(Theme.fieldBg(act), Ui.dp(act, 12)));
                edit.setPadding(Ui.dp(act, 14), Ui.dp(act, multiline ? 12 : 0), Ui.dp(act, 14), Ui.dp(act, multiline ? 12 : 0));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, multiline ? ViewGroup.LayoutParams.WRAP_CONTENT : Ui.dp(act, 48));
                lp.topMargin = Ui.dp(act, 6);
                lp.bottomMargin = Ui.dp(act, 4);
                panel.addView(edit, lp);
            }

            // buttons
            boolean hasButtons = positiveText != null || negativeText != null || neutralText != null || (!sheet && !hidePositive);
            if (hasButtons) {
                LinearLayout btns = new LinearLayout(act);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                btns.setPadding(sheet ? Ui.dp(act, 12) : 0, Ui.dp(act, sheet ? 4 : 8), sheet ? Ui.dp(act, 12) : 0, sheet ? Ui.dp(act, 4) : 0);
                if (neutralText != null) {
                    btns.addView(button(act, neutralText, false, v -> {
                        dismiss();
                        if (onNeutral != null) onNeutral.run();
                    }));
                }
                if (negativeText != null) {
                    btns.addView(button(act, negativeText, false, v -> {
                        dismiss();
                        if (onNegative != null) onNegative.run();
                    }));
                }
                if (!hidePositive) {
                    String pt = positiveText != null ? positiveText : (onInput != null || items != null || checks != null ? "OK" : "Close");
                    btns.addView(button(act, pt, true, v -> {
                        String text = editRef[0] != null ? editRef[0].getText().toString() : null;
                        dismiss();
                        if (onInput != null) onInput.accept(text);
                        else if (onChecks != null) {
                            int mask = 0;
                            for (int i = 0; i < checks.length; i++) if (checks[i]) mask |= (1 << i);
                            onChecks.accept(mask);
                        } else if (onPositive != null) onPositive.run();
                    }));
                }
                panel.addView(btns);
            }

            FrameLayout root = new FrameLayout(act);
            if (sheet) {
                root.setPadding(0, 0, 0, 0);
                FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
                root.addView(panel, plp);
            } else {
                int side = Ui.dp(act, 24);
                root.setPadding(side, 0, side, 0);
                FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                root.addView(panel, plp);
            }

            d.setContentView(root);
            Window w = d.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                if (sheet) {
                    w.setGravity(Gravity.BOTTOM);
                    w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    w.setWindowAnimations(R.style.Anim_Jump_Sheet);
                } else {
                    w.setGravity(Gravity.CENTER);
                    int maxW = Math.min(Ui.screenWidth(act) - Ui.dp(act, 40), Ui.dp(act, 360));
                    w.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
                    w.setWindowAnimations(R.style.Anim_Jump_Dialog);
                }
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.dimAmount = sheet ? 0.35f : 0.22f;
                w.setAttributes(lp);
            }
            d.setCanceledOnTouchOutside(cancelable);
            d.setCancelable(cancelable);
            d.show();
            if (sheet && w != null) {
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            if (editRef[0] != null) {
                editRef[0].requestFocus();
                if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            return this;
        }

        private boolean isSheetLike() {
            return sheet;
        }

        private void paintRadio(ImageView iv, boolean on) {
            if (on) {
                iv.setImageDrawable(new RadioDrawable(Theme.accent(act), true));
            } else {
                iv.setImageDrawable(new RadioDrawable(Theme.hint(act), false));
            }
        }

        private void paintCheck(ImageView iv, boolean on) {
            if (on) {
                iv.setImageDrawable(new CheckDrawable(Theme.accent(act), true));
            } else {
                iv.setImageDrawable(new CheckDrawable(Theme.hint(act), false));
            }
        }
    }

    private static TextView button(Activity act, String text, boolean primary, View.OnClickListener l) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setTextColor(primary ? Theme.accent(act) : Theme.subText(act));
        tv.setGravity(Gravity.CENTER);
        tv.setMinWidth(Ui.dp(act, 64));
        tv.setPadding(Ui.dp(act, 14), Ui.dp(act, 10), Ui.dp(act, 14), Ui.dp(act, 10));
        tv.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 10)));
        tv.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(act, 2);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static D build(Activity a) {
        return new D(a);
    }

    public static void alert(Activity a, String title, String message) {
        build(a).title(title).message(message).positive("OK", null).show();
    }

    public static void confirm(Activity a, String title, String message, String okText, Runnable ok) {
        build(a).title(title).message(message).negative("Cancel", null).positive(okText, ok).show();
    }

    // ---- custom small drawables ---------------------------------------------------------
    public static final class RadioDrawable extends android.graphics.drawable.Drawable {
        private final int color;
        private final boolean on;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        public RadioDrawable(int color, boolean on) {
            this.color = color;
            this.on = on;
        }

        @Override
        public void draw(android.graphics.Canvas c) {
            float w = getBounds().width();
            float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
            float r = w * 0.42f;
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.08f);
            p.setColor(color);
            c.drawCircle(cx, cy, r - p.getStrokeWidth() / 2, p);
            if (on) {
                p.setStyle(android.graphics.Paint.Style.FILL);
                c.drawCircle(cx, cy, r * 0.52f, p);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    public static final class CheckDrawable extends android.graphics.drawable.Drawable {
        private final int color;
        private final boolean on;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

        public CheckDrawable(int color, boolean on) {
            this.color = color;
            this.on = on;
        }

        @Override
        public void draw(android.graphics.Canvas c) {
            float w = getBounds().width();
            float l = getBounds().left, t = getBounds().top;
            float r = w * 0.14f;
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.075f);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            p.setColor(color);
            c.drawRoundRect(new android.graphics.RectF(l + w * 0.08f, t + w * 0.08f, l + w * 0.92f, t + w * 0.92f), r, r, p);
            if (on) {
                p.setStrokeWidth(w * 0.11f);
                android.graphics.Path path = new android.graphics.Path();
                path.moveTo(l + w * 0.26f, t + w * 0.52f);
                path.lineTo(l + w * 0.44f, t + w * 0.70f);
                path.lineTo(l + w * 0.76f, t + w * 0.32f);
                c.drawPath(path, p);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
}
