package com.ytkids.liste

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.ytkids.liste.car.HIZ_IZNI
import com.ytkids.liste.ui.Cubuk
import com.ytkids.liste.ui.Dugme
import com.ytkids.liste.ui.Gorsel
import com.ytkids.liste.ui.IkonDugme
import com.ytkids.liste.ui.MP
import com.ytkids.liste.ui.OranliKutu
import com.ytkids.liste.ui.Tema
import com.ytkids.liste.ui.WC
import com.ytkids.liste.ui.daire
import com.ytkids.liste.ui.flp
import com.ytkids.liste.ui.hizPaneli
import com.ytkids.liste.ui.hizYazi
import com.ytkids.liste.ui.llp
import com.ytkids.liste.ui.olcu
import com.ytkids.liste.ui.pinPaneli
import com.ytkids.liste.ui.rozet
import com.ytkids.liste.ui.tikla
import com.ytkids.liste.ui.yazi
import com.ytkids.liste.ui.yuvarla
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.KanalOge
import com.ytkids.liste.veri.Kisi
import com.ytkids.liste.veri.Renk
import com.ytkids.liste.veri.Sira
import com.ytkids.liste.veri.VideoOge
import com.ytkids.liste.veri.YtKaynak
import com.ytkids.liste.veri.sureYazi

/**
 * Telefondaki ekranlar (tasarım rehberi 10): Kim izliyor, kişinin ana sayfası, oynatıcı,
 * PIN'li Video ekle ve Kurulum durumu. Araba bağlıyken video araba ekranında oynar.
 */
class MainActivity : Activity(), Oynatma.Dinleyici, Depo.Dinleyici {

    private enum class Ekran { KIM, ANA, OYNATICI, EKLE, KURULUM }

    private val o by lazy { olcu() }
    private var ekran = Ekran.KIM
    private var kisi: Kisi? = null
    private var bolum: String? = null
    private var bekleyenLink: String? = null
    private var ekleAcik = false   // PIN girildi mi (bu oturumda)

    private lateinit var kok: FrameLayout
    private lateinit var sayfa: FrameLayout
    private lateinit var pencere: FrameLayout
    private val videoKabi by lazy { OranliKutu(this).apply { setBackgroundColor(Color.BLACK) } }
    private var oynatici: YouTubePlayer? = null
    private val ilerlemeler = mutableListOf<Cubuk>()
    private val oynatDugmeleri = mutableListOf<(Boolean) -> Unit>()
    private var cizilenVideo: String? = null

