package com.teclado.local

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import com.teclado.local.core.Language
import kotlin.math.roundToInt

internal class KeyboardPreferences(context: Context) {
    val store = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)

    var language: Language
        get() = if (store.getString("language", "PT") == "EN") Language.EN else Language.PT
        set(value) { store.edit().putString("language", value.name).apply() }
    val height get() = store.getInt("height", 100).coerceIn(75, 135)
    val font get() = store.getInt("font", 20).coerceIn(15, 27)
    val haptic get() = store.getInt("haptic", 12).coerceIn(0, 45)
    val theme get() = store.getInt("theme", 0).coerceIn(0, 3)
    val borders get() = store.getBoolean("borders", true)
    val preview get() = store.getBoolean("preview", true)
    val doubleSpace get() = store.getBoolean("period", true)
    val autocorrect get() = store.getBoolean("autocorrect", true)
    val learning get() = store.getBoolean("learning", false)
}

internal fun Context.dp(dp: Number): Int = (dp.toFloat() * resources.displayMetrics.density).roundToInt()

internal data class Palette(
    val background: Int,
    val surface: Int,
    val key: Int,
    val utility: Int,
    val ink: Int,
    val muted: Int,
    val accent: Int,
    val highlight: Int,
    val border: Int,
    val light: Boolean
) {
    companion object {
        fun from(context: Context, theme: Int): Palette {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            val dark = theme == 2 || theme == 3 || (theme == 0 && night)
            val oled = theme == 3
            fun color(light: String, darkColor: String): Int = Color.parseColor(if (dark) darkColor else light)
            val dynamic = theme == 0 && Build.VERSION.SDK_INT >= 31
            val accent = if (dynamic) context.getColor(
                if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_700
            ) else color("#276652", "#A8E4CA")
            val highlight = if (dynamic) context.getColor(
                if (dark) android.R.color.system_accent1_800 else android.R.color.system_accent1_100
            ) else color("#CCEFDF", "#25473C")
            val background = when {
                oled -> Color.BLACK
                dynamic -> context.getColor(
                    if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50
                )
                else -> color("#EAF1EC", "#131C19")
            }
            return Palette(background, color("#F7FBF8", "#212B28"), color("#FFFFFF", "#293431"),
                color("#D9E6DF", "#364541"), color("#162820", "#EAF5EF"),
                color("#4D655C", "#B6C8C0"), accent, highlight, color("#BACCC1", "#495953"), !dark)
        }
    }
}

internal fun corners(context: Context, color: Int, radius: Int, stroke: Int? = null) =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.dp(radius).toFloat()
        if (stroke != null) setStroke(context.dp(1), stroke)
    }
