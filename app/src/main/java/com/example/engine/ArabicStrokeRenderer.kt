package com.example.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.model.InkColor
import com.example.model.PaperStyle
import com.example.model.VecPoint
import com.example.model.VectorStroke

/**
 * Arabic-aware vector stroke renderer using smooth Catmull-Rom cubic Bezier curves.
 * Preserves connected baselines, sharp teeth/corners, descenders (ر/و/ي/ن/ج), and crisp
 * dots/hamzas across the live pad, notebook sheet, thumbnails, PNG/PDF exports, and
 * monochrome thermal printing.
 */
object ArabicStrokeRenderer {

    fun buildCatmullRomComposePath(
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f,
        tension: Float = 0.5f
    ): Path {
        val path = Path()
        if (points.size < 2) return path

        val first = points.first()
        path.moveTo(offsetX + first.x * scale, offsetY + first.y * scale)

        if (points.size == 2) {
            val second = points[1]
            path.lineTo(offsetX + second.x * scale, offsetY + second.y * scale)
            return path
        }

        val lastIdx = points.lastIndex
        for (i in 0 until lastIdx) {
            val p0 = if (i == 0) points[0] else points[i - 1]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = if (i + 2 <= lastIdx) points[i + 2] else points[lastIdx]
            val (cp1, cp2) = StrokeSmoothingEngine.catmullRomControlPoints(p0, p1, p2, p3, tension)
            path.cubicTo(
                offsetX + cp1.x * scale,
                offsetY + cp1.y * scale,
                offsetX + cp2.x * scale,
                offsetY + cp2.y * scale,
                offsetX + p2.x * scale,
                offsetY + p2.y * scale
            )
        }
        return path
    }

    fun buildCatmullRomAndroidPath(
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f,
        tension: Float = 0.5f
    ): android.graphics.Path {
        val path = android.graphics.Path()
        if (points.size < 2) return path

        val first = points.first()
        path.moveTo(offsetX + first.x * scale, offsetY + first.y * scale)

        if (points.size == 2) {
            val second = points[1]
            path.lineTo(offsetX + second.x * scale, offsetY + second.y * scale)
            return path
        }

        val lastIdx = points.lastIndex
        for (i in 0 until lastIdx) {
            val p0 = if (i == 0) points[0] else points[i - 1]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = if (i + 2 <= lastIdx) points[i + 2] else points[lastIdx]
            val (cp1, cp2) = StrokeSmoothingEngine.catmullRomControlPoints(p0, p1, p2, p3, tension)
            path.cubicTo(
                offsetX + cp1.x * scale,
                offsetY + cp1.y * scale,
                offsetX + cp2.x * scale,
                offsetY + cp2.y * scale,
                offsetX + p2.x * scale,
                offsetY + p2.y * scale
            )
        }
        return path
    }

    fun drawStroke(
        drawScope: DrawScope,
        stroke: VectorStroke,
        paperStyle: PaperStyle,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f,
        strokeWidthPx: Float,
        alpha: Float = 1f,
        overrideColor: Color? = null
    ) {
        if (stroke.points.isEmpty()) return
        val baseColor = overrideColor ?: InkColor.fromName(stroke.colorName).colorForPaper(paperStyle)
        val color = baseColor.copy(alpha = baseColor.alpha * alpha)

        if (stroke.points.size == 1) {
            val pt = stroke.points.first()
            drawScope.drawCircle(
                color = color,
                radius = (strokeWidthPx * 0.56f).coerceAtLeast(1.5f),
                center = Offset(offsetX + pt.x * scale, offsetY + pt.y * scale)
            )
            return
        }

        val path = buildCatmullRomComposePath(
            points = stroke.points,
            offsetX = offsetX,
            offsetY = offsetY,
            scale = scale
        )
        drawScope.drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = strokeWidthPx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}
