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
 * Uses allocation-free control-point evaluation and reusable Path builders so live drawing
 * and completed-stroke rendering stay silky smooth even on long sessions and older devices.
 */
object ArabicStrokeRenderer {

    private val scratchControlPoints = ThreadLocal.withInitial { FloatArray(4) }

    /**
     * Populates [targetPath] cleanly from [points] without allocating temporary Pair/VecPoint objects.
     * Reuses the caller's [targetPath] buffer via `reset()`.
     */
    fun writeCatmullRomComposePath(
        targetPath: Path,
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f,
        tension: Float = 0.5f
    ) {
        targetPath.reset()
        val size = points.size
        if (size < 2) return

        val first = points[0]
        targetPath.moveTo(offsetX + first.x * scale, offsetY + first.y * scale)

        if (size == 2) {
            val second = points[1]
            targetPath.lineTo(offsetX + second.x * scale, offsetY + second.y * scale)
            return
        }

        val cp = scratchControlPoints.get() ?: FloatArray(4)
        val lastIdx = size - 1
        for (i in 0 until lastIdx) {
            val p0 = if (i == 0) points[0] else points[i - 1]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = if (i + 2 <= lastIdx) points[i + 2] else points[lastIdx]
            StrokeSmoothingEngine.catmullRomWrite(p0, p1, p2, p3, cp, tension)
            targetPath.cubicTo(
                offsetX + cp[0] * scale,
                offsetY + cp[1] * scale,
                offsetX + cp[2] * scale,
                offsetY + cp[3] * scale,
                offsetX + p2.x * scale,
                offsetY + p2.y * scale
            )
        }
    }

    fun buildCatmullRomComposePath(
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f,
        tension: Float = 0.5f
    ): Path {
        val path = Path()
        writeCatmullRomComposePath(path, points, offsetX, offsetY, scale, tension)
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
        val size = points.size
        if (size < 2) return path

        val first = points[0]
        path.moveTo(offsetX + first.x * scale, offsetY + first.y * scale)

        if (size == 2) {
            val second = points[1]
            path.lineTo(offsetX + second.x * scale, offsetY + second.y * scale)
            return path
        }

        val cp = scratchControlPoints.get() ?: FloatArray(4)
        val lastIdx = size - 1
        for (i in 0 until lastIdx) {
            val p0 = if (i == 0) points[0] else points[i - 1]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = if (i + 2 <= lastIdx) points[i + 2] else points[lastIdx]
            StrokeSmoothingEngine.catmullRomWrite(p0, p1, p2, p3, cp, tension)
            path.cubicTo(
                offsetX + cp[0] * scale,
                offsetY + cp[1] * scale,
                offsetX + cp[2] * scale,
                offsetY + cp[3] * scale,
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
        val color = if (alpha >= 0.999f) baseColor else baseColor.copy(alpha = baseColor.alpha * alpha)

        if (stroke.points.size == 1) {
            val pt = stroke.points[0]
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

    /**
     * Draws a pre-cached Compose [Path] (or single dot) with zero path rebuilding allocations.
     */
    fun drawCachedStrokePath(
        drawScope: DrawScope,
        cachedPath: Path?,
        singleDot: VecPoint?,
        color: Color,
        strokeWidthPx: Float
    ) {
        if (singleDot != null) {
            drawScope.drawCircle(
                color = color,
                radius = (strokeWidthPx * 0.56f).coerceAtLeast(1.5f),
                center = Offset(singleDot.x, singleDot.y)
            )
            return
        }
        if (cachedPath != null) {
            drawScope.drawPath(
                path = cachedPath,
                color = color,
                style = Stroke(
                    width = strokeWidthPx,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}
