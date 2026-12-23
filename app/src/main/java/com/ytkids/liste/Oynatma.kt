package com.ytkids.liste

import android.util.Log
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.Devam
import com.ytkids.liste.veri.Kisi
import com.ytkids.liste.veri.Oneri
import com.ytkids.liste.veri.VideoOge

/**
 * Tek oynatma durumu: sıradaki videolar, çalan video, konum, hız.
 * Araba ekranı bağlıyken video orada oynar; değilse telefondaki oynatıcıda.
 */
object Oynatma {
    private const val TAG = "Oynatma"

    fun interface Dinleyici { fun oynatmaDegisti() }

    var kisi: Kisi? = null
        private set
    var sira: List<VideoOge> = emptyList()
        private set
    var index = -1
        private set
    var oynuyor = false
        private set
    var konum = 0.0
        private set
    var sure = 0.0
        private set
    var hiz = 1f
        private set
    var hizlar: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        private set
    var sonHata: String? = null
        private set

    val simdiki: VideoOge? get() = sira.getOrNull(index)
    val sonrakiler: List<VideoOge> get() = if (index < 0) emptyList() else sira.drop(index + 1) + sira.take(index)
    val arabadaMi get() = arabaOynatici != null

    private var arabaOynatici: YouTubePlayer? = null
    private var telefonOynatici: YouTubePlayer? = null
    private val aktif get() = arabaOynatici ?: telefonOynatici
    private val dinleyiciler = mutableSetOf<Dinleyici>()

