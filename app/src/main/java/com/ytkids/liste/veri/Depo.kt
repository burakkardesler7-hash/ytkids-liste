package com.ytkids.liste.veri

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Uygulamanın bütün kalıcı verisi: GitHub listesi, kişilerin kanalları ve seçtikleri,
 * kanal videolarının önbelleği, izleme konumları, PIN, son kişi, son aramalar.
 * Bütün okumalar ve değişiklikler ana iş parçacığında yapılır; dosya yazma arka planda.
 */
object Depo {
    private const val TAG = "Depo"
    const val GITHUB_ADRES =
        "https://raw.githubusercontent.com/burakkardesler7-hash/ytkids-liste/main/videolar.json"
    private const val KANAL_TAZELEME_MS = 60 * 60 * 1000L

    fun interface Dinleyici { fun depoDegisti() }

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val arka = Executors.newSingleThreadExecutor()
    private val ana = Handler(Looper.getMainLooper())
    private val dinleyiciler = mutableSetOf<Dinleyici>()
    private var basladi = false

    val saklama = object : Saklama {
        override fun oku(anahtar: String) = prefs.getString(anahtar, null)
        override fun yaz(anahtar: String, deger: String?) {
            prefs.edit().apply { if (deger == null) remove(anahtar) else putString(anahtar, deger) }.apply()
        }
    }
    val pin by lazy { PinKilidi(saklama) }

    // GitHub listesi
    var kategoriler: List<Kategori> = emptyList(); private set
    private var githubVideolar: List<Pair<VideoOge, Set<Kisi>>> = emptyList()
    private var githubKanallar: List<Pair<KanalOge, Set<Kisi>>> = emptyList()
    var listeGuncelleme: Long = 0; private set   // son başarılı indirme
    var listeYukleniyor = false; private set

    // Kişi kütüphaneleri
    private class Kutuphane(val videolar: MutableList<VideoOge> = mutableListOf(),
                            val kanallar: MutableList<KanalOge> = mutableListOf())
    private val kutuphaneler = mutableMapOf<Kisi, Kutuphane>()

    // Kanal videoları önbelleği: url -> (zaman, videolar)
    private val kanalOnbellek = mutableMapOf<String, Pair<Long, List<VideoOge>>>()
    private val tazelenenler = mutableSetOf<String>()

    // İzleme konumları: id -> (konum sn, süre sn)
    private val konumlar = mutableMapOf<String, Pair<Double, Double>>()
    private var konumKaydiBekliyor = false

    fun baslat(context: Context) {
        if (basladi) return
        basladi = true
        app = context.applicationContext
        prefs = app.getSharedPreferences("yol_videolari", Context.MODE_PRIVATE)
        listeGuncelleme = prefs.getLong("liste_guncelleme", 0)
        // Önce eldekini (önbellek ya da APK içi) hemen oku, sonra GitHub'dan tazele
        (dosya("videolar.json").takeIf { it.exists() }?.readText() ?: gomuluListe())?.let { listeyiIsle(it) }
        Kisi.entries.forEach { k -> kutuphaneler[k] = kutuphaneOku(k) }
        jsonOku("kanal_onbellek.json")?.let { o ->
            o.keys().forEach { url ->
                val k = o.getJSONObject(url)
                kanalOnbellek[url] = k.optLong("zaman") to k.optJSONArray("videolar")!!.nesneler().map { VideoOge.json(it) }
            }
        }
        jsonOku("konumlar.json")?.let { o ->
            o.keys().forEach { id -> val a = o.getJSONArray(id); konumlar[id] = a.getDouble(0) to a.getDouble(1) }
        }
        gecmisOku()
        listeyiYukle()
    }

    fun dinle(d: Dinleyici) { dinleyiciler += d }
    fun birak(d: Dinleyici) { dinleyiciler -= d }
    private fun haberVer() = dinleyiciler.toList().forEach { it.depoDegisti() }

    // ================= GitHub listesi =================

    fun listeyiYukle(bitti: ((Boolean) -> Unit)? = null) {
        if (listeYukleniyor) return
        listeYukleniyor = true
        arka.execute {
            val metin = runCatching { indir(GITHUB_ADRES) }.getOrNull()
            ana.post {
                listeYukleniyor = false
                val ok = metin != null && listeyiIsle(metin)
                if (ok) {
                    listeGuncelleme = System.currentTimeMillis()
                    prefs.edit().putLong("liste_guncelleme", listeGuncelleme).apply()
                    arkadaYaz("videolar.json", metin!!)
                    // Listeye yeni kanal gelmiş olabilir: son kişinin kanallarını hemen getir
                    sonKisi?.let { kanallariTazele(it) }
                }
                haberVer()
                bitti?.invoke(ok)
            }
        }
    }

