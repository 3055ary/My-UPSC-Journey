package com.example.data.seed

/**
 * The topic → microtheme catalogue the user sent on 2026-12-27, verbatim:
 *
 * > "આ બધી માઇક્રોથીમ્સ ને જે ટોપિક સાથે સુસંગત હોય તેમાં ઉમેરો."
 *
 * One entry per line the user wrote: the subject keeps the exact word order and the exact
 * spelling they used, every microtheme keeps their words (the Gujarati text is the name, the
 * English text inside the parenthesis is kept as the English search alias), and the topics are
 * only the umbrella the user themselves asked the microthemes to be filed under — no extra
 * subject, topic or microtheme is invented here.
 *
 * Subject names match [SubjectCatalogSeed] one for one; "સ્વતંત્રતા પછીનું ભારત" is the one
 * subject the list adds (the user's own list heading), so it is flagged with [SubjectSeed.isNewSubject]
 * and created in both stages by the seed. Nothing is bundled with questions: the entries exist
 * so the user can file questions under them.
 */
object SyllabusTopicSeed {

    /** Bump only when the catalogue has to be re-checked on installs that already ran it. */
    const val VERSION = 1

    /** One microtheme: the user's own words as [name], the English side as [englishAlias]. */
    data class MicrothemeSeed(
        val name: String,
        val englishAlias: String = ""
    )

    /** The topic (ટોપિક) the user wants these microthemes filed under. */
    data class TopicSeed(
        val name: String,
        val microthemes: List<MicrothemeSeed>
    )

    /**
     * One subject of the list. [subjectName] matches [SubjectCatalogSeed] (or [isNewSubject]);
     * [englishAlias], [paperTag] and [colorHex] are used only when the subject is created.
     */
    data class SubjectSeed(
        val subjectName: String,
        val englishAlias: String = "",
        val isNewSubject: Boolean = false,
        val paperTag: String = "",
        val colorHex: String = "",
        val topics: List<TopicSeed>
    )

