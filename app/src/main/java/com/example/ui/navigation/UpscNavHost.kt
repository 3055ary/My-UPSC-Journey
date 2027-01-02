package com.example.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTask
import com.example.data.background.BackgroundTaskManager
import com.example.data.studyplan.StudyPlanBoxStore
import com.example.data.firebase.CloudAuthGateCard
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.createCredentialManagerOrNull
import com.example.data.firebase.currentFirebaseUserOrNull
import com.example.data.firebase.firebaseAuthOrNull
import com.example.data.firebase.signOutUser
import com.example.data.mains.DEFAULT_DAILY_AI_LIMIT
import com.example.data.mains.MainsPyqRecord
import com.example.data.mains.mainsBankRecords
import com.example.data.db.isMainsSyllabusId
import com.example.ui.components.parseCardLink
import com.example.ui.components.parseScreenLink
import com.example.ui.components.AppStartupScreen
import com.example.ui.components.UpscTopBar
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.CatalogManagerScreen
import com.example.ui.screens.CurrentAffairsScreen
import com.example.ui.screens.DocumentTranslatorScreen
import com.example.ui.screens.FlashcardStudyScreen
import com.example.ui.screens.FlashcardsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.CapsulesScreen
import com.example.ui.screens.FocusTimerScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LinkedPyqsScreen
import com.example.ui.screens.MainsEvaluatorScreen
import com.example.ui.screens.MainsHistoryScreen
import com.example.ui.screens.MainsMockTestScreen
import com.example.ui.screens.MainsPyqScreen
import com.example.ui.screens.MainsResultScreen
import com.example.ui.screens.MainsScreen
import com.example.ui.screens.MistakeNotebookScreen
import com.example.ui.screens.PreviousPapersScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SubjectWiseQuizzesScreen
import com.example.ui.screens.MicrothemeDetailScreen
import com.example.ui.screens.MicrothemeListScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.OmrSheetScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.PyqBankScreen
import com.example.ui.screens.PyqDetailScreen
import com.example.ui.screens.PyqHubScreen
import com.example.ui.screens.PyqImportScreen
import com.example.ui.screens.PyqMicrothemeAnalysisScreen
import com.example.ui.screens.McqTestScreen
import com.example.ui.screens.PyqPracticeScreen
import com.example.ui.screens.RevisionScheduleScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartNotesScreen
import com.example.ui.screens.SubjectDetailScreen
import com.example.ui.screens.SubjectTopicsScreen
import com.example.ui.screens.SyllabusScreen
import com.example.ui.screens.SyllabusScopeUi
import com.example.ui.screens.TaskBoardScreen
import com.example.ui.screens.StudyPlanningScreen
import com.example.ui.theme.LocalUpscColors
import com.example.ui.viewmodel.DocumentTranslatorViewModel
import com.example.ui.viewmodel.FlashcardViewModel
import com.example.ui.viewmodel.HomeAndSyllabusViewModel
import com.example.ui.viewmodel.MainsCloudUiState
import com.example.ui.viewmodel.MainsCloudViewModel
import com.example.ui.viewmodel.MainsEvaluatorViewModel
import com.example.ui.viewmodel.NotebookEvent
import com.example.ui.viewmodel.NotebookViewModel
import com.example.ui.viewmodel.PlannerAndModulesViewModel
import com.example.ui.viewmodel.PyqAndPracticeViewModel
import com.example.ui.viewmodel.StudyPlanViewModel
import com.example.ui.viewmodel.TaskBoardViewModel
import com.example.ui.viewmodel.UpscViewModelFactory
import com.example.ui.screens.notebook.NotebookDetailScreen
import com.example.ui.screens.notebook.NotebookHubScreen
import com.example.ui.screens.notebook.NotebookPageViewScreen
import com.example.ui.screens.notebook.NotebookSearchScreen
import com.example.ui.screens.notebook.NotebookSettingsScreen
import android.content.Intent
import androidx.core.content.FileProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Stagger used to subscribe the non-visible UI states after the first frame is up. */
private const val WARM_UP_STAGE_1_DELAY_MS = 350L
private const val WARM_UP_STAGE_2_DELAY_MS = 500L
private const val WARM_UP_STAGE_3_DELAY_MS = 600L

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
    // First-launch gate: while the catalog + paper banks are still seeding,
    // show visible progress instead of a slow, silent load (skips all VM
    // construction until ready; AppStartupScreen flips itself open via
    // onTimeout if anything hangs).
    val startupStatus by app.startupStatus.collectAsStateWithLifecycle()
    if (!startupStatus.ready) {
        AppStartupScreen(
            status = startupStatus,
            onTimeout = { app.markStartupReady() },
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val factory = remember(app) { UpscViewModelFactory(app) }
    val homeVm: HomeAndSyllabusViewModel = viewModel(factory = factory)
    val flashVm: FlashcardViewModel = viewModel(factory = factory)
    val pyqVm: PyqAndPracticeViewModel = viewModel(factory = factory)
    val modulesVm: PlannerAndModulesViewModel = viewModel(factory = factory)
    val translatorVm: DocumentTranslatorViewModel = viewModel(
        key = "doc_translator_vm",
        factory = viewModelFactory {
            initializer {
                DocumentTranslatorViewModel(
                    app = app,
                    repository = app.repository
                )
            }
        }
    )
    val evalVm: MainsEvaluatorViewModel = viewModel(
        key = "mains_direct_evaluator",
        factory = viewModelFactory {
            initializer {
                MainsEvaluatorViewModel(
                    app = app,
                    repository = app.repository,
                    firestoreRepoProvider = { app.mainsFirestoreRepository },
                    aiService = app.mainsAiService
                )
            }
        }
    )
    val taskBoardVm: TaskBoardViewModel = viewModel(
        key = "task_board_vm",
        factory = viewModelFactory {
            initializer { TaskBoardViewModel(app.repository) }
        }
    )
    val studyPlanVm: StudyPlanViewModel = viewModel(
        key = "study_plan_vm",
        factory = viewModelFactory {
            initializer {
                StudyPlanViewModel(
                    store = StudyPlanBoxStore(
                        java.io.File(app.filesDir, "study_plan_boxes.json")
                    ),
                    repository = app.repository
                )
            }
        }
    )

    // --- Cold-start sequencing -------------------------------------------------
    // Each of these states combines ~10 full-table Room flows (the question bank alone
    // is up to a few thousand rows *per* collector). Subscribing all of them in the same
    // frame as the first paint is what made the app look like it was still loading after
    // launch, and it produced a jank spike right when the user first touched the screen.
    // Only the start destination's state is subscribed immediately; the others join in a
    // short stagger so the home screen paints first and the rest is warm by the time the
    // user navigates. Raising a stage never unsubscribes anything (WhileSubscribed keeps
    // the states warm afterwards).
    var warmUpStage by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        delay(WARM_UP_STAGE_1_DELAY_MS)
        warmUpStage = 1
        delay(WARM_UP_STAGE_2_DELAY_MS)
        warmUpStage = 2
        delay(WARM_UP_STAGE_3_DELAY_MS)
        warmUpStage = 3
    }

    val homeState by homeVm.uiState.collectAsStateWithLifecycle()
    val flashState by if (warmUpStage >= 1) {
        flashVm.uiState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.FlashcardsUiState()) }
    }
    val pyqState by if (warmUpStage >= 2) {
        pyqVm.uiState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.PyqModuleUiState()) }
    }
    val modulesState by if (warmUpStage >= 3) {
        modulesVm.uiState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.ModulesUiState()) }
    }
    val modulesDriveSyncInProgress by modulesVm.driveSyncInProgress.collectAsStateWithLifecycle()
    val translatorState by if (warmUpStage >= 2) {
        translatorVm.uiState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.DocumentTranslatorUiState()) }
    }
    val evalState by if (warmUpStage >= 2) {
        evalVm.uiState.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.MainsEvaluatorUiState()) }
    }
    val taskBoardState by if (warmUpStage >= 3) {
        taskBoardVm.state.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.TaskBoardUiState()) }
    }
    val studyPlanState by if (warmUpStage >= 2) {
        studyPlanVm.state.collectAsStateWithLifecycle()
    } else {
        remember { mutableStateOf(com.example.ui.viewmodel.StudyPlanUiState()) }
    }
    val activeBackgroundTasks by app.backgroundTaskManager.activeTasks.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    // Creating the Credential Manager client binds Play services; doing that inside
    // composition stalls the very first frame on some devices. It is created once, off the
    // main thread, and the auto-sign-in runs as soon as it exists.
    var credentialManager by remember { mutableStateOf<androidx.credentials.CredentialManager?>(null) }
    var currentUser by remember {
        mutableStateOf<FirebaseUser?>(currentFirebaseUserOrNull())
    }

    val cloudVm: MainsCloudViewModel? = currentUser?.let { user ->
        viewModel(
            key = "mains_cloud_${user.uid}",
            factory = viewModelFactory {
                initializer {
                    MainsCloudViewModel(
                        app = app,
                        currentUserId = user.uid,
                        firestoreRepo = app.mainsFirestoreRepository,
                        aiService = app.mainsAiService
                    )
                }
            }
        )
    }
    val cloudState = cloudVm?.uiState?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(currentUser?.uid) {
        evalVm.refreshAuthState()
    }

    DisposableEffect(Unit) {
        val auth = firebaseAuthOrNull()
        if (auth != null) {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                currentUser = firebaseAuth.currentUser
            }
            auth.addAuthStateListener(listener)
            onDispose { auth.removeAuthStateListener(listener) }
        } else {
            onDispose {}
        }
    }

    LaunchedEffect(Unit) {
        val manager = withContext(Dispatchers.IO) { createCredentialManagerOrNull(context) }
            ?: return@LaunchedEffect
        credentialManager = manager
        attemptAutoSignIn(
            context = context,
            credentialManager = manager,
            onAuthSuccess = { currentUser = currentFirebaseUserOrNull() },
            onUnauthenticated = {},
            scope = scope
        )
    }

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

    LaunchedEffect(translatorState.statusMessage, translatorState.errorMessage) {
        val msg = translatorState.errorMessage ?: translatorState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            translatorVm.clearMessages()
        }
    }

    LaunchedEffect(evalState.statusMessage, evalState.errorMessage) {
        val msg = evalState.errorMessage ?: evalState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            evalVm.clearMessages()
        }
    }

    LaunchedEffect(cloudState?.statusMessage, cloudState?.errorMessage) {
        val msg = cloudState?.errorMessage ?: cloudState?.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            cloudVm?.clearMessages()
        }
    }

    val currentRouteKey = remember(currentDest) { resolveRouteKey(currentDest) }
    val bannerTask = remember(activeBackgroundTasks, currentRouteKey) {
        BackgroundTaskManager.resolvePrimaryVisibleBannerTask(activeBackgroundTasks, currentRouteKey)
    }
    val atRootDestination = remember(backStackEntry) { navController.previousBackStackEntry == null }

    BackHandler(enabled = activeBackgroundTasks.isNotEmpty() && atRootDestination && activity != null) {
        Toast.makeText(
            context,
            "બેકગ્રાઉન્ડમાં કાર્ય ચાલુ છે — પૂર્ણ થતા નોટિફિકેશન મળશે.",
            Toast.LENGTH_SHORT
        ).show()
        activity?.moveTaskToBack(true)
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

    val navigateByKey: (String) -> Unit = navKey@{ key ->
        // In-app card link (🔗 from a card, or a shortcut tile made from one): open that card.
        // In-app screen link from a feature card (🔗): resolve to the same route key.
        val resolvedKey = parseScreenLink(key) ?: key
        val card = parseCardLink(resolvedKey)
        if (card != null) {
            when (card.kind) {
                "pyq" -> navController.navigate(PyqDetailRoute(card.id))
                "microtheme" -> navController.navigate(MicrothemeDetailRoute(card.id))
                "subject" -> navController.navigate(SubjectTopicsRoute(card.id))
                "deck" -> navController.navigate(FlashcardStudyRoute(card.id))
            }
            return@navKey
        }
        when (resolvedKey) {
            "home" -> navigateTopTab(HomeRoute)
            "syllabus" -> navigateTopTab(SyllabusRoute)
            "pyq_hub" -> navigateTopTab(PyqHubRoute)
            "analytics" -> navigateTopTab(AnalyticsRoute)
            "more" -> navigateTopTab(MoreHubRoute)
            "microthemes" -> navController.navigate(MicrothemeListRoute(-1L))
            "flashcards" -> navController.navigate(FlashcardsRoute)
            "pyq_bank" -> navController.navigate(PyqBankRoute)
            "pyq_practice" -> navController.navigate(PyqPracticeRoute())
            "pyq_import" -> navController.navigate(PyqImportRoute)
            "linked_pyq" -> navController.navigate(LinkedPyqsRoute)
            "mcq_test" -> navController.navigate(McqTestRoute)
            "omr_sheet" -> navController.navigate(OmrSheetRoute())
            "planner" -> navController.navigate(PlannerRoute)
            "study_plan" -> navController.navigate(StudyPlanningRoute)
            "task_board" -> navController.navigate(TaskBoardRoute)
            "revisions" -> navController.navigate(RevisionScheduleRoute)
            "mains" -> navController.navigate(MainsRoute)
            "mains_ai_evaluator" -> navController.navigate(MainsEvaluatorRoute())
            "mains_ai_history" -> navController.navigate(MainsHistoryRoute)
            "mains_pyq" -> navController.navigate(MainsPyqRoute)
            "mains_mock_test" -> navController.navigate(MainsMockTestRoute)
            "smart_notes" -> navController.navigate(SmartNotesRoute)
            "doc_translator" -> navController.navigate(DocumentTranslatorRoute)
            "current_affairs" -> navController.navigate(CurrentAffairsRoute)
            "library" -> navController.navigate(LibraryRoute)
            "settings" -> navController.navigate(SettingsRoute)
            "capsules" -> navController.navigate(CapsulesRoute)
            "previous_papers" -> navController.navigate(PreviousPapersRoute)
            "subject_quizzes" -> navController.navigate(SubjectQuizzesRoute)
            "profile" -> navController.navigate(ProfileRoute)
            "focus_timer" -> navController.navigate(FocusTimerRoute)
            "mistake_notebook" -> navController.navigate(MistakeNotebookRoute)
            "notebook_hub" -> navController.navigate(NotebookHubRoute)
            "notebook_search" -> navController.navigate(NotebookSearchRoute)
            "notebook_settings" -> navController.navigate(NotebookSettingsRoute)
            "catalog_manager" -> navController.navigate(CatalogManagerRoute(4))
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(26.dp),
                                    spotColor = ext.primaryPurple.copy(alpha = 0.25f)
                                ),
                            shape = RoundedCornerShape(26.dp),
                            color = ext.cardSurface,
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                topLevelTabs.forEach { tab ->
                                    val selected = isTabSelected(currentDest, tab.route)
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable { navigateTopTab(tab.route) }
                                            .testTag(tab.tag),
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(
                                                horizontal = if (selected) 12.dp else 8.dp,
                                                vertical = 8.dp
                                            ),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label,
                                                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            if (selected) {
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = tab.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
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
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        AnimatedVisibility(
                            visible = bannerTask != null,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            bannerTask?.let { task ->
                                ActiveBackgroundTaskBanner(
                                    task = task,
                                    extraCount = (activeBackgroundTasks.size - 1).coerceAtLeast(0),
                                    onOpen = {
                                        if (task.routeKey.isNotBlank() && task.routeKey != currentRouteKey) {
                                            navigateByKey(task.routeKey)
                                        }
                                    }
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            UpscNavGraph(
                                app = app,
                                navController = navController,
                                homeVm = homeVm,
                                flashVm = flashVm,
                                pyqVm = pyqVm,
                                modulesVm = modulesVm,
                                translatorVm = translatorVm,
                                evalVm = evalVm,
                                cloudVm = cloudVm,
                                homeState = homeState,
                                flashState = flashState,
                                pyqState = pyqState,
                                modulesState = modulesState,
                                modulesDriveSyncInProgress = modulesDriveSyncInProgress,
                                translatorState = translatorState,
                                evalState = evalState,
                                studyPlanVm = studyPlanVm,
                                studyPlanState = studyPlanState,
                                taskBoardVm = taskBoardVm,
                                taskBoardState = taskBoardState,
                                cloudState = cloudState,
                                currentUser = currentUser,
                                onRefreshAuthUser = { currentUser = currentFirebaseUserOrNull() },
                                onSignOut = {
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = { currentUser = null }
                                    )
                                },
                                snackbarHostState = snackbarHostState,
                                onNavigateKey = navigateByKey
                            )
                        }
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
    app: UpscApplication,
    navController: NavHostController,
    homeVm: HomeAndSyllabusViewModel,
    flashVm: FlashcardViewModel,
    pyqVm: PyqAndPracticeViewModel,
    modulesVm: PlannerAndModulesViewModel,
    translatorVm: DocumentTranslatorViewModel,
    evalVm: MainsEvaluatorViewModel,
    cloudVm: MainsCloudViewModel?,
    homeState: com.example.ui.viewmodel.HomeSyllabusUiState,
    flashState: com.example.ui.viewmodel.FlashcardsUiState,
    pyqState: com.example.ui.viewmodel.PyqModuleUiState,
    modulesState: com.example.ui.viewmodel.ModulesUiState,
    modulesDriveSyncInProgress: Boolean,
    translatorState: com.example.ui.viewmodel.DocumentTranslatorUiState,
    evalState: com.example.ui.viewmodel.MainsEvaluatorUiState,
    studyPlanVm: StudyPlanViewModel,
    studyPlanState: com.example.ui.viewmodel.StudyPlanUiState,
    taskBoardVm: TaskBoardViewModel,
    taskBoardState: com.example.ui.viewmodel.TaskBoardUiState,
    cloudState: MainsCloudUiState?,
    currentUser: FirebaseUser?,
    onRefreshAuthUser: () -> Unit,
    onSignOut: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onNavigateKey: (String) -> Unit
) {
    // Mains practice questions are the PYQ bank's MAINS-stage rows (no bundled seed).
    val bankMainsPyqs = remember(pyqState.questions) { pyqState.questions.mainsBankRecords() }
    val scope = rememberCoroutineScope()
    // Shared exam + year scope for the syllabus card and the screens it opens.
    // Stage is app-wide and persisted: the syllabus card's પ્રિલિમ્સ / મેઇન્સ pills and the
    // PYQ screens' stage selector both write the same switch, and every screen of the
    // app — subjects, topics, microthemes, questions — follows it.
    val selectStageAppWide: (String) -> Unit = { stage ->
        pyqVm.setStageFilter(stage)
        homeVm.setStageScope(stage)
    }
    // Keep the PYQ module's own filter in step with the persisted app-wide switch
    // (it defaults to PRELIMS on a cold start).
    LaunchedEffect(homeState.preferences.syllabusStageFilter) {
        val filter = homeState.preferences.syllabusStageFilter
        if (filter == "PRELIMS" || filter == "MAINS") {
            pyqVm.setStageFilter(filter)
        } else {
            // ALL shows the Prelims catalogue (see SyllabusStageView): keep the PYQ
            // module's subject/microtheme lists on that same stage, so an edit or
            // delete there can never land on the other stage's rows by surprise.
            pyqVm.setStageFilter("PRELIMS")
        }
    }
    val syllabusScopeUi = SyllabusScopeUi(
        examIds = homeVm.scopeExamIds,
        years = homeVm.scopeYears,
        stages = homeVm.scopeStages,
        toggleExam = homeVm::toggleScopeExam,
        toggleYear = homeVm::toggleScopeYear,
        clearExams = homeVm::clearScopeExams,
        clearYears = homeVm::clearScopeYears,
        toggleStage = { stage ->
            // Exclusive stage switch, persisted; one stage's data never leaks into the
            // other. The PYQ module follows through the LaunchedEffect above.
            homeVm.toggleScopeStage(stage)
            val picked = homeVm.scopeStages
            if (picked.size == 1) {
                val only = picked.first()
                if (pyqState.stageFilter != only) pyqVm.setStageFilter(only)
            }
        },
        clearStages = homeVm::clearScopeStages
    )

    // ---- Notebook Digitization (Modules 1–5) --------------------------------
    val notebookVm: NotebookViewModel = viewModel(
        key = "notebook_vm",
        factory = viewModelFactory {
            initializer {
                NotebookViewModel(
                    app = app,
                    repository = app.notebookRepository,
                    tts = app.ttsManager,
                    pdfGenerator = app.searchablePdfGenerator
                )
            }
        }
    )
    val notebookState by notebookVm.uiState.collectAsStateWithLifecycle()
    val notebookContext = LocalContext.current
    LaunchedEffect(notebookVm) {
        notebookVm.events.collect { event ->
            when (event) {
                is NotebookEvent.Toast -> snackbarHostState.showSnackbar(event.message)
                is NotebookEvent.ShareFile -> {
                    val uri = FileProvider.getUriForFile(
                        notebookContext,
                        "${notebookContext.packageName}.fileprovider",
                        event.file
                    )
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = event.mimeType
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching {
                        notebookContext.startActivity(Intent.createChooser(send, "શેર કરો"))
                    }
                }
            }
        }
    }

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
                onRestoreTiles = homeVm::restoreAllDefaultTiles,
                capsules = modulesState.capsules,
                driveSyncInProgress = modulesDriveSyncInProgress,
                onDriveBackup = modulesVm::driveBackupNow,
                onDriveRestore = modulesVm::driveRestoreNow,
                onDriveBackupToFile = modulesVm::driveBackupToFileNow,
                onDriveRestoreToFile = modulesVm::driveRestoreFromFileNow
            )
        }

        composable<SyllabusRoute> {
            SyllabusScreen(
                state = homeState,
                scope = syllabusScopeUi,
                onOpenSubject = { subjId -> navController.navigate(SubjectTopicsRoute(subjId)) },
                onOpenAllMicrothemes = { navController.navigate(MicrothemeListRoute(-1L)) },
                onSaveSubject = { subject ->
                    // New subjects land only in the stage the user is working in.
                    homeVm.saveSubject(subject, homeState.preferences.syllabusStageFilter == "MAINS")
                },
                onDeleteSubject = homeVm::deleteSubject,
                onReorderSubject = homeVm::reorderSubject,
                onSetSubjectPosition = homeVm::setSubjectPosition,
                onOpenCatalogManager = { tab -> navController.navigate(CatalogManagerRoute(tab)) },
                onAddMicrotheme = homeVm::addCustomMicrotheme,
                onSaveExam = homeVm::saveExam,
                onAddCustomYear = homeVm::addCustomExamYear,
                onRemoveCustomYear = homeVm::removeCustomExamYear
            )
        }

        composable<SubjectTopicsRoute> { entry ->
            val args = entry.toRoute<SubjectTopicsRoute>()
            SubjectTopicsScreen(
                subjectId = args.subjectId,
                state = homeState,
                scope = syllabusScopeUi,
                onBack = { navController.popBackStack() },
                onOpenTopic = { topicId ->
                    navController.navigate(SubjectDetailRoute(args.subjectId, topicId))
                },
                onOpenMicrothemesForSubject = { sId -> navController.navigate(MicrothemeListRoute(sId)) },
                onOpenUntopicedMicrothemes = {
                    navController.navigate(SubjectDetailRoute(args.subjectId, -2L))
                },
                onCreateTopicWithMicrothemes = { sId, name, alias, microIds ->
                    homeVm.createTopicAndFileMicrothemes(sId, name, alias, microIds)
                },
                onDeleteMicrotheme = { micro -> homeVm.deleteMicrotheme(micro) },
                onPracticeSubject = { sId -> navController.navigate(PyqPracticeRoute(subjectId = sId)) },
                onSaveTopic = homeVm::saveTopic,
                onDeleteTopic = homeVm::deleteTopic,
                onMoveTopic = { topic, targetSubjectId, moveMicros, alsoPyqs ->
                    homeVm.moveTopic(topic, targetSubjectId, moveMicros, alsoPyqs)
                },
                onAddCustomMicrotheme = { sId, name, hist, notes, topicId ->
                    homeVm.addCustomMicrotheme(sId, name, hist, notes, topicId)
                }
            )
        }

        composable<SubjectDetailRoute> { entry ->
            val args = entry.toRoute<SubjectDetailRoute>()
            val subj = (homeState.subjects + homeState.mainsSubjects).find { it.id == args.subjectId }
            val subjectFolderId = modulesState.libraryFolders.find { it.subjectId == args.subjectId }?.id
            val subjectFiles = remember(modulesState.libraryFiles, args.subjectId, subjectFolderId) {
                modulesState.libraryFiles.filter {
                    it.subjectId == args.subjectId || (subjectFolderId != null && it.folderId == subjectFolderId)
                }
            }
            SubjectDetailScreen(
                subjectId = args.subjectId,
                state = homeState,
                scope = syllabusScopeUi,
                topicId = args.topicId,
                onBack = { navController.popBackStack() },
                onOpenMicrotheme = { mId -> navController.navigate(MicrothemeDetailRoute(mId)) },
                onOpenMicrothemesForSubject = { sId -> navController.navigate(MicrothemeListRoute(sId)) },
                onPracticeSubject = { sId -> navController.navigate(PyqPracticeRoute(subjectId = sId)) },
                onPracticeMicrothemes = { ids ->
                    navController.navigate(
                        PyqPracticeRoute(
                            subjectId = args.subjectId,
                            microthemeIdsCsv = ids.joinToString(","),
                            topicId = args.topicId
                        )
                    )
                },
                onSaveSubject = { subject ->
                    // Edits stay on the row; a NEW subject follows the stage of the
                    // subject detail screen it was opened from.
                    homeVm.saveSubject(
                        subject,
                        isMainsSyllabusId(args.subjectId) ||
                            homeState.preferences.syllabusStageFilter == "MAINS"
                    )
                },
                onDeleteSubject = homeVm::deleteSubject,
                onAddCustomMicrotheme = homeVm::addCustomMicrotheme,
                onAddCustomMicrothemeInTopic = { sId, name, hist, notes, topicId ->
                    homeVm.addCustomMicrotheme(sId, name, hist, notes, topicId)
                },
                onMoveMicrothemeToTopic = homeVm::moveMicrothemeToTopic,
                onUpdateMicrotheme = homeVm::updateMicrotheme,
                onMoveMicrotheme = homeVm::moveMicrothemeToSubject,
                onDeleteMicrotheme = homeVm::deleteMicrotheme,
                onReorderMicrotheme = homeVm::reorderMicrotheme,
                onSetMicrothemePosition = homeVm::setMicrothemePosition,
                subjectFiles = subjectFiles,
                allLibraryFolders = modulesState.libraryFolders,
                pendingDuplicatePdf = modulesState.pendingDuplicatePdf,
                onUploadSubjectPdf = { uri ->
                    val targetSubj = subj ?: return@SubjectDetailScreen
                    app.applicationScope.launch {
                        val folder = app.repository.getOrCreateSubjectLibraryFolder(targetSubj)
                        modulesVm.importPdfToFolder(folder.id, uri, subjectId = targetSubj.id)
                    }
                },
                onResolveDuplicatePdf = modulesVm::resolvePendingDuplicatePdf,
                onDismissDuplicatePdf = modulesVm::dismissPendingDuplicatePdf,
                onBackfillThumbnail = modulesVm::backfillPdfThumbnail,
                onRenameFile = modulesVm::renameFile,
                onToggleFavorite = modulesVm::toggleFileFavorite,
                onMoveFile = modulesVm::moveFileToFolder,
                onDeleteFile = modulesVm::deleteFile
            )
        }

        composable<MicrothemeListRoute> { entry ->
            val args = entry.toRoute<MicrothemeListRoute>()
            MicrothemeListScreen(
                initialSubjectId = args.subjectId,
                state = homeState,
                scope = syllabusScopeUi,
                onBack = { navController.popBackStack() },
                onOpenMicrotheme = { mId -> navController.navigate(MicrothemeDetailRoute(mId)) },
                onPracticeMicrotheme = { mId ->
                    val sId = (homeState.microthemes + homeState.mainsMicrothemes).find { it.id == mId }?.subjectId ?: -1L
                    navController.navigate(PyqPracticeRoute(subjectId = sId, microthemeId = mId))
                },
                onToggleBookmark = homeVm::updateMicrotheme,
                onAddCustomMicrotheme = homeVm::addCustomMicrotheme,
                onMoveMicrotheme = homeVm::moveMicrothemeToSubject,
                onDeleteMicrotheme = homeVm::deleteMicrotheme,
                onReorderMicrotheme = homeVm::reorderMicrotheme,
                onSetMicrothemePosition = homeVm::setMicrothemePosition
            )
        }

        composable<MicrothemeDetailRoute> { entry ->
            val args = entry.toRoute<MicrothemeDetailRoute>()
            MicrothemeDetailScreen(
                microthemeId = args.microthemeId,
                state = homeState,
                scope = syllabusScopeUi,
                onBack = { navController.popBackStack() },
                onPracticeMicrotheme = { mId ->
                    val sId = (homeState.microthemes + homeState.mainsMicrothemes).find { it.id == mId }?.subjectId ?: -1L
                    navController.navigate(PyqPracticeRoute(subjectId = sId, microthemeId = mId))
                },
                onOpenPyqDetail = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onUpdateMicrotheme = homeVm::updateMicrotheme,
                onLinkPyq = homeVm::linkPyqToMicrotheme,
                onLinkPyqs = homeVm::linkPyqsToMicrotheme,
                onUnlinkPyq = homeVm::unlinkPyqFromMicrotheme,
                onMoveMicrotheme = homeVm::moveMicrothemeToSubject,
                onDeleteMicrotheme = homeVm::deleteMicrotheme,
                onAddManualPyq = homeVm::addManualPyq,
                onMovePyq = homeVm::movePyq,
                onDeletePyq = homeVm::deletePyq,
                onCreateLeitnerCard = { sId, mId, f, b, n ->
                    flashVm.createMicrothemeFlashcard(sId, mId, f, b, n)
                }
            )
        }

        composable<FlashcardsRoute> {
            FlashcardsScreen(
                state = flashState,
                onBack = { navController.popBackStack() },
                onOpenDeckStudy = { dId -> navController.navigate(FlashcardStudyRoute(dId)) },
                onSaveDeck = flashVm::saveDeck,
                onDeleteDeck = flashVm::deleteDeck,
                onSaveCard = flashVm::saveCard,
                onDeleteCard = flashVm::deleteCard,
                onLinkCardToDeck = flashVm::linkCardToDeck,
                onBulkAddCards = flashVm::parseAndInsertBulkCards,
                onExportDeck = flashVm::exportDeckJson,
                onImportDeckJson = flashVm::importDeckJson,
                onEnsureCoreSubjectDecks = flashVm::ensureCoreSubjectLeitnerDecks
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
                onOpenMicrothemeAnalysis = { navController.navigate(PyqMicrothemeAnalysisRoute) },
                onOpenCatalogManager = { tab -> navController.navigate(CatalogManagerRoute(tab)) },
                onAddManualPyq = pyqVm::addManualPyq,
                onDeleteAllPyqs = pyqVm::deleteAllPyqs,
                onSelectStage = selectStageAppWide
            )
        }

        composable<PyqBankRoute> {
            PyqBankScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenQuestionDetail = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onStartFilteredPractice = { sId, mId, yr, mode ->
                    navController.navigate(
                        PyqPracticeRoute(subjectId = sId, microthemeId = mId, year = yr, filterMode = mode)
                    )
                },
                onToggleBookmark = pyqVm::updateQuestion,
                onToggleVerify = pyqVm::updateQuestion,
                onSaveFullPyq = pyqVm::saveFullPyqAndMicrothemes,
                onMovePyq = pyqVm::movePyq,
                onDeletePyq = pyqVm::deletePyq,
                onDeleteAllPyqs = pyqVm::deleteAllPyqs,
                onDeletePyqsByIds = pyqVm::deletePyqsByIds,
                onRepairPyqs = pyqVm::repairPyqs,
                onSetDuplicateOverride = pyqVm::setPyqDuplicateOverride,
                onSetDuplicateOverrideForIds = pyqVm::setPyqDuplicateOverrideForIds,
                onSelectStage = selectStageAppWide,
                onSaveExam = pyqVm::saveExam,
                onDeleteExam = pyqVm::deleteExam,
                onSaveSubject = pyqVm::saveSubject,
                onDeleteSubject = pyqVm::deleteSubject,
                onAddMicrotheme = pyqVm::addCustomMicrotheme,
                onUpdateMicrotheme = pyqVm::updateMicrotheme,
                onDeleteMicrotheme = pyqVm::deleteMicrotheme,
                onMovePyqsExamYear = pyqVm::movePyqsExamYear,
                onDeletePyqsByYear = pyqVm::deletePyqsByExamYear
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
                onCreatePyqLink = pyqVm::createPyqLink,
                onSaveFullPyq = pyqVm::saveFullPyqAndMicrothemes,
                onMovePyq = pyqVm::movePyq,
                onDeletePyq = pyqVm::deletePyq
            )
        }

        composable<PyqPracticeRoute> { entry ->
            val args = entry.toRoute<PyqPracticeRoute>()
            val practiceTopicLabel = remember(args.topicId, homeState.topics, homeState.mainsTopics) {
                if (args.topicId <= 0L) ""
                else (homeState.topics + homeState.mainsTopics).find { it.id == args.topicId }?.name ?: ""
            }
            val practiceAnnotations by pyqVm.questionAnnotations.collectAsStateWithLifecycle()
            PyqPracticeScreen(
                initialSubjectId = args.subjectId,
                initialMicrothemeId = args.microthemeId,
                initialMicrothemeIdsCsv = args.microthemeIdsCsv,
                scopeLabel = practiceTopicLabel,
                initialYear = args.year,
                initialFilterMode = args.filterMode,
                initialPracticeTab = args.practiceTab,
                initialPaper = args.paper,
                initialExamId = args.examId,
                state = pyqState,
                annotations = practiceAnnotations,
                onSaveAnnotation = pyqVm::saveQuestionAnnotation,
                onDeleteAnnotation = pyqVm::clearQuestionAnnotation,
                onBack = { navController.popBackStack() },
                onSubmitSession = { title, mode, sId, mId, yr, qs, sel, marked, dur, start, neg ->
                    pyqVm.submitPracticeSession(title, mode, sId, mId, yr, qs, sel, marked, dur, start, neg) {}
                },
                onExportResultPdf = pyqVm::exportPracticeResultPdf,
                onExportResultImage = pyqVm::exportPracticeResultImage,
                onSaveFullPyq = pyqVm::saveFullPyqAndMicrothemes,
                onSelectStage = selectStageAppWide
            )
        }

        composable<McqTestRoute> {
            val mcqAnnotations by pyqVm.questionAnnotations.collectAsStateWithLifecycle()
            McqTestScreen(
                state = pyqState,
                annotations = mcqAnnotations,
                onSaveAnnotation = pyqVm::saveQuestionAnnotation,
                onDeleteAnnotation = pyqVm::clearQuestionAnnotation,
                onBack = { navController.popBackStack() },
                onSubmitTest = { title, sId, mId, qs, sel, marked, dur, start, neg ->
                    pyqVm.submitPracticeSession(title, "MCQ_TEST", sId, mId, null, qs, sel, marked, dur, start, neg) {}
                },
                onSaveFullPyq = pyqVm::saveFullPyqAndMicrothemes,
                onSelectStage = selectStageAppWide
            )
        }

        composable<PyqImportRoute> {
            PyqImportScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onSelectTab = pyqVm::setImportTab,
                onSetStatusFilter = pyqVm::setPreviewStatusFilter,
                onAddPdfUris = pyqVm::addPdfUris,
                onRemovePdfSource = pyqVm::removePdfSource,
                onUpdatePdfConfig = pyqVm::updatePdfConfig,
                onUpdatePdfDefaults = pyqVm::updatePdfDefaults,
                onExtractPdfs = pyqVm::extractSelectedPdfsOffline,
                onUpdateBulkInputs = pyqVm::updateBulkInputs,
                onCleanBulkText = pyqVm::cleanBulkTextInEditor,
                onParseBulkText = pyqVm::parseBulkTextOffline,
                onUpdateStructuredInputs = pyqVm::updateStructuredInputs,
                onLoadStructuredSample = pyqVm::loadStructuredSample,
                onLoadStructuredTextFile = pyqVm::loadTextFileIntoStructured,
                onParseStructuredBulk = pyqVm::parseStructuredBulkOffline,
                onStructureWithAiUnlimited = pyqVm::structureRawTextWithAiUnlimited,
                onUpdateDraft = pyqVm::updateOfflineDraft,
                onRemoveDraft = pyqVm::removeOfflineDraft,
                onSelectAllDrafts = pyqVm::setAllOfflineSelected,
                onSetDuplicateResolution = pyqVm::setDuplicateResolution,
                onAddAttachmentImages = pyqVm::addAttachmentImagesToOfflineDraft,
                onAddAttachmentCamera = pyqVm::addCameraImageToOfflineDraft,
                onSaveSelectedDrafts = pyqVm::saveSelectedOfflineDrafts,
                onDiscardDrafts = pyqVm::discardOfflineDrafts,
                onResumeRecoverableJob = pyqVm::resumeRecoverableOfflineJob,
                onDiscardRecoverableJob = pyqVm::discardRecoverableOfflineJob,
                onExtractPdfsVerbatim = pyqVm::extractSelectedPdfsVerbatim,
                onExtractImagesVerbatim = pyqVm::extractImagesVerbatim,
                onSetVerbatimForceVision = pyqVm::setVerbatimForceVision,
                onSetVerbatimAutoClassify = pyqVm::setVerbatimAutoClassify,
                onCancelBatch = pyqVm::cancelActiveImportBatch,
                onRestartPdfScan = pyqVm::restartPdfScan,
                onOpenTranslator = { navController.navigate(DocumentTranslatorRoute) },
                onOpenMainsEvaluator = { paper, question, topic, maxMarks, wordLimit ->
                    navController.navigate(
                        MainsEvaluatorRoute(
                            paper = paper,
                            question = question,
                            topic = topic,
                            maxMarks = maxMarks,
                            wordLimit = wordLimit
                        )
                    )
                },
                onSelectStage = selectStageAppWide
            )
        }

        composable<DocumentTranslatorRoute> {
            DocumentTranslatorScreen(
                state = translatorState,
                onBack = { navController.popBackStack() },
                onSelectSourceMode = translatorVm::setSourceMode,
                onSelectTargetLanguage = translatorVm::setTargetLanguage,
                onKeepEnglishTermsChange = translatorVm::setKeepEnglishTerms,
                onAutoCreatePdfChange = translatorVm::setAutoCreatePdf,
                onForceVisionChange = translatorVm::setForceVisionOcr,
                onBilingualViewChange = translatorVm::setBilingualView,
                onPageRangeChange = translatorVm::setPageRange,
                onRawTextChange = translatorVm::setRawTextInput,
                onPickPdfUri = translatorVm::setSelectedPdf,
                onClearPdf = translatorVm::clearSelectedPdf,
                onAddImageUris = translatorVm::addImageUris,
                onRemoveImageAt = translatorVm::removeImageAt,
                onClearImages = translatorVm::clearImages,
                onStartTranslate = translatorVm::startTranslation,
                onCancelTranslate = translatorVm::cancelTranslation,
                onOpenHistoryRecord = translatorVm::openHistoryRecord,
                onClearActiveResult = translatorVm::clearActiveResult,
                onDeleteHistoryRecord = translatorVm::deleteHistoryRecord,
                onAdjustFontSize = translatorVm::setReaderFontSize,
                onExportPdf = translatorVm::exportActivePdf,
                onOpenOrSharePdf = translatorVm::openOrSharePdf,
                onClearMessages = translatorVm::clearMessages,
                onSaveGlossaryToFlashcards = translatorVm::saveGlossaryToFlashcards,
                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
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

        composable<OmrSheetRoute> { entry ->
            val args = entry.toRoute<OmrSheetRoute>()
            OmrSheetScreen(
                state = pyqState,
                initialSheetId = args.sheetId,
                onBack = { navController.popBackStack() },
                onSaveOmrSheet = pyqVm::saveOmrSheet,
                onDeleteOmrSheet = pyqVm::deleteOmrSheet,
                onSelectStage = selectStageAppWide
            )
        }

        composable<PlannerRoute> {
            PlannerScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onCheckOverlap = modulesVm::checkOverlap,
                onSaveTask = modulesVm::saveTask,
                onToggleTask = modulesVm::toggleTaskCompleted,
                onDeleteTask = modulesVm::deleteTask,
                onOpenStudyPlan = { navController.navigate(StudyPlanningRoute) }
            )
        }

        composable<StudyPlanningRoute> {
            StudyPlanningScreen(
                state = studyPlanState,
                onBack = { navController.popBackStack() },
                onCreateBox = studyPlanVm::createBox,
                onRenameBox = studyPlanVm::renameBox,
                onDeleteBox = studyPlanVm::deleteBox,
                onSetExamDate = studyPlanVm::setExamDate,
                onSetBuffer = studyPlanVm::setRevisionBuffer,
                onRedistribute = studyPlanVm::redistribute,
                onAddSubject = studyPlanVm::addSubject,
                onAddAllMissing = studyPlanVm::addAllMissingSubjects,
                onRemoveSubject = studyPlanVm::removeSubject,
                onAdjustDays = studyPlanVm::adjustDays,
                onToggleLock = studyPlanVm::toggleLock,
                onCycleProgress = studyPlanVm::cycleProgress,
                onMoveItem = studyPlanVm::moveItem,
                onOpenSubject = { id -> navController.navigate(SubjectTopicsRoute(id)) },
                onClearStatus = studyPlanVm::clearStatus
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

        composable<TaskBoardRoute> {
            TaskBoardScreen(
                state = taskBoardState,
                onBack = { navController.popBackStack() },
                onAddCard = taskBoardVm::addCard,
                onSaveCard = taskBoardVm::saveCard,
                onUpdateCard = { card -> taskBoardVm.updateCard(card) },
                onSetCardColor = taskBoardVm::setCardColor,
                onMoveCard = taskBoardVm::moveCard,
                onDeleteCard = taskBoardVm::deleteCard,
                onUndoDeleteCard = taskBoardVm::undoDeleteCard,
                onAddColumn = taskBoardVm::addColumn,
                onRenameColumn = taskBoardVm::renameColumn,
                onMoveColumnOrder = taskBoardVm::moveColumnOrder,
                onArchiveColumn = taskBoardVm::archiveColumn,
                onDeleteColumn = taskBoardVm::deleteColumn,
                onRestoreDefaultColumns = taskBoardVm::restoreDefaultColumns,
                onRestyleLegacyCards = { taskBoardVm.restyleLegacyCardColors() },
                onSetSearch = taskBoardVm::setSearch,
                onSetSubjectFilter = taskBoardVm::setSubjectFilter,
                onSetPriorityFilter = taskBoardVm::setPriorityFilter,
                onToggleOnlyDueSoon = taskBoardVm::toggleOnlyDueSoon,
                onClearStatus = taskBoardVm::clearStatus
            )
        }

        composable<MainsRoute> {
            MainsScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveAnswer = modulesVm::saveMainsAnswer,
                onDeleteAnswer = modulesVm::deleteMainsAnswer,
                onOpenAiEvaluator = { navController.navigate(MainsEvaluatorRoute()) },
                onEvaluateWithAi = { paper, question, answer ->
                    navController.navigate(
                        MainsEvaluatorRoute(
                            paper = paper,
                            question = question,
                            answer = answer
                        )
                    )
                },
                onOpenMainsPyq = { navController.navigate(MainsPyqRoute) },
                onOpenMainsMockTest = { navController.navigate(MainsMockTestRoute) },
                onOpenSmartNotes = { navController.navigate(SmartNotesRoute) },
                onOpenAiHistory = { navController.navigate(MainsHistoryRoute) }
            )
        }

        composable<MainsEvaluatorRoute> { entry ->
            val args = runCatching { entry.toRoute<MainsEvaluatorRoute>() }.getOrDefault(MainsEvaluatorRoute())
            MainsEvaluatorScreen(
                state = evalState,
                bankMainsPyqs = bankMainsPyqs,
                initialPaper = args.paper,
                initialQuestion = args.question,
                initialTopic = args.topic,
                initialMarks = args.maxMarks,
                initialWordLimit = args.wordLimit,
                initialAnswer = args.answer,
                parentEvalId = args.parentEvalId,
                pyqId = args.pyqId,
                onBack = { navController.popBackStack() },
                onStudyTopperCopy = evalVm::analyzeTopperCopy,
                onAddImages = evalVm::addOcrImageUris,
                onAddPdf = evalVm::addOcrPdfUri,
                onMovePage = evalVm::moveOcrPage,
                onRemovePage = evalVm::removeOcrPage,
                onClearOcr = evalVm::clearOcrState,
                onUpdateOcrText = evalVm::updateOcrExtractedText,
                onRunOcr = evalVm::runHandwrittenOcr,
                onSaveDraft = evalVm::saveDraftLocally,
                onEvaluateDirect = evalVm::evaluateAnswerDirect,
                onSubmitHandwritten = evalVm::submitHandwrittenForEvaluation,
                onHardRefresh = evalVm::hardRefreshEvaluation,
                onGenerateModelAnswer = evalVm::generateModelAnswerForRecord,
                onFairnessChanged = evalVm::saveFairnessFeedback,
                onExportPdf = evalVm::exportEvaluationPdf,
                onDeleteEvaluation = evalVm::deleteEvaluation,
                onClearResult = evalVm::clearActiveResult,
                onSelectResult = evalVm::selectResult,
                onOpenCloudHistory = { navController.navigate(MainsHistoryRoute) },
                onCopyFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
            )
        }

        composable<MainsResultRoute> { entry ->
            val args = entry.toRoute<MainsResultRoute>()
            AuthenticatedCloudHost(
                cloudVm = cloudVm,
                cloudState = cloudState,
                gateTitle = "Mains AI પરિણામ",
                onAuthSuccess = onRefreshAuthUser,
                onBack = { navController.popBackStack() }
            ) { vm, st ->
                MainsResultScreen(
                    evalId = args.evalId,
                    state = st,
                    onBack = { navController.popBackStack() },
                    onRetry = vm::retryEvaluation,
                    onReattempt = { prev ->
                        navController.navigate(
                            MainsEvaluatorRoute(
                                paper = prev.paperType,
                                question = prev.questionText,
                                topic = prev.topicTag,
                                maxMarks = prev.maxMarks,
                                wordLimit = prev.wordLimit,
                                answer = prev.answerText,
                                parentEvalId = prev.id,
                                pyqId = prev.pyqId
                            )
                        )
                    },
                    onDelete = vm::deleteEvaluation,
                    onExportPdf = vm::exportEvaluationPdf,
                    onGenerateModelAnswer = vm::generateModelAnswerForEvaluation,
                    onFairnessChanged = vm::saveEvaluationFairness,
                    onCopiedMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                )
            }
        }

        composable<MainsHistoryRoute> {
            AuthenticatedCloudHost(
                cloudVm = cloudVm,
                cloudState = cloudState,
                gateTitle = "Mains AI મૂલ્યાંકન ઇતિહાસ",
                onAuthSuccess = onRefreshAuthUser,
                onBack = { navController.popBackStack() }
            ) { vm, st ->
                MainsHistoryScreen(
                    state = st,
                    onBack = { navController.popBackStack() },
                    onOpenResult = { evalId -> navController.navigate(MainsResultRoute(evalId)) },
                    onRetry = vm::retryEvaluation,
                    onDelete = vm::deleteEvaluation,
                    onStartNewEvaluation = { navController.navigate(MainsEvaluatorRoute()) }
                )
            }
        }

        composable<MainsPyqRoute> {
            val openPyq: (MainsPyqRecord) -> Unit = { pyq ->
                navController.navigate(
                    MainsEvaluatorRoute(
                        paper = pyq.paperType,
                        question = pyq.questionText,
                        topic = pyq.topic,
                        maxMarks = pyq.maxMarks,
                        wordLimit = pyq.wordLimit,
                        pyqId = pyq.id
                    )
                )
            }
            AuthenticatedCloudHost(
                cloudVm = cloudVm,
                cloudState = cloudState,
                gateTitle = "Mains પ્રેક્ટિસ બેંક",
                onAuthSuccess = onRefreshAuthUser,
                onBack = { navController.popBackStack() },
                offlineState = MainsCloudUiState(
                    mainsPyqs = bankMainsPyqs
                ),
                offlineContent = { offlineState ->
                    MainsPyqScreen(
                        state = offlineState,
                        onBack = { navController.popBackStack() },
                        onAttemptPyq = openPyq,
                        onGenerateAiModelAnswer = { _, _ ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    "AI મોડેલ જવાબ માટે Google વડે સાઇન ઇન કરો. ઓફલાઇન Mains પ્રેક્ટિસ પ્રશ્નો ઉપલબ્ધ છે; સ્રોત ચકાસણી બાકી."
                                )
                            }
                        },
                        onSaveAdminPyq = {},
                        onDeleteAdminPyq = {}
                    )
                }
            ) { vm, st ->
                MainsPyqScreen(
                    state = st.withBankMainsPyqs(bankMainsPyqs),
                    onBack = { navController.popBackStack() },
                    onAttemptPyq = openPyq,
                    onGenerateAiModelAnswer = vm::generatePyqModelAnswer,
                    onSaveAdminPyq = vm::saveAdminMainsPyq,
                    onDeleteAdminPyq = vm::deleteAdminMainsPyq
                )
            }
        }

        composable<MainsMockTestRoute> {
            AuthenticatedCloudHost(
                cloudVm = cloudVm,
                cloudState = cloudState,
                gateTitle = "Mains મોક ટેસ્ટ",
                onAuthSuccess = onRefreshAuthUser,
                onBack = { navController.popBackStack() }
            ) { vm, st ->
                MainsMockTestScreen(
                    state = st.withBankMainsPyqs(bankMainsPyqs),
                    onBack = { navController.popBackStack() },
                    onCreateSession = vm::createMockTestSession,
                    onAutosaveSession = vm::autosaveMockSession,
                    onSubmitSession = vm::submitMockTestForBatchEvaluation,
                    onDeleteSession = vm::deleteMockSession,
                    onOpenEvaluationResult = { evalId -> navController.navigate(MainsResultRoute(evalId)) }
                )
            }
        }

        composable<SmartNotesRoute> {
            AuthenticatedCloudHost(
                cloudVm = cloudVm,
                cloudState = cloudState,
                gateTitle = "AI સ્માર્ટ નોટ્સ",
                onAuthSuccess = onRefreshAuthUser,
                onBack = { navController.popBackStack() }
            ) { vm, st ->
                SmartNotesScreen(
                    state = st,
                    onBack = { navController.popBackStack() },
                    onGenerateNote = vm::generateSmartNote,
                    onSaveNote = vm::saveEditedSmartNote,
                    onDeleteNote = vm::deleteSmartNote,
                    onExportPdf = vm::exportSmartNotePdf
                )
            }
        }

        composable<CurrentAffairsRoute> {
            CurrentAffairsScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveItem = modulesVm::saveCurrentAffair,
                onDeleteItem = modulesVm::deleteCurrentAffair
            )
        }

        composable<CapsulesRoute> {
            CapsulesScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveCapsule = modulesVm::saveCapsule,
                onToggleRead = modulesVm::toggleCapsuleRead,
                onDeleteCapsule = modulesVm::deleteCapsule
            )
        }

        composable<PreviousPapersRoute> {
            PreviousPapersScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenQuestion = { questionId -> navController.navigate(PyqDetailRoute(questionId)) },
                onStartPractice = { year, paper, examId ->
                    navController.navigate(PyqPracticeRoute(year = year, paper = paper, examId = examId))
                },
                onImport = { navController.navigate(PyqImportRoute) },
                onSelectStage = selectStageAppWide
            )
        }

        composable<SubjectQuizzesRoute> {
            SubjectWiseQuizzesScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenMicrothemes = { subjectId -> navController.navigate(MicrothemeListRoute(subjectId)) },
                onStartPractice = { subjectId -> navController.navigate(PyqPracticeRoute(subjectId = subjectId)) },
                onSelectStage = selectStageAppWide
            )
        }

        composable<ProfileRoute> {
            ProfileScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(SettingsRoute) },
                onOpenPlanner = { navController.navigate(PlannerRoute) },
                onOpenAnalytics = { navController.navigate(AnalyticsRoute) },
                onUpdateUserName = homeVm::updateUserName
            )
        }

        composable<MistakeNotebookRoute> {
            MistakeNotebookScreen(
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenQuestion = { questionId -> navController.navigate(PyqDetailRoute(questionId)) }
            )
        }

        composable<LibraryRoute> {
            LibraryScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSaveFolder = modulesVm::saveFolder,
                onDeleteFolder = modulesVm::deleteFolder,
                onMoveFolder = modulesVm::moveFolder,
                onMergeFolders = modulesVm::mergeFolders,
                onReorderFolder = modulesVm::reorderFolder,
                onToggleFolderHidden = modulesVm::toggleFolderHidden,
                onSyncSubjectFolders = modulesVm::syncSubjectFolders,
                onImportPdf = { fId, uri, subjId -> modulesVm.importPdfToFolder(fId, uri, subjectId = subjId) },
                onResolveDuplicatePdf = modulesVm::resolvePendingDuplicatePdf,
                onDismissDuplicatePdf = modulesVm::dismissPendingDuplicatePdf,
                onImportImage = { fId, uri, subjId -> modulesVm.importImageToFolder(fId, uri, subjectId = subjId) },
                onBackfillThumbnail = modulesVm::backfillPdfThumbnail,
                onRenameFile = modulesVm::renameFile,
                onToggleFavorite = modulesVm::toggleFileFavorite,
                onMoveFile = modulesVm::moveFileToFolder,
                onSaveFile = modulesVm::saveFile,
                onDeleteFile = modulesVm::deleteFile
            )
        }

        composable<FocusTimerRoute> {
            FocusTimerScreen(
                state = modulesState,
                onBack = { navController.popBackStack() },
                onSave = homeVm::logStudySession
            )
        }

        composable<NotebookHubRoute> {
            NotebookHubScreen(
                state = notebookState,
                vm = notebookVm,
                onOpenNotebook = { id -> navController.navigate(NotebookDetailRoute(id)) },
                onOpenSearch = { navController.navigate(NotebookSearchRoute) },
                onOpenSettings = { navController.navigate(NotebookSettingsRoute) },
                onBack = { navController.popBackStack() }
            )
        }

        composable<NotebookSearchRoute> {
            NotebookSearchScreen(
                state = notebookState,
                vm = notebookVm,
                onOpenPage = { pageId, notebookId ->
                    navController.navigate(NotebookDetailRoute(notebookId))
                    navController.navigate(NotebookPageRoute(pageId))
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable<NotebookSettingsRoute> {
            NotebookSettingsScreen(
                state = notebookState,
                vm = notebookVm,
                onBack = { navController.popBackStack() }
            )
        }

        composable<NotebookDetailRoute> { entry ->
            val args = entry.toRoute<NotebookDetailRoute>()
            NotebookDetailScreen(
                notebookId = args.notebookId,
                state = notebookState,
                vm = notebookVm,
                onOpenPage = { pageId -> navController.navigate(NotebookPageRoute(pageId)) },
                onBack = { navController.popBackStack() }
            )
        }

        composable<NotebookPageRoute> { entry ->
            val args = entry.toRoute<NotebookPageRoute>()
            NotebookPageViewScreen(
                pageId = args.pageId,
                state = notebookState,
                vm = notebookVm,
                onBack = { navController.popBackStack() }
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
                },
                onSelectStage = selectStageAppWide,
                onAutoClassifyNatures = { announce -> pyqVm.autoClassifyQuestionNatures(announce) }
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
                onExportCloneZipToUri = modulesVm::exportCloneZipToUri,
                onRestoreCloneZipFromUri = modulesVm::restoreCloneZipFromUri,
                onResetDaily = modulesVm::resetDailyProgress,
                onResetPlans = modulesVm::resetStudyPlans,
                onFactoryReset = modulesVm::factoryReset,
                currentUser = currentUser,
                dailyAiCallsUsed = cloudState?.profile?.dailyAiUsedCount ?: 0,
                dailyAiLimit = cloudState?.profile?.dailyAiLimit ?: DEFAULT_DAILY_AI_LIMIT,
                onSignInSuccess = onRefreshAuthUser,
                onSignOut = onSignOut,
                onDeleteAllCloudAiData = { cloudVm?.deleteAllCloudAiData() },
                onDeleteAllPyqs = modulesVm::deleteAllPyqs
            )
        }

        composable<MoreHubRoute> {
            MoreHubScreen(onNavigateRoute = onNavigateKey)
        }

        composable<CatalogManagerRoute> { entry ->
            val args = entry.toRoute<CatalogManagerRoute>()
            CatalogManagerScreen(
                initialTab = args.initialTab,
                state = pyqState,
                onBack = { navController.popBackStack() },
                onOpenSubjectDetail = { sId -> navController.navigate(SubjectTopicsRoute(sId)) },
                onOpenMicrothemeDetail = { mId -> navController.navigate(MicrothemeDetailRoute(mId)) },
                onOpenPyqDetail = { qId -> navController.navigate(PyqDetailRoute(qId)) },
                onSaveExam = pyqVm::saveExam,
                onMoveExamOrder = pyqVm::moveExamOrder,
                onDeleteExam = pyqVm::deleteExam,
                onSaveSubject = pyqVm::saveSubject,
                onMoveSubjectOrder = pyqVm::moveSubjectOrder,
                onDeleteSubject = pyqVm::deleteSubject,
                onAddMicrotheme = pyqVm::addCustomMicrotheme,
                onUpdateMicrotheme = pyqVm::updateMicrotheme,
                onMoveMicrotheme = pyqVm::moveMicrothemeToSubject,
                onDeleteMicrotheme = pyqVm::deleteMicrotheme,
                onSaveFullPyq = pyqVm::saveFullPyqAndMicrothemes,
                onMovePyq = pyqVm::movePyq,
                onDeletePyq = pyqVm::deletePyq,
                onDeleteAllPyqs = pyqVm::deleteAllPyqs,
                onDeletePyqsByIds = pyqVm::deletePyqsByIds,
                onToggleBookmarkPyq = pyqVm::updateQuestion,
                // --- Everything tab: everything from across the app ---
                mainsAnswers = modulesState.mainsAnswers,
                onSaveMainsAnswer = modulesVm::saveMainsAnswer,
                onDeleteMainsAnswer = modulesVm::deleteMainsAnswer,
                cloudMainsPyqs = cloudState?.mainsPyqs ?: emptyList(),
                isCloudAdmin = cloudState?.isAdmin ?: false,
                onSaveCloudMainsPyq = { pyq -> cloudVm?.saveAdminMainsPyq(pyq) },
                onDeleteCloudMainsPyq = { pyqId -> cloudVm?.deleteAdminMainsPyq(pyqId) },
                onMovePyqsExamYear = pyqVm::movePyqsExamYear,
                onDeletePyqsByYear = pyqVm::deletePyqsByExamYear,
                onDeleteOmrSheet = pyqVm::deleteOmrSheet,
                onOpenOmrSheet = { sheetId -> navController.navigate(OmrSheetRoute(sheetId)) },
                currentAffairs = modulesState.currentAffairs,
                onSaveCurrentAffair = modulesVm::saveCurrentAffair,
                onDeleteCurrentAffair = modulesVm::deleteCurrentAffair
            )
        }
    }
}

