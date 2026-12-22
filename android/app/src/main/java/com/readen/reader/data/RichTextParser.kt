package com.readen.reader.data

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

object RichTextParser {

    fun parse(
        input: String,
        baseFontFamily: FontFamily = FontFamily.SansSerif,
    ): AnnotatedString {
        if (input.isEmpty()) return AnnotatedString("")

        val titleFontFamily = if (baseFontFamily == FontFamily.Serif) {
            FontFamily.SansSerif
        } else {
            FontFamily.Serif
        }

        return buildAnnotatedString {
            val lines = input.split('\n')
            lines.forEachIndexed { lineIdx, rawLine ->
                if (lineIdx > 0) append('\n')
                val trimmedStart = rawLine.trimStart()
                val headingMatch = Regex("^(#{1,3})\\s+(.+)$").matchEntire(trimmedStart)
                if (headingMatch != null) {
                    val start = length
                    appendInlineSpans(headingMatch.groupValues[2], titleFontFamily)
                    addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontFamily = titleFontFamily,
                        ),
                        start,
                        length,
                    )
                } else {
                    appendInlineSpans(rawLine, titleFontFamily)
                }
            }
        }
    }

    private fun AnnotatedString.Builder.appendInlineSpans(
        text: String,
        titleFontFamily: FontFamily,
    ) {
        var i = 0
        while (i < text.length) {
            // **bold**
            if (text.startsWith("**", i)) {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val start = length
                    appendInlineSpans(text.substring(i + 2, end), titleFontFamily)
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
                    i = end + 2
                    continue
                }
            }
            // __underline__
            if (text.startsWith("__", i)) {
                val end = text.indexOf("__", i + 2)
                if (end > i + 2) {
                    val start = length
                    appendInlineSpans(text.substring(i + 2, end), titleFontFamily)
                    addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, length)
                    i = end + 2
                    continue
                }
            }
            // ^title/name^
            if (text[i] == '^') {
                val end = text.indexOf('^', i + 1)
                if (end > i + 1) {
                    val start = length
                    appendInlineSpans(text.substring(i + 1, end), titleFontFamily)
                    addStyle(
                        SpanStyle(
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = titleFontFamily,
                        ),
                        start,
                        length,
                    )
                    i = end + 1
                    continue
                }
            }
            // *italic*
            if (text[i] == '*' && !text.startsWith("**", i)) {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    val start = length
                    appendInlineSpans(text.substring(i + 1, end), titleFontFamily)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                    i = end + 1
                    continue
                }
            }
            append(text[i])
            i++
        }
    }
}
