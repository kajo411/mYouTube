package com.kajo.myoutube

import android.content.Context
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

/** Solid, native Android surfaces backed by the device's Monet palette when available. */
object NativeUi {
    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun systemColor(context: Context, name: String, fallbackAttr: Int): Int {
        val id = context.resources.getIdentifier(name, "color", "android")
        if (id != 0) {
            return try {
                context.getColor(id)
            } catch (_: Exception) {
                context.resources.getColor(id)
            }
        }
        val value = TypedValue()
        return if (context.theme.resolveAttribute(fallbackAttr, value, true)) {
            if (value.resourceId != 0) context.getColor(value.resourceId) else value.data
        } else Color.BLACK
    }

    fun surface(context: Context): Int =
        systemColor(context, if (isDark(context)) "system_neutral1_900" else "system_neutral1_10",
            android.R.attr.colorBackground)

    fun surfaceContainer(context: Context): Int =
        systemColor(context, if (isDark(context)) "system_neutral1_800" else "system_neutral1_50",
            android.R.attr.colorBackground)

    fun onSurface(context: Context): Int =
        systemColor(context, if (isDark(context)) "system_neutral1_100" else "system_neutral1_900",
            android.R.attr.textColorPrimary)

    fun secondaryText(context: Context): Int =
        systemColor(context, if (isDark(context)) "system_neutral2_200" else "system_neutral2_700",
            android.R.attr.textColorSecondary)

    private fun accent(context: Context): Int =
        systemColor(context, if (isDark(context)) "system_accent1_200" else "system_accent1_600",
            android.R.attr.colorAccent)

    private fun onAccent(context: Context): Int =
        systemColor(context, if (isDark(context)) "system_accent1_1000" else "system_accent1_0",
            android.R.attr.colorBackground)

    fun styleButton(button: Button) {
        button.backgroundTintList = ColorStateList.valueOf(accent(button.context))
        button.setTextColor(onAccent(button.context))
        button.typeface = Typeface.DEFAULT
        button.isAllCaps = false
        button.minHeight = (48 * button.resources.displayMetrics.density).toInt()
    }

    fun styleTree(view: View) {
        val context = view.context
        when (view) {
            is Button -> styleButton(view)
            is EditText -> {
                view.typeface = Typeface.DEFAULT
                view.setTextColor(onSurface(context))
                view.setHintTextColor(secondaryText(context))
                view.backgroundTintList = ColorStateList.valueOf(accent(context))
            }
            is TextView -> {
                view.typeface = Typeface.DEFAULT
                view.setTextColor(onSurface(context))
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) styleTree(view.getChildAt(index))
        }
    }
}
