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
    ): Path = ArabicStrokeRenderer.buildCatmullRomComposePath(
        points = points,
        offsetX = offsetX,
        offsetY = offsetY,
        scale = scale
    )

    fun buildSmoothAndroidPath(
        points: List<VecPoint>,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        scale: Float = 1f
    ): android.graphics.Path = ArabicStrokeRenderer.buildCatmullRomAndroidPath(
        points = points,
        offsetX = offsetX,
        offsetY = offsetY,
        scale = scale
    )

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
    ) = ArabicStrokeRenderer.drawStroke(
        drawScope = drawScope,
        stroke = stroke,
        paperStyle = paperStyle,
        offsetX = offsetX,
        offsetY = offsetY,
        scale = scale,
        strokeWidthPx = strokeWidthPx,
        alpha = alpha,
        overrideColor = overrideColor
    )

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
