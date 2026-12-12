package com.example.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.UpscApplication
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.CurrentAffairsScreen
import com.example.ui.screens.DocumentTranslatorScreen
import com.example.ui.screens.FlashcardStudyScreen
import com.example.ui.screens.FlashcardsImportScreen
import com.example.ui.screens.FlashcardsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LinkedPyqsScreen
import com.example.ui.screens.MainsScreen
import com.example.ui.screens.McqTestScreen
import com.example.ui.screens.MicrothemeDetailScreen
import com.example.ui.screens.MicrothemeListScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.OmrSheetScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.PyqBankScreen
import com.example.ui.screens.PyqDetailScreen
import com.example.ui.screens.PyqHubScreen
import com.example.ui.screens.PyqImportScreen
import com.example.ui.screens.PyqPracticeScreen
import com.example.ui.screens.PyqMicrothemeAnalysisScreen
import com.example.ui.screens.RevisionScheduleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubjectDetailScreen
import com.example.ui.screens.SyllabusScreen
import com.example.ui.screens.AiGeneratorScreen
import com.example.ui.screens.TranslatedDocumentViewerScreen
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.AiGeneratorViewModel
import com.example.ui.viewmodel.FlashcardViewModel
import com.example.ui.viewmodel.HomeAndSyllabusViewModel
import com.example.ui.viewmodel.PlannerAndModulesViewModel
import com.example.ui.viewmodel.PyqAndPracticeViewModel
import com.example.ui.viewmodel.TranslatorViewModel
import com.example.ui.viewmodel.UpscViewModelFactory

private data class BottomTabItem(
    val label: String,
    val icon: ImageVector,
    val route: Any,
    val tag: String
)

private val topLevelTabs = listOf(
    BottomTabItem("મુખ્ય", Icons.Default.Home, HomeRoute, "nav_tab_home"),
    BottomTabItem("અભ્યાસ", Icons.AutoMirrored.Filled.MenuBook, SyllabusRoute, "nav_tab_syllabus"),
    BottomTabItem("પ્રેક્ટિસ", Icons.Default.Quiz, PyqHubRoute, "nav_tab_pyq"),
    BottomTabItem("પ્રગતિ", Icons.Default.Analytics, AnalyticsRoute, "nav_tab_analytics"),
    BottomTabItem("સફર", Icons.Default.Explore, MoreHubRoute, "nav_tab_more")
)

