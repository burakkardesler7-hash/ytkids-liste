package com.ytkids.liste.car

import android.app.Presentation
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ytkids.liste.PlayerController
import com.ytkids.liste.YouTubePlayer

/**
 * AA'nın verdiği yüzeye (Surface) bir sanal ekran bağlar ve o ekranda
 * YouTube oynatıcısını taşıyan bir Presentation gösterir.
 */
class CarSurfaceRenderer(private val carContext: CarContext) : SurfaceCallback, DefaultLifecycleObserver {

    private var sanalEkran: VirtualDisplay? = null
    private var sunum: Presentation? = null
    private var oynatici: YouTubePlayer? = null
    private var kap: FrameLayout? = null
    private var gorunurAlan: Rect? = null

    override fun onCreate(owner: LifecycleOwner) {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        birak()
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        val yuzey = container.surface ?: return
        if (container.width <= 0 || container.height <= 0) return
        birak()
        try {
            val dm = carContext.getSystemService(DisplayManager::class.java)
            val ekran = dm.createVirtualDisplay(
                "ytkids-araba", container.width, container.height, container.dpi, yuzey, 0
            )
            sanalEkran = ekran
            val s = Presentation(carContext, ekran.display)
            val p = YouTubePlayer(s.context, PlayerController.olaylar)
            val f = FrameLayout(s.context)
            f.setBackgroundColor(android.graphics.Color.BLACK)
            f.addView(p.webView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            s.setContentView(f)
            s.show()
            sunum = s
            oynatici = p
            kap = f
            gorunurAlan?.let { alaniUygula(it) }
            PlayerController.arabaBaglandi(p)
        } catch (e: Exception) {
            Log.e(TAG, "Araba ekranı açılamadı", e)
            birak()
        }
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        gorunurAlan = Rect(visibleArea)
        alaniUygula(visibleArea)
    }

    override fun onStableAreaChanged(stableArea: Rect) {}

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        birak()
    }

    // Ekrana dokunma: oynat / duraklat
    override fun onClick(x: Float, y: Float) {
        PlayerController.oynatDuraklat()
    }

    /** Videoyu, AA düğmelerinin kapatmadığı alana sığdır. */
    private fun alaniUygula(alan: Rect) {
        val f = kap ?: return
        val w = sanalEkran?.display?.let { d ->
            val m = android.util.DisplayMetrics(); @Suppress("DEPRECATION") d.getRealMetrics(m); m
        } ?: return
        if (alan.isEmpty) return
        f.setPadding(alan.left, alan.top, maxOf(0, w.widthPixels - alan.right), maxOf(0, w.heightPixels - alan.bottom))
    }

    private fun birak() {
        oynatici?.let {
            PlayerController.arabaAyrildi(it)
            it.yokEt()
        }
        oynatici = null
        kap = null
        runCatching { sunum?.dismiss() }
        sunum = null
        sanalEkran?.release()
        sanalEkran = null
    }

    companion object { private const val TAG = "CarSurfaceRenderer" }
}
