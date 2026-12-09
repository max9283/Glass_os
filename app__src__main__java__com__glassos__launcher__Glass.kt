package com.glassos.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View
import android.widget.FrameLayout
import kotlin.math.max
import kotlin.math.min

/**
 * Shared "what is behind the glass" state: a small, blurred copy of the wallpaper.
 * Every GlassPanel draws the part of it that lies under itself, which gives a real
 * frosted-glass look on every Android version without RenderEffect.
 */
object Backdrop {
    var small: Bitmap? = null
    var sx = 0.1f
    var sy = 0.1f
    var mode = 0
    var tint = 35
    var corner = 1f
    var accent = 0xFF6FD3FF.toInt()

    fun configure(p: Prefs) {
        mode = p.glassMode
        tint = p.tint
        corner = p.corner / 100f
        accent = p.accent
    }

    fun rebuild(sharp: Bitmap, blur: Int) {
        val sw = max(16, sharp.width / 10)
        val sh = max(16, sharp.height / 10)
        val scaled = Bitmap.createScaledBitmap(sharp, sw, sh, true)
        val s = scaled.copy(Bitmap.Config.ARGB_8888, true)
        val r = (blur / 100f * 7f).toInt()
        if (r > 0) boxBlur(s, r)
        small = s
        sx = sw / sharp.width.toFloat()
        sy = sh / sharp.height.toFloat()
    }

    private fun boxBlur(bmp: Bitmap, r: Int) {
        val w = bmp.width
        val h = bmp.height
        val a = IntArray(w * h)
        bmp.getPixels(a, 0, w, 0, 0, w, h)
        val b = IntArray(w * h)
        for (n in 0 until 2) {
            pass(a, b, w, h, r, true)
            pass(b, a, w, h, r, false)
        }
        bmp.setPixels(a, 0, w, 0, 0, w, h)
    }

    private fun pass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horiz: Boolean) {
        val len = if (horiz) w else h
        val lines = if (horiz) h else w
        for (l in 0 until lines) {
            for (i in 0 until len) {
                var sa = 0
                var sr = 0
                var sg = 0
                var sb = 0
                var n = 0
                for (k in -r..r) {
                    val j = i + k
                    if (j < 0 || j >= len) continue
                    val p = if (horiz) src[l * w + j] else src[j * w + l]
                    sa += (p ushr 24) and 255
                    sr += (p shr 16) and 255
                    sg += (p shr 8) and 255
                    sb += p and 255
                    n++
                }
                val o = ((sa / n) shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                if (horiz) dst[l * w + i] = o else dst[i * w + l] = o
            }
        }
    }
}

/** A container that looks like a piece of liquid glass. */
class GlassPanel(ctx: Context, private val radiusDp: Float = 28f) : FrameLayout(ctx) {

    private val path = Path()
    private val loc = IntArray(2)
    private val src = Rect()
    private val dst = RectF()
    private val box = RectF()
    private val bg = Paint(Paint.FILTER_BITMAP_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val spot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        setWillNotDraw(false)
        val cm = ColorMatrix()
        cm.setSaturation(1.6f)
        bg.colorFilter = ColorMatrixColorFilter(cm)
        edge.style = Paint.Style.STROKE
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val wf = w.toFloat()
        val hf = h.toFloat()
        shine.shader = LinearGradient(0f, 0f, 0f, hf * 0.7f, argb(80, 0xFFFFFF), argb(0, 0xFFFFFF), Shader.TileMode.CLAMP)
        spot.shader = RadialGradient(wf * 0.18f, 0f, max(wf, hf) * 0.55f, argb(70, 0xFFFFFF), argb(0, 0xFFFFFF), Shader.TileMode.CLAMP)
        edge.shader = LinearGradient(
            0f, 0f, wf, hf,
            intArrayOf(argb(210, 0xFFFFFF), argb(30, 0xFFFFFF), argb(10, 0xFFFFFF), argb(130, 0xFFFFFF)),
            floatArrayOf(0f, 0.35f, 0.65f, 1f), Shader.TileMode.CLAMP
        )
        edge.strokeWidth = resources.displayMetrics.density * 1.2f
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val rad = min(radiusDp * resources.displayMetrics.density * Backdrop.corner, min(w, h) / 2f)
        path.reset()
        path.addRoundRect(0f, 0f, w, h, rad, rad, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(path)

        val bd = Backdrop.small
        if (bd != null) {
            getLocationOnScreen(loc)
            src.set(
                (loc[0] * Backdrop.sx).toInt(),
                (loc[1] * Backdrop.sy).toInt(),
                ((loc[0] + w) * Backdrop.sx).toInt() + 1,
                ((loc[1] + h) * Backdrop.sy).toInt() + 1
            )
            dst.set(0f, 0f, w, h)
            canvas.drawBitmap(bd, src, dst, bg)
        }

        val t = Backdrop.tint
        when (Backdrop.mode) {
            1 -> fill.color = argb(40 + (t * 1.5f).toInt(), 0x101018)
            2 -> fill.color = argb(25 + (t * 1.2f).toInt(), Backdrop.accent)
            else -> fill.color = argb(16 + (t * 1.1f).toInt(), 0xFFFFFF)
        }
        canvas.drawRect(0f, 0f, w, h, fill)
        canvas.drawRect(0f, 0f, w, h, shine)
        canvas.drawRect(0f, 0f, w, h, spot)
        canvas.restore()

        val half = edge.strokeWidth / 2f
        box.set(half, half, w - half, h - half)
        canvas.drawRoundRect(box, rad, rad, edge)
    }
}

/** Circular progress used by the system-stats widget. */
class RingView(ctx: Context, private val title: String) : View(ctx) {
    var pct = 0f
    var sub = ""

    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        track.style = Paint.Style.STROKE
        track.color = argb(70, 0xFFFFFF)
        track.strokeCap = Paint.Cap.ROUND
        arc.style = Paint.Style.STROKE
        arc.strokeCap = Paint.Cap.ROUND
        tp.color = 0xFFFFFFFF.toInt()
        tp.textAlign = Paint.Align.CENTER
    }

    fun set(p: Float, s: String) {
        pct = p.coerceIn(0f, 1f)
        sub = s
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val d = context.dpf(1f)
        val sw = 6f * d
        track.strokeWidth = sw
        arc.strokeWidth = sw
        arc.color = Backdrop.accent
        val ring = min(w - 16f * d, h - 38f * d)
        val cx = w / 2f
        val cy = 8f * d + ring / 2f
        val r = (ring - sw) / 2f
        rect.set(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(rect, 0f, 360f, false, track)
        c.drawArc(rect, -90f, 360f * pct, false, arc)

        tp.alpha = 255
        tp.textSize = 15f * d
        c.drawText("${(pct * 100).toInt()}%", cx, cy + 5f * d, tp)
        tp.textSize = 12f * d
        c.drawText(title, cx, cy + ring / 2f + 16f * d, tp)
        tp.alpha = 170
        tp.textSize = 10f * d
        c.drawText(sub, cx, cy + ring / 2f + 29f * d, tp)
    }
}

/** 3x3 dots "all apps" button. */
class DrawerIconView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        p.color = 0xFFFFFFFF.toInt()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val s = min(w, h)
        val step = s / 3.4f
        val r = step * 0.24f
        val ox = (w - step * 2f) / 2f
        val oy = (h - step * 2f) / 2f
        for (i in 0 until 3) {
            for (j in 0 until 3) {
                c.drawCircle(ox + i * step, oy + j * step, r, p)
            }
        }
    }
}
