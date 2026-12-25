package com.example.data.pyqimport

import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import java.security.MessageDigest

object OfflineSubjectMapper {

    fun detectScriptLanguage(text: String): String {
        var gu = 0
        var hi = 0
        var en = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0A80..0x0AFF -> gu++
                in 0x0900..0x097F -> hi++
                in 'a'.code..'z'.code, in 'A'.code..'Z'.code -> en++
            }
        }
        val total = gu + hi + en
        if (total == 0) return "EN"
        val langs = listOf(
            "GU" to gu,
            "HI" to hi,
            "EN" to en
        ).filter { it.second >= 6 }
        if (langs.size >= 2 && langs[1].second >= (langs[0].second * 0.25)) {
            return "MIXED"
        }
        return when {
            gu >= hi && gu >= en -> "GU"
            hi >= gu && hi >= en -> "HI"
            else -> "EN"
        }
    }

    fun detectExamCategory(text: String): Pair<String, String> {
        val lower = text.lowercase()
        return when {
            lower.contains("gpsc") || lower.contains("gsssb") || lower.contains("gujarat public") ->
                OfflineExamCategory.GPSC.code to "GPSC"
            lower.contains("upsc") || lower.contains("ias") || lower.contains("cse") ||
                lower.contains("cds") || lower.contains("capf") ->
                OfflineExamCategory.UPSC.code to "UPSC"
            lower.contains("ssc") || lower.contains("pcs") || lower.contains("bpsc") ||
                lower.contains("uppsc") || lower.contains("mppsc") ->
                OfflineExamCategory.OTHER.code to "Other"
            else -> OfflineExamCategory.UPSC.code to "UPSC"
        }
    }

    fun mapSubject(
        explicitSubject: String,
        questionAndContext: String,
        subjects: List<SubjectEntity>,
        allowKeywordGuess: Boolean = true
    ): Pair<Long?, String> {
        val cleanedExplicit = explicitSubject.trim()
        if (subjects.isEmpty()) return null to cleanedExplicit

        if (cleanedExplicit.isNotBlank()) {
            val direct = subjects.find {
                it.name.equals(cleanedExplicit, true) ||
                    it.gujaratiName.equals(cleanedExplicit, true) ||
                    it.englishAlias.split(",").any { alias -> alias.trim().equals(cleanedExplicit, true) }
            }
            if (direct != null) return direct.id to direct.name

            // Strict mode: NEVER substitute, fuzzy-match, or guess another subject name when
            // allowKeywordGuess is false — preserve only what the file literally wrote.
            if (!allowKeywordGuess) {
                return null to cleanedExplicit
            }

            val lowerExp = cleanedExplicit.lowercase()
            val targetTokens: List<String>? = when {
                lowerExp.contains("modern") || lowerExp.contains("freedom") || lowerExp.contains("આધુનિક") ->
                    listOf("modern", "આધુનિક")
                lowerExp.contains("ancient") || lowerExp.contains("medieval") || lowerExp.contains("culture") ||
                    lowerExp.contains("heritage") || lowerExp.contains("કલા") || lowerExp.contains("સંસ્કૃતિ") ||
                    lowerExp.contains("इतिहास") || lowerExp.contains("history") -> {
                    val qLower = questionAndContext.lowercase()
                    val isExplicitModern = Regex("\\b19[0-4]\\d\\b").containsMatchIn(qLower) ||
                        qLower.contains("gandhi") || qLower.contains("1857") ||
                        qLower.contains("congress") || qLower.contains("act of") || qLower.contains("british") ||
                        qLower.contains("ગાંધી") || qLower.contains("गाँधी") || qLower.contains("आन्दोलन")
                    if (!lowerExp.contains("ancient") && !lowerExp.contains("medieval") &&
                        !lowerExp.contains("culture") && !lowerExp.contains("heritage") && isExplicitModern
                    ) {
                        listOf("modern", "આધુનિક")
                    } else {
                        listOf("art", "culture", "કલા", "સંસ્કૃતિ")
                    }
                }
                lowerExp.contains("polity") || lowerExp.contains("constitution") || lowerExp.contains("રાજવ્યવસ્થા") ||
                    lowerExp.contains("બંધારણ") || lowerExp.contains("राजव्यवस्था") -> listOf("polity", "રાજવ્યવસ્થા")
                lowerExp.contains("econ") || lowerExp.contains("અર્થ") || lowerExp.contains("अर्थ") -> listOf("econ", "અર્થ")
                lowerExp.contains("geo") || lowerExp.contains("ભૂગોળ") || lowerExp.contains("भूगोल") -> listOf("geo", "ભૂગોળ")
                lowerExp.contains("env") || lowerExp.contains("ecol") || lowerExp.contains("પર્યાવરણ") ||
                    lowerExp.contains("पर्यावरण") -> listOf("env", "પર્યાવરણ")
                lowerExp.contains("sci") || lowerExp.contains("tech") || lowerExp.contains("વિજ્ઞાન") ||
                    lowerExp.contains("विज्ञान") -> listOf("sci", "tech", "વિજ્ઞાન")
                lowerExp.contains("agri") || lowerExp.contains("કૃષિ") || lowerExp.contains("कृषि") -> listOf("agri", "કૃષિ")
                lowerExp.contains("ir") || lowerExp.contains("international") || lowerExp.contains("આંતરરાષ્ટ્રીય") -> listOf("international", "આંતરરાષ્ટ્રીય")
                lowerExp.contains("gov") || lowerExp.contains("શાસન") -> listOf("governance", "શાસન")
                lowerExp.contains("ethic") || lowerExp.contains("નીતિ") || lowerExp.contains("નૈતિક") -> listOf("ethic", "નૈતિક")
                lowerExp.contains("csat") || lowerExp.contains("સીસેટ") || lowerExp.contains("સિસેટ") ||
                    lowerExp.contains("civil services aptitude") || lowerExp.contains("paper-ii") ||
                    lowerExp.contains("paper ii") || lowerExp.contains("paper-2") -> listOf("csat", "સીસેટ", "સિસેટ")
                lowerExp.contains("misc") || lowerExp.contains("current") || lowerExp.contains("off") || lowerExp.contains("અન્ય") -> listOf("off topic", "અન્ય")
                else -> null
            }
            if (targetTokens != null) {
                subjects.find { subj ->
                    targetTokens.any { tok -> subj.matchesSearch(tok) }
                }?.let { return it.id to it.name }
            }
            subjects.find { it.matchesSearch(cleanedExplicit) }
                ?.let { return it.id to it.name }
        } else if (!allowKeywordGuess) {
            return null to ""
        }

        val combined = "$cleanedExplicit $questionAndContext".lowercase()
        fun matchesKeyword(text: String, keyword: String): Boolean {
            val kw = keyword.trim()
            if (kw.isEmpty()) return false
            val isPlainAscii = kw.all { it.code < 128 && (it.isLetterOrDigit() || it == '-' || it == ' ') }
            return if (isPlainAscii) {
                Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(text)
            } else {
                text.contains(kw)
            }
        }
        val keywordRules = listOf(
            listOf("polity", "રાજવ્યવસ્થા") to listOf("constitution", "article ", "parliament", "fundamental right", "dpsp", "president", "governor", "panchayat", "supreme court", "writ", "amendment", "lok sabha", "rajya sabha", "schedule", "કલમ", "બંધારણ", "સંસદ", "સર્વોચ્ચ", "મૂળભૂત", "संविधान", "अनुच्छेद", "संसद", "राज्यपाल", "न्यायालय"),
            listOf("econ", "અર્થ") to listOf("rbi", "inflation", "gdp", "fiscal", "monetary", "repo", "gst", "bond", "sebi", "fdi", "bop", "currency", "banking", "budget", "ફુગાવો", "બેંક", "નાણાકીય", "અર્થતંત્ર", "મુદ્રા", "मुद्रास्फीति", "बैंक", "राजकोषीय", "जीडीपी", "आरबीआई"),
            listOf("geo", "ભૂગોળ") to listOf("river", "monsoon", "mountain", "plateau", "latitude", "ocean", "current", "strait", "lake", "delta", "glacier", "cyclone", "tropic", "નદી", "પર્વત", "ચોમાસું", "સમુદ્ર", "મહાસાગર", "नदी", "पर्वत", "मानसून", "महासागर", "भूगोल"),
            listOf("env", "પર્યાવરણ") to listOf("biodiversity", "national park", "biosphere", "wildlife", "ramsar", "iucn", "wetland", "climate change", "pollution", "species", "carbon", "tiger reserve", "જૈવવિવિધતા", "રાષ્ટ્રીય ઉદ્યાન", "પર્યાવરણ", "જળવાયુ", "पर्यावरण", "जैव विविधता", "राष्ट्रीय उद्यान", "प्रदूषण"),
            listOf("modern", "આધુનિક") to listOf("gandhi", "congress", "1857", "1905", "1919", "1930", "1942", "quit india", "swadeshi", "viceroy", "governor-general", "simon commission", "cabinet mission", "ગાંધી", "કોંગ્રેસ", "સ્વતંત્રતા", "સત્યાગ્રહ", "गाँधी", "कांग्रेस", "आन्दोलन", "अधिनियम"),
            listOf("art", "culture", "કલા", "સંસ્કૃતિ") to listOf("temple", "buddhist", "jain", "harappan", "indus valley", "stupa", "bhakti", "sufi", "sculpture", "dance", "painting", "vedic", "maurya", "gupta", "મંદિર", "બૌદ્ધ", "જૈન", "હડપ્પા", "શિલ્પ", "मंदिर", "बौद्ध", "जैन", "स्तूप", "हड़प्पा"),
            listOf("sci", "tech", "વિજ્ઞાન") to listOf("dna", "rna", "crispr", "isro", "satellite", "quantum", "vaccine", "nanotechnology", "blockchain", "semiconductor", "nuclear", "laser", "virus", "ડીએનએ", "ઉપગ્રહ", "ઇસરો", "રસી", "उपग्रह", "इसरो", "टीका", "प्रौद्योगिकी"),
            listOf("agri", "કૃષિ") to listOf("crop", "msp", "kharif", "rabi", "soil", "irrigation", "fertilizer", "horticulture", "seed", "પાક", "સિંચાઈ", "જમીન", "ખેતી", "ફસલ", "सिंचाई", "मृदा", "फसल", "कृषि"),
            listOf("international", "આંતરરાષ્ટ્રીય") to listOf("united nations", "unsc", "brics", "g20", "asean", "wto", "imf", "nato", "quad", "bilateral", "treaty", "સંયુક્ત રાષ્ટ્ર", "આંતરરાષ્ટ્રીય", "संयुक्त राष्ट्र", "अंतरराष्ट्रीय"),
            listOf("governance", "શાસન") to listOf("e-governance", "rti", "citizen charter", "niti aayog", "self-help group", "panchayati", "scheme", "yojana", "યોજના", "સુશાસન", "योजना", "सुशासन"),
            listOf("ethic", "નૈતિક") to listOf("integrity", "emotional intelligence", "probity", "conflict of interest", "ethical", "નૈતિકતા", "प्रामाणिकता"),
            listOf("csat", "સીસેટ", "સિસેટ") to listOf("csat", "comprehension", "data sufficiency", "syllogism", "profit and loss", "time and work", "નફો અને નુકસાન", "ટકાવારી", "સરેરાશ", "સમય અને કાર્ય", "ગદ્યાંશ", "ડેટા પર્યાપ્તતા")
        )

        var bestSubjectTokens: List<String>? = null
        var bestScore = 0
        keywordRules.forEach { (subjTokens, keywords) ->
            val score = keywords.count { matchesKeyword(combined, it) }
            if (score > bestScore) {
                bestScore = score
                bestSubjectTokens = subjTokens
            }
        }
        val matched = bestSubjectTokens?.let { toks ->
            subjects.find { subj -> toks.any { tok -> subj.matchesSearch(tok) } }
        }
        return matched?.id to (matched?.name ?: cleanedExplicit)
    }

    fun suggestTopicAndMicrothemes(
        explicitTopic: String,
        questionText: String,
        explanation: String,
        subjectId: Long?,
        microthemes: List<MicrothemeEntity>,
        autoSuggestFromBody: Boolean = true
    ): Pair<String, List<Long>> {
        val cleanedTopic = explicitTopic.trim()
        val scoped = if (subjectId != null) {
            microthemes.filter { it.subjectId == subjectId }
        } else {
            microthemes
        }

        // Strict verbatim mode (uploaded .txt / structured files): never guess or auto-pick
        // an unrelated topic or microtheme from random words in the question body or partial substrings.
        if (!autoSuggestFromBody) {
            if (cleanedTopic.isBlank()) return "" to emptyList()
            val exactMatches = scoped.filter { m ->
                val cleanName = m.name.replace("\"", "").trim()
                // CSAT names end with the English title in parentheses ("ટકાવારી (Percentage)");
                // also accept the bare Gujarati base name used by bank/import topic strings.
                val cleanBaseName = cleanName.replace(Regex("\\s*\\([^()]*\\)$"), "").trim()
                val cleanAliases = m.englishAlias.split(",").map { it.trim() }.filter { it.isNotBlank() }
                cleanName.equals(cleanedTopic, ignoreCase = true) ||
                    cleanBaseName.equals(cleanedTopic, ignoreCase = true) ||
                    cleanAliases.any { it.equals(cleanedTopic, ignoreCase = true) }
            }.take(3).map { it.id }
            return cleanedTopic to exactMatches
        }

        // When explicitTopic is provided, match microthemes ONLY from explicitTopic (never override with body hits).
        if (cleanedTopic.isNotBlank()) {
            val topicMatches = scoped.filter { it.matchesSearch(cleanedTopic) }.take(3).map { it.id }
            return cleanedTopic to topicMatches
        }

        val text = "$questionText $explanation".lowercase()
        val matchedIds = scoped.mapNotNull { m ->
            val combinedName = "${m.name} ${m.englishAlias}".replace("\"", "")
            val tokens = combinedName.lowercase()
                .split(Regex("[^a-z0-9\\u0900-\\u097F\\u0A80-\\u0AFF]+"))
                .filter { it.length >= 3 && it !in setOf("and", "the", "other", "misc", "miscellaneous", "various", "અને", "વિવિધ") }
            val hits = tokens.count { tok ->
                if (tok.all { it.code < 128 }) {
                    Regex("\\b${Regex.escape(tok)}\\b").containsMatchIn(text)
                } else {
                    text.contains(tok)
                }
            }
            if (hits > 0) m.id to hits else null
        }.sortedByDescending { it.second }.take(3).map { it.first }

        val resolvedTopic = scoped.firstOrNull { it.id in matchedIds }?.name?.replace("\"", "") ?: ""
        return resolvedTopic to matchedIds
    }

    /**
     * topicName shown on and stored with an imported question: the explicit printed topic
     * when there is one, otherwise — when the import assigned EXACTLY ONE microtheme —
     * that microtheme's name, so the pairing survives as a durable `topicName` trace for
     * link recovery. Multiple assignments stay blank (the link rows are the source of
     * truth for those); never overwrites an explicit topic.
     */
    fun resolveImportTopicName(
        explicitTopic: String,
        microthemeIds: List<Long>,
        microthemes: List<MicrothemeEntity>
    ): String {
        val explicit = explicitTopic.trim()
        if (explicit.isNotBlank()) return explicit
        if (microthemeIds.size != 1) return ""
        return microthemes.find { it.id == microthemeIds.first() }
            ?.name?.replace("\"", "")?.trim()
            ?: ""
    }

    fun computeNormalizedHash(questionText: String, optionA: String, optionB: String): String {
        val norm = normalizeForCompare("$questionText|$optionA|$optionB")
        val digest = MessageDigest.getInstance("SHA-256").digest(norm.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun normalizeForCompare(raw: String): String =
        raw.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * O(1) duplicate lookup index for large / unlimited PYQ imports (thousands of questions).
     * Avoids O(N^2) regex normalization loops while keeping exact hash & stem matching.
     */
    class BatchDuplicateIndex(existingQuestions: List<PyqQuestionEntity>) {
        private val existingHashes = HashMap<String, Long>(existingQuestions.size * 2)
        private val existingNormStems = HashMap<String, Long>(existingQuestions.size * 2)
        private val seenBatchStems = HashMap<String, String>()

        init {
            for (eq in existingQuestions) {
                if (eq.contentHash.isNotBlank()) existingHashes.putIfAbsent(eq.contentHash, eq.id)
                val norm = normalizeForCompare(eq.questionText)
                if (norm.length >= 12) existingNormStems.putIfAbsent(norm, eq.id)
            }
        }

        fun checkAndRegister(draft: OfflinePyqDraft): Pair<Long?, String>? {
            val normStem = normalizeForCompare(draft.questionText)
            if (normStem.length < 12) return null
            val hash = computeNormalizedHash(draft.questionText, draft.optionA, draft.optionB)
            existingHashes[hash]?.let { id ->
                return id to "ડેટાબેઝમાં સમાન પ્રશ્ન પહેલેથી છે (ID #$id)"
            }
            existingNormStems[normStem]?.let { id ->
                return id to "પ્રશ્નનું લખાણ ડેટાબેઝના પ્રશ્ન #$id જેવું જ છે"
            }
            seenBatchStems[normStem]?.let { prevLabel ->
                return null to "આ જ બેચમાં પહેલેથી સમાન પ્રશ્ન (#$prevLabel) આવેલ છે"
            }
            seenBatchStems[normStem] = draft.questionNumber.ifBlank { draft.tempId }
            return null
        }
    }

    data class DuplicateMatch(
        val questionId: Long?,
        val preview: String,
        val isExact: Boolean
    )

    fun findDuplicateMatch(
        draft: OfflinePyqDraft,
        existingQuestions: List<PyqQuestionEntity>,
        earlierDrafts: List<OfflinePyqDraft>
    ): Pair<Long?, String>? {
        val match = findDuplicateMatchDetailed(draft, existingQuestions, earlierDrafts)
        return match?.let { it.questionId to it.preview }
    }

    /**
     * Returns whether a match is exact so callers can keep exact duplicates on SKIP while
     * treating merely similar questions as review candidates instead of silently dropping them.
     */
    fun findDuplicateMatchDetailed(
        draft: OfflinePyqDraft,
        existingQuestions: List<PyqQuestionEntity>,
        earlierDrafts: List<OfflinePyqDraft>
    ): DuplicateMatch? {
        val draftNormStem = normalizeForCompare(draft.questionText)
        if (draftNormStem.length < 12) return null

        val draftHash = computeNormalizedHash(draft.questionText, draft.optionA, draft.optionB)

        // Exact database matches take precedence over fuzzy candidates.
        for (eq in existingQuestions) {
            if (eq.contentHash == draftHash) {
                return DuplicateMatch(
                    eq.id,
                    "ડેટાબેઝમાં સમાન પ્રશ્ન પહેલેથી છે (ID #${eq.id})",
                    isExact = true
                )
            }
            val eqNormStem = normalizeForCompare(eq.questionText)
            if (eqNormStem == draftNormStem) {
                return DuplicateMatch(
                    eq.id,
                    "પ્રશ્નનું લખાણ ડેટાબેઝના પ્રશ્ન #${eq.id} જેવું જ છે",
                    isExact = true
                )
            }
        }
        for (prev in earlierDrafts) {
            val prevNorm = normalizeForCompare(prev.questionText)
            if (prevNorm == draftNormStem) {
                return DuplicateMatch(
                    questionId = null,
                    preview = "આ જ બેચમાં પહેલેથી સમાન પ્રશ્ન (#${prev.questionNumber.ifBlank { prev.tempId }}) આવેલ છે",
                    isExact = true
                )
            }
        }

        // Fuzzy matches are review candidates, not automatic SKIP decisions.
        for (eq in existingQuestions) {
            val eqNormStem = normalizeForCompare(eq.questionText)
            val overlap = tokenOverlapRatio(draftNormStem, eqNormStem)
            if (draft.examYear > 0 && eq.examYear == draft.examYear && overlap >= 0.85) {
                return DuplicateMatch(
                    eq.id,
                    "${eq.examYear} ના પ્રશ્ન #${eq.id} સાથે ${"%.0f".format(overlap * 100)}% સમાનતા",
                    isExact = false
                )
            }
            if (overlap >= 0.92 && draft.optionA.isNotBlank() &&
                normalizeForCompare(draft.optionA) == normalizeForCompare(eq.optionA)
            ) {
                return DuplicateMatch(
                    eq.id,
                    "પ્રશ્ન અને વિકલ્પ (A) ડેટાબેઝ #${eq.id} સાથે મેળ ખાય છે",
                    isExact = false
                )
            }
        }
        for (prev in earlierDrafts) {
            val prevNorm = normalizeForCompare(prev.questionText)
            if (tokenOverlapRatio(draftNormStem, prevNorm) >= 0.92) {
                return DuplicateMatch(
                    questionId = null,
                    preview = "આ જ બેચમાં પહેલેથી સમાન પ્રશ્ન (#${prev.questionNumber.ifBlank { prev.tempId }}) આવેલ છે",
                    isExact = false
                )
            }
        }
        return null
    }

    private fun tokenOverlapRatio(a: String, b: String): Double {
        val tokensA = a.split(" ").filter { it.length > 2 }.toSet()
        val tokensB = b.split(" ").filter { it.length > 2 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
        val inter = tokensA.intersect(tokensB).size
        return inter.toDouble() / maxOf(tokensA.size, tokensB.size).toDouble()
    }
}
