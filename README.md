# Joyo — Sesli Sosyal Eşleşme, Canlı Odalar, Biyometrik Doğrulama ve Ajans Platformu

> **Proje Adı / GitHub Deposu:** [`zetsu58/Joyo-turkish`](https://github.com/zetsu58/Joyo-turkish)  
> **Platform:** Android (Kotlin, Jetpack Compose, Material Design 3, Room v5, DataStore, Retrofit + OkHttp Interceptor/Authenticator, BiometricPrompt, CameraX, AudioRecord, AudioManager + Foreground Microphone Service)  
> **Temel Konsept:** özgün JOYO marka kimliğiyle tasarlanmış, ses odaklı güvenli sosyal tanışma, 8–48 koltuklu canlı sesli odalar, konuşmacı kuyruğu & moderasyon yetki yönetimi, PK kapışmaları, Sosyal Akış (Momentler), Parıltı 1–10 / İhtişam 1–5 ilerleme sistemi, Çift Mağaza (Altın & Puan), Görev Merkezi, sanal puanlı Mini Oyunlar, Biyometrik Doğrulama, Ajans/Haftalık Bonus ve Google Play Billing sözleşmeli Cüzdan platformu.

---

## 1. Mimari Özet

Joyo uygulaması **MVVM + Clean Repository** mimarisi ile geliştirilmiştir:

1. **5 Sekmeli Ana Gezinme & Sesli Deneyim:**
   - **Sekme 1 — Eşleşme:** 3 giriş modu (*Rastgele Sesli*, *1v1 Sesli Arama* — dakika bazlı Jeton kontrolü ve yetersiz bakiye yükleme uyarısı, *Yazılı Sohbet* — günlük ücretsiz hak), `VoiceVibe` atmosfer seçimi, 1-1 görüşmede ses dalgası aurası, **Sohbet Başlatıcı** kartları, `48 kbps HD / 32 kbps / 16 kbps` bitrate göstergesi, 10 sn yeniden bağlanma, mikrofon/hoparlör/kulaklık/Bluetooth ses çıkışı yönlendirme, 500 karakterlik sohbet, `+Elmas` ödüllü hediye çekmecesi ve **"Sonraki"** butonu.
   - **Sekme 2 — Çoklu Sesli Odalar, PK & Eklentiler:** *Popüler* ve *Benim* sekmeleri, PIN kilitli oda girişi, oda seviyesine göre açılan **8–48 kişilik** dinamik mikrofon koltuğu modları; **Katılımcı & Konuşmacı İstek Kuyruğu** (mikrofon isteme, host/mod onay/ret, moderatör atama, susturma, odadan atma/sohbet banı, koltuk indirme); **Oda Kuralları & Detayları**, **Oda Kilitleme**, LiveKit sunucu yetki senkronizasyonu (`api/v1/rooms/{roomId}/token`), Normal/Grup PK kapışmaları (`5/10/15/30/60 dk` veya `Süresiz`, canlı geri sayım sayacı `mm:ss` ve PK geçmişi); yerel müzik çalar listesi, efekt susturma anahtarları, hızlı emoji tepkileri, hediye sıralaması/geçmişi ve **Floating Mini-Player**.
   - **Sekme 3 — Sosyal Akış / Momentler:** *Popüler*, *Yeni* ve *Takip Ettiklerin* filtreleri; `PickVisualMedia` ile fotoğraf + metin paylaşımı, beğeni, yorum ve doğrudan **"Sohbet"** / **"Odaya Katıl"** butonları.
   - **Sekme 4 — Mesajlar & Kişiler:** Üstte canlı **"Partiye Katıl"** sesli oda karuseli, sistem bildirimleri, özel sohbetler (DM) ve **Kişiler & Arkadaşlar** listesi.
   - **Sekme 5 — Profil, Ekonomi, Tema & 7 Dil Ayarları:** Üçlü Seviye, **Şanslı ID**, Çift Mağaza (**Altın Alanı**, **Puan Alanı**, **Çantam**), **Görev Merkezi**, sanal puanlı **10 Mini Oyun**, sosyal istatistik şeridi (Arkadaş / İstek / Engelli), **Sistem / Açık / Koyu Tema**, **7 Dil Desteği** (`TR`, `EN`, `DE`, `IT`, `RU`, `HI`, `AZ` + Android 13+ `LocaleManager` / `locale_config.xml`), ses efektleri anahtarı, önbellek temizleme ve **Hakkında / Gizlilik & Koşullar**.
2. **Gerçek Ses Oturumu & Ön Plan Mikrofon Servisi (`audio/`):**
   - `VoiceAudioController`: `AudioManager`, `AudioFocusRequest` (API 26+), `MODE_IN_COMMUNICATION`, `SPEAKER` / `EARPIECE` / `BLUETOOTH` cihaz yönlendirmesi ve mikrofon susturma.
   - `VoiceSessionForegroundService`: Android 14+ `FOREGROUND_SERVICE_TYPE_MICROPHONE` uyumlu ön plan servisi (`RECORD_AUDIO` izni verilmeden başlatılmaz).
3. **Cihaz Güvenliği ve Doğrulama Kanıtı Kaydı:**
   - **Cihaz Kilidi** (`BiometricPrompt`), **Ses Örneği Özeti** (`AudioRecord` + SHA-256) ve **Selfie Kaydı** (CameraX / `PickVisualMedia`). Bu yerel adımlar kişinin kimliğini, yaşını, ses sahibini veya canlılığını doğrulamaz. Sunucu taraflı inceleme/kanıtlama tamamlanana kadar kullanıcı doğrulanmış sayılmaz ve doğrulanmış rozet/ajans yetkisi verilmez.
4. **Cüzdan, Google Play Billing Sözleşmesi & Ajans/Haftalık Bonus:**
   - `WalletMembershipScreen`: `TransactionCategory` filtreleri, `TransactionStatus` rozetleri, referans kodu, hediye gelir/harcama özeti, Google Play JOYO PLUS / JOYO PLUS+ abonelikleri ve sunucu/Play Store bağlı değilse sahte satın alma onayı üretmeyen şeffaf `BillingAvailability` kontrolü (`PlayBillingCoordinator`).
   - `AgencyHubScreen`: Ajansa katılma, ajans kurma, yayıncı kadrosu, `S–N` ajans katman politikası ve **Haftalık Bonus** sekmesi (18 elmas eşiği / %80 bonus kuralı için sunucu yapılandırması gerektirir; sahte tablo uydurmaz).

---

## 2. Güvenlik, Gizlilik ve Play Politikası Uyumu

- `NetworkClient`: `BuildConfig.KARSIMA_API_BASE_URL` doğrulaması (production'da HTTPS zorunluluğu), `AuthHeaderInterceptor`, `X-Device-Id`, `TokenRefreshAuthenticator` (`401` yenileme), ve `HttpLoggingInterceptor` içinde `Authorization` / `Cookie` / `X-Device-Id` redaksiyonu.
- `ClaimedNonceEntity` (Room `v5`): Hediye, görev ödülü, mini oyun ve Play Billing `purchaseToken` tekrar kullanımını (replay attack) engelleyen idempotency tablosu.
- `AccountValidators`, `SafetyModerator`, `FLAG_SECURE` ekran kaydı koruması, `PickVisualMedia` sıfır-izinli Fotoğraf Seçici ve reklam SDK'sız Play Creator Program uyumu.

---

## 3. Üretim (Production) İçin Gerekli Dış Altyapı & Kimlik Bilgileri

Bu sürüm yerelde tam işlevsel Room `v5` + DataStore + Android ses/biyometri API'leri ile çalışır; canlı yayına geçmeden önce aşağıdaki harici servislerin bağlanması gerekir:

1. **Üretim Backend API (`KARSIMA_API_BASE_URL`):** `KarsimaApiService` sözleşmelerine uygun HTTPS REST/WebSocket sunucusu (auth, cüzdan fiş doğrulama, oda yetkisi, `S–N` ajans katmanları ve 18 eşikli / %80 haftalık bonus politikası).
2. **Gerçek Zamanlı Ses Sunucusu (LiveKit / WebRTC + CoTURN):** Sunucu üretimli rol tabanlı LiveKit oda token'ı (`api/v1/rooms/{roomId}/token`) ve `coturn` STUN/TURN sunucusu.
3. **Google Play Billing:** `com.android.billingclient:billing-ktx` 9.2.1 ve sunucu fiş doğrulaması mevcuttur. Play Console'da INAPP `joyo_coins_100`, `joyo_coins_300`, `joyo_coins_750`; SUBS `joyo_vip_monthly`, `joyo_vip_plus_monthly` ürünleri ayrıca oluşturulmalıdır.
4. **Google OAuth:** Android Credential Manager ve backend aynı `GOOGLE_WEB_CLIENT_ID` Web application OAuth Client ID değerini kullanmalıdır. Android OAuth istemcisi mevcut application ID `com.aistudio.karsima.mxtqzp` ve gerçek imza parmak izleriyle kaydedilmelidir.

---

Google giriş, Play Console ürünleri, Android Publisher hizmet hesabı, lisans testleri ve RTDN için adım adım deneme kapısı [`docs/GOOGLE_INTEGRATION_TEST_PLAN.md`](docs/GOOGLE_INTEGRATION_TEST_PLAN.md) dosyasındadır. Kaynak kod entegrasyonu, Google Console yapılandırmasının tamamlandığı anlamına gelmez.

## 4. Derleme ve Test Durumu

### İlk yerel backend bağlantı testi

`backend/docker-compose.test.yml` yalnızca yerel test için PostgreSQL 16 ve Redis 7 başlatır. Android emülatöründe API adresi için `KARSIMA_API_BASE_URL=http://10.0.2.2:8080/` Gradle property/environment variable kullanılır; fiziksel cihazda aynı ağdaki bilgisayarın LAN IP adresi ve yerel ağ erişimi gerekir. Üretim/release derlemesinde HTTPS zorunludur.

- **Bu GitHub incelemesinde derleme/test çalıştırılmadı.** Önceki proje notlarında Android derlemesi ve JVM testlerinin geçtiği belirtilmiş olsa da bu commit serisi için yeniden doğrulanmış değildir.
- **Android doğrulaması:** AI Studio veya Android Studio'da `./gradlew assembleDebug`, `./gradlew testDebugUnitTest` ve cihaz üzerinde mikrofon/arka plan ses oturumu testleri çalıştırılmalıdır.
- **Backend doğrulaması:** `backend/READINESS.md` içindeki Prisma doğrulama, TypeScript build, yeni veritabanı ilk açılışı ve API smoke testleri tamamlanmalıdır.
- **Git / GitHub:** `zetsu58/Joyo-turkish` deposunun `main` dalına doğrudan commit gönderimi yapılmaktadır. Son altyapı değişiklikleri GitHub'da kayıtlıdır.

## 5. Üretim Hazırlık Notu

Ürün geliştirme öncelikleri ve kod incelemesinde doğrulanan entegrasyon açıkları için [JOYO Product Roadmap](docs/PRODUCT_ROADMAP.md) belgesine bakın.

Backend, gerçek ödeme/çekim ve tam oda moderasyon sistemi tamamlanmadan finansal işlemleri veya tüm ürün özelliklerini üretim için hazır kabul etmez. Güncel engeller, gerekli ortam değişkenleri ve test listesi için [backend/READINESS.md](backend/READINESS.md) dosyasına bakın.


## Android QA and release

The Android client test matrix, accessibility checks, supported-device coverage, and release gates are documented in [docs/ANDROID_QA_CHECKLIST.md](docs/ANDROID_QA_CHECKLIST.md). The welcome-screen critical copy now has localization coverage for all seven shipped locales. This does not replace physical-device or backend integration testing.


## Android publisher quota integration

- The Agency Hub now includes a **Yayıncı Kotası** tab backed by the authenticated publisher quota endpoints.
- Opening the tab refreshes the current UTC-week quota snapshot and claim history. The UI displays eligible publisher status, weekly diamonds, microphone minutes, per-plan progress, claimed state and reward history.
- Claim actions call the server-owned claim endpoint only; the Android client never submits microphone time or calculates reward eligibility as an authority.
- Android DTO, Retrofit, repository and ViewModel wiring is committed. The new Moshi DTO unit tests are authored but not executed; run Gradle unit and Compose tests before release.


## Android room moderation controls

The active voice-room participant sheet now consumes the server roster's persisted mute state and offers remote mute/unmute, kick, 24-hour ban, permanent ban, owner-only moderator grant/revoke, moderation history refresh and ban revocation. Kick and ban require a confirmation dialog. Android sends only the room-scoped opaque `participantKey`; it does not send a hidden participant's account UUID to moderation endpoints. Five Android DTO parsing tests are added but have not been run. The active-ban date filter uses an API 24-compatible parser.


## Local development and QA

The isolated backend test setup, Android emulator URL configuration, and local verification commands are documented in [Local Backend QA Runbook](docs/LOCAL_BACKEND_QA.md). No production deployment or database migration is performed by these instructions.

## Android monthly agency incentive dashboard

- Added a separate **Ajans Teşvikleri** tab in the Agency Hub for monthly P2 diamond-volume and P3 active-publisher progress.
- The screen presents the period, eligible diamond volume, active publisher count, individual P2/P3 rates, combined rate, next-tier progress and estimated agency incentive payout.
- The screen consumes a server-owned `AgencyIncentiveSnapshotDto`; Android formats the server-calculated values and does not determine eligibility or payout amounts.
- Until the monthly agency incentive endpoint and its auditable period snapshot are implemented, the screen intentionally shows an explicit not-connected state rather than fabricated sample earnings.
- Existing **Yayıncı Kotası** remains the separate weekly publisher reward flow. The two systems must not be conflated.
- **Outstanding:** implement and test the monthly agency incentive backend contract, connect Retrofit/Repository/ViewModel state, add Compose screenshot/UI tests, and run Android Gradle compilation before treating the screen as release-ready.

## Monthly agency incentives (P2/P3)

- Agency Hub now has a dedicated **Ajans Teşvikleri** tab, separate from the existing weekly publisher quota.
- The Android screen fetches the monthly owner/admin preview through the backend and displays period dates, eligible diamonds, active publisher count, P2/P3 rates, next targets, and estimated diamond reward.
- The backend preview uses Istanbul calendar months and direct active publisher memberships only. It does not roll child-agency production into parent agencies.
- **Provisional business rule:** P3 currently counts a publisher as active at 10,000 eligible gift diamonds in the month. P2 starts at 2% with a provisional zero-diamond base, then 3% at 9,850,000 and 4% at 10,070,000. These assumptions require business approval before payout.
- The endpoint is read-only. No monthly incentive wallet credit or payout is enabled.
