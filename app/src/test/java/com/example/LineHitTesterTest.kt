package com.example

import com.example.engine.LineHitTester
import com.example.engine.NotebookLayoutEngine
import com.example.model.LiftedToken
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineHitTesterTest {

    private fun word(id: String, width: Float = 80f): LiftedToken = LiftedToken(
        id = id,
        type = WordTokenType.WORD,
        strokes = emptyList(),
        width = width,
        height = 40f,
        scaleFactor = 0.78f
    )

    private fun br(id: String): LiftedToken = LiftedToken(
        id = id,
        type = WordTokenType.LINE_BREAK
    )

    @Test
    fun resolveTappedLine_acceptsEntireVerticalBandWithoutNeighborOverlap() {
        val topPadding = 12f
        val lineHeight = 40f
        val maxLines = 10

        // Inside line 0: top, middle, and just above divider
        assertEquals(0, LineHitTester.resolveTappedLine(12.0f, topPadding, lineHeight, maxLines))
        assertEquals(0, LineHitTester.resolveTappedLine(32.0f, topPadding, lineHeight, maxLines))
        assertEquals(0, LineHitTester.resolveTappedLine(51.9f, topPadding, lineHeight, maxLines))

        // Exact divider starts line 1 — NEVER overlaps line 0
        assertEquals(1, LineHitTester.resolveTappedLine(52.0f, topPadding, lineHeight, maxLines))
        assertEquals(1, LineHitTester.resolveTappedLine(72.0f, topPadding, lineHeight, maxLines))
        assertEquals(1, LineHitTester.resolveTappedLine(91.9f, topPadding, lineHeight, maxLines))

        // Small forgiveness strip right above line 0
        assertEquals(0, LineHitTester.resolveTappedLine(4.0f, topPadding, lineHeight, maxLines))
        assertNull(LineHitTester.resolveTappedLine(-5.0f, topPadding, lineHeight, maxLines))

        // Beyond last valid line returns null
        assertNull(LineHitTester.resolveTappedLine(topPadding + maxLines * lineHeight + 1f, topPadding, lineHeight, maxLines))
    }

    @Test
    fun resolveTappedLine_smallerTouchBandIgnoresDividerEdgesSafely() {
        val topPadding = 12f
        val lineHeight = 40f
        val maxLines = 5

        // At 0.80 band scale, active zone around line 1 center (72f) is [56f, 88f]
        assertNull(LineHitTester.resolveTappedLine(53.0f, topPadding, lineHeight, maxLines, touchBandScale = 0.80f))
        assertEquals(1, LineHitTester.resolveTappedLine(72.0f, topPadding, lineHeight, maxLines, touchBandScale = 0.80f))
        assertNull(LineHitTester.resolveTappedLine(90.5f, topPadding, lineHeight, maxLines, touchBandScale = 0.80f))
    }

    @Test
    fun resolveInsertionTarget_rtlSupportsStartMiddleAndEndOfLine() {
        val tokens = listOf(word("w0"), word("w1"), word("w2"))
        val canvasWidth = 600f
        val padding = 24f
        val spacing = 10f
        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = canvasWidth,
            lineHeightPx = 48f,
            topPaddingPx = 12f,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing,
            liftedWordScale = 0.78f,
            padReferenceHeightPx = 200f
        )

        val p0 = layout.placedWords[0]
        val p1 = layout.placedWords[1]
        val p2 = layout.placedWords[2]

        // 1. Tap near beginning of RTL line (right side of first word)
        val startTarget = LineHitTester.resolveInsertionTarget(
            tapX = p0.rect.right + 12f,
            lineIndex = 0,
            direction = WritingDirection.RTL,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = canvasWidth,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing
        )
        assertEquals(0, startTarget.insertTokenIndex)
        assertTrue(startTarget.cursorX >= p0.rect.right)

        // 2. Tap in middle (between word 0 and word 1)
        val midTapX = (p0.rect.left + p1.rect.right) * 0.5f
        val midTarget = LineHitTester.resolveInsertionTarget(
            tapX = midTapX,
            lineIndex = 0,
            direction = WritingDirection.RTL,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = canvasWidth,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing
        )
        assertEquals(1, midTarget.insertTokenIndex)
        assertTrue(midTarget.cursorX < p0.rect.left && midTarget.cursorX > p1.rect.right)

        // 3. Tap near end of RTL line (left of last word)
        val endTarget = LineHitTester.resolveInsertionTarget(
            tapX = p2.rect.left - 30f,
            lineIndex = 0,
            direction = WritingDirection.RTL,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = canvasWidth,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing
        )
        assertEquals(3, endTarget.insertTokenIndex)
        assertTrue(endTarget.cursorX <= p2.rect.left)
    }

    @Test
    fun resolveInsertionTarget_ltrSupportsStartMiddleAndEndOfLine() {
        val tokens = listOf(word("w0"), word("w1"), word("w2"))
        val canvasWidth = 600f
        val padding = 24f
        val spacing = 10f
        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.LTR,
            canvasWidthPx = canvasWidth,
            lineHeightPx = 48f,
            topPaddingPx = 12f,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing,
            liftedWordScale = 0.78f,
            padReferenceHeightPx = 200f
        )

        val p0 = layout.placedWords[0]
        val p1 = layout.placedWords[1]
        val p2 = layout.placedWords[2]

        val startTarget = LineHitTester.resolveInsertionTarget(
            tapX = p0.rect.left - 10f,
            lineIndex = 0,
            direction = WritingDirection.LTR,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = canvasWidth,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing
        )
        assertEquals(0, startTarget.insertTokenIndex)

        val midTarget = LineHitTester.resolveInsertionTarget(
            tapX = (p1.rect.right + p2.rect.left) * 0.5f,
            lineIndex = 0,
            direction = WritingDirection.LTR,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = canvasWidth,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing
        )
        assertEquals(2, midTarget.insertTokenIndex)

        val endTarget = LineHitTester.resolveInsertionTarget(
            tapX = p2.rect.right + 40f,
            lineIndex = 0,
            direction = WritingDirection.LTR,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = canvasWidth,
            horizontalPaddingPx = padding,
            wordSpacingPx = spacing
        )
        assertEquals(3, endTarget.insertTokenIndex)
    }

    @Test
    fun resolveInsertionTarget_freedMiddleLineReusesExactSlot() {
        val tokens = listOf(
            word("top"), br("b0"),
            br("b1"), // Freed empty middle line (line 1)
            word("bot")
        )
        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = 500f,
            lineHeightPx = 48f,
            topPaddingPx = 12f,
            horizontalPaddingPx = 24f,
            wordSpacingPx = 10f,
            liftedWordScale = 0.78f,
            padReferenceHeightPx = 200f
        )

        val target = LineHitTester.resolveInsertionTarget(
            tapX = 250f,
            lineIndex = 1,
            direction = WritingDirection.RTL,
            tokens = tokens,
            layout = layout,
            canvasWidthPx = 500f,
            horizontalPaddingPx = 24f,
            wordSpacingPx = 10f
        )
        assertTrue(target.isEmptyLine)
        assertEquals(1, target.lineIndex)
        assertEquals(2, target.insertTokenIndex) // Directly before b1!
        assertEquals(476f, target.cursorX, 0.01f)
    }

    @Test
    fun computeCursorXForInsertion_scalesAccuratelyWhenPaperWidthChanges() {
        val tokens = listOf(word("w0"), word("w1"))

        val narrowLayout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = 320f,
            lineHeightPx = 44f,
            topPaddingPx = 12f,
            horizontalPaddingPx = 24f,
            wordSpacingPx = 8f,
            liftedWordScale = 0.78f,
            padReferenceHeightPx = 200f
        )
        val wideLayout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = 520f,
            lineHeightPx = 44f,
            topPaddingPx = 12f,
            horizontalPaddingPx = 24f,
            wordSpacingPx = 8f,
            liftedWordScale = 0.78f,
            padReferenceHeightPx = 200f
        )

        val narrowMid = LineHitTester.computeCursorXForInsertion(0, 1, WritingDirection.RTL, narrowLayout, 320f, 24f, 8f)
        val wideMid = LineHitTester.computeCursorXForInsertion(0, 1, WritingDirection.RTL, wideLayout, 520f, 24f, 8f)

        assertNotNull(narrowMid)
        assertTrue(wideMid > narrowMid + 150f)
        assertTrue(narrowMid < narrowLayout.placedWords[0].rect.left && narrowMid > narrowLayout.placedWords[1].rect.right)
        assertTrue(wideMid < wideLayout.placedWords[0].rect.left && wideMid > wideLayout.placedWords[1].rect.right)
    }
}
