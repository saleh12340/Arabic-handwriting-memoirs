package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.engine.LineHitTester
import com.example.engine.LineTapTarget
import com.example.engine.NotebookLayoutEngine
import com.example.engine.NotebookLayoutResult
import com.example.engine.PaperBackgroundRenderer
import com.example.engine.PathSmoothing
import com.example.engine.TypedTextRenderer
import com.example.model.LiftedToken
import com.example.model.PaperRuleColor
import com.example.model.PaperStyle
import com.example.model.WritingDirection
import com.example.ui.theme.LocalAppStrings
import kotlin.math.roundToInt

/**
 * Centered real-paper notebook sheet with equal visible left and right margins,
 * desk backdrop, responsive width, and center-anchored pinch zoom.
 */
@Composable
fun NotebookPaperCanvas(
    tokens: List<LiftedToken>,
    lineNotes: Map<Int, String>,
    direction: WritingDirection,
    paperStyle: PaperStyle,
    paperRuleColor: PaperRuleColor = PaperRuleColor.CLASSIC_BLUE,
    paperWidthScale: Float = 0.84f,
    wordSpacingDp: Float,
    liftedWordScale: Float,
    lineHeightScale: Float,
    lineTouchBandScale: Float = 1.0f,
    padReferenceHeightPx: Float,
    selectedTokenId: String?,
    isSelectLinesMode: Boolean,
    selectedLineIndices: Set<Int>,
    activeTargetLineIndex: Int? = null,
    editingInsertIndex: Int? = null,
    hiddenTokenIds: Set<String>,
    scrollState: ScrollState,
    onCanvasWidthMeasured: (Float) -> Unit,
    onSheetOriginMeasured: (Offset) -> Unit = {},
    onLayoutComputed: (NotebookLayoutResult) -> Unit = {},
    onWordTapped: (String?) -> Unit,
    onEmptyLineTapped: (Int, NotebookLayoutResult) -> Unit = { _, _ -> },
    onLineTappedAtPosition: (LineTapTarget) -> Unit = { _ -> },
    onLineToggleSelect: (Int) -> Unit,
    onOpenLineNote: (Int) -> Unit,
    onEditSelectedWord: () -> Unit,
    onDeleteSelectedWord: () -> Unit,
    onDeleteLine: (Int, NotebookLayoutResult) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val lineHeightDp = NotebookLayoutEngine.lineHeightDpForPaper(paperStyle, lineHeightScale)
    val lineHeightPx = with(density) { lineHeightDp.dp.toPx() }
    val topPaddingPx = with(density) { 12.dp.toPx() }
    val horizontalPaddingPx = with(density) { 24.dp.toPx() }
    val wordSpacingPx = with(density) { wordSpacingDp.dp.toPx() }
    val tapSlopPx = with(density) { 5.dp.toPx() }

    // Center-anchored zoom state: keeps page horizontally centered while zooming
    var zoomScale by remember { mutableFloatStateOf(1f) }
    val transformState = rememberTransformableState { zoomChange, _, _ ->
        if (zoomChange.isFinite() && zoomChange > 0f) {
            zoomScale = (zoomScale * zoomChange).coerceIn(0.80f, 1.75f)
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "cursorPulse")
    val cursorAlpha by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursorAlpha"
    )

    val selectionColor = MaterialTheme.colorScheme.secondary
    val lineHighlightColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    val cursorColor = if (paperStyle == PaperStyle.DARK_PAPER) {
        Color(0xFFE4B45C)
    } else {
        MaterialTheme.colorScheme.primary
    }

    // Distinct workspace backdrop so the centered paper sheet clearly stands apart on both sides
    val deskBackdropColor = if (paperStyle == PaperStyle.DARK_PAPER) {
        Color(0xFF0D1117)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val sheetBorderColor = if (paperStyle == PaperStyle.DARK_PAPER) {
        Color(0xFF2B3548)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(deskBackdropColor)
                .transformable(state = transformState)
                .testTag("notebook_workspace_backdrop")
        ) {
            // Compact, medium-sized, horizontally centered notebook sheet with balanced margins on ALL sides
            val clampedWidthScale = paperWidthScale.coerceIn(0.68f, 0.96f)
            val minSideMarginDp = when {
                maxWidth >= 900.dp -> 64.dp
                maxWidth >= 600.dp -> 40.dp
                else -> 22.dp
            }
            val availableWidth = (maxWidth - minSideMarginDp * 2).coerceAtLeast(220.dp)
            val scaledWidth = (availableWidth * clampedWidthScale).coerceAtLeast(220.dp)
            val sheetWidthDp = minOf(scaledWidth, 560.dp * clampedWidthScale.coerceAtLeast(0.82f))
            val sheetWidthPx = with(density) { sheetWidthDp.toPx() }
            val viewportHeightPx = with(density) { maxHeight.toPx() }

            val layout: NotebookLayoutResult = remember(
                tokens,
                direction,
                sheetWidthPx,
                lineHeightPx,
                topPaddingPx,
                horizontalPaddingPx,
                wordSpacingPx,
                liftedWordScale,
                padReferenceHeightPx
            ) {
                NotebookLayoutEngine.layoutTokens(
                    tokens = tokens,
                    direction = direction,
                    canvasWidthPx = sheetWidthPx,
                    lineHeightPx = lineHeightPx,
                    topPaddingPx = topPaddingPx,
                    horizontalPaddingPx = horizontalPaddingPx,
                    wordSpacingPx = wordSpacingPx,
                    liftedWordScale = liftedWordScale,
                    padReferenceHeightPx = padReferenceHeightPx
                )
            }

            SideEffect {
                onCanvasWidthMeasured(sheetWidthPx)
                onLayoutComputed(layout)
            }

            val minLinesForViewport = (viewportHeightPx / lineHeightPx).toInt() + 1
            val maxTargetLine = activeTargetLineIndex ?: 0
            val totalLines = maxOf(layout.totalLines + 4, maxTargetLine + 3, minLinesForViewport)
            val totalCanvasHeightDp = with(density) { (topPaddingPx + totalLines * lineHeightPx + 14.dp.toPx()).toDp() }
            val nonEmptyLines = remember(layout) {
                layout.placedWords.map { it.lineIndex }.distinct().sorted()
            }
            val selectedPlaced = remember(layout, selectedTokenId) {
                layout.placedWords.firstOrNull { it.token.id == selectedTokenId }
            }

            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(vertical = 14.dp)
            ) {
                // Centered physical-paper notebook sheet with full visible borders & balanced margins
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PaperBackgroundRenderer.backgroundColor(paperStyle),
                    border = BorderStroke(1.dp, sheetBorderColor),
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .width(sheetWidthDp)
                        .height(totalCanvasHeightDp)
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            // Center horizontally so zooming never shifts the sheet off-center
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                        .onGloballyPositioned { coords ->
                            onSheetOriginMeasured(coords.positionInRoot())
                        }
                        .testTag("notebook_centered_sheet")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(
                                    layout,
                                    tokens,
                                    direction,
                                    selectedTokenId,
                                    isSelectLinesMode,
                                    nonEmptyLines,
                                    totalLines,
                                    lineTouchBandScale,
                                    sheetWidthPx
                                ) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (kotlin.math.abs(zoomScale - 1f) > 0.02f) {
                                                zoomScale = 1f
                                            }
                                        },
                                        onTap = { tapOffset ->
                                            val tappedLine = LineHitTester.resolveTappedLine(
                                                tapY = tapOffset.y,
                                                topPaddingPx = topPaddingPx,
                                                lineHeightPx = lineHeightPx,
                                                maxLineCount = totalLines,
                                                touchBandScale = lineTouchBandScale
                                            )

                                            if (isSelectLinesMode) {
                                                if (tappedLine != null && tappedLine in nonEmptyLines) {
                                                    onLineToggleSelect(tappedLine)
                                                }
                                                return@detectTapGestures
                                            }

                                            // Check direct word hit first (tight slop so tapping between words chooses the line slot!)
                                            val hit = layout.placedWords.lastOrNull { placed ->
                                                val expanded = Rect(
                                                    left = placed.rect.left - tapSlopPx,
                                                    top = placed.rect.top - tapSlopPx,
                                                    right = placed.rect.right + tapSlopPx,
                                                    bottom = placed.rect.bottom + tapSlopPx
                                                )
                                                expanded.contains(tapOffset)
                                            }
                                            if (hit != null) {
                                                onWordTapped(hit.token.id)
                                                return@detectTapGestures
                                            }

                                            // Deselect active word menu cleanly if user tapped blank paper
                                            if (selectedTokenId != null) {
                                                onWordTapped(null)
                                            }

                                            // Wide, accurate line hit-testing (supports empty/freed lines & start/middle/end of line!)
                                            if (tappedLine != null) {
                                                val target = LineHitTester.resolveInsertionTarget(
                                                    tapX = tapOffset.x,
                                                    lineIndex = tappedLine,
                                                    direction = direction,
                                                    tokens = tokens,
                                                    layout = layout,
                                                    canvasWidthPx = sheetWidthPx,
                                                    horizontalPaddingPx = horizontalPaddingPx,
                                                    wordSpacingPx = wordSpacingPx
                                                )
                                                onLineTappedAtPosition(target)
                                                if (target.isEmptyLine) {
                                                    onEmptyLineTapped(target.lineIndex, layout)
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag("notebook_canvas")
                        ) {
                            PaperBackgroundRenderer.drawPaperLines(
                                drawScope = this,
                                paperStyle = paperStyle,
                                direction = direction,
                                lineHeightPx = lineHeightPx,
                                topPaddingPx = topPaddingPx,
                                horizontalPaddingPx = horizontalPaddingPx,
                                ruleColorPreset = paperRuleColor
                            )

                            // Highlight selected lines for thermal printing / bulk deletion
                            for (lineIdx in selectedLineIndices) {
                                val lineTop = topPaddingPx + lineIdx * lineHeightPx
                                drawRect(
                                    color = lineHighlightColor,
                                    topLeft = Offset(0f, lineTop),
                                    size = Size(size.width, lineHeightPx)
                                )
                            }

                            // Subtle active line band feedback (keeps visible horizontal rule crisp and thin!)
                            if (!isSelectLinesMode && activeTargetLineIndex != null && activeTargetLineIndex >= 0) {
                                val targetTop = topPaddingPx + activeTargetLineIndex * lineHeightPx
                                drawRect(
                                    color = cursorColor.copy(alpha = 0.08f),
                                    topLeft = Offset(0f, targetTop),
                                    size = Size(size.width, lineHeightPx)
                                )
                            }

                            // Active insertion cursor computed live from layout + editingInsertIndex
                            if (!isSelectLinesMode) {
                                val targetLine = activeTargetLineIndex
                                val (cx, topY, bottomY) = if (targetLine != null && targetLine >= 0) {
                                    val anchorX = LineHitTester.computeCursorXForInsertion(
                                        targetLineIndex = targetLine,
                                        insertTokenIndex = editingInsertIndex,
                                        direction = direction,
                                        layout = layout,
                                        canvasWidthPx = size.width,
                                        horizontalPaddingPx = horizontalPaddingPx,
                                        wordSpacingPx = wordSpacingPx
                                    )
                                    val lineTop = topPaddingPx + targetLine * lineHeightPx
                                    Triple(anchorX, lineTop + lineHeightPx * 0.18f, lineTop + lineHeightPx * 0.80f)
                                } else {
                                    val cursor = layout.cursorAnchor
                                    Triple(cursor.x, cursor.topY, cursor.bottomY)
                                }
                                drawLine(
                                    color = cursorColor.copy(alpha = cursorAlpha),
                                    start = Offset(cx, topY),
                                    end = Offset(cx, bottomY),
                                    strokeWidth = 2.4.dp.toPx()
                                )
                            }

                            // Draw lifted vector words
                            for (placed in layout.placedWords) {
                                if (placed.token.id in hiddenTokenIds) continue
                                val isSelected = placed.token.id == selectedTokenId

                                if (isSelected) {
                                    val pad = 4.dp.toPx()
                                    drawRoundRect(
                                        color = selectionColor.copy(alpha = 0.14f),
                                        topLeft = Offset(placed.rect.left - pad, placed.rect.top - pad),
                                        size = Size(placed.rect.width + pad * 2, placed.rect.height + pad * 2),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                                    )
                                    drawRoundRect(
                                        color = selectionColor,
                                        topLeft = Offset(placed.rect.left - pad, placed.rect.top - pad),
                                        size = Size(placed.rect.width + pad * 2, placed.rect.height + pad * 2),
                                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                        style = Stroke(width = 1.6.dp.toPx())
                                    )
                                }

                                if (placed.token.isTypedText) {
                                    TypedTextRenderer.drawTypedTokenOnComposeCanvas(
                                        drawScope = this,
                                        token = placed.token,
                                        left = placed.rect.left,
                                        top = placed.rect.top,
                                        height = placed.rect.height,
                                        scale = placed.scale,
                                        paperStyle = paperStyle
                                    )
                                } else {
                                    for (stroke in placed.token.strokes) {
                                        val strokeW = PathSmoothing.strokeWidthForNotebook(
                                            drawScope = this,
                                            thicknessName = stroke.thicknessName,
                                            liftedWordScale = placed.token.scaleFactor
                                        )
                                        PathSmoothing.drawVectorStroke(
                                            drawScope = this,
                                            stroke = stroke,
                                            paperStyle = paperStyle,
                                            offsetX = placed.rect.left,
                                            offsetY = placed.rect.top,
                                            scale = placed.scale,
                                            strokeWidthPx = strokeW
                                        )
                                    }
                                }
                            }
                        }

                        // Compact margin indicators for non-empty lines
                        for (lineIdx in nonEmptyLines) {
                            val lineCenterY = topPaddingPx + lineIdx * lineHeightPx + lineHeightPx * 0.48f
                            val badgeX = if (direction == WritingDirection.RTL) {
                                sheetWidthPx - with(density) { 21.dp.toPx() }
                            } else {
                                with(density) { 3.dp.toPx() }
                            }
                            val hasNote = !lineNotes[lineIdx].isNullOrBlank()
                            val isLineSelected = lineIdx in selectedLineIndices

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .offset {
                                        val safeX = if (badgeX.isFinite()) badgeX.roundToInt() else 0
                                        val rawY = lineCenterY - with(density) { 12.dp.toPx() }
                                        val safeY = if (rawY.isFinite()) rawY.roundToInt() else 0
                                        IntOffset(safeX, safeY)
                                    }
                                    .minimumInteractiveComponentSize()
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (isSelectLinesMode) {
                                            onLineToggleSelect(lineIdx)
                                        } else {
                                            onOpenLineNote(lineIdx)
                                        }
                                    }
                            ) {
                                if (isSelectLinesMode) {
                                    Icon(
                                        imageVector = if (isLineSelected) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Rounded.RadioButtonUnchecked
                                        },
                                        contentDescription = "Select line ${lineIdx + 1}",
                                        tint = if (isLineSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outline
                                        },
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else if (hasNote) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.secondary)
                                    )
                                } else {
                                    Text(
                                        text = "${lineIdx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    )
                                }
                            }
                        }

                        // Floating mini-menu anchored near the selected word inside the sheet
                        val sheetHeightPx = with(density) { totalCanvasHeightDp.roundToPx() }
                        val maxMenuWidthDp = (sheetWidthDp - 12.dp).coerceAtLeast(160.dp)
                        var measuredMenuWidthPx by remember {
                            mutableIntStateOf(with(density) { minOf(280.dp, maxMenuWidthDp).roundToPx() })
                        }
                        var measuredMenuHeightPx by remember {
                            mutableIntStateOf(with(density) { 48.dp.roundToPx() })
                        }
                        AnimatedVisibility(
                            visible = selectedPlaced != null && !isSelectLinesMode,
                            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(150)),
                            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.9f, animationSpec = tween(120)),
                            modifier = Modifier.offset {
                                val target = selectedPlaced
                                if (target == null) {
                                    IntOffset.Zero
                                } else {
                                    val marginPx = with(density) { 6.dp.roundToPx() }
                                    val gapPx = with(density) { 8.dp.roundToPx() }
                                    val (clampedX, clampedY) = LineHitTester.computeClampedMenuOffset(
                                        targetCenterX = target.rect.center.x,
                                        targetTop = target.rect.top,
                                        targetBottom = target.rect.bottom,
                                        sheetWidthPx = sheetWidthPx.roundToInt(),
                                        sheetHeightPx = sheetHeightPx,
                                        menuWidthPx = measuredMenuWidthPx,
                                        menuHeightPx = measuredMenuHeightPx,
                                        marginPx = marginPx,
                                        gapPx = gapPx,
                                        scrollY = scrollState.value
                                    )
                                    IntOffset(clampedX, clampedY)
                                }
                            }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 8.dp,
                                tonalElevation = 4.dp,
                                modifier = Modifier
                                    .widthIn(max = maxMenuWidthDp)
                                    .onSizeChanged { measured ->
                                        if (measured.width > 0) measuredMenuWidthPx = measured.width
                                        if (measured.height > 0) measuredMenuHeightPx = measured.height
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onEditSelectedWord)
                                            .height(48.dp)
                                            .padding(horizontal = 8.dp)
                                            .testTag("edit_word_action")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = strings.editorEditWord,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = strings.editorEditWord,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    if (selectedPlaced != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onOpenLineNote(selectedPlaced.lineIndex) }
                                                .size(48.dp)
                                                .testTag("line_note_action")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tag,
                                                contentDescription = strings.editorLineNote,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onDeleteLine(selectedPlaced.lineIndex, layout) }
                                                .size(48.dp)
                                                .testTag("delete_line_action")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteSweep,
                                                contentDescription = strings.editorDeleteLine,
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onDeleteSelectedWord)
                                            .height(48.dp)
                                            .padding(horizontal = 8.dp)
                                            .testTag("delete_word_action")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = strings.editorDeleteWord,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = strings.delete,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Zoom reset chip (only visible when zoomed away from 100%)
            AnimatedVisibility(
                visible = kotlin.math.abs(zoomScale - 1f) > 0.03f,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { zoomScale = 1f }
                        .testTag("reset_zoom_pill")
                ) {
                    Text(
                        text = "${(zoomScale * 100).roundToInt()}% • ${strings.thermalResetZoom}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
