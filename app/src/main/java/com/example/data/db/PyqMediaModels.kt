package com.example.data.db

import android.net.Uri
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class MediaSlot(
    val imagePath: String = "",
    val replaceText: Boolean = false,
    val heightDp: Int = 180,
    val widthPercent: Int = 100,
    val fitMode: String = "FIT" // "FIT" or "CROP"
) {
    val hasImage: Boolean get() = imagePath.split("|").any { it.isNotBlank() }
    val imagePathsList: List<String>
        get() = imagePath.split("|").map { it.trim() }.filter { it.isNotBlank() }
}

@Serializable
data class PyqRichMediaConfig(
    val questionMedia: MediaSlot = MediaSlot(),
    val optionMedia: Map<String, MediaSlot> = emptyMap(),
    val explanationMedia: MediaSlot = MediaSlot()
) {
    fun optionSlot(key: String): MediaSlot = optionMedia[key.uppercase()] ?: MediaSlot()

    fun withOptionSlot(key: String, slot: MediaSlot): PyqRichMediaConfig {
        val k = key.uppercase()
        val updated = optionMedia.toMutableMap()
        if (slot.hasImage) {
            updated[k] = slot
        } else {
            updated.remove(k)
        }
        return copy(optionMedia = updated)
    }

    fun isEmpty(): Boolean =
        !questionMedia.hasImage &&
            !explanationMedia.hasImage &&
            optionMedia.values.none { it.hasImage }
}

object PyqRichMediaCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun parse(raw: String?): PyqRichMediaConfig {
        if (raw.isNullOrBlank() || raw == "{}") return PyqRichMediaConfig()
        return runCatching { json.decodeFromString(PyqRichMediaConfig.serializer(), raw) }
            .getOrDefault(PyqRichMediaConfig())
    }

    fun encode(config: PyqRichMediaConfig): String {
        if (config.isEmpty()) return "{}"
        return runCatching { json.encodeToString(config) }.getOrDefault("{}")
    }
}

fun PyqQuestionEntity.hasQuestionMediaOrText(): Boolean {
    val cfg = PyqRichMediaCodec.parse(richMediaJson)
    return questionText.isNotBlank() || cfg.questionMedia.hasImage
}

/**
 * Checks whether [optionKey] is accepted by [correctOption], supporting both single official keys
 * ("A", "B", "C", "D") and UPSC dual-answer keys ("A/D", "B/C", "B/D", "C/D").
 */
fun isCorrectPyqOption(correctOption: String?, optionKey: String): Boolean {
    val key = optionKey.trim().uppercase()
    if (key.isEmpty()) return false
    val accepted = correctOption.orEmpty()
        .uppercase()
        .split("/", ",", "|", "&", " ", "અને", "and")
        .map { it.trim().removePrefix("(").removeSuffix(")") }
        .filter { it.isNotEmpty() }
    return key in accepted
}

/** True when the official answer key accepts more than one option (e.g. UPSC "A/D", "B/C"). */
fun isDualAnswerKey(correctOption: String?): Boolean {
    val tokens = correctOption.orEmpty()
        .uppercase()
        .split("/", ",", "|", "&")
        .map { it.trim().removePrefix("(").removeSuffix(")") }
        .filter { it.isNotEmpty() }
    return tokens.size > 1
}

/** True when a question has no official answer because it was deleted/cancelled by UPSC/exam body. */
fun isDeletedPyqQuestion(correctOption: String?, explanation: String): Boolean {
    if (!correctOption.isNullOrBlank()) return false
    return explanation.contains("delete", ignoreCase = true) ||
        explanation.contains("રદ") ||
        explanation.contains("विलोपित")
}

/** Formats an official answer key for UI display, including UPSC dual-answer notices. */
fun formatPyqCorrectAnswerDisplay(correctOption: String): String {
    val trimmed = correctOption.trim()
    if (trimmed.isEmpty()) return ""
    return if (isDualAnswerKey(trimmed)) {
        "(${trimmed.uppercase()}) — UPSC દ્વારા બહુવિકલ્પ માન્ય"
    } else {
        "(${trimmed.uppercase()})"
    }
}

