package com.ytkids.liste.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import com.ytkids.liste.PlayerController

/** Araba ekranında onaylı video listesi. AA, sürüşte listeyi birkaç satırla sınırlayabilir. */
class VideoListScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val videolar = PlayerController.videolar
        val b = ListTemplate.Builder().setTitle("Videolar").setHeaderAction(Action.BACK)
        if (videolar.isEmpty()) {
            b.setLoading(true)
            PlayerController.listeyiYukle(carContext) { invalidate() }
            return b.build()
        }
        val kategoriler = PlayerController.liste.kategoriler.associateBy { it.id }
        val sinir = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6)
        // Çalan videodan başlayarak sınır kadar video göster
        val bas = PlayerController.sira.coerceIn(0, maxOf(0, videolar.size - sinir))
        val liste = ItemList.Builder()
        videolar.forEachIndexed { i, v ->
            if (i < bas || i >= bas + sinir) return@forEachIndexed
            val k = kategoriler[v.kategori]
            val satir = Row.Builder()
                .setTitle((if (i == PlayerController.sira) "▶ " else "") + v.baslik)
                .setOnClickListener {
                    PlayerController.oynat(i)
                    screenManager.pop()
                }
            val alt = listOfNotNull(k?.let { "${it.ikon} ${it.ad}" }, v.kanal.ifBlank { null },
                if (v.sureDk > 0) "${v.sureDk} dk" else null).joinToString(" · ")
            if (alt.isNotEmpty()) satir.addText(alt)
            liste.addItem(satir.build())
        }
        return b.setSingleList(liste.build()).build()
    }
}
