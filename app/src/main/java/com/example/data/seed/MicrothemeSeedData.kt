package com.example.data.seed

import com.example.data.db.DashboardTileConfigEntity
import com.example.data.db.ExamEntity
import com.example.data.db.LibraryFolderEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity

/**
 * Authoritative seed data for all 15 Subjects and all 284 Microthemes
 * localized into exam-accurate Gujarati while preserving English search aliases & exact IDs.
 */
object MicrothemeSeedData {

    const val REASONING_SUBJECT_ID = 13L
    const val CURRENT_AFFAIRS_SUBJECT_ID = 14L
    const val CSAT_SUBJECT_ID = 15L
    /**
     * 4 = the CSAT-only plan: the 52 themes are re-checked (and inserted where missing) in the
     * user's own CSAT subject, in Prelims and Mains, together with
     * [com.example.data.repository.AppRepository.applyCsatOnlyMicrothemePlanIfNeeded].
     */
    const val CSAT_CATALOG_VERSION = 4

    val defaultExams: List<ExamEntity> = listOf(
        ExamEntity(1L, "UPSC", "UPSC", "Union Public Service Commission", "", "#9255F5", 1, true),
        ExamEntity(2L, "GPSC", "GPSC", "Gujarat Public Service Commission", "", "#38BDF8", 2, true)
    )

    val subjects: List<SubjectEntity> = listOf(
        SubjectEntity(1L, "ભારતીય રાજવ્યવસ્થા", "ભારતીય રાજવ્યવસ્થા", "GS-II • Prelims", "#38BDF8", 1, false, 33, 226, englishAlias = "Polity"),
        SubjectEntity(2L, "ભારતીય અર્થતંત્ર", "ભારતીય અર્થતંત્ર", "GS-III • Prelims", "#A855F7", 2, false, 28, 273, englishAlias = "Economics"),
        SubjectEntity(3L, "ભૂગોળ", "ભૂગોળ", "GS-I • Prelims", "#D97706", 3, false, 23, 204, englishAlias = "Geography"),
        SubjectEntity(4L, "કૃષિ", "કૃષિ", "GS-III • Prelims", "#6366F1", 4, false, 9, 83, englishAlias = "Agriculture"),
        SubjectEntity(5L, "આધુનિક ભારતનો ઇતિહાસ", "આધુનિક ભારતનો ઇતિહાસ", "GS-I • Prelims", "#EF4444", 5, false, 16, 153, englishAlias = "Modern History"),
        SubjectEntity(6L, "પર્યાવરણ અને પરિસ્થિતિકી", "પર્યાવરણ અને પરિસ્થિતિકી", "GS-III • Prelims", "#10B981", 6, false, 20, 314, englishAlias = "Environment"),
        SubjectEntity(7L, "આંતરરાષ્ટ્રીય સંબંધો", "આંતરરાષ્ટ્રીય સંબંધો", "GS-II • Prelims", "#F97316", 7, false, 13, 152, englishAlias = "International Relations"),
        SubjectEntity(8L, "શાસન વ્યવસ્થા", "શાસન વ્યવસ્થા", "GS-II • Prelims", "#EC4899", 8, false, 15, 115, englishAlias = "Governance"),
        SubjectEntity(9L, "કલા અને સંસ્કૃતિ", "કલા અને સંસ્કૃતિ", "GS-I • Prelims", "#EAB308", 9, false, 34, 179, englishAlias = "Art & Culture, Arts & Culture"),
        SubjectEntity(10L, "વિજ્ઞાન અને ટેક્નોલોજી", "વિજ્ઞાન અને ટેક્નોલોજી", "GS-III • Prelims", "#0EA5E9", 10, false, 23, 231, englishAlias = "Science & Technology"),
        SubjectEntity(11L, "અન્ય વિષયો", "અન્ય વિષયો", "Prelims", "#94A3B8", 11, false, 8, 61, englishAlias = "Off Topics"),
        SubjectEntity(12L, "નૈતિકતા", "નૈતિકતા", "GS-IV • Prelims", "#64748B", 12, false, 3, 3, englishAlias = "Ethics"),
        SubjectEntity(13L, "તર્ક", "તર્ક", "GPSC • Prelims", "#14B8A6", 13, false, 7, 1086, englishAlias = "Reasoning, Logical Reasoning, રિઝનિંગ"),
        SubjectEntity(14L, "કરંટ અફેર્સ", "કરંટ અફેર્સ", "Prelims", "#0891B2", 14, false, 0, 0, englishAlias = "Current Affairs"),
        SubjectEntity(
            id = CSAT_SUBJECT_ID,
            name = "CSAT",
            gujaratiName = "CSAT",
            paperTag = "CSAT • Prelims",
            colorHex = "#EC4899",
            sortOrder = 15,
            isCustom = false,
            expectedMicrothemesCount = 52,
            expectedHistoricalQsCount = 0,
            englishAlias = "CSAT, Civil Services Aptitude Test, Paper-II, સીસેટ, સિસેટ"
        )
    )

    /**
     * Built-in microthemes for the Reasoning subject (id 13), mirroring the
     * "❖" section headings of "Reasoning by Bakul Patel (2025).pdf". One row per
     * section heading; ids are stable so fresh installs and the v16 data migration
     * agree on the very same microthemes.
     */
    val reasoningMicrothemes: List<MicrothemeEntity> = listOf(
        m(3001L, 13L, 1, "પરસ્પર અગત્યના સંબંધોની કેટલીક જોડીઓ", 0, "Reasoning"),
        m(3002L, 13L, 2, "અગત્યના કેટલાક એકથી વધુ સંબંધોનું એકીકરણ", 0, "Reasoning"),
        m(3003L, 13L, 3, "સંબંધોનો આંબો", 0, "Reasoning"),
        m(3004L, 13L, 4, "વિકલ્પમાં આપેલ ચાર આકૃતિઓ પસી, આપેલા ત્રણ વિકલ્પોના પરસ્પર સંબંધોને યોગ્ય રીતે દર્શાવતી", 0, "Reasoning"),
        m(3005L, 13L, 5, "નીચેના શબ્દોને તાર્કિક અને અતાર્કિક વર્ગમાં ગોઠવો", 0, "Reasoning"),
        m(3006L, 13L, 6, "આપેલા પ્રશ્ન શબ્દમાંથી નીચેના આપેલા વિકલ્પો પસી કયો શબ્દ ન બની શકે તે જણાવો", 0, "Reasoning"),
        m(3007L, 13L, 7, "જુદું પડતું શોધો. (Odd One Out)", 0, "Reasoning")
    )

