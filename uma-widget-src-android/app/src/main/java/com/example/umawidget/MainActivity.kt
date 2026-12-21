package com.example.umawidget

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

    // Image shown in the app, saved only with the save button
    private var currentImage: File? = null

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
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun loadSavedData() {
        val sharedPref = getSharedPreferences("UmaWidgetPrefs", Context.MODE_PRIVATE)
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
        val sharedPref = getSharedPreferences("UmaWidgetPrefs", Context.MODE_PRIVATE)
        val editor = sharedPref.edit()

        val alignement = when(radioGroupAlign.checkedRadioButtonId) {
            R.id.radio_top -> "TOP"
            R.id.radio_bottom -> "BOTTOM"
            else -> "CENTER"
        }

        val tpThreshold = inputTpThreshold.text.toString().toIntOrNull()?.coerceIn(1, 100) ?: 100
        inputTpThreshold.setText(tpThreshold.toString())

        editor.putString("pseudo", pseudo)
        editor.putString("pin", pin)
        editor.putString("bg_url", bgUrl)
        editor.putBoolean("use_app_bg", useAppBg)
        editor.putBoolean("use_black_text", useBlackText)
        editor.putString("bg_align", alignement)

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
        val sharedPref = getSharedPreferences("UmaWidgetPrefs", Context.MODE_PRIVATE)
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