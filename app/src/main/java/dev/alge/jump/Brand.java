package dev.alge.jump;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;
import android.view.View;

/** Shared Alge.dev branding: Fraunces Semibold wordmark and accent colour. */
final class Brand {
    private Brand() {
    }

    private static Bitmap sMark;

    /**
     * The 432px launcher mark loaded without density bucket downscaling, so the View can
     * downscale it cleanly instead of stretching a pre-shrunk bitmap.
     */
    static Bitmap mark(Context c) {
        if (sMark != null) return sMark;
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inScaled = false;
            sMark = BitmapFactory.decodeResource(
                    c.getApplicationContext().getResources(),
                    R.drawable.ic_launcher_foreground, opts);
        } catch (Throwable ignored) {
        }
        return sMark;
    }

    static Typeface fraunces(Context c) {
        try {
            return c.getResources().getFont(R.font.fraunces_semibold);
        } catch (Throwable ignored) {
            return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
    }

    static CharSequence fromAlge(Context c) {
        return fromAlge(c, null);
    }

    /**
     * "From Alge.dev" with a regular muted "From" and accent Fraunces "Alge.dev".
     * When [onAlgeClick] is non-null only the "Alge.dev" part is clickable.
     */
    static CharSequence fromAlge(Context c, Runnable onAlgeClick) {
        SpannableStringBuilder credit = new SpannableStringBuilder("From Alge.dev");
        credit.setSpan(new ForegroundColorSpan(Theme.subText(c)),
                0, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        credit.setSpan(new ForegroundColorSpan(Theme.algeAccent(c)),
                5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        credit.setSpan(new FontSpan(fraunces(c)),
                5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (onAlgeClick != null) {
            credit.setSpan(new ClickableSpan() {
                @Override
                public void onClick(View widget) {
                    onAlgeClick.run();
                }

                @Override
                public void updateDrawState(TextPaint ds) {
                    // Colour comes from the ForegroundColorSpan above; keep it underline-free.
                }
            }, 5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return credit;
    }

    private static final class FontSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        FontSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateDrawState(TextPaint tp) {
            tp.setTypeface(typeface);
        }

        @Override
        public void updateMeasureState(TextPaint p) {
            p.setTypeface(typeface);
        }
    }
}
