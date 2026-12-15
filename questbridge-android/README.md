# QuestBridge

Android 11+ için Kotlin + Jetpack Compose uygulaması. Aynı APK telefon ve Quest cihazında açılabilir.

## Şu an çalışan akışlar

- Firmware arşivinden Quest 3 sürüm satırlarını HTTPS üzerinden yükleme
- ZIP dosyasını indirme, yüzde ve tahmini kalan süreyi gösterme
- İndirilen paketin SHA-256 değerini arşivdeki değerle karşılaştırıp uyuşmazlıkta dosyayı silme
- Aynı yerel ağda 6 haneli kod ve IP ile WebSocket eşleştirmesi
- Quest MediaProjection izniyle Quest görüntüsünü JPEG kareleri olarak bağlı telefona aktarma
- İndirilen ZIP dosyalarını listeden silme
- Kumanda dokunuşu/sürüklemesi ve Geri komutunu alıcıdaki QuestBridge ekranına aktarma
- Meta'nın resmi yazılım güncelleme bilgi sayfasına bağlantı

## Sınırlamalar

Firmware ZIP'i indirilir ve doğrulanır; uygulama başlığa firmware kurmaz. Meta'nın resmi güncelleme akışı ayrı açılır. Arşiv paketleri Meta'nın resmi dağıtım aracı değildir.

Kumanda alıcısı olarak kullanılacak Quest cihazında QuestBridge açık kalmalıdır. Dokunma ve Geri komutları yalnızca QuestBridge uygulama penceresinde çalışır; Quest ana menüsüne veya başka oyunlara sistem genelinde kumanda vermez.

## Derleme

Projeyi Android Studio'da açın, Gradle senkronizasyonunu tamamlayın ve **Build > Build APK(s)** seçin. Android 11 için minSdk 30, Android 16 için target/compile SDK 36 ayarlıdır.
