package com.ytkids.liste.car

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.ytkids.liste.Oynatma
import com.ytkids.liste.R
import com.ytkids.liste.ui.AracBaglam
import com.ytkids.liste.ui.AracRenk
import com.ytkids.liste.ui.Cubuk
import com.ytkids.liste.ui.DokunmaIzi
import com.ytkids.liste.ui.Dugme
import com.ytkids.liste.ui.IkonDugme
import com.ytkids.liste.ui.Klavye
import com.ytkids.liste.ui.MP
import com.ytkids.liste.ui.Tema
import com.ytkids.liste.ui.WC
import com.ytkids.liste.ui.aracPinTusAdimiDp
import com.ytkids.liste.ui.aracYuzeyi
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
import com.ytkids.liste.veri.Sira
import com.ytkids.liste.veri.VideoOge
import com.ytkids.liste.veri.YtKaynak
import com.ytkids.liste.veri.sureYazi

/**
 * Araç ekranının tamamı ("Üçlü video kartları" tasarımı). Android Auto yüzeyindeki sanal ekranda çizilir;
 * dokunma ve kaydırma CarSurfaceRenderer'dan gelir. YouTube oynatıcısı [webKap] içindedir ve
 * oynatıcı, küçük oynatıcı ya da geniş ekran alanının üstüne taşınır.
 */
@SuppressLint("ViewConstructor")
class AracArayuz(ctx: Context, private val sesli: SesliArama?) : FrameLayout(AracBaglam(ctx)), Depo.Dinleyici, Oynatma.Dinleyici {

    enum class Mod { KIM, ANA, OYNATICI, GENIS }
    enum class Sekme { ANASAYFA, BOLUMLER, KANALLAR, KANAL_ICI, SECTIKLERIM, ARA }

    private val o = ctx.olcu()
    private val genislikDp get() = (if (width > 0) width else resources.displayMetrics.widthPixels) / o.d
    private val yukseklikDp get() = (if (height > 0) height else resources.displayMetrics.heightPixels) / o.d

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
        set(v) { if (field != v) { field = v; if (v != false) klavyeAcik = false; if (mod == Mod.ANA && sekme == Sekme.ARA) cizIste(300) } }

    /** Android Auto'nun kendi arama ekranını açar; telefondaki denemede yoktur. */
    var aaKlavyesi: ((Kisi) -> Unit)? = null

    private val ekranKatmani = FrameLayout(context)
    val webKap = FrameLayout(context)
    private val videoUstu = FrameLayout(context)
    private val pencereKatmani = FrameLayout(context)
    private val bildirimYazisi: TextView
    private val dokunmaIzi = DokunmaIzi(context)

    private var kaydirici: ScrollView? = null
    private var kaydirmaYeri = mutableMapOf<String, Int>()
    private var cizilenAnahtar = ""
    private var siraListesi: ScrollView? = null      // oynatıcıdaki "Sıradaki videolar"
    private var sonListeKaymasi = 0L
    private var videoHedefi: View? = null
    private var hedefKose = 0f
    private val ilerlemeler = mutableListOf<Cubuk>()
    private val oynatDugmeleri = mutableListOf<(Boolean) -> Unit>()
    private val zamanYazilari = mutableListOf<TextView>()
    private val hizDugmeleri = mutableListOf<IkonDugme>()
    private val tekrarDugmeleri = mutableListOf<View>()   // üst üste basılabilen: 10 sn geri / ileri
    private var cizilenVideo: String? = null
    private var cizilenSiraBoyu = -1
    private var kaydirmaBirikimi = 0f
    private val ustuGizle = Runnable { ustuGorunur(false) }
    // Listelerde önce bu kadar kart çizilir; aşağı kaydırdıkça sona eklenir (sayfa anahtarı -> kart sayısı)
    private val gosterilenler = mutableMapOf<String, Int>()

    // Kullanıcı dokunurken/kaydırırken ve pencere (PIN, hız, ekle) açıkken ekranı baştan çizmeyiz:
    // takılma, geç tepki ve kaçan dokunma olmasın
    private var sonEtkilesim = 0L
    private var sonKayma = 0L
    private var sessizlikMs = SAKIN_MS
    private var bekleyenCiz = false
    private var degisimSayaci = 0          // ekran ya da pencere her değiştiğinde artar
    private var sonDokunmaDegisimi = 0
    private var gecisVar = false           // PIN doğrulandı, Genel açılıyor
    private val cizIsi = object : Runnable {
        override fun run() {
            if (pencereKatmani.visibility == VISIBLE) { bekleyenCiz = true; return }
            val simdi = SystemClock.uptimeMillis()
            val bekle = maxOf(sessizlikMs - (simdi - sonEtkilesim), 250 - (simdi - sonKayma))
            if (bekle > 0) { postDelayed(this, bekle); return }
            sessizlikMs = SAKIN_MS
            if (mod == Mod.ANA || mod == Mod.KIM) ciz()
        }
    }

    /** Arkadan gelen değişiklik için çizim: son dokunmadan [sessizlik] ms sonra ve kaydırma bitince yapılır. */
    private fun cizIste(sessizlik: Long = SAKIN_MS, gecikme: Long = 0) {
        sessizlikMs = minOf(sessizlikMs, sessizlik)
        removeCallbacks(cizIsi)
        postDelayed(cizIsi, gecikme)
    }

    init {
        setBackgroundColor(AracRenk.ZEMIN)
        addView(ekranKatmani, flp(MP, MP))
        webKap.setBackgroundColor(Color.BLACK)
        addView(webKap, flp(1, 1, Gravity.TOP or Gravity.START))
        addView(videoUstu, flp(1, 1, Gravity.TOP or Gravity.START))
        pencereKatmani.setBackgroundColor(Color.argb(190, 0, 0, 0))
        pencereKatmani.visibility = GONE
        pencereKatmani.tikla { pencereKapat() }
        addView(pencereKatmani, flp(MP, MP))
        bildirimYazisi = context.yazi("", 21f, 600, AracRenk.YAZI, satir = 2).apply {
            background = Tema.duz(AracRenk.SECILI, 16f, o.d)
            setPadding(o.px(24), o.px(16), o.px(24), o.px(16))
            gravity = Gravity.CENTER
            visibility = GONE
            elevation = o.px(20).toFloat()
        }
        addView(bildirimYazisi, flp(WC, WC, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, alt = o.px(28)))
        dokunmaIzi.elevation = o.px(30).toFloat()
        addView(dokunmaIzi, flp(MP, MP))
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
        removeCallbacks(ustuGizle); removeCallbacks(cizIsi)
        super.onDetachedFromWindow()
    }

    /** Kanallar tek tek yüklenirken art arda gelen haberleri birleştirip tek kez çizer. */
    override fun depoDegisti() = cizIste(gecikme = 600)

