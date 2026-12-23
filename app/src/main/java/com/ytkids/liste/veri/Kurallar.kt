package com.ytkids.liste.veri

import java.security.MessageDigest
import java.security.SecureRandom

/** Anahtar-değer saklama (telefonda SharedPreferences, testte bellek). */
interface Saklama {
    fun oku(anahtar: String): String?
    fun yaz(anahtar: String, deger: String?)
}

/**
 * Ebeveyn kilidi: 4 haneli PIN. PIN'in kendisi değil, tuzlu SHA-256 özeti saklanır.
 * 3 yanlış denemeden sonra 30 saniye bekletir.
 */
class PinKilidi(private val saklama: Saklama, private val saat: () -> Long = System::currentTimeMillis) {

    sealed class Sonuc {
        data object Dogru : Sonuc()
        data class Yanlis(val kalanHak: Int) : Sonuc()
        data class Bekle(val saniye: Int) : Sonuc()
    }

    val belirliMi get() = saklama.oku(OZET) != null

    fun gecerliMi(pin: String) = pin.length == 4 && pin.all { it.isDigit() }

    fun belirle(pin: String): Boolean {
        if (!gecerliMi(pin)) return false
        val tuz = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        saklama.yaz(TUZ, tuz)
        saklama.yaz(OZET, ozet(tuz, pin))
        saklama.yaz(YANLIS, "0")
        saklama.yaz(KILIT, null)
        return true
    }

    /** Kalan bekleme süresi (saniye), yoksa 0. */
    fun beklemeSaniye(): Int {
        val bitis = saklama.oku(KILIT)?.toLongOrNull() ?: return 0
        val kalan = bitis - saat()
        return if (kalan > 0) ((kalan + 999) / 1000).toInt() else 0
    }

    fun dene(pin: String): Sonuc {
        beklemeSaniye().let { if (it > 0) return Sonuc.Bekle(it) }
        // Eksik girilen PIN hak düşürmez
        if (!gecerliMi(pin)) return Sonuc.Yanlis(HAK - (saklama.oku(YANLIS)?.toIntOrNull() ?: 0))
        val tuz = saklama.oku(TUZ) ?: return Sonuc.Yanlis(HAK)
        if (ozet(tuz, pin) == saklama.oku(OZET)) {
            saklama.yaz(YANLIS, "0")
            saklama.yaz(KILIT, null)
            return Sonuc.Dogru
        }
        val yanlis = (saklama.oku(YANLIS)?.toIntOrNull() ?: 0) + 1
        return if (yanlis >= HAK) {
            saklama.yaz(YANLIS, "0")
            saklama.yaz(KILIT, (saat() + BEKLEME_MS).toString())
            Sonuc.Bekle((BEKLEME_MS / 1000).toInt())
        } else {
            saklama.yaz(YANLIS, yanlis.toString())
            Sonuc.Yanlis(HAK - yanlis)
        }
    }

    private fun ozet(tuz: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((tuz + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val HAK = 3
        const val BEKLEME_MS = 30_000L
        private const val TUZ = "pin_tuz"
        private const val OZET = "pin_ozet"
        private const val YANLIS = "pin_yanlis"
        private const val KILIT = "pin_kilit"
    }
}

/** Kaldığı yerden devam kuralları. */
object Devam {
    /** Sonuna bu kadar saniye kala kapatılan video "bitti" sayılır. */
    const val SON_PAY_SN = 30.0

    sealed class Karar {
        data class Basla(val saniye: Double) : Karar()
        data object Sonraki : Karar()
    }

    fun karar(kayitliSn: Double?, sureSn: Double?): Karar {
        val k = kayitliSn ?: return Karar.Basla(0.0)
        if (k < 5) return Karar.Basla(0.0)
        if (sureSn != null && sureSn > 0 && k >= sureSn - SON_PAY_SN) return Karar.Sonraki
        return Karar.Basla(maxOf(0.0, k - 2))   // 2 saniye geriden, cümle kesilmesin
    }

    /** Kartın altındaki ince çizgi için 0..1, gösterilmeyecekse null. */
    fun oran(kayitliSn: Double?, sureSn: Double?): Float? {
        if (kayitliSn == null || sureSn == null || sureSn <= 0 || kayitliSn < 5) return null
        return (kayitliSn / sureSn).coerceIn(0.0, 1.0).toFloat()
    }
}

/** Bölüm (kategori) ve karışık oynatma için sıra kurma. */
object Sira {
    fun kur(videolar: List<VideoOge>, kategori: String?, karisik: Boolean, tohum: Long = System.nanoTime()): List<VideoOge> {
        val secili = if (kategori.isNullOrEmpty()) videolar else videolar.filter { it.kategori == kategori }
        return if (karisik) secili.shuffled(java.util.Random(tohum)) else secili
    }
}

/** Sesli aramada kullanılacak söz: son sonuç boş gelirse konuşurken duyulan son ara sonuç; ikisi de yoksa null. */
fun duyulanMetin(sonSonuc: String?, sonAra: String?): String? =
    sonSonuc?.trim()?.takeIf { it.isNotEmpty() } ?: sonAra?.trim()?.takeIf { it.isNotEmpty() }
