package com.ytkids.liste.car

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.ytkids.liste.R
import com.ytkids.liste.ui.AracRenk
import com.ytkids.liste.ui.Cubuk
import com.ytkids.liste.ui.Gorsel
import com.ytkids.liste.ui.IkonDugme
import com.ytkids.liste.ui.MP
import com.ytkids.liste.ui.Tema
import com.ytkids.liste.ui.WC
import com.ytkids.liste.ui.aracYuzeyi
import com.ytkids.liste.ui.flp
import com.ytkids.liste.ui.ikon
import com.ytkids.liste.ui.llp
import com.ytkids.liste.ui.olcu
import com.ytkids.liste.ui.rozet
import com.ytkids.liste.ui.tikla
import com.ytkids.liste.ui.yazi
import com.ytkids.liste.ui.yuvarla
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.KanalOge
import com.ytkids.liste.veri.VideoOge
import com.ytkids.liste.veri.dakikaYazi

/** Köşeleri yuvarlak küçük resim; resim gelene kadar koyu kutu görünür. */
fun Context.aracResmi(adres: String?, koseDp: Float): FrameLayout {
    val o = olcu()
    return FrameLayout(this).apply {
        background = Tema.duz(AracRenk.SECILI, koseDp, o.d)
        yuvarla(koseDp)
        val iv = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        addView(iv, flp(MP, MP))
        Gorsel.yukle(iv, adres)
    }
}

/**
 * Ana sayfa kartı: büyük resim, altında tam yazılan başlık ve "kanal · süre". Kartın her yeri dokunma alanıdır.
 * [devam] verilirse kaldığı yerden sürecek videodur: "Devam et" ve kalan süre yazar.
 */
@SuppressLint("ViewConstructor")
class AracVideoKarti(ctx: Context, video: VideoOge, resimDp: Int, ekle: (() -> Unit)?, etiket: String? = null, devam: Devam? = null)
    : LinearLayout(ctx) {
    class Devam(val oran: Float, val kalan: String)

    init {
        val o = ctx.olcu()
        orientation = VERTICAL
        isClickable = true
        val resim = ctx.aracResmi(video.buyukResim, 14f)
        val oran = devam?.oran ?: Depo.oran(video)
        if (oran != null && oran > 0) resim.addView(Cubuk(ctx, AracRenk.IZ, AracRenk.VURGU).apply { this.oran = oran },
            flp(MP, o.px(8), Gravity.BOTTOM))
        val rozet = if (devam != null) "Devam et" else etiket
        if (rozet != null) resim.addView(LinearLayout(ctx).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Tema.duz(AracRenk.ZEMIN, 10f, o.d)
            setPadding(o.px(if (devam != null) 8 else 12), o.px(5), o.px(14), o.px(6))
            if (devam != null) addView(ctx.ikon(R.drawable.ic_a_oynat, AracRenk.VURGU), llp(o.px(26), o.px(26), sag = o.px(4)))
            addView(ctx.yazi(rozet, if (devam != null) 21f else 18f, 600, AracRenk.YAZI))
        }, flp(WC, WC, Gravity.BOTTOM or Gravity.START, sol = o.px(10), alt = o.px(18)))
        if (ekle != null) resim.addView(IkonDugme(ctx, R.drawable.ic_a_ekle, "Ekle", ctx.aracYuzeyi(koseDp = 12f), dikey = false,
            boy = 21f, renk = AracRenk.YAZI, ikonDp = 28).apply { tikla(ekle) },
            flp(o.px(112), o.px(64), Gravity.TOP or Gravity.END, sag = o.px(8), ust = o.px(8)))
        addView(resim, llp(MP, o.px(resimDp)))

        addView(ctx.yazi(video.baslik, 23f, 600, AracRenk.YAZI, satir = 3).apply { setLineSpacing(0f, 1.06f) },
            llp(MP, WC, ust = o.px(10)))
        val alt = if (devam != null) listOf(video.kanal, devam.kalan) else listOf(video.kanal, dakikaYazi(video.sureSn), video.zaman)
        addView(ctx.yazi(alt.filter { it.isNotBlank() }.joinToString(" · "), 19f, 500, AracRenk.IKINCIL, satir = 2),
            llp(MP, WC, ust = o.px(5)))
    }
}

