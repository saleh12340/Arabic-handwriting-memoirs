package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.PaperStyle
import com.example.model.ThemeMode
import com.example.model.WritingDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "inklift_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_LIFT_DELAY = floatPreferencesKey("auto_lift_delay_sec")
        val DEFAULT_DIRECTION = stringPreferencesKey("default_direction")
        val PAPER_STYLE = stringPreferencesKey("paper_style")
        val WORD_SPACING = floatPreferencesKey("word_spacing_dp")
        val LIFTED_WORD_SCALE = floatPreferencesKey("lifted_word_scale")
        val LINE_HEIGHT_SCALE = floatPreferencesKey("line_height_scale")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            autoLiftDelaySec = (prefs[Keys.AUTO_LIFT_DELAY] ?: 1.2f).coerceIn(0.5f, 3.0f),
            defaultDirection = prefs[Keys.DEFAULT_DIRECTION]
                ?.let { runCatching { WritingDirection.valueOf(it) }.getOrNull() }
                ?: WritingDirection.RTL,
            paperStyle = prefs[Keys.PAPER_STYLE]
                ?.let { runCatching { PaperStyle.valueOf(it) }.getOrNull() }
                ?: PaperStyle.NARROW_RULED,
            wordSpacingDp = (prefs[Keys.WORD_SPACING] ?: 9f).coerceIn(4f, 28f),
            liftedWordScale = (prefs[Keys.LIFTED_WORD_SCALE] ?: 0.78f).coerceIn(0.55f, 1.4f),
            lineHeightScale = (prefs[Keys.LINE_HEIGHT_SCALE] ?: 0.85f).coerceIn(0.65f, 1.35f),
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            appLanguage = prefs[Keys.APP_LANGUAGE]
                ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                ?: AppLanguage.ARABIC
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

    suspend fun setWordSpacing(spacingDp: Float) {
        context.settingsDataStore.edit { it[Keys.WORD_SPACING] = spacingDp.coerceIn(4f, 28f) }
    }

    suspend fun setLiftedWordScale(scale: Float) {
        context.settingsDataStore.edit { it[Keys.LIFTED_WORD_SCALE] = scale.coerceIn(0.55f, 1.4f) }
    }

    suspend fun setLineHeightScale(scale: Float) {
        context.settingsDataStore.edit { it[Keys.LINE_HEIGHT_SCALE] = scale.coerceIn(0.65f, 1.35f) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }
}
