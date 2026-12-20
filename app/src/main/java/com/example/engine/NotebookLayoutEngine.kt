package com.example.engine

import androidx.compose.ui.geometry.Rect
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import java.util.UUID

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

data class LineEditResult(
    val tokens: List<LiftedToken>,
    val lineNotes: Map<Int, String>,
    val insertIndex: Int?,
    val targetLineIndex: Int?
)

data class NotebookLayoutResult(
    val placedWords: List<PlacedWord>,
    val totalLines: Int,
    val cursorAnchor: CursorAnchor,
    val linesPerPage: Int,
    val totalPages: Int,
    val lineBreakTokenIndices: Map<Int, Int> = emptyMap() // maps logical lineIndex -> token index where line ends (LINE_BREAK)
)

object NotebookLayoutEngine {

    const val DEFAULT_LINES_PER_PAGE = 22

    fun baseLineHeightDpForPaper(paperStyle: PaperStyle): Float = when (paperStyle) {
        PaperStyle.STANDARD_RULED -> 42f
        PaperStyle.NARROW_RULED -> 34f
        PaperStyle.GRID -> 38f
        PaperStyle.BLANK_WHITE -> 40f
        PaperStyle.DARK_PAPER -> 40f
    }

    fun lineHeightDpForPaper(paperStyle: PaperStyle, lineHeightScale: Float = 0.80f): Float {
        return (baseLineHeightDpForPaper(paperStyle) * lineHeightScale.coerceIn(0.65f, 1.35f))
            .coerceIn(26f, 64f)
    }

    fun pageIndexForLine(lineIndex: Int, linesPerPage: Int = DEFAULT_LINES_PER_PAGE): Int {
        return (lineIndex.coerceAtLeast(0)) / linesPerPage.coerceAtLeast(1)
    }

    fun lineRangeForPage(pageIndex: Int, linesPerPage: Int = DEFAULT_LINES_PER_PAGE): IntRange {
        val safePage = pageIndex.coerceAtLeast(0)
        val start = safePage * linesPerPage
        return start until (start + linesPerPage)
    }

    /**
     * Lays out lifted tokens along ruled lines.
     * IMPORTANT: Each WORD token uses its own stored `token.scaleFactor` so changing the
     * new-word size setting NEVER retroactively resizes existing saved handwriting!
     * Pass `useTokenScaleFactor = false` only for legacy test cases or uniform thermal scaling.
     */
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
        linesPerPage: Int = DEFAULT_LINES_PER_PAGE,
        useTokenScaleFactor: Boolean = true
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
        val minEffectiveHeight = (padReferenceHeightPx * 0.14f).coerceAtLeast(20f)

