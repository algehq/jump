package dev.alge.jump;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.ViewPropertyAnimator;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

/**
 * Dialogs and bottom sheets. Styling follows the reference dialog library: 24dp rounded
 * panel, 16sp bold title, 14sp text, 16dp circular toggle indicators (solid accent disc when
 * on, 2dp outline ring when off), accent text buttons and a scrollable body capped at 4/7 of
 * the screen so long lists never get clipped.
 */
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
        private LongConsumer onChecks;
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
        private SheetDialog dialog;
        private LinearLayout rowsView;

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

        public D checks(String[] it, long mask, LongConsumer cb) {
            items = it;
            checks = new boolean[it.length];
            for (int i = 0; i < it.length; i++) checks[i] = (mask & (1L << i)) != 0;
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
            SheetDialog d = new SheetDialog(act);
            dialog = d;
            d.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout panel = new LinearLayout(act);
            panel.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Theme.panel(act));
            float radius = Ui.dp(act, 24);
            if (sheet) bg.setCornerRadii(new float[]{radius, radius, radius, radius, 0, 0, 0, 0});
            else bg.setCornerRadius(radius);
            panel.setBackground(bg);
            panel.setClickable(true);

            if (!sheet) panel.addView(space(act, 12));

            if (!sheet && title != null) {
                TextView t = Ui.text(act, title, 16, Theme.text(act), true);
                t.setPadding(Ui.dp(act, 16), Ui.dp(act, 8), Ui.dp(act, 16), Ui.dp(act, 8));
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = Ui.dp(act, 6);
                panel.addView(t, lp);
            }

            if (sheet && (headerIcon != 0 || title != null)) {
                LinearLayout head = new LinearLayout(act);
                head.setOrientation(LinearLayout.HORIZONTAL);
                head.setGravity(Gravity.CENTER_VERTICAL);
                head.setPadding(Ui.dp(act, 20), Ui.dp(act, 10), Ui.dp(act, 20), Ui.dp(act, 10));
                if (headerIcon != 0) {
                    ImageView iv = new ImageView(act);
                    iv.setImageDrawable(Icons.get(act, headerIcon, Theme.icon(act)));
                    head.addView(iv, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
                    head.addView(spaceH(act, 14));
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
                    s.setPadding(0, Ui.dp(act, 2), 0, 0);
                    texts.addView(s);
                }
                head.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                panel.addView(head);
            }

            // scrollable body: message, list, choices and inputs all live here
            MaxHeightScrollView sc = new MaxHeightScrollView(act);
            sc.setMaxHeight(Math.max(Ui.dp(act, 120), (int) (Ui.screenHeight(act) * 4f / 7f)));
            sc.setVerticalScrollBarEnabled(true);
            sc.setScrollbarFadingEnabled(false);
            sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout mid = new LinearLayout(act);
            mid.setOrientation(LinearLayout.VERTICAL);
            sc.addView(mid, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (message != null) {
                TextView m = Ui.text(act, message, 14, Theme.text(act));
                m.setLineSpacing(Ui.dp(act, 4), 1f);
                m.setTextIsSelectable(true);
                if (sheet) m.setPadding(Ui.dp(act, 20), Ui.dp(act, 4), Ui.dp(act, 20), Ui.dp(act, 10));
                else m.setPadding(Ui.dp(act, 16), Ui.dp(act, 8), Ui.dp(act, 16), Ui.dp(act, 8));
                mid.addView(m, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            // plain rows (sheets / lists)
            if (rows != null) {
                rowsView = new LinearLayout(act);
                rowsView.setOrientation(LinearLayout.VERTICAL);
                populateRows();
                mid.addView(rowsView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            // single-choice items: 16dp circular indicator on the left, accent disc when selected
            if (items != null && checks == null) {
                LinearLayout list = new LinearLayout(act);
                list.setOrientation(LinearLayout.VERTICAL);
                final ImageView[] circles = new ImageView[items.length];
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(act, 16), Ui.dp(act, 12), Ui.dp(act, 16), Ui.dp(act, 12));
                    row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
                    ImageView c = new ImageView(act);
                    circles[i] = c;
                    row.addView(c, new LinearLayout.LayoutParams(Ui.dp(act, 16), Ui.dp(act, 16)));
                    row.addView(spaceH(act, 12));
                    TextView tv = Ui.text(act, items[i], 15, Theme.text(act));
                    row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    row.setOnClickListener(v -> {
                        if (checked >= 0) checked = idx;
                        for (int k = 0; k < circles.length; k++) paintCircle(circles[k], k == checked);
                        if (onItem != null) onItem.accept(idx);
                        if (autoDismiss) dismiss();
                    });
                    list.addView(row);
                }
                for (int k = 0; k < circles.length; k++) paintCircle(circles[k], k == checked);
                mid.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            // multiple-choice items
            if (checks != null) {
                LinearLayout list = new LinearLayout(act);
                list.setOrientation(LinearLayout.VERTICAL);
                final ImageView[] circles = new ImageView[items.length];
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    LinearLayout row = new LinearLayout(act);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(act, 16), Ui.dp(act, 12), Ui.dp(act, 16), Ui.dp(act, 12));
                    row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
                    ImageView c = new ImageView(act);
                    circles[i] = c;
                    row.addView(c, new LinearLayout.LayoutParams(Ui.dp(act, 16), Ui.dp(act, 16)));
                    row.addView(spaceH(act, 12));
                    TextView tv = Ui.text(act, items[i], 15, Theme.text(act));
                    row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    row.setOnClickListener(v -> {
                        checks[idx] = !checks[idx];
                        paintCircle(c, checks[idx]);
                    });
                    list.addView(row);
                }
                for (int k = 0; k < circles.length; k++) paintCircle(circles[k], checks[k]);
                mid.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
                lp.leftMargin = Ui.dp(act, 16);
                lp.rightMargin = Ui.dp(act, 16);
                lp.topMargin = Ui.dp(act, 8);
                lp.bottomMargin = Ui.dp(act, 8);
                mid.addView(edit, lp);
            }

            panel.addView(sc, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // defaults for action buttons
            if (!sheet) {
                if (checks != null) {
                    if (positiveText == null) positiveText = "OK";
                    if (negativeText == null && neutralText == null) negativeText = "Cancel";
                } else if (items != null && onInput == null) {
                    if (positiveText == null && negativeText == null && neutralText == null) hidePositive = true;
                }
            }

            boolean hasButtons = positiveText != null || negativeText != null || neutralText != null || (!sheet && !hidePositive);
            if (hasButtons) {
                panel.addView(space(act, 12));
                LinearLayout btns = new LinearLayout(act);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                if (sheet) btns.setPadding(Ui.dp(act, 8), 0, Ui.dp(act, 8), 0);
                if (neutralText != null) {
                    btns.addView(button(act, neutralText, v -> {
                        dismiss();
                        if (onNeutral != null) onNeutral.run();
                    }));
                }
                if (negativeText != null) {
                    btns.addView(button(act, negativeText, v -> {
                        dismiss();
                        if (onNegative != null) onNegative.run();
                    }));
                }
                if (!hidePositive) {
                    String pt = positiveText != null ? positiveText : "Close";
                    btns.addView(button(act, pt, v -> {
                        String text = editRef[0] != null ? editRef[0].getText().toString() : null;
                        dismiss();
                        if (onInput != null) onInput.accept(text);
                        else if (onChecks != null) {
                            long mask = 0;
                            for (int i = 0; i < checks.length; i++) if (checks[i]) mask |= (1L << i);
                            onChecks.accept(mask);
                        } else if (onPositive != null) onPositive.run();
                    }));
                }
                panel.addView(btns, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            final boolean[] animating = {false};
            final int[] exitAnimationsLeft = {0};
            final SheetDragFrame root = new SheetDragFrame(act);
            final float dimAlpha = sheet ? 0.35f : 0.2f;
            final View scrim = new View(act);
            scrim.setBackgroundColor(Color.BLACK);
            scrim.setAlpha(0f);
            root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            final FrameLayout content = new FrameLayout(act);
            root.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            final Runnable onExitAnimationEnd = () -> {
                if (exitAnimationsLeft[0] <= 0) return;
                if (--exitAnimationsLeft[0] == 0) {
                    scrim.setAlpha(0f);
                    panel.setAlpha(0f);
                    // Let at least one fully transparent frame draw before removing the window.
                    panel.postDelayed(d::finishDismiss, 32L);
                }
            };
            root.setPanel(panel);
            root.setScrollable(sc);
            if (sheet) {
                FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
                content.addView(panel, plp);
            } else {
                int sw = Ui.screenWidth(act), sh = Ui.screenHeight(act);
                int dialogWidth = Math.min(sw, sh) - Ui.dp(act, 72);
                if (sw > sh) dialogWidth = Math.min(dialogWidth, Ui.dp(act, 300));
                dialogWidth = Math.max(dialogWidth, Ui.dp(act, 220));
                FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
                content.addView(panel, plp);
            }
            if (sheet) {
                root.setListener(new SheetDragFrame.Listener() {
                    @Override
                    public boolean canDrag() {
                        return d.isShowing() && !d.isClosing() && !animating[0];
                    }

                    @Override
                    public void onDragStart() {
                        panel.animate().cancel();
                    }

                    @Override
                    public void onDrag(float offsetY) {
                        panel.setTranslationY(offsetY);
                    }

                    @Override
                    public void onDragCancel() {
                        animating[0] = true;
                        panel.animate().translationY(0f).setDuration(180)
                                .setInterpolator(new DecelerateInterpolator())
                                .withEndAction(() -> animating[0] = false).start();
                    }

                    @Override
                    public void onDragComplete() {
                        animating[0] = true;
                        d.beginCustomDismiss();
                        float target = panel.getHeight() + Ui.dp(act, 24);
                        AccelerateInterpolator dragInterp = new AccelerateInterpolator(1.3f);
                        exitAnimationsLeft[0] = 2;
                        scrim.animate().alpha(0f).setDuration(160).setInterpolator(dragInterp)
                                .withEndAction(onExitAnimationEnd).start();
                        panel.animate().translationY(target).setDuration(160)
                                .setInterpolator(dragInterp)
                                .withEndAction(() -> {
                                    animating[0] = false;
                                    onExitAnimationEnd.run();
                                }).start();
                    }
                });
            }
            root.setOnClickListener(v -> {
                if (cancelable && !d.isClosing() && !animating[0]) d.cancel();
            });

            d.setContentView(root);
            Window w = d.getWindow();
            final int windowHeight = Ui.realScreenHeight(act);
            if (w != null) {
                // The window spans the whole display (system bars included) and paints the dim
                // itself instead of using FLAG_DIM_BEHIND: the platform dim layer stops at the
                // bars and also fades the navigation button icons, which would leave them barely
                // visible on the light surface a bottom sheet uses. The scrim and panel animate
                // separately so the dim only fades while the panel keeps its own transition.
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setWindowAnimations(R.style.Anim_Jump_None);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = windowHeight;
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS;
                lp.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
                lp.dimAmount = 0f;
                lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
                w.setAttributes(lp);
                if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
                w.setStatusBarColor(Color.TRANSPARENT);
                w.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
            }
            final boolean isSheet = sheet;
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                int bars = Ui.navBlockInset(insets);
                int ime = Ui.imeBottom(insets);
                if (isSheet) {
                    // Keep the last row above the navigation buttons in 3-button navigation and
                    // leave the usual 8dp breathing room under gesture navigation.
                    int pb = Math.max(bars, Ui.dp(act, 8));
                    if (panel.getPaddingBottom() != pb) {
                        panel.setPadding(panel.getPaddingLeft(), panel.getPaddingTop(),
                                panel.getPaddingRight(), pb);
                    }
                    FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) panel.getLayoutParams();
                    if (plp.bottomMargin != ime) {
                        plp.bottomMargin = ime;
                        panel.setLayoutParams(plp);
                    }
                } else {
                    int pb = bars + ime;
                    if (content.getPaddingBottom() != pb) content.setPadding(0, 0, 0, pb);
                }
                return insets;
            });
            final long enterMs = 220L;
            final long exitMs = 180L;
            final Interpolator enterInterp = AnimationUtils.loadInterpolator(act, android.R.interpolator.decelerate_cubic);
            final Interpolator exitInterp = AnimationUtils.loadInterpolator(act, android.R.interpolator.accelerate_cubic);
            final float shift = windowHeight * (sheet ? 0.06f : 0.02f);
            panel.setAlpha(0f);
            panel.setTranslationY(shift);
            if (!sheet) {
                panel.setScaleX(0.92f);
                panel.setScaleY(0.92f);
            }
            d.setCloseAnimation(() -> {
                panel.animate().cancel();
                scrim.animate().cancel();
                exitAnimationsLeft[0] = 2;
                scrim.animate().alpha(0f).setDuration(exitMs).setInterpolator(exitInterp)
                        .withEndAction(onExitAnimationEnd).start();
                ViewPropertyAnimator out = panel.animate().alpha(0f).translationY(shift)
                        .setDuration(exitMs).setInterpolator(exitInterp);
                if (!sheet) out.scaleX(0.92f).scaleY(0.92f);
                out.withEndAction(onExitAnimationEnd).start();
            });
            d.setCanceledOnTouchOutside(false);
            d.setCancelable(cancelable);
            d.show();
            scrim.animate().alpha(dimAlpha).setDuration(enterMs).setInterpolator(enterInterp).start();
            ViewPropertyAnimator in = panel.animate().alpha(1f).translationY(0f)
                    .setDuration(enterMs).setInterpolator(enterInterp);
            if (!sheet) in.scaleX(1f).scaleY(1f);
            in.start();
            // Bar icon contrast can only be applied once the window is attached.
            if (w != null) Ui.applySystemBarIcons(w, Theme.isNight(act));
            if (editRef[0] != null) {
                editRef[0].requestFocus();
                if (w != null) w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
            }
            return this;
        }

        /** Replaces the sheet's row list in place, keeping the same dialog open. */
        public D updateRows(List<Row> newRows, Consumer<Integer> cb) {
            rows = newRows;
            onRow = cb;
            if (rowsView != null && dialog != null && dialog.isShowing()) populateRows();
            return this;
        }

        private void populateRows() {
            if (rowsView == null || rows == null) return;
            rowsView.removeAllViews();
            for (int i = 0; i < rows.size(); i++) {
                Row r = rows.get(i);
                final int idx = i;
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(Ui.dp(act, 48));
                int padH = sheet ? 20 : 16;
                row.setPadding(Ui.dp(act, padH), Ui.dp(act, 12), Ui.dp(act, padH), Ui.dp(act, 12));
                row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
                if (r.icon != 0) {
                    ImageView iv = new ImageView(act);
                    iv.setImageDrawable(Icons.get(act, r.icon, r.color != 0 ? r.color : Theme.icon(act)));
                    row.addView(iv, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
                    row.addView(spaceH(act, 16));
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
                    ck.setImageDrawable(new CircleCheck(Theme.accent(act), true));
                    row.addView(ck, new LinearLayout.LayoutParams(Ui.dp(act, 16), Ui.dp(act, 16)));
                }
                row.setOnClickListener(v -> {
                    if (onRow != null) onRow.accept(idx);
                    if (autoDismiss) dismiss();
                });
                rowsView.addView(row);
            }
        }

        private void paintCircle(ImageView iv, boolean on) {
            iv.setImageDrawable(new CircleCheck(Theme.accent(act), on));
        }
    }

    private static View space(Activity act, int dp) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, dp)));
        return v;
    }

    private static View spaceH(Activity act, int dp) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, dp), 1));
        return v;
    }

    private static TextView button(Activity act, String text, View.OnClickListener l) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(Theme.accent(act));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setMinWidth(Ui.dp(act, 56));
        tv.setPadding(Ui.dp(act, 16), Ui.dp(act, 16), Ui.dp(act, 16), Ui.dp(act, 16));
        tv.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 24)));
        tv.setOnClickListener(l);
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

    /** ScrollView whose height is capped so long dialog content scrolls instead of clipping. */
    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeight = -1;

        MaxHeightScrollView(Activity act) {
            super(act);
        }

        void setMaxHeight(int px) {
            maxHeight = px;
            requestLayout();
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

    /** 16dp circular indicator: outlined ring when off, solid accent disc when on (reference style). */
    public static final class CircleCheck extends Drawable {
        private final int color;
        private final boolean on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public CircleCheck(int color, boolean on) {
            this.color = color;
            this.on = on;
        }

        @Override
        public void draw(Canvas c) {
            float w = Math.min(getBounds().width(), getBounds().height());
            float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
            if (on) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                c.drawCircle(cx, cy, w / 2f, p);
            } else {
                float stroke = Math.max(2f, w * 0.125f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                p.setColor(0x30808080);
                c.drawCircle(cx, cy, w / 2f - stroke / 2f, p);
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
            return PixelFormat.TRANSLUCENT;
        }
    }

    // Kept for API compatibility with any callers outside this class.
    public static final class RadioDrawable extends Drawable {
        private final int color;
        private final boolean on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        public RadioDrawable(int color, boolean on) {
            this.color = color;
            this.on = on;
        }

        @Override
        public void draw(Canvas c) {
            float w = Math.min(getBounds().width(), getBounds().height());
            float cx = getBounds().exactCenterX(), cy = getBounds().exactCenterY();
            if (on) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(color);
                c.drawCircle(cx, cy, w / 2f, p);
            } else {
                float stroke = Math.max(2f, w * 0.125f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                p.setColor(0x30808080);
                c.drawCircle(cx, cy, w / 2f - stroke / 2f, p);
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
            return PixelFormat.TRANSLUCENT;
        }
    }
    /** Dialog whose close transition is driven by the view tree (panel + separate scrim). */
    private static final class SheetDialog extends Dialog {
        private final Activity owner;
        private Runnable closeAnimation;
        private boolean closing;

        SheetDialog(Activity a) {
            super(a);
            owner = a;
        }

        void setCloseAnimation(Runnable r) {
            closeAnimation = r;
        }

        boolean isClosing() {
            return closing;
        }

        void beginCustomDismiss() {
            closing = true;
            closeAnimation = null;
        }

        void finishDismiss() {
            if (!closing) return;
            closeAnimation = null;
            try {
                super.dismiss();
            } finally {
                closing = false;
            }
        }

        @Override
        public void dismiss() {
            if (!isShowing()) {
                super.dismiss();
                return;
            }
            if (closing) {
                if (owner.isFinishing() || owner.isDestroyed()) finishDismiss();
                return;
            }
            if (closeAnimation == null || owner.isFinishing() || owner.isDestroyed() || !isAttached()) {
                super.dismiss();
                return;
            }
            closing = true;
            closeAnimation.run();
        }

        private boolean isAttached() {
            Window w = getWindow();
            if (w == null) return false;
            View decor = w.peekDecorView();
            return decor != null && decor.isAttachedToWindow();
        }
    }

}
