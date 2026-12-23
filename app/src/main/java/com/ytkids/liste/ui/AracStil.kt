package com.ytkids.liste.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View

/** Araç ekranının görünümü: bu bağlamla çizilen ortak parçalar sade araç renklerini ve yazı tipini kullanır. */
class AracBaglam(ctx: Context) : ContextWrapper(ctx)

val Context.aracMi get() = this is AracBaglam

/** Araç ekranı renkleri: koyu, düz yüzeyler ve tek vurgu rengi. */
object AracRenk {
    val ZEMIN = Color.parseColor("#15181d")
    val MENU = Color.parseColor("#1b1f25")
    val YUZEY = Color.parseColor("#22272e")
    val SECILI = Color.parseColor("#343b45")
    val YAZI = Color.parseColor("#f1f3f5")
    val IKINCIL = Color.parseColor("#b4bcc6")
    val VURGU = Color.parseColor("#ff9b85")
    val VURGU_YAZI = Color.parseColor("#2b0f08")
    val IZ = Color.parseColor("#59616c")
}

/** Düz araç yüzeyi. Basılıyken belirgin açılır; [cerceve] seçili olanı gösterir. */
class AracYuzey(private val renk: Int, private val kose: Float, private val d: Float, private val cerceve: Int? = null) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private var basili = false

    override fun draw(c: Canvas) {
        r.set(bounds)
        p.style = Paint.Style.FILL
        p.color = renk
        c.drawRoundRect(r, kose, kose, p)
        if (basili) { p.color = Color.argb(70, 255, 255, 255); c.drawRoundRect(r, kose, kose, p) }
        if (cerceve != null) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3 * d
            p.color = cerceve
            r.inset(1.5f * d, 1.5f * d)
            c.drawRoundRect(r, kose - 1.5f * d, kose - 1.5f * d, p)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    override fun isStateful() = true
    override fun onStateChange(state: IntArray): Boolean {
        val b = state.contains(android.R.attr.state_pressed)
        if (b != basili) { basili = b; invalidateSelf(); return true }
        return false
    }
}

/** Araç düğmesi yüzeyi: normal, seçili (çerçeveli) ya da ana (vurgu renkli). */
fun Context.aracYuzeyi(renk: Int = AracRenk.YUZEY, koseDp: Float = 14f, secili: Boolean = false): Drawable {
    val d = resources.displayMetrics.density
    return AracYuzey(if (secili) AracRenk.SECILI else renk, koseDp * d, d, if (secili) AracRenk.VURGU else null)
}

/**
 * PIN ve klavye tuşu: parmak değer değmez yazar, kalkmasını beklemez. Basılı görünüm, araçtan gelen
 * anlık dokunmada da seçilebilsin diye kısa süre kalır. Kaydırılan listelerde kullanılmaz.
 */
@SuppressLint("ViewConstructor")
class TusDugme(ctx: Context, metin: String, yuzey: Drawable, boy: Float, renk: Int = Tema.BEYAZ) : Dugme(ctx, metin, yuzey, boy, renk) {
    private val birak = Runnable { isPressed = false }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { removeCallbacks(birak); isPressed = true; performClick() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> postDelayed(birak, 120)
        }
        return true
    }
}

/** Dokunulan yerde kısa süre görünen halka: dokunmanın alındığı, işi bitmeden önce anlaşılır. */
@SuppressLint("ViewConstructor")
class DokunmaIzi(ctx: Context) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var x0 = 0f
    private var y0 = 0f
    private var acik = false
    private val gizle = Runnable { acik = false; invalidate() }

    fun goster(x: Float, y: Float) {
        x0 = x; y0 = y; acik = true
        invalidate()
        removeCallbacks(gizle)
        postDelayed(gizle, 160)
    }

    override fun onDraw(c: Canvas) {
        if (!acik) return
        p.color = Color.argb(60, 255, 255, 255)
        c.drawCircle(x0, y0, 34 * d, p)
    }
}
