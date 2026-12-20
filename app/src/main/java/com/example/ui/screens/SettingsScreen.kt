package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.PaperBackgroundRenderer
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.PaperRuleColor
import com.example.model.PaperSizePreset
import com.example.model.PaperStyle
import com.example.model.ThemeMode
import com.example.model.VirtualPenSettings
import com.example.model.WordSizePreset
import com.example.model.WritingDirection
import com.example.ui.components.VirtualPenSettingsCard
import com.example.ui.theme.LocalAppStrings
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onAutoLiftDelayChange: (Float) -> Unit,
    onDefaultDirectionChange: (WritingDirection) -> Unit,
    onPaperStyleChange: (PaperStyle) -> Unit,
    onPaperRuleColorChange: (PaperRuleColor) -> Unit = {},
    onPaperWidthScaleChange: (Float) -> Unit = {},
    onWordSpacingChange: (Float) -> Unit,
    onLiftedWordScaleChange: (Float) -> Unit,
    onLineHeightScaleChange: (Float) -> Unit,
    onPadHeightFractionChange: (Float) -> Unit = {},
    onLineTouchBandScaleChange: (Float) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onAppLanguageChange: (AppLanguage) -> Unit,
    onVirtualPenSettingsChange: (VirtualPenSettings) -> Unit = {},
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.cdBack
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // Smart Virtual Mediator Pen (with Live Test Pad)
                VirtualPenSettingsCard(
                    penSettings = settings.virtualPen,
                    paperStyle = settings.paperStyle,
                    direction = settings.defaultDirection,
                    onPenSettingsChange = onVirtualPenSettingsChange
                )

                // Auto-Lift Delay Card
                SettingsSectionCard(title = strings.settingsAutoLiftDelay) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsAutoLiftDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1fs", settings.autoLiftDelaySec),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Slider(
                        value = settings.autoLiftDelaySec,
                        onValueChange = { onAutoLiftDelayChange((it * 10f).toInt() / 10f) },
                        valueRange = 0.5f..3.0f,
                        steps = 24,
                        modifier = Modifier.testTag("auto_lift_delay_slider")
                    )
                }

                // Default Writing Direction Card
                SettingsSectionCard(title = strings.settingsDefaultDirection) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = settings.defaultDirection == WritingDirection.RTL,
                            onClick = { onDefaultDirectionChange(WritingDirection.RTL) },
                            label = { Text(strings.directionRtl) },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.FormatAlignRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_dir_rtl")
                        )
                        FilterChip(
                            selected = settings.defaultDirection == WritingDirection.LTR,
                            onClick = { onDefaultDirectionChange(WritingDirection.LTR) },
                            label = { Text(strings.directionLtr) },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.FormatAlignLeft,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_dir_ltr")
                        )
                    }
                }

                // Paper Background Selector
                SettingsSectionCard(title = strings.settingsPaperStyle) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(PaperStyle.entries) { style ->
                            val isSelected = style == settings.paperStyle
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(98.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onPaperStyleChange(style) }
                                    .padding(4.dp)
                                    .testTag("paper_style_${style.name}")
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(72.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                ) {
                                    PaperBackgroundRenderer.drawPaperLines(
                                        drawScope = this,
                                        paperStyle = style,
                                        direction = settings.defaultDirection,
                                        lineHeightPx = 18.dp.toPx(),
                                        topPaddingPx = 8.dp.toPx(),
                                        horizontalPaddingPx = 14.dp.toPx(),
                                        ruleColorPreset = settings.paperRuleColor
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.paperStyleTitle(style),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.settingsRuleColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val isArabic = settings.appLanguage == AppLanguage.ARABIC
                        PaperRuleColor.entries.forEach { preset ->
                            val selected = preset == settings.paperRuleColor
                            FilterChip(
                                selected = selected,
                                onClick = { onPaperRuleColorChange(preset) },
                                label = {
                                    Text(
                                        text = if (isArabic) preset.labelAr else preset.labelEn,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("rule_color_${preset.name}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsPaperSize,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${(settings.paperWidthScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = strings.settingsPaperSizeDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val isArabic = settings.appLanguage == AppLanguage.ARABIC
                        PaperSizePreset.entries.forEach { preset ->
                            val isClose = kotlin.math.abs(settings.paperWidthScale - preset.widthScale) < 0.04f
                            FilterChip(
                                selected = isClose,
                                onClick = { onPaperWidthScaleChange(preset.widthScale) },
                                label = { Text(if (isArabic) preset.labelAr else preset.labelEn) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("paper_size_${preset.name}")
                            )
                        }
                    }
                    Slider(
                        value = settings.paperWidthScale.coerceIn(0.68f, 0.96f),
                        onValueChange = { onPaperWidthScaleChange((it * 50f).toInt() / 50f) },
                        valueRange = 0.68f..0.96f,
                        modifier = Modifier.testTag("paper_size_slider")
                    )
                }

                // Spacing & Scale Sliders
                SettingsSectionCard(title = strings.settingsLayoutSection) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsWordSpacing,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${settings.wordSpacingDp.toInt()} dp",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.wordSpacingDp.coerceIn(4f, 28f),
                        onValueChange = onWordSpacingChange,
                        valueRange = 4f..28f,
                        modifier = Modifier.testTag("word_spacing_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsLiftedScale,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", settings.liftedWordScale),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = strings.settingsNewWordScaleDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        WordSizePreset.entries.forEach { preset ->
                            val isClose = kotlin.math.abs(settings.liftedWordScale - preset.scale) < 0.05f
                            val label = when (preset) {
                                WordSizePreset.SMALL -> strings.wordSizeSmall
                                WordSizePreset.MEDIUM -> strings.wordSizeMedium
                                WordSizePreset.LARGE -> strings.wordSizeLarge
                            }
                            FilterChip(
                                selected = isClose,
                                onClick = { onLiftedWordScaleChange(preset.scale) },
                                label = { Text(label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("word_size_preset_${preset.name}")
                            )
                        }
                    }
                    Slider(
                        value = settings.liftedWordScale.coerceIn(0.55f, 1.4f),
                        onValueChange = { onLiftedWordScaleChange((it * 20f).toInt() / 20f) },
                        valueRange = 0.55f..1.4f,
                        modifier = Modifier.testTag("lifted_scale_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsLineSpacing,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = String.format(Locale.US, "%.2fx", settings.lineHeightScale),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = settings.lineHeightScale.coerceIn(0.65f, 1.35f),
                        onValueChange = { onLineHeightScaleChange((it * 20f).toInt() / 20f) },
                        valueRange = 0.65f..1.35f,
                        modifier = Modifier.testTag("line_spacing_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsPadHeight,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${(settings.padHeightFraction * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = strings.settingsPadHeightDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = settings.padHeightFraction.coerceIn(0.24f, 0.38f),
                        onValueChange = { onPadHeightFractionChange((it * 50f).toInt() / 50f) },
                        valueRange = 0.24f..0.38f,
                        modifier = Modifier.testTag("pad_height_slider")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.settingsLineTouchZone,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "${(settings.lineTouchBandScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = strings.settingsLineTouchZoneDesc,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = settings.lineTouchBandScale.coerceIn(0.75f, 1.0f),
                        onValueChange = { onLineTouchBandScaleChange((it * 20f).toInt() / 20f) },
                        valueRange = 0.75f..1.0f,
                        modifier = Modifier.testTag("line_touch_zone_slider")
                    )
                }

                // App Language Selector
                SettingsSectionCard(title = strings.settingsLanguage) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = settings.appLanguage == AppLanguage.ARABIC,
                            onClick = { onAppLanguageChange(AppLanguage.ARABIC) },
                            label = { Text(strings.languageArabic) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("language_arabic")
                        )
                        FilterChip(
                            selected = settings.appLanguage == AppLanguage.ENGLISH,
                            onClick = { onAppLanguageChange(AppLanguage.ENGLISH) },
                            label = { Text(strings.languageEnglish) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("language_english")
                        )
                    }
                }

                // Theme Appearance Mode
                SettingsSectionCard(title = strings.settingsThemeMode) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(strings.themeModeTitle(mode)) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("theme_mode_${mode.name}")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}
