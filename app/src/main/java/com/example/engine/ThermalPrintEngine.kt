package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.model.AppSettings
import com.example.model.InkColor
import com.example.model.LiftedToken
import com.example.model.Notebook
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.ThermalPrinterSettings
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import java.io.ByteArrayOutputStream

enum class ThermalPaperWidth(val mm: Int, val widthDots: Int, val labelAr: String) {
    MM_58(58, 384, "58mm"),
    MM_80(80, 576, "80mm");

    companion object {
        fun fromMm(mm: Int): ThermalPaperWidth = if (mm == 80) MM_80 else MM_58
    }
}

enum class ThermalPrintMode(val labelAr: String, val labelEn: String) {
    FULL_PAGE("الصفحة الحالية فقط", "Current page"),
    SELECTED_LINES("السطور المحددة فقط", "Selected lines"),
    CURRENT_NOTE("الملاحظة الحالية فقط", "Current note only"),
    CUSTOM_GROUP("مجموعة ملاحظات مختارة", "Custom group"),
    SELECTED_PAGES("صفحات محددة", "Selected pages"),
    ALL_PAGES("الدفتر بالكامل", "Full notebook")
}

data class ThermalPrintOptions(
    val paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_58,
    val mode: ThermalPrintMode = ThermalPrintMode.FULL_PAGE,
    val economicMode: Boolean = true,
    val showGuidelines: Boolean = false,
    val monochromeBlackOnly: Boolean = true,
    val minimalTearFeed: Boolean = false,
    val printDensity: Int = 3,          // 1..5
    val printSpeed: Int = 2,            // 1..3
    val textScale: Float = 0.86f,       // 0.60..1.25
    val lineSpacingScale: Float = 0.82f,// 0.65..1.25
    val horizontalMarginDots: Int = 8,  // 0..32
    val feedDotsAfterPrint: Int = 0,    // 0..80
    val selectedLineIndices: Set<Int> = emptySet(),
    val selectedPageIndices: Set<Int> = emptySet(),
    val targetPageIndex: Int = 0
) {
    fun effectiveTrailingFeedDots(): Int {
        return when {
            feedDotsAfterPrint > 0 -> feedDotsAfterPrint.coerceIn(0, 80)
            minimalTearFeed -> 20
            else -> 0
        }
    }

    fun luminanceThreshold(): Int = when (printDensity.coerceIn(1, 5)) {
        1 -> 135
        2 -> 160
        3 -> 182
        4 -> 208
        else -> 232
    }

    fun strokeBoostMultiplier(): Float = when (printDensity.coerceIn(1, 5)) {
        1 -> 0.92f
        2 -> 1.00f
        3 -> if (economicMode) 1.06f else 1.22f
        4 -> 1.28f
        else -> 1.42f
    }

    companion object {
        fun fromSettings(
            printerSettings: ThermalPrinterSettings,
            mode: ThermalPrintMode,
            selectedLineIndices: Set<Int> = emptySet(),
            selectedPageIndices: Set<Int> = emptySet(),
            targetPageIndex: Int = 0
        ): ThermalPrintOptions = ThermalPrintOptions(
            paperWidth = ThermalPaperWidth.fromMm(printerSettings.paperWidthMm),
            mode = mode,
            economicMode = printerSettings.economicMode,
            showGuidelines = printerSettings.showGuidelines,
            monochromeBlackOnly = printerSettings.monochromeBlackOnly,
            minimalTearFeed = printerSettings.minimalTearFeed,
            printDensity = printerSettings.printDensity,
            printSpeed = printerSettings.printSpeed,
            textScale = printerSettings.textScale,
            lineSpacingScale = printerSettings.lineSpacingScale,
            horizontalMarginDots = printerSettings.horizontalMarginDots,
            feedDotsAfterPrint = printerSettings.feedDotsAfterPrint,
            selectedLineIndices = selectedLineIndices,
            selectedPageIndices = selectedPageIndices,
            targetPageIndex = targetPageIndex
        )
    }
}

data class ThermalRenderResult(
    val bitmap: Bitmap,
    val widthDots: Int,
    val heightDots: Int,
    val estimatedLengthMm: Float,
    val linesCount: Int,
    val isEmpty: Boolean
)

/**
 * Self-contained, immutable payload for a single isolated thermal print job.
 * Holds zero references to UI preview Bitmaps, Canvas objects, or notebook state.
 */
