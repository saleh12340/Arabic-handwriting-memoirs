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
import com.example.model.StrokeThickness
import com.example.model.VecPoint
import com.example.model.VectorStroke

object PathSmoothing {

    fun buildSmoothComposePath(
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f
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

        for (i in 1 until points.size - 1) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) * 0.5f
            val midY = (curr.y + next.y) * 0.5f
            path.quadraticTo(
                offsetX + curr.x * scale,
                offsetY + curr.y * scale,
                offsetX + midX * scale,
                offsetY + midY * scale
            )
        }

        val last = points.last()
        path.lineTo(offsetX + last.x * scale, offsetY + last.y * scale)
        return path
    }

    fun buildSmoothAndroidPath(
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f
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

        for (i in 1 until points.size - 1) {
            val curr = points[i]
            val next = points[i + 1]
            val midX = (curr.x + next.x) * 0.5f
            val midY = (curr.y + next.y) * 0.5f
            path.quadTo(
                offsetX + curr.x * scale,
                offsetY + curr.y * scale,
                offsetX + midX * scale,
                offsetY + midY * scale
            )
        }

        val last = points.last()
        path.lineTo(offsetX + last.x * scale, offsetY + last.y * scale)
        return path
    }

    fun drawVectorStroke(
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
                radius = (strokeWidthPx * 0.55f).coerceAtLeast(1.5f),
                center = Offset(offsetX + pt.x * scale, offsetY + pt.y * scale)
            )
            return
        }

        val path = buildSmoothComposePath(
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

    fun strokeWidthForPad(drawScope: DrawScope, thicknessName: String): Float {
        val thickness = StrokeThickness.fromName(thicknessName)
        return with(drawScope) { (thickness.padStrokeDp * 0.82f * density).coerceAtLeast(1.8f) }
    }

    fun strokeWidthForNotebook(
        drawScope: DrawScope,
        thicknessName: String,
        liftedWordScale: Float
    ): Float {
        val thickness = StrokeThickness.fromName(thicknessName)
        return with(drawScope) { (thickness.notebookStrokeDp * density * liftedWordScale).coerceAtLeast(1.05f) }
    }
}
