package com.glassos.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class AppInfo(val pkg: String, val label: String, val icon: Drawable)

val isRu: Boolean get() = Locale.getDefault().language == "ru"

/** Tiny i18n: English / Russian. */
fun t(en: String, ru: String): String = if (isRu) ru else en

fun argb(a: Int, rgb: Int): Int = (a.coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF)

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun lp(w: Int, h: Int, weight: Float = 0f): LinearLayout.LayoutParams = LinearLayout.LayoutParams(w, h, weight)

fun rounded(color: Int, radius: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable {
    val g = GradientDrawable()
    g.setColor(color)
    g.cornerRadius = radius
    if (strokePx > 0) g.setStroke(strokePx, strokeColor)
    return g
}

fun Context.label(text: String, size: Float = 14f, alpha: Float = 1f, bold: Boolean = false): TextView {
    val tv = TextView(this)
    tv.text = text
    tv.textSize = size
    tv.setTextColor(Color.WHITE)
    tv.alpha = alpha
    tv.setShadowLayer(dpf(3f), 0f, dpf(1f), 0x66000000)
    if (bold) tv.typeface = Typeface.DEFAULT_BOLD
    return tv
}

fun watcher(onChange: (String) -> Unit): TextWatcher = object : TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) {
        onChange(s?.toString() ?: "")
    }
}

fun invalidateTree(v: View) {
    v.invalidate()
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) invalidateTree(v.getChildAt(i))
    }
}
