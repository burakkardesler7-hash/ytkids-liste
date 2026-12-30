package com.ytkids.liste.veri

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * YouTube'a gerçekten bağlanan deneme. Yalnız CANLI=1 iken çalışır (CI'da ayrı adım);
 * YouTube değişip anahtarsız yöntem bozulursa burada görülür.
 */
class YtKaynakCanliTest {
    @Test fun aramaKanalVeVideo() {
        assumeTrue(System.getenv("CANLI") == "1")
        val ara = YtKaynak.ara("ibi çizgi film")
        println("ARAMA: ${ara.videolar.size} video, devam=${ara.devam != null}")
        ara.videolar.take(3).forEach { println("  ${it.id} | ${it.baslik} | ${it.kanal} | ${it.kanalUrl} | ${it.sureSn}s | ${it.zaman}") }
        assertTrue(ara.videolar.isNotEmpty())

        val kanalUrl = ara.videolar.first { it.kanalUrl.isNotEmpty() }.kanalUrl
        val k = YtKaynak.kanal(kanalUrl)
        println("KANAL: ${k.kanal.ad} avatar=${k.kanal.avatar.isNotEmpty()} ${k.sayfa.videolar.size} video, devam=${k.sayfa.devam != null}")
        k.sayfa.videolar.take(3).forEach { println("  ${it.id} | ${it.baslik} | ${it.izlenme} izlenme | ${it.zaman}") }
        assertTrue(k.sayfa.videolar.isNotEmpty())
        k.sayfa.devam?.let { println("KANAL 2. SAYFA: ${it().videolar.size} video") }

        val v = YtKaynak.video("https://www.youtube.com/watch?v=" + ara.videolar.first().id)
        println("VIDEO: ${v.baslik} | ${v.kanal} | ${v.sureSn}s")
        assertTrue(v.baslik.isNotEmpty())

        val b = YtKaynak.siradakiOneriler("oDh3VG6MUZM")
        println("VIDEO BENZERLERİ: ${b.size} video")
        b.take(5).forEach { println("  ${it.id} | ${it.baslik} | ${it.kanal} | ${it.kanalUrl} | ${it.sureSn}s | ${it.zaman}") }
        assertTrue(b.isNotEmpty())

        println("TÜR: " + listOf("https://youtu.be/oDh3VG6MUZM", "https://www.youtube.com/@ibi", "https://www.youtube.com/playlist?list=PL590L5WQmH8fJ54F369BLDSqIwcs-TCfs")
            .map { YtKaynak.turu(it) })
        runCatching { YtKaynak.onerilenler() }.onSuccess { println("ÖNERİLEN: ${it.videolar.size} video") }
            .onFailure { println("ÖNERİLEN HATA: $it") }
    }

    @Test fun listedekiKanallar() {
        assumeTrue(System.getenv("CANLI") == "1")
        val dosya = listOf("../videolar.json", "videolar.json").map { java.io.File(it) }.first { it.exists() }
        val dizi = org.json.JSONObject(dosya.readText()).getJSONArray("kanallar")
        var hata = 0
        for (i in 0 until dizi.length()) {
            val k = dizi.getJSONObject(i)
            runCatching { YtKaynak.kanal(k.getString("url")) }
                .onSuccess { s -> println("KANAL OK ${k.getString("kategori")} | ${s.kanal.ad} | ${s.sayfa.videolar.size} video | " +
                    s.sayfa.videolar.take(3).joinToString(" / ") { it.baslik.take(50) }) }
                .onFailure { hata++; println("KANAL HATA ${k.getString("url")}: $it") }
        }
        assertTrue(hata == 0)
    }
}