    /** Ölçüler ekranın gerçek boyuna göre: boy değişince yeniden çizilir. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (ekranKatmani.childCount > 0) post { ciz() }
    }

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

    /** Araçtan ve telefondaki denemeden gelen bütün dokunmalar buradan geçer. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        sonEtkilesim = SystemClock.uptimeMillis()
        if (gecisVar) return true
        // İz, dokunmanın işinden önce çizilsin: ağır bir ekran açılacaksa bile tepki hemen görünür
        if (e.actionMasked == MotionEvent.ACTION_DOWN) dokunmaIzi.goster(e.x, e.y)
        return super.dispatchTouchEvent(e)
    }

    fun dokun(x: Float, y: Float) {
        sonDokunmaDegisimi = degisimSayaci
        val t = SystemClock.uptimeMillis()
        val d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val u = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0)
        dispatchTouchEvent(d); dispatchTouchEvent(u)
        d.recycle(); u.recycle()
    }

    /**
     * Android Auto iki hızlı dokunmayı onClick yerine "yakınlaştır" olarak verir; işlenmezse dokunma kaybolur.
     * [ilkiGeldi]: ilk dokunma onClick olarak ulaştı mı. [yaricapPx]: iki dokunmanın çift sayılabildiği uzaklık.
     */
    fun ciftDokun(x: Float, y: Float, ilkiGeldi: Boolean, yaricapPx: Float) {
        // İlk dokunma ekranı değiştirdiyse ikincisi artık başka bir düğmeye denk gelir
        if (ilkiGeldi && degisimSayaci != sonDokunmaDegisimi) return
        val pencere = pencereKatmani.visibility == VISIBLE
        // Konum ilk dokunmanındır. Yarıçap tuş adımından büyükse ikinci rakam komşu tuş olabilir: yanlış rakam yazmayalım
        if (pinAcik && o.px(aracPinTusAdimiDp) <= yaricapPx) { Log.i(TAG, "Çift dokunma PIN'de belirsiz, atlandı"); return }
        val tekrarli = pencere || klavyeAcik || tekrarDugmeleri.any { v ->
            val r = Rect()
            v.isShown && v.getGlobalVisibleRect(r) && r.contains(x.toInt(), y.toInt())
        }
        when {
            !ilkiGeldi && tekrarli -> { dokun(x, y); dokun(x, y) }
            !ilkiGeldi || tekrarli -> dokun(x, y)
        }
    }

    /** [dy] > 0: parmak yukarı (içerik aşağı kayar). */
    fun kaydir(dy: Float) {
        sonEtkilesim = SystemClock.uptimeMillis()
        if (pencereKatmani.visibility == VISIBLE) return
        when (mod) {
            Mod.ANA -> kaydirici?.scrollBy(0, dy.toInt())
            Mod.OYNATICI -> {
                // Liste kayabildiği sürece liste kayar; başındayken aşağı kaydırma videoyu küçültür
                val l = siraListesi
                if (l != null && l.canScrollVertically(if (dy > 0) 1 else -1)) {
                    l.scrollBy(0, dy.toInt())
                    sonListeKaymasi = sonEtkilesim
                    kaydirmaBirikimi = 0f
                } else if (sonEtkilesim - sonListeKaymasi > 400) {
                    kaydirmaBirikimi += dy
                    if (kaydirmaBirikimi < -o.px(60)) { kaydirmaBirikimi = 0f; kucult() }
                }
            }
            else -> {}
        }
    }

    fun firlat(vy: Float) {
        sonEtkilesim = SystemClock.uptimeMillis()
        if (pencereKatmani.visibility == VISIBLE) return
        if (mod == Mod.ANA) kaydirici?.fling(-vy.toInt())
        if (mod == Mod.OYNATICI) {
            if (sonEtkilesim - sonListeKaymasi < 400) siraListesi?.fling(-vy.toInt())
            else if (vy > o.px(800)) kucult()
        }
    }

