package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.mains.AnswerLanguage
import com.example.data.mains.EvaluationWorkStatus
import com.example.data.mains.MainsAiService
import com.example.data.mains.MainsFirestoreRepository
import com.example.data.mains.MainsMockQuestionItem
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class MainsEvaluationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val evalId = inputData.getString(KEY_EVAL_ID).orEmpty()
        val uid = inputData.getString(KEY_UID).orEmpty()
        if (evalId.isBlank() || uid.isBlank()) return Result.failure()

        val currentUid = Firebase.auth.currentUser?.uid
        if (currentUid != uid) {
            Log.w(TAG, "Auth user changed or signed out; skipping background evaluation $evalId")
            return Result.failure()
        }

        val firestoreRepo = MainsFirestoreRepository(applicationContext)
        val aiService = MainsAiService()
        val startMs = System.currentTimeMillis()

        val record = firestoreRepo.getMainsEvaluation(uid, evalId)
            ?: return Result.failure()

        if (record.workStatus == EvaluationWorkStatus.COMPLETED.code) {
            return Result.success()
        }

        val quotaCheck = firestoreRepo.checkAndConsumeDailyAiQuota(incrementEvalCounter = true)
        if (quotaCheck.isFailure) {
            val msg = quotaCheck.exceptionOrNull()?.message ?: "દૈનિક મર્યાદા પૂરી થઈ."
            firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, msg)
            return Result.failure()
        }

        firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.EVALUATING)

        val paper = MainsPaperType.entries.find { it.code.equals(record.paperType, true) } ?: MainsPaperType.GS2
        val targetLang = AnswerLanguage.fromCode(record.language)

        return try {
            val evalResult = aiService.evaluateAnswer(
                paperType = paper,
                questionText = record.questionText,
                answerText = record.answerText,
                maxMarks = record.maxMarks,
                wordLimit = record.wordLimit,
                targetLanguage = targetLang
            )

            val latency = System.currentTimeMillis() - startMs
            if (evalResult.isSuccess) {
                val res = evalResult.getOrThrow()
                firestoreRepo.updateEvaluationCompleted(uid, evalId, res)
                firestoreRepo.logAiUsage(
                    featureType = if (record.mockSessionId.isNotBlank()) "MOCK_BATCH" else "EVALUATE",
                    modelUsed = res.modelUsed,
                    promptTokens = res.promptTokens,
                    outputTokens = res.outputTokens,
                    success = true,
                    latencyMs = latency
                )
                if (record.mockSessionId.isNotBlank()) {
                    recomputeMockSessionSummary(firestoreRepo, uid, record.mockSessionId)
                }
                Result.success()
            } else {
                val err = evalResult.exceptionOrNull()?.localizedMessage ?: "AI મૂલ્યાંકન નિષ્ફળ ગયું."
                firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, err)
                firestoreRepo.logAiUsage(
                    featureType = if (record.mockSessionId.isNotBlank()) "MOCK_BATCH" else "EVALUATE",
                    modelUsed = "gemini-4-hydrogen",
                    promptTokens = 0,
                    outputTokens = 0,
                    success = false,
                    errorMessage = err,
                    latencyMs = latency
                )
                Result.failure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Worker failure for evalId=$evalId", e)
            val err = e.localizedMessage ?: "અણધારી ભૂલ આવી."
            firestoreRepo.updateEvaluationStatus(uid, evalId, EvaluationWorkStatus.FAILED, err)
            Result.failure()
        }
    }

    private suspend fun recomputeMockSessionSummary(
        repo: MainsFirestoreRepository,
        uid: String,
        mockId: String
    ) {
        val session = repo.getMockSession(uid, mockId) ?: return
        val questions = runCatching {
            MainsScoringMath.json.decodeFromString<List<MainsMockQuestionItem>>(session.questionsJson)
        }.getOrDefault(emptyList())
        val evalIds = runCatching {
            MainsScoringMath.json.decodeFromString<Map<String, String>>(session.evaluationIdsJson)
        }.getOrDefault(emptyMap())
        if (evalIds.isEmpty()) return

        val evalRecords = evalIds.values.distinct().mapNotNull { repo.getMainsEvaluation(uid, it) }
        val allDone = evalRecords.size == evalIds.size && evalRecords.all {
            it.workStatus == EvaluationWorkStatus.COMPLETED.code || it.workStatus == EvaluationWorkStatus.FAILED.code
        }
        val completed = evalRecords.filter { it.workStatus == EvaluationWorkStatus.COMPLETED.code }
        val avg100 = if (completed.isNotEmpty()) completed.map { it.scoreOutOf100 }.average() else 0.0
        val totalScaled = completed.sumOf { it.scaledMarks }
        val totalMax = questions.sumOf { it.maxMarks }
        val weakTopics = completed
            .filter { it.scoreOutOf100 < 45.0 }
            .mapNotNull { rec -> questions.find { it.questionText == rec.questionText }?.topic?.ifBlank { rec.topicTag } }
            .distinct()

        repo.saveMockSession(
            session.copy(
                status = if (allDone) "EVALUATED" else "SUBMITTED",
                averageScoreOutOf100 = avg100,
                totalScaledMarks = totalScaled,
                totalMaxMarks = totalMax,
                weakTopics = weakTopics
            )
        )
    }

    companion object {
        private const val TAG = "MainsEvalWorker"
        const val KEY_EVAL_ID = "evalId"
        const val KEY_UID = "uid"

        fun enqueue(context: Context, uid: String, evalId: String) {
            val request = OneTimeWorkRequestBuilder<MainsEvaluationWorker>()
                .setInputData(workDataOf(KEY_UID to uid, KEY_EVAL_ID to evalId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("mains_eval_$evalId", ExistingWorkPolicy.REPLACE, request)
        }
    }
}
