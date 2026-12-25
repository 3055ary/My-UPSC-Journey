package com.example

import com.example.data.seed.MicrothemeSeedData
import com.example.data.seed.PyqSeedRecord
import com.example.data.seed.ReasoningToCsatClassifier
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure JVM unit tests for [ReasoningToCsatClassifier]:
 * 1. Every single one of the 142 bundled Gujarati `તર્ક` questions across all 5 PYQ bank
 *    JSON assets classifies into a valid CSAT microtheme in [MicrothemeSeedData.csatMicrothemes]
 *    (0 unmatched, 0 invalid).
 * 2. Every single one of the 1,085 Bakul Patel reasoning questions in `upsc_pyq_seed.json`
 *    (`subjectId == 13L`) classifies cleanly into a valid CSAT microtheme (0 unmatched, 0 invalid).
 * 3. Known tricky edge cases (calendar vs time arithmetic, divisibility/LCM, triangle combinations,
 *    data sufficiency vs `અપૂરતી`, profit/loss vs `ખોટી`, Look `જુઓ` vs prose, DI + percentage,
 *    syllogism, Venn, blood relations, word formation, word arrangement) map accurately.
 * 4. Genuinely non-reasoning GS/GK noise placed in `તર્ક` returns `null` so CSAT is never polluted.
 */
class ReasoningToCsatClassifierTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class BundledPaperJson(
        val exam: String = "",
        val examYear: Int = 0,
        val questions: List<BundledQuestionJson> = emptyList()
    )

    @Serializable
    private data class BundledQuestionJson(
        val question: String = "",
        val optionA: String = "",
        val optionB: String = "",
        val optionC: String = "",
        val optionD: String = "",
        val explanation: String = "",
        val subject: String = "",
        val microtheme: String = ""
    )

    private val bankAssetPaths = listOf(
        "pyq/dyso_2025_adv08.json",
        "pyq/gpsc_2025_240.json",
        "pyq/gpsc_2026_05.json",
        "pyq/sti_2024_adv28.json",
        "pyq/sti_2026_adv27.json"
    )

    private fun testSeedFile(): File {
        val candidates = listOf(
            File("src/test/resources/upsc_pyq_seed.json"),
            File("app/src/test/resources/upsc_pyq_seed.json")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("upsc_pyq_seed.json not found; looked in ${candidates.map { it.absolutePath }}")
    }

    private fun loadAllBundledReasoningQuestions(): List<Triple<String, BundledQuestionJson, Int>> {
        val result = mutableListOf<Triple<String, BundledQuestionJson, Int>>()
        bankAssetPaths.forEach { path ->
            val stream = javaClass.classLoader?.getResourceAsStream(path)
                ?: File("app/src/main/assets/$path").takeIf { it.exists() }?.inputStream()
                ?: File("src/main/assets/$path").takeIf { it.exists() }?.inputStream()
                ?: error("Asset not found: $path")
            val paper = stream.bufferedReader(Charsets.UTF_8).use {
                json.decodeFromString<BundledPaperJson>(it.readText())
            }
            val reasoningQs = paper.questions.filter {
                ReasoningToCsatClassifier.isReasoningSubjectLabel(it.subject)
            }
            reasoningQs.forEachIndexed { idx, q ->
                result += Triple(path, q, idx + 1)
            }
        }
        return result
    }

    @Test
    fun csatMicrothemeNameSetMatchesSeedDataExactly() {
        val seedNames = MicrothemeSeedData.csatMicrothemes.map { it.name.replace(Regex("\\s*\\([^()]*\\)$"), "").trim() }.toSet()
        assertEquals(52, seedNames.size)
        assertEquals(seedNames, ReasoningToCsatClassifier.CSAT_MICROTHEME_NAMES)
    }

    @Test
    fun all142BundledReasoningQuestionsClassifyIntoValidCsatMicrothemes() {
        val validNames = MicrothemeSeedData.csatMicrothemes.map { it.name.replace(Regex("\\s*\\([^()]*\\)$"), "").trim() }.toSet()
        val reasoningQs = loadAllBundledReasoningQuestions()
        assertEquals("Expected all 142 bundled reasoning questions across 5 papers", 142, reasoningQs.size)

        val matchedMicrothemes = hashSetOf<String>()
        reasoningQs.forEach { (asset, q, num) ->
            val match = ReasoningToCsatClassifier.classify(
                questionText = q.question,
                options = listOf(q.optionA, q.optionB, q.optionC, q.optionD),
                explanation = q.explanation,
                topicName = q.microtheme,
                linkedMicrothemeNames = listOf(q.microtheme)
            )
            assertNotNull("Expected compatible CSAT match for $asset #$num: ${q.question.take(80)}", match)
            assertTrue(
                "Primary microtheme '${match!!.primaryName}' not in CSAT catalog for $asset #$num",
                match.primaryName in validNames
            )
            assertTrue(
                "Secondary microthemes '${match.secondaryNames}' must all be valid CSAT microthemes",
                match.secondaryNames.all { it in validNames && it != match.primaryName }
            )
            matchedMicrothemes += match.primaryName
        }
        assertTrue("Expected broad CSAT coverage (>= 25 distinct microthemes), got ${matchedMicrothemes.size}", matchedMicrothemes.size >= 25)
    }

    @Test
    fun all1085BakulPatelReasoningQuestionsClassifyIntoValidCsatMicrothemes() {
        val validNames = MicrothemeSeedData.csatMicrothemes.map { it.name.replace(Regex("\\s*\\([^()]*\\)$"), "").trim() }.toSet()
        val records: List<PyqSeedRecord> = json.decodeFromString(testSeedFile().readText())
        val reasoningRecords = records.filter { it.subjectId == MicrothemeSeedData.REASONING_SUBJECT_ID }
        assertEquals(1085, reasoningRecords.size)

        reasoningRecords.forEachIndexed { idx, r ->
            val linkedNames = r.microthemeIds.mapNotNull { mid ->
                MicrothemeSeedData.microthemes.firstOrNull { it.id == mid }?.name
            }
            val match = ReasoningToCsatClassifier.classify(
                questionText = r.questionText,
                options = listOf(r.optionA, r.optionB, r.optionC, r.optionD),
                explanation = r.explanation,
                topicName = r.topicName,
                linkedMicrothemeNames = linkedNames
            )
            assertNotNull("Expected compatible CSAT match for Bakul Patel #$idx (topic=${r.topicName}): ${r.questionText.take(80)}", match)
            assertTrue(
                "Invalid CSAT microtheme '${match!!.primaryName}' for Bakul Patel #$idx",
                match.primaryName in validNames
            )
        }
    }

    @Test
    fun trickyEdgeCasesClassifyAccuratelyWithoutSubstringTraps() {
        // 1) DY.SO #22: Arrival time question with "સવારે 7 કલાકમાં 20 મિનિટ બાકી" must be અંકગણિત તર્ક (not કેલેન્ડર)
        val dyso22 = ReasoningToCsatClassifier.classify(
            questionText = "અનન્યા સવારે 7 કલાકમાં 20 મિનિટ બાકી હતી ત્યારે સ્ટેશન પર પહોંચી, પરંતુ ટ્રેન 7:55 AM વાગ્યે આવી. તે કેટલી વાર રાહ જોશે?",
            topicName = "કેલેન્ડર અને તારીખ"
        )
        assertEquals("case 1 dyso22 got=$dyso22", "અંકગણિત તર્ક", dyso22?.primaryName)

        // 2) GPSC26 #5: Divisibility "3, 5, 7 અને 9 વડે વિભાજીત થાય" -> લઘુત્તમ અને મહાનતમ ગુણાંક
        val gpsc26_5 = ReasoningToCsatClassifier.classify(
            questionText = "નીચે પૈકી કઈ સંખ્યા 3, 5, 7 અને 9 વડે વિભાજીત થાય?",
            options = listOf("315", "630", "945", "1260"),
            topicName = "સંખ્યા પદ્ધતિ"
        )
        assertEquals("case 2 gpsc26_5 got=$gpsc26_5", "લઘુત્તમ અને મહાનતમ ગુણાંક", gpsc26_5?.primaryName)

        // 3) GPSC25 #5: Benches as triangle vertices -> ક્રમચયો અને સંયોજનો (+ આકારોની ગણતરી)
        val gpsc25_5 = ReasoningToCsatClassifier.classify(
            questionText = "એક ઉદ્યાનમાં 7 બેન્ચ આવેલી છે. જો કોઈપણ ત્રણ બેન્ચને શિરોબિંદુ તરીકે પસંદ કરીને કેટલા વિવિધ ત્રિકોણાકાર ક્ષેત્રો બનાવી શકાય?",
            topicName = "ક્ષેત્રફળ અને વિકર્ણ"
        )
        assertEquals("case 3 gpsc25_5 got=$gpsc25_5", "ક્રમચયો અને સંયોજનો", gpsc25_5?.primaryName)
        assertTrue("case 3 secondary got=$gpsc25_5", gpsc25_5!!.secondaryNames.contains("આકારોની ગણતરી"))

        // 4) GPSC26 #8: Department employee table -> ડેટા અર્થઘટન (+ ટકાવારી)
        val gpsc26_8 = ReasoningToCsatClassifier.classify(
            questionText = "એક કંપનીના 5 વિભાગોમાં પૂર્ણ-સમય કામ કરતા પુરુષ કર્મચારીઓની કુલ સંખ્યાના કેટલા ટકા કર્મચારીઓ છે?",
            topicName = "કોષ્ટક આધારિત પ્રશ્નો"
        )
        assertEquals("case 4 gpsc26_8 got=$gpsc26_8", "ડેટા અર્થઘટન", gpsc26_8?.primaryName)
        assertTrue("case 4 secondary got=$gpsc26_8", gpsc26_8!!.secondaryNames.contains("ટકાવારી"))

        // 5) DY.SO #5: Visual pattern table with ? -> ઘડિયાળ
        val dyso5 = ReasoningToCsatClassifier.classify(
            questionText = "નીચેના કોષ્ટકમાં પ્રશ્નાર્થ (?) ની જગ્યા પર શું આવશે?",
            topicName = "માહિતી વિશ્લેષણ"
        )
        assertEquals("case 5 dyso5 got=$dyso5", "ઘડિયાળ", dyso5?.primaryName)

        // 6) Data sufficiency must NEVER falsely fire on "અપૂરતી" (insufficient)
        val ds = ReasoningToCsatClassifier.classify(
            questionText = "x ની કિંમત શું છે? વિધાન 1 અને વિધાન 2 જવાબ આપવા માટે પૂરતું છે.",
            options = listOf("વિધાન 1 એકલું પર્યાપ્ત છે", "વિધાન 2 એકલું પર્યાપ્ત છે", "બંને સાથે પર્યાપ્ત છે", "બંને સાથે પણ અપૂરતી છે")
        )
        assertEquals("case 6 ds got=$ds", "ડેટા પર્યાપ્તતા", ds?.primaryName)

        // 7) Profit & Loss must NEVER falsely trigger on "ખોટી સંખ્યા" (wrong number in Average)
        val avgWrong = ReasoningToCsatClassifier.classify(
            questionText = "5 સંખ્યાઓની સરેરાશ 20 છે. ભૂલથી 18 લખાઈ ગયેલી ખોટી છે અને સાચી સંખ્યા 28 હોય તો નવી સરેરાશ શું થાય?",
            topicName = "સરેરાશ"
        )
        assertEquals("case 7 avgWrong got=$avgWrong", "સરેરાશ", avgWrong?.primaryName)

        // 8) Profit & Loss triggers accurately on real profit/loss wording
        val profitLoss = ReasoningToCsatClassifier.classify(
            questionText = "એક વેપારીએ રૂ. 400 માં વસ્તુ ખરીદી અને રૂ. 460 માં વેચે છે. વેચવાથી તેને કેટલો નફો થયો?",
            topicName = "નફો-ખોટ અને મિશ્રણ"
        )
        assertEquals("case 8 profitLoss got=$profitLoss", "નફો અને નુકસાન", profitLoss?.primaryName)

        // 9) Coded arithmetic (UPSC CSAT 2019 Q74 / GPSC26 #28) -> સરળીકરણ
        val codedMath = ReasoningToCsatClassifier.classify(
            questionText = "જો '+' નો અર્થ '×' અને '×' નો અર્થ '-' હોય, તો 12 + 6 - 4 × 2 = ?",
            options = listOf("48", "68", "72", "80")
        )
        assertEquals("case 9 codedMath got=$codedMath", "સરળીકરણ", codedMath?.primaryName)

        // 10) Syllogism -> (વાજબી) સિલોજીઝમ
        val syllogism = ReasoningToCsatClassifier.classify(
            questionText = "વિધાન: બધા કૂતરાં પ્રાણીઓ છે. બધા પ્રાણીઓ સજીવ છે. તારણો: I. બધા કૂતરાં સજીવ છે. II. કેટલાક સજીવ કૂતરાં છે.",
            options = listOf("ફક્ત I અનુસરે છે", "ફક્ત II અનુસરે છે", "બંને અનુસરે છે", "કોઈ નહીં")
        )
        assertEquals("case 10 syllogism got=$syllogism", "(વાજબી) સિલોજીઝમ", syllogism?.primaryName)

        // 11) Blood relations & Word Formation & Word Arrangement (Bakul Patel patterns)
        val blood = ReasoningToCsatClassifier.classify(
            questionText = "તસવીર તરફ ઈશારો કરતાં રમેશ કહે છે કે, તે મારા પિતાની એકમાત્ર પુત્રીનો પુત્ર છે.",
            topicName = "સંબંધોનો આંબો"
        )
        assertEquals("case 11a blood got=$blood", "લોહીના સંબંધો", blood?.primaryName)

        val wordForm = ReasoningToCsatClassifier.classify(
            questionText = "આપેલા પ્રશ્ન શબ્દમાંથી નીચેનામાંથી કયો શબ્દ ન બની શકે? 'ENVIRONMENT'",
            topicName = "આપેલા પ્રશ્ન શબ્દમાંથી નીચેનામાંથી કયો શબ્દ ન બની શકે?"
        )
        assertEquals("case 11b wordForm got=$wordForm", "શબ્દ રચના કસોટી", wordForm?.primaryName)

        val wordOrder = ReasoningToCsatClassifier.classify(
            questionText = "નીચેના શબ્દોને અંગ્રેજી શબ્દકોશ પ્રમાણે ગોઠવો.",
            options = listOf("1,2,3,4", "2,1,4,3", "3,2,1,4", "4,3,2,1"),
            topicName = "શબ્દોની ગોઠવણી"
        )
        assertEquals("case 11c wordOrder got=$wordOrder", "શબ્દોની ગોઠવણી", wordOrder?.primaryName)

        // 12) English CSAT / Reasoning questions
        val enDir = ReasoningToCsatClassifier.classify(
            questionText = "Rahul walks 10 km towards North, turns right and walks 5 km. Which direction is he facing now?"
        )
        assertEquals("case 12a enDir got=$enDir", "દિશા પરીક્ષણ", enDir?.primaryName)

        val enPct = ReasoningToCsatClassifier.classify(
            questionText = "If the price of rice increases by 20%, by what percentage should consumption be reduced?"
        )
        assertEquals("case 12b enPct got=$enPct", "ટકાવારી", enPct?.primaryName)
    }

    @Test
    fun nonReasoningGsGkNoiseReturnsNullSoCsatIsNeverPolluted() {
        val gsQuestions = listOf(
            "ભારતીય બંધારણની કઈ કલમ હેઠળ સમાનતાનો અધિકાર આપવામાં આવ્યો છે?",
            "ભારતમાં હાલમાં કેટલા રાજ્યો છે?",
            "ગુજરાતી ભાષાના આદ્યકવિ કોણ છે?",
            "નર્મદા નદી કયા પર્વતમાંથી નીકળે છે?",
            "ગાંધીજીએ દાંડીકૂચ કઈ સાલમાં કરી હતી?",
            "મુઘલ સામ્રાજ્યની સ્થાપના કોણે કરી હતી?",
            "લોકસભાના પ્રથમ મહિલા સ્પીકર કોણ હતા?",
            "ભારતના પ્રથમ વડાપ્રધાન કોણ હતા?"
        )
        gsQuestions.forEach { text ->
            assertNull(
                "Pure GS/GK question must NOT be moved into CSAT: $text",
                ReasoningToCsatClassifier.classify(questionText = text, topicName = "સામાન્ય તર્ક")
            )
        }
        // Unambiguous reasoning microtheme guard: Geography's "વિસ્તાર" is NOT a reasoning microtheme
        assertFalse(ReasoningToCsatClassifier.isUnambiguousReasoningMicrothemeLabel("વિસ્તાર"))
        assertTrue(ReasoningToCsatClassifier.isUnambiguousReasoningMicrothemeLabel("દિશા કસોટી"))
        assertTrue(ReasoningToCsatClassifier.isReasoningSubjectLabel("તર્ક", "તર્ક", "Reasoning, Logical Reasoning, રિઝનિંગ"))
        assertFalse(ReasoningToCsatClassifier.isReasoningSubjectLabel("ભૂગોળ", "ભૂગોળ", "Geography"))
        assertFalse(ReasoningToCsatClassifier.isReasoningSubjectLabel("ઇતિહાસ", "ઇતિહાસ", "History"))
    }
}
