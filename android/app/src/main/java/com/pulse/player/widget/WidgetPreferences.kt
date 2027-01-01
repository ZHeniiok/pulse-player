package com.pulse.player.widget

import android.content.Context

object WidgetPreferences {
    private const val PREFS_NAME = "pulse_widget_prefs"
    private const val KEY_THEME_PREFIX = "widget_theme_"
    private const val KEY_COVER_PREFIX = "widget_cover_"

    fun load(context: Context, appWidgetId: Int): WidgetConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val theme = WidgetTheme.fromStorage(prefs.getString("$KEY_THEME_PREFIX$appWidgetId", null))
        val showCover = prefs.getBoolean("$KEY_COVER_PREFIX$appWidgetId", true)
        return WidgetConfig(theme = theme, showCover = showCover)
    }

    fun save(context: Context, appWidgetId: Int, config: WidgetConfig) {
        if (!WidgetLogic.isValidWidgetId(appWidgetId)) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("$KEY_THEME_PREFIX$appWidgetId", config.theme.storageKey)
            .putBoolean("$KEY_COVER_PREFIX$appWidgetId", config.showCover)
            .apply()
    }

    fun delete(context: Context, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (id in appWidgetIds) {
            editor.remove("$KEY_THEME_PREFIX$id")
            editor.remove("$KEY_COVER_PREFIX$id")
        }
        editor.apply()
    }
}
