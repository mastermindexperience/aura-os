package com.auraos.customizer

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class DockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val cfg = WidgetPrefs.load(context)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, WidgetRenderer.buildDockViews(context, cfg))
        }
    }
}
