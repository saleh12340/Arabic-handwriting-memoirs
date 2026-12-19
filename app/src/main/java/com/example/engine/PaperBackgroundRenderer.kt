package com.example.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.example.model.PaperStyle
import com.example.model.WritingDirection

object PaperBackgroundRenderer {

    fun backgroundColor(paperStyle: PaperStyle): Color = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> Color(0xFFFFFDF7)
        PaperStyle.NARROW_RULED -> Color(0xFFFFFCF3)
        PaperStyle.GRID -> Color(0xFFFCFDF9)
        PaperStyle.BLANK_WHITE -> Color(0xFFFFFFFF)
        PaperStyle.DARK_PAPER -> Color(0xFF171C26)
    }

    fun backgroundArgb(paperStyle: PaperStyle): Int = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> 0xFFFFFDF7.toInt()
        PaperStyle.NARROW_RULED -> 0xFFFFFCF3.toInt()
        PaperStyle.GRID -> 0xFFFCFDF9.toInt()
        PaperStyle.BLANK_WHITE -> 0xFFFFFFFF.toInt()
        PaperStyle.DARK_PAPER -> 0xFF171C26.toInt()
    }

    fun marginColor(paperStyle: PaperStyle): Color = when (paperStyle) {
        PaperStyle.DARK_PAPER -> Color(0xFF8E4A53).copy(alpha = 0.45f)
        else -> Color(0xFFE07A7A).copy(alpha = 0.45f)
    }

    fun ruleColor(paperStyle: PaperStyle): Color = when (paperStyle) {
        PaperStyle.DARK_PAPER -> Color(0xFF39465E)
        PaperStyle.GRID -> Color(0xFFD5E1EB)
        else -> Color(0xFFC9D9EC)
    }

    fun drawPaperLines(
        drawScope: DrawScope,
        paperStyle: PaperStyle,
        direction: WritingDirection,
        lineHeightPx: Float,
        topPaddingPx: Float,
        horizontalPaddingPx: Float
    ) {
        val width = drawScope.size.width
        val height = drawScope.size.height
        val ruleColor = ruleColor(paperStyle)
        val marginColor = marginColor(paperStyle)

        drawScope.drawRect(color = backgroundColor(paperStyle))

        when (paperStyle) {
            PaperStyle.STANDARD_RULED,
            PaperStyle.NARROW_RULED,
            PaperStyle.DARK_PAPER -> {
                val baselineRatio = 0.84f
                var y = topPaddingPx + lineHeightPx * baselineRatio
                while (y < height) {
                    drawScope.drawLine(
                        color = ruleColor,
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.6f
                    )
                    y += lineHeightPx
                }

                // Vertical notebook margin line (left for LTR, right for RTL)
                val marginX = if (direction == WritingDirection.LTR) {
                    (horizontalPaddingPx * 0.78f).coerceAtLeast(18f)
                } else {
                    width - (horizontalPaddingPx * 0.78f).coerceAtLeast(18f)
                }
                drawScope.drawLine(
                    color = marginColor,
                    start = Offset(marginX, 0f),
                    end = Offset(marginX, height),
                    strokeWidth = 2f
                )
            }

            PaperStyle.GRID -> {
                val cell = (lineHeightPx * 0.5f).coerceAtLeast(18f)
                var x = 0f
                while (x < width) {
                    drawScope.drawLine(
                        color = ruleColor.copy(alpha = 0.75f),
                        start = Offset(x, 0f),
                        end = Offset(x, height),
                        strokeWidth = 1.2f
                    )
                    x += cell
                }
                var y = topPaddingPx + lineHeightPx * 0.84f
                // Draw upward first to fill top
                var upY = y - cell
                while (upY > 0f) {
                    drawScope.drawLine(
                        color = ruleColor.copy(alpha = 0.75f),
                        start = Offset(0f, upY),
                        end = Offset(width, upY),
                        strokeWidth = 1.2f
                    )
                    upY -= cell
                }
                while (y < height) {
                    drawScope.drawLine(
                        color = ruleColor.copy(alpha = 0.75f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.2f
                    )
                    y += cell
                }
            }

            PaperStyle.BLANK_WHITE -> Unit
        }
    }
}
