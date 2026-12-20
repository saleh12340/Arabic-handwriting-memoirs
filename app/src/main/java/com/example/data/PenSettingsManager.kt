package com.example.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.model.InkColor
import com.example.model.StabilizationLevel
import com.example.model.StrokeThickness
import com.example.model.VirtualPenSettings

/**
 * Dedicated preferences encoder/decoder for Smart Virtual Mediator Pen settings.
 * Stored inside the existing DataStore so Room database schema & saved notebooks stay untouched.
 */
object PenSettingsManager {

    private object Keys {
        val ENABLED = booleanPreferencesKey("vpen_enabled")
        val SHOW_VISUAL = booleanPreferencesKey("vpen_show_visual")
        val SIZE_SCALE = floatPreferencesKey("vpen_size_scale")
        val OFFSET_X_DP = floatPreferencesKey("vpen_offset_x_dp")
        val OFFSET_Y_DP = floatPreferencesKey("vpen_offset_y_dp")
        val STABILIZATION_LEVEL = stringPreferencesKey("vpen_stabilization_level")
        val RESPONSIVENESS = floatPreferencesKey("vpen_responsiveness")
        val TOUCH_SENSITIVITY = floatPreferencesKey("vpen_touch_sensitivity")
        val DEFAULT_INK_COLOR = stringPreferencesKey("vpen_default_ink_color")
        val DEFAULT_THICKNESS = stringPreferencesKey("vpen_default_thickness")
    }

    fun read(prefs: Preferences): VirtualPenSettings = VirtualPenSettings(
        enabled = prefs[Keys.ENABLED] ?: true,
        showPenVisual = prefs[Keys.SHOW_VISUAL] ?: true,
        penSizeScale = prefs[Keys.SIZE_SCALE] ?: 1.0f,
        offsetXdp = prefs[Keys.OFFSET_X_DP] ?: 0f,
        offsetYdp = prefs[Keys.OFFSET_Y_DP] ?: 26f,
        stabilizationLevel = StabilizationLevel.fromName(prefs[Keys.STABILIZATION_LEVEL]),
        responsiveness = prefs[Keys.RESPONSIVENESS] ?: 0.72f,
        touchSensitivity = prefs[Keys.TOUCH_SENSITIVITY] ?: 0.68f,
        defaultInkColorName = InkColor.fromName(prefs[Keys.DEFAULT_INK_COLOR] ?: InkColor.BLACK.name).name,
        defaultThicknessName = StrokeThickness.fromName(prefs[Keys.DEFAULT_THICKNESS] ?: StrokeThickness.MEDIUM.name).name
    ).clamped()

    fun write(prefs: MutablePreferences, settings: VirtualPenSettings) {
        val safe = settings.clamped()
        prefs[Keys.ENABLED] = safe.enabled
        prefs[Keys.SHOW_VISUAL] = safe.showPenVisual
        prefs[Keys.SIZE_SCALE] = safe.penSizeScale
        prefs[Keys.OFFSET_X_DP] = safe.offsetXdp
        prefs[Keys.OFFSET_Y_DP] = safe.offsetYdp
        prefs[Keys.STABILIZATION_LEVEL] = safe.stabilizationLevel.name
        prefs[Keys.RESPONSIVENESS] = safe.responsiveness
        prefs[Keys.TOUCH_SENSITIVITY] = safe.touchSensitivity
        prefs[Keys.DEFAULT_INK_COLOR] = safe.defaultInkColorName
        prefs[Keys.DEFAULT_THICKNESS] = safe.defaultThicknessName
    }
}
