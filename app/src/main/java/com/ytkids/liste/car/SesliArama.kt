package com.ytkids.liste.car

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.car.app.CarContext
import androidx.car.app.media.CarAudioRecord
import com.ytkids.liste.veri.duyulanMetin

/**
 * Sesli arama. Önce aracın mikrofonu (CarAudioRecord, Android Auto'nun navigasyon uygulamalarına
 * verdiği yol) denenir; oradan söz çıkmazsa bir kez telefonun mikrofonu. Tanıma telefondaki Google
 * konuşma tanıma ile yapılır.
 *
 * Ses borudan verildiğinde tanıyıcının son sonucu boş gelebilir ve gürültüde sözün bittiği
 * anlaşılmayabilir. Bu yüzden ara sonuçlar izlenir, sözün bittiğine burada karar verilir ve
 * son sonuç boşsa son ara sonuç kullanılır. Bütün işlevler ana iş parçacığında çağrılır.
 */
class SesliArama(private val car: CarContext) {
    private val ana = Handler(Looper.getMainLooper())
    private var oturum: Oturum? = null
    private var odak: AudioFocusRequest? = null

    /** [ara]: konuşurken duyulan sözler. [sonuc]: bitince bir kez; söz yoksa null (nedeni [durum] ile bildirilir). */
    fun dinle(durum: (String) -> Unit, ara: (String) -> Unit, sonuc: (String?) -> Unit) {
        if (car.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            durum("Mikrofon izni yok. Telefonda Yol Videoları'nı açıp mikrofon iznini ver"); sonuc(null); return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(car)) {
            durum("Bu telefonda konuşma tanıma yok (Google uygulaması gerekli)"); sonuc(null); return
        }
        birak()
        odakAl()
        val aracVar = Build.VERSION.SDK_INT >= 33 && runCatching { car.carAppApiLevel >= 5 }.getOrDefault(false)
        basla(aracVar, durum, ara, sonuc)
    }

    private fun basla(aractan: Boolean, durum: (String) -> Unit, ara: (String) -> Unit, sonuc: (String?) -> Unit) {
        val o = Oturum(aractan, ara) { metin, hata ->
            oturum = null
            when {
                metin != null -> { odakBirak(); sonuc(metin) }
                // İnternet yoksa öbür mikrofon da işe yaramaz
                aractan && hata !in INTERNET -> {
                    Log.w(TAG, "Araç mikrofonundan söz çıkmadı (hata $hata), telefon mikrofonu deneniyor")
                    durum("Duyamadım, bir daha söyle (telefon mikrofonu)")
                    basla(false, durum, ara, sonuc)
                }
                else -> { odakBirak(); durum(hataYazisi(hata)); sonuc(null) }
            }
        }
        oturum = o
        o.baslat()
    }

    private fun hataYazisi(hata: Int?) = when (hata) {
        null, SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Anlaşılamadı, tekrar dene"
        in INTERNET -> "Sesli arama için internet gerekli"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon izni yok"
        else -> "Sesli arama çalışmadı (hata $hata)"
    }

