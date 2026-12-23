package com.ytkids.liste.car

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ytkids.liste.Oynatma
import com.ytkids.liste.R
import com.ytkids.liste.ui.Cubuk
import com.ytkids.liste.ui.Dugme
import com.ytkids.liste.ui.IkonDugme
import com.ytkids.liste.ui.KanalKutusu
import com.ytkids.liste.ui.Klavye
import com.ytkids.liste.ui.MP
import com.ytkids.liste.ui.OranliKutu
import com.ytkids.liste.ui.Tema
import com.ytkids.liste.ui.VideoKarti
import com.ytkids.liste.ui.WC
import com.ytkids.liste.ui.daire
import com.ytkids.liste.ui.eklePaneli
import com.ytkids.liste.ui.flp
import com.ytkids.liste.ui.hizPaneli
import com.ytkids.liste.ui.hizYazi
import com.ytkids.liste.ui.ikon
import com.ytkids.liste.ui.izgara
import com.ytkids.liste.ui.llp
import com.ytkids.liste.ui.olcu
import com.ytkids.liste.ui.pinPaneli
import com.ytkids.liste.ui.rozet
import com.ytkids.liste.ui.tikla
import com.ytkids.liste.ui.yazi
import com.ytkids.liste.ui.yuvarla
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.GenelAkis
import com.ytkids.liste.veri.KanalOge
import com.ytkids.liste.veri.Kisi
import com.ytkids.liste.veri.Renk
import com.ytkids.liste.veri.Sira
import com.ytkids.liste.veri.VideoOge
import com.ytkids.liste.veri.YtKaynak
import com.ytkids.liste.veri.sureYazi

/**
 * Araç ekranının tamamı (tasarım rehberi 2-9). Android Auto yüzeyindeki sanal ekranda çizilir;
 * dokunma ve kaydırma CarSurfaceRenderer'dan gelir. YouTube oynatıcısı [webKap] içindedir ve
 * oynatıcı, küçük oynatıcı ya da geniş ekran alanının üstüne taşınır.
 */
@SuppressLint("ViewConstructor")
class AracArayuz(ctx: Context, private val sesli: SesliArama?) : FrameLayout(ctx), Depo.Dinleyici, Oynatma.Dinleyici {

    enum class Mod { KIM, ANA, OYNATICI, GENIS }
    enum class Sekme { ANASAYFA, KANALLAR, KANAL_ICI, SECTIKLERIM, ARA }

    private val o = ctx.olcu()
    private val genislikDp get() = resources.displayMetrics.widthPixels / o.d

    private var kisi: Kisi? = null
    private var mod = Mod.KIM
    private var sekme = Sekme.ANASAYFA
    private var bolum: String? = null
    private var karisik = false

    private var acikKanal: KanalOge? = null
    private var kanalSira = 0
    private var kanalListesi: List<VideoOge> = emptyList()
    private var kanalDevam: (() -> YtKaynak.Sayfa)? = null
    private var kanalYukleniyor = false

    private var genelListe: List<VideoOge> = emptyList()
    private var genelDevam: (() -> YtKaynak.Sayfa)? = null
    private var genelYukleniyor = false
    private var genelSorgu: String? = null
    private var genelHata = false

    private var aramaMetni = ""
    private var aramaSonuc: List<VideoOge>? = null
    private var aramaDevam: (() -> YtKaynak.Sayfa)? = null
    private var aramaYukleniyor = false
    private var klavyeAcik = false
    private var dinliyor = false
    private var aramaYazisi: TextView? = null

    /**
     * Araç gidiyor mu? null: hız okunamıyor. O zaman kendi klavyemiz açılmaz; Android Auto'nun arama
     * ekranı açılır ([aaKlavyesi]), klavyeye araç duruyorsa Android Auto kendisi izin verir.
     */
    var gidiyor: Boolean? = null
        set(v) { if (field != v) { field = v; if (v != false) klavyeAcik = false; if (mod == Mod.ANA && sekme == Sekme.ARA) ciz() } }

    /** Android Auto'nun kendi arama ekranını açar; telefondaki denemede yoktur. */
    var aaKlavyesi: ((Kisi) -> Unit)? = null

    private val ekranKatmani = FrameLayout(ctx)
    val webKap = FrameLayout(ctx)
    private val videoUstu = FrameLayout(ctx)
    private val pencereKatmani = FrameLayout(ctx)
    private val bildirimYazisi: TextView

    private var kaydirici: ScrollView? = null
    private var kaydirmaYeri = mutableMapOf<String, Int>()
    private var videoHedefi: View? = null
    private var hedefKose = 0f
    private val ilerlemeler = mutableListOf<Cubuk>()
    private val oynatDugmeleri = mutableListOf<(Boolean) -> Unit>()
    private val zamanYazilari = mutableListOf<TextView>()
    private var cizilenVideo: String? = null
    private var cizilenSiraBoyu = -1
    private var kaydirmaBirikimi = 0f
    private val ustuGizle = Runnable { ustuGorunur(false) }
    // Ana sayfada bir anda en çok bu kadar kart çizilir; aşağı kaydırdıkça artar
    private var gosterilen = SAYFA_KART
    private var gosterilenAnahtar = ""
    // Kullanıcı dokunurken/kaydırırken ekranı baştan çizmeyiz (takılma ve kaçan dokunma olmasın)
    private var sonEtkilesim = 0L
    private val depoCiz = object : Runnable {
        override fun run() {
            val bekle = 1500 - (SystemClock.uptimeMillis() - sonEtkilesim)
            if (bekle > 0) { postDelayed(this, bekle); return }
            if (mod == Mod.ANA || mod == Mod.KIM) ciz()
        }
    }

    init {
        background = Tema.aracZemini(o.d)
        addView(ekranKatmani, flp(MP, MP))
        webKap.setBackgroundColor(Color.BLACK)
        addView(webKap, flp(1, 1, Gravity.TOP or Gravity.START))
        addView(videoUstu, flp(1, 1, Gravity.TOP or Gravity.START))
        pencereKatmani.setBackgroundColor(Color.argb(150, 0, 0, 0))
        pencereKatmani.visibility = GONE
        pencereKatmani.tikla { pencereKapat() }
        addView(pencereKatmani, flp(MP, MP))
        bildirimYazisi = ctx.yazi("", 15f, 700, satir = 2).apply {
            background = Tema.duz(Color.argb(235, 20, 23, 26), 22f, o.d)
            setPadding(o.px(22), o.px(12), o.px(22), o.px(12))
            gravity = Gravity.CENTER
            visibility = GONE
            elevation = o.px(20).toFloat()
        }
        addView(bildirimYazisi, flp(WC, WC, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, alt = o.px(28)))
        viewTreeObserver.addOnGlobalLayoutListener { konumla() }

        // Son izleyen çocuk hatırlanır: doğrudan onun ana sayfası açılır (Genel her seferinde PIN ister).
        post { Depo.sonKisi?.takeIf { !it.genelMi }?.let { kisiSec(it) } ?: ciz() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        Depo.dinle(this); Oynatma.dinle(this)
    }

    override fun onDetachedFromWindow() {
        Depo.birak(this); Oynatma.birak(this); GenelAkis.kapat(this)
        removeCallbacks(ustuGizle); removeCallbacks(depoCiz)
        super.onDetachedFromWindow()
    }

    /** Kanallar tek tek yüklenirken art arda gelen haberleri birleştirip tek kez çizer. */
    override fun depoDegisti() { removeCallbacks(depoCiz); postDelayed(depoCiz, 600) }

    override fun oynatmaDegisti() {
        Oynatma.sonHata?.let { if (it != sonGosterilenHata) { sonGosterilenHata = it; bildir(it) } }
        val v = Oynatma.simdiki
        val miniDegisti = (mod == Mod.ANA) && ((v == null) != (cizilenVideo == null))
        if (v?.id != cizilenVideo || Oynatma.sira.size != cizilenSiraBoyu || miniDegisti) {
            if (v == null && (mod == Mod.OYNATICI || mod == Mod.GENIS)) mod = Mod.ANA
            ciz(); return
        }
        dinamikGuncelle()
    }
    private var sonGosterilenHata: String? = null

    // ======================= Dış girişler (Android Auto'dan) =======================

    fun dokun(x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        sonEtkilesim = t
        val d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val u = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0)
        dispatchTouchEvent(d); dispatchTouchEvent(u)
        d.recycle(); u.recycle()
    }

