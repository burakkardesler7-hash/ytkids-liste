package com.ytkids.liste.veri

import com.ytkids.liste.veri.Oneri.Aday
import com.ytkids.liste.veri.Oneri.Tur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class OneriTest {
    private fun v(id: String, baslik: String = id, kanal: String = "k$id", zaman: String = "") =
        VideoOge(id, baslik, kanal = kanal, zaman = zaman)
    private fun adaylar(tur: Tur, n: Int) = (1..n).map { Aday(v("$tur$it"), tur) }
    private val karisik = adaylar(Tur.BENZER, 30) + adaylar(Tur.KANAL, 30) + adaylar(Tur.KESIF, 30)
    private val bos = Oneri.Ilgi(emptyList())

    private fun sirala(a: List<Aday>, ilgi: Oneri.Ilgi = bos, izlenen: Set<String> = emptySet(),
                       gorulen: Set<String> = emptySet(), sabit: List<VideoOge> = emptyList(), tohum: Long = 1) =
        Oneri.sirala(a, ilgi, izlenen, gorulen, sabit, Random(tohum))

    @Test fun herAcilistaFarkli() {
        val ilk = sirala(karisik, tohum = 1).take(8).map { it.id }
        val ikinci = sirala(karisik, gorulen = ilk.toSet(), tohum = 2).take(8).map { it.id }
        assertTrue(ilk.intersect(ikinci.toSet()).isEmpty())
    }

    @Test fun ilkEkrandaUcTurDeVar() {
        val ilk = sirala(karisik).take(8)
        assertEquals(4, ilk.count { it.id.startsWith("BENZER") })
        assertEquals(3, ilk.count { it.id.startsWith("KANAL") })
        assertEquals(1, ilk.count { it.id.startsWith("KESIF") })
    }

    @Test fun hepsiGorulmusseBileBosKalmaz() {
        assertEquals(30, sirala(adaylar(Tur.KANAL, 30), gorulen = (1..30).map { "KANAL$it" }.toSet()).size)
    }

    @Test fun izlenenCikarGorunenYerindeKalir() {
        val sabit = listOf(v("x"), v("BENZER1"))
        val l = sirala(karisik, izlenen = setOf("BENZER2"), sabit = sabit)
        assertEquals(sabit, l.take(2))
        assertFalse(l.any { it.id == "BENZER2" })
        assertEquals(l.size, l.map { it.id }.toSet().size)
    }

    @Test fun izlenenlereBenzeyenOneCikar() {
        val ilgi = Oneri.Ilgi(listOf(v("a", "Togg T10X uzun yol testi", "Dolubatarya")))
        val benzer = v("b", "Togg ile kış testi", "Dolubatarya")
        val alakasiz = v("c", "Kek tarifi", "Mutfak")
        assertTrue(ilgi.puan(benzer) > ilgi.puan(alakasiz))
        // Rastgelelik var ama çoğu karışımda ilgili olan önde
        val onde = (1L..100).count { sirala(listOf(Aday(alakasiz, Tur.BENZER), Aday(benzer, Tur.BENZER)), ilgi, tohum = it)[0] == benzer }
        assertTrue("$onde", onde > 80)
    }

    @Test fun ayniKanalArtArdaGelmez() {
        val a = (1..10).map { Aday(v("a$it", kanal = "A"), Tur.KANAL) } + (1..10).map { Aday(v("b$it", kanal = "B"), Tur.KANAL) } +
            (1..10).map { Aday(v("c$it", kanal = "C"), Tur.KANAL) } + (1..10).map { Aday(v("d$it", kanal = "D"), Tur.KANAL) }
        sirala(a).take(12).zipWithNext().forEach { (x, y) -> assertNotEquals(x.kanal, y.kanal) }
    }

    @Test fun tohumlarAyriKanaldan() {
        val gecmis = (1..20).map { v("$it", kanal = "K${it % 4}") }
        val t = Oneri.tohumlar(gecmis, 3, Random(1))
        assertEquals(3, t.map { it.kanal }.toSet().size)
        assertEquals(emptyList<VideoOge>(), Oneri.tohumlar(emptyList(), 3, Random(1)))
    }

    @Test fun ilgiSuresiVeKisiler() {
        assertFalse(Oneri.ilgiSayilir(20.0, 600.0))
        assertTrue(Oneri.ilgiSayilir(45.0, 600.0))
        assertTrue(Oneri.ilgiSayilir(30.0, 60.0))
        assertFalse(Kisi.OYKU in Oneri.ILGI_KISILERI)
        assertFalse(Kisi.ZUHAL in Oneri.ILGI_KISILERI)
    }
}
