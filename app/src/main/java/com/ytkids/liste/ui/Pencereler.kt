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
        background = Tema.duz(Tema.PANEL, 22f, o.d)
        elevation = o.px(16).toFloat()
        setPadding(o.px(24), o.px(22), o.px(24), o.px(22))
        isClickable = true   // arkadaki karartmaya tıklama geçmesin
        layoutParams = flp(o.px(genislikDp), WC, Gravity.CENTER)
    }
}

/**
 * PIN tuş takımı. PIN hiç belirlenmemişse önce yeni PIN iki kez sorulur.
 * Yanlış PIN'de noktalar silinir; 3 yanlıştan sonra 30 saniye bekletir.
 */
fun Context.pinPaneli(amac: String, kapat: () -> Unit, yeniBelirle: Boolean = false, acildi: () -> Unit): View {
    val o = olcu()
    val kilit = Depo.pin
    val kutu = pencereKutusu(380)
    var yeniPin: String? = null
    var asama = if (kilit.belirliMi && !yeniBelirle) 0 else 1       // 0: gir, 1: yeni belirle, 2: tekrar
    val baslik = yazi("", 20f, 800).apply { gravity = Gravity.CENTER }
    val aciklama = yazi("", 13f, 500, Tema.IKINCIL, satir = 2).apply { gravity = Gravity.CENTER }
    val noktalar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
    val nokta = List(4) { View(this).apply { daire() } }
    nokta.forEach { noktalar.addView(it, llp(o.px(18), o.px(18), sol = o.px(8), sag = o.px(8))) }
    var girilen = ""

    fun yaz() {
        baslik.text = when (asama) { 0 -> amac; 1 -> "Yeni PIN belirle"; else -> "Yeni PIN'i tekrar gir" }
        if (aciklama.tag == null) aciklama.text = when (asama) {
            0 -> "4 haneli ebeveyn PIN'i"; 1 -> "Genel ve video ekleme bu PIN'le açılır"; else -> "Aynı 4 rakamı gir"
        }
        nokta.forEachIndexed { i, v ->
            v.background = if (i < girilen.length) Tema.metal(Renk.TURKUAZ, 9f, o.d, false) else Tema.duz(Color.parseColor("#4a5259"), 9f, o.d)
        }
    }

    fun uyari(m: String) { aciklama.tag = 1; aciklama.text = m; aciklama.setTextColor(Color.parseColor("#ffb199")) }

    fun tamam() {
        val p = girilen
        girilen = ""
        aciklama.tag = null; aciklama.setTextColor(Tema.IKINCIL)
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
        if (girilen.length == 4) noktalar.postDelayed({ tamam() }, 150)
    }

    kutu.addView(baslik)
    kutu.addView(aciklama, llp(MP, WC, ust = o.px(6)))
    kutu.addView(noktalar, llp(MP, WC, ust = o.px(16), alt = o.px(16)))
    val tuslar = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Vazgeç", "0", "Sil").map { t ->
        Dugme(this, t, Tema.gri(12f, o.d), if (t.length == 1) 22f else 14f).apply {
            tikla { tus(t) }
            layoutParams = lp(MP, o.px(56))
        }
    }
    kutu.addView(izgara(tuslar, 3, 10, 10).apply {
        for (i in 0 until childCount) (getChildAt(i) as LinearLayout).let { s ->
            for (j in 0 until s.childCount) s.getChildAt(j).layoutParams.height = o.px(56)
        }
    }, llp(MP, WC))
    yaz()
    return kutu
}

