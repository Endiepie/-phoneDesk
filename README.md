# iPhone Desk (Android)

Android 11+ tabletlerde iPhone'u Bluetooth HID klavye ve fare olarak denetlemeyi deneyen Android Studio projesi.

## Özellikler

- iPhone eşleştirme yönergesini gösteren QR kod
- Tablet destekliyorsa Bluetooth HID klavye/fare profili
- Tablete bağlı fiziksel klavyeden tuş aktarımı: harfler, sayılar, yön tuşları, Shift/Ctrl/Alt ve yaygın tuşlar
- Tablete bağlı fiziksel fareden işaretçi hareketi ve sol tık
- Sağ tuşu basılı tutup dikey sürükleme ve fare tekerleğiyle kaydırma
- Dokunmatik yüzeyle tıklama ve sürükleme
- Özel vektör uygulama ikonu

## Kullanım

1. Android tablette uygulamayı açıp Bluetooth izinlerini ver.
2. iPhone'da **Ayarlar > Erişilebilirlik > Dokunma > AssistiveTouch > Aygıtlar > Bluetooth Aygıtları** bölümünden **iPhone Desk** cihazını eşleştir.
3. Android uygulamasında iPhone'a bağlan.
4. **Fiziksel klavyeyi iPhone'a aktar** ve/veya **Fiziksel fareyi iPhone'a aktar** anahtarını aç. Aktarım için Android uygulaması önde açık kalmalı.
5. Klavyeyi ve fareyi Android tablete bağla; oyun iPhone'da açıkken kullan.

## Oyun ve iOS sınırları

- Oyunların Bluetooth/harici klavye ve fare girdisini desteklemesi gerekir. Uygulama tuşları dokunmatik ekrana dönüştürmez; desteklemeyen oyunlar klavye ile kontrol edilemez.
- Fare sol tık ve tekerlek girdilerini HID olarak gönderir. Sağ tuşu basılı tutup dikey sürüklemek kaydırma girdisi yollar; oyun veya uygulamanın bunu kabul etmesi gerekir.
- iPhone ekranını Android tablete yansıtmaz ve iPhone'daki uygulamayı uzaktan tam ekrana geçiremez. Oyunu iPhone'da açıp iPhone ekranından gör.
- Tablet üreticisinin Bluetooth HID Device profilini desteklemesi gerekir; her tablet desteklemez.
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
- Uygulama sürümü: 0.2.0