        val placed = mutableListOf<PlacedWord>()
        val lineBreakPositions = mutableMapOf<Int, Int>()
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
                    lineBreakPositions[lineIndex] = index
                    lineIndex++
                    cursorX = startX
                }

                WordTokenType.SPACE -> {
                    val spaceWidth = wordSpacingPx * 1.65f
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
                    val effectiveScaleSetting = if (useTokenScaleFactor) {
                        token.scaleFactor.coerceIn(0.50f, 1.40f)
                    } else {
                        liftedWordScale.coerceIn(0.50f, 1.40f)
                    }
                    val targetWordHeight = lineHeightPx * 0.64f * effectiveScaleSetting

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
        val maxCursorX = (canvasWidthPx - horizontalPaddingPx).coerceAtLeast(horizontalPaddingPx)
        val cursorAnchor = CursorAnchor(
            lineIndex = lineIndex,
            x = cursorX.coerceIn(horizontalPaddingPx, maxCursorX),
            topY = cursorLineTop + lineHeightPx * 0.18f,
            bottomY = cursorLineTop + lineHeightPx * 0.80f
        )

        return NotebookLayoutResult(
            placedWords = placed,
            totalLines = totalLines,
            cursorAnchor = cursorAnchor,
            linesPerPage = linesPerPage,
            totalPages = totalPages,
            lineBreakTokenIndices = lineBreakPositions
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

    /**
     * Computes the exact token insertion index for writing directly inside `targetLineIndex`
     * (including freed/empty lines created by deleting a line in the middle of a page!).
     */
    fun findInsertionIndexForLine(
        tokens: List<LiftedToken>,
        layout: NotebookLayoutResult,
        targetLineIndex: Int
    ): Int {
        if (targetLineIndex < 0) return tokens.size

        // If the target line already has words, insert right after the last word on that line
        val wordsOnTarget = layout.placedWords.filter { it.lineIndex == targetLineIndex }
        if (wordsOnTarget.isNotEmpty()) {
            return (wordsOnTarget.maxOf { it.tokenIndex } + 1).coerceIn(0, tokens.size)
        }

        // Empty line backed by an explicit LINE_BREAK token: insert immediately BEFORE its LINE_BREAK
        val lineBreakIdx = layout.lineBreakTokenIndices[targetLineIndex]
        if (lineBreakIdx != null) {
            return lineBreakIdx.coerceIn(0, tokens.size)
        }

        // If targetLineIndex is after existing line breaks, place before the next existing break or at end
        val earlierBreak = layout.lineBreakTokenIndices
            .filterKeys { it < targetLineIndex }
            .maxByOrNull { it.key }
            ?.value
        if (earlierBreak != null && targetLineIndex <= layout.totalLines - 1) {
            return (earlierBreak + 1).coerceIn(0, tokens.size)
        }

        return tokens.size
    }

    /**
     * Deletes all words (and orphan spaces) belonging to `lineIndices`, while KEEPING the
     * line break slot intact so the user can immediately tap/write inside the freed space
     * without shifting or corrupting surrounding lines.
     */
    fun deleteLines(
        tokens: List<LiftedToken>,
        layout: NotebookLayoutResult,
        lineIndices: Set<Int>,
        lineNotes: Map<Int, String>
    ): LineEditResult {
        if (lineIndices.isEmpty() || tokens.isEmpty()) {
            return LineEditResult(tokens, lineNotes, null, null)
        }

        val indicesToRemove = mutableSetOf<Int>()
        for (placed in layout.placedWords) {
            if (placed.lineIndex in lineIndices) {
                indicesToRemove.add(placed.tokenIndex)
            }
        }

        // Also drop orphan SPACE tokens sitting directly inside deleted explicit line intervals
        for (lineIdx in lineIndices) {
            val prevBreak = if (lineIdx == 0) -1 else layout.lineBreakTokenIndices[lineIdx - 1]
            val curBreak = layout.lineBreakTokenIndices[lineIdx] ?: tokens.size
            if (prevBreak != null) {
                for (i in (prevBreak + 1) until curBreak) {
                    if (i in tokens.indices && tokens[i].type == WordTokenType.SPACE) {
                        val hasKeptWordInSlot = layout.placedWords.any {
                            it.lineIndex == lineIdx && it.tokenIndex == i
                        } || ((prevBreak + 1) until curBreak).any { j ->
                            j !in indicesToRemove && j in tokens.indices && tokens[j].type == WordTokenType.WORD
                        }
                        if (!hasKeptWordInSlot) {
                            indicesToRemove.add(i)
                        }
                    }
                }
            }
        }

        if (indicesToRemove.isEmpty()) {
            return LineEditResult(tokens, lineNotes, null, null)
        }

        val firstDeletedLine = lineIndices.minOrNull() ?: 0
        // Determine exact insertion index inside the freed line slot BEFORE filtering
        val rawInsertIndex = run {
            val minRemoved = indicesToRemove.minOrNull() ?: tokens.size
            minRemoved.coerceIn(0, tokens.size)
        }
        val adjustedInsertIndex = rawInsertIndex - indicesToRemove.count { it < rawInsertIndex }

        val updatedTokens = tokens.filterIndexed { idx, _ -> idx !in indicesToRemove }
        val updatedNotes = lineNotes.filterKeys { it !in lineIndices }

        return LineEditResult(
            tokens = updatedTokens,
            lineNotes = updatedNotes,
            insertIndex = adjustedInsertIndex.coerceIn(0, updatedTokens.size),
            targetLineIndex = firstDeletedLine.coerceAtLeast(0)
        )
    }

    /**
     * Compacts redundant empty lines (consecutive/leading/trailing LINE_BREAKs and orphan spaces)
     * so remaining notes move cleanly upward, and remaps `lineNotes` accurately to the new line indices.
     */
    fun compactEmptyLines(
        tokens: List<LiftedToken>,
        lineNotes: Map<Int, String>
    ): Pair<List<LiftedToken>, Map<Int, String>> {
        if (tokens.isEmpty()) return emptyList<LiftedToken>() to emptyMap()

        // Split strictly on explicit LINE_BREAKs into logical rows
        val rows = mutableListOf<MutableList<LiftedToken>>()
        var currentRow = mutableListOf<LiftedToken>()
        for (token in tokens) {
            if (token.type == WordTokenType.LINE_BREAK) {
                rows.add(currentRow)
                currentRow = mutableListOf()
            } else {
                currentRow.add(token)
            }
        }
        rows.add(currentRow)

        val resultTokens = mutableListOf<LiftedToken>()
        val remappedNotes = mutableMapOf<Int, String>()
        var newLineIdx = 0

        for ((oldLineIdx, row) in rows.withIndex()) {
            val hasWord = row.any { it.type == WordTokenType.WORD }
            if (!hasWord) continue

            if (newLineIdx > 0) {
                resultTokens.add(LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.LINE_BREAK))
            }
            // Trim leading/trailing redundant spaces inside the kept row
            val firstWord = row.indexOfFirst { it.type == WordTokenType.WORD }
            val lastWord = row.indexOfLast { it.type == WordTokenType.WORD }
            for (i in firstWord..lastWord) {
                resultTokens.add(row[i])
            }
            lineNotes[oldLineIdx]?.let { note ->
                remappedNotes[newLineIdx] = note
            }
            newLineIdx++
        }

        return resultTokens to remappedNotes
    }

    /**
     * Ensures jumping to a brand-new page adds only the exact number of LINE_BREAKs needed,
     * and never creates an extra blank page if the current last page is already empty.
     */
    fun tokensForNewPage(
        tokens: List<LiftedToken>,
        currentTotalLines: Int,
        linesPerPage: Int = DEFAULT_LINES_PER_PAGE
    ): List<LiftedToken> {
        if (tokens.none { it.type == WordTokenType.WORD }) return tokens
        val lastLineIndex = (currentTotalLines - 1).coerceAtLeast(0)
        val remainder = lastLineIndex % linesPerPage.coerceAtLeast(1)
        val linesNeeded = linesPerPage - remainder
        // Avoid adding blank page if already standing at top of an empty line beyond existing words
        val lastWordIsAfterLastBreak = tokens.indexOfLast { it.type == WordTokenType.WORD } >
            tokens.indexOfLast { it.type == WordTokenType.LINE_BREAK }
        if (!lastWordIsAfterLastBreak && remainder == 0) {
            return tokens
        }
        val extra = List(linesNeeded.coerceAtLeast(1)) {
            LiftedToken(id = UUID.randomUUID().toString(), type = WordTokenType.LINE_BREAK)
        }
        return tokens + extra
    }
}
