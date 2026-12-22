package com.example.data.seed

import android.content.Context
import com.example.data.db.PyqQuestionEntity
import com.example.data.repository.AppRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PyqSeedRecord(
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String,
    val explanation: String,
    val examYear: Int,
    val subjectId: Long,
    val microthemeIds: List<Long>,
    val sourcePdfName: String,
    val sourcePageNumber: Int,
    val verificationStatus: String,
    // v5: Reasoning seed enrichment (all optional so older seeds still decode)
    val topicName: String = "",
    val examName: String = "UPSC",
    val examCategory: String = "UPSC",
    val examTag: String = ""
)

object PyqSeedLoader {
    const val CURRENT_SEED_VERSION = 9
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun seedVerifiedPyqsIfPresent(
        context: Context,
        repository: AppRepository,
        subjectPlacement: Map<Long, Long> = emptyMap()
    ) {
        val raw = runCatching {
            context.assets.open("upsc_pyq_seed.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return

        val items = runCatching {
            json.decodeFromString<List<PyqSeedRecord>>(raw)
        }.getOrNull() ?: return

        if (items.isEmpty()) return

        val toImport = items.map { rec ->
            val entity = PyqQuestionEntity(
                questionText = rec.questionText,
                optionA = rec.optionA,
                optionB = rec.optionB,
                optionC = rec.optionC,
                optionD = rec.optionD,
                correctOption = rec.correctOption,
                explanation = rec.explanation,
                examYear = rec.examYear,
                subjectId = subjectPlacement[rec.subjectId] ?: rec.subjectId,
                topicName = rec.topicName,
                sourcePdfName = rec.sourcePdfName,
                sourcePageNumber = rec.sourcePageNumber,
                // Bundled bank rows always enter as unverified; status flips only
                // when the user explicitly marks a question VERIFIED.
                verificationStatus = "NOT_VERIFIED",
                needsReview = true,
                examName = rec.examName,
                examCategory = rec.examCategory,
                additionalNotes = rec.examTag,
                contentHash = repository.computeQuestionHash(rec.questionText, rec.optionA, rec.optionB)
            )
            entity to rec.microthemeIds
        }

        repository.importValidatedPyqs(
            questionsWithMicrothemes = toImport,
            // The bundled bank mixes several source PDFs, so label the report with the asset.
            sourcePdfName = "upsc_pyq_seed.json (bundled)",
            totalDetected = items.size,
            requiringReview = items.size,
            failedPagesCsv = ""
        )
    }
}
