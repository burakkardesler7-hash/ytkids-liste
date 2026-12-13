package com.ytkids.liste.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import com.ytkids.liste.R
import com.ytkids.liste.veri.Kisi
import com.ytkids.liste.veri.Renk
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Tasarım rehberindeki renkler, yazı tipleri ve metal yüzeyler. */
object Tema {
    // Metal geçiş durakları (0, 16, 46, 58, 100 %) ve alt gölge rengi
    private val duraklar = floatArrayOf(0f, .16f, .46f, .58f, 1f)
    private val metal = mapOf(
        Renk.TURKUAZ to (intArrayOf(0xff9ff5e6.toInt(), 0xff3fd3bd.toInt(), 0xff13917f.toInt(), 0xff5fe3cf.toInt(), 0xff0b6e61.toInt()) to 0xff0d6f61.toInt()),
        Renk.TURUNCU to (intArrayOf(0xffffd8ad.toInt(), 0xffffa04a.toInt(), 0xffd9560a.toInt(), 0xffffaa64.toInt(), 0xff9e3d08.toInt()) to 0xffb44a08.toInt()),
        Renk.MAVI to (intArrayOf(0xffc4e4fe.toInt(), 0xff58b0f3.toInt(), 0xff1a63b0.toInt(), 0xff6cbaf6.toInt(), 0xff114a86.toInt()) to 0xff155699.toInt()),
        Renk.SARI to (intArrayOf(0xfffff3b8.toInt(), 0xffffd650.toInt(), 0xffd99a05.toInt(), 0xffffdc6a.toInt(), 0xff9c6c03.toInt()) to 0xffb97f05.toInt()),
    )

    const val BEYAZ = Color.WHITE
    val IKINCIL = Color.parseColor("#a9b4bd")
    val BOLUM_BASLIGI = Color.parseColor("#7ee0d0")
    val KIRMIZI = Color.parseColor("#e54b3c")
    val SARI_YAZI = Color.parseColor("#3a2a00")
    val GUMUS_YAZI = Color.parseColor("#2b3137")
    val PANEL = Color.parseColor("#2f3439")
    val RAY = Color.parseColor("#14171a")

    fun yaziRengi(r: Renk) = if (r == Renk.SARI) SARI_YAZI else BEYAZ
    fun anaRenk(r: Renk) = metal.getValue(r).first[2]

    /** Bir kişiye ya da kanala göre metal renk (kanallar adlarına göre dağıtılır). */
    fun renkFor(ad: String): Renk = Renk.entries[(ad.hashCode() and 0x7fffffff) % Renk.entries.size]
    fun renk(k: Kisi) = k.renk

    // ---------- Yazı tipleri ----------
    private var fontlar: Map<Int, Typeface>? = null
    fun yazi(ctx: Context, kalinlik: Int): Typeface {
        val f = fontlar ?: run {
            val r = ctx.applicationContext.resources
            fun yukle(id: Int) = runCatching { r.getFont(id) }.getOrDefault(Typeface.DEFAULT_BOLD)
            mapOf(500 to yukle(R.font.poppins_medium), 600 to yukle(R.font.poppins_semibold),
                700 to yukle(R.font.poppins_bold), 800 to yukle(R.font.poppins_extrabold)).also { fontlar = it }
        }
        return f[kalinlik] ?: f.getValue(600)
    }

    // ---------- Yüzeyler ----------

    /** Renkli metal kutu: 160 derece beş duraklı geçiş, üstte parlak çizgi, altta kalınlık gölgesi. */
    fun metal(r: Renk, koseDp: Float, d: Float, kalinlik: Boolean = true): Drawable {
        val (renkler, golge) = metal.getValue(r)
        return MetalYuzey(renkler, duraklar, 160f, koseDp * d, golge, if (kalinlik) 4 * d else 0f, d, ustParlak = .55f, altKoyu = .30f)
    }

    /** Seçili olmayan gri metal düğme. */
    fun gri(koseDp: Float, d: Float): Drawable = MetalYuzey(
        intArrayOf(0xff6b7781.toInt(), 0xff434c54.toInt(), 0xff2e353b.toInt()), floatArrayOf(0f, .45f, 1f),
        180f, koseDp * d, 0xff111417.toInt(), 3 * d, d, ustParlak = .35f, altKoyu = 0f)

    /** Seçili gümüş düğme / kart. */
    fun gumus(koseDp: Float, d: Float): Drawable = MetalYuzey(
        intArrayOf(0xffffffff.toInt(), 0xfff1f4f6.toInt(), 0xffd7dee3.toInt(), 0xffeef2f4.toInt()), floatArrayOf(0f, .38f, .62f, 1f),
        180f, koseDp * d, 0xffaeb9c0.toInt(), 3 * d, d, ustParlak = 0f, altKoyu = 0f)

