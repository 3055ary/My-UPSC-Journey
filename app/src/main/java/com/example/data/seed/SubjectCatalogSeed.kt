package com.example.data.seed

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.SubjectEntity

/**
 * The subject catalog the user asked for (2026-12-27) after emptying the old one:
 *
 * > ૧. પ્રાચીન & મધ્યકાલીન ઇતિહાસ … ૨૧. ગણિત & રીજનીંગ (C-SAT)
 * > "આ વિષયો એપમાં ઉમેરો પ્રિલિમ અને મેન્સ બંનેમાં"
 *
 * 21 subjects, each in **both** stages: a Prelims row ([prelimsSubjects], id < [MAINS_SYLLABUS_ID_BASE])
 * and a Mains copy of the same row (id + [MAINS_SYLLABUS_ID_BASE]) — the app keeps the two stages
 * in the same table and tells them apart by id (see `SyllabusStage.kt`).
 *
 * No microthemes are bundled with them: the user adds those (or the import does) per subject.
 * Ids start at [PRELIMS_FIRST_ID] because ids 1–15 are the old bundled catalog, and the ones the
 * user deleted there carry tombstones the auto-repair pass still honours — a new subject must not
 * land on a tombstoned id. Seeded once per install ([VERSION]); after that the rows are the
 * user's own to rename, recolor, reorder or delete.
 */
object SubjectCatalogSeed {

    /** Bump only if the catalog has to be (re)inserted on installs that already ran it. */
    const val VERSION = 1

    /** First Prelims id; 21 subjects occupy [PRELIMS_FIRST_ID] … [PRELIMS_FIRST_ID] + 20. */
    const val PRELIMS_FIRST_ID = 101L

    private data class Seed(
        val gujaratiName: String,
        val name: String,
        val englishAlias: String,
        val paperTag: String,
        val colorHex: String
    )

    /** Gujarati name, English name, search aliases (the user's own parenthesis), paper tag, color. */
    private val seeds: List<Seed> = listOf(
        Seed("પ્રાચીન & મધ્યકાલીન ઇતિહાસ", "પ્રાચીન & મધ્યકાલીન ઇતિહાસ",
            "P. & M. History, P. &M.History, Ancient & Medieval History, Ancient History, Medieval History",
            "GS-I", "#EF4444"),
        Seed("આધુનિક ઇતિહાસ", "આધુનિક ઇતિહાસ",
            "Modern History", "GS-I", "#DC2626"),
        Seed("વિશ્વ ઇતિહાસ", "વિશ્વ ઇતિહાસ",
            "World History", "GS-I", "#F97316"),
        Seed("કલા અને સંસ્કૃતિ", "કલા અને સંસ્કૃતિ",
            "Art and Culture, Arts & Culture", "GS-I", "#EAB308"),
        Seed("સમાજ", "સમાજ",
            "Society", "GS-I", "#D946EF"),
        Seed("ભૂગોળ", "ભૂગોળ",
            "Geography", "GS-I", "#D97706"),
        Seed("રાજ્યવ્યવસ્થા", "રાજ્યવ્યવસ્થા",
            "Polity", "GS-II", "#38BDF8"),
        Seed("શાસન વ્યવસ્થા", "શાસન વ્યવસ્થા",
            "Governance", "GS-II", "#EC4899"),
        Seed("સામાજિક ન્યાય", "સામાજિક ન્યાય",
            "Social Justice", "GS-II", "#F472B6"),
        Seed("આંતરરાષ્ટ્રીય સંબંધો", "આંતરરાષ્ટ્રીય સંબંધો",
            "International Relations", "GS-II", "#FB923C"),
        Seed("આર્થિક વિકાસ", "આર્થિક વિકાસ",
            "Economic Development, Economics, Economy", "GS-III", "#A855F7"),
        Seed("કૃષિ", "કૃષિ",
            "Agriculture", "GS-III", "#6366F1"),
        Seed("વિજ્ઞાન અને ટેકનોલોજી", "વિજ્ઞાન અને ટેકનોલોજી",
            "Science and Technology, Science & Technology, S&T", "GS-III", "#0EA5E9"),
        Seed("પર્યાવરણ", "પર્યાવરણ",
            "Environment, Ecology", "GS-III", "#10B981"),
        Seed("આપત્તિ વ્યવસ્થાપન", "આપત્તિ વ્યવસ્થાપન",
            "Disaster Management", "GS-III", "#14B8A6"),
        Seed("આંતરિક સુરક્ષા", "આંતરિક સુરક્ષા",
            "Internal Security", "GS-III", "#22C55E"),
        Seed("નીતિશાસ્ત્ર", "નીતિશાસ્ત્ર",
            "Ethics", "GS-IV", "#64748B"),
        Seed("કેસ સ્ટડીઝ", "કેસ સ્ટડીઝ",
            "Case Studies", "GS-IV", "#94A3B8"),
        Seed("નિબંધ", "નિબંધ",
            "Essay", "Mains", "#F59E0B"),
        Seed("વિવિધ", "વિવિધ",
            "Miscellaneous, Misc, Off Topics, Other", "Prelims + Mains", "#A3A3A3"),
        Seed("ગણિત & રીજનીંગ (C-SAT)", "ગણિત & રીજનીંગ (C-SAT)",
            "C-SAT, CSAT, Maths & Reasoning, Mathematics, Reasoning, Aptitude", "CSAT • Prelims", "#0F766E")
    )

    /** The user's 21 subjects, in the order given, as Prelims rows. */
    val prelimsSubjects: List<SubjectEntity> = seeds.mapIndexed { index, seed ->
        SubjectEntity(
            id = PRELIMS_FIRST_ID + index,
            name = seed.name,
            gujaratiName = seed.gujaratiName,
            paperTag = seed.paperTag,
            colorHex = seed.colorHex,
            sortOrder = index + 1,
            isCustom = false,
            expectedMicrothemesCount = 0,
            expectedHistoricalQsCount = 0,
            englishAlias = seed.englishAlias
        )
    }

    /** The same 21 subjects as Mains copies (id + [MAINS_SYLLABUS_ID_BASE]). */
    val mainsSubjects: List<SubjectEntity> = prelimsSubjects.map { subject ->
        subject.copy(id = subject.id + MAINS_SYLLABUS_ID_BASE)
    }

    /** Every row the seed inserts, Prelims first. */
    val allSubjects: List<SubjectEntity> = prelimsSubjects + mainsSubjects
}
