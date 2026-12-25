package com.example.data.pyqimport

/**
 * Detects a source citation written inside a question's text or explanation and
 * returns it as a clean source string (for example "NCERT 12th MACRO ECONOMY",
 * "Encyclopedia Britannica" or "12th Biology NCERT").
 *
 * Only questions that actually mention a source (Source/Sources/Resources/
 * Reference/Book/स्रोत marker, or an NCERT/BOOK citation) get a value; questions
 * without any written source return "" so no source label is shown for them.
 */
object QuestionSourceExtractor {

    // "SOURCE : X", "Source - X", "Resources - X", "Book: X". A separator is
    // required so plain prose like "the source of X" is not treated as a citation.
    private val englishMarkerPattern = Regex(
        "(?i)\\b(?:sources?|resources?|references?|books?)\\s*[:：\\-–—]\\s*([^\\n\\r]{2,160})"
    )

    // "स्रोत: X" / "સ્રોત: X" — separator required. "स्रोत NCERT …" (space only)
    // is caught by the bare citation pattern below.
    private val indicMarkerPattern = Regex(
        "(?:स्रोत|સ્રોત)\\s*[:：\\-–—]\\s*([^\\n\\r]{2,160})"
    )

    // Bare citation mentions: "NCERT 11th Class …", "ncert books", "BOOK …".
    // IUCN is deliberately excluded: it is an organisation name that commonly
    // appears inside environment/biodiversity questions as the question's own
    // topic (e.g. "IUCN ગ્રીન પ્રજાતિના દરજ્જામાં …"), not a source citation.
    // A genuine IUCN source is written with a marker ("સ્રોત: IUCN …") and is
    // caught by the marker patterns above — keeping it here would stamp a
    // source label on any question that merely mentions IUCN.
    private val citationPattern = Regex(
        "(?:NCERT|Ncert|ncert|BOOK|Book|Encyclopedia\\s+Britannica)\\b[^\\n\\r]{0,120}"
    )

    // Leading bullet/list characters that mark a captured run as a list, not a source.
    private val bulletStartPattern = Regex("^(?:[•◦•▪▫●○‣⁃*\\-–—]|\\d+[.)])")

    // Words that usually start a sentence after a bare citation in prose; the
    // citation itself ends before them ("ncert से पूछा गया है" -> "NCERT").
    private val citationStopWords = listOf(
        " से ", " में ", " उपयोग", " जरूर", " पूछा", " hai", " h ",
        " is ", " are ", " poocha", " pucha", " pada", " है", " के ", " की ",
        " अनुसार", " जैसे"
    )

    /**
     * Scans the explanation first (sources are usually written there) and then the
     * question text. Returns the first source found, cleaned, or "" when the
     * question carries no written source.
     */
    fun extractSource(questionText: String, explanation: String): String {
        val combined = "$explanation\n$questionText"

        englishMarkerPattern.find(combined)?.let { return clean(it.groupValues[1]) }
        indicMarkerPattern.find(combined)?.let { return clean(it.groupValues[1]) }
        citationPattern.find(combined)?.let { return cleanCitation(it.groupValues[0]) }
        return ""
    }

    private fun clean(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        // A bullet/list starting right after the marker is a list of items, not a
        // source citation ("मुख्य स्रोत : • item1 • item2") — reject it.
        if (bulletStartPattern.matches(s)) return ""
        // A citation usually ends at a separator/punctuation boundary.
        s = s.substringBefore(" - ").substringBefore("–").substringBefore("—")
            .substringBefore("।").substringBefore(")").trim()
        s = s.trimEnd('.', '。', ',', ':', '-', '–', '—', ' ', '(', ')')
        s = s.trimStart('-', '–', '—', ':', '：', ' ', '(')
        return s.take(160)
    }

    private fun cleanCitation(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        for (stop in citationStopWords) {
            val idx = s.indexOf(stop)
            if (idx > 0) {
                s = s.substring(0, idx)
                break
            }
        }
        s = s.substringBefore(" - ").substringBefore("–").substringBefore("—")
            .substringBefore("।").substringBefore(")").trim()
        s = s.trimEnd('.', '।', '。', ',', ':', '-', '–', '—', ' ', '(', ')')
        // Drop a trailing connector left after cutting prose ("NCERT का" -> "NCERT").
        s = s.replace(Regex("\\s+(?:का|को|से|में|ki|ke|hai|uses?)$"), "")
        s = s.trim()
        s = s.trimStart('-', '–', '—', ':', '：', ' ', '(')
        if (s.lowercase().startsWith("ncert")) s = "NCERT" + s.substring(5)
        if (s.lowercase().startsWith("book")) s = "BOOK" + s.substring(4)
        return s.take(160)
    }
}
