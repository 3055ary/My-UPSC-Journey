package com.example.ui.screens

import com.example.data.db.PyqQuestionEntity

/**
 * પ્રશ્નનું સ્વરૂપ — સ્થિર કે મિક્સ (યુઝરની સમજ મુજબ):
 *
 * - **સ્થિર (STATIC)**: વિષયના મૂળભૂત સિદ્ધાંત, તથ્ય અને કન્સેપ્ટ પર આધારિત પ્રશ્ન, જે
 *   સમય સાથે બદલાતો નથી (NCERT / સ્ટાન્ડર્ડ રેફરન્સ બુકનો ભાગ) — દા.ત. બંધારણની કલમો,
 *   પ્રાચીન ભારતનો ઇતિહાસ, પૃથ્વીની આંતરિક સંરચના.
 * - **મિક્સ (MIX)**: કરંટ અફેર્સની ઘટના/યોજના/કાયદા સાથે સ્થિર બેકગ્રાઉન્ડ જોડીને પૂછાયેલો
 *   પ્રશ્ન — દા.ત. રાષ્ટ્રપતિ શાસન ચર્ચામાં હોય ત્યારે કલમ 356 પૂછવી.
 *
 * વર્ગીકરણ **અંદાજ** છે (પ્રશ્નના શબ્દો + સ્રોત પરથી). જ્યાં સંકેત સ્પષ્ટ ન હોય ત્યાં પ્રશ્ન
 * "અનિશ્ચિત" રહે છે — એટલે કોષ્ટક ક્યારેય ખોટો આંકડો સ્થિર/મિક્સ તરીકે દેખાડતું નથી.
 * યુઝર પ્રશ્નની વિગતમાં જઈને કોઈ પણ પ્રશ્નનું સ્વરૂપ જાતે બદલી શકે છે.
 */
object PyqNature {
    const val STATIC = "STATIC"
    const val MIX = "MIX"

    /** ખાલી = અનિશ્ચિત (કોઈ પણ કોષ્ટકમાં સ્થિર/મિક્સ તરીકે ગણાય નહીં). */
    const val UNKNOWN = ""

    fun label(nature: String): String = when (nature) {
        STATIC -> "સ્થિર"
        MIX -> "મિક્સ"
        else -> "અનિશ્ચિત"
    }

    /** કરંટ-લિંક્ડ સંકેત: ઘટના, યોજના, કાયદો, અહેવાલ, સૂચકાંક, સમ્મેલન… */
    private val mixSignals = listOf(
        // ગુજરાતી
        "તાજેતરમાં", "તાજેતરન", "હાલમાં", "વર્તમાન", "સમાચારમાં", "યોજના", "અભિયાન",
        "મિશન", "અધિનિયમ", "વિધેયક", "સૂચકાંક", "અહેવાલ", "રિપોર્ટ", "કરાર", "સમ્મેલન",
        "શિખર", "બજેટ", "સર્વે", "કાર્યક્રમ", "સ્કીમ", "પ્રધાનમંત્રી", "મુખ્યમંત્રી",
        "સરકારે", "શરૂ કર્ય", "જાહેર કર્ય", "નીતિ 20", "રાજ્યસભા/લોકસભા બિલ",
        // English
        "recent", "recently", "current", "in the news", "scheme", "yojana", "mission",
        "bill", "ordinance", "act of 20", "index", "report", "summit", "survey", "launched",
        "announced", "budget", "treaty", "convention", "conference", "programme",
        "initiative", "guidelines", "notification", "census", "ranking",
        // हिन्दी
        "हाल ही में", "हाल में", "वर्तमान", "योजना", "अभियान", "मिशन", "सूचकांक",
        "रिपोर्ट", "सम्मेलन", "बजट", "सर्वेक्षण", "अधिनियम", "विधेयक"
    )