    val olaylar = object : YouTubePlayer.Olaylar {
        override fun hazir() {}
        override fun durumDegisti(durum: Int) {
            if (yuklenmedi) return   // hazırlanan video henüz oynatıcıda değil: gelen haber eskisinindir
            when (durum) {
                YouTubePlayer.OYNUYOR -> { oynuyor = true; sonHata = null }
                YouTubePlayer.DURAKLADI -> oynuyor = false
                YouTubePlayer.BITTI -> {
                    oynuyor = false
                    simdiki?.let { Depo.konumYaz(it.id, sure, sure) }
                    sonraki(); return
                }
            }
            haberVer()
        }

        override fun hata(kod: Int) {
            Log.w(TAG, "Oynatıcı hatası $kod (${simdiki?.id})")
            sonHata = if (kod == 101 || kod == 150) "Bu video başka yerde oynatılamıyor, sıradakine geçiliyor"
                      else "Video açılamadı (hata $kod), sıradakine geçiliyor"
            haberVer()
            if (sira.size > 1) sonraki()
        }

        override fun zaman(konum: Double, sure: Double) {
            if (yuklenmedi || simdiki == null) return
            ilgiyiSay(konum - this@Oynatma.konum, sure)
            this@Oynatma.konum = konum
            this@Oynatma.sure = sure
            simdiki?.let { Depo.konumYaz(it.id, konum, sure) }
            haberVer()
        }

        override fun hizDegisti(hiz: Float) { this@Oynatma.hiz = hiz; haberVer() }
        override fun hizlar(liste: List<Float>) {
            // Yalnız rehberdeki 0,5x-2x arası ve oynatıcının desteklediği hızlar
            val uygun = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).filter { h -> liste.isEmpty() || liste.any { kotlin.math.abs(it - h) < 0.01f } }
            if (uygun.isNotEmpty()) this@Oynatma.hizlar = uygun
            haberVer()
        }
    }

    // Çalan videonun gerçekten izlenen süresi (sarılan ya da kaldığı yerden atlanan kısım sayılmaz)
    private var izlenenSn = 0.0
    private var ilgiYazildi = false

    private fun ilgiyiSay(fark: Double, sure: Double) {
        if (fark > 0 && fark < 5) izlenenSn += fark
        if (ilgiYazildi || !Oneri.ilgiSayilir(izlenenSn, sure)) return
        ilgiYazildi = true
        val v = simdiki ?: return
        kisi?.let { Depo.izlendi(it, v) }
    }

    fun dinle(d: Dinleyici) { dinleyiciler += d }
    fun birak(d: Dinleyici) { dinleyiciler -= d }
    private fun haberVer() = dinleyiciler.toList().forEach { it.oynatmaDegisti() }

    fun arabaBaglandi(p: YouTubePlayer) {
        telefonOynatici?.duraklat()
        arabaOynatici = p
        hiz = Depo.hiz
        // Araba açılınca video kendiliğinden başlamaz (rehber 11): yalnız seçilince oynar.
        oynuyor = false
        // Yeni oynatıcı boş: Oynat'a basınca video kaldığı yerden yüklensin
        if (simdiki != null) yuklenmedi = true
        haberVer()
    }

    fun arabaAyrildi(p: YouTubePlayer) {
        if (arabaOynatici === p) {
            arabaOynatici = null
            oynuyor = false
            haberVer()
        }
    }

    fun telefonBaglandi(p: YouTubePlayer) {
        telefonOynatici = p
        hiz = Depo.hiz
    }

    fun telefonAyrildi(p: YouTubePlayer) {
        if (telefonOynatici === p) telefonOynatici = null
        if (arabaOynatici == null) oynuyor = false
    }

    /**
     * [liste]'yi [i]. videodan başlatır. Video daha önce yarım kaldıysa kaldığı yerden sürer.
     * [bitmisseSonraki]: kaldığı yerden devamda video sonuna gelmişse sıradakine geç (yoksa baştan başlar).
     */
    fun baslat(k: Kisi, liste: List<VideoOge>, i: Int, bitmisseSonraki: Boolean = false) {
        if (liste.isEmpty()) return
        kisi = k
        sira = liste
        oynat(i, bitmisseSonraki)
    }

    /**
     * Kaldığı yerden devam: kişinin son videosunu küçük oynatıcıya hazırlar ama başlatmaz
     * (rehber: video kendiliğinden başlamaz). Oynat'a basınca kaldığı saniyeden sürer.
     */
    fun hazirla(k: Kisi, liste: List<VideoOge>, sonId: String?) {
        kisi = k
        val i = liste.indexOfFirst { it.id == sonId }
        if (i < 0) return
        val karar = Devam.karar(Depo.konum(liste[i].id), Depo.sure(liste[i].id))
        sira = liste
        index = if (karar is Devam.Karar.Sonraki && liste.size > 1) (i + 1) % liste.size else i
        konum = (Devam.karar(Depo.konum(sira[index].id), Depo.sure(sira[index].id)) as? Devam.Karar.Basla)?.saniye ?: 0.0
        sure = Depo.sure(sira[index].id) ?: sira[index].sureSn.toDouble()
        oynuyor = false
        yuklenmedi = true
        haberVer()
    }

    /** Hazırlanmış ama oynatıcıya henüz verilmemiş video var mı. */
    var yuklenmedi = false
        private set

    private fun oynat(i: Int, bitmisseSonraki: Boolean) {
        if (sira.isEmpty()) return
        yuklenmedi = false
        index = ((i % sira.size) + sira.size) % sira.size
        val v = sira[index]
        val karar = Devam.karar(Depo.konum(v.id), Depo.sure(v.id))
        if (karar is Devam.Karar.Sonraki && bitmisseSonraki && sira.size > 1) {
            oynat(index + 1, false); return
        }
        val bas = (karar as? Devam.Karar.Basla)?.saniye ?: 0.0
        izlenenSn = 0.0
        ilgiYazildi = false
        konum = bas
        sure = Depo.sure(v.id) ?: v.sureSn.toDouble()
        kisi?.let { Depo.sonVideoYaz(it, v.id) }
        aktif?.yukle(v.id, bas, hiz)
        oynuyor = true
        haberVer()
    }

    fun sonraki() = oynat(index + 1, false)
    fun onceki() = oynat(index - 1, false)
    /** [sn] saniye ileri (eksiyse geri) sarar. */
    fun sar(sn: Int) {
        if (simdiki == null || yuklenmedi) return
        val son = if (sure > 0) maxOf(0.0, sure - 1) else Double.MAX_VALUE
        konum = (konum + sn).coerceIn(0.0, son)
        aktif?.atla(konum)
        haberVer()
    }

    fun siradaki(v: VideoOge) { val i = sira.indexOfFirst { it.id == v.id }; if (i >= 0) oynat(i, false) }

    fun oynatDuraklat() {
        val p = aktif ?: return
        if (simdiki == null) return
        if (yuklenmedi) { oynat(index, false); return }
        if (oynuyor) { p.duraklat(); oynuyor = false } else { p.oynat(); oynuyor = true }
        haberVer()
    }

    fun duraklat() { if (oynuyor) { aktif?.duraklat(); oynuyor = false; haberVer() } }

    fun hizAyarla(h: Float) {
        hiz = h
        Depo.hiz = h
        aktif?.hiz(h)
        haberVer()
    }

    /** Küçük oynatıcıdaki Kapat: videoyu durdurur, sırayı boşaltır. */
    fun kapat() {
        aktif?.durdur()
        oynuyor = false
        sira = emptyList()
        index = -1
        yuklenmedi = false
        haberVer()
    }

    /** Kişi değişince çalan video kapanır. */
    fun kisiDegisti(k: Kisi) {
        if (kisi != k) { kapat(); kisi = k }
    }
}