    /** [dy] > 0: parmak yukarı (içerik aşağı kayar). */
    fun kaydir(dy: Float) {
        sonEtkilesim = SystemClock.uptimeMillis()
        if (pencereKatmani.visibility == VISIBLE) return
        when (mod) {
            Mod.ANA -> kaydirici?.scrollBy(0, dy.toInt())
            Mod.OYNATICI -> {
                kaydirmaBirikimi += dy
                if (kaydirmaBirikimi < -o.px(60)) { kaydirmaBirikimi = 0f; kucult() }
            }
            else -> {}
        }
    }

    fun firlat(vy: Float) {
        sonEtkilesim = SystemClock.uptimeMillis()
        if (mod == Mod.ANA && pencereKatmani.visibility != VISIBLE) kaydirici?.fling(-vy.toInt())
        if (mod == Mod.OYNATICI && vy > o.px(800)) kucult()
    }

    /** Geri tuşu / AA geri: bir üst duruma döner. */
    fun geri(): Boolean {
        when {
            pencereKatmani.visibility == VISIBLE -> pencereKapat()
            mod == Mod.GENIS -> { mod = Mod.OYNATICI; ciz() }
            mod == Mod.OYNATICI -> kucult()
            mod == Mod.ANA && sekme == Sekme.KANAL_ICI -> { sekme = Sekme.KANALLAR; ciz() }
            mod == Mod.ANA && sekme != Sekme.ANASAYFA -> { sekme = Sekme.ANASAYFA; ciz() }
            else -> return false
        }
        return true
    }

    /** Telefondaki önizleme ve ekran görüntüsü denemesi için: kişiyi, sekmeyi ve ekranı doğrudan açar. */
    fun deneme(k: Kisi, sekmeAdi: String?, ekran: String?) {
        // PIN belirlenmişse Genel'e yine PIN'le girilir (dışarıdan gelen istekle kilit aşılmasın)
        if (k.genelMi && Depo.pin.belirliMi) { mod = Mod.KIM; ciz(); kisiyeGir(k); return }
        kisiSec(k)
        Sekme.entries.firstOrNull { it.name == sekmeAdi }?.let { s ->
            if (s == Sekme.KANAL_ICI) Depo.kanallar(k).firstOrNull()?.let { kanalAc(it) } else sekmeAc(s)
        }
        when (ekran) {
            "oynatici", "genis", "hiz" -> {
                val l = Depo.anaSayfa(k)
                if (l.isNotEmpty()) { Oynatma.baslat(k, l, 0); mod = if (ekran == "genis") Mod.GENIS else Mod.OYNATICI; ciz() }
                if (ekran == "hiz") pencereAc(context.hizPaneli(::pencereKapat))
            }
            "pin" -> { mod = Mod.KIM; ciz(); kisiyeGir(Kisi.GENEL) }
            "ekle" -> Depo.anaSayfa(Kisi.OYKU).firstOrNull()?.let { pencereAc(context.eklePaneli(it, null, ::pencereKapat, ::bildir)) }
            "kim" -> { mod = Mod.KIM; ciz() }
        }
    }

    // ======================= Durum değişimleri =======================

    private fun kisiSec(k: Kisi) {
        Oynatma.kisiDegisti(k)
        kisi = k
        Depo.sonKisi = k
        mod = Mod.ANA; sekme = Sekme.ANASAYFA; bolum = null; karisik = false
        acikKanal = null; aramaMetni = ""; aramaSonuc = null; klavyeAcik = false
        genelListe = emptyList(); genelSorgu = null
        if (k.genelMi) {
            // Her girişte yeni karışım, baştan
            gosterilenAnahtar = ""
            kaydirmaYeri.remove(kaydirmaAnahtari())
            kaydirici = null
            GenelAkis.ac(this, { removeCallbacks(depoCiz); post(depoCiz) }) {
                if (kisi?.genelMi == true) bildir(if (GenelAkis.liste.isEmpty()) "YouTube'a ulaşılamadı. İnternet bağlantısını kontrol et"
                    else "YouTube'a ulaşılamadı, kayıtlı öneriler gösteriliyor")
            }
        } else GenelAkis.kapat(this)
        Depo.kanallariTazele(k)
        if (!k.genelMi && Oynatma.simdiki == null) Oynatma.hazirla(k, Depo.anaSayfa(k), Depo.sonVideo(k))
        ciz()
    }

    private fun videoAc(liste: List<VideoOge>, i: Int) {
        val k = kisi ?: return
        Oynatma.baslat(k, liste, i)
        mod = Mod.OYNATICI
        ciz()
    }

    private fun kucult() { mod = Mod.ANA; ciz() }

    private fun sekmeAc(s: Sekme) {
        sekme = s
        if (s != Sekme.ARA) klavyeAcik = false
        ciz()
    }

    fun bildir(m: String) {
        bildirimYazisi.text = m
        bildirimYazisi.visibility = VISIBLE
        bildirimYazisi.removeCallbacks(bildirimGizle)
        bildirimYazisi.postDelayed(bildirimGizle, 2800)
    }
    private val bildirimGizle = Runnable { bildirimYazisi.visibility = GONE }

    private fun pencereAc(v: View) {
        pencereKatmani.removeAllViews()
        pencereKatmani.addView(v)
        pencereKatmani.visibility = VISIBLE
        removeCallbacks(ustuGizle)
    }

    private fun pencereKapat() {
        pencereKatmani.removeAllViews()
        pencereKatmani.visibility = GONE
    }

    // ======================= Çizim =======================

    private fun ciz() {
        removeCallbacks(depoCiz)
        kaydirici?.let { kaydirmaYeri[kaydirmaAnahtari()] = it.scrollY }
        ekranKatmani.removeAllViews()
        ilerlemeler.clear(); oynatDugmeleri.clear(); zamanYazilari.clear()
        videoUstu.removeAllViews()
        kaydirici = null
        videoHedefi = null
        cizilenVideo = Oynatma.simdiki?.id
        cizilenSiraBoyu = Oynatma.sira.size
        kaydirmaBirikimi = 0f
        val v = when (mod) {
            Mod.KIM -> kimEkrani()
            Mod.ANA -> anaKabuk()
            Mod.OYNATICI -> oynaticiEkrani()
            Mod.GENIS -> genisEkran()
        }
        ekranKatmani.addView(v, flp(MP, MP))
        kaydirici?.let { s -> kaydirmaYeri[kaydirmaAnahtari()]?.let { y -> s.post { s.scrollTo(0, y) } } }
        dinamikGuncelle()
        requestLayout()
    }

    private fun kaydirmaAnahtari() = "${kisi?.id}/$sekme/$bolum/${acikKanal?.url}/$kanalSira"

