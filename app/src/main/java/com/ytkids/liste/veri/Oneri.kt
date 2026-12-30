package com.ytkids.liste.veri

import java.util.Random

/** Arama ve karşılaştırma için: küçük harf, Türkçe harfler sade, noktalama yok. */
internal fun sadelestir(s: String) = s.lowercase(java.util.Locale.forLanguageTag("tr"))
    .replace('ı', 'i').replace('ğ', 'g').replace('ü', 'u').replace('ş', 's').replace('ö', 'o').replace('ç', 'c')
    .replace(Regex("[^a-z0-9 ]"), " ").replace(Regex(" +"), " ").trim()

/** Genel ana sayfasının öneri kuralları (Android'e bağlı değil, birim testi var). */
object Oneri {
    /** Bu kadar izlenen video ilgi sayılır; daha kısa videoda yarısı yeter. */
    const val ILGI_SN = 45.0

    /**
     * Genel'in önerileri yalnız Burak'ta ve Genel'de izlenenlerden öğrenir.
     * Öykü ve Zuhal'in izledikleri buraya, buradaki öneriler de onların bölümlerine karışmaz.
     */
    val ILGI_KISILERI = setOf(Kisi.BURAK, Kisi.GENEL)

    enum class Tur { BENZER, KANAL, KESIF }
    class Aday(val video: VideoOge, val tur: Tur)

    fun ilgiSayilir(izlenenSn: Double, sureSn: Double) =
        izlenenSn >= if (sureSn > 0) minOf(ILGI_SN, sureSn / 2) else ILGI_SN

    /** İzleme geçmişinden (en yeni başta) çıkan kanal ve kelime ağırlıkları. */
    class Ilgi(gecmis: List<VideoOge>) {
        private val kanallar = mutableMapOf<String, Double>()
        private val kelimeler = mutableMapOf<String, Double>()

        init {
            var agirlik = 1.0
            gecmis.forEach { v ->
                if (v.kanal.isNotEmpty()) kanallar.merge(sadelestir(v.kanal), agirlik) { a, b -> a + b }
                kelimeler(v.baslik).forEach { kelimeler.merge(it, agirlik) { a, b -> a + b } }
                agirlik *= 0.96
            }
        }
        private val kanalEnCok = kanallar.values.maxOrNull() ?: 1.0
        private val kelimeEnCok = kelimeler.values.maxOrNull() ?: 1.0

        /** 0 (ilgisiz) ile 1 (çok ilgili) arası. */
        fun puan(v: VideoOge): Double {
            val kanal = (kanallar[sadelestir(v.kanal)] ?: 0.0) / kanalEnCok
            val kelime = minOf(1.0, kelimeler(v.baslik).sumOf { kelimeler[it] ?: 0.0 } / kelimeEnCok)
            return (kanal + kelime) / 2
        }

        private fun kelimeler(baslik: String) =
            sadelestir(baslik).split(' ').filter { it.length >= 4 && it !in SIRADAN && !it.all(Char::isDigit) }.toSet()
    }

    /** Benzerleri aranacak [n] video: son izlenenler daha olası, hepsi ayrı kanaldan. */
    fun tohumlar(gecmis: List<VideoOge>, n: Int, rnd: Random): List<VideoOge> {
        val kalan = gecmis.take(30).withIndex().map { (i, v) -> v to Math.pow(0.9, i.toDouble()) }.toMutableList()
        val sonuc = mutableListOf<VideoOge>()
        while (sonuc.size < n && kalan.isNotEmpty()) {
            var x = rnd.nextDouble() * kalan.sumOf { it.second }
            val v = (kalan.firstOrNull { x -= it.second; x <= 0 } ?: kalan.last()).first
            sonuc += v
            kalan.removeAll { it.first.id == v.id || (v.kanal.isNotEmpty() && it.first.kanal == v.kanal) }
        }
        return sonuc
    }

