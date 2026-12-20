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
import com.example.model.Notebook
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.ThermalPrintScreen
import com.example.ui.theme.InkLiftTheme
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.stringsForLanguage
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.MainViewModel

object NavRoutes {
    const val ROUTE_SPLASH = "splash"
    const val ROUTE_HOME = "home"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_EDITOR = "editor/{noteId}"
    const val ROUTE_THERMAL = "thermal/{noteId}?lines={lines}"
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
    val mainViewModel: MainViewModel = viewModel(
        factory = MainViewModel.Factory(app.notebookRepository, app.settingsRepository)
    )
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val thermalSettings by mainViewModel.thermalSettings.collectAsStateWithLifecycle()
    val homeState by mainViewModel.homeUiState.collectAsStateWithLifecycle()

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
                enterTransition = { fadeIn(animationSpec = tween(220)) },
                exitTransition = { fadeOut(animationSpec = tween(200)) }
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
                        uiState = homeState,
                        settings = settings,
                        onSearchChange = mainViewModel::updateSearchQuery,
                        onToggleViewMode = mainViewModel::toggleViewMode,
                        onOpenNotebook = { noteId ->
                            runCatching {
                                navController.navigate(NavRoutes.editorRoute(noteId))
                            }
                        },
                        onCreateNotebook = { title, direction ->
                            mainViewModel.createNotebook(title, direction) { createdId ->
                                runCatching {
                                    navController.navigate(NavRoutes.editorRoute(createdId))
                                }
                            }
                        },
                        onRenameNotebook = mainViewModel::renameNotebook,
                        onDeleteNotebook = mainViewModel::deleteNotebook,
                        onOpenSettings = {
                            runCatching {
                                navController.navigate(NavRoutes.ROUTE_SETTINGS)
                            }
                        }
                    )
                }

                composable(
                    route = NavRoutes.ROUTE_EDITOR,
                    arguments = listOf(navArgument("noteId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val noteId = backStackEntry.arguments?.getString("noteId") ?: return@composable
                    val editorViewModel: EditorViewModel = viewModel(
                        key = "editor_$noteId",
                        factory = EditorViewModel.Factory(noteId, app.notebookRepository)
                    )
                    val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()

                    EditorScreen(
                        state = editorState,
                        settings = settings,
                        thermalSettings = thermalSettings,
                        printerClient = app.thermalPrinterClient,
                        viewModel = editorViewModel,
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
