package com.ytkids.liste.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Küçük resim yükleyici: bellekte önbellek, aynı görünüme gelen eski isteği yok sayar. */
object Gorsel {
    private val onbellek = object : LruCache<String, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val arka = Executors.newFixedThreadPool(4)
    private val ana = Handler(Looper.getMainLooper())
    // Küçük resimler için RGB_565 yeterli: bellek yarıya iner, çöp toplayıcı daha az durdurur
    private fun secenek() = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }

    fun yukle(iv: ImageView, url: String?) {
        iv.tag = url
        if (url.isNullOrEmpty()) { iv.setImageDrawable(null); return }
        onbellek.get(url)?.let { iv.setImageBitmap(it); return }
        iv.setImageDrawable(null)
        arka.execute {
            val bmp = runCatching {
                val b = URL(url).openConnection() as HttpURLConnection
                b.connectTimeout = 8000; b.readTimeout = 10000
                try { b.inputStream.use { BitmapFactory.decodeStream(it, null, secenek()) } } finally { b.disconnect() }
            }.getOrNull() ?: return@execute
            onbellek.put(url, bmp)
            ana.post { if (iv.tag == url) iv.setImageBitmap(bmp) }
        }
    }
}
