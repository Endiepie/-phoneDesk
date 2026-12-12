# iPhone Desk (Android)

Android 11+ tabletlerde, destek varsa iPhone'a Bluetooth HID klavye ve fare girdisi göndermeyi deneyen Android Studio projesi.

## Özellikler

- Uygulama içinde kurulum yönergesini gösteren QR kod
- Tablet Bluetooth HID Device profilini destekliyorsa klavye/fare olarak eşleştirme
- Dokunmatik yüzeyle fare hareketi ve tıklama
- Uygulama içi metin alanından temel Latin klavye girdisi

## Sınırlar

- QR kod Bluetooth eşleştirmesini başlatmaz; yalnızca kurulum yönergesini gösterir.
- iPhone ekranı Android tablette yansıtılmaz; iOS ekranını alma ve uzaktan dokunma bu projede yoktur.
- Her Android tablet Bluetooth HID Device profilini sağlamaz. Uygulama profili açamazsa durum mesajı gösterir.
- iPhone'da AssistiveTouch elle açılmalıdır: **Ayarlar > Erişilebilirlik > Dokunma > AssistiveTouch > Aygıtlar > Bluetooth Aygıtları**. Listede **iPhone Desk** görünürse seç.
- Klavye köprüsü temel US/Latin karakterlerini destekler. Türkçe karakterler tablet ve iPhone klavye ayarlarına göre değişebilir.
- Android 12+ Bluetooth izinleri bağlantı başlatıldığında istenir; sistem onayıyla tablet iki dakika görünür olur.

## Kurulum

Depodaki `iPhoneDesk.apk` dosyası önceden derlenmiş test paketidir. Android'de APK yüklemeye izin verip dosyayı açarak kur. Paket debug anahtarıyla imzalanmıştır; Play Store dağıtımı için uygun değildir.

## Derleme

Projeyi Android Studio'da aç veya JDK 17 ve Android SDK 34 kurulu ortamda çalıştır:

```sh
./gradlew :app:assembleRelease
```

Üretilen APK: `app/build/outputs/apk/release/app-release.apk`

- Minimum Android: API 30 (Android 11)
- Hedef Android: API 34
- Android Gradle Plugin: 8.7.3
- Kotlin: 2.0.21

## Görünüm

Şu an özel uygulama ikonu veya mağaza kapağı yok; Android varsayılan uygulama ikonunu kullanır.