    private fun gomuluListe(): String? =
        runCatching { app.assets.open("videolar.json").bufferedReader().use { it.readText() } }.getOrNull()

    /** videolar.json: onay:true ve gömülebilir videolar. "kisiler" alanı yoksa video Öykü'nündür (burak, 13 Ara). */
    private fun listeyiIsle(metin: String): Boolean = try {
        val kok = JSONObject(metin)
        kategoriler = kok.optJSONArray("kategoriler")?.nesneler()?.map {
            Kategori(it.optString("id"), it.optString("ad"), it.optString("ikon"))
        } ?: emptyList()
        githubVideolar = kok.optJSONArray("videolar")?.nesneler()?.mapNotNull { v ->
            val gomulebilir = if (v.isNull("gomulebilir")) true else v.optBoolean("gomulebilir", true)
            val id = v.optString("id").trim()
            if (!v.optBoolean("onay", false) || !gomulebilir || id.isEmpty()) return@mapNotNull null
            val kisiler = v.optJSONArray("kisiler")?.let { a -> (0 until a.length()).mapNotNull { Kisi.bul(a.optString(it)) }.toSet() }
                ?.takeIf { it.isNotEmpty() } ?: setOf(Kisi.OYKU)
            VideoOge(id = id, baslik = v.optString("baslik", id), kanal = v.optString("kanal"),
                sureSn = v.optInt("sure_dk", 0) * 60, kategori = v.optString("kategori")) to kisiler
        } ?: emptyList()
        // "kanallar": [{ad, url, kategori, kisiler}] — kisiler "genel" de içerebilir (Genel'in Kanallar listesi).
        // Dosyada bu alan hiç yoksa (eski liste) APK içindeki listenin kanalları kullanılır.
        val kanalDizisi = kok.optJSONArray("kanallar")
            ?: runCatching { JSONObject(gomuluListe() ?: "{}").optJSONArray("kanallar") }.getOrNull()
        githubKanallar = kanalDizisi?.nesneler()?.mapNotNull { k ->
            val url = k.optString("url").trim()
            if (url.isEmpty()) return@mapNotNull null
            val kisiler = k.optJSONArray("kisiler")?.let { a -> (0 until a.length()).mapNotNull { Kisi.bul(a.optString(it)) }.toSet() }
                ?.takeIf { it.isNotEmpty() } ?: setOf(Kisi.OYKU)
            KanalOge(url = url, ad = k.optString("ad", url), kategori = k.optString("kategori"),
                listeMi = url.contains("list=")) to kisiler
        } ?: emptyList()
        true
    } catch (e: Exception) {
        Log.w(TAG, "Liste okunamadı", e); false
    }

    private fun indir(adres: String): String? {
        val b = URL(adres).openConnection() as HttpURLConnection
        b.connectTimeout = 8000; b.readTimeout = 8000; b.useCaches = false
        try { return if (b.responseCode == 200) b.inputStream.bufferedReader().use { it.readText() } else null }
        finally { b.disconnect() }
    }

    fun kategoriAdi(id: String) = kategoriler.firstOrNull { it.id == id }?.ad ?: id.replaceFirstChar { it.uppercase() }

    // ================= Kişi videoları =================

    /** Seçtiklerim: kişiye tek tek eklenen videolar ve GitHub listesinden gelenler. Genel'de hepsi. */
    fun secilenler(kisi: Kisi): List<VideoOge> {
        val kisiler = if (kisi.genelMi) Kisi.cocuklar else listOf(kisi)
        val eklenen = kisiler.flatMap { kutuphaneler[it]?.videolar ?: emptyList() }.sortedByDescending { it.eklenme }
        val github = githubVideolar.filter { (_, k) -> kisiler.any { it in k } }.map { it.first }
        return (eklenen + github).distinctBy { it.id }
    }

