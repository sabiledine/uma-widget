package com.example.umawidget

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

private const val CHANNEL_ID = "recharge"

class RechargeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        checkRecharge(context)
    }
}

// Notify what is recharged, then set an alarm for the next one
internal fun checkRecharge(context: Context) {
    // Widgets on the main account are checked only once
    val accountIds = getAllWidgetIds(context).map {
        if (hasOwnAccount(context, it)) it else AppWidgetManager.INVALID_APPWIDGET_ID
    }.distinct()

    scheduleRecharge(context, accountIds.mapNotNull { checkAccount(context, it) }.minOrNull())
}

private fun checkAccount(context: Context, appWidgetId: Int): Long? {
    val sharedPref = getWidgetPrefs(context, appWidgetId)
    val userId = "${sharedPref.getString("pseudo", "")}-${sharedPref.getString("pin", "")}"
    val data = loadLastData(sharedPref, userId)
    val tpThreshold = sharedPref.getInt("tp_threshold", 100)

    val tpTime = data.tpBase?.let { data.lastUpdateTp + (tpThreshold - it) * 600L }
    val rpTime = data.rpBase?.let { data.lastUpdateRp + (5 - it) * 7200L }

    val tpText = if (tpThreshold >= 100) "TP is full (100/100)" else "TP reached $tpThreshold/100"
    val nextTp = checkOneRecharge(context, appWidgetId, "tp", tpTime, tpText)
    val nextRp = checkOneRecharge(context, appWidgetId, "rp", rpTime, "RP is full (5/5)")

    return listOfNotNull(nextTp, nextRp).minOrNull()
}

// Returns when to check again, or null if there is nothing to wait for
private fun checkOneRecharge(context: Context, appWidgetId: Int, key: String, rechargeTime: Long?, text: String): Long? {
    val sharedPref = getWidgetPrefs(context, appWidgetId)
    val isEnabled = sharedPref.getBoolean("notify_$key", false)

    if (!isEnabled || rechargeTime == null) {
        sharedPref.edit().remove("notified_$key").apply()
        return null
    }

    if (rechargeTime > System.currentTimeMillis() / 1000) {
        sharedPref.edit().remove("notified_$key").apply()
        return rechargeTime
    }

    // Only one notification per recharge
    if (!sharedPref.getBoolean("notified_$key", false)) {
        val pseudo = sharedPref.getString("pseudo", "") ?: ""
        showNotification(context, appWidgetId, key, pseudo, text)
        sharedPref.edit().putBoolean("notified_$key", true).apply()
    }
    return null
}

private fun showNotification(context: Context, appWidgetId: Int, key: String, pseudo: String, text: String) {
    val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
        .setName("TP and RP recharge")
        .build()
    NotificationManagerCompat.from(context).createNotificationChannel(channel)

    val intent = getSettingsIntent(context, appWidgetId)
    val pendingIntent = PendingIntent.getActivity(context, appWidgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("UmaWidget - $pseudo")
        .setContentText(text)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notificationManager.notify(key, appWidgetId, notification)
}

private fun scheduleRecharge(context: Context, timeSeconds: Long?) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val intent = Intent(context, RechargeReceiver::class.java)
    val pendingIntent = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    if (timeSeconds == null) {
        alarmManager.cancel(pendingIntent)
    } else {
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeSeconds * 1000, pendingIntent)
    }
}
