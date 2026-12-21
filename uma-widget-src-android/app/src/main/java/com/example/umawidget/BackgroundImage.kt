package com.example.umawidget

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import com.bumptech.glide.Glide
import java.io.File

// Image picked from the gallery, waiting for the save button
internal fun getPickedImage(context: Context): File {
    return File(context.cacheDir, "picked_image.jpg")
}

// Saved gallery image, or null if this account uses the URL
internal fun getSavedImage(context: Context, sharedPref: SharedPreferences): File? {
    val fileName = sharedPref.getString("bg_image", "") ?: ""
    if (fileName.isEmpty()) return null
    return File(context.filesDir, fileName).takeIf { it.exists() }
}

// Must run outside the main thread
internal fun copyPickedImage(context: Context, uri: Uri) {
    val bitmap = Glide.with(context.applicationContext)
        .asBitmap()
        .load(uri)
        .override(1600, 1600)
        .centerInside()
        .submit()
        .get()

    getPickedImage(context).outputStream().use { output ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
    }
}

// A new name each time, so the old image is never read from a cache
internal fun savePickedImage(context: Context): String {
    val fileName = "bg_image_${System.currentTimeMillis()}.jpg"
    getPickedImage(context).copyTo(File(context.filesDir, fileName), true)
    return fileName
}

// Delete the images that are no longer used
internal fun cleanImages(context: Context) {
    val allPrefs = getAllWidgetIds(context).map { getWidgetPrefs(context, it) } + getMainPrefs(context)
    val usedImages = allPrefs.map { it.getString("bg_image", "") }

    context.filesDir.listFiles()?.forEach { file ->
        if (file.name.startsWith("bg_image_") && file.name !in usedImages) file.delete()
    }
}
