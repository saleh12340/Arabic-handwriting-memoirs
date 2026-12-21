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

enum class DrawingTool {
    PEN,
    ERASER
}

enum class InputMode {
    HANDWRITING,
    KEYBOARD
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
    THIN("Thin", 2.8f, 1.15f),
    MEDIUM("Medium", 5.0f, 1.75f),
    THICK("Thick", 8.5f, 2.6f);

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
    val scaleFactor: Float = 0.78f,
    val createdAt: Long = System.currentTimeMillis(),
    val text: String? = null,
    val textColorName: String = InkColor.BLACK.name,
    val textThicknessName: String = StrokeThickness.MEDIUM.name
) {
    val isTypedText: Boolean
        get() = type == WordTokenType.WORD && !text.isNullOrBlank()
}

enum class WordSizePreset(val scale: Float, val labelAr: String, val labelEn: String) {
    SMALL(0.68f, "صغير (مالي)", "Small (Ledger)"),
    MEDIUM(0.84f, "متوسط", "Medium"),
    LARGE(1.04f, "كبير", "Large")
}

data class Notebook(
    val id: String,
    val title: String,
    val direction: WritingDirection,
    val tokens: List<LiftedToken>,
    val wordCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val lastScrollY: Int = 0,
    val lineNotes: Map<Int, String> = emptyMap(),
    val draftPadStrokes: List<VectorStroke> = emptyList(),
    val customerId: String? = null,
    val dailyNotebookId: String? = null
)

enum class PaperRuleColor(
    val lightArgb: Long,
    val darkPaperArgb: Long,
    val labelAr: String,
    val labelEn: String
) {
    CLASSIC_BLUE(0xFFCADAEF, 0xFF39465E, "أزرق هادئ", "Soft Blue"),
    NEUTRAL_GRAY(0xFFD5D9E2, 0xFF454C5C, "رمادي", "Gray"),
    WARM_SEPIA(0xFFDECBB5, 0xFF5A4E3E, "ورقي دافئ", "Warm Sepia"),
    LEDGER_TEAL(0xFFC2DDD8, 0xFF344F4B, "أخضر دفتري", "Ledger Teal");

    fun colorForPaper(paperStyle: PaperStyle): Color {
        val argb = if (paperStyle == PaperStyle.DARK_PAPER) darkPaperArgb else lightArgb
        return Color(argb)
    }
}

enum class PaperSizePreset(val widthScale: Float, val labelAr: String, val labelEn: String) {
    COMPACT(0.76f, "صغير", "Compact"),
    MEDIUM(0.84f, "متوسط", "Medium"),
    WIDE(0.93f, "عريض", "Wide")
}

data class AppSettings(
    val autoLiftDelaySec: Float = 1.2f,
    val defaultDirection: WritingDirection = WritingDirection.RTL,
    val paperStyle: PaperStyle = PaperStyle.NARROW_RULED,
    val paperRuleColor: PaperRuleColor = PaperRuleColor.CLASSIC_BLUE,
    // Relative width inside available viewport so sheet stays medium & centered with balanced margins
    val paperWidthScale: Float = 0.84f,
    val wordSpacingDp: Float = 8f,
    // Applies strictly to newly lifted words; existing tokens preserve their own scaleFactor
    val liftedWordScale: Float = 0.68f,
    val lineHeightScale: Float = 0.84f,
    // Independent height share for the bottom magnified writing pad (0.24..0.38)
    val padHeightFraction: Float = 0.29f,
    // Touch hit-zone coverage within each line band (0.75..1.0); never overlaps adjacent lines
    val lineTouchBandScale: Float = 1.0f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val appLanguage: AppLanguage = AppLanguage.ARABIC,
    val virtualPen: VirtualPenSettings = VirtualPenSettings()
)
