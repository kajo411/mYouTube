package com.kajo.myoutube

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Simple opaque native settings surfaces; no blur or glass rendering. */
class SettingsActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("myoutube_settings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dark = NativeUi.isDark(this)
        val root = FrameLayout(this).apply {
            setBackgroundColor(if (dark) Color.rgb(12, 12, 12) else Color.rgb(245, 245, 245))
        }
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
        }

        content.addView(TextView(this).apply {
            text = "Settings"
            textSize = 24f
            setTextColor(NativeUi.onSurface(this@SettingsActivity))
            setPadding(0, 0, 0, 16)
        })

        content.addView(nativeCard(toggle(
            "AdBlock for YouTube",
            "Blocks known advertising domains and promotional page elements.",
            "adblock_enabled", true
        )))
        content.addView(nativeCard(toggle(
            "Force dark mode",
            "Applies a dark appearance to YouTube and supported websites.",
            "force_dark", true
        )))
        content.addView(nativeCard(toggle(
            "Background playback",
            "Keeps active media playback available when the app is minimized.",
            "background_playback", true
        )))
        content.addView(nativeCard(toggle(
            "Picture-in-picture",
            "Allows YouTube to appear in a floating mini-player.",
            "pip_enabled", true
        )))
        content.addView(nativeCard(Button(this).apply {
            text = "Start picture-in-picture"
            NativeUi.styleButton(this)
            setOnClickListener {
                if (!prefs.getBoolean("pip_enabled", true)) {
                    Toast.makeText(this@SettingsActivity, "Enable picture-in-picture first.", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putBoolean("request_pip", true).apply()
                    finish()
                }
            }
        }))
        content.addView(nativeCard(Button(this).apply {
            text = "Back to browser"
            NativeUi.styleButton(this)
            setOnClickListener { finish() }
        }))

        scroll.addView(content)
        root.addView(scroll, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)
    }

    private fun nativeCard(content: View): LinearLayout {
        val density = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (14 * density).toInt()
            setPadding(inset, (8 * density).toInt(), inset, (8 * density).toInt())
            background = GradientDrawable().apply {
                setColor(NativeUi.surfaceContainer(this@SettingsActivity))
                cornerRadius = 18f * density
            }
            addView(content, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ))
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
            setTextColor(NativeUi.onSurface(this@SettingsActivity))
            isChecked = prefs.getBoolean(key, defaultValue)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
            }
        })
        row.addView(TextView(this).apply {
            text = description
            textSize = 13f
            setTextColor(NativeUi.secondaryText(this@SettingsActivity))
            setPadding(0, 4, 0, 0)
        })
        return row
    }
}