    /** Dinlerken çalan videonun sesi mikrofona karışmasın. */
    private fun odakAl() {
        val istek = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).build())
            .setOnAudioFocusChangeListener { }
            .build()
        odak = istek
        runCatching { car.getSystemService(AudioManager::class.java).requestAudioFocus(istek) }
    }

    private fun odakBirak() {
        odak?.let { runCatching { car.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) } }
        odak = null
    }

    fun birak() {
        oturum?.kapat()
        oturum = null
        odakBirak()
    }

    /** Tek dinleme. [bitti] en çok bir kez çağrılır: duyulan söz ya da (null, hata kodu). */
    private inner class Oturum(
        private val aractan: Boolean,
        private val ara: (String) -> Unit,
        private val bitti: (String?, Int?) -> Unit,
    ) : RecognitionListener {
        private var tanici: SpeechRecognizer? = null
        private var mikrofon: AracMikrofonu? = null
        private var sonAra = ""
        private var kapandi = false
        private val sozBitti = Runnable { sustur() }
        private val sureDoldu = Runnable { sustur() }
        private val cevapGelmedi = Runnable { bitir(null, null) }

        fun baslat() {
            try {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                }
                if (aractan) mikrofon = AracMikrofonu(car) { sesGeldi ->
                    ana.post { if (sesGeldi) sustur() else bitir(null, null) }
                }.also { it.bagla(intent) }
                val t = SpeechRecognizer.createSpeechRecognizer(car)
                tanici = t
                t.setRecognitionListener(this)
                t.startListening(intent)
                ana.postDelayed(sozBitti, SOZ_BEKLE_MS)
                ana.postDelayed(sureDoldu, EN_COK_MS)
            } catch (e: Exception) {
                Log.w(TAG, "Dinleme başlatılamadı (araç mikrofonu: $aractan)", e)
                // basla() bitmeden geri çağırma yapılmasın
                ana.post { bitir(null, SpeechRecognizer.ERROR_CLIENT) }
            }
        }

        /** Sesi keser, tanıyıcıdan son sonucu bekler; gelmezse duyulanla yetinir. */
        private fun sustur() {
            if (kapandi) return
            ana.removeCallbacks(sozBitti); ana.removeCallbacks(sureDoldu); ana.removeCallbacks(cevapGelmedi)
            mikrofon?.sustur()
            runCatching { tanici?.stopListening() }
            ana.postDelayed(cevapGelmedi, CEVAP_BEKLE_MS)
        }

        private fun bitir(metin: String?, hata: Int?) {
            if (kapandi) return
            val duyulan = duyulanMetin(metin, sonAra)
            kapat()
            bitti(duyulan, hata)
        }

        fun kapat() {
            kapandi = true
            ana.removeCallbacks(sozBitti); ana.removeCallbacks(sureDoldu); ana.removeCallbacks(cevapGelmedi)
            tanici?.let { t -> runCatching { t.cancel() }; runCatching { t.destroy() } }
            tanici = null
            mikrofon?.kapat()
            mikrofon = null
        }

        private fun ilk(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

        override fun onPartialResults(partialResults: Bundle?) {
            val m = ilk(partialResults)?.trim().orEmpty()
            if (kapandi || m.isEmpty() || m == sonAra) return
            sonAra = m
            ara(m)
            ana.removeCallbacks(sozBitti)
            ana.postDelayed(sozBitti, SESSIZLIK_MS)
        }
        override fun onResults(results: Bundle?) = bitir(ilk(results), null)
        override fun onError(error: Int) = bitir(null, error)
        override fun onEndOfSpeech() { mikrofon?.sustur() }
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    companion object {
        private const val TAG = "SesliArama"
        private const val SOZ_BEKLE_MS = 8000L    // hiç söz duyulmazsa
        private const val SESSIZLIK_MS = 2000L    // son sözden sonra
        private const val EN_COK_MS = 15000L
        private const val CEVAP_BEKLE_MS = 3000L
        private val INTERNET = setOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
    }
}

/**
 * Aracın mikrofonundan gelen sesi bir boruyla tanıyıcıya verir (Android 13+ ve Car API 5+).
 * [kesildi]: ses biz istemeden kesilirse (mikrofon açılamadı ya da kullanıcı kapattı) arka planda çağrılır.
 */
private class AracMikrofonu(car: CarContext, private val kesildi: (sesGeldi: Boolean) -> Unit) {
    private val kayit = CarAudioRecord.create(car)
    private val boru = ParcelFileDescriptor.createPipe()
    @Volatile private var surer = true

    fun bagla(intent: Intent) {
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, boru[0])
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarAudioRecord.AUDIO_CONTENT_SAMPLING_RATE)
        Thread({ aktar() }, "arac-mikrofonu").start()
    }

    private fun aktar() {
        val tampon = ByteArray(CarAudioRecord.AUDIO_CONTENT_BUFFER_SIZE)
        var toplam = 0L
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(boru[1]).use { cikis ->
                kayit.startRecording()
                while (surer) {
                    val n = kayit.read(tampon, 0, tampon.size)
                    if (n < 0) break
                    if (n > 0) { cikis.write(tampon, 0, n); toplam += n }
                }
            }
        } catch (e: Exception) {
            if (surer) Log.w("SesliArama", "Araç mikrofonu okunamadı", e)
        } finally {
            runCatching { kayit.stopRecording() }
        }
        Log.i("SesliArama", "Araç mikrofonundan $toplam bayt")
        if (surer) kesildi(toplam > 0)
    }

    /** Kaydı bitirir; boru kapanınca tanıyıcı sesin bittiğini anlar. */
    fun sustur() {
        if (!surer) return
        surer = false
        // Okuma beklemede takılı kalmasın: aracı da durdur (ana iş parçacığını bekletmeden)
        Thread { runCatching { kayit.stopRecording() } }.start()
    }

    /** Okuma ucu ancak dinleme bitince kapanır: tanıyıcı onu daha sonra, bağlanınca alır. */
    fun kapat() {
        sustur()
        runCatching { boru[0].close() }
    }
}
