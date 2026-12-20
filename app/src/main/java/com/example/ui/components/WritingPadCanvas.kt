package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.engine.ArabicStrokeRenderer
import com.example.engine.PathSmoothing
import com.example.engine.VirtualPenController
import com.example.engine.VirtualPenVisualState
import com.example.engine.WordLifterEngine
import com.example.model.DrawingTool
import com.example.model.InkColor
import com.example.model.PaperStyle
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection
import com.example.ui.theme.LocalAppStrings

@Composable
fun WritingPadCanvas(
    strokes: List<VectorStroke>,
    direction: WritingDirection,
    paperStyle: PaperStyle,
    activeTool: DrawingTool,
    liftProgress: Float,
    isCountingDown: Boolean,
    onPadSizeChanged: (IntSize) -> Unit,
    onStrokeStart: (VecPoint) -> Unit,
    onStrokeMove: (VecPoint) -> Unit,
    onStrokeEnd: (List<VecPoint>?) -> Unit,
    activeInkColor: InkColor = InkColor.BLACK,
    virtualPenSettings: VirtualPenSettings = VirtualPenSettings(),
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val density = LocalDensity.current.density
    val isDarkPad = paperStyle == PaperStyle.DARK_PAPER

    val padSurfaceColor by animateColorAsState(
        targetValue = if (isDarkPad) Color(0xFF1E2430) else Color(0xFFFFFDF8),
        label = "padBg"
    )
    val guideColor = if (isDarkPad) {
        Color(0xFF5D6D8A).copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    }
    val subGuideColor = if (isDarkPad) {
        Color(0xFF47546B).copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    val borderColor = when {
        activeTool == DrawingTool.ERASER -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        isCountingDown -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    // Virtual mediator pen engine & isolated visual state (read only inside VirtualPenOverlay Canvas!)
    val penController = remember { VirtualPenController() }
    var penVisualState by remember { mutableStateOf(VirtualPenVisualState()) }

    val latestSettings by rememberUpdatedState(virtualPenSettings)
    val latestDirection by rememberUpdatedState(direction)
    val latestTool by rememberUpdatedState(activeTool)
    val latestOnStart by rememberUpdatedState(onStrokeStart)
    val latestOnMove by rememberUpdatedState(onStrokeMove)
    val latestOnEnd by rememberUpdatedState(onStrokeEnd)
    val latestDensity by rememberUpdatedState(density)

    LaunchedEffect(activeTool, virtualPenSettings.enabled, virtualPenSettings.showPenVisual) {
        if (activeTool != DrawingTool.PEN || !virtualPenSettings.enabled || !virtualPenSettings.showPenVisual) {
            penController.cancel()
            penVisualState = penController.visualState
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            if (isCountingDown || liftProgress > 0f) {
                LinearProgressIndicator(
                    progress = { liftProgress.coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = Color.Transparent,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("auto_lift_progress")
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = padSurfaceColor,
            shadowElevation = 2.dp,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 3.dp)
                .border(1.25.dp, borderColor, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .onSizeChanged(onPadSizeChanged)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            // 1. Background guide lines + stabilized ink strokes
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
                            val rawStartX = down.position.x
                            val rawStartY = down.position.y
                            if (!rawStartX.isFinite() || !rawStartY.isFinite()) return@awaitEachGesture
                            down.consume()

                            val padW = size.width.toFloat().coerceAtLeast(1f)
                            val padH = size.height.toFloat().coerceAtLeast(1f)
                            val toolAtDown = latestTool
                            val settingsAtDown = latestSettings
                            val dirAtDown = latestDirection

                            if (toolAtDown == DrawingTool.ERASER) {
                                penController.cancel()
                                penVisualState = VirtualPenVisualState(isActive = false)
                                latestOnStart(
                                    VecPoint(
                                        rawStartX.coerceIn(0f, padW),
                                        rawStartY.coerceIn(0f, padH)
                                    )
                                )
                            } else {
                                val startPt = penController.onTouchDown(
                                    rawX = rawStartX,
                                    rawY = rawStartY,
                                    timestampMs = down.uptimeMillis,
                                    padWidthPx = padW,
                                    padHeightPx = padH,
                                    settings = settingsAtDown,
                                    direction = dirAtDown,
                                    density = latestDensity
                                )
                                penVisualState = penController.visualState
                                if (startPt != null) {
                                    latestOnStart(startPt)
                                }
                            }

                            var lastMoveX: Float? = rawStartX
                            var lastMoveY: Float? = rawStartY
                            var lastTimestamp = down.uptimeMillis

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (event.type == PointerEventType.Release || !change.pressed) {
                                    change.consume()
                                    if (toolAtDown == DrawingTool.ERASER) {
                                        latestOnEnd(null)
                                    } else {
                                        val finalized = penController.onTouchUp(
                                            rawX = if (change.position.x.isFinite()) change.position.x else lastMoveX,
                                            rawY = if (change.position.y.isFinite()) change.position.y else lastMoveY,
                                            timestampMs = change.uptimeMillis,
                                            padWidthPx = padW,
                                            padHeightPx = padH,
                                            settings = settingsAtDown,
                                            direction = dirAtDown,
                                            density = latestDensity
                                        )
                                        penVisualState = penController.visualState
                                        latestOnEnd(finalized)
                                    }
                                    break
                                }
                                change.consume()

                                // Process every historical sample so fast Arabic strokes never drop points
                                for (hist in change.historical) {
                                    if (hist.position.x.isFinite() && hist.position.y.isFinite()) {
                                        if (toolAtDown == DrawingTool.ERASER) {
                                            latestOnMove(
                                                VecPoint(
                                                    hist.position.x.coerceIn(0f, padW),
                                                    hist.position.y.coerceIn(0f, padH)
                                                )
                                            )
                                        } else {
                                            val pt = penController.onTouchMove(
                                                rawX = hist.position.x,
                                                rawY = hist.position.y,
                                                timestampMs = hist.uptimeMillis,
                                                padWidthPx = padW,
                                                padHeightPx = padH,
                                                settings = settingsAtDown,
                                                direction = dirAtDown,
                                                density = latestDensity
                                            )
                                            if (pt != null) latestOnMove(pt)
                                        }
                                    }
                                }

                                if (change.position.x.isFinite() && change.position.y.isFinite()) {
                                    lastMoveX = change.position.x
                                    lastMoveY = change.position.y
                                    lastTimestamp = change.uptimeMillis
                                    if (toolAtDown == DrawingTool.ERASER) {
                                        latestOnMove(
                                            VecPoint(
                                                change.position.x.coerceIn(0f, padW),
                                                change.position.y.coerceIn(0f, padH)
                                            )
                                        )
                                    } else {
                                        val pt = penController.onTouchMove(
                                            rawX = change.position.x,
                                            rawY = change.position.y,
                                            timestampMs = lastTimestamp,
                                            padWidthPx = padW,
                                            padHeightPx = padH,
                                            settings = settingsAtDown,
                                            direction = dirAtDown,
                                            density = latestDensity
                                        )
                                        penVisualState = penController.visualState
                                        if (pt != null) latestOnMove(pt)
                                    }
                                }
                            }
                        }
                    }
                    .testTag("writing_pad_canvas")
            ) {
                val w = size.width
                val h = size.height
                val baselineY = h * WordLifterEngine.PAD_BASELINE_RATIO
                val ascenderY = h * 0.22f
                val descenderY = h * 0.88f
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                drawLine(
                    color = subGuideColor,
                    start = Offset(16.dp.toPx(), ascenderY),
                    end = Offset(w - 16.dp.toPx(), ascenderY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawLine(
                    color = subGuideColor,
                    start = Offset(16.dp.toPx(), descenderY),
                    end = Offset(w - 16.dp.toPx(), descenderY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )

                drawLine(
                    color = guideColor,
                    start = Offset(12.dp.toPx(), baselineY),
                    end = Offset(w - 12.dp.toPx(), baselineY),
                    strokeWidth = 1.8.dp.toPx()
                )

                for (stroke in strokes) {
                    val strokeW = PathSmoothing.strokeWidthForPad(this, stroke.thicknessName)
                    ArabicStrokeRenderer.drawStroke(
                        drawScope = this,
                        stroke = stroke,
                        paperStyle = paperStyle,
                        strokeWidthPx = strokeW
                    )
                }
            }

            // 2. Non-interactive Smart Virtual Mediator Pen overlay (clipped strictly inside pad!)
            if (activeTool == DrawingTool.PEN && virtualPenSettings.enabled && virtualPenSettings.showPenVisual) {
                VirtualPenOverlay(
                    stateProvider = { penVisualState },
                    settings = virtualPenSettings,
                    activeInkColor = activeInkColor,
                    paperStyle = paperStyle,
                    modifier = Modifier.testTag("virtual_pen_overlay")
                )
            }

            // 3. Subtle guidance hint when pad is empty or erasing
            if (strokes.isEmpty() || activeTool == DrawingTool.ERASER) {
                val hint = when {
                    activeTool == DrawingTool.ERASER -> strings.editorDeleteModeHint
                    direction == WritingDirection.RTL -> strings.writingPadHintRtl
                    else -> strings.writingPadHintLtr
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        activeTool == DrawingTool.ERASER -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                        isDarkPad -> Color(0xFF8C9AB3)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp, start = 12.dp, end = 12.dp)
                )
            }

            // 4. Tiny non-intrusive active stabilization badge in bottom corner
            if (activeTool == DrawingTool.PEN && virtualPenSettings.enabled) {
                val levelLabel = if (direction == WritingDirection.RTL) {
                    virtualPenSettings.stabilizationLevel.labelAr
                } else {
                    virtualPenSettings.stabilizationLevel.labelEn
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isDarkPad) {
                        Color(0xFF0F172A).copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .testTag("virtual_pen_status_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (virtualPenSettings.showPenVisual) {
                                        Color(0xFF2563EB)
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = levelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDarkPad) {
                                Color(0xFFBFDBFE)
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                }
            }
            }
        }
    }
}
