package com.example.data.seed

/**
 * Pure-Kotlin classifier that maps questions belonging to microthemes of the
 * Reasoning (`તર્ક`) subject under `અભ્યાસ` to the most compatible microtheme(s)
 * of the `CSAT` subject (52 built-in Gujarati microthemes, ids 1501..1552).
 *
 * Key design principles:
 * 1. Content-first classification: inspects verbatim question text, options,
 *    explanation, topicName, and linked Reasoning microtheme names (Gujarati,
 *    Hindi, and English) so mislabeled bank rows still land in their true CSAT topic.
 * 2. Strict compatibility: genuinely non-reasoning / pure GS-GK noise returns
 *    `null` so unrelated questions placed in `તર્ક` never pollute `CSAT`.
 * 3. No false-positive substring traps: avoids matching `ખોટ` inside `ખોટી`,
 *    `પૂરતી` inside `અપૂરતી`, bare Hindi `नल`, bare Gujarati `નાના`/`નાની`/`મે `,
 *    or `::` inside Odd One Out options.
 */
object ReasoningToCsatClassifier {

    data class CsatMicrothemeMatch(
        val primaryName: String,
        val secondaryNames: List<String> = emptyList(),
        val reason: String = ""
    )

    /** Exact canonical Gujarati names of all 52 built-in CSAT microthemes (1501..1552). */
    val CSAT_MICROTHEME_NAMES: Set<String> = setOf(
        "સંખ્યા પ્રણાલી",
        "ઉંમર સંબંધિત",
        "લઘુત્તમ અને મહાનતમ ગુણાંક",
        "ટકાવારી",
        "સરેરાશ",
        "નફો અને નુકસાન",
        "સમય અને કાર્ય",
        "પાઇપ અને ટાંકી",
        "ગુણોત્તર અને પ્રમાણ",
        "મિશ્રણ સંબંધિત",
        "સમય અને અંતર",
        "ટ્રેન સંબંધિત",
        "હોડી અને પ્રવાહ",
        "રેસ",
        "સાદું વ્યાજ",
        "ચક્રવૃદ્ધિ વ્યાજ",
        "ક્રમચયો અને સંયોજનો",
        "સંભાવના",
        "વિસ્તાર",
        "વોલ્યુમ",
        "ડેટા અર્થઘટન",
        "ડેટા પર્યાપ્તતા",
        "ગદ્યાંશ",
        "કેલેન્ડર",
        "ઘડિયાળ",
        "દિશા પરીક્ષણ",
        "કોડિંગ-ડીકોડિંગ",
        "શ્રેણી",
        "કોયડો",
        "મીટીંગની વ્યવસ્થા",
        "આલ્ફાબેટ ટેસ્ટ",
        "સામ્યતા",
        "વર્ગીકરણ",
        "લોહીના સંબંધો",
        "ક્રમ અને ક્રમાંકન",
        "અંકગણિત તર્ક",
        "ગુમ થયેલ શબ્દ",
        "શબ્દોની ગોઠવણી",
        "સરળીકરણ",
        "શબ્દ રચના કસોટી",
        "ડાઇસ",
        "ઘન અને ઘનાકાર",
        "લોજિકલ વેન ડાયાગ્રામ",
        "આકારોની ગણતરી",
        "ડાયાગ્રામ શ્રેણી",
        "અરીસો અને પાણીનું પ્રતિબિંબ",
        "કાગળ કાપવા અને ફોલ્ડ કરવા",
        "(વાજબી) સિલોજીઝમ",
        "વિધાન અને નિષ્કર્ષ",
        "વિધાન અને તર્ક",
        "વિધાન અને ધારણા",
        "નિવેદનો અને ક્રિયાઓ"
    )

    /** True when a subject's name/Gujarati name/English alias identifies the Reasoning (`તર્ક`) subject. */
    fun isReasoningSubjectLabel(
        name: String,
        gujaratiName: String = "",
        englishAlias: String = ""
    ): Boolean {
        val tokens = buildList {
            name.split(",", "/", "|").forEach { add(it) }
            gujaratiName.split(",", "/", "|").forEach { add(it) }
            englishAlias.split(",", "/", "|").forEach { add(it) }
        }
        return tokens.any { raw ->
            val norm = raw.trim().lowercase().replace(Regex("\\s+"), " ")
            norm == "તર્ક" ||
                norm == "તર્કશાસ્ત્ર" ||
                norm == "તાર્કિક ક્ષમતા" ||
                norm == "રિઝનિંગ" ||
                norm == "રીઝનિંગ" ||
                norm == "reasoning" ||
                norm == "logical reasoning" ||
                norm == "logic" ||
                norm == "general intelligence and reasoning"
        }
    }

    /** True when a microtheme label (name / English alias) identifies a Reasoning (`તર્ક`) topic. */
    fun isReasoningMicrothemeLabel(name: String, englishAlias: String = ""): Boolean {
        val normName = normalize(name)
        if (normName.isBlank()) return false
        val aliases = englishAlias.split(",").map { normalize(it) }.filter { it.isNotBlank() }
        val combined = "$normName ${aliases.joinToString(" ")}".trim()
        return matchesAny(
            combined,
            REASONING_MICROTHEME_PATTERNS
        )
    }

    /**
     * Strict reasoning-microtheme matcher for microthemes outside the Reasoning (`તર્ક`)
     * and `CSAT` subjects (e.g. orphaned subject-less reasoning microthemes). Avoids broad
     * single-word names like `વિસ્તાર` (Geography) or `શ્રેણી` (History/Literature).
     */
    fun isUnambiguousReasoningMicrothemeLabel(name: String, englishAlias: String = ""): Boolean {
        val normName = normalize(name)
        if (normName.isBlank()) return false
        val aliases = englishAlias.split(",").map { normalize(it) }.filter { it.isNotBlank() }
        val combined = "$normName ${aliases.joinToString(" ")}".trim()
        return matchesAny(
            combined,
            UNAMBIGUOUS_REASONING_MICROTHEME_PATTERNS
        )
    }

    private val UNAMBIGUOUS_REASONING_MICROTHEME_PATTERNS: List<Regex> = listOf(
        Regex("દિશા\\s*(કસોટી|પરીક્ષણ|અને\\s*અંતર)"),
        Regex("કોયડા?"),
        Regex("બેઠક\\s*વ્યવસ્થા|વર્તુળાકાર\\s*બેઠક"),
        Regex("ન્યાયવાક્ય|સિલોજીઝમ"),
        Regex("લોહીના\\s*સંબંધ|સગાઈ\\s*અને\\s*કુટુંબ|સંબંધોનો\\s*આંબો"),
        Regex("ઉંમર\\s*(આધારિત|સંબંધિત)"),
        Regex("સમય\\s*અને\\s*કાર્ય"),
        Regex("પાઇપ\\s*અને\\s*ટાંકી"),
        Regex("ઝડપ,?\\s*અંતર\\s*અને\\s*સમય"),
        Regex("ટ્રેન\\s*સંબંધિત|હોડી\\s*અને\\s*પ્રવાહ"),
        Regex("ચક્રવૃદ્ધિ\\s*વ્યાજ|સાદું\\s*અને\\s*ચક્રવૃદ્ધિ"),
        Regex("ક્રમચયો|સંયોજનો|સંભાવના"),
        Regex("કેલેન્ડર\\s*અને\\s*તારીખ"),
        Regex("કોડિંગ-?ડીકોડિંગ|કોડિંગ-?ડિકોડિંગ"),
        Regex("જુદું\\s*પડતું\\s*શોધો"),
        Regex("ક્રમ\\s*અને\\s*(ક્રમાંકન|ઊંચાઈ)"),
        Regex("શબ્દોની\\s*ગોઠવણી|શબ્દ\\s*રચના\\s*કસોટી|તાર્કિક\\s*અને\\s*અતાર્કિક"),
        Regex("વેન\\s*આકૃતિ|લોજિકલ\\s*વેન|પરસ્પર\\s*સંબંધોને\\s*યોગ્ય\\s*રીતે\\s*દર્શાવતી|ચાર\\s*આકૃતિઓ.*સંબંધોને.*દર્શાવતી"),
        Regex("આલ્ફાબેટ\\s*ટેસ્ટ|અંકગણિત\\s*તર્ક|કોષ્ટક\\s*આધારિત"),
        Regex("ડાઇસ|પાસો|કાગળ\\s*કાપવા|પેપર\\s*કટિંગ|અરીસો\\s*અને\\s*પાણી"),
        Regex("\\b(direction\\s*(test|sense)|logical\\s*reasoning|seating\\s*arrangement|blood\\s*relations?|syllogism|coding[- ]?decoding|venn\\s*diagram|data\\s*interpretation|data\\s*sufficiency|time\\s*and\\s*work|pipe\\s*and\\s*cistern|odd\\s*one\\s*out)\\b")
    )

