package com.cardscan.app.data.prefs

import android.content.Context

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var themeMode: AppThemeMode
        get() = runCatching {
            AppThemeMode.valueOf(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name) ?: AppThemeMode.SYSTEM.name)
        }.getOrDefault(AppThemeMode.SYSTEM)
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.name).apply()
        }

    var highContrastReticle: Boolean
        get() = prefs.getBoolean(KEY_HIGH_CONTRAST_RETICLE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_HIGH_CONTRAST_RETICLE, value).apply()
        }

    var continuousMode: Boolean
        get() = prefs.getBoolean(KEY_CONTINUOUS_MODE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CONTINUOUS_MODE, value).apply()
        }

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()
        }

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_HAPTICS_ENABLED, value).apply()
        }

    var autoTorch: Boolean
        get() = prefs.getBoolean(KEY_AUTO_TORCH, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_TORCH, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "cardscan_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_HIGH_CONTRAST_RETICLE = "high_contrast_reticle"
        private const val KEY_CONTINUOUS_MODE = "continuous_mode"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_HAPTICS_ENABLED = "haptics_enabled"
        private const val KEY_AUTO_TORCH = "auto_torch"
    }
}
