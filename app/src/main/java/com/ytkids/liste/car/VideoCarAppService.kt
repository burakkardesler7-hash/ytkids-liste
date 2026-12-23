package com.ytkids.liste.car

import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.CarInfo
import androidx.car.app.hardware.info.Speed
import androidx.car.app.validation.HostValidator
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ytkids.liste.veri.Depo
import kotlin.math.abs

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

    /**
     * Araç gidiyor mu? Hız ancak telefonda "araç hızı" izni verilmişse okunur; izin sonradan verilirse
     * uygulama araçta yeniden öne gelince başlar. Okunamazsa null kalır (bkz. AracArayuz.gidiyor).
     */
    private fun hiziDinle(cizici: CarSurfaceRenderer) {
        val dinleyici = OnCarDataAvailableListener<Speed> { hiz ->
            val v = hiz.displaySpeedMetersPerSecond.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value
                ?: hiz.rawSpeedMetersPerSecond.takeIf { it.status == CarValue.STATUS_SUCCESS }?.value
            cizici.gidiyor = v?.let { abs(it) > 1.5f }
        }
        var bilgi: CarInfo? = null
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (bilgi != null || carContext.checkSelfPermission(HIZ_IZNI) != PackageManager.PERMISSION_GRANTED) return
                try {
                    val b = carContext.getCarService(CarHardwareManager::class.java).carInfo
                    b.addSpeedListener(ContextCompat.getMainExecutor(carContext), dinleyici)
                    bilgi = b
                } catch (e: Exception) {
                    Log.w("VideoSession", "Araç hızı okunamıyor", e)
                }
            }
            override fun onDestroy(owner: LifecycleOwner) { bilgi?.let { b -> runCatching { b.removeSpeedListener(dinleyici) } } }
        })
    }
}

/** Google Play Hizmetleri'nin izni; bildirmek yetmez, kullanıcıdan istenmelidir. */
const val HIZ_IZNI = "com.google.android.gms.permission.CAR_SPEED"
