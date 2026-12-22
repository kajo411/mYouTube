package com.kajo.myoutube

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val inset = (20 * resources.displayMetrics.density).toInt()
            setPadding(inset, inset, inset, inset)
            setBackgroundColor(NativeUi.surfaceContainer(this@SettingsActivity))
        }
        content.addView(TextView(this).apply {
            text = "Pengaturan"
            textSize = 24f
            setPadding(0, 0, 0, 16)
        })
        content.addView(TextView(this).apply {
            text = "Nama aplikasi dan ikon launcher ditetapkan oleh aplikasi dan tidak dapat diubah dari sini."
            textSize = 14f
            setPadding(0, 0, 0, 20)
        })
        content.addView(Button(this).apply {
            text = "Kembali ke browser"
            setOnClickListener { finish() }
        })
        NativeUi.styleTree(content)
        setContentView(content)
    }
}