/**
 * Resolves a PYQ image path into a Coil-compatible model, supporting bundled APK assets
 * ("asset://pyq/csat_diagrams/..."), Android content URIs ("content://..."), and local files.
 */
fun resolvePyqImageModel(imagePath: String): Any {
    val clean = imagePath.trim()
    return when {
        clean.startsWith("asset://") -> "file:///android_asset/" + clean.removePrefix("asset://").trimStart('/')
        clean.startsWith("content://") || clean.startsWith("file://") ||
            clean.startsWith("http://") || clean.startsWith("https://") -> Uri.parse(clean)
        else -> File(clean)
    }
}

/**
 * True when a question's source/PDF field carries a bundled CSAT label such as
 * "UPSC CSAT 2024 | UPSC CSAT 11 YEARS(2014-2024) SOLVED Hindi | Q. 4".
 */
fun isCsatSourceLabel(text: String): Boolean {
    val trimmed = text.trim()
    return trimmed.startsWith("UPSC CSAT", ignoreCase = true)
}

/**
 * Appends [label] onto [currentPaper] using " • " (matching the STI/GPSC/DY.SO. bundled
 * paper convention) without duplicating the label if it is already present.
 */
fun mergeSourceLabelIntoPaper(currentPaper: String, label: String): String {
    val cleanPaper = currentPaper.trim()
    val cleanLabel = label.trim()
    if (cleanLabel.isEmpty()) return cleanPaper
    return when {
        cleanPaper.isBlank() -> cleanLabel
        cleanPaper.contains(cleanLabel) -> cleanPaper
        else -> "$cleanPaper • $cleanLabel"
    }
}

/**
 * Human-readable source bucket for the analysis charts — the **same** source the question screen
 * shows, so a bar can always be checked by opening a question:
 *
 *  1. the written સોર્સ (book/chapter, or a citation found in the question/explanation),
 *  2. the paper label stored in the પેપર field (e.g. "STI 2026 • સામાન્ય" / "UPSC CSAT 2024"),
 *  3. otherwise "અન્ય (સોર્સ ખાલી)".
 *
 * The imported **file name** (`sourcePdfName`) is deliberately NOT used any more: it is never
 * shown as a question's સોર્સ (see the import rules), so charting it attributed thousands of
 * questions to a "source" that is empty when the question is opened — exactly the reported
 * "આ બધામાં ટકાવારી બતાવે છે પણ હકીકતમાં ખાલી છે".
 */
fun paperSourceBucket(question: PyqQuestionEntity): String {
    val written = question.sourceBook.trim().ifBlank {
        runCatching {
            com.example.data.pyqimport.QuestionSourceExtractor.extractSource(
                question.questionText,
                question.explanation
            )
        }.getOrDefault("")
    }
    val chapter = question.sourceChapter.trim()
    val writtenLabel = listOf(written, chapter)
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" • ")
    if (writtenLabel.isNotBlank()) return writtenLabel
    val afterBullet = question.paper.substringAfter(" • ", "").trim()
    if (afterBullet.isNotEmpty()) return csatBucketLabel(afterBullet)
    // No " • " label: a plain પેપર value that is not just the exam name is still a real source.
    val plainPaper = question.paper.trim()
    if (plainPaper.isNotBlank() && !plainPaper.equals(question.examName.trim(), ignoreCase = true)) {
        return csatBucketLabel(plainPaper)
    }
    return NO_SOURCE_BUCKET
}

/** Bucket label for the "nothing written" case — makes it clear that no source exists. */
const val NO_SOURCE_BUCKET = "અન્ય (સોર્સ ખાલી)"

/** Strips the per-question "| Q. N" suffix of moved CSAT paper labels. */
private fun csatBucketLabel(label: String): String =
    if (isCsatSourceLabel(label)) label.substringBefore(" | ").trim().ifBlank { label } else label
