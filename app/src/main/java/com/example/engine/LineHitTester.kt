package com.example.engine

import com.example.model.LiftedToken
import com.example.model.WritingDirection

/**
 * Result of tapping inside a notebook line's wide touch band.
 * Keeps touch hit-testing strictly decoupled from the thin visual rule stroke.
 */
data class LineTapTarget(
    val lineIndex: Int,
    val insertTokenIndex: Int,
    val isEmptyLine: Boolean,
    val cursorX: Float
)

/**
 * Pure, deterministic line hit-testing engine.
 * Guarantees wide, comfortable touch bands between lines with ZERO overlap
 * between neighboring lines, accurate RTL/LTR start-middle-end insertion slots,
 * and automatic scaling inside zoomed/resized paper sheets.
 */
object LineHitTester {

    /**
     * Resolves which logical line owns [tapY] within the sheet's local coordinates.
     *
     * Every line `i` owns the disjoint interval `[topPadding + i*h, topPadding + (i+1)*h)`.
     * Setting [touchBandScale] < 1.0f shrinks the active band symmetrically around the
     * line's vertical center so accidental taps near the divider can be ignored without
     * ever bleeding into line `i - 1` or `i + 1`.
     */
    fun resolveTappedLine(
        tapY: Float,
        topPaddingPx: Float,
        lineHeightPx: Float,
        maxLineCount: Int,
        touchBandScale: Float = 1.0f
    ): Int? {
        if (!tapY.isFinite() || lineHeightPx <= 0f || maxLineCount <= 0) return null
        val clampedScale = touchBandScale.coerceIn(0.75f, 1.0f)

        // Allow a small forgiveness strip right above line 0 so top-row taps feel effortless
        if (tapY < topPaddingPx) {
            return if (tapY >= topPaddingPx - lineHeightPx * 0.25f) 0 else null
        }

        val rawLine = ((tapY - topPaddingPx) / lineHeightPx).toInt()
        if (rawLine < 0 || rawLine >= maxLineCount) return null

        if (clampedScale < 0.999f) {
            val slotTop = topPaddingPx + rawLine * lineHeightPx
            val center = slotTop + lineHeightPx * 0.5f
            val halfActive = (lineHeightPx * 0.5f) * clampedScale
            if (tapY < center - halfActive || tapY > center + halfActive) {
                return null
            }
        }
        return rawLine
    }

    /**
     * Resolves the exact token insertion index and visual cursor X when the user taps
     * the start, middle (between any two words), or end of [lineIndex].
     * Never moves or modifies existing words.
     */
    fun resolveInsertionTarget(
        tapX: Float,
        lineIndex: Int,
        direction: WritingDirection,
        tokens: List<LiftedToken>,
        layout: NotebookLayoutResult,
        canvasWidthPx: Float,
        horizontalPaddingPx: Float,
        wordSpacingPx: Float
    ): LineTapTarget {
        val safeLine = lineIndex.coerceAtLeast(0)
        val startEdge = if (direction == WritingDirection.RTL) {
            (canvasWidthPx - horizontalPaddingPx).coerceAtLeast(horizontalPaddingPx)
        } else {
            horizontalPaddingPx
        }
        val wordsOnLine = layout.placedWords
            .filter { it.lineIndex == safeLine }
            .sortedBy { it.tokenIndex }

        if (wordsOnLine.isEmpty()) {
            val insertIdx = NotebookLayoutEngine.findInsertionIndexForLine(
                tokens = tokens,
                layout = layout,
                targetLineIndex = safeLine
            )
            return LineTapTarget(
                lineIndex = safeLine,
                insertTokenIndex = insertIdx,
                isEmptyLine = true,
                cursorX = startEdge
            )
        }

        val minX = horizontalPaddingPx
        val maxX = (canvasWidthPx - horizontalPaddingPx).coerceAtLeast(minX)

        if (direction == WritingDirection.RTL) {
            // Beginning of line (right of first word)
            val first = wordsOnLine.first()
            if (tapX >= first.rect.center.x) {
                return LineTapTarget(
                    lineIndex = safeLine,
                    insertTokenIndex = first.tokenIndex.coerceIn(0, tokens.size),
                    isEmptyLine = false,
                    cursorX = (first.rect.right + wordSpacingPx * 0.35f).coerceIn(minX, maxX)
                )
            }
            // Middle slots (between word i and word i+1)
            for (i in 0 until wordsOnLine.lastIndex) {
                val cur = wordsOnLine[i]
                val next = wordsOnLine[i + 1]
                if (tapX < cur.rect.center.x && tapX >= next.rect.center.x) {
                    val midX = (cur.rect.left + next.rect.right) * 0.5f
                    return LineTapTarget(
                        lineIndex = safeLine,
                        insertTokenIndex = (cur.tokenIndex + 1).coerceIn(0, tokens.size),
                        isEmptyLine = false,
                        cursorX = midX.coerceIn(minX, maxX)
                    )
                }
            }
            // End of line (left of last word)
            val last = wordsOnLine.last()
            return LineTapTarget(
                lineIndex = safeLine,
                insertTokenIndex = (last.tokenIndex + 1).coerceIn(0, tokens.size),
                isEmptyLine = false,
                cursorX = (last.rect.left - wordSpacingPx * 0.5f).coerceIn(minX, maxX)
            )
        } else {
            // LTR: Beginning of line (left of first word)
            val first = wordsOnLine.first()
            if (tapX <= first.rect.center.x) {
                return LineTapTarget(
                    lineIndex = safeLine,
                    insertTokenIndex = first.tokenIndex.coerceIn(0, tokens.size),
                    isEmptyLine = false,
                    cursorX = (first.rect.left - wordSpacingPx * 0.35f).coerceIn(minX, maxX)
                )
            }
            // Middle slots (between word i and word i+1)
            for (i in 0 until wordsOnLine.lastIndex) {
                val cur = wordsOnLine[i]
                val next = wordsOnLine[i + 1]
                if (tapX > cur.rect.center.x && tapX <= next.rect.center.x) {
                    val midX = (cur.rect.right + next.rect.left) * 0.5f
                    return LineTapTarget(
                        lineIndex = safeLine,
                        insertTokenIndex = (cur.tokenIndex + 1).coerceIn(0, tokens.size),
                        isEmptyLine = false,
                        cursorX = midX.coerceIn(minX, maxX)
                    )
                }
            }
            // End of line (right of last word)
            val last = wordsOnLine.last()
            return LineTapTarget(
                lineIndex = safeLine,
                insertTokenIndex = (last.tokenIndex + 1).coerceIn(0, tokens.size),
                isEmptyLine = false,
                cursorX = (last.rect.right + wordSpacingPx * 0.5f).coerceIn(minX, maxX)
            )
        }
    }

