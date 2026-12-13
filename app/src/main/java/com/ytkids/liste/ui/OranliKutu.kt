package com.ytkids.liste.ui

import android.content.Context
import android.widget.FrameLayout

/** 16:9 kutu: verilen alana sığan en büyük 16:9 dikdörtgen. */
class OranliKutu(ctx: Context, private val en: Int = 16, private val boy: Int = 9) : FrameLayout(ctx) {
    override fun onMeasure(wSpec: Int, hSpec: Int) {
        var w = MeasureSpec.getSize(wSpec)
        var h = w * boy / en
        val maxH = MeasureSpec.getSize(hSpec)
        if (MeasureSpec.getMode(hSpec) != MeasureSpec.UNSPECIFIED && h > maxH) { h = maxH; w = h * en / boy }
        super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }
}
