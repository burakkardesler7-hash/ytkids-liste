package com.ytkids.liste.veri

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.Random

/**
 * Genel'in ana sayfası (Tümü). Her açılışta önce telefonda kayıtlı önerilerden ve kanal önbelleğinden
 * yeni bir karışım hemen gösterilir; internetten gelenler henüz görülmemiş kartların yerine eklenir.
 * İnternet yoksa ya da yavaşsa kayıtlı karışım ekranda kalır. Ana iş parçacığında kullanılır.
 */
object GenelAkis {
    private const val DOSYA = "genel_oneriler.json"
    private const val HAVUZ_BOYU = 240      // internetsiz açılış için saklanan öneri
    private const val GORULEN_BOYU = 160
    private const val KANAL_BASINA = 8
    private const val ILK_EKRAN = 6         // açılışta görünen iki sıra
    private const val BEKLEME_MS = 8_000L   // yavaş internette gelenlerle yetinme süresi
    private const val TEKRAR_MS = 10_000L

    var liste: List<VideoOge> = emptyList(); private set
    var yukleniyor = false; private set

    private val ana = Handler(Looper.getMainLooper())
    private val rnd = Random()
    private var okundu = false
    private val havuz = LinkedHashMap<String, Oneri.Aday>()   // en yeni sonda
    private val gorulen = LinkedHashSet<String>()             // en son görülen sonda
    private var oncekiGorulen: Set<String> = emptySet()       // bu açılıştan önce görülenler
    private val devamlar = ArrayDeque<() -> YtKaynak.Sayfa>()

    private var oturum = 0
    private var gorunen = 0
    private var karistir = false   // yeni gelenler görülmemiş kartların arasına karışacak
    private var ekle = false       // yeni gelenler listenin sonuna eklenecek
    private var sonHata = 0L
    private var sahip: Any? = null
    private var degisti: () -> Unit = {}
    private var hata: () -> Unit = {}

    /** Genel'e her girişte: yeni karışım. [degisti] liste değişince, [hata] internete ulaşılamayınca çağrılır. */
    fun ac(sahip: Any, degisti: () -> Unit, hata: () -> Unit) {
        oku()
        this.sahip = sahip; this.degisti = degisti; this.hata = hata
        oturum++
        yukleniyor = false
        gorunen = 0
        sonHata = 0
        devamlar.clear()
        oncekiGorulen = gorulen.toSet()
        liste = emptyList()
        kur(0)
        getir(ilk = true)
    }

    fun kapat(sahip: Any) {
        if (this.sahip !== sahip) return
        this.sahip = null
        oturum++
        yukleniyor = false
        degisti = {}; hata = {}
    }

    /**
     * Ekran çizilmeden hemen önce çağrılır: yeni gelenleri listeye katar. Liste yalnız burada değişir,
     * böylece kullanıcı kaydırırken ya da dokunurken kartlar yer değiştirmez.
     */
    fun guncelle() {
        if (liste.isEmpty() || karistir || ekle) kur(if (ekle) liste.size else gorunen)
    }

    /** İlk [n] kart ekranda göründü: yerleri değişmez, sonraki açılışta geriye düşerler. */
    fun gorundu(n: Int) {
        val yeni = n.coerceAtMost(liste.size)
        if (yeni <= gorunen) return
        liste.subList(gorunen, yeni).forEach { gorulen.remove(it.id); gorulen += it.id }
        while (gorulen.size > GORULEN_BOYU) gorulen.remove(gorulen.first())
        gorunen = yeni
        ana.removeCallbacks(yazici)
        ana.postDelayed(yazici, 2000)
    }

    /** Listenin sonuna gelindi: benzerlerin benzerleri ve aramaların devamı. */
    fun dahaFazla() {
        if (yukleniyor || System.currentTimeMillis() - sonHata < TEKRAR_MS) return
        getir(ilk = false)
    }

    private fun kur(sabit: Int) {
        val adaylar = havuz.values.toList() + Depo.ilgiKanallari().flatMap { k ->
            Depo.kanalVideolari(k.url).take(KANAL_BASINA).map { Oneri.Aday(it, Oneri.Tur.KANAL) }
        }
        val izlenen = Depo.gecmis.mapTo(mutableSetOf()) { it.id }
        adaylar.forEach { a -> if ((Depo.oran(a.video) ?: 0f) > 0.9f) izlenen += a.video.id }
        karistir = false; ekle = false
        liste = Oneri.sirala(adaylar, Oneri.Ilgi(Depo.gecmis), izlenen, oncekiGorulen, liste.take(sabit), rnd)
        gorundu(ILK_EKRAN)
    }