    /** Geri tuşu / AA geri: bir üst duruma döner. */
    fun geri(): Boolean {
        when {
            pencereKatmani.visibility == VISIBLE -> pencereKapat()
            mod == Mod.GENIS -> { mod = Mod.OYNATICI; ciz() }
            mod == Mod.OYNATICI -> kucult()
            mod == Mod.ANA && sekme == Sekme.KANAL_ICI -> { sekme = Sekme.KANALLAR; ciz() }
            mod == Mod.ANA && (sekme == Sekme.SECTIKLERIM || (bolum != null && sekme == Sekme.ANASAYFA)) -> bolumdenCik()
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
            "oynatici", "genis", "hiz", "mini" -> {
                val l = Depo.anaSayfa(k)
                if (l.isNotEmpty()) { Oynatma.baslat(k, l, 0); mod = when (ekran) { "genis" -> Mod.GENIS; "mini" -> Mod.ANA; else -> Mod.OYNATICI }; ciz() }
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
            gosterilenler.remove(kaydirmaAnahtari())
            kaydirmaYeri.remove(kaydirmaAnahtari())
            kaydirici = null
            GenelAkis.ac(this, { cizIste() }) {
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

    /** Bölümden çıkış: kişilerde Bölümler sayfasına, Genel'de Tümü'ne. */
    private fun bolumdenCik() {
        bolum = null
        sekme = if (kisi?.genelMi == true) Sekme.ANASAYFA else Sekme.BOLUMLER
        ciz()
    }

    private fun bolumAc(id: String?) {
        bolum = id; genelHata = false; sekme = Sekme.ANASAYFA
        kaydirmaYeri.remove(kaydirmaAnahtari()); gosterilenler.remove(kaydirmaAnahtari())
        ciz()
    }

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

    private var pinAcik = false

    private fun pencereAc(v: View, pin: Boolean = false) {
        degisimSayaci++
        pinAcik = pin
        pencereKatmani.removeAllViews()
        pencereKatmani.addView(v)
        pencereKatmani.visibility = VISIBLE
        removeCallbacks(ustuGizle)
    }

    private fun pencereKapat() {
        degisimSayaci++
        pinAcik = false
        pencereKatmani.removeAllViews()
        pencereKatmani.visibility = GONE
        if (mod == Mod.GENIS) ustuGorunur(true)
        if (bekleyenCiz) { bekleyenCiz = false; cizIste() }
    }

    // ======================= Çizim =======================

    private fun ciz() {
        removeCallbacks(cizIsi)
        degisimSayaci++
        kaydirici?.let { kaydirmaYeri[cizilenAnahtar] = it.scrollY }
        cizilenAnahtar = kaydirmaAnahtari()
        ekranKatmani.removeAllViews()
        ilerlemeler.clear(); oynatDugmeleri.clear(); zamanYazilari.clear(); hizDugmeleri.clear(); tekrarDugmeleri.clear()
        videoUstu.removeAllViews()
        kaydirici = null
        siraListesi = null
        gizlenenKatman = null
        aramaYazisi = null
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
        kaydirici?.let { s -> kaydirmaYeri[cizilenAnahtar]?.let { y -> s.post { s.scrollTo(0, y) } } }
        dinamikGuncelle()
        requestLayout()
    }

    private fun kaydirmaAnahtari() = "${kisi?.id}/$sekme/$bolum/${acikKanal?.url}/$kanalSira/${if (sekme == Sekme.ARA) aramaMetni else ""}"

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
        zamanYazilari.forEach { t ->
            t.text = if (t.tag == "konum") sureYazi(Oynatma.konum.toInt()).ifEmpty { "0:00" } else sureYazi(Oynatma.sure.toInt()) }
        hizDugmeleri.forEach { it.ayarla(null, "Hız ${hizYazi(Oynatma.hiz)}") }
    }

    // ---------- Kim izliyor? ----------

    private fun kimEkrani(): View {
        val c = context
        val kok = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        kok.addView(c.yazi("Kim izliyor?", 36f, 700, AracRenk.YAZI), llp(WC, WC, alt = o.px(28)))
        val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val boyDp = (yukseklikDp - 170).coerceIn(230f, 330f)
        val enDp = minOf(260f, (genislikDp - 40 - 3 * 20) / 4)
        Kisi.entries.forEachIndexed { i, k ->
            val kart = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = c.aracYuzeyi(koseDp = 20f, secili = k == Depo.sonKisi)
                tikla { kisiyeGir(k) }
            }
            kart.addView(c.rozet(k.ad, k.renk, 112, harf = k.harf).apply {
                if (k == Depo.sonKisi) background = Tema.duz(AracRenk.ZEMIN, 56f, o.d) }, llp(o.px(112), o.px(112)))
            kart.addView(c.yazi(k.ad, 30f, 700, AracRenk.YAZI), llp(WC, WC, ust = o.px(18)))
            val bilgi = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            if (k.genelMi) bilgi.addView(c.ikon(R.drawable.ic_a_kilit, AracRenk.IKINCIL), llp(o.px(24), o.px(24), sag = o.px(6)))
            bilgi.addView(c.yazi(if (k.genelMi) "Bütün YouTube" else "${Depo.videoSayisi(k)} video", 21f, 500, AracRenk.IKINCIL))
            kart.addView(bilgi, llp(WC, WC, ust = o.px(8)))
            satir.addView(kart, llp(o.px(enDp), o.px(boyDp), sol = if (i == 0) 0 else o.px(20)))
        }
        kok.addView(satir)
        return kok
    }

    private fun kisiyeGir(k: Kisi) {
        if (!k.genelMi) { kisiSec(k); return }
        pencereAc(context.pinPaneli("Genel için PIN", ::pencereKapat) {
            // Pencere önce kapanmış görünsün; bu arada gelen dokunma arkadaki kişi kartına gitmesin
            gecisVar = true
            post { gecisVar = false; kisiSec(Kisi.GENEL) }
        }, pin = true)
    }

    // ---------- Ana kabuk: sol menü + sayfa + küçük oynatıcı ----------

    /** Hazırlanıp başlatılmamış video kişilerde "Devam et" kartıdır; küçük oynatıcı yalnız açılmış video içindir. */
    private val miniVar get() = Oynatma.simdiki != null && (!Oynatma.yuklenmedi || kisi?.genelMi == true)

    private fun anaKabuk(): View {
        val c = context
        val k = kisi ?: return kimEkrani()
        val kok = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        kok.addView(solMenu(k), llp(o.px(MENU_DP), MP))
        val orta = FrameLayout(c)
        orta.addView(when (sekme) {
            Sekme.ANASAYFA -> if (k.genelMi) genelAnaSayfa() else anaSayfa(k)
            Sekme.BOLUMLER -> bolumler(k)
            Sekme.KANALLAR -> kanallar(k)
            Sekme.KANAL_ICI -> kanalIci(k)
            Sekme.SECTIKLERIM -> sectiklerim(k)
            Sekme.ARA -> ara(k)
        }, flp(MP, MP))
        if (miniVar) orta.addView(miniOynatici(), flp(MP, o.px(88), Gravity.BOTTOM, sol = o.px(20), sag = o.px(20), alt = o.px(12)))
        kok.addView(orta, llp(0, MP, 1f))
        return kok
    }

    private fun solMenu(k: Kisi): View {
        val c = context
        val menu = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(AracRenk.MENU)
            setPadding(o.px(12), o.px(12), o.px(12), o.px(12))
        }
        val acik = when {
            sekme == Sekme.KANAL_ICI -> Sekme.KANALLAR
            sekme == Sekme.SECTIKLERIM || (sekme == Sekme.ANASAYFA && bolum != null && !k.genelMi) -> Sekme.BOLUMLER
            else -> sekme
        }
        listOf(
            Triple(R.drawable.ic_a_ev, "Ana sayfa", Sekme.ANASAYFA),
            Triple(R.drawable.ic_a_bolumler, "Bölümler", Sekme.BOLUMLER),
            Triple(R.drawable.ic_a_kanallar, "Kanallar", Sekme.KANALLAR),
            Triple(R.drawable.ic_a_ara, "Ara", Sekme.ARA),
        ).forEach { (res, ad, s) ->
            val secili = s == acik
            menu.addView(IkonDugme(c, res, ad, c.aracYuzeyi(if (secili) AracRenk.SECILI else AracRenk.MENU), dikey = true,
                boy = 20f, renk = AracRenk.YAZI, ikonDp = 32).apply {
                if (secili) resim?.setColorFilter(AracRenk.VURGU)
                tikla {
                    // Açık sayfanın düğmesi başa döndürür
                    if (s == sekme && (s != Sekme.ANASAYFA || bolum == null)) kaydirici?.scrollTo(0, 0)
                    if (s == Sekme.ANASAYFA) bolum = null
                    if (s == Sekme.KANALLAR) acikKanal = null
                    sekmeAc(s)
                }
            }, llp(MP, 0, 1f, alt = o.px(12)))
        }
        // Kişi değiştir: kişinin baş harfi ve adı
        menu.addView(LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            background = c.aracYuzeyi(AracRenk.MENU)
            addView(c.rozet(k.ad, k.renk, 40, harf = k.harf), llp(o.px(40), o.px(40), alt = o.px(3)))
            addView(c.yazi(k.ad, 20f, 600, AracRenk.YAZI), llp(WC, WC))
            tikla { mod = Mod.KIM; ciz() }
        }, llp(MP, 0, 1f))
        return menu
    }

