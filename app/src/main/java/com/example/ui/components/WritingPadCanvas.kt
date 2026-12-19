package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.engine.PathSmoothing
import com.example.model.PaperStyle
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WritingDirection
import com.example.ui.theme.LocalAppStrings

@Composable
fun WritingPadCanvas(
    strokes: List<VectorStroke>,
    direction: WritingDirection,
    paperStyle: PaperStyle,
    liftProgress: Float,
    isCountingDown: Boolean,
    onPadSizeChanged: (IntSize) -> Unit,
    onStrokeStart: (VecPoint) -> Unit,
    onStrokeMove: (VecPoint) -> Unit,
    onStrokeEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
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
    val borderColor = if (isCountingDown) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        // Subtle auto-lift countdown linear progress indicator above the writing pad
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .padding(horizontal = 8.dp)
                .clip(RoundedCornerShape(4.dp))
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(padSurfaceColor)
                .border(1.5.dp, borderColor, RoundedCornerShape(20.dp))
                .onSizeChanged(onPadSizeChanged)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val startX = down.position.x.coerceIn(0f, size.width.toFloat())
                            val startY = down.position.y.coerceIn(0f, size.height.toFloat())
                            onStrokeStart(VecPoint(startX, startY))

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (event.type == PointerEventType.Release || !change.pressed) {
                                    change.consume()
                                    onStrokeEnd()
                                    break
                                }
                                change.consume()
                                for (hist in change.historical) {
                                    onStrokeMove(
                                        VecPoint(
                                            hist.position.x.coerceIn(0f, size.width.toFloat()),
                                            hist.position.y.coerceIn(0f, size.height.toFloat())
                                        )
                                    )
                                }
                                onStrokeMove(
                                    VecPoint(
                                        change.position.x.coerceIn(0f, size.width.toFloat()),
                                        change.position.y.coerceIn(0f, size.height.toFloat())
                                    )
                                )
                            }
                        }
                    }
                    .testTag("writing_pad_canvas")
            ) {
                val w = size.width
                val h = size.height
                // Balanced baseline for Arabic ascenders & descenders (ر، و، ي، م، ع، ن)
                val baselineY = h * com.example.engine.WordLifterEngine.PAD_BASELINE_RATIO
                val ascenderY = h * 0.24f
                val descenderY = h * 0.84f
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)

                drawLine(
                    color = subGuideColor,
                    start = Offset(20.dp.toPx(), ascenderY),
                    end = Offset(w - 20.dp.toPx(), ascenderY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawLine(
                    color = subGuideColor,
                    start = Offset(20.dp.toPx(), descenderY),
                    end = Offset(w - 20.dp.toPx(), descenderY),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dashEffect
                )

                drawLine(
                    color = guideColor,
                    start = Offset(16.dp.toPx(), baselineY),
                    end = Offset(w - 16.dp.toPx(), baselineY),
                    strokeWidth = 2.dp.toPx()
                )

                for (stroke in strokes) {
                    val strokeW = PathSmoothing.strokeWidthForPad(this, stroke.thicknessName)
                    PathSmoothing.drawVectorStroke(
                        drawScope = this,
                        stroke = stroke,
                        paperStyle = paperStyle,
                        strokeWidthPx = strokeW
                    )
                }
            }

            if (strokes.isEmpty()) {
                Text(
                    text = if (direction == WritingDirection.RTL) {
                        strings.writingPadHintRtl
                    } else {
                        strings.writingPadHintLtr
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isDarkPad) {
                        Color(0xFF8C9AB3)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                )
            }
        }
    }
}
