# AI Vocal Studio Android - kaynak proje

Bu, Android Studio'da açılabilecek ilk kaynak proje prototipidir.

## Açma ve APK üretme
1. ZIP dosyasını bilgisayarında çıkart.
2. Android Studio > Open ile `AI_Vocal_Studio_Android` klasörünü aç.
3. Gradle senkronizasyonunun tamamlanmasını bekle.
4. Build > Build Bundle(s) / APK(s) > Build APK(s) seç.
5. APK genellikle `app/build/outputs/apk/debug/app-debug.apk` konumuna çıkar.
6. Telefona aktar, bilinmeyen kaynaklardan yükleme izni ver ve kur.

## Mevcut özellikler
- WAV dosyası seçme
- Telefon mikrofonundan kayıt
- Basit monofonik perde tahmini
- Seçili majör/minör nota kümesine doğru hafif perde yaklaştırma
- İşlenmiş WAV dışa aktarma
- Düzeltme miktarı ayarı

## Bilinen sınırlar
- Bu profesyonel/AI tabanlı Auto-Tune değildir; deneysel bir DSP prototipidir.
- Perde düzeltme algoritması temel zaman-alanı yaklaşımı kullanır; bazı seslerde artefakt, tını değişimi veya nota sınırlarında pürüz oluşturabilir.
- Çok sesli kayıt, enstrümanlı miks, yoğun vibrato, nefesli/sesli harf geçişleri ve geniş perde kaymaları için uygun değildir.
- Otomatik tonalite algılama henüz yoktur; ton seçimi kullanıcı tarafından yapılır.
- Dosya içe aktarma 16-bit PCM WAV destekler. MP3/AAC desteği sonraki sürümde codec entegrasyonu gerektirir.
- Canlı mikrofon işleme/monitoring henüz yoktur; mikrofon kaydı alınıp sonradan işlenir.
- Kaydı kısa tutarak dene ve orijinal dosyanı sakla.

## Teknik
- Kotlin / Android SDK
- Min SDK 26
- Harici ücretli servis veya API anahtarı yok.