data class ThermalPrintPayload(
    val escPosBytes: ByteArray,
    val widthDots: Int,
    val heightDots: Int,
    val estimatedLengthMm: Float,
    val linesCount: Int,
    val isEmpty: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ThermalPrintPayload) return false
        return escPosBytes.contentEquals(other.escPosBytes) &&
            widthDots == other.widthDots &&
            heightDots == other.heightDots &&
            linesCount == other.linesCount &&
            isEmpty == other.isEmpty
    }

    override fun hashCode(): Int {
        var result = escPosBytes.contentHashCode()
        result = 31 * result + widthDots
        result = 31 * result + heightDots
        result = 31 * result + linesCount
        result = 31 * result + isEmpty.hashCode()
        return result
    }
}

object ThermalPrintEngine {

    private const val DOTS_PER_MM = 8f // Standard 203 dpi thermal head
    // Small 24-row bands guarantee each GS v 0 packet fits safely inside 2 KB BT printer RX buffers
    // (58mm: 48 * 24 = 1,152 bytes; 80mm: 72 * 24 = 1,728 bytes) to eliminate byte-drop desync.
    const val SAFE_BAND_HEIGHT = 24
    const val MAX_RASTER_HEIGHT_DOTS = 4800

    fun selectTokensToPrint(
        tokens: List<LiftedToken>,
        direction: WritingDirection,
        settings: AppSettings,
        options: ThermalPrintOptions,
        referenceCanvasWidthPx: Float = 960f,
        padReferenceHeightPx: Float = 260f
    ): Pair<List<LiftedToken>, Int> {
        if (tokens.none { it.type == WordTokenType.WORD }) {
            return emptyList<LiftedToken>() to 0
        }

        val lineHeightPx = NotebookLayoutEngine.lineHeightDpForPaper(
            settings.paperStyle,
            settings.lineHeightScale
        ) * 2.5f
        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = direction,
            canvasWidthPx = referenceCanvasWidthPx,
            lineHeightPx = lineHeightPx,
            topPaddingPx = 20f,
            horizontalPaddingPx = 36f,
            wordSpacingPx = settings.wordSpacingDp * 2.5f,
            liftedWordScale = settings.liftedWordScale,
            padReferenceHeightPx = padReferenceHeightPx
        )

        val nonEmptyLines = layout.placedWords.map { it.lineIndex }.distinct().sorted()
        if (nonEmptyLines.isEmpty()) return emptyList<LiftedToken>() to 0

        val targetLines = when (options.mode) {
            ThermalPrintMode.CURRENT_NOTE -> {
                val active = options.selectedLineIndices.maxOrNull() ?: nonEmptyLines.last()
                setOf(active)
            }

            ThermalPrintMode.SELECTED_LINES,
            ThermalPrintMode.CUSTOM_GROUP -> {
                options.selectedLineIndices.intersect(nonEmptyLines.toSet())
            }

            ThermalPrintMode.FULL_PAGE -> {
                val pageRange = NotebookLayoutEngine.lineRangeForPage(options.targetPageIndex)
                nonEmptyLines.filter { it in pageRange }.toSet()
            }

            ThermalPrintMode.SELECTED_PAGES -> {
                val pages = if (options.selectedPageIndices.isEmpty()) setOf(options.targetPageIndex) else options.selectedPageIndices
                nonEmptyLines.filter { lineIdx ->
                    NotebookLayoutEngine.pageIndexForLine(lineIdx) in pages
                }.toSet()
            }

            ThermalPrintMode.ALL_PAGES -> {
                nonEmptyLines.toSet()
            }
        }

