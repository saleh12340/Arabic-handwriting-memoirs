package com.example.model

/**
 * Three selectable stabilization profiles for the Smart Virtual Mediator Pen.
 * Tuned specifically for Arabic finger handwriting so dots, hamzas, teeth (س/ش),
 * sharp corners (د/ك), and descenders (ر/و/ي/ن/ج) stay faithful to the user's hand.
 */
enum class StabilizationLevel(
    val minAlpha: Float,
    val maxAlpha: Float,
    val velocityRefPxPerMs: Float,
    val jitterDeadzoneMultiplier: Float,
    val predictionScale: Float,
    val cornerBreakCos: Float,
    val labelAr: String,
    val labelEn: String,
    val descAr: String,
    val descEn: String
) {
    NATURAL(
        minAlpha = 0.58f,
        maxAlpha = 0.94f,
        velocityRefPxPerMs = 0.90f,
        jitterDeadzoneMultiplier = 0.60f,
        predictionScale = 0.18f,
        cornerBreakCos = 0.45f,
        labelAr = "طبيعي",
        labelEn = "Natural",
        descAr = "تدخل محدود يحافظ على حركة إصبعك الأصلية",
        descEn = "Minimal intervention that preserves your original motion"
    ),
    BALANCED(
        minAlpha = 0.34f,
        maxAlpha = 0.84f,
        velocityRefPxPerMs = 1.25f,
        jitterDeadzoneMultiplier = 1.00f,
        predictionScale = 0.34f,
        cornerBreakCos = 0.32f,
        labelAr = "متوازن",
        labelEn = "Balanced",
        descAr = "يخفف الاهتزاز ويحسن انتظام الخط للكتابة اليومية",
        descEn = "Reduces tremor and smooths rhythm for daily writing"
    ),
    PRECISE(
        minAlpha = 0.19f,
        maxAlpha = 0.72f,
        velocityRefPxPerMs = 1.65f,
        jitterDeadzoneMultiplier = 1.45f,
        predictionScale = 0.46f,
        cornerBreakCos = 0.22f,
        labelAr = "تثبيت دقيق",
        labelEn = "Precise",
        descAr = "تثبيت أدق للمسارات وتقليل التعرجات مع حفظ شكل الحروف",
        descEn = "Stronger jitter reduction while preserving letter shapes"
    );

    companion object {
        fun fromName(name: String?): StabilizationLevel =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

/**
 * Persistent settings controlling the Smart Virtual Mediator Pen.
 */
data class VirtualPenSettings(
    val enabled: Boolean = true,
    val showPenVisual: Boolean = true,
    val penSizeScale: Float = 1.0f,
    // Horizontal fine-tune offset between finger contact point and pen tip (in dp)
    val offsetXdp: Float = 0f,
    // Vertical lift so the virtual pen tip writes comfortably ABOVE the user's finger (in dp)
    val offsetYdp: Float = 26f,
    val stabilizationLevel: StabilizationLevel = StabilizationLevel.BALANCED,
    // 0.30 (extra steady) .. 1.00 (ultra immediate response)
    val responsiveness: Float = 0.72f,
    // 0.20 (ignores tiny micro-tremors) .. 1.00 (captures ultra-fine dots & ticks)
    val touchSensitivity: Float = 0.68f,
    val defaultInkColorName: String = InkColor.BLACK.name,
    val defaultThicknessName: String = StrokeThickness.MEDIUM.name
) {
    fun clamped(): VirtualPenSettings = copy(
        penSizeScale = penSizeScale.coerceIn(0.70f, 1.45f),
        offsetXdp = offsetXdp.coerceIn(-32f, 32f),
        offsetYdp = offsetYdp.coerceIn(0f, 56f),
        responsiveness = responsiveness.coerceIn(0.30f, 1.00f),
        touchSensitivity = touchSensitivity.coerceIn(0.20f, 1.00f),
        defaultInkColorName = InkColor.fromName(defaultInkColorName).name,
        defaultThicknessName = StrokeThickness.fromName(defaultThicknessName).name
    )
}
