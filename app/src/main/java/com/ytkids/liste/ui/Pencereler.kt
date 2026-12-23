package com.ytkids.liste.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.ytkids.liste.Oynatma
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.KanalOge
import com.ytkids.liste.veri.Kisi
import com.ytkids.liste.veri.PinKilidi
import com.ytkids.liste.veri.Renk
import com.ytkids.liste.veri.VideoOge
import com.ytkids.liste.veri.YtKaynak

/** Ortadaki koyu pencere kutusu. */
fun Context.pencereKutusu(genislikDp: Int): LinearLayout {
    val o = olcu()
    return LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = Tema.duz(if (aracMi) AracRenk.MENU else Tema.PANEL, 22f, o.d)
        elevation = o.px(16).toFloat()
        setPadding(o.px(24), o.px(22), o.px(24), o.px(22))
        isClickable = true   // arkadaki karartmaya tıklama geçmesin
        layoutParams = flp(o.px(genislikDp), WC, Gravity.CENTER)
    }
}

private fun Context.normalYuzey(koseDp: Float = 12f) =
    if (aracMi) aracYuzeyi(koseDp = koseDp) else Tema.gri(koseDp, olcu().d)
private fun Context.seciliYuzey(koseDp: Float = 12f) =
    if (aracMi) aracYuzeyi(koseDp = koseDp, secili = true) else Tema.gumus(koseDp, olcu().d)
private fun Context.anaYuzey(renk: Renk, koseDp: Float = 12f) =
    if (aracMi) aracYuzeyi(AracRenk.VURGU, koseDp) else Tema.metal(renk, koseDp, olcu().d)
private val Context.ikincilYazi get() = if (aracMi) AracRenk.IKINCIL else Tema.IKINCIL
private val Context.seciliYazi get() = if (aracMi) AracRenk.YAZI else Tema.GUMUS_YAZI

/** Araçta yan yana iki PIN tuşunun merkezleri arasındaki en küçük uzaklık (çift dokunma ayrımı için, bkz. AracArayuz.ciftDokun). */
var aracPinTusAdimiDp = 0
    private set

/**
 * PIN tuş takımı. PIN hiç belirlenmemişse önce yeni PIN iki kez sorulur.
 * Yanlış PIN'de noktalar silinir; 3 yanlıştan sonra 30 saniye bekletir.
 */