    private fun m(id: Long, subjectId: Long, srNo: Int, gujaratiName: String, qs: Int, englishAlias: String) =
        MicrothemeEntity(
            id = id,
            subjectId = subjectId,
            srNo = srNo,
            name = gujaratiName,
            historicalQuestionCount = qs,
            englishAlias = englishAlias
        )

    val microthemes: List<MicrothemeEntity> = reasoningMicrothemes + listOf(
        // 1. ભારતીય રાજવ્યવસ્થા (33 Microthemes | 226 Qs)
        m(101, 1, 1, "મૂળભૂત અધિકારો અને મૂળભૂત ફરજો", 21, "Fundamental Rights and Duties"),
        m(102, 1, 2, "રાજકીય સિદ્ધાંતો", 21, "Political Theory"),
        m(103, 1, 3, "ન્યાયતંત્ર", 19, "Judiciary"),
        m(104, 1, 4, "રાજ્યનીતિના માર્ગદર્શક સિદ્ધાંતો (DPSP)", 13, "DPSP"),
        m(105, 1, 5, "અનુસૂચિઓ અને બંધારણના ભાગો", 13, "Schedules/Parts"),
        m(106, 1, 6, "સંસદ અને સંસદીય પ્રક્રિયાઓ", 11, "Parliament Procedures"),
        m(107, 1, 7, "સંઘ અને રાજ્ય કારોબારી", 11, "Union and State Executive"),
        m(108, 1, 8, "૫મી અને ૬ઠ્ઠી અનુસૂચિ", 10, "5th & 6th Schedules"),
        m(109, 1, 9, "સ્થાનિક સ્વરાજ્યની સંસ્થાઓ", 9, "Local Self-Government"),
        m(110, 1, 10, "બિન-બંધારણીય અને વૈધાનિક સંસ્થાઓ", 9, "Non-Constitutional/Statutory Bodies"),
        m(111, 1, 11, "ખરડાના પ્રકારો", 9, "Types of Bills"),
        m(112, 1, 12, "ચૂંટણી અને સીમાંકન (Delimitation)", 8, "Elections, Delimitation"),
        m(113, 1, 13, "બંધારણીય સુધારા", 7, "Amendment"),
        m(114, 1, 14, "રાજ્યપાલ", 7, "Governor"),
        m(115, 1, 15, "સંસદના ગૃહો", 6, "Parliament Houses"),
        m(116, 1, 16, "નાણાપંચ (Finance Commission)", 5, "Finance Commission"),
        m(117, 1, 17, "સંસદ અને બજેટ પ્રક્રિયા", 5, "Parliament Budget"),
        m(118, 1, 18, "સંસદીય સમિતિઓ", 5, "Parliament Committees"),
        m(119, 1, 19, "લોકસભા અધ્યક્ષ (Speaker)", 5, "Parliament Speaker"),
        m(120, 1, 20, "રાષ્ટ્રપતિની સત્તાઓ", 5, "President Powers"),
        m(121, 1, 21, "સંઘવાદ (Federalism)", 4, "Federalism"),
        m(122, 1, 22, "આમુખ (Preamble)", 4, "Preamble"),
        m(123, 1, 23, "વૈકલ્પિક વિવાદ નિવારણ (ADR)", 3, "Alternate Dispute Resolution"),
        m(124, 1, 24, "રાષ્ટ્રપતિની ચૂંટણી", 3, "President Election"),
        m(125, 1, 25, "મહાન્યાયવાદી (Attorney General)", 2, "Attorney General"),
        m(126, 1, 26, "કટોકટીની જોગવાઈઓ", 2, "Emergency"),
        m(127, 1, 27, "ચર્ચામાં રહેલ વ્યક્તિઓ", 2, "Person in News"),
        m(128, 1, 28, "રીટ (Writs)", 2, "Writs"),
        m(129, 1, 29, "નાગરિકતા", 1, "Citizenship"),
        m(130, 1, 30, "નિયંત્રક અને મહાલેખાપરીક્ષક (CAG)", 1, "Comptroller and Auditor General CAG"),
        m(131, 1, 31, "રાજ્યોનું પુનર્ગઠન", 1, "States Reorganization"),
        m(132, 1, 32, "ટ્રિબ્યુનલ (ન્યાયાધિકરણ)", 1, "Tribunal"),
        m(133, 1, 33, "વિવિધ કાયદાઓ", 1, "Various Acts"),

        m(1553, 1, 34, "સંસદ × બજેટ", 5, "Parliament X Budget"),
        // 2. ભારતીય અર્થતંત્ર (28 Microthemes | 273 Qs)
        m(201, 2, 1, "બજેટ અને રાજકોષીય નીતિ", 33, "Budget, Fiscal Policy"),
        m(202, 2, 2, "RBI અને તરલતા વ્યવસ્થાપન", 20, "RBI Liquidity Management"),
        m(203, 2, 3, "નાણાકીય અને મૂડી બજાર", 19, "Finance/Capital Market"),
        m(204, 2, 4, "બેંકિંગ નિયમન", 17, "Banking Regulations"),
        m(205, 2, 5, "RBI ના કાર્યો", 17, "RBI Functions"),
        m(206, 2, 6, "આંતરરાષ્ટ્રીય વેપાર", 17, "Trade"),
        m(207, 2, 7, "માળખાકીય ક્ષેત્ર (Infrastructure)", 16, "Infrastructure Sector"),
        m(208, 2, 8, "આર્થિક વૃદ્ધિ, LPG સુધારા અને આયોજન", 14, "Economic Growth, LPG, Planning"),
        m(209, 2, 9, "ફુગાવો (મોંઘવારી)", 14, "Inflation"),
        m(210, 2, 10, "ડિજિટલ ચુકવણી અને ડિજિટલ માળખું", 13, "Digital Payments, Digital Infrastructure"),
        m(211, 2, 11, "GST (વસ્તુ અને સેવા કર)", 13, "GST"),
        m(212, 2, 12, "રાષ્ટ્રીય આવક ગણતરી (GDP)", 11, "National Income Accounting (GDP)"),
        m(213, 2, 13, "નાણાકીય સમાવેશન અને PSL", 9, "Financial Inclusion, PSL"),
        m(214, 2, 14, "બોન્ડ્સ અને ઋણ સાધનો", 9, "Bonds"),
        m(215, 2, 15, "વિશિષ્ટ બેંકો (Differentiated Banks)", 8, "Differentiated Banks"),
        m(216, 2, 16, "આર્થિક વૃદ્ધિ અને પંચવર્ષીય યોજનાઓ", 7, "Economic Growth Five Year Plans"),
        m(217, 2, 17, "BoP, FDI, FPI અને બાહ્ય ધિરાણ", 6, "BoP, FDI, FPI, External Financing"),
        m(218, 2, 18, "રોકાણ ભંડોળ (Investment Funds)", 5, "Investment Funds"),
        m(219, 2, 19, "વિદેશી હૂંડિયામણ અને ચલણ અવમૂલ્યન", 4, "Foreign Exchange, Currency Devaluation"),
        m(220, 2, 20, "વસ્તી વિષયક લાભાંશ (Demographic Dividend)", 4, "Demographic Dividend"),
        m(221, 2, 21, "આર્થિક પ્રવૃત્તિઓ", 4, "Economic Activities"),
        m(222, 2, 22, "પુનઃપ્રાપ્ય ઊર્જા ક્ષેત્ર", 4, "Renewable Energy Sector"),
        m(223, 2, 23, "આરોગ્ય સૂચકાંકો", 3, "Health Indicators"),
        m(224, 2, 24, "જમીન ઉપયોગ અને આયોજન", 2, "Land Use, Planning"),
        m(225, 2, 25, "ખાદ્ય પ્રસંસ્કરણ ક્ષેત્ર", 1, "Food Processing Sector"),
        m(226, 2, 26, "પરચૂરણ આર્થિક વિષયો", 1, "Miscellaneous"),
        m(227, 2, 27, "પરમાણુ ઊર્જા નીતિ", 1, "Nuclear Energy Policy"),
        m(228, 2, 28, "ચર્ચામાં રહેલ વ્યક્તિઓ", 1, "Person in News"),

        // 3. ભૂગોળ (23 Microthemes | 204 Qs)
        m(301, 3, 1, "વિશ્વ ભૂગોળ: નકશા આધારિત પ્રશ્નો", 32, "World Geography: Map based Questions"),
        m(302, 3, 2, "ભારતીય ભૂગોળ: નદીઓ અને સરોવરો", 30, "Indian Geography: Rivers, Lakes"),
        m(303, 3, 3, "ખનિજ તેલ અને કુદરતી સંસાધનો", 14, "Oil, Natural Resources"),
        m(304, 3, 4, "જંગલો અને કુદરતી વનસ્પતિ", 12, "Forests vegetation"),
        m(305, 3, 5, "વિશ્વ ભૂગોળ: નદીઓ, સમુદ્રો અને મહાસાગરો", 11, "World Geography: Rivers, Seas, Oceans"),
        m(306, 3, 6, "આબોહવાશાસ્ત્ર અને વાતાવરણ", 11, "Climatology Atmosphere"),
        m(307, 3, 7, "સમુદ્રશાસ્ત્ર (Oceanography)", 11, "Oceanography"),
        m(308, 3, 8, "મહત્વપૂર્ણ ખનિજો અને રેર અર્થ મિનરલ્સ", 9, "Critical Minerals, Rare Earth, Other Minerals"),
        m(309, 3, 9, "ભારતીય ભૂગોળ: નકશા આધારિત", 9, "Indian Geography: Map Based"),
        m(310, 3, 10, "ભારતીય ભૂગોળ: પર્વતો અને ટેકરીઓ", 8, "Indian Geography: Mountains, Hills"),
        m(311, 3, 11, "ભૂ-આકૃતિ વિજ્ઞાન (Geomorphology)", 8, "Geomorphology"),
        m(312, 3, 12, "બ્રહ્માંડ, સૂર્યમંડળ અને પૃથ્વી", 7, "Universe, Solar System and Earth"),
        m(313, 3, 13, "વિશ્વ ભૂગોળ: ખનિજો, તેલ અને કુદરતી સંસાધનો", 7, "World Geography: Minerals, Oil and other Natural Resources"),
        m(314, 3, 14, "આબોહવાના પ્રકારો", 7, "Climate Type"),
        m(315, 3, 15, "આબોહવાશાસ્ત્ર: પવનો અને દબાણ પટ્ટાઓ", 7, "Climatology Wind and Pressure Systems"),
        m(316, 3, 16, "આબોહવાશાસ્ત્ર: તાપમાન અને ઉષ્મા બજેટ", 5, "Climatology Temperature and Heat Budget"),
        m(317, 3, 17, "નદીઓ અને બંધો", 4, "Rivers Dams"),
        m(318, 3, 18, "વિશ્વ ભૂગોળ: અયનકાળ (Solstice)", 4, "World Geography: Solstice"),
        m(319, 3, 19, "આબોહવાશાસ્ત્ર: ચોમાસું, ENSO અને IOD", 3, "Climatology Monsoon, ENSO, IOD"),
        m(320, 3, 20, "આર્કટિક અને એન્ટાર્કટિક પ્રદેશો", 2, "Arctic, Antarctic"),
        m(321, 3, 21, "ચોક પોઇન્ટ્સ, કનેક્ટિવિટી પ્રોજેક્ટ્સ અને પાઇપલાઇન્સ", 1, "Choke Points, Connectivity Projects, Pipelines"),
        m(322, 3, 22, "આંતરરાષ્ટ્રીય સંગઠનો અને મહત્વપૂર્ણ ખનિજો", 1, "International Org Critical Minerals"),
        m(323, 3, 23, "રાષ્ટ્રીય ઉદ્યાનો", 1, "National Parks"),

        // 4. કૃષિ (9 Microthemes | 83 Qs)
        m(401, 4, 1, "પાક-વિશિષ્ટ વિગતો", 25, "Crop-specific details"),
        m(402, 4, 2, "ખેતી પદ્ધતિઓ અને તકનીકો", 24, "Farming Techniques"),
        m(403, 4, 3, "કૃષિ સબસિડી", 12, "Subsidies Agriculture"),
        m(404, 4, 4, "જમીનના પ્રકારો", 11, "Soils"),
        m(405, 4, 5, "GM પાકો (આનુવંશિક રીતે સુધારેલા પાકો)", 7, "GM Crops"),
        m(406, 4, 6, "કૃષિ બજાર વ્યવસ્થા", 1, "Agri-Marketing"),
        m(407, 4, 7, "કૃષિ સંલગ્ન ક્ષેત્ર અને પશુપાલન", 1, "Allied Sector Livestock"),
        m(408, 4, 8, "સંકલિત ખેતી પદ્ધતિ (IFS)", 1, "Integrated Farming System"),
        m(409, 4, 9, "ચર્ચામાં રહેલ વ્યક્તિઓ", 1, "Person in News"),

        // 5. આધુનિક ભારતનો ઇતિહાસ (16 Microthemes | 153 Qs)
        m(501, 5, 1, "સ્વાતંત્ર્ય સંગ્રામના વ્યક્તિત્વો", 32, "Freedom Movement Personalities"),
        m(502, 5, 2, "કાઉન્સિલ અધિનિયમો અને પંચો", 22, "Council Acts, Commissions"),
        m(503, 5, 3, "બિન-કોંગ્રેસ પક્ષો અને સંગઠનો", 14, "Non-Congress Parties/Organizations"),
        m(504, 5, 4, "બ્રિટિશ નીતિઓ", 12, "British Policies"),
        m(505, 5, 5, "યુરોપિયનોનું ભારતમાં આગમન", 10, "Advent of Europeans"),
        m(506, 5, 6, "રાષ્ટ્રીય આંદોલન (1927–1932)", 9, "National Movement 1927-1932"),
        m(507, 5, 7, "બ્રિટિશ આર્થિક નીતિઓ", 8, "British Policies Economic"),
        m(508, 5, 8, "સામાજિક સુધારા આંદોલનો", 8, "Movement Social Reform"),
        m(509, 5, 9, "બંગાળના ભાગલા અને સ્વદેશી-બહિષ્કાર આંદોલન", 7, "Bengal Partition, Swadeshi Boycott Movement"),
        m(510, 5, 10, "રાષ્ટ્રીય આંદોલન અને ક્રિપ્સ મિશન", 7, "National Movement Cripps Mission"),
        m(511, 5, 11, "હિંદ છોડો આંદોલન (QIM)", 6, "QIM Quit India Movement"),
        m(512, 5, 12, "આદિવાસી અને ખેડૂત આંદોલનો", 4, "Movements Tribals, Peasant"),
        m(513, 5, 13, "જમીન મહેસૂલ પદ્ધતિઓ", 4, "Land Revenue Systems"),
        m(514, 5, 14, "સત્યાગ્રહ આંદોલનો", 4, "Satyagrah"),
        m(515, 5, 15, "અસહકાર આંદોલન", 3, "Non-Cooperation Movement"),
        m(516, 5, 16, "ક્રાંતિકારી આંદોલન", 3, "Revolutionary Movement"),

        // 6. પર્યાવરણ અને પરિસ્થિતિકી (20 Microthemes | 314 Qs)
        m(601, 6, 1, "પ્રદૂષણ અને તેના સ્ત્રોતો", 35, "Pollution Sources"),
        m(602, 6, 2, "પર્યાવરણીય આંતરરાષ્ટ્રીય સંગઠનો અને સંધિઓ", 28, "International Org, Treaties Environment"),
        m(603, 6, 3, "રિયો સંમેલન / UNFCCC / IPCC", 26, "Rio Family/UNFCCC/IPCC"),
        m(604, 6, 4, "પ્રજાતિઓની વિશિષ્ટ લાક્ષણિકતાઓ", 23, "Species Peculiar features"),
        m(605, 6, 5, "વનસ્પતિ પ્રજાતિઓ", 19, "Species Plants"),
        m(606, 6, 6, "પરિસ્થિતિકી સિદ્ધાંતો", 17, "Ecological Theory"),
        m(607, 6, 7, "ભારતીય પર્યાવરણ કાયદાઓ", 17, "Indian Environment Acts"),
        m(608, 6, 8, "રાષ્ટ્રીય ઉદ્યાનો", 17, "National Parks"),
        m(609, 6, 9, "પ્રજાતિઓ અને તેમના નિવાસસ્થાન", 16, "Species Habitat"),
        m(610, 6, 10, "પ્રદૂષણની અસરો અને ઉપાયો", 15, "Pollution Impact & remediation"),
        m(611, 6, 11, "મુખ્ય પ્રજાતિઓ (Flagship Species) ની લાક્ષણિકતાઓ", 14, "Flagship Species Characteristics"),
        m(612, 6, 12, "ભારતની પર્યાવરણ નીતિ અને સંસ્થાઓ", 14, "India Environmental Policy/Body"),
        m(613, 6, 13, "જૈવિક ખાતરો અને જૈવ-ઈંધણ", 13, "Biofertilizers/Fuels"),
        m(614, 6, 14, "દરિયાઈ પરિસ્થિતિકી તંત્ર", 13, "Marine Ecosystem"),
        m(615, 6, 15, "જળવાયુ પરિવર્તન", 11, "Climate Change"),
        m(616, 6, 16, "પ્રજાતિઓ પરના જોખમો અને સંરક્ષણ પ્રયાસો", 10, "Species Threats and Conservation efforts"),
        m(617, 6, 17, "વિદેશી અને આક્રમક પ્રજાતિઓ", 9, "Species Exotic/Invasive"),
        m(618, 6, 18, "જળપ્લાવિત વિસ્તારો (Wetlands)", 8, "Wetlands"),
        m(619, 6, 19, "જૈવવિવિધતા", 6, "Biodiversity"),
        m(620, 6, 20, "પ્રદૂષણ અને એસિડ વર્ષા", 3, "Pollution Acid Rain"),

        // 7. આંતરરાષ્ટ્રીય સંબંધો (13 Microthemes | 152 Qs)
        m(701, 7, 1, "સંયુક્ત રાષ્ટ્ર (UN), એજન્સીઓ અને સંલગ્ન સંસ્થાઓ", 29, "United Nations, Agencies, Adjacent Bodies"),
        m(702, 7, 2, "પ્રાદેશિક જૂથો અને સંગઠનો", 25, "Groupings Regional"),
        m(703, 7, 3, "સંઘર્ષ વિસ્તારો અને વ્યૂહાત્મક પ્રદેશો", 22, "Conflict Zones/Areas of Interest broad-based"),
        m(704, 7, 4, "આંતરરાષ્ટ્રીય અહેવાલો અને સૂચકાંકો", 16, "International Reports, Indices"),
        m(705, 7, 5, "World Bank, IMF, ADB અને આંતરરાષ્ટ્રીય નાણાકીય સંસ્થાઓ", 14, "World Bank, IMF, ADB, International Finance"),
        m(706, 7, 6, "પડોશી દેશોના જૂથો", 12, "Groupings Neighbourhood"),
        m(707, 7, 7, "પરમાણુ આંતરરાષ્ટ્રીય સંગઠનો અને સંધિઓ", 10, "International Org, Treaties Nuclear"),
        m(708, 7, 8, "આંતરરાષ્ટ્રીય પહેલ (NGO અને નિકાસ નિયંત્રણ વ્યવસ્થા)", 9, "International Initiatives (NGO, Export Control Regimes)"),
        m(709, 7, 9, "ચોક પોઇન્ટ્સ, કનેક્ટિવિટી પ્રોજેક્ટ્સ અને પાઇપલાઇન્સ", 8, "Choke Points, Connectivity Projects, Pipelines"),
        m(710, 7, 10, "વિશ્વ વેપાર સંગઠન (WTO)", 3, "WTO"),
        m(711, 7, 11, "આંતરરાષ્ટ્રીય સંગઠનો અને મહત્વપૂર્ણ ખનિજો", 2, "International Org Critical Minerals"),
        m(712, 7, 12, "દ્વિપક્ષીય સંબંધો", 1, "Bilateral Relations"),
        m(713, 7, 13, "પડોશી દેશો સાથે દ્વિપક્ષીય સંબંધો", 1, "Bilateral Neighbourhood"),

        // 8. શાસન વ્યવસ્થા (15 Microthemes | 115 Qs)
        m(801, 8, 1, "સરકારી કાર્યક્રમો", 22, "Govt. Programs"),
        m(802, 8, 2, "દેશની સંસ્થાઓ અને એજન્સીઓ", 16, "Domestic Bodies/Agencies"),
        m(803, 8, 3, "ગ્રામીણ અને કૃષિ યોજનાઓ", 11, "Scheme Rural/Agri"),
        m(804, 8, 4, "વીમા યોજનાઓ", 10, "Scheme Insurance"),
        m(805, 8, 5, "આરોગ્ય યોજનાઓ", 9, "Scheme Health"),
        m(806, 8, 6, "માનવ સંસાધન અને શિક્ષણ યોજનાઓ (HR)", 8, "Scheme HR"),
        m(807, 8, 7, "વસ્તી ગણતરી", 7, "Census"),
        m(808, 8, 8, "નબળા અને વંચિત વર્ગો માટેની યોજનાઓ", 7, "Scheme Vulnerable"),
        m(809, 8, 9, "પ્રમાણપત્ર અને પ્રોત્સાહન સંસ્થાઓ", 6, "Certification/Promotional Bodies"),
        m(810, 8, 10, "વિવિધ કાયદાઓ", 6, "Various Acts"),
        m(811, 8, 11, "સંરક્ષણ વ્યવસ્થા", 4, "Defence"),
        m(812, 8, 12, "AADHAR આધારિત યોજનાઓ", 3, "Scheme AADHAR"),
        m(813, 8, 13, "નાણાકીય યોજનાઓ", 3, "Scheme Finance"),
        m(814, 8, 14, "દિવ્યાંગજન કલ્યાણ", 2, "Disabled"),
        m(815, 8, 15, "બિન-બંધારણીય અને વૈધાનિક સંસ્થાઓ", 1, "Non-Constitutional/Statutory Bodies"),

        m(1554, 8, 16, "યોજનાઓ × નાણાં", 3, "Scheme X Finance"),
        // 9. કલા અને સંસ્કૃતિ (34 Microthemes | 179 Qs)
        m(901, 9, 1, "ઐતિહાસિક સ્ત્રોતો અને સાહિત્ય", 13, "Sources Literature"),
        m(902, 9, 2, "બૌદ્ધ ધર્મ અને દર્શન", 11, "Buddhism Philosophy"),
        m(903, 9, 3, "મંદિર સ્થાપત્ય", 10, "Architecture Temple"),
        m(904, 9, 4, "ભારતીય સંગીત કલા", 9, "Art Music"),
        m(905, 9, 5, "મધ્યકાલીન વહીવટી તંત્ર", 9, "Medieval Administration"),
        m(906, 9, 6, "ગુફા અને શૈલકૃત (Rock-cut) સ્થાપત્ય", 8, "Architecture Caves, Rock-cut"),
        m(907, 9, 7, "જૈન ધર્મ અને દર્શન", 8, "Jainism philosophy"),
        m(908, 9, 8, "પ્રાદેશિક રાજ્યો", 8, "Regional Kingdom"),
        m(909, 9, 9, "ચિત્રકલા", 7, "Art Painting"),
        m(910, 9, 10, "ઐતિહાસિક પારિભાષિક શબ્દો", 7, "Historical Terms"),
        m(911, 9, 11, "સિંધુ ખીણની સંસ્કૃતિ", 7, "Indus Valley Civilization"),
        m(912, 9, 12, "ગુપ્તકાલીન વહીવટી તંત્ર", 6, "Administration Gupta"),
        m(913, 9, 13, "વિવિધ કલા સ્વરૂપો", 6, "Art forms"),
        m(914, 9, 14, "ભક્તિ અને સૂફી આંદોલન", 6, "Bhakti and Sufi Movements"),
        m(915, 9, 15, "ઐતિહાસિક સ્થળો", 6, "Historical Sites"),
        m(916, 9, 16, "બૌદ્ધ ધર્મના મહત્વના સ્થળો", 5, "Buddhism Places"),
        m(917, 9, 17, "UNESCO વિશ્વ વારસાના ઐતિહાસિક સ્થળો", 5, "Historical Sites UNESCO"),
        m(918, 9, 18, "વિજયનગર સામ્રાજ્ય", 5, "Kingdom Vijayanagara"),
        m(919, 9, 19, "ચર્ચામાં રહેલી આદિજાતિઓ", 5, "Tribes in News"),
        m(920, 9, 20, "વિદેશી મુસાફરો", 4, "Foreign Travellers"),
        m(921, 9, 21, "અશોક કાલીન ઐતિહાસિક સ્થળો અને શિલાલેખો", 4, "Historical Sites Ashoka"),
        m(922, 9, 22, "વિદેશી આક્રમણો અને રાજ્યો", 4, "Kingdom Invasion"),
        m(923, 9, 23, "વૈદિક સંસ્કૃતિ", 4, "Vedic Culture"),
        m(924, 9, 24, "શાસ્ત્રીય અને લોક નૃત્ય કલા", 3, "Art forms Dance"),
        m(925, 9, 25, "બૌદ્ધ અને જૈન ધર્મ", 3, "Buddhism and Jainism"),
        m(926, 9, 26, "તહેવારો અને ઉત્સવો", 3, "Festivals"),
        m(927, 9, 27, "પ્રાચીન બંદરો અને ઐતિહાસિક સ્થળો", 3, "Historical Sites Ports"),
        m(928, 9, 28, "પ્રાચીન ભારત: શિક્ષણ, વિજ્ઞાન અને ચિકિત્સા", 2, "Ancient History Education, Science, Medicine"),
        m(929, 9, 29, "મધ્યકાલીન સ્થાપત્ય કલા", 2, "Medieval Architecture"),
        m(930, 9, 30, "ભારતીય દર્શન શાખાઓ", 2, "Philosophical Schools"),
        m(931, 9, 31, "ભારતીય ભૂગોળ: નદીઓ અને સરોવરો", 1, "Indian Geography: Rivers, Lakes"),
        m(932, 9, 32, "ચોળ સામ્રાજ્ય", 1, "Kingdoms Chola"),
        m(933, 9, 33, "પરચૂરણ કલા અને સંસ્કૃતિ", 1, "Miscellaneous"),
        m(934, 9, 34, "શિલ્પકલા", 1, "Sculptures"),

        // 10. વિજ્ઞાન અને ટેક્નોલોજી (23 Microthemes | 231 Qs)
        m(1001, 10, 1, "આનુવંશિકતા અને જૈવ-ટેક્નોલોજી", 26, "Genetics, Biotechnology"),
        m(1002, 10, 2, "સામાન્ય ભૌતિકશાસ્ત્ર", 24, "Physics General"),
        m(1003, 10, 3, "સંરક્ષણ ટેક્નોલોજી", 20, "Defence"),
        m(1004, 10, 4, "વિશિષ્ટ રોગો", 18, "Specific Diseases"),
        m(1005, 10, 5, "જીવવિજ્ઞાન અને માનવ શરીરવિજ્ઞાન", 15, "Biology, Human Physiology"),
        m(1006, 10, 6, "રસાયણશાસ્ત્ર", 14, "Chemistry"),
        m(1007, 10, 7, "ઉભરતી સંચાર ટેક્નોલોજી", 14, "Emerging Tech Communication"),
        m(1008, 10, 8, "ઉભરતી IT અને ડિજિટલ ટેક્નોલોજી", 14, "Emerging Tech IT"),
        m(1009, 10, 9, "પુનઃપ્રાપ્ય ઊર્જા ટેક્નોલોજી", 14, "Renewable Energy Technology"),
        m(1010, 10, 10, "ભારતીય અવકાશ કાર્યક્રમો (ISRO)", 12, "Space Programs IND"),
        m(1011, 10, 11, "અવકાશ વિજ્ઞાન અને સિદ્ધાંતો", 10, "Space Theory"),
        m(1012, 10, 12, "આંતરરાષ્ટ્રીય અવકાશ કાર્યક્રમો", 9, "Space Programs Intl"),
        m(1013, 10, 13, "ભૌતિકશાસ્ત્ર: પ્રકાશ ઊર્જા", 8, "Physics Light energy"),
        m(1014, 10, 14, "બ્લોકચેન અને ક્રિપ્ટોકરન્સી", 6, "Blockchain, Cryptocurrency"),
        m(1015, 10, 15, "નેનોટેક્નોલોજી અને કાર્બન સ્વરૂપો", 5, "Nanotechnology, Carbon"),
        m(1016, 10, 16, "પરમાણુ ઊર્જા ટેક્નોલોજી", 5, "Nuclear Energy Technology"),
        m(1017, 10, 17, "ઉભરતી અવકાશ ટેક્નોલોજી", 4, "Emerging Tech Space"),
        m(1018, 10, 18, "કૃત્રિમ બુદ્ધિમત્તા (AI)", 3, "AI Artificial Intelligence"),
        m(1019, 10, 19, "નોબેલ પુરસ્કારો (વિજ્ઞાન)", 3, "Nobel Prizes"),
        m(1020, 10, 20, "રસી અને રસીકરણ (Vaccines)", 3, "Vaccines"),
        m(1021, 10, 21, "ઇલેક્ટ્રિક વાહનો (EVs)", 2, "EVs Electric Vehicles"),
        m(1022, 10, 22, "પ્રમાણપત્ર અને પ્રોત્સાહન સંસ્થાઓ", 1, "Certification/Promotional Bodies"),
        m(1023, 10, 23, "પરચૂરણ વિજ્ઞાન અને ટેક્નોલોજી", 1, "Miscellaneous"),

        m(1555, 10, 24, "વિદ્યુત વાહનો (EV)", 4, "EVs"),
        // 11. અન્ય વિષયો (8 Microthemes | 61 Qs)
        m(1101, 11, 1, "ચર્ચામાં રહેલ વ્યક્તિઓ", 16, "Person in News"),
        m(1102, 11, 2, "રમતગમત", 16, "Sports"),
        m(1103, 11, 3, "રાષ્ટ્રીય અને આંતરરાષ્ટ્રીય પુરસ્કારો (નોબેલ સિવાય)", 11, "National, International Prize (Not Nobel)"),
        m(1104, 11, 4, "પુસ્તકો અને લેખકો", 7, "Books"),
        m(1105, 11, 5, "કોર્પોરેટ કંપનીઓ અને ઉદ્યોગો", 6, "Corporate Companies"),
        m(1106, 11, 6, "દેશની સંસ્થાઓ અને એજન્સીઓ", 2, "Domestic Bodies/Agencies"),
        m(1107, 11, 7, "પરચૂરણ વિષયો", 2, "Miscellaneous"),
        m(1108, 11, 8, "નોબેલ પુરસ્કારો", 1, "Nobel Prizes"),

        // 12. નૈતિકતા (3 Microthemes | 3 Qs)
        m(1201, 12, 1, "જવાબદારી અને નૈતિક શાસન", 1, "Accountability and Ethical Governance"),
        m(1202, 12, 2, "હિતોનો સંઘર્ષ (Conflict of Interest)", 1, "Conflict of Interest"),
        m(1203, 12, 3, "નૈતિક દ્વિધાનું નિરાકરણ", 1, "Ethical Dilemma Resolution"),

        // 15. CSAT (52 Microthemes | 0 historical Qs)
        m(1501, CSAT_SUBJECT_ID, 1, "સંખ્યા પ્રણાલી (Number System)", 0, "Number System, Numbers"),
        m(1502, CSAT_SUBJECT_ID, 2, "ઉંમર સંબંધિત (Age Related)", 0, "Problems on Ages, Age"),
        m(1503, CSAT_SUBJECT_ID, 3, "લઘુત્તમ અને મહાનતમ ગુણાંક (Least and Greatest Coefficients)", 0, "LCM and HCF, LCM, HCF"),
        m(1504, CSAT_SUBJECT_ID, 4, "ટકાવારી (Percentage)", 0, "Percentage"),
        m(1505, CSAT_SUBJECT_ID, 5, "સરેરાશ (Average)", 0, "Average, Averages"),
        m(1506, CSAT_SUBJECT_ID, 6, "નફો અને નુકસાન (Profit and Loss)", 0, "Profit and Loss, Profit & Loss"),
        m(1507, CSAT_SUBJECT_ID, 7, "સમય અને કાર્ય (Time and Work)", 0, "Time and Work"),
        m(1508, CSAT_SUBJECT_ID, 8, "પાઇપ અને ટાંકી (Pipe and Tank)", 0, "Pipe and Cistern, Pipes and Cisterns"),
        m(1509, CSAT_SUBJECT_ID, 9, "ગુણોત્તર અને પ્રમાણ (Ratio and Proportion)", 0, "Ratio and Proportion"),
        m(1510, CSAT_SUBJECT_ID, 10, "મિશ્રણ સંબંધિત (Related to Mixing)", 0, "Mixture and Alligation, Mixture"),
        m(1511, CSAT_SUBJECT_ID, 11, "સમય અને અંતર (Time and Distance)", 0, "Time and Distance"),
        m(1512, CSAT_SUBJECT_ID, 12, "ટ્રેન સંબંધિત (Train Related)", 0, "Problems on Trains, Trains"),
        m(1513, CSAT_SUBJECT_ID, 13, "હોડી અને પ્રવાહ (Boat and Stream)", 0, "Boat and Stream, Boats and Streams"),
        m(1514, CSAT_SUBJECT_ID, 14, "રેસ (Race)", 0, "Races, Race"),
        m(1515, CSAT_SUBJECT_ID, 15, "સાદું વ્યાજ (Simple Interest)", 0, "Simple Interest, SI"),
        m(1516, CSAT_SUBJECT_ID, 16, "ચક્રવૃદ્ધિ વ્યાજ (Compound Interest)", 0, "Compound Interest, CI"),
        m(1517, CSAT_SUBJECT_ID, 17, "ક્રમચયો અને સંયોજનો (Permutation and Combination)", 0, "Permutation and Combination"),
        m(1518, CSAT_SUBJECT_ID, 18, "સંભાવના (Probability)", 0, "Probability"),
        m(1519, CSAT_SUBJECT_ID, 19, "વિસ્તાર (Area)", 0, "Area"),
        m(1520, CSAT_SUBJECT_ID, 20, "વોલ્યુમ (Volume)", 0, "Volume"),
        m(1521, CSAT_SUBJECT_ID, 21, "ડેટા અર્થઘટન (Data Interpretation)", 0, "Data Interpretation, DI"),
        m(1522, CSAT_SUBJECT_ID, 22, "ડેટા પર્યાપ્તતા (Data Sufficiency)", 0, "Data Sufficiency, DS"),
        m(1523, CSAT_SUBJECT_ID, 23, "ગદ્યાંશ (Reading Comprehension)", 0, "Reading Comprehension, Comprehension"),
        m(1524, CSAT_SUBJECT_ID, 24, "કેલેન્ડર (Calendar)", 0, "Calendar"),
        m(1525, CSAT_SUBJECT_ID, 25, "ઘડિયાળ (Watch)", 0, "Watch, Clock, Problems on Clock"),
        m(1526, CSAT_SUBJECT_ID, 26, "દિશા પરીક્ષણ (Direction Test)", 0, "Direction Test, Direction Sense"),
        m(1527, CSAT_SUBJECT_ID, 27, "કોડિંગ-ડીકોડિંગ (Coding-Decoding)", 0, "Coding-Decoding, Coding Decoding"),
        m(1528, CSAT_SUBJECT_ID, 28, "શ્રેણી (Series)", 0, "Series, Number and Letter Series"),
        m(1529, CSAT_SUBJECT_ID, 29, "કોયડો (Puzzle)", 0, "Puzzle, Puzzles"),
        m(1530, CSAT_SUBJECT_ID, 30, "મીટીંગની વ્યવસ્થા (Seating Arrangement)", 0, "Meeting Arrangement"),
        m(1531, CSAT_SUBJECT_ID, 31, "આલ્ફાબેટ ટેસ્ટ (Alphabet Test)", 0, "Alphabet Test"),
        m(1532, CSAT_SUBJECT_ID, 32, "સામ્યતા (Analogy)", 0, "Analogy"),
        m(1533, CSAT_SUBJECT_ID, 33, "વર્ગીકરણ (Classification)", 0, "Classification"),
        m(1534, CSAT_SUBJECT_ID, 34, "લોહીના સંબંધો (Blood Relation)", 0, "Blood Relations"),
        m(1535, CSAT_SUBJECT_ID, 35, "ક્રમ અને ક્રમાંકન (Sequence and Ranking)", 0, "Order and Ranking"),
        m(1536, CSAT_SUBJECT_ID, 36, "અંકગણિત તર્ક (Arithmetical Logic)", 0, "Arithmetic Reasoning"),
        m(1537, CSAT_SUBJECT_ID, 37, "ગુમ થયેલ શબ્દ (Missing Word)", 0, "Missing Word"),
        m(1538, CSAT_SUBJECT_ID, 38, "શબ્દોની ગોઠવણી (Arrangement of Words)", 0, "Word Arrangement, Word Order"),
        m(1539, CSAT_SUBJECT_ID, 39, "સરળીકરણ (Simplification)", 0, "Simplification"),
        m(1540, CSAT_SUBJECT_ID, 40, "શબ્દ રચના કસોટી (Word Formation Test)", 0, "Word Formation Test, Word Formation"),
        m(1541, CSAT_SUBJECT_ID, 41, "ડાઇસ (Dice)", 0, "Dice, Dices"),
        m(1542, CSAT_SUBJECT_ID, 42, "ઘન અને ઘનાકાર (Cubes and Cuboids)", 0, "Cube and Cuboid"),
        m(1543, CSAT_SUBJECT_ID, 43, "લોજિકલ વેન ડાયાગ્રામ (Logical Venn Diagram)", 0, "Logical Venn Diagram"),
        m(1544, CSAT_SUBJECT_ID, 44, "આકારોની ગણતરી (Counting Shapes)", 0, "Counting Figures, Counting of Figures"),
        m(1545, CSAT_SUBJECT_ID, 45, "ડાયાગ્રામ શ્રેણી (Diagram Series)", 0, "Diagram Series, Figure Series"),
        m(1546, CSAT_SUBJECT_ID, 46, "અરીસો અને પાણીનું પ્રતિબિંબ (Mirror and Water Reflection)", 0, "Mirror and Water Image, Mirror and Water Reflection"),
        m(1547, CSAT_SUBJECT_ID, 47, "કાગળ કાપવા અને ફોલ્ડ કરવા (Cutting and Folding Paper)", 0, "Paper Cutting and Folding"),
        m(1548, CSAT_SUBJECT_ID, 48, "(વાજબી) સિલોજીઝમ (Justified Syllogism)", 0, "Syllogism, Logical Syllogism"),
        m(1549, CSAT_SUBJECT_ID, 49, "વિધાન અને નિષ્કર્ષ (Statement and Conclusion)", 0, "Statement and Conclusion"),
        m(1550, CSAT_SUBJECT_ID, 50, "વિધાન અને તર્ક (Statement and Argument)", 0, "Statement and Argument"),
        m(1551, CSAT_SUBJECT_ID, 51, "વિધાન અને ધારણા (Statement and Assumption)", 0, "Statement and Assumption"),
        m(1552, CSAT_SUBJECT_ID, 52, "નિવેદનો અને ક્રિયાઓ (Statements and Actions)", 0, "Statements and Actions")
    )

