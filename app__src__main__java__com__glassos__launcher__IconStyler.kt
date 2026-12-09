package com.glassos.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/** Re-draws every app icon in the chosen style. */
object IconStyler {

    val packs = listOf("classic", "glass", "gem", "circle", "squircle", "mono")

    fun packName(id: String): String = when (id) {
        "classic" -> t("Classic", "Классика")
        "glass" -> t("Glass", "Стекло")
        "gem" -> t("Gem", "Самоцвет")
        "circle" -> t("Circle", "Круг")
        "squircle" -> t("Squircle", "Сквиркл")
        else -> t("Mono", "Моно")
    }

    private val cache = HashMap<String, Bitmap>()

    fun clear() {
        cache.clear()
    }

    fun get(ctx: Context, app: AppInfo, pack: String, px: Int, accent: Int): BitmapDrawable {
        val key = app.pkg + "|" + pack + "|" + px + "|" + (if (pack == "mono") accent else 0)
        var b = cache[key]
        if (b == null) {
            b = render(app.icon, pack, px, accent)
            cache[key] = b
        }
        return BitmapDrawable(ctx.resources, b)
    }

    fun render(d: Drawable, pack: String, s: Int, accent: Int): Bitmap {
        val full = fullBitmap(d, s)
        if (pack == "classic") return full

        val out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val sf = s.toFloat()
        val rad = when (pack) {
            "circle" -> sf / 2f
            "squircle" -> sf * 0.38f
            else -> sf * 0.27f
        }
        val rect = RectF(sf * 0.03f, sf * 0.03f, sf * 0.97f, sf * 0.97f)
        val shape = Path()
        shape.addRoundRect(rect, rad, rad, Path.Direction.CW)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val dom = dominant(full)

        when (pack) {
            "circle", "squircle" -> {
                c.save()
                c.clipPath(shape)
                if (d is AdaptiveIconDrawable) {
                    drawLayer(c, d.background, sf)
                    drawLayer(c, d.foreground, sf)
                } else {
                    p.color = argb(70, 0xFFFFFF)
                    c.drawRect(rect, p)
                    c.drawBitmap(glyph(d, s, 0.78f), 0f, 0f, null)
                }
                c.restore()
            }
            "glass" -> {
                p.shader = LinearGradient(
                    0f, 0f, 0f, sf,
                    argb(205, mix(dom, 0xFFFFFF, 0.35f)), argb(120, dom), Shader.TileMode.CLAMP
                )
                c.drawRoundRect(rect, rad, rad, p)
                p.shader = null
                c.drawBitmap(glyph(d, s, 0.66f), 0f, 0f, null)
            }
            "gem" -> {
                p.shader = LinearGradient(
                    0f, 0f, sf, sf,
                    mix(dom, 0xFFFFFF, 0.25f) or 0xFF000000.toInt(),
                    darker(dom, 0.55f) or 0xFF000000.toInt(),
                    Shader.TileMode.CLAMP
                )
                c.drawRoundRect(rect, rad, rad, p)
                p.shader = null
                c.drawBitmap(glyph(d, s, 0.66f), 0f, 0f, null)
            }
            else -> { // mono
                p.shader = LinearGradient(
                    0f, 0f, 0f, sf,
                    argb(120, accent), argb(45, accent), Shader.TileMode.CLAMP
                )
                c.drawRoundRect(rect, rad, rad, p)
                p.shader = null
                val gp = Paint(Paint.FILTER_BITMAP_FLAG)
                if (d is AdaptiveIconDrawable) {
                    gp.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
                } else {
                    val cm = ColorMatrix()
                    cm.setSaturation(0f)
                    gp.colorFilter = ColorMatrixColorFilter(cm)
                }
                c.drawBitmap(glyph(d, s, 0.62f), 0f, 0f, gp)
            }
        }
        gloss(c, rect, rad, sf, shape)
        return out
    }

    // ---- helpers ----

    private fun fullBitmap(d: Drawable, s: Int): Bitmap {
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        // force the adaptive layers to recompute their bounds
        d.setBounds(0, 0, 1, 1)
        d.setBounds(0, 0, s, s)
        d.draw(Canvas(b))
        return b
    }

    private fun drawLayer(c: Canvas, layer: Drawable?, s: Float) {
        if (layer == null) return
        val e = (s * 0.25f).toInt()
        layer.setBounds(-e, -e, s.toInt() + e, s.toInt() + e)
        layer.draw(c)
    }

    /** The icon's glyph only, centred in an s x s bitmap. [scale] = share of the tile it covers. */
    private fun glyph(d: Drawable, s: Int, scale: Float): Bitmap {
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val layer: Drawable = if (d is AdaptiveIconDrawable) (d.foreground ?: d) else d
        val size = if (d is AdaptiveIconDrawable) s * scale * 1.5f else s * scale
        val o = (s - size) / 2f
        layer.setBounds(o.toInt(), o.toInt(), (o + size).toInt(), (o + size).toInt())
        layer.draw(c)
        return b
    }

    private fun gloss(c: Canvas, rect: RectF, rad: Float, sf: Float, shape: Path) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, rect.top, 0f, rect.centerY(), argb(95, 0xFFFFFF), argb(0, 0xFFFFFF), Shader.TileMode.CLAMP)
        c.save()
        c.clipPath(shape)
        c.drawRect(rect, p)
        c.restore()
        p.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, argb(230, 0xFFFFFF), argb(30, 0xFFFFFF), Shader.TileMode.CLAMP)
        p.style = Paint.Style.STROKE
        p.strokeWidth = sf * 0.026f
        c.drawRoundRect(rect, rad, rad, p)
    }

    private fun dominant(b: Bitmap): Int {
        val one = Bitmap.createScaledBitmap(b, 1, 1, true)
        val px = one.getPixel(0, 0)
        return px and 0xFFFFFF
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val r = (((a shr 16) and 255) * (1 - t) + ((b shr 16) and 255) * t).toInt()
        val g = (((a shr 8) and 255) * (1 - t) + ((b shr 8) and 255) * t).toInt()
        val bl = ((a and 255) * (1 - t) + (b and 255) * t).toInt()
        return (r shl 16) or (g shl 8) or bl
    }

    private fun darker(a: Int, f: Float): Int {
        val r = (((a shr 16) and 255) * f).toInt()
        val g = (((a shr 8) and 255) * f).toInt()
        val b = ((a and 255) * f).toInt()
        return (r shl 16) or (g shl 8) or b
    }
}
