package com.ytkids.liste.veri

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonWriter
import org.json.JSONObject
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemExtractor
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamInfoItemLockupExtractor
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeStreamLinkHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItemsCollector
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * YouTube'dan anahtarsız veri: arama, kanal videoları, oynatma listesi, tek video bilgisi.
 * NewPipe Extractor kullanır. Bütün çağrılar arka planda çalışır, sonuç ana iş parçacığına döner.
 */
object YtKaynak {
    private const val TAG = "YtKaynak"
    private val arka = Executors.newFixedThreadPool(3)
    // Ekranda beklenen istekler, arkadaki kanal tazelemesinin sırasına girmesin
    private val ondekiler = Executors.newFixedThreadPool(3)
    private val ana = Handler(Looper.getMainLooper())
    @Volatile private var hazir = false

    private val yt: StreamingService get() {
        if (!hazir) synchronized(this) {
            if (!hazir) {
                NewPipe.init(Indirici, Localization("tr", "TR"), ContentCountry("TR"))
                hazir = true
            }
        }
        return ServiceList.YouTube
    }

    /** Arka planda [is] çalıştırır, sonucu ([Result]) ana iş parçacığında [sonuc]'a verir. */
    fun <T> calistir(is_: () -> T, onde: Boolean = false, sonuc: (Result<T>) -> Unit) {
        (if (onde) ondekiler else arka).execute {
            val r = runCatching(is_)
            r.exceptionOrNull()?.let { Log.w(TAG, "YouTube isteği başarısız", it) }
            ana.post { sonuc(r) }
        }
    }

    class Sayfa(val videolar: List<VideoOge>, val devam: (() -> Sayfa)?)

    // ---------- Bağlantı çözme ----------

    enum class Tur { VIDEO, KANAL, LISTE, YOK }

    fun turu(link: String): Tur = try {
        when (yt.getLinkTypeByUrl(link.trim())) {
            StreamingService.LinkType.STREAM -> Tur.VIDEO
            StreamingService.LinkType.CHANNEL -> Tur.KANAL
            StreamingService.LinkType.PLAYLIST -> Tur.LISTE
            else -> Tur.YOK
        }
    } catch (e: Exception) { Tur.YOK }

    /** Metnin içindeki ilk http bağlantısını bulur (YouTube'un Paylaş metni için). */
    fun linkiBul(metin: String): String? =
        Regex("""https?://\S+""").find(metin)?.value?.trimEnd('.', ',', ')')

    fun videoId(url: String): String? =
        runCatching { YoutubeStreamLinkHandlerFactory.getInstance().getId(url) }.getOrNull()

    // ---------- Arama ----------

