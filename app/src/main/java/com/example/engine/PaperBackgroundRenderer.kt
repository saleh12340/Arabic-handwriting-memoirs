package com.example.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.model.PaperRuleColor
import com.example.model.PaperStyle
import com.example.model.WritingDirection

object PaperBackgroundRenderer {

    fun backgroundColor(paperStyle: PaperStyle): Color = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> Color(0xFFFFFDF7)
        PaperStyle.NARROW_RULED -> Color(0xFFFFFCF5)
        PaperStyle.GRID -> Color(0xFFFCFDF9)
        PaperStyle.BLANK_WHITE -> Color(0xFFFFFFFF)
        PaperStyle.DARK_PAPER -> Color(0xFF171C26)
    }

    fun backgroundArgb(paperStyle: PaperStyle): Int = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> 0xFFFFFDF7.toInt()
        PaperStyle.NARROW_RULED -> 0xFFFFFCF5.toInt()
        PaperStyle.GRID -> 0xFFFCFDF9.toInt()
        PaperStyle.BLANK_WHITE -> 0xFFFFFFFF.toInt()
        PaperStyle.DARK_PAPER -> 0xFF171C26.toInt()
    }

    fun marginColor(paperStyle: PaperStyle): Color = when (paperStyle) {
        PaperStyle.DARK_PAPER -> Color(0xFF8E4A53).copy(alpha = 0.42f)
        else -> Color(0xFFD97373).copy(alpha = 0.40f)
    }

    fun ruleColor(
        paperStyle: PaperStyle,
        ruleColorPreset: PaperRuleColor = PaperRuleColor.CLASSIC_BLUE
    ): Color = ruleColorPreset.colorForPaper(paperStyle)

    fun drawPaperLines(
        drawScope: DrawScope,
        paperStyle: PaperStyle,
        direction: WritingDirection,
        lineHeightPx: Float,
        topPaddingPx: Float,
        horizontalPaddingPx: Float,
        linesPerPage: Int = NotebookLayoutEngine.DEFAULT_LINES_PER_PAGE,
        ruleColorPreset: PaperRuleColor = PaperRuleColor.CLASSIC_BLUE
    ) {
        val width = drawScope.size.width
        val height = drawScope.size.height
        val ruleColor = ruleColor(paperStyle, ruleColorPreset)
        val marginColor = marginColor(paperStyle)
        val pageDividerColor = if (paperStyle == PaperStyle.DARK_PAPER) {
            Color(0xFFE4B45C).copy(alpha = 0.45f)
        } else {
            Color(0xFFB87D1E).copy(alpha = 0.45f)
        }
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

        drawScope.drawRect(color = backgroundColor(paperStyle))

        when (paperStyle) {
            PaperStyle.STANDARD_RULED,
            PaperStyle.NARROW_RULED,
            PaperStyle.DARK_PAPER -> {
                val baselineRatio = 0.80f
                var lineIdx = 0
                var y = topPaddingPx + lineHeightPx * baselineRatio
                while (y < height) {
                    drawScope.drawLine(
                        color = ruleColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.3f
                    )
                    lineIdx++
                    if (linesPerPage > 0 && lineIdx % linesPerPage == 0) {
                        val divY = topPaddingPx + lineIdx * lineHeightPx
                        if (divY < height) {
                            drawScope.drawLine(
                                color = pageDividerColor,
                                start = Offset(0f, divY),
                                end = Offset(width, divY),
                                strokeWidth = 2.2f,
                                pathEffect = dashEffect
                            )
                        }
                    }
                    y += lineHeightPx
                }

                val marginX = if (direction == WritingDirection.LTR) {
                    (horizontalPaddingPx * 0.82f).coerceAtLeast(16f)
                } else {
                    width - (horizontalPaddingPx * 0.82f).coerceAtLeast(16f)
                }
                drawScope.drawLine(
                    color = marginColor,
                    start = Offset(marginX, 0f),
                    end = Offset(marginX, height),
                    strokeWidth = 1.6f
                )
            }

            PaperStyle.GRID -> {
                val cell = (lineHeightPx * 0.5f).coerceAtLeast(16f)
                var x = 0f
                while (x < width) {
                    drawScope.drawLine(
                        color = ruleColor.copy(alpha = 0.72f),
                        start = Offset(x, 0f),
                        end = Offset(x, height),
                        strokeWidth = 1.1f
                    )
                    x += cell
                }
                var y = topPaddingPx + lineHeightPx * 0.80f
                var upY = y - cell
                while (upY > 0f) {
                    drawScope.drawLine(
                        color = ruleColor.copy(alpha = 0.72f),
                        start = Offset(0f, upY),
                        end = Offset(width, upY),
                        strokeWidth = 1.1f
                    )
                    upY -= cell
                }
                while (y < height) {
                    drawScope.drawLine(
                        color = ruleColor.copy(alpha = 0.72f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.1f
                    )
                    y += cell
                }
            }

            PaperStyle.BLANK_WHITE -> Unit
        }
    }
}
