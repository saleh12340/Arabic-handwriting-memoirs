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
    val cursorAnchor: CursorAnchor,
    val linesPerPage: Int,
    val totalPages: Int
)

object NotebookLayoutEngine {

    const val DEFAULT_LINES_PER_PAGE = 22

    fun baseLineHeightDpForPaper(paperStyle: PaperStyle): Float = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> 44f
        PaperStyle.NARROW_RULED -> 36f
        PaperStyle.GRID -> 40f
        PaperStyle.BLANK_WHITE -> 42f
        PaperStyle.DARK_PAPER -> 42f
    }

    fun lineHeightDpForPaper(paperStyle: PaperStyle, lineHeightScale: Float = 0.85f): Float {
        return (baseLineHeightDpForPaper(paperStyle) * lineHeightScale.coerceIn(0.65f, 1.35f))
            .coerceIn(28f, 64f)
    }

    fun pageIndexForLine(lineIndex: Int, linesPerPage: Int = DEFAULT_LINES_PER_PAGE): Int {
        return (lineIndex.coerceAtLeast(0)) / linesPerPage.coerceAtLeast(1)
    }

    fun lineRangeForPage(pageIndex: Int, linesPerPage: Int = DEFAULT_LINES_PER_PAGE): IntRange {
        val safePage = pageIndex.coerceAtLeast(0)
        val start = safePage * linesPerPage
        return start until (start + linesPerPage)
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
        padReferenceHeightPx: Float,
        linesPerPage: Int = DEFAULT_LINES_PER_PAGE
    ): NotebookLayoutResult {
        if (canvasWidthPx <= 0f || lineHeightPx <= 0f) {
            return NotebookLayoutResult(
                placedWords = emptyList(),
                totalLines = 1,
                cursorAnchor = CursorAnchor(0, horizontalPaddingPx, topPaddingPx, topPaddingPx + lineHeightPx),
                linesPerPage = linesPerPage,
                totalPages = 1
            )
        }

        val maxLineWidth = (canvasWidthPx - horizontalPaddingPx * 2f).coerceAtLeast(40f)
        val targetWordHeight = lineHeightPx * 0.64f * liftedWordScale.coerceIn(0.55f, 1.4f)
        val minEffectiveHeight = (padReferenceHeightPx * 0.14f).coerceAtLeast(20f)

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
                    val spaceWidth = wordSpacingPx * 1.7f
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
                    val tokenW = token.width.coerceAtLeast(10f)
                    val tokenH = token.height.coerceAtLeast(10f)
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
                    val baselineY = lineTop + lineHeightPx * 0.80f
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

        val totalLines = (lineIndex + 1).coerceAtLeast(1)
        val totalPages = ((totalLines - 1) / linesPerPage + 1).coerceAtLeast(1)
        val cursorLineTop = topPaddingPx + lineIndex * lineHeightPx
        val cursorAnchor = CursorAnchor(
            lineIndex = lineIndex,
            x = cursorX.coerceIn(horizontalPaddingPx, canvasWidthPx - horizontalPaddingPx),
            topY = cursorLineTop + lineHeightPx * 0.18f,
            bottomY = cursorLineTop + lineHeightPx * 0.80f
        )

        return NotebookLayoutResult(
            placedWords = placed,
            totalLines = totalLines,
            cursorAnchor = cursorAnchor,
            linesPerPage = linesPerPage,
            totalPages = totalPages
        )
    }

    /**
     * Extracts token slices grouped by logical visual line index for selective thermal printing.
     */
    fun extractTokensForLines(
        layout: NotebookLayoutResult,
        selectedLineIndices: Set<Int>
    ): List<LiftedToken> {
        if (selectedLineIndices.isEmpty()) return emptyList()
        val grouped = layout.placedWords
            .filter { it.lineIndex in selectedLineIndices }
            .groupBy { it.lineIndex }
            .toSortedMap()

        val result = mutableListOf<LiftedToken>()
        grouped.values.forEachIndexed { idx, wordsOnLine ->
            if (idx > 0) {
                result.add(LiftedToken(id = "lb_$idx", type = WordTokenType.LINE_BREAK))
            }
            result.addAll(wordsOnLine.map { it.token })
        }
        return result
    }
}