    private val REASONING_MICROTHEME_PATTERNS: List<Regex> = listOf(
        Regex("દિશા\\s*(કસોટી|પરીક્ષણ|અને\\s*અંતર)"),
        Regex("કોયડા?"),
        Regex("બેઠક\\s*વ્યવસ્થા|વર્તુળાકાર\\s*બેઠક"),
        Regex("ન્યાયવાક્ય|સિલોજીઝમ"),
        Regex("લોહીના\\s*સંબંધ|સગાઈ\\s*અને\\s*કુટુંબ|સંબંધોનો\\s*આંબો"),
        Regex("ઉંમર\\s*(આધારિત|સંબંધિત)"),
        Regex("ટકાવારી"),
        Regex("સરેરાશ"),
        Regex("નફો|ખોટ\\s*અને\\s*મિશ્રણ|મિશ્રણ"),
        Regex("ગુણોત્તર|ભાગીદારી"),
        Regex("સમય\\s*અને\\s*કાર્ય"),
        Regex("પાઇપ\\s*અને\\s*ટાંકી|ટાંકી"),
        Regex("ઝડપ,?\\s*અંતર\\s*અને\\s*સમય|સમય\\s*અને\\s*અંતર"),
        Regex("ટ્રેન\\s*સંબંધિત"),
        Regex("હોડી\\s*અને\\s*પ્રવાહ"),
        Regex("રેસ"),
        Regex("સાદું\\s*અને\\s*ચક્રવૃદ્ધિ\\s*વ્યાજ|ચક્રવૃદ્ધિ\\s*વ્યાજ|સાદું\\s*વ્યાજ"),
        Regex("ક્રમચયો|સંયોજનો|સંભાવના"),
        Regex("ક્ષેત્રફળ|વિકર્ણ|ઘનફળ|વોલ્યુમ"),
        Regex("કેલેન્ડર|સમય,\\s*ઘડિયાળ"),
        Regex("કોડિંગ|ડીકોડિંગ|ડિકોડિંગ|સાંકેતિક\\s*ભાષા\\s*અને\\s*શબ્દ"),
        Regex("શ્રેણી|અસમાનતા"),
        Regex("સામ્યતા|જુદું\\s*પડતું|odd\\s*one\\s*out|વર્ગીકરણ"),
        Regex("ક્રમ\\s*અને\\s*(ક્રમાંકન|ઊંચાઈ)"),
        Regex("શબ્દોની\\s*ગોઠવણી|શબ્દ\\s*રચના|તાર્કિક\\s*અને\\s*અતાર્કિક"),
        Regex("વેન\\s*આકૃતિ|લોજિકલ\\s*વેન|પરસ્પર\\s*સંબંધોને\\s*યોગ્ય\\s*રીતે\\s*દર્શાવતી"),
        Regex("આલ્ફાબેટ\\s*ટેસ્ટ|સરળીકરણ|ગુમ\\s*થયેલ\\s*શબ્દ"),
        Regex("કોષ્ટક\\s*આધારિત|માહિતી\\s*વિશ્લેષણ|ડેટા\\s*અર્થઘટન|ડેટા\\s*પર્યાપ્તતા"),
        Regex("તાર્કિક\\s*નિષ્કર્ષ|વિધાન\\s*અને\\s*(નિષ્કર્ષ|તર્ક|ધારણા)"),
        Regex("અંકગણિત\\s*તર્ક|વ્યવહારુ\\s*ગણતરી|એકમ\\s*પદ્ધતિ"),
        Regex("સંખ્યા\\s*(પદ્ધતિ|પ્રણાલી|શ્રેણી)|અવિભાજ્ય\\s*સંખ્યાઓ"),
        Regex("ડાઇસ|પાસો|ઘન\\s*અને\\s*ઘનાકાર|આકારોની\\s*ગણતરી|ડાયાગ્રામ\\s*શ્રેણી"),
        Regex("અરીસો\\s*અને\\s*પાણી|પ્રતિબિંબ|કાગળ\\s*કાપવા|પેપર\\s*કટિંગ"),
        Regex("પરિચ્છેદ|ગદ્યાંશ|ચાર\\s*આકૃતિઓ.*સંબંધોને.*દર્શાવતી"),
        Regex("\\b(direction\\s*(test|sense)|reasoning|logical\\s*reasoning|puzzle|seating\\s*arrangement|blood\\s*relations?|syllogism|coding[- ]?decoding|series|calendar|odd\\s*one\\s*out|analogy|classification|order\\s*and\\s*ranking|alphabet\\s*test|venn\\s*diagram|data\\s*interpretation|data\\s*sufficiency|percentage|average|profit\\s*and\\s*loss|ratio\\s*and\\s*proportion|mixture|time\\s*and\\s*work|pipe\\s*and\\s*cistern|time\\s*and\\s*distance|problems\\s*on\\s*trains|boat\\s*and\\s*stream|races?|simple\\s*interest|compound\\s*interest|permutation|probability|area|volume|number\\s*system|simplification|word\\s*(formation|order|arrangement)|arithmetic\\s*reasoning|dice|paper\\s*cutting|mirror\\s*and\\s*water|counting\\s*figures|statement\\s*and\\s*(conclusion|argument|assumption)|cause\\s*and\\s*effect)\\b")
    )

    private val EXPLICIT_REASONING_MICRO_PATTERNS: List<Regex> = listOf(
        Regex("દિશા"),
        Regex("કોયડ"),
        Regex("બેઠક"),
        Regex("સિલોજ|ન્યાયવાક્ય"),
        Regex("લોહીના\\s*સંબંધ|સંબંધોનો\\s*આંબો|સગાઈ\\s*અને\\s*કુટુંબ"),
        Regex("ઉંમર"),
        Regex("ટકાવારી"),
        Regex("સરેરાશ"),
        Regex("નફો|ખોટ\\s*અને\\s*મિશ્રણ|મિશ્રણ"),
        Regex("ગુણોત્તર|ભાગીદારી"),
        Regex("સમય\\s*અને\\s*કાર્ય"),
        Regex("પાઇપ|ટાંકી"),
        Regex("સમય\\s*અને\\s*અંતર|ઝડપ,\\s*અંતર|ટ્રેન|હોડી|રેસ"),
        Regex("વ્યાજ"),
        Regex("ક્રમચય|સંયોજન|સંભાવના"),
        Regex("ક્ષેત્રફળ|વિકર્ણ|વિસ્તાર|વોલ્યુમ|ઘનફળ"),
        Regex("કેલેન્ડર"),
        Regex("કોડિંગ|ડીકોડિંગ|ડિકોડિંગ|સાંકેતિક\\s*ભાષા"),
        Regex("શ્રેણી|અસમાનતા|સામ્યતા|વર્ગીકરણ|જુદું\\s*પડતું"),
        Regex("ક્રમ\\s*અને\\s*(ક્રમાંક|ઊંચાઈ)"),
        Regex("શબ્દોની\\s*ગોઠવણી|શબ્દ\\s*રચના|તાર્કિક\\s*અને\\s*અતાર્કિક"),
        Regex("વેન|આલ્ફાબેટ|સરળીકરણ"),
        Regex("ડેટા\\s*અર્થઘટન|માહિતી\\s*વિશ્લેષણ|કોષ્ટક\\s*આધારિત|ડેટા\\s*પર્યાપ્તતા|પર્યાપ્તતા"),
        Regex("નિષ્કર્ષ|ધારણા"),
        Regex("નિવેદનો અને ક્રિયાઓ|statements and actions|कथन और कार्यवाही"),
        Regex("અંકગણિત|સંખ્યા|એકમ\\s*પદ્ધતિ|વ્યવહારુ\\s*ગણતરી"),
        Regex("તર્ક(?:શાસ્ત્ર)?\\s*પ્રશ્ન|તાર્કિક\\s*પ્રશ્ન|રિઝનિંગ\\s*પ્રશ્ન"),
        Regex("ડાઇસ|પાસો|ઘન\\s*અને\\s*ઘનાકાર|આકારોની\\s*ગણતરી|પ્રતિબિંબ|કાગળ\\s*કાપવા"),
        Regex("ચાર\\s*આકૃતિઓ|આકૃતિઓ.*સંબંધોને.*દર્શાવતી|પરસ્પર\\s*સંબંધોને\\s*યોગ્ય\\s*રીતે"),
        Regex("\\b(direction|reasoning|logical|puzzle|seating|blood\\s*relation|syllogism|coding|series|calendar|odd\\s*one\\s*out|analogy|classification|ranking|alphabet|venn|data\\s*interpretation|data\\s*sufficiency|percentage|average|profit|ratio|mixture|time\\s*and\\s*work|pipe|simple\\s*interest|compound\\s*interest|area|volume|permutation|probability|number\\s*system|simplification|word\\s*formation|word\\s*order|arithmetic|dice|cube|mirror|paper\\s*cutting|counting\\s*figures|statement\\s*and|conclusion|assumption|argument)\\b")
    )

    private val GK_NOISE_PATTERNS: List<Regex> = listOf(
        Regex("ભારતીય\\s*બંધારણ"),
        Regex("ઘડતર\\s*સમિતિ|સંવિધાન\\s*સભા"),
        Regex("સ્વતંત્રતા\\s*સેનાની"),
        Regex("મુઘલ"),
        Regex("ગાંધીજી"),
        Regex("પ્રધાનમંત્રી"),
        Regex("રાષ્ટ્રપતિની\\s*ચૂંટણી"),
        Regex("લોકસભાના\\s*(પ્રથમ|સ્પીકર|અધ્યક્ષ|સભ્યોની\\s*સંખ્યા)|રાજ્યસભાના\\s*(પ્રથમ|સ્પીકર|અધ્યક્ષ|સભ્યોની\\s*સંખ્યા)"),
        Regex("કેટલા\\s*રાજ્યો\\s*છે|કેન્દ્રશાસિત\\s*પ્રદેશ"),
        Regex("અનુચ્છેદ\\s*\\d+"),
        Regex("સ્થાપના\\s*થઈ"),
        Regex("કોણે\\s*લખ્યું"),
        Regex("નવલકથા"),
        Regex("કયા\\s*જિલ્લામાં|કયા\\s*રાજ્યમાં"),
        Regex("કઈ\\s*નદી|કયા\\s*પર્વત|ખનીજ"),
        Regex("ભારતના\\s*પ્રથમ\\s*વડાપ્રધાન"),
        Regex("ગુજરાતી\\s*ભાષાના\\s*આદ્યકવિ")
    )

    private val STRONG_REASONING_TEXT_CUES: List<Regex> = listOf(
        Regex("\\d+\\s*[%×=+\\-]"),
        Regex("બધા\\s+\\S+.*છે"),
        Regex("કોડમાં|કોડ\\s*ભાષા"),
        Regex("દિશામાં|ઉત્તર\\s*તરફ"),
        Regex("લોહીના\\s*સંબંધ|ભાઈઓ\\s*છે|પિતા\\s*છે")
    )

    private val RC_GUARD_PATTERNS: List<Regex> = listOf(
        Regex("उपर्युक्त|परिच्छेद|अनुच्छेद|गद्यांश|लेखक\\s*(के|का|ने)"),
        Regex("પરિચ્છેદના\\s*આધારે|લેખકના|પરિચ્છેદમાં|પેસેજ"),
        Regex("\\bpassage\\s*above\\b|\\bauthor\\s+of\\s*the\\s*passage\\b|\\bauthor\\s*implies\\b")
    )

    private val RC_EXCLUDE_PATTERNS: List<Regex> = listOf(
        Regex("કોષ્ટકમાં|નીચે\\s*આપેલ\\s*કોષ્ટક"),
        Regex("પ્રશ્ન\\s*\\d+\\s*[-–—]\\s*\\d+")
    )

    private val HIGH_PRECISION_MICRO_HINTS: List<Pair<Regex, String>> = listOf(
        Regex("સંબંધોનો\\s*આંબો|સગાઈ\\s*અને\\s*કુટુંબ|\\bblood\\s*relations?\\b") to "લોહીના સંબંધો",
        Regex("ચાર\\s*આકૃતિઓ.*સંબંધોને.*દર્શાવતી|પરસ્પર\\s*સંબંધોને\\s*યોગ્ય\\s*રીતે|સમૂહ\\s*અને\\s*વેન|\\blogical\\s*venn\\b") to "લોજિકલ વેન ડાયાગ્રામ",
        Regex("તાર્કિક\\s*અને\\s*અતાર્કિક|શબ્દકોશ\\s*પ્રમાણે\\s*ગોઠવો|\\bword\\s*(order|arrangement)\\b") to "શબ્દોની ગોઠવણી",
        Regex("આપેલા\\s*પ્રશ્ન\\s*શબ્દમાંથી|\\bword\\s*formation\\b") to "શબ્દ રચના કસોટી",
        Regex("જુદું\\s*પડતું\\s*શોધો|વર્ગીકરણ\\s*અને\\s*અલગ\\s*પડતું|\\bodd\\s*one\\s*out\\b") to "વર્ગીકરણ",
        Regex("વર્તુળાકાર\\s*બેઠક|બેઠક\\s*વ્યવસ્થા|\\bseating\\s*arrangement\\b") to "મીટીંગની વ્યવસ્થા",
        Regex("દિશા\\s*કસોટી|દિશા\\s*પરીક્ષણ|દિશા\\s*અને\\s*અંતર|\\bdirection\\s*(test|sense)\\b") to "દિશા પરીક્ષણ",
        Regex("કોડિંગ-?ડીકોડિંગ|કોડિંગ-?ડિકોડિંગ|\\bcoding[- ]?decoding\\b") to "કોડિંગ-ડીકોડિંગ"
    )

