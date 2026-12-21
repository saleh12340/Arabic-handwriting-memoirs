package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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

/**
 * Reusable geometry & brush cache for [VirtualPenOverlay] so touch moves trigger
 * zero recompositions and minimal heap allocations.
 */
private class VirtualPenRenderCache {
    var cachedScaleFactor: Float = -1f
    val conePath = Path()
    val leadPath = Path()
    val tetherDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
    var coneBrush: Brush = Brush.horizontalGradient(listOf(Color(0xFF94A3B8), Color(0xFFE2E8F0), Color(0xFF475569)))
    var barrelBrush: Brush = Brush.horizontalGradient(listOf(Color(0xFF1E40AF), Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF1D4ED8)))
    var capBrush: Brush = Brush.horizontalGradient(listOf(Color(0xFF0F2B78), Color(0xFF1D4ED8), Color(0xFF3B82F6)))

    fun ensureGeometry(s: Float) {
        if (kotlin.math.abs(cachedScaleFactor - s) < 0.001f) return
        cachedScaleFactor = s
        val bodyHalfW = 4.9f * s
        val coneStart = -14.5f * s

        conePath.reset()
        conePath.moveTo(0f, 0f)
        conePath.lineTo(-bodyHalfW * 0.92f, coneStart)
        conePath.lineTo(bodyHalfW * 0.92f, coneStart)
        conePath.close()

        leadPath.reset()
        leadPath.moveTo(0f, 0f)
        leadPath.lineTo(-1.45f * s, -4.5f * s)
        leadPath.lineTo(1.45f * s, -4.5f * s)
        leadPath.close()

        coneBrush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF94A3B8), Color(0xFFE2E8F0), Color(0xFF475569)),
            startX = -bodyHalfW,
            endX = bodyHalfW
        )
        barrelBrush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF1E40AF), Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFF1D4ED8)),
            startX = -bodyHalfW,
            endX = bodyHalfW
        )
        capBrush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF0F2B78), Color(0xFF1D4ED8), Color(0xFF3B82F6)),
            startX = -bodyHalfW,
            endX = bodyHalfW
        )
    }
}

/**
 * Pure visual overlay rendering the Smart Virtual Mediator Pen inside the writing pad bounds.
 * Reads [stateProvider] STRICTLY inside the `Canvas` draw phase so moving the finger causes
 * zero Compose recompositions of the overlay or writing pad.
 */
@Composable
fun VirtualPenOverlay(
    stateProvider: () -> VirtualPenVisualState,
    settings: VirtualPenSettings,
    activeInkColor: InkColor,
    paperStyle: PaperStyle,
    modifier: Modifier = Modifier
) {
    val renderCache = remember { VirtualPenRenderCache() }
    val sizeScale = settings.penSizeScale.coerceIn(0.70f, 1.45f)
    val inkColor = activeInkColor.colorForPaper(paperStyle)
    val isDarkPad = paperStyle == PaperStyle.DARK_PAPER

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        if (!settings.showPenVisual || !settings.enabled) return@Canvas
        // Read live state strictly inside DrawScope (draw phase only — zero recompositions!)
        val drawState = stateProvider()
        if (!drawState.isActive || !drawState.tipX.isFinite() || !drawState.tipY.isFinite()) return@Canvas

        drawVirtualMediatorPen(
            drawScope = this,
            cache = renderCache,
            state = drawState,
            sizeScale = sizeScale,
            inkColor = inkColor,
            isDarkPad = isDarkPad
        )
    }
}

