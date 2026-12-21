package dev.alge.jump;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Modal tab list shown inside the page area (between the top and bottom chrome rows), matching
 * the reference: rounded top corners, translucent panel colour, 48dp rows with 22dp icons,
 * a centred "+" row, a 12% page scrim and a short 60dp fade/slide animation that is clipped to
 * the page area instead of sliding across the bottom toolbar.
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
    private final MaxScroll scroll;
    private final LinearLayout list;
    private final LinearLayout plusRow;
    private int topInset;
    private int bottomInset;
    private boolean showing;

    public TabPanel(Activity act, FrameLayout host, int bottomOffsetPx, Listener listener) {
        this.act = act;
        this.listener = listener;
        root = new FrameLayout(act);
        root.setClipChildren(true);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        root.setLayoutParams(rlp);
        root.setVisibility(View.GONE);

        dim = new View(act);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        root.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dim.setOnClickListener(v -> dismiss());

        panel = new LinearLayout(act);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setPadding(0, Ui.dp(act, 8), 0, Ui.dp(act, 8));

        scroll = new MaxScroll(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        plusRow = new LinearLayout(act);
        plusRow.setOrientation(LinearLayout.HORIZONTAL);
        plusRow.setGravity(Gravity.CENTER);
        plusRow.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
        ImageView plus = new ImageView(act);
        plus.setImageDrawable(Icons.get(act, Icons.PLUS, Theme.icon(act), 24));
        plus.setScaleType(ImageView.ScaleType.CENTER);
        plus.setContentDescription("New tab");
        plusRow.addView(plus, new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24)));
        plusRow.setOnClickListener(v -> listener.onNewTab());
        panel.addView(plusRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48)));

        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        host.addView(root);
    }

    public View view() {
        return root;
    }

    public boolean isShowing() {
        return showing;
    }

    /** Constrains the panel and its scrim to the page area between the top and bottom chrome. */
    public void setInsets(int topPx, int bottomPx) {
        topInset = Math.max(0, topPx);
        bottomInset = Math.max(0, bottomPx);
        ViewGroup.LayoutParams raw = root.getLayoutParams();
        if (raw instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) raw;
            if (lp.topMargin != topInset || lp.bottomMargin != bottomInset) {
                lp.topMargin = topInset;
                lp.bottomMargin = bottomInset;
                root.setLayoutParams(lp);
            }
        }
        updateScrollLimit();
    }

    /** Kept for API compatibility: the page-area margin now handles the bottom chrome offset. */
    public void setBottomOffset(int px) {
        updateScrollLimit();
    }

    /** Kept for API compatibility: the whole overlay now lives in the page area. */
    public void setDimInsets(int topPx, int bottomPx) {
        if (topInset != topPx || bottomInset != bottomPx) setInsets(topPx, bottomPx);
    }

    private void updateScrollLimit() {
        int h = root.getHeight();
        if (h <= 0) h = Ui.screenHeight(act) - topInset - bottomInset;
        scroll.maxHeight = Math.max(0, h - Ui.dp(act, 80));
    }

    private GradientDrawable panelBackground() {
        GradientDrawable bg = new GradientDrawable();
        int color = Theme.alpha(Theme.bg(act), Theme.isNight(act) ? 0.80f : 0.92f);
        bg.setColor(color);
        float r = Ui.dp(act, 24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        return bg;
    }

    public void dismiss() {
        if (!showing) return;
        showing = false;
        int dist = Ui.dp(act, 60);
        PathInterpolator interp = new PathInterpolator(0.2f, 0f, 0f, 1f);
        dim.animate().alpha(0f).setDuration(180).start();
        panel.animate().alpha(0f).translationY(dist).setDuration(160).setInterpolator(interp)
                .withEndAction(() -> {
                    if (!showing) {
                        root.setVisibility(View.GONE);
                        panel.setTranslationY(0);
                    }
                }).start();
        listener.onDismiss();
    }

    /** Shows the panel with the reference fade + 60dp rise inside the page area. */
    public void show(List<BrowserTab> tabs, int current) {
        ensureTheme();
        build(tabs, current);
        updateScrollLimit();
        boolean wasShowing = showing;
        showing = true;
        root.setVisibility(View.VISIBLE);
        if (!wasShowing) {
            int dist = Ui.dp(act, 60);
            PathInterpolator interp = new PathInterpolator(0.2f, 0f, 0f, 1f);
            dim.setAlpha(0f);
            dim.animate().alpha(0.12f).setDuration(180).start();
            panel.setAlpha(0f);
            panel.setTranslationY(dist);
            panel.animate().alpha(1f).translationY(0f).setDuration(160).setInterpolator(interp).start();
        }
    }

    public void hide() {
        if (!showing) return;
        showing = false;
        root.setVisibility(View.GONE);
        panel.setTranslationY(0f);
        panel.setAlpha(1f);
        dim.setAlpha(0f);
    }

    private void ensureTheme() {
        panel.setBackground(panelBackground());
        plusRow.setBackground(Ui.rippleRect(act, Theme.ripple(act)));
        if (plusRow.getChildCount() > 0 && plusRow.getChildAt(0) instanceof ImageView) {
            ((ImageView) plusRow.getChildAt(0)).setImageDrawable(Icons.get(act, Icons.PLUS, Theme.icon(act), 24));
        }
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
            icon.setImageDrawable(Icons.get(act, iconId, Theme.icon(act), 22));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(act, 22), Ui.dp(act, 22), Gravity.CENTER);
            iconBox.addView(icon, ilp);
            row.addView(iconBox);

            TextView title = new TextView(act);
            String label = t.title == null || t.title.isEmpty() ? Urls.displayUrl(t.url) : t.title;
            title.setText(label);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setTextColor(active ? Theme.accent(act) : Theme.text(act));
            title.setTypeface(Typeface.DEFAULT, active ? Typeface.BOLD : Typeface.NORMAL);
            title.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            tlp.leftMargin = 0;
            tlp.rightMargin = Ui.dp(act, 6);
            row.addView(title, tlp);

            ImageView close = new ImageView(act);
            close.setImageDrawable(Icons.get(act, Icons.CLOSE, Theme.icon(act), 22));
            close.setPadding(Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13));
            close.setScaleType(ImageView.ScaleType.FIT_CENTER);
            close.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 24)));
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
        if (tabs.isEmpty()) {
            // keep the panel at its minimum height
            View spacer = new View(act);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
            list.addView(spacer);
        }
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