    /** સ્થિર સંકેત: સિદ્ધાંત, બંધારણીય જોગવાઈ, ભૂગોળ/ઇતિહાસનાં તથ્ય. */
    private val staticSignals = listOf(
        // ગુજરાતી
        "મૂળભૂત અધિકાર", "મૂળભૂત ફરજ", "બંધારણ", "કલમ", "અનુસૂચિ", "સિદ્ધાંત", "વ્યાખ્યા",
        "રચના", "ઇતિહાસ", "ઈતિહાસ", "પ્રાચીન", "મધ્યકાલીન", "સંસ્કૃતિ", "વેદ", "સિંધુ",
        "ભૂગોળ", "નદી", "પર્વત", "ખનિજ", "વનસ્પતિ", "પ્રાણી", "ખડક", "સ્તર", "વાતાવરણ",
        "ચક્ર", "ગ્રહ", "સૌરમંડળ", "પરિક્રમા", "અક્ષાંશ", "રેખાંશ", "ભ્રંશ", "ખીણ",
        // English
        "article", "fundamental right", "constitution", "schedule", "theory", "definition",
        "ancient", "medieval", "history", "river", "mountain", "mineral", "vegetation",
        "soil", "rock", "atmosphere", "ocean current", "latitude", "longitude", "tectonic",
        "orbit", "planet", "valley", "delta",
        // हिन्दी
        "मूल अधिकार", "संविधान", "अनुच्छेद", "अनुसूची", "सिद्धांत", "प्राचीन", "मध्यकालीन",
        "भूगोल", "नदी", "पर्वत", "खनिज", "वनस्पति", "वायुमंडल"
    )

    /** સ્રોત જ કહી દે છે: કરંટ અફેર્સનું પુસ્તક કે સ્ટાન્ડર્ડ રેફરન્સ. */
    private val mixSourceSignals = listOf(
        "current affairs", "કરંટ અફેર્સ", "वर्तमान", "monthly", "માસિક", "news", "સમાચાર",
        "yojana", "કરંટ", "editorial", "અખંડ"
    )
    private val staticSourceSignals = listOf(
        "ncert", "laxmikanth", "લક્ષ્મીકાંત", "spectrum", "સ્પેક્ટ્રમ", "standard",
        "gc leong", "shankar ias", "શંકર ઐયર"
    )

    private val yearInText = Regex("""(19|20)\d{2}""")

    /**
     * પ્રશ્નનું સ્વરૂપ. સ્પષ્ટ સંકેત ન હોય તો [UNKNOWN] — એટલે કોઈ પણ પ્રશ્નને આપોઆપ
     * "સ્થિર/મિક્સ" ગણીને ખોટો આંકડો બતાવવામાં ન આવે.
     */
    fun classify(question: PyqQuestionEntity): String {
        val text = buildString {
            append(question.questionText)
            if (question.topicName.isNotBlank()) append(' ').append(question.topicName)
            if (question.paper.isNotBlank()) append(' ').append(question.paper)
        }.lowercase()
        val source = (question.sourceBook + " " + question.sourcePdfName + " " + question.sourceChapter).lowercase()

        var mixScore = 0
        var staticScore = 0
        mixSignals.forEach { if (text.contains(it.lowercase())) mixScore++ }
        staticSignals.forEach { if (text.contains(it.lowercase())) staticScore++ }
        mixSourceSignals.forEach { if (source.contains(it)) mixScore += 2 }
        staticSourceSignals.forEach { if (source.contains(it)) staticScore += 2 }
        // પ્રશ્નમાં તાજેતરનું વર્ષ (2014 પછી) દેખાય તો એ ઘટના-લિંક્ડ સંકેત છે.
        val mentionedYear = yearInText.find(text)?.value?.toIntOrNull() ?: 0
        if (mentionedYear >= 2014) mixScore += 2

        return when {
            // એક પણ સંકેત નહીં → અનિશ્ચિત.
            mixScore == 0 && staticScore == 0 -> UNKNOWN
            // ફક્ત એક જ તરફ સંકેત → એ જ સ્વરૂપ.
            mixScore == 0 -> STATIC
            staticScore == 0 -> MIX
            // બંને તરફ સંકેત છે: સ્પષ્ટ ફરક (2 કે વધુ) હોય તો જ નક્કી કરો.
            mixScore - staticScore >= 2 -> MIX
            staticScore - mixScore >= 2 -> STATIC
            // મિશ્ર સંકેત → અનિશ્ચિત જ રહેવા દો; ખોટો આંકડો ન બતાવાય.
            else -> UNKNOWN
        }
    }
}