    fun ara(sorgu: String): Sayfa {
        val qh = yt.searchQHFactory.fromQuery(sorgu, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
        val info = SearchInfo.getInfo(yt, qh)
        fun devam(p: Page?): (() -> Sayfa)? = if (Page.isValid(p)) {
            { val s = SearchInfo.getMoreItems(yt, qh, p!!); Sayfa(videolar(s.items), devam(s.nextPage)) }
        } else null
        return Sayfa(videolar(info.relatedItems), devam(info.nextPage))
    }

    /** Genel ana sayfası: YouTube'un Türkiye öne çıkanları; olmazsa genel bir arama. */
    fun onerilenler(): Sayfa = try {
        val ex = yt.kioskList.defaultKioskExtractor
        ex.fetchPage()
        @Suppress("UNCHECKED_CAST")
        val v = videolar(ex.initialPage.items as List<InfoItem>)
        if (v.isEmpty()) ara("Türkiye gündem") else Sayfa(v, null)
    } catch (e: Exception) {
        Log.w(TAG, "Öne çıkanlar alınamadı, aramaya geçiliyor", e)
        ara("Türkiye gündem")
    }

    /**
     * Videonun YouTube'daki "sıradaki" önerileri. Yalnız öneri listesi istenir (oynatma bilgisi
     * istenmediği için az veri harcar). Gelmezse videonun başlığıyla aranır.
     */
    fun benzerler(v: VideoOge): List<VideoOge> =
        runCatching { siradakiOneriler(v.id) }.onFailure { Log.w(TAG, "Benzerler alınamadı, aranıyor", it) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
            ?: ara(v.baslik).videolar.filter { it.id != v.id }

    internal fun siradakiOneriler(id: String): List<VideoOge> {
        val dil = yt.localization
        val istek = JsonWriter.string(YoutubeParsingHelper.prepareDesktopJsonBuilder(dil, yt.contentCountry)
            .value("videoId", id).value("contentCheckOk", true).value("racyCheckOk", true).done())
        val ogeler = YoutubeParsingHelper.getJsonPostResponse("next", istek.toByteArray(), dil)
            .getObject("contents").getObject("twoColumnWatchNextResults")
            .getObject("secondaryResults").getObject("secondaryResults").getArray("results")
            .filterIsInstance<JsonObject>()
            .flatMap { o -> if (o.has("itemSectionRenderer"))
                o.getObject("itemSectionRenderer").getArray("contents").filterIsInstance<JsonObject>() else listOf(o) }
        val toplayici = StreamInfoItemsCollector(yt.serviceId)
        val zaman = yt.getTimeAgoParser(dil)
        ogeler.forEach { o ->
            val video = o.getObject("lockupViewModel")
            when {
                o.has("compactVideoRenderer") ->
                    toplayici.commit(YoutubeStreamInfoItemExtractor(o.getObject("compactVideoRenderer"), zaman))
                video.getString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO" ->
                    toplayici.commit(YoutubeStreamInfoItemLockupExtractor(video, zaman))
            }
        }
        // Süresi olmayanlar canlı yayın ya da Shorts
        return videolar(toplayici.items).filter { it.sureSn > 0 && it.id != id }
    }

    // ---------- Kanal ----------

    class KanalSonuc(val kanal: KanalOge, val sayfa: Sayfa)

    fun kanal(url: String, kategori: String = ""): KanalSonuc {
        val info = ChannelInfo.getInfo(yt, url)
        val kanal = KanalOge(
            url = info.url, ad = info.name,
            avatar = info.avatars.maxByOrNull { it.height }?.url ?: "",
            kategori = kategori,
        )
        val sekme: ListLinkHandler = info.tabs.firstOrNull { ChannelTabs.VIDEOS in it.contentFilters }
            ?: return KanalSonuc(kanal, Sayfa(emptyList(), null))
        val tab = ChannelTabInfo.getInfo(yt, sekme)
        fun devam(p: Page?): (() -> Sayfa)? = if (Page.isValid(p)) {
            { val s = ChannelTabInfo.getMoreItems(yt, sekme, p!!); Sayfa(videolar(s.items, kanal), devam(s.nextPage)) }
        } else null
        val v = videolar(tab.relatedItems, kanal)
        return KanalSonuc(kanal.copy(videoSayisi = v.size), Sayfa(v, devam(tab.nextPage)))
    }

    fun liste(url: String, kategori: String = ""): KanalSonuc {
        val info = PlaylistInfo.getInfo(yt, url)
        val kanal = KanalOge(
            url = info.url, ad = info.name,
            avatar = info.thumbnails.maxByOrNull { it.height }?.url ?: "",
            kategori = kategori, listeMi = true,
            videoSayisi = info.streamCount.toInt().coerceAtLeast(0),
        )
        fun devam(p: Page?): (() -> Sayfa)? = if (Page.isValid(p)) {
            { val s = PlaylistInfo.getMoreItems(yt, url, p!!); Sayfa(videolar(s.items, kanal), devam(s.nextPage)) }
        } else null
        return KanalSonuc(kanal, Sayfa(videolar(info.relatedItems, kanal), devam(info.nextPage)))
    }

    /** Kanal ya da liste, hangisiyse. */
    fun kaynak(k: KanalOge): KanalSonuc = if (k.listeMi) liste(k.url, k.kategori) else kanal(k.url, k.kategori)

    // ---------- Tek video ----------

    fun video(url: String): VideoOge {
        val id = videoId(url) ?: error("Video bağlantısı tanınmadı")
        return try {
            val ex = yt.getStreamExtractor(url)
            ex.fetchPage()
            VideoOge(id = id, baslik = ex.name, kanal = ex.uploaderName ?: "", kanalUrl = ex.uploaderUrl ?: "",
                sureSn = ex.length.toInt())
        } catch (e: Exception) {
            Log.w(TAG, "Video ayrıntısı alınamadı, oEmbed deneniyor", e)
            oembed(id)
        }
    }

    private fun oembed(id: String): VideoOge {
        val adres = "https://www.youtube.com/oembed?format=json&url=" +
            URLEncoder.encode("https://www.youtube.com/watch?v=$id", "UTF-8")
        val o = JSONObject(Indirici.metin(adres))
        return VideoOge(id = id, baslik = o.optString("title", id), kanal = o.optString("author_name"),
            kanalUrl = o.optString("author_url"))
    }

    // ---------- Dönüştürme ----------

    private fun videolar(ogeler: List<InfoItem>, kanal: KanalOge? = null): List<VideoOge> =
        ogeler.filterIsInstance<StreamInfoItem>().mapNotNull { s ->
            val id = videoId(s.url) ?: return@mapNotNull null
            if (s.duration in 1..59 && s.url.contains("/shorts/")) return@mapNotNull null
            VideoOge(
                id = id, baslik = s.name,
                kanal = s.uploaderName ?: kanal?.ad ?: "",
                kanalUrl = s.uploaderUrl ?: kanal?.url ?: "",
                sureSn = s.duration.toInt().coerceAtLeast(0),
                kategori = kanal?.kategori ?: "",
                zaman = zamanTr(s) ?: s.textualUploadDate ?: "",
                izlenme = s.viewCount,
            )
        }

    /** Yükleme zamanı Türkçe: "bugün", "dün", "3 gün önce", "2 hafta önce", "5 ay önce", "4 yıl önce". */
    private fun zamanTr(s: StreamInfoItem): String? {
        val an = runCatching { s.uploadDate?.instant }.getOrNull() ?: return null
        val gun = java.time.Duration.between(an, java.time.Instant.now()).toDays()
        return when {
            gun < 1 -> "bugün"
            gun < 2 -> "dün"
            gun < 7 -> "$gun gün önce"
            gun < 30 -> "${gun / 7} hafta önce"
            gun < 365 -> "${gun / 30} ay önce"
            else -> "${gun / 365} yıl önce"
        }
    }

    /** NewPipe'ın internet erişimi: düz HttpURLConnection. */
    object Indirici : Downloader() {
        private const val TARAYICI =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0"

        override fun execute(request: Request): Response {
            val b = URL(request.url()).openConnection() as HttpURLConnection
            b.requestMethod = request.httpMethod()
            b.connectTimeout = 15000
            b.readTimeout = 20000
            b.instanceFollowRedirects = true
            b.setRequestProperty("User-Agent", TARAYICI)
            request.headers().forEach { (ad, degerler) ->
                b.setRequestProperty(ad, degerler.joinToString(", "))
            }
            request.dataToSend()?.let { veri ->
                b.doOutput = true
                b.outputStream.use { it.write(veri) }
            }
            try {
                val kod = b.responseCode
                if (kod == 429) throw ReCaptchaException("YouTube doğrulama istedi", request.url())
                val akis = if (kod >= 400) b.errorStream else b.inputStream
                val govde = akis?.bufferedReader()?.use { it.readText() } ?: ""
                val basliklar = b.headerFields.filterKeys { it != null }
                return Response(kod, b.responseMessage, basliklar, govde, b.url.toString())
            } finally {
                b.disconnect()
            }
        }

        fun metin(adres: String): String {
            val b = URL(adres).openConnection() as HttpURLConnection
            b.connectTimeout = 10000; b.readTimeout = 15000
            b.setRequestProperty("User-Agent", TARAYICI)
            try { return b.inputStream.bufferedReader().use { it.readText() } } finally { b.disconnect() }
        }
    }
}
