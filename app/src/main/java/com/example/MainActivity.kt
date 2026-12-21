package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.model.AppLanguage
import com.example.model.CustomerCreationOutcome
import com.example.model.Notebook
import com.example.ui.screens.CustomerDetailScreen
import com.example.ui.screens.DailyJournalDetailScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartSearchScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.ThermalPrintScreen
import com.example.ui.theme.InkLiftTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.stringsForLanguage
import com.example.ui.viewmodel.CustomerDetailViewModel
import com.example.ui.viewmodel.DailyJournalDetailViewModel
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.LedgerViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.SmartSearchViewModel
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

object NavRoutes {
    const val ROUTE_SPLASH = "splash"
    const val ROUTE_HOME = "home"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_CUSTOMER_DETAIL = "customer/{customerId}"
    const val ROUTE_DAILY_DETAIL = "daily/{dailyId}"
    const val ROUTE_SEARCH = "search?customerId={customerId}"
    const val ROUTE_EDITOR = "editor/{noteId}"
    const val ROUTE_THERMAL = "thermal/{noteId}?lines={lines}"

    fun customerRoute(customerId: String): String = "customer/$customerId"
    fun dailyRoute(dailyId: String): String = "daily/$dailyId"
    fun searchRoute(customerId: String? = null): String {
        return if (customerId.isNullOrBlank()) "search?customerId=" else "search?customerId=$customerId"
    }
    fun editorRoute(noteId: String): String = "editor/$noteId"
    fun thermalRoute(noteId: String, selectedLines: Set<Int>): String {
        val encodedLines = selectedLines.sorted().joinToString(",")
        return "thermal/$noteId?lines=$encodedLines"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            InkLiftAppRoot()
        }
    }
}

