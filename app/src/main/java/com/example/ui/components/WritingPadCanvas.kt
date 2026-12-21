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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.engine.ArabicStrokeRenderer
import com.example.engine.PathSmoothing
import com.example.engine.StrokeSmoothingEngine
import com.example.engine.VirtualPenController
import com.example.engine.VirtualPenVisualState
import com.example.engine.WordLifterEngine
import com.example.model.DrawingTool
import com.example.model.InkColor
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection
import com.example.ui.theme.LocalAppStrings

private data class CachedCompletedStroke(
    val path: Path?,
    val singleDot: VecPoint?,
    val colorName: String,
    val thicknessName: String
)

private class ActiveStrokeBuffer {
    val points = ArrayList<VecPoint>(128)
    val path = Path()
    var color: InkColor = InkColor.BLACK
    var thickness: StrokeThickness = StrokeThickness.MEDIUM
    var lastPressureMultiplier: Float = 1f
    var isDrawing: Boolean = false

    fun clear() {
        points.clear()
        path.reset()
        lastPressureMultiplier = 1f
        isDrawing = false
    }

    fun rebuildPath() {
        if (points.size >= 2) {
            ArabicStrokeRenderer.writeCatmullRomComposePath(path, points)
        } else {
            path.reset()
        }
    }
}

/**
 * High-responsiveness, multi-layer handwriting pad:
 * 1. Guide rules + pre-cached completed strokes `Canvas` (never rebuilt during active pen moves).
 * 2. Dedicated live active-stroke `Canvas` drawing straight from a mutable `ActiveStrokeBuffer`
 *    (zero recompositions of the pad or parent screen on finger/stylus movement).
 * 3. Non-interactive `VirtualPenOverlay` reading live pose strictly in draw phase.
 *
 * Commits each finished stroke ONCE on pointer-up via [onStrokeCommit] (while keeping legacy
 * eraser callbacks fast and safe against multi-touch/cancel events).
 */
