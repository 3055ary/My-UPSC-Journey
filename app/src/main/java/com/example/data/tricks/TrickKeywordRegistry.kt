package com.example.data.tricks

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * PDF ની કી-વર્ડ યાદી + યુઝરે ઉમેરેલા નવા શબ્દો/નિશાનીઓ.
 * નવા શબ્દો SharedPreferences માં રહે છે, જેથી એપ બંધ કર્યા પછી પણ સચવાય.
 */
object TrickKeywordRegistry {

    private const val PREFS = "trick_keywords"
    private const val KEY_USER = "user_keywords_json"

    @Serializable
    private data class UserKeywordDto(
        val id: String,
        val label: String,
        val expectTrue: Boolean,
        val forms: List<String>
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val userList = MutableStateFlow<List<TrickKeyword>>(emptyList())

    /** યુઝરે ઉમેરેલા કી-વર્ડ (સ્ક્રીન આપોઆપ અપડેટ થાય તે માટે). */
    val userKeywords: StateFlow<List<TrickKeyword>> = userList.asStateFlow()

    @Volatile
    private var loaded = false

    /** પહેલી વાર વાપરતા પહેલાં એકવાર લોડ કરો. વારંવાર કૉલ સલામત છે. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val raw = context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_USER, null)
            userList.value = decode(raw)
            loaded = true
        }
    }

    /** PDF યાદી + યુઝરના ઉમેરેલા કી-વર્ડ. */
    fun all(): List<TrickKeyword> = TrickKeywordSeed.keywords + userList.value

    /**
     * નવો કી-વર્ડ ઉમેરો. [label] ખાલી હોય કે એ જ label/form પહેલેથી હોય તો null.
     * [aliases] અલ્પવિરામથી અલગ.
     */
    fun add(
        context: Context,
        label: String,
        expectTrue: Boolean,
        aliasesCsv: String
    ): TrickKeyword? {
        ensureLoaded(context)
        val cleanLabel = TrickKeywordMatcher.normalize(label)
        if (cleanLabel.isEmpty()) return null
        val forms = (cleanLabel.split("/").map { it.trim() } + aliasesCsv.split(","))
            .map { TrickKeywordMatcher.normalize(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        val existingForms = all().flatMap { it.forms }.map { TrickKeywordMatcher.normalize(it) }.toSet()
        if (cleanLabel in all().map { it.label } || forms.any { it in existingForms }) return null
        val created = TrickKeyword(
            id = "u_" + System.currentTimeMillis().toString(36),
            label = cleanLabel,
            expectTrue = expectTrue,
            forms = forms,
            userAdded = true
        )
        val next = userList.value + created
        save(context, next)
        return created
    }

    /** યુઝરે ઉમેરેલો કી-વર્ડ કાઢો. PDF ના મૂળ કી-વર્ડ કાઢી શકાતા નથી. */
    fun remove(context: Context, id: String) {
        ensureLoaded(context)
        val next = userList.value.filterNot { it.id == id }
        save(context, next)
    }

    private fun save(context: Context, next: List<TrickKeyword>) {
        userList.value = next
        val dto = next.map { UserKeywordDto(it.id, it.label, it.expectTrue, it.forms) }
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_USER, json.encodeToString(dto))
            .apply()
    }

    private fun decode(raw: String?): List<TrickKeyword> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<UserKeywordDto>>(raw).map {
                TrickKeyword(it.id, it.label, it.expectTrue, it.forms, userAdded = true)
            }
        }.getOrDefault(emptyList())
    }
}
