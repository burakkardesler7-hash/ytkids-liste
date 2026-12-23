package com.ytkids.liste.car

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import com.ytkids.liste.Oynatma
import com.ytkids.liste.YouTubePlayer
import com.ytkids.liste.ui.MP
import com.ytkids.liste.ui.flp
import com.ytkids.liste.veri.Depo
import com.ytkids.liste.veri.Kisi

/**
 * Araç ekranını telefonda yatay olarak dener (arabaya gitmeden). Araçtaki ile aynı AracArayuz
 * kullanılır; yoğunluk, ekran 1216 dp genişliğinde görünecek şekilde ayarlanır.
 * Deneme için: am start ... --es kisi oyku --es sekme KANALLAR
 */
class AracOnizleme : Activity() {
    private var oynatici: YouTubePlayer? = null
    private var arayuz: AracArayuz? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Depo.baslat(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val dm = resources.displayMetrics
        val genis = maxOf(dm.widthPixels, dm.heightPixels)
        val dar = minOf(dm.widthPixels, dm.heightPixels)
        val ayar = Configuration(resources.configuration).apply {
            densityDpi = minOf(genis * 160 / 1216, dar * 160 / 540).coerceAtLeast(80)
        }
        val ctx = createConfigurationContext(ayar)
        // Telefonda CarContext yok; sesli arama yalnız arabada çalışır.
        val a = AracArayuz(ctx, null)
        a.gidiyor = intent.getStringExtra("gidiyor") != "hayir"   // telefonda hız yok: varsayılan gidiyor
        val p = YouTubePlayer(ctx, Oynatma.olaylar)
        a.webKap.addView(p.webView, flp(MP, MP))
        setContentView(a, ViewGroup.LayoutParams(MP, MP))
        oynatici = p
        arayuz = a
        Oynatma.arabaBaglandi(p)
        Kisi.bul(intent.getStringExtra("kisi"))?.let { k ->
            a.postDelayed({ a.deneme(k, intent.getStringExtra("sekme"), intent.getStringExtra("ekran")) }, 300)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (arayuz?.geri() != true) @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() {
        oynatici?.let { Oynatma.arabaAyrildi(it); it.yokEt() }
        super.onDestroy()
    }
}