    val subjects: List<SubjectSeed> = listOf(
        SubjectSeed(
            subjectName = "કલા અને સંસ્કૃતિ",
            topics = listOf(
                TopicSeed(
                    name = "પ્રાચીન સંસ્કૃતિ, વેદ અને સિંધુ ખીણ",
                    microthemes = listOf(
                        MicrothemeSeed("પ્રાચીન ઇતિહાસ × શિક્ષણ, વિજ્ઞાન, ચિકિત્સા", "Ancient History X Education, Science, Medicine"),
                        MicrothemeSeed("સિંધુ ખીણ સંસ્કૃતિ", "Indus Valley Civilization"),
                        MicrothemeSeed("વૈદિક સંસ્કૃતિ", "Vedic Culture"),
                        MicrothemeSeed("મહાજનપદ–મૌર્ય ભારત"),
                    )
                ),
                TopicSeed(
                    name = "રાજ્યો અને સામ્રાજ્યો",
                    microthemes = listOf(
                        MicrothemeSeed("રાજ્ય × ચોલ × ગુપ્ત", "Kingdom X Chola X Gupta"),
                        MicrothemeSeed("રાજ્ય × સલ્તનત", "Kingdom X Sultanate"),
                        MicrothemeSeed("રાજ્યો", "Kingdoms"),
                        MicrothemeSeed("રાજ્યો × ચોલ", "Kingdoms X Chola"),
                        MicrothemeSeed("રાજ્યો × રાજાઓ", "Kingdoms X Kings"),
                    )
                ),
                TopicSeed(
                    name = "ધર્મ, દર્શન અને ભક્તિ-સૂફી",
                    microthemes = listOf(
                        MicrothemeSeed("ભક્તિ અને સૂફી ચળવળો", "Bhakti and Sufi Movements"),
                        MicrothemeSeed("બૌદ્ધ અને જૈન ધર્મ", "Buddhism and Jainism"),
                        MicrothemeSeed("દાર્શનિક સંપ્રદાયો", "Philosophical Schools"),
                    )
                ),
                TopicSeed(
                    name = "સ્થાપત્ય, શિલ્પ અને વારસાનું સંરક્ષણ",
                    microthemes = listOf(
                        MicrothemeSeed("સ્થાપત્ય × ગુફાઓ, ખડક-કોતરેલાં", "Architecture X Caves, Rock-cut"),
                        MicrothemeSeed("ભારતીય કલા અને વારસાનું સંરક્ષણ", "Conservation of Indian Art & Heritage"),
                        MicrothemeSeed("શિલ્પકલા", "Sculptures"),
                    )
                ),
                TopicSeed(
                    name = "કલા સ્વરૂપો, નૃત્ય અને સિનેમા",
                    microthemes = listOf(
                        MicrothemeSeed("કલા સ્વરૂપો × નૃત્ય", "Art forms X Dance"),
                        MicrothemeSeed("ડિજિટલ યુગમાં કળા"),
                        MicrothemeSeed("ભારતીય કલાસ્વરૂપો અને સિનેમા"),
                    )
                ),
                TopicSeed(
                    name = "સ્ત્રોત, સાહિત્ય અને વિદેશી પ્રવાસીઓ",
                    microthemes = listOf(
                        MicrothemeSeed("વિદેશી પ્રવાસીઓ", "Foreign Travellers"),
                        MicrothemeSeed("ઐતિહાસિક સ્ત્રોતો", "Historical Sources"),
                        MicrothemeSeed("સ્ત્રોતો × સાહિત્ય", "Sources X Literature"),
                        MicrothemeSeed("અવતરણોમાં ઇતિહાસ"),
                    )
                ),
                TopicSeed(
                    name = "સંસ્કૃતિ પર ચિંતન અને પરચૂરણ",
                    microthemes = listOf(
                        MicrothemeSeed("પરચૂરણ", "Miscellaneous"),
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                        MicrothemeSeed("સંસ્કૃતિ પર ચિંતન"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાતનો વારસો, લોકસંસ્કૃતિ અને કળા",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતનો વારસો: મંદિર સ્થાપત્ય અને વાવ"),
                        MicrothemeSeed("ગુજરાતના હસ્તકળા, વસ્ત્ર અને લોકચિત્રકળા"),
                        MicrothemeSeed("ગુજરાતી સાહિત્ય અને લોક વિચાર"),
                        MicrothemeSeed("ગુજરાતનું લોકસંગીત, નૃત્ય અને પ્રદર્શન કળા"),
                        MicrothemeSeed("ગુજરાતી રંગભૂમિ અને સિનેમા"),
                        MicrothemeSeed("ગુજરાતના મેળા, ઉત્સવો અને લોકજીવન"),
                        MicrothemeSeed("ગુજરાતમાં તીર્થસ્થાન અને વારસા પ્રવાસન"),
                        MicrothemeSeed("આદિવાસી ગુજરાત: સંસ્કૃતિ, સમાજ અને વિકાસ"),
                        MicrothemeSeed("ગુજરાતની લોકસંસ્કૃતિ અને સમુદાયો"),
                        MicrothemeSeed("યુગો દ્વારા ગુજરાત"),
                        MicrothemeSeed("મધ્યકાલીન ગુજરાત: સોલંકી–વાઘેલા યુગ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "આધુનિક ઇતિહાસ",
            topics = listOf(
                TopicSeed(
                    name = "બ્રિટિશ નીતિઓ અને તેની અસર",
                    microthemes = listOf(
                        MicrothemeSeed("બ્રિટિશ નીતિઓ × સેનાઓ", "British Policies X Armies"),
                        MicrothemeSeed("બ્રિટિશ આર્થિક નીતિઓ", "British Policies X Economic"),
                        MicrothemeSeed("બ્રિટિશ નીતિઓ × દુષ્કાળ", "British Policies X Famine"),
                        MicrothemeSeed("બ્રિટિશ નીતિઓ × આદિવાસી", "British Policies X Tribal"),
                        MicrothemeSeed("બ્રિટિશ નીતિઓ × શિક્ષણ", "British Policies X Education"),
                    )
                ),
                TopicSeed(
                    name = "1857, રાષ્ટ્રવાદ અને સંગ્રામના તબક્કાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("1857નો વિપ્લવ, અન્ય યુદ્ધો", "1857 Revolt, other wars"),
                        MicrothemeSeed("સ્વતંત્રતા સંગ્રામના તબક્કાઓ", "Freedom Struggle Stages"),
                        MicrothemeSeed("ભારતીય રાષ્ટ્રવાદનો ઉદય"),
                    )
                ),
                TopicSeed(
                    name = "નેતાઓ, યોગદાન અને સુધારણા",
                    microthemes = listOf(
                        MicrothemeSeed("ગાંધીજી × સ્વતંત્રતા સંગ્રામના ભારતીય નેતાઓ", "Gandhi X Indian Leaders of Freedom Struggle"),
                        MicrothemeSeed("ચળવળ × સમાજ સુધારણા", "Movement X Social Reform"),
                        MicrothemeSeed("યોગદાન × વિદેશીઓ", "Contribution X Foreigners"),
                        MicrothemeSeed("યોગદાન × નરમદળીયો", "Contribution X Moderates"),
                        MicrothemeSeed("યોગદાન × મહિલાઓ", "Contribution X Women"),
                    )
                ),
                TopicSeed(
                    name = "ગવર્નર-જનરલ અને કાઉન્સિલ અધિનિયમો",
                    microthemes = listOf(
                        MicrothemeSeed("ગવર્નર-જનરલો", "Governor Generals"),
                        MicrothemeSeed("કાઉન્સિલ અધિનિયમો, આયોગો", "Council Acts, Commissions"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાત: રજવાડાં અને મહિલાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("રજવાડાં ગુજરાત (1857–1947)"),
                        MicrothemeSeed("સ્વાતંત્ર્ય સંઘર્ષમાં ગુજરાતી મહિલાઓ"),
                    )
                ),
                TopicSeed(
                    name = "અન્ય UPSC માઇક્રોથીમ્સ",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "સ્વતંત્રતા પછીનું ભારત",
            englishAlias = "Post Independence",
            isNewSubject = true,
            paperTag = "GS-I",
            colorHex = "#B91C1C",
            topics = listOf(
                TopicSeed(
                    name = "એકીકરણ, રાજ્યોનું પુનર્ગઠન અને ભૂમિ સુધારા",
                    microthemes = listOf(
                        MicrothemeSeed("સ્વતંત્રતા પછી એકીકરણ", "Consolidation after Independence"),
                        MicrothemeSeed("ભૂમિ સુધારા", "Land Reforms"),
                        MicrothemeSeed("રાજ્યોનું પુનર્ગઠન", "States Reorganization"),
                    )
                ),
                TopicSeed(
                    name = "નીતિઓ, યુદ્ધો અને સૂત્રો",
                    microthemes = listOf(
                        MicrothemeSeed("સ્વતંત્ર ભારતની નીતિઓ પર વિદેશી પ્રભાવ", "Foreign influence on Independent India's Policies"),
                        MicrothemeSeed("સૂત્ર આધારિત", "Slogan Based"),
                        MicrothemeSeed("સ્વતંત્રતા પછીના યુદ્ધો", "Wars after Independence"),
                    )
                ),
                TopicSeed(
                    name = "વ્યક્તિત્વો અને ગુજરાત",
                    microthemes = listOf(
                        MicrothemeSeed("સ્વતંત્રતા ચળવળના વ્યક્તિત્વો", "Freedom Movement Personalities"),
                        MicrothemeSeed("મહાગુજરાત આંદોલન"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "વિશ્વ ઇતિહાસ",
            topics = listOf(
                TopicSeed(
                    name = "ક્રાંતિઓ અને ઘટનાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("અમેરિકન અને ફ્રેન્ચ ક્રાંતિ", "American and French Revolution"),
                        MicrothemeSeed("ઔદ્યોગિક ક્રાંતિ", "Industrial Revolution"),
                        MicrothemeSeed("વિશ્વ ઇતિહાસની ઘટનાઓ", "World History Events"),
                    )
                ),
                TopicSeed(
                    name = "યુદ્ધો અને વસાહતવાદ નાબૂદી",
                    microthemes = listOf(
                        MicrothemeSeed("વસાહતવાદ નાબૂદી", "Decolonisation"),
                        MicrothemeSeed("વિશ્વ યુદ્ધો", "World Wars"),
                    )
                ),
                TopicSeed(
                    name = "ડાયસ્પોરા અને પરચૂરણ",
                    microthemes = listOf(
                        MicrothemeSeed("ભારતીય ડાયસ્પોરા (વિદેશી ભારતીયો)", "Indian Diaspora"),
                        MicrothemeSeed("પરચૂરણ", "Miscellaneous"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "સમાજ",
            topics = listOf(
                TopicSeed(
                    name = "ભારતીય સમાજની વિશિષ્ટતા, વિવિધતા અને જાતિ-કોમ-પ્રદેશ",
                    microthemes = listOf(
                        MicrothemeSeed("વિવિધતા અને બહુત્વવાદ", "Diversity and pluralism"),
                        MicrothemeSeed("ભારતીય સમાજની વિશિષ્ટતા", "Uniqueness of Indian society"),
                        MicrothemeSeed("જાતિ વ્યવસ્થા", "Caste System"),
                        MicrothemeSeed("કોમવાદ", "Communalism"),
                        MicrothemeSeed("પ્રાદેશિકવાદ", "Regionalism"),
                        MicrothemeSeed("બિનસાંપ્રદાયિકતા", "Secularism"),
                    )
                ),
                TopicSeed(
                    name = "કુટુંબ, મહિલા અને સશક્તિકરણ",
                    microthemes = listOf(
                        MicrothemeSeed("કુટુંબ", "Family"),
                        MicrothemeSeed("મહિલાઓ", "Women"),
                        MicrothemeSeed("સામાજિક સશક્તિકરણ", "Social empowerment"),
                    )
                ),
                TopicSeed(
                    name = "ગરીબી, વસ્તી અને વિકાસ",
                    microthemes = listOf(
                        MicrothemeSeed("વિકાસ અને સંબંધિત મુદ્દાઓ", "Development and related issues"),
                        MicrothemeSeed("વસ્તી અને સંબંધિત મુદ્દાઓ", "Population and associated issues"),
                        MicrothemeSeed("ગરીબી", "Poverty"),
                    )
                ),
                TopicSeed(
                    name = "શહેરીકરણ અને શહેરી સંચાલન",
                    microthemes = listOf(
                        MicrothemeSeed("ઉભરતા શહેરીકરણ વલણો", "Emerging Urbanisation Trends"),
                        MicrothemeSeed("ગરીબી × શહેરી × સ્થળાંતર", "Poverty X Urban X Migration"),
                        MicrothemeSeed("શહેરી આયોજન", "Urban Planning"),
                        MicrothemeSeed("શહેરી જળ સંચાલન", "Urban Water Management"),
                    )
                ),
                TopicSeed(
                    name = "આદિવાસી મુદ્દાઓ અને વૈશ્વિકીકરણ",
                    microthemes = listOf(
                        MicrothemeSeed("આદિવાસી મુદ્દાઓ", "Tribal Issues"),
                        MicrothemeSeed("વૈશ્વિકીકરણ", "Globalisation"),
                    )
                ),
                TopicSeed(
                    name = "પરચૂરણ",
                    microthemes = listOf(
                        MicrothemeSeed("પરચૂરણ", "Miscellaneous"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "ભૂગોળ",
            topics = listOf(
                TopicSeed(
                    name = "આબોહવા વિજ્ઞાન",
                    microthemes = listOf(
                        MicrothemeSeed("આબોહવા વિજ્ઞાન : વાતાવરણ", "Climatolgy X Atmosphere"),
                        MicrothemeSeed("આબોહવા વિજ્ઞાન : ચોમાસું, ENSO, IOD", "Climatology X Monsoon, ENSO, IOD"),
                        MicrothemeSeed("આબોહવા વિજ્ઞાન × તાપમાન ઊંધાણ", "Climatology X Temperature Inversion"),
                        MicrothemeSeed("આબોહવા વિજ્ઞાન : પવન અને દબાણ પ્રણાલી", "Climatology X Wind and Pressure Systems"),
                        MicrothemeSeed("ઓરોરા (ધ્રુવીય પ્રકાશ)", "Aurora"),
                    )
                ),
                TopicSeed(
                    name = "આબોહવા પરિવર્તન અને હિમક્ષેત્ર",
                    microthemes = listOf(
                        MicrothemeSeed("આબોહવા પરિવર્તન", "Climate Change"),
                        MicrothemeSeed("હિમક્ષેત્ર, ગ્લેશિયર પીગળવું", "Cryosphere, Glacier Melting"),
                    )
                ),
                TopicSeed(
                    name = "ભૂ-આકૃતિ અને મહાસાગર",
                    microthemes = listOf(
                        MicrothemeSeed("ભૂ-આકૃતિ વિજ્ઞાન", "Geomorphology"),
                        MicrothemeSeed("મહાસાગર વિજ્ઞાન", "Oceanography"),
                    )
                ),
                TopicSeed(
                    name = "તેલ અને ખનિજ સંસાધનો",
                    microthemes = listOf(
                        MicrothemeSeed("તેલ, કુદરતી સંસાધનો", "Oil, Natural Resources"),
                        MicrothemeSeed("વિશ્વ ભૂગોળ: ખનિજો, તેલ અને અન્ય કુદરતી સંસાધનો", "World Geography: Minerals, Oil and other Natural Resources"),
                    )
                ),
                TopicSeed(
                    name = "અર્થતંત્રના ક્ષેત્રો અને ખાદ્ય સુરક્ષા",
                    microthemes = listOf(
                        MicrothemeSeed("બફર સ્ટોક અને ખાદ્ય સુરક્ષા", "Buffer Stock & Food Security"),
                        MicrothemeSeed("ખાદ્ય પ્રક્રિયા ક્ષેત્ર", "Food Processing Sector"),
                        MicrothemeSeed("મિલેટ્સ, કઠોળ", "Millets, Pulses"),
                        MicrothemeSeed("પ્રાથમિક ક્ષેત્ર", "Primary sector"),
                        MicrothemeSeed("દ્વિતિય ક્ષેત્ર", "Secondary Sector"),
                        MicrothemeSeed("તૃતિય ક્ષેત્ર", "Tertiary sector"),
                    )
                ),
                TopicSeed(
                    name = "ક્રાંતિઓ અને મિશનો",
                    microthemes = listOf(
                        MicrothemeSeed("ક્રાંતિઓ અને મિશનો", "Revolutions and Missions"),
                    )
                ),
                TopicSeed(
                    name = "જળ સંચાલન અને ભૂમિ ઉપયોગ",
                    microthemes = listOf(
                        MicrothemeSeed("જળ સંચાલન", "Water Management"),
                        MicrothemeSeed("ભૂમિ ઉપયોગ અને આયોજન", "Land Use, Planning"),
                    )
                ),
                TopicSeed(
                    name = "અવકાશ કાર્યક્રમો",
                    microthemes = listOf(
                        MicrothemeSeed("અવકાશ કાર્યક્રમો × ભારત", "Space Programs X IND"),
                        MicrothemeSeed("અવકાશ કાર્યક્રમો × આંતરરાષ્ટ્રીય", "Space Programs X Intl"),
                    )
                ),
                TopicSeed(
                    name = "આપત્તિ અને ભૌગોલિક ઘટનાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("વાદળફાટ", "Cloudbursts"),
                        MicrothemeSeed("ચક્રવાતો", "Cyclones"),
                        MicrothemeSeed("ભૂસ્ખલન", "Landslides"),
                        MicrothemeSeed("સુનામી", "Tsunami"),
                        MicrothemeSeed("વાવંટોળ (ટ્વિસ્ટર્સ)", "Twisters"),
                        MicrothemeSeed("જ્વાળામુખી પ્રવૃત્તિ", "Volcanic Activity"),
                    )
                ),
                TopicSeed(
                    name = "વનસ્પતિ અને પ્રાણીસૃષ્ટિ",
                    microthemes = listOf(
                        MicrothemeSeed("વનસ્પતિ અને પ્રાણીસૃષ્ટિ", "Flora and Fauna"),
                    )
                ),
                TopicSeed(
                    name = "રાજકીય અને શહેરી ભૂગોળ",
                    microthemes = listOf(
                        MicrothemeSeed("રાજકીય ભૂગોળ", "Political Geography"),
                        MicrothemeSeed("શહેરી ભૂગોળ", "Urban Geography"),
                        MicrothemeSeed("ભૂગોળ, વ્યૂહરચના અને વિદેશ નીતિ"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાતનું ભૂગોળ",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતનું ભૌતિક ભૂગોળ અને આબોહવા"),
                        MicrothemeSeed("ગુજરાતની નદીઓ અને જળપ્રવાહ વ્યવસ્થા"),
                        MicrothemeSeed("ગુજરાતમાં સંસાધનો અને ઉદ્યોગો"),
                        MicrothemeSeed("ગુજરાતમાં કૃષિ, મત્સ્ય અને સંલગ્ન ક્ષેત્રો"),
                        MicrothemeSeed("ગુજરાતની વસ્તીવિષયક સ્થિતિ"),
                    )
                ),
                TopicSeed(
                    name = "અન્ય UPSC માઇક્રોથીમ્સ",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "રાજ્યવ્યવસ્થા",
            topics = listOf(
                TopicSeed(
                    name = "બંધારણના પાયા, અધિકારો અને લાક્ષણિકતાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("કાઉન્સિલ અધિનિયમો, આયોગો", "Council Acts, Commissions"),
                        MicrothemeSeed("રાજ્યનીતિના નિર્દેશક સિદ્ધાંતો (DPSP)", "DPSP"),
                        MicrothemeSeed("મૂળભૂત અધિકારો અને મૂળભૂત ફરજો", "Fundamental Rights and Duties"),
                        MicrothemeSeed("પ્રસ્તાવના", "Preamble"),
                        MicrothemeSeed("વિશેષ જોગવાઈઓ", "Special Provision"),
                        MicrothemeSeed("બંધારણીય તુલના", "Constitutional Comparison"),
                        MicrothemeSeed("બંધારણની મુખ્ય લાક્ષણિકતાઓ"),
                    )
                ),
                TopicSeed(
                    name = "સુધારા, કેસ કાયદા અને બંધારણીય નૈતિકતા",
                    microthemes = listOf(
                        MicrothemeSeed("બંધારણ સુધારો", "Amendment"),
                        MicrothemeSeed("કેસ કાયદા (ચુકાદાઓ)", "Case Laws"),
                        MicrothemeSeed("બંધારણીય નૈતિકતા", "Constitutional Morality"),
                    )
                ),
                TopicSeed(
                    name = "કટોકટી, સંઘવાદ અને કેન્દ્રશાસિત પ્રદેશ",
                    microthemes = listOf(
                        MicrothemeSeed("કટોકટી", "Emergency"),
                        MicrothemeSeed("સંઘવાદ", "Federalism"),
                        MicrothemeSeed("રાજ્યપાલ × કેન્દ્રશાસિત પ્રદેશ", "Governor X Union Territory"),
                        MicrothemeSeed("કેન્દ્રશાસિત પ્રદેશ", "Union Territory"),
                    )
                ),
                TopicSeed(
                    name = "કાર્યપાલિકા અને રાજ્યપાલ",
                    microthemes = listOf(
                        MicrothemeSeed("રાજ્યપાલ", "Governor"),
                        MicrothemeSeed("રાષ્ટ્રપતિની સત્તાઓ", "President Powers"),
                        MicrothemeSeed("સંઘ અને રાજ્ય કાર્યપાલિકા", "Union and State Executive"),
                    )
                ),
                TopicSeed(
                    name = "ન્યાયપાલિકા, ટ્રિબ્યુનલ, ADR અને મહાન્યાયવાદી",
                    microthemes = listOf(
                        MicrothemeSeed("ન્યાયપાલિકા", "Judiciary"),
                        MicrothemeSeed("વૈકલ્પિક વિવાદ નિરાકરણ", "Alternate Dispute Resolution"),
                        MicrothemeSeed("મહાન્યાયવાદી", "Attorney General"),
                        MicrothemeSeed("ટ્રિબ્યુનલ (અધિકરણ)", "Tribunal"),
                    )
                ),
                TopicSeed(
                    name = "સત્તાઓનું વિભાજન અને તુલના",
                    microthemes = listOf(
                        MicrothemeSeed("કાર્યપાલિકા વિરૂદ્ધ ધારાસભા", "Executive Vs Legislature"),
                        MicrothemeSeed("ન્યાયપાલિકા વિરૂદ્ધ ધારાસભા", "Judiciary vs Legislature"),
                        MicrothemeSeed("સત્તાઓનું વિભાજન", "Separation of Powers"),
                    )
                ),
                TopicSeed(
                    name = "સંસદ અને સાંસદ",
                    microthemes = listOf(
                        MicrothemeSeed("સંસદ : સમિતિઓ", "Parliament X Committees"),
                        MicrothemeSeed("સંસદ : બંને ગૃહો", "Parliament X Houses"),
                        MicrothemeSeed("સંસદ × વિશેષાધિકારો", "Parliament X Privileges"),
                        MicrothemeSeed("સંસદ : અધ્યક્ષ", "Parliament X Speaker"),
                        MicrothemeSeed("સાંસદોની ભૂમિકા", "Role of MPs"),
                    )
                ),
                TopicSeed(
                    name = "સ્થાનિક સ્વશાસન",
                    microthemes = listOf(
                        MicrothemeSeed("સ્થાનિક સ્વશાસન", "Local Self-Government"),
                    )
                ),
                TopicSeed(
                    name = "ચૂંટણી, પક્ષ પ્રણાલી અને દબાણ જૂથો",
                    microthemes = listOf(
                        MicrothemeSeed("દબાણ જૂથો", "Pressure Groups"),
                        MicrothemeSeed("પક્ષ પ્રણાલી", "Party System"),
                        MicrothemeSeed("RPA × ચૂંટણી વિવાદ", "RPA X Election Dispute"),
                        MicrothemeSeed("RPA × ચૂંટણી સુધારા", "RPA X Electoral Reforms"),
                        MicrothemeSeed("RPA × આચારસંહિતા (MCC)", "RPA X MCC"),
                    )
                ),
                TopicSeed(
                    name = "સંસ્થાઓ અને અન્ય UPSC",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                        MicrothemeSeed("બંધારણીય, વૈધાનિક અને અર્ધન્યાયિક સંસ્થાઓ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "શાસન વ્યવસ્થા",
            topics = listOf(
                TopicSeed(
                    name = "સંસ્થાઓ અને આયોગો",
                    microthemes = listOf(
                        MicrothemeSeed("નિયંત્રક અને મહાલેખા પરીક્ષક (CAG)", "Comptroller and Auditor General CAG"),
                        MicrothemeSeed("નાણાપંચ", "Finance Commission"),
                        MicrothemeSeed("રાષ્ટ્રીય આયોગો", "National Commissions"),
                        MicrothemeSeed("બિન-બંધારણીય / વૈધાનિક સંસ્થાઓ", "Non-Constitutional/Statutory Bodies"),
                        MicrothemeSeed("ક્ષેત્રિય નિયમનકારી સંસ્થાઓ", "Sectoral Regulatory Bodies"),
                        MicrothemeSeed("ટ્રિબ્યુનલ (અધિકરણ)", "Tribunal"),
                    )
                ),
                TopicSeed(
                    name = "સ્થાનિક સંસ્થાઓ અને દાતા એજન્સીઓ",
                    microthemes = listOf(
                        MicrothemeSeed("સ્થાનિક સંસ્થાઓ / એજન્સીઓ", "Domestic Bodies/Agencies"),
                        MicrothemeSeed("દાતા એજન્સીઓ", "Donor Agencies"),
                    )
                ),
                TopicSeed(
                    name = "કાર્યક્રમો અને માળખાકીય સુધારા",
                    microthemes = listOf(
                        MicrothemeSeed("શાસન કાર્યક્રમો", "Govt. Programs"),
                        MicrothemeSeed("માળખાકીય સુધારા અને પગલાં", "Structural reforms and Actions"),
                    )
                ),
                TopicSeed(
                    name = "નાગરિક સમાજ, SHG અને ચાટર",
                    microthemes = listOf(
                        MicrothemeSeed("નાગરિક સમાજ", "Civil Society"),
                        MicrothemeSeed("સ્વસહાય જૂથો (SHGs)", "SHGs"),
                        MicrothemeSeed("નાગરિક ચાટર", "Citizens Charter"),
                    )
                ),
                TopicSeed(
                    name = "ઈ-ગવર્ન્સ, પારદર્શિતા અને સિવિલ સેવાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("ઈ-ગવર્ન્સ (ઈ-શાસન)", "E-governance"),
                        MicrothemeSeed("પારદર્શિતા અને જવાબદેહી", "Transparency and Accountability"),
                        MicrothemeSeed("સિવિલ સેવાઓ", "Civil Services"),
                    )
                ),
                TopicSeed(
                    name = "જાહેર વહીવટ અને નીતિ",
                    microthemes = listOf(
                        MicrothemeSeed("જાહેર વહીવટ: ખ્યાલો અને વારસો"),
                        MicrothemeSeed("જાહેર નીતિ: ઘડતર અને અમલીકરણ"),
                    )
                ),
                TopicSeed(
                    name = "સિવિલ સેવાઓ: માળખું અને સુધારા",
                    microthemes = listOf(
                        MicrothemeSeed("સિવિલ સેવાઓ: માળખું અને સુધારા"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાત: લોકપાલ અને સેવા કાયદા",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતમાં લોકપાલ અને લોકાયુક્ત"),
                        MicrothemeSeed("નાગરિક અને જાહેર સેવા કાયદા: ગુજરાત"),
                    )
                ),
                TopicSeed(
                    name = "અન્ય UPSC માઇક્રોથીમ્સ",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "સામાજિક ન્યાય",
            topics = listOf(
                TopicSeed(
                    name = "બાળક, દિવ્યાંગ અને મહિલા",
                    microthemes = listOf(
                        MicrothemeSeed("બાળકો", "Children"),
                        MicrothemeSeed("દિવ્યાંગજનો", "Disabled"),
                        MicrothemeSeed("મહિલાઓ", "Women"),
                    )
                ),
                TopicSeed(
                    name = "યોજનાઓની અસરકારકતા, ભૂખમરો અને ગરીબી",
                    microthemes = listOf(
                        MicrothemeSeed("કલ્યાણ અને વિકાસ યોજનાઓની અસરકારકતા", "Efficacy of Welfare and Development Schemes"),
                        MicrothemeSeed("ભૂખમરો", "Hunger"),
                        MicrothemeSeed("ગરીબી", "Poverty"),
                    )
                ),
                TopicSeed(
                    name = "શિક્ષણ, આરોગ્ય અને માનવ સંસાધન",
                    microthemes = listOf(
                        MicrothemeSeed("શિક્ષણ", "Education"),
                        MicrothemeSeed("આરોગ્ય", "Health"),
                        MicrothemeSeed("માનવ સંસાધન", "Human Resources"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાત: ICDS અને આદિવાસી વિકાસ",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતમાં ICDS અને બાળકલ્યાણ"),
                        MicrothemeSeed("ગુજરાતમાં આદિવાસી વિકાસ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "આંતરરાષ્ટ્રીય સંબંધો",
            topics = listOf(
                TopicSeed(
                    name = "દ્વિપક્ષીય સંબંધો",
                    microthemes = listOf(
                        MicrothemeSeed("દ્વિપક્ષીય સંબંધો", "Bilateral Relations"),
                        MicrothemeSeed("દ્વિપક્ષીય × પડોશી સંબંધો", "Bilateral X Neighbourhood"),
                    )
                ),
                TopicSeed(
                    name = "પ્રાદેશિક જૂથો",
                    microthemes = listOf(
                        MicrothemeSeed("પડોશી પ્રાદેશિક જૂથો", "Groupings X Neighbourhood"),
                        MicrothemeSeed("પ્રાદેશિક જૂથો", "Groupings X Regional"),
                    )
                ),
                TopicSeed(
                    name = "ઊર્જા સુરક્ષા અને ભૂ-રાજનીતિ",
                    microthemes = listOf(
                        MicrothemeSeed("ઊર્જા સુરક્ષા", "Energy Security"),
                        MicrothemeSeed("ભારતના હિતોને અસર કરતી ભૂ-રાજનીતિ", "Geo-politics affecting India's Interest"),
                    )
                ),
                TopicSeed(
                    name = "ડાયસ્પોરા અને પરચૂરણ",
                    microthemes = listOf(
                        MicrothemeSeed("ભારતીય ડાયસ્પોરા (વિદેશી ભારતીયો)", "Indian Diaspora"),
                        MicrothemeSeed("પરચૂરણ", "Miscellaneous"),
                    )
                ),
                TopicSeed(
                    name = "સંયુક્ત રાષ્ટ્ર અને આંતરરાષ્ટ્રીય નાણાં",
                    microthemes = listOf(
                        MicrothemeSeed("સંયુક્ત રાષ્ટ્ર, એજન્સીઓ અને સંબંધિત સંસ્થાઓ", "United Nations, Agencies, Adjacent Bodies"),
                        MicrothemeSeed("વિશ્વ બેંક, IMF, ADB, આંતરરાષ્ટ્રીય નાણાં", "World Bank, IMF, ADB, International Finance"),
                    )
                ),
                TopicSeed(
                    name = "WTO અને અન્ય UPSC",
                    microthemes = listOf(
                        MicrothemeSeed("વિશ્વ વ્યાપાર સંગઠન (WTO)", "WTO"),
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "આર્થિક વિકાસ",
            topics = listOf(
                TopicSeed(
                    name = "વૃદ્ધિ, GDP અને આયોજન",
                    microthemes = listOf(
                        MicrothemeSeed("આર્થિક વિકાસ, LPG અને આયોજન", "Economic Growth, LPG, Planning"),
                        MicrothemeSeed("રાષ્ટ્રીય આવક હિસાબ (GDP)", "National Income Accounting(GDP)"),
                    )
                ),
                TopicSeed(
                    name = "સમાવેશી વિકાસ",
                    microthemes = listOf(
                        MicrothemeSeed("સમાવેશી વિકાસ", "Inclusive Growth"),
                        MicrothemeSeed("સમાવેશી વિકાસ × મૂડીવાદ", "Inclusive Growth X Capitalism"),
                        MicrothemeSeed("સમાવેશી વૃદ્ધિ × માળખું", "Inclusive Growth X Infrastructure"),
                        MicrothemeSeed("સમાવેશી વિકાસ × જાહેર ખર્ચ", "Inclusive Growth X Public Expenditure"),
                        MicrothemeSeed("સમાવેશી વિકાસ × ટકાઉ વિકાસ", "Inclusive Growth X Sustainable Development"),
                    )
                ),
                TopicSeed(
                    name = "બજેટ, કર અને રાજકોષીય નીતિ",
                    microthemes = listOf(
                        MicrothemeSeed("વસ્તુ અને સેવા કર (GST)", "GST"),
                        MicrothemeSeed("બજેટ અને રાજકોષીય નીતિ", "Budget, Fiscal Policy"),
                        MicrothemeSeed("લિંગ બજેટિંગ", "Gender Budgeting"),
                    )
                ),
                TopicSeed(
                    name = "RBI અને નાણાકીય સમાવેશ",
                    microthemes = listOf(
                        MicrothemeSeed("ભારતીય રિઝર્વ બેંકનાં કાર્યો", "RBI X Functions"),
                        MicrothemeSeed("નાણાકીય સમાવેશ અને પ્રાથમિકતા ક્ષેત્ર ધિરાણ", "Financial Inclusion, PSL"),
                    )
                ),
                TopicSeed(
                    name = "ડિજિટલ ચુકવણી અને CSR",
                    microthemes = listOf(
                        MicrothemeSeed("ડિજિટલ ચુકવણી અને ડિજિટલ માળખું", "Digital Payments, Digital Infrastructure"),
                        MicrothemeSeed("કોર્પોરેટ સામાજિક જવાબદારી", "Corporate Social Responsibility"),
                    )
                ),
                TopicSeed(
                    name = "બેરોજગારી અને શ્રમ સુધારા",
                    microthemes = listOf(
                        MicrothemeSeed("બેરોજગારી", "Unemployment"),
                        MicrothemeSeed("શ્રમ સુધારા", "Labour Reform"),
                    )
                ),
                TopicSeed(
                    name = "સુધારા (LPG), SEZ અને ક્રાંતિઓ",
                    microthemes = listOf(
                        MicrothemeSeed("ક્રાંતિઓ અને મિશનો", "Revolutions and Missions"),
                        MicrothemeSeed("LPG સુધારા (ઉદારીકરણ, ખાનગીકરણ, વૈશ્વિકીકરણ)", "LPG Reforms"),
                        MicrothemeSeed("વિશેષ આર્થિક ક્ષેત્ર (SEZ)", "SEZ"),
                    )
                ),
                TopicSeed(
                    name = "વેપાર અને બાહ્ય ક્ષેત્ર",
                    microthemes = listOf(
                        MicrothemeSeed("ચુકવણી સંતુલન, FDI, FPI અને બાહ્ય ભંડોળ", "BoP, FDI, FPI, External Financing"),
                        MicrothemeSeed("વિદેશી વિનિમય અને ચલણ અવમૂલ્યન", "Foreign Exchange, Currency Devaluation"),
                        MicrothemeSeed("વેપાર", "Trade"),
                    )
                ),
                TopicSeed(
                    name = "માળખું, ઉત્પાદન અને ઊર્જા",
                    microthemes = listOf(
                        MicrothemeSeed("ઉત્પાદન ક્ષેત્ર", "Manufacturing Sector"),
                        MicrothemeSeed("હવાઈમથકો × માળખું", "Airports X Infrastructure"),
                        MicrothemeSeed("માળખાકીય ક્ષેત્ર", "Infrastructure Sector"),
                        MicrothemeSeed("PPP × માળખું", "PPP X Infrastructure"),
                        MicrothemeSeed("પુનઃપ્રાપ્ય ઊર્જા ક્ષેત્ર", "Renewable Energy Sector"),
                    )
                ),
                TopicSeed(
                    name = "વસ્તી લાભાંશ અને સંભાળ અર્થતંત્ર",
                    microthemes = listOf(
                        MicrothemeSeed("સંભાળ × નાણાકીય અર્થતંત્ર", "Care X Monetized Economy"),
                        MicrothemeSeed("વસ્તીવિષયક લાભાંશ (Demographic Dividend)", "Demographic Dividend"),
                    )
                ),
                TopicSeed(
                    name = "સંસ્થાઓ",
                    microthemes = listOf(
                        MicrothemeSeed("બિન-બંધારણીય / વૈધાનિક સંસ્થાઓ", "Non-Constitutional/Statutory Bodies"),
                    )
                ),
                TopicSeed(
                    name = "ખાદ્ય પ્રક્રિયા, રોકાણ ભંડોળ અને અન્ય UPSC",
                    microthemes = listOf(
                        MicrothemeSeed("ખાદ્ય પ્રક્રિયા ક્ષેત્ર", "Food Processing Sector"),
                        MicrothemeSeed("રોકાણ ભંડોળો", "Investment Funds"),
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાત અર્થતંત્ર અને ઔદ્યોગિક વિકાસ",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાત અર્થતંત્ર અને ઔદ્યોગિક વિકાસ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "કૃષિ",
            topics = listOf(
                TopicSeed(
                    name = "પાક પદ્ધતિ અને ખેતી પ્રણાલી",
                    microthemes = listOf(
                        MicrothemeSeed("પાક વૈવિધ્યકરણ", "Crop Diversification"),
                        MicrothemeSeed("પાક પદ્ધતિ", "Cropping pattern"),
                        MicrothemeSeed("સંકલિત કૃષિ પ્રણાલી", "Integrated Farming System"),
                        MicrothemeSeed("ઓર્ગેનિક ખેતી", "Organic Farming"),
                    )
                ),
                TopicSeed(
                    name = "મિલેટ્સ, કઠોળ અને બાગાયત",
                    microthemes = listOf(
                        MicrothemeSeed("મિલેટ્સ, કઠોળ", "Millets, Pulses"),
                        MicrothemeSeed("સંબંધિત ક્ષેત્ર × બાગાયત", "Allied Sector X Horticulture"),
                    )
                ),
                TopicSeed(
                    name = "સિંચાઈ અને જળ સંગ્રહ",
                    microthemes = listOf(
                        MicrothemeSeed("સિંચાઈ", "Irrigation"),
                        MicrothemeSeed("સૂક્ષ્મ સિંચાઈ", "Micro-Irrigation"),
                        MicrothemeSeed("જળ સંગ્રહ અને સંરક્ષણ", "Water Storage and Conservation"),
                    )
                ),
                TopicSeed(
                    name = "વિપણન, ધિરાણ અને કરાર ખેતી",
                    microthemes = listOf(
                        MicrothemeSeed("કૃષિ વિપણન", "Agri-Marketing"),
                        MicrothemeSeed("ટેકનોલોજી × કૃષિ ધિરાણ", "Tech X Agriculture Credit"),
                        MicrothemeSeed("કરાર ખેતી, જમીન પટ્ટો", "Contract farming, land leasing"),
                    )
                ),
                TopicSeed(
                    name = "ટેકનોલોજી અને ઉત્પાદકતા",
                    microthemes = listOf(
                        MicrothemeSeed("ટેકનોલોજી × કૃષિ ઉત્પાદન અને વિપણન", "Tech X Agri Production and Marketing"),
                        MicrothemeSeed("ટેકનોલોજી × ફાર્મ ઉત્પાદકતા અને આવક", "Tech X Farm Productivity and Income"),
                    )
                ),
                TopicSeed(
                    name = "ક્રાંતિઓ અને મિશનો",
                    microthemes = listOf(
                        MicrothemeSeed("ક્રાંતિઓ અને મિશનો", "Revolutions and Missions"),
                    )
                ),
                TopicSeed(
                    name = "ખાદ્ય સુરક્ષા, PDS અને વીમો",
                    microthemes = listOf(
                        MicrothemeSeed("બફર સ્ટોક અને ખાદ્ય સુરક્ષા", "Buffer Stock & Food Security"),
                        MicrothemeSeed("પાક વીમો", "Crop Insurance"),
                        MicrothemeSeed("જાહેર વિતરણ પ્રણાલી (PDS)", "PDS"),
                    )
                ),
                TopicSeed(
                    name = "સબસિડી અને પશુધન",
                    microthemes = listOf(
                        MicrothemeSeed("કૃષિ : સબસિડી અને સહાય", "Subsidies X Agriculture"),
                        MicrothemeSeed("સંબંધિત ક્ષેત્ર : પશુધન", "Allied Sector X Livestock"),
                    )
                ),
                TopicSeed(
                    name = "ભૂમિ સુધારા",
                    microthemes = listOf(
                        MicrothemeSeed("ભૂમિ સુધારા × કાયદા આધારિત", "Land Reform X Act Based"),
                        MicrothemeSeed("ભૂમિ સુધારા", "Land Reforms"),
                    )
                ),
                TopicSeed(
                    name = "અન્ય UPSC માઇક્રોથીમ્સ",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાતમાં સહકારી ચળવળ",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતમાં સહકારી ચળવળ"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "વિજ્ઞાન અને ટેકનોલોજી",
            topics = listOf(
                TopicSeed(
                    name = "ઉભરતી ટેકનોલોજી, IT, AI અને નેનો",
                    microthemes = listOf(
                        MicrothemeSeed("ઉભરતી ટેકનોલોજી × IT", "Emerging Tech X IT"),
                        MicrothemeSeed("કૃત્રિમ બુદ્ધિમત્તા (AI)", "AI"),
                        MicrothemeSeed("નેનોટેકનોલોજી, કાર્બન", "Nanotechnology, Carbon"),
                    )
                ),
                TopicSeed(
                    name = "સામાન્ય વિજ્ઞાન",
                    microthemes = listOf(
                        MicrothemeSeed("સામાન્ય વિજ્ઞાન", "General science"),
                    )
                ),
                TopicSeed(
                    name = "આરોગ્ય ટેકનોલોજી, રસી અને જૈવ-ટેક",
                    microthemes = listOf(
                        MicrothemeSeed("ચિકિત્સા અને આરોગ્ય ટેકનોલોજીઓ", "Medical and Health Technologies"),
                        MicrothemeSeed("રસીઓ", "Vaccines"),
                        MicrothemeSeed("આનુવંશિકી, જૈવ-ટેકનોલોજી", "Genetics, Biotechnology"),
                    )
                ),
                TopicSeed(
                    name = "નોબેલ પુરસ્કારો",
                    microthemes = listOf(
                        MicrothemeSeed("નોબેલ પુરસ્કારો", "Nobel Prizes"),
                    )
                ),
                TopicSeed(
                    name = "રોબોટિક્સ, સામગ્રી વિજ્ઞાન, રમતગમત",
                    microthemes = listOf(
                        MicrothemeSeed("રોબોટિક્સ, સામગ્રી વિજ્ઞાન, રમતગમત", "Robotics, Material Science, Sports"),
                    )
                ),
                TopicSeed(
                    name = "કટોકટી અને દૈનિક ઉકેલ",
                    microthemes = listOf(
                        MicrothemeSeed("કટોકટી સંચાલનમાં ટેકનોલોજી", "Tech in Crisis Management"),
                        MicrothemeSeed("દૈનિક પડકારો માટે ટેકનોલોજીકલ ઉકેલો", "Tech solutions for daily challenges"),
                    )
                ),
                TopicSeed(
                    name = "ભારતીયોની સિદ્ધિઓ",
                    microthemes = listOf(
                        MicrothemeSeed("વિજ્ઞાન અને ટેકનોલોજીમાં ભારતીયોની સિદ્ધિઓ", "Achievements of Indians in S&T"),
                    )
                ),
                TopicSeed(
                    name = "પરમાણુ ઊર્જા",
                    microthemes = listOf(
                        MicrothemeSeed("પરમાણુ ઊર્જા નીતિ", "Nuclear Energy Policy"),
                        MicrothemeSeed("પરમાણુ ઊર્જા ટેકનોલોજી", "Nuclear Energy Technology"),
                    )
                ),
                TopicSeed(
                    name = "સંરક્ષણ",
                    microthemes = listOf(
                        MicrothemeSeed("સંરક્ષણ", "Defence"),
                    )
                ),
                TopicSeed(
                    name = "બૌદ્ધિક સંપદા અધિકારો",
                    microthemes = listOf(
                        MicrothemeSeed("બૌદ્ધિક સંપદા અધિકારો (IPR)", "IPR"),
                    )
                ),
                TopicSeed(
                    name = "અવકાશ કાર્યક્રમો",
                    microthemes = listOf(
                        MicrothemeSeed("અવકાશ કાર્યક્રમો × ભારત", "Space Programs X IND"),
                        MicrothemeSeed("અવકાશ કાર્યક્રમો × આંતરરાષ્ટ્રીય", "Space Programs X Intl"),
                        MicrothemeSeed("અવકાશ × સિદ્ધાંત", "Space X Theory"),
                    )
                ),
                TopicSeed(
                    name = "અન્ય UPSC માઇક્રોથીમ્સ",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાતમાં વિજ્ઞાન, ટેકનોલોજી અને ઊર્જા",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતમાં વિજ્ઞાન, ટેકનોલોજી અને ઊર્જા"),
                    )
                ),
                TopicSeed(
                    name = "રોજિંદા જીવનમાં વિજ્ઞાન",
                    microthemes = listOf(
                        MicrothemeSeed("રોજિંદા જીવનમાં વિજ્ઞાન અને ટેકનોલોજી"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "પર્યાવરણ",
            topics = listOf(
                TopicSeed(
                    name = "પ્રદૂષણ (વાયુ, જળ, ઘન કચરો)",
                    microthemes = listOf(
                        MicrothemeSeed("વાયુ પ્રદૂષણ અને સંબંધિત મુદ્દાઓ", "Air Pollution and Related Issues"),
                        MicrothemeSeed("ઘન કચરો", "Solid Wastes"),
                        MicrothemeSeed("જળ પ્રદૂષણ અને સંબંધિત મુદ્દાઓ", "Water Pollution and Related Issues"),
                    )
                ),
                TopicSeed(
                    name = "જૈવવિવિધતા અને વેટલેન્ડ",
                    microthemes = listOf(
                        MicrothemeSeed("જૈવ વિવિધતા", "Biodiversity"),
                        MicrothemeSeed("ભેજવાળી જમીનો (વેટલેન્ડ)", "Wetlands"),
                    )
                ),
                TopicSeed(
                    name = "આબોહવા પરિવર્તન અને ટકાઉ વિકાસ",
                    microthemes = listOf(
                        MicrothemeSeed("આબોહવા પરિવર્તન", "Climate Change"),
                        MicrothemeSeed("સમાવેશી વિકાસ × ટકાઉ વિકાસ", "Inclusive Growth X Sustainable Development"),
                    )
                ),
                TopicSeed(
                    name = "EIA અને ખાણકામ જોખમ",
                    microthemes = listOf(
                        MicrothemeSeed("પર્યાવરણીય અસર મૂલ્યાંકન (EIA)", "EIA"),
                        MicrothemeSeed("ખાણકામ જોખમો", "Mining Hazards"),
                    )
                ),
                TopicSeed(
                    name = "EV, રિયો પરિવાર અને નદી જોડાણ",
                    microthemes = listOf(
                        MicrothemeSeed("વિદ્યુત વાહનો (EV)", "EVs"),
                        MicrothemeSeed("રિયો પરિવાર / UNFCCC / IPCC", "Rio Family/UNFCCC/IPCC"),
                        MicrothemeSeed("નદી જોડાણ અને અસર", "River Linking and Impact"),
                    )
                ),
                TopicSeed(
                    name = "અન્ય UPSC માઇક્રોથીમ્સ",
                    microthemes = listOf(
                        MicrothemeSeed("અન્ય UPSC પ્રિલીમ્સ માઈક્રો થીમ્સ"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાતમાં પર્યાવરણ",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતમાં પર્યાવરણ: મુદ્દા અને પ્રયત્નો"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "આપત્તિ વ્યવસ્થાપન",
            topics = listOf(
                TopicSeed(
                    name = "આપત્તિના પ્રકારો",
                    microthemes = listOf(
                        MicrothemeSeed("વાદળફાટ", "Cloudbursts"),
                        MicrothemeSeed("બંધ તૂટવા", "Dam Failures"),
                        MicrothemeSeed("દુષ્કાળ", "Drought"),
                        MicrothemeSeed("ભૂકંપ", "Earthquake"),
                        MicrothemeSeed("ભૂસ્ખલન", "Landslides"),
                        MicrothemeSeed("સુનામી", "Tsunami"),
                        MicrothemeSeed("શહેરી પૂરો", "Urban floods"),
                    )
                ),
                TopicSeed(
                    name = "સજ્જતા અને જોખમ મૂલ્યાંકન",
                    microthemes = listOf(
                        MicrothemeSeed("આપત્તિ સજ્જતા અને સ્થિતિસ્થાપકતા", "Disaster Preparedness and Resilience"),
                        MicrothemeSeed("સંવેદનશીલતા અને જોખમ મૂલ્યાંકન", "Vulnerability and Risk Assessment"),
                    )
                ),
                TopicSeed(
                    name = "ગુજરાતમાં આપત્તિ",
                    microthemes = listOf(
                        MicrothemeSeed("ગુજરાતમાં આપત્તિઓ: સંવેદનશીલતા અને વ્યવસ્થાપન"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "આંતરિક સુરક્ષા",
            topics = listOf(
                TopicSeed(
                    name = "ઉગ્રવાદ અને બળવાખોરી",
                    microthemes = listOf(
                        MicrothemeSeed("ડાબેરી ઉગ્રવાદ (LWE)", "LWE"),
                        MicrothemeSeed("ઉત્તર-પૂર્વ બળવાખોરી", "North East Insurgency"),
                    )
                ),
                TopicSeed(
                    name = "ગુન્હેગારી, આતંકવાદ અને ટોળા હિંસા",
                    microthemes = listOf(
                        MicrothemeSeed("સંગઠિત ગુન્હેગારી અને આતંકવાદ", "Organized Crime and Terrorism"),
                        MicrothemeSeed("બાહ્ય રાજ્ય અને બિન-રાજ્ય અભિનેતાઓના જોખમો", "Threats from external state and non-state actors"),
                        MicrothemeSeed("નશીલા દ્રવ્યોની હેરફેર", "Drug Trafficking"),
                        MicrothemeSeed("ટોળા હિંસા", "Mob Violence"),
                    )
                ),
                TopicSeed(
                    name = "સાઇબર અને ડિજિટલ સુરક્ષા",
                    microthemes = listOf(
                        MicrothemeSeed("સાઇબર સુરક્ષા", "Cyber Security"),
                        MicrothemeSeed("માહિતી સુરક્ષા", "Data Protection"),
                        MicrothemeSeed("ડિજિટલ મીડિયા અને સુરક્ષા જોખમો", "Digital Media and Security Threats"),
                    )
                ),
                TopicSeed(
                    name = "નાણાં ધોળામણી",
                    microthemes = listOf(
                        MicrothemeSeed("નાણાં ધોળામણી અને તેનો પ્રતિરોધ", "Money Laundering and its prevention"),
                    )
                ),
                TopicSeed(
                    name = "સરહદી અને દરિયાઈ સુરક્ષા",
                    microthemes = listOf(
                        MicrothemeSeed("સરહદી વિસ્તાર સંચાલન", "Border Area Management"),
                        MicrothemeSeed("દરિયાઈ સુરક્ષા પડકારો", "Maritime Security Challenges"),
                    )
                ),
                TopicSeed(
                    name = "સુરક્ષા દળો",
                    microthemes = listOf(
                        MicrothemeSeed("સુરક્ષા દળોનો આદેશ", "Security Forces mandate"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "નીતિશાસ્ત્ર",
            topics = listOf(
                TopicSeed(
                    name = "નૈતિકતાનો પાયો, પરિણામ અને મૂલ્યોનું સ્વરૂપ",
                    microthemes = listOf(
                        MicrothemeSeed("નૈતિકતાના નિર્ધારકો", "Determinants of Ethics"),
                        MicrothemeSeed("નૈતિકતાનું સારતત્ત્વ", "Essence of Ethics"),
                        MicrothemeSeed("નૈતિકતા × પરિણામો", "Ethics X Consequences"),
                        MicrothemeSeed("નિયમનકારી નૈતિકતા (કર્તવ્યવાદ વિરૂદ્ધ પરિણામવાદ)", "Normative Ethics(Deontology vs Teleology)"),
                        MicrothemeSeed("પરિભાષા આધારિત", "Term Based"),
                        MicrothemeSeed("નૈતિક મૂલ્યોની કટોકટી", "Crisis of Ethical Values"),
                        MicrothemeSeed("મૂલ્યોનું સ્વરૂપ", "Nature of Values"),
                    )
                ),
                TopicSeed(
                    name = "વ્યવહારુ નૈતિકતા અને દ્વિધાનું નિરાકરણ",
                    microthemes = listOf(
                        MicrothemeSeed("વ્યવહારુ નૈતિકતા × પર્યાવરણ", "Applied Ethics X Environment"),
                        MicrothemeSeed("વ્યવહારુ નૈતિકતા × ટેકનોલોજી", "Applied Ethics X Tech"),
                        MicrothemeSeed("નૈતિક દ્વિધાનું નિરાકરણ", "Ethical Dilemma Resolution"),
                        MicrothemeSeed("ખાનગી અને જાહેર ક્ષેત્રમાં નૈતિકતા", "Ethics in Private and Public sphere"),
                    )
                ),
                TopicSeed(
                    name = "શિક્ષણ અને નેતાઓના ઉપદેશ",
                    microthemes = listOf(
                        MicrothemeSeed("શૈક્ષણિક સંસ્થાઓની ભૂમિકા", "Role of Educational institutions"),
                        MicrothemeSeed("મહાન નેતાઓના ઉપદેશો", "Teachings of Great Leaders"),
                    )
                ),
                TopicSeed(
                    name = "વલણ (Attitude)",
                    microthemes = listOf(
                        MicrothemeSeed("નાગરિક સેવકો માટેનું વલણ", "Attitude for Civil Servants"),
                        MicrothemeSeed("વ્યક્તિઓ માટેનું વલણ", "Attitude for Individuals"),
                        MicrothemeSeed("વલણ × વ્યવહારુ બુદ્ધિ", "Attitude X Practical intelligence"),
                        MicrothemeSeed("નૈતિક અને રાજકીય વલણ", "Moral and Political Attitude"),
                        MicrothemeSeed("સંગઠનાત્મક વલણ", "Organisational Attitude"),
                        MicrothemeSeed("સામાજિક પ્રભાવ અને સમજાવટ", "Social influence and persuasion"),
                    )
                ),
                TopicSeed(
                    name = "ભાવનાત્મક બુદ્ધિ (EI/EQ)",
                    microthemes = listOf(
                        MicrothemeSeed("ભાવનાત્મક બુદ્ધિ × વહીવટ", "EI X Administration"),
                        MicrothemeSeed("ભાવનાત્મક બુદ્ધિ: ખ્યાલ અને ઉપયોગિતા", "EI: Concept and Utility"),
                        MicrothemeSeed("ભાવનાત્મક બુદ્ધિ × અંતરાત્માની કટોકટી", "EI X Crisis of Conscience"),
                        MicrothemeSeed("EQ વિરૂદ્ધ IQ", "EQ vs IQ"),
                    )
                ),
                TopicSeed(
                    name = "અવતરણ-આધારિત",
                    microthemes = listOf(
                        MicrothemeSeed("અવતરણ-આધારિત × અબ્દુલ કલામ", "Quote-based X Abdul Kalam"),
                        MicrothemeSeed("અવતરણ-આધારિત × અબ્રાહમ લિંકન", "Quote-based X Abraham Lincoln"),
                        MicrothemeSeed("અવતરણ-આધારિત × એરિસ્ટોટલ", "Quote-based X Aristotle"),
                        MicrothemeSeed("અવતરણ-આધારિત × દલાઈ લામા", "Quote-based X Dalai Lama"),
                        MicrothemeSeed("અવતરણ-આધારિત × એરિક એરિક્સન", "Quote-based X Erik Erikson"),
                        MicrothemeSeed("અવતરણ-આધારિત × ઈમેન્યુએલ કાન્ટ", "Quote-based X Immanuel Kant"),
                        MicrothemeSeed("અવતરણ-આધારિત × જવાહરલાલ નહેરુ", "Quote-based X Jawaharlal Nehru"),
                        MicrothemeSeed("જોન રોલ્સના વિચાર પર આધારિત", "Quote-based X John Rawl"),
                        MicrothemeSeed("અવતરણ-આધારિત × કૌટિલ્ય", "Quote-based X Kautilya"),
                        MicrothemeSeed("અવતરણ-આધારિત × મહાત્મા ગાંધી", "Quote-Based X Mahatma Gandhi"),
                        MicrothemeSeed("અવતરણ-આધારિત × પ્લેટો", "Quote-based X Plato"),
                        MicrothemeSeed("અવતરણ-આધારિત × પોટર સ્ટુઅટ", "Quote-based X Potter Stewart"),
                        MicrothemeSeed("અવતરણ-આધારિત × સરદાર પટેલ", "Quote-based X Sardar Patel"),
                        MicrothemeSeed("અવતરણ-આધારિત × સોક્રેટિસ", "Quote-based X Socrates"),
                        MicrothemeSeed("અવતરણ-આધારિત × સ્વામી વિવેકાનંદ", "Quote-based X Swami Vivekananda"),
                        MicrothemeSeed("અવતરણ-આધારિત × તિરુક્કુરલ", "Quote-based X Tirukkural"),
                        MicrothemeSeed("અવતરણ-આધારિત × વિલિયમ જેમ્સ", "Quote-based X William James"),
                    )
                ),
                TopicSeed(
                    name = "મૂલ્યો, પ્રામાણિકતા અને વિશ્વસનીયતા",
                    microthemes = listOf(
                        MicrothemeSeed("સહાનુભૂતિ અને કરુણા", "Empathy and Compassion"),
                        MicrothemeSeed("આધારભૂત મૂલ્યો", "Foundational values"),
                        MicrothemeSeed("નિષ્પક્ષતા અને પક્ષનિરપેક્ષતા", "Impartiality and Non-Partisanship"),
                        MicrothemeSeed("પ્રામાણિકતા", "Integrity"),
                        MicrothemeSeed("પ્રામાણિકતા × બુદ્ધિ × ઊજા", "Integrity X Intelligence X Energy"),
                        MicrothemeSeed("વિશ્વસનીયતા અને ધૈર્ય", "Trustworthiness and Fortitude"),
                    )
                ),
                TopicSeed(
                    name = "શાસનમાં નૈતિકતા",
                    microthemes = listOf(
                        MicrothemeSeed("જવાબદેહી અને નૈતિક શાસન", "Accountability and Ethical Governance"),
                        MicrothemeSeed("હિત સંઘર્ષ", "Conflict of Interest"),
                        MicrothemeSeed("બંધારણીય નૈતિકતા", "Constitutional Morality"),
                        MicrothemeSeed("કોર્પોરેટ શાસન", "Corporate Governance"),
                        MicrothemeSeed("આંતરરાષ્ટ્રીય સંબંધોમાં નૈતિક મુદ્દાઓ અને ભંડોળ", "Ethical Issues in International Relations and funding"),
                    )
                ),
                TopicSeed(
                    name = "કાયદા, સેવા મૂલ્યો અને પ્રોબિટી",
                    microthemes = listOf(
                        MicrothemeSeed("કાયદા, નિયમો, વિનિયમો, અંતરાત્મા", "Laws, Rules, Regulations, Conscience"),
                        MicrothemeSeed("જાહેર/નાગરિક સેવાના મૂલ્યો", "Public/Civil Service Values"),
                        MicrothemeSeed("કાર્ય સંસ્કૃતિ", "Work Culture"),
                        MicrothemeSeed("નાગરિક ચાટર", "Citizens Charter"),
                        MicrothemeSeed("નૈતિક સંહિતા અને આચાર સંહિતા", "Codes of Ethics and Codes of Conduct"),
                        MicrothemeSeed("ભ્રષ્ટાચાર", "Corruption"),
                        MicrothemeSeed("પ્રામાણિકતા (પ્રોબિટી)", "Probity"),
                        MicrothemeSeed("માહિતીનો અધિકાર (RTI)", "RTI"),
                        MicrothemeSeed("જાહેર ભંડોળનો ઉપયોગ", "Utilization of Public Funds"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "કેસ સ્ટડીઝ",
            topics = listOf(
                TopicSeed(
                    name = "પ્રામાણિકતા, ભ્રષ્ટાચાર અને જાહેર નાણાં",
                    microthemes = listOf(
                        MicrothemeSeed("પ્રામાણિકતા અને નૈતિક દ્વિધા (જાહેર સેવા)", "सत्यनिष्ठा और नैतिक दुविधा (लोक सेवा)"),
                        MicrothemeSeed("ભ્રષ્ટાચાર, લાંચ અને જાહેર નાણાંનો દુરુપયોગ", "भ्रष्टाचार, रिश्वत और लोक निधि का दुरुपयोग"),
                    )
                ),
                TopicSeed(
                    name = "અંગત જીવન અને કાર્યસ્થળ",
                    microthemes = listOf(
                        MicrothemeSeed("અંગત જીવન અને કાર્યસ્થળ નીતિશાસ્ત્ર", "व्यक्तिगत जीवन और कार्यस्थल नैतिकता"),
                    )
                ),
                TopicSeed(
                    name = "શાસન અને નીતિ-અમલ",
                    microthemes = listOf(
                        MicrothemeSeed("શાસન, વહીવટ અને નીતિ-અમલ", "शासन, प्रशासन और नीति कार्यान्वयन"),
                    )
                ),
                TopicSeed(
                    name = "સંવેદનશીલ વર્ગો, સામાજિક ન્યાય અને શિક્ષણ",
                    microthemes = listOf(
                        MicrothemeSeed("મહિલા, બાળકો અને સંવેદનશીલ વર્ગો", "महिला, बच्चे और संवेदनशील वर्ग"),
                        MicrothemeSeed("સામાજિક ન્યાય, સમાનતા અને સામુદાયિક સંવાદિતા", "सामाजिक न्याय, समानता और सामुदायिक सौहार्द"),
                        MicrothemeSeed("શિક્ષણ", "शिक्षा"),
                    )
                ),
                TopicSeed(
                    name = "કાયદો-વ્યવસ્થા અને રાષ્ટ્રીય સુરક્ષા",
                    microthemes = listOf(
                        MicrothemeSeed("કાયદો-વ્યવસ્થા, પોલીસ અને સુરક્ષા", "कानून-व्यवस्था, पुलिस और सुरक्षा"),
                        MicrothemeSeed("રાષ્ટ્રીય સુરક્ષા અને આંતરરાષ્ટ્રીય નીતિશાસ્ત્ર", "राष्ट्रीय सुरक्षा और अंतर्राष्ट्रीय नैतिकता"),
                    )
                ),
                TopicSeed(
                    name = "પર્યાવરણ, આરોગ્ય અને આપત્તિ",
                    microthemes = listOf(
                        MicrothemeSeed("પર્યાવરણ અને ટકાઉ વિકાસ", "पर्यावरण और सतत विकास"),
                        MicrothemeSeed("આરોગ્ય અને ચિકિત્સા નીતિશાસ્ત્ર", "स्वास्थ्य और चिकित्सा नैतिकता"),
                        MicrothemeSeed("આપત્તિ અને કટોકટી સંચાલન", "आपदा और संकट प्रबंधन"),
                    )
                ),
                TopicSeed(
                    name = "કોર્પોરેટ અને ટેકનોલોજી",
                    microthemes = listOf(
                        MicrothemeSeed("વ્યવસાય અને કોર્પોરેટ નીતિશાસ્ત્ર", "व्यवसाय और कॉर्पोरेट नैतिकता"),
                        MicrothemeSeed("ટેકનોલોજી, AI અને ડિજિટલ નીતિશાસ્ત્ર", "तकनीक, AI और डिजिटल नैतिकता"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "નિબંધ",
            topics = listOf(
                TopicSeed(
                    name = "વિરોધાભાસ આધારિત નિબંધ",
                    microthemes = listOf(
                        MicrothemeSeed("બળ વિરુદ્ધ પ્રભાવ", "Force vs Influence"),
                        MicrothemeSeed("કાર્ય વિરુદ્ધ નિષ્ક્રિયતા", "Action vs Inaction"),
                        MicrothemeSeed("સાર્વત્રિક સત્ય વિરુદ્ધ વ્યવહારિક પહોંચ", "Universal truth vs Practical access"),
                        MicrothemeSeed("સાતત્ય વિરુદ્ધ પરિવર્તન", "Continuity vs Change"),
                        MicrothemeSeed("શોધ વિરુદ્ધ સર્જન", "Discovery vs Creation"),
                        MicrothemeSeed("પ્રક્રિયા વિરુદ્ધ લક્ષ્ય", "Process vs Goal"),
                        MicrothemeSeed("તર્ક વિરુદ્ધ અંતઃપ્રજ્ઞા", "Reason vs Intuition"),
                        MicrothemeSeed("સ્પષ્ટતા વિરુદ્ધ અસ્પષ્ટતા", "Clarity vs Ambiguity"),
                        MicrothemeSeed("સંઘર્ષ વિરુદ્ધ સુમેળ", "Conflict vs Harmony"),
                        MicrothemeSeed("વૃદ્ધિ વિરુદ્ધ ટકાઉપણું", "Growth vs Sustainability"),
                        MicrothemeSeed("મુશ્કેલી વિરુદ્ધ લાભ", "Hardship vs Advantage"),
                        MicrothemeSeed("પાસે હોવું વિરુદ્ધ ઇચ્છવું", "Having vs Wanting"),
                        MicrothemeSeed("જ્ઞાન વિરુદ્ધ ડહાપણ", "Knowledge vs Wisdom"),
                        MicrothemeSeed("દીર્ઘકાલીન દૃષ્ટિ વિરુદ્ધ ટૂંકા ગાળાની દૃષ્ટિ", "Long term view vs Short term view"),
                        MicrothemeSeed("જોડાણ વિરુદ્ધ એકાંત", "Connection vs Isolation"),
                        MicrothemeSeed("શંકા વિરુદ્ધ શ્રદ્ધા", "Doubt vs Belief"),
                        MicrothemeSeed("સ્વતંત્રતા વિરુદ્ધ સાચાપણું", "Freedom vs Rightness"),
                        MicrothemeSeed("ન્યાય વિરુદ્ધ દાન-કરુણા", "Justice vs Charity"),
                        MicrothemeSeed("તર્ક વિરુદ્ધ સૌંદર્ય", "Logic vs Beauty"),
                        MicrothemeSeed("સામાન્ય વિરુદ્ધ અસામાન્ય", "Ordinary vs Extraordinary"),
                        MicrothemeSeed("પ્રતિબંધ વિરુદ્ધ માંગ", "Restriction vs Demand"),
                        MicrothemeSeed("સરળતા વિરુદ્ધ ઊંડાણ", "Simplicity vs Depth"),
                        MicrothemeSeed("સાર વિરુદ્ધ અનુકરણ", "Substance vs Imitation"),
                    )
                ),
                TopicSeed(
                    name = "વિષય આધારિત નિબંધ",
                    microthemes = listOf(
                        MicrothemeSeed("નીતિશાસ્ત્ર, પ્રામાણિકતા અને સિવિલ સેવા"),
                        MicrothemeSeed("ટેકનોલોજી, મીડિયા અને આધુનિક જીવન"),
                        MicrothemeSeed("ભારતીય અર્થતંત્ર અને રાજકોષીય નીતિ"),
                        MicrothemeSeed("સમાજ, સંસ્કૃતિ અને માનવ મૂલ્યો"),
                        MicrothemeSeed("ભારત અને વિશ્વ: ભૂ-રાજકારણ અને ઓળખ"),
                        MicrothemeSeed("શિક્ષણ, આરોગ્ય અને માનવ વિકાસ"),
                        MicrothemeSeed("પર્યાવરણ, આબોહવા અને ટકાઉપણું"),
                    )
                ),
                TopicSeed(
                    name = "વિવિધ",
                    microthemes = listOf(
                        MicrothemeSeed("વિવિધ (Off Topic)"),
                    )
                ),
            )
        ),
        SubjectSeed(
            subjectName = "વિવિધ",
            topics = listOf(
                TopicSeed(
                    name = "સમાચારમાં વ્યક્તિઓ, પુરસ્કારો અને પુસ્તકો",
                    microthemes = listOf(
                        MicrothemeSeed("સમાચારોમાં વ્યક્તિઓ", "Person in News"),
                        MicrothemeSeed("રાષ્ટ્રીય, આંતરરાષ્ટ્રીય પુરસ્કારો (નોબેલ નહીં)", "National,International Prize(Not Nobel)"),
                        MicrothemeSeed("પુસ્તકો", "Books"),
                    )
                ),
                TopicSeed(
                    name = "કોર્પોરેટ કંપનીઓ અને પરચૂરણ",
                    microthemes = listOf(
                        MicrothemeSeed("કોર્પોરેટ કંપનીઓ", "Corporate Companies"),
                        MicrothemeSeed("પરચૂરણ", "Miscellaneous"),
                    )
                ),
            )
        ),
    )

    /** Every microtheme of the catalogue, in the order the user wrote them. */
    val microthemeCount: Int = subjects.sumOf { subject -> subject.topics.sumOf { it.microthemes.size } }

    /** Every topic of the catalogue, in the order the user wrote them. */
    val topicCount: Int = subjects.sumOf { it.topics.size }
}