    private val MICRO_EXACT_FALLBACKS: List<Pair<Regex, String>> = listOf(
        Regex("દિશા\\s*કસોટી|દિશા\\s*પરીક્ષણ|દિશા\\s*અને\\s*અંતર") to "દિશા પરીક્ષણ",
        Regex("કોયડા|કોયડો") to "કોયડો",
        Regex("બેઠક\\s*વ્યવસ્થા|વર્તુળાકાર\\s*બેઠક|મીટીંગની\\s*વ્યવસ્થા") to "મીટીંગની વ્યવસ્થા",
        Regex("ન્યાયવાક્ય|સિલોજીઝમ") to "(વાજબી) સિલોજીઝમ",
        Regex("કેલેન્ડર") to "કેલેન્ડર",
        Regex("લોહીના\\s*સંબંધો|સગાઈ\\s*અને\\s*કુટુંબ") to "લોહીના સંબંધો",
        Regex("ટકાવારી") to "ટકાવારી",
        Regex("સરેરાશ") to "સરેરાશ",
        Regex("ઉંમર\\s*આધારિત|ઉંમર\\s*સંબંધિત") to "ઉંમર સંબંધિત",
        Regex("સમય\\s*અને\\s*કાર્ય") to "સમય અને કાર્ય",
        Regex("સંખ્યા\\s*પદ્ધતિ|સંખ્યા\\s*પ્રણાલી") to "સંખ્યા પ્રણાલી",
        Regex("શ્રેણી") to "શ્રેણી",
        Regex("કોડિંગ") to "કોડિંગ-ડીકોડિંગ",
        Regex("ક્રમ\\s*અને\\s*ક્રમાંકન|ક્રમ\\s*અને\\s*ઊંચાઈ") to "ક્રમ અને ક્રમાંકન",
        Regex("વર્ગીકરણ") to "વર્ગીકરણ",
        Regex("સામ્યતા") to "સામ્યતા",
        Regex("ડેટા\\s*પર્યાપ્તતા") to "ડેટા પર્યાપ્તતા",
        Regex("ડેટા\\s*અર્થઘટન|કોષ્ટક\\s*આધારિત") to "ડેટા અર્થઘટન",
        Regex("વિસ્તાર|ક્ષેત્રફળ") to "વિસ્તાર",
        Regex("અંકગણિત\\s*તર્ક|વ્યવહારુ\\s*ગણતરી") to "અંકગણિત તર્ક",
        Regex("પરિચ્છેદ|ગદ્યાંશ") to "ગદ્યાંશ",
        Regex("વેન") to "લોજિકલ વેન ડાયાગ્રામ"
    )

