package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class OrbView(c: Context) : View(c) {
    var theme: JTheme = Themes.list[0]
    var style: Int = 0
    var state: Int = 0 // 0 parado, 1 ouvindo, 2 pensando, 3 falando
    var level: Float = 0f // volume da voz (0..1)

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()
    private val hsv = FloatArray(3)
    private var t = 0f
    private var lv = 0f

    private fun alpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun hue(h: Float): Int {
        hsv[0] = ((h % 360f) + 360f) % 360f
        hsv[1] = 0.85f
        hsv[2] = 1f
        return Color.HSVToColor(hsv)
    }

    private fun c1(): Int = if (theme.rainbow) hue(t * 30f) else theme.c1
    private fun c2(): Int = if (theme.rainbow) hue(t * 30f + 140f) else theme.c2
    private fun col(i: Int): Int =
        if (theme.rainbow) hue(t * 30f + i * 55f) else if (i % 2 == 0) theme.c1 else theme.c2

    override fun onDraw(cv: Canvas) {
        super.onDraw(cv)
        t += when (state) { 1 -> 0.06f; 2 -> 0.16f; 3 -> 0.09f; else -> 0.025f }
        lv += (level - lv) * 0.25f
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.30f
        val base = when (state) { 1 -> 0.10f; 2 -> 0.05f; 3 -> 0.14f; else -> 0.03f }
        val k = 1f + (base + lv * 0.25f) * sin(t * 2f)
        when (style) {
            0 -> orb(cv, cx, cy, r * k)
            1 -> arc(cv, cx, cy, r)
            2 -> wave(cv, cx, cy, r, base)
            3 -> pulse(cv, cx, cy, r, k)
            4 -> particles(cv, cx, cy, r, k)
            5 -> galaxy(cv, cx, cy, r, k)
            6 -> holo(cv, cx, cy, r)
            7 -> hexa(cv, cx, cy, r, k)
            else -> radar(cv, cx, cy, r)
        }
        postInvalidateOnAnimation()
    }

    private fun glow(cv: Canvas, cx: Float, cy: Float, rad: Float) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, rad,
            intArrayOf(Color.WHITE, c1(), alpha(c2(), 0)),
            floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, rad, p)
        p.shader = null
    }

    private fun orb(cv: Canvas, cx: Float, cy: Float, r: Float) {
        p.style = Paint.Style.FILL
        p.shader = RadialGradient(cx, cy, r * 1.9f,
            intArrayOf(alpha(c1(), 90), alpha(c2(), 30), 0),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r * 1.9f, p)
        p.shader = RadialGradient(cx - r * 0.3f, cy - r * 0.3f, r * 1.2f,
            intArrayOf(Color.WHITE, c1(), c2()),
            floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 3f
        for (i in 1..3) {
            p.color = alpha(col(i), 150 - i * 35)
            cv.drawCircle(cx, cy, r * (1f + 0.22f * i + 0.05f * sin(t * 2f + i)), p)
        }
    }

    private fun arc(cv: Canvas, cx: Float, cy: Float, r: Float) {
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        for (i in 0..3) {
            val rr = r * (0.55f + 0.28f * i) * (1f + lv * 0.08f)
            p.strokeWidth = 6f + i * 2f
            p.color = col(i)
            rect.set(cx - rr, cy - rr, cx + rr, cy + rr)
            val dir = if (i % 2 == 0) 1f else -1f
            val a0 = dir * t * 40f * (i + 1)
            cv.drawArc(rect, a0, 80f + 40f * i, false, p)
            cv.drawArc(rect, a0 + 180f, 60f + 30f * i, false, p)
        }
        glow(cv, cx, cy, r * 0.6f * (1f + 0.08f * sin(t * 3f) + lv * 0.2f))
    }

    private fun wave(cv: Canvas, cx: Float, cy: Float, r: Float, base: Float) {
        p.shader = null
        p.style = Paint.Style.FILL
        val n = 21
        val w = r * 2.6f / n
        val maxH = r * 1.6f
        val amp = when (state) { 1 -> 0.7f; 2 -> 0.5f; 3 -> 1f; else -> 0.12f } + lv
        for (i in 0 until n) {
            val x = cx - r * 1.3f + i * w + w / 2f
            val h = maxH * (0.1f + amp * abs(sin(t * 2.2f + i * 0.55f)) * (0.5f + 0.5f * abs(cos(t * 1.3f + i * 0.3f))))
            p.color = col(i)
            rect.set(x - w * 0.3f, cy - h / 2f, x + w * 0.3f, cy + h / 2f)
            cv.drawRoundRect(rect, w * 0.3f, w * 0.3f, p)
        }
    }

    private fun pulse(cv: Canvas, cx: Float, cy: Float, r: Float, k: Float) {
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        for (i in 0..3) {
            val ph = (t * 0.4f + i * 0.25f) % 1f
            p.color = alpha(col(i), ((1f - ph) * 230f).toInt())
            cv.drawCircle(cx, cy, r * (0.5f + 1.5f * ph), p)
        }
        glow(cv, cx, cy, r * 0.55f * k)
    }

    private fun particles(cv: Canvas, cx: Float, cy: Float, r: Float, k: Float) {
        p.shader = null
        p.style = Paint.Style.FILL
        for (i in 0 until 70) {
            val dir = if (i % 2 == 0) 1f else -1f
            val a = t * (0.35f + (i % 5) * 0.12f) * dir + i * 2.399f
            val rr = r * (0.55f + 1.15f * ((i * 37) % 100) / 100f) * (1f + 0.08f * sin(t * 2f + i))
            val x = cx + rr * cos(a) * k
            val y = cy + rr * sin(a) * 0.9f * k
            p.color = alpha(col(i), 210)
            cv.drawCircle(x, y, 3f + (i % 4) * 2f + lv * 6f, p)
        }
        glow(cv, cx, cy, r * 0.4f * k)
    }

    private fun galaxy(cv: Canvas, cx: Float, cy: Float, r: Float, k: Float) {
        p.shader = null
        p.style = Paint.Style.FILL
        for (arm in 0..2) {
            for (j in 0 until 44) {
                val u = j / 44f
                val ang = u * 6.5f + t * 0.5f + arm * 2.094f
                val rr = r * (0.25f + 1.45f * u) * k
                val x = cx + rr * cos(ang)
                val y = cy + rr * sin(ang) * 0.6f
                p.color = alpha(col(arm), (240f - 170f * u).toInt())
                cv.drawCircle(x, y, 2f + (1f - u) * 5f + lv * 3f, p)
            }
        }
        glow(cv, cx, cy, r * 0.4f * k)
    }

    private fun holo(cv: Canvas, cx: Float, cy: Float, r: Float) {
        val rad = r * 1.2f * (1f + lv * 0.15f)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.5f
        for (i in -2..2) {
            val f = i / 3f
            val w = rad * sqrt(1f - f * f)
            val y = cy + rad * f
            p.color = alpha(col(i + 2), 190)
            rect.set(cx - w, y - w * 0.22f, cx + w, y + w * 0.22f)
            cv.drawOval(rect, p)
        }
        for (m in 0..3) {
            val a = t * 0.6f + m * 0.785f
            val w = rad * abs(cos(a))
            p.color = alpha(col(m), 170)
            rect.set(cx - w, cy - rad, cx + w, cy + rad)
            cv.drawOval(rect, p)
        }
        val sy = cy + rad * sin(t * 1.3f)
        p.color = alpha(c1(), 220)
        p.strokeWidth = 4f
        cv.drawLine(cx - rad, sy, cx + rad, sy, p)
    }

    private fun hexa(cv: Canvas, cx: Float, cy: Float, r: Float, k: Float) {
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeJoin = Paint.Join.ROUND
        for (layer in 0..3) {
            val rr = r * (0.45f + 0.34f * layer) * (1f + 0.04f * sin(t * 2f + layer)) * k
            val dir = if (layer % 2 == 0) 1f else -1f
            val rot = t * 0.5f * dir + layer * 0.3f
            path.reset()
            for (v in 0..5) {
                val a = rot + v * 1.0472f
                val x = cx + rr * cos(a)
                val y = cy + rr * sin(a)
                if (v == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            p.strokeWidth = 4f + layer
            p.color = alpha(col(layer), 230)
            cv.drawPath(path, p)
        }
        glow(cv, cx, cy, r * 0.35f * k)
    }

    private fun radar(cv: Canvas, cx: Float, cy: Float, r: Float) {
        val rad = r * 1.5f
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.color = alpha(c1(), 120)
        for (i in 1..3) cv.drawCircle(cx, cy, rad * i / 3f, p)
        cv.drawLine(cx - rad, cy, cx + rad, cy, p)
        cv.drawLine(cx, cy - rad, cx, cy + rad, p)
        p.style = Paint.Style.FILL
        cv.save()
        cv.rotate((t * 70f) % 360f, cx, cy)
        p.shader = SweepGradient(cx, cy, intArrayOf(0, 0, alpha(c1(), 200)), floatArrayOf(0f, 0.7f, 1f))
        cv.drawCircle(cx, cy, rad, p)
        p.shader = null
        cv.restore()
        for (i in 0 until 6) {
            val a = i * 1.7f
            val d = rad * (0.3f + 0.6f * ((i * 53) % 100) / 100f)
            p.color = alpha(col(i), (120f + 120f * sin(t * 3f + i)).toInt())
            cv.drawCircle(cx + d * cos(a), cy + d * sin(a), 7f + lv * 8f, p)
        }
    }
}
