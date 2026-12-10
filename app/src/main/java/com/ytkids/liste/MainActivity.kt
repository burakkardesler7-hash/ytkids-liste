package com.ytkids.liste

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

/** Telefondaki ekran: video listesi, kontroller ve (araba bağlı değilken) oynatıcı. */
class MainActivity : Activity(), PlayerController.Dinleyici {

    private var oynatici: YouTubePlayer? = null
    private lateinit var oynaticiKabi: FrameLayout
    private lateinit var arabaYazisi: TextView
    private lateinit var baslik: TextView
    private lateinit var oynatDugmesi: Button
    private lateinit var adaptor: VideoAdaptor

    private fun dp(x: Int) = (x * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#101418"))
            fitsSystemWindows = true
        }

        oynaticiKabi = object : FrameLayout(this) {
            override fun onMeasure(w: Int, h: Int) {
                val gen = MeasureSpec.getSize(w)
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(gen * 9 / 16, MeasureSpec.EXACTLY))
            }
        }.apply { setBackgroundColor(Color.BLACK) }
        arabaYazisi = TextView(this).apply {
            text = "🚗 Video araba ekranında oynuyor"
            setTextColor(Color.WHITE)
            textSize = 18f
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        oynaticiKabi.addView(arabaYazisi, FrameLayout.LayoutParams(-1, -1))
        kok.addView(oynaticiKabi, LinearLayout.LayoutParams(-1, -2))

        baslik = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(12), dp(8), dp(12), dp(4))
            maxLines = 2
        }
        kok.addView(baslik)

        val dugmeler = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), 0, dp(8), 0)
        }
        fun dugme(yazi: String, is_: () -> Unit) = Button(this).apply {
            text = yazi
            textSize = 18f
            setOnClickListener { is_() }
            dugmeler.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
        }
        dugme("⏮") { PlayerController.onceki() }
        oynatDugmesi = dugme("⏯") { PlayerController.oynatDuraklat() }
        dugme("⏭") { PlayerController.sonraki() }
        dugme("↻") { yenile() }
        kok.addView(dugmeler)

        adaptor = VideoAdaptor()
        val liste = ListView(this).apply {
            adapter = adaptor
            divider = null
            setOnItemClickListener { _, _, i, _ -> PlayerController.oynat(i) }
        }
        kok.addView(liste, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(kok)

        PlayerController.dinle(this)
        if (PlayerController.videolar.isEmpty()) yenile() else degisti()
    }

    private fun yenile() {
        Toast.makeText(this, "Liste güncelleniyor…", Toast.LENGTH_SHORT).show()
        PlayerController.listeyiYukle(this) {
            Toast.makeText(this, "${PlayerController.videolar.size} onaylı video", Toast.LENGTH_SHORT).show()
            if (!PlayerController.arabadaMi) PlayerController.simdiki?.let { oynatici?.yukle(it.id) }
        }
    }

    override fun onStart() {
        super.onStart()
        if (oynatici == null) {
            val p = YouTubePlayer(this, PlayerController.olaylar)
            oynaticiKabi.addView(p.webView, 0, FrameLayout.LayoutParams(-1, -1))
            oynatici = p
            PlayerController.telefonBaglandi(p)
        }
        degisti()
    }

    override fun onStop() {
        super.onStop()
        oynatici?.let {
            PlayerController.telefonAyrildi(it)
            oynaticiKabi.removeView(it.webView)
            it.yokEt()
        }
        oynatici = null
    }

    override fun onDestroy() {
        PlayerController.birak(this)
        super.onDestroy()
    }

    override fun degisti() {
        val araba = PlayerController.arabadaMi
        arabaYazisi.visibility = if (araba) View.VISIBLE else View.GONE
        oynatici?.webView?.visibility = if (araba) View.INVISIBLE else View.VISIBLE
        if (araba) oynatici?.duraklat()
        baslik.text = PlayerController.simdiki?.baslik
            ?: if (PlayerController.videolar.isEmpty()) "Onaylı video yok" else ""
        oynatDugmesi.text = if (PlayerController.oynuyor) "⏸" else "▶"
        adaptor.notifyDataSetChanged()
    }

    private inner class VideoAdaptor : BaseAdapter() {
        override fun getCount() = PlayerController.videolar.size
        override fun getItem(i: Int) = PlayerController.videolar[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, eski: View?, ust: ViewGroup?): View {
            val t = (eski as? TextView) ?: TextView(this@MainActivity).apply {
                setPadding(dp(14), dp(12), dp(14), dp(12))
                textSize = 15f
            }
            val v = getItem(i)
            val k = PlayerController.liste.kategoriler.firstOrNull { it.id == v.kategori }
            val secili = i == PlayerController.sira
            t.text = buildString {
                append(k?.ikon ?: "🎬").append("  ").append(v.baslik)
                val alt = listOfNotNull(v.kanal.ifBlank { null }, if (v.sureDk > 0) "${v.sureDk} dk" else null)
                if (alt.isNotEmpty()) append("\n     ").append(alt.joinToString(" · "))
            }
            t.setTextColor(if (secili) Color.parseColor("#FFD54F") else Color.WHITE)
            t.setBackgroundColor(if (secili) Color.parseColor("#22FFFFFF") else Color.TRANSPARENT)
            return t
        }
    }
}
