package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.engine.ExportFormat
import com.example.engine.NotebookExporter
import com.example.engine.NotebookLayoutEngine
import com.example.engine.NotebookLayoutResult
import com.example.engine.PathSmoothing
import com.example.engine.PrintJobStatus
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintMode
import com.example.engine.ThermalPrintOptions
import com.example.engine.ThermalPrintResult
import com.example.engine.ThermalPrinterClient
import com.example.engine.TypedTextRenderer
import com.example.model.AppSettings
import com.example.model.DrawingTool
import com.example.model.InkColor
import com.example.model.InputMode
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.ThermalPrinterSettings
import com.example.model.WordSizePreset
import com.example.model.CustomerWithStats
import com.example.model.WritingDirection
import com.example.ui.components.NotebookPaperCanvas
import com.example.ui.components.PickCustomerDialog
import com.example.ui.components.WritingPadCanvas
import com.example.ui.theme.ArabicStrings
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.LiftWordEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private class FlyingWordState(
    val token: LiftedToken,
    val startRootRect: Rect,
    val targetRootRect: Rect,
    val progress: Animatable<Float, *> = Animatable(0f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    settings: AppSettings,
    thermalSettings: ThermalPrinterSettings,
    printerClient: ThermalPrinterClient,
    viewModel: EditorViewModel,
    customersForLinking: List<CustomerWithStats> = emptyList(),
    onOpenCustomer: (String) -> Unit = {},
    onOpenDailyJournal: (String) -> Unit = {},
    onOpenThermalPrint: (Set<Int>) -> Unit,
    onOpenSettings: () -> Unit = {},
    onRecordSuccessfulPrint: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val notebookScrollState = rememberScrollState()
    val printStatus by printerClient.status.collectAsStateWithLifecycle()
    // Keep as State holder so .value is read strictly inside the progress bar Canvas draw phase
    val liftProgressState = viewModel.liftProgress.collectAsStateWithLifecycle()

    var showEditTitleDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showClearPageDialog by remember { mutableStateOf(false) }
    var showClearPadDialog by remember { mutableStateOf(false) }
    var showColorsPanel by remember { mutableStateOf(false) }
    var showResizePageDialog by remember { mutableStateOf(false) }
    var showLinkCustomerDialog by remember { mutableStateOf(false) }
    var lineNoteTargetIndex by remember { mutableStateOf<Int?>(null) }
    var latestLayout by remember { mutableStateOf<NotebookLayoutResult?>(null) }
    var restoredScroll by remember { mutableStateOf(false) }
    var pendingOneTapPrintAfterPermission by remember { mutableStateOf(false) }

    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var notebookPaneOrigin by remember { mutableStateOf(Offset.Zero) }
    var notebookSheetOrigin by remember { mutableStateOf(Offset.Zero) }
    var notebookViewportHeightPx by remember { mutableFloatStateOf(0f) }
    var notebookCanvasWidthPx by remember { mutableFloatStateOf(0f) }

    val inlineFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.inputMode, state.isLoaded) {
        if (state.inputMode == InputMode.KEYBOARD && state.isLoaded) {
            showColorsPanel = false
            delay(120)
            runCatching { inlineFocusRequester.requestFocus() }
            keyboardController?.show()
        } else if (state.inputMode != InputMode.KEYBOARD) {
            keyboardController?.hide()
        }
    }

    // Keep the active typing line visible above the soft keyboard in direct in-page typing mode
    LaunchedEffect(state.inputMode, state.tokens.size, state.keyboardDraft, state.activeTargetLineIndex, notebookViewportHeightPx) {
        if (state.inputMode == InputMode.KEYBOARD && notebookViewportHeightPx > 0f) {
            val lineHeightPx = with(density) {
                NotebookLayoutEngine.lineHeightDpForPaper(
                    settings.paperStyle,
                    settings.lineHeightScale
                ).dp.toPx()
            }
            val topPaddingPx = with(density) { 12.dp.toPx() }
            val activeLine = state.activeTargetLineIndex
                ?: (latestLayout?.cursorAnchor?.lineIndex ?: 0)
            val lineBottom = topPaddingPx + (activeLine + 1.5f) * lineHeightPx
            val visibleBottom = notebookScrollState.value + notebookViewportHeightPx
            if (lineBottom > visibleBottom) {
                val targetY = (lineBottom - notebookViewportHeightPx + lineHeightPx * 0.5f)
                    .toInt()
                    .coerceAtLeast(0)
                notebookScrollState.animateScrollTo(targetY)
            }
        }
    }

    var padOrigin by remember { mutableStateOf(Offset.Zero) }
    var padSize by remember { mutableStateOf(IntSize(800, 280)) }

    // Keep new-word scale in sync without altering any already-written word tokens
    LaunchedEffect(settings.liftedWordScale) {
        viewModel.updateNewWordScale(settings.liftedWordScale)
    }

    fun scrollToPage(pageIdx: Int) {
        val lineHeightPx = with(density) {
            NotebookLayoutEngine.lineHeightDpForPaper(
                settings.paperStyle,
                settings.lineHeightScale
            ).dp.toPx()
        }
        val topPaddingPx = with(density) { 12.dp.toPx() }
        val targetY = (topPaddingPx + pageIdx.coerceAtLeast(0) * NotebookLayoutEngine.DEFAULT_LINES_PER_PAGE * lineHeightPx)
            .toInt()
            .coerceAtLeast(0)
        coroutineScope.launch {
            notebookScrollState.animateScrollTo(targetY)
        }
    }

    val flyingWords = remember { mutableStateListOf<FlyingWordState>() }
    val hiddenTokenIds = remember { mutableStateListOf<String>() }

    fun estimateCurrentPageIndex(): Int {
        val lineHeightPx = with(density) {
            NotebookLayoutEngine.lineHeightDpForPaper(
                settings.paperStyle,
                settings.lineHeightScale
            ).dp.toPx()
        }
        val topPaddingPx = with(density) { 12.dp.toPx() }
        val pageHeightPx = lineHeightPx * NotebookLayoutEngine.DEFAULT_LINES_PER_PAGE
        if (pageHeightPx <= 0f) return 0
        val cachedLayout = latestLayout
        val maxPage = if (cachedLayout != null) {
            (cachedLayout.totalPages - 1).coerceAtLeast(0)
        } else {
            0
        }
        val visibleCenterY = notebookScrollState.value + notebookViewportHeightPx * 0.45f
        val visiblePage = ((visibleCenterY - topPaddingPx).coerceAtLeast(0f) / pageHeightPx).toInt()
        return visiblePage.coerceIn(0, maxPage)
    }

    fun triggerInstantOneTapPrint() {
        if (printerClient.isPrinting) return
        viewModel.persistNow()
        if (!thermalSettings.hasSavedPrinter) {
            onOpenThermalPrint(emptySet())
            return
        }
        val snapshot = viewModel.buildCurrentNotebookSnapshot()
        val pageIndex = estimateCurrentPageIndex()
        val printOptions = ThermalPrintOptions.fromSettings(
            printerSettings = thermalSettings,
            mode = ThermalPrintMode.FULL_PAGE,
            targetPageIndex = pageIndex
        )
        coroutineScope.launch(Dispatchers.Default) {
            val result = printerClient.printIsolatedPayload(
                printerName = thermalSettings.savedPrinterName.ifBlank { thermalSettings.savedPrinterAddress },
                deviceAddress = thermalSettings.savedPrinterAddress,
                pacingMs = thermalSettings.chunkPacingMs(),
                buildPayload = {
                    ThermalPrintEngine.buildIsolatedPrintPayload(
                        notebook = snapshot,
                        appSettings = settings,
                        options = printOptions
                    )
                }
            )
            if (result is ThermalPrintResult.Success) {
                val summary = "${thermalSettings.paperWidthMm}mm • ${java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())}"
                onRecordSuccessfulPrint(summary)
            }
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingOneTapPrintAfterPermission) {
            pendingOneTapPrintAfterPermission = false
            triggerInstantOneTapPrint()
        } else {
            pendingOneTapPrintAfterPermission = false
        }
    }

    // Auto-clear success banner so the paper stays calm and uncluttered
    LaunchedEffect(printStatus) {
        if (printStatus is PrintJobStatus.Success || printStatus is PrintJobStatus.Stopped) {
            delay(2600L)
            printerClient.clearStatus()
        }
    }

    // Restore last scroll position once notebook finishes loading
    LaunchedEffect(state.isLoaded, state.initialScrollY) {
        if (state.isLoaded && !restoredScroll) {
            restoredScroll = true
            if (state.initialScrollY > 0) {
                notebookScrollState.scrollTo(state.initialScrollY)
            }
        }
    }

    // Track scroll changes to persist reading/writing position automatically
    LaunchedEffect(notebookScrollState) {
        snapshotFlow { notebookScrollState.value }
            .distinctUntilChanged()
            .collectLatest { y ->
                if (restoredScroll) {
                    viewModel.onScrollChanged(y)
                }
            }
    }

    // Flush any unsaved state when leaving the editor
    DisposableEffect(Unit) {
        onDispose {
            viewModel.persistNow()
        }
    }

    // Word-Lifter flying animation
    LaunchedEffect(viewModel) {
        viewModel.liftEvents.collectLatest { event: LiftWordEvent ->
            val lineHeightPx = with(density) {
                NotebookLayoutEngine.lineHeightDpForPaper(
                    settings.paperStyle,
                    settings.lineHeightScale
                ).dp.toPx()
            }
            val topPaddingPx = with(density) { 12.dp.toPx() }
            val horizontalPaddingPx = with(density) { 24.dp.toPx() }
            val wordSpacingPx = with(density) { settings.wordSpacingDp.dp.toPx() }
            val padHeightRef = padSize.height.toFloat().coerceAtLeast(160f)

            val currentTokens = viewModel.uiState.value.tokens
            val layout = NotebookLayoutEngine.layoutTokens(
                tokens = currentTokens,
                direction = viewModel.uiState.value.direction,
                canvasWidthPx = notebookCanvasWidthPx,
                lineHeightPx = lineHeightPx,
                topPaddingPx = topPaddingPx,
                horizontalPaddingPx = horizontalPaddingPx,
                wordSpacingPx = wordSpacingPx,
                liftedWordScale = settings.liftedWordScale,
                padReferenceHeightPx = padHeightRef
            )

            val placedTarget = layout.placedWords.firstOrNull { it.token.id == event.token.id }
            if (placedTarget != null && notebookCanvasWidthPx > 0f) {
                val currentScroll = notebookScrollState.value
                val needsScroll =
                    placedTarget.rect.bottom > currentScroll + notebookViewportHeightPx - lineHeightPx * 0.4f ||
                        placedTarget.rect.top < currentScroll
                val targetScroll = if (needsScroll) {
                    (placedTarget.rect.bottom - notebookViewportHeightPx + lineHeightPx * 1.3f)
                        .toInt()
                        .coerceAtLeast(0)
                } else {
                    currentScroll
                }
                if (needsScroll) {
                    launch {
                        notebookScrollState.animateScrollTo(targetScroll)
                    }
                }

                val startRect = Rect(
                    left = padOrigin.x - rootOriginInWindow.x + event.sourcePadRect.left,
                    top = padOrigin.y - rootOriginInWindow.y + event.sourcePadRect.top,
                    right = padOrigin.x - rootOriginInWindow.x + event.sourcePadRect.right,
                    bottom = padOrigin.y - rootOriginInWindow.y + event.sourcePadRect.bottom
                )

                val anchorOriginX = if (notebookSheetOrigin.x > 0f) notebookSheetOrigin.x else notebookPaneOrigin.x
                val anchorOriginY = if (notebookSheetOrigin.y > 0f) {
                    notebookSheetOrigin.y + (currentScroll - targetScroll)
                } else {
                    notebookPaneOrigin.y - targetScroll
                }

                val endRect = Rect(
                    left = anchorOriginX - rootOriginInWindow.x + placedTarget.rect.left,
                    top = anchorOriginY - rootOriginInWindow.y + placedTarget.rect.top,
                    right = anchorOriginX - rootOriginInWindow.x + placedTarget.rect.right,
                    bottom = anchorOriginY - rootOriginInWindow.y + placedTarget.rect.bottom
                )

                hiddenTokenIds.add(event.token.id)
                val animState = FlyingWordState(
                    token = event.token,
                    startRootRect = startRect,
                    targetRootRect = endRect
                )
                flyingWords.add(animState)

                launch {
                    try {
                        animState.progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                        )
                    } finally {
                        hiddenTokenIds.remove(event.token.id)
                        flyingWords.remove(animState)
                    }
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.cdBack
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showEditTitleDialog = true }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("editor_title_button")
                    ) {
                        Text(
                            text = state.title.ifBlank { strings.appName },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = strings.cdEditTitle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = state.canUndo,
                        modifier = Modifier.testTag("undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = strings.editorUndo
                        )
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = state.canRedo,
                        modifier = Modifier.testTag("redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = strings.editorRedo
                        )
                    }
                    val isPrintingNow = printStatus is PrintJobStatus.Preparing ||
                        printStatus is PrintJobStatus.Connecting ||
                        printStatus is PrintJobStatus.Sending
                    IconButton(
                        onClick = {
                            if (isPrintingNow) return@IconButton
                            if (!thermalSettings.hasSavedPrinter) {
                                viewModel.persistNow()
                                onOpenThermalPrint(emptySet())
                            } else if (!printerClient.hasBluetoothPermission() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                pendingOneTapPrintAfterPermission = true
                                btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                triggerInstantOneTapPrint()
                            }
                        },
                        enabled = !isPrintingNow,
                        modifier = Modifier.testTag("thermal_print_top_button")
                    ) {
                        if (isPrintingNow) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Print,
                                contentDescription = strings.editorThermalPrint
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            viewModel.persistNow()
                            onOpenSettings()
                        },
                        modifier = Modifier.testTag("editor_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = strings.cdSettings
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("editor_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = strings.cdMoreOptions
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.thermalSettingsMenu) },
                                leadingIcon = { Icon(Icons.Rounded.Print, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.persistNow()
                                    onOpenThermalPrint(state.selectedLineIndices)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.vpenSettingsMenu) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.persistNow()
                                    onOpenSettings()
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = state.customerName?.let { "${strings.linkToCustomerAction}: $it" }
                                            ?: strings.linkToCustomerAction
                                    )
                                },
                                leadingIcon = { Icon(Icons.Rounded.Link, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showLinkCustomerDialog = true
                                }
                            )
                            if (state.customerId != null) {
                                DropdownMenuItem(
                                    text = { Text(state.customerName ?: strings.openCustomerLedger) },
                                    leadingIcon = { Icon(Icons.Rounded.Person, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.persistNow()
                                        onOpenCustomer(state.customerId)
                                    }
                                )
                            }
                            if (state.dailyNotebookId != null && state.dailyDateKey != null) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            strings.linkedToDailyBadge(
                                                com.example.engine.CustomerNameNormalizer.formatDisplayDate(state.dailyDateKey)
                                            )
                                        )
                                    },
                                    leadingIcon = { Icon(Icons.Rounded.CalendarToday, null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.persistNow()
                                        onOpenDailyJournal(state.dailyNotebookId)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(strings.editorSelectLinesMode) },
                                leadingIcon = { Icon(Icons.Rounded.Checklist, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.toggleSelectLinesMode()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.editorNewPage) },
                                leadingIcon = { Icon(Icons.Rounded.Add, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val newPage = viewModel.addNewPage(latestLayout?.totalLines ?: 1)
                                    scrollToPage(newPage)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.editorCompactSpaces) },
                                leadingIcon = { Icon(Icons.Rounded.Compress, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.compactEmptyLines()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.editorResizePage) },
                                leadingIcon = { Icon(Icons.Rounded.FormatSize, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    showResizePageDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.exportPng) },
                                leadingIcon = { Icon(Icons.Rounded.Image, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val snapshot = viewModel.buildCurrentNotebookSnapshot()
                                    coroutineScope.launch {
                                        NotebookExporter.exportAndShare(
                                            context = context,
                                            notebook = snapshot,
                                            settings = settings,
                                            format = ExportFormat.PNG
                                        )
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.exportPdf) },
                                leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) },
                                onClick = {
                                    showOverflowMenu = false
                                    val snapshot = viewModel.buildCurrentNotebookSnapshot()
                                    coroutineScope.launch {
                                        NotebookExporter.exportAndShare(
                                            context = context,
                                            notebook = snapshot,
                                            settings = settings,
                                            format = ExportFormat.PDF
                                        )
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = strings.editorClearPage,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.DeleteSweep,
                                        null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showClearPageDialog = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .onGloballyPositioned { coords ->
                        rootOriginInWindow = coords.positionInRoot()
                    }
            ) {
                val availableHeight = maxHeight
                // Sleeker, tighter writing pad giving maximum space to the ruled notebook sheet
                val computedPadHeight = (availableHeight * settings.padHeightFraction.coerceIn(0.16f, 0.25f))
                    .coerceIn(104.dp, 148.dp)
                val isKeyboardMode = state.inputMode == InputMode.KEYBOARD
                val hasActionableContent = if (isKeyboardMode) {
                    state.keyboardDraft.isNotBlank()
                } else {
                    state.padStrokes.isNotEmpty()
                }
                val hasErasableContent = if (isKeyboardMode) {
                    state.keyboardDraft.isNotEmpty() || state.tokens.isNotEmpty()
                } else {
                    state.padStrokes.isNotEmpty()
                }

                // Live inline draft token rendered directly onto the ruled notebook page
                val displayTokens = remember(
                    state.tokens,
                    state.keyboardDraft,
                    state.editingInsertIndex,
                    state.activeInkColor,
                    state.activeThickness,
                    settings.liftedWordScale,
                    isKeyboardMode
                ) {
                    if (!isKeyboardMode || state.keyboardDraft.isEmpty()) {
                        state.tokens
                    } else {
                        val draftToken = TypedTextRenderer.buildTypedWordToken(
                            word = state.keyboardDraft,
                            colorName = state.activeInkColor.name,
                            thicknessName = state.activeThickness.name,
                            scaleFactor = settings.liftedWordScale
                        ).copy(id = "__inline_draft__")
                        val idx = state.editingInsertIndex
                        if (idx != null && idx in 0..state.tokens.size) {
                            state.tokens.toMutableList().apply { add(idx, draftToken) }
                        } else {
                            state.tokens + draftToken
                        }
                    }
                }

                // Invisible sentinel-backed input sink so soft keyboard types directly into the page
                if (isKeyboardMode) {
                    val sentinelText = EditorViewModel.INLINE_SENTINEL + state.keyboardDraft
                    BasicTextField(
                        value = TextFieldValue(
                            text = sentinelText,
                            selection = TextRange(sentinelText.length)
                        ),
                        onValueChange = { updated ->
                            viewModel.onInlineKeyboardInput(updated.text)
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                        singleLine = false,
                        modifier = Modifier
                            .size(1.dp)
                            .alpha(0.001f)
                            .focusRequester(inlineFocusRequester)
                            .testTag("keyboard_note_input")
                    )
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    val totalPages = latestLayout?.totalPages ?: 1
                    val currentPage = estimateCurrentPageIndex().coerceIn(0, (totalPages - 1).coerceAtLeast(0))

                    // 1. INDEPENDENT PAPER HEADER STRIP (outside & above the paper sheet — NEVER obscures words!)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paper_header_strip")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                // Page Indicator & Navigation Pill (outside paper!)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.testTag("editor_page_nav_pill")
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (totalPages > 1) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(enabled = currentPage > 0) {
                                                        scrollToPage((currentPage - 1).coerceAtLeast(0))
                                                    }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronLeft,
                                                    contentDescription = strings.cdPrevPage,
                                                    tint = if (currentPage > 0) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else MaterialTheme.colorScheme.outlineVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = strings.editorPageIndicator(currentPage + 1, totalPages),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(
                                                horizontal = if (totalPages > 1) 4.dp else 10.dp,
                                                vertical = 6.dp
                                            )
                                        )
                                        if (totalPages > 1) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(32.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(enabled = currentPage < totalPages - 1) {
                                                        scrollToPage((currentPage + 1).coerceAtMost(totalPages - 1))
                                                    }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = strings.cdNextPage,
                                                    tint = if (currentPage < totalPages - 1) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else MaterialTheme.colorScheme.outlineVariant,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Active tapped/freed line status chip (outside paper!)
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !state.isSelectLinesMode && state.activeTargetLineIndex != null,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    val activeLine = (state.activeTargetLineIndex ?: 0) + 1
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier.testTag("active_target_line_banner")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(start = 8.dp)
                                        ) {
                                            Text(
                                                text = strings.editorActiveLineHint(activeLine),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 1
                                            )
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .clickable { viewModel.clearTargetLine() }
                                                    .testTag("clear_target_line_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = strings.cancel,
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Writing direction toggle (outside paper!)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.toggleDirection() }
                                        .testTag("editor_direction_toggle")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SwapHoriz,
                                            contentDescription = strings.cdSwitchDirection,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (state.direction == WritingDirection.RTL) {
                                                strings.directionBadgeRtl
                                            } else {
                                                strings.directionBadgeLtr
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            // Non-overlapping inline print status strip (outside paper!)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = printStatus !is PrintJobStatus.Idle,
                                enter = fadeIn(),
                                exit = fadeOut()
                            ) {
                                val status = printStatus
                                val isError = status is PrintJobStatus.Error
                                Surface(
                                    color = if (isError) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("quick_print_status_banner")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                    ) {
                                        when (status) {
                                            is PrintJobStatus.Preparing -> {
                                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                                Text(strings.thermalQuickPrintSending, style = MaterialTheme.typography.labelSmall)
                                            }
                                            is PrintJobStatus.Connecting -> {
                                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                                Text(status.printerName, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                Spacer(modifier = Modifier.weight(1f))
                                                IconButton(onClick = { printerClient.requestStop() }) {
                                                    Icon(Icons.Rounded.Stop, contentDescription = strings.thermalStopButton)
                                                }
                                            }
                                            is PrintJobStatus.Sending -> {
                                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                                Text("${(status.progress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                                                Spacer(modifier = Modifier.weight(1f))
                                                IconButton(onClick = { printerClient.requestStop() }) {
                                                    Icon(Icons.Rounded.Stop, contentDescription = strings.thermalStopButton)
                                                }
                                            }
                                            is PrintJobStatus.Success -> {
                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = strings.thermalQuickPrintSuccess(status.linesCount, status.lengthMm),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            PrintJobStatus.Stopped -> {
                                                Text(strings.thermalStopButton, style = MaterialTheme.typography.labelSmall)
                                            }
                                            is PrintJobStatus.Error -> {
                                                Text(
                                                    text = status.message,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (status.isConnectionLost) {
                                                    TextButton(
                                                        onClick = { triggerInstantOneTapPrint() },
                                                        modifier = Modifier.height(48.dp)
                                                    ) {
                                                        Text(strings.thermalReconnect)
                                                    }
                                                }
                                                if (status.isPrinterMissing || status.isConnectionLost) {
                                                    TextButton(
                                                        onClick = {
                                                            printerClient.clearStatus()
                                                            onOpenThermalPrint(state.selectedLineIndices)
                                                        },
                                                        modifier = Modifier.height(48.dp)
                                                    ) {
                                                        Text(strings.thermalChangePrinter)
                                                    }
                                                }
                                                IconButton(onClick = { printerClient.clearStatus() }) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = strings.cancel,
                                                        tint = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                }
                                            }
                                            PrintJobStatus.Idle -> Unit
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // 3. MIDDLE UNOBSTRUCTED NOTEBOOK PAPER WORKSPACE (largest area, independent scroll!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .onGloballyPositioned { coords ->
                                notebookPaneOrigin = coords.positionInRoot()
                                notebookViewportHeightPx = coords.size.height.toFloat()
                            }
                    ) {
                        NotebookPaperCanvas(
                            tokens = displayTokens,
                            lineNotes = state.lineNotes,
                            direction = state.direction,
                            paperStyle = settings.paperStyle,
                            paperRuleColor = settings.paperRuleColor,
                            paperWidthScale = settings.paperWidthScale,
                            wordSpacingDp = settings.wordSpacingDp,
                            liftedWordScale = settings.liftedWordScale,
                            lineHeightScale = settings.lineHeightScale,
                            lineTouchBandScale = settings.lineTouchBandScale,
                            padReferenceHeightPx = padSize.height.toFloat().coerceAtLeast(160f),
                            selectedTokenId = state.selectedTokenId,
                            isSelectLinesMode = state.isSelectLinesMode,
                            selectedLineIndices = state.selectedLineIndices,
                            activeTargetLineIndex = state.activeTargetLineIndex,
                            editingInsertIndex = state.editingInsertIndex,
                            hiddenTokenIds = hiddenTokenIds.toSet(),
                            scrollState = notebookScrollState,
                            onCanvasWidthMeasured = { measured ->
                                if (kotlin.math.abs(notebookCanvasWidthPx - measured) > 0.5f) {
                                    notebookCanvasWidthPx = measured
                                }
                            },
                            onSheetOriginMeasured = { notebookSheetOrigin = it },
                            onLayoutComputed = { computed ->
                                if (latestLayout !== computed) {
                                    latestLayout = computed
                                }
                            },
                            onWordTapped = { tokenId ->
                                if (tokenId == "__inline_draft__") {
                                    runCatching { inlineFocusRequester.requestFocus() }
                                    keyboardController?.show()
                                } else {
                                    viewModel.selectToken(tokenId)
                                }
                            },
                            onLineTappedAtPosition = { target ->
                                viewModel.selectLineAtTap(target)
                                if (isKeyboardMode) {
                                    runCatching { inlineFocusRequester.requestFocus() }
                                    keyboardController?.show()
                                }
                            },
                            onLineToggleSelect = { lineIdx -> viewModel.toggleLineSelection(lineIdx) },
                            onOpenLineNote = { lineIdx -> lineNoteTargetIndex = lineIdx },
                            onEditSelectedWord = {
                                viewModel.editSelectedWord(
                                    padWidthPx = padSize.width.toFloat(),
                                    padHeightPx = padSize.height.toFloat()
                                )
                            },
                            onDeleteSelectedWord = { viewModel.deleteSelectedWord() },
                            onDeleteLine = { lineIdx, layout ->
                                viewModel.deleteLine(lineIdx, layout)
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // 4. SLIM, LIGHTWEIGHT NOTEBOOK ACTIONS STRIP (سطر جديد • مسافة • صفحة جديدة)
                    Surface(
                        color = if (state.isSelectLinesMode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paper_footer_strip")
                    ) {
                        if (state.isSelectLinesMode) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = strings.editorSelectedLinesCount(state.selectedLineIndices.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        latestLayout?.let { layout ->
                                            viewModel.deleteSelectedLines(layout)
                                        }
                                    },
                                    enabled = state.selectedLineIndices.isNotEmpty() && latestLayout != null,
                                    modifier = Modifier.testTag("delete_selected_lines_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.editorDeleteSelectedLines,
                                        tint = if (state.selectedLineIndices.isNotEmpty()) {
                                            MaterialTheme.colorScheme.error
                                        } else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.clearLineSelection() },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(strings.cancel)
                                }
                                Button(
                                    onClick = {
                                        viewModel.persistNow()
                                        onOpenThermalPrint(state.selectedLineIndices)
                                    },
                                    enabled = state.selectedLineIndices.isNotEmpty(),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Print, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.editorThermalPrint)
                                }
                            }
                        } else {
                            val isArabicUi = strings === ArabicStrings
                            CompositionLocalProvider(
                                LocalLayoutDirection provides if (isArabicUi) LayoutDirection.Rtl else LayoutDirection.Ltr
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 8.dp, vertical = 1.dp)
                                ) {
                                    QuickNotebookActionPill(
                                        icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                        label = strings.editorNewLine,
                                        onClick = {
                                            if (isKeyboardMode && state.keyboardDraft.isNotEmpty()) {
                                                viewModel.commitKeyboardText()
                                            }
                                            viewModel.insertNewLine()
                                        },
                                        testTag = "new_line_button"
                                    )
                                    QuickNotebookActionPill(
                                        icon = Icons.Rounded.SpaceBar,
                                        label = strings.editorExtraSpace,
                                        onClick = {
                                            if (isKeyboardMode && state.keyboardDraft.isNotEmpty()) {
                                                viewModel.commitKeyboardText()
                                            }
                                            viewModel.insertExtraSpace()
                                        },
                                        testTag = "extra_space_button"
                                    )
                                    QuickNotebookActionPill(
                                        icon = Icons.Rounded.Add,
                                        label = strings.editorNewPageShort,
                                        onClick = {
                                            if (isKeyboardMode && state.keyboardDraft.isNotEmpty()) {
                                                viewModel.commitKeyboardText()
                                            }
                                            val newPage = viewModel.addNewPage(latestLayout?.totalLines ?: 1)
                                            scrollToPage(newPage)
                                        },
                                        testTag = "quick_new_page_button"
                                    )
                                }
                            }
                        }
                    }

                    // 5. COMPACT, SMOOTH HANDWRITING PAD (hidden completely during direct in-page keyboard typing!)
                    if (!isKeyboardMode) {
                        WritingPadCanvas(
                            strokes = state.padStrokes,
                            direction = state.direction,
                            paperStyle = settings.paperStyle,
                            activeTool = state.activeTool,
                            liftProgressProvider = { liftProgressState.value },
                            isCountingDown = state.isCountingDown,
                            activeInkColor = state.activeInkColor,
                            activeThickness = state.activeThickness,
                            virtualPenSettings = settings.virtualPen,
                            onPadSizeChanged = {
                                padSize = it
                                viewModel.updatePadHeight(it.height.toFloat())
                            },
                            onTouchStart = { viewModel.onPadTouchStart() },
                            onTouchCancel = { viewModel.onPadTouchCancel() },
                            onStrokeCommit = { pts, colorName, thicknessName ->
                                viewModel.onPadStrokeCommitted(
                                    points = pts,
                                    colorName = colorName,
                                    thicknessName = thicknessName,
                                    autoLiftDelaySec = settings.autoLiftDelaySec
                                )
                            },
                            onEraseStart = { pt -> viewModel.onPadEraseStart(pt) },
                            onEraseMove = { pt -> viewModel.onPadEraseMove(pt) },
                            onEraseEnd = { viewModel.onPadEraseEnd() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(computedPadHeight)
                                .onGloballyPositioned { coords ->
                                    padOrigin = coords.positionInRoot()
                                }
                        )
                    }

                    // 6. COMPACT CIRCULAR BOTTOM TOOLBAR (القلم • لوحة المفاتيح • الألوان • الممحاة • مسح • رفع)
                    BottomEditorToolbar(
                        inputMode = state.inputMode,
                        activeTool = state.activeTool,
                        activeColor = state.activeInkColor,
                        activeThickness = state.activeThickness,
                        paperStyle = settings.paperStyle,
                        showColorsPanel = showColorsPanel,
                        hasLiftableContent = hasActionableContent,
                        hasErasableContent = hasErasableContent,
                        onSelectPen = {
                            showColorsPanel = false
                            viewModel.selectTool(DrawingTool.PEN)
                        },
                        onToggleKeyboard = {
                            showColorsPanel = false
                            viewModel.setInputMode(
                                if (isKeyboardMode) InputMode.HANDWRITING else InputMode.KEYBOARD
                            )
                        },
                        onToggleColors = {
                            showColorsPanel = !showColorsPanel
                        },
                        onSelectEraser = {
                            showColorsPanel = false
                            if (isKeyboardMode) {
                                viewModel.setInputMode(InputMode.HANDWRITING)
                                viewModel.selectTool(DrawingTool.ERASER)
                            } else if (state.activeTool == DrawingTool.ERASER) {
                                viewModel.selectTool(DrawingTool.PEN)
                            } else {
                                viewModel.selectTool(DrawingTool.ERASER)
                            }
                        },
                        onBackspace = {
                            if (isKeyboardMode) {
                                viewModel.deletePreviousForKeyboard()
                            } else {
                                viewModel.undoLastPadStroke()
                            }
                        },
                        onRequestClearAll = {
                            if (isKeyboardMode) {
                                viewModel.clearKeyboardDraft()
                            } else if (state.padStrokes.isNotEmpty()) {
                                showClearPadDialog = true
                            }
                        },
                        onLiftNow = {
                            viewModel.triggerLiftNow()
                        },
                        onSelectColor = { ink ->
                            viewModel.selectInkColor(ink)
                        },
                        onSelectThickness = { thickness ->
                            viewModel.selectThickness(thickness)
                        }
                    )
                }

                // Flying Word-Lifter Overlay
                if (flyingWords.isNotEmpty()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (flight in flyingWords) {
                            val t = flight.progress.value
                            val curLeft = lerp(flight.startRootRect.left, flight.targetRootRect.left, t)
                            val curTop = lerp(flight.startRootRect.top, flight.targetRootRect.top, t)
                            val curW = lerp(flight.startRootRect.width, flight.targetRootRect.width, t)
                            val scale = curW / flight.token.width.coerceAtLeast(1f)

                            for (stroke in flight.token.strokes) {
                                val padStrokeW = PathSmoothing.strokeWidthForPad(this, stroke.thicknessName)
                                val noteStrokeW = PathSmoothing.strokeWidthForNotebook(
                                    drawScope = this,
                                    thicknessName = stroke.thicknessName,
                                    liftedWordScale = flight.token.scaleFactor
                                )
                                val curStrokeW = lerp(padStrokeW, noteStrokeW, t)
                                PathSmoothing.drawVectorStroke(
                                    drawScope = this,
                                    stroke = stroke,
                                    paperStyle = settings.paperStyle,
                                    offsetX = curLeft,
                                    offsetY = curTop,
                                    scale = scale,
                                    strokeWidthPx = curStrokeW
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditTitleDialog) {
        var editedTitle by remember(state.title) { mutableStateOf(state.title) }
        AlertDialog(
            onDismissRequest = { showEditTitleDialog = false },
            title = { Text(strings.dialogRenameNotebookTitle) },
            text = {
                OutlinedTextField(
                    value = editedTitle,
                    onValueChange = { editedTitle = it },
                    label = { Text(strings.notebookTitleLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateTitle(editedTitle)
                        showEditTitleDialog = false
                    }
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditTitleDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showClearPadDialog) {
        AlertDialog(
            onDismissRequest = { showClearPadDialog = false },
            title = { Text(strings.editorClearPadConfirmTitle) },
            text = { Text(strings.editorClearPadConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearPadDialog = false
                        viewModel.clearPad()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_pad_button")
                ) {
                    Text(strings.editorClearPad)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearPadDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showLinkCustomerDialog) {
        PickCustomerDialog(
            customers = customersForLinking,
            currentCustomerId = state.customerId,
            onDismiss = { showLinkCustomerDialog = false },
            onSelectCustomer = { customerId, customerName ->
                showLinkCustomerDialog = false
                viewModel.linkToCustomer(customerId, customerName)
            }
        )
    }

    if (showClearPageDialog) {
        AlertDialog(
            onDismissRequest = { showClearPageDialog = false },
            title = { Text(strings.editorClearPageConfirmTitle) },
            text = { Text(strings.editorClearPageConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearPageDialog = false
                        viewModel.clearPage()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(strings.editorClearPage)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearPageDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showResizePageDialog) {
        AlertDialog(
            onDismissRequest = { showResizePageDialog = false },
            title = { Text(strings.editorResizePageTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.editorResizePageDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        WordSizePreset.entries.forEach { preset ->
                            val label = when (preset) {
                                WordSizePreset.SMALL -> strings.wordSizeSmall
                                WordSizePreset.MEDIUM -> strings.wordSizeMedium
                                WordSizePreset.LARGE -> strings.wordSizeLarge
                            }
                            Button(
                                onClick = {
                                    viewModel.resizeAllTokens(preset.scale)
                                    showResizePageDialog = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("resize_page_${preset.name}")
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showResizePageDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    lineNoteTargetIndex?.let { lineIdx ->
        var noteText by remember(lineIdx, state.lineNotes) {
            mutableStateOf(state.lineNotes[lineIdx].orEmpty())
        }
        AlertDialog(
            onDismissRequest = { lineNoteTargetIndex = null },
            title = { Text(strings.editorLineNoteDialogTitle(lineIdx + 1)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        placeholder = { Text(strings.editorLineNoteHint) },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("line_note_input")
                    )
                    Text(
                        text = strings.editorLineNoteDisclaimer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            latestLayout?.let { layout ->
                                viewModel.deleteLine(lineIdx, layout)
                            }
                            lineNoteTargetIndex = null
                        },
                        enabled = latestLayout != null,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dialog_delete_line_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.editorDeleteLine,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveLineNote(lineIdx, noteText)
                        lineNoteTargetIndex = null
                    }
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { lineNoteTargetIndex = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun QuickNotebookActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            shadowElevation = 0.5.dp,
            modifier = Modifier
                .border(
                    width = 0.8.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomEditorToolbar(
    inputMode: InputMode,
    activeTool: DrawingTool,
    activeColor: InkColor,
    activeThickness: StrokeThickness,
    paperStyle: PaperStyle,
    showColorsPanel: Boolean,
    hasLiftableContent: Boolean,
    hasErasableContent: Boolean,
    onSelectPen: () -> Unit,
    onToggleKeyboard: () -> Unit,
    onToggleColors: () -> Unit,
    onSelectEraser: () -> Unit,
    onBackspace: () -> Unit,
    onRequestClearAll: () -> Unit,
    onLiftNow: () -> Unit,
    onSelectColor: (InkColor) -> Unit,
    onSelectThickness: (StrokeThickness) -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabicUi = strings === ArabicStrings
    val isKeyboardMode = inputMode == InputMode.KEYBOARD
    val isPenSelected = !isKeyboardMode && activeTool == DrawingTool.PEN && !showColorsPanel
    val isEraserSelected = !isKeyboardMode && activeTool == DrawingTool.ERASER

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bottom_editor_toolbar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact expandable ink color & thickness strip (never overlaps writing pad)
            AnimatedVisibility(
                visible = showColorsPanel,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("colors_picker_strip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        InkColor.entries.forEach { ink ->
                            val isSelected = ink == activeColor
                            val swatchColor = ink.colorForPaper(paperStyle)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectColor(ink) }
                                    .testTag("color_swatch_${ink.name}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(if (isSelected) 24.dp else 18.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.secondary
                                            } else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = ink.displayName,
                                            tint = if (paperStyle == PaperStyle.DARK_PAPER && ink == InkColor.BLACK) {
                                                Color(0xFF171C26)
                                            } else Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .width(1.dp)
                                .height(18.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )

                        StrokeThickness.entries.forEach { thickness ->
                            val isSelected = thickness == activeThickness
                            val dotSize = when (thickness) {
                                StrokeThickness.THIN -> 5.dp
                                StrokeThickness.MEDIUM -> 8.dp
                                StrokeThickness.THICK -> 12.dp
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { onSelectThickness(thickness) }
                                    .testTag("thickness_${thickness.name}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent
                                        )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(dotSize)
                                            .clip(CircleShape)
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Sleek, tiny circular tool row: القلم • لوحة المفاتيح • الألوان • الممحاة • مسح • رفع
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabicUi) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    CompactCircleToolButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = strings.editorPenTool,
                        selected = isPenSelected,
                        containerColor = if (isPenSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        iconTint = if (isPenSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = onSelectPen,
                        testTag = "tool_pen_button"
                    )
                    CompactCircleToolButton(
                        icon = Icons.Rounded.Keyboard,
                        contentDescription = strings.editorKeyboardMode,
                        selected = isKeyboardMode,
                        containerColor = if (isKeyboardMode) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        iconTint = if (isKeyboardMode) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = onToggleKeyboard,
                        testTag = "tool_keyboard_button"
                    )
                    CompactCircleToolButton(
                        icon = Icons.Rounded.Palette,
                        contentDescription = strings.editorColorsTool,
                        selected = showColorsPanel,
                        containerColor = if (showColorsPanel) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        iconTint = activeColor.colorForPaper(paperStyle),
                        showColorDot = true,
                        dotColor = activeColor.colorForPaper(paperStyle),
                        onClick = onToggleColors,
                        testTag = "tool_colors_button"
                    )
                    CompactCircleToolButton(
                        icon = Icons.Rounded.AutoFixNormal,
                        contentDescription = strings.editorEraserTool,
                        selected = isEraserSelected,
                        containerColor = if (isEraserSelected) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        iconTint = if (isEraserSelected) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = onSelectEraser,
                        onLongClick = if (!isKeyboardMode && hasErasableContent) onRequestClearAll else null,
                        testTag = "tool_eraser_button"
                    )
                    CompactCircleToolButton(
                        icon = Icons.AutoMirrored.Rounded.Backspace,
                        contentDescription = strings.editorDeleteTool,
                        selected = false,
                        enabled = hasErasableContent,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        iconTint = if (hasErasableContent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        onClick = onBackspace,
                        onLongClick = if (hasErasableContent) onRequestClearAll else null,
                        testTag = "clear_pad_button"
                    )
                    CompactCircleToolButton(
                        icon = Icons.Rounded.ArrowUpward,
                        contentDescription = if (isKeyboardMode) strings.keyboardAddButton else strings.editorLiftNow,
                        selected = hasLiftableContent,
                        enabled = hasLiftableContent,
                        containerColor = if (hasLiftableContent) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        iconTint = if (hasLiftableContent) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                        },
                        elevationDp = if (hasLiftableContent) 2 else 0,
                        onClick = onLiftNow,
                        testTag = "lift_now_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactCircleToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    selected: Boolean,
    containerColor: Color,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    showColorDot: Boolean = false,
    dotColor: Color = Color.Black,
    elevationDp: Int = 1
) {
    val touchModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            onClick = onClick,
            onLongClick = onLongClick
        )
    } else {
        Modifier.clickable(
            enabled = enabled,
            onClick = onClick
        )
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .then(touchModifier)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            shadowElevation = if (selected) (elevationDp + 1).dp else elevationDp.dp,
            tonalElevation = 1.dp,
            modifier = Modifier
                .size(34.dp)
                .then(
                    if (selected && elevationDp == 0) {
                        Modifier.border(1.2.dp, iconTint.copy(alpha = 0.45f), CircleShape)
                    } else if (selected) {
                        Modifier.border(1.dp, iconTint.copy(alpha = 0.30f), CircleShape)
                    } else {
                        Modifier.border(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), CircleShape)
                    }
                )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp)
                )
                if (showColorDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                    )
                }
            }
        }
    }
}

