package com.ctools.itsnomy.settings

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AccentPreset(val label: String, val lightPrimary: Color, val darkPrimary: Color) {
    BLUE("Ocean Blue", Color(0xFF2563EB), Color(0xFF60A5FA)),
    TEAL("Emerald Teal", Color(0xFF0D9488), Color(0xFF2DD4BF)),
    PURPLE("Royal Purple", Color(0xFF7C3AED), Color(0xFFA78BFA)),
    GREEN("Forest Green", Color(0xFF059669), Color(0xFF34D399)),
    ORANGE("Amber Orange", Color(0xFFEA580C), Color(0xFFFB923C))
}

data class AppThemeConfig(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentPreset = AccentPreset.BLUE
)

object AppSettingsStore {
    private const val PREFS_NAME = "c_tools_app_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ACCENT = "accent_preset"

    private const val CALC_PREFS = "c_tools_calc_prefs"
    private const val KEY_CALC_HISTORY = "calc_history_json"

    fun loadThemeConfig(context: Context): AppThemeConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeName = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        val accentName = prefs.getString(KEY_ACCENT, AccentPreset.BLUE.name) ?: AccentPreset.BLUE.name
        val mode = ThemeMode.values().firstOrNull { it.name == modeName } ?: ThemeMode.SYSTEM
        val accent = AccentPreset.values().firstOrNull { it.name == accentName } ?: AccentPreset.BLUE
        return AppThemeConfig(mode, accent)
    }

    fun saveThemeConfig(context: Context, config: AppThemeConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, config.themeMode.name)
            .putString(KEY_ACCENT, config.accent.name)
            .apply()
    }

    fun loadCalcHistory(context: Context): List<Pair<String, String>> {
        val raw = context.getSharedPreferences(CALC_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CALC_HISTORY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                obj.optString("expr", "") to obj.optString("res", "")
            }.filter { it.first.isNotEmpty() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCalcHistory(context: Context, items: List<Pair<String, String>>) {
        val arr = JSONArray()
        items.forEach { (expr, res) ->
            arr.put(JSONObject().apply {
                put("expr", expr)
                put("res", res)
            })
        }
        context.getSharedPreferences(CALC_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CALC_HISTORY, arr.toString())
            .apply()
    }
}
