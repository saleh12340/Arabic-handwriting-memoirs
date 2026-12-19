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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.engine.NotebookLayoutEngine
import com.example.engine.NotebookLayoutResult
import com.example.engine.PaperBackgroundRenderer
import com.example.engine.PathSmoothing
import com.example.model.LiftedToken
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
    wordSpacingDp: Float,
    liftedWordScale: Float,
    lineHeightScale: Float,
    padReferenceHeightPx: Float,
    selectedTokenId: String?,
    isSelectLinesMode: Boolean,
    selectedLineIndices: Set<Int>,
    activeTargetLineIndex: Int? = null,
    hiddenTokenIds: Set<String>,
    scrollState: ScrollState,
    onCanvasWidthMeasured: (Float) -> Unit,
    onSheetOriginMeasured: (Offset) -> Unit = {},
    onLayoutComputed: (NotebookLayoutResult) -> Unit = {},
    onWordTapped: (String?) -> Unit,
    onEmptyLineTapped: (Int, NotebookLayoutResult) -> Unit = { _, _ -> },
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
    val topPaddingPx = with(density) { 10.dp.toPx() }
    val horizontalPaddingPx = with(density) { 26.dp.toPx() }
    val wordSpacingPx = with(density) { wordSpacingDp.dp.toPx() }
    val tapSlopPx = with(density) { 8.dp.toPx() }

    // Center-anchored zoom state: keeps page horizontally centered while zooming
    var zoomScale by remember { mutableFloatStateOf(1f) }
    val transformState = rememberTransformableState { zoomChange, _, _ ->
        zoomScale = (zoomScale * zoomChange).coerceIn(0.80f, 1.75f)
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
            // Responsive balanced side margins: always equal on left and right, never full-bleed
            val minSideMarginDp = when {
                maxWidth >= 900.dp -> 48.dp
                maxWidth >= 600.dp -> 28.dp
                else -> 16.dp
            }
            val availableWidth = (maxWidth - minSideMarginDp * 2).coerceAtLeast(240.dp)
            val sheetWidthDp = minOf(availableWidth, 680.dp)
            val sheetWidthPx = with(density) { sheetWidthDp.toPx() }
            val viewportHeightPx = with(density) { maxHeight.toPx() }
            onCanvasWidthMeasured(sheetWidthPx)

            val layout: NotebookLayoutResult = NotebookLayoutEngine.layoutTokens(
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
            onLayoutComputed(layout)

            val minLinesForViewport = (viewportHeightPx / lineHeightPx).toInt() + 2
            val maxTargetLine = activeTargetLineIndex ?: 0
            val totalLines = maxOf(layout.totalLines + 4, maxTargetLine + 3, minLinesForViewport)
            val totalCanvasHeightDp = with(density) { (topPaddingPx + totalLines * lineHeightPx).toDp() }
            val nonEmptyLines = layout.placedWords.map { it.lineIndex }.distinct().sorted()
            val selectedPlaced = layout.placedWords.firstOrNull { it.token.id == selectedTokenId }

            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(vertical = 10.dp)
            ) {
                // Centered physical-paper notebook sheet with equal margins on left and right
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = PaperBackgroundRenderer.backgroundColor(paperStyle),
                    border = BorderStroke(1.dp, sheetBorderColor),
                    shadowElevation = 4.dp,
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
                                .pointerInput(layout, selectedTokenId, isSelectLinesMode, nonEmptyLines) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (kotlin.math.abs(zoomScale - 1f) > 0.02f) {
                                                zoomScale = 1f
                                            }
                                        },
                                        onTap = { tapOffset ->
                                            val tappedLine = ((tapOffset.y - topPaddingPx) / lineHeightPx)
                                                .toInt()
                                                .coerceAtLeast(0)
                                            if (isSelectLinesMode) {
                                                if (tappedLine in nonEmptyLines) {
                                                    onLineToggleSelect(tappedLine)
                                                }
                                                return@detectTapGestures
                                            }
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
                                            } else if (selectedTokenId != null) {
                                                onWordTapped(null)
                                            } else if (tappedLine < layout.totalLines) {
                                                // Tapping any empty/freed line moves the cursor directly into it
                                                onEmptyLineTapped(tappedLine, layout)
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
                                horizontalPaddingPx = horizontalPaddingPx
                            )

                            // Highlight selected lines for thermal printing
                            for (lineIdx in selectedLineIndices) {
                                val lineTop = topPaddingPx + lineIdx * lineHeightPx
                                drawRect(
                                    color = lineHighlightColor,
                                    topLeft = Offset(0f, lineTop),
                                    size = Size(size.width, lineHeightPx)
                                )
                            }

                            // Highlight active target/freed line so the user knows where new words will land
                            if (!isSelectLinesMode && activeTargetLineIndex != null && activeTargetLineIndex >= 0) {
                                val targetTop = topPaddingPx + activeTargetLineIndex * lineHeightPx
                                drawRect(
                                    color = cursorColor.copy(alpha = 0.08f),
                                    topLeft = Offset(0f, targetTop),
                                    size = Size(size.width, lineHeightPx)
                                )
                            }

                            // Active insertion cursor (anchors inside freed/target line if selected)
                            if (!isSelectLinesMode) {
                                val targetLine = activeTargetLineIndex
                                val (cx, topY, bottomY) = if (targetLine != null && targetLine >= 0) {
                                    val wordsOnTarget = layout.placedWords.filter { it.lineIndex == targetLine }
                                    val anchorX = if (direction == WritingDirection.RTL) {
                                        if (wordsOnTarget.isEmpty()) {
                                            size.width - horizontalPaddingPx
                                        } else {
                                            (wordsOnTarget.minOf { it.rect.left } - wordSpacingPx)
                                                .coerceAtLeast(horizontalPaddingPx)
                                        }
                                    } else {
                                        if (wordsOnTarget.isEmpty()) {
                                            horizontalPaddingPx
                                        } else {
                                            (wordsOnTarget.maxOf { it.rect.right } + wordSpacingPx)
                                                .coerceAtMost(size.width - horizontalPaddingPx)
                                        }
                                    }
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
                                        IntOffset(
                                            badgeX.roundToInt(),
                                            (lineCenterY - with(density) { 12.dp.toPx() }).roundToInt()
                                        )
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
                        AnimatedVisibility(
                            visible = selectedPlaced != null && !isSelectLinesMode,
                            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(150)),
                            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.9f, animationSpec = tween(120)),
                            modifier = Modifier.offset {
                                if (selectedPlaced == null) {
                                    IntOffset.Zero
                                } else {
                                    val menuWidthPx = with(density) { 316.dp.roundToPx() }
                                    val menuHeightPx = with(density) { 48.dp.roundToPx() }
                                    val gapPx = with(density) { 8.dp.roundToPx() }
                                    val rawX = (selectedPlaced.rect.center.x - menuWidthPx / 2f).roundToInt()
                                    val clampedX = rawX.coerceIn(
                                        with(density) { 6.dp.roundToPx() },
                                        (sheetWidthPx.roundToInt() - menuWidthPx - with(density) { 6.dp.roundToPx() })
                                            .coerceAtLeast(6)
                                    )
                                    val aboveY = selectedPlaced.rect.top.roundToInt() - menuHeightPx - gapPx
                                    val belowY = selectedPlaced.rect.bottom.roundToInt() + gapPx
                                    val minVisibleY = scrollState.value + with(density) { 6.dp.roundToPx() }
                                    val chosenY = if (aboveY >= minVisibleY) aboveY else belowY
                                    IntOffset(clampedX, chosenY)
                                }
                            }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 8.dp,
                                tonalElevation = 4.dp
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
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