@Composable
private fun AuthenticatedCloudHost(
    cloudVm: MainsCloudViewModel?,
    cloudState: MainsCloudUiState?,
    gateTitle: String,
    onAuthSuccess: () -> Unit,
    onBack: () -> Unit,
    offlineState: MainsCloudUiState? = null,
    offlineContent: (@Composable (MainsCloudUiState) -> Unit)? = null,
    content: @Composable (MainsCloudViewModel, MainsCloudUiState) -> Unit
) {
    if (cloudVm == null || cloudState == null) {
        if (offlineState != null && offlineContent != null) {
            offlineContent(offlineState)
            return
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = { UpscTopBar(title = gateTitle, onBack = onBack) }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                CloudAuthGateCard(onAuthSuccess = onAuthSuccess)
            }
        }
        return
    }
    content(cloudVm, cloudState)
}

@Composable
private fun ActiveBackgroundTaskBanner(
    task: AppBackgroundTask,
    extraCount: Int,
    onOpen: () -> Unit
) {
    val ext = LocalUpscColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("active_background_task_banner"),
        shape = RoundedCornerShape(14.dp),
        color = ext.cardElevated,
        border = BorderStroke(1.dp, ext.cyan.copy(alpha = 0.55f)),
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = ext.cyan
                )
                Column(modifier = Modifier.weight(1f)) {
                    val countSuffix = if (extraCount > 0) " (+$extraCount)" else ""
                    Text(
                        text = "${task.title}$countSuffix",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = task.detail.ifBlank { "બેકગ્રાઉન્ડમાં ચાલુ છે..." },
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "ખોલો ›",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ext.cyan
                )
            }
            if (task.progressTotal > 0 && task.progressCurrent > 0) {
                LinearProgressIndicator(
                    progress = { (task.progressCurrent.toFloat() / task.progressTotal.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = ext.cyan,
                    trackColor = ext.cardBorder
                )
            }
        }
    }
}

