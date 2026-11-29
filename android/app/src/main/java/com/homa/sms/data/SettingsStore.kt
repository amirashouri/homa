package com.homa.sms.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** App appearance preferences (7.6.1). */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class ListDensity { COMPACT, COMFORTABLE }

/** `SYSTEM` follows the device locale, the others force a reading direction. */
enum class LayoutMode { SYSTEM, RTL, LTR }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Multiplier applied on top of the system font scale. */
    val fontScale: Float = 1f,
    val listDensity: ListDensity = ListDensity.COMFORTABLE,
    val layoutMode: LayoutMode = LayoutMode.SYSTEM,
    /** Android 12+ only: derive the palette from the wallpaper instead of the
     *  Homa turquoise. Off by default so the brand stays recognisable. */
    val wallpaperColors: Boolean = false,
    /** Messages older than this are pruned locally; 0 keeps everything. */
    val retentionDays: Int = 0,
)

/**
 * Local-only settings in SharedPreferences. Nothing here leaves the device and
 * there is deliberately no backup/cloud sync.
 */
class SettingsStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun setFontScale(scale: Float) =
        update { it.copy(fontScale = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)) }

    fun setListDensity(density: ListDensity) = update { it.copy(listDensity = density) }

    fun setLayoutMode(mode: LayoutMode) = update { it.copy(layoutMode = mode) }

    fun setWallpaperColors(enabled: Boolean) = update { it.copy(wallpaperColors = enabled) }

    fun setRetentionDays(days: Int) =
        update { it.copy(retentionDays = days.coerceAtLeast(0)) }

    fun resetAppearance() = update {
        it.copy(
            themeMode = ThemeMode.SYSTEM,
            fontScale = 1f,
            listDensity = ListDensity.COMFORTABLE,
            layoutMode = LayoutMode.SYSTEM,
            wallpaperColors = false,
        )
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        prefs.edit()
            .putString(KEY_THEME, next.themeMode.name)
            .putFloat(KEY_FONT_SCALE, next.fontScale)
            .putString(KEY_DENSITY, next.listDensity.name)
            .putString(KEY_LAYOUT, next.layoutMode.name)
            .putBoolean(KEY_WALLPAPER_COLORS, next.wallpaperColors)
            .putInt(KEY_RETENTION, next.retentionDays)
            .apply()
        _settings.value = next
    }

    private fun read(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = prefs.getString(KEY_THEME, null)
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: defaults.themeMode,
            fontScale = prefs.getFloat(KEY_FONT_SCALE, defaults.fontScale)
                .coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
            listDensity = prefs.getString(KEY_DENSITY, null)
                ?.let { runCatching { ListDensity.valueOf(it) }.getOrNull() }
                ?: defaults.listDensity,
            layoutMode = prefs.getString(KEY_LAYOUT, null)
                ?.let { runCatching { LayoutMode.valueOf(it) }.getOrNull() }
                ?: defaults.layoutMode,
            wallpaperColors = prefs.getBoolean(KEY_WALLPAPER_COLORS, defaults.wallpaperColors),
            retentionDays = prefs.getInt(KEY_RETENTION, defaults.retentionDays)
                .coerceAtLeast(0),
        )
    }

    companion object {
        private const val PREFS_NAME = "homa_settings"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_DENSITY = "list_density"
        private const val KEY_LAYOUT = "layout_mode"
        private const val KEY_WALLPAPER_COLORS = "wallpaper_colors"
        private const val KEY_RETENTION = "retention_days"

        const val MIN_FONT_SCALE = 0.85f
        const val MAX_FONT_SCALE = 1.30f

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }
    }
}
