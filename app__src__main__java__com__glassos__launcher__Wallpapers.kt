package com.glassos.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.io.File
import java.util.Random
import kotlin.math.max

object Wallpapers {

    class Def(val id: String, val en: String, val ru: String, val bg: IntArray, val blobs: IntArray) {
        val name: String get() = t(en, ru)
    }

    private fun c(v: Long): Int = v.toInt()

    val all: List<Def> = listOf(
        Def("aurora", "Aurora", "Аврора",
            intArrayOf(c(0xFF0B1030), c(0xFF143D6B)),
            intArrayOf(c(0xFF00E5B0), c(0xFF7C4DFF), c(0xFF2196F3))),
        Def("sunset", "Sunset", "Закат",
            intArrayOf(c(0xFF2B1055), c(0xFFD4506A)),
            intArrayOf(c(0xFFFF9A44), c(0xFFFF4E8A), c(0xFF7F5AF0))),
        Def("ocean", "Ocean", "Океан",
            intArrayOf(c(0xFF021B3B), c(0xFF0A6C8F)),
            intArrayOf(c(0xFF00D4FF), c(0xFF0066FF), c(0xFF7DF9FF))),
        Def("midnight", "Midnight", "Полночь",
            intArrayOf(c(0xFF05060F), c(0xFF1A1F3D)),
            intArrayOf(c(0xFF4B3FFF), c(0xFF00B7FF), c(0xFF8A2BE2))),
        Def("candy", "Candy", "Леденец",
            intArrayOf(c(0xFF3A1C71), c(0xFFFFAF7B)),
            intArrayOf(c(0xFFFF6FD8), c(0xFF6FE7FF), c(0xFFFFD86F))),
        Def("forest", "Forest", "Лес",
            intArrayOf(c(0xFF04201A), c(0xFF1E5B45)),
            intArrayOf(c(0xFF3DDC84), c(0xFF00B894), c(0xFFB8F29B))),
        Def("lava", "Lava", "Лава",
            intArrayOf(c(0xFF1A0505), c(0xFF5C0F0F)),
            intArrayOf(c(0xFFFF3D00), c(0xFFFF9100), c(0xFFFF1744))),
        Def("snow", "Snow", "Снег",
            intArrayOf(c(0xFFE8EEF8), c(0xFFB9CDE8)),
            intArrayOf(c(0xFFFFFFFF), c(0xFFA5C8FF), c(0xFFFFD1F0))),
        Def("classic", "Classic", "Классика",
            intArrayOf(c(0xFF000000), c(0xFF2A2A2E)),
            intArrayOf(c(0xFF3A3A42), c(0xFF55555F), c(0xFF2E2E36)))
    )

    fun byId(id: String): Def = all.firstOrNull { it.id == id } ?: all[0]

    fun render(def: Def, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, w * 0.45f, h.toFloat(), def.bg[0], def.bg[1], Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        val rnd = Random(def.id.hashCode().toLong())
        for (col in def.blobs) {
            val cx = w * (0.05f + 0.9f * rnd.nextFloat())
            val cy = h * (0.08f + 0.84f * rnd.nextFloat())
            val r = w * (0.6f + 0.55f * rnd.nextFloat())
            p.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(argb(205, col), argb(0, col)), null, Shader.TileMode.CLAMP
            )
            cv.drawCircle(cx, cy, r, p)
        }
        // small bright "bubbles" so the glass has something to refract
        for (i in 0 until 7) {
            val cx = w * rnd.nextFloat()
            val cy = h * rnd.nextFloat()
            val r = w * (0.06f + 0.14f * rnd.nextFloat())
            p.shader = RadialGradient(
                cx, cy, r,
                intArrayOf(argb(70, 0xFFFFFF), argb(0, 0xFFFFFF)), null, Shader.TileMode.CLAMP
            )
            cv.drawCircle(cx, cy, r, p)
        }
        return bmp
    }

    fun customFile(ctx: Context): File = File(ctx.filesDir, "wallpaper.jpg")

    fun loadCustom(ctx: Context, w: Int, h: Int): Bitmap? {
        val f = customFile(ctx)
        if (!f.exists()) return null
        val o = BitmapFactory.Options()
        o.inJustDecodeBounds = true
        BitmapFactory.decodeFile(f.path, o)
        var ss = 1
        while (o.outWidth / (ss * 2) >= w && o.outHeight / (ss * 2) >= h) ss *= 2
        val o2 = BitmapFactory.Options()
        o2.inSampleSize = ss
        val src = BitmapFactory.decodeFile(f.path, o2) ?: return null
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val scale = max(w / src.width.toFloat(), h / src.height.toFloat())
        val dw = src.width * scale
        val dh = src.height * scale
        cv.drawBitmap(src, null, RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
        src.recycle()
        return out
    }
}
