# Yol Videoları (ytkids-liste)

Uzun yolda çocuğa, `videolar.json` içinde **onay: true** olan YouTube videolarını izletmek için Android uygulaması.
Telefonda çalışır; Android Auto'ya bağlanınca video araba ekranında oynar.

> ⚠️ Ön konsoldaki video sürücünün dikkatini dağıtabilir. Ekran sürücünün görüş alanındaysa sesi dinletip görüntüye bakmayın.

## Nasıl çalışır
- Uygulama Android Auto'ya kendini **navigasyon uygulaması** olarak tanıtır (Car App Library, `NAVIGATION` kategorisi).
  AA navigasyon uygulamalarına harita çizmek için bir yüzey verir; uygulama bu yüzeye sanal ekran (VirtualDisplay) bağlar ve
  YouTube'un resmi gömülü oynatıcısını (IFrame) orada gösterir.
- Araba ekranında 4 düğme var: **Liste**, **Önceki**, **Oynat/Duraklat**, **Sonraki**. Ekrana dokunmak da oynat/duraklat yapar.
  Video bitince sıradakine geçer; gömülemeyen video atlanır.
- Liste her açılışta GitHub'daki `videolar.json`'dan güncellenir; internet yoksa son indirilen ya da APK içindeki kopya kullanılır.
- Sadece `onay: true` ve `gomulebilir: false` olmayan videolar gösterilir.

## APK nereden indirilir
- `main` dalına her gönderimde GitHub Actions APK'yı derler ve **Releases → "son-surum"** altına `YolVideolari.apk` olarak koyar.
- Diğer dallarda: Actions → ilgili çalıştırma → Artifacts → `YolVideolari-apk`.

## Telefona kurulum (Redmi Note 12 / HyperOS, Android 15)
Android 14+ Play dışından kurulan uygulamaların görüntüsünü Android Auto'da göstermiyor. Bunu aşmak için:
1. **Shizuku**'yu kurun (Play Store) ve Kablosuz hata ayıklama ile başlatın. (Telefon her yeniden başladığında tekrar başlatılmalı.)
2. **UnknownAuto**'yu (github.com/GitMag/UnknownAuto) kurun, Shizuku iznini verin.
3. `YolVideolari.apk`'yı **UnknownAuto üzerinden** kurun (uygulama "Play'den kurulmuş" görünür).
4. Android Auto ayarları → sürüm numarasına 10 kez dokunun → Geliştirici ayarları → **Bilinmeyen kaynaklar** açık.
5. Android Auto → Başlatıcıyı özelleştir → **Yol Videoları**'nı listeye ekleyin.

## Sabit imza anahtarı (isteğe bağlı ama önerilir)
Sırlar tanımlı değilse her derleme farklı geçici anahtarla imzalanır ve güncellemede eski sürümü kaldırmak gerekir.
Depo → Settings → Secrets and variables → Actions altına şu iki sırrı ekleyin:
- `YTK_KEYSTORE_B64`: imza dosyasının base64 hali
- `YTK_KEYSTORE_PASS`: parola

## Derleme (yerelde)
Android SDK kurulu bir makinede: `./gradlew assembleRelease`