    /** Oynatıcıyı (WebView) hedef alanın üstüne taşır. */
    private fun konumla() {
        val h = videoHedefi
        val r = Rect()
        if (h != null && h.isAttachedToWindow && h.width > 0) {
            h.getDrawingRect(r)
            offsetDescendantRectToMyCoords(h, r)
        }
        listOf(webKap, videoUstu).forEach { v ->
            val lp = v.layoutParams as LayoutParams
            val w = if (r.isEmpty) 1 else r.width(); val hh = if (r.isEmpty) 1 else r.height()
            if (lp.width != w || lp.height != hh || lp.leftMargin != r.left || lp.topMargin != r.top) {
                lp.width = w; lp.height = hh; lp.leftMargin = r.left; lp.topMargin = r.top
                v.layoutParams = lp
            }
        }
        webKap.visibility = if (r.isEmpty) INVISIBLE else VISIBLE
        videoUstu.visibility = if (r.isEmpty) GONE else VISIBLE
        if (webKap.tag != hedefKose) { webKap.tag = hedefKose; webKap.yuvarla(hedefKose) }
    }

    private fun dinamikGuncelle() {
        val oran = if (Oynatma.sure > 0) (Oynatma.konum / Oynatma.sure).toFloat() else 0f
        ilerlemeler.forEach { it.oran = oran }
        oynatDugmeleri.forEach { it(Oynatma.oynuyor) }
        val z = "${sureYazi(Oynatma.konum.toInt()).ifEmpty { "0:00" }} / ${sureYazi(Oynatma.sure.toInt()).ifEmpty { "–" }}"
        zamanYazilari.forEach { t -> t.text = if (t.tag == "konum") sureYazi(Oynatma.konum.toInt()).ifEmpty { "0:00" }
            else if (t.tag == "sure") sureYazi(Oynatma.sure.toInt()) else z }
    }

    // ---------- 2. Kim izliyor? ----------

    private fun kimEkrani(): View {
        val c = context
        val kok = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        kok.addView(c.yazi("Kim izliyor?", 30f, 800), llp(WC, WC, alt = o.px(28)))
        val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val yukseklikDp = (resources.displayMetrics.heightPixels / o.d - 190).coerceIn(200f, 300f)
        val kartGenDp = minOf(220f, (genislikDp - 160) / 4)
        Kisi.entries.forEachIndexed { i, k ->
            val kart = FrameLayout(c).apply { background = Tema.metal(k.renk, 28f, o.d); tikla { kisiyeGir(k) } }
            val ic = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            val daire = FrameLayout(c).apply {
                background = Tema.duz(Color.argb(56, 255, 255, 255), 55f, o.d); daire()
                addView(c.yazi(k.harf, 46f, 700, Tema.yaziRengi(k.renk)).apply { gravity = Gravity.CENTER }, flp(MP, MP))
            }
            ic.addView(daire, llp(o.px(110), o.px(110)))
            ic.addView(c.yazi(k.ad, 26f, 800, Tema.yaziRengi(k.renk)), llp(WC, WC, ust = o.px(16)))
            ic.addView(c.yazi(if (k.genelMi) "Bütün YouTube" else "${Depo.videoSayisi(k)} video", 14f, 600, Tema.yaziRengi(k.renk)),
                llp(WC, WC, ust = o.px(6)))
            kart.addView(ic, flp(WC, WC, Gravity.CENTER, alt = o.px(4)))
            if (k.genelMi) kart.addView(c.yazi("PIN", 12f, 700).apply {
                background = Tema.duz(Color.parseColor("#2b3137"), 12f, o.d); setPadding(o.px(14), o.px(5), o.px(14), o.px(5))
            }, flp(WC, WC, Gravity.TOP or Gravity.END, sag = o.px(14), ust = o.px(14)))
            if (k == Depo.sonKisi) kart.addView(c.yazi("Son izleyen", 11f, 700).apply {
                background = Tema.duz(Color.argb(90, 0, 0, 0), 10f, o.d); setPadding(o.px(10), o.px(4), o.px(10), o.px(4))
            }, flp(WC, WC, Gravity.TOP or Gravity.START, sol = o.px(14), ust = o.px(14)))
            satir.addView(kart, llp(o.px(kartGenDp), o.px(yukseklikDp), sol = if (i == 0) 0 else o.px(26)))
        }
        kok.addView(satir)
        return kok
    }

    private fun kisiyeGir(k: Kisi) {
        if (k.genelMi) pencereAc(context.pinPaneli("Genel için PIN", ::pencereKapat) { kisiSec(Kisi.GENEL) })
        else kisiSec(k)
    }

    // ---------- 3. Ana kabuk: sol menü + orta + Bölümler + küçük oynatıcı ----------

    private fun anaKabuk(): View {
        val c = context
        val k = kisi ?: return kimEkrani()
        val kok = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        kok.addView(solMenu(k), llp(o.px(80), MP))

        val orta = FrameLayout(c)
        val icerik = when (sekme) {
            Sekme.ANASAYFA -> anaSayfa(k)
            Sekme.KANALLAR -> kanallar(k)
            Sekme.KANAL_ICI -> kanalIci(k)
            Sekme.SECTIKLERIM -> sectiklerim(k)
            Sekme.ARA -> ara(k)
        }
        orta.addView(icerik, flp(MP, MP))
        if (Oynatma.simdiki != null) orta.addView(miniOynatici(), flp(MP, o.px(72), Gravity.BOTTOM, sol = o.px(20), sag = o.px(20), alt = o.px(8)))
        kok.addView(orta, llp(0, MP, 1f))

        if (sekme == Sekme.ANASAYFA || sekme == Sekme.SECTIKLERIM) kok.addView(bolumler(k), llp(o.px(112), MP))
        return kok
    }

