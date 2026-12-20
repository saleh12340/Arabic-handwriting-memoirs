package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.ArabicStrokeRenderer
import com.example.engine.PathSmoothing
import com.example.engine.VirtualPenController
import com.example.engine.VirtualPenVisualState
import com.example.model.InkColor
import com.example.model.PaperStyle
import com.example.model.StabilizationLevel
import com.example.model.StrokeThickness
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection
import com.example.ui.theme.LocalAppStrings
import java.util.Locale

/**
 * Organized settings section + live finger test pad for the Smart Virtual Mediator Pen.
 * Allows users to tune stabilization, pen size, finger offset, responsiveness, touch sensitivity,
 * default ink color/thickness, and compare all three stabilization levels live before applying.
 */
@Composable
fun VirtualPenSettingsCard(
    penSettings: VirtualPenSettings,
    paperStyle: PaperStyle,
    direction: WritingDirection,
    onPenSettingsChange: (VirtualPenSettings) -> Unit
) {
    val strings = LocalAppStrings.current
    val isArabic = direction == WritingDirection.RTL
    val density = LocalDensity.current.density

    val previewStrokes = remember { mutableStateListOf<VectorStroke>() }
    val previewController = remember { VirtualPenController() }
    var previewPenState by remember { mutableStateOf(VirtualPenVisualState()) }

    val latestPenSettings by rememberUpdatedState(penSettings)
    val latestDirection by rememberUpdatedState(direction)
    val latestDensity by rememberUpdatedState(density)

    val activeColor = InkColor.fromName(penSettings.defaultInkColorName)
    val activeThickness = StrokeThickness.fromName(penSettings.defaultThicknessName)

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("virtual_pen_settings_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = strings.vpenSettingsTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Enable/Disable Smart Pen Engine
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.vpenEnableLabel,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = strings.vpenEnableDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = penSettings.enabled,
                    onCheckedChange = { onPenSettingsChange(penSettings.copy(enabled = it)) },
                    modifier = Modifier.testTag("vpen_enable_switch")
                )
            }

            // Show/Hide Virtual Blue Pen visual overlay
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.vpenShowVisualLabel,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = strings.vpenShowVisualDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = penSettings.showPenVisual,
                    enabled = penSettings.enabled,
                    onCheckedChange = { onPenSettingsChange(penSettings.copy(showPenVisual = it)) },
                    modifier = Modifier.testTag("vpen_visual_switch")
                )
            }

            // Three Stabilization Levels
            Text(
                text = strings.vpenStabilizationLabel,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StabilizationLevel.entries.forEach { level ->
                    val label = if (isArabic) level.labelAr else level.labelEn
                    FilterChip(
                        selected = penSettings.stabilizationLevel == level,
                        enabled = penSettings.enabled,
                        onClick = { onPenSettingsChange(penSettings.copy(stabilizationLevel = level)) },
                        label = { Text(label, maxLines = 1) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vpen_level_${level.name}")
                    )
                }
            }
            Text(
                text = if (isArabic) {
                    penSettings.stabilizationLevel.descAr
                } else {
                    penSettings.stabilizationLevel.descEn
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live Try-It Writing Pad inside Settings
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = strings.vpenTryItLabel,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (previewStrokes.isNotEmpty()) {
                    TextButton(
                        onClick = { previewStrokes.clear() },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("vpen_clear_preview_button")
                    ) {
                        Text(strings.vpenClearPreview)
                    }
                }
            }

            val isDark = paperStyle == PaperStyle.DARK_PAPER
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isDark) Color(0xFF1E2430) else Color(0xFFFFFDF8))
                    .border(1.2.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
                                if (!down.position.x.isFinite() || !down.position.y.isFinite()) return@awaitEachGesture
                                down.consume()

                                val padW = size.width.toFloat().coerceAtLeast(1f)
                                val padH = size.height.toFloat().coerceAtLeast(1f)
                                val s = latestPenSettings
                                val d = latestDirection
                                val start = previewController.onTouchDown(
                                    down.position.x,
                                    down.position.y,
                                    down.uptimeMillis,
                                    padW,
                                    padH,
                                    s,
                                    d,
                                    latestDensity
                                )
                                previewPenState = previewController.visualState
                                if (start != null) {
                                    previewStrokes.add(
                                        VectorStroke(
                                            points = listOf(start),
                                            colorName = s.defaultInkColorName,
                                            thicknessName = s.defaultThicknessName
                                        )
                                    )
                                }

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (event.type == PointerEventType.Release || !change.pressed) {
                                        change.consume()
                                        val finalized = previewController.onTouchUp(
                                            change.position.x,
                                            change.position.y,
                                            change.uptimeMillis,
                                            padW,
                                            padH,
                                            s,
                                            d,
                                            latestDensity
                                        )
                                        previewPenState = previewController.visualState
                                        if (finalized.isNotEmpty() && previewStrokes.isNotEmpty()) {
                                            val lastIdx = previewStrokes.lastIndex
                                            previewStrokes[lastIdx] = previewStrokes[lastIdx].copy(points = finalized)
                                        }
                                        break
                                    }
                                    change.consume()
                                    for (hist in change.historical) {
                                        if (hist.position.x.isFinite() && hist.position.y.isFinite()) {
                                            val pt = previewController.onTouchMove(
                                                hist.position.x,
                                                hist.position.y,
                                                hist.uptimeMillis,
                                                padW,
                                                padH,
                                                s,
                                                d,
                                                latestDensity
                                            )
                                            if (pt != null && previewStrokes.isNotEmpty()) {
                                                val lastIdx = previewStrokes.lastIndex
                                                previewStrokes[lastIdx] = previewStrokes[lastIdx].copy(
                                                    points = previewStrokes[lastIdx].points + pt
                                                )
                                            }
                                        }
                                    }
                                    if (change.position.x.isFinite() && change.position.y.isFinite()) {
                                        val pt = previewController.onTouchMove(
                                            change.position.x,
                                            change.position.y,
                                            change.uptimeMillis,
                                            padW,
                                            padH,
                                            s,
                                            d,
                                            latestDensity
                                        )
                                        previewPenState = previewController.visualState
                                        if (pt != null && previewStrokes.isNotEmpty()) {
                                            val lastIdx = previewStrokes.lastIndex
                                            previewStrokes[lastIdx] = previewStrokes[lastIdx].copy(
                                                points = previewStrokes[lastIdx].points + pt
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        .testTag("vpen_live_test_canvas")
                ) {
                    val baseY = size.height * 0.68f
                    val ascY = size.height * 0.28f
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    drawLine(
                        color = if (isDark) Color(0xFF47546B) else Color(0xFFCBD5E1),
                        start = Offset(12.dp.toPx(), ascY),
                        end = Offset(size.width - 12.dp.toPx(), ascY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                    drawLine(
                        color = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.45f) else Color(0xFF2563EB).copy(alpha = 0.30f),
                        start = Offset(12.dp.toPx(), baseY),
                        end = Offset(size.width - 12.dp.toPx(), baseY),
                        strokeWidth = 1.6.dp.toPx()
                    )
                    for (stroke in previewStrokes) {
                        ArabicStrokeRenderer.drawStroke(
                            drawScope = this,
                            stroke = stroke,
                            paperStyle = paperStyle,
                            strokeWidthPx = PathSmoothing.strokeWidthForPad(this, stroke.thicknessName)
                        )
                    }
                }

                if (penSettings.enabled && penSettings.showPenVisual) {
                    VirtualPenOverlay(
                        stateProvider = { previewPenState },
                        settings = penSettings,
                        activeInkColor = activeColor,
                        paperStyle = paperStyle
                    )
                }

                if (previewStrokes.isEmpty()) {
                    Text(
                        text = strings.vpenTryItHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                    )
                }
            }

            // Pen Size Slider
            LabeledSliderRow(
                label = strings.vpenSizeLabel,
                valueText = "${(penSettings.penSizeScale * 100).toInt()}%",
                value = penSettings.penSizeScale,
                valueRange = 0.70f..1.45f,
                enabled = penSettings.enabled && penSettings.showPenVisual,
                testTag = "vpen_size_slider",
                onValueChange = {
                    onPenSettingsChange(penSettings.copy(penSizeScale = (it * 20f).toInt() / 20f))
                }
            )

            // Vertical Finger-to-Tip Lift Offset
            LabeledSliderRow(
                label = strings.vpenOffsetYLabel,
                supportingText = strings.vpenOffsetYDesc,
                valueText = "${penSettings.offsetYdp.toInt()} dp",
                value = penSettings.offsetYdp,
                valueRange = 0f..56f,
                enabled = penSettings.enabled,
                testTag = "vpen_offset_y_slider",
                onValueChange = {
                    onPenSettingsChange(penSettings.copy(offsetYdp = it.toInt().toFloat()))
                }
            )

            // Horizontal Fine Offset
            LabeledSliderRow(
                label = strings.vpenOffsetXLabel,
                valueText = String.format(Locale.US, "%+.0f dp", penSettings.offsetXdp),
                value = penSettings.offsetXdp,
                valueRange = -32f..32f,
                enabled = penSettings.enabled,
                testTag = "vpen_offset_x_slider",
                onValueChange = {
                    onPenSettingsChange(penSettings.copy(offsetXdp = it.toInt().toFloat()))
                }
            )

            // Responsiveness Slider
            LabeledSliderRow(
                label = strings.vpenResponsivenessLabel,
                valueText = "${(penSettings.responsiveness * 100).toInt()}%",
                value = penSettings.responsiveness,
                valueRange = 0.30f..1.00f,
                enabled = penSettings.enabled,
                testTag = "vpen_responsiveness_slider",
                onValueChange = {
                    onPenSettingsChange(penSettings.copy(responsiveness = (it * 20f).toInt() / 20f))
                }
            )

            // Touch Sensitivity Slider
            LabeledSliderRow(
                label = strings.vpenSensitivityLabel,
                valueText = "${(penSettings.touchSensitivity * 100).toInt()}%",
                value = penSettings.touchSensitivity,
                valueRange = 0.20f..1.00f,
                enabled = penSettings.enabled,
                testTag = "vpen_sensitivity_slider",
                onValueChange = {
                    onPenSettingsChange(penSettings.copy(touchSensitivity = (it * 20f).toInt() / 20f))
                }
            )

            // Default Ink Color
            Text(
                text = strings.vpenDefaultColorLabel,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InkColor.entries.forEach { ink ->
                    val isSelected = ink == activeColor
                    val swatch = ink.colorForPaper(paperStyle)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onPenSettingsChange(penSettings.copy(defaultInkColorName = ink.name)) }
                            .testTag("vpen_color_${ink.name}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(if (isSelected) 30.dp else 22.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = ink.displayName,
                                    tint = if (isDark && ink == InkColor.BLACK) Color(0xFF171C26) else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Default Ink Thickness
            Text(
                text = strings.vpenDefaultThicknessLabel,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StrokeThickness.entries.forEach { thick ->
                    FilterChip(
                        selected = thick == activeThickness,
                        onClick = { onPenSettingsChange(penSettings.copy(defaultThicknessName = thick.name)) },
                        label = {
                            val txt = if (isArabic) {
                                when (thick) {
                                    StrokeThickness.THIN -> "رفيع"
                                    StrokeThickness.MEDIUM -> "متوسط"
                                    StrokeThickness.THICK -> "عريض"
                                }
                            } else {
                                thick.displayName
                            }
                            Text(txt, maxLines = 1)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("vpen_thickness_${thick.name}")
                    )
                }
            }
        }
    }
}

@Composable
private fun LabeledSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    testTag: String,
    supportingText: String? = null,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (supportingText != null) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}
