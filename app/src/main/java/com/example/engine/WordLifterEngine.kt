package com.example.engine

import androidx.compose.ui.geometry.Rect
import com.example.model.LiftedToken
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import java.util.UUID

data class NormalizedWordResult(
    val token: LiftedToken,
    val sourceBounds: Rect
)

object WordLifterEngine {

    const val PAD_BASELINE_RATIO = 0.61f

    fun computeTightBounds(strokes: List<VectorStroke>): Rect? {
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var hasPoint = false

        for (stroke in strokes) {
            for (pt in stroke.points) {
                hasPoint = true
                if (pt.x < minX) minX = pt.x
                if (pt.y < minY) minY = pt.y
                if (pt.x > maxX) maxX = pt.x
                if (pt.y > maxY) maxY = pt.y
            }
        }

        if (!hasPoint) return null

        val rawW = maxX - minX
        val rawH = maxY - minY
        val padX = if (rawW < 14f) (14f - rawW) * 0.5f else 0f
        val padY = if (rawH < 14f) (14f - rawH) * 0.5f else 0f

        return Rect(
            left = minX - padX,
            top = minY - padY,
            right = maxX + padX,
            bottom = maxY + padY
        )
    }

    fun normalizeWord(
        strokes: List<VectorStroke>,
        padBaselineY: Float? = null,
        tokenScale: Float = 0.78f
    ): NormalizedWordResult? {
        val nonEmpty = strokes.filter { it.points.isNotEmpty() }
        if (nonEmpty.isEmpty()) return null

        val bounds = computeTightBounds(nonEmpty) ?: return null
        val normalizedStrokes = nonEmpty.map { stroke ->
            stroke.copy(
                points = stroke.points.map { pt ->
                    VecPoint(
                        x = pt.x - bounds.left,
                        y = pt.y - bounds.top
                    )
                }
            )
        }

        val safeW = bounds.width.coerceAtLeast(14f)
        val safeH = bounds.height.coerceAtLeast(14f)

        // Preserve where the writing pad's baseline intersects the word so Arabic descenders
        // (ر، و، ي، ن، ج، ح) naturally dip below the notebook line.
        val baselineRatio = if (padBaselineY != null && padBaselineY > 0f) {
            val rawRatio = (padBaselineY - bounds.top) / safeH
            if (rawRatio in 0.35f..1.15f) rawRatio.coerceIn(0.45f, 1.0f) else 1f
        } else {
            1f
        }

        val token = LiftedToken(
            id = UUID.randomUUID().toString(),
            type = WordTokenType.WORD,
            strokes = normalizedStrokes,
            width = safeW,
            height = safeH,
            baselineRatio = baselineRatio,
            scaleFactor = tokenScale.coerceIn(0.50f, 1.40f),
            createdAt = System.currentTimeMillis()
        )

        return NormalizedWordResult(token = token, sourceBounds = bounds)
    }

    fun denormalizeWordIntoPad(
        token: LiftedToken,
        padWidthPx: Float,
        padHeightPx: Float
    ): List<VectorStroke> {
        if (token.strokes.isEmpty() || padWidthPx <= 0f || padHeightPx <= 0f) return emptyList()
        val safeW = token.width.coerceAtLeast(1f)
        val safeH = token.height.coerceAtLeast(1f)
        val targetMaxW = padWidthPx * 0.72f
        val targetMaxH = padHeightPx * 0.62f
        val scale = minOf(targetMaxW / safeW, targetMaxH / safeH)

        val drawnW = safeW * scale
        val drawnH = safeH * scale
        val offsetX = (padWidthPx - drawnW) * 0.5f
        val padBaselineY = padHeightPx * PAD_BASELINE_RATIO
        val rawOffsetY = padBaselineY - drawnH * token.baselineRatio.coerceIn(0.45f, 1.0f)
        val maxTop = (padHeightPx - drawnH - 8f).coerceAtLeast(8f)
        val offsetY = rawOffsetY.coerceIn(8f, maxTop)

        return token.strokes.map { stroke ->
            stroke.copy(
                points = stroke.points.map { pt ->
                    VecPoint(
                        x = offsetX + pt.x * scale,
                        y = offsetY + pt.y * scale
                    )
                }
            )
        }
    }
}