fun Context.pinPaneli(amac: String, kapat: () -> Unit, yeniBelirle: Boolean = false, acildi: () -> Unit): View {
    val o = olcu()
    val kilit = Depo.pin
    val kutu = pencereKutusu(if (aracMi) 860 else 380)
    var yeniPin: String? = null
    var asama = if (kilit.belirliMi && !yeniBelirle) 0 else 1       // 0: gir, 1: yeni belirle, 2: tekrar
    val baslik = yazi("", if (aracMi) 30f else 20f, 800, satir = 2).apply { gravity = Gravity.CENTER }
    val aciklama = yazi("", if (aracMi) 21f else 13f, 500, ikincilYazi, satir = 3).apply { gravity = Gravity.CENTER }
    val noktalar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
    val nokta = List(4) { View(this).apply { daire() } }
    val noktaDp = if (aracMi) 26 else 18
    nokta.forEach { noktalar.addView(it, llp(o.px(noktaDp), o.px(noktaDp), sol = o.px(8), sag = o.px(8))) }
    var girilen = ""

    fun yaz() {
        baslik.text = when (asama) { 0 -> amac; 1 -> "Yeni PIN belirle"; else -> "Yeni PIN'i tekrar gir" }
        if (aciklama.tag == null) aciklama.text = when (asama) {
            0 -> "4 haneli ebeveyn PIN'i"; 1 -> "Genel ve video ekleme bu PIN'le açılır"; else -> "Aynı 4 rakamı gir"
        }
        nokta.forEachIndexed { i, v ->
            v.background = when {
                i >= girilen.length -> Tema.duz(if (aciklama.tag != null && girilen.isEmpty()) Color.parseColor("#c2503f")
                    else Color.parseColor("#4a5259"), noktaDp / 2f, o.d)
                aracMi -> Tema.duz(AracRenk.VURGU, noktaDp / 2f, o.d)
                else -> Tema.metal(Renk.TURKUAZ, noktaDp / 2f, o.d, false)
            }
        }
    }

    fun uyari(m: String) { aciklama.tag = 1; aciklama.text = m; aciklama.setTextColor(Color.parseColor("#ffb199")) }

    fun tamam() {
        val p = girilen
        girilen = ""
        aciklama.tag = null; aciklama.setTextColor(ikincilYazi)
        when (asama) {
            0 -> when (val s = kilit.dene(p)) {
                is PinKilidi.Sonuc.Dogru -> { kapat(); acildi(); return }
                is PinKilidi.Sonuc.Yanlis -> uyari("Yanlış PIN, ${s.kalanHak} hak kaldı")
                is PinKilidi.Sonuc.Bekle -> uyari("Çok fazla yanlış deneme. ${s.saniye} saniye bekle")
            }
            1 -> { yeniPin = p; asama = 2 }
            else -> if (p == yeniPin) { kilit.belirle(p); kapat(); acildi(); return }
                    else { asama = 1; yeniPin = null; uyari("İki PIN aynı değil, baştan gir") }
        }
        yaz()
    }

    fun tus(t: String) {
        when (t) {
            "Sil" -> girilen = girilen.dropLast(1)
            "Vazgeç" -> { kapat(); return }
            else -> if (girilen.length < 4) girilen += t
        }
        yaz()
        if (girilen.length == 4) tamam()
    }

    // Araçta pencere geniş, tuşlar büyük; telefonda dar ve üst üste
    val yukseklikDp = resources.displayMetrics.heightPixels / o.d
    val tusDp = if (aracMi) ((yukseklikDp - 130) / 4).toInt().coerceIn(72, 96) else 58
    val araDp = if (aracMi) 12 else 10
    if (aracMi) aracPinTusAdimiDp = tusDp + araDp
    val tuslar = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Vazgeç", "0", "Sil").map { t ->
        TusDugme(this, t, normalYuzey(), when { t.length > 1 -> if (aracMi) 24f else 14f; aracMi -> 38f; else -> 22f }).apply {
            tikla { tus(t) }
        }
    }
    val takim = izgara(tuslar, 3, araDp, araDp).apply {
        for (i in 0 until childCount) (getChildAt(i) as LinearLayout).let { s ->
            for (j in 0 until s.childCount) s.getChildAt(j).layoutParams.height = o.px(tusDp)
        }
    }
    val bilgi = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        addView(baslik, llp(MP, WC))
        addView(aciklama, llp(MP, WC, ust = o.px(if (aracMi) 12 else 6)))
        addView(noktalar, llp(MP, WC, ust = o.px(if (aracMi) 32 else 16), alt = o.px(16)))
    }
    if (aracMi) {
        kutu.orientation = LinearLayout.HORIZONTAL
        kutu.gravity = Gravity.CENTER_VERTICAL
        kutu.addView(bilgi, llp(0, WC, 1f, sag = o.px(24)))
        kutu.addView(takim, llp(o.px(450), WC))
    } else {
        kutu.addView(bilgi, llp(MP, WC))
        kutu.addView(takim, llp(MP, WC))
    }
    yaz()
    return kutu
}

/** Çalma hızı: 3 sütun büyük düğme, seçili olan renkli. */
fun Context.hizPaneli(kapat: () -> Unit): View {
    val o = olcu()
    val kutu = pencereKutusu(if (aracMi) 560 else 400)
    kutu.addView(yazi("Çalma hızı", if (aracMi) 28f else 18f, 800))
    val not = yazi("", if (aracMi) 20f else 13f, 500, ikincilYazi).apply { visibility = View.GONE }
    val dugmeler = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { h ->
        val secili = kotlin.math.abs(Oynatma.hiz - h) < 0.01f
        val destek = Oynatma.hizlar.any { kotlin.math.abs(it - h) < 0.01f }
        Dugme(this, hizYazi(h), if (secili) anaYuzey(Renk.TURUNCU) else normalYuzey(), if (aracMi) 28f else 18f,
            if (secili && aracMi) AracRenk.VURGU_YAZI else Tema.BEYAZ).apply {
            alpha = if (destek) 1f else .4f
            tikla {
                if (destek) { Oynatma.hizAyarla(h); kapat() }
                else { not.text = "Bu videoda ${hizYazi(h)} hız yok"; not.visibility = View.VISIBLE }
            }
        }
    }
    kutu.addView(izgara(dugmeler, 3, 12, 14).apply {
        for (i in 0 until childCount) (getChildAt(i) as LinearLayout).let { s ->
            for (j in 0 until s.childCount) s.getChildAt(j).layoutParams.height = o.px(if (aracMi) 88 else 60)
        }
    }, llp(MP, WC, ust = o.px(18)))
    kutu.addView(not, llp(WC, WC, ust = o.px(16)))
    return kutu
}

