package com.kajo.myoutube

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class SettingsActivity : Activity() {
    private lateinit var appName: EditText
    private lateinit var preview: ImageView
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("personalization", MODE_PRIVATE) }
    private val pickerRequest = 4102
    private val exportIconRequest = 4103
    private val exportNameRequest = 4104

    companion object {
        private const val MAX_ICON_BYTES = 2L * 1024 * 1024
        private const val MAX_ICON_DIMENSION = 1024
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        appName.setText(prefs.getString("app_name", "mYouTube"))
        refreshPreview()
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, (24 * resources.displayMetrics.density).toInt())
            setBackgroundColor(NativeUi.surfaceContainer(this@SettingsActivity))
        }
        content.addView(TextView(this).apply {
            text = "Personalization"
            textSize = 24f
            setPadding(0, 0, 0, 16)
        })
        content.addView(TextView(this).apply {
            text = "Nama APK dan nama aplikasi"
        })
        appName = EditText(this).apply {
            hint = "Contoh: mYouTube Plus"
            setSingleLine(true)
        }
        content.addView(appName)
        content.addView(TextView(this).apply {
            text = "Nama ini akan dipakai untuk nama file APK dan label aplikasi di layar utama pada build berikutnya. Setelah menyimpan, ekspor file konfigurasi nama dan kirim bersama ikon launcher jika ingin mengganti keduanya."
            textSize = 13f
            setPadding(0, 8, 0, 12)
        })
        content.addView(Button(this).apply {
            text = "Upload ikon launcher (PNG)"
            setOnClickListener { openIconPicker() }
        })
        content.addView(TextView(this).apply {
            text = "Preview ikon launcher"
            textSize = 16f
            setPadding(0, 14, 0, 8)
        })
        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        content.addView(preview, LinearLayout.LayoutParams(96, 96).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        status = TextView(this).apply {
            textSize = 13f
            setPadding(0, 8, 0, 8)
        }
        content.addView(status)
        content.addView(Button(this).apply {
            text = "Ekspor ikon launcher.png"
            setOnClickListener { exportLauncherIcon() }
        })
        content.addView(Button(this).apply {
            text = "Ekspor konfigurasi nama APK"
            setOnClickListener { exportAppNameConfig() }
        })
        content.addView(Button(this).apply {
            text = "Simpan nama"
            setOnClickListener { saveSettings() }
        })
        content.addView(Button(this).apply {
            text = "Kembali ke browser"
            setOnClickListener { finish() }
        })
        NativeUi.styleTree(content)
        setContentView(ScrollView(this).apply {
            setBackgroundColor(NativeUi.surface(this@SettingsActivity))
            clipToPadding = false
            addView(content)
        })
    }

    private fun normalizedAppName(): String {
        val value = appName.text.toString().trim()
            .replace(Regex("[\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .take(40)
        return value.ifBlank { "mYouTube" }
    }

    private fun saveSettings() {
        prefs.edit().putString("app_name", normalizedAppName()).apply()
        Toast.makeText(this, "Nama disimpan. Ekspor konfigurasi lalu kirim untuk build APK baru.", Toast.LENGTH_LONG).show()
    }

    private fun openIconPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/png"
        }
        startActivityForResult(intent, pickerRequest)
    }

    private fun exportLauncherIcon() {
        val iconFile = File(filesDir, "launcher.png")
        if (!iconFile.isFile) {
            Toast.makeText(this, "Upload ikon launcher PNG terlebih dahulu.", Toast.LENGTH_LONG).show()
            return
        }

        // Use the current text field value, even if the user has not pressed Save yet.
        val currentName = normalizedAppName()
        prefs.edit().putString("app_name", currentName).apply()
        val safeFileName = currentName
            .replace(Regex("[^A-Za-z0-9 _.-]"), "")
            .trim()
            .trim('.')
            .replace(Regex("\\s+"), " ")
            .take(40)
            .ifBlank { "mYouTube" }

        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/png"
            putExtra(Intent.EXTRA_TITLE, "$safeFileName-launcher.png")
        }
        startActivityForResult(intent, exportIconRequest)
    }

    private fun exportAppNameConfig() {
        saveSettings()
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/plain"
            putExtra(Intent.EXTRA_TITLE, "app-name.txt")
        }
        startActivityForResult(intent, exportNameRequest)
    }

    @Deprecated("Deprecated by Android; retained for broad platform compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        when (requestCode) {
            pickerRequest -> {
                if (copyValidatedPng(uri)) {
                    status.text = "Ikon launcher berhasil disimpan."
                    refreshPreview()
                } else {
                    Toast.makeText(this, "PNG tidak valid, terlalu besar, atau dimensinya melebihi 1024 px.", Toast.LENGTH_LONG).show()
                }
            }
            exportIconRequest -> copyToUri(File(filesDir, "launcher.png"), uri, "Ikon launcher berhasil diekspor.")
            exportNameRequest -> {
                try {
                    contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write(normalizedAppName())
                        it.newLine()
                    } ?: throw IllegalStateException("Lokasi tujuan tidak bisa dibuka")
                    Toast.makeText(this, "app-name.txt berhasil diekspor.", Toast.LENGTH_LONG).show()
                } catch (error: Exception) {
                    Toast.makeText(this, "Gagal ekspor: ${error.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun copyToUri(source: File, destination: Uri, success: String) {
        try {
            contentResolver.openOutputStream(destination)?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IllegalStateException("Lokasi tujuan tidak bisa dibuka")
            Toast.makeText(this, success, Toast.LENGTH_LONG).show()
        } catch (error: Exception) {
            Toast.makeText(this, "Gagal ekspor: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyValidatedPng(uri: Uri): Boolean {
        val mime = contentResolver.getType(uri)
        if (mime != null && mime != "image/png") return false
        val target = File(filesDir, "launcher.png")
        return try {
            val copied = contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    val signatureExpected = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
                    val signature = ByteArray(signatureExpected.size)
                    var offset = 0
                    while (offset < signature.size) {
                        val count = input.read(signature, offset, signature.size - offset)
                        if (count < 0) break
                        offset += count
                    }
                    if (offset != signature.size || !signature.contentEquals(signatureExpected)) {
                        false
                    } else {
                        output.write(signature)
                        var total = signature.size.toLong()
                        val buffer = ByteArray(8192)
                        var valid = true
                        while (valid) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > MAX_ICON_BYTES) valid = false else output.write(buffer, 0, count)
                        }
                        valid
                    }
                }
            } ?: false
            if (!copied) {
                target.delete()
                return false
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                bounds.outWidth > MAX_ICON_DIMENSION || bounds.outHeight > MAX_ICON_DIMENSION) {
                target.delete()
                return false
            }
            true
        } catch (_: Exception) {
            target.delete()
            false
        }
    }

    private fun refreshPreview() {
        val icon = File(filesDir, "launcher.png")
        if (icon.isFile) {
            preview.setImageBitmap(BitmapFactory.decodeFile(icon.absolutePath))
            status.text = "Ikon tersimpan: launcher.png"
        } else {
            preview.setImageDrawable(null)
            status.text = "Belum ada ikon launcher khusus."
        }
    }
}