/** Kanal kutusu: simge, ad, video sayısı ve varsa "3 yeni". */
@SuppressLint("ViewConstructor")
class AracKanalKutusu(ctx: Context, kanal: KanalOge, yeni: Int, ekle: (() -> Unit)?) : LinearLayout(ctx) {
    init {
        val o = ctx.olcu()
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = ctx.aracYuzeyi()
        isClickable = true
        setPadding(o.px(16), 0, o.px(12), 0)
        addView(ctx.rozet(kanal.ad, Tema.renkFor(kanal.ad), 76, kanal.avatar), llp(o.px(76), o.px(76), sag = o.px(14)))
        val yazilar = LinearLayout(ctx).apply { orientation = VERTICAL }
        yazilar.addView(ctx.yazi(kanal.ad, 23f, 600, AracRenk.YAZI, satir = 2))
        val sayi = Depo.kanalVideolari(kanal.url).size.takeIf { it > 0 } ?: kanal.videoSayisi
        yazilar.addView(ctx.yazi(if (yeni > 0) "$yeni yeni video" else "$sayi video", 19f, if (yeni > 0) 600 else 500,
            if (yeni > 0) AracRenk.VURGU else AracRenk.IKINCIL), llp(MP, WC, ust = o.px(4)))
        addView(yazilar, llp(0, WC, 1f))
        if (ekle != null) addView(IkonDugme(ctx, R.drawable.ic_a_ekle, "Ekle", ctx.aracYuzeyi(AracRenk.SECILI, 12f), dikey = true,
            boy = 19f, renk = AracRenk.YAZI, ikonDp = 28).apply { tikla(ekle) }, llp(o.px(76), o.px(76), sol = o.px(8)))
    }
}

/** Bölümler sayfasındaki kutu: solda resim ya da simge, sağda ad ve altında kısa bilgi. */
@SuppressLint("ViewConstructor")
class AracBolumKutusu(ctx: Context, ad: String, bilgi: String?, resim: String?, ikon: Int?, secili: Boolean = false) : LinearLayout(ctx) {
    init {
        val o = ctx.olcu()
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = ctx.aracYuzeyi(secili = secili)
        isClickable = true
        setPadding(o.px(12), o.px(12), o.px(12), o.px(12))
        if (ikon != null) addView(FrameLayout(ctx).apply {
            background = Tema.duz(AracRenk.SECILI, 10f, o.d)
            addView(ctx.ikon(ikon, AracRenk.VURGU), flp(o.px(40), o.px(40), Gravity.CENTER))
        }, llp(o.px(76), MP, sag = o.px(14)))
        else if (resim != null) addView(ctx.aracResmi(resim, 10f), llp(o.px(142), MP, sag = o.px(14)))
        val yazilar = LinearLayout(ctx).apply { orientation = VERTICAL }
        yazilar.addView(ctx.yazi(ad, 23f, 600, AracRenk.YAZI, satir = 2))
        if (bilgi != null) yazilar.addView(ctx.yazi(bilgi, 19f, 500, AracRenk.IKINCIL), llp(MP, WC, ust = o.px(4)))
        addView(yazilar, llp(0, WC, 1f, sol = if (ikon == null && resim == null) o.px(8) else 0))
    }
}

/** Üstte simge, altta yazı: oynatıcı ve menü düğmeleri. */
fun Context.dikDugme(ikon: Int, ad: String, ana: Boolean = false, boy: Float = 20f, ikonDp: Int = 34, koseDp: Float = 14f, is_: () -> Unit): IkonDugme =
    IkonDugme(this, ikon, ad, aracYuzeyi(if (ana) AracRenk.VURGU else AracRenk.YUZEY, koseDp), dikey = true, boy = boy,
        renk = if (ana) AracRenk.VURGU_YAZI else AracRenk.YAZI, ikonDp = ikonDp).apply { tikla(is_) }

/** Simge ve yazı yan yana. */
fun Context.yanDugme(ikon: Int, ad: String, zemin: Int = AracRenk.YUZEY, boy: Float = 21f, ikonDp: Int = 30, is_: () -> Unit): IkonDugme =
    IkonDugme(this, ikon, ad, aracYuzeyi(zemin), dikey = false, boy = boy, renk = AracRenk.YAZI, ikonDp = ikonDp).apply { tikla(is_) }
