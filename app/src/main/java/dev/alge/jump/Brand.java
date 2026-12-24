package dev.alge.jump;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ForegroundColorSpan;
import android.text.style.MetricAffectingSpan;

/** Shared Alge.dev branding: Fraunces Semibold wordmark and accent colour. */
final class Brand {
    private Brand() {
    }

    static Typeface fraunces(Context c) {
        try {
            return c.getResources().getFont(R.font.fraunces_semibold);
        } catch (Throwable ignored) {
            return Typeface.create("sans-serif-medium", Typeface.NORMAL);
        }
    }

    /** "From Alge.dev" with a regular muted "From" and accent Fraunces "Alge.dev". */
    static CharSequence fromAlge(Context c) {
        SpannableStringBuilder credit = new SpannableStringBuilder("From Alge.dev");
        credit.setSpan(new ForegroundColorSpan(Theme.subText(c)),
                0, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        credit.setSpan(new ForegroundColorSpan(Theme.algeAccent(c)),
                5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        credit.setSpan(new FontSpan(fraunces(c)),
                5, credit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