    /** Dedicated list of the 52 built-in CSAT (Paper-II) microthemes. */
    val csatMicrothemes: List<MicrothemeEntity> = microthemes.filter { it.subjectId == CSAT_SUBJECT_ID }

    /**
     * Bare Gujarati names used for built-in CSAT microthemes by older catalog versions,
     * keyed by seed microtheme id. Lets catalog upgrades and bundled-bank/import
     * resolution recognize pre-rename rows and topic strings (1525: "જુઓ" in v1/v2,
     * renamed to "ઘડિયાળ (Watch)" in catalog v3).
     */
    val csatLegacyBareNames: Map<Long, Set<String>> = mapOf(1525L to setOf("જુઓ"))

    val defaultLibraryFolders: List<LibraryFolderEntity> = listOf(
        LibraryFolderEntity(id = 1L, name = "NCERT", parentFolderId = null, isSystemDefault = true, sortOrder = 1, categoryGroup = "STUDY"),
        LibraryFolderEntity(id = 2L, name = "Standard Books", parentFolderId = null, isSystemDefault = true, sortOrder = 2, categoryGroup = "STUDY"),
        LibraryFolderEntity(id = 3L, name = "PYQ Papers", parentFolderId = null, isSystemDefault = true, sortOrder = 3, categoryGroup = "STUDY"),
        LibraryFolderEntity(id = 4L, name = "Current Affairs", parentFolderId = null, isSystemDefault = true, sortOrder = 4, categoryGroup = "STUDY"),
        LibraryFolderEntity(id = 5L, name = "Mains Answer Writing", parentFolderId = null, isSystemDefault = true, sortOrder = 5, categoryGroup = "NOTES"),
        LibraryFolderEntity(id = 6L, name = "Personal Notes", parentFolderId = null, isSystemDefault = true, sortOrder = 6, categoryGroup = "NOTES"),
        LibraryFolderEntity(id = 7L, name = "Other", parentFolderId = null, isSystemDefault = true, sortOrder = 7, categoryGroup = "GENERAL")
    )

