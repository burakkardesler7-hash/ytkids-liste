package com.ytkids.liste.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.ytkids.liste.veri.Renk
import com.ytkids.liste.veri.basHarfler

/** Ekranlarda ortak kullanılan küçük yapı taşları. Bütün ölçüler dp. */
class Olcu(val ctx: Context) {
    val d = ctx.resources.displayMetrics.density
    fun px(dp: Float) = (dp * d + .5f).toInt()
    fun px(dp: Int) = px(dp.toFloat())
}

fun Context.olcu() = Olcu(this)

fun Context.yazi(metin: CharSequence = "", boy: Float = 14f, kalinlik: Int = 600, renk: Int = Tema.BEYAZ,
                 satir: Int = 1): TextView = TextView(this).apply {
    text = metin
    setTextSize(TypedValue.COMPLEX_UNIT_DIP, boy)
    typeface = Tema.yazi(context, kalinlik)
    setTextColor(renk)
    includeFontPadding = false
    if (satir > 0) { maxLines = satir; ellipsize = TextUtils.TruncateAt.END }
}

fun lp(w: Int, h: Int) = ViewGroup.MarginLayoutParams(w, h)
fun llp(w: Int, h: Int, agirlik: Float = 0f, sol: Int = 0, ust: Int = 0, sag: Int = 0, alt: Int = 0) =
    LinearLayout.LayoutParams(w, h, agirlik).apply { setMargins(sol, ust, sag, alt) }
fun flp(w: Int, h: Int, yer: Int = Gravity.NO_GRAVITY, sol: Int = 0, ust: Int = 0, sag: Int = 0, alt: Int = 0) =
    FrameLayout.LayoutParams(w, h, yer).apply { setMargins(sol, ust, sag, alt) }

const val MP = ViewGroup.LayoutParams.MATCH_PARENT
const val WC = ViewGroup.LayoutParams.WRAP_CONTENT

fun View.yuvarla(koseDp: Float) {
    val r = koseDp * resources.displayMetrics.density
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, o: Outline) { o.setRoundRect(0, 0, view.width, view.height, r) }
    }
    clipToOutline = true
}

fun View.daire() {
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, o: Outline) { o.setOval(0, 0, view.width, view.height) }
    }
    clipToOutline = true
}

fun View.tikla(is_: () -> Unit) { isClickable = true; setOnClickListener { is_() } }

/** Metin + arka yüzey olan düğme. Basınca yüzey aşağı iner (metal yüzeylerde). */
@SuppressLint("ViewConstructor")
open class Dugme(ctx: Context, metin: String, yuzey: Drawable, boy: Float = 14f, renk: Int = Tema.BEYAZ, kalinlik: Int = 700)
    : FrameLayout(ctx) {
    val yazi: TextView = ctx.yazi(metin, boy, kalinlik, renk).apply { gravity = Gravity.CENTER }

    init {
        background = yuzey
        isClickable = true
        addView(yazi, flp(WC, WC, Gravity.CENTER,
            alt = if (yuzey is MetalYuzey) (3 * ctx.resources.displayMetrics.density).toInt() else 0))
    }

    fun yuzey(y: Drawable, renk: Int) { background = y; yazi.setTextColor(renk) }
}

/** Kanal ya da kişi için yuvarlak metal rozet (baş harfli). Resim varsa üstüne çizilir. */
fun Context.rozet(ad: String, renk: Renk, capDp: Int, resim: String? = null, harf: String = basHarfler(ad)): FrameLayout {
    val o = olcu()
    return FrameLayout(this).apply {
        background = if (aracMi) Tema.duz(AracRenk.SECILI, capDp / 2f, o.d) else Tema.metal(renk, capDp / 2f, o.d, kalinlik = false)
        daire()
        addView(yazi(harf, capDp * .36f, 700, if (aracMi) AracRenk.YAZI else Tema.yaziRengi(renk)).apply { gravity = Gravity.CENTER }, flp(MP, MP))
        if (!resim.isNullOrEmpty()) {
            val iv = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            addView(iv, flp(MP, MP))
            Gorsel.yukle(iv, resim)
        }
        layoutParams = lp(o.px(capDp), o.px(capDp))
    }
}

/** Satırlara bölünmüş ızgara (az sayıda öğe için; kaydırma dıştaki ScrollView'dadır). */
fun Context.izgara(ogeler: List<View>, sutun: Int, aralikDp: Int, satirAraligiDp: Int): LinearLayout {
    val o = olcu()
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        ogeler.chunked(sutun).forEachIndexed { i, parca ->
            val satir = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            for (j in 0 until sutun) {
                val v = parca.getOrNull(j) ?: View(context)
                satir.addView(v, llp(0, WC, 1f, sol = if (j == 0) 0 else o.px(aralikDp)))
            }
            addView(satir, llp(MP, WC, ust = if (i == 0) 0 else o.px(satirAraligiDp)))
        }
    }
}

fun Context.ikon(res: Int, renk: Int = Tema.BEYAZ): ImageView = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(renk)
    scaleType = ImageView.ScaleType.FIT_CENTER
}

/** İkon + yazı düğmesi. [dikey] ise ikon üstte (sol menü), değilse yan yana (hap düğmeler). */
@SuppressLint("ViewConstructor")
class IkonDugme(ctx: Context, res: Int?, metin: String, yuzey: Drawable?, dikey: Boolean,
                boy: Float = 13f, renk: Int = Tema.BEYAZ, ikonDp: Int = 20) : LinearLayout(ctx) {
    val yazi: TextView = ctx.yazi(metin, boy, 700, renk)
    val resim: ImageView? = res?.let { ctx.ikon(it, renk) }

    init {
        val o = ctx.olcu()
        orientation = if (dikey) VERTICAL else HORIZONTAL
        gravity = Gravity.CENTER
        background = yuzey
        isClickable = true
        resim?.let { addView(it, llp(o.px(ikonDp), o.px(ikonDp), sag = if (dikey || metin.isEmpty()) 0 else o.px(8), alt = if (dikey) o.px(3) else 0)) }
        yazi.gravity = Gravity.CENTER
        if (metin.isNotEmpty()) addView(yazi, llp(if (dikey) MP else WC, WC))
        val yan = if (dikey) o.px(2) else o.px(10)
        setPadding(yan, 0, yan, if (yuzey is MetalYuzey) o.px(3) else 0)
    }

    fun ayarla(res: Int?, metin: String) {
        res?.let { resim?.setImageResource(it) }
        yazi.text = metin
    }
}
