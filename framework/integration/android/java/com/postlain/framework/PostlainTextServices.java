package com.postlain.framework;

import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.text.BidiFormatter;
import android.text.TextPaint;
import android.text.TextUtils;
import android.icu.text.BreakIterator;
import android.icu.text.PluralRules;
import android.icu.util.ULocale;
import android.content.res.Resources;

import java.util.Locale;

/**
 * Native Android system Unicode/text fallback. These methods execute
 * actual platform shaping/selection only when used by a real Android UI host.
 * No fake all-platform Unicode support; surface font painting stays with
 * the host and is not magically implemented in C++ Composition.
 */
public final class PostlainTextServices {
    private PostlainTextServices() {}

    public static String directional(String text, String localeTag) {
        if (text == null || localeTag == null) return null;
        Locale locale = Locale.forLanguageTag(localeTag);
        BidiFormatter formatter = BidiFormatter.getInstance(
            TextUtils.getLayoutDirectionFromLocale(locale) == 1);
        return formatter.unicodeWrap(text);
    }
    public static String pluralCategory(double quantity, String localeTag) {
        if (localeTag == null || Build.VERSION.SDK_INT < 24) return null;
        ULocale locale = ULocale.forLanguageTag(localeTag);
        return PluralRules.forLocale(locale).select(quantity);
    }
    public static float measureShapedRun(String text, String localeTag,
                                         float textSizePx, boolean rtl) {
        if (text == null || localeTag == null ||
            !(textSizePx > 0f) || !Float.isFinite(textSizePx)) return Float.NaN;
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(textSizePx);
        return paint.getRunAdvance(text, 0, text.length(), 0, text.length(),
                                   rtl, text.length());
    }
    public static int[] clusterBoundaries(String text, String localeTag) {
        if (text == null || localeTag == null || Build.VERSION.SDK_INT < 24)
            return new int[0];
        BreakIterator iterator = BreakIterator.getCharacterInstance(
            ULocale.forLanguageTag(localeTag));
        iterator.setText(text);
        java.util.ArrayList<Integer> boundaries = new java.util.ArrayList<>();
        for (int index = iterator.first(); index != BreakIterator.DONE;
             index = iterator.next()) boundaries.add(index);
        int[] output = new int[boundaries.size()];
        for (int i = 0; i < output.length; ++i) output[i] = boundaries.get(i);
        return output;
    }
}
