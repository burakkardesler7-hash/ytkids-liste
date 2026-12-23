# Yol Videoları

Android Auto ekranında çocuklar için video uygulaması. Açılışta Burak, Öykü, Zuhal ve Genel bölümleri vardır.
Kişi bölümleri yalnız o kişiye eklenmiş kanal ve videoları gösterir; Genel bütün YouTube'dur ve PIN ister.

## Kurulum
1. APK: `https://github.com/burakkardesler7-hash/ytkids-liste/releases/download/son-surum/YolVideolari.apk`
   (geliştirme sırasında deneme sürümü: `.../releases/download/deneme/YolVideolari.apk`).
2. Shizuku'yu açıp başlat, UnknownAuto ile APK'yı kur (Android Auto uygulamayı ancak böyle listeler).
3. Android Auto › Geliştirici ayarları › Bilinmeyen kaynaklar açık olmalı.
4. Uygulamayı telefonda aç: ilk açılışta 4 haneli ebeveyn PIN'i belirlenir. Sağ üstteki dişli **Kurulum durumu** ekranıdır;
   kırmızı satır varsa altındaki düğmeyle düzeltilir. Oradaki **Araç ekranını telefonda dene** arabaya gitmeden araç ekranını gösterir.

Güncellemelerin eskisinin üstüne kurulabilmesi için depo ayarlarında iki GitHub sırrı olmalı:
`YTK_KEYSTORE_B64` ve `YTK_KEYSTORE_PASS` (Settings › Secrets and variables › Actions).

## Kullanım
- **Video ekle** (telefonda, PIN'li): YouTube video, kanal ya da oynatma listesi linki yapıştırılır ya da YouTube'da
  Paylaş › Yol Videoları seçilir. Kime eklensin (birden fazla kişi) ve kategori seçilir. Kanal eklenirse yeni videoları kendiliğinden gelir.
- **Genel · Tümü** ilgi alanına göre dolar: her girişte farklı videolar gelir, Burak'ta ve Genel'de izlenenlere benzeyenler
  çoğunluktadır, Burak'ın kanallarının yenileri araya karışır. Öykü ve Zuhal'in izledikleri buna katılmaz, bu öneriler de onların
  bölümlerine girmez. İnternet yokken kayıtlı öneriler listelenir (oynatmak için internet gerekir).
- **Genel'den ekleme** (arabada): Genel'de her videoda ve kanalda **Ekle** düğmesi vardır.
- Listede bir videoya uzun basınca **Sil** ve **Kategoriyi değiştir** çıkar (PIN ister).
- Video yarıda kalırsa kaldığı saniyeden sürer; son 30 saniyede kapatıldıysa sıradakinden başlar.
- **Bölümler** sayfasında kategoriler, **Seçtiklerim** ve **Karışık oynat** vardır.
- **Tam ekran**: oynatıcıdaki düğmeyle ya da videoya dokunarak. Düğmeler dokununca çıkar, 3 saniye sonra gizlenir.
- Çalma hızı 0,5x-2x; kaliteyi YouTube kendisi seçer.
- Arama kişi bölümünde yalnız o kişinin videolarında, Genel'de bütün YouTube'da yapılır. Araç giderken yalnız sesli arama vardır.
- PIN unutulursa: Ayarlar › Uygulamalar › Yol Videoları › Depolama › Verileri temizle (eklenenler de silinir, önce Video ekle'deki
  **Listeyi dışa aktar** ile yedek alın).

## videolar.json
GitHub'daki liste her açılışta okunur. Yalnız `onay: true` videolar görünür. `"kisiler": ["burak","oyku","zuhal"]` alanı
videonun kimde görüneceğini belirler; alan yoksa video Öykü'nündür.

## Geliştirme
Kotlin, Android Views, Car App Library (NAVIGATION kategorisi; arayüz sanal ekranla Android Auto yüzeyine çizilir).
YouTube verisi anahtarsız NewPipe Extractor ile alınır (GPL-3.0). Yazı tipleri OFL lisanslıdır: telefonda Poppins (`OFL-Poppins.txt`),
arabada Barlow Semi Condensed (`OFL-Barlow.txt`). `ic_a_*` simgeleri Material Symbols'dandır (Apache 2.0).
CI: her gönderimde birim testleri, YouTube canlı denemesi, APK derlemesi ve emülatör ekran görüntüleri (deneme sürümüne eklenir).
