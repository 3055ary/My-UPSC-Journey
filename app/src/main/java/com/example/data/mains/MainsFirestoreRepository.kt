package com.example.data.mains

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.firebaseAuthOrNull
import com.example.data.firebase.handleFirestoreError
import com.example.ui.components.DateTimeUtils
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DailyQuotaExceededException(val used: Int, val limit: Int) :
    IllegalStateException("દૈનિક AI મર્યાદા પૂરી થઈ ગઈ છે ($used/$limit). આવતીકાલે ફરી પ્રયાસ કરો.")

/**
 * Pure merge of cloud Mains PYQs with the bundled seed bank.
 * Seed questions are added only when they are neither present in the cloud
 * nor tombstoned ([deletedIds] = ids the admin deleted) — this is what keeps a
 * deleted official question from resurrecting on the next snapshot.
 */
fun mergeMainsPyqCloudWithSeed(
    cloud: List<MainsPyqRecord>,
    seed: List<MainsPyqRecord>,
    deletedIds: Set<String> = emptySet()
): List<MainsPyqRecord> {
    if (cloud.isEmpty() && deletedIds.isEmpty()) {
        return seed.sortedByDescending { it.year }
    }
    val cloudIds = cloud.map { it.id }.toSet()
    val extraSeed = seed.filter { it.id !in cloudIds && it.id !in deletedIds }
    return (cloud + extraSeed).sortedByDescending { it.year }
}

class MainsFirestoreRepository(private val db: FirebaseFirestore) {

