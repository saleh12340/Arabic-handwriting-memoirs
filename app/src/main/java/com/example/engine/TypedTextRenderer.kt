package com.example.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.example.model.InkColor
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.WordTokenType
import java.util.UUID

/**
 * Shared measurement and HarfBuzz-shaped rendering engine for optional keyboard-typed words.
 * Uses the exact same LiftedToken coordinate space and baselineRatio as handwritten strokes
 * so typed and handwritten words mix cleanly on the same line, export identically to PNG/PDF,
 * and print cleanly as monochrome ESC/POS raster bitmaps without garbled Arabic symbols.
 */
object TypedTextRenderer {

    // Matches the visual height proportion of a comfortable word written in the bottom pad
    const val BASE_TEXT_SIZE_PX = 128f
    const val BASE_TEXT_HEIGHT_PX = 152f
    const val DEFAULT_BASELINE_RATIO = 0.78f

    private fun configurePaint(
        paint: Paint,
        textSizePx: Float,
        thicknessName: String,
        colorArgb: Int
    ) {
        val thickness = StrokeThickness.fromName(thicknessName)
        paint.isAntiAlias = true
        paint.color = colorArgb
        paint.textSize = textSizePx.coerceAtLeast(1f)
        paint.textAlign = Paint.Align.LEFT
        paint.typeface = when (thickness) {
            StrokeThickness.THICK -> Typeface.DEFAULT_BOLD
            else -> Typeface.DEFAULT
        }
        paint.isFakeBoldText = thickness == StrokeThickness.MEDIUM
    }

    /**
     * Measures a typed word in normalized pad units. Falls back cleanly in pure JVM unit tests
     * where Android Paint is not mocked.
     */
    fun measureNormalizedSize(
        word: String,
        thicknessName: String = StrokeThickness.MEDIUM.name
    ): Pair<Float, Float> {
        val clean = word.trim()
        if (clean.isEmpty()) return 14f to BASE_TEXT_HEIGHT_PX
        return runCatching {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            configurePaint(paint, BASE_TEXT_SIZE_PX, thicknessName, 0xFF000000.toInt())
            val measuredW = paint.measureText(clean)
            val fm = paint.fontMetrics
            val measuredH = (fm.descent - fm.ascent).coerceAtLeast(BASE_TEXT_SIZE_PX * 0.9f)
            val padH = (BASE_TEXT_HEIGHT_PX - measuredH).coerceAtLeast(0f)
            val finalW = (measuredW + 14f).coerceAtLeast(24f)
            val finalH = (measuredH + padH * 0.25f).coerceAtLeast(BASE_TEXT_HEIGHT_PX * 0.85f)
            if (finalW.isFinite() && finalH.isFinite()) finalW to finalH else fallbackMeasure(clean)
        }.getOrElse {
            fallbackMeasure(clean)
        }
    }

    private fun fallbackMeasure(word: String): Pair<Float, Float> {
        val width = (word.length * 64f + 16f).coerceAtLeast(36f)
        return width to BASE_TEXT_HEIGHT_PX
    }

    fun buildTypedWordToken(
        word: String,
        colorName: String,
        thicknessName: String,
        scaleFactor: Float
    ): LiftedToken {
        val clean = word.trim()
        val (w, h) = measureNormalizedSize(clean, thicknessName)
        return LiftedToken(
            id = UUID.randomUUID().toString(),
            type = WordTokenType.WORD,
            strokes = emptyList(),
            width = w,
            height = h,
            baselineRatio = DEFAULT_BASELINE_RATIO,
            scaleFactor = scaleFactor.coerceIn(0.50f, 1.40f),
            createdAt = System.currentTimeMillis(),
            text = clean,
            textColorName = colorName,
            textThicknessName = thicknessName
        )
    }

    /**
     * Converts multi-word and multi-line typed input into ordered WORD and LINE_BREAK tokens.
     */
    fun tokenizeTypedInput(
        rawText: String,
        colorName: String = InkColor.BLACK.name,
        thicknessName: String = StrokeThickness.MEDIUM.name,
        scaleFactor: Float = 0.78f
    ): List<LiftedToken> {
        if (rawText.isBlank()) return emptyList()
        val normalizedLines = rawText.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val result = mutableListOf<LiftedToken>()

        normalizedLines.forEachIndexed { lineIdx, line ->
            if (lineIdx > 0) {
                result.add(LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.LINE_BREAK))
            }
            val words = line.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            for (word in words) {
                result.add(
                    buildTypedWordToken(
                        word = word,
                        colorName = colorName,
                        thicknessName = thicknessName,
                        scaleFactor = scaleFactor
                    )
                )
            }
        }
        return result
    }

    fun drawTypedTokenOnAndroidCanvas(
        canvas: Canvas,
        token: LiftedToken,
        left: Float,
        top: Float,
        height: Float,
        scale: Float,
        paperStyle: PaperStyle,
        overrideColorArgb: Int? = null
    ) {
        val text = token.text ?: return
        if (text.isBlank()) return
        if (!left.isFinite() || !top.isFinite() || !height.isFinite() || !scale.isFinite()) return

        val colorArgb = overrideColorArgb
            ?: InkColor.fromName(token.textColorName).argbForPaper(paperStyle)
        val textSizePx = (BASE_TEXT_SIZE_PX * scale).coerceAtLeast(6f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        configurePaint(paint, textSizePx, token.textThicknessName, colorArgb)

        val baselineY = top + height * token.baselineRatio.coerceIn(0.45f, 1.0f)
        val drawX = left + 7f * scale
        canvas.drawText(text, drawX, baselineY, paint)
    }

    fun drawTypedTokenOnComposeCanvas(
        drawScope: DrawScope,
        token: LiftedToken,
        left: Float,
        top: Float,
        height: Float,
        scale: Float,
        paperStyle: PaperStyle
    ) {
        if (!token.isTypedText) return
        drawScope.drawIntoCanvas { canvas ->
            drawTypedTokenOnAndroidCanvas(
                canvas = canvas.nativeCanvas,
                token = token,
                left = left,
                top = top,
                height = height,
                scale = scale,
                paperStyle = paperStyle
            )
        }
    }
}