@Composable
fun InkLiftAppRoot() {
    val app = LocalContext.current.applicationContext as InkLiftApplication
    val coroutineScope = rememberCoroutineScope()

    val mainViewModel: MainViewModel = viewModel(
        factory = MainViewModel.Factory(app.notebookRepository, app.settingsRepository)
    )
    val ledgerViewModel: LedgerViewModel = viewModel(
        factory = LedgerViewModel.Factory(app.ledgerRepository, app.notebookRepository)
    )

    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val thermalSettings by mainViewModel.thermalSettings.collectAsStateWithLifecycle()
    val ledgerHomeState by ledgerViewModel.uiState.collectAsStateWithLifecycle()

    val isArabic = settings.appLanguage == AppLanguage.ARABIC
    val strings = stringsForLanguage(settings.appLanguage)
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection
    ) {
        InkLiftTheme(themeMode = settings.themeMode, isArabic = isArabic) {
            val navController = rememberNavController()

            val safePopBackStack: () -> Unit = {
                if (navController.previousBackStackEntry != null) {
                    navController.popBackStack()
                }
            }

            NavHost(
                navController = navController,
                startDestination = NavRoutes.ROUTE_SPLASH,
                enterTransition = { fadeIn(animationSpec = tween(200)) },
                exitTransition = { fadeOut(animationSpec = tween(180)) }
            ) {
                composable(NavRoutes.ROUTE_SPLASH) {
                    SplashScreen(
                        onFinished = {
                            runCatching {
                                navController.navigate(NavRoutes.ROUTE_HOME) {
                                    popUpTo(NavRoutes.ROUTE_SPLASH) { inclusive = true }
                                }
                            }
                        }
                    )
                }

                composable(NavRoutes.ROUTE_HOME) {
                    HomeScreen(
                        uiState = ledgerHomeState,
                        settings = settings,
                        onSelectTab = ledgerViewModel::selectTab,
                        onToggleCustomerSort = ledgerViewModel::toggleCustomerSort,
                        onSelectYearFilter = ledgerViewModel::setYearFilter,
                        onSelectMonthFilter = ledgerViewModel::setMonthFilter,
                        onClearDailyFilters = ledgerViewModel::clearDailyFilters,
                        onOpenCustomer = { customerId ->
                            ledgerViewModel.openOrCreateCustomerNotebook(customerId, settings.defaultDirection) { noteId ->
                                runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                            }
                        },
                        onOpenDailyJournal = { dailyId ->
                            runCatching { navController.navigate(NavRoutes.dailyRoute(dailyId)) }
                        },
                        onOpenTodayJournal = {
                            ledgerViewModel.openOrCreateTodayJournal { dailyId ->
                                runCatching { navController.navigate(NavRoutes.dailyRoute(dailyId)) }
                            }
                        },
                        onOpenNotebook = { noteId ->
                            runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                        },
                        onOpenSearch = {
                            runCatching { navController.navigate(NavRoutes.searchRoute()) }
                        },
                        onOpenSettings = {
                            runCatching { navController.navigate(NavRoutes.ROUTE_SETTINGS) }
                        },
                        onCreateCustomer = { name, phone, onCreated ->
                            ledgerViewModel.createCustomerSafely(name, phone, settings.defaultDirection) { outcome ->
                                when (outcome) {
                                    is CustomerCreationOutcome.Created -> onCreated(outcome.customer.id)
                                    is CustomerCreationOutcome.ExistingExact -> onCreated(outcome.customer.id)
                                    null -> Unit
                                }
                            }
                        },
                        onCreateNoteForCustomer = { customerId, title, dir, onCreated ->
                            ledgerViewModel.createNoteForCustomer(
                                customerId = customerId,
                                rawTitle = title,
                                direction = dir,
                                linkToToday = true,
                                onCreated = onCreated
                            )
                        },
                        onCreateQuickDailyNote = { dateKey, existingCustomerId, newCustomerName, title, dir, onCreated ->
                            coroutineScope.launch {
                                val resolvedCustomerId = when {
                                    existingCustomerId != null -> existingCustomerId
                                    !newCustomerName.isNullOrBlank() -> {
                                        when (val outcome = runCatching {
                                            app.ledgerRepository.createCustomerSafely(newCustomerName, null, dir)
                                        }.getOrNull()) {
                                            is CustomerCreationOutcome.Created -> outcome.customer.id
                                            is CustomerCreationOutcome.ExistingExact -> outcome.customer.id
                                            null -> null
                                        }
                                    }
                                    else -> null
                                }
                                ledgerViewModel.createQuickDailyNote(
                                    dateKey = dateKey,
                                    customerId = resolvedCustomerId,
                                    rawTitle = title,
                                    direction = dir,
                                    onCreated = onCreated
                                )
                            }
                        },
                        onLinkLegacyNotebook = ledgerViewModel::linkNotebookToCustomer,
                        onRenameNotebook = ledgerViewModel::renameNotebook,
                        onDeleteNotebook = ledgerViewModel::deleteNotebook
                    )
                }

                composable(
                    route = NavRoutes.ROUTE_CUSTOMER_DETAIL,
                    arguments = listOf(navArgument("customerId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val customerId = backStackEntry.arguments?.getString("customerId") ?: return@composable
                    val detailVm: CustomerDetailViewModel = viewModel(
                        key = "customer_$customerId",
                        factory = CustomerDetailViewModel.Factory(
                            customerId = customerId,
                            ledgerRepository = app.ledgerRepository,
                            notebookRepository = app.notebookRepository
                        )
                    )
                    val detailState by detailVm.uiState.collectAsStateWithLifecycle()

                    CustomerDetailScreen(
                        uiState = detailState,
                        settings = settings,
                        onSearchChange = detailVm::updateSearchQuery,
                        onOpenNotebook = { noteId ->
                            runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                        },
                        onOpenDailyJournal = { dailyId ->
                            runCatching { navController.navigate(NavRoutes.dailyRoute(dailyId)) }
                        },
                        onCreateNote = { title, dir, linkToToday ->
                            detailVm.createNote(title, dir, linkToToday) { noteId ->
                                runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                            }
                        },
                        onUpdateCustomerInfo = detailVm::updateCustomerInfo,
                        onDeleteCustomerKeepNotebooks = {
                            detailVm.deleteCustomerKeepNotebooks { safePopBackStack() }
                        },
                        onRenameNotebook = detailVm::renameNotebook,
                        onUnlinkNotebook = detailVm::unlinkNotebookFromCustomer,
                        onDeleteNotebook = detailVm::deleteNotebook,
                        onOpenSearchForCustomer = {
                            runCatching { navController.navigate(NavRoutes.searchRoute(customerId)) }
                        },
                        onBack = safePopBackStack
                    )
                }

                composable(
                    route = NavRoutes.ROUTE_DAILY_DETAIL,
                    arguments = listOf(navArgument("dailyId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val dailyId = backStackEntry.arguments?.getString("dailyId") ?: return@composable
                    val dailyVm: DailyJournalDetailViewModel = viewModel(
                        key = "daily_$dailyId",
                        factory = DailyJournalDetailViewModel.Factory(
                            dailyId = dailyId,
                            ledgerRepository = app.ledgerRepository,
                            notebookRepository = app.notebookRepository
                        )
                    )
                    val dailyState by dailyVm.uiState.collectAsStateWithLifecycle()

                    DailyJournalDetailScreen(
                        uiState = dailyState,
                        settings = settings,
                        onOpenNotebook = { noteId ->
                            runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                        },
                        onOpenCustomer = { customerId ->
                            ledgerViewModel.openOrCreateCustomerNotebook(customerId, settings.defaultDirection) { noteId ->
                                runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                            }
                        },
                        onOpenPrevDay = {
                            dailyVm.openAdjacentDay(-1) { nextDailyId ->
                                runCatching {
                                    navController.navigate(NavRoutes.dailyRoute(nextDailyId)) {
                                        popUpTo(NavRoutes.ROUTE_DAILY_DETAIL) { inclusive = true }
                                    }
                                }
                            }
                        },
                        onOpenNextDay = {
                            dailyVm.openAdjacentDay(1) { nextDailyId ->
                                runCatching {
                                    navController.navigate(NavRoutes.dailyRoute(nextDailyId)) {
                                        popUpTo(NavRoutes.ROUTE_DAILY_DETAIL) { inclusive = true }
                                    }
                                }
                            }
                        },
                        onCreateEntry = { title, dir, existingCustomerId, newCustomerName ->
                            coroutineScope.launch {
                                val resolvedCustomerId = when {
                                    existingCustomerId != null -> existingCustomerId
                                    !newCustomerName.isNullOrBlank() -> {
                                        when (val outcome = runCatching {
                                            app.ledgerRepository.createCustomerSafely(newCustomerName, null, dir)
                                        }.getOrNull()) {
                                            is CustomerCreationOutcome.Created -> outcome.customer.id
                                            is CustomerCreationOutcome.ExistingExact -> outcome.customer.id
                                            null -> null
                                        }
                                    }
                                    else -> null
                                }
                                dailyVm.createEntryForThisDate(title, dir, resolvedCustomerId) { noteId ->
                                    runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                                }
                            }
                        },
                        onLinkEntryToCustomer = dailyVm::linkEntryToCustomer,
                        onRenameEntry = dailyVm::renameEntry,
                        onDeleteEntry = dailyVm::deleteEntry,
                        onBack = safePopBackStack
                    )
                }

                composable(
                    route = NavRoutes.ROUTE_SEARCH,
                    arguments = listOf(
                        navArgument("customerId") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { backStackEntry ->
                    val initialCustomerId = backStackEntry.arguments?.getString("customerId")?.takeIf { it.isNotBlank() }
                    val searchVm: SmartSearchViewModel = viewModel(
                        key = "search_${initialCustomerId.orEmpty()}",
                        factory = SmartSearchViewModel.Factory(initialCustomerId, app.ledgerRepository)
                    )
                    val searchState by searchVm.uiState.collectAsStateWithLifecycle()

                    SmartSearchScreen(
                        uiState = searchState,
                        settings = settings,
                        onQueryChange = searchVm::updateQuery,
                        onSelectFilterType = searchVm::selectFilterType,
                        onSelectCustomer = searchVm::selectCustomer,
                        onSelectDate = searchVm::selectDate,
                        onSelectMonth = searchVm::selectMonth,
                        onSelectYear = searchVm::selectYear,
                        onOpenNotebook = { noteId ->
                            runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                        },
                        onOpenCustomer = { customerId ->
                            ledgerViewModel.openOrCreateCustomerNotebook(customerId, settings.defaultDirection) { noteId ->
                                runCatching { navController.navigate(NavRoutes.editorRoute(noteId)) }
                            }
                        },
                        onOpenDaily = { dailyId ->
                            runCatching { navController.navigate(NavRoutes.dailyRoute(dailyId)) }
                        },
                        onBack = safePopBackStack
                    )
                }

                composable(
                    route = NavRoutes.ROUTE_EDITOR,
                    arguments = listOf(navArgument("noteId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val noteId = backStackEntry.arguments?.getString("noteId") ?: return@composable
                    val editorViewModel: EditorViewModel = viewModel(
                        key = "editor_$noteId",
                        factory = EditorViewModel.Factory(noteId, app.notebookRepository, app.ledgerRepository)
                    )
                    val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()

                    EditorScreen(
                        state = editorState,
                        settings = settings,
                        thermalSettings = thermalSettings,
                        printerClient = app.thermalPrinterClient,
                        viewModel = editorViewModel,
                        customersForLinking = ledgerHomeState.customers,
                        onOpenCustomer = { customerId ->
                            runCatching { navController.navigate(NavRoutes.customerRoute(customerId)) }
                        },
                        onOpenDailyJournal = { dailyId ->
                            runCatching { navController.navigate(NavRoutes.dailyRoute(dailyId)) }
                        },
                        onOpenThermalPrint = { selectedLines ->
                            runCatching {
                                navController.navigate(NavRoutes.thermalRoute(noteId, selectedLines))
                            }
                        },
                        onOpenSettings = {
                            runCatching {
                                navController.navigate(NavRoutes.ROUTE_SETTINGS)
                            }
                        },
                        onRecordSuccessfulPrint = mainViewModel::recordLastSuccessfulPrint,
                        onBack = safePopBackStack
                    )
                }

                composable(
                    route = NavRoutes.ROUTE_THERMAL,
                    arguments = listOf(
                        navArgument("noteId") { type = NavType.StringType },
                        navArgument("lines") {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { backStackEntry ->
                    val noteId = backStackEntry.arguments?.getString("noteId") ?: return@composable
                    val linesArg = backStackEntry.arguments?.getString("lines").orEmpty()
                    val selectedLines = linesArg.split(",")
                        .mapNotNull { it.trim().toIntOrNull() }
                        .toSet()

                    val loadedNotebook by produceState<Pair<Boolean, Notebook?>>(
                        initialValue = false to null,
                        key1 = noteId
                    ) {
                        val loaded = runCatching {
                            app.notebookRepository.getNotebook(noteId)
                        }.getOrNull()
                        value = true to loaded
                    }

                    val (isLoaded, notebook) = loadedNotebook
                    if (!isLoaded) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else if (notebook != null) {
                        ThermalPrintScreen(
                            notebook = notebook,
                            initialSelectedLines = selectedLines,
                            settings = settings,
                            thermalSettings = thermalSettings,
                            printerClient = app.thermalPrinterClient,
                            onSavePrinter = mainViewModel::saveThermalPrinter,
                            onSaveThermalSettings = mainViewModel::saveThermalSettings,
                            onRecordSuccessfulPrint = mainViewModel::recordLastSuccessfulPrint,
                            onBack = safePopBackStack
                        )
                    } else {
                        LaunchedEffect(noteId) {
                            safePopBackStack()
                        }
                    }
                }

                composable(NavRoutes.ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        onAutoLiftDelayChange = mainViewModel::setAutoLiftDelay,
                        onDefaultDirectionChange = mainViewModel::setDefaultDirection,
                        onPaperStyleChange = mainViewModel::setPaperStyle,
                        onPaperRuleColorChange = mainViewModel::setPaperRuleColor,
                        onPaperWidthScaleChange = mainViewModel::setPaperWidthScale,
                        onWordSpacingChange = mainViewModel::setWordSpacing,
                        onLiftedWordScaleChange = mainViewModel::setLiftedWordScale,
                        onLineHeightScaleChange = mainViewModel::setLineHeightScale,
                        onPadHeightFractionChange = mainViewModel::setPadHeightFraction,
                        onLineTouchBandScaleChange = mainViewModel::setLineTouchBandScale,
                        onThemeModeChange = mainViewModel::setThemeMode,
                        onAppLanguageChange = mainViewModel::setAppLanguage,
                        onVirtualPenSettingsChange = mainViewModel::saveVirtualPenSettings,
                        onBack = safePopBackStack
                    )
                }
            }
        }
    }
}
