package com.example

import com.example.data.VectorSerializer
import com.example.engine.SmartSearchEngine
import com.example.engine.TypedTextRenderer
import com.example.model.InkColor
import com.example.model.InputMode
import com.example.model.Notebook
import com.example.model.StrokeThickness
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import com.example.ui.viewmodel.EditorUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardInputTest {

    @Test
    fun handwritingRemainsDefaultInputMode() {
        val initialState = EditorUiState()
        assertEquals(InputMode.HANDWRITING, initialState.inputMode)
        assertEquals("", initialState.keyboardDraft)
    }

    @Test
    fun tokenizeTypedInputSplitsFinancialArabicAndMultiline() {
        val tokens = TypedTextRenderer.tokenizeTypedInput(
            rawText = "15000 - أحمد محمد\nباقي حساب",
            colorName = InkColor.ROYAL_BLUE.name,
            thicknessName = StrokeThickness.THICK.name,
            scaleFactor = 0.8f
        )

        val lineBreakIndex = tokens.indexOfFirst { it.type == WordTokenType.LINE_BREAK }
        assertTrue("Expected a LINE_BREAK token for newline", lineBreakIndex > 0)

        val words = tokens.filter { it.isTypedText }
        assertEquals(listOf("15000", "-", "أحمد", "محمد", "باقي", "حساب"), words.map { it.text })
        assertTrue(words.all { it.textColorName == InkColor.ROYAL_BLUE.name })
        assertTrue(words.all { it.textThicknessName == StrokeThickness.THICK.name })
        assertTrue(words.all { it.strokes.isEmpty() })
        assertTrue(words.all { it.width > 0f && it.height > 0f })
    }

    @Test
    fun vectorSerializerRoundTripsTypedTokens() {
        val original = TypedTextRenderer.tokenizeTypedInput(
            rawText = "25000 - صالح - استلم دفعة",
            colorName = InkColor.EMERALD_GREEN.name,
            thicknessName = StrokeThickness.MEDIUM.name,
            scaleFactor = 0.78f
        )

        val json = VectorSerializer.serialize(original)
        val decoded = VectorSerializer.deserialize(json)

        assertEquals(original.size, decoded.size)
        decoded.zip(original).forEach { (actual, expected) ->
            assertEquals(expected.type, actual.type)
            assertEquals(expected.text, actual.text)
            assertEquals(expected.textColorName, actual.textColorName)
            assertEquals(expected.textThicknessName, actual.textThicknessName)
            assertEquals(expected.isTypedText, actual.isTypedText)
        }
    }

    @Test
    fun smartSearchFindsTypedArabicTextAndArabicIndicDigits() {
        val typedTokens = TypedTextRenderer.tokenizeTypedInput(
            rawText = "15000 - أحمد محمد - باقي حساب البضاعة",
            colorName = InkColor.BLACK.name,
            thicknessName = StrokeThickness.MEDIUM.name,
            scaleFactor = 0.78f
        )
        val nb = Notebook(
            id = "nb-typed-1",
            title = "دفتر اليومية",
            direction = WritingDirection.RTL,
            tokens = typedTokens,
            wordCount = typedTokens.count { it.type == WordTokenType.WORD },
            lineNotes = emptyMap(),
            createdAt = 1L,
            updatedAt = 2L
        )
        val unrelated = Notebook(
            id = "nb-empty",
            title = "ملاحظة أخرى",
            direction = WritingDirection.RTL,
            tokens = emptyList(),
            wordCount = 0,
            lineNotes = emptyMap(),
            createdAt = 1L,
            updatedAt = 2L
        )

        val byArabicIndicAmount = SmartSearchEngine.searchNotebooks(listOf(nb, unrelated), "١٥٠٠٠")
        assertEquals(1, byArabicIndicAmount.size)
        assertEquals("nb-typed-1", byArabicIndicAmount.first().notebook.id)
        assertFalse(byArabicIndicAmount.first().snippet.isNullOrBlank())

        val byNormalizedName = SmartSearchEngine.searchNotebooks(listOf(nb, unrelated), "احمد")
        assertEquals(1, byNormalizedName.size)
        assertEquals("nb-typed-1", byNormalizedName.first().notebook.id)
    }
}