    /** Sayfa başlığı; [geri] verilirse solunda büyük geri düğmesi olur. */
    private fun baslikSatiri(baslik: String, ek: String? = null, geri: (() -> Unit)? = null): LinearLayout {
        val c = context
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = o.px(if (geri != null) 64 else 40)
            if (geri != null) addView(IkonDugme(c, R.drawable.ic_a_geri, "", c.aracYuzeyi(), dikey = false, ikonDp = 36).apply { tikla(geri) },
                llp(o.px(76), o.px(64), sag = o.px(16)))
            addView(c.yazi(baslik, 28f, 700, AracRenk.YAZI))
            if (ek != null) addView(c.yazi(ek, 21f, 500, AracRenk.IKINCIL), llp(WC, WC, sol = o.px(14)))
        }
    }

    /** Sabit üst bölüm + aşağı kayan içerik. Sona yaklaşınca [sonaYakin] çağrılır (sonsuz kaydırma). */
    private fun kaydirilanSayfa(ust: View?, govde: View, kaydi: (() -> Unit)? = null, sonaYakin: (() -> Unit)? = null): View {
        val c = context
        val sv = ScrollView(c).apply {
            isVerticalScrollBarEnabled = true
            isFillViewport = true
            clipToPadding = false
            overScrollMode = OVER_SCROLL_NEVER
            setPadding(o.px(20), if (ust == null) o.px(24) else 0, o.px(20), o.px(if (miniVar) 124 else 20))
        }
        sv.addView(govde)
        sv.setOnScrollChangeListener { v, _, y, _, _ ->
            sonKayma = SystemClock.uptimeMillis()
            kaydi?.invoke()
            if (govde.height - (y + v.height) < o.px(500)) sonaYakin?.invoke()
        }
        kaydirici = sv
        val kok = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        if (ust != null) kok.addView(ust, llp(MP, WC, sol = o.px(20), ust = o.px(12), sag = o.px(20), alt = o.px(14)))
        kok.addView(sv, llp(MP, 0, 1f))
        return kok
    }

    private val sayfaGenislikDp get() = genislikDp - MENU_DP - 40

    /**
     * Üç sütun video kartı. Uzun listelerde kartlar parça parça eklenir: sona yaklaşınca ekran baştan
     * çizilmeden yeni satırlar eklenir; hepsi bitince [bitince] çağrılır (internetten devamı).
     */
    private fun videoSayfasi(ust: View?, tumu: List<VideoOge>, secildi: (VideoOge) -> Unit, bos: String, ilk: View? = null,
                             gorunen: ((Int) -> Unit)? = null, bitince: (() -> Unit)? = null): View {
        val c = context
        if (tumu.isEmpty() && ilk == null) return kaydirilanSayfa(ust, bosMesaj(bos))
        val anahtar = kaydirmaAnahtari()
        val govde = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val toplam = tumu.size + (if (ilk != null) 1 else 0)
        var sayi = 0
        fun ekle(kadar: Int) {
            for (bas in sayi until minOf(kadar, toplam) step SUTUN) {
                val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
                for (i in bas until bas + SUTUN) {
                    val v = when {
                        i >= toplam -> View(c)
                        ilk != null && i == 0 -> ilk
                        else -> tumu[if (ilk != null) i - 1 else i].let { v -> videoKarti(v).apply { tikla { secildi(v) } } }
                    }
                    satir.addView(v, llp(0, WC, 1f, sol = if (i == bas) 0 else o.px(20)))
                }
                govde.addView(satir, llp(MP, WC, alt = o.px(30)))
            }
            sayi = minOf(kadar, toplam)
            gosterilenler[anahtar] = kadar
        }
        ekle(gosterilenler[anahtar] ?: SAYFA_KART)
        var ekleniyor = false
        var sayfa: ScrollView? = null
        val gorunum = kaydirilanSayfa(ust, govde, kaydi = {
            sayfa?.let { s -> if (gorunen != null && govde.height > 0)
                gorunen(((s.scrollY + s.height) * sayi / govde.height + 1).coerceAtMost(sayi)) }
        }) {
            if (sayi < toplam) {
                if (!ekleniyor) { ekleniyor = true; post { ekle(sayi + SAYFA_KART); ekleniyor = false } }
            } else bitince?.invoke()
        }
        sayfa = kaydirici
        return gorunum
    }

    private val kartResimDp get() = ((sayfaGenislikDp - (SUTUN - 1) * 20) / SUTUN * 9 / 16).toInt()

    private fun videoKarti(v: VideoOge): AracVideoKarti {
        val genelMi = kisi?.genelMi == true
        return AracVideoKarti(context, v, kartResimDp,
            ekle = if (genelMi) ({ pencereAc(context.eklePaneli(v, null, ::pencereKapat, ::bildir)) }) else null,
            etiket = if (!genelMi && v.genelden) "Genel'den eklendi" else null)
    }

    private fun bosMesaj(m: String): View = context.yazi(m, 24f, 500, AracRenk.IKINCIL, satir = 4).apply {
        gravity = Gravity.CENTER; setPadding(o.px(60), o.px(60), o.px(60), o.px(60))
    }

    // ---------- Ana sayfa ----------

    /** Kişinin ana sayfası: ilk kart kaldığı video, sonra bütün videolar. Bölüm seçiliyse yalnız o bölüm. */
    private fun anaSayfa(k: Kisi): View {
        val b = bolum
        val tumu = Sira.kur(Depo.anaSayfa(k), b, karisik = false)
        val devam = Oynatma.simdiki?.takeIf { b == null && Oynatma.yuklenmedi }
        val ust = b?.let { baslikSatiri(Depo.kategoriAdi(it), "${tumu.size} video", ::bolumdenCik) }
        return videoSayfasi(ust, if (devam == null) tumu else tumu.filter { it.id != devam.id }, { v -> siradanAc(tumu, v) },
            if (b != null) "Bu bölümde video yok." else "Henüz video yok. Telefonda Video ekle'den ya da Genel'den ekleyebilirsin.",
            ilk = devam?.let { devamKarti(it) })
    }

    private fun devamKarti(v: VideoOge): View {
        val kalanSn = (Oynatma.sure - Oynatma.konum).toInt()
        val oran = if (Oynatma.sure > 0) (Oynatma.konum / Oynatma.sure).toFloat() else 0f
        val kalan = if (Oynatma.sure > 0) "${(kalanSn + 59) / 60} dk kaldı" else ""
        return AracVideoKarti(context, v, kartResimDp, null, devam = AracVideoKarti.Devam(oran, kalan)).apply {
            tikla { mod = Mod.OYNATICI; if (Oynatma.yuklenmedi) Oynatma.oynatDuraklat(); ciz() }
        }
    }

    /** Karışık açıksa dokunulan video başta, kalanı karışık; değilse liste olduğu gibi. */
    private fun siradanAc(liste: List<VideoOge>, v: VideoOge) {
        if (karisik) videoAc(listOf(v) + Sira.kur(liste - v, null, true), 0) else videoAc(liste, liste.indexOf(v))
    }

    /** Genel · Tümü: ilgi alanına göre karışım (GenelAkis). Bölümler YouTube aramasıdır. */
    private fun genelAnaSayfa(): View {
        bolum?.let { return genelBolum(it) }
        GenelAkis.guncelle()
        val tumu = GenelAkis.liste
        return videoSayfasi(bolumDugmeleri(), tumu, { v -> videoAc(tumu, tumu.indexOf(v)) },
            if (GenelAkis.yukleniyor) "YouTube'dan getiriliyor…" else "Video yok. İnternet gelince kendiliğinden dolacak.",
            gorunen = { n -> GenelAkis.gorundu(n) }, bitince = { GenelAkis.dahaFazla() })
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
                if (sekme == Sekme.ANASAYFA && kisi?.genelMi == true) cizIste(BEKLENEN_MS)
            }
        }
        val liste = genelListe
        return videoSayfasi(bolumDugmeleri(), liste, { v -> videoAc(liste, liste.indexOf(v)) },
            if (genelYukleniyor) "YouTube'dan getiriliyor…" else "Video gelmedi. Yeniden denemek için bölüme bir daha dokun; kayıtlı öneriler Tümü'nde.",
            bitince = { dahaFazla(genelDevam, { genelYukleniyor }, { genelYukleniyor = it }) { s ->
                genelListe = (genelListe + s.videolar).distinctBy { it.id }; genelDevam = s.devam } })
    }

    /** Genel'in üstündeki bölüm düğmeleri. Sığmayanlar Bölümler sayfasındadır; oradan seçilen son düğmede görünür. */
    private fun bolumDugmeleri(): View {
        val c = context
        val kisa = GENEL_BOLUMLERI.take(4)
        val gorunenler = bolum.let { b -> if (b == null || b in kisa) kisa else kisa.dropLast(1) + b }
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            (listOf<String?>(null) + gorunenler).forEachIndexed { i, b ->
                addView(Dugme(c, b ?: "Tümü", c.aracYuzeyi(secili = bolum == b), 22f, AracRenk.YAZI, 600).apply { tikla { bolumAc(b) } },
                    llp(0, o.px(64), 1f, sol = if (i == 0) 0 else o.px(12)))
            }
        }
    }

    private fun dahaFazla(devam: (() -> YtKaynak.Sayfa)?, yukleniyor: () -> Boolean, yukle: (Boolean) -> Unit,
                          ekle: (YtKaynak.Sayfa) -> Unit) {
        val d = devam ?: return
        if (yukleniyor()) return
        yukle(true)
        YtKaynak.calistir(d) { r ->
            yukle(false)
            r.onSuccess { ekle(it); cizIste(BEKLENEN_MS) }
        }
    }

    // ---------- Bölümler ----------

    private fun kutuIzgarasi(kutular: List<View>, boyDp: Int): View {
        val izgara = context.izgara(kutular, SUTUN, 16, 16)
        for (i in 0 until izgara.childCount) (izgara.getChildAt(i) as LinearLayout).let { s ->
            for (j in 0 until s.childCount) s.getChildAt(j).layoutParams.height = o.px(boyDp)
        }
        return izgara
    }

    private fun bolumler(k: Kisi): View {
        val c = context
        if (k.genelMi) return kaydirilanSayfa(baslikSatiri("Bölümler"), kutuIzgarasi(GENEL_BOLUMLERI.map { b ->
            AracBolumKutusu(c, b, null, null, null).apply { tikla { bolumAc(b) } } }, 104))
        val videolar = Depo.anaSayfa(k).groupBy { it.kategori }
        val kutular = mutableListOf<View>(
            AracBolumKutusu(c, "Seçtiklerim", "${Depo.secilenler(k).size} video", null, R.drawable.ic_a_yildiz).apply {
                tikla { bolum = null; sekmeAc(Sekme.SECTIKLERIM) } },
            AracBolumKutusu(c, "Karışık oynat", if (karisik) "Açık" else "Kapalı", null, R.drawable.ic_a_karisik, secili = karisik).apply {
                tikla { karisik = !karisik; bildir(if (karisik) "Videolar karışık sırayla oynayacak" else "Videolar sırayla oynayacak"); ciz() } })
        Depo.bolumler(k).forEach { b ->
            val l = videolar[b.id].orEmpty()
            kutular += AracBolumKutusu(c, b.ad, "${l.size} video", l.firstOrNull()?.kucukResim, null).apply { tikla { bolumAc(b.id) } }
        }
        return kaydirilanSayfa(baslikSatiri("Bölümler"), kutuIzgarasi(kutular, 104))
    }

    private fun sectiklerim(k: Kisi): View {
        val liste = Depo.secilenler(k)
        return videoSayfasi(baslikSatiri("Seçtiklerim", "${liste.size} video", ::bolumdenCik), liste, { v -> siradanAc(liste, v) },
            "Seçtiklerin burada görünür. Genel'deki Ekle düğmesiyle ya da telefondan video ekleyebilirsin.")
    }

    // ---------- Kanallar ----------

    private fun kanallar(k: Kisi): View {
        val c = context
        val liste = Depo.kanallar(k)
        val baslik = baslikSatiri("Kanallar", "${liste.size} kanal")
        if (liste.isEmpty()) return kaydirilanSayfa(baslik, bosMesaj(
            "Henüz kanal yok. Genel'de bir kanalın yanındaki Ekle ile ya da telefondan kanal ekleyebilirsin."))
        return kaydirilanSayfa(baslik, kutuIzgarasi(liste.map { kanal ->
            AracKanalKutusu(c, kanal, Depo.yeniSayisi(kanal),
                if (k.genelMi) ({ pencereAc(c.eklePaneli(null, kanal, ::pencereKapat, ::bildir)) }) else null).apply { tikla { kanalAc(kanal) } }
        }, 116))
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
            if (sekme == Sekme.KANAL_ICI) cizIste(BEKLENEN_MS)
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
            while (s.devam != null && n < 15) { s = s.devam(); ek += s.videolar; n++ }
            ek to s.devam
        }) { r ->
            kanalYukleniyor = false
            r.onSuccess { (ek, devam) ->
                if (acikKanal?.url != kanal.url) return@onSuccess
                kanalListesi = (kanalListesi + ek.map { it.copy(kategori = kanal.kategori) }).distinctBy { it.id }
                kanalDevam = devam
            }
            if (sekme == Sekme.KANAL_ICI) cizIste(BEKLENEN_MS)
        }
    }

    private fun kanalIci(k: Kisi): View {
        val c = context
        val kanal = acikKanal ?: return kanallar(k)
        val ust = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ust.addView(IkonDugme(c, R.drawable.ic_a_geri, "", c.aracYuzeyi(), dikey = false, ikonDp = 36).apply {
            tikla { sekme = Sekme.KANALLAR; acikKanal = null; ciz() }
        }, llp(o.px(76), o.px(64), sag = o.px(14)))
        ust.addView(c.rozet(kanal.ad, Tema.renkFor(kanal.ad), 64, kanal.avatar), llp(o.px(64), o.px(64), sag = o.px(12)))
        val adlar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        adlar.addView(c.yazi(kanal.ad, 24f, 700, AracRenk.YAZI, satir = 2))
        adlar.addView(c.yazi(if (kanalYukleniyor) "Yükleniyor…" else "${kanalListesi.size} video", 19f, 500, AracRenk.IKINCIL),
            llp(WC, WC, ust = o.px(2)))
        ust.addView(adlar, llp(0, WC, 1f))
        if (k.genelMi) ust.addView(c.yanDugme(R.drawable.ic_a_ekle, "Ekle") {
            pencereAc(c.eklePaneli(null, kanal, ::pencereKapat, ::bildir)) }, llp(o.px(112), o.px(64), sol = o.px(12)))
        if (!kanal.listeMi) listOf("En yeni", "Popüler", "En eski").forEachIndexed { i, ad ->
            ust.addView(Dugme(c, ad, c.aracYuzeyi(secili = kanalSira == i), 21f, AracRenk.YAZI, 600).apply {
                tikla { kanalSira = i; if (i == 2 && kanalDevam != null) tumunuYukle(kanal); ciz() }
            }, llp(o.px(118), o.px(64), sol = o.px(12)))
        }
        val liste = when (kanalSira) {
            1 -> kanalListesi.sortedByDescending { it.izlenme }
            2 -> kanalListesi.reversed()
            else -> kanalListesi
        }
        return videoSayfasi(ust, liste, { v -> videoAc(liste, liste.indexOf(v)) },
            if (kanalYukleniyor) "Kanal videoları getiriliyor…" else "Bu kanalda video bulunamadı.", bitince = {
                if (kanalSira == 0) dahaFazla(kanalDevam, { kanalYukleniyor }, { kanalYukleniyor = it }) { s ->
                    kanalListesi = (kanalListesi + s.videolar.map { it.copy(kategori = kanal.kategori) }).distinctBy { it.id }
                    kanalDevam = s.devam
                }
            })
    }

    // ---------- Ara ----------

    private fun aramaKutusuYazisi(k: Kisi) = when {
        dinliyor -> "Dinliyorum…"
        aramaMetni.isNotEmpty() -> aramaMetni + if (klavyeAcik) "|" else ""
        gidiyor == true -> "Araç giderken yazılamaz, mikrofona dokun"
        k.genelMi -> "YouTube'da ara"
        else -> "${k.iyelik} videolarında ara"
    }

    private fun aramaYazisiniYenile(k: Kisi) {
        aramaYazisi?.text = aramaKutusuYazisi(k)
        aramaYazisi?.setTextColor(if (aramaMetni.isEmpty() || dinliyor) AracRenk.IKINCIL else AracRenk.YAZI)
    }

    private fun ara(k: Kisi): View {
        val c = context
        val ust = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val kutu = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = c.aracYuzeyi()
            setPadding(o.px(20), 0, o.px(20), 0)
            addView(c.ikon(R.drawable.ic_a_ara, AracRenk.IKINCIL), llp(o.px(32), o.px(32), sag = o.px(14)))
            addView(c.yazi("", 24f, 600).also { aramaYazisi = it }, llp(0, WC, 1f))
            tikla {
                val aa = aaKlavyesi
                when {
                    gidiyor == false -> { klavyeAcik = true; ciz() }
                    gidiyor == null && aa != null -> aa(k)
                    else -> bildir("Araç giderken yazılamaz, mikrofona dokun")
                }
            }
        }
        aramaYazisiniYenile(k)
        satir.addView(kutu, llp(0, o.px(76), 1f))
        satir.addView(IkonDugme(c, R.drawable.ic_mikrofon, "Söyle", c.aracYuzeyi(AracRenk.VURGU), dikey = false, boy = 23f,
            renk = AracRenk.VURGU_YAZI, ikonDp = 34).apply { tikla { sesliAra() } }, llp(o.px(148), o.px(76), sol = o.px(12)))
        ust.addView(satir)

        if (klavyeAcik && gidiyor == false) {
            // Harf yazılırken yalnız kutudaki yazı değişir, sayfa baştan çizilmez
            ust.addView(Klavye(c) { t ->
                when (t) {
                    "Sil" -> aramaMetni = aramaMetni.dropLast(1)
                    "Ara" -> { klavyeAcik = false; aramaYap(aramaMetni); return@Klavye }
                    else -> if (aramaMetni.length < 60) aramaMetni += t
                }
                aramaYazisiniYenile(k)
            }, llp(MP, WC, ust = o.px(8)))
            return kaydirilanSayfa(ust, View(c))
        }
        val sonuc = aramaSonuc
        if (aramaYukleniyor && sonuc.isNullOrEmpty()) return kaydirilanSayfa(ust, bosMesaj("Aranıyor…"))
        if (sonuc != null) {
            ust.addView(c.yazi("“$aramaMetni” için ${sonuc.size} sonuç", 22f, 600, AracRenk.IKINCIL), llp(WC, WC, ust = o.px(14)))
            return videoSayfasi(ust, sonuc, { v -> videoAc(sonuc, sonuc.indexOf(v)) }, "Sonuç yok. Başka bir kelime dene.", bitince = {
                if (k.genelMi) dahaFazla(aramaDevam, { aramaYukleniyor }, { aramaYukleniyor = it }) { s ->
                    aramaSonuc = ((aramaSonuc ?: emptyList()) + s.videolar).distinctBy { it.id }; aramaDevam = s.devam
                }
            })
        }
        val govde = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val son = Depo.sonAramalar(k)
        if (son.isNotEmpty()) {
            govde.addView(c.yazi("Son aramalar", 22f, 600, AracRenk.IKINCIL), llp(WC, WC, ust = o.px(8), alt = o.px(12)))
            govde.addView(kutuIzgarasi(son.map { s ->
                Dugme(c, s, c.aracYuzeyi(), 22f, AracRenk.YAZI, 600).apply {
                    setPadding(o.px(16), 0, o.px(16), 0); tikla { aramaMetni = s; aramaYap(s) } }
            }, 72), llp(MP, WC))
        }
        return kaydirilanSayfa(ust, govde)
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
                if (sekme == Sekme.ARA) cizIste(BEKLENEN_MS)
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
            ara = { m -> if (dinliyor) aramaYazisi?.apply { text = m; setTextColor(AracRenk.YAZI) } },
            sonuc = { metin ->
                dinliyor = false
                if (metin.isNullOrBlank()) { ciz() } else { aramaMetni = metin; aramaYap(metin) }
            })
    }

    // ---------- Küçük oynatıcı ----------

    private fun miniOynatici(): View {
        val c = context
        val v = Oynatma.simdiki!!
        val buyut = { mod = Mod.OYNATICI; if (Oynatma.yuklenmedi) Oynatma.oynatDuraklat(); ciz() }
        val kutu = FrameLayout(c).apply {
            background = c.aracYuzeyi()
            yuvarla(14f)
            elevation = o.px(12).toFloat()
            tikla(buyut)
        }
        val satir = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // Video oynuyorsa resmin üstüne WebView gelir; hazırlanmış ama başlamamışsa resim görünür
        val resim = c.aracResmi(v.kucukResim, 0f)
        satir.addView(resim, llp(o.px(156), o.px(88), sag = o.px(16)))
        if (!Oynatma.yuklenmedi) { videoHedefi = resim; hedefKose = 0f }
        satir.addView(c.yazi(v.baslik, 22f, 600, AracRenk.YAZI, satir = 2), llp(0, WC, 1f, sag = o.px(8)))
        fun dugme(ikon: Int, ad: String, enDp: Int, is_: () -> Unit) = c.yanDugme(ikon, ad, AracRenk.SECILI, 21f, 30, is_).also {
            satir.addView(it, llp(o.px(enDp), o.px(72), sag = o.px(8))) }
        val oynat = dugme(R.drawable.ic_a_duraklat, "Duraklat", 134) { Oynatma.oynatDuraklat() }
        oynatDugmeleri += { oy -> oynat.ayarla(if (oy) R.drawable.ic_a_duraklat else R.drawable.ic_a_oynat, if (oy) "Duraklat" else "Oynat") }
        dugme(R.drawable.ic_a_sonraki, "Sonraki", 126) { Oynatma.sonraki() }
        dugme(R.drawable.ic_a_kapat, "Kapat", 112) { kapat() }
        kutu.addView(satir, flp(MP, MP))
        kutu.addView(Cubuk(c, 0, AracRenk.VURGU).also { ilerlemeler += it }, flp(MP, o.px(4), Gravity.BOTTOM))
        // küçük oynatıcıdaki videoya dokununca da büyür
        videoUstu.addView(View(c).apply { tikla(buyut) }, flp(MP, MP))
        return kutu
    }

    /** Video kapanır; kişilerde ana sayfanın ilk kartında "Devam et" olarak bekler. */
    private fun kapat() {
        Oynatma.kapat()
        kisi?.takeIf { !it.genelMi }?.let { Oynatma.hazirla(it, Depo.anaSayfa(it), Depo.sonVideo(it)) }
        ciz()
    }

    // ---------- Oynatıcı ----------

    private fun oynaticiEkrani(): View {
        val c = context
        val v = Oynatma.simdiki ?: run { mod = Mod.ANA; return anaKabuk() }
        val kok = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(o.px(20), o.px(16), o.px(20), 0)
        }

        // Sol: video, ilerleme, düğmeler. Video, altına en az 88 dp düğme sığacak en büyük boyda.
        val alanDp = yukseklikDp - 32
        val videoEnDp = minOf((alanDp - 44 - 88) * 16 / 9, genislikDp * .6f)
        val videoBoyDp = videoEnDp * 9 / 16
        val sol = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val videoAlani = FrameLayout(c).apply { setBackgroundColor(Color.BLACK) }
        sol.addView(videoAlani, llp(MP, o.px(videoBoyDp)))
        videoHedefi = videoAlani; hedefKose = 14f
        sol.addView(zamanSatiri(20f, 8), llp(MP, o.px(44)))
        val dugmeler = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        oynatmaDugmeleri(20f, 34).forEachIndexed { i, d -> dugmeler.addView(d, llp(0, MP, 1f, sol = if (i == 0) 0 else o.px(12))) }
        sol.addView(dugmeler, llp(MP, o.px(minOf(112f, alanDp - 44 - videoBoyDp))))
        kok.addView(sol, llp(o.px(videoEnDp), MP))

        // Sağ: tam ekran, hız, küçült; başlık; sıradaki videolar
        val sag = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        val ust = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL }
        ust.addView(c.yanDugme(R.drawable.ic_a_tam, "Tam ekran", AracRenk.SECILI) { mod = Mod.GENIS; ciz() }, llp(0, MP, 1.35f))
        ust.addView(hizDugmesi(), llp(0, MP, 1f, sol = o.px(12)))
        ust.addView(c.yanDugme(R.drawable.ic_a_asagi, "Küçült") { kucult() }, llp(0, MP, 1.05f, sol = o.px(12)))
        sag.addView(ust, llp(MP, o.px(80)))
        val ad = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val adlar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        adlar.addView(c.yazi(v.baslik, 25f, 600, AracRenk.YAZI, satir = 3).apply { setLineSpacing(0f, 1.04f) })
        adlar.addView(c.yazi(v.kanal, 20f, 500, AracRenk.IKINCIL), llp(WC, WC, ust = o.px(4)))
        ad.addView(adlar, llp(0, WC, 1f))
        if (kisi?.genelMi == true) ad.addView(c.yanDugme(R.drawable.ic_a_ekle, "Ekle") {
            pencereAc(c.eklePaneli(v, null, ::pencereKapat, ::bildir)) }, llp(o.px(112), o.px(68), sol = o.px(12)))
        sag.addView(ad, llp(MP, WC, ust = o.px(16)))

        val siradakiler = Oynatma.sonrakiler.take(20)
        if (siradakiler.isNotEmpty()) {
            sag.addView(c.yazi("Sıradaki videolar", 22f, 600, AracRenk.IKINCIL), llp(WC, WC, ust = o.px(16), alt = o.px(10)))
            val liste = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
            siradakiler.forEach { s ->
                val oge = LinearLayout(c).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    background = c.aracYuzeyi(); minimumHeight = o.px(100)
                    setPadding(o.px(12), o.px(10), o.px(12), o.px(10))
                    tikla { Oynatma.siradaki(s) }
                }
                oge.addView(c.aracResmi(s.kucukResim, 8f), llp(o.px(136), o.px(76), sag = o.px(14)))
                oge.addView(c.yazi(s.baslik, 22f, 600, AracRenk.YAZI, satir = 3), llp(0, WC, 1f))
                liste.addView(oge, llp(MP, WC, alt = o.px(12)))
            }
            val sv = ScrollView(c).apply {
                isVerticalScrollBarEnabled = false; overScrollMode = OVER_SCROLL_NEVER
                addView(liste)
            }
            siraListesi = sv
            sag.addView(sv, llp(MP, 0, 1f))
        }
        kok.addView(sag, llp(0, MP, 1f, sol = o.px(20)))

        // Videonun kendisine dokunmak da tam ekran yapar
        videoUstu.addView(View(c).apply { tikla { mod = Mod.GENIS; ciz() } }, flp(MP, MP))
        return kok
    }

    /** Önceki, 10 sn geri, Oynat/Duraklat, 10 sn ileri, Sonraki. */
    private fun oynatmaDugmeleri(boy: Float, ikonDp: Int, koseDp: Float = 14f, sonra: () -> Unit = {}): List<IkonDugme> {
        val c = context
        fun d(ikon: Int, ad: String, is_: () -> Unit) = c.dikDugme(ikon, ad, boy = boy, ikonDp = ikonDp, koseDp = koseDp) { is_(); sonra() }
        val oynat = c.dikDugme(R.drawable.ic_a_duraklat, "Duraklat", ana = true, boy = boy + 2, ikonDp = ikonDp + 6, koseDp = koseDp) {
            Oynatma.oynatDuraklat(); sonra() }
        oynatDugmeleri += { oy -> oynat.ayarla(if (oy) R.drawable.ic_a_duraklat else R.drawable.ic_a_oynat, if (oy) "Duraklat" else "Oynat") }
        val geri = d(R.drawable.ic_a_geri10, "10 sn geri") { Oynatma.sar(-10) }
        val ileri = d(R.drawable.ic_a_ileri10, "10 sn ileri") { Oynatma.sar(10) }
        tekrarDugmeleri += geri; tekrarDugmeleri += ileri
        return listOf(d(R.drawable.ic_a_onceki, "Önceki") { Oynatma.onceki() }, geri, oynat, ileri,
            d(R.drawable.ic_a_sonraki, "Sonraki") { Oynatma.sonraki() })
    }

    private fun hizDugmesi(): IkonDugme =
        context.yanDugme(R.drawable.ic_a_hiz, "Hız ${hizYazi(Oynatma.hiz)}") { pencereAc(context.hizPaneli(::pencereKapat)) }
            .also { hizDugmeleri += it }

    /** Geçen süre, ilerleme çizgisi, toplam süre. */
    private fun zamanSatiri(boy: Float, cizgiDp: Int): View {
        val c = context
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(c.yazi("0:00", boy, 600, AracRenk.YAZI).also { it.tag = "konum"; zamanYazilari += it })
            addView(Cubuk(c, AracRenk.IZ, AracRenk.VURGU).also { ilerlemeler += it }, llp(0, o.px(cizgiDp), 1f, sol = o.px(14), sag = o.px(14)))
            addView(c.yazi("", boy, 600, AracRenk.YAZI).also { it.tag = "sure"; zamanYazilari += it })
        }
    }

    // ---------- Tam ekran ----------

    private var gizlenenKatman: View? = null

    /** Tam ekrandaki düğmeleri gösterir; 3 saniye dokunulmazsa gizler. */
    private fun ustuGorunur(g: Boolean) {
        val v = gizlenenKatman ?: return
        v.animate().cancel()
        if (g) { v.visibility = VISIBLE; v.alpha = 1f } else v.animate().alpha(0f).setDuration(250).withEndAction { v.visibility = INVISIBLE }
        removeCallbacks(ustuGizle)
        if (g) postDelayed(ustuGizle, 3000)
    }

    private fun gecis(yon: GradientDrawable.Orientation) =
        GradientDrawable(yon, intArrayOf(Color.BLACK, Color.argb(217, 0, 0, 0), Color.TRANSPARENT))

    private fun genisEkran(): View {
        val c = context
        val v = Oynatma.simdiki ?: run { mod = Mod.ANA; return anaKabuk() }
        val kok = FrameLayout(c).apply { setBackgroundColor(Color.BLACK) }
        videoHedefi = kok; hedefKose = 0f
        val katman = FrameLayout(c)
        katman.addView(View(c).apply { tikla { ustuGorunur(gizlenenKatman?.visibility != VISIBLE || gizlenenKatman?.alpha == 0f) } }, flp(MP, MP))
        val gizlenenler = FrameLayout(c).apply { setBackgroundColor(Color.argb(92, 0, 0, 0)) }
        gizlenenler.addView(View(c).apply { background = gecis(GradientDrawable.Orientation.TOP_BOTTOM) }, flp(MP, o.px(170), Gravity.TOP))
        gizlenenler.addView(View(c).apply { background = gecis(GradientDrawable.Orientation.BOTTOM_TOP) }, flp(MP, o.px(150), Gravity.BOTTOM))

        // Sağ üst köşe boş: Android Auto kendi geri düğmesini oraya koyabilir
        val ust = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ust.addView(c.yanDugme(R.drawable.ic_a_tam_kapat, "Küçült", boy = 22f) { mod = Mod.OYNATICI; ciz() }, llp(o.px(146), o.px(76)))
        ust.addView(hizDugmesi(), llp(o.px(140), o.px(76), sol = o.px(12), sag = o.px(28)))
        val adlar = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        adlar.addView(c.yazi(v.baslik, 26f, 600, AracRenk.YAZI, satir = 2))
        adlar.addView(c.yazi(v.kanal, 20f, 500, AracRenk.IKINCIL), llp(WC, WC, ust = o.px(2)))
        ust.addView(adlar, llp(0, WC, 1f))
        gizlenenler.addView(ust, flp(MP, WC, Gravity.TOP, sol = o.px(20), ust = o.px(16), sag = o.px(140)))

        val orta = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        oynatmaDugmeleri(21f, 44, 20f) { ustuGorunur(true) }.forEachIndexed { i, d ->
            orta.addView(d, llp(o.px(if (i == 2) 160 else 130), o.px(if (i == 2) 144 else 118), sol = if (i == 0) 0 else o.px(40)))
        }
        gizlenenler.addView(orta, flp(WC, WC, Gravity.CENTER, ust = o.px(16)))
        gizlenenler.addView(zamanSatiri(23f, 9), flp(MP, WC, Gravity.BOTTOM, sol = o.px(140), sag = o.px(140), alt = o.px(24)))
        katman.addView(gizlenenler, flp(MP, MP))
        videoUstu.addView(katman, flp(MP, MP))
        gizlenenKatman = gizlenenler
        ustuGorunur(true)
        return kok
    }

    companion object {
        private const val TAG = "AracArayuz"
        private const val MENU_DP = 128
        private const val SUTUN = 3
        private const val SAYFA_KART = 30
        /** Arkadan gelen değişiklikler son dokunmadan bu kadar sonra çizilir. */
        private const val SAKIN_MS = 1500L
        /** Kullanıcının beklediği sonuçlar (arama, kanal, bölüm) için kısa bekleme. */
        private const val BEKLENEN_MS = 200L
        /** Genel'de bölümler YouTube araması olarak çalışır; ilk dördü ana sayfanın üstünde durur. */
        val GENEL_BOLUMLERI = listOf("Bilim", "Müzik", "Spor", "Çocuk", "Tarih", "Belgesel")
    }
}
