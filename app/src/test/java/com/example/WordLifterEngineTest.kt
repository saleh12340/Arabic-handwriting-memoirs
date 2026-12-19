package com.example

import com.example.engine.NotebookLayoutEngine
import com.example.engine.WordLifterEngine
import com.example.model.LiftedToken
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WordLifterEngineTest {

    @Test
    fun normalizeWord_shiftsCoordinatesToZeroOrigin() {
        val strokes = listOf(
            VectorStroke(
                points = listOf(
                    VecPoint(100f, 50f),
                    VecPoint(180f, 90f),
                    VecPoint(220f, 130f)
                )
            )
        )

        val result = WordLifterEngine.normalizeWord(strokes)
        assertNotNull(result)
        val token = result!!.token
        assertEquals(120f, token.width, 0.01f)
        assertEquals(80f, token.height, 0.01f)
        assertEquals(0f, token.strokes.first().points.first().x, 0.01f)
        assertEquals(0f, token.strokes.first().points.first().y, 0.01f)
        assertEquals(120f, token.strokes.first().points.last().x, 0.01f)
        assertEquals(80f, token.strokes.first().points.last().y, 0.01f)
    }

    @Test
    fun layoutTokens_wrapsLtrAndRtlProperly() {
        val word = LiftedToken(
            id = "w1",
            type = WordTokenType.WORD,
            strokes = emptyList(),
            width = 300f,
            height = 100f
        )
        val word2 = word.copy(id = "w2")
        val tokens = listOf(word, word2)

        // Canvas width 400px, horizontal padding 20px -> 360px usable.
        // lineHeight 100px -> targetWordHeight ~66px -> scale 0.66 -> scaledWidth ~198px.
        // Two words (198 + 14 + 198 = 410 > 360) must wrap to 2 lines!
        val ltrLayout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.LTR,
            canvasWidthPx = 400f,
            lineHeightPx = 100f,
            topPaddingPx = 10f,
            horizontalPaddingPx = 20f,
            wordSpacingPx = 14f,
            liftedWordScale = 1.0f,
            padReferenceHeightPx = 200f,
            useTokenScaleFactor = false
        )
        assertEquals(2, ltrLayout.totalLines)
        assertEquals(0, ltrLayout.placedWords[0].lineIndex)
        assertEquals(1, ltrLayout.placedWords[1].lineIndex)
        assertEquals(20f, ltrLayout.placedWords[0].rect.left, 0.1f)
        assertEquals(20f, ltrLayout.placedWords[1].rect.left, 0.1f)

        val rtlLayout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = WritingDirection.RTL,
            canvasWidthPx = 400f,
            lineHeightPx = 100f,
            topPaddingPx = 10f,
            horizontalPaddingPx = 20f,
            wordSpacingPx = 14f,
            liftedWordScale = 1.0f,
            padReferenceHeightPx = 200f,
            useTokenScaleFactor = false
        )
        assertEquals(2, rtlLayout.totalLines)
        assertEquals(0, rtlLayout.placedWords[0].lineIndex)
        assertEquals(1, rtlLayout.placedWords[1].lineIndex)
        assertEquals(380f, rtlLayout.placedWords[0].rect.right, 0.1f)
        assertEquals(380f, rtlLayout.placedWords[1].rect.right, 0.1f)
        assertTrue(rtlLayout.placedWords[0].rect.left > 150f)
    }

    @Test
    fun normalizeAndLayout_preservesArabicDescenderBelowBaseline() {
        val strokesWithDescender = listOf(
            VectorStroke(
                points = listOf(
                    VecPoint(100f, 100f),
                    VecPoint(180f, 160f),
                    VecPoint(200f, 200f)
                )
            )
        )
        // Baseline passes through y = 160 (60% down the word: (160-100)/(200-100) = 0.60)
        val result = WordLifterEngine.normalizeWord(strokesWithDescender, padBaselineY = 160f)
        assertNotNull(result)
        val token = result!!.token
        assertEquals(0.60f, token.baselineRatio, 0.01f)

        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = listOf(token),
            direction = WritingDirection.RTL,
            canvasWidthPx = 400f,
            lineHeightPx = 100f,
            topPaddingPx = 20f,
            horizontalPaddingPx = 20f,
            wordSpacingPx = 14f,
            liftedWordScale = 1.0f,
            padReferenceHeightPx = 200f
        )
        val baselineY = 20f + 100f * 0.80f
        val placed = layout.placedWords.single()
        assertTrue(placed.rect.top < baselineY)
        assertTrue(placed.rect.bottom > baselineY)
    }
}