    /** Koyu düz panel (pencere, hap düğme). */
    fun duz(renk: Int, koseDp: Float, d: Float): Drawable = DuzYuzey(renk, koseDp * d)

    /** Araç zemini: koyu füme, ince çapraz çizgili. */
    fun aracZemini(d: Float): Drawable = AracZemini(d)

    /** Telefon zemini: açık renk, ince fiber çizgili. */
    fun telefonZemini(d: Float): Drawable = TelefonZemini(d)
}

class MetalYuzey(
    private val renkler: IntArray, private val duraklar: FloatArray, private val aci: Float,
    private val kose: Float, private val golge: Int, private val kalinlik: Float, private val d: Float,
    private val ustParlak: Float, private val altKoyu: Float,
) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    var basili = false
        set(v) { field = v; invalidateSelf() }

    override fun draw(c: Canvas) {
        val b = bounds
        val inis = if (basili) kalinlik * .6f else 0f
        r.set(b.left.toFloat(), b.top + inis, b.right.toFloat(), b.bottom - kalinlik + inis)
        if (r.height() <= 0) return
        // dış yumuşak gölge
        if (kalinlik > 0) {
            p.shader = null; p.color = Color.argb(70, 0, 0, 0)
            c.drawRoundRect(r.left + d, r.top + 6 * d, r.right - d, r.bottom + kalinlik + 4 * d, kose, kose, p)
            // kalınlık
            p.color = golge
            c.drawRoundRect(r.left, r.top + kalinlik, r.right, r.bottom + kalinlik - inis, kose, kose, p)
        }
        // gövde
        val rad = Math.toRadians(aci.toDouble() - 90)
        val cx = r.centerX(); val cy = r.centerY()
        val uz = max(r.width(), r.height()) / 2f
        val dx = (cos(rad) * uz).toFloat(); val dy = (sin(rad) * uz).toFloat()
        p.shader = LinearGradient(cx - dx, cy - dy, cx + dx, cy + dy, renkler, duraklar, Shader.TileMode.CLAMP)
        c.drawRoundRect(r, kose, kose, p)
        p.shader = null
        c.save()
        c.clipPath(Path().apply { addRoundRect(r, kose, kose, Path.Direction.CW) })
        if (ustParlak > 0) {
            p.color = Color.argb((255 * ustParlak).toInt(), 255, 255, 255)
            c.drawRect(r.left + kose * .6f, r.top, r.right - kose * .6f, r.top + 2 * d, p)
        }
        if (altKoyu > 0) {
            p.shader = LinearGradient(0f, r.bottom - 6 * d, 0f, r.bottom, 0, Color.argb((255 * altKoyu).toInt(), 0, 0, 0), Shader.TileMode.CLAMP)
            c.drawRect(r.left, r.bottom - 6 * d, r.right, r.bottom, p)
            p.shader = null
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun isStateful() = true
    override fun onStateChange(state: IntArray): Boolean {
        val b = state.contains(android.R.attr.state_pressed)
        if (b != basili) { basili = b; return true }
        return false
    }
}

class DuzYuzey(private val renk: Int, private val kose: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = renk }
    private val r = RectF()
    override fun draw(c: Canvas) { r.set(bounds); c.drawRoundRect(r, kose, kose, p) }
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { p.colorFilter = cf }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private class AracZemini(private val d: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val doku: BitmapShader

    init {
        // 135 derece tekrarlı çizgi: 0-1 beyaz %5,5, 1-2 boş, 2-3 siyah %22, 3-4 boş (dp)
        val n = max(4, (4 * d).toInt())
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        for (x in 0 until n) for (y in 0 until n) {
            val k = ((x + y) % n) * 4 / n
            bmp.setPixel(x, y, when (k) { 0 -> Color.argb(14, 255, 255, 255); 2 -> Color.argb(56, 0, 0, 0); else -> 0 })
        }
        doku = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun draw(c: Canvas) {
        val b = bounds
        p.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
            intArrayOf(0xff3b4148.toInt(), 0xff2d3238.toInt(), 0xff24292e.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(b, p)
        p.shader = RadialGradient(b.exactCenterX(), b.top.toFloat(), max(1f, b.width() * .6f),
            Color.argb(18, 255, 255, 255), 0, Shader.TileMode.CLAMP)
        c.drawRect(b, p)
        p.shader = doku
        c.drawRect(b, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}

private class TelefonZemini(private val d: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val doku: BitmapShader

    init {
        val n = max(3, (3 * d).toInt())
        val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
        for (x in 0 until n) for (y in 0 until n) {
            bmp.setPixel(x, y, if ((x - y + n) % n == 0) Color.argb(10, 0, 0, 0) else 0)
        }
        doku = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun draw(c: Canvas) {
        val b = bounds
        p.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
            0xfff4f6f8.toInt(), 0xffe3e8ec.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(b, p)
        p.shader = doku
        c.drawRect(b, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
}

@Suppress("unused")
private fun Rect.toF() = RectF(this)