    private var tombstonePrefs: SharedPreferences? = null

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    ) {
        tombstonePrefs = context.applicationContext.getSharedPreferences(
            "mains_pyq_tombstones",
            Context.MODE_PRIVATE
        )
    }

    /** Admin-deleted Mains PYQ ids — blocks seed-bank resurrection. */
    private fun markMainsPyqDeleted(pyqId: String) {
        runCatching { tombstonePrefs?.edit()?.putBoolean(pyqId, true)?.apply() }
    }

    private fun deletedMainsPyqIds(): Set<String> {
        val prefs = tombstonePrefs ?: return emptySet()
        return runCatching {
            prefs.all.filterValues { it == true }.keys
        }.getOrDefault(emptySet())
    }

    private val auth get() = firebaseAuthOrNull()

    private fun requireUserId(): String =
        auth?.currentUser?.uid
            ?: throw IllegalStateException("કૃપા કરીને પહેલા Google વડે સાઇન ઇન કરો.")

    fun isSignedInAsAdmin(): Boolean {
        val user = auth?.currentUser ?: return false
        val email = user.email ?: return false
        return user.isEmailVerified &&
            (email.equals(ADMIN_PRIMARY_EMAIL, ignoreCase = true) ||
                email.equals(ADMIN_LEGACY_EMAIL, ignoreCase = true))
    }

    suspend fun checkAdminRole(uid: String): Boolean {
        if (isSignedInAsAdmin()) return true
        val path = "admins/$uid"
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    suspend fun ensureUserProfile(): Result<UserQuotaProfile> {
        val user = auth?.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val docRef = db.collection("users").document(uid)
        val today = DateTimeUtils.todayIso()
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "uid" to uid,
                    "displayName" to (user.displayName ?: "UPSC વિદ્યાર્થી"),
                    "email" to (user.email ?: ""),
                    "photoUrl" to (user.photoUrl?.toString() ?: ""),
                    "dailyAiLimit" to DEFAULT_DAILY_AI_LIMIT,
                    "dailyAiUsedCount" to 0,
                    "dailyUsageDate" to today,
                    "totalEvaluations" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(
                    UserQuotaProfile(
                        uid = uid,
                        displayName = user.displayName ?: "UPSC વિદ્યાર્થી",
                        email = user.email ?: "",
                        photoUrl = user.photoUrl?.toString() ?: "",
                        dailyAiLimit = DEFAULT_DAILY_AI_LIMIT,
                        dailyAiUsedCount = 0,
                        dailyUsageDate = today,
                        totalEvaluations = 0
                    )
                )
            } else {
                val raw = snap.toObject(UserQuotaProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val existing = (raw?.let { if (it.uid.isBlank()) it.copy(uid = snap.id) else it })
                    ?: UserQuotaProfile(uid = uid, dailyAiLimit = DEFAULT_DAILY_AI_LIMIT, dailyUsageDate = today)
                if (existing.dailyUsageDate != today) {
                    docRef.update(
                        mapOf(
                            "dailyUsageDate" to today,
                            "dailyAiUsedCount" to 0,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    Result.success(existing.copy(dailyUsageDate = today, dailyAiUsedCount = 0))
                } else {
                    Result.success(existing)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun checkAndConsumeDailyAiQuota(incrementEvalCounter: Boolean = false): Result<UserQuotaProfile> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val profile = ensureUserProfile().getOrElse {
            if (UNLIMITED_AI_EVALUATIONS) {
                return Result.success(
                    UserQuotaProfile(
                        uid = uid,
                        dailyUsageDate = DateTimeUtils.todayIso(),
                        dailyAiLimit = DEFAULT_DAILY_AI_LIMIT
                    )
                )
            }
            return Result.failure(it)
        }
        val today = DateTimeUtils.todayIso()
        val used = if (profile.dailyUsageDate == today) profile.dailyAiUsedCount else 0
        val limit = profile.dailyAiLimit.coerceIn(1, 50)
        if (!UNLIMITED_AI_EVALUATIONS && used >= limit) {
            return Result.failure(DailyQuotaExceededException(used, limit))
        }
        // Keep dailyAiUsedCount clamped within existing Firestore rules (<= dailyAiLimit) so
        // unlimited evaluations never fail with PERMISSION_DENIED on deployed rules.
        val nextUsed = if (UNLIMITED_AI_EVALUATIONS) (used + 1).coerceAtMost(limit) else used + 1
        val nextTotal = if (incrementEvalCounter) profile.totalEvaluations + 1 else profile.totalEvaluations
        val updatedProfile = profile.copy(
            dailyUsageDate = today,
            dailyAiUsedCount = nextUsed,
            totalEvaluations = nextTotal
        )
        val docRef = db.collection("users").document(uid)
        return try {
            val updates = mutableMapOf<String, Any>(
                "dailyUsageDate" to today,
                "dailyAiUsedCount" to nextUsed,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (incrementEvalCounter) {
                updates["totalEvaluations"] = nextTotal
            }
            docRef.update(updates).await()
            Result.success(updatedProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            if (UNLIMITED_AI_EVALUATIONS) Result.success(updatedProfile) else Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserQuotaProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserQuotaProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.uid.isBlank()) it.copy(uid = snap.id) else it }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    emit(null)
                }
        )
    }

    // --- Mains Evaluations ---
    fun observeMainsEvaluations(uid: String): Flow<List<MainsEvaluationRecord>> = flow {
        val path = "users/$uid/mains_evaluations"
        emitAll(
            db.collection("users").document(uid).collection("mains_evaluations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(MainsEvaluationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun getMainsEvaluation(uid: String, evalId: String): MainsEvaluationRecord? {
        val path = "users/$uid/mains_evaluations/$evalId"
        return try {
            val doc = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
                .get().await()
            doc.toObject(MainsEvaluationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    suspend fun createOrReplaceEvaluation(record: MainsEvaluationRecord): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val evalId = record.id.ifBlank { db.collection("users").document(uid).collection("mains_evaluations").document().id }
        val docRef = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
        return try {
            val safeMax = record.maxMarks.coerceIn(1.0, 250.0)
            val safe100 = record.scoreOutOf100.coerceIn(0.0, 100.0)
            val safeScaled = record.scaledMarks.coerceIn(0.0, safeMax)
            val payload = hashMapOf<String, Any>(
                "id" to evalId,
                "userId" to uid,
                "paperType" to record.paperType.ifBlank { "GS2" },
                "examType" to record.examType.ifBlank { "UPSC" },
                "paperCategory" to record.paperCategory.ifBlank { "GS" },
                "optionalSubject" to record.optionalSubject,
                "evalScope" to record.evalScope.ifBlank { "SINGLE" },
                "questionText" to record.questionText,
                "topicTag" to record.topicTag,
                "maxMarks" to safeMax,
                "wordLimit" to record.wordLimit.coerceIn(50, 2500),
                "wordCount" to record.resolvedWordCount().coerceAtLeast(0),
                "language" to AnswerLanguage.fromCode(record.language).code,
                "answerLanguageCode" to record.resolvedLanguageCode(),
                "answerText" to record.answerText,
                "inputMode" to record.inputMode.ifBlank { "TYPED" },
                "ocrConfidenceNote" to record.ocrConfidenceNote,
                "scoreOutOf100" to safe100,
                "scaledMarks" to safeScaled,
                "breakdownJson" to record.breakdownJson,
                "rubricJson" to record.rubricJson,
                "demandAnswered" to record.demandAnswered,
                "demandMissed" to record.demandMissed,
                "introJson" to record.introJson,
                "bodyJson" to record.bodyJson,
                "conclusionJson" to record.conclusionJson,
                "annotationsJson" to record.annotationsJson,
                "pageAnnotationsJson" to record.pageAnnotationsJson,
                "aspectReviewsJson" to record.aspectReviewsJson,
                "analysisJson" to record.analysisJson,
                "strengths" to record.strengths,
                "gaps" to record.gaps,
                "topImprovements" to record.topImprovements,
                "doubtfulClaims" to record.doubtfulClaims,
                "modelAnswer" to record.modelAnswer,
                "summaryVerdict" to record.summaryVerdict,
                "structureScore" to record.structureScore.coerceIn(0, 100),
                "structureFeedback" to record.structureFeedback,
                "contentScore" to record.contentScore.coerceIn(0, 100),
                "contentFeedback" to record.contentFeedback,
                "keywordsScore" to record.keywordsScore.coerceIn(0, 100),
                "keywordsFeedback" to record.keywordsFeedback,
                "keywordsUsed" to record.keywordsUsed,
                "keywordsMissing" to record.keywordsMissing,
                "fairnessVote" to record.fairnessVote,
                "fairnessStars" to record.fairnessStars.coerceIn(0, 5),
                "questionGroupId" to record.questionGroupId.ifBlank { evalId },
                "questionNumber" to record.questionNumber.coerceAtLeast(1),
                "promptVersion" to record.promptVersion.ifBlank { MAINS_EVAL_PROMPT_VERSION },
                "modelUsed" to record.modelUsed,
                "promptTokens" to record.promptTokens.coerceAtLeast(0),
                "outputTokens" to record.outputTokens.coerceAtLeast(0),
                "workStatus" to record.workStatus.ifBlank { EvaluationWorkStatus.QUEUED.code },
                "errorMessage" to record.errorMessage,
                "parentEvalId" to record.parentEvalId,
                "mockSessionId" to record.mockSessionId,
                "pyqId" to record.pyqId,
                "createdAt" to (record.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateEvaluationStatus(uid: String, evalId: String, status: EvaluationWorkStatus, errorMessage: String = ""): Result<Unit> {
        val docRef = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
        return try {
            docRef.update(
                mapOf(
                    "workStatus" to status.code,
                    "errorMessage" to errorMessage,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateEvaluationCompleted(uid: String, evalId: String, result: MainsEvaluationResult): Result<Unit> {
        val docRef = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
        return try {
            val updates = mutableMapOf<String, Any>(
                "language" to result.detectedLanguage,
                "answerLanguageCode" to result.answerLanguageCode.ifBlank { result.detectedLanguage },
                "wordCount" to result.detectedWordCount.coerceAtLeast(0),
                "scoreOutOf100" to result.scoreOutOf100,
                "scaledMarks" to result.scaledMarks,
                "rubricJson" to MainsScoringMath.encodeRubric(result.rubricItems),
                "demandAnswered" to result.demandAnswered,
                "demandMissed" to result.demandMissed,
                "introJson" to MainsScoringMath.encodeSection(result.intro),
                "bodyJson" to MainsScoringMath.encodeSection(result.body),
                "conclusionJson" to MainsScoringMath.encodeSection(result.conclusion),
                "annotationsJson" to MainsScoringMath.encodeAnnotations(result.annotations),
                "pageAnnotationsJson" to MainsScoringMath.encodePageAnnotations(result.pageAnnotations),
                "aspectReviewsJson" to MainsScoringMath.encodeAspectReviews(result.aspectReviews),
                "strengths" to result.strengths,
                "gaps" to result.gaps,
                "topImprovements" to result.topImprovements,
                "doubtfulClaims" to result.doubtfulClaims,
                "modelAnswer" to result.modelAnswer,
                "summaryVerdict" to result.summaryVerdict,
                "structureScore" to result.structureScore.coerceIn(0, 100),
                "structureFeedback" to result.structureFeedback,
                "contentScore" to result.contentScore.coerceIn(0, 100),
                "contentFeedback" to result.contentFeedback,
                "keywordsScore" to result.keywordsScore.coerceIn(0, 100),
                "keywordsFeedback" to result.keywordsFeedback,
                "keywordsUsed" to result.keywordsUsed,
                "keywordsMissing" to result.keywordsMissing,
                "promptVersion" to result.promptVersion,
                "modelUsed" to result.modelUsed,
                "promptTokens" to result.promptTokens.coerceAtLeast(0),
                "outputTokens" to result.outputTokens.coerceAtLeast(0),
                "workStatus" to EvaluationWorkStatus.COMPLETED.code,
                "errorMessage" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            result.breakdown4Part?.let {
                updates["breakdownJson"] = MainsScoringMath.encodeBreakdown4Part(it)
            }
            result.analysisSummary?.let {
                updates["analysisJson"] = MainsScoringMath.encodeAnalysisSummary(it)
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateEvaluationFairness(uid: String, evalId: String, vote: String, stars: Int): Result<Unit> {
        val docRef = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
        return try {
            docRef.update(
                mapOf(
                    "fairnessVote" to vote,
                    "fairnessStars" to stars.coerceIn(0, 5),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateEvaluationModelAnswer(uid: String, evalId: String, modelAnswer: String): Result<Unit> {
        val docRef = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
        return try {
            docRef.update(
                mapOf(
                    "modelAnswer" to modelAnswer,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMainsEvaluation(evalId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("mains_evaluations").document(evalId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Mains Mock Sessions ---
    fun observeMockSessions(uid: String): Flow<List<MainsMockSessionRecord>> = flow {
        val path = "users/$uid/mains_mock_sessions"
        emitAll(
            db.collection("users").document(uid).collection("mains_mock_sessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(MainsMockSessionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun saveMockSession(session: MainsMockSessionRecord): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val mockId = session.id.ifBlank { db.collection("users").document(uid).collection("mains_mock_sessions").document().id }
        val docRef = db.collection("users").document(uid).collection("mains_mock_sessions").document(mockId)
        return try {
            val payload = hashMapOf<String, Any>(
                "id" to mockId,
                "userId" to uid,
                "title" to session.title.ifBlank { "${session.paperType} Mock Test" },
                "paperType" to session.paperType,
                "mode" to session.mode.ifBlank { "TOPIC" },
                "totalQuestions" to session.totalQuestions.coerceIn(1, 25),
                "durationMinutes" to session.durationMinutes.coerceIn(10, 360),
                "remainingSeconds" to session.remainingSeconds.coerceAtLeast(0),
                "status" to session.status.ifBlank { "IN_PROGRESS" },
                "questionsJson" to session.questionsJson,
                "answersJson" to session.answersJson,
                "evaluationIdsJson" to session.evaluationIdsJson,
                "averageScoreOutOf100" to session.averageScoreOutOf100,
                "totalScaledMarks" to session.totalScaledMarks,
                "totalMaxMarks" to session.totalMaxMarks,
                "weakTopics" to session.weakTopics,
                "createdAt" to (session.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(mockId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun getMockSession(uid: String, mockId: String): MainsMockSessionRecord? {
        val path = "users/$uid/mains_mock_sessions/$mockId"
        return try {
            val doc = db.collection("users").document(uid).collection("mains_mock_sessions").document(mockId)
                .get().await()
            doc.toObject(MainsMockSessionRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    suspend fun deleteMockSession(mockId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("mains_mock_sessions").document(mockId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Smart Notes ---
    fun observeSmartNotes(uid: String): Flow<List<SmartNoteRecord>> = flow {
        val path = "users/$uid/smart_notes"
        emitAll(
            db.collection("users").document(uid).collection("smart_notes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(SmartNoteRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun saveSmartNote(note: SmartNoteRecord): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val noteId = note.id.ifBlank { db.collection("users").document(uid).collection("smart_notes").document().id }
        val docRef = db.collection("users").document(uid).collection("smart_notes").document(noteId)
        return try {
            val payload = hashMapOf<String, Any>(
                "id" to noteId,
                "userId" to uid,
                "title" to note.title.ifBlank { note.topic },
                "topic" to note.topic,
                "language" to AnswerLanguage.fromCode(note.language).code,
                "contentMarkdown" to note.contentMarkdown,
                "sourcesJson" to note.sourcesJson,
                "tags" to note.tags,
                "isAiGenerated" to note.isAiGenerated,
                "createdAt" to (note.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(noteId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteSmartNote(noteId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("smart_notes").document(noteId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Mains PYQs (shared signed-in read, admin-only write) & Per-User AI Model Answers ---
    fun observeMainsPyqs(uid: String): Flow<List<MainsPyqRecord>> = flow {
        val path = "mains_pyqs"
        emitAll(
            db.collection("mains_pyqs")
                .orderBy("year", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    val cloud = snap.documents.mapNotNull { doc ->
                        doc.toObject(MainsPyqRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                    }
                    // Cloud records win by id; bundled records are only a fallback and admin
                    // deletions remain tombstoned so they cannot reappear after a refresh.
                    mergeMainsPyqCloudWithSeed(
                        cloud = cloud,
                        seed = MainsPyqSeedBank.curatedQuestions,
                        deletedIds = deletedMainsPyqIds()
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    emit(MainsPyqSeedBank.curatedQuestions)
                }
        )
    }

    suspend fun saveAdminMainsPyq(pyq: MainsPyqRecord): Result<String> {
        requireUserId()
        val normalized = pyq.normalizedForStorage()
        val pyqId = normalized.id.ifBlank { db.collection("mains_pyqs").document().id }
        val docRef = db.collection("mains_pyqs").document(pyqId)
        return try {
            val payload = hashMapOf<String, Any>(
                "id" to pyqId,
                "year" to normalized.year.coerceIn(1990, 2100),
                "paperType" to normalized.paperType.ifBlank { "GS2" },
                "topic" to normalized.topic.trim(),
                "microthemeHint" to normalized.microthemeHint.trim(),
                "questionText" to normalized.questionText.trim(),
                "maxMarks" to normalized.maxMarks.coerceIn(1.0, 250.0),
                "wordLimit" to normalized.wordLimit.coerceIn(50, 2500),
                "source" to normalized.source.trim().ifBlank { "Source verification pending" },
                "sourceReviewStatus" to normalized.sourceReviewStatus,
                "isOfficial" to normalized.isOfficial,
                "createdAt" to (normalized.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(pyqId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun seedCuratedPyqsAsAdmin(): Result<Int> {
        if (!checkAdminRole(requireUserId())) {
            return Result.failure(SecurityException("માત્ર Admin ક્યુરેટેડ Mains પ્રશ્નો ક્લાઉડમાં ઉમેરી શકે છે."))
        }
        return try {
            // Seeding is additive only: an existing cloud record may be admin-verified.
            val existingIds = db.collection("mains_pyqs").get().await()
                .documents.map { it.id }.toSet()
            val missing = MainsPyqSeedBank.curatedQuestions.filter { it.id !in existingIds }
            if (missing.isEmpty()) return Result.success(0)

            val batch = db.batch()
            missing.forEach { seed ->
                val pyq = seed.normalizedForStorage()
                val ref = db.collection("mains_pyqs").document(pyq.id)
                batch.set(
                    ref,
                    hashMapOf<String, Any>(
                        "id" to pyq.id,
                        "year" to pyq.year,
                        "paperType" to pyq.paperType,
                        "topic" to pyq.topic,
                        "microthemeHint" to pyq.microthemeHint,
                        "questionText" to pyq.questionText,
                        "maxMarks" to pyq.maxMarks,
                        "wordLimit" to pyq.wordLimit,
                        "source" to pyq.source,
                        "sourceReviewStatus" to pyq.sourceReviewStatus,
                        "isOfficial" to pyq.isOfficial,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(missing.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "mains_pyqs")
            Result.failure(e)
        }
    }

    suspend fun deleteAdminMainsPyq(pyqId: String): Result<Unit> {
        val docRef = db.collection("mains_pyqs").document(pyqId)
        return try {
            docRef.delete().await()
            // Tombstone so bundled seed questions with the same id never resurrect.
            markMainsPyqDeleted(pyqId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    fun observePyqModelAnswers(uid: String): Flow<Map<String, PyqModelAnswerRecord>> = flow {
        val path = "users/$uid/pyq_model_answers"
        emitAll(
            db.collection("users").document(uid).collection("pyq_model_answers")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(PyqModelAnswerRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { if (it.pyqId.isBlank()) it.copy(pyqId = doc.id) else it }
                    }.associateBy { it.pyqId }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    emit(emptyMap())
                }
        )
    }

    suspend fun savePyqModelAnswer(pyqId: String, language: AnswerLanguage, answerText: String, modelUsed: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("users").document(uid).collection("pyq_model_answers").document(pyqId)
        return try {
            val payload = hashMapOf<String, Any>(
                "pyqId" to pyqId,
                "userId" to uid,
                "language" to language.code,
                "answerText" to answerText,
                "isAiGenerated" to true,
                "modelUsed" to modelUsed,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    // --- AI Usage & Error Telemetry Logs ---
    fun observeAiUsageLogs(uid: String): Flow<List<AiUsageLogRecord>> = flow {
        val path = "users/$uid/ai_usage_logs"
        emitAll(
            db.collection("users").document(uid).collection("ai_usage_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        doc.toObject(AiUsageLogRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth?.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    emit(emptyList())
                }
        )
    }

    suspend fun logAiUsage(
        featureType: String,
        modelUsed: String,
        promptTokens: Int,
        outputTokens: Int,
        success: Boolean,
        errorMessage: String = "",
        latencyMs: Long = 0L
    ) {
        val uid = auth?.currentUser?.uid ?: return
        val logRef = db.collection("users").document(uid).collection("ai_usage_logs").document()
        try {
            logRef.set(
                hashMapOf<String, Any>(
                    "id" to logRef.id,
                    "userId" to uid,
                    "dateIso" to DateTimeUtils.todayIso(),
                    "featureType" to featureType,
                    "modelUsed" to modelUsed,
                    "promptTokens" to promptTokens.coerceAtLeast(0),
                    "outputTokens" to outputTokens.coerceAtLeast(0),
                    "success" to success,
                    "errorMessage" to errorMessage.take(300),
                    "latencyMs" to latencyMs.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, logRef.path)
        }
    }

    suspend fun deleteAllUserCloudData(): Result<Int> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            var deletedCount = 0
            val subCollections = listOf(
                "mains_evaluations",
                "mains_mock_sessions",
                "smart_notes",
                "pyq_model_answers",
                "ai_usage_logs"
            )
            for (col in subCollections) {
                val snap = db.collection("users").document(uid).collection(col).get().await()
                if (!snap.isEmpty) {
                    val chunks = snap.documents.chunked(400)
                    for (chunk in chunks) {
                        val batch = db.batch()
                        chunk.forEach {
                            batch.delete(it.reference)
                            deletedCount++
                        }
                        batch.commit().await()
                    }
                }
            }
            db.collection("users").document(uid).delete().await()
            Result.success(deletedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }
}
