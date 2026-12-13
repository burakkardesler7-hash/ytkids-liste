package com.ytkids.liste.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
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
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.KanalOge
import com.ytkids.liste.veri.Renk
import com.ytkids.liste.veri.VideoOge
import com.ytkids.liste.veri.basHarfler
import com.ytkids.liste.veri.sureYazi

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
class Dugme(ctx: Context, metin: String, yuzey: Drawable, boy: Float = 14f, renk: Int = Tema.BEYAZ, kalinlik: Int = 700)
    : FrameLayout(ctx) {
    val yazi: TextView = ctx.yazi(metin, boy, kalinlik, renk).apply { gravity = Gravity.CENTER }

    init {
        background = yuzey
        isClickable = true
        addView(yazi, flp(WC, WC, Gravity.CENTER, alt = (3 * ctx.resources.displayMetrics.density).toInt()))
    }

    fun yuzey(y: Drawable, renk: Int) { background = y; yazi.setTextColor(renk) }
}

/** Kanal ya da kişi için yuvarlak metal rozet (baş harfli). Resim varsa üstüne çizilir. */
fun Context.rozet(ad: String, renk: Renk, capDp: Int, resim: String? = null, harf: String = basHarfler(ad)): FrameLayout {
    val o = olcu()
    return FrameLayout(this).apply {
        background = Tema.metal(renk, capDp / 2f, o.d, kalinlik = false)
        daire()
        addView(yazi(harf, capDp * .36f, 700, Tema.yaziRengi(renk)).apply { gravity = Gravity.CENTER }, flp(MP, MP))
        if (!resim.isNullOrEmpty()) {
            val iv = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            addView(iv, flp(MP, MP))
            Gorsel.yukle(iv, resim)
        }
        layoutParams = lp(o.px(capDp), o.px(capDp))
    }
}

/**
 * YouTube benzeri video kartı: küçük resim (süre rozeti, izleme çubuğu, isteğe bağlı "+ Ekle"),
 * altında kanal dairesi, başlık ve "kanal · ne zaman".
 */
@SuppressLint("ViewConstructor")
class VideoKarti(ctx: Context, val video: VideoOge, resimDp: Int, ekle: (() -> Unit)?, etiket: String? = null)
    : LinearLayout(ctx) {
    init {
        val o = ctx.olcu()
        orientation = VERTICAL
        isClickable = true
        val renk = Tema.renkFor(video.kanal.ifEmpty { video.id })
        val resim = FrameLayout(ctx).apply {
            background = Tema.metal(renk, 14f, o.d, kalinlik = false)
            yuvarla(14f)
            elevation = o.px(4).toFloat()
        }
        val iv = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        resim.addView(iv, flp(MP, MP))
        Gorsel.yukle(iv, video.kucukResim)
        sureYazi(video.sureSn).takeIf { it.isNotEmpty() }?.let {
            resim.addView(ctx.yazi(it, 11f, 700).apply {
                background = Tema.duz(Color.argb(184, 0, 0, 0), 6f, o.d)
                setPadding(o.px(6), o.px(3), o.px(6), o.px(3))
            }, flp(WC, WC, Gravity.BOTTOM or Gravity.END, sag = o.px(8), alt = o.px(8)))
        }
        Depo.oran(video)?.let { oran ->
            resim.addView(View(ctx).apply { setBackgroundColor(Color.argb(90, 255, 255, 255)) },
                flp(MP, o.px(4), Gravity.BOTTOM))
            resim.addView(object : View(ctx) {
                override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((MeasureSpec.getSize(w) * oran).toInt(), MeasureSpec.getSize(h))
            }.apply { setBackgroundColor(Tema.KIRMIZI) }, flp(MP, o.px(4), Gravity.BOTTOM))
        }
        if (ekle != null) {
            resim.addView(Dugme(ctx, "+ Ekle", Tema.metal(Renk.SARI, 9f, o.d), 12f, Tema.SARI_YAZI).apply {
                setPadding(o.px(14), 0, o.px(14), 0); tikla(ekle)
            }, flp(WC, o.px(36), Gravity.TOP or Gravity.START, sol = o.px(8), ust = o.px(8)))
        }
        if (etiket != null) {
            resim.addView(ctx.yazi(etiket, 10f, 700, Tema.SARI_YAZI).apply {
                background = Tema.metal(Renk.SARI, 6f, o.d, kalinlik = false)
                setPadding(o.px(6), o.px(3), o.px(6), o.px(3))
            }, flp(WC, WC, Gravity.TOP or Gravity.END, sag = o.px(8), ust = o.px(8)))
        }
        addView(resim, llp(MP, o.px(resimDp)))

        val alt = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.TOP }
        alt.addView(ctx.rozet(video.kanal.ifEmpty { "?" }, renk, 30), llp(o.px(30), o.px(30), sag = o.px(8)))
        val yazilar = LinearLayout(ctx).apply { orientation = VERTICAL }
        yazilar.addView(ctx.yazi(video.baslik, 14f, 700))
        val ikinci = listOf(video.kanal, video.zaman).filter { it.isNotBlank() }.joinToString(" · ")
        yazilar.addView(ctx.yazi(ikinci, 12f, 500, Tema.IKINCIL), llp(WC, WC, ust = o.px(3)))
        alt.addView(yazilar, llp(0, WC, 1f))
        addView(alt, llp(MP, WC, ust = o.px(10)))
    }
}

/** Kanallarım kutusu: büyük yuvarlak simge, ad, video sayısı, "N yeni" rozeti. */
@SuppressLint("ViewConstructor")
class KanalKutusu(ctx: Context, kanal: KanalOge, yeni: Int, ekle: (() -> Unit)?) : FrameLayout(ctx) {
    init {
        val o = ctx.olcu()
        background = Tema.gri(16f, o.d)
        isClickable = true
        val ic = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        ic.addView(ctx.rozet(kanal.ad, Tema.renkFor(kanal.ad), 88, kanal.avatar), llp(o.px(88), o.px(88)))
        ic.addView(ctx.yazi(kanal.ad, 15f, 700).apply { gravity = Gravity.CENTER }, llp(WC, WC, ust = o.px(12)))
        val sayi = Depo.kanalVideolari(kanal.url).size.takeIf { it > 0 } ?: kanal.videoSayisi
        ic.addView(ctx.yazi(if (kanal.listeMi) "Oynatma listesi · $sayi video" else "$sayi video", 12f, 500, Tema.IKINCIL),
            llp(WC, WC, ust = o.px(4)))
        addView(ic, flp(MP, WC, Gravity.CENTER, alt = o.px(4)))
        if (yeni > 0) addView(ctx.yazi("$yeni yeni", 12f, 700).apply {
            background = Tema.duz(Tema.KIRMIZI, 11f, o.d); setPadding(o.px(10), o.px(4), o.px(10), o.px(4))
        }, flp(WC, WC, Gravity.TOP or Gravity.END, sag = o.px(10), ust = o.px(10)))
        if (ekle != null) addView(Dugme(ctx, "+ Ekle", Tema.metal(Renk.SARI, 9f, o.d), 12f, Tema.SARI_YAZI).apply {
            setPadding(o.px(12), 0, o.px(12), 0); tikla(ekle)
        }, flp(WC, o.px(36), Gravity.TOP or Gravity.START, sol = o.px(10), ust = o.px(10)))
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
