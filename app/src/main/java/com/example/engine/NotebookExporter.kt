package com.example.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.model.AppSettings
import com.example.model.InkColor
import com.example.model.Notebook
import com.example.model.PaperStyle
import com.example.model.StrokeThickness
import com.example.model.WritingDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class ExportFormat { PNG, PDF }

object NotebookExporter {

    suspend fun exportAndShare(
        context: Context,
        notebook: Notebook,
        settings: AppSettings,
        format: ExportFormat
    ): Result<Unit> = runCatching {
        val file = withContext(Dispatchers.IO) {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeTitle = notebook.title
                .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
                .ifBlank { "InkLift_Note" }

            when (format) {
                ExportFormat.PNG -> {
                    val bitmap = renderNotebookBitmap(notebook, settings)
                    val outFile = File(exportDir, "${safeTitle}.png")
                    try {
                        FileOutputStream(outFile).use { stream ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                        }
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                    outFile
                }

                ExportFormat.PDF -> {
                    val outFile = File(exportDir, "${safeTitle}.pdf")
                    renderNotebookPdf(notebook, settings, outFile)
                    outFile
                }
            }
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mimeType = if (format == ExportFormat.PNG) "image/png" else "application/pdf"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, notebook.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share ${notebook.title}").apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    suspend fun shareThermalBitmap(
        context: Context,
        bitmap: Bitmap,
        name: String = "thermal_note"
    ): Result<Unit> = runCatching {
        if (bitmap.isRecycled) {
            error("Preview bitmap is no longer available")
        }
        val copy = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
            ?: error("Could not copy preview bitmap")
        val file = withContext(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val safeName = name.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "thermal_note" }
                val outFile = File(exportDir, "${safeName}_thermal.png")
                FileOutputStream(outFile).use { stream ->
                    copy.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                outFile
            } finally {
                if (!copy.isRecycled) {
                    copy.recycle()
                }
            }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, name).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    private fun renderNotebookBitmap(notebook: Notebook, settings: AppSettings): Bitmap {
        val width = 1440
        val densityScale = 3.2f
        val lineHeightPx = NotebookLayoutEngine.lineHeightDpForPaper(
            settings.paperStyle,
            settings.lineHeightScale
        ) * densityScale
        val topHeaderHeight = 150f
        val horizontalPad = 56f * densityScale
        val wordSpacing = settings.wordSpacingDp * densityScale

        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = notebook.tokens,
            direction = notebook.direction,
            canvasWidthPx = width.toFloat(),
            lineHeightPx = lineHeightPx,
            topPaddingPx = topHeaderHeight,
            horizontalPaddingPx = horizontalPad,
            wordSpacingPx = wordSpacing,
            liftedWordScale = settings.liftedWordScale,
            padReferenceHeightPx = 420f
        )

        val totalLines = layout.totalLines.coerceAtLeast(10)
        // Cap export height to avoid OutOfMemoryError on very long notebooks
        val height = (topHeaderHeight + totalLines * lineHeightPx + 120f).toInt().coerceIn(1800, 8192)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawNotebookOnAndroidCanvas(
            canvas = canvas,
            width = width.toFloat(),
            height = height.toFloat(),
            notebook = notebook,
            settings = settings,
            layout = layout,
            lineHeightPx = lineHeightPx,
            topHeaderHeight = topHeaderHeight,
            horizontalPad = horizontalPad,
            densityScale = densityScale
        )
        return bitmap
    }

    private fun renderNotebookPdf(notebook: Notebook, settings: AppSettings, outFile: File) {
        val pageWidth = 1240
        val pageHeight = 1754
        val densityScale = 2.8f
        val lineHeightPx = NotebookLayoutEngine.lineHeightDpForPaper(
            settings.paperStyle,
            settings.lineHeightScale
        ) * densityScale
        val topHeaderHeight = 135f
        val horizontalPad = 48f * densityScale
        val wordSpacing = settings.wordSpacingDp * densityScale

        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = notebook.tokens,
            direction = notebook.direction,
            canvasWidthPx = pageWidth.toFloat(),
            lineHeightPx = lineHeightPx,
            topPaddingPx = topHeaderHeight,
            horizontalPaddingPx = horizontalPad,
            wordSpacingPx = wordSpacing,
            liftedWordScale = settings.liftedWordScale,
            padReferenceHeightPx = 380f
        )

        val usablePageHeight = pageHeight - topHeaderHeight - 80f
        val linesPerPage = (usablePageHeight / lineHeightPx).toInt().coerceAtLeast(1)
        val pageCount = ((layout.totalLines - 1) / linesPerPage + 1).coerceAtLeast(1)

        val document = PdfDocument()
        try {
            for (pageIdx in 0 until pageCount) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIdx + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                val startLine = pageIdx * linesPerPage
                val endLine = startLine + linesPerPage

                val pagePlaced = layout.placedWords.filter { it.lineIndex in startLine until endLine }
                    .map { placed ->
                        val shiftedY = startLine * lineHeightPx
                        placed.copy(
                            rect = androidx.compose.ui.geometry.Rect(
                                left = placed.rect.left,
                                top = placed.rect.top - shiftedY,
                                right = placed.rect.right,
                                bottom = placed.rect.bottom - shiftedY
                            )
                        )
                    }

                drawNotebookOnAndroidCanvas(
                    canvas = canvas,
                    width = pageWidth.toFloat(),
                    height = pageHeight.toFloat(),
                    notebook = notebook,
                    settings = settings,
                    layout = layout.copy(placedWords = pagePlaced),
                    lineHeightPx = lineHeightPx,
                    topHeaderHeight = topHeaderHeight,
                    horizontalPad = horizontalPad,
                    densityScale = densityScale,
                    pageLabel = if (pageCount > 1) "Page ${pageIdx + 1} / $pageCount" else null
                )
                document.finishPage(page)
            }

            FileOutputStream(outFile).use { stream ->
                document.writeTo(stream)
            }
        } finally {
            document.close()
        }
    }

    private fun drawNotebookOnAndroidCanvas(
        canvas: Canvas,
        width: Float,
        height: Float,
        notebook: Notebook,
        settings: AppSettings,
        layout: NotebookLayoutResult,
        lineHeightPx: Float,
        topHeaderHeight: Float,
        horizontalPad: Float,
        densityScale: Float,
        pageLabel: String? = null
    ) {
        val paper = settings.paperStyle
        canvas.drawColor(PaperBackgroundRenderer.backgroundArgb(paper))

        val isDark = paper == PaperStyle.DARK_PAPER
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFF39465E.toInt() else 0xFFC9D9EC.toInt()
            strokeWidth = 2f
        }
        val marginPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0x738E4A53 else 0x73E07A7A
            strokeWidth = 2.5f
        }

        when (paper) {
            PaperStyle.STANDARD_RULED,
            PaperStyle.NARROW_RULED,
            PaperStyle.DARK_PAPER -> {
                var y = topHeaderHeight + lineHeightPx * 0.84f
                while (y < height - 40f) {
                    canvas.drawLine(0f, y, width, y, rulePaint)
                    y += lineHeightPx
                }
                val marginX = if (notebook.direction == WritingDirection.LTR) {
                    horizontalPad * 0.78f
                } else {
                    width - horizontalPad * 0.78f
                }
                canvas.drawLine(marginX, 0f, marginX, height, marginPaint)
            }

            PaperStyle.GRID -> {
                val cell = lineHeightPx * 0.5f
                var x = 0f
                while (x < width) {
                    canvas.drawLine(x, 0f, x, height, rulePaint)
                    x += cell
                }
                var y = topHeaderHeight + lineHeightPx * 0.84f
                while (y < height) {
                    canvas.drawLine(0f, y, width, y, rulePaint)
                    y += cell
                }
            }

            PaperStyle.BLANK_WHITE -> Unit
        }

        // Title header
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFFF3EFE6.toInt() else 0xFF1B3B5F.toInt()
            textSize = 46f * (densityScale / 3f)
            isFakeBoldText = true
            textAlign = if (notebook.direction == WritingDirection.RTL) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        val titleX = if (notebook.direction == WritingDirection.RTL) width - horizontalPad else horizontalPad
        canvas.drawText(notebook.title, titleX, topHeaderHeight * 0.62f, titlePaint)

        if (pageLabel != null) {
            val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) 0xFFB1B9C7.toInt() else 0xFF5D6675.toInt()
                textSize = 26f * (densityScale / 3f)
                textAlign = if (notebook.direction == WritingDirection.RTL) Paint.Align.LEFT else Paint.Align.RIGHT
            }
            val pageX = if (notebook.direction == WritingDirection.RTL) horizontalPad else width - horizontalPad
            canvas.drawText(pageLabel, pageX, topHeaderHeight * 0.62f, pagePaint)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        for (placed in layout.placedWords) {
            if (placed.token.isTypedText) {
                TypedTextRenderer.drawTypedTokenOnAndroidCanvas(
                    canvas = canvas,
                    token = placed.token,
                    left = placed.rect.left,
                    top = placed.rect.top,
                    height = placed.rect.height,
                    scale = placed.scale,
                    paperStyle = paper
                )
                continue
            }
            for (stroke in placed.token.strokes) {
                if (stroke.points.isEmpty()) continue
                val color = InkColor.fromName(stroke.colorName).argbForPaper(paper)
                val thickness = StrokeThickness.fromName(stroke.thicknessName)
                val strokeW = (thickness.notebookStrokeDp * densityScale * settings.liftedWordScale)
                    .coerceAtLeast(2.2f)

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
                    val androidPath = PathSmoothing.buildSmoothAndroidPath(
                        points = stroke.points,
                        offsetX = placed.rect.left,
                        offsetY = placed.rect.top,
                        scale = placed.scale
                    )
                    canvas.drawPath(androidPath, strokePaint)
                }
            }
        }
    }
}
