package com.example.data.tricks

import com.example.data.db.PyqQuestionEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer

/**
 * [ટ્રીક] — કી-વર્ડ (શબ્દ / નિશાની) આધારિત પ્રશ્ન-ટ્રીક.
 *
 * GPSC "કી-વર્ડ્સ અને સચોટતા વિશ્લેષણ" PDF ના શબ્દો અને ✓ / ✗ નિશાનીઓ જેમ છે તેમ
 * અહીં લેવાયા છે. [expectTrue] = PDF નું ✓ (કી-વર્ડ સામાન્ય રીતે "સાચું" વિધાન સૂચવે),
 * ✗ = "ખોટું" વિધાન સૂચવે.
 *
 * - [forms]: પ્રશ્નમાં શોધાતા શબ્દો/નિશાનીઓ (label ના "/" વિકલ્પો + હિન્દી/અંગ્રેજી સમાનાર્થી).
 * - દરેક પ્રશ્નમાં કયા કી-વર્ડ "પડ્યા" (✓ સાચો / × ખોટો) તે [TrickTag.r] માં નોંધાય છે.
 *
 * આ ફાઇલમાં Android વગરનો શુદ્ધ લોજિક છે, જેથી તે JVM પર સીધો ચકાસી શકાય.
 */
data class TrickKeyword(
    val id: String,
    val label: String,
    val expectTrue: Boolean,
    val forms: List<String>,
    val userAdded: Boolean = false
)

object TrickKeywordSeed {

    /** PDF ની કી-વર્ડ યાદી (ક્રમ જેમ છે તેમ). */
    val keywords: List<TrickKeyword> = listOf(
        kw("k01", "આંકડાઓ", false, "आंकड़े", "आंकड़ों", "figures"),
        kw("k02", "( ) નામાની / ( ) નામથી", true),
        kw("k03", "કોઈ / કોઈપણ", false, "कोई", "कोई भी", "any"),
        kw("k04", "માત્ર", false, "केवल", "सिर्फ", "only"),
        kw("k05", "બંધનકર્તા", false, "बाध्यकारी", "binding"),
        kw("k06", "પ્રતિબંધિત", false, "प्रतिबंधित", "prohibited", "banned"),
        kw("k07", "સૌથી", true, "सबसे", "सर्वाधिक", "most", "least"),
        kw("k08", "બધા / તમામ", false, "सभी", "सारे", "सब", "all"),
        kw("k09", "ઘટે / વધે / ઘટાડો / વધારો", false, "घटे", "बढ़े", "ઘટાો", "વિધારો", "increase", "decrease"),
        kw("k10", "વધુ", false, "अधिक", "ज़्यादा", "more"),
        kw("k11", "હેતુ", true, "उद्देश्य", "मकसद", "purpose", "objective"),
        kw("k12", "આપોઆપ / આપમેળે", false, "स्वतः", "स्वचालित", "automatically", "automatic"),
        kw("k13", "સંપૂર્ણ / સંપૂર્ણપણે", false, "સંપૂર્ણતા", "पूर्ण", "पूर्णतः", "complete", "completely", "entirely"),
        kw("k14", "સાથે", true, "साथ", "together"),
        kw("k15", "વિના", false, "बिना", "बगैर", "without"),
        kw("k16", "કારણે", false, "कारण से", "due to"),
        kw("k17", "પણ", false, "भी"),
        kw("k18", "જોગવાઈ કરે છે", false, "જોગવિાઈ કરે છે", "प्रावधान", "उपबंध", "provides", "provision"),
        kw("k19", "સૌપ્રથમ", false, "सबसे पहले", "सर्वप्रथम", "first"),
        kw("k20", "માર્તાદિત / અનમાર્તાદિત", false, "મર્યાદિત", "અમર્યાદિત", "मर्यादित", "असीमित", "सीमित", "limited", "unlimited"),
        kw("k21", "ફક્ત", false, "केवल", "सिर्फ", "only"),
        kw("k22", "દિરેક", false, "દરેક", "प्रत्येक", "हर", "each", "every"),
        kw("k23", "સતત", false, "लगातार", "निरंतर", "continuous", "continuously"),
        kw("k24", "મુખ્ય / મુખ્યત્વિે", false, "મુખ્યત્વે", "मुख्य", "प्रमुख", "main", "principal", "chief"),
        kw("k25", "દ્વારા", false, "द्वारा", "के द्वारा", "through"),
        kw("k26", "સીધી", false, "सीधी", "सीधे", "direct", "directly")
    )