private fun drawVirtualMediatorPen(
    drawScope: DrawScope,
    cache: VirtualPenRenderCache,
    state: VirtualPenVisualState,
    sizeScale: Float,
    inkColor: Color,
    isDarkPad: Boolean
) = with(drawScope) {
    val tip = Offset(state.tipX, state.tipY)
    val finger = Offset(state.fingerX, state.fingerY)
    val gap = hypot((finger.x - tip.x).toDouble(), (finger.y - tip.y).toDouble()).toFloat()

    // Subtle mediator guide tether showing how the pen tip is lifted away from the finger
    if (gap > 6.dp.toPx()) {
        val tetherColor = if (isDarkPad) Color(0x6660A5FA) else Color(0x471D4ED8)
        drawLine(
            color = tetherColor,
            start = finger,
            end = tip,
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = cache.tetherDash
        )
        drawCircle(
            color = tetherColor.copy(alpha = tetherColor.alpha * 0.65f),
            radius = 5.0.dp.toPx(),
            center = finger,
            style = Stroke(width = 1.1.dp.toPx())
        )
    }

    // Crisp lightweight contact halo around the active writing tip (avoids per-frame radialGradient churn)
    val glowRadius = (10.5.dp.toPx() * sizeScale).coerceIn(8f, 30f)
    val glowColor = if (isDarkPad) Color(0x2860A5FA) else Color(0x242563EB)
    drawCircle(color = glowColor, radius = glowRadius, center = tip)
    drawCircle(
        color = inkColor,
        radius = (2.1.dp.toPx() * sizeScale).coerceAtLeast(1.8f),
        center = tip
    )

    val s = sizeScale * density * 0.68f
    cache.ensureGeometry(s)

    withTransform({
        translate(left = tip.x, top = tip.y)
        rotate(degrees = state.tiltDegrees.coerceIn(-132f, 132f), pivot = Offset.Zero)
    }) {
        val bodyHalfW = 4.9f * s
        val coneStart = -14.5f * s
        val gripEnd = -31.5f * s
        val barrelEnd = -74.0f * s
        val capEnd = -84.0f * s

        drawRoundRect(
            color = Color(0x24000000),
            topLeft = Offset(-bodyHalfW + 2.5f * s, barrelEnd + 2.0f * s),
            size = Size(bodyHalfW * 2f, -barrelEnd + coneStart - 1.5f * s),
            cornerRadius = CornerRadius(bodyHalfW, bodyHalfW)
        )
        drawPath(path = cache.conePath, brush = cache.coneBrush)
        drawPath(path = cache.leadPath, color = Color(0xFF0F172A))

        drawRoundRect(
            color = Color(0xFF1E293B),
            topLeft = Offset(-bodyHalfW * 0.96f, gripEnd),
            size = Size(bodyHalfW * 1.92f, coneStart - gripEnd + 0.8f * s),
            cornerRadius = CornerRadius(1.5f * s, 1.5f * s)
        )
        drawRect(
            color = Color(0xFFCBD5E1),
            topLeft = Offset(-bodyHalfW, gripEnd - 1.8f * s),
            size = Size(bodyHalfW * 2f, 2.0f * s)
        )
        drawRoundRect(
            brush = cache.barrelBrush,
            topLeft = Offset(-bodyHalfW, barrelEnd),
            size = Size(bodyHalfW * 2f, gripEnd - barrelEnd - 1.5f * s),
            cornerRadius = CornerRadius(2.0f * s, 2.0f * s)
        )
        drawLine(
            color = Color(0x6BFFFFFF),
            start = Offset(bodyHalfW * 0.32f, barrelEnd + 6f * s),
            end = Offset(bodyHalfW * 0.32f, gripEnd - 6f * s),
            strokeWidth = 1.2f * s,
            cap = StrokeCap.Round
        )
        drawRoundRect(
            brush = cache.capBrush,
            topLeft = Offset(-bodyHalfW * 0.94f, capEnd),
            size = Size(bodyHalfW * 1.88f, barrelEnd - capEnd + 3.0f * s),
            cornerRadius = CornerRadius(bodyHalfW * 0.95f, bodyHalfW * 0.95f)
        )
        drawRoundRect(
            color = Color(0xFFE2E8F0),
            topLeft = Offset(bodyHalfW * 0.65f, barrelEnd - 1.5f * s),
            size = Size(1.7f * s, 24f * s),
            cornerRadius = CornerRadius(1.0f * s, 1.0f * s)
        )
    }
}
