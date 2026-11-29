package com.auraos.customizer

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context

class SmartStackWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val cfg = WidgetPrefs.load(context)
        val tel = TelemetryHelper.collect(context, includeRootCheck = false)
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, WidgetRenderer.buildStackViews(context, cfg, tel))
        }
    }
}
