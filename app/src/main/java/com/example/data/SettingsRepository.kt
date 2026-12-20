package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.PaperRuleColor
import com.example.model.PaperStyle
import com.example.model.ThemeMode
import com.example.model.ThermalConnectionType
import com.example.model.ThermalPrinterSettings
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "inklift_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_LIFT_DELAY = floatPreferencesKey("auto_lift_delay_sec")
        val DEFAULT_DIRECTION = stringPreferencesKey("default_direction")
        val PAPER_STYLE = stringPreferencesKey("paper_style")
        val PAPER_RULE_COLOR = stringPreferencesKey("paper_rule_color")
        val PAPER_WIDTH_SCALE = floatPreferencesKey("paper_width_scale")
        val WORD_SPACING = floatPreferencesKey("word_spacing_dp")
        val LIFTED_WORD_SCALE = floatPreferencesKey("lifted_word_scale")
        val LINE_HEIGHT_SCALE = floatPreferencesKey("line_height_scale")
        val PAD_HEIGHT_FRACTION = floatPreferencesKey("pad_height_fraction")
        val LINE_TOUCH_BAND_SCALE = floatPreferencesKey("line_touch_band_scale")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")

        // Persistent thermal printer & print configuration keys
        val THERMAL_PRINTER_NAME = stringPreferencesKey("thermal_printer_name")
        val THERMAL_PRINTER_ADDRESS = stringPreferencesKey("thermal_printer_address")
        val THERMAL_CONNECTION_TYPE = stringPreferencesKey("thermal_connection_type")
        val THERMAL_PAPER_WIDTH_MM = intPreferencesKey("thermal_paper_width_mm")
        val THERMAL_DENSITY = intPreferencesKey("thermal_density")
        val THERMAL_SPEED = intPreferencesKey("thermal_speed")
        val THERMAL_TEXT_SCALE = floatPreferencesKey("thermal_text_scale")
        val THERMAL_LINE_SPACING_SCALE = floatPreferencesKey("thermal_line_spacing_scale")
        val THERMAL_MARGIN_DOTS = intPreferencesKey("thermal_margin_dots")
        val THERMAL_FEED_DOTS = intPreferencesKey("thermal_feed_dots")
        val THERMAL_ECONOMIC_MODE = booleanPreferencesKey("thermal_economic_mode")
        val THERMAL_SHOW_GUIDELINES = booleanPreferencesKey("thermal_show_guidelines")
        val THERMAL_BLACK_ONLY = booleanPreferencesKey("thermal_black_only")
        val THERMAL_MINIMAL_TEAR = booleanPreferencesKey("thermal_minimal_tear")
        val THERMAL_ARABIC_RASTER = booleanPreferencesKey("thermal_arabic_raster")
        val THERMAL_DIRECTION_HINT = stringPreferencesKey("thermal_direction_hint")
        val THERMAL_LAST_SUCCESS_SUMMARY = stringPreferencesKey("thermal_last_success_summary")
    }

    private val safePrefsFlow: Flow<Preferences> = context.settingsDataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val settingsFlow: Flow<AppSettings> = safePrefsFlow.map { prefs ->
        AppSettings(
            autoLiftDelaySec = (prefs[Keys.AUTO_LIFT_DELAY] ?: 1.2f).coerceIn(0.5f, 3.0f),
            defaultDirection = prefs[Keys.DEFAULT_DIRECTION]
                ?.let { runCatching { WritingDirection.valueOf(it) }.getOrNull() }
                ?: WritingDirection.RTL,
            paperStyle = prefs[Keys.PAPER_STYLE]
                ?.let { runCatching { PaperStyle.valueOf(it) }.getOrNull() }
                ?: PaperStyle.NARROW_RULED,
            paperRuleColor = prefs[Keys.PAPER_RULE_COLOR]
                ?.let { runCatching { PaperRuleColor.valueOf(it) }.getOrNull() }
                ?: PaperRuleColor.CLASSIC_BLUE,
            paperWidthScale = (prefs[Keys.PAPER_WIDTH_SCALE] ?: 0.84f).coerceIn(0.68f, 0.96f),
            wordSpacingDp = (prefs[Keys.WORD_SPACING] ?: 8f).coerceIn(4f, 28f),
            liftedWordScale = (prefs[Keys.LIFTED_WORD_SCALE] ?: 0.68f).coerceIn(0.55f, 1.4f),
            lineHeightScale = (prefs[Keys.LINE_HEIGHT_SCALE] ?: 0.84f).coerceIn(0.65f, 1.35f),
            padHeightFraction = (prefs[Keys.PAD_HEIGHT_FRACTION] ?: 0.29f).coerceIn(0.24f, 0.38f),
            lineTouchBandScale = (prefs[Keys.LINE_TOUCH_BAND_SCALE] ?: 1.0f).coerceIn(0.75f, 1.0f),
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            appLanguage = prefs[Keys.APP_LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ARABIC,
            virtualPen = PenSettingsManager.read(prefs)
        )
    }

    val thermalSettingsFlow: Flow<ThermalPrinterSettings> = safePrefsFlow.map { prefs ->
        ThermalPrinterSettings(
            savedPrinterName = prefs[Keys.THERMAL_PRINTER_NAME].orEmpty(),
            savedPrinterAddress = prefs[Keys.THERMAL_PRINTER_ADDRESS].orEmpty(),
            connectionType = prefs[Keys.THERMAL_CONNECTION_TYPE]
                ?: ThermalConnectionType.BLUETOOTH_SPP.name,
            paperWidthMm = if (prefs[Keys.THERMAL_PAPER_WIDTH_MM] == 80) 80 else 58,
            printDensity = (prefs[Keys.THERMAL_DENSITY] ?: 3).coerceIn(1, 5),
            printSpeed = (prefs[Keys.THERMAL_SPEED] ?: 2).coerceIn(1, 3),
            textScale = (prefs[Keys.THERMAL_TEXT_SCALE] ?: 0.86f).coerceIn(0.60f, 1.25f),
            lineSpacingScale = (prefs[Keys.THERMAL_LINE_SPACING_SCALE] ?: 0.82f).coerceIn(0.65f, 1.25f),
            horizontalMarginDots = (prefs[Keys.THERMAL_MARGIN_DOTS] ?: 8).coerceIn(0, 32),
            feedDotsAfterPrint = (prefs[Keys.THERMAL_FEED_DOTS] ?: 0).coerceIn(0, 80),
            economicMode = prefs[Keys.THERMAL_ECONOMIC_MODE] ?: true,
            showGuidelines = prefs[Keys.THERMAL_SHOW_GUIDELINES] ?: false,
            monochromeBlackOnly = prefs[Keys.THERMAL_BLACK_ONLY] ?: true,
            minimalTearFeed = prefs[Keys.THERMAL_MINIMAL_TEAR] ?: false,
            arabicRasterMode = prefs[Keys.THERMAL_ARABIC_RASTER] ?: true,
            directionHint = prefs[Keys.THERMAL_DIRECTION_HINT]
                ?.let { runCatching { WritingDirection.valueOf(it) }.getOrNull() }
                ?: WritingDirection.RTL,
            lastSuccessfulSummary = prefs[Keys.THERMAL_LAST_SUCCESS_SUMMARY].orEmpty()
        )
    }

    suspend fun setAutoLiftDelay(delaySec: Float) {
        context.settingsDataStore.edit { it[Keys.AUTO_LIFT_DELAY] = delaySec.coerceIn(0.5f, 3.0f) }
    }

    suspend fun setDefaultDirection(direction: WritingDirection) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_DIRECTION] = direction.name }
    }

    suspend fun setPaperStyle(style: PaperStyle) {
        context.settingsDataStore.edit { it[Keys.PAPER_STYLE] = style.name }
    }

    suspend fun setPaperRuleColor(ruleColor: PaperRuleColor) {
        context.settingsDataStore.edit { it[Keys.PAPER_RULE_COLOR] = ruleColor.name }
    }

    suspend fun setPaperWidthScale(scale: Float) {
        context.settingsDataStore.edit { it[Keys.PAPER_WIDTH_SCALE] = scale.coerceIn(0.68f, 0.96f) }
    }

    suspend fun setWordSpacing(spacingDp: Float) {
        context.settingsDataStore.edit { it[Keys.WORD_SPACING] = spacingDp.coerceIn(4f, 28f) }
    }

    suspend fun setLiftedWordScale(scale: Float) {
        context.settingsDataStore.edit { it[Keys.LIFTED_WORD_SCALE] = scale.coerceIn(0.55f, 1.4f) }
    }

    suspend fun setLineHeightScale(scale: Float) {
        context.settingsDataStore.edit { it[Keys.LINE_HEIGHT_SCALE] = scale.coerceIn(0.65f, 1.35f) }
    }

    suspend fun setPadHeightFraction(fraction: Float) {
        context.settingsDataStore.edit { it[Keys.PAD_HEIGHT_FRACTION] = fraction.coerceIn(0.24f, 0.38f) }
    }

    suspend fun setLineTouchBandScale(scale: Float) {
        context.settingsDataStore.edit { it[Keys.LINE_TOUCH_BAND_SCALE] = scale.coerceIn(0.75f, 1.0f) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun saveVirtualPenSettings(penSettings: VirtualPenSettings) {
        context.settingsDataStore.edit { PenSettingsManager.write(it, penSettings) }
    }

    suspend fun saveThermalPrinter(
        name: String,
        address: String,
        connectionType: String = ThermalConnectionType.BLUETOOTH_SPP.name
    ) {
        context.settingsDataStore.edit {
            it[Keys.THERMAL_PRINTER_NAME] = name.trim()
            it[Keys.THERMAL_PRINTER_ADDRESS] = address.trim()
            it[Keys.THERMAL_CONNECTION_TYPE] = connectionType
        }
    }

    suspend fun saveThermalSettings(settings: ThermalPrinterSettings) {
        context.settingsDataStore.edit {
            if (settings.savedPrinterAddress.isNotBlank()) {
                it[Keys.THERMAL_PRINTER_NAME] = settings.savedPrinterName.trim()
                it[Keys.THERMAL_PRINTER_ADDRESS] = settings.savedPrinterAddress.trim()
                it[Keys.THERMAL_CONNECTION_TYPE] = settings.connectionType
            }
            it[Keys.THERMAL_PAPER_WIDTH_MM] = if (settings.paperWidthMm == 80) 80 else 58
            it[Keys.THERMAL_DENSITY] = settings.printDensity.coerceIn(1, 5)
            it[Keys.THERMAL_SPEED] = settings.printSpeed.coerceIn(1, 3)
            it[Keys.THERMAL_TEXT_SCALE] = settings.textScale.coerceIn(0.60f, 1.25f)
            it[Keys.THERMAL_LINE_SPACING_SCALE] = settings.lineSpacingScale.coerceIn(0.65f, 1.25f)
            it[Keys.THERMAL_MARGIN_DOTS] = settings.horizontalMarginDots.coerceIn(0, 32)
            it[Keys.THERMAL_FEED_DOTS] = settings.feedDotsAfterPrint.coerceIn(0, 80)
            it[Keys.THERMAL_ECONOMIC_MODE] = settings.economicMode
            it[Keys.THERMAL_SHOW_GUIDELINES] = settings.showGuidelines
            it[Keys.THERMAL_BLACK_ONLY] = settings.monochromeBlackOnly
            it[Keys.THERMAL_MINIMAL_TEAR] = settings.minimalTearFeed
            it[Keys.THERMAL_ARABIC_RASTER] = true
            it[Keys.THERMAL_DIRECTION_HINT] = settings.directionHint.name
            if (settings.lastSuccessfulSummary.isNotBlank()) {
                it[Keys.THERMAL_LAST_SUCCESS_SUMMARY] = settings.lastSuccessfulSummary
            }
        }
    }

    suspend fun recordLastSuccessfulPrint(summary: String) {
        context.settingsDataStore.edit {
            it[Keys.THERMAL_LAST_SUCCESS_SUMMARY] = summary
        }
    }
}
