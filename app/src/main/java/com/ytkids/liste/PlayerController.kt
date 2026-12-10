package com.ytkids.liste

import android.content.Context
import android.util.Log
import java.util.concurrent.Executors

/**
 * Tek oynatma durumu: liste, sıradaki video, oynuyor mu.
 * Araba ekranı bağlıyken video orada oynar; değilse telefondaki oynatıcıda.
 */
object PlayerController {
    private const val TAG = "PlayerController"

    interface Dinleyici {
        fun degisti()
    }

    var liste: VideoListesi = VideoListesi(emptyList(), emptyList())
        private set
    val videolar get() = liste.videolar
    var sira = 0
        private set
    var oynuyor = false
        private set
    var son_hata: String? = null
        private set

    val simdiki: Video? get() = videolar.getOrNull(sira)
    val arabadaMi get() = arabaOynatici != null

    private var arabaOynatici: YouTubePlayer? = null
    private var telefonOynatici: YouTubePlayer? = null
    private val aktif get() = arabaOynatici ?: telefonOynatici
    private val dinleyiciler = mutableSetOf<Dinleyici>()
    private val arkaPlan = Executors.newSingleThreadExecutor()
    private var yukleniyor = false

    val olaylar = object : YouTubePlayer.Olaylar {
        override fun hazir() {}
        override fun durumDegisti(durum: Int) {
            when (durum) {
                YouTubePlayer.OYNUYOR -> { oynuyor = true; son_hata = null }
                YouTubePlayer.DURAKLADI -> oynuyor = false
                YouTubePlayer.BITTI -> { oynuyor = false; sonraki(); return }
            }
            haberVer()
        }

        override fun hata(kod: Int) {
            Log.w(TAG, "Oynatıcı hatası $kod (${simdiki?.id})")
            son_hata = "Video açılamadı (hata $kod), sıradakine geçiliyor"
            haberVer()
            if (videolar.size > 1) sonraki()
        }
    }

    fun dinle(d: Dinleyici) { dinleyiciler += d }
    fun birak(d: Dinleyici) { dinleyiciler -= d }
    private fun haberVer() = dinleyiciler.toList().forEach { it.degisti() }

    /** Listeyi arka planda yükler; bitince ana iş parçacığında [bitti] çağrılır. */
    fun listeyiYukle(context: Context, bitti: (() -> Unit)? = null) {
        if (yukleniyor) return
        yukleniyor = true
        val app = context.applicationContext
        val ana = android.os.Handler(android.os.Looper.getMainLooper())
        arkaPlan.execute {
            val yeni = VideoRepository.yukle(app)
            ana.post {
                yukleniyor = false
                val eskiId = simdiki?.id
                liste = yeni
                sira = yeni.videolar.indexOfFirst { it.id == eskiId }.takeIf { it >= 0 } ?: 0
                haberVer()
                bitti?.invoke()
            }
        }
    }

    fun arabaBaglandi(p: YouTubePlayer) {
        telefonOynatici?.duraklat()
        arabaOynatici = p
        simdiki?.let { p.yukle(it.id) }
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
        if (arabaOynatici == null) simdiki?.let { p.yukle(it.id) }
    }

    fun telefonAyrildi(p: YouTubePlayer) {
        if (telefonOynatici === p) telefonOynatici = null
        if (arabaOynatici == null) oynuyor = false
    }

    fun oynat(i: Int) {
        if (videolar.isEmpty()) return
        sira = ((i % videolar.size) + videolar.size) % videolar.size
        aktif?.yukle(videolar[sira].id)
        haberVer()
    }

    fun sonraki() = oynat(sira + 1)
    fun onceki() = oynat(sira - 1)

    fun oynatDuraklat() {
        val p = aktif ?: return
        if (oynuyor) p.duraklat() else p.oynat()
    }
}
