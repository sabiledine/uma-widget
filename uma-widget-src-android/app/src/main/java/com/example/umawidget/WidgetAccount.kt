package com.example.umawidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences

// Widget id 0 (INVALID_APPWIDGET_ID) means the main account

internal fun getMainPrefs(context: Context): SharedPreferences {
    return context.getSharedPreferences("UmaWidgetPrefs", Context.MODE_PRIVATE)
}

internal fun getOwnPrefs(context: Context, appWidgetId: Int): SharedPreferences {
    return context.getSharedPreferences("UmaWidgetPrefs_$appWidgetId", Context.MODE_PRIVATE)
}

internal fun hasOwnAccount(context: Context, appWidgetId: Int): Boolean {
    return appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && getOwnPrefs(context, appWidgetId).contains("pseudo")
}

// A widget without its own account uses the main one
internal fun getWidgetPrefs(context: Context, appWidgetId: Int): SharedPreferences {
    return if (hasOwnAccount(context, appWidgetId)) getOwnPrefs(context, appWidgetId) else getMainPrefs(context)
}

internal fun deleteOwnPrefs(context: Context, appWidgetId: Int) {
    context.deleteSharedPreferences("UmaWidgetPrefs_$appWidgetId")
}

internal fun getAllWidgetIds(context: Context): List<Int> {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, UmaAppWidget::class.java))
    val idsSmall = appWidgetManager.getAppWidgetIds(ComponentName(context, UmaAppWidgetSmall::class.java))
    return ids.toList() + idsSmall.toList()
}

// Open the settings of the account used by this widget
internal fun getSettingsIntent(context: Context, appWidgetId: Int): Intent {
    return Intent(context, MainActivity::class.java).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
}
