package com.example.ui.components

/**
 * In-app card links: `upsc://card/<kind>/<id>`.
 *
 * Every card that opens a screen gets a 🔗 that copies its link. A dashboard shortcut tile made
 * from such a link opens that card directly. Kinds: `pyq` (question), `microtheme`, `subject`,
 * `deck` (flashcard deck).
 */
const val CARD_LINK_SCHEME = "upsc"

data class CardLinkRef(val kind: String, val id: Long)

private val CARD_KINDS = setOf("pyq", "microtheme", "subject", "deck")

fun cardLink(kind: String, id: Long): String = "$CARD_LINK_SCHEME://card/$kind/$id"

/** Parses an in-app card link; returns null for anything else (including web links). */
fun parseCardLink(url: String): CardLinkRef? {
    val prefix = "$CARD_LINK_SCHEME://card/"
    val trimmed = url.trim()
    if (!trimmed.startsWith(prefix, ignoreCase = true)) return null
    val parts = trimmed.substring(prefix.length).trimEnd('/').split('/')
    if (parts.size != 2) return null
    val kind = parts[0]
    val id = parts[1].toLongOrNull() ?: return null
    if (kind !in CARD_KINDS || id <= 0L) return null
    return CardLinkRef(kind, id)
}