@Composable
fun UpscAppShell(app: UpscApplication) {
    val factory = remember(app) { UpscViewModelFactory(app) }
    val homeVm: HomeAndSyllabusViewModel = viewModel(factory = factory)
    val flashVm: FlashcardViewModel = viewModel(factory = factory)
    val pyqVm: PyqAndPracticeViewModel = viewModel(factory = factory)
    val modulesVm: PlannerAndModulesViewModel = viewModel(factory = factory)
    val translatorVm: TranslatorViewModel = viewModel(factory = factory)
    val aiGenVm: AiGeneratorViewModel = viewModel(factory = factory)

    val homeState by homeVm.uiState.collectAsStateWithLifecycle()
    val flashState by flashVm.uiState.collectAsStateWithLifecycle()
    val pyqState by pyqVm.uiState.collectAsStateWithLifecycle()
    val modulesState by modulesVm.uiState.collectAsStateWithLifecycle()
    val translatorState by translatorVm.uiState.collectAsStateWithLifecycle()
    val aiGenState by aiGenVm.uiState.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val ext = LocalUpscColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(pyqState.statusMessage) {
        val msg = pyqState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            pyqVm.clearStatus()
        }
    }

    LaunchedEffect(modulesState.statusMessage) {
        val msg = modulesState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            modulesVm.clearStatus()
        }
    }

    LaunchedEffect(flashState.statusMessage) {
        val msg = flashState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            flashVm.clearStatus()
        }
    }

    LaunchedEffect(translatorState.statusMessage) {
        val msg = translatorState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            translatorVm.clearStatus()
        }
    }

    LaunchedEffect(aiGenState.statusMessage) {
        val msg = aiGenState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            aiGenVm.clearStatus()
        }
    }

    val showTopLevelNav = currentDest?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<SyllabusRoute>() ||
            dest.hasRoute<PyqHubRoute>() ||
            dest.hasRoute<AnalyticsRoute>() ||
            dest.hasRoute<MoreHubRoute>()
    } ?: true

    val navigateTopTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateByKey: (String) -> Unit = { key ->
        when (key) {
            "home" -> navigateTopTab(HomeRoute)
            "syllabus" -> navigateTopTab(SyllabusRoute)
            "pyq_hub" -> navigateTopTab(PyqHubRoute)
            "analytics" -> navigateTopTab(AnalyticsRoute)
            "more" -> navigateTopTab(MoreHubRoute)
            "microthemes" -> navController.navigate(MicrothemeListRoute(-1L))
            "flashcards" -> navController.navigate(FlashcardsRoute)
            "flashcards_import" -> navController.navigate(FlashcardsImportRoute)
            "pyq_bank" -> navController.navigate(PyqBankRoute)
            "pyq_practice" -> navController.navigate(PyqPracticeRoute())
            "pyq_import" -> navController.navigate(PyqImportRoute)
            "linked_pyq" -> navController.navigate(LinkedPyqsRoute)
            "mcq_test" -> navController.navigate(McqTestRoute)
            "omr_sheet" -> navController.navigate(OmrSheetRoute())
            "planner" -> navController.navigate(PlannerRoute)
            "revisions" -> navController.navigate(RevisionScheduleRoute)
            "mains" -> navController.navigate(MainsRoute)
            "current_affairs" -> navController.navigate(CurrentAffairsRoute)
            "library" -> navController.navigate(LibraryRoute)
            "settings" -> navController.navigate(SettingsRoute)
            "translator" -> navController.navigate(DocumentTranslatorRoute)
            "ai_generator" -> navController.navigate(AiGeneratorRoute)
            else -> navController.navigate(MoreHubRoute)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ext.cardElevated,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        containerColor = ext.cardSurface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = isTabSelected(currentDest, tab.route)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = androidx.compose.ui.graphics.Color.White,
                                    selectedTextColor = androidx.compose.ui.graphics.Color.White,
                                    indicatorColor = ext.primaryPurple,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = ext.lavenderAccent
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = ext.cardSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = isTabSelected(currentDest, tab.route)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = androidx.compose.ui.graphics.Color.White,
                                    selectedTextColor = androidx.compose.ui.graphics.Color.White,
                                    indicatorColor = ext.primaryPurple,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = ext.lavenderAccent
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        UpscNavGraph(
                            navController = navController,
                            homeVm = homeVm,
                            flashVm = flashVm,
                            pyqVm = pyqVm,
                            modulesVm = modulesVm,
                            translatorVm = translatorVm,
                            aiGenVm = aiGenVm,
                            homeState = homeState,
                            flashState = flashState,
                            pyqState = pyqState,
                            modulesState = modulesState,
                            translatorState = translatorState,
                            aiGenState = aiGenState,
                            onNavigateKey = navigateByKey
                        )
                    }
                }
            }
        }
    }
}

private fun isTabSelected(
    dest: androidx.navigation.NavDestination?,
    route: Any
): Boolean {
    if (dest == null) return false
    return when (route) {
        is HomeRoute -> dest.hasRoute<HomeRoute>()
        is SyllabusRoute -> dest.hasRoute<SyllabusRoute>()
        is PyqHubRoute -> dest.hasRoute<PyqHubRoute>()
        is AnalyticsRoute -> dest.hasRoute<AnalyticsRoute>()
        is MoreHubRoute -> dest.hasRoute<MoreHubRoute>()
        else -> false
    }
}