private fun resolveRouteKey(dest: androidx.navigation.NavDestination?): String? {
    if (dest == null) return null
    return when {
        dest.hasRoute<DocumentTranslatorRoute>() -> "doc_translator"
        dest.hasRoute<MainsEvaluatorRoute>() -> "mains_ai_evaluator"
        dest.hasRoute<MainsHistoryRoute>() || dest.hasRoute<MainsResultRoute>() -> "mains_ai_history"
        dest.hasRoute<MainsPyqRoute>() -> "mains_pyq"
        dest.hasRoute<SmartNotesRoute>() -> "smart_notes"
        dest.hasRoute<PyqImportRoute>() -> "pyq_import"
        dest.hasRoute<LibraryRoute>() -> "library"
        dest.hasRoute<SettingsRoute>() -> "settings"
        dest.hasRoute<StudyPlanningRoute>() -> "study_plan"
        dest.hasRoute<TaskBoardRoute>() -> "task_board"
        else -> null
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Practice list = PYQ-bank Mains questions first, then any cloud Mains documents (deduped by id). */
private fun MainsCloudUiState.withBankMainsPyqs(bank: List<MainsPyqRecord>): MainsCloudUiState =
    copy(mainsPyqs = (bank + mainsPyqs).distinctBy { it.id }.sortedByDescending { it.year })
