package com.example.umawidget

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.google.firebase.database.FirebaseDatabase

// Both together must stay under the 10s limit of a broadcast receiver
private const val SYNC_TIMEOUT_MS = 5000L
internal const val IMAGE_TIMEOUT_MS = 4000L
private const val RETRY_DELAY_MS = 200L

internal class WidgetData(
    val tpBase: Int?,
    val lastUpdateTp: Long,
    val rpBase: Int?,
    val lastUpdateRp: Long,
    val karatsTotal: String?,
    val bgUrl: String?
)

// Always calls onResult once, with a short error message if the sync failed
internal fun fetchWidgetData(context: Context, userId: String, onResult: (WidgetData, String?) -> Unit) {
    val sharedPref = context.getSharedPreferences("UmaWidgetPrefs", Context.MODE_PRIVATE)
    val lastData = loadLastData(sharedPref, userId)

    if (!isOnline(context)) {
        checkRecharge(context)
        onResult(lastData, "Offline")
        return
    }

    val handler = Handler(Looper.getMainLooper())
    var isDone = false

    fun finishSync(data: WidgetData, errorMsg: String?) {
        if (isDone) return
        isDone = true
        handler.removeCallbacksAndMessages(null)
        checkRecharge(context)
        onResult(data, errorMsg)
    }

    handler.postDelayed({ finishSync(lastData, "No response") }, SYNC_TIMEOUT_MS)

    val databaseUrl = "https://uma-widget-default-rtdb.europe-west1.firebasedatabase.app/"
    val dbRef = FirebaseDatabase.getInstance(databaseUrl).getReference("users").child(userId)

    fun readAccount() {
        dbRef.get().addOnSuccessListener { snapshot ->
            if (isDone) return@addOnSuccessListener

            if (snapshot.exists()) {
                val tpBase = snapshot.child("tp").value?.toString()?.toIntOrNull()
                val rpBase = snapshot.child("rp").value?.toString()?.toIntOrNull()
                val karatsTotal = snapshot.child("karats").value?.toString()
                val lastUpdateTp = snapshot.child("last_update_tp").value?.toString()?.toLongOrNull()
                val lastUpdateRp = snapshot.child("last_update_rp").value?.toString()?.toLongOrNull()
                val currentTimeSeconds = System.currentTimeMillis() / 1000

                // Replace missing values with the last known ones
                val data = WidgetData(
                    tpBase ?: lastData.tpBase,
                    if (tpBase != null) lastUpdateTp ?: currentTimeSeconds else lastData.lastUpdateTp,
                    rpBase ?: lastData.rpBase,
                    if (rpBase != null) lastUpdateRp ?: currentTimeSeconds else lastData.lastUpdateRp,
                    karatsTotal ?: lastData.karatsTotal,
                    snapshot.child("bg_url").value?.toString()
                )
                saveLastData(sharedPref, userId, data)

                val isMissing = tpBase == null || rpBase == null || karatsTotal == null || lastUpdateTp == null || lastUpdateRp == null
                finishSync(data, if (isMissing) "Missing data" else null)
            } else {
                finishSync(lastData, "No account")
            }
        }.addOnFailureListener { e ->
            // Firebase gives up after 3s with "Client is offline", so retry until the timeout
            val isUnreachable = e.message?.contains("offline", ignoreCase = true) == true
            if (isUnreachable) {
                if (!isDone) handler.postDelayed({ readAccount() }, RETRY_DELAY_MS)
            } else {
                finishSync(lastData, "Sync error")
            }
        }
    }

    readAccount()
}

private fun isOnline(context: Context): Boolean {
    val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
    return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

internal fun loadLastData(sharedPref: SharedPreferences, userId: String): WidgetData {
    val currentTimeSeconds = System.currentTimeMillis() / 1000

    // Never show the values of another account
    if (sharedPref.getString("last_user_id", "") != userId) {
        return WidgetData(null, currentTimeSeconds, null, currentTimeSeconds, null, sharedPref.getString("bg_url", ""))
    }

    return WidgetData(
        sharedPref.getString("last_tp", null)?.toIntOrNull(),
        sharedPref.getLong("last_update_tp", currentTimeSeconds),
        sharedPref.getString("last_rp", null)?.toIntOrNull(),
        sharedPref.getLong("last_update_rp", currentTimeSeconds),
        sharedPref.getString("last_karats", null),
        sharedPref.getString("last_bg_url", "")
    )
}

private fun saveLastData(sharedPref: SharedPreferences, userId: String, data: WidgetData) {
    val editor = sharedPref.edit()
    if (sharedPref.getString("last_user_id", "") != userId) {
        editor.remove("notified_tp")
        editor.remove("notified_rp")
    }
    editor.putString("last_user_id", userId)
    editor.putString("last_tp", data.tpBase?.toString())
    editor.putLong("last_update_tp", data.lastUpdateTp)
    editor.putString("last_rp", data.rpBase?.toString())
    editor.putLong("last_update_rp", data.lastUpdateRp)
    editor.putString("last_karats", data.karatsTotal)
    editor.putString("last_bg_url", data.bgUrl)
    editor.apply()
}