fun hizYazi(h: Float): String {
    val s = if (h == h.toInt().toFloat()) h.toInt().toString() else h.toString().trimEnd('0').replace('.', ',')
    return s + "x"
}

/**
 * Genel'den kişiye ekleme penceresi: Ne eklensin? (Bu video / Bütün liste / Kanalın tamamı) ve
 * Kime? (birden fazla kişi). Eklenen video kişinin Seçtiklerim'ine, kanal Kanallar listesine düşer.
 */
fun Context.eklePaneli(video: VideoOge?, kanal: KanalOge?, kapat: () -> Unit, bildir: (String) -> Unit): View {
    val o = olcu()
    val kutu = pencereKutusu(if (aracMi) 720 else 500)
    val secenekler = buildList {
        if (video != null) add("video" to "Bu video")
        if (kanal?.listeMi == true) add("liste" to "Bütün liste")
        val kanalUrl = if (kanal != null && !kanal.listeMi) kanal.url else video?.kanalUrl
        if (!kanalUrl.isNullOrEmpty()) add("kanal" to "Kanalın tamamı")
    }
    var ne = secenekler.firstOrNull()?.first ?: return kutu.also { kapat() }
    val kime = linkedSetOf<Kisi>()
    Oynatma.kisi?.takeIf { !it.genelMi }?.let { kime += it }

    val baslik = video?.baslik ?: kanal?.ad ?: ""
    kutu.addView(yazi("“$baslik”", if (aracMi) 25f else 18f, 800, satir = if (aracMi) 2 else 1).apply { gravity = Gravity.CENTER })
    kutu.addView(yazi("Ne eklensin?", if (aracMi) 20f else 13f, 700, if (aracMi) AracRenk.IKINCIL else Tema.BOLUM_BASLIGI), llp(WC, WC, ust = o.px(10)))
    val neSatiri = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    kutu.addView(neSatiri, llp(MP, o.px(if (aracMi) 68 else 48), ust = o.px(8)))
    kutu.addView(yazi("Kime? Birden fazla kişi seçilebilir", if (aracMi) 20f else 13f, 700, if (aracMi) AracRenk.IKINCIL else Tema.BOLUM_BASLIGI), llp(WC, WC, ust = o.px(16)))
    val kimeSatiri = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    kutu.addView(kimeSatiri, llp(MP, o.px(130), ust = o.px(8)))
    val onay = Dugme(this, "", anaYuzey(Renk.SARI, 14f), if (aracMi) 24f else 16f, if (aracMi) AracRenk.VURGU_YAZI else Tema.SARI_YAZI)
    kutu.addView(onay, llp(MP, o.px(if (aracMi) 76 else 58), ust = o.px(20)))
    var calisiyor = false

    fun kisilerYazi(): String {
        val l = kime.toList()
        if (l.isEmpty()) return ""
        val adlar = l.dropLast(1).map { it.ad } + l.last().yonelme
        return if (adlar.size == 1) adlar[0] else adlar.dropLast(1).joinToString(", ") + " ve " + adlar.last()
    }

    fun yenile() {
        neSatiri.removeAllViews()
        secenekler.forEachIndexed { i, (id, ad) ->
            neSatiri.addView(Dugme(this, ad, if (id == ne) seciliYuzey() else normalYuzey(), if (aracMi) 22f else 13f,
                if (id == ne) seciliYazi else Tema.BEYAZ).apply { tikla { ne = id; yenile() } },
                llp(0, MP, 1f, sol = if (i == 0) 0 else o.px(10)))
        }
        kimeSatiri.removeAllViews()
        Kisi.cocuklar.forEachIndexed { i, k ->
            val secili = k in kime
            val kart = FrameLayout(this).apply {
                background = if (secili && aracMi) seciliYuzey(16f) else if (secili) Tema.metal(k.renk, 16f, o.d) else normalYuzey(16f)
                tikla { if (!kime.remove(k)) kime += k; yenile() }
            }
            val ic = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            ic.addView(rozet(k.ad, k.renk, 54, harf = k.harf), llp(o.px(54), o.px(54)))
            ic.addView(yazi(k.ad, if (aracMi) 23f else 16f, 700, if (secili) Tema.yaziRengi(k.renk) else Tema.BEYAZ), llp(WC, WC, ust = o.px(10)))
            kart.addView(ic, flp(WC, WC, Gravity.CENTER))
            if (secili) kart.addView(yazi("✓", if (aracMi) 24f else 16f, 800, if (aracMi) AracRenk.VURGU else Tema.yaziRengi(k.renk)), flp(WC, WC, Gravity.TOP or Gravity.END, sag = o.px(12), ust = o.px(8)))
            kimeSatiri.addView(kart, llp(0, MP, 1f, sol = if (i == 0) 0 else o.px(14)))
        }
        val kimler = kisilerYazi()
        onay.yazi.text = when {
            calisiyor -> "Ekleniyor…"
            kimler.isEmpty() -> "Önce kişi seç"
            ne == "video" -> "Bu videoyu $kimler ekle"
            ne == "liste" -> "Listeyi $kimler ekle"
            else -> "Kanalı $kimler ekle"
        }
        onay.alpha = if (kimler.isEmpty() || calisiyor) .5f else 1f
    }

    onay.tikla {
        if (kime.isEmpty() || calisiyor) return@tikla
        val kimler = kisilerYazi()
        when (ne) {
            "video" -> { Depo.videoEkle(kime, video!!, genelden = true); kapat(); bildir("$kimler eklendi") }
            else -> {
                calisiyor = true; yenile()
                val url = if (ne == "liste") kanal!!.url else (if (kanal != null && !kanal.listeMi) kanal.url else video!!.kanalUrl)
                YtKaynak.calistir({ if (ne == "liste") YtKaynak.liste(url) else YtKaynak.kanal(url) }) { r ->
                    calisiyor = false
                    r.onSuccess { s ->
                        Depo.kanalEkle(kime, s.kanal, s.sayfa.videolar)
                        kapat(); bildir("${s.kanal.ad} $kimler eklendi")
                    }.onFailure { yenile(); bildir("Eklenemedi, internet bağlantısını kontrol et") }
                }
            }
        }
    }
    yenile()
    return kutu
}

