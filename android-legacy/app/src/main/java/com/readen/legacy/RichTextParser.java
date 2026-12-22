package com.readen.legacy;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RichTextParser {

    private static final Pattern HEADING_PATTERN = Pattern.compile("^(#{1,3})\\s+(.+)$");

    private RichTextParser() {}

    public static SpannableStringBuilder parse(String input, String baseFontFamily) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        if (input == null || input.isEmpty()) return sb;

        String titleFamily = "serif".equals(baseFontFamily) ? "sans-serif" : "serif";
        String[] lines = input.split("\n", -1);
        for (int idx = 0; idx < lines.length; idx++) {
            if (idx > 0) sb.append('\n');
            String rawLine = lines[idx];
            String trimmed = rawLine.replaceFirst("^\\s+", "");
            Matcher m = HEADING_PATTERN.matcher(trimmed);
            if (m.matches()) {
                int start = sb.length();
                appendInlineSpans(sb, m.group(2), titleFamily);
                int end = sb.length();
                if (end > start) {
                    sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    sb.setSpan(new TypefaceSpan(titleFamily), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            } else {
                appendInlineSpans(sb, rawLine, titleFamily);
            }
        }
        return sb;
    }

    private static void appendInlineSpans(SpannableStringBuilder sb, String text, String titleFamily) {
        int i = 0;
        int len = text.length();
        while (i < len) {
            if (text.startsWith("**", i)) {
                int end = text.indexOf("**", i + 2);
                if (end > i + 2) {
                    int start = sb.length();
                    appendInlineSpans(sb, text.substring(i + 2, end), titleFamily);
                    int spanEnd = sb.length();
                    if (spanEnd > start) {
                        sb.setSpan(new StyleSpan(Typeface.BOLD), start, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = end + 2;
                    continue;
                }
            }
            if (text.startsWith("__", i)) {
                int end = text.indexOf("__", i + 2);
                if (end > i + 2) {
                    int start = sb.length();
                    appendInlineSpans(sb, text.substring(i + 2, end), titleFamily);
                    int spanEnd = sb.length();
                    if (spanEnd > start) {
                        sb.setSpan(new UnderlineSpan(), start, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = end + 2;
                    continue;
                }
            }
            if (text.charAt(i) == '^') {
                int end = text.indexOf('^', i + 1);
                if (end > i + 1) {
                    int start = sb.length();
                    appendInlineSpans(sb, text.substring(i + 1, end), titleFamily);
                    int spanEnd = sb.length();
                    if (spanEnd > start) {
                        sb.setSpan(new StyleSpan(Typeface.BOLD), start, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new TypefaceSpan(titleFamily), start, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = end + 1;
                    continue;
                }
            }
            if (text.charAt(i) == '*' && !text.startsWith("**", i)) {
                int end = text.indexOf('*', i + 1);
                if (end > i + 1) {
                    int start = sb.length();
                    appendInlineSpans(sb, text.substring(i + 1, end), titleFamily);
                    int spanEnd = sb.length();
                    if (spanEnd > start) {
                        sb.setSpan(new StyleSpan(Typeface.ITALIC), start, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = end + 1;
                    continue;
                }
            }
            sb.append(text.charAt(i));
            i++;
        }
    }
}