    private val koyu = Color.parseColor("#1f2428")
    private val gri = Color.parseColor("#5b6670")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Depo.baslat(this)
        kok = FrameLayout(this).apply { background = Tema.telefonZemini(o.d); fitsSystemWindows = true }
        sayfa = FrameLayout(this)
        kok.addView(sayfa, flp(MP, MP))
        pencere = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(150, 0, 0, 0)); visibility = View.GONE; tikla { pencereKapat() }
        }
        kok.addView(pencere, flp(MP, MP))
        setContentView(kok)
        kisi = Depo.sonKisi?.takeIf { !it.genelMi }
        ekran = if (kisi != null) Ekran.ANA else Ekran.KIM
        paylasimiAl(intent)
        val eksikIzinler = listOf(Manifest.permission.RECORD_AUDIO, HIZ_IZNI)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (eksikIzinler.isNotEmpty()) requestPermissions(eksikIzinler.toTypedArray(), 7)
        ciz()
        // İlk açılışta ebeveyn PIN'i belirlenir (Genel ve video ekleme bununla açılır)
        if (!Depo.pin.belirliMi && !ekranGoruntusuDenemesi()) sayfa.post { pencereAc(yeniPinPaneli()) }
    }

    /** CI'daki emülatör denemesinde PIN penceresi açılmasın. */
    private fun ekranGoruntusuDenemesi() = intent?.getBooleanExtra("deneme", false) == true

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        paylasimiAl(intent)
        ciz()
    }

    /** YouTube'daki Paylaş › Yol Videoları: link Video ekle ekranına gelir. */
    private fun paylasimiAl(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val metin = i.getStringExtra(Intent.EXTRA_TEXT) ?: return
        bekleyenLink = YtKaynak.linkiBul(metin) ?: return
        ekran = Ekran.EKLE
    }

    override fun onStart() {
        super.onStart()
        Oynatma.dinle(this); Depo.dinle(this)
        if (oynatici == null) {
            val p = YouTubePlayer(this, Oynatma.olaylar)
            videoKabi.addView(p.webView, 0, flp(MP, MP))
            oynatici = p
            Oynatma.telefonBaglandi(p)
        }
        // Açılışta son kişinin kanallarındaki yeni videoları getir
        kisi?.let { Depo.kanallariTazele(it) }
        ciz()
    }

    override fun onStop() {
        super.onStop()
        Oynatma.birak(this); Depo.birak(this)
        oynatici?.let {
            Oynatma.telefonAyrildi(it)
            videoKabi.removeView(it.webView)
            it.yokEt()
        }
        oynatici = null
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        if (ekran == Ekran.KURULUM) ciz()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            pencere.visibility == View.VISIBLE -> pencereKapat()
            ekran == Ekran.OYNATICI -> { Oynatma.duraklat(); ekran = Ekran.ANA; ciz() }
            ekran == Ekran.EKLE || ekran == Ekran.KURULUM -> { ekran = if (kisi != null) Ekran.ANA else Ekran.KIM; ciz() }
            ekran == Ekran.ANA -> { ekran = Ekran.KIM; ciz() }
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    // Kanallar tek tek yüklenirken gelen haberleri birleştirip tek kez çiz
    // (PIN girilirken ve parmak ekrandayken bekler, yoksa tuşlar geç tepki verir)
    private var bekleyenCiz = false
    private var sonDokunma = 0L
    private val depoCiz: Runnable = object : Runnable {
        override fun run() {
            if (pencere.visibility == View.VISIBLE) { bekleyenCiz = true; return }
            val bekle = 1000 - (SystemClock.uptimeMillis() - sonDokunma)
            if (bekle > 0) { sayfa.postDelayed(this, bekle); return }
            if (ekran == Ekran.ANA || ekran == Ekran.KIM) ciz()
        }
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        sonDokunma = SystemClock.uptimeMillis()
        return super.dispatchTouchEvent(e)
    }

    override fun depoDegisti() { sayfa.removeCallbacks(depoCiz); sayfa.postDelayed(depoCiz, 600) }
    private var gosterilen = 40

    override fun oynatmaDegisti() {
        Oynatma.sonHata?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        if (ekran == Ekran.OYNATICI && Oynatma.simdiki?.id != cizilenVideo) { ciz(); return }
        val oran = if (Oynatma.sure > 0) (Oynatma.konum / Oynatma.sure).toFloat() else 0f
        ilerlemeler.forEach { it.oran = oran }
        oynatDugmeleri.forEach { it(Oynatma.oynuyor) }
    }

    private fun pencereAc(v: View) { pencere.removeAllViews(); pencere.addView(v); pencere.visibility = View.VISIBLE }
    private fun pencereKapat() {
        pencere.removeAllViews(); pencere.visibility = View.GONE
        if (bekleyenCiz) { bekleyenCiz = false; depoDegisti() }
    }

    private fun ciz() {
        ilerlemeler.clear(); oynatDugmeleri.clear()
        (videoKabi.parent as? ViewGroup)?.removeView(videoKabi)
        sayfa.removeAllViews()
        cizilenVideo = Oynatma.simdiki?.id
        val v = when (ekran) {
            Ekran.KIM -> kimEkrani()
            Ekran.ANA -> anaSayfa()
            Ekran.OYNATICI -> oynaticiEkrani()
            Ekran.EKLE -> if (ekleAcik) ekleEkrani() else { pinIste { ekleAcik = true; ciz() }; anaSayfaYaDaKim() }
            Ekran.KURULUM -> kurulumEkrani()
        }
        sayfa.addView(v, flp(MP, MP))
    }

    private fun anaSayfaYaDaKim() = if (kisi != null) anaSayfa() else kimEkrani()

    private fun pinIste(acildi: () -> Unit) =
        sayfa.post { pencereAc(pinPaneli("Ebeveyn PIN'i", ::pencereKapat, acildi = acildi).apply {
            layoutParams = flp(minOf(o.px(380), resources.displayMetrics.widthPixels - o.px(24)), WC, Gravity.CENTER)
        }) }

    private fun baslik(metin: String, alt: String? = null): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(yazi(metin, 22f, 800, koyu))
        if (alt != null) addView(yazi(alt, 13f, 500, gri), llp(WC, WC, ust = o.px(2)))
    }

    private fun kaydir(icerik: View) = ScrollView(this).apply {
        isFillViewport = true
        addView(icerik)
    }

    // ---------- Kim izliyor? ----------

    private fun kimEkrani(): View {
        val sutun = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(o.px(20), o.px(28), o.px(20), o.px(20))
        }
        val ust = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ust.addView(yazi("Kim izliyor?", 28f, 800, koyu), llp(0, WC, 1f))
        ust.addView(IkonDugme(this, R.drawable.ic_ayar, "", Tema.gri(12f, o.d), false, ikonDp = 22).apply {
            tikla { ekran = Ekran.KURULUM; ciz() } }, llp(o.px(48), o.px(48)))
        sutun.addView(ust, llp(MP, WC, alt = o.px(20)))
        Kisi.entries.chunked(2).forEach { ikili ->
            val satir = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            ikili.forEachIndexed { i, k ->
                val kart = FrameLayout(this).apply {
                    background = Tema.metal(k.renk, 24f, o.d)
                    tikla {
                        if (k.genelMi) pinIste { kisi = k; Depo.sonKisi = k; Oynatma.kisiDegisti(k); bolum = null; ekran = Ekran.ANA; ciz() }
                        else { kisi = k; Depo.sonKisi = k; Oynatma.kisiDegisti(k); bolum = null; ekran = Ekran.ANA; Depo.kanallariTazele(k); ciz() }
                    }
                }
                val ic = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
                val daire = FrameLayout(this).apply {
                    background = Tema.duz(Color.argb(56, 255, 255, 255), 40f, o.d); daire()
                    addView(yazi(k.harf, 34f, 700, Tema.yaziRengi(k.renk)).apply { gravity = Gravity.CENTER }, flp(MP, MP))
                }
                ic.addView(daire, llp(o.px(80), o.px(80)))
                ic.addView(yazi(k.ad, 22f, 800, Tema.yaziRengi(k.renk)), llp(WC, WC, ust = o.px(10)))
                ic.addView(yazi(if (k.genelMi) "Bütün YouTube" else "${Depo.videoSayisi(k)} video", 13f, 600, Tema.yaziRengi(k.renk)),
                    llp(WC, WC, ust = o.px(4)))
                kart.addView(ic, flp(WC, WC, Gravity.CENTER, alt = o.px(4)))
                if (k.genelMi) kart.addView(yazi("PIN", 12f, 700).apply {
                    background = Tema.duz(Color.parseColor("#2b3137"), 12f, o.d); setPadding(o.px(12), o.px(4), o.px(12), o.px(4))
                }, flp(WC, WC, Gravity.TOP or Gravity.END, sag = o.px(12), ust = o.px(12)))
                satir.addView(kart, llp(0, o.px(220), 1f, sol = if (i == 0) 0 else o.px(16)))
            }
            sutun.addView(satir, llp(MP, WC, alt = o.px(16)))
        }
        // Durum satırları
        val eksik = Kurulum.eksikVar(this)
        sutun.addView(yazi(if (eksik) "⚠ Kurulumda eksik var · dokun" else "✓ Kurulum tamam, Android Auto hazır", 14f, 700,
            if (eksik) Color.parseColor("#b44a08") else Color.parseColor("#0d6f61")).apply {
            gravity = Gravity.CENTER; tikla { ekran = Ekran.KURULUM; ciz() } }, llp(MP, WC, ust = o.px(8)))
        Depo.sonKisi?.let { sutun.addView(yazi("Son izleyen: ${it.ad} · dokununca değişir", 13f, 500, gri).apply { gravity = Gravity.CENTER },
            llp(MP, WC, ust = o.px(6))) }
        return kaydir(sutun)
    }

    // ---------- Kişinin ana sayfası ----------

    private fun anaSayfa(): View {
        val k = kisi ?: return kimEkrani()
        val dis = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sutun = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(16), o.px(20), o.px(16), o.px(16)) }
        if (k.genelMi) {
            sutun.addView(baslik("Genel · bütün YouTube", "Genel'i arabada kullan. Telefonda Video ekle'den link ekleyebilirsin."))
        } else {
            val hepsi = Depo.hepsi(k)
            val bolumler = Depo.bolumler(k)
            val kanalSayisi = Depo.kanallar(k).size
            sutun.addView(baslik("${k.iyelik} videoları", "${hepsi.size} video · ${bolumler.size} kategori · $kanalSayisi kanal"))
            // kategori düğmeleri
            val sr = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            (listOf<Pair<String?, String>>(null to "Tümü") + bolumler.map { it.id to it.ad }).forEach { (id, ad) ->
                val secili = bolum == id
                sr.addView(Dugme(this, ad, if (secili) Tema.metal(k.renk, 12f, o.d) else Tema.gumus(12f, o.d), 13f,
                    if (secili) Tema.yaziRengi(k.renk) else Tema.GUMUS_YAZI).apply {
                    setPadding(o.px(14), 0, o.px(14), 0); tikla { bolum = id; ciz() } }, llp(WC, o.px(42), sag = o.px(8)))
            }
            sutun.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(sr) }, llp(MP, WC, ust = o.px(14)))
            // KALDIĞIN YERDEN DEVAM
            Depo.sonVideo(k)?.let { id -> hepsi.firstOrNull { it.id == id } }?.takeIf { Depo.konum(it.id) != null }?.let { v ->
                sutun.addView(yazi("KALDIĞIN YERDEN DEVAM", 11f, 700, Color.parseColor("#13917f")).apply { letterSpacing = .1f },
                    llp(WC, WC, ust = o.px(18), alt = o.px(8)))
                val kart = satirKarti(v, "${((Depo.konum(v.id) ?: 0.0) / 60).toInt()}. dakikada kaldı") {
                    Oynatma.baslat(k, hepsi, hepsi.indexOf(v)); ekran = Ekran.OYNATICI; ciz()
                }
                sutun.addView(kart)
            }
            val liste = Sira.kur(hepsi, bolum, false)
            sutun.addView(yazi(if (bolum == null) "VİDEOLAR" else Depo.kategoriAdi(bolum!!).uppercase(), 11f, 700, Color.parseColor("#13917f"))
                .apply { letterSpacing = .1f }, llp(WC, WC, ust = o.px(18), alt = o.px(8)))
            if (liste.isEmpty()) sutun.addView(yazi(
                if (kanalSayisi > 0) "$kanalSayisi kanalın videoları yükleniyor… İnternet bağlantısını kontrol et."
                else "Henüz video yok. Aşağıdan Video ekle'ye dokun.", 14f, 500, gri, satir = 3))
            liste.take(gosterilen).forEachIndexed { i, v ->
                sutun.addView(satirKarti(v, null, uzunBas = { duzenle(k, v) }) {
                    Oynatma.baslat(k, liste, i); ekran = Ekran.OYNATICI; ciz()
                }, llp(MP, WC, alt = o.px(10)))
            }
            if (liste.size > gosterilen) sutun.addView(Dugme(this, "Daha fazla göster (${liste.size - gosterilen})",
                Tema.gumus(12f, o.d), 14f, Tema.GUMUS_YAZI).apply { tikla { gosterilen += 40; ciz() } }, llp(MP, o.px(48)))
        }
        dis.addView(kaydir(sutun), llp(MP, 0, 1f))
        dis.addView(altMenu())
        return dis
    }

    private fun satirKarti(v: VideoOge, not: String?, uzunBas: (() -> Unit)? = null, secildi: () -> Unit): View {
        val satir = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = Tema.gumus(14f, o.d); setPadding(o.px(8), o.px(8), o.px(12), o.px(11))
            tikla(secildi)
            if (uzunBas != null) setOnLongClickListener { uzunBas(); true }
        }
        val res = FrameLayout(this).apply { background = Tema.metal(Tema.renkFor(v.kanal), 10f, o.d, false); yuvarla(10f) }
        val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        res.addView(iv, flp(MP, MP)); Gorsel.yukle(iv, v.kucukResim)
        sureYazi(v.sureSn).takeIf { it.isNotEmpty() }?.let {
            res.addView(yazi(it, 10f, 700).apply { background = Tema.duz(Color.argb(184, 0, 0, 0), 5f, o.d); setPadding(o.px(4), o.px(2), o.px(4), o.px(2)) },
                flp(WC, WC, Gravity.BOTTOM or Gravity.END, sag = o.px(4), alt = o.px(4)))
        }
        Depo.oran(v)?.let { oran -> res.addView(Cubuk(this, Color.argb(90, 255, 255, 255)).apply { this.oran = oran }, flp(MP, o.px(3), Gravity.BOTTOM)) }
        satir.addView(res, llp(o.px(128), o.px(72), sag = o.px(12)))
        val yazilar = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        yazilar.addView(yazi(v.baslik, 14f, 700, Tema.GUMUS_YAZI, satir = 2))
        yazilar.addView(yazi(not ?: listOf(v.kanal, if (v.genelden) "Genel'den eklendi" else null).filter { !it.isNullOrBlank() }.joinToString(" · "),
            12f, 500, gri), llp(WC, WC, ust = o.px(4)))
        satir.addView(yazilar, llp(0, WC, 1f))
        return satir
    }

    /** Uzun basınca: Sil / Kategoriyi değiştir (PIN ister). */
    private fun duzenle(k: Kisi, v: VideoOge) = pinIste {
        AlertDialog.Builder(this).setTitle(v.baslik).setItems(arrayOf("Kategoriyi değiştir", "Sil")) { _, i ->
            if (i == 0) {
                val kat = Depo.kategoriler
                AlertDialog.Builder(this).setTitle("Kategori").setItems(kat.map { "${it.ikon} ${it.ad}" }.toTypedArray()) { _, j ->
                    Depo.kategoriDegistir(k, v.id, kat[j].id)
                }.show()
            } else {
                Depo.videoSil(k, v.id)
                Toast.makeText(this, "Silindi. GitHub listesinden gelen videolar orada silinmeli.", Toast.LENGTH_LONG).show()
            }
        }.show()
    }

    private fun altMenu(): View {
        val m = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setBackgroundColor(Color.WHITE)
            setPadding(o.px(10), o.px(8), o.px(10), o.px(8)); elevation = o.px(8).toFloat()
        }
        fun d(res: Int, ad: String, secili: Boolean, is_: () -> Unit) = m.addView(
            IkonDugme(this, res, ad, if (secili) Tema.metal(kisi?.renk ?: Renk.TURKUAZ, 12f, o.d) else null, true, 11f,
                if (secili) Tema.yaziRengi(kisi?.renk ?: Renk.TURKUAZ) else koyu).apply {
                resim?.setColorFilter(if (secili) Tema.yaziRengi(kisi?.renk ?: Renk.TURKUAZ) else koyu); tikla(is_) },
            llp(0, o.px(56), 1f, sol = o.px(4), sag = o.px(4)))
        d(R.drawable.ic_ev, "Ana sayfa", ekran == Ekran.ANA) { ekran = Ekran.ANA; ciz() }
        d(R.drawable.ic_ekle, "Video ekle", ekran == Ekran.EKLE) { ekran = Ekran.EKLE; ciz() }
        d(R.drawable.ic_kisi, "Kişi değiştir", false) { ekran = Ekran.KIM; ciz() }
        return m
    }

    // ---------- Oynatıcı ----------

    private fun oynaticiEkrani(): View {
        val v = Oynatma.simdiki ?: return anaSayfaYaDaKim()
        val sutun = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (Oynatma.arabadaMi) {
            sutun.addView(yazi("🚗  Video araba ekranında oynuyor", 16f, 700).apply {
                gravity = Gravity.CENTER; setBackgroundColor(Color.BLACK) }, llp(MP, o.px(200)))
        } else sutun.addView(videoKabi, llp(MP, WC))
        val bilgi = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(16), o.px(12), o.px(16), o.px(8)) }
        bilgi.addView(yazi(v.baslik, 18f, 800, koyu, satir = 2))
        bilgi.addView(yazi(v.kanal, 13f, 500, gri), llp(WC, WC, ust = o.px(4)))
        val cubuk = Cubuk(this, Color.parseColor("#d7dee3")).also { ilerlemeler += it }
        bilgi.addView(cubuk, llp(MP, o.px(4), ust = o.px(10)))
        val dug = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        dug.addView(IkonDugme(this, R.drawable.ic_onceki, "", Tema.gri(12f, o.d), false).apply { tikla { Oynatma.onceki() } }, llp(0, o.px(50), 1f))
        val oy = IkonDugme(this, R.drawable.ic_duraklat, "", Tema.metal(Renk.TURUNCU, 12f, o.d), false, ikonDp = 26).apply { tikla { Oynatma.oynatDuraklat() } }
        oynatDugmeleri += { b -> oy.ayarla(if (b) R.drawable.ic_duraklat else R.drawable.ic_oynat, "") }
        dug.addView(oy, llp(0, o.px(50), 1.3f, sol = o.px(10), sag = o.px(10)))
        dug.addView(IkonDugme(this, R.drawable.ic_sonraki, "", Tema.gri(12f, o.d), false).apply { tikla { Oynatma.sonraki() } }, llp(0, o.px(50), 1f))
        dug.addView(Dugme(this, hizYazi(Oynatma.hiz), Tema.gri(12f, o.d), 14f).apply {
            tikla { pencereAc(hizPaneli(::pencereKapat).apply {
                layoutParams = flp(minOf(o.px(400), resources.displayMetrics.widthPixels - o.px(24)), WC, Gravity.CENTER) }) }
        }, llp(o.px(64), o.px(50), sol = o.px(10)))
        bilgi.addView(dug, llp(MP, WC, ust = o.px(12)))
        bilgi.addView(yazi("SIRADAKİLER", 11f, 700, Color.parseColor("#13917f")).apply { letterSpacing = .1f }, llp(WC, WC, ust = o.px(18), alt = o.px(8)))
        Oynatma.sonrakiler.take(20).forEach { s ->
            bilgi.addView(satirKarti(s, null) { Oynatma.siradaki(s) }, llp(MP, WC, alt = o.px(8)))
        }
        sutun.addView(kaydir(bilgi), llp(MP, 0, 1f))
        oynatmaDegisti()
        return sutun
    }

    // ---------- Video ekle (PIN) ----------

    private fun ekleEkrani(): View {
        val dis = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sutun = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(16), o.px(20), o.px(16), o.px(16)) }
        sutun.addView(baslik("Video ekle", "Tek video, kanal ya da oynatma listesi linki. YouTube'da Paylaş › Yol Videoları ile de gelir."))
        val link = EditText(this).apply {
            hint = "YouTube linkini yapıştır"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f)
            setTextColor(koyu); setHintTextColor(gri)
            background = Tema.gumus(12f, o.d); setPadding(o.px(14), o.px(12), o.px(14), o.px(14))
            setSingleLine(true)
            bekleyenLink?.let { setText(it) }
        }
        val satir = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        satir.addView(link, llp(0, o.px(52), 1f))
        satir.addView(Dugme(this, "Yapıştır", Tema.gri(12f, o.d), 13f).apply {
            tikla { getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.let { link.setText(it) } }
        }, llp(o.px(92), o.px(52), sol = o.px(8)))
        sutun.addView(satir, llp(MP, WC, ust = o.px(16)))

        val onizleme = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sutun.addView(onizleme, llp(MP, WC, ust = o.px(12)))
        val kime = linkedSetOf<Kisi>().apply { kisi?.takeIf { !it.genelMi }?.let { add(it) } }
        var kategori: String? = null
        var bulunan: Any? = null   // VideoOge ya da YtKaynak.KanalSonuc

        sutun.addView(yazi("Kime eklensin? (birden fazla seçilebilir)", 14f, 700, koyu), llp(WC, WC, ust = o.px(16), alt = o.px(8)))
        val kimeSatiri = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sutun.addView(kimeSatiri)
        sutun.addView(yazi("Kategori", 14f, 700, koyu), llp(WC, WC, ust = o.px(16), alt = o.px(8)))
        val katSatiri = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sutun.addView(katSatiri)
        val onay = Dugme(this, "", Tema.metal(Renk.SARI, 14f, o.d), 16f, Tema.SARI_YAZI)
        sutun.addView(onay, llp(MP, o.px(56), ust = o.px(20)))
        sutun.addView(Dugme(this, "Listeyi dışa aktar (yedek)", Tema.gumus(12f, o.d), 13f, Tema.GUMUS_YAZI).apply {
            tikla { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, Depo.disaAktar()), "Yedeği gönder")) }
        }, llp(MP, o.px(46), ust = o.px(14)))

        fun kisilerYazi(): String {
            val l = kime.toList(); if (l.isEmpty()) return ""
            val adlar = l.dropLast(1).map { it.ad } + l.last().yonelme
            return if (adlar.size == 1) adlar[0] else adlar.dropLast(1).joinToString(", ") + " ve " + adlar.last()
        }

        fun yenile() {
            kimeSatiri.removeAllViews()
            Kisi.cocuklar.forEachIndexed { i, k ->
                val secili = k in kime
                kimeSatiri.addView(Dugme(this, (if (secili) "✓ " else "") + k.ad, if (secili) Tema.metal(k.renk, 12f, o.d) else Tema.gumus(12f, o.d),
                    14f, if (secili) Tema.yaziRengi(k.renk) else Tema.GUMUS_YAZI).apply {
                    tikla { if (!kime.remove(k)) kime += k; yenile() } }, llp(0, o.px(48), 1f, sol = if (i == 0) 0 else o.px(8)))
            }
            katSatiri.removeAllViews()
            Depo.kategoriler.chunked(2).forEach { ikili ->
                val s = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                ikili.forEachIndexed { i, kt ->
                    val secili = kategori == kt.id
                    s.addView(Dugme(this, "${kt.ikon} ${kt.ad}", if (secili) Tema.metal(Renk.TURKUAZ, 12f, o.d) else Tema.gumus(12f, o.d), 13f,
                        if (secili) Tema.BEYAZ else Tema.GUMUS_YAZI).apply { tikla { kategori = if (secili) null else kt.id; yenile() } },
                        llp(0, o.px(44), 1f, sol = if (i == 0) 0 else o.px(8)))
                }
                if (ikili.size == 1) s.addView(View(this), llp(0, 1, 1f, sol = o.px(8)))
                katSatiri.addView(s, llp(MP, WC, alt = o.px(8)))
            }
            val kimler = kisilerYazi()
            onay.yazi.text = when {
                bulunan == null -> "Önce link yapıştır"
                kimler.isEmpty() -> "Kime eklensin?"
                else -> "$kimler ekle"
            }
            onay.alpha = if (bulunan == null || kimler.isEmpty()) .5f else 1f
        }

        fun onizle(m: String, alt: String? = null, resim: String? = null) {
            onizleme.removeAllViews()
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = Tema.gumus(12f, o.d); setPadding(o.px(10), o.px(10), o.px(10), o.px(12)) }
            if (resim != null) {
                val iv = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; yuvarla(8f) }
                Gorsel.yukle(iv, resim); r.addView(iv, llp(o.px(96), o.px(54), sag = o.px(10)))
            }
            val y = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            y.addView(yazi(m, 14f, 700, Tema.GUMUS_YAZI, satir = 2))
            if (alt != null) y.addView(yazi(alt, 12f, 500, gri, satir = 2), llp(WC, WC, ust = o.px(3)))
            r.addView(y, llp(0, WC, 1f))
            onizleme.addView(r)
        }

        var sonLink = ""
        fun coz(metin: String) {
            val l = YtKaynak.linkiBul(metin) ?: metin.trim()
            if (l == sonLink) return
            sonLink = l; bulunan = null; yenile()
            if (l.isEmpty()) { onizleme.removeAllViews(); return }
            when (YtKaynak.turu(l)) {
                YtKaynak.Tur.VIDEO -> { onizle("Video bilgisi getiriliyor…")
                    YtKaynak.calistir({ YtKaynak.video(l) }) { r -> if (sonLink != l) return@calistir
                        r.onSuccess { bulunan = it; onizle(it.baslik, listOf(it.kanal, sureYazi(it.sureSn)).filter { s -> s.isNotEmpty() }.joinToString(" · "), it.kucukResim) }
                            .onFailure { onizle("Video bilgisi alınamadı", "İnternet bağlantısını kontrol et") }
                        yenile() } }
                YtKaynak.Tur.KANAL, YtKaynak.Tur.LISTE -> { onizle("Kanal bilgisi getiriliyor…")
                    val liste = YtKaynak.turu(l) == YtKaynak.Tur.LISTE
                    YtKaynak.calistir({ if (liste) YtKaynak.liste(l) else YtKaynak.kanal(l) }) { r -> if (sonLink != l) return@calistir
                        r.onSuccess { s -> bulunan = s
                            val n = if (liste) s.kanal.videoSayisi.takeIf { it > 0 } ?: s.sayfa.videolar.size else s.sayfa.videolar.size
                            onizle(s.kanal.ad, if (liste) "Oynatma listesi · $n video gelecek" else "$n video gelecek, yenileri kendiliğinden eklenir",
                                s.kanal.avatar.ifEmpty { null }) }
                            .onFailure { onizle("Kanal bilgisi alınamadı", "İnternet bağlantısını kontrol et") }
                        yenile() } }
                YtKaynak.Tur.YOK -> onizle("Bu bir YouTube linki değil", "Örnek: https://youtu.be/… ya da https://www.youtube.com/@kanal")
            }
        }

        link.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { coz(s?.toString() ?: "") }
        })
        onay.tikla {
            val b = bulunan ?: return@tikla
            if (kime.isEmpty()) return@tikla
            val kimler = kisilerYazi()
            when (b) {
                is VideoOge -> Depo.videoEkle(kime, b.copy(kategori = kategori ?: b.kategori), genelden = false)
                is YtKaynak.KanalSonuc -> Depo.kanalEkle(kime, b.kanal.copy(kategori = kategori ?: ""), b.sayfa.videolar)
            }
            Toast.makeText(this, "$kimler eklendi", Toast.LENGTH_SHORT).show()
            link.setText(""); bekleyenLink = null; onizleme.removeAllViews(); bulunan = null; yenile()
        }
        yenile()
        bekleyenLink?.let { coz(it) }
        dis.addView(kaydir(sutun), llp(MP, 0, 1f))
        dis.addView(altMenu())
        return dis
    }

    // ---------- Kurulum durumu ----------

    private fun kurulumEkrani(): View {
        val sutun = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(o.px(16), o.px(20), o.px(16), o.px(20)) }
        val ust = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ust.addView(IkonDugme(this, R.drawable.ic_geri, "", Tema.gri(12f, o.d), false, ikonDp = 22).apply {
            tikla { ekran = if (kisi != null) Ekran.ANA else Ekran.KIM; ciz() } }, llp(o.px(44), o.px(44), sag = o.px(12)))
        ust.addView(baslik("Kurulum durumu", "Kırmızı satırın altındaki düğmeyle ilgili ayara gidebilirsin."), llp(0, WC, 1f))
        sutun.addView(ust, llp(MP, WC, alt = o.px(16)))
        Kurulum.denetle(this).forEach { s ->
            val kart = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = Tema.gumus(14f, o.d)
                setPadding(o.px(14), o.px(12), o.px(14), o.px(14))
            }
            val bas = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val (isaret, renk) = when (s.tamam) { true -> "✓" to Color.parseColor("#13917f"); false -> "✕" to Tema.KIRMIZI; null -> "!" to Color.parseColor("#d99a05") }
            bas.addView(yazi(isaret, 16f, 800, Color.WHITE).apply {
                gravity = Gravity.CENTER; background = Tema.duz(renk, 14f, o.d) }, llp(o.px(28), o.px(28), sag = o.px(10)))
            bas.addView(yazi(s.baslik, 15f, 700, Tema.GUMUS_YAZI), llp(0, WC, 1f))
            kart.addView(bas)
            kart.addView(yazi(s.aciklama, 13f, 500, gri, satir = 5), llp(MP, WC, ust = o.px(6)))
            if (s.dugme != null && s.ac != null && s.tamam != true) kart.addView(Dugme(this, s.dugme,
                if (s.tamam == false) Tema.metal(Renk.TURUNCU, 12f, o.d) else Tema.gri(12f, o.d), 13f).apply {
                tikla { runCatching { s.ac.invoke(this@MainActivity) }.onFailure {
                    Toast.makeText(this@MainActivity, "Açılamadı", Toast.LENGTH_SHORT).show() } } }, llp(WC, o.px(44), ust = o.px(10)).apply { })
            sutun.addView(kart, llp(MP, WC, alt = o.px(10)))
        }
        sutun.addView(Dugme(this, "Araç ekranını telefonda dene", Tema.metal(Renk.TURKUAZ, 12f, o.d), 14f).apply {
            tikla { startActivity(Intent(this@MainActivity, com.ytkids.liste.car.AracOnizleme::class.java)) }
        }, llp(MP, o.px(48), ust = o.px(6)))
        sutun.addView(Dugme(this, "Yeniden denetle", Tema.gri(12f, o.d), 14f).apply { tikla { Depo.listeyiYukle { ciz() }; ciz() } },
            llp(MP, o.px(48), ust = o.px(6)))
        sutun.addView(Dugme(this, "PIN'i değiştir", Tema.gri(12f, o.d), 14f).apply {
            tikla { pinIste { sayfa.post { pencereAc(yeniPinPaneli()) } } }
        }, llp(MP, o.px(48), ust = o.px(10)))
        sutun.addView(yazi("PIN unutulursa: Ayarlar › Uygulamalar › Yol Videoları › Depolama › Verileri temizle. " +
            "Bu, telefondan eklenen videoları da siler; önce Video ekle'deki dışa aktarma ile yedek al.", 12f, 500, gri, satir = 6),
            llp(MP, WC, ust = o.px(14)))
        sutun.addView(yazi("Sürüm ${packageManager.getPackageInfo(packageName, 0).versionName}", 12f, 500, gri), llp(WC, WC, ust = o.px(10)))
        // Shizuku bağlantısı uygulama açıldıktan biraz sonra gelir: bir kez daha bak
        sutun.postDelayed({ if (ekran == Ekran.KURULUM && !isFinishing) yenidenDenetle() }, 1500)
        return kaydir(sutun)
    }

    private var yenidenDenetlendi = false
    private fun yenidenDenetle() { if (!yenidenDenetlendi) { yenidenDenetlendi = true; ciz() } }

    /** PIN değiştirme: eski PIN girildikten sonra yeni PIN iki kez sorulur. */
    private fun yeniPinPaneli(): View =
        pinPaneli("Yeni PIN", ::pencereKapat, yeniBelirle = true) {
            Toast.makeText(this, "Yeni PIN kaydedildi", Toast.LENGTH_SHORT).show()
        }.apply { layoutParams = flp(minOf(o.px(380), resources.displayMetrics.widthPixels - o.px(24)), WC, Gravity.CENTER) }

    @Suppress("unused") private fun TextView.bos() = Unit
    @Suppress("unused") private fun kanalBos(k: KanalOge) = k
}
