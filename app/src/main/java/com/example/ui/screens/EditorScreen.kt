package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.example.engine.ExportFormat
import com.example.engine.NotebookExporter
import com.example.engine.NotebookLayoutEngine
import com.example.engine.PathSmoothing
import com.example.model.AppSettings
import com.example.model.InkColor
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.WritingDirection
import com.example.ui.components.NotebookPaperCanvas
import com.example.ui.components.WritingPadCanvas
import com.example.ui.theme.LocalAppStrings
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.EditorViewModel
import com.example.ui.viewmodel.LiftWordEvent
import kotlinx.coroutines.flow.collectLatest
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
    viewModel: EditorViewModel,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val notebookScrollState = rememberScrollState()

    var showEditTitleDialog by remember { mutableStateOf(false) }
    var showExportMenu by remember { mutableStateOf(false) }

    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var notebookPaneOrigin by remember { mutableStateOf(Offset.Zero) }
    var notebookViewportHeightPx by remember { mutableFloatStateOf(0f) }
    var notebookCanvasWidthPx by remember { mutableFloatStateOf(0f) }

    var padOrigin by remember { mutableStateOf(Offset.Zero) }
    var padSize by remember { mutableStateOf(IntSize(800, 320)) }

    val flyingWords = remember { mutableStateListOf<FlyingWordState>() }
    val hiddenTokenIds = remember { mutableStateListOf<String>() }

    LaunchedEffect(viewModel) {
        viewModel.liftEvents.collectLatest { event: LiftWordEvent ->
            val lineHeightPx = with(density) {
                NotebookLayoutEngine.lineHeightDpForPaper(settings.paperStyle).dp.toPx()
            }
            val topPaddingPx = with(density) { 18.dp.toPx() }
            val horizontalPaddingPx = with(density) { 26.dp.toPx() }
            val wordSpacingPx = with(density) { settings.wordSpacingDp.dp.toPx() }
            val padHeightRef = padSize.height.toFloat().coerceAtLeast(180f)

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
                val targetScroll = (placedTarget.rect.bottom - notebookViewportHeightPx + lineHeightPx * 1.2f)
                    .toInt()
                    .coerceAtLeast(0)
                val needsScroll =
                    placedTarget.rect.bottom > notebookScrollState.value + notebookViewportHeightPx - lineHeightPx * 0.4f ||
                        placedTarget.rect.top < notebookScrollState.value
                val scrollOffset = if (needsScroll) {
                    launch {
                        notebookScrollState.animateScrollTo(targetScroll)
                    }
                    targetScroll.toFloat()
                } else {
                    notebookScrollState.value.toFloat()
                }

                val startRect = Rect(
                    left = padOrigin.x - rootOriginInWindow.x + event.sourcePadRect.left,
                    top = padOrigin.y - rootOriginInWindow.y + event.sourcePadRect.top,
                    right = padOrigin.x - rootOriginInWindow.x + event.sourcePadRect.right,
                    bottom = padOrigin.y - rootOriginInWindow.y + event.sourcePadRect.bottom
                )

                val endRect = Rect(
                    left = notebookPaneOrigin.x - rootOriginInWindow.x + placedTarget.rect.left,
                    top = notebookPaneOrigin.y - rootOriginInWindow.y + placedTarget.rect.top - scrollOffset,
                    right = notebookPaneOrigin.x - rootOriginInWindow.x + placedTarget.rect.right,
                    bottom = notebookPaneOrigin.y - rootOriginInWindow.y + placedTarget.rect.bottom - scrollOffset
                )

                hiddenTokenIds.add(event.token.id)
                val animState = FlyingWordState(
                    token = event.token,
                    startRootRect = startRect,
                    targetRootRect = endRect
                )
                flyingWords.add(animState)

                launch {
                    animState.progress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
                    )
                    hiddenTokenIds.remove(event.token.id)
                    flyingWords.remove(animState)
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
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("editor_title_button")
                    ) {
                        Text(
                            text = state.title.ifBlank { strings.appName },
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = strings.cdEditTitle,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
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
                    Box {
                        IconButton(
                            onClick = { showExportMenu = true },
                            modifier = Modifier.testTag("export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = strings.editorExport
                            )
                        }
                        DropdownMenu(
                            expanded = showExportMenu,
                            onDismissRequest = { showExportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(strings.exportPng) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Image, contentDescription = null)
                                },
                                onClick = {
                                    showExportMenu = false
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
                                leadingIcon = {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                },
                                onClick = {
                                    showExportMenu = false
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
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        // Keep pixel-based overlay in absolute LTR coordinates for accurate flying word animation
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .onGloballyPositioned { coords ->
                        rootOriginInWindow = coords.positionInRoot()
                    }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top 70% Ruled Notebook Canvas + Quick Line/Space controls
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.67f)
                            .onGloballyPositioned { coords ->
                                notebookPaneOrigin = coords.positionInRoot()
                                notebookViewportHeightPx = coords.size.height.toFloat()
                            }
                    ) {
                        NotebookPaperCanvas(
                            tokens = state.tokens,
                            direction = state.direction,
                            paperStyle = settings.paperStyle,
                            wordSpacingDp = settings.wordSpacingDp,
                            liftedWordScale = settings.liftedWordScale,
                            padReferenceHeightPx = padSize.height.toFloat().coerceAtLeast(180f),
                            selectedTokenId = state.selectedTokenId,
                            hiddenTokenIds = hiddenTokenIds.toSet(),
                            scrollState = notebookScrollState,
                            onCanvasWidthMeasured = { notebookCanvasWidthPx = it },
                            onWordTapped = { tokenId -> viewModel.selectToken(tokenId) },
                            onEditSelectedWord = {
                                viewModel.editSelectedWord(
                                    padWidthPx = padSize.width.toFloat(),
                                    padHeightPx = padSize.height.toFloat()
                                )
                            },
                            onDeleteSelectedWord = { viewModel.deleteSelectedWord() }
                        )

                        // Place direction toggle opposite the writing margin (TopLeft for RTL, TopRight for LTR)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            tonalElevation = 2.dp,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(
                                    if (state.direction == WritingDirection.RTL) {
                                        AbsoluteAlignment.TopLeft
                                    } else {
                                        AbsoluteAlignment.TopRight
                                    }
                                )
                                .padding(10.dp)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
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
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (state.direction == WritingDirection.RTL) {
                                        strings.directionBadgeRtl
                                    } else {
                                        strings.directionBadgeLtr
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        // Quick Action Buttons: New Line (Enter) and Extra Space
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(
                                    if (state.direction == WritingDirection.RTL) {
                                        AbsoluteAlignment.BottomLeft
                                    } else {
                                        AbsoluteAlignment.BottomRight
                                    }
                                )
                                .padding(10.dp)
                        ) {
                            QuickNotebookActionPill(
                                icon = Icons.Rounded.SpaceBar,
                                label = strings.editorExtraSpace,
                                onClick = { viewModel.insertExtraSpace() },
                                testTag = "extra_space_button"
                            )
                            QuickNotebookActionPill(
                                icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
                                label = strings.editorNewLine,
                                onClick = { viewModel.insertNewLine() },
                                testTag = "new_line_button"
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Middle Drawing Toolbar
                    DrawingToolbar(
                        activeColor = state.activeInkColor,
                        activeThickness = state.activeThickness,
                        paperStyle = settings.paperStyle,
                        hasPadStrokes = state.padStrokes.isNotEmpty(),
                        onSelectColor = { viewModel.selectInkColor(it) },
                        onSelectThickness = { viewModel.selectThickness(it) },
                        onClearPad = { viewModel.clearPad() },
                        onLiftNow = { viewModel.triggerLiftNow() }
                    )

                    // Bottom 30% Magnified Writing Pad
                    WritingPadCanvas(
                        strokes = state.padStrokes,
                        direction = state.direction,
                        paperStyle = settings.paperStyle,
                        liftProgress = state.liftProgress,
                        isCountingDown = state.isCountingDown,
                        onPadSizeChanged = {
                            padSize = it
                            viewModel.updatePadHeight(it.height.toFloat())
                        },
                        onStrokeStart = { pt -> viewModel.onPadStrokeStart(pt) },
                        onStrokeMove = { pt -> viewModel.onPadStrokeMove(pt) },
                        onStrokeEnd = { viewModel.onPadStrokeEnd(settings.autoLiftDelaySec) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.33f)
                            .onGloballyPositioned { coords ->
                                padOrigin = coords.positionInRoot()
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
                                    liftedWordScale = settings.liftedWordScale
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
}

@Composable
private fun QuickNotebookActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        shadowElevation = 3.dp,
        tonalElevation = 2.dp,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DrawingToolbar(
    activeColor: InkColor,
    activeThickness: StrokeThickness,
    paperStyle: PaperStyle,
    hasPadStrokes: Boolean,
    onSelectColor: (InkColor) -> Unit,
    onSelectThickness: (StrokeThickness) -> Unit,
    onClearPad: () -> Unit,
    onLiftNow: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            val isWide = maxWidth >= 520.dp

            val colorSwatches: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkColor.entries.forEach { ink ->
                        val isSelected = ink == activeColor
                        val swatchColor = ink.colorForPaper(paperStyle)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectColor(ink) }
                                .testTag("color_swatch_${ink.name}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(if (isSelected) 28.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                        shape = CircleShape
                                    )
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = ink.displayName,
                                        tint = if (paperStyle == PaperStyle.DARK_PAPER && ink == InkColor.BLACK) {
                                            Color(0xFF171C26)
                                        } else {
                                            Color.White
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val thicknessPicker: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StrokeThickness.entries.forEach { thickness ->
                        val isSelected = thickness == activeThickness
                        val dotSize = when (thickness) {
                            StrokeThickness.THIN -> 6.dp
                            StrokeThickness.MEDIUM -> 10.dp
                            StrokeThickness.THICK -> 15.dp
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectThickness(thickness) }
                                .testTag("thickness_${thickness.name}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(dotSize)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }

            val actionButtons: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onClearPad,
                        enabled = hasPadStrokes,
                        modifier = Modifier.testTag("clear_pad_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Backspace,
                            contentDescription = strings.editorClearPad
                        )
                    }

                    Button(
                        onClick = onLiftNow,
                        enabled = hasPadStrokes,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("lift_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.editorLiftNow,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }

            if (isWide) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    colorSwatches()
                    thicknessPicker()
                    actionButtons()
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        colorSwatches()
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(22.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                        thicknessPicker()
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = strings.editorClearPad.takeIf { hasPadStrokes }
                                ?: if (strings.editorLiftNow == "رفع الآن") "اختر اللون والسمك" else "Ink & stroke",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        actionButtons()
                    }
                }
            }
        }
    }
}
