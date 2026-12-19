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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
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

@Composable
fun NotebookPaperCanvas(
    tokens: List<LiftedToken>,
    direction: WritingDirection,
    paperStyle: PaperStyle,
    wordSpacingDp: Float,
    liftedWordScale: Float,
    padReferenceHeightPx: Float,
    selectedTokenId: String?,
    hiddenTokenIds: Set<String>,
    scrollState: ScrollState,
    onCanvasWidthMeasured: (Float) -> Unit,
    onWordTapped: (String?) -> Unit,
    onEditSelectedWord: () -> Unit,
    onDeleteSelectedWord: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val lineHeightDp = NotebookLayoutEngine.lineHeightDpForPaper(paperStyle)
    val lineHeightPx = with(density) { lineHeightDp.dp.toPx() }
    val topPaddingPx = with(density) { 18.dp.toPx() }
    val horizontalPaddingPx = with(density) { 26.dp.toPx() }
    val wordSpacingPx = with(density) { wordSpacingDp.dp.toPx() }
    val tapSlopPx = with(density) { 10.dp.toPx() }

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
    val cursorColor = if (paperStyle == PaperStyle.DARK_PAPER) {
        Color(0xFFE4B45C)
    } else {
        MaterialTheme.colorScheme.primary
    }

    // Force LTR coordinate space inside pixel-positioned Canvas/overlay so IntOffset matches Canvas X
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(PaperBackgroundRenderer.backgroundColor(paperStyle))
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }
            val viewportHeightPx = with(density) { maxHeight.toPx() }
            onCanvasWidthMeasured(viewportWidthPx)

            val layout: NotebookLayoutResult = NotebookLayoutEngine.layoutTokens(
                tokens = tokens,
                direction = direction,
                canvasWidthPx = viewportWidthPx,
                lineHeightPx = lineHeightPx,
                topPaddingPx = topPaddingPx,
                horizontalPaddingPx = horizontalPaddingPx,
                wordSpacingPx = wordSpacingPx,
                liftedWordScale = liftedWordScale,
                padReferenceHeightPx = padReferenceHeightPx
            )

            val minLinesForViewport = (viewportHeightPx / lineHeightPx).toInt() + 2
            val totalLines = maxOf(layout.totalLines + 3, minLinesForViewport)
            val totalCanvasHeightDp = with(density) { (topPaddingPx + totalLines * lineHeightPx).toDp() }

            val selectedPlaced = layout.placedWords.firstOrNull { it.token.id == selectedTokenId }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(totalCanvasHeightDp)
                        .pointerInput(layout.placedWords, selectedTokenId) {
                            detectTapGestures { tapOffset ->
                                val hit = layout.placedWords.lastOrNull { placed ->
                                    val expanded = Rect(
                                        left = placed.rect.left - tapSlopPx,
                                        top = placed.rect.top - tapSlopPx,
                                        right = placed.rect.right + tapSlopPx,
                                        bottom = placed.rect.bottom + tapSlopPx
                                    )
                                    expanded.contains(tapOffset)
                                }
                                onWordTapped(hit?.token?.id)
                            }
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

                    val cursor = layout.cursorAnchor
                    drawLine(
                        color = cursorColor.copy(alpha = cursorAlpha),
                        start = Offset(cursor.x, cursor.topY),
                        end = Offset(cursor.x, cursor.bottomY),
                        strokeWidth = 2.5.dp.toPx()
                    )

                    for (placed in layout.placedWords) {
                        if (placed.token.id in hiddenTokenIds) continue
                        val isSelected = placed.token.id == selectedTokenId

                        if (isSelected) {
                            val pad = 6.dp.toPx()
                            drawRoundRect(
                                color = selectionColor.copy(alpha = 0.14f),
                                topLeft = Offset(placed.rect.left - pad, placed.rect.top - pad),
                                size = Size(placed.rect.width + pad * 2, placed.rect.height + pad * 2),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                            )
                            drawRoundRect(
                                color = selectionColor,
                                topLeft = Offset(placed.rect.left - pad, placed.rect.top - pad),
                                size = Size(placed.rect.width + pad * 2, placed.rect.height + pad * 2),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                style = Stroke(width = 1.8.dp.toPx())
                            )
                        }

                        for (stroke in placed.token.strokes) {
                            val strokeW = PathSmoothing.strokeWidthForNotebook(
                                drawScope = this,
                                thicknessName = stroke.thicknessName,
                                liftedWordScale = liftedWordScale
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

                // Floating mini-menu anchored near the selected word
                AnimatedVisibility(
                    visible = selectedPlaced != null,
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(150)),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.9f, animationSpec = tween(120)),
                    modifier = Modifier.offset {
                        if (selectedPlaced == null) {
                            IntOffset.Zero
                        } else {
                            val menuWidthPx = with(density) { 236.dp.roundToPx() }
                            val menuHeightPx = with(density) { 52.dp.roundToPx() }
                            val gapPx = with(density) { 10.dp.roundToPx() }
                            val rawX = (selectedPlaced.rect.center.x - menuWidthPx / 2f).roundToInt()
                            val clampedX = rawX.coerceIn(
                                with(density) { 8.dp.roundToPx() },
                                (viewportWidthPx.roundToInt() - menuWidthPx - with(density) { 8.dp.roundToPx() })
                                    .coerceAtLeast(8)
                            )
                            val aboveY = selectedPlaced.rect.top.roundToInt() - menuHeightPx - gapPx
                            val belowY = selectedPlaced.rect.bottom.roundToInt() + gapPx
                            val minVisibleY = scrollState.value + with(density) { 8.dp.roundToPx() }
                            val chosenY = if (aboveY >= minVisibleY) aboveY else belowY
                            IntOffset(clampedX, chosenY)
                        }
                    }
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 8.dp,
                        tonalElevation = 4.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onEditSelectedWord)
                                    .height(48.dp)
                                    .padding(horizontal = 10.dp)
                                    .testTag("edit_word_action")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = strings.editorEditWord,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.editorEditWord,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(24.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onDeleteSelectedWord)
                                    .height(48.dp)
                                    .padding(horizontal = 10.dp)
                                    .testTag("delete_word_action")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = strings.editorDeleteWord,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.delete,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
