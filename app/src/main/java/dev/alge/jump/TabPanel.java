package dev.alge.jump;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Tab list panel that slides up above the bottom toolbar, matching the reference layout:
 * flat background (no card, corners or shadow), 48dp rows with globe icon, title, close
 * button, active tab tinted with the accent colour, and a centred "+" row at the bottom.
 * Tapping outside (the scrim) or the tab button again dismisses it.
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
    private int bottomOffset;
    private boolean showing;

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
        dim.setOnClickListener(v -> dismiss());

        panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(Theme.bg(act));
        panel.setClickable(true);
        panel.setPadding(0, 0, 0, Ui.dp(act, 8));

        scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.bottomMargin = bottomOffset;
        lp.leftMargin = 0;
        lp.rightMargin = 0;
        root.addView(panel, lp);
        host.addView(root);
    }

    public View view() {
        return root;
    }

    public boolean isShowing() {
        return showing;
    }

    /** Keeps the scrim inside the page area so the toolbars stay undimmed and clickable. */
    public void setDimInsets(int topPx, int bottomPx) {
        ViewGroup.LayoutParams raw = dim.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            if (lp.topMargin != topPx || lp.bottomMargin != bottomPx) {
                lp.topMargin = topPx;
                lp.bottomMargin = bottomPx;
                dim.setLayoutParams(lp);
            }
        }
    }

    /** Aligns the panel just above the bottom chrome row(s). */
    public void setBottomOffset(int px) {
        bottomOffset = Math.max(0, px);
        ViewGroup.LayoutParams raw = panel.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            if (lp.bottomMargin != bottomOffset) {
                lp.bottomMargin = bottomOffset;
                panel.setLayoutParams(lp);
            }
        }
    }

    public void dismiss() {
        if (!showing) return;
        showing = false;
        int h = panel.getHeight();
        if (h == 0) h = Ui.dp(act, 160);
        dim.animate().alpha(0f).setDuration(160).start();
        panel.animate().translationY(h).setDuration(180).setInterpolator(new android.view.animation.AccelerateInterpolator(1.3f))
                .withEndAction(() -> {
                    if (!showing) root.setVisibility(View.GONE);
                }).start();
        listener.onDismiss();
    }

    /** Shows the panel with a subtle scrim and slide-up animation. */
    public void show(List<BrowserTab> tabs, int current) {
        panel.setBackgroundColor(Theme.bg(act));
        build(tabs, current);
        boolean wasShowing = showing;
        showing = true;
        root.setVisibility(View.VISIBLE);
        if (!wasShowing) {
            dim.setAlpha(0f);
            dim.animate().alpha(0.12f).setDuration(200).start();
            panel.post(() -> {
                int h = panel.getHeight();
                if (h == 0) h = Ui.dp(act, 160);
                panel.setTranslationY(h);
                panel.animate().translationY(0f).setDuration(200)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            });
        }
    }

    public void hide() {
        if (!showing) return;
        showing = false;
        root.setVisibility(View.GONE);
        panel.setTranslationY(0f);
        dim.setAlpha(0f);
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
            icon.setImageDrawable(Icons.get(act, iconId, Theme.icon(act), 24));
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24), Gravity.CENTER);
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
            tlp.leftMargin = 0;
            tlp.rightMargin = Ui.dp(act, 6);
            row.addView(title, tlp);

            ImageView close = new ImageView(act);
            close.setImageDrawable(Icons.get(act, Icons.CLOSE, Theme.icon(act), 22));
            close.setScaleType(ImageView.ScaleType.CENTER);
            close.setBackground(Ui.rippleCircle(act, Theme.ripple(act)));
            close.setContentDescription("Close " + label);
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
        plus.setContentDescription("New tab");
        plusRow.addView(plus, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
        plusRow.setOnClickListener(v -> listener.onNewTab());
        list.addView(plusRow);
    }
}
