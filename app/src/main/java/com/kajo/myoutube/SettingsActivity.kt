package com.kajo.myoutube

import android.app.Activity
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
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
    private lateinit var browserName: EditText
    private lateinit var packName: EditText
    private lateinit var preview: LinearLayout
    private lateinit var status: TextView
    private val prefs by lazy { getSharedPreferences("personalization", MODE_PRIVATE) }
    private val pickerRequest = 4102

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        loadSettings()
        refreshPreview()
    }

    private fun buildScreen() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 24)
        }
        content.addView(TextView(this).apply {
            text = "Personalization"
            textSize = 24f
            setPadding(0, 0, 0, 16)
        })
        content.addView(TextView(this).apply { text = "Nama browser" })
        browserName = EditText(this).apply {
            hint = "Contoh: Kajo Browser"
            setSingleLine(true)
        }
        content.addView(browserName)
        content.addView(TextView(this).apply {
            text = "Nama icon pack"
            setPadding(0, 16, 0, 0)
        })
        packName = EditText(this).apply {
            hint = "Contoh: Minimal Kajo"
            singleLine = true
        }
        content.addView(packName)
        content.addView(TextView(this).apply {
            text = "Toolbar: back.png, reload.png, home.png, settings.png. Launcher: launcher.png."
            textSize = 13f
            setPadding(0, 8, 0, 8)
        })
        content.addView(Button(this).apply {
            text = "Upload beberapa PNG"
            setOnClickListener { openPngPicker() }
        })
        status = TextView(this).apply {
            textSize = 13f
            setPadding(0, 8, 0, 8)
        }
        content.addView(Button(this).apply {
            text = "Pasang ikon ke launcher"
            setOnClickListener { createLauncherShortcut() }
        })
        content.addView(status)
        content.addView(TextView(this).apply {
            text = "Preview ikon"
            textSize = 18f
            setPadding(0, 12, 0, 8)
        })
        preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(preview)
        content.addView(Button(this).apply {
            text = "Simpan dan terapkan"
            setOnClickListener { saveSettings() }
        })
        content.addView(Button(this).apply {
            text = "Kembali ke browser"
            setOnClickListener { finish() }
        })
        setContentView(ScrollView(this).apply { addView(content) })
    }

    private fun loadSettings() {
        browserName.setText(prefs.getString("browser_name", "mYouTube"))
        packName.setText(prefs.getString("icon_pack", ""))
    }

    private fun saveSettings() {
        val name = browserName.text.toString().trim().ifBlank { "mYouTube" }
        val pack = safePackName(packName.text.toString())
        prefs.edit().putString("browser_name", name).putString("icon_pack", pack).apply()
        Toast.makeText(this, "Personalisasi disimpan", Toast.LENGTH_SHORT).show()
        refreshPreview()
    }

    private fun createLauncherShortcut() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "Shortcut ikon kustom memerlukan Android 8.0 atau lebih baru.", Toast.LENGTH_LONG).show()
            return
        }
        val pack = safePackName(packName.text.toString())
        if (pack.isBlank()) {
            packName.error = "Isi nama icon pack terlebih dahulu"
            return
        }
        val iconFile = File(filesDir, "iconpacks/$pack/launcher.png")
        if (!iconFile.isFile) {
            Toast.makeText(this, "Upload PNG bernama launcher.png terlebih dahulu.", Toast.LENGTH_LONG).show()
            return
        }
        val bitmap = BitmapFactory.decodeFile(iconFile.absolutePath)
        if (bitmap == null) {
            Toast.makeText(this, "File launcher.png tidak bisa dibaca.", Toast.LENGTH_LONG).show()
            return
        }
        val shortcutManager = getSystemService(android.content.pm.ShortcutManager::class.java)
        if (shortcutManager == null || !shortcutManager.isRequestPinShortcutSupported) {
            Toast.makeText(this, "Launcher perangkat tidak mendukung pemasangan shortcut.", Toast.LENGTH_LONG).show()
            return
        }
        val label = browserName.text.toString().trim().ifBlank { "mYouTube" }.take(40)
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val shortcut = ShortcutInfo.Builder(this, "custom_launcher_icon")
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(Icon.createWithBitmap(bitmap))
            .setIntent(launchIntent)
            .build()
        val accepted = shortcutManager.requestPinShortcut(shortcut, null)
        Toast.makeText(
            this,
            if (accepted) "Permintaan shortcut dikirim. Konfirmasi di launcher perangkat."
            else "Launcher belum menerima permintaan shortcut.",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun openPngPicker() {
        val pack = safePackName(packName.text.toString())
        if (pack.isBlank()) {
            packName.error = "Isi nama icon pack terlebih dahulu"
            return
        }
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/png"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, pickerRequest)
    }

    @Deprecated("Deprecated by Android; retained for broad platform compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickerRequest || resultCode != RESULT_OK || data == null) return
        val selected = mutableListOf<Uri>()
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) selected.add(clip.getItemAt(i).uri)
        } ?: data.data?.let { selected.add(it) }
        if (selected.isEmpty()) return
        val pack = safePackName(packName.text.toString())
        val folder = File(filesDir, "iconpacks/$pack").apply { mkdirs() }
        var imported = 0
        selected.forEach { uri -> if (copyValidatedPng(uri, folder)) imported++ }
        status.text = imported.toString() + " dari " + selected.size + " PNG berhasil diimpor."
        refreshPreview()
    }

    private fun copyValidatedPng(uri: Uri, folder: File): Boolean {
        val mime = contentResolver.getType(uri)
        if (mime != null && mime != "image/png") return false
        val displayName = queryDisplayName(uri) ?: "icon.png"
        val safeName = displayName.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        if (!safeName.lowercase().endsWith(".png")) return false
        val target = File(folder, safeName)
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: return false
            if (target.length() > 2 * 1024 * 1024) {
                target.delete()
                return false
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(target.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                bounds.outWidth > 1024 || bounds.outHeight > 1024) {
                target.delete()
                return false
            }
            true
        } catch (_: Exception) {
            target.delete()
            false
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) return cursor.getString(index)
                }
            }
        return null
    }

    private fun refreshPreview() {
        preview.removeAllViews()
        val pack = safePackName(packName.text.toString())
        val folder = File(filesDir, "iconpacks/$pack")
        val files = folder.listFiles { file -> file.isFile && file.extension.equals("png", true) }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
        if (files.isEmpty()) {
            preview.addView(TextView(this).apply { text = "Belum ada ikon PNG di pack ini." })
            return
        }
        files.forEach { file ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 6, 0, 6)
            }
            val image = ImageView(this).apply {
                setImageBitmap(BitmapFactory.decodeFile(file.absolutePath))
                adjustViewBounds = true
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(image, LinearLayout.LayoutParams(48, 48))
            row.addView(TextView(this).apply {
                text = file.name
                setPadding(12, 0, 0, 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(Button(this).apply {
                text = "Hapus"
                setOnClickListener {
                    file.delete()
                    refreshPreview()
                }
            })
            preview.addView(row)
        }
    }

    private fun safePackName(value: String): String =
        value.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").take(40)
}
