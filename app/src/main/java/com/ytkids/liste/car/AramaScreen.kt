package com.ytkids.liste.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.ytkids.liste.veri.Kisi

/**
 * Android Auto'nun kendi arama ekranı. Araç hızını okuyamadığımızda kullanılır: klavyeyi araç
 * dururken Android Auto açar, giderken kapalı tutar.
 */
class AramaScreen(
    carContext: CarContext,
    private val kisi: Kisi,
    private val ara: (String) -> Unit,
    kapandi: () -> Unit,
) : Screen(carContext) {

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = kapandi()
        })
    }

    override fun onGetTemplate(): Template =
        SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchSubmitted(searchText: String) {
                if (searchText.isBlank()) return
                ara(searchText)
                finish()
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint(if (kisi.genelMi) "YouTube'da ara" else "${kisi.iyelik} videolarında ara")
            .setShowKeyboardByDefault(true)
            .build()
}