    fun kanallar(kisi: Kisi): List<KanalOge> {
        val kisiler = if (kisi.genelMi) Kisi.cocuklar else listOf(kisi)
        val eklenen = kisiler.flatMap { kutuphaneler[it]?.kanallar ?: emptyList() }
        val github = githubKanallar.filter { (_, k) -> kisi in k || (kisi.genelMi && k.any { it in kisiler }) }.map { (kanal, _) ->
            // "N yeni" için kişinin son baktığı video, kanal resmi ve sayısı önbellekten
            kanal.copy(sonBakilanVideo = prefs.getString("bakilan_${kisi.id}_${kanal.url}", "") ?: "",
                avatar = prefs.getString("avatar_${kanal.url}", "") ?: "")
        }
        return (eklenen + github).distinctBy { it.url }
    }

    fun kanalVideolari(url: String): List<VideoOge> = kanalOnbellek[url]?.second ?: emptyList()

    /** Ana sayfa: seçilenler ve kanal videoları karışık (sırayla birinden birinden). */
    fun anaSayfa(kisi: Kisi): List<VideoOge> {
        val gruplar = mutableListOf(secilenler(kisi))
        kanallar(kisi).forEach { gruplar += kanalVideolari(it.url) }
        val sonuc = mutableListOf<VideoOge>()
        val gorulen = mutableSetOf<String>()
        var i = 0
        while (gruplar.any { i < it.size }) {
            gruplar.forEach { g -> g.getOrNull(i)?.let { if (gorulen.add(it.id)) sonuc += it } }
            i++
        }
        return sonuc
    }

    /** Bir kişinin bütün videoları (arama ve video sayısı için). */
    fun hepsi(kisi: Kisi): List<VideoOge> = anaSayfa(kisi)

    fun videoSayisi(kisi: Kisi) = hepsi(kisi).size

    /** Bu kişinin videolarında kullanılan bölümler, rehberdeki sırayla. */
    fun bolumler(kisi: Kisi): List<Kategori> {
        val kullanilan = hepsi(kisi).map { it.kategori }.filter { it.isNotEmpty() }.toSet()
        val bilinen = kategoriler.filter { it.id in kullanilan }
        val bilinmeyen = (kullanilan - bilinen.map { it.id }.toSet()).map { Kategori(it, kategoriAdi(it), "") }
        return bilinen + bilinmeyen
    }

    /** Kişi bölümünde arama: yalnız o kişinin videolarında ve kanallarında. */
    fun araYerel(kisi: Kisi, sorgu: String): List<VideoOge> {
        val q = sadelestir(sorgu)
        if (q.isEmpty()) return emptyList()
        return hepsi(kisi).filter { v -> q.split(' ').all { p -> sadelestir(v.baslik + " " + v.kanal).contains(p) } }
    }

    // ================= Ekleme / silme =================

    fun videoEkle(kisiler: Collection<Kisi>, video: VideoOge, genelden: Boolean) {
        val simdi = System.currentTimeMillis()
        kisiler.filter { !it.genelMi }.forEach { k ->
            val lib = kutuphaneler.getOrPut(k) { Kutuphane() }
            lib.videolar.removeAll { it.id == video.id }
            lib.videolar.add(0, video.copy(eklenme = simdi, genelden = genelden))
            kutuphaneYaz(k)
        }
        haberVer()
    }

    fun kanalEkle(kisiler: Collection<Kisi>, kanal: KanalOge, videolar: List<VideoOge>? = null) {
        kisiler.filter { !it.genelMi }.forEach { k ->
            val lib = kutuphaneler.getOrPut(k) { Kutuphane() }
            lib.kanallar.removeAll { it.url == kanal.url }
            lib.kanallar.add(0, kanal.copy(sonBakilanVideo = videolar?.firstOrNull()?.id ?: ""))
            kutuphaneYaz(k)
        }
        if (videolar != null) kanalOnbellegeYaz(kanal.url, videolar.map { it.copy(kategori = kanal.kategori) })
        haberVer()
    }

    fun videoSil(kisi: Kisi, id: String) {
        kutuphaneler[kisi]?.videolar?.removeAll { it.id == id }
        kutuphaneYaz(kisi); haberVer()
    }

    fun kanalSil(kisi: Kisi, url: String) {
        kutuphaneler[kisi]?.kanallar?.removeAll { it.url == url }
        kutuphaneYaz(kisi); haberVer()
    }

    fun kategoriDegistir(kisi: Kisi, id: String, kategori: String) {
        val lib = kutuphaneler[kisi] ?: return
        val i = lib.videolar.indexOfFirst { it.id == id }
        if (i >= 0) lib.videolar[i] = lib.videolar[i].copy(kategori = kategori)
        else githubVideolar.firstOrNull { it.first.id == id }?.let { lib.videolar.add(it.first.copy(kategori = kategori, eklenme = 0)) }
        kutuphaneYaz(kisi); haberVer()
    }