    private fun solMenu(k: Kisi): View {
        val c = context
        val ray = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.argb(200, 16, 19, 22))
            setPadding(0, o.px(10), 0, o.px(10))
        }
        val logo = FrameLayout(c).apply {
            background = Tema.duz(Tema.KIRMIZI, 13f, o.d)
            addView(c.ikon(R.drawable.ic_oynat), flp(o.px(26), o.px(26), Gravity.CENTER))
        }
        ray.addView(logo, llp(o.px(44), o.px(44), alt = o.px(10)))
        fun dugme(res: Int?, ad: String, s: Sekme?, is_: () -> Unit): IkonDugme {
            val secili = s != null && (sekme == s || (s == Sekme.KANALLAR && sekme == Sekme.KANAL_ICI))
            return IkonDugme(c, res, ad, if (secili) Tema.metal(k.renk, 14f, o.d) else Tema.gri(14f, o.d), dikey = true,
                boy = 10f, renk = if (secili) Tema.yaziRengi(k.renk) else Tema.BEYAZ).apply { tikla(is_) }
        }
        listOf(
            Triple(R.drawable.ic_ev, "Ana sayfa", Sekme.ANASAYFA),
            Triple(R.drawable.ic_oynat, "Kanallar", Sekme.KANALLAR),
            Triple(R.drawable.ic_yildiz, "Seçtiklerim", Sekme.SECTIKLERIM),
            Triple(R.drawable.ic_ara, "Ara", Sekme.ARA),
        ).forEach { (res, ad, s) ->
            ray.addView(dugme(res, ad, s) { if (s == Sekme.KANALLAR) acikKanal = null; sekmeAc(s) }, llp(o.px(64), o.px(60), alt = o.px(8)))
        }
        // Kişi değiştir: kişinin baş harfi ve adı
        val kisiDugmesi = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = Tema.gri(14f, o.d); setPadding(0, 0, 0, o.px(3))
            addView(c.rozet(k.ad, k.renk, 22, harf = k.harf), llp(o.px(22), o.px(22), alt = o.px(3)))
            addView(c.yazi(k.ad, 10f, 700).apply { gravity = Gravity.CENTER }, llp(MP, WC))
            tikla { mod = Mod.KIM; ciz() }
        }
        ray.addView(kisiDugmesi, llp(o.px(64), o.px(60)))
        return ray
    }

    private fun baslikSatiri(baslik: String, ek: String? = null): LinearLayout {
        val c = context
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(c.yazi(baslik, 20f, 800))
            if (ek != null) addView(c.yazi(ek, 13f, 600, Tema.IKINCIL), llp(WC, WC, sol = o.px(10)))
        }
    }

    /** Başlık + aşağı kayan içerik. Sona yaklaşınca [sonaYakin] çağrılır (sonsuz kaydırma). */
    private fun kaydirilanSayfa(ust: View?, govde: View, kaydi: (() -> Unit)? = null, sonaYakin: (() -> Unit)? = null): View {
        val c = context
        val sv = ScrollView(c).apply {
            isVerticalScrollBarEnabled = true
            isFillViewport = true
            clipToPadding = false
            overScrollMode = OVER_SCROLL_NEVER
            setPadding(o.px(20), 0, o.px(20), if (Oynatma.simdiki != null) o.px(96) else o.px(20))
        }
        sv.addView(govde)
        if (sonaYakin != null) sv.setOnScrollChangeListener { v, _, y, _, _ ->
            val s = v as ScrollView
            kaydi?.invoke()
            if (s.getChildAt(0).height - (y + s.height) < o.px(400)) sonaYakin()
        }
        kaydirici = sv
        val kok = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        if (ust != null) kok.addView(ust, llp(MP, WC, sol = o.px(20), ust = o.px(14), sag = o.px(20), alt = o.px(12)))
        kok.addView(sv, llp(MP, 0, 1f))
        return kok
    }

    private fun ortaGenislikDp(bolumlerVar: Boolean) = genislikDp - 80 - (if (bolumlerVar) 112 else 0) - 40

    /** Video kartları, 4 sütun. */
    private fun videoIzgarasi(liste: List<VideoOge>, bolumlerVar: Boolean, secildi: (Int) -> Unit,
                              etiket: (VideoOge) -> String? = { null }): View {
        val c = context
        val genelMi = kisi?.genelMi == true
        val kartDp = (ortaGenislikDp(bolumlerVar) - 3 * 16) / 4
        val resimDp = (kartDp * 0.58f).toInt().coerceIn(90, 160)
        val kartlar = liste.mapIndexed { i, v ->
            VideoKarti(c, v, resimDp, if (genelMi) ({ pencereAc(c.eklePaneli(v, null, ::pencereKapat, ::bildir)) }) else null,
                etiket(v)).apply { tikla { secildi(i) } }
        }
        return c.izgara(kartlar, 4, 16, 22)
    }

    private fun bosMesaj(m: String): View = context.yazi(m, 16f, 600, Tema.IKINCIL, satir = 3).apply {
        gravity = Gravity.CENTER; setPadding(o.px(40), o.px(60), o.px(40), o.px(60))
    }

    // ---------- Ana sayfa ----------

    private fun anaSayfa(k: Kisi): View {
        if (k.genelMi) return genelAnaSayfa()
        val tumu = Sira.kur(Depo.anaSayfa(k), bolum, karisik = false)
        val anahtar = kaydirmaAnahtari()
        if (anahtar != gosterilenAnahtar) { gosterilenAnahtar = anahtar; gosterilen = SAYFA_KART }
        val liste = tumu.take(gosterilen)
        val baslik = baslikSatiri("${k.ad} · Ana sayfa", bolum?.let { Depo.kategoriAdi(it) })
        val govde = if (liste.isEmpty()) bosMesaj(if (bolum != null) "Bu bölümde video yok." else
            "Henüz video yok. Telefonda Video ekle'den ya da Genel'den ekleyebilirsin.")
        else videoIzgarasi(liste, true, { i -> videoAc(oynatmaSirasi(tumu, i), oynatmaIndex(tumu, i)) },
            { v -> if (v.genelden) "Genel'den eklendi" else null })
        return kaydirilanSayfa(baslik, govde) {
            if (gosterilen == liste.size && gosterilen < tumu.size) { gosterilen += SAYFA_KART; post { if (mod == Mod.ANA) ciz() } }
        }
    }

    /** Karışık açıksa tıklanan video başta, kalanı karışık; değilse liste olduğu gibi. */
    private fun oynatmaSirasi(liste: List<VideoOge>, i: Int): List<VideoOge> =
        if (!karisik) liste else listOf(liste[i]) + Sira.kur(liste - liste[i], null, true)
    private fun oynatmaIndex(liste: List<VideoOge>, i: Int) = if (karisik) 0 else i

    /** Genel · Tümü: ilgi alanına göre karışım (GenelAkis). Bölümler YouTube aramasıdır. */
    private fun genelAnaSayfa(): View {
        bolum?.let { return genelBolum(it) }
        GenelAkis.guncelle()
        val tumu = GenelAkis.liste
        val anahtar = kaydirmaAnahtari()
        if (anahtar != gosterilenAnahtar) { gosterilenAnahtar = anahtar; gosterilen = SAYFA_KART }
        val liste = tumu.take(gosterilen)
        val govde = when {
            liste.isNotEmpty() -> videoIzgarasi(liste, true, { i -> videoAc(tumu, i) })
            GenelAkis.yukleniyor -> bosMesaj("YouTube'dan getiriliyor…")
            else -> bosMesaj("Video yok. İnternet gelince kendiliğinden dolacak.")
        }
        var sayfa: ScrollView? = null
        val gorunum = kaydirilanSayfa(baslikSatiri("Genel · bütün YouTube"), govde, kaydi = {
            sayfa?.let { s -> if (liste.isNotEmpty() && govde.height > 0)
                GenelAkis.gorundu(((s.scrollY + s.height) * liste.size / govde.height + 4).coerceAtMost(liste.size)) }
        }) {
            if (gosterilen < tumu.size) {
                if (gosterilen == liste.size) { gosterilen += SAYFA_KART; post { if (mod == Mod.ANA) ciz() } }
            } else GenelAkis.dahaFazla()
        }
        sayfa = kaydirici
        return gorunum
    }

    private fun genelBolum(sorgu: String): View {
        if ((genelSorgu != sorgu || (genelListe.isEmpty() && !genelHata)) && !genelYukleniyor) {
            genelYukleniyor = true
            genelSorgu = sorgu
            genelListe = emptyList(); genelDevam = null
            YtKaynak.calistir({ YtKaynak.ara(sorgu) }, onde = true) { r ->
                genelYukleniyor = false
                genelHata = r.isFailure || r.getOrNull()?.videolar.isNullOrEmpty()
                r.onSuccess { genelListe = it.videolar; genelDevam = it.devam }
                    .onFailure { genelListe = emptyList(); bildir("YouTube'a ulaşılamadı. İnternet bağlantısını kontrol et") }
                if (mod == Mod.ANA && sekme == Sekme.ANASAYFA && kisi?.genelMi == true) ciz()
            }
        }
        val baslik = baslikSatiri("Genel · bütün YouTube", sorgu)
        val govde = when {
            genelYukleniyor && genelListe.isEmpty() -> bosMesaj("YouTube'dan getiriliyor…")
            genelListe.isEmpty() -> bosMesaj("Video gelmedi. Yeniden denemek için bölüme bir daha dokun; kayıtlı öneriler Tümü'nde.")
            else -> videoIzgarasi(genelListe, true, { i -> videoAc(genelListe, i) })
        }
        return kaydirilanSayfa(baslik, govde) { dahaFazla(genelDevam, { genelYukleniyor }, { genelYukleniyor = it }) { s ->
            genelListe = (genelListe + s.videolar).distinctBy { it.id }; genelDevam = s.devam } }
    }

    private fun dahaFazla(devam: (() -> YtKaynak.Sayfa)?, yukleniyor: () -> Boolean, yukle: (Boolean) -> Unit,
                          ekle: (YtKaynak.Sayfa) -> Unit) {
        val d = devam ?: return
        if (yukleniyor()) return
        yukle(true)
        YtKaynak.calistir(d) { r ->
            yukle(false)
            r.onSuccess { ekle(it); if (mod == Mod.ANA) ciz() }
        }
    }

    // ---------- Bölümler (sağ sütun) ----------

    private fun bolumler(k: Kisi): View {
        val c = context
        val sutun = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.argb(110, 16, 19, 22))
            setPadding(0, o.px(14), 0, o.px(10))
        }
        sutun.addView(c.yazi("BÖLÜMLER", 10f, 700, Tema.BOLUM_BASLIGI).apply { letterSpacing = .12f }, llp(WC, WC, alt = o.px(10)))
        val ic = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        val secenekler: List<Pair<String?, String>> = listOf<Pair<String?, String>>(null to "Tümü") +
            if (k.genelMi) GENEL_BOLUMLERI.map { it to it } else Depo.bolumler(k).map { it.id to it.ad }
        secenekler.forEach { (id, ad) ->
            val secili = bolum == id
            ic.addView(Dugme(c, ad, if (secili) Tema.gumus(12f, o.d) else Tema.gri(12f, o.d), 12f,
                if (secili) Tema.GUMUS_YAZI else Tema.BEYAZ).apply {
                yazi.maxLines = 2; yazi.gravity = Gravity.CENTER
                tikla { bolum = id; genelHata = false; kaydirmaYeri.remove(kaydirmaAnahtari()); ciz() }
            }, llp(o.px(92), o.px(46), alt = o.px(8)))
        }
        val sv = ScrollView(c).apply { isVerticalScrollBarEnabled = false; addView(ic) }
        sutun.addView(sv, llp(MP, 0, 1f))
        if (!k.genelMi) sutun.addView(Dugme(c, "Karışık", if (karisik) Tema.metal(Renk.TURUNCU, 12f, o.d) else Tema.gri(12f, o.d), 12f).apply {
            tikla { karisik = !karisik; bildir(if (karisik) "Karışık oynatma açık" else "Sırayla oynatma"); ciz() }
        }, llp(o.px(92), o.px(46), ust = o.px(6)))
        return sutun
    }

    // ---------- 4. Kanallar ----------

    private fun kanallar(k: Kisi): View {
        val c = context
        val liste = Depo.kanallar(k)
        val baslik = baslikSatiri("Kanallarım", "· ${liste.size} kanal")
        if (liste.isEmpty()) return kaydirilanSayfa(baslik, bosMesaj(
            "Henüz kanal yok. Genel'de bir kanalın yanındaki + Ekle ile ya da telefondan kanal ekleyebilirsin."))
        val kutular = liste.map { kanal ->
            KanalKutusu(c, kanal, Depo.yeniSayisi(kanal),
                if (k.genelMi) ({ pencereAc(c.eklePaneli(null, kanal, ::pencereKapat, ::bildir)) }) else null).apply {
                tikla { kanalAc(kanal) }
                layoutParams = llp(MP, o.px(190))
            }
        }
        val izgara = c.izgara(kutular, 5, 16, 16)
        for (i in 0 until izgara.childCount) (izgara.getChildAt(i) as LinearLayout).let { s ->
            for (j in 0 until s.childCount) s.getChildAt(j).layoutParams.height = o.px(190)
        }
        return kaydirilanSayfa(baslik, izgara)
    }

    private fun kanalAc(kanal: KanalOge) {
        acikKanal = kanal
        kanalSira = 0
        kanalListesi = Depo.kanalVideolari(kanal.url)
        kanalDevam = null
        sekme = Sekme.KANAL_ICI
        kanalYukle(kanal)
        ciz()
    }

    private fun kanalYukle(kanal: KanalOge) {
        kanalYukleniyor = true
        YtKaynak.calistir({ YtKaynak.kaynak(kanal) }) { r ->
            kanalYukleniyor = false
            r.onSuccess { s ->
                if (acikKanal?.url != kanal.url) return@onSuccess
                kanalListesi = s.sayfa.videolar.map { it.copy(kategori = kanal.kategori) }
                kanalDevam = s.sayfa.devam
                Depo.kanalOnbellegeYaz(kanal.url, kanalListesi)
                kisi?.let { Depo.kanalaBakildi(it, kanal.url) }
                if (kanalSira == 2) tumunuYukle(kanal)
            }.onFailure { bildir("Kanal yüklenemedi. İnternet bağlantısını kontrol et") }
            if (mod == Mod.ANA && sekme == Sekme.KANAL_ICI) ciz()
        }
    }

    /** İlk yüklenenler için kanalın bütün videoları (en fazla 15 sayfa) çekilir. */
    private fun tumunuYukle(kanal: KanalOge) {
        val d = kanalDevam ?: return
        kanalYukleniyor = true
        YtKaynak.calistir({
            val ek = mutableListOf<VideoOge>()
            var s = d(); ek += s.videolar
            var n = 1
            while (s.devam != null && n < 15) { s = s.devam!!(); ek += s.videolar; n++ }
            ek to s.devam
        }) { r ->
            kanalYukleniyor = false
            r.onSuccess { (ek, devam) ->
                if (acikKanal?.url != kanal.url) return@onSuccess
                kanalListesi = (kanalListesi + ek.map { it.copy(kategori = kanal.kategori) }).distinctBy { it.id }
                kanalDevam = devam
            }
            if (mod == Mod.ANA && sekme == Sekme.KANAL_ICI) ciz()
        }
    }

    private fun kanalIci(k: Kisi): View {
        val c = context
        val kanal = acikKanal ?: return kanallar(k)
        val ust = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ust.addView(IkonDugme(c, R.drawable.ic_geri, "", Tema.gri(14f, o.d), dikey = false, ikonDp = 24).apply {
            tikla { sekme = Sekme.KANALLAR; acikKanal = null; ciz() }
        }, llp(o.px(52), o.px(52), sag = o.px(14)))
        ust.addView(c.rozet(kanal.ad, Tema.renkFor(kanal.ad), 60, kanal.avatar), llp(o.px(60), o.px(60), sag = o.px(12)))
        val adlar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        adlar.addView(c.yazi(kanal.ad, 22f, 800))
        val bilgi = listOfNotNull("${kanalListesi.size} video", kanal.kategori.takeIf { it.isNotEmpty() }?.let { Depo.kategoriAdi(it) },
            if (kanalYukleniyor) "yükleniyor…" else null).joinToString(" · ")
        adlar.addView(c.yazi(bilgi, 13f, 500, Tema.IKINCIL), llp(WC, WC, ust = o.px(2)))
        ust.addView(adlar, llp(0, WC, 1f))
        if (k.genelMi) ust.addView(Dugme(c, "+ Ekle", Tema.metal(Renk.SARI, 12f, o.d), 13f, Tema.SARI_YAZI).apply {
            setPadding(o.px(16), 0, o.px(16), 0); tikla { pencereAc(c.eklePaneli(null, kanal, ::pencereKapat, ::bildir)) }
        }, llp(WC, o.px(46), sag = o.px(10)))
        if (!kanal.listeMi) listOf("Son yüklenenler", "Popüler", "İlk yüklenenler").forEachIndexed { i, ad ->
            val secili = kanalSira == i
            ust.addView(Dugme(c, ad, if (secili) Tema.gumus(12f, o.d) else Tema.gri(12f, o.d), 13f,
                if (secili) Tema.GUMUS_YAZI else Tema.BEYAZ).apply {
                setPadding(o.px(14), 0, o.px(14), 0)
                tikla { kanalSira = i; if (i == 2 && kanalDevam != null) tumunuYukle(kanal); ciz() }
            }, llp(WC, o.px(46), sol = o.px(8)))
        }
        val liste = when (kanalSira) {
            1 -> kanalListesi.sortedByDescending { it.izlenme }
            2 -> kanalListesi.reversed()
            else -> kanalListesi
        }
        val govde = when {
            liste.isEmpty() && kanalYukleniyor -> bosMesaj("Kanal videoları getiriliyor…")
            liste.isEmpty() -> bosMesaj("Bu kanalda video bulunamadı.")
            else -> videoIzgarasi(liste, false, { i -> videoAc(liste, i) })
        }
        return kaydirilanSayfa(ust, govde) {
            if (kanalSira == 0) dahaFazla(kanalDevam, { kanalYukleniyor }, { kanalYukleniyor = it }) { s ->
                kanalListesi = (kanalListesi + s.videolar.map { it.copy(kategori = kanal.kategori) }).distinctBy { it.id }
                kanalDevam = s.devam
            }
        }
    }

    // ---------- Seçtiklerim ----------

    private fun sectiklerim(k: Kisi): View {
        val liste = Sira.kur(Depo.secilenler(k), bolum, false)
        val baslik = baslikSatiri("Seçtiklerim", "· ${liste.size} video")
        val govde = if (liste.isEmpty()) bosMesaj("Seçtiklerin burada görünür. Genel'den + Ekle ile ya da telefondan video ekleyebilirsin.")
        else videoIzgarasi(liste, true, { i -> videoAc(oynatmaSirasi(liste, i), oynatmaIndex(liste, i)) },
            { v -> if (v.genelden) "Genel'den eklendi" else null })
        return kaydirilanSayfa(baslik, govde)
    }

    // ---------- 8. Ara ----------

    private fun ara(k: Kisi): View {
        val c = context
        val ust = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val kutu = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = Tema.gumus(16f, o.d)
            setPadding(o.px(20), 0, o.px(20), o.px(3))
            addView(c.ikon(R.drawable.ic_ara, Tema.GUMUS_YAZI), llp(o.px(26), o.px(26), sag = o.px(12)))
            val yer = when {
                dinliyor -> "Dinliyorum…"
                aramaMetni.isNotEmpty() -> aramaMetni + if (klavyeAcik) "|" else ""
                gidiyor == true -> "Araç giderken yazılamaz, mikrofona dokun"
                k.genelMi -> "YouTube'da ara"
                else -> "${k.iyelik} videolarında ara"
            }
            addView(c.yazi(yer, 17f, 600, if (aramaMetni.isEmpty() || dinliyor) Color.parseColor("#7d8891") else Tema.GUMUS_YAZI).also { aramaYazisi = it }, llp(0, WC, 1f))
            tikla {
                val aa = aaKlavyesi
                when {
                    gidiyor == false -> { klavyeAcik = true; ciz() }
                    gidiyor == null && aa != null -> aa(k)
                    else -> bildir("Araç giderken yazılamaz, mikrofona dokun")
                }
            }
        }
        satir.addView(kutu, llp(0, o.px(58), 1f))
        satir.addView(IkonDugme(c, R.drawable.ic_mikrofon, "", Tema.metal(Renk.TURUNCU, 16f, o.d), dikey = false, ikonDp = 30).apply {
            tikla { sesliAra() }
        }, llp(o.px(64), o.px(58), sol = o.px(12)))
        gidiyor?.let { gidiyor -> satir.addView(c.yazi(if (gidiyor) "Araç\ngidiyor" else "Araç\nduruyor", 12f, 700, satir = 2).apply {
            gravity = Gravity.CENTER
            background = if (gidiyor) Tema.metal(Renk.TURUNCU, 16f, o.d) else Tema.gri(16f, o.d)
            setPadding(o.px(10), 0, o.px(10), o.px(3))
        }, llp(o.px(96), o.px(58), sol = o.px(12))) }
        ust.addView(satir)
        ust.addView(c.yazi(if (k.genelMi) "Genel'de bütün YouTube'da arar." else
            "Arama yalnız ${k.iyelik} kanallarında ve seçtiği videolarda yapılır.", 13f, 500, Tema.IKINCIL), llp(WC, WC, ust = o.px(10)))

        val govde = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        if (klavyeAcik && gidiyor == false) govde.addView(Klavye(c) { t ->
            when (t) {
                "Sil" -> aramaMetni = aramaMetni.dropLast(1)
                "Ara" -> { klavyeAcik = false; aramaYap(aramaMetni); return@Klavye }
                else -> if (aramaMetni.length < 60) aramaMetni += t
            }
            ciz()
        }, llp(MP, WC, alt = o.px(16)))
        val sonuc = aramaSonuc
        when {
            aramaYukleniyor -> govde.addView(bosMesaj("Aranıyor…"))
            sonuc == null -> {
                val son = Depo.sonAramalar(k)
                if (son.isNotEmpty()) {
                    govde.addView(c.yazi("Son aramalar", 16f, 700), llp(WC, WC, alt = o.px(10)))
                    val sr = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                    son.forEach { s -> sr.addView(Dugme(c, s, Tema.gri(12f, o.d), 14f).apply {
                        setPadding(o.px(16), 0, o.px(16), 0); tikla { aramaMetni = s; aramaYap(s) }
                    }, llp(WC, o.px(46), sag = o.px(10))) }
                    govde.addView(android.widget.HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; addView(sr) })
                }
            }
            else -> {
                govde.addView(c.yazi("“$aramaMetni” için ${sonuc.size} sonuç", 17f, 700), llp(WC, WC, alt = o.px(12)))
                if (sonuc.isEmpty()) govde.addView(bosMesaj("Sonuç yok. Başka bir kelime dene."))
                else govde.addView(videoIzgarasi(sonuc, false, { i -> videoAc(sonuc, i) }))
            }
        }
        return kaydirilanSayfa(ust, govde) {
            if (k.genelMi) dahaFazla(aramaDevam, { aramaYukleniyor }, { aramaYukleniyor = it }) { s ->
                aramaSonuc = ((aramaSonuc ?: emptyList()) + s.videolar).distinctBy { it.id }; aramaDevam = s.devam
            }
        }
    }

    /** Android Auto'nun arama ekranından dönüş: [k] kişisinin Ara sayfası, [q] varsa sonucuyla. */
    fun aramaAc(k: Kisi, q: String?) {
        if (kisi != k) kisiSec(k)
        mod = Mod.ANA; sekme = Sekme.ARA
        if (q.isNullOrBlank()) ciz() else aramaYap(q)
    }

    private fun aramaYap(q: String) {
        val k = kisi ?: return
        val sorgu = q.trim()
        if (sorgu.isEmpty()) { ciz(); return }
        aramaMetni = sorgu
        Depo.aramaEkle(k, sorgu)
        if (k.genelMi) {
            aramaYukleniyor = true; aramaSonuc = emptyList()
            YtKaynak.calistir({ YtKaynak.ara(sorgu) }) { r ->
                aramaYukleniyor = false
                r.onSuccess { aramaSonuc = it.videolar; aramaDevam = it.devam }
                    .onFailure { aramaSonuc = emptyList(); bildir("Arama yapılamadı. İnternet bağlantısını kontrol et") }
                if (mod == Mod.ANA && sekme == Sekme.ARA) ciz()
            }
        } else aramaSonuc = Depo.araYerel(k, sorgu)
        ciz()
    }

    private fun sesliAra() {
        if (dinliyor) return
        val s = sesli ?: run { bildir("Sesli arama yalnız arabada çalışır"); return }
        dinliyor = true; ciz()
        s.dinle(
            durum = { m -> bildir(m) },
            // Söylenen sözler konuşurken kutuda görünür
            ara = { m -> if (dinliyor) aramaYazisi?.apply { text = m; setTextColor(Tema.GUMUS_YAZI) } },
            sonuc = { metin ->
                dinliyor = false
                if (metin.isNullOrBlank()) { ciz() } else { aramaMetni = metin; aramaYap(metin) }
            })
    }

    // ---------- Küçük oynatıcı ----------

    private fun miniOynatici(): View {
        val c = context
        val v = Oynatma.simdiki!!
        val kutu = FrameLayout(c).apply {
            background = Tema.duz(Color.argb(245, 30, 34, 38), 14f, o.d)
            elevation = o.px(12).toFloat()
            tikla { mod = Mod.OYNATICI; if (Oynatma.yuklenmedi) Oynatma.oynatDuraklat(); ciz() }
        }
        val satir = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(o.px(8), o.px(6), o.px(8), o.px(8))
        }
        // Küçük resim: video oynuyorsa üstüne WebView gelir; hazırlanmış ama başlamamışsa resim görünür
        val resim = FrameLayout(c).apply { background = Tema.metal(Tema.renkFor(v.kanal), 10f, o.d, false); yuvarla(10f) }
        val iv = android.widget.ImageView(c).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }
        resim.addView(iv, flp(MP, MP)); com.ytkids.liste.ui.Gorsel.yukle(iv, v.kucukResim)
        satir.addView(resim, llp(o.px(100), o.px(56), sag = o.px(14)))
        if (!Oynatma.yuklenmedi) { videoHedefi = resim; hedefKose = 10f }
        val yazilar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        yazilar.addView(c.yazi(v.baslik, 15f, 700))
        yazilar.addView(c.yazi(if (Oynatma.yuklenmedi) "Kaldığın yerden devam · Oynat'a dokun" else
            "Küçük oynatıcı · dokun, büyüsün", 12f, 500, Tema.IKINCIL), llp(WC, WC, ust = o.px(3)))
        satir.addView(yazilar, llp(0, WC, 1f))
        val oynat = IkonDugme(c, R.drawable.ic_duraklat, "", Tema.gri(12f, o.d), dikey = false, ikonDp = 24).apply {
            tikla { Oynatma.oynatDuraklat() }
        }
        oynatDugmeleri += { oynuyor -> oynat.ayarla(if (oynuyor) R.drawable.ic_duraklat else R.drawable.ic_oynat, "") }
        satir.addView(oynat, llp(o.px(56), o.px(48), sol = o.px(8)))
        satir.addView(IkonDugme(c, R.drawable.ic_sonraki, "", Tema.gri(12f, o.d), dikey = false, ikonDp = 24).apply {
            tikla { Oynatma.sonraki() } }, llp(o.px(56), o.px(48), sol = o.px(8)))
        satir.addView(IkonDugme(c, R.drawable.ic_kapat, "", Tema.gri(12f, o.d), dikey = false, ikonDp = 22).apply {
            tikla { Oynatma.kapat() } }, llp(o.px(56), o.px(48), sol = o.px(8)))
        kutu.addView(satir, flp(MP, MP))
        val cubuk = Cubuk(c, Color.TRANSPARENT)
        ilerlemeler += cubuk
        kutu.addView(cubuk, flp(MP, o.px(3), Gravity.BOTTOM, sol = o.px(8), sag = o.px(8), alt = o.px(2)))
        // küçük oynatıcıdaki videoya dokununca da büyür
        videoUstu.addView(View(c).apply { tikla { mod = Mod.OYNATICI; ciz() } }, flp(MP, MP))
        return kutu
    }

    // ---------- 5. Oynatıcı ----------

    private fun oynaticiEkrani(): View {
        val c = context
        val v = Oynatma.simdiki ?: return anaKabuk().also { mod = Mod.ANA }
        val k = kisi
        val kok = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }

        val sol = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, o.px(10), 0, 0) }
        sol.addView(IkonDugme(c, R.drawable.ic_geri, "", Tema.gri(12f, o.d), false, ikonDp = 22).apply { tikla { kucult() } },
            llp(o.px(44), o.px(44), alt = o.px(10)))
        sol.addView(IkonDugme(c, R.drawable.ic_ev, "", Tema.gri(12f, o.d), false, ikonDp = 20).apply {
            tikla { sekme = Sekme.ANASAYFA; kucult() } }, llp(o.px(44), o.px(44)))
        kok.addView(sol, llp(o.px(56), MP, sol = o.px(8)))

        val orta = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(10), o.px(10), o.px(10), o.px(10)) }
        val videoAlani = OranliKutu(c)
        val alanKabi = FrameLayout(c)
        alanKabi.addView(videoAlani, flp(WC, WC, Gravity.CENTER))
        orta.addView(alanKabi, llp(MP, 0, 1f))
        videoHedefi = videoAlani; hedefKose = 18f
        val cubuk = Cubuk(c, Color.argb(60, 255, 255, 255)).also { ilerlemeler += it }
        orta.addView(cubuk, llp(MP, o.px(5), ust = o.px(6)))
        val dugmeler = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        dugmeler.addView(IkonDugme(c, R.drawable.ic_onceki, "Önceki", Tema.gri(14f, o.d), false, 16f).apply { tikla { Oynatma.onceki() } },
            llp(0, o.px(54), 1f))
        val oynat = IkonDugme(c, R.drawable.ic_duraklat, "Duraklat", Tema.metal(Renk.TURUNCU, 14f, o.d), false, 16f).apply {
            tikla { Oynatma.oynatDuraklat() } }
        oynatDugmeleri += { oy -> oynat.ayarla(if (oy) R.drawable.ic_duraklat else R.drawable.ic_oynat, if (oy) "Duraklat" else "Oynat") }
        dugmeler.addView(oynat, llp(0, o.px(54), 1f, sol = o.px(12), sag = o.px(12)))
        dugmeler.addView(IkonDugme(c, R.drawable.ic_sonraki, "Sonraki", Tema.gri(14f, o.d), false, 16f).apply { tikla { Oynatma.sonraki() } },
            llp(0, o.px(54), 1f))
        orta.addView(dugmeler, llp(MP, o.px(58), ust = o.px(10)))
        kok.addView(orta, llp(0, MP, 1f))

        // Sağ: SIRADAKİLER (en fazla 7)
        val sag = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(6), o.px(12), o.px(12), o.px(8)) }
        sag.addView(c.yazi("SIRADAKİLER", 11f, 700, Tema.BOLUM_BASLIGI).apply { letterSpacing = .1f }, llp(WC, WC, alt = o.px(8)))
        val siradakiler = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        Oynatma.sonrakiler.take(7).forEach { s ->
            val oge = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; tikla { Oynatma.siradaki(s) } }
            val ust = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
            val res = FrameLayout(c).apply { background = Tema.metal(Tema.renkFor(s.kanal), 8f, o.d, false); yuvarla(8f) }
            val iv = android.widget.ImageView(c).apply { scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }
            res.addView(iv, flp(MP, MP)); com.ytkids.liste.ui.Gorsel.yukle(iv, s.kucukResim)
            ust.addView(res, llp(o.px(96), o.px(54)))
            ust.addView(c.yazi(sureYazi(s.sureSn), 11f, 600, Tema.IKINCIL), llp(WC, WC, sol = o.px(6), ust = o.px(8)))
            oge.addView(ust)
            oge.addView(c.yazi(s.baslik, 12f, 700), llp(MP, WC, ust = o.px(4)))
            siradakiler.addView(oge, llp(MP, WC, alt = o.px(10)))
        }
        sag.addView(ScrollView(c).apply { isVerticalScrollBarEnabled = false; addView(siradakiler) }, llp(MP, 0, 1f))
        kok.addView(sag, llp(o.px(200), MP))

        // Video üstündeki düğmeler
        val ust = videoUstu
        val ustSatir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ustSatir.addView(hap(R.drawable.ic_asagi, "Aşağı kaydır, küçülsün") { kucult() }, llp(WC, o.px(42)))
        ustSatir.addView(View(c), llp(0, 1, 1f))
        ustSatir.addView(hap(R.drawable.ic_hiz, hizYazi(Oynatma.hiz)) { pencereAc(c.hizPaneli(::pencereKapat)) }, llp(WC, o.px(42), sag = o.px(8)))
        if (k?.genelMi == true) ustSatir.addView(Dugme(c, "+ Ekle", Tema.metal(Renk.SARI, 20f, o.d), 13f, Tema.SARI_YAZI).apply {
            setPadding(o.px(16), 0, o.px(16), 0); tikla { pencereAc(c.eklePaneli(v, null, ::pencereKapat, ::bildir)) }
        }, llp(WC, o.px(42), sag = o.px(8)))
        ustSatir.addView(hap(R.drawable.ic_genis, "Geniş ekran") { mod = Mod.GENIS; ciz() }, llp(WC, o.px(42)))
        val katman = FrameLayout(c)
        katman.addView(View(c).apply { tikla { ustuGorunur(true) } }, flp(MP, MP))
        val gizlenenler = FrameLayout(c)
        gizlenenler.addView(ustSatir, flp(MP, WC, Gravity.TOP, sol = o.px(14), ust = o.px(14), sag = o.px(14)))
        val orta2 = IkonDugme(c, R.drawable.ic_duraklat, "", Tema.duz(Color.argb(200, 50, 55, 60), 40f, o.d), false, ikonDp = 40).apply {
            tikla { Oynatma.oynatDuraklat(); ustuGorunur(true) } }
        oynatDugmeleri += { oy -> orta2.ayarla(if (oy) R.drawable.ic_duraklat else R.drawable.ic_oynat, "") }
        gizlenenler.addView(orta2, flp(o.px(80), o.px(80), Gravity.CENTER))
        val alt = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        val adlar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        adlar.addView(c.yazi(v.baslik, 20f, 700).apply { setShadowLayer(6f, 0f, 1f, Color.BLACK) })
        adlar.addView(c.yazi(listOf(v.kanal, v.kategori.takeIf { it.isNotEmpty() }?.let { Depo.kategoriAdi(it) })
            .filter { !it.isNullOrBlank() }.joinToString(" · "), 13f, 500).apply { setShadowLayer(6f, 0f, 1f, Color.BLACK) },
            llp(WC, WC, ust = o.px(3)))
        alt.addView(adlar, llp(0, WC, 1f))
        val zaman = c.yazi("", 12f, 700).apply {
            background = Tema.duz(Color.argb(170, 10, 30, 30), 16f, o.d); setPadding(o.px(14), o.px(8), o.px(14), o.px(8)) }
        zamanYazilari += zaman
        alt.addView(zaman)
        gizlenenler.addView(alt, flp(MP, WC, Gravity.BOTTOM, sol = o.px(20), sag = o.px(14), alt = o.px(14)))
        katman.addView(gizlenenler, flp(MP, MP))
        ust.addView(katman, flp(MP, MP))
        gizlenenKatman = gizlenenler
        ustuGorunur(true)
        return kok
    }

    private var gizlenenKatman: View? = null

    /** Video üstündeki düğmeleri gösterir; video oynuyorsa 3 saniye sonra gizler. */
    private fun ustuGorunur(g: Boolean) {
        val v = gizlenenKatman ?: return
        v.animate().cancel()
        if (g) { v.visibility = VISIBLE; v.alpha = 1f } else v.animate().alpha(0f).setDuration(250).withEndAction { v.visibility = INVISIBLE }
        removeCallbacks(ustuGizle)
        if (g) postDelayed(ustuGizle, 3000)
    }

    private fun hap(res: Int, metin: String, is_: () -> Unit): View =
        IkonDugme(context, res, metin, Tema.duz(Color.argb(150, 20, 40, 40), 21f, o.d), false, 13f, ikonDp = 16).apply {
            setPadding(o.px(16), 0, o.px(16), 0)
            tikla(is_)
            layoutParams = llp(WC, o.px(42))
        }

    // ---------- 6. Geniş ekran ----------

    private fun genisEkran(): View {
        val c = context
        val v = Oynatma.simdiki ?: return anaKabuk().also { mod = Mod.ANA }
        val kok = FrameLayout(c).apply { setBackgroundColor(Color.BLACK) }
        videoHedefi = kok; hedefKose = 0f
        val katman = FrameLayout(c)
        katman.addView(View(c).apply { tikla { ustuGorunur(gizlenenKatman?.visibility != VISIBLE || gizlenenKatman?.alpha == 0f) } }, flp(MP, MP))
        val gizlenenler = FrameLayout(c)
        val ustBar = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(200, 0, 0, 0), Color.TRANSPARENT))
            setPadding(o.px(28), o.px(18), o.px(24), o.px(30))
        }
        val adlar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        adlar.addView(c.yazi(v.baslik, 22f, 700))
        adlar.addView(c.yazi(listOf(v.kanal, v.kategori.takeIf { it.isNotEmpty() }?.let { Depo.kategoriAdi(it) })
            .filter { !it.isNullOrBlank() }.joinToString(" · "), 13f, 500), llp(WC, WC, ust = o.px(3)))
        ustBar.addView(adlar, llp(0, WC, 1f))
        ustBar.addView(hap(R.drawable.ic_hiz, hizYazi(Oynatma.hiz)) { pencereAc(c.hizPaneli(::pencereKapat)) }, llp(WC, o.px(42), sag = o.px(10)))
        ustBar.addView(hap(R.drawable.ic_kucult, "Küçült") { mod = Mod.OYNATICI; ciz() }, llp(WC, o.px(42)))
        gizlenenler.addView(ustBar, flp(MP, WC, Gravity.TOP))
        val orta = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val yuvarlak = { r: Int, cap: Int, ik: Int, is_: () -> Unit ->
            IkonDugme(c, r, "", Tema.duz(Color.argb(200, 60, 66, 72), cap / 2f, o.d), false, ikonDp = ik).apply { tikla(is_) }
        }
        orta.addView(yuvarlak(R.drawable.ic_onceki, 72, 32) { Oynatma.onceki(); ustuGorunur(true) }, llp(o.px(72), o.px(72)))
        val oy = yuvarlak(R.drawable.ic_duraklat, 104, 48) { Oynatma.oynatDuraklat(); ustuGorunur(true) }
        oynatDugmeleri += { o2 -> oy.ayarla(if (o2) R.drawable.ic_duraklat else R.drawable.ic_oynat, "") }
        orta.addView(oy, llp(o.px(104), o.px(104), sol = o.px(56), sag = o.px(56)))
        orta.addView(yuvarlak(R.drawable.ic_sonraki, 72, 32) { Oynatma.sonraki(); ustuGorunur(true) }, llp(o.px(72), o.px(72)))
        gizlenenler.addView(orta, flp(WC, WC, Gravity.CENTER))
        val alt = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(28), 0, o.px(28), o.px(16)) }
        val cubuk = Cubuk(c, Color.argb(110, 255, 255, 255)).also { ilerlemeler += it }
        alt.addView(cubuk, llp(MP, o.px(6)))
        val zamanlar = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        val k1 = c.yazi("", 13f, 700).apply { tag = "konum" }; val k2 = c.yazi("", 13f, 700).apply { tag = "sure" }
        zamanYazilari += k1; zamanYazilari += k2
        zamanlar.addView(k1, llp(0, WC, 1f)); zamanlar.addView(k2)
        alt.addView(zamanlar, llp(MP, WC, ust = o.px(8)))
        gizlenenler.addView(alt, flp(MP, WC, Gravity.BOTTOM))
        katman.addView(gizlenenler, flp(MP, MP))
        videoUstu.addView(katman, flp(MP, MP))
        gizlenenKatman = gizlenenler
        ustuGorunur(true)
        return kok
    }

    companion object {
        private const val SAYFA_KART = 40
        /** Genel'de bölümler YouTube araması olarak çalışır. */
        val GENEL_BOLUMLERI = listOf("Bilim", "Tarih", "Müzik", "Spor", "Belgesel", "Çocuk")
    }
}

