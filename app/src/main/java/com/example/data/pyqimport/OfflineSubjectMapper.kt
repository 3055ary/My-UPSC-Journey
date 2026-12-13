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
        subjects: List<SubjectEntity>
    ): Pair<Long?, String> {
        if (subjects.isEmpty()) return null to explicitSubject.trim()

        val cleanedExplicit = explicitSubject.trim()
        if (cleanedExplicit.isNotBlank()) {
            val lowerExp = cleanedExplicit.lowercase()
            val direct = subjects.find {
                it.name.equals(cleanedExplicit, true) ||
                    it.gujaratiName.equals(cleanedExplicit, true)
            }
            if (direct != null) return direct.id to direct.name

            val aliasName = when {
                lowerExp.contains("modern") || lowerExp.contains("freedom") || lowerExp.contains("આધુનિક") -> "Modern History"
                lowerExp.contains("ancient") || lowerExp.contains("medieval") || lowerExp.contains("culture") ||
                    lowerExp.contains("heritage") || lowerExp.contains("કલા") || lowerExp.contains("સંસ્કૃતિ") ||
                    lowerExp.contains("इतिहास") || lowerExp.contains("history") -> {
                    val qLower = questionAndContext.lowercase()
                    if (qLower.contains("gandhi") || qLower.contains("1857") || qLower.contains("19") ||
                        qLower.contains("congress") || qLower.contains("act of") || qLower.contains("british") ||
                        qLower.contains("ગાંધી") || qLower.contains("गाँधी") || qLower.contains("आन्दोलन")
                    ) {
                        "Modern History"
                    } else {
                        "Art & Culture"
                    }
                }
                lowerExp.contains("polity") || lowerExp.contains("constitution") || lowerExp.contains("રાજવ્યવસ્થા") ||
                    lowerExp.contains("બંધારણ") || lowerExp.contains("राजव्यवस्था") -> "Polity"
                lowerExp.contains("econ") || lowerExp.contains("અર્થ") || lowerExp.contains("अर्थ") -> "Economics"
                lowerExp.contains("geo") || lowerExp.contains("ભૂગોળ") || lowerExp.contains("भूगोल") -> "Geography"
                lowerExp.contains("env") || lowerExp.contains("ecol") || lowerExp.contains("પર્યાવરણ") ||
                    lowerExp.contains("पर्यावरण") -> "Environment"
                lowerExp.contains("sci") || lowerExp.contains("tech") || lowerExp.contains("વિજ્ઞાન") ||
                    lowerExp.contains("विज्ञान") -> "Science & Technology"
                lowerExp.contains("agri") || lowerExp.contains("કૃષિ") || lowerExp.contains("कृषि") -> "Agriculture"
                lowerExp.contains("ir") || lowerExp.contains("international") || lowerExp.contains("આંતરરાષ્ટ્રીય") -> "International Relations"
                lowerExp.contains("gov") || lowerExp.contains("શાસન") -> "Governance"
                lowerExp.contains("ethic") || lowerExp.contains("નીતિ") -> "Ethics"
                lowerExp.contains("misc") || lowerExp.contains("current") || lowerExp.contains("off") -> "Off Topics"
                else -> null
            }
            if (aliasName != null) {
                subjects.find { it.name.equals(aliasName, true) }?.let { return it.id to it.name }
            }
            subjects.find { it.name.contains(cleanedExplicit, true) || cleanedExplicit.contains(it.name, true) }
                ?.let { return it.id to it.name }
        }

        val combined = "$cleanedExplicit $questionAndContext".lowercase()
        val keywordScores = mapOf(
            "Polity" to listOf("constitution", "article ", "parliament", "fundamental right", "dpsp", "president", "governor", "panchayat", "supreme court", "writ", "amendment", "lok sabha", "rajya sabha", "schedule", "કલમ", "બંધારણ", "સંસદ", "સર્વોચ્ચ", "મૂળભૂત", "संविधान", "अनुच्छेद", "संसद", "राज्यपाल", "न्यायालय"),
            "Economics" to listOf("rbi", "inflation", "gdp", "fiscal", "monetary", "repo", "gst", "bond", "sebi", "fdi", "bop", "currency", "banking", "budget", "ફુગાવો", "બેંક", "નાણાકીય", "અર્થતંત્ર", "મુદ્રા", "मुद्रास्फीति", "बैंक", "राजकोषीय", "जीडीपी", "आरबीआई"),
            "Geography" to listOf("river", "monsoon", "mountain", "plateau", "latitude", "ocean", "current", "strait", "lake", "delta", "glacier", "cyclone", "tropic", "નદી", "પર્વત", "ચોમાસું", "સમુદ્ર", "મહાસાગર", "नदी", "पर्वत", "मानसून", "महासागर", "भूगोल"),
            "Environment" to listOf("biodiversity", "national park", "biosphere", "wildlife", "ramsar", "iucn", "wetland", "climate change", "pollution", "species", "carbon", "tiger reserve", "જૈવવિવિધતા", "રાષ્ટ્રીય ઉદ્યાન", "પર્યાવરણ", "જળવાયુ", "पर्यावरण", "जैव विविधता", "राष्ट्रीय उद्यान", "प्रदूषण"),
            "Modern History" to listOf("gandhi", "congress", "1857", "1905", "1919", "1930", "1942", "quit india", "swadeshi", "viceroy", "governor-general", "simon commission", "cabinet mission", "ગાંધી", "કોંગ્રેસ", "સ્વતંત્રતા", "સત્યાગ્રહ", "गाँधी", "कांग्रेस", "आन्दोलन", "अधिनियम"),
            "Art & Culture" to listOf("temple", "buddhist", "jain", "harappan", "indus valley", "stupa", "bhakti", "sufi", "sculpture", "dance", "painting", "vedic", "maurya", "gupta", "મંદિર", "બૌદ્ધ", "જૈન", "હડપ્પા", "શિલ્પ", "मंदिर", "बौद्ध", "जैन", "स्तूप", "हड़प्पा"),
            "Science & Technology" to listOf("dna", "rna", "crispr", "isro", "satellite", "quantum", "vaccine", "nanotechnology", "blockchain", "semiconductor", "nuclear", "laser", "virus", "ડીએનએ", "ઉપગ્રહ", "ઇસરો", "રસી", "उपग्रह", "इसरो", "टीका", "प्रौद्योगिकी"),
            "Agriculture" to listOf("crop", "msp", "kharif", "rabi", "soil", "irrigation", "fertilizer", "horticulture", "seed", "પાક", "સિંચાઈ", "જમીન", "ખેતી", "ફસલ", "सिंचाई", "मृदा", "फसल", "कृषि"),
            "International Relations" to listOf("united nations", "unsc", "brics", "g20", "asean", "wto", "imf", "nato", "quad", "bilateral", "treaty", "સંયુક્ત રાષ્ટ્ર", "આંતરરાષ્ટ્રીય", "संयुक्त राष्ट्र", "अंतरराष्ट्रीय"),
            "Governance" to listOf("e-governance", "rti", "citizen charter", "niti aayog", "self-help group", "panchayati", "scheme", "yojana", "યોજના", "સુશાસન", "योजना", "सुशासन"),
            "Ethics" to listOf("integrity", "aptitude", "emotional intelligence", "probity", "conflict of interest", "ethical", "નૈતિકતા", "प्रामाणिकता")
        )

        var bestName: String? = null
        var bestScore = 0
        keywordScores.forEach { (subjName, keywords) ->
            val score = keywords.count { combined.contains(it) }
            if (score > bestScore) {
                bestScore = score
                bestName = subjName
            }
        }
        val matched = bestName?.let { name -> subjects.find { it.name.equals(name, true) } }
        return matched?.id to (matched?.name ?: cleanedExplicit)
    }

    fun suggestTopicAndMicrothemes(
        explicitTopic: String,
        questionText: String,
        explanation: String,
        subjectId: Long?,
        microthemes: List<MicrothemeEntity>
    ): Pair<String, List<Long>> {
        val text = "$explicitTopic $questionText $explanation".lowercase()
        val scoped = if (subjectId != null) {
            microthemes.filter { it.subjectId == subjectId }
        } else {
            microthemes
        }
        val matchedIds = scoped.mapNotNull { m ->
            val cleanName = m.name.replace("\"", "").replace("x", " ").replace("X", " ")
            val tokens = cleanName.lowercase()
                .split(Regex("[^a-z0-9\\u0900-\\u097F\\u0A80-\\u0AFF]+"))
                .filter { it.length >= 3 && it !in setOf("and", "the", "other", "misc", "miscellaneous", "various") }
            val hits = tokens.count { tok -> text.contains(tok) }
            if (hits > 0 || (explicitTopic.isNotBlank() && cleanName.contains(explicitTopic, true))) {
                m.id to hits
            } else null
        }.sortedByDescending { it.second }.take(3).map { it.first }

        val resolvedTopic = explicitTopic.trim().ifBlank {
            scoped.firstOrNull { it.id in matchedIds }?.name?.replace("\"", "") ?: ""
        }
        return resolvedTopic to matchedIds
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

    fun findDuplicateMatch(
        draft: OfflinePyqDraft,
        existingQuestions: List<PyqQuestionEntity>,
        earlierDrafts: List<OfflinePyqDraft>
    ): Pair<Long?, String>? {
        val draftNormStem = normalizeForCompare(draft.questionText)
        if (draftNormStem.length < 12) return null

        val draftHash = computeNormalizedHash(draft.questionText, draft.optionA, draft.optionB)
        for (eq in existingQuestions) {
            if (eq.contentHash == draftHash) {
                return eq.id to "ડેટાબેઝમાં સમાન પ્રશ્ન પહેલેથી છે (ID #${eq.id})"
            }
            val eqNormStem = normalizeForCompare(eq.questionText)
            if (eqNormStem == draftNormStem) {
                return eq.id to "પ્રશ્નનું લખાણ ડેટાબેઝના પ્રશ્ન #${eq.id} જેવું જ છે"
            }
            if (draft.examYear > 0 && eq.examYear == draft.examYear && tokenOverlapRatio(draftNormStem, eqNormStem) >= 0.85) {
                return eq.id to "${eq.examYear} ના પ્રશ્ન #${eq.id} સાથે ${"%.0f".format(tokenOverlapRatio(draftNormStem, eqNormStem) * 100)}% સમાનતા"
            }
            if (tokenOverlapRatio(draftNormStem, eqNormStem) >= 0.92 && draft.optionA.isNotBlank() &&
                normalizeForCompare(draft.optionA) == normalizeForCompare(eq.optionA)
            ) {
                return eq.id to "પ્રશ્ન અને વિકલ્પ (A) ડેટાબેઝ #${eq.id} સાથે મેળ ખાય છે"
            }
        }

        for (prev in earlierDrafts) {
            val prevNorm = normalizeForCompare(prev.questionText)
            if (prevNorm == draftNormStem || tokenOverlapRatio(draftNormStem, prevNorm) >= 0.92) {
                return null to "આ જ બેચમાં પહેલેથી સમાન પ્રશ્ન (#${prev.questionNumber.ifBlank { prev.tempId }}) આવેલ છે"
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