    val defaultDashboardTiles: List<DashboardTileConfigEntity> = listOf(
        DashboardTileConfigEntity(1L, "microthemes", "માઇક્રોથીમ્સ (284)", "15 વિષયો • GS + CSAT", "microthemes", 1, true, false, "#38BDF8"),
        DashboardTileConfigEntity(2L, "flashcards", "ફ્લેશ કાર્ડ્સ", "લાઇટનર • અંતરાલ પુનરાવર્તન", "flashcards", 2, true, false, "#8A6BFF"),
        DashboardTileConfigEntity(3L, "pyq_bank", "PYQ બેંક & પ્રેક્ટિસ", "PDF/bulk ઇમ્પોર્ટ • તમારું પ્રશ્ન બેંક", "pyq_bank", 3, true, false, "#F5A623"),
        DashboardTileConfigEntity(4L, "planner", "સ્ટડી પ્લાનર", "કેલેન્ડર • રિવિઝન શેડ્યૂલ", "planner", 4, true, false, "#10B981"),
        DashboardTileConfigEntity(5L, "mcq_test", "MCQ ટેસ્ટ સેન્ટર", "કસ્ટમ ટેસ્ટ • પરિણામ વિશ્લેષણ", "mcq_test", 5, true, false, "#EC4899"),
        DashboardTileConfigEntity(6L, "linked_pyq", "લિંક્ડ PYQs", "પ્રશ્ન જોડાણ & નોંધ", "linked_pyq", 6, true, false, "#A855F7"),
        DashboardTileConfigEntity(7L, "mains", "મેઇન્સ AI મૂલ્યાંકન", "GS 1–4 • Essay • PYQ • મોક • નોટ્સ", "mains", 7, true, false, "#F97316"),
        DashboardTileConfigEntity(8L, "library", "માય સ્ટડી લાઇબ્રેરી", "NCERT • Books • PDF & Notes", "library", 8, true, false, "#14B8A6")
    )

    val motivationalQuotes: List<Pair<String, String>> = listOf(
        "તમારા સપના એટલા મોટા હોવા જોઈએ કે ઊંઘ પણ તમારી રજા લઈને આવે." to "આજનો દિવસ તમારા સપના તરફનું એક મહત્વપૂર્ણ ડગલું છે.",
        "સતત નાના પ્રયત્નો જ એક દિવસ મોટી સફળતાનું નિર્માણ કરે છે." to "દરેક માઇક્રોથીમ અને PYQ તમને લક્ષ્યની વધુ નજીક લાવે છે.",
        "પરિણામની ચિંતા કર્યા વિના આજની તૈયારીને શ્રેષ્ઠ બનાવો." to "નિયમિત પુનરાવર્તન (Revision) એ UPSC સફળતાની ચાવી છે.",
        "સંઘર્ષ જેટલો મજબૂત હશે, સફળતા તેટલી જ ભવ્ય હશે." to "આજના ટાર્ગેટ પૂર્ણ કરીને તમારી સ્ટ્રીક જાળવી રાખો."
    )
}
