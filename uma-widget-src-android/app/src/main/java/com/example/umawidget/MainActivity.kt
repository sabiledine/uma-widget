package com.example.umawidget

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import android.widget.ImageView
import android.widget.RadioGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.bumptech.glide.signature.ObjectKey
import com.google.firebase.database.FirebaseDatabase
import android.graphics.PorterDuff
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.activity.result.PickVisualMediaRequest
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var inputPseudo: EditText
    private lateinit var inputPin: EditText
    private lateinit var inputBgUrl: EditText
    private lateinit var switchAppBg: Switch
    private lateinit var switchTextColor: Switch
    private lateinit var btnSave: Button
    private lateinit var mainScrollView: ScrollView
    private lateinit var radioGroupAlign: RadioGroup
    private lateinit var switchNotifyTp: Switch
    private lateinit var switchNotifyRp: Switch
    private lateinit var inputTpThreshold: EditText
    private lateinit var btnGallery: Button
    private lateinit var switchOwnAccount: Switch

    // Widget that opened the app, 0 when opened from the launcher
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    // Image shown in the app, saved only with the save button
    private var currentImage: File? = null

    private val previewRunnable = Runnable { updatePreview() }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (!isGranted) {
            switchNotifyTp.isChecked = false
            switchNotifyRp.isChecked = false
            Toast.makeText(this, "Allow notifications in Android settings", Toast.LENGTH_LONG).show()
        }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) loadPickedImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        inputPseudo = findViewById(R.id.input_pseudo)
        inputPin = findViewById(R.id.input_pin)
        inputBgUrl = findViewById(R.id.input_bg_url)
        switchAppBg = findViewById(R.id.switch_app_bg)
        switchTextColor = findViewById(R.id.switch_text_color)
        btnSave = findViewById(R.id.btn_save)
        mainScrollView = findViewById(R.id.main_scrollview)
        radioGroupAlign = findViewById(R.id.radio_group_align)
        switchNotifyTp = findViewById(R.id.switch_notify_tp)
        switchNotifyRp = findViewById(R.id.switch_notify_rp)
        inputTpThreshold = findViewById(R.id.input_tp_threshold)
        btnGallery = findViewById(R.id.btn_gallery)
        switchOwnAccount = findViewById(R.id.switch_own_account)

        val openedId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (openedId in getAllWidgetIds(this)) {
            appWidgetId = openedId
            switchOwnAccount.visibility = android.view.View.VISIBLE
            switchOwnAccount.isChecked = hasOwnAccount(this, appWidgetId)
            findViewById<TextView>(R.id.tv_account_hint).visibility = android.view.View.GONE
        }

        val btnReseauSocial = findViewById<ImageView>(R.id.btn_reseau_social)
        btnReseauSocial.setOnClickListener {
            val url = "https://x-event.straw.page"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }
        val containerSupport = findViewById<LinearLayout>(R.id.container_support)
        containerSupport.setOnClickListener {
            val url = "https://x-event.straw.page"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }
        loadSavedData()

        // Keep the picked image when the screen rotates
        val imagePath = savedInstanceState?.getString("current_image")
        if (imagePath != null) {
            showCurrentImage(if (imagePath.isEmpty()) null else File(imagePath))
        }

        // Wait for the end of typing before loading the image
        inputBgUrl.doAfterTextChanged {
            inputBgUrl.removeCallbacks(previewRunnable)
            inputBgUrl.postDelayed(previewRunnable, 600)
        }

        radioGroupAlign.setOnCheckedChangeListener { _, _ ->
            updatePreview()
        }

        switchTextColor.setOnCheckedChangeListener { _, _ ->
            updatePreview()
        }

        btnGallery.setOnClickListener {
            if (currentImage == null) {
                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                showCurrentImage(null)
            }
        }

        switchAppBg.setOnCheckedChangeListener { _, isChecked ->
            applyAppBackground(inputBgUrl.text.toString().trim(), isChecked)
        }

        switchNotifyTp.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) askNotificationPermission()
        }

        switchNotifyRp.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) askNotificationPermission()
        }

        btnSave.setOnClickListener {
            saveData()
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        updatePreview()

        // Set here so a screen rotation doesn't reload the saved account
        switchOwnAccount.setOnCheckedChangeListener { _, isChecked ->
            if (!isChecked || hasOwnAccount(this, appWidgetId)) loadSavedData() else updatePreview()
        }
    }

    private fun getCurrentPrefs(): SharedPreferences {
        return if (switchOwnAccount.isChecked) getOwnPrefs(this, appWidgetId) else getMainPrefs(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("current_image", currentImage?.path ?: "")
    }

    private fun loadPickedImage(uri: Uri) {
        btnGallery.isEnabled = false

        Thread {
            val isLoaded = try {
                copyPickedImage(this, uri)
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }

            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                btnGallery.isEnabled = true
                if (isLoaded) {
                    showCurrentImage(getPickedImage(this))
                } else {
                    Toast.makeText(this, "Can't read this image", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showCurrentImage(image: File?) {
        currentImage = image
        btnGallery.text = if (image == null) "Choose from gallery" else "Remove gallery image"
        applyAppBackground(inputBgUrl.text.toString().trim(), switchAppBg.isChecked)
        updatePreview()
    }

    // Same layout as the big widget, with the settings not saved yet
    private fun updatePreview() {
        if (isDestroyed) return

        val sharedPref = getCurrentPrefs()
        val userId = "${inputPseudo.text.toString().trim()}-${inputPin.text.toString().trim()}"
        val data = loadLastData(sharedPref, userId)
        val currentTimeSeconds = System.currentTimeMillis() / 1000

        val tpRemaining = data.tpBase?.let { data.lastUpdateTp + (100 - it) * 600L - currentTimeSeconds }
        val rpRemaining = data.rpBase?.let { data.lastUpdateRp + (5 - it) * 7200L - currentTimeSeconds }

        setPreviewText(R.id.widget_day, SimpleDateFormat("EEE", Locale.ENGLISH).format(Date()))
        setPreviewText(R.id.widget_date, SimpleDateFormat("MM/dd", Locale.ENGLISH).format(Date()))
        setPreviewText(R.id.tv_sync_status, "Preview")
        setPreviewText(R.id.tv_tp_value, "${getRechargedValue(tpRemaining, 100, 600L)}/100")
        setPreviewText(R.id.tv_rp_value, "${getRechargedValue(rpRemaining, 5, 7200L)}/5")
        setPreviewText(R.id.tv_tp_time, formatRemainingTime(tpRemaining ?: 0L))
        setPreviewText(R.id.tv_rp_time, formatRemainingTime(rpRemaining ?: 0L))
        setPreviewText(R.id.tv_karats_value, data.karatsTotal ?: "--")

        val image = currentImage
        val url = inputBgUrl.text.toString().trim()
        val hasBackground = image != null || url.startsWith("http")
        val textColor = if (hasBackground && switchTextColor.isChecked) Color.BLACK else Color.WHITE

        val textIds = listOf(
            R.id.widget_day, R.id.widget_date, R.id.tv_sync_status, R.id.tv_tp_value, R.id.tv_rp_value,
            R.id.tv_karats_value, R.id.tv_tp_time, R.id.tv_rp_time, R.id.tv_free_karats_label
        )
        for (textId in textIds) {
            findViewById<TextView>(textId).setTextColor(textColor)
        }

        findViewById<android.view.View>(R.id.widget_main_layout).clipToOutline = true
        findViewById<TextView>(R.id.tv_no_bg_message).visibility = if (hasBackground) android.view.View.GONE else android.view.View.VISIBLE
        val previewImageView = findViewById<ImageView>(R.id.widget_background_img)

        if (hasBackground) {
            Glide.with(this)
                .load(image ?: url)
                .signature(ObjectKey(image?.lastModified() ?: 0L))
                .override(800, 400)
                .transform(AlignmentCrop(getAlignment()))
                .into(previewImageView)
        } else {
            Glide.with(this).clear(previewImageView)
        }
    }

    private fun setPreviewText(textId: Int, text: String) {
        findViewById<TextView>(textId).text = text
    }

    private fun getRechargedValue(remainingSeconds: Long?, maxValue: Int, secondsPerUnit: Long): String {
        if (remainingSeconds == null) return "--"
        if (remainingSeconds <= 0) return maxValue.toString()
        val missing = (remainingSeconds + secondsPerUnit - 1) / secondsPerUnit
        return (maxValue - missing).toString()
    }

    private fun getAlignment(): String {
        return when(radioGroupAlign.checkedRadioButtonId) {
            R.id.radio_top -> "TOP"
            R.id.radio_bottom -> "BOTTOM"
            else -> "CENTER"
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun loadSavedData() {
        val sharedPref = getCurrentPrefs()
        inputPseudo.setText(sharedPref.getString("pseudo", ""))
        inputPin.setText(sharedPref.getString("pin", ""))

        val savedUrl = sharedPref.getString("bg_url", "")
        val useAppBg = sharedPref.getBoolean("use_app_bg", false)
        val useBlackText = sharedPref.getBoolean("use_black_text", false)

        val savedAlign = sharedPref.getString("bg_align", "CENTER") ?: "CENTER"
        val radioIdToCheck = when(savedAlign) {
            "TOP" -> R.id.radio_top
            "BOTTOM" -> R.id.radio_bottom
            else -> R.id.radio_center
        }
        radioGroupAlign.check(radioIdToCheck)

        inputBgUrl.setText(savedUrl)
        switchAppBg.isChecked = useAppBg
        switchTextColor.isChecked = useBlackText
        switchNotifyTp.isChecked = sharedPref.getBoolean("notify_tp", false)
        switchNotifyRp.isChecked = sharedPref.getBoolean("notify_rp", false)
        inputTpThreshold.setText(sharedPref.getInt("tp_threshold", 100).toString())

        showCurrentImage(getSavedImage(this, sharedPref))
    }

    private fun saveData() {
        val pseudo = inputPseudo.text.toString().trim()
        val pin = inputPin.text.toString().trim()
        val bgUrl = inputBgUrl.text.toString().trim()
        val useAppBg = switchAppBg.isChecked
        val useBlackText = switchTextColor.isChecked

        if (pseudo.isEmpty() || pin.length != 4) {
            Toast.makeText(this, "Username required and 4-digit PIN!", Toast.LENGTH_SHORT).show()
            return
        }

        btnSave.text = "Verifying..."
        btnSave.isEnabled = false

        val userId = "$pseudo-$pin"
        val databaseUrl = "https://uma-widget-default-rtdb.europe-west1.firebasedatabase.app/"
        val dbRef = FirebaseDatabase.getInstance(databaseUrl).getReference("users").child(userId)

        dbRef.get().addOnSuccessListener { snapshot ->
            if (snapshot.exists()) {
                dbRef.child("bg_url").setValue(bgUrl).addOnSuccessListener {
                    saveLocally(pseudo, pin, bgUrl, useAppBg, useBlackText)
                }.addOnFailureListener {
                    resetButton("Write error")
                }
            } else {
                resetButton("Unknown account. Contact administrator.")
            }
        }.addOnFailureListener {
            resetButton("Network connection error")
        }
    }

    private fun saveLocally(pseudo: String, pin: String, bgUrl: String, useAppBg: Boolean, useBlackText: Boolean) {
        val sharedPref = getCurrentPrefs()
        val editor = sharedPref.edit()

        // Back to the main account
        if (!switchOwnAccount.isChecked && hasOwnAccount(this, appWidgetId)) {
            deleteOwnPrefs(this, appWidgetId)
        }

        val tpThreshold = inputTpThreshold.text.toString().toIntOrNull()?.coerceIn(1, 100) ?: 100
        inputTpThreshold.setText(tpThreshold.toString())

        editor.putString("pseudo", pseudo)
        editor.putString("pin", pin)
        editor.putString("bg_url", bgUrl)
        editor.putBoolean("use_app_bg", useAppBg)
        editor.putBoolean("use_black_text", useBlackText)
        editor.putString("bg_align", getAlignment())

        // The gallery image stays on the phone and replaces the URL
        val pickedImage = getPickedImage(this)
        if (currentImage == pickedImage && pickedImage.exists()) {
            val fileName = savePickedImage(this)
            editor.putString("bg_image", fileName)
            currentImage = File(filesDir, fileName)
        } else {
            editor.putString("bg_image", currentImage?.name ?: "")
        }

        editor.putBoolean("notify_tp", switchNotifyTp.isChecked)
        editor.putBoolean("notify_rp", switchNotifyRp.isChecked)
        editor.putInt("tp_threshold", tpThreshold)
        editor.apply()
        cleanImages(this)

        btnSave.text = "SYNC COMPLETE"
        btnSave.isEnabled = true

        btnSave.postDelayed({
            updateButtonUI()
        }, 1000)
        applyAppBackground(bgUrl, useAppBg)

        // Force main widget update
        val intent = Intent(this, UmaAppWidget::class.java)
        intent.action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        val ids = AppWidgetManager.getInstance(application).getAppWidgetIds(ComponentName(application, UmaAppWidget::class.java))
        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
        sendBroadcast(intent)

        // Force small widget update
        val intentSmall = Intent(this, UmaAppWidgetSmall::class.java)
        intentSmall.action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        val idsSmall = AppWidgetManager.getInstance(application).getAppWidgetIds(ComponentName(application, UmaAppWidgetSmall::class.java))
        intentSmall.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, idsSmall)
        sendBroadcast(intentSmall)
    }

    private fun resetButton(errorMsg: String) {
        btnSave.text = "Save & Sync"
        btnSave.isEnabled = true
        Toast.makeText(this, errorMsg, Toast.LENGTH_LONG).show()
    }

    private fun applyAppBackground(url: String, useInApp: Boolean) {
        val bgImageView = findViewById<ImageView>(R.id.app_background_img)

        val image = currentImage

        if (useInApp && (image != null || url.startsWith("http"))) {
            bgImageView.visibility = android.view.View.VISIBLE
            mainScrollView.setBackgroundResource(0)

            Glide.with(this)
                .load(image ?: url)
                .signature(ObjectKey(image?.lastModified() ?: 0L))
                .centerCrop()
                .into(bgImageView)
        } else {
            bgImageView.visibility = android.view.View.GONE
            mainScrollView.setBackgroundResource(R.drawable.background)
        }
    }

    private fun updateButtonUI() {
        val sharedPref = getCurrentPrefs()
        val existingPseudo = sharedPref.getString("pseudo", null)

        if (existingPseudo != null) {
            btnSave.text = "EDIT WIDGET"
            btnSave.background.setColorFilter(Color.parseColor("#99FFA500"), PorterDuff.Mode.SRC_ATOP)
        } else {
            btnSave.text = "SAVE & SYNC"
            btnSave.background.clearColorFilter()
        }
    }
}