    /** Kanalın "N yeni" rozeti: kişi kanala son girdiğinden beri gelen video sayısı. */
    fun yeniSayisi(kanal: KanalOge): Int {
        val v = kanalVideolari(kanal.url)
        if (kanal.sonBakilanVideo.isEmpty()) return 0
        val i = v.indexOfFirst { it.id == kanal.sonBakilanVideo }
        return if (i < 0) minOf(v.size, 9) else i
    }

    fun kanalaBakildi(kisi: Kisi, url: String) {
        val ilk = kanalVideolari(url).firstOrNull()?.id ?: return
        prefs.edit().putString("bakilan_${kisi.id}_$url", ilk).apply()
        val kisiler = if (kisi.genelMi) Kisi.cocuklar else listOf(kisi)
        kisiler.forEach { k ->
            val lib = kutuphaneler[k] ?: return@forEach
            val i = lib.kanallar.indexOfFirst { it.url == url }
            if (i >= 0 && lib.kanallar[i].sonBakilanVideo != ilk) {
                lib.kanallar[i] = lib.kanallar[i].copy(sonBakilanVideo = ilk); kutuphaneYaz(k)
            }
        }
    }

    // ================= Kanal tazeleme =================

    /** Kişinin kanallarının son videolarını (saatte bir) YouTube'dan çeker. */
    fun kanallariTazele(kisi: Kisi, zorla: Boolean = false) {
        val simdi = System.currentTimeMillis()
        kanallar(kisi).forEach { k ->
            val eski = kanalOnbellek[k.url]?.first ?: 0
            if (!zorla && simdi - eski < KANAL_TAZELEME_MS) return@forEach
            if (!tazelenenler.add(k.url)) return@forEach
            YtKaynak.calistir({ YtKaynak.kaynak(k) }) { r ->
                tazelenenler -= k.url
                r.getOrNull()?.let { s ->
                    if (s.kanal.avatar.isNotEmpty()) prefs.edit().putString("avatar_${k.url}", s.kanal.avatar).apply()
                    kanalOnbellegeYaz(k.url, s.sayfa.videolar.map { it.copy(kategori = k.kategori) })
                    haberVer()
                }
            }
        }
    }

    private val onbellekYazici = Runnable {
        val kopya = HashMap(kanalOnbellek)
        arkadaYaz("kanal_onbellek.json") {
            val o = JSONObject()
            kopya.forEach { (u, p) ->
                o.put(u, JSONObject().put("zaman", p.first).put("videolar", JSONArray(p.second.map { it.json() })))
            }
            o.toString()
        }
    }

    fun kanalOnbellegeYaz(url: String, videolar: List<VideoOge>) {
        kanalOnbellek[url] = System.currentTimeMillis() to videolar
        // Kanallar art arda gelir: bir kez, dokunmayı bekletmeden arkada yazılır
        ana.removeCallbacks(onbellekYazici)
        ana.postDelayed(onbellekYazici, 1000)
    }

    // ================= İzleme konumu =================

    fun konum(id: String): Double? = konumlar[id]?.first
    fun sure(id: String): Double? = konumlar[id]?.second?.takeIf { it > 0 }
    fun oran(v: VideoOge): Float? = Devam.oran(konum(v.id), sure(v.id) ?: v.sureSn.toDouble().takeIf { it > 0 })

    fun konumYaz(id: String, sn: Double, sure: Double) {
        konumlar[id] = sn to sure
        if (konumKaydiBekliyor) return
        konumKaydiBekliyor = true
        ana.postDelayed({
            konumKaydiBekliyor = false
            val kopya = HashMap(konumlar)
            arkadaYaz("konumlar.json") {
                val o = JSONObject()
                kopya.forEach { (k, p) -> o.put(k, JSONArray().put(p.first).put(p.second)) }
                o.toString()
            }
        }, 3000)
    }

    fun sonVideo(kisi: Kisi): String? = prefs.getString("son_video_${kisi.id}", null)
    fun sonVideoYaz(kisi: Kisi, id: String) = prefs.edit().putString("son_video_${kisi.id}", id).apply()

    // ================= İzleme geçmişi (Genel'in önerileri için) =================

    private const val GECMIS_BOYU = 100

