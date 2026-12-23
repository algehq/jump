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
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.List;

/**
 * Main menu: a bottom sheet with a paged 5x2 grid (10 actions per page), page dots and the
 * exit / collapse buttons in the bottom row. Swipe left/right to change page.
 */
public final class MenuSheet {
    public interface Listener {
        void onAction(int id);

        void onExit();

        void onDismiss();
    }

    private final Activity act;
    private final Listener listener;
    private final FrameLayout root;
    private final View dim;
    private final LinearLayout sheet;
    private final ViewPager2 pager;
    private final LinearLayout dots;
    private final List<Integer> ids = new ArrayList<>();
    private final MenuActions.State state;
    private boolean showing;
    private int padTop;
    private int bottomInset = -1;

    public MenuSheet(Activity act, FrameLayout host, MenuActions.State state, Listener listener) {
        this.act = act;
        this.state = state;
        this.listener = listener;
        root = new FrameLayout(act);
        root.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setVisibility(View.GONE);

        dim = new View(act);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        root.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        dim.setOnClickListener(v -> dismiss());

        sheet = new LinearLayout(act);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Theme.panel(act));
        float r = Ui.dp(act, 24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setClickable(true);

        padTop = Ui.dp(act, 10);
        sheet.setPadding(0, padTop, 0, 0);

        pager = new ViewPager2(act);
        pager.setOrientation(ViewPager2.ORIENTATION_HORIZONTAL);
        pager.setOffscreenPageLimit(1);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 170));
        sheet.addView(pager, plp);

        dots = new LinearLayout(act);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 26));
        dlp.topMargin = Ui.dp(act, 6);
        sheet.addView(dots, dlp);

        LinearLayout bottom = new LinearLayout(act);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(act, 48)));
        // 3 spacers + exit + collapse => columns 4 and 5 of a 5-column row
        for (int i = 0; i < 3; i++) {
            View sp = new View(act);
            bottom.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        }
        ImageView exit = new ImageView(act);
        exit.setImageDrawable(Icons.get(act, Icons.POWER, Theme.icon(act), 22));
        exit.setPadding(Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13));
        exit.setScaleType(ImageView.ScaleType.FIT_CENTER);
        exit.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 24)));
        exit.setContentDescription("Exit");
        exit.setOnClickListener(v -> {
            dismiss();
            listener.onExit();
        });
        bottom.addView(exit, new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1f));
        ImageView collapse = new ImageView(act);
        collapse.setImageDrawable(Icons.get(act, Icons.CHEVRON_DOWN, Theme.icon(act), 22));
        collapse.setPadding(Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13), Ui.dp(act, 13));
        collapse.setScaleType(ImageView.ScaleType.FIT_CENTER);
        collapse.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 24)));
        collapse.setContentDescription("Collapse");
        collapse.setOnClickListener(v -> dismiss());
        bottom.addView(collapse, new LinearLayout.LayoutParams(0, Ui.dp(act, 48), 1f));
        sheet.addView(bottom);

        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(sheet, slp);
        host.addView(root);

        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateDots(position);
            }
        });
    }

    public boolean isShowing() {
        return showing;
    }

    public View view() {
        return root;
    }

    /** Keeps the sheet's bottom row above a 3-button navigation bar. */
    public void setBottomInset(int px) {
        if (sheet == null) return;
        if (bottomInset == px) return;
        bottomInset = px;
        sheet.setPadding(0, padTop, 0, Math.max(0, px));
    }

    public void show() {
        if (showing) return;
        showing = true;
        Prefs p = Prefs.get(act);
        List<Integer> hidden = p.hiddenMenus();
        ids.clear();
        for (int id : p.displayedMenus()) {
            if (!hidden.contains(id) && MenuActions.isAvailable(id)) ids.add(id);
        }
        int pages = Math.max(1, (ids.size() + 9) / 10);
        pager.setAdapter(new PagesAdapter());
        pager.setCurrentItem(0, false);
        buildDots(pages);
        updateDots(0);
        // Position the sheet fully below the screen before it becomes visible so the first
        // drawn frame can never flash at its final position.
        root.animate().cancel();
        dim.animate().cancel();
        sheet.animate().cancel();
        final int startHeight = sheet.getHeight() > 0 ? sheet.getHeight() : Ui.screenHeight(act);
        sheet.setTranslationY(startHeight);
        root.setVisibility(View.VISIBLE);
        root.setAlpha(1f);
        dim.setAlpha(0f);
        dim.animate().alpha(0.2f).setDuration(200).start();
        sheet.post(() -> {
            if (!showing) return;
            int h = sheet.getHeight();
            if (h <= 0) h = startHeight;
            sheet.setTranslationY(h);
            sheet.animate().translationY(0f).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        });
    }

    public void dismiss() {
        if (!showing) return;
        showing = false;
        sheet.animate().cancel();
        dim.animate().cancel();
        int h = sheet.getHeight();
        if (h <= 0) h = Ui.screenHeight(act);
        final int slideHeight = h;
        dim.animate().alpha(0f).setDuration(180).start();
        sheet.animate().translationY(slideHeight).setDuration(180).setInterpolator(new android.view.animation.AccelerateInterpolator(1.4f))
                .withEndAction(() -> {
                    if (!showing) {
                        root.setVisibility(View.GONE);
                        sheet.setTranslationY(slideHeight);
                    }
                }).start();
        listener.onDismiss();
    }

    private void buildDots(int pages) {
        dots.removeAllViews();
        for (int i = 0; i < pages; i++) {
            View d = new View(act);
            int size = Ui.dp(act, 6);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(Ui.dp(act, 4), 0, Ui.dp(act, 4), 0);
            d.setLayoutParams(lp);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(Theme.isNight(act) ? 0xFF4A4A4A : 0xFFC9C9C9);
            d.setBackground(g);
            dots.addView(d);
        }
    }

    private void updateDots(int selected) {
        for (int i = 0; i < dots.getChildCount(); i++) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == selected ? Theme.icon(act) : (Theme.isNight(act) ? 0xFF4A4A4A : 0xFFC9C9C9));
            dots.getChildAt(i).setBackground(g);
        }
    }

    private final class PagesAdapter extends RecyclerView.Adapter<PageHolder> {
        @NonNull
        @Override
        public PageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            GridLayout grid = new GridLayout(act);
            grid.setColumnCount(5);
            grid.setRowCount(2);
            grid.setPadding(Ui.dp(act, 4), 0, Ui.dp(act, 4), 0);
            grid.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return new PageHolder(grid);
        }

        @Override
        public void onBindViewHolder(@NonNull PageHolder holder, int position) {
            GridLayout grid = holder.grid;
            grid.removeAllViews();
            int cellH = Ui.dp(act, 85);
            int w = act.getResources().getDisplayMetrics().widthPixels - Ui.dp(act, 8);
            int cellW = w / 5;
            for (int i = 0; i < 10; i++) {
                final int idx = position * 10 + i;
                LinearLayout cell = new LinearLayout(act);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                cell.setPadding(Ui.dp(act, 2), Ui.dp(act, 21), Ui.dp(act, 2), 0);
                cell.setBackground(Ui.rippleRound(act, Theme.ripple(act), Ui.dp(act, 14)));
                cell.setClickable(true);
                cell.setFocusable(true);
                GridLayout.LayoutParams glp = new GridLayout.LayoutParams(GridLayout.spec(i / 5, 1f), GridLayout.spec(i % 5, 1f));
                glp.width = 0;
                glp.height = cellH;
                glp.columnSpec = GridLayout.spec(i % 5, 1f);
                glp.rowSpec = GridLayout.spec(i / 5, 1f);
                cell.setLayoutParams(glp);
                if (idx < ids.size()) {
                    int id = ids.get(idx);
                    MenuActions.Item item = MenuActions.item(act, id, state);
                    ImageView iv = new ImageView(act);
                    iv.setImageDrawable(Icons.get(act, item.icon, Theme.icon(act), 24));
                    iv.setScaleType(ImageView.ScaleType.CENTER);
                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(act, 24), Ui.dp(act, 24));
                    ilp.topMargin = 0;
                    cell.addView(iv, ilp);
                    TextView tv = new TextView(act);
                    tv.setText(item.label);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    tv.setTextColor(Theme.text(act));
                    tv.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                    tv.setMaxLines(2);
                    tv.setEllipsize(TextUtils.TruncateAt.END);
                    tv.setLineSpacing(0, 1.08f);
                    tv.setIncludeFontPadding(false);
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    tlp.topMargin = Ui.dp(act, 10);
                    tlp.leftMargin = Ui.dp(act, 2);
                    tlp.rightMargin = Ui.dp(act, 2);
                    cell.addView(tv, tlp);
                    cell.setOnClickListener(v -> {
                        dismiss();
                        listener.onAction(id);
                    });
                }
                grid.addView(cell);
            }
        }

        @Override
        public int getItemCount() {
            return Math.max(1, (ids.size() + 9) / 10);
        }
    }

    private static final class PageHolder extends RecyclerView.ViewHolder {
        final GridLayout grid;

        PageHolder(GridLayout g) {
            super(g);
            grid = g;
        }
    }
}
