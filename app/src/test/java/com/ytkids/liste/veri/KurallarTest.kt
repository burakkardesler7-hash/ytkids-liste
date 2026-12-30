package com.ytkids.liste.veri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KurallarTest {
    private class Bellek : Saklama {
        val m = mutableMapOf<String, String>()
        override fun oku(anahtar: String) = m[anahtar]
        override fun yaz(anahtar: String, deger: String?) { if (deger == null) m.remove(anahtar) else m[anahtar] = deger }
    }

    @Test fun pinBelirleVeDogrula() {
        var simdi = 1_000L
        val k = PinKilidi(Bellek()) { simdi }
        assertFalse(k.belirliMi)
        assertFalse(k.belirle("12a4"))
        assertTrue(k.belirle("1234"))
        assertEquals(PinKilidi.Sonuc.Dogru, k.dene("1234"))
        assertEquals(PinKilidi.Sonuc.Yanlis(2), k.dene("0000"))
        assertEquals(PinKilidi.Sonuc.Yanlis(1), k.dene("0000"))
        assertEquals(PinKilidi.Sonuc.Bekle(30), k.dene("0000"))
        // beklerken doğru PIN de kabul edilmez
        assertTrue(k.dene("1234") is PinKilidi.Sonuc.Bekle)
        simdi += 30_001
        assertEquals(PinKilidi.Sonuc.Dogru, k.dene("1234"))
    }

    @Test fun eksikPinHakDusurmez() {
        val k = PinKilidi(Bellek())
        k.belirle("1234")
        assertEquals(PinKilidi.Sonuc.Yanlis(2), k.dene("0000"))
        assertEquals(PinKilidi.Sonuc.Yanlis(2), k.dene(""))
        assertEquals(PinKilidi.Sonuc.Yanlis(2), k.dene("123"))
        assertEquals(PinKilidi.Sonuc.Yanlis(1), k.dene("0000"))
    }

    @Test fun dakika() {
        assertEquals("", dakikaYazi(0))
        assertEquals("1 dk", dakikaYazi(20))
        assertEquals("17 dk", dakikaYazi(1020))
        assertEquals("1 sa", dakikaYazi(3600))
        assertEquals("1 sa 5 dk", dakikaYazi(3900))
    }

    @Test fun pinDuzMetinSaklanmaz() {
        val b = Bellek()
        PinKilidi(b).belirle("4321")
        assertFalse(b.m.values.any { it.contains("4321") })
    }

    @Test fun kaldigiYerdenDevam() {
        assertEquals(Devam.Karar.Basla(178.0), Devam.karar(180.0, 600.0))
        assertEquals(Devam.Karar.Basla(0.0), Devam.karar(null, 600.0))
        assertEquals(Devam.Karar.Basla(0.0), Devam.karar(3.0, 600.0))
        assertEquals(Devam.Karar.Sonraki, Devam.karar(575.0, 600.0))
        assertEquals(Devam.Karar.Basla(398.0), Devam.karar(400.0, null))
        assertEquals(0.5f, Devam.oran(300.0, 600.0)!!, 0.001f)
    }

    @Test fun kategoriSirasi() {
        val v = listOf(VideoOge("a", "A", kategori = "masal"), VideoOge("b", "B", kategori = "bilim"),
            VideoOge("c", "C", kategori = "masal"))
        assertEquals(listOf("a", "c"), Sira.kur(v, "masal", false).map { it.id })
        assertEquals(3, Sira.kur(v, null, true).size)
    }

    @Test fun ekler() {
        assertEquals("Öykü'nün", Kisi.OYKU.iyelik)
        assertEquals("Zuhal'e", Kisi.ZUHAL.yonelme)
        assertEquals("BK", basHarfler("Bilim Kutusu"))
        assertEquals("12:04", sureYazi(724))
        assertEquals("1:02:05", sureYazi(3725))
    }

    @Test fun sesliAramaSozu() {
        assertEquals("masal", duyulanMetin(" masal ", "masa"))
        assertEquals("uzay belgeseli", duyulanMetin("", "uzay belgeseli"))
        assertEquals("uzay", duyulanMetin(null, "uzay"))
        assertEquals(null, duyulanMetin("", " "))
    }
}
