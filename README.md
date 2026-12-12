# iPhone Desk (Android)

Android 11+ tabletlerde iPhone için Bluetooth HID klavye/fare ve deneysel kontrolcü köprüsü.

## Özellikler

- QR kodla AssistiveTouch eşleştirme yönergesi
- Tableti Bluetooth HID klavye, fare ve deneysel oyun kolu olarak kullanma
- Tablet klavyesinden yaygın tuş ve değiştirici aktarımı
- Fare sol tık, tekerlek ve ayarlanabilir hassasiyet
- Sağ tuş sürükleme modu: oyun kamerası veya dikey kaydırma
- Ters Y ekseni ve basılı girdileri bırak düğmesi
- Dokunmatik kontrol yüzeyi (dikey sürükleme dış sayfanın kaydırmasını engeller) ve özel uygulama ikonu
- PS/Xbox kontrolcüsünü tablet Bluetooth/USB girişi üzerinden aktarma denemesi
- AirPlay yansıtma için açıklama ve Apple kılavuzu bağlantısı

## Kullanım

1. Android tablette uygulamayı açıp Bluetooth izinlerini ver.
2. iPhone'da **Ayarlar > Erişilebilirlik > Dokunma > AssistiveTouch > Aygıtlar > Bluetooth Aygıtları** bölümünden **iPhone Desk** cihazını eşleştir.
3. Android uygulamasında iPhone'a bağlan.
4. Önceki sürüm eşleştirildiyse iPhone'daki eski **iPhone Desk** kaydını unut ve yeniden eşleştir.
5. Kullanacağın klavye, fare veya kontrolcü aktarım anahtarını aç.
6. PS kolunu tabletin Bluetooth ayarlarından eşleştir veya USB ile bağla. Uygulama önde açık kalmalı.
7. Oyun iPhone'da açıkken sağ tuş kamerasını, fare hassasiyetini ve Y yönünü uygulamada ayarla.

## Oyun, kontrolcü ve yansıtma sınırları

- Oyunların harici klavye, fare veya kontrolcü girdisini desteklemesi gerekir. Uygulama girdileri ekrana dokunma hareketine dönüştürmez; desteklemeyen oyunlarda çalışmaz.
- Sağ tuş kamera modunda basılı sağ tuşla gönderilen X/Y fare hareketleri oyunda bakışı döndürebilir; oyunun harici fareyi ve bu düğme davranışını desteklemesi gerekir. Kamera modu kapatılırsa sağ tuş sürükleme dikey kaydırma yollar.
- Genel HID gamepad aktarımı deneysel. iPhone veya oyun tanımazsa PS kolunu doğrudan iPhone'a Bluetooth ya da uyumlu kabloyla eşleştir.
- Bu uygulama iPhone ekranını tablete yansıtmaz; tablet AirPlay alıcısı değildir. Apple'ın iPhone ekran yansıtma akışı Apple TV, AirPlay 2 uyumlu TV veya Mac gibi bir alıcı seçer.
- Tablet üreticisinin Bluetooth HID Device profilini desteklemesi gerekir; her tablet desteklemez. Uygulama "HID cihaz profili desteklenmiyor" derse bu tablet Android üzerinden klavye/fare taklidi yapamıyor olabilir.
- QR kod yalnızca eşleştirme yönergesini gösterir; eşleştirmeyi başlatmaz.
- Türkçe klavye yerleşimi iPhone ayarlarına göre değişebilir.

## APK ve derleme

Depodaki `iPhoneDesk.apk` test paketidir ve debug anahtarıyla imzalanır; Play Store dağıtımı için uygun değildir. Yeni sürüm yüklenmiyorsa önce eski debug imzalı uygulamayı kaldır.

Android Studio'da projeyi aç veya JDK 17 ve Android SDK 34 bulunan ortamda çalıştır:

```sh
# macOS/Linux
bash ./gradlew :app:assembleRelease

# Windows
gradlew.bat :app:assembleRelease
```

Çıktı: `app/build/outputs/apk/release/app-release.apk`. Kaynak değişiklikleri GitHub'a gönderildiğinde Actions da APK'yı derleyip depodaki `iPhoneDesk.apk` dosyasını günceller.

- Minimum Android: API 30 (Android 11)
- Hedef Android: API 34
- Android Gradle Plugin: 8.7.3
- Kotlin: 2.0.21
- Uygulama sürümü: 0.5.0
