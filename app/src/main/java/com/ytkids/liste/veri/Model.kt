package com.ytkids.liste.veri

import org.json.JSONArray
import org.json.JSONObject

/** Metal renk adları (tasarım rehberi 1. bölüm). */
enum class Renk { TURKUAZ, TURUNCU, MAVI, SARI }

/** Açılıştaki dört bölüm. Genel bütün YouTube'dur ve PIN ister. */
enum class Kisi(val id: String, val ad: String, val renk: Renk) {
    BURAK("burak", "Burak", Renk.TURKUAZ),
    OYKU("oyku", "Öykü", Renk.TURUNCU),
    ZUHAL("zuhal", "Zuhal", Renk.MAVI),
    GENEL("genel", "Genel", Renk.SARI);

    val harf get() = ad.first().toString()
    val genelMi get() = this == GENEL

    /** "Öykü'nün", "Burak'ın" (Zuhal'deki ince "l" yüzünden kurala bırakmadan elle yazıldı). */
    val iyelik: String get() = when (this) { BURAK -> "Burak'ın"; OYKU -> "Öykü'nün"; ZUHAL -> "Zuhal'in"; GENEL -> "Genel'in" }

    /** "Öykü'ye", "Burak'a" */
    val yonelme: String get() = when (this) { BURAK -> "Burak'a"; OYKU -> "Öykü'ye"; ZUHAL -> "Zuhal'e"; GENEL -> "Genel'e" }

    companion object {
        val cocuklar = listOf(BURAK, OYKU, ZUHAL)
        fun bul(id: String?) = entries.firstOrNull { it.id == id }
    }
}

data class Kategori(val id: String, val ad: String, val ikon: String)

/** Bir video. [sureSn] bilinmiyorsa 0. */
data class VideoOge(
    val id: String,
    val baslik: String,
    val kanal: String = "",
    val kanalUrl: String = "",
    val sureSn: Int = 0,
    val kategori: String = "",
    val zaman: String = "",          // "2 gün önce" gibi, YouTube'dan gelir
    val izlenme: Long = -1,
    val eklenme: Long = 0,           // kişiye eklenme zamanı (ms)
    val genelden: Boolean = false,   // Genel'den eklendiyse "Genel'den eklendi" etiketi
) {
    val kucukResim get() = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
    /** Büyük kartlar için: 4:3 gelir, 16:9 alana ortalanınca üst ve alt siyah şeritleri kesilir. */
    val buyukResim get() = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    fun json() = JSONObject().apply {
        put("id", id); put("baslik", baslik); put("kanal", kanal); put("kanalUrl", kanalUrl)
        put("sureSn", sureSn); put("kategori", kategori); put("zaman", zaman); put("izlenme", izlenme)
        put("eklenme", eklenme); put("genelden", genelden)
    }

    companion object {
        fun json(o: JSONObject) = VideoOge(
            id = o.optString("id"), baslik = o.optString("baslik"), kanal = o.optString("kanal"),
            kanalUrl = o.optString("kanalUrl"), sureSn = o.optInt("sureSn"), kategori = o.optString("kategori"),
            zaman = o.optString("zaman"), izlenme = o.optLong("izlenme", -1), eklenme = o.optLong("eklenme"),
            genelden = o.optBoolean("genelden"),
        )
    }
}

/** Kişiye eklenmiş bir kanal ya da oynatma listesi. Videoları YouTube'dan kendiliğinden gelir. */
data class KanalOge(
    val url: String,
    val ad: String,
    val avatar: String = "",
    val kategori: String = "",
    val listeMi: Boolean = false,      // oynatma listesi mi, kanal mı
    val videoSayisi: Int = 0,
    val sonBakilanVideo: String = "",  // "N yeni" rozeti için
) {
    val kisaAd: String get() = basHarfler(ad)

    fun json() = JSONObject().apply {
        put("url", url); put("ad", ad); put("avatar", avatar); put("kategori", kategori)
        put("listeMi", listeMi); put("videoSayisi", videoSayisi); put("sonBakilanVideo", sonBakilanVideo)
    }

    companion object {
        fun json(o: JSONObject) = KanalOge(
            url = o.optString("url"), ad = o.optString("ad"), avatar = o.optString("avatar"),
            kategori = o.optString("kategori"), listeMi = o.optBoolean("listeMi"),
            videoSayisi = o.optInt("videoSayisi"), sonBakilanVideo = o.optString("sonBakilanVideo"),
        )
    }
}

/** "Bilim Kutusu" -> "BK", "ibi" -> "İ" */
fun basHarfler(ad: String): String {
    val kelimeler = ad.split(' ', '-', '_').filter { it.isNotBlank() && it.first().isLetterOrDigit() }
    return when {
        kelimeler.isEmpty() -> "?"
        kelimeler.size == 1 -> kelimeler[0].take(2).uppercase(java.util.Locale.forLanguageTag("tr"))
        else -> (kelimeler[0].take(1) + kelimeler[1].take(1)).uppercase(java.util.Locale.forLanguageTag("tr"))
    }
}

/** 734 -> "12:14", 3725 -> "1:02:05" */
fun sureYazi(sn: Int): String {
    if (sn <= 0) return ""
    val s = sn % 60; val d = (sn / 60) % 60; val sa = sn / 3600
    return if (sa > 0) "%d:%02d:%02d".format(sa, d, s) else "%d:%02d".format(d, s)
}

/** 40 -> "1 dk", 1020 -> "17 dk", 3900 -> "1 sa 5 dk"; bilinmiyorsa boş. */
fun dakikaYazi(sn: Int): String {
    if (sn <= 0) return ""
    val dk = maxOf(1, (sn + 30) / 60)
    return when { dk < 60 -> "$dk dk"; dk % 60 == 0 -> "${dk / 60} sa"; else -> "${dk / 60} sa ${dk % 60} dk" }
}

fun JSONArray.nesneler(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