    private fun kw(id: String, label: String, expectTrue: Boolean, vararg aliases: String): TrickKeyword {
        val labelForms = label.split("/").map { it.trim() }.filter { it.isNotEmpty() }
        return TrickKeyword(
            id = id,
            label = label,
            expectTrue = expectTrue,
            forms = (labelForms + aliases.map { it.trim() }).filter { it.isNotEmpty() }.distinct()
        )
    }
}

/** શબ્દ/નિશાની શોધવાનું એન્જિન. ગુજરાતી/હિન્દી/અંગ્રેજી — બધી ભાષામાં એક જ નિયમ. */
object TrickKeywordMatcher {

    /** અક્ષર, ડાયાક્રિટિક (માત્રા/હલન્ત) અને અંક — આ પછી કે પહેલાં આવે તો શબ્દની અંદરનો ભાગ ગણાય. */
    private const val WORD_CHARS = "\\p{L}\\p{M}\\p{N}"

    // Compiled once. Building a Regex inside a per-question loop ran Pattern.compile
    // thousands of times on the main thread and caused ANR on the analysis screen.
    private val WHITESPACE = Regex("\\s+")
    private val ZERO_WIDTH = Regex("[\u200C\u200D]")

    /** Compiled pattern cache keyed by the raw form (forms are constant, so this is hit-only after warm-up). */
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Regex>()

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFC)
            .replace(ZERO_WIDTH, "")
            .replace(WHITESPACE, " ")
            .trim()

    fun regexFor(form: String): Regex =
        cache.getOrPut(form) {
            val key = normalize(form)
            Regex(
                "(?<![$WORD_CHARS])" + Regex.escape(key) + "(?![$WORD_CHARS])",
                RegexOption.IGNORE_CASE
            )
        }

    /** [text] માં કયા કી-વર્ડ છે તેના id નો સેટ. */
    fun detect(text: String, keywords: List<TrickKeyword>): Set<String> {
        if (text.isBlank()) return emptySet()
        val normalized = normalize(text)
        return keywords.filter { kw ->
            kw.forms.any { form -> regexFor(form).containsMatchIn(normalized) }
        }.mapTo(mutableSetOf()) { it.id }
    }
}

/** પ્રશ્નમાં સાચવેલી એક કી-વર્ડ નોંધ. [r] = "T" (✓ સાચો પડ્યો), "F" (× ખોટો પડ્યો), "" (નોંધાયું નથી). [off] = યુઝરે ઓટો-મળેલો શબ્દ કાઢી નાખ્યો. */
@Serializable
data class TrickTag(
    val k: String,
    val r: String = "",
    val off: Boolean = false
)

/** એક પ્રશ્ન પર અસરકારક (ઓટો + મેન્યુઅલ) કી-વર્ડ. */
data class TrickHit(val keywordId: String, val outcome: String)

object TrickTagCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(raw: String): List<TrickTag> =
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<TrickTag>>(raw) }.getOrDefault(emptyList())

    fun encode(tags: List<TrickTag>): String = json.encodeToString(tags)

    fun parseStatements(raw: String): List<String> =
        if (raw.isBlank()) emptyList()
        else runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
}

object TrickKeywordLogic {

    /** પ્રશ્નનું શોધ-લખાણ: પ્રશ્ન + વિધાનો (વિકલ્પો નહીં — કી-વર્ડ વિધાનમાં હોય છે). */
    fun searchText(question: PyqQuestionEntity): String =
        (listOf(question.questionText) + TrickTagCodec.parseStatements(question.statementsJson))
            .joinToString("\n")

    /**
     * પ્રશ્નના અસરકારક કી-વર્ડ:
     * - ઓટો: લખાણમાં મળેલા કી-વર્ડ (પ્રશ્ન બદલાય તેમ આપોઆપ બદલાય)
     * - મેન્યુઅલ: સાચવેલી નોંધ (ઉમેરેલા કી-વર્ડ રહે)
     * - યુઝરે કાઢેલા ([TrickTag.off]) ઓટો કી-વર્ડ બહાર રહે
     */
    fun effectiveHits(question: PyqQuestionEntity, keywords: List<TrickKeyword>): List<TrickHit> {
        val stored = TrickTagCodec.parse(question.trickTagsJson).associateBy { it.k }
        val detected = TrickKeywordMatcher.detect(searchText(question), keywords)
        return keywords.mapNotNull { kw ->
            val tag = stored[kw.id]
            val included = if (tag != null) !tag.off else kw.id in detected
            if (!included) null
            else TrickHit(kw.id, tag?.r?.takeIf { it == "T" || it == "F" }.orEmpty())
        }
    }

