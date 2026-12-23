package dev.alge.jump;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Small animated pill switch (40x22dp) used in settings rows. */
public final class SwitchView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean neutral;
    private boolean checked;
    private float anim = 0f;

    public SwitchView(Context c) {
        this(c, false);
    }

    /** Neutral variant uses the foreground colour for the on track (shadcn-style switch). */
    public SwitchView(Context c, boolean neutral) {
        super(c);
        this.neutral = neutral;
        setLayoutParams(new android.widget.LinearLayout.LayoutParams(Ui.dp(c, 40), Ui.dp(c, 22)));
    }

    public void setChecked(boolean c, boolean animate) {
        checked = c;
        if (!animate) {
            anim = c ? 1f : 0f;
            invalidate();
        } else {
            animate().setDuration(160).setUpdateListener(a -> {
                anim = a.getAnimatedFraction() * (checked ? 1 : -1) + (checked ? 0 : 1);
                invalidate();
            }).start();
            // simpler deterministic approach below
            anim = c ? 1f : 0f;
            invalidate();
        }
    }

    public void snap(boolean c) {
        checked = c;
        anim = c ? 1f : 0f;
        invalidate();
    }

    public void animateTo(boolean c) {
        checked = c;
        float from = anim, to = c ? 1f : 0f;
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(from, to);
        va.setDuration(160);
        va.addUpdateListener(a -> {
            anim = (float) a.getAnimatedValue();
            invalidate();
        });
        va.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float r = h / 2f;
        boolean night = Theme.isNight(getContext());
        int offColor = neutral
                ? (night ? 0xFF3F3F46 : 0xFFD4D4D8)
                : (night ? 0xFF4A4A4C : 0xFFC9C9C9);
        int onColor = neutral ? Theme.text(getContext()) : Theme.accent(getContext());
        int track = Ui.blend(offColor, onColor, anim);
        p.setStyle(Paint.Style.FILL);
        p.setColor(track);
        c.drawRoundRect(0, 0, w, h, r, r, p);
        float pad = h * 0.12f;
        float dr = r - pad;
        float cx = pad + dr + (w - 2 * (pad + dr)) * anim;
        int thumb = 0xFFFFFFFF;
        if (neutral && night) thumb = Ui.blend(0xFFFFFFFF, Theme.bg(getContext()), anim);
        p.setColor(thumb);
        c.drawCircle(cx, h / 2f, dr, p);
    }
}
