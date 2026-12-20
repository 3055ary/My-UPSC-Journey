package com.example.data.db

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MediaSlot(
    val imagePath: String = "",
    val replaceText: Boolean = false,
    val heightDp: Int = 180,
    val widthPercent: Int = 100,
    val fitMode: String = "FIT" // "FIT" or "CROP"
) {
    val hasImage: Boolean get() = imagePath.isNotBlank()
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
