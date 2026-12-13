package com.ytkids.liste.car

import androidx.activity.OnBackPressedCallback
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import com.ytkids.liste.R

/**
 * Android Auto'nun şablonu. Bütün görünüm yüzeye kendimiz çizeriz (AracArayuz); şablondan yalnız
 * zorunlu küçük düğme şeridi (Geri) ve dokunma/kaydırma olaylarını almak için PAN eylemi kullanılır.
 */
class PlayerScreen(carContext: CarContext, private val cizici: CarSurfaceRenderer) : Screen(carContext) {

    init {
        carContext.onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (cizici.arayuz?.geri() != true) carContext.finishCarApp()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val geri = Action.Builder()
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_geri)).build())
            .setOnClickListener { cizici.arayuz?.geri() }
            .build()
        return NavigationTemplate.Builder()
            .setActionStrip(ActionStrip.Builder().addAction(geri).build())
            // PAN olmadan AA, yüzeye kaydırma olaylarını göndermez
            .setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
            .build()
    }
}
