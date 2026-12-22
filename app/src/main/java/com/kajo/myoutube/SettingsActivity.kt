package com.kajo.myoutube

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.content.res.ColorStateList
import android.graphics.Color
import com.google.android.material.materialswitch.MaterialSwitch
import io.github.edsuns.adfilter.AdFilter

class SettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("myoutube_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            setBackgroundColor(Color.BLACK)
        }
        content.addView(TextView(this).apply {
            text = "Pengaturan"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 16)
        })

        content.addView(toggle(
            "AdBlock untuk YouTube",
            "Menggunakan filter list AdGuard untuk memblokir request iklan dan pelacak. Iklan yang menyatu dengan aliran video mungkin tetap muncul.",
            "adblock_enabled", true
        ))
        content.addView(toggle(
            "Paksa mode gelap",
            "Terapkan tampilan gelap pada halaman YouTube dan situs yang dibuka.",
            "force_dark", true
        ))
        content.addView(toggle(
            "Background playback",
            "Izinkan media WebView diputar tanpa gesture tambahan. Pemutaran di latar belakang bergantung pada dukungan situs dan Android.",
            "background_playback", true
        ))
        content.addView(toggle(
            "Floating window (PiP)",
            "Izinkan YouTube ditampilkan dalam jendela kecil saat kamu mengaktifkannya.",
            "pip_enabled", true
        ))
        content.addView(Button(this).apply {
            text = "Mulai floating window"
            NativeUi.styleButton(this)
            setOnClickListener {
                if (!prefs.getBoolean("pip_enabled", true)) {
                    Toast.makeText(this@SettingsActivity, "Aktifkan Floating window terlebih dahulu.", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putBoolean("request_pip", true).apply()
                    finish()
                }
            }
        })
        content.addView(Button(this).apply {
            text = "Kembali ke browser"
            NativeUi.styleButton(this)
            setOnClickListener { finish() }
        })
        NativeUi.styleTree(content)
        setContentView(content)
    }

    private fun toggle(title: String, description: String, key: String, defaultValue: Boolean): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val vertical = (10 * resources.displayMetrics.density).toInt()
            setPadding(0, vertical, 0, vertical)
        }
        row.addView(MaterialSwitch(this).apply {
            text = title
            textSize = 16f
            setTextColor(Color.WHITE)
            val states = arrayOf(
                intArrayOf(android.R.attr.state_checked),
                intArrayOf()
            )
            thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.rgb(190, 190, 190)))
            trackTintList = ColorStateList(states, intArrayOf(Color.rgb(190, 170, 255), Color.rgb(75, 75, 75)))
            isChecked = prefs.getBoolean(key, defaultValue)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
                if (key == "adblock_enabled") {
                    AdFilter.get(this@SettingsActivity).viewModel.isEnabled.value = checked
                }
            }
        })
        row.addView(TextView(this).apply {
            text = description
            textSize = 13f
            setTextColor(Color.rgb(180, 180, 180))
            setPadding(0, 4, 0, 0)
        })
        return row
    }
}