@Composable
fun WritingPadCanvas(
    strokes: List<VectorStroke>,
    direction: WritingDirection,
    paperStyle: PaperStyle,
    activeTool: DrawingTool,
    liftProgressProvider: () -> Float,
    isCountingDown: Boolean,
    onPadSizeChanged: (IntSize) -> Unit,
    onTouchStart: () -> Unit,
    onTouchCancel: () -> Unit,
    onStrokeCommit: (points: List<VecPoint>, colorName: String, thicknessName: String) -> Unit,
    onEraseStart: (VecPoint) -> Unit,
    onEraseMove: (VecPoint) -> Unit,
    onEraseEnd: () -> Unit,
    activeInkColor: InkColor = InkColor.BLACK,
    activeThickness: StrokeThickness = StrokeThickness.MEDIUM,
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

    // Cached dashed guide effect (never allocated inside onDraw)
    val guideDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    // Pre-build Path objects ONLY when the committed `strokes` list actually changes
    val cachedCompletedStrokes = remember(strokes) {
        strokes.map { stroke ->
            if (stroke.points.size == 1) {
                CachedCompletedStroke(
                    path = null,
                    singleDot = stroke.points[0],
                    colorName = stroke.colorName,
                    thicknessName = stroke.thicknessName
                )
            } else if (stroke.points.size >= 2) {
                val p = ArabicStrokeRenderer.buildCatmullRomComposePath(stroke.points)
                CachedCompletedStroke(
                    path = p,
                    singleDot = null,
                    colorName = stroke.colorName,
                    thicknessName = stroke.thicknessName
                )
            } else {
                CachedCompletedStroke(null, null, stroke.colorName, stroke.thicknessName)
            }
        }
    }

    // Isolated live stroke & virtual pen buffers — mutated ONLY in pointerInput,
    // read ONLY inside their dedicated Canvas draw lambdas (ZERO recompositions!)
    val penController = remember { VirtualPenController() }
    val activeBuffer = remember { ActiveStrokeBuffer() }
    val activeDrawVersion = remember { mutableIntStateOf(0) }
    val penVisualState = remember { mutableStateOf(VirtualPenVisualState()) }

    val latestSettings by rememberUpdatedState(virtualPenSettings)
    val latestDirection by rememberUpdatedState(direction)
    val latestTool by rememberUpdatedState(activeTool)
    val latestColor by rememberUpdatedState(activeInkColor)
    val latestThickness by rememberUpdatedState(activeThickness)
    val latestOnTouchStart by rememberUpdatedState(onTouchStart)
    val latestOnTouchCancel by rememberUpdatedState(onTouchCancel)
    val latestOnStrokeCommit by rememberUpdatedState(onStrokeCommit)
    val latestOnEraseStart by rememberUpdatedState(onEraseStart)
    val latestOnEraseMove by rememberUpdatedState(onEraseMove)
    val latestOnEraseEnd by rememberUpdatedState(onEraseEnd)
    val latestDensity by rememberUpdatedState(density)

    LaunchedEffect(activeTool, virtualPenSettings.enabled, virtualPenSettings.showPenVisual) {
        if (activeTool != DrawingTool.PEN || !virtualPenSettings.enabled || !virtualPenSettings.showPenVisual) {
            penController.cancel()
            penVisualState.value = penController.visualState
        }
    }

    // If committed strokes were cleared externally (lift/undo/clear), discard any stale live buffer
    LaunchedEffect(strokes.size) {
        if (strokes.isEmpty() && !activeBuffer.isDrawing && activeBuffer.points.isNotEmpty()) {
            activeBuffer.clear()
            activeDrawVersion.intValue++
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 1.dp)
    ) {
        // Isolated countdown progress bar — reads progress strictly inside draw phase
        val progressColor = MaterialTheme.colorScheme.secondary
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .testTag("auto_lift_progress")
        ) {
            val p = liftProgressProvider().coerceIn(0f, 1f)
            if (p > 0f) {
                drawLine(
                    color = progressColor,
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width * p, size.height * 0.5f),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round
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
            Box(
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
                            val colorAtDown = latestColor
                            val thicknessAtDown = latestThickness

                            latestOnTouchStart()

                            if (toolAtDown == DrawingTool.ERASER) {
                                penController.cancel()
                                activeBuffer.clear()
                                activeDrawVersion.intValue++
                                penVisualState.value = VirtualPenVisualState(isActive = false)
                                latestOnEraseStart(
                                    VecPoint(rawStartX.coerceIn(0f, padW), rawStartY.coerceIn(0f, padH))
                                )
                            } else {
                                activeBuffer.clear()
                                activeBuffer.color = colorAtDown
                                activeBuffer.thickness = thicknessAtDown
                                activeBuffer.lastPressureMultiplier =
                                    StrokeSmoothingEngine.pressureWidthMultiplier(down.pressure)
                                activeBuffer.isDrawing = true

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
                                penVisualState.value = penController.visualState
                                if (startPt != null) {
                                    activeBuffer.points.add(startPt)
                                    activeDrawVersion.intValue++
                                }
                            }

                            var lastMoveX = rawStartX
                            var lastMoveY = rawStartY
                            var lastTimestamp = down.uptimeMillis
                            var pointerEndedCleanly = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) {
                                    // Pointer disappeared unexpectedly — avoid stuck stroke or line jump
                                    break
                                }
                                // Consume all pointer events in this gesture so parent scrolling never fights writing
                                for (c in event.changes) {
                                    c.consume()
                                }

                                if (event.type == PointerEventType.Exit || !change.pressed || event.type == PointerEventType.Release) {
                                    pointerEndedCleanly = true
                                    if (toolAtDown == DrawingTool.ERASER) {
                                        latestOnEraseEnd()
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
                                        penVisualState.value = penController.visualState
                                        activeBuffer.clear()
                                        activeDrawVersion.intValue++
                                        if (finalized.isNotEmpty()) {
                                            latestOnStrokeCommit(
                                                finalized,
                                                colorAtDown.name,
                                                thicknessAtDown.name
                                            )
                                        } else {
                                            latestOnTouchCancel()
                                        }
                                    }
                                    break
                                }

                                // Process EVERY historical sample so rapid Arabic curves/direction flips never drop points
                                var addedPoint = false
                                for (hist in change.historical) {
                                    if (hist.position.x.isFinite() && hist.position.y.isFinite()) {
                                        if (toolAtDown == DrawingTool.ERASER) {
                                            latestOnEraseMove(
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
                                            if (pt != null) {
                                                activeBuffer.points.add(pt)
                                                addedPoint = true
                                            }
                                        }
                                    }
                                }

                                if (change.position.x.isFinite() && change.position.y.isFinite()) {
                                    lastMoveX = change.position.x
                                    lastMoveY = change.position.y
                                    lastTimestamp = change.uptimeMillis
                                    if (toolAtDown == DrawingTool.ERASER) {
                                        latestOnEraseMove(
                                            VecPoint(
                                                change.position.x.coerceIn(0f, padW),
                                                change.position.y.coerceIn(0f, padH)
                                            )
                                        )
                                    } else {
                                        val pMul = StrokeSmoothingEngine.pressureWidthMultiplier(change.pressure)
                                        activeBuffer.lastPressureMultiplier =
                                            activeBuffer.lastPressureMultiplier * 0.7f + pMul * 0.3f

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
                                        penVisualState.value = penController.visualState
                                        if (pt != null) {
                                            activeBuffer.points.add(pt)
                                            addedPoint = true
                                        }
                                    }
                                }

                                if (addedPoint) {
                                    activeBuffer.rebuildPath()
                                    activeDrawVersion.intValue++
                                }
                            }

                            // Guarantee clean state if the gesture was canceled by system/notification/palm
                            if (!pointerEndedCleanly) {
                                if (toolAtDown == DrawingTool.ERASER) {
                                    latestOnEraseEnd()
                                } else {
                                    val finalized = penController.onTouchUp(
                                        rawX = lastMoveX,
                                        rawY = lastMoveY,
                                        timestampMs = lastTimestamp,
                                        padWidthPx = padW,
                                        padHeightPx = padH,
                                        settings = settingsAtDown,
                                        direction = dirAtDown,
                                        density = latestDensity
                                    )
                                    penVisualState.value = penController.visualState
                                    activeBuffer.clear()
                                    activeDrawVersion.intValue++
                                    if (finalized.isNotEmpty()) {
                                        latestOnStrokeCommit(
                                            finalized,
                                            colorAtDown.name,
                                            thicknessAtDown.name
                                        )
                                    } else {
                                        latestOnTouchCancel()
                                    }
                                }
                            }
                        }
                    }
                    .testTag("writing_pad_canvas")
            ) {
                // LAYER 1: Guide lines + pre-cached completed strokes (never redone during live movement)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val baselineY = h * WordLifterEngine.PAD_BASELINE_RATIO
                    val ascenderY = h * 0.22f
                    val descenderY = h * 0.88f

                    drawLine(
                        color = subGuideColor,
                        start = Offset(16.dp.toPx(), ascenderY),
                        end = Offset(w - 16.dp.toPx(), ascenderY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = guideDashEffect
                    )
                    drawLine(
                        color = subGuideColor,
                        start = Offset(16.dp.toPx(), descenderY),
                        end = Offset(w - 16.dp.toPx(), descenderY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = guideDashEffect
                    )
                    drawLine(
                        color = guideColor,
                        start = Offset(12.dp.toPx(), baselineY),
                        end = Offset(w - 12.dp.toPx(), baselineY),
                        strokeWidth = 1.8.dp.toPx()
                    )

                    for (cached in cachedCompletedStrokes) {
                        val color = InkColor.fromName(cached.colorName).colorForPaper(paperStyle)
                        val strokeW = PathSmoothing.strokeWidthForPad(this, cached.thicknessName)
                        ArabicStrokeRenderer.drawCachedStrokePath(
                            drawScope = this,
                            cachedPath = cached.path,
                            singleDot = cached.singleDot,
                            color = color,
                            strokeWidthPx = strokeW
                        )
                    }
                }

                // LAYER 2: Active live stroke Canvas — zero recompositions, instant 1-frame ink!
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Observing activeDrawVersion strictly inside draw lambda keeps Compose out of the loop
                    val version = activeDrawVersion.intValue
                    if (version < 0 || activeBuffer.points.isEmpty()) return@Canvas

                    val inkColor = activeBuffer.color.colorForPaper(paperStyle)
                    val baseWidth = PathSmoothing.strokeWidthForPad(this, activeBuffer.thickness.name)
                    val strokeW = (baseWidth * activeBuffer.lastPressureMultiplier).coerceAtLeast(1.6f)

                    if (activeBuffer.points.size == 1) {
                        val pt = activeBuffer.points[0]
                        drawCircle(
                            color = inkColor,
                            radius = (strokeW * 0.56f).coerceAtLeast(1.5f),
                            center = Offset(pt.x, pt.y)
                        )
                    } else {
                        drawPath(
                            path = activeBuffer.path,
                            color = inkColor,
                            style = Stroke(
                                width = strokeW,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }

                // LAYER 3: Non-interactive Smart Virtual Mediator Pen overlay (always mounted for layout stability)
                VirtualPenOverlay(
                    stateProvider = { penVisualState.value },
                    settings = virtualPenSettings,
                    activeInkColor = activeInkColor,
                    paperStyle = paperStyle,
                    modifier = Modifier.testTag("virtual_pen_overlay")
                )

                // LAYER 4: Subtle guidance hint when pad is empty or erasing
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

                // LAYER 5: Tiny non-intrusive active stabilization badge in bottom corner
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
