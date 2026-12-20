package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.example.engine.VirtualPenVisualState
import com.example.model.InkColor
import com.example.model.PaperStyle
import com.example.model.VirtualPenSettings
import kotlin.math.hypot

private class PenPoseCache(var lastState: VirtualPenVisualState = VirtualPenVisualState())

/**
 * Pure visual overlay rendering the Smart Virtual Mediator Pen inside the writing pad bounds.
 * Completely non-interactive (passes all touch events straight through) and strictly excluded
 * from PDF/PNG exports and thermal printing.
 */
@Composable
fun VirtualPenOverlay(
    stateProvider: () -> VirtualPenVisualState,
    settings: VirtualPenSettings,
    activeInkColor: InkColor,
    paperStyle: PaperStyle,
    modifier: Modifier = Modifier
) {
    val liveState = stateProvider()
    val poseCache = remember { PenPoseCache() }
    if (liveState.isActive && liveState.tipX.isFinite() && liveState.tipY.isFinite()) {
        poseCache.lastState = liveState
    }

    val penAlpha by animateFloatAsState(
        targetValue = if (liveState.isActive && settings.showPenVisual) 1f else 0f,
        animationSpec = tween(durationMillis = if (liveState.isActive) 55 else 150),
        label = "virtualPenAlpha"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val alpha = penAlpha
        if (alpha <= 0.01f || !settings.showPenVisual) return@Canvas
        val drawState = if (liveState.isActive) liveState else poseCache.lastState

        drawVirtualMediatorPen(
            drawScope = this,
            state = drawState,
            sizeScale = settings.penSizeScale.coerceIn(0.70f, 1.45f),
            inkColor = activeInkColor.colorForPaper(paperStyle),
            isDarkPad = paperStyle == PaperStyle.DARK_PAPER,
            alpha = alpha
        )
    }
}

