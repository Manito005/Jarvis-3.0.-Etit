package com.jarvis.assistant

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import kotlin.math.sin

// Botão flutuante da Etit. Modos: 0 desligada (vermelho), 1 ligada (verde), 2 ouvindo (amarelo), 3 pensando (azul)
class BubbleView(c: Context) : View(c) {
    var mode: Int = 1
        set(v) {
            field = v
            invalidate()
        }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f

    override fun onDraw(cv: Canvas) {
        super.onDraw(cv)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 4f
        val c = when (mode) {
            0 -> Color.parseColor("#FF5252")
            2 -> Color.parseColor("#FFB300")
            3 -> Color.parseColor("#40C4FF")
            else -> Color.parseColor("#00E676")
        }
        val animated = mode == 2 || mode == 3
        if (animated) t += 0.12f
        p.style = Paint.Style.FILL
        p.color = Color.parseColor("#E6050A14")
        cv.drawCircle(cx, cy, r, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 6f
        p.color = c
        cv.drawCircle(cx, cy, r - 3f + (if (animated) 3f * sin(t * 3f) else 0f), p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = r * 1.1f
        cv.drawText("E", cx, cy + p.textSize * 0.35f, p)
        if (mode == 0) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 7f
            cv.drawLine(cx - r * 0.6f, cy + r * 0.6f, cx + r * 0.6f, cy - r * 0.6f, p)
        }
        if (animated) postInvalidateOnAnimation()
    }
}