    /**
     * Recomputes the exact visual cursor X position from live layout state so the cursor
     * remains razor-accurate across zoom changes, screen rotation, and paper width adjustments.
     */
    fun computeCursorXForInsertion(
        targetLineIndex: Int,
        insertTokenIndex: Int?,
        direction: WritingDirection,
        layout: NotebookLayoutResult,
        canvasWidthPx: Float,
        horizontalPaddingPx: Float,
        wordSpacingPx: Float
    ): Float {
        val minX = horizontalPaddingPx
        val maxX = (canvasWidthPx - horizontalPaddingPx).coerceAtLeast(minX)
        val startEdge = if (direction == WritingDirection.RTL) maxX else minX

        val wordsOnLine = layout.placedWords
            .filter { it.lineIndex == targetLineIndex }
            .sortedBy { it.tokenIndex }

        if (wordsOnLine.isEmpty()) return startEdge

        val insertIdx = insertTokenIndex ?: (wordsOnLine.last().tokenIndex + 1)

        val before = wordsOnLine.lastOrNull { it.tokenIndex < insertIdx }
        val after = wordsOnLine.firstOrNull { it.tokenIndex >= insertIdx }

        return when {
            before == null && after != null -> {
                if (direction == WritingDirection.RTL) {
                    (after.rect.right + wordSpacingPx * 0.35f).coerceIn(minX, maxX)
                } else {
                    (after.rect.left - wordSpacingPx * 0.35f).coerceIn(minX, maxX)
                }
            }
            before != null && after != null -> {
                if (direction == WritingDirection.RTL) {
                    ((before.rect.left + after.rect.right) * 0.5f).coerceIn(minX, maxX)
                } else {
                    ((before.rect.right + after.rect.left) * 0.5f).coerceIn(minX, maxX)
                }
            }
            before != null -> {
                if (direction == WritingDirection.RTL) {
                    (before.rect.left - wordSpacingPx * 0.5f).coerceIn(minX, maxX)
                } else {
                    (before.rect.right + wordSpacingPx * 0.5f).coerceIn(minX, maxX)
                }
            }
            else -> startEdge
        }
    }

    /**
     * Safely computes the top-left (x, y) pixel offset for the floating word action menu
     * inside a paper sheet. Guarantees valid coerceIn bounds even on narrow sheets with
     * high screen densities (preventing IllegalArgumentException: empty range).
     */
    fun computeClampedMenuOffset(
        targetCenterX: Float,
        targetTop: Float,
        targetBottom: Float,
        sheetWidthPx: Int,
        sheetHeightPx: Int,
        menuWidthPx: Int,
        menuHeightPx: Int,
        marginPx: Int,
        gapPx: Int,
        scrollY: Int
    ): Pair<Int, Int> {
        if (!targetCenterX.isFinite() || !targetTop.isFinite() || !targetBottom.isFinite()) {
            return 0 to 0
        }
        val safeMargin = marginPx.coerceAtLeast(0)
        val safeMenuW = menuWidthPx.coerceAtLeast(0)
        val safeMenuH = menuHeightPx.coerceAtLeast(0)
        val safeGap = gapPx.coerceAtLeast(0)

        val rawX = (targetCenterX - safeMenuW / 2f).toInt()
        val maxX = (sheetWidthPx - safeMenuW - safeMargin).coerceAtLeast(safeMargin)
        val clampedX = rawX.coerceIn(safeMargin, maxX)

        val aboveY = targetTop.toInt() - safeMenuH - safeGap
        val belowY = targetBottom.toInt() + safeGap
        val minVisibleY = scrollY.coerceAtLeast(0) + safeMargin
        val chosenY = if (aboveY >= minVisibleY) aboveY else belowY
        val maxY = (sheetHeightPx - safeMenuH - safeMargin).coerceAtLeast(safeMargin)
        val clampedY = chosenY.coerceIn(safeMargin, maxY)

        return clampedX to clampedY
    }
}
