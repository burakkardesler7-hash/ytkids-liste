#!/bin/bash
# Emülatörde uygulamayı kurar ve araç ekranının farklı hallerinin ekran görüntüsünü alır.
set -x
mkdir -p ekran
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell pm grant com.ytkids.liste android.permission.RECORD_AUDIO || true
adb shell settings put system accelerometer_rotation 0
cek() {  # ad, bekleme, am start ekleri
  ad=$1; bekle=$2; shift 2
  adb shell am force-stop com.ytkids.liste
  adb shell am start -W -n com.ytkids.liste/.car.AracOnizleme "$@"
  sleep "$bekle"
  adb exec-out screencap -p > "ekran/$ad.png"
}
# Telefon ekranı (ilk açılış: Kim izliyor)
adb shell am start -W -n com.ytkids.liste/.MainActivity --ez deneme true
sleep 8
adb exec-out screencap -p > ekran/telefon-1-kim.png
cek arac-1-kim 6 --es ekran kim --es kisi oyku
cek arac-2-ana-sayfa 12 --es kisi oyku
cek arac-2b-bolumler 8 --es kisi oyku --es sekme BOLUMLER
cek arac-2c-kucuk-oynatici 12 --es kisi oyku --es ekran mini
cek arac-3-kanallar 8 --es kisi oyku --es sekme KANALLAR
cek arac-4-kanal-ici 12 --es kisi oyku --es sekme KANAL_ICI
cek arac-4b-sectiklerim 8 --es kisi oyku --es sekme SECTIKLERIM
cek arac-5-oynatici 20 --es kisi oyku --es ekran oynatici
cek arac-5b-devam-et 10 --es kisi oyku
cek arac-6-calma-hizi 15 --es kisi oyku --es ekran hiz
cek arac-7-genis-ekran 15 --es kisi oyku --es ekran genis
adb shell input tap 100 540; sleep 1; adb exec-out screencap -p > ekran/arac-7b-genis-dokununca.png
cek arac-8-arama 6 --es kisi oyku --es sekme ARA
cek arac-8b-arama-park 6 --es kisi oyku --es sekme ARA --es gidiyor hayir
adb shell input tap 1210 97; sleep 1; adb exec-out screencap -p > ekran/arac-8c-klavye.png
cek arac-9-pin 6 --es kisi oyku --es ekran pin
# Art arda hızlı üç dokunuş: üç nokta da dolmalı
adb shell "input tap 1314 208 & input tap 1600 409 & input tap 1890 610 & wait"; sleep 1; adb exec-out screencap -p > ekran/arac-9b-pin-hizli.png
cek arac-10-genel-ekle 8 --es kisi oyku --es ekran ekle
cek arac-11-genel 25 --es kisi genel
# İkinci girişte farklı videolar gelmeli; internet kapalıyken de liste boş kalmamalı
cek arac-12-genel-ikinci-giris 15 --es kisi genel
adb shell svc wifi disable; adb shell svc data disable; sleep 3
cek arac-13-genel-internetsiz 12 --es kisi genel
adb shell svc wifi enable; adb shell svc data enable
adb logcat -d | grep -E "YtKaynak|AndroidRuntime|YouTubePlayer|Depo|CarSurface" | tail -80 > ekran/logcat.txt
ls -la ekran
