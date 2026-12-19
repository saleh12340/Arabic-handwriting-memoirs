package com.example.engine

import androidx.compose.ui.geometry.Rect
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.WordTokenType
import com.example.model.WritingDirection

data class PlacedWord(
    val tokenIndex: Int,
    val token: LiftedToken,
    val lineIndex: Int,
    val rect: Rect,
    val scale: Float
)

data class CursorAnchor(
    val lineIndex: Int,
    val x: Float,
    val topY: Float,
    val bottomY: Float
)

data class NotebookLayoutResult(
    val placedWords: List<PlacedWord>,
    val totalLines: Int,
    val cursorAnchor: CursorAnchor
)

object NotebookLayoutEngine {

    fun lineHeightDpForPaper(paperStyle: PaperStyle): Float = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> 54f
        PaperStyle.NARROW_RULED -> 40f
        PaperStyle.GRID -> 48f
        PaperStyle.BLANK_WHITE -> 52f
        PaperStyle.DARK_PAPER -> 52f
    }

    fun layoutTokens(
        tokens: List<LiftedToken>,
        direction: WritingDirection,
        canvasWidthPx: Float,
        lineHeightPx: Float,
        topPaddingPx: Float,
        horizontalPaddingPx: Float,
        wordSpacingPx: Float,
        liftedWordScale: Float,
        padReferenceHeightPx: Float
    ): NotebookLayoutResult {
        if (canvasWidthPx <= 0f || lineHeightPx <= 0f) {
            return NotebookLayoutResult(
                placedWords = emptyList(),
                totalLines = 1,
                cursorAnchor = CursorAnchor(0, horizontalPaddingPx, topPaddingPx, topPaddingPx + lineHeightPx)
            )
        }

        val maxLineWidth = (canvasWidthPx - horizontalPaddingPx * 2f).coerceAtLeast(48f)
        val targetWordHeight = lineHeightPx * 0.66f * liftedWordScale.coerceIn(0.6f, 1.5f)
        val minEffectiveHeight = (padReferenceHeightPx * 0.16f).coerceAtLeast(24f)

        val placed = mutableListOf<PlacedWord>()
        var lineIndex = 0
        val startX = if (direction == WritingDirection.LTR) {
            horizontalPaddingPx
        } else {
            canvasWidthPx - horizontalPaddingPx
        }
        var cursorX = startX

        for ((index, token) in tokens.withIndex()) {
            when (token.type) {
                WordTokenType.LINE_BREAK -> {
                    lineIndex++
                    cursorX = startX
                }

                WordTokenType.SPACE -> {
                    val spaceWidth = wordSpacingPx * 1.85f
                    if (direction == WritingDirection.LTR) {
                        if (cursorX > horizontalPaddingPx && cursorX + spaceWidth > canvasWidthPx - horizontalPaddingPx) {
                            lineIndex++
                            cursorX = horizontalPaddingPx
                        } else {
                            cursorX += spaceWidth
                        }
                    } else {
                        if (cursorX < startX && cursorX - spaceWidth < horizontalPaddingPx) {
                            lineIndex++
                            cursorX = startX
                        } else {
                            cursorX -= spaceWidth
                        }
                    }
                }

                WordTokenType.WORD -> {
                    val tokenW = token.width.coerceAtLeast(12f)
                    val tokenH = token.height.coerceAtLeast(12f)
                    val effectiveH = tokenH.coerceAtLeast(minEffectiveHeight)
                    var scale = targetWordHeight / effectiveH
                    if (tokenW * scale > maxLineWidth) {
                        scale = maxLineWidth / tokenW
                    }
                    val scaledW = tokenW * scale
                    val scaledH = tokenH * scale

                    val wordLeft: Float
                    if (direction == WritingDirection.LTR) {
                        if (cursorX > horizontalPaddingPx && cursorX + scaledW > canvasWidthPx - horizontalPaddingPx) {
                            lineIndex++
                            cursorX = horizontalPaddingPx
                        }
                        wordLeft = cursorX
                        cursorX += scaledW + wordSpacingPx
                    } else {
                        if (cursorX < startX && cursorX - scaledW < horizontalPaddingPx) {
                            lineIndex++
                            cursorX = startX
                        }
                        wordLeft = cursorX - scaledW
                        cursorX = wordLeft - wordSpacingPx
                    }

                    val lineTop = topPaddingPx + lineIndex * lineHeightPx
                    val baselineY = lineTop + lineHeightPx * 0.84f
                    val ratio = token.baselineRatio.coerceIn(0.45f, 1.0f)
                    val rawTop = baselineY - scaledH * ratio
                    val wordTop = rawTop.coerceAtLeast(lineTop + lineHeightPx * 0.02f)

                    placed.add(
                        PlacedWord(
                            tokenIndex = index,
                            token = token,
                            lineIndex = lineIndex,
                            rect = Rect(
                                left = wordLeft,
                                top = wordTop,
                                right = wordLeft + scaledW,
                                bottom = wordTop + scaledH
                            ),
                            scale = scale
                        )
                    )
                }
            }
        }

        val cursorLineTop = topPaddingPx + lineIndex * lineHeightPx
        val cursorAnchor = CursorAnchor(
            lineIndex = lineIndex,
            x = cursorX.coerceIn(horizontalPaddingPx, canvasWidthPx - horizontalPaddingPx),
            topY = cursorLineTop + lineHeightPx * 0.22f,
            bottomY = cursorLineTop + lineHeightPx * 0.82f
        )

        return NotebookLayoutResult(
            placedWords = placed,
            totalLines = (lineIndex + 1).coerceAtLeast(1),
            cursorAnchor = cursorAnchor
        )
    }

    fun predictTargetRectForNextWord(
        existingTokens: List<LiftedToken>,
        candidateToken: LiftedToken,
        insertAtIndex: Int?,
        direction: WritingDirection,
        canvasWidthPx: Float,
        lineHeightPx: Float,
        topPaddingPx: Float,
        horizontalPaddingPx: Float,
        wordSpacingPx: Float,
        liftedWordScale: Float,
        padReferenceHeightPx: Float
    ): PlacedWord? {
        val augmented = existingTokens.toMutableList()
        val targetIndex = if (insertAtIndex != null && insertAtIndex in 0..augmented.size) {
            augmented.add(insertAtIndex, candidateToken)
            insertAtIndex
        } else {
            augmented.add(candidateToken)
            augmented.lastIndex
        }

        val layout = layoutTokens(
            tokens = augmented,
            direction = direction,
            canvasWidthPx = canvasWidthPx,
            lineHeightPx = lineHeightPx,
            topPaddingPx = topPaddingPx,
            horizontalPaddingPx = horizontalPaddingPx,
            wordSpacingPx = wordSpacingPx,
            liftedWordScale = liftedWordScale,
            padReferenceHeightPx = padReferenceHeightPx
        )
        return layout.placedWords.firstOrNull { it.tokenIndex == targetIndex }
    }
}