    /**
     * Ana sayfa sırası. [sabit] (ekranda görünmüş kartlar) yerinde kalır, arkası karışık dizilir:
     * çoğu izlenenlere benzeyen, arada seçili kanalların yenileri ve biraz da keşif.
     * [gorulen]: önceki açılışlarda gösterilenler; silinmez ama geriye düşer, liste hiç boş kalmaz.
     */
    fun sirala(adaylar: List<Aday>, ilgi: Ilgi, izlenen: Set<String>, gorulen: Set<String>,
               sabit: List<VideoOge>, rnd: Random): List<VideoOge> {
        val alinan = sabit.mapTo(mutableSetOf()) { it.id }
        val kuyruklar = adaylar.filter { it.video.id !in izlenen && alinan.add(it.video.id) }
            .groupBy { it.tur }
            .mapValues { (tur, l) ->
                l.map { a ->
                    val v = a.video
                    v to ilgi.puan(v) * 0.6 + rnd.nextDouble() * 0.7 +
                        (if (tur == Tur.KANAL) tazelik(v.zaman) else 0.0) - (if (v.id in gorulen) 1.5 else 0.0)
                }.sortedByDescending { it.second }.mapTo(mutableListOf()) { it.first }
            }
        val sonuc = sabit.toMutableList()
        while (true) {
            val istenen = DUZEN[sonuc.size % DUZEN.size]
            val kuyruk = (listOf(istenen) + Tur.entries).firstNotNullOfOrNull { t -> kuyruklar[t]?.takeIf { it.isNotEmpty() } } ?: break
            // Aynı kanal art arda gelmesin
            val sonKanallar = sonuc.takeLast(3).map { it.kanal }.filter { it.isNotEmpty() }
            val i = kuyruk.indexOfFirst { it.kanal !in sonKanallar }.coerceAtLeast(0)
            sonuc += kuyruk.removeAt(i)
        }
        return sonuc
    }

    /** YtKaynak'ın Türkçe zaman yazısından: yeni video öne, eski video arkaya. */
    private fun tazelik(zaman: String) = when {
        zaman == "bugün" || zaman == "dün" -> 0.6
        "gün" in zaman -> 0.4
        "hafta" in zaman -> 0.1
        "ay önce" in zaman -> -0.4
        "yıl" in zaman -> -1.0
        else -> 0.0
    }

    /** Keşif aramaları: ilgi alanı bölümünden arama sözü. */
    fun konuSorgusu(kategori: String, ad: String, rnd: Random): String =
        (KONULAR[kategori] ?: listOf(ad)).let { it[rnd.nextInt(it.size)] }

    private val DUZEN = listOf(Tur.BENZER, Tur.KANAL, Tur.BENZER, Tur.KESIF, Tur.BENZER, Tur.KANAL, Tur.BENZER, Tur.KANAL)
    private val KONULAR = mapOf(
        "bilim" to listOf("bilim haberleri", "uzay belgeseli", "popüler bilim", "fizik evren"),
        "teknoloji" to listOf("teknoloji haberleri", "yapay zeka", "telefon inceleme", "teknoloji inceleme"),
        "ekonomi" to listOf("kripto analiz", "ekonomi yorum", "bitcoin son durum", "borsa yorum"),
        "otomobil" to listOf("elektrikli araç inceleme", "togg", "otomobil test sürüşü", "elektrikli araç uzun yol"),
        "dunya" to listOf("tarih belgeseli", "dünya belgeseli", "gezi belgeseli"),
        "doga" to listOf("doğa belgeseli", "hayvan belgeseli"),
    )
    private val SIRADAN = setOf("icin", "nasil", "neden", "nedir", "bolum", "video", "yeni", "daha", "kadar", "gibi",
        "sonra", "once", "olan", "oldu", "olur", "cok", "simdi", "bunu", "boyle", "tum", "artik", "with", "what", "this",
        "that", "from", "your", "have", "full", "izle")
}
