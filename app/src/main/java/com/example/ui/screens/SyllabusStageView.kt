package com.example.ui.screens

import com.example.data.db.MAINS_SYLLABUS_ID_BASE
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.db.isMainsSyllabusId
import com.example.ui.viewmodel.HomeSyllabusUiState

/**
 * Prelims and Mains keep separate copies of every subject and microtheme in the
 * same tables. Prelims rows keep ids below [MAINS_SYLLABUS_ID_BASE]; a Mains copy
 * is the Prelims row's id + [MAINS_SYLLABUS_ID_BASE]. The id ranges never overlap,
 * so editing, moving or deleting a Mains row can never touch its Prelims twin.
 *
 * Which stage's rows the app shows is the persisted stage filter (see
 * [com.example.data.preferences.UserPreferences.syllabusStageFilter]): "ALL" shows the
 * Prelims catalogue (and both stages' questions), "PRELIMS" and "MAINS" scope every
 * screen — subjects, topics, microthemes and questions — to that stage only.
 */
internal const val STAGE_FILTER_ALL = "ALL"
internal const val STAGE_FILTER_PRELIMS = "PRELIMS"
internal const val STAGE_FILTER_MAINS = "MAINS"

/** The set of [PyqStage] values a persisted stage filter stands for (empty = both). */
internal fun stagesForStageFilter(filter: String): Set<String> = when (filter) {
    STAGE_FILTER_MAINS -> setOf(PyqStage.MAINS)
    STAGE_FILTER_PRELIMS -> setOf(PyqStage.PRELIMS)
    else -> emptySet()
}

/** The persisted filter a [PyqStage] selection stands for. */
internal fun stageFilterForStages(stages: Set<String>): String = when {
    PyqStage.MAINS in stages && PyqStage.PRELIMS !in stages -> STAGE_FILTER_MAINS
    PyqStage.PRELIMS in stages && PyqStage.MAINS !in stages -> STAGE_FILTER_PRELIMS
    else -> STAGE_FILTER_ALL
}

/** True when a question with [questionStage] belongs to the persisted stage filter. */
internal fun questionMatchesStageFilter(questionStage: String, filter: String): Boolean =
    filter == STAGE_FILTER_ALL || questionStage.equals(filter, ignoreCase = true)

internal fun isMainsOnlyScope(stages: Set<String>): Boolean =
    PyqStage.MAINS in stages && PyqStage.PRELIMS !in stages

/** True when [id] or its Mains/Prelims twin is in [ids]. */
internal fun twinIdIn(id: Long, ids: Set<Long>): Boolean =
    id in ids || (id + MAINS_SYLLABUS_ID_BASE) in ids

/** Count for a syllabus item: the Prelims row's count plus its Mains twin's count. */
internal fun Map<Long?, Int>.twinCount(id: Long): Int =
    (this[id] ?: 0) + (this[id + MAINS_SYLLABUS_ID_BASE] ?: 0)

/** Every subject, Prelims rows first, then Mains copies (ids never overlap). */
internal fun HomeSyllabusUiState.allSubjects(): List<SubjectEntity> =
    (subjects + mainsSubjects).distinctBy { it.id }

/** Every microtheme, Prelims rows first, then Mains copies. */
internal fun HomeSyllabusUiState.allMicrothemes(): List<MicrothemeEntity> =
    (microthemes + mainsMicrothemes).distinctBy { it.id }

/** The subject list of the same stage as [id] (Mains copies for Mains ids). */
internal fun HomeSyllabusUiState.subjectsLike(id: Long): List<SubjectEntity> =
    if (isMainsSyllabusId(id)) mainsSubjects else subjects

/** The topic list of the same stage as [id] (Mains copies for Mains ids). */
internal fun HomeSyllabusUiState.topicsLike(id: Long): List<TopicEntity> =
    if (isMainsSyllabusId(id)) mainsTopics else topics

/** The microtheme list of the same stage as [id] (Mains copies for Mains ids). */
internal fun HomeSyllabusUiState.microthemesLike(id: Long): List<MicrothemeEntity> =
    if (isMainsSyllabusId(id)) mainsMicrothemes else microthemes

/** True when a question's subject/microtheme id is the canonical (Prelims) item or its Mains copy. */
internal fun sameSyllabusItem(id: Long?, canonicalId: Long): Boolean =
    id != null && (id == canonicalId || id == canonicalId + MAINS_SYLLABUS_ID_BASE)

/** Maps a canonical (Prelims) id to the copy used by [mains] questions. -1 (= all) stays as is. */
internal fun syllabusIdForStage(canonicalId: Long, mains: Boolean): Long =
    if (mains && canonicalId != -1L && !isMainsSyllabusId(canonicalId)) canonicalId + MAINS_SYLLABUS_ID_BASE else canonicalId

/**
 * A combined (Prelims + Mains) subject list narrowed to one stage. Used by screens that
 * render both stages' subjects so the user never sees the same subject twice.
 */
internal fun List<SubjectEntity>.subjectsForStage(stage: String): List<SubjectEntity> =
    filter { isMainsSyllabusId(it.id) == (stage == PyqStage.MAINS) }

/** A combined (Prelims + Mains) microtheme list narrowed to one stage. */
internal fun List<MicrothemeEntity>.microthemesForStage(stage: String): List<MicrothemeEntity> =
    filter { isMainsSyllabusId(it.id) == (stage == PyqStage.MAINS) }

/** Questions of one stage only (used by the practice/test/bank screens). */
internal fun List<PyqQuestionEntity>.questionsForStage(stage: String): List<PyqQuestionEntity> =
    PyqStage.questionsFor(setOf(stage), this)
