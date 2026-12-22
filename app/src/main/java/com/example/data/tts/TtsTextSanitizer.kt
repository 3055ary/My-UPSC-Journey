package com.example.data.tts

/**
 * Cleans raw content right before TTS so the engine only speaks real words and
 * sentences: markdown/heading/list markers, links, HTML tags, URLs, emoji and
 * symbol glyphs are stripped, while letters (including Gujarati/Hindi matras
 * and conjuncts), digits, sentence punctuation and the danda (।) are preserved.
 *
 * Applied centrally by [GlobalTtsManager] so every speaker surface benefits.
 */
object TtsTextSanitizer {

    fun sanitize(raw: String): String {
        if (raw.isBlank()) return ""
        var s = raw
        // Markdown links: [label](url) / [label][ref] → label
        s = Regex("""\[([^\]]*)\]\([^)]*\)""").replace(s) { it.groupValues[1] }
        s = Regex("""\[([^\]]*)\]\[[^\]]*\]""").replace(s) { it.groupValues[1] }
        // HTML tags
        s = Regex("""</?[a-zA-Z][^>]*>""").replace(s, " ")
        // URLs and emails
        s = Regex("""https?://\S+""").replace(s, " ")
        s = Regex("""www\.\S+""").replace(s, " ")
        s = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""").replace(s, " ")
        // Line-start markers: headings, blockquotes, horizontal rules,
        // checkbox/bullet lists, ordered lists
        s = Regex("""^\s{0,3}#{1,6}\s*""", RegexOption.MULTILINE).replace(s, " ")
        s = Regex("""^\s{0,3}>\s*""", RegexOption.MULTILINE).replace(s, " ")
        s = Regex("""^\s*[-=_*]{3,}\s*$""", RegexOption.MULTILINE).replace(s, " ")
        s = Regex("""^\s*[-*+]\s+\[[ xX]\]\s*""", RegexOption.MULTILINE).replace(s, " ")
        s = Regex("""^\s*[-*+]\s+""", RegexOption.MULTILINE).replace(s, " ")
        s = Regex("""^\s*\d{1,3}[.)]\s+""", RegexOption.MULTILINE).replace(s, " ")
        // Inline emphasis / code markers
        s = s.replace("**", " ").replace("__", " ").replace("~~", " ")
        s = Regex("""[`*_]""").replace(s, " ")
        // Drop every glyph that is not a letter, mark (matra), digit,
        // whitespace or sentence punctuation — removes emoji, arrows,
        // currency signs, table pipes, bullets-as-glyphs, etc.
        val sb = StringBuilder(s.length)
        for (ch in s) {
            if (isReadable(ch)) sb.append(ch) else sb.append(' ')
        }
        // Collapse whitespace runs and repeated punctuation
        s = Regex("""\s+""").replace(sb.toString(), " ")
        s = Regex("""([!?,.:;])\1+""").replace(s, "$1")
        return s.trim()
    }

    private fun isReadable(ch: Char): Boolean {
        if (ch.isWhitespace()) return true
        return when (Character.getType(ch)) {
            Character.UPPERCASE_LETTER,
            Character.LOWERCASE_LETTER,
            Character.TITLECASE_LETTER,
            Character.MODIFIER_LETTER,
            Character.OTHER_LETTER,
            Character.NON_SPACING_MARK,          // matras (e.g. િ ી ा)
            Character.COMBINING_SPACING_MARK,
            Character.ENCLOSING_MARK,
            Character.DECIMAL_DIGIT_NUMBER,
            Character.LETTER_NUMBER,
            Character.OTHER_NUMBER,
            Character.DASH_PUNCTUATION,
            Character.START_PUNCTUATION,
            Character.END_PUNCTUATION,
            Character.INITIAL_QUOTE_PUNCTUATION,
            Character.FINAL_QUOTE_PUNCTUATION,
            Character.OTHER_PUNCTUATION,         // includes . , ! ? and दंडा ।
            Character.CONNECTOR_PUNCTUATION -> true
            else -> false
        }
    }
}
