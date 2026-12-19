package com.example.model

enum class ThermalConnectionType(val labelAr: String, val labelEn: String) {
    BLUETOOTH_SPP("بلوتوث SPP", "Bluetooth SPP")
}

data class ThermalPrinterSettings(
    val savedPrinterName: String = "",
    val savedPrinterAddress: String = "",
    val connectionType: String = ThermalConnectionType.BLUETOOTH_SPP.name,
    val paperWidthMm: Int = 58,
    val printDensity: Int = 3,          // 1 (light) .. 5 (very dark) via safe luminance threshold
    val printSpeed: Int = 2,            // 1 (slow/safe), 2 (balanced), 3 (fast) -> chunk pacing
    val textScale: Float = 0.86f,       // 0.60f .. 1.25f
    val lineSpacingScale: Float = 0.82f,// 0.65f .. 1.25f
    val horizontalMarginDots: Int = 8,  // 0 .. 32 dots
    val feedDotsAfterPrint: Int = 0,    // 0 .. 80 dots (0 = stop immediately after content)
    val economicMode: Boolean = true,
    val showGuidelines: Boolean = false,
    val monochromeBlackOnly: Boolean = true,
    val minimalTearFeed: Boolean = false,
    val arabicRasterMode: Boolean = true,
    val directionHint: WritingDirection = WritingDirection.RTL,
    val lastSuccessfulSummary: String = ""
) {
    val hasSavedPrinter: Boolean
        get() = savedPrinterAddress.isNotBlank()

    /**
     * Effective trailing feed in printer dots (~8 dots per mm at 203 dpi).
     * Zero unless minimalTearFeed or explicit feedDotsAfterPrint is set.
     */
    fun effectiveTrailingFeedDots(): Int {
        return if (feedDotsAfterPrint > 0) {
            feedDotsAfterPrint.coerceIn(0, 80)
        } else if (minimalTearFeed) {
            20 // ~2.5mm minimal tear margin
        } else {
            0
        }
    }

    /**
     * Safe luminance threshold (0..255) for pure monochrome raster printing.
     * Avoids sending risky vendor-specific heat opcodes that can desync ESC/POS firmware.
     */
    fun monochromeLuminanceThreshold(): Int = when (printDensity.coerceIn(1, 5)) {
        1 -> 135
        2 -> 160
        3 -> 182
        4 -> 208
        else -> 232
    }

    /**
     * Inter-chunk pacing delay in milliseconds to prevent small BT printer RX buffer overruns.
     */
    fun chunkPacingMs(): Long = when (printSpeed.coerceIn(1, 3)) {
        1 -> 24L
        2 -> 14L
        else -> 8L
    }
}