    /** Burak'ta ve Genel'de izlenenler, en yeni başta. Öykü ve Zuhal'in izledikleri buraya yazılmaz. */
    var gecmis: List<VideoOge> = emptyList(); private set

    fun izlendi(kisi: Kisi, v: VideoOge) {
        if (kisi !in Oneri.ILGI_KISILERI) return
        gecmis = (listOf(v) + gecmis.filter { it.id != v.id }).take(GECMIS_BOYU)
        arkadaYaz("gecmis.json", JSONObject().put("videolar", JSONArray(gecmis.map { it.json() })).toString())
    }

    private fun gecmisOku() {
        gecmis = jsonOku("gecmis.json")?.optJSONArray("videolar")?.nesneler()?.map { VideoOge.json(it) }
            // Bu sürümden önce Burak'ın kanallarında izlenenler de sayılsın
            ?: ilgiKanallari().flatMap { kanalVideolari(it.url) }.filter { (konum(it.id) ?: 0.0) >= Oneri.ILGI_SN }.take(GECMIS_BOYU)
    }

    /** Genel'in önerilerine karışan kanallar: Burak'ın ve listede Genel'e yazılanlar (çocuk kanalları hariç). */
    fun ilgiKanallari(): List<KanalOge> =
        ((kutuphaneler[Kisi.BURAK]?.kanallar ?: emptyList<KanalOge>()) +
            githubKanallar.filter { (_, k) -> k.any { it in Oneri.ILGI_KISILERI } }.map { it.first }).distinctBy { it.url }

    // ================= Küçük ayarlar =================

    var sonKisi: Kisi?
        get() = Kisi.bul(prefs.getString("son_kisi", null))
        set(k) = prefs.edit().putString("son_kisi", k?.id).apply()

    var hiz: Float
        get() = prefs.getFloat("hiz", 1f)
        set(v) = prefs.edit().putFloat("hiz", v).apply()

    fun sonAramalar(kisi: Kisi): List<String> =
        prefs.getString("aramalar_${kisi.id}", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    fun aramaEkle(kisi: Kisi, sorgu: String) {
        val l = (listOf(sorgu.trim()) + sonAramalar(kisi).filter { it != sorgu.trim() }).take(6)
        prefs.edit().putString("aramalar_${kisi.id}", l.joinToString("\n")).apply()
    }

    // ================= Dosya =================

    private fun dosya(ad: String) = File(app.filesDir, ad)

    internal fun jsonOku(ad: String): JSONObject? =
        runCatching { dosya(ad).takeIf { it.exists() }?.readText()?.let { JSONObject(it) } }.getOrNull()

    internal fun arkadaYaz(ad: String, metin: String) = arkadaYaz(ad) { metin }

    /** [metin] de arkada hazırlanır; içinde yalnız değişmeyen kopyalar kullanılmalı. */
    internal fun arkadaYaz(ad: String, metin: () -> String) = arka.execute {
        runCatching {
            val gecici = dosya("$ad.yeni")
            gecici.writeText(metin())
            gecici.renameTo(dosya(ad))
        }.onFailure { Log.w(TAG, "$ad yazılamadı", it) }
    }

    private fun kutuphaneOku(k: Kisi): Kutuphane {
        val o = jsonOku("kutuphane_${k.id}.json") ?: return Kutuphane()
        return Kutuphane(
            o.optJSONArray("videolar")?.nesneler()?.map { VideoOge.json(it) }?.toMutableList() ?: mutableListOf(),
            o.optJSONArray("kanallar")?.nesneler()?.map { KanalOge.json(it) }?.toMutableList() ?: mutableListOf(),
        )
    }

    private fun kutuphaneYaz(k: Kisi) {
        val lib = kutuphaneler[k] ?: return
        val o = JSONObject()
            .put("videolar", JSONArray(lib.videolar.map { it.json() }))
            .put("kanallar", JSONArray(lib.kanallar.map { it.json() }))
        arkadaYaz("kutuphane_${k.id}.json", o.toString())
    }

    /** Yedek: bütün kişilerin eklediklerini tek JSON metni olarak verir (Listeyi dışa aktar). */
    fun disaAktar(): String {
        val o = JSONObject()
        kutuphaneler.forEach { (k, lib) ->
            o.put(k.id, JSONObject()
                .put("videolar", JSONArray(lib.videolar.map { it.json() }))
                .put("kanallar", JSONArray(lib.kanallar.map { it.json() })))
        }
        return o.toString(2)
    }
}
