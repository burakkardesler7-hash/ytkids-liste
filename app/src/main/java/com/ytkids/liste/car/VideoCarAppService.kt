package com.ytkids.liste.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import com.ytkids.liste.PlayerController

/**
 * Android Auto giriş noktası. Uygulama kendini navigasyon uygulaması olarak kaydeder;
 * böylece AA ona çizim yüzeyi (harita alanı) verir ve video o yüzeye çizilir.
 */
class VideoCarAppService : CarAppService() {
    // Kişisel, Play dışı kurulan bir uygulama: tüm AA sürümlerine izin ver.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = VideoSession()
}

class VideoSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        val cizici = CarSurfaceRenderer(carContext)
        lifecycle.addObserver(cizici)
        if (PlayerController.videolar.isEmpty()) PlayerController.listeyiYukle(carContext)
        return PlayerScreen(carContext)
    }
}
