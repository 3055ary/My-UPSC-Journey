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

        if (evalId.isBlank() || uid.isBlank()) {
            Log.e(TAG, "Missing evaluation ID or user ID")
            return Result.failure()
        }

        // Firebase Auth may need time to restore the saved session.
        val currentUid = Firebase.auth.currentUser?.uid

        if (currentUid == null) {
            Log.w(TAG, "Firebase user not restored yet. Retrying evaluation.")
            return retryOrFail("Firebase Sign-In ઉપલબ્ધ નથી.")
        }

        if (currentUid != uid) {
            Log.e(TAG, "Firebase user mismatch for evaluation $evalId")
            return Result.failure()
        }

        val firestoreRepo = MainsFirestoreRepository(applicationContext)
        val aiService = MainsAiService(applicationContext)
        val startMs = System.currentTimeMillis()

        val record = try {
            firestoreRepo.getMainsEvaluation(uid, evalId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unable to read evaluation record", e)
            return retryOrFail(e.localizedMessage ?: "મૂલ્યાંકન રેકોર્ડ વાંચી શકાયો નથી.")
        }

        if (record == null) {
            Log.w(TAG, "Evaluation record unavailable: $evalId")
            return retryOrFail("મૂલ્યાંકન રેકોર્ડ હજી ઉપલબ્ધ નથી.")
        }

        if (record.workStatus == EvaluationWorkStatus.COMPLETED.code) {
            return Result.success()
        }

        val quotaCheck = firestoreRepo.checkAndConsumeDailyAiQuota(
            incrementEvalCounter = true
        )

        if (quotaCheck.isFailure) {
            val msg = quotaCheck.exceptionOrNull()?.localizedMessage
                ?: "દૈનિક AI મર્યાદા પૂરી થઈ."

            val statusResult = firestoreRepo.updateEvaluationStatus(
                uid,
                evalId,
                EvaluationWorkStatus.FAILED,
                msg
            )

            if (statusResult.isFailure) {
                Log.e(TAG, "Could not save quota failure status")
                return Result.retry()
            }

            return Result.failure()
        }

        val evaluatingResult = firestoreRepo.updateEvaluationStatus(
            uid,
            evalId,
            EvaluationWorkStatus.EVALUATING
        )

        if (evaluatingResult.isFailure) {
            Log.e(
                TAG,
                "Could not update evaluation status",
                evaluatingResult.exceptionOrNull()
            )
            return Result.retry()
        }

        val paper = MainsPaperType.entries.find {
            it.code.equals(record.paperType, true)
        } ?: MainsPaperType.GS2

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
                val result = evalResult.getOrThrow()

                val saveResult = firestoreRepo.updateEvaluationCompleted(
                    uid,
                    evalId,
                    result
                )

                if (saveResult.isFailure) {
                    Log.e(
                        TAG,
                        "Could not save completed evaluation",
                        saveResult.exceptionOrNull()
                    )
                    return Result.retry()
                }

                firestoreRepo.logAiUsage(
                    featureType = if (record.mockSessionId.isNotBlank()) {
                        "MOCK_BATCH"
                    } else {
                        "EVALUATE"
                    },
                    modelUsed = result.modelUsed,
                    promptTokens = result.promptTokens,
                    outputTokens = result.outputTokens,
                    success = true,
                    latencyMs = latency
                )

                if (record.mockSessionId.isNotBlank()) {
                    recomputeMockSessionSummary(
                        firestoreRepo,
                        uid,
                        record.mockSessionId
                    )
                }

                Log.i(TAG, "Evaluation completed successfully: $evalId")
                Result.success()

            } else {
                val error = evalResult.exceptionOrNull()?.localizedMessage
                    ?: "AI મૂલ્યાંકન નિષ્ફળ ગયું."

                val statusResult = firestoreRepo.updateEvaluationStatus(
                    uid,
                    evalId,
                    EvaluationWorkStatus.FAILED,
                    error
                )

                firestoreRepo.logAiUsage(
                    featureType = if (record.mockSessionId.isNotBlank()) {
                        "MOCK_BATCH"
                    } else {
                        "EVALUATE"
                    },
                    modelUsed = "gemini-4-hydrogen",
                    promptTokens = 0,
                    outputTokens = 0,
                    success = false,
                    errorMessage = error,
                    latencyMs = latency
                )

                if (statusResult.isFailure) {
                    Log.e(TAG, "Could not save AI failure status")
                    Result.retry()
                } else {
                    Result.failure()
                }
            }

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Worker failure for evalId=$evalId", e)

            val error = e.localizedMessage ?: "અણધારી ભૂલ આવી."

            val statusResult = firestoreRepo.updateEvaluationStatus(
                uid,
                evalId,
                EvaluationWorkStatus.FAILED,
                error
            )

            if (statusResult.isFailure) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    private fun retryOrFail(message: String): Result {
        Log.w(TAG, "Retry attempt ${runAttemptCount + 1}: $message")

        return if (runAttemptCount < MAX_RETRIES) {
            Result.retry()
        } else {
            Log.e(TAG, "Maximum retry attempts reached: $message")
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
            MainsScoringMath.json.decodeFromString<List<MainsMockQuestionItem>>(
                session.questionsJson
            )
        }.getOrDefault(emptyList())

        val evalIds = runCatching {
            MainsScoringMath.json.decodeFromString<Map<String, String>>(
                session.evaluationIdsJson
            )
        }.getOrDefault(emptyMap())

        if (evalIds.isEmpty()) return

        val evalRecords = evalIds.values.distinct().mapNotNull {
            repo.getMainsEvaluation(uid, it)
        }

        val allDone = evalRecords.size == evalIds.size &&
            evalRecords.all {
                it.workStatus == EvaluationWorkStatus.COMPLETED.code ||
                    it.workStatus == EvaluationWorkStatus.FAILED.code
            }

        val completed = evalRecords.filter {
            it.workStatus == EvaluationWorkStatus.COMPLETED.code
        }

        val averageScore = if (completed.isNotEmpty()) {
            completed.map { it.scoreOutOf100 }.average()
        } else {
            0.0
        }

        val totalScaled = completed.sumOf { it.scaledMarks }
        val totalMax = questions.sumOf { it.maxMarks }

        val weakTopics = completed
            .filter { it.scoreOutOf100 < 45.0 }
            .mapNotNull { record ->
                questions.find {
                    it.questionText == record.questionText
                }?.topic?.ifBlank { record.topicTag }
            }
            .distinct()

        val saveResult = repo.saveMockSession(
            session.copy(
                status = if (allDone) "EVALUATED" else "SUBMITTED",
                averageScoreOutOf100 = averageScore,
                totalScaledMarks = totalScaled,
                totalMaxMarks = totalMax,
                weakTopics = weakTopics
            )
        )

        if (saveResult.isFailure) {
            Log.e(TAG, "Could not save mock session summary", saveResult.exceptionOrNull())
        }
    }

    companion object {
        private const val TAG = "MainsEvalWorker"

        private const val MAX_RETRIES = 5

        const val KEY_EVAL_ID = "evalId"
        const val KEY_UID = "uid"

        fun enqueue(
            context: Context,
            uid: String,
            evalId: String
        ) {
            val request = OneTimeWorkRequestBuilder<MainsEvaluationWorker>()
                .setInputData(
                    workDataOf(
                        KEY_UID to uid,
                        KEY_EVAL_ID to evalId
                    )
                )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15,
                    TimeUnit.SECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    "mains_eval_$evalId",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
        }
    }
}