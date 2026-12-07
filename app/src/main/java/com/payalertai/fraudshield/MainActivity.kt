package com.payalertai.fraudshield

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.ClipboardManager
import android.graphics.Typeface
import android.widget.PopupMenu
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.net.toUri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.common.InputImage

class MainActivity : Activity() {

    companion object {
        const val CAMERA_PERMISSION = 10
        const val TAKE_PHOTO = 11
        const val PICK_IMAGE = 12
    }

    private val amber = Color.rgb(255, 179, 41)
    private val surface = Color.rgb(54, 55, 59)
    private val muted = Color.rgb(198, 199, 204)

    private lateinit var paymentInput: EditText
    private lateinit var resultText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.decorView.setBackgroundColor(Color.rgb(27, 28, 31))
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(27, 28, 31))
            isFillViewport = true
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        scroll.addView(layout)
        setContentView(scroll)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val header = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
        val radar = object : android.view.View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            private val ringInsets = floatArrayOf(dp(4).toFloat(), dp(11).toFloat())
            private val ringAngles = floatArrayOf(12f, 102f, 192f, 282f)

            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                paint.color = Color.rgb(155, 86, 255)
                paint.strokeWidth = dp(3).toFloat()
                for (edge in ringInsets) {
                    for (angle in ringAngles) {
                        canvas.drawArc(edge, edge, width - edge, height - edge, angle, 65f, false, paint)
                    }
                }
                paint.color = Color.rgb(255, 87, 87)
                paint.strokeWidth = dp(4).toFloat()
                canvas.drawLine(width / 2f, height * .33f, width / 2f, height * .53f, paint)
                canvas.drawPoint(width / 2f, height * .66f, paint)
            }
        }
        header.addView(radar, LinearLayout.LayoutParams(dp(54), dp(54)))
        val title = TextView(this).apply {
            setText(R.string.app_name)
            textSize = 26f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), 0, 0, 0)
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val menu = Button(this).apply {
            text = "⋮"
            contentDescription = "More options"
            textSize = 24f
            setTextColor(Color.WHITE)
            background = null
            setPadding(0, 0, 0, 0)
            setOnClickListener { anchor ->
                PopupMenu(this@MainActivity, anchor).apply {
                    menu.add("Clear input").setOnMenuItemClickListener {
                        paymentInput.text.clear()
                        showResult(getString(R.string.result_placeholder), muted, surface)
                        true
                    }
                    menu.add("Clear recent checks").setOnMenuItemClickListener {
                        confirmClearHistory()
                        true
                    }
                    menu.add("About this prototype").setOnMenuItemClickListener {
                        showPrivacyAndMethod()
                        true
                    }
                }.show()
            }
        }
        header.addView(menu, LinearLayout.LayoutParams(dp(48), dp(48)))
        layout.addView(header)
        addSpace(layout, 12)
        layout.addView(TextView(this).apply {
            setText(R.string.graphite_check_heading)
            textSize = 26f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
        }, matchParams())
        addSpace(layout, 20)

        val inputRow = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = roundedSurface(surface, Color.rgb(145, 145, 150)).apply {
                cornerRadius = dp(24).toFloat()
            }
        }
        paymentInput = EditText(this).apply {
            hint = "UPI ID, number, or link"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 2
            textSize = 18f
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            background = null
            setPadding(dp(14), dp(10), 0, dp(10))
        }
        inputRow.addView(paymentInput, LinearLayout.LayoutParams(0, -2, 1f))
        inputRow.addView(Button(this).apply {
            text = "▢"
            contentDescription = "Paste payment details"
            setTextColor(Color.WHITE)
            textSize = 23f
            background = null
            setPadding(0, 0, 0, 0)
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                val clip = clipboard.primaryClip
                if (clip != null && clip.itemCount > 0) {
                    paymentInput.setText(clip.getItemAt(0).coerceToText(this@MainActivity))
                }
            }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        layout.addView(inputRow, matchParams())
        receiveSharedText()

        addSpace(layout, 10)
        addButton(layout, "♧  Check payment risk", amber) { checkRisk() }
        addSpace(layout, 6)
        val qrActions = LinearLayout(this)
        layout.addView(qrActions, matchParams())
        addButton(qrActions, "⌗\nScan QR", surface) { scanLiveQr() }
        addButton(qrActions, "◎\nCamera", surface) { requestCamera() }
        addButton(qrActions, "▧\nGallery", surface) { chooseFromGallery() }

        addSpace(layout, 12)
        resultText = TextView(this).apply {
            setText(R.string.graphite_result_placeholder)
            gravity = android.view.Gravity.CENTER
            minHeight = dp(104)
            textSize = 18f
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setTextColor(muted)
            background = roundedSurface(surface, Color.rgb(85, 85, 90))
        }
        layout.addView(resultText, matchParams())
        addSpace(layout, 12)
        addButton(layout, "◷   Recent checks   ›", surface) { showHistory() }
        addButton(layout, "◇   Privacy & how it works   ›", surface) { showPrivacyAndMethod() }
        addButton(layout, "⚠   Report suspected fraud   ›", Color.rgb(65, 38, 40)) {
            showReportOptions()
        }
    }

    private fun receiveSharedText() {
        if (intent?.action == Intent.ACTION_SEND &&
            intent.type == "text/plain"
        ) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()

            if (!sharedText.isNullOrEmpty()) {
                paymentInput.setText(sharedText)
            }
        }
    }
    private fun scanLiveQr() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .enableAutoZoom()
            .build()

        GmsBarcodeScanning.getClient(this, options)
            .startScan()
            .addOnSuccessListener { barcode ->
                useScannedValue(barcode.rawValue)
            }
            .addOnCanceledListener {
                showResult("QR scan cancelled.", Color.DKGRAY, Color.WHITE)
            }
            .addOnFailureListener {
                showResult(
                    "Scanner could not start. Check internet and try again.",
                    Color.rgb(170, 25, 25),
                    Color.rgb(255, 230, 230)
                )
            }
    }

    private fun requestCamera() {
        if (checkSelfPermission(Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            openCamera()
        } else {
            requestPermissions(
                arrayOf(Manifest.permission.CAMERA),
                CAMERA_PERMISSION
            )
        }
    }

    private fun openCamera() {
        val cameraIntent = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)

        if (cameraIntent.resolveActivity(packageManager) != null) {
            startActivityForResult(cameraIntent, TAKE_PHOTO)
        } else {
            showResult(
                "Camera is not available on this device.",
                Color.rgb(170, 25, 25),
                Color.rgb(255, 230, 230)
            )
        }
    }

    private fun chooseFromGallery() {
        val galleryIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }

        startActivityForResult(galleryIntent, PICK_IMAGE)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == CAMERA_PERMISSION) {
            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                openCamera()
            } else {
                showResult(
                    "Camera permission denied. Gallery option is still available.",
                    Color.rgb(150, 90, 0),
                    Color.rgb(255, 245, 220)
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (resultCode != RESULT_OK) return

        when (requestCode) {
            TAKE_PHOTO -> {
                val bitmap = data?.extras?.get("data") as? Bitmap

                if (bitmap != null) {
                    scanQrFromBitmap(bitmap)
                } else {
                    showResult(
                        "Photo could not be read. Try a Gallery image.",
                        Color.rgb(150, 90, 0),
                        Color.rgb(255, 245, 220)
                    )
                }
            }

            PICK_IMAGE -> {
                val imageUri = data?.data

                if (imageUri != null) {
                    Thread {
                        try {
                            val bitmap = contentResolver.openInputStream(imageUri)?.use { stream ->
                                BitmapFactory.decodeStream(stream)
                            }

                            if (bitmap != null) {
                                runOnUiThread {
                                    scanQrFromBitmap(bitmap)
                                }
                            } else {
                                throw IllegalArgumentException("Selected image could not be decoded")
                            }
                        } catch (_: Exception) {
                            runOnUiThread {
                                showResult(
                                    "Image could not be opened. Select another photo.",
                                    Color.rgb(170, 25, 25),
                                    Color.rgb(255, 230, 230)
                                )
                            }
                        }
                    }.start()
                }
            }
        }
    }

    private fun scanQrFromBitmap(bitmap: Bitmap) {
        showResult(
            "Checking QR image...",
            Color.rgb(15, 65, 120),
            Color.rgb(225, 238, 255)
        )

        val image = InputImage.fromBitmap(bitmap, 0)

        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()

        val scanner = BarcodeScanning.getClient(options)

        scanner.process(image)
            .addOnSuccessListener { codes ->
                scanner.close()
                useScannedValue(codes.firstOrNull()?.rawValue)
            }
            .addOnFailureListener {
                scanner.close()
                showResult(
                    "No readable QR was found. Select a clear QR image.",
                    Color.rgb(170, 25, 25),
                    Color.rgb(255, 230, 230)
                )
            }
    }

    private fun useScannedValue(value: String?) {
        if (value.isNullOrBlank()) {
            showResult(
                "No payment details found in this QR.",
                Color.rgb(150, 90, 0),
                Color.rgb(255, 245, 220)
            )
        } else {
            paymentInput.setText(value)
            checkRisk()
        }
    }

    private fun checkRisk() {
        val value = paymentInput.text.toString().trim()

        if (value.isEmpty()) {
            showResult(
                "Enter or scan payment details first.",
                Color.rgb(150, 90, 0),
                Color.rgb(255, 245, 220)
            )
            return
        }

        val text = value.lowercase()
        var score = 0
        val reasons = mutableListOf<String>()

        if (text.startsWith("upi://pay")) {
            score += 8
            reasons.add("UPI QR/payment link detected")
        } else if (text.contains("@")) {
            score += 5
            reasons.add("UPI ID detected")
        } else if (Regex("^[6-9][0-9]{9}$").matches(text)) {
            score += 5
            reasons.add("Mobile number detected")
        } else if (text.startsWith("http")) {
            score += 20
            reasons.add("Payment link detected")
        } else {
            score += 30
            reasons.add("Unknown payment format")
        }

        val suspiciousWords = listOf(
            "reward", "refund", "kyc", "urgent",
            "gift", "lottery", "prize", "bit.ly", "tinyurl"
        )

        val matchedWords = suspiciousWords.filter { text.contains(it) }

        if (matchedWords.isNotEmpty()) {
            score += 25
            reasons.add("Suspicious words: ${matchedWords.joinToString(", ")}")
        }

        val demoSuspiciousRecords = listOf(
            "9876543210",
            "9999999999",
            "fraud@upi",
            "scam@upi"
        )

        if (demoSuspiciousRecords.any { text.contains(it) }) {
            score += 75
            reasons.add("Matched demo suspicious record")
        }

        score = score.coerceAtMost(100)
        saveHistory(value, score)

        when {
            score >= 75 -> showResult(
                "HIGH RISK — STOP AND VERIFY\n\nRisk score: $score / 100\n\n" +
                        reasons.joinToString("\n") { "• $it" } +
                        "\n\nDo not pay until you verify the recipient independently.",
                Color.rgb(175, 25, 25),
                Color.rgb(255, 230, 230)
            )

            score >= 35 -> showResult(
                "VERIFY BEFORE PAYING\n\nRisk score: $score / 100\n\n" +
                        reasons.joinToString("\n") { "• $it" },
                Color.rgb(150, 90, 0),
                Color.rgb(255, 245, 220)
            )

            else -> showResult(
                "LOWER RISK INDICATOR\n\nRisk score: $score / 100\n\n" +
                        reasons.joinToString("\n") { "• $it" } +
                        "\n\nAlways confirm the recipient name and amount.",
                Color.rgb(10, 100, 55),
                Color.rgb(225, 248, 235)
            )
        }
    }

    private fun saveHistory(value: String, score: Int) {
        val prefs = getSharedPreferences("payalert_history", MODE_PRIVATE)
        val oldRecords = prefs.getString("records", "").orEmpty()

        val cleanValue = value.replace("\n", " ").take(100)
        val newRecord = "Risk score $score/100 — $cleanValue"

        val records = listOf(newRecord) +
                oldRecords.lines().filter { it.isNotBlank() }

        prefs.edit {
            putString("records", records.take(10).joinToString("\n"))
        }
    }

    private fun showHistory() {
        val history = getSharedPreferences("payalert_history", MODE_PRIVATE)
            .getString("records", "")
            .orEmpty()

        if (history.isBlank()) {
            showResult("No checks saved yet.", Color.DKGRAY, Color.WHITE)
        } else {
            showResult(
                "RECENT CHECKS\n\n$history",
                Color.rgb(15, 65, 120),
                Color.rgb(235, 242, 255)
            )
        }
    }

    private fun confirmClearHistory() {
        val history = getSharedPreferences("payalert_history", MODE_PRIVATE)
            .getString("records", "")
            .orEmpty()

        if (history.isBlank()) {
            showResult("No saved checks to delete.", Color.DKGRAY, Color.WHITE)
            return
        }

        android.app.AlertDialog.Builder(this)
            .setTitle("Delete recent checks?")
            .setMessage("This removes the saved risk-check history from this phone. Your current input will not be changed.")
            .setPositiveButton("Delete") { _, _ ->
                getSharedPreferences("payalert_history", MODE_PRIVATE)
                    .edit { remove("records") }
                showResult("Recent checks deleted from this device.", Color.rgb(10, 100, 55), Color.rgb(225, 248, 235))
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showPrivacyAndMethod() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Privacy & how the check works")
            .setMessage(
                "PayAlert AI analyses only the text or QR data you choose to enter or scan. " +
                        "It does not access your bank balance, UPI PIN, contacts, messages, or payment-app account.\n\n" +
                        "The app stores up to 10 recent checks only on this device so that you can review them. Use Clear Recent Checks to delete them.\n\n" +
                        "The risk score is an academic, rule-based indicator. It checks the payment format, suspicious words, shortened links, and demonstration suspicious records. " +
                        "Always verify the recipient independently before paying."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showReportOptions() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Report suspected fraud")
            .setMessage(
                "For immediate financial-fraud reporting, call 1930. " +
                        "You can also report online on the National Cyber Crime Reporting Portal."
            )
            .setPositiveButton("Call 1930") { _, _ ->
                val dialIntent = Intent(
                    Intent.ACTION_DIAL,
                    "tel:1930".toUri()
                )
                startActivity(dialIntent)
            }
            .setNegativeButton("Open Portal") { _, _ ->
                val portalIntent = Intent(
                    Intent.ACTION_VIEW,
                    "https://www.cybercrime.gov.in".toUri()
                )
                startActivity(portalIntent)
            }
            .setNeutralButton("Cancel", null)
            .show()
    }
    private fun showResult(message: String, textColor: Int, background: Int) {
        resultText.text = message
        resultText.setTextColor(textColor)
        resultText.background = roundedSurface(background)
    }

    private fun addButton(
        layout: LinearLayout,
        label: String,
        color: Int,
        action: () -> Unit
    ) {
        val button = Button(this).apply {
            text = label
            textSize = 16f
            setTextColor(when (color) {
                amber -> Color.BLACK
                Color.rgb(65, 38, 40) -> Color.rgb(255, 112, 112)
                else -> Color.WHITE
            })
            if (layout.orientation == LinearLayout.HORIZONTAL) {
                minHeight = dp(78)
                setPadding(dp(4), dp(8), dp(4), dp(8))
            } else if (color == amber) {
                textSize = 20f
                setTypeface(typeface, Typeface.BOLD)
            } else {
                gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
                setPadding(dp(14), 0, dp(14), 0)
            }
            isAllCaps = false
            minimumHeight = dp(48)
            background = roundedSurface(color, if (color == amber) amber else Color.rgb(85, 85, 90))
            setOnClickListener { action() }
        }

        val params = if (layout.orientation == LinearLayout.HORIZONTAL) {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        } else {
            matchParams()
        }
        params.setMargins(dp(3), dp(4), dp(3), dp(4))
        layout.addView(button, params)
    }

    private fun roundedSurface(color: Int, stroke: Int = color): GradientDrawable {
        return GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(color)
            setStroke(dp(1), stroke)
        }
    }

    private fun addSpace(layout: LinearLayout, height: Int) {
        val space = TextView(this)
        layout.addView(
            space,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(height)
            )
        )
    }

    private fun matchParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
