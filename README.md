# Kart38 Mobil Uygulama

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)](https://developer.android.com/compose)
[![Android CI](https://github.com/Furkan-Tsc/Kart38-Mobil-Uygulama/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Furkan-Tsc/Kart38-Mobil-Uygulama/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/Furkan-Tsc/Kart38-Mobil-Uygulama?label=Release)](https://github.com/Furkan-Tsc/Kart38-Mobil-Uygulama/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

Kayseri şehir içi ulaşım kartı **Kart38** için geliştirilmiş açık kaynaklı Android uygulaması. İlk sürümdeki WebView tabanlı yapının yerine tamamen **OkHttp + Jsoup + Jetpack Compose** üzerine yeniden yazıldı.

> [English summary below](#english-overview)

---

## Neler Değişti? (v2.0)

İlk sürümde giriş ekranından bakiye yüklemeye kadar her adım gömülü bir `WebView` üzerinden yürüyordu. `kart38.com` tarafında yapılan değişiklikler ve WebView'in hantal kalması yüzünden uygulama sıfırdan elden geçirildi:

- **WebView olmadan doğrudan HTTP oturumu:** Giriş (`/uye/uyelogin`), üyelik (`/uye/uyekayit`), SMS şifre sıfırlama (`/uye/uyesifrereset`), kart listesi (`/onlineislem/kartlarim`), kart tanımlama (`/kart-tanimlama`) ve kart hareketleri (`/kart-hareketleri`) doğrudan `OkHttp` + `Jsoup` ile çalışır.
- **Uygulama içi 4 haneli CAPTCHA:** Site üzerindeki görsel güvenlik kodu aynı oturum çereziyle çekilip doğrudan Compose arayüzünde gösterilir.
- **Kartlarım & Akıllı Biniş Tahmini:**
  - Kart adına göre **Tam**, **İndirimli/Öğrenci**, **Öğretmen** veya **Serbest** tarifesini otomatik algılar; kart üzerindeki etikete dokunarak değiştirebilirsiniz.
  - Kalan biniş sayısı ve bakiye hesaplamaları `BigDecimal` ile kuruş hassasiyetinde yapılır; yetersiz bakiyede kafa karıştıran `0 biniş` yerine uyarı gösterilir.
- **Kart Hareketleri:** Biniş ve yükleme geçmişi (`/kart-hareketleri` ve sayfadaki AJAX uç noktaları) tarih, detay, tutar ve kalan bakiye olarak listelenir.
- **Canlı Tarifeler & Hesaplayıcı:** Giriş yapmadan `kart38.com/tarifeler` üzerindeki güncel ücretleri (Normal, Erken Ulaşım, Aktarmalı/Ring, Uzun Hat) çeker ve bakiyeye göre kaç biniş kaldığını hesaplar.
- **Yakınımda (Uygulama İçi Harita):** `osmdroid` tabanlı harita ve liste görünümüyle Kayseri'deki 450+ kiosk/bayiyi ve konumunuza göre yakındaki otobüs/tramvay duraklarını mesafeye göre sıralar; tek dokunuşla yol tarifi açar.
- **Açık / Koyu / Sistem Teması & Yerel Güvenlik:** "Beni Hatırla" bilgileri ve oturum çerezleri **Android Keystore (`AES-256-GCM`)** ile şifrelenerek saklanır; son kart/tarife/nokta verileri çevrimdışı önbellekte tutulur.

*Not: Banka 3D Secure ödeme adımı gibi `kart38.com` dışına çıkan işlemlerde kullanıcı cihazın kendi tarayıcısına yönlendirilir.*

---

## Proje Yapısı

```text
app/src/main/java/com/furki/kart38app/
├── data/
│   ├── local/        # Android Keystore AES-GCM tercihler & JSON önbellek
│   ├── location/     # LocationManager GPS sağlayıcısı
│   ├── network/      # OkHttp CookieJar, RemoteDataSource, Jsoup/JSON ayrıştırıcılar
│   └── repository/   # Kart38Repository
├── domain/
│   ├── model/        # Kart, tarife, durak, hareket ve dinamik form modelleri
│   └── util/         # TransitCalculator (BigDecimal kuruş & Haversine mesafe)
└── ui/
    ├── components/   # TransitCardItem, NativeCaptchaField, OsmMapView
    ├── screens/      # auth, cards, history, tariffs, points, guide, form
    └── theme/        # Material 3 Açık/Koyu renk paleti
```

---

## Derleme ve Test

Gereksinimler: **JDK 17** ve **Android SDK (API 35)**

```bash
# Birim testlerini çalıştır
./gradlew testDebugUnitTest

# Debug APK oluştur
./gradlew assembleDebug
```

İmzalı release APK almak için ortam değişkenlerini tanımlayıp `assembleRelease` çalıştırabilirsiniz:

```powershell
$env:KART38_KEYSTORE_PATH = "C:\path\to\keystore.jks"
$env:KART38_KEYSTORE_PASS = "..."
$env:KART38_KEY_ALIAS = "kart38"
$env:KART38_KEY_PASS = "..."
.\gradlew.bat assembleRelease
```

---

## English Overview

An open-source, native Jetpack Compose Android client for **Kart38** (Kayseri public transit smart card). Built with **Kotlin**, **Material 3**, **OkHttp**, **Jsoup**, **osmdroid**, and **Android Keystore (AES-GCM)** without any embedded `WebView` — supporting direct login with native 4-digit CAPTCHA verification, card balances, transaction history, live fares, and an interactive nearby stops/kiosks map.

## Lisans

[MIT](LICENSE)
