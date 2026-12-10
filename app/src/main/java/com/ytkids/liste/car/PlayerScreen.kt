package com.ytkids.liste.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ytkids.liste.PlayerController
import com.ytkids.liste.R

/** Araba ekranındaki ana görünüm: video yüzeyi + 4 büyük düğme. */
class PlayerScreen(carContext: CarContext) : Screen(carContext), PlayerController.Dinleyici {

    private var sonGosterilen: String? = null
    private var sonDurum: Boolean? = null
    private var sonHata: String? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) = PlayerController.dinle(this@PlayerScreen)
            override fun onDestroy(owner: LifecycleOwner) = PlayerController.birak(this@PlayerScreen)
        })
    }

    override fun degisti() {
        val v = PlayerController.simdiki
        if (v != null && v.id != sonGosterilen) {
            sonGosterilen = v.id
            CarToast.makeText(carContext, v.baslik, CarToast.LENGTH_SHORT).show()
        }
        val hata = PlayerController.son_hata
        if (hata != null && hata != sonHata) {
            CarToast.makeText(carContext, hata, CarToast.LENGTH_LONG).show()
        }
        sonHata = hata
        if (sonDurum != PlayerController.oynuyor) {
            sonDurum = PlayerController.oynuyor
            invalidate()
        }
    }

    private fun ikon(res: Int) = CarIcon.Builder(IconCompat.createWithResource(carContext, res)).build()

    override fun onGetTemplate(): Template {
        val seritler = ActionStrip.Builder()
            .addAction(
                Action.Builder().setTitle("Liste")
                    .setOnClickListener { screenManager.push(VideoListScreen(carContext)) }.build()
            )
            .addAction(
                Action.Builder().setIcon(ikon(R.drawable.ic_onceki))
                    .setOnClickListener { PlayerController.onceki() }.build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(ikon(if (PlayerController.oynuyor) R.drawable.ic_duraklat else R.drawable.ic_oynat))
                    .setOnClickListener { PlayerController.oynatDuraklat() }.build()
            )
            .addAction(
                Action.Builder().setIcon(ikon(R.drawable.ic_sonraki))
                    .setOnClickListener { PlayerController.sonraki() }.build()
            )
            .build()
        return NavigationTemplate.Builder().setActionStrip(seritler).build()
    }
}
