package com.ytkids.liste.car

import android.app.Presentation
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.ScreenManager
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ytkids.liste.Oynatma
import com.ytkids.liste.YouTubePlayer
import com.ytkids.liste.ui.MP
import com.ytkids.liste.ui.flp
import kotlin.math.abs
import com.ytkids.liste.veri.Kisi

/**
 * AA'nın verdiği yüzeye (Surface) bir sanal ekran bağlar ve o ekranda bütün araç arayüzünü
 * (AracArayuz) gösterir. Dokunma ve kaydırma AA'dan buraya gelir ve arayüze iletilir.
 */
class CarSurfaceRenderer(private val carContext: CarContext, private val sesli: SesliArama) :
    SurfaceCallback, DefaultLifecycleObserver {

    private var sanalEkran: VirtualDisplay? = null
    private var sunum: Presentation? = null
    private var oynatici: YouTubePlayer? = null
    var arayuz: AracArayuz? = null
        private set
    /** null: hız okunamıyor. */
    var gidiyor: Boolean? = null
        set(v) { field = v; arayuz?.gidiyor = v }

    // Android Auto'nun arama ekranı açıkken yüzey kapanıp yeniden açılabilir; dönünce aynı yere gelinsin
    private val ana = Handler(Looper.getMainLooper())
    private var aramaKisi: Kisi? = null
    private var aramaSozu: String? = null
    private val aramayiUnut = Runnable { aramaKisi = null; aramaSozu = null }

    private fun aaAramasiniAc(k: Kisi) {
        ana.removeCallbacks(aramayiUnut)
        aramaKisi = k; aramaSozu = null
        carContext.getCarService(ScreenManager::class.java).push(AramaScreen(carContext, k,
            ara = { q ->
                val a = arayuz
                if (a != null) { aramayiUnut.run(); a.aramaAc(k, q) } else aramaSozu = q
            },
            // Genel'in PIN'i sonraki açılışlarda atlanmasın diye kısa süre sonra unutulur
            kapandi = { ana.postDelayed(aramayiUnut, 5000) }))
    }

    override fun onCreate(owner: LifecycleOwner) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        birak()
        sesli.birak()
    }

    private var sonTik = 0L
    private var yuzeyDpi = 160

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val yuzey = container.surface ?: return
        if (container.width <= 0 || container.height <= 0) return
        birak()
        yuzeyDpi = container.dpi
        try {
            // Tasarım 1216×640 dp'lik uygulama alanına göre çizildi: sanal ekranın yoğunluğunu
            // genişlik 1216 dp olacak şekilde seçeriz (yükseklik en az 540 dp kalsın).
            val dpi = minOf(container.width * 160f / 1216f, container.height * 160f / 540f)
                .toInt().coerceIn(80, maxOf(80, container.dpi * 2))
            val dm = carContext.getSystemService(DisplayManager::class.java)
            val ekran = dm.createVirtualDisplay("ytkids-araba", container.width, container.height, dpi, yuzey, 0)
            sanalEkran = ekran
            val s = Presentation(carContext, ekran.display, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
            val a = AracArayuz(s.context, sesli)
            a.gidiyor = gidiyor
            a.aaKlavyesi = ::aaAramasiniAc
            val p = YouTubePlayer(s.context, Oynatma.olaylar)
            a.webKap.addView(p.webView, flp(MP, MP))
            s.setContentView(a)
            s.show()
            sunum = s
            oynatici = p
            arayuz = a
            Oynatma.arabaBaglandi(p)
            aramaKisi?.let { k -> val q = aramaSozu; aramaSozu = null; a.post { a.aramaAc(k, q) } }
            Log.i(TAG, "Araç yüzeyi ${container.width}x${container.height} dpi=${container.dpi} -> $dpi")
        } catch (e: Exception) {
            Log.e(TAG, "Araba ekranı açılamadı", e)
            birak()
        }
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) { Log.i(TAG, "Görünür alan $visibleArea") }
    override fun onStableAreaChanged(stableArea: Rect) { Log.i(TAG, "Sabit alan $stableArea") }

    override fun onSurfaceDestroyed(container: SurfaceContainer) = birak()

    override fun onClick(x: Float, y: Float) { sonTik = SystemClock.uptimeMillis(); arayuz?.dokun(x, y) }

    /**
     * Android Auto çift dokunmayı onClick değil, 2 kat yakınlaştırma olarak bildirir. İki hızlı dokunmanın
     * (ör. PIN'de iki rakam) ikincisi kaybolmasın diye arayüze dokunma olarak iletilir.
     */
    override fun onScale(focusX: Float, focusY: Float, scaleFactor: Float) {
        if (focusX < 0 || focusY < 0 || abs(scaleFactor - 2f) > .01f) return
        val ilkiGeldi = SystemClock.uptimeMillis() - sonTik < CIFT_DOKUNMA_MS
        Log.i(TAG, "Çift dokunma, ilki geldi=$ilkiGeldi")
        arayuz?.ciftDokun(focusX, focusY, ilkiGeldi, CIFT_DOKUNMA_DP * yuzeyDpi / 160f)
    }
    override fun onScroll(distanceX: Float, distanceY: Float) { arayuz?.kaydir(distanceY) }
    override fun onFling(velocityX: Float, velocityY: Float) { arayuz?.firlat(velocityY) }

    private fun birak() {
        oynatici?.let {
            Oynatma.arabaAyrildi(it)
            it.yokEt()
        }
        oynatici = null
        arayuz = null
        runCatching { sunum?.dismiss() }
        sunum = null
        sanalEkran?.release()
        sanalEkran = null
    }

    companion object {
        private const val TAG = "CarSurfaceRenderer"
        // Android'in çift dokunma sınırları (ViewConfiguration): 300 ms ve 100 dp
        private const val CIFT_DOKUNMA_MS = 400L
        private const val CIFT_DOKUNMA_DP = 100
    }
}