    /**
     * Classifies a question from the Reasoning (`તર્ક`) subject into its most compatible
     * CSAT microtheme(s). Returns `null` if the question is not compatible with CSAT
     * (e.g. an unrelated GS/GK question placed inside a Reasoning microtheme).
     */
    fun classify(
        questionText: String,
        options: List<String> = emptyList(),
        explanation: String = "",
        topicName: String = "",
        linkedMicrothemeNames: List<String> = emptyList()
    ): CsatMicrothemeMatch? {
        val q = normalize(questionText)
        val qo = normalize(buildString {
            append(questionText)
            if (options.isNotEmpty()) {
                append(' ')
                append(options.joinToString(" "))
            }
        })
        val ml = normalize(buildString {
            append(topicName)
            if (linkedMicrothemeNames.isNotEmpty()) {
                append(' ')
                append(linkedMicrothemeNames.joinToString(" "))
            }
        })
        val expl = normalize(explanation)

        val hasExplicitReasoningMicro = matchesAny(ml, EXPLICIT_REASONING_MICRO_PATTERNS)

        // 0. Reject pure GS/GK noise placed inside any તર્ક microtheme
        if (matchesAny(q, GK_NOISE_PATTERNS) && !matchesAny(qo, STRONG_REASONING_TEXT_CUES)) {
            return null
        }

        // 0.5 Long Reading Comprehension passage guard (Hindi/Gujarati/English CSAT RC)
        if (q.length > 420 && matchesAny(q, RC_GUARD_PATTERNS) && !matchesAny(qo, RC_EXCLUDE_PATTERNS)) {
            return CsatMicrothemeMatch("ગદ્યાંશ", reason = "long reading comprehension passage")
        }

        // 1. High-precision content overrides BEFORE microtheme hints
        if (matchesAny(qo, listOf(
                Regex("ખાનું\\s*1.*ખાનું\\s*2"),
                Regex("નીચેના\\s*કોષ્ટકમાં\\s*પ્રશ્નાર્થ\\s*\\(\\?\\)\\s*ની\\s*જગ્યા"),
                Regex("નીચેની\\s*આકૃતિમાં\\s*[“\"]\\?[”\"]\\s*જગ્યા"),
                Regex("કોષ્ટકમાં.*\\?\\s*ચિહ્ન")
            )) && !containsAny(qo, listOf("ક્ષેત્રફળ", "પરિમિતિ", "લંબચોરસની લંબાઈ"))
        ) {
            return CsatMicrothemeMatch("ઘડિયાળ", reason = "visual pattern table ?")
        }

        if (matchesAny(qo, listOf(
                Regex("randomly.*સીટ"),
                Regex("ફક્ત\\s*છ\\s*રીતો.*સાચી\\s*સીટ|બરાબર\\s*બે\\s*લોકો\\s*તેમની\\s*સાચી\\s*સીટ")
            ))
        ) {
            return CsatMicrothemeMatch(
                primaryName = "ક્રમચયો અને સંયોજનો",
                secondaryNames = listOf("મીટીંગની વ્યવસ્થા"),
                reason = "seat derangement combinatorics"
            )
        }

        if (matchesAny(qo, listOf(
                Regex("બાંકડા.*ત્રિકોણ|બેન્ચને\\s*શિરોબિંદુ|કોઈપણ\\s*ત્રણ.*શિરોબિંદુ|ત્રિકોણ\\s*બની\\s*શકે|કેટલા\\s*ત્રિકોણ")
            ))
        ) {
            return CsatMicrothemeMatch(
                primaryName = "ક્રમચયો અને સંયોજનો",
                secondaryNames = listOf("આકારોની ગણતરી"),
                reason = "triangle combination count"
            )
        }

        if (matchesAny(qo, listOf(
                Regex("વિષાણુ.*બમણી|વાયરસ.*બમણા|દર\\s*\\d+\\s*મિનિટે\\s*બમણી")
            ))
        ) {
            return CsatMicrothemeMatch("અંકગણિત તર્ક", reason = "doubling growth arithmetic")
        }

        if (matchesAny(qo, listOf(
                Regex("સમાન\\s*જૂથોમાં\\s*વહેંચ|કોઈ\\s*પણ\\s*વ્યક્તિ\\s*ન\\s*બચે|સંપૂર્ણ\\s*વિભાજ્ય|વિભાજ્ય\\s*હોય|નજીકના\\s*પૂર્ણાંક\\s*વડે\\s*વિભાજ્ય|વડે\\s*વિભાજીત|વિભાજીત\\s*થાય|વિભાજિત\\s*થાય|નિઃશેષ\\s*ભાગી")
            ))
        ) {
            return CsatMicrothemeMatch("લઘુત્તમ અને મહાનતમ ગુણાંક", reason = "divisibility / LCM-HCF")
        }

        if (matchesAny(qo, listOf(
                Regex("એકાંતરા\\s*દિવસે.*પૂર્ણ\\s*કરી\\s*શકે|સોમવારે\\s*કામ\\s*કરે\\s*છે|5\\s*સમાન\\s*ઓવન|પ્રિન્ટર.*છાપવાનું|છાપવાનું\\s*કાર્ય")
            ))
        ) {
            return CsatMicrothemeMatch("સમય અને કાર્ય", reason = "alternate-day / ovens / printers work")
        }

        if (matchesAny(qo, listOf(
                Regex("ઘડિયાળ.*દિશામાં|ઊલટી\\s*ઘડિયાળ|સમય\\s*બતાવે\\s*છે|ટ્રેન.*વાગ્યે.*પહોંચવાનો\\s*સમય|સવારે\\s*\\d+.*પહોંચ્યા|કલાકમાં\\s*\\d+\\s*મિનિટ\\s*બાકી")
            ))
        ) {
            return CsatMicrothemeMatch("અંકગણિત તર્ક", reason = "clock / time arithmetic")
        }

        // 2. Explicit dedicated microtheme names (high-precision Bakul Patel & standard CSAT topics)
        for ((pattern, target) in HIGH_PRECISION_MICRO_HINTS) {
            if (pattern.containsMatchIn(ml)) {
                if (target == "વર્ગીકરણ" && Regex("\\S+\\s*:\\s*\\S+\\s*::\\s*\\S+\\s*:\\s*\\?").containsMatchIn(q)) {
                    return CsatMicrothemeMatch("સામ્યતા", listOf("વર્ગીકરણ"), "analogy inside odd-one-out")
                }
                if (target == "મીટીંગની વ્યવસ્થા" && containsAny(qo, listOf("પૂરતું છે", "પર્યાપ્ત છે"))) {
                    break
                }
                return CsatMicrothemeMatch(target, reason = "explicit microtheme '$target'")
            }
        }

        if (matchesAny(ml, listOf(Regex("કોષ્ટક\\s*આધારિત|ડેટા\\s*અર્થઘટન|\\bdata\\s*interpretation\\b")))) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("ટકા|%|ટકાવારી")))) add("ટકાવારી")
                if (containsAny(qo, listOf("સરેરાશ"))) add("સરેરાશ")
                if (matchesAny(qo, listOf(Regex("ચડતા\\s*ક્રમમાં|ઊતરતા\\s*ક્રમમાં|ક્રમમાં\\s*દર્શાવે")))) add("ક્રમ અને ક્રમાંકન")
            }
            return CsatMicrothemeMatch("ડેટા અર્થઘટન", distinct(sec), "explicit DI microtheme")
        }

        if (matchesAny(ml, listOf(Regex("કેલેન્ડર અને તારીખ|કેલેન્ડર|\\bcalendar\\b"))) &&
            matchesAny(qo, listOf(Regex("લીપ\\s*વર્ષ|અધિક\\s*વર્ષ|દિવસ\\s*હતો|દિવસ\\s*હશે|દિવસ\\s*હતી|દિવસ\\s*હશે|સોમવાર|મંગળવાર|બુધવાર|ગુરુવાર|શુક્રવાર|શનિવાર|રવિવાર|તારીખ|મહિનાના|ફેબ્રુઆરી|જાન્યુઆરી|માર્ચ|એપ્રિલ|જૂન|જુલાઈ|ઓગસ્ટ|સપ્ટેમ્બર|ઓક્ટોબર|નવેમ્બર|ડિસેમ્બર")))
        ) {
            return CsatMicrothemeMatch("કેલેન્ડર", reason = "explicit calendar microtheme")
        }

        if (matchesAny(ml, listOf(Regex("ભાગીદારી\\s*વ્યવસાય\\s*અને\\s*ગુણોત્તર|ગુણોત્તર\\s*અને\\s*પ્રમાણ"))) &&
            !containsAny(qo, listOf("મશીન x અને y", "પૂરતું છે", "પર્યાપ્ત છે"))
        ) {
            return CsatMicrothemeMatch("ગુણોત્તર અને પ્રમાણ", reason = "explicit ratio microtheme")
        }

        if (matchesAny(ml, listOf(Regex("સમય\\s*અને\\s*કાર્ય"))) &&
            matchesAny(qo, listOf(Regex("કામ|પૂર્ણ\\s*કર|દિવસમાં|કલાકમાં|કાર્યક્ષમ|પ્રિન્ટર|છાપવાનું|લોટો|અનાજ"))) &&
            !matchesAny(qo, listOf(Regex("ઇનલેટ\\s*પાઇપ|આઉટલેટ\\s*પાઇપ|પાઇપ")))
        ) {
            return CsatMicrothemeMatch("સમય અને કાર્ય", reason = "explicit time-and-work microtheme")
        }

        if (matchesAny(ml, listOf(Regex("ઉંમર\\s*આધારિત|ઉંમર\\s*સંબંધિત"))) &&
            matchesAny(qo, listOf(Regex("ઉંમર|વર્ષનો|વર્ષની|વર્ષ\\s*પછી|વર્ષ\\s*પહેલાં|ગણ્યા")))
        ) {
            return CsatMicrothemeMatch("ઉંમર સંબંધિત", reason = "explicit age microtheme")
        }

        if (matchesAny(ml, listOf(Regex("સરેરાશ|\\baverage\\b"))) &&
            matchesAny(qo, listOf(Regex("સરેરાશ|average|સરવાળો.*અવલોકન")))
        ) {
            val sec = if (matchesAny(qo, listOf(Regex("ખોટી\\s*છે.*સાચી\\s*સંખ્યા|ભૂલથી")))) listOf("સંખ્યા પ્રણાલી") else emptyList()
            return CsatMicrothemeMatch("સરેરાશ", sec, "explicit average microtheme")
        }

        if (matchesAny(ml, listOf(Regex("સાદું\\s*અને\\s*ચક્રવૃદ્ધિ\\s*વ્યાજ|વ્યાજ"))) &&
            matchesAny(qo, listOf(Regex("વ્યાજ|બમણી|બમણો|બમણું|ગણી")))
        ) {
            return if (containsAny(qo, listOf("ચક્રવૃદ્ધિ"))) {
                CsatMicrothemeMatch("ચક્રવૃદ્ધિ વ્યાજ", reason = "explicit compound interest")
            } else {
                CsatMicrothemeMatch("સાદું વ્યાજ", reason = "explicit simple interest")
            }
        }

        if (matchesAny(ml, listOf(Regex("નફો-ખોટ\\s*અને\\s*મિશ્રણ|નફો\\s*અને\\s*નુકસાન|મિશ્રણ")))) {
            if (containsAny(qo, listOf("મિશ્રણ")) && !containsAny(qo, listOf("વેચવાથી તેને કેટલો નફો", "નફો રળવા"))) {
                return CsatMicrothemeMatch("મિશ્રણ સંબંધિત", reason = "explicit mixture")
            }
            if (matchesAny(qo, listOf(Regex("નફો|વેચે\\s*છે|વેચવા|ખરીદે\\s*છે")))) {
                return CsatMicrothemeMatch("નફો અને નુકસાન", reason = "explicit profit and loss")
            }
        }

        if (matchesAny(ml, listOf(Regex("ક્ષેત્રફળ\\s*અને\\s*વિકર્ણ|ક્ષેત્રફળ|વિસ્તાર"))) &&
            matchesAny(qo, listOf(Regex("ક્ષેત્રફળ|વિકર્ણ|પરિમિતિ|લંબચોરસ")))
        ) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("ટકા|%")))) add("ટકાવારી")
                if (matchesAny(qo, listOf(Regex("કેટલા.*બની\\s*શકે|પૂર્ણાંક")))) add("સંખ્યા પ્રણાલી")
            }
            return CsatMicrothemeMatch("વિસ્તાર", distinct(sec), "explicit area microtheme")
        }

        if (matchesAny(ml, listOf(Regex("ઝડપ,\\s*અંતર\\s*અને\\s*સમય|સમય\\s*અને\\s*અંતર"))) &&
            matchesAny(qo, listOf(Regex("ઝડપ|કિમી\\s*પ્રતિ\\s*કલાક|કિમી\\s*પ્રતિ|પ્રવાસ\\s*શરૂ")))
        ) {
            return CsatMicrothemeMatch("સમય અને અંતર", reason = "explicit time and distance")
        }

        // 3. High-signal question text + options rules

        // 3.0 Data Sufficiency (strict: never fires on "અપૂરતી")
        if (matchesAny(qo, listOf(
                Regex("પૂરતું\\s*છે\\.?(?:\\s|$)"),
                Regex("પૂરતા\\s*છે\\.?(?:\\s|$)"),
                Regex("પર્યાપ્ત\\s*છે\\.?(?:\\s|$)"),
                Regex("પર્યાપ્ત\\s*નથી"),
                Regex("વિધાન\\s*[1૧iઇ]\\s*એકલું\\s*પર્યાપ્ત"),
                Regex("વિધાન\\s*[1૧iઇ]\\s*પૂરતું\\s*છે"),
                Regex("જવાબ\\s*આપવા\\s*માટે\\s*પૂરત"),
                Regex("નક્કી\\s*કરી\\s*શકાય\\s*છે|ગણતરી\\s*કરી\\s*શકાય\\s*છે"),
                Regex("(?<!\\p{L})अकेला\\s*पर्याप्त(?!\\p{L})|(?<!\\p{L})पर्याप्त\\s*है\\.?(?:\\s|$)|उत्तर\\s*देने\\s*के\\s*लिए")
            )) && matchesAny(qo, listOf(
                Regex("વિધાન\\s*[1૧iઇ]|નિવેદન[- ]?[1૧iઇ]|શરત\\s*[1૧]|કથન|જવાબ\\s*આપવા\\s*માટે|જવાબ\\s*મેળવવા\\s*માટે|પૂરતું\\s*છે|પૂરતા\\s*છે|પર્યાપ્ત\\s*છે|પર્યાપ્ત\\s*નથી|મશીન\\s*x\\s*અને\\s*y")
            ))
        ) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("ગોળાકાર|વર્તુળાકારે|બેઠક|મોઢું\\s*રાખીને|બેઠા")))) add("મીટીંગની વ્યવસ્થા")
                else if (matchesAny(qo, listOf(Regex("પરિવાર|પિતા|માતા|પુત્ર|ભાઈ|બહેન|પત્ની|સાસુ")))) add("લોહીના સંબંધો")
                else if (matchesAny(qo, listOf(Regex("શ્રેણી|પેટર્નને\\s*અનુસરે")))) add("શ્રેણી")
                else if (matchesAny(qo, listOf(Regex("સૂચિમાંથી\\s*બહાર\\s*પડતો|અલગ\\s*પડતો")))) add("વર્ગીકરણ")
                else if (matchesAny(qo, listOf(Regex("મશીનો|નફાનો|જાળવણી\\s*ખર્ચ")))) {
                    add("નફો અને નુકસાન")
                    add("ગુણોત્તર અને પ્રમાણ")
                } else if (matchesAny(qo, listOf(Regex("પગાર.*ઓછો.*કમાય")))) {
                    add("ક્રમ અને ક્રમાંકન")
                }
            }
            return CsatMicrothemeMatch("ડેટા પર્યાપ્તતા", distinct(sec), "data sufficiency")
        }

        // 3.01 Age/height order asking how many statements needed -> Order & Ranking + DS
        if (containsAny(qo, listOf("કેટલા નિવેદનોની જરૂર છે"))) {
            return CsatMicrothemeMatch("ક્રમ અને ક્રમાંકન", listOf("ડેટા પર્યાપ્તતા"), "order sufficiency count")
        }

        // 3.02 Multi-question Puzzle blocks
        if (matchesAny(qo, listOf(
                Regex("પ્રશ્ન\\s*[0-9૦-૯]+\\s*[-–—]\\s*[0-9૦-૯]+"),
                Regex("પ્રશ્ન\\s*[0-9૦-૯]+\\s*થી\\s*[0-9૦-૯]+"),
                Regex("માટેનો\\s*કોયડો"),
                Regex("કોયડો"),
                Regex("કોયડા\\s*\\(puzzles\\)"),
                Regex("ટોકન.*પાસાર|એક\\s*વર્તુળમાં\\s*બેઠા\\s*છે.*ટોકન"),
                Regex("\\bpuzzle\\b|पहेली")
            ))
        ) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("પરિવાર|પિતા|માતા|પુત્ર|ભાઈ|બહેન|પત્ની|પતિ")))) add("લોહીના સંબંધો")
                else if (matchesAny(qo, listOf(Regex("ટ્રેન|શહેર|સ્ટેશન|ક્રમાંક|પ્રથમ|બીજા")))) add("ક્રમ અને ક્રમાંકન")
                else if (matchesAny(qo, listOf(Regex("શિક્ષક|વિદ્યાર્થી|વિષય")))) add("મીટીંગની વ્યવસ્થા")
                else if (matchesAny(qo, listOf(Regex("શિષ્યવૃત્તિ|સાચું|ખોટું")))) add("વિધાન અને નિષ્કર્ષ")
            }
            return CsatMicrothemeMatch("કોયડો", distinct(sec), "puzzle block")
        }

        // 3.03 Word Formation Test
        if (matchesAny(qo, listOf(
                Regex("શબ્દમાંથી.*ન\\s*બની\\s*શકે|શબ્દમાંથી.*નહીં\\s*બને|આપેલા\\s*શબ્દમાંથી.*બની\\s*શકે"),
                Regex("કયો\\s*.*માંથી\\s*નહીં\\s*બને"),
                Regex("कौन-सा\\s*शब्द.*नहीं\\s*बन"),
                Regex("બનાવી\\s*શકાય")
            ))
        ) {
            return CsatMicrothemeMatch("શબ્દ રચના કસોટી", reason = "word formation")
        }

        // 3.04 Word Arrangement / Order
        if (matchesAny(qo, listOf(
                Regex("અંગ્રેજી\\s*શબ્દોને\\s*શબ્દકોશ|શબ્દકોશ\\s*પ્રમાણે\\s*ગોઠવો|શબ્દકોશમાં\\s*પ્રમાણે"),
                Regex("તાર્કિક\\s*અને\\s*અર્થપૂર્ણ\\s*ક્રમમાં\\s*ગોઠવો|તાર્કિક\\s*અને\\s*અતાર્કિક\\s*વર્ગમાં|તાર્કિક\\s*ક્રમમાં\\s*ગોઠવો"),
                Regex("શબ્દોને.*ક્રમમાં\\s*ગોઠવો|શબ્દોની\\s*ગોઠવણી|વ્યવસ્થિત\\s*ગોઠવણી\\s*ક્રમ"),
                Regex("ઊલટા\\s*ક્રમમાં.*ગોઠવવામાં\\s*આવે|અંગ્રેજી\\s*મૂળાઅક્ષરોમાં\\s*ઊલટા\\s*ક્રમમાં"),
                Regex("अंग्रेजी\\s*शब्दों\\s*को\\s*शब्दकोश|शब्दकोश\\s*के\\s*क्रम|अर्थपूर्ण\\s*क्रम")
            ))
        ) {
            return CsatMicrothemeMatch("શબ્દોની ગોઠવણી", reason = "word arrangement")
        }

        // 3.05 Analogy
        if (Regex("\\S+\\s*:\\s*\\S+\\s*::\\s*\\S+\\s*:\\s*\\?").containsMatchIn(q) ||
            matchesAny(q, listOf(Regex("સામ્યતા|\\banalogy\\b|सादृश्य")))
        ) {
            if (matchesAny(qo, listOf(Regex("driven|eidrvn|જો\\s*.*લખવામાં\\s*આવે\\s*છે|एक\\s*निश्चित\\s*कोड")))) {
                return CsatMicrothemeMatch("કોડિંગ-ડીકોડિંગ", reason = "coding analogy")
            }
            return CsatMicrothemeMatch("સામ્યતા", reason = "analogy")
        }

        // 3.06 Coded Mathematical Operators & Simplification (CSAT 2019 Q74 & 2023 Q24)
        if (matchesAny(qo, listOf(
                Regex("પ્રતીકો\\s*દર્શાવે\\s*છે|ચિહ્નો\\s*દર્શાવે\\s*છે|⊕|નો\\s*અ(?:ર્થ|र्थ)\\s*['\"+×÷\\-]|का\\s*अर्थ\\s*(?:છે|है)"),
                Regex("\\d+\\s*[×*]\\s*\\d+\\s*[×*]\\s*\\d+\\s*=\\s*\\d+"),
                Regex("જો\\s+\\d+\\s*[×*]\\s*\\d+\\s*=\\s*\\d+")
            ))
        ) {
            if (!matchesAny(qo, listOf(Regex("કોડ\\s*ભાષામાં|कोड\\s*भाषा|निश्चित\\s*कोड")))) {
                return CsatMicrothemeMatch("સરળીકરણ", listOf("કોડિંગ-ડીકોડિંગ"), "coded arithmetic simplification")
            }
        }

        // 3.07 Blood Relations (word-safe: no bare નાના/નાની)
        if (matchesAny(qo, listOf(
                Regex("લોહીના\\s*સંબંધ|કુટુંબ\\s*સંબંધ|સગાઈ\\s*અને\\s*કુટુંબ|\\bblood\\s*relations?\\b|रक्त\\s*संबंध"),
                Regex("પિતાની.*પુત્રી|પિતાના.*પુત્ર|માતાના.*પુત્ર|ભાઈની.*પુત્રી|બહેનના.*પુત્ર|પુત્રીનો.*પતિ|પુત્રના.*પિતા"),
                Regex("મામાશ્રી|ફોઈ|કાકા|ભત્રીજ|ભાણેજ|સાસુ|સસરો|દિયર|જેઠ|દેરાણી|નણંદ|ભાભી|પિતામહી|દાદાજી|દાદીજી"),
                Regex("કુટુંબમાં.*સભ્ય|પરિવારમાં.*સભ્ય|સગા-સંબંધી"),
                Regex("किसी\\s*परिवार\\s*की\\s*तस्वीर|तस्वीर\\s*की\\s*ओर\\s*इशारा|फोटो\\s*की\\s*ओर\\s*इशारा")
            ))
        ) {
            return CsatMicrothemeMatch("લોહીના સંબંધો", reason = "blood relations")
        }

        // 3.08 Seating & Meeting Arrangement (CSAT મીટીંગની વ્યવસ્થા 1530)
        if (matchesAny(qo, listOf(
                Regex("બેઠક\\s*વ્યવસ્થા|બેઠકવ્યવસ્થા|ગોળાકાર\\s*ટેબલ|વર્તુળાકારે.*બેઠા"),
                Regex("કેન્દ્ર\\s*તરફ\\s*મોં\\s*કરીને|ઉત્તર\\s*તરફ\\s*મોઢું\\s*રાખીને\\s*બેઠા|ઉત્તર\\s*તરફ\\s*મોં\\s*રાખીને\\s*બેઠા"),
                Regex("પંક્તિમાં\\s*બેઠેલા|હરોળમાં\\s*બેઠેલા|\\bseating\\s*arrangement\\b|\\bcircular\\s*arrangement\\b"),
                Regex("बैठक\\s*व्यवस्था|गोल\\s*मेज|वृत्ताकार")
            ))
        ) {
            return CsatMicrothemeMatch("મીટીંગની વ્યવસ્થા", reason = "seating / meeting arrangement")
        }

        // 3.09 Direction Test
        if (matchesAny(qo, listOf(
                Regex("દિશા\\s*પરીક્ષણ|દિશા\\s*કસોટી"),
                Regex("દિશામાં\\s*(?:ચાલ|ચાલે|જાય|જઈ|ચાલ્યા)|દિશા\\s*તરફ\\s*(?:જાય|ચાલ|વળી)"),
                Regex("ઉત્તર\\s*તરફ\\s*ચાલ|દક્ષિણ\\s*તરફ\\s*ચાલ|પૂર્વ\\s*તરફ\\s*ચાલ|પશ્ચિમ\\s*તરફ\\s*ચાલ"),
                Regex("ડાબી\\s*તરફ\\s*વળી|જમણી\\s*તરફ\\s*વળી|ડાબે\\s*વળે|જમણે\\s*વળે|ડાબી\\s*બાજુ\\s*વળે|જમણી\\s*બાજુ\\s*વળે|જમણી\\s*તરફ\\s*ચાલ"),
                Regex("વાસ્તવિક\\s*દિશા|\\bdirection\\s*(sense|test)\\b"),
                Regex("\\b(?:walks?|travels?|moves?|going)\\b.{0,40}\\b(?:north|south|east|west)\\b.{0,50}\\b(?:turns?\\s+(?:left|right)|facing|direction)\\b|\\bturns?\\s+(?:left|right)\\b.{0,40}\\b(?:north|south|east|west)\\b"),
                Regex("उत्तर\\s*की\\s*ओर.*चल|दक्षिण\\s*की\\s*ओर.*चल|पूर्व\\s*की\\s*ओर.*चल|पश्चिम\\s*की\\s*ओर.*चल")
            ))
        ) {
            return CsatMicrothemeMatch("દિશા પરીક્ષણ", reason = "direction test")
        }

        // 3.10 Logical Venn Diagram (BEFORE Data Interpretation)
        if (matchesAny(qo, listOf(
                Regex("વેન\\s*આકૃતિ|વેન\\s*ડાયાગ્રામ|સમૂહ\\s*અને\\s*વેન|\\bvenn\\s*diagram\\b|वेन\\s*आरेख"),
                Regex("પરસ્પર\\s*સંબંધોને\\s*યોગ્ય\\s*રીતે\\s*દર્શાવતી|ચાર\\s*આકૃતિઓ.*સંબંધોને.*દર્શાવતી")
            )) || (
                matchesAny(qo, listOf(Regex("બંને\\s*વિભાગમાં\\s*કાર્યરત|બંને.*કરે\\s*છે|બંને.*પસંદ\\s*કરે|બંનેમાં\\s*રસ"))) &&
                    matchesAny(qo, listOf(Regex("ટકા|%|કુલ\\s*\\d+|સર્વે|પસંદ\\s*કરે\\s*છે|કરે\\s*છે")))
                )
        ) {
            return CsatMicrothemeMatch("લોજિકલ વેન ડાયાગ્રામ", reason = "logical venn diagram")
        }

        // 3.11 Data Interpretation
        if (matchesAny(qo, listOf(
                Regex("ડેટા\\s*અર્થઘટન|નીચે\\s*આપેલ\\s*કોષ્ટક|કોષ્ટકનો\\s*અભ્યાસ|કોષ્ટકમાં\\s*આપેલ"),
                Regex("5\\s*વિદ્યાર્થીઓએ\\s*5\\s*જુદા\\s*જુદા\\s*વિષયમાં|પાંચેય\\s*વિષયમાં\\s*મેળવેલ\\s*કુલ\\s*ગુણ"),
                Regex("\\bdata\\s*interpretation\\b|नीचे\\s*दी\\s*गई\\s*तालिका|तालिका\\s*का\\s*अध्ययन"),
                Regex("વિભાગમાં\\s*કાર્યરત|વિભાગમાં\\s*કામ\\s*કરતા|પૂર્ણ-સમય\\s*કામ\\s*કરતા\\s*પુરુષ\\s*કર્મચારીઓની\\s*કુલ\\s*સંખ્યા|કર્મચારીઓની\\s*કુલ\\s*સંખ્યા.*વિભાગ|સમગ્રતઃ\\s*પરીક્ષામાં\\s*કેટલા\\s*ટકા\\s*ગુણ")
            ))
        ) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("ટકા|%|ટકાવારી")))) add("ટકાવારી")
                if (containsAny(qo, listOf("સરેરાશ"))) add("સરેરાશ")
                if (matchesAny(qo, listOf(Regex("ચડતા\\s*ક્રમમાં|ઊતરતા\\s*ક્રમમાં|વધુમાં\\s*વધુ|ઓછામાં\\s*ઓછો")))) add("ક્રમ અને ક્રમાંકન")
            }
            return CsatMicrothemeMatch("ડેટા અર્થઘટન", distinct(sec), "data interpretation")
        }

        // 3.12 Calendar & Dates & Leap Years
        if (matchesAny(qo, listOf(
                Regex("કેલેન્ડર|લીપ\\s*વર્ષ|અધિક\\s*વર્ષ|દિવસ\\s*હતો|દિવસ\\s*હશે|દિવસ\\s*હતી|દિવસ\\s*હશે"),
                Regex("સોમવાર|મંગળવાર|બુધવાર|ગુરુવાર|શુક્રવાર|શનિવાર|રવિવાર"),
                Regex("જાન્યુઆરી|ફેબ્રુઆરી|માર્ચ|એપ્રિલ|મે\\s*મહિનો|મે\\s*મહિના|જૂન|જુલાઈ|ઓગસ્ટ|સપ્ટેમ્બર|ઓક્ટોબર|નવેમ્બર|ડિસેમ્બર"),
                Regex("ત્રીજા\\s*શનિવારે|ચોથા\\s*ગુરુવારના|\\bcalendar\\b|\\bleap\\s*year\\b|कैलेंडर|लीप\\s*वर्ष"),
                Regex("सोमवार|मंगलवार|बुधवार|गुरुवार|शुक्रवार|शनिवार|रविवार")
            )) && !matchesAny(qo, listOf(Regex("એકાંતરા\\s*દિવસે|alternate\\s*days|દિવસમાં.*પૂર્ણ\\s*કરી\\s*શકે|દિવસમાં.*પૂર્ણ\\s*કરે")))
        ) {
            return CsatMicrothemeMatch("કેલેન્ડર", reason = "calendar")
        }

        // 3.13 Statement & Argument / Cause & Effect (CSAT વિધાન અને તર્ક 1550)
        if (matchesAny(qo, listOf(
                Regex("કારણ\\s*અને\\s*અસર|કારણ-અસર|સ્વતંત્ર\\s*કારણો|વિધાન\\s*અને\\s*તર્ક"),
                Regex("દલીલ\\s*મજબૂત\\s*છે|દલીલ\\s*નબળી\\s*છે|તર્ક\\s*મજબૂત|તર્ક\\s*નબળો"),
                Regex("\\bstatement\\s*and\\s*argument\\b|\\bcause\\s*and\\s*effect\\b|कथन\\s*और\\s*तर्क|कारण\\s*और\\s*प्रभाव")
            ))
        ) {
            return CsatMicrothemeMatch("વિધાન અને તર્ક", reason = "statement & argument / cause & effect")
        }

        // 3.14 Statement & Conclusion / Syllogism / Assumption / Actions
        if (matchesAny(qo, listOf(
                Regex("બે\\s*નિષ્કર્ષ\\s*i\\s*અને\\s*ii|નિષ્કર્ષ:.*i\\.|નિષ્કર્ષ\\s*i\\s*અનુસરે\\s*છે"),
                Regex("તારણ\\s*કાઢી\\s*શકાય|વિધાન\\s*અને\\s*નિષ્કર્ષ|\\bstatement\\s*and\\s*conclusion\\b"),
                Regex("निष्कर्ष\\s*निकाला\\s*जा|कथन\\s*और\\s*निष्कर्ष")
            ))
        ) {
            return if (matchesAny(qo, listOf(Regex("બધા\\s+.*છે|બધી\\s+.*છે|કેટલાક\\s+.*છે|કોઈ\\s+.*નથી")))) {
                CsatMicrothemeMatch("(વાજબી) સિલોજીઝમ", listOf("વિધાન અને નિષ્કર્ષ"), "syllogism conclusion")
            } else {
                CsatMicrothemeMatch("વિધાન અને નિષ્કર્ષ", reason = "statement and conclusion")
            }
        }

        if (matchesAny(qo, listOf(Regex("સિલોજીઝમ|ન્યાયવાક્ય|\\bsyllogism\\b|न्यायवाक्य"))) || (
            matchesAny(q, listOf(Regex("બધા\\s+\\S+.*છે|બધી\\s+\\S+.*છે|કેટલાક\\s+\\S+.*છે|કોઈ\\s+\\S+.*ન\\S+"))) &&
                matchesAny(qo, listOf(Regex("તારણો:|તારણ:|નિષ્કર્ષ:|નિષ્કર્ષો:|निष्कर्ष")))
                )
        ) {
            return CsatMicrothemeMatch("(વાજબી) સિલોજીઝમ", listOf("વિધાન અને નિષ્કર્ષ"), "syllogism")
        }

        if (matchesAny(qo, listOf(Regex("વિધાન\\s*અને\\s*ધારણા|છુપાયેલી\\s*ધારણા|ધારણા\\s*ગર્ભિત|\\bassumption\\b|कथन\\s*और\\s*पूर्वधारणा")))) {
            return CsatMicrothemeMatch("વિધાન અને ધારણા", reason = "statement and assumption")
        }
        if (matchesAny(qo, listOf(Regex("નિવેદનો\\s*અને\\s*ક્રિયાઓ|કાર્યવાહીનું\\s*પગલું|\\bstatements\\s*and\\s*actions\\b|कथन\\s*और\\s*कार्यवाही")))) {
            return CsatMicrothemeMatch("નિવેદનો અને ક્રિયાઓ", reason = "statements and actions")
        }
        // Statements & course of action: stems present statements ("कथनों पर
        // विचार कीजिए", "નિવેદનો ...") and then ask which action
        // (कार्यवाही / પગલું) to take — the two rarely sit adjacently, so
        // require a statement marker and an action marker to co-occur.
        val hasStatementMarker = matchesAny(qo, listOf(
            Regex("નિવેદનો?"),
            Regex("कथनों?\\s+पर\\s+विचार|कथन\\s*[:：]|निम्नलिखित\\s+कथन"),
            Regex("\\bstatements?\\b")
        ))
        val hasActionMarker = matchesAny(qo, listOf(
            Regex("કાર્યવાહી|ક્રિયાઓ|ઉચિત\\s*પગલું"),
            Regex("कार्यवाही|कार्रवाई"),
            Regex("\\bcourse\\s+of\\s+action\\b")
        ))
        if (hasStatementMarker && hasActionMarker) {
            return CsatMicrothemeMatch("નિવેદનો અને ક્રિયાઓ", reason = "statements and course of action")
        }

        // 3.15 Coding-Decoding
        if (matchesAny(qo, listOf(
                Regex("કોડ\\s*ભાષામાં|સાંકેતિક\\s*ભાષા|ચોક્કસ\\s*કોડમાં|કોડિંગ-?ડીકોડિંગ|કોડિંગ-?ડિકોડિંગ"),
                Regex("\\bcoding\\b|\\bdecoding\\b|कोड\\s*भाषा|कूट\\s*भाषा|सांकेतिक\\s*भाषा"),
                Regex("[0-9૦-૯]+\\s*=\\s*[\u0A80-\u0AFF]+.*અને.*"),
                Regex("આ\\s*સંકેત\\s*લિપિમાં|બે-અક્ષરનો\\s*કોડ\\s*બનાવવાની|કોડ\\s*બનાવવાની\\s*રીતોની\\s*સંખ્યા")
            ))
        ) {
            if (matchesAny(qo, listOf(Regex("કોડ\\s*બનાવવાની\\s*રીતોની\\s*સંખ્યા|બિન-સ્વર\\s*અક્ષરોનો\\s*ઉપયોગ\\s*કરીને")))) {
                return CsatMicrothemeMatch("ક્રમચયો અને સંયોજનો", listOf("કોડિંગ-ડીકોડિંગ"), "code count combinatorics")
            }
            if (matchesAny(q, listOf(Regex("\\d+\\s*[*×]\\s*\\d+\\s*=\\s*\\d+")))) {
                return CsatMicrothemeMatch("સરળીકરણ", listOf("કોડિંગ-ડીકોડિંગ"), "coded arithmetic")
            }
            return CsatMicrothemeMatch("કોડિંગ-ડીકોડિંગ", reason = "coding-decoding")
        }

        // 3.16 Alphabet Test
        if (matchesAny(qo, listOf(
                Regex("આલ્ફાબેટ\\s*ટેસ્ટ|\\balphabet\\s*test\\b|वर्णमाला\\s*परीक्षण|अक्षर\\s*श्रृंखला"),
                Regex("આ\\s*શ્રેણીમાં.*કેટલા\\s*અક્ષર|નીચેની\\s*ગોઠવણીમાં.*અક્ષર|ઉપરોક્ત\\s*અક્ષર\\s*ચિહ્નો\\s*અનુસાર")
            )) || (
                Regex("[A-Z]\\s*[@#$%*&]\\s*[A-Z0-9]").containsMatchIn(questionText) &&
                    matchesAny(qo, listOf(Regex("ડાબેથી|જમણેથી|વચ્ચે|સ્થાને|કેટલા\\s*અક્ષર|अक्षर|ઓળખો")))
                )
        ) {
            return CsatMicrothemeMatch("આલ્ફાબેટ ટેસ્ટ", reason = "alphabet test")
        }

        // 3.17 Watch (look/observation figure stems)
        if (matchesAny(qo, listOf(
                Regex("^જુઓ(?:\\s|:|-|$)|નીચેની\\s*આકૃતિમાં.*\\?|પેટર્ન.*પૂર્ણ|લુક\\s*અને\\s*જુઓ|नीचे\\s*दी\\s*गई\\s*आकृति.*प्रश्न\\s*चिह्न")
            )) && !containsAny(qo, listOf("ક્ષેત્રફળ", "પરિમિતિ", "ત્રિકોણ બની શકે", "લંબચોરસની લંબાઈ"))
        ) {
            return CsatMicrothemeMatch("ઘડિયાળ", reason = "look / observation")
        }

        // 3.18 Number & Letter Series
        if (matchesAny(qo, listOf(
                Regex("શ્રેણીમાં\\s*ખૂટતી\\s*સંખ્યા|શ્રેણીમાં\\s*ખૂટતું\\s*પદ|શ્રેણી\\s*પૂર્ણ|આ\\s*શ્રેણીમાં\\s*\\?"),
                Regex("શ્રેણીમાં\\s*કઈ\\s*સંખ્યા\\s*આવશે|સંખ્યા\\s*શ્રેણી|અક્ષર\\s*શ્રેણી|ખૂટતી\\s*સંખ્યા"),
                Regex("\\bseries\\b|श्रृंखला\\s*में.*लुप्त|श्रेणी\\s*में.*संख्या|लुप्त\\s*पद")
            )) ||
            Regex("\\b\\d+\\s*,\\s*\\d+\\s*,\\s*\\d+\\s*,\\s*\\d+\\s*,\\s*\\?").containsMatchIn(questionText) ||
            Regex("\\b[A-Z]{2}\\s*,\\s*[A-Z]{2}\\s*,\\s*[A-Z]{2}\\s*,\\s*[A-Z]{2}\\s*,\\s*\\?").containsMatchIn(questionText)
        ) {
            return CsatMicrothemeMatch("શ્રેણી", reason = "number/letter series")
        }

        // 3.19 Classification / Odd One Out
        if (matchesAny(qo, listOf(
                Regex("અલગ\\s*પડતો\\s*શબ્દ|અલગ\\s*પડતી\\s*સંખ્યા|અલગ\\s*પડતું"),
                Regex("બહાર\\s*પડતો|બહાર\\s*પડતી|બહાર\\s*પડતું"),
                Regex("જુદો\\s*પડે|જુદી\\s*પડે|જુદું\\s*પડે|જુદું\\s*પડતું\\s*શોધો"),
                Regex("વર્ગીકરણ|વિસંગત|અસંગત\\s*શોધો|\\bclassification\\b|\\bodd\\s*one\\s*out\\b|असंगत|बेमेल")
            ))
        ) {
            return CsatMicrothemeMatch("વર્ગીકરણ", reason = "classification / odd one out")
        }

        // 3.20 Order & Ranking & Inequalities
        if (matchesAny(qo, listOf(
                Regex("ક્રમ\\s*અને\\s*ક્રમાંકન|ક્રમાંક"),
                Regex("હરોળમાં.*સ્થાન|હરોળમાં.*ક્રમ|હરોળમાં\\s*કુલ\\s*કેટલા|આદિ\\s*હરોળમાં"),
                Regex("પંક્તિમાં.*ક્રમ|લાઇનમાં.*આગળથી.*પાછળથી|આગળથી.*સ્થાને.*પાછળથી.*સ્થાને|પોઝિશન\\s*બદલે\\s*છે"),
                Regex("ઊંચાઈના\\s*ક્રમમાં|ઊંચાઈ\\s*પ્રમાણે\\s*ચડતા\\s*ક્રમમાં|ઊંચાઈ.*કરતા\\s*વધારે.*ઓછી|ઉંમરના\\s*ક્રમમાં"),
                Regex("દર્જા\\s*મેળવ્યો|દર્જો\\s*મેળવ્યો|ડાબી\\s*બાજુથી.*જમણી\\s*બાજુથી|ડાબેથી.*જમણેથી|ડાબેથી\\s*15મો"),
                Regex("સ્થાનની\\s*અદલાબદલી|\\border\\s*and\\s*ranking\\b|\\branking\\b|क्रम\\s*और\\s*रैंकिंग|पंक्ति\\s*में.*स्थान|ऊँचाई\\s*के\\s*क्रम")
            ))
        ) {
            return CsatMicrothemeMatch("ક્રમ અને ક્રમાંકન", reason = "order and ranking")
        }
        if (Regex("[A-Z]\\s*[<>≤≥=]\\s*[A-Z]\\s*[<>≤≥=]\\s*[A-Z]").containsMatchIn(questionText)) {
            return CsatMicrothemeMatch("ક્રમ અને ક્રમાંકન", listOf("વિધાન અને નિષ્કર્ષ"), "inequality")
        }

        // 3.21 Simple Interest & Compound Interest
        if (matchesAny(qo, listOf(Regex("ચક્રવૃદ્ધિ\\s*વ્યાજ|ચક્રવૃદ્ધિ\\s*દર|\\bcompound\\s*interest\\b|चक्रवृद्धि\\s*ब्याज")))) {
            val sec = if (matchesAny(qo, listOf(Regex("સાદું\\s*વ્યાજ|સાદા\\s*વ્યાજે|\\bsimple\\s*interest\\b")))) listOf("સાદું વ્યાજ") else emptyList()
            return CsatMicrothemeMatch("ચક્રવૃદ્ધિ વ્યાજ", sec, "compound interest")
        }
        if (matchesAny(qo, listOf(Regex("સાદું\\s*વ્યાજ|સાદા\\s*વ્યાજે|સાદા\\s*વ્યાજ|\\bsimple\\s*interest\\b|साधारण\\s*ब्याज|વ્યાજની\\s*ગણતરી")))) {
            return CsatMicrothemeMatch("સાદું વ્યાજ", reason = "simple interest")
        }

        // 3.22 Pipe and Cistern (strict: no bare Hindi नल)
        if (matchesAny(qo, listOf(
                Regex("પાઇપ\\s*અને\\s*ટાંકી|ઇનલેટ\\s*પાઇપ|આઉટલેટ\\s*પાઇપ"),
                Regex("બે\\s*પાઇપ|ત્રણ\\s*પાઇપ|નળ\\s*અને\\s*ટાંકી|ટાંકી.*ભરાય|ટાંકી.*ભરવા|ટાંકી.*ખાલી|કુંડ.*ભરાય|હોજ.*ભરાય"),
                Regex("\\bpipe\\s*and\\s*cistern\\b|\\bpipes\\s*and\\s*cisterns\\b|fills\\s*the\\s*tank|fill\\s*the\\s*cistern|empty\\s*the\\s*tank"),
                Regex("पाइप.*टंकी|नल.*भरता|टंकी.*भर|हौज.*भर")
            ))
        ) {
            return CsatMicrothemeMatch("પાઇપ અને ટાંકી", listOf("સમય અને કાર્ય"), "pipe and cistern")
        }

        // 3.23 Mixture and Alligation
        if (matchesAny(qo, listOf(
                Regex("મિશ્રણ|મિશ્ર\\s*પ્રમાણ|દૂધ\\s*અને\\s*પાણી|દૂધ-પાણી|આલ્કોહોલ\\s*અને\\s*પાણી|તલનું\\s*તેલ.*કોપરેલ.*મિશ્રણ"),
                Regex("\\bmixture\\s*and\\s*alligation\\b|\\balligation\\b|\\bmixtures?\\b|मिश्रण")
            ))
        ) {
            return CsatMicrothemeMatch("મિશ્રણ સંબંધિત", reason = "mixture and alligation")
        }

        // 3.24 Profit and Loss (word-safe: never matches ખોટી)
        if (matchesAny(qo, listOf(
                Regex("નફો\\s*અને\\s*નુકસાન|નફો-નુકસાન|વેચાણ\\s*કિંમત|ખરીદ\\s*કિંમત|મૂળ\\s*કિંમત"),
                Regex("વેચવાથી.*નફો|વેચવાથી.*ખોટ|વેચવા\\s*પર.*નફો|વેચવા\\s*પર.*ખોટ|નફો\\s*થાય|નુકસાન\\s*થાય|નફો\\s*થશે|નુકસાન\\s*થશે|નફો\\s*થઈ|નુકસાન\\s*થઈ|ખોટ\\s*થાય|ખોટ\\s*થશે|ખોટ\\s*થઈ|નફો\\s*રળવા"),
                Regex("\\bprofit\\s*and\\s*loss\\b|\\bcost\\s*price\\b|\\bselling\\s*price\\b|\\bprofit\\s*of\\b|\\bloss\\s*of\\b"),
                Regex("लाभ\\s*और\\s*हानि|क्रय\\s*मूल्य|विक्रय\\s*मूल्य")
            ))
        ) {
            return CsatMicrothemeMatch("નફો અને નુકસાન", reason = "profit and loss")
        }

        // 3.25 Problems on Ages
        if (matchesAny(qo, listOf(
                Regex("ઉંમર\\s*સંબંધિત|ઉંમરનો\\s*ગુણોત્તર|ઉંમરનો\\s*સરવાળો|વર્ષ\\s*પહેલાં.*ઉંમર|વર્ષ\\s*પછી.*ઉંમર|હાલની\\s*ઉંમર"),
                Regex("\\bproblems\\s*on\\s*ages\\b|\\bages?\\b.*\\bratio\\b|\\byears\\s*ago.*\\bage\\b"),
                Regex("आयु\\s*संबंधी|आयु\\s*का\\s*अनुपात|वर्ष\\s*पहले.*आयु")
            ))
        ) {
            return CsatMicrothemeMatch("ઉંમર સંબંધિત", reason = "problems on ages")
        }

        // 3.26 Average
        if (matchesAny(qo, listOf(Regex("સરેરાશ|\\baverage\\b|औसत")))) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("ટકા|%|ટકાવારી")))) add("ટકાવારી")
                if (matchesAny(qo, listOf(Regex("ખોટી\\s*છે.*સાચી\\s*સંખ્યા|ભૂલથી|ખોટી\\s*છે\\s*અને\\s*સાચી\\s*સંખ્યા")))) add("સંખ્યા પ્રણાલી")
            }
            return CsatMicrothemeMatch("સરેરાશ", distinct(sec), "average")
        }

        // 3.27 Boat and Stream
        if (matchesAny(qo, listOf(
                Regex("હોડી\\s*અને\\s*પ્રવાહ|ધારાની\\s*દિશામાં|પ્રવાહની\\s*દિશામાં|પ્રવાહની\\s*વિરુદ્ધ|સ્થિર\\s*પાણીમાં"),
                Regex("\\bboat\\s*and\\s*stream\\b|\\bdownstream\\b|\\bupstream\\b|\\bstill\\s*water\\b"),
                Regex("नाव\\s*और\\s*धारा|धारा\\s*के\\s*अनुकूल|धारा\\s*के\\s*प्रतिकूल")
            ))
        ) {
            return CsatMicrothemeMatch("હોડી અને પ્રવાહ", reason = "boat and stream")
        }

        // 3.28 Problems on Trains
        if (matchesAny(qo, listOf(
                Regex("ટ્રેન\\s*સંબંધિત|ટ્રેનની\\s*લંબાઈ|રેલગાડી.*લંબાઈ|ટ્રેન.*થાંભલો|ટ્રેન.*પુલ|ટ્રેન.*સુરંગ"),
                Regex("\\bproblems\\s*on\\s*trains\\b|\\btrain.*length\\b|crosses\\s*a\\s*pole|crosses\\s*a\\s*bridge"),
                Regex("रेलगाड़ी.*लंबाई|ट्रेन.*खंभा|ट्रेन.*पुल")
            ))
        ) {
            if (matchesAny(qo, listOf(Regex("પ્રશ્ન\\s*66\\s*[-–—]\\s*68|પ્રશ્ન\\s*10\\s*[-–—]\\s*12|કોયડો|શહેરો.*મુસાફરી")))) {
                return CsatMicrothemeMatch("કોયડો", listOf("ક્રમ અને ક્રમાંકન"), "train-city puzzle")
            }
            return CsatMicrothemeMatch("ટ્રેન સંબંધિત", reason = "problems on trains")
        }

        // 3.29 Races
        if (matchesAny(qo, listOf(Regex("\\brace\\b|\\bracing\\b|દોડમાં.*હરાવ|દોડમાં.*આગળ|રેસમાં|दौड़\\s*में")))) {
            return CsatMicrothemeMatch("રેસ", reason = "races")
        }

        // 3.30 Time and Distance
        if (matchesAny(qo, listOf(
                Regex("સમય\\s*અને\\s*અંતર|ઝડપથી|અંતર\\s*કાપ|અંતર\\s*કેટલું|કિમી/કલાક|કિમી/પ્રતિ\\s*કલાક|કિમી\\s*પ્રતિ\\s*કલાક|પ્રસ્થાન\\s*કરે.*મળશે"),
                Regex("\\btime\\s*and\\s*distance\\b|\\bkm/h\\b|\\bkm/hr\\b|\\bspeed\\s*of\\b|समय\\s*और\\s*दूरी|किमी/घंटा")
            ))
        ) {
            return CsatMicrothemeMatch("સમય અને અંતર", reason = "time and distance")
        }

        // 3.31 Volume
        if (matchesAny(qo, listOf(
                Regex("ઘનફળ|વોલ્યુમ|લંબઘન|સિલિન્ડર.*ઊંચાઈ|શંકુ.*ઊંચાઈ|ગોળો.*ત્રિજ્યા"),
                Regex("\\bvolume\\b|\\bcuboid\\b|cylinder.*radius|आयतन|घनफल")
            ))
        ) {
            return CsatMicrothemeMatch("વોલ્યુમ", reason = "volume")
        }

        // 3.32 Area / Mensuration
        if (matchesAny(qo, listOf(
                Regex("ક્ષેત્રફળ|વિસ્તાર|પરિમિતિ|લંબચોરસની\\s*લંબાઈ|ચોરસની\\s*બાજુ|વિકર્ણ"),
                Regex("\\barea\\b|\\bperimeter\\b|rectangle.*area|radius.*area|क्षेत्रफल|परिमाप")
            ))
        ) {
            val sec = buildList {
                if (matchesAny(qo, listOf(Regex("ટકા|%")))) add("ટકાવારી")
                if (matchesAny(qo, listOf(Regex("કેટલા.*બની\\s*શકે|પૂર્ણાંક")))) add("સંખ્યા પ્રણાલી")
            }
            return CsatMicrothemeMatch("વિસ્તાર", distinct(sec), "area / mensuration")
        }

        // 3.33 Probability & Permutation / Combination
        if (matchesAny(qo, listOf(Regex("સંભાવના|\\bprobability\\b|प्रायिकता"))) &&
            !matchesAny(qo, listOf(Regex("જેવી\\s*સંભાવનાઓ|સંભાવના\\s*છે\\s*કે.*વિધાન")))
        ) {
            return CsatMicrothemeMatch("સંભાવના", reason = "probability")
        }
        if (matchesAny(qo, listOf(
                Regex("ક્રમચયો\\s*અને\\s*સંયોજનો|સંયોજનો|કેટલી\\s*રીતે\\s*પસંદ\\s*કરી\\s*શકાય|કેટલી\\s*રીતે\\s*બેસી\\s*શકે|કેટલા\\s*ત્રિકોણ\\s*બની\\s*શકે|કેટલા.*સંયોજન|કેટલા\\s*અક્ષરી\\s*કોડ|કેટલા\\s*કોડ\\s*બની\\s*શકે|અનોખી\\s*સીટ|બે-અક્ષરનો\\s*કોડ\\s*બનાવવાની\\s*રીતોની\\s*સંખ્યા"),
                Regex("\\bpermutation\\s*and\\s*combination\\b|\\bcombinations?\\b|\\bderangement\\b|क्रमचय\\s*और\\s*संयोजन|संयोजन")
            ))
        ) {
            val sec = buildList {
                if (containsAny(qo, listOf("ત્રિકોણ"))) add("આકારોની ગણતરી")
                if (matchesAny(qo, listOf(Regex("સીટ.*બેસી")))) add("મીટીંગની વ્યવસ્થા")
            }
            return CsatMicrothemeMatch("ક્રમચયો અને સંયોજનો", distinct(sec), "permutation & combination")
        }

        // 3.34 LCM and HCF
        if (matchesAny(qo, listOf(
                Regex("લઘુત્તમ\\s*સામાન્ય\\s*ગુણાકાર|મહાનતમ\\s*સામાન્ય\\s*અવયવ|લ\\.સા\\.અ|મ\\.સા\\.અ|\\blcm\\b|\\bhcf\\b|\\bgcd\\b"),
                Regex("સમાન\\s*જૂથોમાં\\s*વહેંચ|કોઈ\\s*પણ\\s*વ્યક્તિ\\s*ન\\s*બચે|સંપૂર્ણ\\s*વિભાજ્ય|વિભાજ્ય\\s*હોય|નજીકના\\s*પૂર્ણાંક\\s*વડે\\s*વિભાજ્ય|વડે\\s*વિભાજીત|વિભાજીત\\s*થાય|વિભાજિત\\s*થાય|નિઃશેષ\\s*ભાગી"),
                Regex("भाज्य\\s*हो|ल\\.स\\.|म\\.स\\.|लघुत्तम\\s*समापवर्त्य|महत्तम\\s*समापवर्तक")
            ))
        ) {
            return CsatMicrothemeMatch("લઘુત્તમ અને મહાનતમ ગુણાંક", reason = "LCM and HCF")
        }

        // 3.35 Partnership & Ratio
        if (matchesAny(qo, listOf(
                Regex("ગુણોત્તર\\s*અને\\s*પ્રમાણ|ભાગીદારીમાં|મૂડી.*ગુણોત્તર|રોકાણ.*ગુણોત્તર"),
                Regex("\\bratio\\s*and\\s*proportion\\b|\\bpartnership\\b|अनुपात\\s*और\\s*समानुपात|साझेदारी")
            ))
        ) {
            return CsatMicrothemeMatch("ગુણોત્તર અને પ્રમાણ", reason = "ratio and proportion")
        }

        // 3.36 Time and Work
        if (matchesAny(qo, listOf(
                Regex("સમય\\s*અને\\s*કાર્ય"),
                Regex("કામ\\s*પૂર્ણ\\s*કરે|કામ\\s*કરે\\s*છે.*દિવસમાં|દિવસમાં.*પૂર્ણ\\s*કરી\\s*શકે|કલાકમાં.*પૂર્ણ\\s*કરી\\s*શકે"),
                Regex("એકાંતરા\\s*દિવસે|વધારે\\s*કાર્યક્ષમ|ઓછે\\s*કાર્યક્ષમ|કાર્યક્ષમ\\s*છે"),
                Regex("ઓવનમાં|5\\s*સમાન\\s*ઓવન|પ્રિન્ટર|છાપવાનું\\s*કાર્ય|લોટો.*ખૂટે|અનાજ.*ખૂટે"),
                Regex("\\btime\\s*and\\s*work\\b|work.*days\\s*to\\s*complete|\\befficiency\\b|समय\\s*और\\s*कार्य|कार्यक्षम")
            ))
        ) {
            return CsatMicrothemeMatch("સમય અને કાર્ય", reason = "time and work")
        }

        // 3.37 Percentage
        if (matchesAny(qo, listOf(Regex("ટકાવારી|ટકા|\\d+\\s*%|\\bpercentage\\b|प्रतिशत")))) {
            return CsatMicrothemeMatch("ટકાવારી", reason = "percentage")
        }

        // 3.38 Arithmetic Reasoning
        if (matchesAny(qo, listOf(
                Regex("ઘડિયાળ|સમય\\s*બતાવે\\s*છે|ઊલટી\\s*ઘડિયાળ|કલાક\\s*\\d+.*મિનિટ|\\bclock\\b|घड़ी"),
                Regex("વિષાણુ.*બમણી|વાયરસ.*બમણા|દર\\s*\\d+\\s*મિનિટે\\s*બમણી|દર\\s*કલાકે\\s*બમણા|virus.*double"),
                Regex("વોટ|કિલોવોટ|યુનિટ\\s*વીજળી|યુનિટ\\s*ઊર્જા|સવારે\\s*\\d+:?\\d*\\s*વાગ્યે|વાગ્યે\\s*ઉપડે|પહોંચવાનો\\s*સમય")
            ))
        ) {
            return CsatMicrothemeMatch("અંકગણિત તર્ક", reason = "arithmetic reasoning")
        }

        // 3.39 Number System
        if (matchesAny(qo, listOf(
                Regex("સંખ્યા\\s*પ્રણાલી|અવયવ|વિષમ\\s*સંખ્યા|યુગ્મ\\s*સંખ્યા|અભાજ્ય\\s*સંખ્યા|વિભાજક|એકમનો\\s*અંક|દશકનો\\s*અંક|અંકોનો\\s*સરવાળો"),
                Regex("₹\\d+.*નોટ|નોટો\\s*લઈને|રૂપિયાની\\s*નોટો|બાકીના\\s*સભ્યોની\\s*ચીઠ્ઠી|એક\\s*સંખ્યાને|સંખ્યાને.*ગણ|સંખ્યા\\s*કઈ\\s*છે|સંખ્યા\\s*શોધો|સંખ્યા\\s*જણાવો"),
                Regex("\\bnumber\\s*system\\b|\\bprime\\s*number\\b|\\bodd\\s*number\\b|\\beven\\s*number\\b|\\bunit\\s*digit\\b|\\bdivisors\\b"),
                Regex("संख्या\\s*पद्धति|अभाज्य\\s*संख्या|विषम\\s*संख्या|इकाई\\s*का\\s*अंक")
            ))
        ) {
            return CsatMicrothemeMatch("સંખ્યા પ્રણાલી", reason = "number system")
        }

        // 3.40 Explicit microtheme fallback
        for ((pattern, target) in MICRO_EXACT_FALLBACKS) {
            if (pattern.containsMatchIn(ml)) {
                return CsatMicrothemeMatch(target, reason = "microtheme fallback '$target'")
            }
        }

        // 3.41 Final fallback ONLY when clearly mathematical / logical reasoning (never pure GS/GK)
        val hasMathOrLogicCue = hasExplicitReasoningMicro || matchesAny(
            qo,
            listOf(
                Regex("ગણતરી\\s*કરો|શોધો|ગણતાં|ગણતા|ગણીએ|કેટલા\\s*થાય|કેટલા\\s*છે\\?|કેટલી\\s*છે\\?|કઈ\\s*છે\\?|કયો\\s*છે\\?|કઈ\\s*સંખ્યા|કઈ\\s*સંખ્યાને|કેટલો\\s*થાય|કેટલી\\s*થાય|\\d+\\s*ગણત|\\d+\\s*[+\\-×÷*/=]\\s*\\d+")
            )
        ) || matchesAny(
            expl,
            listOf(Regex("કોયડો|ગણતરી|વિકલ્પ|સમીકરણ|શ્રેણી|દિશા|ગુણોત્તર|ટકાવારી|સરેરાશ|નિષ્કર્ષ"))
        )
        if (hasMathOrLogicCue &&
            matchesAny(qo, listOf(Regex("\\d+"))) &&
            !matchesAny(qo, listOf(Regex("અનુચ્છેદ|સન\\s*\\d{4}|ઇ\\.સ\\.|સાલમાં|સ્થાપના|ચૂંટણી|ભારત\\s*સરકાર|ગુજરાત\\s*સરકાર|રાજ્યો|જિલ્લા|કેન્દ્રશાસિત")))
        ) {
            return CsatMicrothemeMatch("અંકગણિત તર્ક", reason = "arithmetic/logic fallback")
        }

        return null
    }

    private fun normalize(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun matchesAny(text: String, patterns: List<Regex>): Boolean =
        patterns.any { it.containsMatchIn(text) }

    private fun containsAny(text: String, needles: List<String>): Boolean =
        needles.any { text.contains(it) }

    private fun distinct(names: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        names.forEach { n ->
            if (n.isNotBlank() && n in CSAT_MICROTHEME_NAMES) {
                seen.add(n)
            }
        }
        return seen.toList()
    }
}
