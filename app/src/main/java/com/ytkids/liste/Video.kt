package com.ytkids.liste

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Kategori(val id: String, val ad: String, val ikon: String)

data class Video(
    val id: String,
    val baslik: String,
    val kanal: String,
    val kategori: String,
    val sureDk: Int,
    val yas: String,
)

data class VideoListesi(val kategoriler: List<Kategori>, val videolar: List<Video>)

/**
 * videolar.json'u okur. Sıra: GitHub'daki güncel dosya -> son indirilen kopya -> APK içindeki kopya.
 * Sadece onay:true olan ve gomulebilir:false olmayan videolar döner.
 */
object VideoRepository {
    private const val TAG = "VideoRepository"
    const val VARSAYILAN_ADRES =
        "https://raw.githubusercontent.com/burakkardesler7-hash/ytkids-liste/main/videolar.json"
    private const val ONBELLEK = "videolar.json"

    fun yukle(context: Context, adres: String = VARSAYILAN_ADRES): VideoListesi {
        val onbellek = File(context.filesDir, ONBELLEK)
        indir(adres)?.let { metin ->
            ayristir(metin)?.let { liste ->
                runCatching { onbellek.writeText(metin) }
                return liste
            }
        }
        if (onbellek.exists()) {
            ayristir(onbellek.readText())?.let { return it }
        }
        val gomulu = context.assets.open("videolar.json").bufferedReader().use { it.readText() }
        return ayristir(gomulu) ?: VideoListesi(emptyList(), emptyList())
    }

    private fun indir(adres: String): String? = try {
        val baglanti = URL(adres).openConnection() as HttpURLConnection
        baglanti.connectTimeout = 8000
        baglanti.readTimeout = 8000
        baglanti.useCaches = false
        try {
            if (baglanti.responseCode == 200) baglanti.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            baglanti.disconnect()
        }
    } catch (e: Exception) {
        Log.w(TAG, "Liste indirilemedi: ${e.message}")
        null
    }

    fun ayristir(metin: String): VideoListesi? = try {
        val kok = JSONObject(metin)
        val kategoriler = mutableListOf<Kategori>()
        kok.optJSONArray("kategoriler")?.let { dizi ->
            for (i in 0 until dizi.length()) {
                val k = dizi.getJSONObject(i)
                kategoriler += Kategori(k.optString("id"), k.optString("ad"), k.optString("ikon"))
            }
        }
        val videolar = mutableListOf<Video>()
        kok.optJSONArray("videolar")?.let { dizi ->
            for (i in 0 until dizi.length()) {
                val v = dizi.getJSONObject(i)
                val onay = v.optBoolean("onay", false)
                val gomulebilir = if (v.isNull("gomulebilir")) true else v.optBoolean("gomulebilir", true)
                val id = v.optString("id").trim()
                if (!onay || !gomulebilir || id.isEmpty()) continue
                videolar += Video(
                    id = id,
                    baslik = v.optString("baslik", id),
                    kanal = v.optString("kanal"),
                    kategori = v.optString("kategori"),
                    sureDk = v.optInt("sure_dk", 0),
                    yas = v.optString("yas"),
                )
            }
        }
        VideoListesi(kategoriler, videolar)
    } catch (e: Exception) {
        Log.w(TAG, "Liste okunamadı: ${e.message}")
        null
    }
}