/** Türkçe ekran klavyesi (araç dururken arama için). Harf, tuşa değer değmez yazılır. */
class Klavye(ctx: Context, tus: (String) -> Unit) : LinearLayout(ctx) {
    init {
        val o = ctx.olcu()
        val y = o.px(64)
        val ara = o.px(4)
        orientation = VERTICAL
        fun dugme(ad: String, deger: String, boy: Float = 21f, ana: Boolean = false) =
            TusDugme(ctx, ad, ctx.aracYuzeyi(if (ana) AracRenk.VURGU else AracRenk.YUZEY, 12f), boy,
                if (ana) AracRenk.VURGU_YAZI else AracRenk.YAZI).apply { tikla { tus(deger) } }
        listOf("qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç").forEachIndexed { si, s ->
            val satir = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
            s.forEach { h ->
                satir.addView(dugme(h.uppercase(java.util.Locale.forLanguageTag("tr")), h.toString(), 26f),
                    llp(0, y, 1f, sol = ara, sag = ara))
            }
            if (si == 2) satir.addView(dugme("Sil", "Sil"), llp(0, y, 1.6f, sol = ara, sag = ara))
            addView(satir, llp(MP, WC, ust = o.px(8)))
        }
        val son = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
        son.addView(dugme("Boşluk", " "), llp(0, y, 3f, sol = ara, sag = ara))
        son.addView(dugme("Ara", "Ara", 23f, ana = true), llp(0, y, 1f, sol = ara, sag = ara))
        addView(son, llp(MP, WC, ust = o.px(8)))
    }
}

@Suppress("unused") private fun TextView.bos() = Unit
