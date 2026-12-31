package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.seed.MicrothemeSeedData
import com.example.ui.components.LinkCopyButton
import com.example.ui.components.cardLink
import com.example.ui.components.CircularProgressRing
import com.example.ui.components.DarkCard
import com.example.ui.components.DateTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FilterPill
import com.example.ui.components.ImageEditorAndPreviewDialog
import com.example.ui.components.LeitnerBoxCanvas
import com.example.ui.components.UpscTopBar
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.FlashcardsUiState
import org.json.JSONArray
import java.io.File

enum class FlashcardCardType(
    val code: String,
    val labelGu: String
) {
    QA("QA", "પ્રશ્ન-જવાબ"),
    DEFINITION("DEFINITION", "વ્યાખ્યા"),
    IMPORTANT_FACTS("IMPORTANT_FACTS", "મહત્વના તથ્યો"),
    DATES_EVENTS("DATES_EVENTS", "તારીખ અને ઘટનાઓ"),
    HISTORICAL_PERSONALITIES("HISTORICAL_PERSONALITIES", "ઐતિહાસિક વ્યક્તિત્વ"),
    PLACES_LOCATIONS("PLACES_LOCATIONS", "સ્થળ અને લોકેશન"),
    CONSTITUTIONAL_ARTICLES("CONSTITUTIONAL_ARTICLES", "બંધારણીય કલમો"),
    ACTS_AMENDMENTS("ACTS_AMENDMENTS", "અધિનિયમો અને સુધારા"),
    FEATURES("FEATURES", "લક્ષણો"),
    DIFFERENCES("DIFFERENCES", "તફાવત અને તુલના"),
    CAUSES_CONSEQUENCES("CAUSES_CONSEQUENCES", "કારણો અને પરિણામો"),
    CHRONOLOGY("CHRONOLOGY", "કાળક્રમ"),
    MATCH_FOLLOWING("MATCH_FOLLOWING", "જોડકાં જોડો"),
    MAP_BASED("MAP_BASED", "નકશા આધારિત"),
    DIAGRAM_BASED("DIAGRAM_BASED", "ડાયાગ્રામ આધારિત"),
    ONE_LINE_REVISION("ONE_LINE_REVISION", "એક-લાઇન રિવિઝન"),
    CONCEPT_BASED("CONCEPT_BASED", "કોન્સેપ્ટ આધારિત"),
    TERMS_VOCABULARY("TERMS_VOCABULARY", "શબ્દાવલી");

    companion object {
        fun fromCode(code: String): FlashcardCardType =
            entries.find { it.code.equals(code, ignoreCase = true) } ?: QA
    }
}

private val deckColorPalette = listOf(
    "#7438D1", "#9255F5", "#10B981", "#F59E0B", "#EC4899", "#0EA5E9", "#EF4444", "#5F2E9E"
)

