package com.kajo.myoutube

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

object GlassUi {
    private fun dp(view: View, value: Float): Float =
        value * view.resources.displayMetrics.density

    fun surface(view: View, radiusDp: Float = 18f, strong: Boolean = false) {
        val colors = if (strong) {
            intArrayOf(Color.argb(224, 25, 34, 48), Color.argb(204, 12, 19, 31))
        } else {
            intArrayOf(Color.argb(176, 49, 61, 78), Color.argb(142, 22, 31, 45))
        }
        val shape = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(view, radiusDp)
            setStroke(dp(view, 1f).toInt(), Color.argb(92, 232, 242, 255))
        }
        view.background = shape
        view.elevation = dp(view, 5f)
    }

    fun button(button: Button, radiusDp: Float = 16f) {
        val shape = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.argb(190, 74, 91, 112), Color.argb(150, 34, 46, 64))
        ).apply {
            cornerRadius = dp(button, radiusDp)
            setStroke(dp(button, 1f).toInt(), Color.argb(105, 235, 244, 255))
        }
        button.background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(48, 255, 255, 255)),
            shape,
            null
        )
        button.backgroundTintList = null
        button.setTextColor(Color.WHITE)
        button.isAllCaps = false
        button.elevation = dp(button, 4f)
        button.minHeight = dp(button, 44f).toInt()
        button.setPadding(
            dp(button, 12f).toInt(), dp(button, 8f).toInt(),
            dp(button, 12f).toInt(), dp(button, 8f).toInt()
        )
    }

    fun field(field: EditText) {
        val shape = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.argb(155, 49, 62, 80), Color.argb(125, 24, 34, 49))
        ).apply {
            cornerRadius = dp(field, 14f)
            setStroke(dp(field, 1f).toInt(), Color.argb(110, 225, 238, 255))
        }
        field.background = shape
        field.backgroundTintList = null
        field.setTextColor(Color.WHITE)
        field.setHintTextColor(Color.argb(165, 202, 215, 232))
        field.setPadding(
            dp(field, 14f).toInt(), dp(field, 10f).toInt(),
            dp(field, 14f).toInt(), dp(field, 10f).toInt()
        )
    }

    fun text(text: TextView, secondary: Boolean = false) {
        text.setTextColor(
            if (secondary) Color.argb(205, 205, 218, 235) else Color.WHITE
        )
    }
}
