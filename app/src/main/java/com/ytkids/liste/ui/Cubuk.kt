package com.ytkids.liste.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/** İnce ilerleme çizgisi (dolu kısım kırmızı ya da verilen renk, yarı saydam zemin). */
class Cubuk(ctx: Context, private val zemin: Int = Color.argb(70, 255, 255, 255),
            private val dolu: Int = Tema.KIRMIZI) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var oran = 0f
        set(v) { val y = v.coerceIn(0f, 1f); if (y != field) { field = y; invalidate() } }

    override fun onDraw(c: Canvas) {
        val r = height / 2f
        p.color = zemin
        c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
        p.color = dolu
        if (oran > 0) c.drawRoundRect(0f, 0f, width * oran, height.toFloat(), r, r, p)
    }
}
