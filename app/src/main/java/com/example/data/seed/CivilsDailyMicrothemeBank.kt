package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Bundled CivilsDaily "Microthemes PYQs Analysis" books (21 PDFs, 4,086 questions):
 * every Prelims MCQ (Hindi stem/options/answer/explanation) and every Mains question
 * (English + Hindi + Gujarati) with its year, exam, marks tag and page, filed under the
 * microtheme the PDF itself names. Photos/diagrams/maps are bundled under
 * `pyq/microtheme_images/` and referenced as `asset://pyq/microtheme_images/<file>.jpg`.
 *
 * Each book is imported once per install (tracked in preferences by book key) so user
 * edits/deletions are never overwritten, and questions are deduped by content hash —
 * a question already in the bank is re-filed (microtheme link added), never duplicated.
 */
@Serializable
data class CivilsDailyMicrothemeBank(
    val key: String = "",
    val sourceBook: String = "",
    val subjects: List<SubjectRef> = emptyList(),
    val microthemes: List<MicrothemeRef> = emptyList(),
    val questions: List<Question> = emptyList()
) {
    @Serializable
    data class SubjectRef(
        val englishAlias: String = "",
        val name: String = ""
    )

    /** [subject] is the catalogue English alias of the owning subject; [topic] its topic name. */
    @Serializable
    data class MicrothemeRef(
        val subject: String = "",
        val name: String = "",
        val englishAlias: String = "",
        val topic: String = ""
    )

    @Serializable
    data class Question(
        /** English body (Mains only; blank for Prelims). */
        val en: String = "",
        /** Hindi body: the Prelims question text, or the Hindi Mains text. */
        val hi: String = "",
        /** Gujarati body (Mains only; blank for Prelims). */
        val gu: String = "",
        /**
         * Prelims stem with numbered statements split out (== [hi] when there is no split).
         * Kept for reference; the importer stores the full [hi] as the question text because
         * generic stems would otherwise collide in the bank's unique content hash.
         */
        val stemHi: String = "",
        /** Numbered statements split from [hi], without their "1." prefixes. */
        val statements: List<String> = emptyList(),
        val optionA: String = "",
        val optionB: String = "",
        val optionC: String = "",
        val optionD: String = "",
        /** "A".."D" for Prelims; blank for Mains. */
        val answer: String = "",
        val explanation: String = "",
        val exam: String = "UPSC",
        val examYear: Int = 0,
        /** "PRELIMS" or "MAINS". */
        val stage: String = "PRELIMS",
        val paper: String = "",
        /** "Marks: 15" or "Tag: GPSC – 47/2023-24" as printed in the PDF. */
        val notes: String = "",
        val tag: String = "",
        /** PDF page the question starts on. */
        val page: Int = 0,
        /** Gujarati microtheme name exactly as the PDF prints it. */
        val microtheme: String = "",
        val microthemeEn: String = "",
        val sourcePdf: String = "",
        val questionImages: List<String> = emptyList(),
        val explanationImages: List<String> = emptyList()
    )

    /** One bundled PDF book: stable [key] (preferences marker) + asset path. */
    data class BookSpec(val key: String, val assetPath: String)

    companion object {
        /** The first batch (11 books). Later batches append new specs; done keys are skipped. */
        val BOOKS: List<BookSpec> = listOf(
            BookSpec("agriculture_v3", "pyq/microthemes/agriculture.json"),
            BookSpec("art_v4", "pyq/microthemes/art.json"),
            BookSpec("disaster_v3", "pyq/microthemes/disaster.json"),
            BookSpec("ecodev_v4", "pyq/microthemes/ecodev.json"),
            BookSpec("environment_v4", "pyq/microthemes/environment.json"),
            BookSpec("essay_v4", "pyq/microthemes/essay.json"),
            BookSpec("ethics_v3", "pyq/microthemes/ethics.json"),
            BookSpec("ethicscase_v2", "pyq/microthemes/ethicscase.json"),
            BookSpec("geography_v3", "pyq/microthemes/geography.json"),
            BookSpec("geoprelims_v3", "pyq/microthemes/geoprelims.json"),
            BookSpec("governance_v3", "pyq/microthemes/governance.json"),
            // Second batch (5 more PDFs, 979 questions).
            BookSpec("internalsecurity_v2", "pyq/microthemes/internalsecurity.json"),
            BookSpec("intlrelations_v3", "pyq/microthemes/intlrelations.json"),
            BookSpec("modernhistory_v3", "pyq/microthemes/modernhistory.json"),
            BookSpec("offtopic_v3", "pyq/microthemes/offtopic.json"),
            BookSpec("polity_v3", "pyq/microthemes/polity.json"),
            // Third batch (5 more PDFs, 619 questions).
            BookSpec("postindependence_v3", "pyq/microthemes/postindependence.json"),
            BookSpec("sciencetech_v3", "pyq/microthemes/sciencetech.json"),
            BookSpec("socialjustice_v3", "pyq/microthemes/socialjustice.json"),
            BookSpec("society_v3", "pyq/microthemes/society.json"),
            BookSpec("worldhistory_v2", "pyq/microthemes/worldhistory.json"),
            // Fourth batch: Mains questions from the user-supplied PDFs (pyq-156.pdf +
            // pyq-114.pdf, 239 GPSC-board Mains questions). One book per subject.
            BookSpec("pdfmains_agriculture", "pyq/microthemes/pdfmains_agriculture.json"),
            BookSpec("pdfmains_art", "pyq/microthemes/pdfmains_art.json"),
            BookSpec("pdfmains_disaster", "pyq/microthemes/pdfmains_disaster.json"),
            BookSpec("pdfmains_ecodev", "pyq/microthemes/pdfmains_ecodev.json"),
            BookSpec("pdfmains_environment", "pyq/microthemes/pdfmains_environment.json"),
            BookSpec("pdfmains_ethics", "pyq/microthemes/pdfmains_ethics.json"),
            BookSpec("pdfmains_geography", "pyq/microthemes/pdfmains_geography.json"),
            BookSpec("pdfmains_governance", "pyq/microthemes/pdfmains_governance.json"),
            BookSpec("pdfmains_internalsecurity", "pyq/microthemes/pdfmains_internalsecurity.json"),
            BookSpec("pdfmains_intlrelations", "pyq/microthemes/pdfmains_intlrelations.json"),
            BookSpec("pdfmains_modernhistory", "pyq/microthemes/pdfmains_modernhistory.json"),
            BookSpec("pdfmains_offtopic", "pyq/microthemes/pdfmains_offtopic.json"),
            BookSpec("pdfmains_polity", "pyq/microthemes/pdfmains_polity.json"),
            BookSpec("pdfmains_postindependence", "pyq/microthemes/pdfmains_postindependence.json"),
            BookSpec("pdfmains_sciencetech", "pyq/microthemes/pdfmains_sciencetech.json"),
            BookSpec("pdfmains_socialjustice", "pyq/microthemes/pdfmains_socialjustice.json"),
            BookSpec("pdfmains_society", "pyq/microthemes/pdfmains_society.json"),
            // Fifth batch: UPSC Mains Microthemes 2026 (full book, 4301 questions
            // across UPSC Mains, UPSC Prelims and GPSC Mains). One book per subject.
            BookSpec("uspc2026_agriculture", "pyq/microthemes/uspc2026_agriculture.json"),
            BookSpec("uspc2026_art", "pyq/microthemes/uspc2026_art.json"),
            BookSpec("uspc2026_disaster", "pyq/microthemes/uspc2026_disaster.json"),
            BookSpec("uspc2026_ecodev", "pyq/microthemes/uspc2026_ecodev.json"),
            BookSpec("uspc2026_environment", "pyq/microthemes/uspc2026_environment.json"),
            BookSpec("uspc2026_essay", "pyq/microthemes/uspc2026_essay.json"),
            BookSpec("uspc2026_ethics", "pyq/microthemes/uspc2026_ethics.json"),
            BookSpec("uspc2026_ethicscase", "pyq/microthemes/uspc2026_ethicscase.json"),
            BookSpec("uspc2026_geography", "pyq/microthemes/uspc2026_geography.json"),
            BookSpec("uspc2026_governance", "pyq/microthemes/uspc2026_governance.json"),
            BookSpec("uspc2026_internalsecurity", "pyq/microthemes/uspc2026_internalsecurity.json"),
            BookSpec("uspc2026_intlrelations", "pyq/microthemes/uspc2026_intlrelations.json"),
            BookSpec("uspc2026_modernhistory", "pyq/microthemes/uspc2026_modernhistory.json"),
            BookSpec("uspc2026_offtopic", "pyq/microthemes/uspc2026_offtopic.json"),
            BookSpec("uspc2026_polity", "pyq/microthemes/uspc2026_polity.json"),
            BookSpec("uspc2026_postindependence", "pyq/microthemes/uspc2026_postindependence.json"),
            BookSpec("uspc2026_sciencetech", "pyq/microthemes/uspc2026_sciencetech.json"),
            BookSpec("uspc2026_socialjustice", "pyq/microthemes/uspc2026_socialjustice.json"),
            BookSpec("uspc2026_society", "pyq/microthemes/uspc2026_society.json"),
            BookSpec("uspc2026_worldhistory", "pyq/microthemes/uspc2026_worldhistory.json")
        )

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): CivilsDailyMicrothemeBank =
            json.decodeFromString(serializer(), raw)
    }
}
