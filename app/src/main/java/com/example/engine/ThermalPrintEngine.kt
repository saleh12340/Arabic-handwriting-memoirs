package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.model.AppSettings
import com.example.model.InkColor
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.WordTokenType
import com.example.model.WritingDirection
import java.io.ByteArrayOutputStream

enum class ThermalPaperWidth(val mm: Int, val widthDots: Int, val labelAr: String) {
    MM_58(58, 384, "58mm"),
    MM_80(80, 576, "80mm")
}

enum class ThermalPrintMode(val labelAr: String, val labelEn: String) {
    CURRENT_NOTE("الملاحظة الحالية فقط", "Current note only"),
    SELECTED_LINES("السطور المحددة فقط", "Selected lines only"),
    FULL_PAGE("الصفحة كاملة", "Full page"),
    CUSTOM_GROUP("مجموعة ملاحظات مختارة", "Custom selected group")
}

data class ThermalPrintOptions(
    val paperWidth: ThermalPaperWidth = ThermalPaperWidth.MM_58,
    val mode: ThermalPrintMode = ThermalPrintMode.CURRENT_NOTE,
    val economicMode: Boolean = true,
    val showGuidelines: Boolean = false,
    val monochromeBlackOnly: Boolean = true,
    val minimalTearFeed: Boolean = false,
    val selectedLineIndices: Set<Int> = emptySet(),
    val targetPageIndex: Int = 0
)

data class ThermalRenderResult(
    val bitmap: Bitmap,
    val widthDots: Int,
    val heightDots: Int,
    val estimatedLengthMm: Float,
    val linesCount: Int,
    val isEmpty: Boolean
)

object ThermalPrintEngine {

    private const val DOTS_PER_MM = 8f // Standard 203 dpi thermal head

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
        }

        val extracted = NotebookLayoutEngine.extractTokensForLines(layout, targetLines)
        return extracted to targetLines.size
    }

    /**
     * Renders ONLY the actual selected handwritten content with ZERO headers, footers,
     * titles, dates, or blank margins. Crops vertically to the exact top/bottom inked pixels.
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

        val horizontalMargin = if (options.economicMode) 8f else 14f
        val lineScale = if (options.economicMode) 0.78f else 0.94f
        val wordScaleFactor = if (options.economicMode) 0.86f else 1.0f
        val lineHeightPx = (if (options.paperWidth == ThermalPaperWidth.MM_58) 54f else 66f) * lineScale
        val wordSpacingPx = (if (options.economicMode) 9f else 13f) * (widthDots / 384f)

        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = direction,
            canvasWidthPx = widthDots.toFloat(),
            lineHeightPx = lineHeightPx,
            topPaddingPx = 12f,
            horizontalPaddingPx = horizontalMargin,
            wordSpacingPx = wordSpacingPx,
            liftedWordScale = wordScaleFactor,
            padReferenceHeightPx = if (options.paperWidth == ThermalPaperWidth.MM_58) 180f else 220f
        )

        val rawHeight = (24f + layout.totalLines * lineHeightPx + 36f)
            .toInt()
            .coerceIn(64, 4200)

        val workBitmap = Bitmap.createBitmap(widthDots, rawHeight, Bitmap.Config.ARGB_8888)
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

        val strokeMultiplier = if (options.economicMode) 1.05f else 1.25f

        for (placed in layout.placedWords) {
            for (stroke in placed.token.strokes) {
                if (stroke.points.isEmpty()) continue
                val color = if (options.monochromeBlackOnly) {
                    Color.BLACK
                } else {
                    InkColor.fromName(stroke.colorName).argbForPaper(PaperStyle.BLANK_WHITE)
                }
                val thickness = StrokeThickness.fromName(stroke.thicknessName)
                val strokeW = (thickness.notebookStrokeDp * strokeMultiplier * (widthDots / 384f))
                    .coerceIn(1.8f, 5.2f)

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
            workBitmap.recycle()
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
            options.minimalTearFeed -> 24
            options.economicMode -> 6
            else -> 12
        }

        val cropTop = (topInk - topPad).coerceAtLeast(0)
        val cropBottom = (bottomInk + bottomPad).coerceAtMost(rawHeight - 1)
        val croppedHeight = (cropBottom - cropTop + 1).coerceAtLeast(1)

        val cropped = Bitmap.createBitmap(workBitmap, 0, cropTop, widthDots, croppedHeight)
        if (cropped != workBitmap) {
            workBitmap.recycle()
        }

        val distinctLines = layout.placedWords.map { it.lineIndex }.distinct().size
        return ThermalRenderResult(
            bitmap = cropped,
            widthDots = widthDots,
            heightDots = croppedHeight,
            estimatedLengthMm = croppedHeight / DOTS_PER_MM,
            linesCount = distinctLines,
            isEmpty = false
        )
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
     * Converts a cropped Bitmap to ESC/POS GS v 0 raster graphics bytes.
     * Sends chunks in vertical bands to minimize printer buffer RAM usage,
     * with ZERO extra trailing feed unless minimalTearFeed is explicitly requested.
     */
    fun encodeEscPosRaster(
        bitmap: Bitmap,
        minimalTearFeed: Boolean = false
    ): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val widthBytes = (width + 7) / 8
        val out = ByteArrayOutputStream(widthBytes * height + 64)

        // ESC @ - Initialize printer
        out.write(byteArrayOf(0x1B, 0x40))

        // Print in horizontal bands of max 64 rows so small thermal printers never drop bytes
        val bandHeight = 64
        val pixels = IntArray(width * bandHeight)

        var yStart = 0
        while (yStart < height) {
            val curBandH = minOf(bandHeight, height - yStart)
            bitmap.getPixels(pixels, 0, width, 0, yStart, width, curBandH)

            // GS v 0 m xL xH yL yH d1...dk
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (curBandH and 0xFF).toByte(),
                    ((curBandH shr 8) and 0xFF).toByte()
                )
            )

            for (row in 0 until curBandH) {
                for (xb in 0 until widthBytes) {
                    var byteVal = 0
                    for (bit in 0 until 8) {
                        val x = xb * 8 + bit
                        if (x < width) {
                            val color = pixels[row * width + x]
                            val r = (color shr 16) and 0xFF
                            val g = (color shr 8) and 0xFF
                            val b = color and 0xFF
                            val lum = (r * 299 + g * 587 + b * 114) / 1000
                            if (lum < 180) {
                                byteVal = byteVal or (1 shl (7 - bit))
                            }
                        }
                    }
                    out.write(byteVal)
                }
            }
            yStart += curBandH
        }

        // Stop feed immediately after content unless user explicitly enabled tear margin
        if (minimalTearFeed) {
            // ESC J n (very small feed ~2.5mm for tear edge)
            out.write(byteArrayOf(0x1B, 0x4A, 20))
        }
        return out.toByteArray()
    }
}
