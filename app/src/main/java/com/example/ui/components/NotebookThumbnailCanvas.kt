package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.engine.NotebookLayoutEngine
import com.example.engine.PaperBackgroundRenderer
import com.example.engine.PathSmoothing
import com.example.engine.TypedTextRenderer
import com.example.model.LiftedToken
import com.example.model.PaperStyle
import com.example.model.WritingDirection

@Composable
fun NotebookThumbnailCanvas(
    tokens: List<LiftedToken>,
    direction: WritingDirection,
    paperStyle: PaperStyle,
    wordSpacingDp: Float,
    liftedWordScale: Float,
    modifier: Modifier = Modifier
) {
    val borderColor = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
    ) {
        val lineHeightPx = 30.dp.toPx()
        val topPaddingPx = 8.dp.toPx()
        val horizontalPaddingPx = 12.dp.toPx()

        PaperBackgroundRenderer.drawPaperLines(
            drawScope = this,
            paperStyle = paperStyle,
            direction = direction,
            lineHeightPx = lineHeightPx,
            topPaddingPx = topPaddingPx,
            horizontalPaddingPx = horizontalPaddingPx
        )

        if (tokens.isEmpty()) return@Canvas

        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = tokens,
            direction = direction,
            canvasWidthPx = size.width,
            lineHeightPx = lineHeightPx,
            topPaddingPx = topPaddingPx,
            horizontalPaddingPx = horizontalPaddingPx,
            wordSpacingPx = (wordSpacingDp * 0.65f).dp.toPx(),
            liftedWordScale = liftedWordScale,
            padReferenceHeightPx = 220f
        )

        for (placed in layout.placedWords) {
            if (placed.rect.top > size.height) break
            if (placed.token.isTypedText) {
                TypedTextRenderer.drawTypedTokenOnComposeCanvas(
                    drawScope = this,
                    token = placed.token,
                    left = placed.rect.left,
                    top = placed.rect.top,
                    height = placed.rect.height,
                    scale = placed.scale,
                    paperStyle = paperStyle
                )
            } else {
                for (stroke in placed.token.strokes) {
                    val strokeWidth = PathSmoothing.strokeWidthForNotebook(
                        drawScope = this,
                        thicknessName = stroke.thicknessName,
                        liftedWordScale = liftedWordScale * 0.72f
                    )
                    PathSmoothing.drawVectorStroke(
                        drawScope = this,
                        stroke = stroke,
                        paperStyle = paperStyle,
                        offsetX = placed.rect.left,
                        offsetY = placed.rect.top,
                        scale = placed.scale,
                        strokeWidthPx = strokeWidth
                    )
                }
            }
        }
    }
}