        val extracted = NotebookLayoutEngine.extractTokensForLines(layout, targetLines)
        return extracted to targetLines.size
    }

    /**
     * Builds a 100% isolated, immutable ESC/POS raster print job directly from a notebook snapshot.
     * Creates a fresh Bitmap, encodes to a fresh ByteArray, and recycles the Bitmap immediately in finally
     * so repeated prints never touch preview bitmaps or accumulate stale state.
     */
    fun buildIsolatedPrintPayload(
        notebook: Notebook,
        appSettings: AppSettings,
        options: ThermalPrintOptions
    ): ThermalPrintPayload {
        // Snapshot immutable token list so edits never mutate an in-flight print job
        val tokenSnapshot = notebook.tokens.toList()
        val (slice, _) = selectTokensToPrint(
            tokens = tokenSnapshot,
            direction = notebook.direction,
            settings = appSettings,
            options = options
        )
        if (slice.none { it.type == WordTokenType.WORD }) {
            return ThermalPrintPayload(
                escPosBytes = ByteArray(0),
                widthDots = options.paperWidth.widthDots,
                heightDots = 0,
                estimatedLengthMm = 0f,
                linesCount = 0,
                isEmpty = true
            )
        }

        val rendered = renderThermalBitmap(
            tokens = slice,
            direction = notebook.direction,
            settings = appSettings,
            options = options
        )
        return try {
            if (rendered.isEmpty) {
                ThermalPrintPayload(
                    escPosBytes = ByteArray(0),
                    widthDots = rendered.widthDots,
                    heightDots = 0,
                    estimatedLengthMm = 0f,
                    linesCount = 0,
                    isEmpty = true
                )
            } else {
                val bytes = encodeEscPosRaster(
                    bitmap = rendered.bitmap,
                    minimalTearFeed = options.minimalTearFeed,
                    feedDotsAfterPrint = options.feedDotsAfterPrint,
                    luminanceThreshold = options.luminanceThreshold()
                )
                ThermalPrintPayload(
                    escPosBytes = bytes,
                    widthDots = rendered.widthDots,
                    heightDots = rendered.heightDots,
                    estimatedLengthMm = rendered.estimatedLengthMm,
                    linesCount = rendered.linesCount,
                    isEmpty = false
                )
            }
        } finally {
            if (!rendered.bitmap.isRecycled) {
                rendered.bitmap.recycle()
            }
        }
    }

    /**
     * Renders ONLY the actual selected handwritten content with ZERO headers, footers,
     * titles, dates, or blank margins. Uses a fresh Bitmap, Canvas, and Paint per call.
     */
    fun renderThermalBitmap(
        tokens: List<LiftedToken>,
        direction: WritingDirection,
        settings: AppSettings,
        options: ThermalPrintOptions
    ): ThermalRenderResult {
        val widthDots = options.paperWidth.widthDots
        val wordTokens = tokens.filter { it.type == WordTokenType.WORD }
        if (wordTokens.isEmpty()) {
            val emptyBmp = Bitmap.createBitmap(widthDots, 48, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.WHITE)
            }
            return ThermalRenderResult(
                bitmap = emptyBmp,
                widthDots = widthDots,
                heightDots = 0,
                estimatedLengthMm = 0f,
                linesCount = 0,
                isEmpty = true
            )
        }

        val maxMargin = (widthDots * 0.12f).toFloat()
        val horizontalMargin = options.horizontalMarginDots.toFloat().coerceIn(0f, maxMargin)
        val lineScale = (if (options.economicMode) options.lineSpacingScale * 0.94f else options.lineSpacingScale)
            .coerceIn(0.60f, 1.35f)
        val wordScaleFactor = (if (options.economicMode) options.textScale * 0.96f else options.textScale)
            .coerceIn(0.55f, 1.30f)
        val lineHeightPx = (if (options.paperWidth == ThermalPaperWidth.MM_58) 54f else 66f) * lineScale
        val wordSpacingPx = (if (options.economicMode) 8.5f else 13f) * (widthDots / 384f)

        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = direction,
            canvasWidthPx = widthDots.toFloat(),
            lineHeightPx = lineHeightPx,
            topPaddingPx = 12f,
            horizontalPaddingPx = horizontalMargin,
            wordSpacingPx = wordSpacingPx,
            liftedWordScale = wordScaleFactor,
            padReferenceHeightPx = if (options.paperWidth == ThermalPaperWidth.MM_58) 180f else 220f,
            useTokenScaleFactor = false
        )

        val rawHeight = (24f + layout.totalLines * lineHeightPx + 36f)
            .toInt()
            .coerceIn(64, MAX_RASTER_HEIGHT_DOTS)

        val workBitmap = Bitmap.createBitmap(widthDots, rawHeight, Bitmap.Config.ARGB_8888)
        var shouldRecycleWork = true
        return try {
            val canvas = Canvas(workBitmap)
            canvas.drawColor(Color.WHITE)

            if (options.showGuidelines) {
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFCCCCCC.toInt()
                    strokeWidth = 1f
                }
                for (lineIdx in 0 until layout.totalLines) {
                    val y = 12f + lineIdx * lineHeightPx + lineHeightPx * 0.80f
                    if (y < rawHeight) {
                        canvas.drawLine(horizontalMargin, y, widthDots - horizontalMargin, y, rulePaint)
                    }
                }
            }

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }

            val strokeMultiplier = options.strokeBoostMultiplier()

            for (placed in layout.placedWords) {
                if (placed.token.isTypedText) {
                    val overrideColor = if (options.monochromeBlackOnly) {
                        Color.BLACK
                    } else {
                        null
                    }
                    TypedTextRenderer.drawTypedTokenOnAndroidCanvas(
                        canvas = canvas,
                        token = placed.token,
                        left = placed.rect.left,
                        top = placed.rect.top,
                        height = placed.rect.height,
                        scale = placed.scale,
                        paperStyle = PaperStyle.BLANK_WHITE,
                        overrideColorArgb = overrideColor
                    )
                    continue
                }
                for (stroke in placed.token.strokes) {
                    if (stroke.points.isEmpty()) continue
                    val color = if (options.monochromeBlackOnly) {
                        Color.BLACK
                    } else {
                        InkColor.fromName(stroke.colorName).argbForPaper(PaperStyle.BLANK_WHITE)
                    }
                    val thickness = StrokeThickness.fromName(stroke.thicknessName)
                    val strokeW = (thickness.notebookStrokeDp * strokeMultiplier * (widthDots / 384f))
                        .coerceIn(1.6f, 5.8f)

                    if (stroke.points.size == 1) {
                        dotPaint.color = color
                        val pt = stroke.points.first()
                        canvas.drawCircle(
                            placed.rect.left + pt.x * placed.scale,
                            placed.rect.top + pt.y * placed.scale,
                            strokeW * 0.55f,
                            dotPaint
                        )
                    } else {
                        strokePaint.color = color
                        strokePaint.strokeWidth = strokeW
                        val path = PathSmoothing.buildSmoothAndroidPath(
                            points = stroke.points,
                            offsetX = placed.rect.left,
                            offsetY = placed.rect.top,
                            scale = placed.scale
                        )
                        canvas.drawPath(path, strokePaint)
                    }
                }
            }

            // Crop strictly to actual inked rows (zero blank top/bottom waste!)
            val (topInk, bottomInk) = findVerticalInkBounds(workBitmap)
            if (topInk < 0 || bottomInk < topInk) {
                val emptyBmp = Bitmap.createBitmap(widthDots, 48, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.WHITE)
                }
                return ThermalRenderResult(
                    bitmap = emptyBmp,
                    widthDots = widthDots,
                    heightDots = 0,
                    estimatedLengthMm = 0f,
                    linesCount = 0,
                    isEmpty = true
                )
            }

            val topPad = if (options.economicMode) 4 else 8
            val bottomPad = when {
                options.effectiveTrailingFeedDots() > 0 -> 8
                options.economicMode -> 6
                else -> 12
            }

            val cropTop = (topInk - topPad).coerceAtLeast(0)
            val cropBottom = (bottomInk + bottomPad).coerceAtMost(rawHeight - 1)
            val croppedHeight = (cropBottom - cropTop + 1).coerceAtLeast(1)

            val cropped = Bitmap.createBitmap(workBitmap, 0, cropTop, widthDots, croppedHeight)
            if (cropped === workBitmap) {
                shouldRecycleWork = false
            }

            val distinctLines = layout.placedWords.map { it.lineIndex }.distinct().size
            ThermalRenderResult(
                bitmap = cropped,
                widthDots = widthDots,
                heightDots = croppedHeight,
                estimatedLengthMm = croppedHeight / DOTS_PER_MM,
                linesCount = distinctLines,
                isEmpty = false
            )
        } finally {
            if (shouldRecycleWork && !workBitmap.isRecycled) {
                workBitmap.recycle()
            }
        }
    }

    fun findVerticalInkBounds(bitmap: Bitmap): Pair<Int, Int> {
        val w = bitmap.width
        val h = bitmap.height
        val rowPixels = IntArray(w)
        var top = -1
        var bottom = -1

        for (y in 0 until h) {
            bitmap.getPixels(rowPixels, 0, w, 0, y, w, 1)
            var rowHasInk = false
            for (x in 0 until w) {
                val p = rowPixels[x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r < 240 || g < 240 || b < 240) {
                    rowHasInk = true
                    break
                }
            }
            if (rowHasInk) {
                if (top == -1) top = y
                bottom = y
            }
        }
        return top to bottom
    }

    /**
     * Converts a cropped Bitmap to a strictly fresh ESC/POS GS v 0 raster byte array.
     * Zero shared buffers, zero text/image mode mixing, small 24-row bands to prevent printer overflow.
     */
    fun encodeEscPosRaster(
        bitmap: Bitmap,
        minimalTearFeed: Boolean = false,
        feedDotsAfterPrint: Int = 0,
        luminanceThreshold: Int = 182
    ): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return ByteArray(0)

        val effectiveFeed = when {
            feedDotsAfterPrint > 0 -> feedDotsAfterPrint.coerceIn(0, 80)
            minimalTearFeed -> 20
            else -> 0
        }

        val widthBytes = (width + 7) / 8
        val out = ByteArrayOutputStream(widthBytes * height + (height / SAFE_BAND_HEIGHT + 2) * 16)

        // Fresh job header: ESC @ resets printer parser cleanly into command mode
        out.write(0x1B)
        out.write(0x40)

        var yStart = 0
        while (yStart < height) {
            val curBandH = minOf(SAFE_BAND_HEIGHT, height - yStart)
            // Fresh per-band pixel array ensures zero residual pixels from previous bands
            val bandPixels = IntArray(width * curBandH)
            bitmap.getPixels(bandPixels, 0, width, 0, yStart, width, curBandH)

            // GS v 0 m xL xH yL yH d1...dk (m = 0 normal mode)
            out.write(0x1D)
            out.write(0x76)
            out.write(0x30)
            out.write(0x00)
            out.write(widthBytes and 0xFF)
            out.write((widthBytes shr 8) and 0xFF)
            out.write(curBandH and 0xFF)
            out.write((curBandH shr 8) and 0xFF)

            for (row in 0 until curBandH) {
                val rowOffset = row * width
                for (xb in 0 until widthBytes) {
                    var byteVal = 0
                    val baseX = xb * 8
                    for (bit in 0 until 8) {
                        val x = baseX + bit
                        if (x < width) {
                            val color = bandPixels[rowOffset + x]
                            val r = (color shr 16) and 0xFF
                            val g = (color shr 8) and 0xFF
                            val b = color and 0xFF
                            val lum = (r * 299 + g * 587 + b * 114) / 1000
                            if (lum < luminanceThreshold) {
                                byteVal = byteVal or (1 shl (7 - bit))
                            }
                        }
                    }
                    out.write(byteVal)
                }
            }
            yStart += curBandH
        }

        // Stop feed immediately after content unless feedDotsAfterPrint / minimalTearFeed is requested
        if (effectiveFeed > 0) {
            // ESC J n (feed n vertical dots only, no line feeds)
            out.write(0x1B)
            out.write(0x4A)
            out.write(effectiveFeed and 0xFF)
        }

        return out.toByteArray()
    }

    /**
     * Pure-Kotlin deterministic raster encoder for unit testing without Android Bitmap dependencies.
     * Guarantees exact parity with encodeEscPosRaster's framing and byte layout.
     */
    fun encodeMonochromeRasterToEscPos(
        width: Int,
        height: Int,
        feedDotsAfterPrint: Int = 0,
        isDarkPixel: (x: Int, y: Int) -> Boolean
    ): ByteArray {
        if (width <= 0 || height <= 0) return ByteArray(0)
        val effectiveFeed = feedDotsAfterPrint.coerceIn(0, 80)
        val widthBytes = (width + 7) / 8
        val out = ByteArrayOutputStream(widthBytes * height + (height / SAFE_BAND_HEIGHT + 2) * 16)

        // ESC @ initialize
        out.write(0x1B)
        out.write(0x40)

        var yStart = 0
        while (yStart < height) {
            val curBandH = minOf(SAFE_BAND_HEIGHT, height - yStart)
            out.write(0x1D)
            out.write(0x76)
            out.write(0x30)
            out.write(0x00)
            out.write(widthBytes and 0xFF)
            out.write((widthBytes shr 8) and 0xFF)
            out.write(curBandH and 0xFF)
            out.write((curBandH shr 8) and 0xFF)

            for (row in 0 until curBandH) {
                val y = yStart + row
                for (xb in 0 until widthBytes) {
                    var byteVal = 0
                    val baseX = xb * 8
                    for (bit in 0 until 8) {
                        val x = baseX + bit
                        if (x < width && isDarkPixel(x, y)) {
                            byteVal = byteVal or (1 shl (7 - bit))
                        }
                    }
                    out.write(byteVal)
                }
            }
            yStart += curBandH
        }

        if (effectiveFeed > 0) {
            out.write(0x1B)
            out.write(0x4A)
            out.write(effectiveFeed and 0xFF)
        }
        return out.toByteArray()
    }

    /**
     * Strict structural verifier for an ESC/POS raster byte stream.
     * Confirms: starts with ESC @, contains only exact-length GS v 0 bands,
     * optional single ESC J feed at the very end, and zero trailing/stray bytes.
     */
    fun validateEscPosRasterFraming(bytes: ByteArray): EscPosValidationResult {
        if (bytes.size < 2) {
            return EscPosValidationResult(valid = false, reason = "Stream too short")
        }
        if ((bytes[0].toInt() and 0xFF) != 0x1B || (bytes[1].toInt() and 0xFF) != 0x40) {
            return EscPosValidationResult(valid = false, reason = "Missing ESC @ header")
        }

        var idx = 2
        var bands = 0
        var totalRows = 0
        var expectedWidthBytes = -1
        var trailingFeedDots = 0

        while (idx < bytes.size) {
            val b0 = bytes[idx].toInt() and 0xFF
            if (b0 == 0x1D) {
                if (idx + 7 >= bytes.size) {
                    return EscPosValidationResult(valid = false, reason = "Truncated GS v 0 header at $idx")
                }
                val b1 = bytes[idx + 1].toInt() and 0xFF
                val b2 = bytes[idx + 2].toInt() and 0xFF
                val m = bytes[idx + 3].toInt() and 0xFF
                if (b1 != 0x76 || b2 != 0x30 || m != 0x00) {
                    return EscPosValidationResult(valid = false, reason = "Unexpected GS command at $idx")
                }
                val xL = bytes[idx + 4].toInt() and 0xFF
                val xH = bytes[idx + 5].toInt() and 0xFF
                val yL = bytes[idx + 6].toInt() and 0xFF
                val yH = bytes[idx + 7].toInt() and 0xFF
                val widthBytes = xL or (xH shl 8)
                val bandHeight = yL or (yH shl 8)
                if (widthBytes <= 0 || bandHeight <= 0 || bandHeight > SAFE_BAND_HEIGHT) {
                    return EscPosValidationResult(valid = false, reason = "Invalid band dimensions ${widthBytes}x$bandHeight")
                }
                if (expectedWidthBytes == -1) expectedWidthBytes = widthBytes
                if (expectedWidthBytes != widthBytes) {
                    return EscPosValidationResult(valid = false, reason = "Inconsistent band width")
                }
                val payloadLen = widthBytes * bandHeight
                if (idx + 8 + payloadLen > bytes.size) {
                    return EscPosValidationResult(valid = false, reason = "Truncated raster payload at $idx")
                }
                idx += 8 + payloadLen
                bands++
                totalRows += bandHeight
            } else if (b0 == 0x1B && idx + 2 < bytes.size && (bytes[idx + 1].toInt() and 0xFF) == 0x4A) {
                trailingFeedDots = bytes[idx + 2].toInt() and 0xFF
                idx += 3
                if (idx != bytes.size) {
                    return EscPosValidationResult(valid = false, reason = "Trailing bytes after ESC J feed")
                }
            } else {
                return EscPosValidationResult(valid = false, reason = "Stray command/byte 0x${b0.toString(16)} at $idx")
            }
        }

        if (bands == 0) {
            return EscPosValidationResult(valid = false, reason = "No raster bands in stream")
        }

        return EscPosValidationResult(
            valid = true,
            bandCount = bands,
            totalRows = totalRows,
            widthBytes = expectedWidthBytes,
            trailingFeedDots = trailingFeedDots
        )
    }
}

data class EscPosValidationResult(
    val valid: Boolean,
    val bandCount: Int = 0,
    val totalRows: Int = 0,
    val widthBytes: Int = 0,
    val trailingFeedDots: Int = 0,
    val reason: String? = null
)