    private fun getir(ilk: Boolean) {
        val o = oturum
        yukleniyor = true
        var bekleyen = 0
        var gelen = 0
        var sureDoldu = false

        fun yerlestir() {
            if (gelen > 0) yaz()
            if (o != oturum) return
            if (bekleyen == 0 || gelen > 0) yukleniyor = false
            if (gelen > 0) { if (ilk) karistir = true else ekle = true }
            else if (bekleyen == 0) {
                if (sonHata == 0L) hata()   // aynı girişte bir kez söylenir
                sonHata = System.currentTimeMillis()
                // Ekranda hiçbir şey yoksa internet gelince kendiliğinden dolsun
                if (liste.isEmpty()) ana.postDelayed({ if (o == oturum && !yukleniyor) getir(ilk = true) }, TEKRAR_MS)
            }
            degisti()
        }

        fun iste(tur: Oneri.Tur, is_: () -> YtKaynak.Sayfa) {
            bekleyen++
            YtKaynak.calistir(is_, onde = true) { r ->
                bekleyen--
                r.onSuccess { s ->
                    gelen += s.videolar.size
                    s.videolar.forEach { havuz.remove(it.id); havuz[it.id] = Oneri.Aday(it, tur) }
                    while (havuz.size > HAVUZ_BOYU) havuz.remove(havuz.keys.first())
                    if (o == oturum) s.devam?.let { devamlar += it }
                }
                // Sonuncusu, bekleme süresinden sonra gelenler ve boş ekrana ilk gelen hemen yerleşir
                if (bekleyen == 0 || sureDoldu || (liste.isEmpty() && gelen > 0)) yerlestir()
            }
        }

        // Geçmiş yoksa seçili kanalların videolarından başlanır
        val gecmis = Depo.gecmis.ifEmpty { liste.shuffled(rnd) }
        val tohumlar = if (ilk) Oneri.tohumlar(gecmis, 3, rnd)
            else (Oneri.tohumlar(gecmis, 1, rnd) + liste.shuffled(rnd).take(2)).distinctBy { it.id }
        tohumlar.forEach { t -> iste(Oneri.Tur.BENZER) { YtKaynak.Sayfa(YtKaynak.benzerler(t), null) } }

        val devam = if (ilk) null else devamlar.removeFirstOrNull()
        if (devam != null) iste(Oneri.Tur.KESIF, devam)
        else {
            // Çok izlenen bölümün aranması daha olası
            val bolumler = (Depo.gecmis.map { it.kategori } + Depo.ilgiKanallari().map { it.kategori }).filter { it.isNotEmpty() }
            if (bolumler.isEmpty()) iste(Oneri.Tur.KESIF) { YtKaynak.onerilenler() }
            else bolumler.shuffled(rnd).distinct().take(2).forEach { b ->
                val sorgu = Oneri.konuSorgusu(b, Depo.kategoriAdi(b), rnd)
                iste(Oneri.Tur.KESIF) { YtKaynak.ara(sorgu) }
            }
        }
        ana.postDelayed({ sureDoldu = true; if (gelen > 0 && bekleyen > 0) yerlestir() }, BEKLEME_MS)
    }

    // ================= Dosya =================

    private val yazici = Runnable { yaz() }

    private fun yaz() {
        ana.removeCallbacks(yazici)
        val adaylar = havuz.values.toList()
        val gorulenler = gorulen.toList()
        Depo.arkadaYaz(DOSYA) {
            JSONObject()
                .put("havuz", JSONArray(adaylar.map { it.video.json().put("tur", it.tur.name) }))
                .put("gorulen", JSONArray(gorulenler)).toString()
        }
    }

    private fun oku() {
        if (okundu) return
        okundu = true
        val o = Depo.jsonOku(DOSYA) ?: return
        o.optJSONArray("havuz")?.nesneler()?.forEach { v ->
            val tur = Oneri.Tur.entries.firstOrNull { it.name == v.optString("tur") } ?: return@forEach
            VideoOge.json(v).let { havuz[it.id] = Oneri.Aday(it, tur) }
        }
        o.optJSONArray("gorulen")?.let { a -> for (i in 0 until a.length()) gorulen += a.optString(i) }
    }
}
