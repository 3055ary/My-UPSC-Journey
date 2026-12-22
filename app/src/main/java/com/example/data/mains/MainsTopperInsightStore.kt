package com.example.data.mains

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * Insights extracted by AI from a real topper's answer copy. Persisted locally
 * so EVERY subsequent Mains evaluation and model answer is calibrated against
 * them — the evaluation method keeps upgrading as more topper copies are studied.
 */
@Serializable
data class TopperCopyInsights(
    val id: String = "",
    val paperType: String = "GS1",
    val createdAt: Long = 0L,
    val summary: String = "",
    val styleTraits: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val strengths: List<String> = emptyList(),
    val weaknesses: List<String> = emptyList(),
    val structureNotes: String = "",
    val presentationFeatures: List<String> = emptyList(),
    val diagramUsage: String = ""
)

/**
 * Lightweight local JSON persistence for topper-copy study results (same
 * pattern as [MainsLocalEvaluationStore] — offline-first, no sign-in needed).
 */
object MainsTopperInsightStore {
    private const val FILE_NAME = "mains_topper_insights_v1.json"
    private const val MAX_STORED = 8
    private val mutex = Mutex()

    suspend fun save(context: Context, insights: TopperCopyInsights): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                val file = File(context.filesDir, FILE_NAME)
                val current = loadLocked(file)
                val next = (listOf(insights) + current.filter { it.paperType != insights.paperType })
                    .take(MAX_STORED)
                file.writeText(json.encodeToString(next))
            }
        }
    }

    /** Most recent insight for [paperType], or null. */
    suspend fun latestFor(context: Context, paperType: String): TopperCopyInsights? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    loadLocked(File(context.filesDir, FILE_NAME))
                        .filter { it.paperType == paperType }
                        .maxByOrNull { it.createdAt }
                }.getOrNull()
            }
        }

    /** Most recent insight across all papers (for the UI status card). */
    suspend fun latestAny(context: Context): TopperCopyInsights? = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                loadLocked(File(context.filesDir, FILE_NAME)).maxByOrNull { it.createdAt }
            }.getOrNull()
        }
    }

    private fun loadLocked(file: File): List<TopperCopyInsights> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<TopperCopyInsights>>(file.readText()) }
            .getOrDefault(emptyList())
    }

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    /**
     * Pure prompt fragment describing the learned benchmark — injected into
     * evaluation and model-answer prompts. Empty when nothing was studied yet.
     */
    fun promptBlockFor(insights: TopperCopyInsights?): String {
        if (insights == null) return ""
        return buildString {
            appendLine("Analyzed topper copy (${insights.paperType}): ${insights.summary}")
            if (insights.structureNotes.isNotBlank()) appendLine("Structure: ${insights.structureNotes}")
            if (insights.styleTraits.isNotEmpty()) appendLine("Style traits: ${insights.styleTraits.joinToString("; ")}")
            if (insights.keywords.isNotEmpty()) appendLine("Signature keywords/phrases: ${insights.keywords.joinToString(", ")}")
            if (insights.presentationFeatures.isNotEmpty()) appendLine("Presentation: ${insights.presentationFeatures.joinToString("; ")}")
            if (insights.diagramUsage.isNotBlank()) appendLine("Diagram usage: ${insights.diagramUsage}")
            if (insights.strengths.isNotEmpty()) appendLine("Strengths to treat as the BAR: ${insights.strengths.joinToString("; ")}")
            if (insights.weaknesses.isNotEmpty()) appendLine("Shortcomings observed (call these out when the student repeats them): ${insights.weaknesses.joinToString("; ")}")
        }.trimEnd()
    }
}