/** Çalma hızı: 3 sütun büyük düğme, seçili olan turuncu. */
fun Context.hizPaneli(kapat: () -> Unit): View {
    val o = olcu()
    val kutu = pencereKutusu(400)
    kutu.addView(yazi("Çalma hızı", 18f, 800))
    val dugmeler = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).map { h ->
        val secili = kotlin.math.abs(Oynatma.hiz - h) < 0.01f
        val destek = Oynatma.hizlar.any { kotlin.math.abs(it - h) < 0.01f }
        Dugme(this, hizYazi(h), if (secili) Tema.metal(Renk.TURUNCU, 12f, o.d) else Tema.gri(12f, o.d), 18f).apply {
            alpha = if (destek) 1f else .4f
            tikla { if (destek) { Oynatma.hizAyarla(h); kapat() } }
        }
    }
    kutu.addView(izgara(dugmeler, 3, 12, 14).apply {
        for (i in 0 until childCount) (getChildAt(i) as LinearLayout).let { s ->
            for (j in 0 until s.childCount) s.getChildAt(j).layoutParams.height = o.px(60)
        }
    }, llp(MP, WC, ust = o.px(18)))
    kutu.addView(yazi("Seçili hız düğmenin üstünde yazar", 13f, 500, Tema.IKINCIL), llp(WC, WC, ust = o.px(18)))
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
    val kutu = pencereKutusu(500)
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
    kutu.addView(yazi("“$baslik”", 18f, 800).apply { gravity = Gravity.CENTER })
    kutu.addView(yazi("Ne eklensin?", 13f, 700, Tema.BOLUM_BASLIGI), llp(WC, WC, ust = o.px(10)))
    val neSatiri = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    kutu.addView(neSatiri, llp(MP, o.px(48), ust = o.px(8)))
    kutu.addView(yazi("Kime? Birden fazla kişi seçilebilir", 13f, 700, Tema.BOLUM_BASLIGI), llp(WC, WC, ust = o.px(16)))
    val kimeSatiri = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    kutu.addView(kimeSatiri, llp(MP, o.px(130), ust = o.px(8)))
    val onay = Dugme(this, "", Tema.metal(Renk.SARI, 14f, o.d), 16f, Tema.SARI_YAZI)
    kutu.addView(onay, llp(MP, o.px(58), ust = o.px(20)))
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
            neSatiri.addView(Dugme(this, ad, if (id == ne) Tema.gumus(12f, o.d) else Tema.gri(12f, o.d), 13f,
                if (id == ne) Tema.GUMUS_YAZI else Tema.BEYAZ).apply { tikla { ne = id; yenile() } },
                llp(0, MP, 1f, sol = if (i == 0) 0 else o.px(10)))
        }
        kimeSatiri.removeAllViews()
        Kisi.cocuklar.forEachIndexed { i, k ->
            val secili = k in kime
            val kart = FrameLayout(this).apply {
                background = if (secili) Tema.metal(k.renk, 16f, o.d) else Tema.gri(16f, o.d)
                tikla { if (!kime.remove(k)) kime += k; yenile() }
            }
            val ic = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            ic.addView(rozet(k.ad, k.renk, 54, harf = k.harf), llp(o.px(54), o.px(54)))
            ic.addView(yazi(k.ad, 16f, 700, if (secili) Tema.yaziRengi(k.renk) else Tema.BEYAZ), llp(WC, WC, ust = o.px(10)))
            kart.addView(ic, flp(WC, WC, Gravity.CENTER))
            if (secili) kart.addView(yazi("✓", 16f, 800, Tema.yaziRengi(k.renk)), flp(WC, WC, Gravity.TOP or Gravity.END, sag = o.px(12), ust = o.px(8)))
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

/** Basit Türkçe ekran klavyesi (araç dururken arama için). */
class Klavye(ctx: Context, tus: (String) -> Unit) : LinearLayout(ctx) {
    init {
        val o = ctx.olcu()
        orientation = VERTICAL
        val satirlar = listOf("ertyuıopğü", "asdfghjklşi", "zcvbnmöç")
        satirlar.forEachIndexed { si, s ->
            val satir = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
            s.forEach { h ->
                satir.addView(Dugme(ctx, h.uppercase(java.util.Locale.forLanguageTag("tr")), Tema.gri(10f, o.d), 17f).apply {
                    tikla { tus(h.toString()) }
                }, llp(o.px(52), o.px(48), sol = o.px(3), sag = o.px(3)))
            }
            if (si == 2) satir.addView(Dugme(ctx, "Sil", Tema.gri(10f, o.d), 14f).apply { tikla { tus("Sil") } },
                llp(o.px(84), o.px(48), sol = o.px(3), sag = o.px(3)))
            addView(satir, llp(MP, WC, ust = o.px(6)))
        }
        val son = LinearLayout(ctx).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
        son.addView(Dugme(ctx, "Boşluk", Tema.gri(10f, o.d), 14f).apply { tikla { tus(" ") } }, llp(o.px(360), o.px(48), sag = o.px(6)))
        son.addView(Dugme(ctx, "Ara", Tema.metal(Renk.TURUNCU, 10f, o.d), 15f).apply { tikla { tus("Ara") } }, llp(o.px(120), o.px(48)))
        addView(son, llp(MP, WC, ust = o.px(6)))
    }
}

@Suppress("unused") private fun TextView.bos() = Unit
