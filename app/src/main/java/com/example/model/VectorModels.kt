package com.example.model

import androidx.compose.ui.graphics.Color
import com.squareup.moshi.JsonClass

enum class WritingDirection(val label: String) {
    LTR("English (LTR)"),
    RTL("Arabic (RTL)")
}

enum class PaperStyle(val title: String) {
    STANDARD_RULED("Standard Ruled"),
    NARROW_RULED("Narrow Ruled"),
    GRID("Grid / Squared"),
    BLANK_WHITE("Blank White"),
    DARK_PAPER("Dark Paper")
}

enum class ThemeMode(val title: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppLanguage {
    ARABIC,
    ENGLISH
}

enum class InkColor(
    val displayName: String,
    val lightArgb: Long,
    val darkPaperArgb: Long
) {
    BLACK("Ink Black", 0xFF1A1F29, 0xFFF4F1EA),
    ROYAL_BLUE("Royal Blue", 0xFF1D4ED8, 0xFF6DA6FF),
    CRIMSON_RED("Crimson Red", 0xFFDC2626, 0xFFFF6D7A),
    EMERALD_GREEN("Emerald Green", 0xFF059669, 0xFF4ADE9A);

    fun colorForPaper(paperStyle: PaperStyle): Color {
        val argb = if (paperStyle == PaperStyle.DARK_PAPER) darkPaperArgb else lightArgb
        return Color(argb)
    }

    fun argbForPaper(paperStyle: PaperStyle): Int {
        val argb = if (paperStyle == PaperStyle.DARK_PAPER) darkPaperArgb else lightArgb
        return argb.toInt()
    }

    companion object {
        fun fromName(name: String): InkColor = entries.firstOrNull { it.name == name } ?: BLACK
    }
}

enum class StrokeThickness(
    val displayName: String,
    val padStrokeDp: Float,
    val notebookStrokeDp: Float
) {
    THIN("Thin", 3.2f, 1.4f),
    MEDIUM("Medium", 6.2f, 2.2f),
    THICK("Thick", 10.5f, 3.2f);

    companion object {
        fun fromName(name: String): StrokeThickness = entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

@JsonClass(generateAdapter = true)
data class VecPoint(
    val x: Float,
    val y: Float
)

@JsonClass(generateAdapter = true)
data class VectorStroke(
    val points: List<VecPoint>,
    val colorName: String = InkColor.BLACK.name,
    val thicknessName: String = StrokeThickness.MEDIUM.name
)

enum class WordTokenType {
    WORD,
    LINE_BREAK,
    SPACE
}

@JsonClass(generateAdapter = true)
data class LiftedToken(
    val id: String,
    val type: WordTokenType,
    val strokes: List<VectorStroke> = emptyList(),
    val width: Float = 0f,
    val height: Float = 0f,
    val baselineRatio: Float = 1f,
    val createdAt: Long = System.currentTimeMillis()
)

data class Notebook(
    val id: String,
    val title: String,
    val direction: WritingDirection,
    val tokens: List<LiftedToken>,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long
)

data class AppSettings(
    val autoLiftDelaySec: Float = 1.2f,
    val defaultDirection: WritingDirection = WritingDirection.RTL,
    val paperStyle: PaperStyle = PaperStyle.STANDARD_RULED,
    val wordSpacingDp: Float = 14f,
    val liftedWordScale: Float = 1.0f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.ARABIC
)
