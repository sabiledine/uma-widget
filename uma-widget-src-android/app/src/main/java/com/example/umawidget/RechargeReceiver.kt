package com.example.umawidget

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

private const val CHANNEL_ID = "recharge"
private const val TP_NOTIFICATION_ID = 1
private const val RP_NOTIFICATION_ID = 2

class RechargeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        checkRecharge(context)
    }
}

// Notify what is recharged, then set an alarm for the next one
internal fun checkRecharge(context: Context) {
    val sharedPref = context.getSharedPreferences("UmaWidgetPrefs", Context.MODE_PRIVATE)
    val userId = "${sharedPref.getString("pseudo", "")}-${sharedPref.getString("pin", "")}"
    val data = loadLastData(sharedPref, userId)
    val tpThreshold = sharedPref.getInt("tp_threshold", 100)

    val tpTime = data.tpBase?.let { data.lastUpdateTp + (tpThreshold - it) * 600L }
    val rpTime = data.rpBase?.let { data.lastUpdateRp + (5 - it) * 7200L }

    val tpText = if (tpThreshold >= 100) "TP is full (100/100)" else "TP reached $tpThreshold/100"
    val nextTp = checkOneRecharge(context, sharedPref, "tp", tpTime, TP_NOTIFICATION_ID, tpText)
    val nextRp = checkOneRecharge(context, sharedPref, "rp", rpTime, RP_NOTIFICATION_ID, "RP is full (5/5)")

    scheduleRecharge(context, listOfNotNull(nextTp, nextRp).minOrNull())
}

// Returns when to check again, or null if there is nothing to wait for
private fun checkOneRecharge(context: Context, sharedPref: SharedPreferences, key: String, rechargeTime: Long?, notificationId: Int, text: String): Long? {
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
        showNotification(context, notificationId, text)
        sharedPref.edit().putBoolean("notified_$key", true).apply()
    }
    return null
}

private fun showNotification(context: Context, notificationId: Int, text: String) {
    val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
        .setName("TP and RP recharge")
        .build()
    NotificationManagerCompat.from(context).createNotificationChannel(channel)

    val intent = Intent(context, MainActivity::class.java)
    val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("UmaWidget")
        .setContentText(text)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()

    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    notificationManager.notify(notificationId, notification)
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
