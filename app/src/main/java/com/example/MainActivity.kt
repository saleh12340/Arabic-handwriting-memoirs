package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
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
    fun editorRoute(noteId: String): String = "editor/$noteId"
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

            NavHost(
                navController = navController,
                startDestination = NavRoutes.ROUTE_SPLASH,
                enterTransition = { fadeIn(animationSpec = tween(220)) },
                exitTransition = { fadeOut(animationSpec = tween(200)) }
            ) {
                composable(NavRoutes.ROUTE_SPLASH) {
                    SplashScreen(
                        onFinished = {
                            navController.navigate(NavRoutes.ROUTE_HOME) {
                                popUpTo(NavRoutes.ROUTE_SPLASH) { inclusive = true }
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
                            navController.navigate(NavRoutes.editorRoute(noteId))
                        },
                        onCreateNotebook = { title, direction ->
                            mainViewModel.createNotebook(title, direction) { createdId ->
                                navController.navigate(NavRoutes.editorRoute(createdId))
                            }
                        },
                        onRenameNotebook = mainViewModel::renameNotebook,
                        onDeleteNotebook = mainViewModel::deleteNotebook,
                        onOpenSettings = {
                            navController.navigate(NavRoutes.ROUTE_SETTINGS)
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
                        viewModel = editorViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(NavRoutes.ROUTE_SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        onAutoLiftDelayChange = mainViewModel::setAutoLiftDelay,
                        onDefaultDirectionChange = mainViewModel::setDefaultDirection,
                        onPaperStyleChange = mainViewModel::setPaperStyle,
                        onWordSpacingChange = mainViewModel::setWordSpacing,
                        onLiftedWordScaleChange = mainViewModel::setLiftedWordScale,
                        onThemeModeChange = mainViewModel::setThemeMode,
                        onAppLanguageChange = mainViewModel::setAppLanguage,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