@Composable
private fun UpscNavGraph(
    navController: NavHostController,
    homeVm: HomeAndSyllabusViewModel,
    flashVm: FlashcardViewModel,
    pyqVm: PyqAndPracticeViewModel,
    modulesVm: PlannerAndModulesViewModel,
    translatorVm: TranslatorViewModel,
    aiGenVm: AiGeneratorViewModel,
    homeState: com.example.ui.viewmodel.HomeSyllabusUiState,
    flashState: com.example.ui.viewmodel.FlashcardsUiState,
    pyqState: com.example.ui.viewmodel.PyqModuleUiState,
    modulesState: com.example.ui.viewmodel.ModulesUiState,
    translatorState: com.example.ui.viewmodel.TranslatorUiState,
    aiGenState: com.example.ui.viewmodel.AiGeneratorUiState,
    onNavigateKey: (String) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute
    ) {
        composable<HomeRoute> {
            HomeDashboardScreen(
                state = homeState,
                onNavigateRoute = onNavigateKey,
                onUpdateUserName = homeVm::updateUserName,
                onNextQuote = homeVm::nextQuote,
                onSaveExam = homeVm::saveTargetExam,
                onDeleteExam = homeVm::deleteTargetExam,
                onToggleTask = homeVm::toggleTaskCompleted,
                onAddQuickTask = homeVm::addQuickTask,
                onLogStudyTime = homeVm::logStudySession,
                onMoveTile = homeVm::moveDashboardTile,
                onRenameTile = homeVm::renameDashboardTile,
                onDeleteOrHideTile = homeVm::deleteOrHideDashboardTile,
                onAddCustomTile = homeVm::addCustomDashboardTile,
                onRestoreTiles = homeVm::restoreAllDefaultTiles
            )
        }

        composable<SyllabusRoute> {
            SyllabusScreen(
                state = homeState,
                onOpenSubject = { subjId -> navController.navigate(SubjectDetailRoute(subjId)) },
                onOpenAllMicrothemes = { navController.navigate(MicrothemeListRoute(-1L)) },
                onSaveTopic = homeVm::saveTopic
            )
        }

        composable<SubjectDetailRoute> { entry ->
            val args = entry.toRoute<SubjectDetailRoute>()
            SubjectDetailScreen(
                subjectId = args.subjectId,
                state = homeState,
                onBack = { navController.popBackStack() },
                onOpenMicrotheme = { mId -> navController.navigate(MicrothemeDetailRoute(mId)) },
                onOpenMicrothemesForSubject = { sId -> navController.navigate(MicrothemeListRoute(sId)) },
                onPracticeSubject = { sId -> navController.navigate(PyqPracticeRoute(subjectId = sId)) },
                onSaveTopic = homeVm::saveTopic,
                onDeleteTopic = homeVm::deleteTopic,
                onSaveSubtopic = homeVm::saveSubtopic,
                onDeleteSubtopic = homeVm::deleteSubtopic
            )
        }

        composable<MicrothemeListRoute> { entry ->
            val args = entry.toRoute<MicrothemeListRoute>()
            MicrothemeListScreen(
                initialSubjectId = args.subjectId,
                state = homeState,
                onBack = { navController.popBackStack() },
                onOpenMicrotheme = { mId -> navController.navigate(MicrothemeDetailRoute(mId)) },
                onPracticeMicrotheme = { mId ->
                    val sId = homeState.microthemes.find { it.id == mId }?.subjectId ?: -1L
                    navController.navigate(PyqPracticeRoute(subjectId = sId, microthemeId = mId))
                },
                onToggleBookmark = homeVm::updateMicrotheme,
                onAddCustomMicrotheme = homeVm::addCustomMicrotheme
            )
        }

        composable<MicrothemeDetailRoute> { entry ->
            val args = entry.toRoute<MicrothemeDetailRoute>()
            MicrothemeDetailScreen(
                microthemeId = args.microthemeId,
                state = homeState,
                onBack = { navController.popBackStack() },
                onPracticeMicrotheme = { mId ->
                    val sId = homeState.microthemes.find { it.id == mId }?.subjectId ?: -1L
                    navController.navigate(PyqPracticeRoute(subjectId = sId, microthemeId = mId))
                },
                onOpenPyqDetail = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onUpdateMicrotheme = homeVm::updateMicrotheme,
                onLinkPyq = homeVm::linkPyqToMicrotheme,
                onUnlinkPyq = homeVm::unlinkPyqFromMicrotheme
            )
        }

        composable<FlashcardsRoute> {
            FlashcardsScreen(
                state = flashState,
                onBack = { navController.popBackStack() },
                onOpenDeckStudy = { dId -> navController.navigate(FlashcardStudyRoute(dId)) },
                onOpenSmartImport = { navController.navigate(FlashcardsImportRoute) },
                onOpenAiGenerator = { navController.navigate(AiGeneratorRoute) },
                onSaveDeck = flashVm::saveDeck,
                onDeleteDeck = flashVm::deleteDeck,
                onSaveCard = flashVm::saveCard,
                onDeleteCard = flashVm::deleteCard,
                onLinkCardToDeck = flashVm::linkCardToDeck,
                onBulkAddCards = flashVm::parseAndInsertBulkCards,
                onExportDeck = flashVm::exportDeckJson,
                onImportDeckJson = flashVm::importDeckJson
            )
        }

        composable<FlashcardsImportRoute> {
            FlashcardsImportScreen(
                state = flashState,
                onBack = { navController.popBackStack() },
                onAddSourceUris = flashVm::addSourceUris,
                onAddCameraCapture = flashVm::addCameraCapture,
                onRemoveSource = flashVm::removeStagedSource,
                onUpdateConfig = flashVm::updateImportConfig,
                onToggleCardType = flashVm::toggleCardType,
                onSelectAllCardTypes = flashVm::selectAllCardTypes,
                onStartImport = flashVm::startUnifiedFlashcardImport,
                onPauseImport = flashVm::pauseUnifiedImport,
                onResumeImport = flashVm::resumeUnifiedImport,
                onCancelImport = flashVm::cancelUnifiedImport,
                onDiscardRecoverable = flashVm::discardRecoverableJob,
                onUpdateDraft = flashVm::updateDraft,
                onRemoveDraft = flashVm::removeDraft,
                onRecheckDraft = flashVm::recheckDraftWithMode,
                onChangeDraftLanguage = flashVm::changeDraftLanguage,
                onAddAttachmentImages = flashVm::addAttachmentImagesToDraft,
                onAddAttachmentCamera = flashVm::addCameraImageToDraft,
                onSaveCards = flashVm::approveAndSaveUnifiedCards,
                onDiscardDrafts = flashVm::discardUnifiedDrafts
            )
        }

        composable<FlashcardStudyRoute> { entry ->
            val args = entry.toRoute<FlashcardStudyRoute>()
            FlashcardStudyScreen(
                deckId = args.deckId,
                state = flashState,
                onBack = { navController.popBackStack() },
                onReviewCard = flashVm::reviewCard,
                onToggleImportant = flashVm::toggleImportant,
                onToggleForgotten = flashVm::toggleForgotten,
                onUndo = flashVm::undoLastReview
            )
        }

        composable<PyqHubRoute> {
            PyqHubScreen(
                state = pyqState,
                onOpenPyqBank = { navController.navigate(PyqBankRoute) },
                onOpenPracticeMode = { tab -> navController.navigate(PyqPracticeRoute(practiceTab = tab)) },
                onOpenPdfImport = { navController.navigate(PyqImportRoute) },
                onOpenLinkedPyqs = { navController.navigate(LinkedPyqsRoute) },
                onOpenMcqTest = { navController.navigate(McqTestRoute) },
                onOpenOmrSheet = { navController.navigate(OmrSheetRoute()) },
                onOpenMicrothemeAnalysis = { navController.navigate(PyqMicrothemeAnalysisRoute) }
            )
        }

        composable<PyqBankRoute> {
            PyqBankScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenQuestionDetail = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onStartFilteredPractice = { sId, mId, yr, mode ->
                    navController.navigate(PyqPracticeRoute(sId, mId, yr, mode))
                },
                onToggleBookmark = pyqVm::updateQuestion
            )
        }

        composable<PyqDetailRoute> { entry ->
            val args = entry.toRoute<PyqDetailRoute>()
            PyqDetailScreen(
                questionId = args.questionId,
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenQuestion = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onUpdateQuestion = pyqVm::updateQuestion,
                onLinkMicrotheme = pyqVm::linkQuestionToMicrotheme,
                onUnlinkMicrotheme = pyqVm::unlinkQuestionFromMicrotheme,
                onMoveToMicrotheme = pyqVm::moveQuestionToMicrotheme,
                onCreatePyqLink = pyqVm::createPyqLink
            )
        }

        composable<PyqPracticeRoute> { entry ->
            val args = entry.toRoute<PyqPracticeRoute>()
            PyqPracticeScreen(
                initialSubjectId = args.subjectId,
                initialMicrothemeId = args.microthemeId,
                initialYear = args.year,
                initialFilterMode = args.filterMode,
                initialPracticeTab = args.practiceTab,
                state = pyqState,
                onBack = { navController.popBackStack() },
                onSubmitSession = { title, mode, sId, mId, yr, qs, sel, marked, dur, start ->
                    pyqVm.submitPracticeSession(title, mode, sId, mId, yr, qs, sel, marked, dur, start) {}
                },
                onExportResultPdf = pyqVm::exportPracticeResultPdf,
                onExportResultImage = pyqVm::exportPracticeResultImage
            )
        }

        composable<PyqImportRoute> {
            PyqImportScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onAddSourceUris = pyqVm::addSourceUris,
                onAddCameraCapture = pyqVm::addCameraCapture,
                onRemoveSource = pyqVm::removeStagedSource,
                onUpdateConfig = pyqVm::updateImportConfig,
                onStartImport = pyqVm::startUnifiedPyqImport,
                onPauseImport = pyqVm::pauseUnifiedImport,
                onResumeImport = pyqVm::resumeUnifiedImport,
                onCancelImport = pyqVm::cancelUnifiedImport,
                onDiscardRecoverable = pyqVm::discardRecoverableJob,
                onUpdateDraft = pyqVm::updateUnifiedDraft,
                onRemoveDraft = pyqVm::removeUnifiedDraft,
                onRecheckDraft = pyqVm::recheckDraftWithMode,
                onChangeDraftLanguage = pyqVm::changeDraftLanguage,
                onAddAttachmentImages = pyqVm::addAttachmentImagesToDraft,
                onAddAttachmentCamera = pyqVm::addCameraImageToDraft,
                onApproveAndSave = pyqVm::approveAndSaveUnifiedPyqs,
                onDiscardDrafts = pyqVm::discardUnifiedDrafts
            )
        }

        composable<LinkedPyqsRoute> {
            LinkedPyqsScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenQuestion = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onCreateLink = pyqVm::createPyqLink,
                onUpdateLink = pyqVm::updatePyqLink,
                onDeleteLink = pyqVm::deletePyqLink
            )
        }

        composable<McqTestRoute> {
            McqTestScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onSubmitTest = { title, sId, mId, qs, sel, marked, dur, start ->
                    pyqVm.submitPracticeSession(title, "MCQ_TEST", sId, mId, null, qs, sel, marked, dur, start) {}
                }
            )
        }

        composable<OmrSheetRoute> { entry ->
            val args = entry.toRoute<OmrSheetRoute>()
            OmrSheetScreen(
                state = pyqState,
                initialSheetId = args.sheetId,
                onBack = { navController.popBackStack() },
                onSaveOmrSheet = pyqVm::saveOmrSheet,
                onDeleteOmrSheet = pyqVm::deleteOmrSheet
            )
        }

        composable<PlannerRoute> {
            PlannerScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onCheckOverlap = modulesVm::checkOverlap,
                onSaveTask = modulesVm::saveTask,
                onToggleTask = modulesVm::toggleTaskCompleted,
                onDeleteTask = modulesVm::deleteTask
            )
        }

        composable<RevisionScheduleRoute> {
            RevisionScheduleScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onToggleTask = modulesVm::toggleTaskCompleted,
                onReschedule = modulesVm::rescheduleRevision,
                onDeleteTask = modulesVm::deleteTask
            )
        }

        composable<MainsRoute> {
            MainsScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveAnswer = modulesVm::saveMainsAnswer,
                onDeleteAnswer = modulesVm::deleteMainsAnswer
            )
        }

        composable<CurrentAffairsRoute> {
            CurrentAffairsScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveItem = modulesVm::saveCurrentAffair,
                onDeleteItem = modulesVm::deleteCurrentAffair
            )
        }

        composable<LibraryRoute> {
            LibraryScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveFolder = modulesVm::saveFolder,
                onDeleteFolder = modulesVm::deleteFolder,
                onSaveFile = modulesVm::saveFile,
                onDeleteFile = modulesVm::deleteFile
            )
        }

        composable<AnalyticsRoute> {
            AnalyticsScreen(
                state = modulesState,
                onOpenMicrothemeAnalysis = { navController.navigate(PyqMicrothemeAnalysisRoute) }
            )
        }

        composable<PyqMicrothemeAnalysisRoute> {
            PyqMicrothemeAnalysisScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenPracticeForMicrotheme = { microId: Long ->
                    navController.navigate(PyqPracticeRoute(microthemeId = microId))
                }
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onUpdateLanguage = modulesVm::updateLanguage,
                onUpdateTheme = modulesVm::updateDarkTheme,
                onUpdateFontScale = modulesVm::updateFontScale,
                onUpdateTargets = modulesVm::updateTargets,
                onUpdateIntervals = modulesVm::updateRevisionIntervals,
                onUpdateNotifications = modulesVm::updateNotifications,
                onUpdateDashboardVisibility = modulesVm::updateDashboardVisibility,
                onUpdateFatal5 = modulesVm::updateFatal5Criteria,
                onExportJsonString = modulesVm::exportBackupJson,
                onSaveBackupToUri = modulesVm::exportBackupToUri,
                onRestoreFromUri = modulesVm::restoreFromUri,
                onRestoreFromJson = modulesVm::restoreFromJsonString,
                onResetDaily = modulesVm::resetDailyProgress,
                onResetPlans = modulesVm::resetStudyPlans,
                onFactoryReset = modulesVm::factoryReset
            )
        }

        composable<MoreHubRoute> {
            MoreHubScreen(onNavigateRoute = onNavigateKey)
        }

        composable<DocumentTranslatorRoute> {
            DocumentTranslatorScreen(
                state = translatorState,
                onBack = { navController.popBackStack() },
                onOpenDocumentViewer = { docId -> navController.navigate(TranslatedDocViewerRoute(docId)) },
                onAddSourceUris = translatorVm::addSourceUris,
                onAddCameraCapture = translatorVm::addCameraCapture,
                onRemoveStagedSource = translatorVm::removeStagedSource,
                onUpdateConfig = translatorVm::updateConfig,
                onRequestStartTranslation = translatorVm::requestStartTranslation,
                onConfirmAiConsent = translatorVm::confirmAiConsentAndStart,
                onDismissConsentDialog = translatorVm::dismissConsentDialog,
                onPauseTranslation = translatorVm::pauseTranslation,
                onResumeTranslation = translatorVm::resumeTranslation,
                onRetryFailedPages = translatorVm::retryFailedPages,
                onCancelTranslation = translatorVm::cancelTranslation,
                onDiscardRecoverable = translatorVm::discardRecoverableJob,
                onRenameDocument = translatorVm::renameDocument,
                onMoveDocument = translatorVm::moveDocumentToFolder,
                onToggleBookmark = translatorVm::toggleBookmarkDocument,
                onDeleteDocumentWithMode = translatorVm::deleteDocumentWithMode,
                onUpsertDictionaryEntry = translatorVm::upsertDictionaryEntry,
                onDeleteDictionaryEntry = translatorVm::deleteDictionaryEntry
            )
        }

        composable<TranslatedDocViewerRoute> { entry ->
            val args = entry.toRoute<TranslatedDocViewerRoute>()
            TranslatedDocumentViewerScreen(
                documentId = args.documentId,
                state = translatorState,
                onBack = { navController.popBackStack() },
                onToggleBookmark = translatorVm::toggleBookmarkDocument,
                onUpdatePageTranslation = translatorVm::updatePageTranslation,
                onUpdatePageBlock = translatorVm::updatePageBlock,
                onRetranslateBlock = translatorVm::retranslateSingleBlock,
                onUpdatePageNote = translatorVm::updatePageNote,
                onAcceptPageVerified = translatorVm::acceptPageAsVerified,
                onSwapTechnicalTerm = translatorVm::swapTechnicalTermOnPage,
                onSendToFlashcard = translatorVm::sendToFlashcard,
                onSendToPyq = translatorVm::sendToPyq,
                onRegenerateExports = translatorVm::regenerateExportsForDoc,
                onBuildShareIntent = translatorVm::buildShareFileIntent
            )
        }

        composable<AiGeneratorRoute> {
            AiGeneratorScreen(
                state = aiGenState,
                onBack = { navController.popBackStack() },
                onAddSourceUris = aiGenVm::addSourceUris,
                onAddCameraCapture = aiGenVm::addCameraCapture,
                onRemoveStagedSource = aiGenVm::removeStagedSource,
                onClearSources = aiGenVm::clearSources,
                onUpdateConfig = aiGenVm::updateConfig,
                onStartGeneration = { aiGenVm.startGeneration() },
                onPauseGeneration = aiGenVm::pauseGeneration,
                onResumeGeneration = aiGenVm::resumeGeneration,
                onRetryFailed = aiGenVm::retryFailedUnits,
                onCancelGeneration = aiGenVm::cancelGeneration,
                onDiscardRecoverable = aiGenVm::discardRecoverableJob,
                onUpdateDraft = aiGenVm::updateDraft,
                onDeleteDraft = aiGenVm::deleteDraft,
                onToggleBookmark = aiGenVm::toggleBookmarkDraft,
                onToggleSelect = aiGenVm::toggleSelectDraft,
                onSelectAll = aiGenVm::selectAllDrafts,
                onRegenerateSingle = aiGenVm::regenerateSingleDraft,
                onRegenerateAll = aiGenVm::regenerateAll,
                onSaveToFlashcards = aiGenVm::saveSelectedToFlashcards,
                onSaveToMcqBank = aiGenVm::saveSelectedToMcqBank,
                onOpenFlashcards = { navController.navigate(FlashcardsRoute) },
                onOpenMcqBank = { navController.navigate(PyqBankRoute) }
            )
        }
    }
}
