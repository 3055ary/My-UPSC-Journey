package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.db.FlashcardReviewHistoryEntity
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.preferences.UserPreferences
import com.example.data.repository.AppRepository
import com.example.ui.screens.STAGE_FILTER_MAINS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class DeckExportPayload(
    val deckTitle: String,
    val description: String = "",
    val cards: List<CardExportItem>
)

@Serializable
data class CardExportItem(
    val frontText: String,
    val backText: String,
    val notes: String = ""
)

data class FlashcardsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val decks: List<FlashcardDeckEntity> = emptyList(),
    val cards: List<FlashcardEntity> = emptyList(),
    val history: List<FlashcardReviewHistoryEntity> = emptyList(),
    val subjects: List<SubjectEntity> = emptyList(),
    val microthemes: List<MicrothemeEntity> = emptyList(),
    val lastUndoCardSnapshot: FlashcardEntity? = null,
    val statusMessage: String? = null
)

class FlashcardViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val exportCodec = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val undoSnapshot = MutableStateFlow<FlashcardEntity?>(null)
    private val statusMsgFlow = MutableStateFlow<String?>(null)

    private val coreFlow = combine(
        repository.preferencesFlow,
        repository.decksFlow,
        repository.cardsFlow,
        repository.reviewHistoryFlow
    ) { prefs, decks, cards, hist ->
        Quad(prefs, decks, cards, hist)
    }

    /** Both stages' catalogue rows, so the app-wide stage switch can pick either side. */
    private val stageCatalogFlow = combine(
        repository.subjectsFlow,
        repository.mainsSubjectsFlow,
        repository.microthemesFlow,
        repository.mainsMicrothemesFlow
    ) { subjects, mainsSubjects, microthemes, mainsMicrothemes ->
        StageCatalog(subjects, mainsSubjects, microthemes, mainsMicrothemes)
    }

    private val metaFlow = combine(
        stageCatalogFlow,
        repository.preferencesFlow,
        undoSnapshot,
        statusMsgFlow
    ) { catalog, prefs, undo, msg ->
        // The app-wide પ્રિલિમ્સ / મેઇન્સ switch decides which stage's catalogue the
        // flashcards screens show; ALL keeps the Prelims rows (as before).
        val mainsCatalog = prefs.syllabusStageFilter == STAGE_FILTER_MAINS
        Quad(
            if (mainsCatalog) catalog.mainsSubjects else catalog.subjects,
            if (mainsCatalog) catalog.mainsMicrothemes else catalog.microthemes,
            undo,
            msg
        )
    }

    val uiState: StateFlow<FlashcardsUiState> = combine(coreFlow, metaFlow) { core, meta ->
        FlashcardsUiState(
            preferences = core.first,
            decks = core.second,
            cards = core.third,
            history = core.fourth,
            subjects = meta.first,
            microthemes = meta.second,
            lastUndoCardSnapshot = meta.third,
            statusMessage = meta.fourth
        )
    }
        // The whole database snapshot (questions, links, sessions) is mapped here; keep it
        // off the main thread so the first frame is not blocked by tens of thousands of rows.
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = FlashcardsUiState()
        )

    fun clearStatus() { statusMsgFlow.value = null }

    fun saveDeck(deck: FlashcardDeckEntity) = launchSafe {
        if (deck.title.isNotBlank()) repository.upsertDeck(deck)
    }

    fun deleteDeck(deck: FlashcardDeckEntity) = launchSafe {
        repository.deleteDeck(deck)
    }

    fun saveCard(card: FlashcardEntity) = launchSafe {
        if (card.frontText.isNotBlank() && card.backText.isNotBlank()) {
            repository.upsertCard(card)
        }
    }

    fun deleteCard(card: FlashcardEntity) = launchSafe {
        repository.deleteCard(card)
    }

    fun toggleImportant(card: FlashcardEntity) = launchSafe {
        repository.upsertCard(card.copy(isImportant = !card.isImportant))
    }

    fun toggleForgotten(card: FlashcardEntity) = launchSafe {
        repository.toggleCardForgotten(card)
    }

    fun linkCardToDeck(card: FlashcardEntity, extraDeckId: Long) = launchSafe {
        repository.linkCardToDeck(card, extraDeckId)
        statusMsgFlow.value = "કાર્ડ ડુપ્લિકેટ વિના બીજા ડેક સાથે જોડાયું!"
    }

    fun unlinkCardFromDeck(card: FlashcardEntity, deckId: Long) = launchSafe {
        repository.unlinkCardFromDeck(card, deckId)
    }

    fun parseAndInsertBulkCards(
        deckId: Long,
        subjectId: Long?,
        microthemeId: Long?,
        rawText: String
    ) = launchSafe {
        val parsed = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = when {
                    line.contains("::") -> line.split("::", limit = 2)
                    line.contains("|") -> line.split("|", limit = 2)
                    line.contains(" - ") -> line.split(" - ", limit = 2)
                    else -> emptyList()
                }
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    FlashcardEntity(
                        deckId = deckId,
                        subjectId = subjectId,
                        microthemeId = microthemeId,
                        frontText = parts[0].trim(),
                        backText = parts[1].trim()
                    )
                } else null
            }
        if (parsed.isNotEmpty()) repository.insertBulkCards(parsed)
    }

    fun reviewCard(card: FlashcardEntity, outcome: String) = launchSafe {
        undoSnapshot.value = card
        repository.reviewFlashcard(card, outcome)
    }

    fun undoLastReview() = launchSafe {
        val snapshot = undoSnapshot.value ?: return@launchSafe
        repository.restoreCardState(snapshot)
        undoSnapshot.value = null
    }

    fun ensureCoreSubjectLeitnerDecks() = launchSafe {
        val created = repository.ensureCoreSubjectLeitnerDecks()
        statusMsgFlow.value = if (created > 0) {
            "$created UPSC વિષય માટે Leitner ફ્લેશકાર્ડ ડેક તૈયાર થયા!"
        } else {
            "બધા UPSC મુખ્ય વિષયોના Leitner ડેક પહેલેથી હાજર છે!"
        }
    }

    fun createMicrothemeFlashcard(
        subjectId: Long,
        microthemeId: Long?,
        frontText: String,
        backText: String,
        notes: String = "",
        cardType: String = "CONCEPT_BASED"
    ) = launchSafe {
        if (frontText.isNotBlank() && backText.isNotBlank()) {
            repository.createFlashcardForMicrotheme(
                subjectId = subjectId,
                microthemeId = microthemeId,
                frontText = frontText,
                backText = backText,
                notes = notes,
                cardType = cardType
            )
            statusMsgFlow.value = "Leitner Box I માં નવું ફ્લેશકાર્ડ ઉમેરાયું!"
        }
    }

    fun exportDeckJson(deck: FlashcardDeckEntity): String {
        val cards = uiState.value.cards.filter {
            it.deckId == deck.id || it.linkedDeckIdsCsv.split(",").mapNotNull { id -> id.trim().toLongOrNull() }.contains(deck.id)
        }.map {
            CardExportItem(it.frontText, it.backText, it.notes)
        }
        return exportCodec.encodeToString(
            DeckExportPayload.serializer(),
            DeckExportPayload(deck.title, deck.description, cards)
        )
    }

    fun importDeckJson(rawJson: String, subjectId: Long? = null, microthemeId: Long? = null): Result<Int> {
        return runCatching {
            val payload = exportCodec.decodeFromString(DeckExportPayload.serializer(), rawJson)
            launchSafe {
                val deckId = repository.upsertDeck(
                    FlashcardDeckEntity(
                        title = payload.deckTitle.ifBlank { "આયાત કરેલ ડેક" },
                        description = payload.description,
                        subjectId = subjectId,
                        microthemeId = microthemeId
                    )
                )
                val cards = payload.cards.map {
                    FlashcardEntity(
                        deckId = deckId,
                        subjectId = subjectId,
                        microthemeId = microthemeId,
                        frontText = it.frontText,
                        backText = it.backText,
                        notes = it.notes
                    )
                }
                repository.insertBulkCards(cards)
            }
            payload.cards.size
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

/** Both stages' subject/microtheme rows, kept apart so the stage switch can pick one. */
private data class StageCatalog(
    val subjects: List<SubjectEntity>,
    val mainsSubjects: List<SubjectEntity>,
    val microthemes: List<MicrothemeEntity>,
    val mainsMicrothemes: List<MicrothemeEntity>
)
