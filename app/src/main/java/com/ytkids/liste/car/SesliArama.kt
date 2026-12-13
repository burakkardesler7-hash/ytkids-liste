package com.ytkids.liste.car

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.car.app.CarContext
import androidx.car.app.media.CarAudioRecord

/**
 * Sesli arama. Önce aracın mikrofonu (CarAudioRecord, Android Auto'nun navigasyon uygulamalarına
 * verdiği yol) denenir; olmazsa telefonun mikrofonu. Tanıma telefondaki Google konuşma tanıma ile yapılır.
 */
class SesliArama(private val car: CarContext) {
    private var tanici: SpeechRecognizer? = null
    @Volatile private var kayitSurer = false

    fun dinle(durum: (String) -> Unit, sonuc: (String?) -> Unit) {
        if (car.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            durum("Mikrofon izni yok. Telefonda Yol Videoları'nı açıp mikrofon iznini ver"); sonuc(null); return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(car)) {
            durum("Bu telefonda konuşma tanıma yok (Google uygulaması gerekli)"); sonuc(null); return
        }
        birak()
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        val aracMikrofonu = runCatching { aracMikrofonunuBagla(intent) }
            .onFailure { Log.w(TAG, "Araç mikrofonu kullanılamadı, telefon mikrofonu denenecek", it) }
            .getOrDefault(false)
        durum(if (aracMikrofonu) "Dinliyorum (araç mikrofonu)…" else "Dinliyorum…")

        val t = SpeechRecognizer.createSpeechRecognizer(car)
        tanici = t
        var bitti = false
        fun bitir(metin: String?) {
            if (bitti) return
            bitti = true
            birak()
            sonuc(metin)
        }
        t.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle) =
                bitir(results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            override fun onError(error: Int) {
                durum(when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Anlaşılamadı, tekrar dene"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sesli arama için internet gerekli"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon izni yok"
                    else -> "Sesli arama çalışmadı (hata $error)"
                })
                bitir(null)
            }
            override fun onEndOfSpeech() { kayitSurer = false }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        t.startListening(intent)
    }

    /** Aracın mikrofonundan gelen sesi bir boruyla tanıyıcıya verir (Android 13+ ve Car API 5+). */
    private fun aracMikrofonunuBagla(intent: Intent): Boolean {
        if (Build.VERSION.SDK_INT < 33 || car.carAppApiLevel < 5) return false
        val kayit = CarAudioRecord.create(car)
        val boru = ParcelFileDescriptor.createPipe()
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, boru[0])
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarAudioRecord.AUDIO_CONTENT_SAMPLING_RATE)
        kayitSurer = true
        Thread {
            val cikis = ParcelFileDescriptor.AutoCloseOutputStream(boru[1])
            val tampon = ByteArray(CarAudioRecord.AUDIO_CONTENT_BUFFER_SIZE)
            val bitis = System.currentTimeMillis() + 8000
            try {
                kayit.startRecording()
                while (kayitSurer && System.currentTimeMillis() < bitis) {
                    val n = kayit.read(tampon, 0, tampon.size)
                    if (n < 0) break
                    if (n > 0) cikis.write(tampon, 0, n)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Araç mikrofonu okunamadı", e)
            } finally {
                runCatching { kayit.stopRecording() }
                runCatching { cikis.close() }
                runCatching { boru[0].close() }
            }
        }.start()
        return true
    }

    fun birak() {
        kayitSurer = false
        tanici?.let { runCatching { it.cancel(); it.destroy() } }
        tanici = null
    }

    companion object { private const val TAG = "SesliArama" }
}