@Composable
fun FlashcardsScreen(
    state: FlashcardsUiState,
    onBack: () -> Unit,
    onOpenDeckStudy: (Long) -> Unit,
    onSaveDeck: (FlashcardDeckEntity) -> Unit,
    onDeleteDeck: (FlashcardDeckEntity) -> Unit,
    onSaveCard: (FlashcardEntity) -> Unit,
    onDeleteCard: (FlashcardEntity) -> Unit,
    onLinkCardToDeck: (FlashcardEntity, Long) -> Unit = { _, _ -> },
    onBulkAddCards: (Long, Long?, Long?, String) -> Unit,
    onExportDeck: (FlashcardDeckEntity) -> String,
    onImportDeckJson: (String, Long?, Long?) -> Result<Int>,
    onEnsureCoreSubjectDecks: () -> Unit = {}
) {
    val ext = LocalUpscColors.current
    val clipboard = LocalClipboardManager.current
    val epochDay = remember { DateTimeUtils.currentEpochDay() }

    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("DECKS") } // DECKS, DUE, IMPORTED, RECENT, DIFFICULT, FORGOTTEN, IMPORTANT, SEARCH
    var selectedSubjectFilter by remember { mutableStateOf<Long?>(null) }
    var selectedBoxFilter by remember { mutableStateOf<Int?>(null) }
    var selectedTypeFilter by remember { mutableStateOf<String?>(null) }
    var showCreateDeckDialog by remember { mutableStateOf(false) }
    var editingDeck by remember { mutableStateOf<FlashcardDeckEntity?>(null) }
    var addingCardsForDeck by remember { mutableStateOf<FlashcardDeckEntity?>(null) }
    var linkingCardToDeck by remember { mutableStateOf<FlashcardEntity?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val subjectMap = remember(state.subjects) { state.subjects.associateBy { it.id } }
    val microMap = remember(state.microthemes) { state.microthemes.associateBy { it.id } }

    val dueCards = state.cards.filter { it.nextReviewEpochDay <= epochDay }
    val overdueCards = state.cards.filter { it.nextReviewEpochDay < epochDay && it.reviewCount > 0 }
    val recentThreshold = remember { System.currentTimeMillis() - 7 * 86_400_000L }

    val filteredCards = remember(state.cards, searchQuery, filterMode, epochDay, selectedSubjectFilter, selectedBoxFilter, selectedTypeFilter) {
        val base = state.cards.filter { card ->
            val matchQuery = searchQuery.isBlank() ||
                card.frontText.contains(searchQuery, true) ||
                card.backText.contains(searchQuery, true) ||
                card.shortRevisionText.contains(searchQuery, true) ||
                card.notes.contains(searchQuery, true)
            val matchMode = when (filterMode) {
                "DUE" -> card.nextReviewEpochDay <= epochDay
                "IMPORTED" -> card.extractionMode != "MANUAL"
                "RECENT" -> card.createdAt >= recentThreshold
                "DIFFICULT" -> card.status == "DIFFICULT" || card.status == "NEED_PRACTICE"
                "FORGOTTEN" -> card.isForgotten
                "IMPORTANT" -> card.isImportant
                else -> true
            }
            val matchSubj = selectedSubjectFilter == null || card.subjectId == selectedSubjectFilter
            val matchBox = selectedBoxFilter == null || card.leitnerBox == selectedBoxFilter
            val matchType = selectedTypeFilter == null || card.cardType == selectedTypeFilter
            matchQuery && matchMode && matchSubj && matchBox && matchType
        }
        if (filterMode == "RECENT") base.sortedByDescending { it.createdAt } else base
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = "મારા ડેકો (Flash Cards)",
                subtitle = "${state.decks.size} ડેક • ${dueCards.size} બાકી (${overdueCards.size} ઓવરડ્યુ)",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showImportDialog = true }) {
                        Icon(Icons.Default.FileDownload, contentDescription = "JSON ઇમ્પોર્ટ")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDeckDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("create_deck_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "નવો ડેક બનાવો")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            statusBanner?.let { msg ->
                item {
                    DarkCard(accentBorder = ext.emerald) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = ext.emerald, modifier = Modifier.weight(1f))
                            IconButton(onClick = { statusBanner = null }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "બંધ કરો", tint = ext.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            item {
                val reviewedToday = state.history.count {
                    val todayStart = System.currentTimeMillis() - 86_400_000L
                    it.reviewedAt >= todayStart
                }
                DarkCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("સ્પેસ્ડ રિપીટિશન (Leitner 5-Box)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "અંતરાલ: ${state.preferences.revisionIntervalsCsv} દિવસ • આજનો ટાર્ગેટ: $reviewedToday/${state.preferences.dailyFlashcardTarget}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.cyan
                            )
                        }
                        CircularProgressRing(
                            progress = (reviewedToday.toFloat() / state.preferences.dailyFlashcardTarget.coerceAtLeast(1)).coerceIn(0f, 1f),
                            centerLabel = "$reviewedToday",
                            subLabel = "આજે",
                            size = 62.dp,
                            ringColor = ext.emerald
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val intervals = state.preferences.parsedRevisionIntervals()
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterPill(
                            label = "બધા બોક્સ (${state.cards.size})",
                            selected = selectedBoxFilter == null && filterMode == "DECKS",
                            onClick = { selectedBoxFilter = null }
                        )
                        (1..5).forEach { boxNum ->
                            val countInBox = state.cards.count { it.leitnerBox == boxNum }
                            val days = intervals.getOrElse(boxNum - 1) { boxNum }
                            FilterPill(
                                label = "Box $boxNum (${days}d): $countInBox",
                                selected = selectedBoxFilter == boxNum,
                                onClick = {
                                    if (selectedBoxFilter == boxNum) {
                                        selectedBoxFilter = null
                                    } else {
                                        selectedBoxFilter = boxNum
                                        if (filterMode == "DECKS") filterMode = "SEARCH"
                                    }
                                },
                                modifier = Modifier.testTag("leitner_box_filter_$boxNum")
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onEnsureCoreSubjectDecks,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ensure_core_subject_decks_btn")
                    ) {
                        Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        val coreSubjectCount = state.subjects.size.takeIf { it > 0 } ?: MicrothemeSeedData.subjects.size
                        Text("$coreSubjectCount UPSC વિષય Leitner ડેક્સ તૈયાર કરો")
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        if (it.isNotBlank() && filterMode == "DECKS") filterMode = "SEARCH"
                    },
                    placeholder = { Text("કાર્ડ્સ શોધો...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterPill("મારા ડેકો (${state.decks.size})", filterMode == "DECKS", { filterMode = "DECKS"; selectedBoxFilter = null })
                    FilterPill("આજના બાકી (${dueCards.size})", filterMode == "DUE", { filterMode = "DUE" })
                    FilterPill("ઇમ્પોર્ટેડ", filterMode == "IMPORTED", { filterMode = "IMPORTED" })
                    FilterPill("તાજેતરના", filterMode == "RECENT", { filterMode = "RECENT" })
                    FilterPill("મુશ્કેલ", filterMode == "DIFFICULT", { filterMode = "DIFFICULT" })
                    FilterPill("ભૂલાયેલા", filterMode == "FORGOTTEN", { filterMode = "FORGOTTEN" })
                    FilterPill("મહત્વપૂર્ણ ★", filterMode == "IMPORTANT", { filterMode = "IMPORTANT" })
                    FilterPill("બધા કાર્ડ્સ (${state.cards.size})", filterMode == "SEARCH", { filterMode = "SEARCH" })
                }
            }

            if (filterMode != "DECKS") {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("બધા વિષય", selectedSubjectFilter == null, { selectedSubjectFilter = null })
                            state.subjects.forEach { s ->
                                FilterPill(s.name, selectedSubjectFilter == s.id, { selectedSubjectFilter = s.id })
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("બધા પ્રકાર", selectedTypeFilter == null, { selectedTypeFilter = null })
                            FlashcardCardType.entries.forEach { t ->
                                FilterPill(t.labelGu, selectedTypeFilter == t.code, { selectedTypeFilter = t.code })
                            }
                        }
                    }
                }
            }

            if (filterMode == "DECKS") {
                if (state.decks.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Style,
                            title = "હજુ કોઈ ફ્લેશકાર્ડ ડેક નથી",
                            subtitle = "વિષય અને માઇક્રોથીમ સાથે 3D લાઇટનર બોક્સ ડેક બનાવો અને બલ્ક ટેક્સ્ટ અથવા JSON થી કાર્ડ્સ ઉમેરો.",
                            actionLabel = "+ નવો ડેક બનાવો",
                            onAction = { showCreateDeckDialog = true }
                        )
                    }
                } else {
                    items(state.decks, key = { it.id }) { deck ->
                        val deckCards = state.cards.filter { card ->
                            card.deckId == deck.id ||
                                card.linkedDeckIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.contains(deck.id)
                        }
                        val deckDue = deckCards.count { it.nextReviewEpochDay <= epochDay }
                        val knownCount = deckCards.count { it.status == "KNOWN" }
                        val masteryPct = if (deckCards.isNotEmpty()) (knownCount * 100) / deckCards.size else 0
                        val boxCounts = (1..5).map { b -> deckCards.count { it.leitnerBox == b } }
                        val accent = DateTimeUtils.parseColorHex(deck.boxColorHex)

                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("deck_card_${deck.id}"),
                            shape = RoundedCornerShape(22.dp),
                            color = accent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(deck.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (deck.description.isNotBlank()) {
                                            Text(deck.description, style = MaterialTheme.typography.labelSmall, color = ext.textMuted, maxLines = 1)
                                        }
                                    }
                                    CircularProgressRing(
                                        progress = masteryPct / 100f,
                                        centerLabel = "$masteryPct%",
                                        size = 52.dp,
                                        strokeWidth = 5.dp,
                                        ringColor = ext.emerald
                                    )
                                }

                                LeitnerBoxCanvas(
                                    boxCounts = boxCounts,
                                    accentColor = accent,
                                    deckTitle = deck.title
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${deckCards.size} કાર્ડ્સ", style = MaterialTheme.typography.labelLarge)
                                        if (deckDue > 0) {
                                            Surface(shape = RoundedCornerShape(50), color = ext.gold) {
                                                Text(
                                                    "$deckDue બાકી",
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.Black,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = { editingDeck = deck }) {
                                            Icon(Icons.Default.Edit, contentDescription = "ડેક સંપાદિત કરો")
                                        }
                                        IconButton(onClick = {
                                            val json = onExportDeck(deck)
                                            clipboard.setText(AnnotatedString(json))
                                            statusBanner = "'${deck.title}' નો JSON ક્લિપબોર્ડમાં કોપી થયો!"
                                        }) {
                                            Icon(Icons.Default.FileUpload, contentDescription = "એક્સપોર્ટ કરો", tint = ext.cyan)
                                        }
                                        IconButton(onClick = { onDeleteDeck(deck) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "ડેક કાઢો", tint = ext.coral)
                                        }
                                    }
                                }

                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    LinkCopyButton(url = cardLink("deck", deck.id))
                                    Button(
                                        onClick = { onOpenDeckStudy(deck.id) },
                                        enabled = deckCards.isNotEmpty(),
                                        modifier = Modifier.weight(1f).testTag("study_deck_${deck.id}")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("અભ્યાસ કરો")
                                    }
                                    OutlinedButton(
                                        onClick = { addingCardsForDeck = deck },
                                        modifier = Modifier.weight(1f).testTag("add_cards_deck_${deck.id}")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("કાર્ડ્સ ઉમેરો")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (filteredCards.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.Search,
                            title = "કોઈ કાર્ડ મળ્યું નથી",
                            subtitle = "આ ફિલ્ટરમાં હાલ કોઈ ફ્લેશકાર્ડ નથી."
                        )
                    }
                } else {
                    items(filteredCards, key = { it.id }) { card ->
                        val typeLabel = FlashcardCardType.fromCode(card.cardType).labelGu
                        val subjLabel = card.subjectId?.let { subjectMap[it]?.gujaratiName }
                        val microLabel = card.microthemeId?.let { microMap[it]?.name }
                        DarkCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "$typeLabel • Box ${card.leitnerBox} • ${card.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.cyan
                                    )
                                    if (!subjLabel.isNullOrBlank() || !microLabel.isNullOrBlank()) {
                                        Text(
                                            listOfNotNull(subjLabel, microLabel).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.gold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(card.frontText, style = MaterialTheme.typography.titleSmall)
                                    Text(card.backText, style = MaterialTheme.typography.bodySmall, color = ext.textMuted, maxLines = 3)
                                }
                                Row {
                                    IconButton(onClick = { linkingCardToDeck = card }) {
                                        Icon(Icons.Default.Link, contentDescription = "બીજા ડેકમાં લિંક કરો", tint = ext.lavenderAccent)
                                    }
                                    IconButton(onClick = { onDeleteCard(card) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "કાર્ડ કાઢો", tint = ext.coral)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    linkingCardToDeck?.let { card ->
        AlertDialog(
            onDismissRequest = { linkingCardToDeck = null },
            containerColor = ext.cardElevated,
            title = { Text("અન્ય ડેકમાં લિંક કરો (ડુપ્લિકેટ વિના)") },
            text = {
                LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.decks.filter { it.id != card.deckId }, key = { it.id }) { d ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = ext.cardSurface,
                            onClick = {
                                onLinkCardToDeck(card, d.id)
                                statusBanner = "કાર્ડ '${d.title}' સાથે લિંક થયું!"
                                linkingCardToDeck = null
                            }
                        ) {
                            Text(d.title, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { linkingCardToDeck = null }) { Text("બંધ કરો") } }
        )
    }

    if (showCreateDeckDialog || editingDeck != null) {
        val initial = editingDeck ?: FlashcardDeckEntity(title = "")
        var title by remember(initial) { mutableStateOf(initial.title) }
        var desc by remember(initial) { mutableStateOf(initial.description) }
        var boxColor by remember(initial) { mutableStateOf(initial.boxColorHex) }
        var cardColor by remember(initial) { mutableStateOf(initial.cardColorHex) }
        var fontSize by remember(initial) { mutableFloatStateOf(initial.fontSizeSp.toFloat()) }
        var selectedSubjectId by remember(initial) { mutableStateOf(initial.subjectId) }
        var selectedMicrothemeId by remember(initial) { mutableStateOf(initial.microthemeId) }
        val subjectMicros = remember(state.microthemes, selectedSubjectId) {
            if (selectedSubjectId == null) emptyList() else state.microthemes.filter { it.subjectId == selectedSubjectId }
        }

        AlertDialog(
            onDismissRequest = {
                showCreateDeckDialog = false
                editingDeck = null
            },
            containerColor = ext.cardElevated,
            title = { Text(if (editingDeck == null) "ડેક બનાવો" else "ડેક કસ્ટમાઇઝ કરો") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("ડેકનું નામ") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("વિગત / ટોપિક") })
                    Text("વિષય લિંક:", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterPill("કોઈ નહીં", selectedSubjectId == null, { selectedSubjectId = null; selectedMicrothemeId = null })
                        state.subjects.forEach { s ->
                            FilterPill(s.name, selectedSubjectId == s.id, { selectedSubjectId = s.id; selectedMicrothemeId = null })
                        }
                    }
                    if (subjectMicros.isNotEmpty()) {
                        Text("માઇક્રોથીમ લિંક (વૈકલ્પિક):", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("બધી", selectedMicrothemeId == null, { selectedMicrothemeId = null })
                            subjectMicros.take(25).forEach { m ->
                                FilterPill(m.name.take(24), selectedMicrothemeId == m.id, { selectedMicrothemeId = m.id })
                            }
                        }
                    }
                    Text("બોક્સ થીમ રંગ:", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        deckColorPalette.forEach { hex ->
                            val c = DateTimeUtils.parseColorHex(hex)
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .clickable { boxColor = hex; cardColor = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (boxColor == hex) Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    Text("ફોન્ટ કદ: ${fontSize.toInt()} sp", style = MaterialTheme.typography.labelMedium)
                    Slider(value = fontSize, onValueChange = { fontSize = it }, valueRange = 14f..24f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveDeck(
                        initial.copy(
                            title = title.trim(),
                            description = desc.trim(),
                            subjectId = selectedSubjectId,
                            microthemeId = selectedMicrothemeId,
                            boxColorHex = boxColor,
                            cardColorHex = cardColor,
                            fontSizeSp = fontSize.toInt()
                        )
                    )
                    showCreateDeckDialog = false
                    editingDeck = null
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDeckDialog = false
                    editingDeck = null
                }) { Text("રદ કરો") }
            }
        )
    }

    addingCardsForDeck?.let { deck ->
        var mode by remember { mutableStateOf("SINGLE") } // SINGLE, PARSER
        var front by remember { mutableStateOf("") }
        var back by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var frontImg by remember { mutableStateOf("") }
        var backImg by remember { mutableStateOf("") }
        var bulkText by remember { mutableStateOf("") }
        var pickingFront by remember { mutableStateOf(true) }
        var cardMicroId by remember(deck) { mutableStateOf(deck.microthemeId) }
        val deckMicros = remember(state.microthemes, deck.subjectId) {
            if (deck.subjectId == null) emptyList() else state.microthemes.filter { it.subjectId == deck.subjectId }
        }

        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
            if (uri != null) {
                if (pickingFront) frontImg = uri.toString() else backImg = uri.toString()
            }
        }

        AlertDialog(
            onDismissRequest = { addingCardsForDeck = null },
            containerColor = ext.cardElevated,
            title = { Text("કાર્ડ્સ ઉમેરો — ${deck.title}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterPill("ઝડપી ઉમેરો", mode == "SINGLE", { mode = "SINGLE" })
                        FilterPill("ટેક્સ્ટ પાર્સર", mode == "PARSER", { mode = "PARSER" })
                    }
                    if (deckMicros.isNotEmpty()) {
                        Text("માઇક્રોથીમ:", style = MaterialTheme.typography.labelMedium)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill("સામાન્ય", cardMicroId == null, { cardMicroId = null })
                            deckMicros.take(25).forEach { m ->
                                FilterPill(m.name.take(22), cardMicroId == m.id, { cardMicroId = m.id })
                            }
                        }
                    }
                    if (mode == "SINGLE") {
                        OutlinedTextField(value = front, onValueChange = { front = it }, label = { Text("આગળ / પ્રશ્ન / શબ્દ") })
                        OutlinedTextField(value = back, onValueChange = { back = it }, label = { Text("પાછળ / જવાબ / વ્યાખ્યા") })
                        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("નોંધ (વૈકલ્પિક)") })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    pickingFront = true
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (frontImg.isEmpty()) "+ આગળ Image" else "આગળ ✓")
                            }
                            OutlinedButton(
                                onClick = {
                                    pickingFront = false
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (backImg.isEmpty()) "+ પાછળ Image" else "પાછળ ✓")
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = bulkText,
                            onValueChange = { bulkText = it },
                            label = { Text("દરેક લાઇનમાં 'પ્રશ્ન :: જવાબ' લખો") },
                            minLines = 5
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (mode == "SINGLE") {
                        onSaveCard(
                            FlashcardEntity(
                                deckId = deck.id,
                                subjectId = deck.subjectId,
                                microthemeId = cardMicroId,
                                frontText = front.trim(),
                                backText = back.trim(),
                                notes = notes.trim(),
                                frontImageUri = frontImg,
                                backImageUri = backImg
                            )
                        )
                    } else {
                        onBulkAddCards(deck.id, deck.subjectId, cardMicroId, bulkText)
                    }
                    addingCardsForDeck = null
                }) { Text("સાચવો") }
            },
            dismissButton = {
                TextButton(onClick = { addingCardsForDeck = null }) { Text("રદ કરો") }
            }
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = ext.cardElevated,
            title = { Text("ડેક JSON ઇમ્પોર્ટ કરો") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("JSON પેસ્ટ કરો") },
                    minLines = 5
                )
            },
            confirmButton = {
                Button(onClick = {
                    val res = onImportDeckJson(jsonInput, null, null)
                    statusBanner = res.fold(
                        onSuccess = { "$it કાર્ડ્સ સફળતાપૂર્વક ઇમ્પોર્ટ થયા!" },
                        onFailure = { "JSON માન્ય નથી: ${it.message}" }
                    )
                    showImportDialog = false
                }) { Text("ઇમ્પોર્ટ") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("રદ કરો") }
            }
        )
    }
}