private fun drawVirtualMediatorPen(
    drawScope: DrawScope,
    state: VirtualPenVisualState,
    sizeScale: Float,
    inkColor: Color,
    isDarkPad: Boolean,
    alpha: Float
) = with(drawScope) {
    if (!state.tipX.isFinite() || !state.tipY.isFinite()) return@with

    val tip = Offset(state.tipX, state.tipY)
    val finger = Offset(state.fingerX, state.fingerY)
    val gap = hypot((finger.x - tip.x).toDouble(), (finger.y - tip.y).toDouble()).toFloat()

    // Subtle mediator guide tether showing how the pen tip is lifted away from the finger
    if (gap > 6.dp.toPx()) {
        val baseTether = if (isDarkPad) 0.40f else 0.28f
        val tetherColor = (if (isDarkPad) Color(0xFF60A5FA) else Color(0xFF1D4ED8))
            .copy(alpha = baseTether * alpha)
        drawLine(
            color = tetherColor,
            start = finger,
            end = tip,
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        )
        drawCircle(
            color = tetherColor.copy(alpha = tetherColor.alpha * 0.65f),
            radius = 5.0.dp.toPx(),
            center = finger,
            style = Stroke(width = 1.1.dp.toPx())
        )
    }

    // Soft contact glow halo around the exact active writing tip
    val glowRadius = (11.5.dp.toPx() * sizeScale).coerceIn(9f, 34f)
    val glowColor = if (isDarkPad) Color(0xFF60A5FA) else Color(0xFF2563EB)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                glowColor.copy(alpha = 0.28f * alpha),
                glowColor.copy(alpha = 0.06f * alpha),
                Color.Transparent
            ),
            center = tip,
            radius = glowRadius
        ),
        radius = glowRadius,
        center = tip
    )
    // Sharp ink-point indicator centered precisely where the ink line emerges
    drawCircle(
        color = inkColor.copy(alpha = 0.94f * alpha),
        radius = (2.1.dp.toPx() * sizeScale).coerceAtLeast(1.8f),
        center = tip
    )

    // Draw compact, sleek metallic blue digital pen body anchored precisely at (tipX, tipY)
    withTransform({
        translate(left = tip.x, top = tip.y)
        rotate(degrees = state.tiltDegrees.coerceIn(-132f, 132f), pivot = Offset.Zero)
    }) {
        val s = sizeScale * density * 0.68f
        val bodyHalfW = 4.9f * s
        val coneStart = -14.5f * s
        val gripEnd = -31.5f * s
        val barrelEnd = -74.0f * s
        val capEnd = -84.0f * s

        // Subtle drop shadow under pen body for natural depth over paper
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.14f * alpha),
            topLeft = Offset(-bodyHalfW + 2.5f * s, barrelEnd + 2.0f * s),
            size = Size(bodyHalfW * 2f, -barrelEnd + coneStart - 1.5f * s),
            cornerRadius = CornerRadius(bodyHalfW, bodyHalfW)
        )

        // Precision nib tip & tapered metallic cone pointing right at (0, 0)
        val conePath = Path().apply {
            moveTo(0f, 0f)
            lineTo(-bodyHalfW * 0.92f, coneStart)
            lineTo(bodyHalfW * 0.92f, coneStart)
            close()
        }
        drawPath(
            path = conePath,
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF94A3B8).copy(alpha = alpha),
                    Color(0xFFE2E8F0).copy(alpha = alpha),
                    Color(0xFF475569).copy(alpha = alpha)
                ),
                startX = -bodyHalfW,
                endX = bodyHalfW
            )
        )
        // Fine dark nib lead tip
        val leadPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(-1.45f * s, -4.5f * s)
            lineTo(1.45f * s, -4.5f * s)
            close()
        }
        drawPath(path = leadPath, color = Color(0xFF0F172A).copy(alpha = alpha))

        // Ergonomic dark slate grip band
        drawRoundRect(
            color = Color(0xFF1E293B).copy(alpha = alpha),
            topLeft = Offset(-bodyHalfW * 0.96f, gripEnd),
            size = Size(bodyHalfW * 1.92f, coneStart - gripEnd + 0.8f * s),
            cornerRadius = CornerRadius(1.5f * s, 1.5f * s)
        )
        // Thin silver ring separating grip and blue barrel
        drawRect(
            color = Color(0xFFCBD5E1).copy(alpha = alpha),
            topLeft = Offset(-bodyHalfW, gripEnd - 1.8f * s),
            size = Size(bodyHalfW * 2f, 2.0f * s)
        )

        // Digital blue barrel with soft metallic gradient
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF1E40AF).copy(alpha = alpha),
                    Color(0xFF2563EB).copy(alpha = alpha),
                    Color(0xFF60A5FA).copy(alpha = alpha),
                    Color(0xFF1D4ED8).copy(alpha = alpha)
                ),
                startX = -bodyHalfW,
                endX = bodyHalfW
            ),
            topLeft = Offset(-bodyHalfW, barrelEnd),
            size = Size(bodyHalfW * 2f, gripEnd - barrelEnd - 1.5f * s),
            cornerRadius = CornerRadius(2.0f * s, 2.0f * s)
        )

        // Subtle vertical specular highlight along the barrel
        drawLine(
            color = Color.White.copy(alpha = 0.42f * alpha),
            start = Offset(bodyHalfW * 0.32f, barrelEnd + 6f * s),
            end = Offset(bodyHalfW * 0.32f, gripEnd - 6f * s),
            strokeWidth = 1.2f * s,
            cap = StrokeCap.Round
        )

        // Rounded top cap
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color(0xFF0F2B78).copy(alpha = alpha),
                    Color(0xFF1D4ED8).copy(alpha = alpha),
                    Color(0xFF3B82F6).copy(alpha = alpha)
                ),
                startX = -bodyHalfW,
                endX = bodyHalfW
            ),
            topLeft = Offset(-bodyHalfW * 0.94f, capEnd),
            size = Size(bodyHalfW * 1.88f, barrelEnd - capEnd + 3.0f * s),
            cornerRadius = CornerRadius(bodyHalfW * 0.95f, bodyHalfW * 0.95f)
        )

        // Silver pocket clip along the side
        drawRoundRect(
            color = Color(0xFFE2E8F0).copy(alpha = alpha),
            topLeft = Offset(bodyHalfW * 0.65f, barrelEnd - 1.5f * s),
            size = Size(1.7f * s, 24f * s),
            cornerRadius = CornerRadius(1.0f * s, 1.0f * s)
        )
    }
}
