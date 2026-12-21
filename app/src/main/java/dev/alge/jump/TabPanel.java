package dev.alge.jump;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Tab list panel that slides up above the bottom toolbar: rows of 48dp with icon, title, close
 * button, the active tab highlighted in the accent colour and a "+" row at the bottom.
 */
public final class TabPanel {
    public interface Listener {
        void onSelect(int index);

        void onClose(int index);

        void onNewTab();

        void onDismiss();

        void onLongPress(int index);
    }

    private final Activity act;
    private final Listener listener;
    private final FrameLayout root;
    private final View dim;
    private final LinearLayout panel;
    private final ScrollView scroll;
    private final LinearLayout list;
    private final int bottomOffset;
    private boolean showing;
    private boolean persistent;

    public TabPanel(Activity act, FrameLayout host, int bottomOffsetPx, Listener listener) {
        this.act = act;
        this.listener = listener;
        this.bottomOffset = bottomOffsetPx;
        root = new FrameLayout(act);
        root.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setVisibility(View.GONE);

        dim = new View(act);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        root.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dim.setOnClickListener(v -> {
            if (!persistent) dismiss();
        });

        panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.panel(act));
        float r = Ui.dp(act, 24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        panel.setBackground(bg);
        panel.setElevation(Ui.dp(act, 12));
        panel.setClickable(true);
        panel.setPadding(0, Ui.dp(act, 6), 0, Ui.dp(act, 4));

        scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.bottomMargin = bottomOffset + Ui.dp(act, 8);
        lp.leftMargin = Ui.dp(act, 0);
        lp.rightMargin = Ui.dp(act, 0);
        root.addView(panel, lp);
        host.addView(root);
    }

    public View view() {
        return root;
    }

    public boolean isShowing() {
        return showing;
    }

    public void dismiss() {
        if (!showing || persistent) return;
        showing = false;
        int h = panel.getHeight();
        if (h == 0) h = Ui.dp(act, 160);
        root.animate().alpha(0f).setDuration(160).start();
        panel.animate().translationY(h).setDuration(180).setInterpolator(new android.view.animation.AccelerateInterpolator(1.3f))
                .withEndAction(() -> {
                    if (!showing) root.setVisibility(View.GONE);
                }).start();
        listener.onDismiss();
    }

    /** Shows the panel with a dim layer and slide-up animation. */
    public void show(List<BrowserTab> tabs, int current, boolean persistent) {
        this.persistent = persistent;
        build(tabs, current);
        boolean wasShowing = showing;
        showing = true;
        if (persistent) {
            root.setVisibility(View.VISIBLE);
            root.setAlpha(1f);
            dim.setVisibility(View.GONE);
            panel.setTranslationY(0);
            return;
        }
        dim.setVisibility(View.VISIBLE);
        root.setVisibility(View.VISIBLE);
        if (!wasShowing || root.getAlpha() < 0.5f) {
            root.setAlpha(0f);
            panel.post(() -> {
                int h = panel.getHeight();
                if (h == 0) h = Ui.dp(act, 160);
                root.animate().alpha(1f).setDuration(200).start();
                panel.setTranslationY(h);
                panel.animate().translationY(0f).setDuration(200).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            });
        }
    }

    public void hidePersistent() {
        if (!persistent) return;
        persistent = false;
        showing = false;
        root.setVisibility(View.GONE);
    }

    private void build(List<BrowserTab> tabs, int current) {
        list.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            BrowserTab t = tabs.get(i);
            boolean active = i == current;
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48)));
            row.setBackground(Ui.rippleRect(act, Theme.ripple(act)));

            FrameLayout iconBox = new FrameLayout(act);
            iconBox.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));
            ImageView icon = new ImageView(act);
            int iconId = t.incognito ? Icons.INCOGNITO : Icons.GLOBE;
            int tint = active ? Theme.accent(act) : Theme.icon(act);
            icon.setImageDrawable(Icons.get(act, iconId, tint, 24));
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24), Gravity.CENTER);
            // the screenshot shows the icon at the very left: 48dp box with 24dp icon centred inside
            iconBox.addView(icon, ilp);
            row.addView(iconBox);

            TextView title = new TextView(act);
            String label = t.title == null || t.title.isEmpty() ? Urls.displayUrl(t.url) : t.title;
            title.setText(label);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setTextColor(active ? Theme.accent(act) : Theme.text(act));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Ui.dp(act, 6);
            tlp.rightMargin = Ui.dp(act, 6);
            row.addView(title, tlp);

            ImageView close = new ImageView(act);
            close.setImageDrawable(Icons.get(act, Icons.CLOSE, Theme.icon(act), 20));
            close.setScaleType(ImageView.ScaleType.CENTER);
            close.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
            close.setOnClickListener(v -> listener.onClose(idx));
            row.addView(close, new LinearLayout.LayoutParams(Ui.dp(act, 48), Ui.dp(act, 48)));

            row.setOnClickListener(v -> listener.onSelect(idx));
            row.setOnLongClickListener(v -> {
                listener.onLongPress(idx);
                return true;
            });
            list.addView(row);
        }
        // "+" row
        LinearLayout plusRow = new LinearLayout(act);
        plusRow.setOrientation(LinearLayout.HORIZONTAL);
        plusRow.setGravity(Gravity.CENTER);
        plusRow.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48)));
        plusRow.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
        ImageView plus = new ImageView(act);
        plus.setImageDrawable(Icons.get(act, Icons.PLUS, Theme.icon(act), 24));
        plusRow.addView(plus, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
        plusRow.setOnClickListener(v -> listener.onNewTab());
        list.addView(plusRow);
    }
}
