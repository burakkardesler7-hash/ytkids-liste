package com.ytkids.liste

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import com.ytkids.liste.car.HIZ_IZNI
import com.ytkids.liste.veri.Depo
import rikka.shizuku.Shizuku

/** Kurulum durumu ekranının denetimleri (plan 1. adım). */
object Kurulum {
    const val SHIZUKU_PAKETI = "moe.shizuku.privileged.api"

    class Satir(val baslik: String, val tamam: Boolean?, val aciklama: String, val dugme: String? = null,
                val ac: ((Context) -> Unit)? = null)

    fun denetle(c: Context): List<Satir> = listOf(shizuku(c), play(c), internet(c), liste(), mikrofon(c), hiz(c), bilinmeyenKaynak())

    /** Kırmızı satır var mı (bilinmeyen kaynak hatırlatması sayılmaz). */
    fun eksikVar(c: Context) = denetle(c).any { it.tamam == false }

    private fun yuklu(c: Context, paket: String) =
        runCatching { c.packageManager.getPackageInfo(paket, 0); true }.getOrDefault(false)

    private fun uygulamayiAc(paket: String): (Context) -> Unit = { c ->
        c.packageManager.getLaunchIntentForPackage(paket)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun shizuku(c: Context): Satir {
        val yuklu = yuklu(c, SHIZUKU_PAKETI)
        val calisiyor = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        return when {
            calisiyor -> Satir("Shizuku çalışıyor", true, "Telefon yeniden başlarsa Shizuku kapanır, o zaman burası kırmızı olur.")
            !yuklu -> Satir("Shizuku yüklü değil", false, "Play Store'dan Shizuku'yu kur.", "Play Store'u aç") { x ->
                x.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$SHIZUKU_PAKETI"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            else -> Satir("Shizuku çalışmıyor", false,
                "Telefon yeniden başlayınca Shizuku kapanır. Shizuku'yu aç, Kablosuz hata ayıklama ile yeniden başlat.",
                "Shizuku'yu aç", uygulamayiAc(SHIZUKU_PAKETI))
        }
    }

    private fun play(c: Context): Satir {
        val kaynak = runCatching {
            if (Build.VERSION.SDK_INT >= 30) c.packageManager.getInstallSourceInfo(c.packageName).installingPackageName
            else @Suppress("DEPRECATION") c.packageManager.getInstallerPackageName(c.packageName)
        }.getOrNull()
        return if (kaynak == "com.android.vending")
            Satir("Play'den kurulmuş görünüyor", true, "UnknownAuto adımı yapılmış. Android Auto uygulamayı listeler.")
        else Satir("Play'den kurulmuş görünmüyor", false,
            "UnknownAuto'yu açıp Yol Videoları'nı Shizuku ile yeniden kur. Yoksa Android Auto uygulamayı göstermez.",
            "UnknownAuto'yu bul") { x ->
            val pm = x.packageManager
            val paket = pm.getInstalledApplications(0).firstOrNull {
                pm.getApplicationLabel(it).toString().contains("UnknownAuto", ignoreCase = true)
            }?.packageName
            if (paket != null) uygulamayiAc(paket)(x)
        }
    }

    private fun internet(c: Context): Satir {
        val cm = c.getSystemService(ConnectivityManager::class.java)
        val yetenek = cm.getNetworkCapabilities(cm.activeNetwork)
        val var_ = yetenek?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        return if (var_) Satir("İnternet var", true, "Videolar internetle oynar.")
        else Satir("İnternet yok", false, "Videolar ve liste için internet gerekir. Mobil veriyi ya da Wi-Fi'yi aç.",
            "Ayarları aç") { x -> x.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun liste(): Satir {
        val z = Depo.listeGuncelleme
        if (z == 0L) return Satir("Video listesi hiç güncellenmedi", false,
            "İnternet varken uygulamayı aç; liste GitHub'dan kendiliğinden gelir. Şimdilik APK içindeki liste kullanılıyor.")
        val fark = (System.currentTimeMillis() - z) / 60000
        val ne = when {
            fark < 1 -> "az önce"
            fark < 60 -> "$fark dakika önce"
            fark < 60 * 24 -> "${fark / 60} saat önce"
            else -> "${fark / 60 / 24} gün önce"
        }
        return Satir("Video listesi güncel", true, "En son $ne güncellendi.")
    }

    private fun mikrofon(c: Context): Satir =
        if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            Satir("Mikrofon izni var", true, "Arabada sesli arama için.")
        else Satir("Mikrofon izni yok", false, "Arabada sesli arama için mikrofon iznini ver.", "İzin ver") { x ->
            (x as? android.app.Activity)?.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 7)
        }

    /** İsteğe bağlı: izin yoksa yazmak için Android Auto'nun kendi arama ekranı açılır. */
    private fun hiz(c: Context): Satir =
        if (c.checkSelfPermission(HIZ_IZNI) == PackageManager.PERMISSION_GRANTED)
            Satir("Araç hızı izni var", true, "Araç dururken arama klavyesi açılır, giderken kapanır.")
        else Satir("Araç hızı izni yok", null, "Aracın durduğunu anlayıp arama klavyesini açmak için.", "İzin ver") { x ->
            (x as? android.app.Activity)?.requestPermissions(arrayOf(HIZ_IZNI), 7)
        }

    private fun bilinmeyenKaynak() = Satir("Android Auto: Bilinmeyen kaynaklar", null,
        "Bu ayar uygulamadan okunamıyor. Android Auto ayarlarında, sürüm numarasına 10 kez dokunup geliştirici modunu aç, " +
            "sonra sağ üstteki menüden Geliştirici ayarları › Bilinmeyen kaynaklar'ı aç.",
        "Android Auto'yu aç") { x -> uygulamayiAc("com.google.android.projection.gearhead")(x) }
}