    data class KeywordStat(
        val keyword: TrickKeyword,
        /** આ કી-વર્ડ ધરાવતા પ્રશ્નો. */
        val questionCount: Int,
        /** ✓ સાચો પડ્યો. */
        val hitCount: Int,
        /** × ખોટો પડ્યો. */
        val missCount: Int,
        /** હજી ✓/× નોંધાયું નથી. */
        val pendingCount: Int
    ) {
        val recordedCount: Int get() = hitCount + missCount

        /** સચોટતા % = ✓ / (✓ + ×). નોંધ ન હોય તો null. */
        val accuracyPct: Int?
            get() = if (recordedCount == 0) null
            else (hitCount * 100 + recordedCount / 2) / recordedCount
    }

    /** Stats + summary computed in ONE pass over the questions (keyword detection runs once per question). */
    data class Analysis(val stats: List<KeywordStat>, val summary: Summary)

    fun analyze(questions: List<PyqQuestionEntity>, keywords: List<TrickKeyword>): Analysis {
        val total = HashMap<String, IntArray>(keywords.size * 2)
        keywords.forEach { total[it.id] = IntArray(4) } // [count, hit, miss, pending]
        var tagged = 0
        var hitQ = 0
        var missQ = 0
        questions.forEach { q ->
            val hits = effectiveHits(q, keywords)
            hits.forEach { hit ->
                val c = total.getValue(hit.keywordId)
                c[0]++
                when (hit.outcome) {
                    "T" -> c[1]++
                    "F" -> c[2]++
                    else -> c[3]++
                }
            }
            if (hits.isNotEmpty()) {
                tagged++
                val recorded = hits.filter { it.outcome.isNotEmpty() }
                if (recorded.isNotEmpty()) {
                    if (recorded.all { it.outcome == "T" }) hitQ++ else if (recorded.any { it.outcome == "F" }) missQ++
                }
            }
        }
        val stats = keywords
            .map { kw ->
                val c = total.getValue(kw.id)
                KeywordStat(kw, c[0], c[1], c[2], c[3])
            }
            .sortedByDescending { it.questionCount }
        return Analysis(stats, Summary(tagged, hitQ, missQ))
    }

    fun buildStats(questions: List<PyqQuestionEntity>, keywords: List<TrickKeyword>): List<KeywordStat> {
        val total = HashMap<String, IntArray>(keywords.size * 2)
        keywords.forEach { total[it.id] = IntArray(4) } // [count, hit, miss, pending]
        questions.forEach { q ->
            effectiveHits(q, keywords).forEach { hit ->
                val c = total.getValue(hit.keywordId)
                c[0]++
                when (hit.outcome) {
                    "T" -> c[1]++
                    "F" -> c[2]++
                    else -> c[3]++
                }
            }
        }
        return keywords
            .map { kw ->
                val c = total.getValue(kw.id)
                KeywordStat(kw, c[0], c[1], c[2], c[3])
            }
            .sortedByDescending { it.questionCount }
    }

    /** કોઈ પણ કી-વર્ડ ધરાવતા પ્રશ્નોની સંખ્યા + તેમાંથી ✓ / × નોંધાયેલા પ્રશ્નો. */
    data class Summary(val taggedQuestions: Int, val hitQuestions: Int, val missQuestions: Int)

    fun summary(questions: List<PyqQuestionEntity>, keywords: List<TrickKeyword>): Summary {
        var tagged = 0
        var hit = 0
        var miss = 0
        questions.forEach { q ->
            val hits = effectiveHits(q, keywords)
            if (hits.isNotEmpty()) {
                tagged++
                // પ્રશ્ન "સાચો પડ્યો" = બધા નોંધાયેલા કી-વર્ડ ✓; એક પણ × હોય તો "ખોટો".
                val recorded = hits.filter { it.outcome.isNotEmpty() }
                if (recorded.isNotEmpty()) {
                    if (recorded.all { it.outcome == "T" }) hit++ else if (recorded.any { it.outcome == "F" }) miss++
                }
            }
        }
        return Summary(tagged, hit, miss)
    }
}