@Composable
fun FlashcardStudyScreen(
    deckId: Long,
    state: FlashcardsUiState,
    onBack: () -> Unit,
    onReviewCard: (FlashcardEntity, String) -> Unit,
    onToggleImportant: (FlashcardEntity) -> Unit,
    onToggleForgotten: (FlashcardEntity) -> Unit = {},
    onUndo: () -> Unit
) {
    val ext = LocalUpscColors.current
    val context = LocalContext.current
    val deck = state.decks.find { it.id == deckId }
    val allDeckCards = remember(state.cards, deckId) {
        state.cards.filter { card ->
            card.deckId == deckId ||
                card.linkedDeckIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.contains(deckId)
        }
    }

    var shuffled by remember { mutableStateOf(false) }
    var onlyDue by remember { mutableStateOf(false) }
    var boxFilter by remember { mutableStateOf<Int?>(null) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }
    var zoomImagePath by remember { mutableStateOf<String?>(null) }

    val epochDay = remember { DateTimeUtils.currentEpochDay() }
    val studyCards = remember(allDeckCards, shuffled, onlyDue, boxFilter, epochDay) {
        val dueFiltered = if (onlyDue) allDeckCards.filter { it.nextReviewEpochDay <= epochDay } else allDeckCards
        val boxFiltered = if (boxFilter != null) dueFiltered.filter { it.leitnerBox == boxFilter } else dueFiltered
        if (shuffled) boxFiltered.shuffled() else boxFiltered
    }

    // ONE global TTS engine for the whole app (Module 6) — replaces the old
    // private TextToSpeech instance that used to be created here.
    val tts = com.example.ui.components.rememberGlobalTts()

    val currentCard = studyCards.getOrNull(currentIndex.coerceIn(0, (studyCards.size - 1).coerceAtLeast(0)))

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 360),
        label = "card_flip"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UpscTopBar(
                title = deck?.title ?: "ફ્લેશકાર્ડ અભ્યાસ",
                subtitle = if (studyCards.isNotEmpty()) "${currentIndex + 1} / ${studyCards.size}" else "0 કાર્ડ",
                onBack = onBack,
                actions = {
                    if (state.lastUndoCardSnapshot != null) {
                        IconButton(onClick = onUndo) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "પૂર્વવત્ કરો")
                        }
                    }
                    IconButton(onClick = { shuffled = !shuffled; currentIndex = 0; isFlipped = false }) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "શફલ કરો",
                            tint = if (shuffled) MaterialTheme.colorScheme.primary else ext.textMuted
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill("બધા (${allDeckCards.size})", !onlyDue && boxFilter == null, { onlyDue = false; boxFilter = null; currentIndex = 0; isFlipped = false })
                FilterPill("માત્ર બાકી (Due)", onlyDue, { onlyDue = true; currentIndex = 0; isFlipped = false })
                (1..5).forEach { b ->
                    val bCount = allDeckCards.count { it.leitnerBox == b }
                    FilterPill("Box $b ($bCount)", boxFilter == b, {
                        boxFilter = if (boxFilter == b) null else b
                        currentIndex = 0
                        isFlipped = false
                    })
                }
            }

            if (currentCard == null) {
                EmptyStateCard(
                    icon = Icons.Default.Check,
                    title = "આજે બધા કાર્ડ્સ પૂર્ણ થયા!",
                    subtitle = "આ ડેક/બોક્સમાં હાલ કોઈ બાકી કાર્ડ નથી.",
                    actionLabel = "બધા કાર્ડ્સ જુઓ",
                    onAction = { onlyDue = false; boxFilter = null }
                )
            } else {
                val cardAccent = DateTimeUtils.parseColorHex(deck?.cardColorHex ?: "#7438D1")
                val fontSp = (deck?.fontSizeSp ?: 16).sp
                val cardImages = remember(currentCard) {
                    val extra = runCatching {
                        val arr = JSONArray(currentCard.extraImageUrisJson)
                        (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { p -> p.isNotBlank() } }
                    }.getOrDefault(emptyList())
                    val base = if (isFlipped) currentCard.backImageUri else currentCard.frontImageUri
                    (listOf(base) + extra).filter { it.isNotBlank() }.distinct()
                }

                // Flip & Swipe Flashcard Surface
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12 * density
                        }
                        .pointerInput(currentCard.id) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragAccum > 120f && currentIndex > 0) {
                                        currentIndex--
                                        isFlipped = false
                                    } else if (dragAccum < -120f && currentIndex < studyCards.lastIndex) {
                                        currentIndex++
                                        isFlipped = false
                                    }
                                    dragAccum = 0f
                                },
                                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                            )
                        }
                        .clickable { isFlipped = !isFlipped }
                        .testTag("flashcard_flip_surface"),
                    shape = RoundedCornerShape(26.dp),
                    color = cardAccent.copy(alpha = 0.25f),
                    border = BorderStroke(1.5.dp, cardAccent.copy(alpha = 0.7f))
                ) {
                    val showingBack = rotation > 90f
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationY = if (showingBack) 180f else 0f }
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (showingBack) "જવાબ / વ્યાખ્યા (Back)" else "પ્રશ્ન / શબ્દ • Box ${currentCard.leitnerBox}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ext.gold
                                )
                                Text(
                                    text = FlashcardCardType.fromCode(currentCard.cardType).labelGu,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.cyan
                                )
                            }
                            Row {
                                IconButton(onClick = {
                                    val spoken = if (showingBack) currentCard.backText else currentCard.frontText
                                    tts.toggle("flashcard_${currentCard.id}", spoken)
                                }) {
                                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "વાંચો (TTS)", tint = ext.cyan)
                                }
                                IconButton(onClick = { onToggleForgotten(currentCard) }) {
                                    Icon(
                                        if (currentCard.isForgotten) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = "ભૂલાયેલું",
                                        tint = if (currentCard.isForgotten) ext.coral else ext.textMuted
                                    )
                                }
                                IconButton(onClick = { onToggleImportant(currentCard) }) {
                                    Icon(
                                        if (currentCard.isImportant) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "મહત્વપૂર્ણ",
                                        tint = if (currentCard.isImportant) ext.gold else ext.textMuted
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (cardImages.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    cardImages.forEach { imgPath ->
                                        val model: Any = if (imgPath.startsWith("content://")) Uri.parse(imgPath) else File(imgPath)
                                        AsyncImage(
                                            model = model,
                                            contentDescription = "કાર્ડ છબી (ઝૂમ કરો)",
                                            modifier = Modifier
                                                .size(width = if (cardImages.size == 1) 240.dp else 130.dp, height = 130.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .border(1.dp, ext.cardBorder, RoundedCornerShape(14.dp))
                                                .clickable { zoomImagePath = imgPath },
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                            com.example.ui.components.TtsReadableText(
                                contentKey = "flashcard_${currentCard.id}",
                                text = if (showingBack) currentCard.backText else currentCard.frontText,
                                tts = tts,
                                style = androidx.compose.material3.LocalTextStyle.current.copy(
                                    fontSize = fontSp,
                                    lineHeight = (fontSp.value + 7).sp,
                                    textAlign = TextAlign.Center
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (showingBack && currentCard.shortRevisionText.isNotBlank()) {
                                Text(
                                    text = "ઝડપી રિવિઝન: ${currentCard.shortRevisionText}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.lavenderAccent,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (showingBack && currentCard.notes.isNotBlank()) {
                                Text(
                                    text = "નોંધ: ${currentCard.notes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.textMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ફ્લિપ કરવા ટૅપ કરો • સ્વાઇપ કરો", style = MaterialTheme.typography.labelSmall, color = ext.textMuted)
                            Icon(Icons.Default.Flip, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Grading & Navigation Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onReviewCard(currentCard, "DIFFICULT")
                            isFlipped = false
                            if (currentIndex < studyCards.lastIndex) currentIndex++ else currentIndex = 0
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.coral),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("મુશ્કેલ", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onReviewCard(currentCard, "NEED_PRACTICE")
                            isFlipped = false
                            if (currentIndex < studyCards.lastIndex) currentIndex++ else currentIndex = 0
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.gold),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("પ્રેક્ટિસ", color = Color.Black, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onReviewCard(currentCard, "KNOWN")
                            isFlipped = false
                            if (currentIndex < studyCards.lastIndex) currentIndex++ else currentIndex = 0
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.emerald),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("જાણું છું ✓", color = Color.Black, maxLines = 1)
                    }
                }
            }
        }
    }

    zoomImagePath?.let { img ->
        ImageEditorAndPreviewDialog(imagePath = img, onDismiss = { zoomImagePath = null })
    }
}
