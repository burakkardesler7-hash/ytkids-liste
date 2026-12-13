package com.ytkids.liste.car

import android.content.Intent
import android.util.Log
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.info.Speed
import androidx.car.app.validation.HostValidator
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ytkids.liste.veri.Depo

/**
 * Android Auto giriş noktası. Uygulama kendini navigasyon uygulaması olarak kaydeder;
 * böylece AA ona çizim yüzeyi (harita alanı) verir ve bütün arayüz o yüzeye çizilir.
 */
class VideoCarAppService : CarAppService() {
    // Kişisel, Play dışı kurulan bir uygulama: tüm AA sürümlerine izin ver.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = VideoSession()
}

class VideoSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        Depo.baslat(carContext)
        val sesli = SesliArama(carContext)
        val cizici = CarSurfaceRenderer(carContext, sesli)
        lifecycle.addObserver(cizici)
        hiziDinle(cizici)
        return PlayerScreen(carContext, cizici)
    }

    /** Araç gidiyor mu? Hız okunamazsa güvenli taraf (gidiyor) kalır: klavye kapalı, sesli arama açık. */
    private fun hiziDinle(cizici: CarSurfaceRenderer) {
        try {
            val bilgi = carContext.getCarService(CarHardwareManager::class.java).carInfo
            val yurutucu = ContextCompat.getMainExecutor(carContext)
            val dinleyici = androidx.car.app.hardware.info.CarInfo.OnCarDataAvailableListener<Speed> { hiz ->
                val v = hiz.displaySpeedMetersPerSecond.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value
                    ?: hiz.rawSpeedMetersPerSecond.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value
                if (v != null) cizici.gidiyor = v > 1.5f
            }
            bilgi.addSpeedListener(yurutucu, dinleyici)
            lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) { runCatching { bilgi.removeSpeedListener(dinleyici) } }
            })
        } catch (e: Exception) {
            Log.w("VideoSession", "Araç hızı okunamıyor; arama yalnız sesli olacak", e)
        }
    }
}
