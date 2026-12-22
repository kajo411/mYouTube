package com.kajo.myoutube

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Switch
import android.widget.FrameLayout
import android.widget.ScrollView
import com.example.liquidglass.GlassMaterial
import com.example.liquidglass.LiquidGlassView

class SettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("myoutube_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(28, 32, 48), Color.rgb(8, 10, 16), Color.rgb(18, 32, 38))
            )
        }
        val glass = LiquidGlassView(this).apply {
            material = GlassMaterial.REGULAR
            cornerRadius = 30f * resources.displayMetrics.density
            blurAmount = 0.13f
            saturation = 150f
            aberrationIntensity = 1.0f
            dispersionStrength = 0.07f
            bevelWidth = 22f
            refractionHeight = 16f
            enableAdaptiveTint = true
            enableSensorHighlight = true
            enableDynamicBackground = true
            glassTint = 0x20FFFFFF
            setBackgroundColor(Color.TRANSPARENT)
            clipToPadding = false
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(0, 0, 0, 0)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            setBackgroundColor(Color.TRANSPARENT)
        }
        content.addView(TextView(this).apply {
            text = "Pengaturan"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 16)
        })

        content.addView(glassCard(toggle(
            "AdBlock untuk YouTube",
            "Memblokir sejumlah domain iklan dan elemen promosi di halaman. Iklan yang menyatu dengan aliran video mungkin tetap muncul.",
            "adblock_enabled", true
        )))
        content.addView(glassCard(toggle(
            "Paksa mode gelap",
            "Terapkan tampilan gelap pada halaman YouTube dan situs yang dibuka.",
            "force_dark", true
        )))
        content.addView(glassCard(toggle(
            "Background playback",
            "Pertahankan sesi media aktif saat aplikasi diminimalkan. YouTube dan batasan Android tetap dapat memengaruhi pemutaran.",
            "background_playback", true
        )))
        content.addView(glassCard(toggle(
            "Floating window (PiP)",
            "Izinkan YouTube ditampilkan dalam jendela kecil saat kamu mengaktifkannya.",
            "pip_enabled", true
        )))
        content.addView(glassCard(Button(this).apply {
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
        }))
        content.addView(glassCard(Button(this).apply {
            text = "Kembali ke browser"
            NativeUi.styleButton(this)
            setOnClickListener { finish() }
        }))
        NativeUi.styleTree(content)
        scroll.addView(content)
        glass.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        root.addView(glass, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ).apply {
            val margin = (16 * resources.displayMetrics.density).toInt()
            setMargins(margin, margin, margin, margin)
        })
        glass.backdropSource = root
        setContentView(root)
    }


    /** A translucent glass card for each native settings control. */
    private fun glassCard(content: View): LiquidGlassView {
        val density = resources.displayMetrics.density
        return LiquidGlassView(this).apply {
            material = GlassMaterial.REGULAR
            cornerRadius = 22f * density
            blurAmount = 0.16f
            saturation = 155f
            aberrationIntensity = 0.7f
            dispersionStrength = 0.04f
            bevelWidth = 14f
            refractionHeight = 10f
            enableAdaptiveTint = true
            enableSensorHighlight = true
            enableDynamicBackground = true
            glassTint = 0x24FFFFFF
            setBackgroundColor(Color.TRANSPARENT)
            val inset = (14 * density).toInt()
            setPadding(inset, (6 * density).toInt(), inset, (6 * density).toInt())
            addView(content, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
            backdropSource = window.decorView.rootView
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (12 * density).toInt() }
        }
    }

    private fun toggle(title: String, description: String, key: String, defaultValue: Boolean): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val vertical = (10 * resources.displayMetrics.density).toInt()
            setPadding(0, vertical, 0, vertical)
        }
        row.addView(Switch(this).apply {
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
            }
        })
        row.addView(TextView(this).apply {
            text = description
            textSize = 13f
            setTextColor(Color.rgb(205, 207, 216))
            setPadding(0, 4, 0, 0)
        })
        return row
    }
}
