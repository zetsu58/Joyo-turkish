# Joyo — Sesli Sosyal Eşleşme, Canlı Odalar, Biyometrik Doğrulama ve Ajans Platformu

> **Proje Adı / GitHub Deposu:** [`zetsu58/Joyo-turkish`](https://github.com/zetsu58/Joyo-turkish)  
> **Platform:** Android (Kotlin, Jetpack Compose, Material Design 3, Room v4, DataStore, BiometricPrompt, CameraX, AudioRecord)  
> **Temel Konsept:** **SoMatch** & **Xena** esintili, tamamen ses odaklı güvenli sosyal tanışma, 8–48 koltuklu canlı sesli odalar, PK kapışmaları, Sosyal Akış (Momentler), Üçlü Seviye / R1–R10 Zengin Club, Çift Mağaza (Altın & Puan), Görev Merkezi, sanal puanlı Mini Oyunlar, Biyometrik Doğrulama ve Ajans/Elmas ekonomisi platformu.

---

## 1. Mimari Özet

Joyo uygulaması **MVVM + Clean Repository** mimarisi ile geliştirilmiştir:

1. **5 Sekmeli SoMatch Ana Gezinme & Sesli Deneyim (Voice-Only):**
   - **Sekme 1 — Eşleşme:** 3 giriş modu (*Rastgele Sesli*, *1v1 Sesli Arama* — cinsiyet filtreli dakika bazlı Coin kontrolü ve yetersiz bakiye yükleme uyarısı, *Yazılı Sohbet* — günlük ücretsiz hak), `VoiceVibe` atmosfer seçimi, 1-1 görüşmede ses dalgası aurası, **Sohbet Başlatıcı (Icebreaker)** kartları, `48 kbps HD / 32 kbps / 16 kbps` bitrate göstergesi, 10 sn yeniden bağlanma, 500 karakterlik sohbet, `+Elmas` ödüllü hediye çekmecesi ve **"Sonraki"** butonu.
   - **Sekme 2 — Çoklu Sesli Odalar, PK & Eklentiler:** *Popüler* ve *Benim* (katıldığım / takip ettiğim) sekmeleri, PIN kilitli oda girişi, oda seviyesine göre açılan **8, 10, 12, 14, 16, 17, 20, 24, 30 ve 48 kişilik** dinamik mikrofon koltuğu modları; Normal (1v1) & Grup PK kapışmaları (`5/10/15/30/60 dk` veya `Süresiz`, canlı kırmızı-mavi skor barı); yerel müzik çalar listesi, giriş/zil/coin yağmuru efekt susturma anahtarları, sohbet temizleme, günde 1 kez üye çağırma, **Operasyon Günlüğü (Audit Log)** ve **Floating Mini-Player**.
   - **Sekme 3 — Sosyal Akış / Momentler:** *Popüler*, *Yeni* ve *Takip Ettiklerin* filtreleri; `PickVisualMedia` ile fotoğraf + metin gönderimi, beğeni, yorum ve doğrudan **"Sohbet"** / **"Odaya Katıl"** butonları.
   - **Sekme 4 — Mesajlar & Kişiler:** Üstte canlı **"Partiye Katıl"** sesli oda karuseli, sistem bildirimleri butonu, özel sohbetler (DM) ve aynı sekme içinde **"Kişiler & Arkadaşlar"** geçişi.
   - **Sekme 5 — Profil, Ekonomi & Araçlar:** Üçlü Seviye (**Zenginlik**, **Karizma**, **R1–R10 Zengin Club / Süper Zengin + Hayalet Mod**), **Şanslı ID** (`000077`, `666555`, `001923`), Çift Mağaza (**Altın Alanı**, **Puan Alanı**, **Çantam**), **Görev Merkezi** (Günlük Coin & Haftalık Elmas görevleri) ve sanal **Oyun Puanı** ile çalışan 10 **Mini Oyun** (Google Play uyumlu, gerçek para/nakit çıkışı yok).
2. **3 Adımlı Biyometrik Doğrulama Merkezi:**
   - **Adım 1 — Cihaz Biyometrisi:** `androidx.biometric.BiometricPrompt` ile parmak izi, yüz tanıma veya cihaz kilidi doğrulaması (uygulama açılışında isteğe bağlı **Biyometrik Kilit** olarak da kullanılabilir).
   - **Adım 2 — Gerçek Ses İmzası (Voiceprint):** `android.media.AudioRecord` ile mikrofondan gerçek PCM örnekleri toplanır, tepe ses seviyesi (RMS) ölçülür ve **SHA-256** ses imzası özeti üretilerek saklanır.
   - **Adım 3 — Canlılık Selfie Doğrulaması:** CameraX ön kamera canlı önizlemesi veya sıfır-izinli Android Fotoğraf Seçici (`PickVisualMedia`) ile selfie doğrulaması kaydedilir.
   - Doğrulanan profiller **"Biyometrik Doğrulandı"** ve **"Ses Doğrulandı"** rozetleri alır; `MatchingEngine` eşleşme puanlamasında öncelik kazanır ve ajanslara yayıncı başvurusu yapabilir.
3. **Ajans Kaydı, Yayıncı Onayı ve Elmas Çekim Ekonomisi:**
   - Hazır doğrulanmış ajans dizini (`YILDIZ10`, `ANADOLU`, `GURBET24`), davet kodu + uzmanlık alanı (*Sohbet Hostu*, *Müzik / Akustik*, *Oyun & Yarışma*, *Dil & Kültür*) + tanıtım notuyla ajansa başvuru.
   - Kullanıcıların `%5–%25` komisyon aralığında kendi ses ajansını kurabilmesi.
   - Ajans yöneticisi için **Yayıncı Başvuru İnceleme Kuyruğu** (`Onayla` / `Reddet`).
   - Hediye alan yayıncıların **Elmas** bakiyesi biriktirmesi ve `BiometricPrompt` onayıyla IBAN üzerinden **Elmas Çekim Talebi** oluşturması.
4. **Güvenlik, Yaş Sınırı ve Moderasyon:**
   - 18 yaş altı kayıt reddi (`AccountValidators.isAdult18Plus`), KVKK onayı, tek cihaz aktif oturum jetonu, hesap dondurma ve 30 günlük silme planlaması.
   - Şikayet edilen/engellenen kişilerin çift yönlü eşleşme dışı bırakılması, son 10 eşleşmenin tekrar önüne çıkmaması, dakikada 20 "Sonraki" hız sınırı (30 sn bekleme), otomatik ses güvenlik denetimi (`SafetyModerator.evaluateAudioSample`) ve yönetici/moderatör paneli.

---

## 2. Proje Dosya Envanteri ve Yapılan İşlemler

### 2.1 Kök Yapılandırma, Gradle ve Kaynaklar

| Dosya | Açıklama ve Yapılan İşlemler |
|---|---|
| `metadata.json` | AI Studio platformunda uygulama adını **Joyo** ve açıklamasını sesli sosyal platform olarak tutar; `MAJOR_CAPABILITY_SERVER_SIDE_GEMINI_API` korunur. |
| `settings.gradle.kts` | `rootProject.name = "Joyo"` olarak ayarlandı ve Google/Maven Central depoları tanımlandı. |
| `build.gradle.kts` | Kök Gradle eklentileri (`android-application`, `kotlin-compose`, `ksp`, `secrets`, `google-services`). |
| `gradle/libs.versions.toml` | Sürüm kataloğu: Compose BOM, Room + KSP, DataStore, Lifecycle, CameraX, Coil, OkHttp, Play Services Auth, Credential Manager, Robolectric ve son olarak `androidx.biometric:biometric:1.1.0` (`androidx-biometric`) eklendi. |
| `app/build.gradle.kts` | Benzersiz `applicationId = "com.aistudio.karsima.mxtqzp"`, `namespace = "com.example"`, Room KSP, Secrets Gradle Plugin (`.env.example`), `libs.androidx.biometric` ve Robolectric test ayarları tanımlandı. |
| `.env.example` | BuildConfig derleme güvenliği için yorum dışı varsayılan `GEMINI_API_KEY` yer tutucusu içerir. |
| `app/src/main/AndroidManifest.xml` | `INTERNET`, `RECORD_AUDIO`, `CAMERA` (isteğe bağlı biyometrik selfie), `POST_NOTIFICATIONS`, `USE_BIOMETRIC` izinleri eklendi; `MainActivity` ve uygulama adı `@string/app_name` ile yapılandırıldı. |
| `app/src/main/res/values/strings.xml` | `app_name = "Joyo"`, ses odaklı karşılama başlıkları, mikrofon izin açıklaması (`permission_rationale`) ve KVKK/topluluk metinleri güncellendi. |
| `app/src/main/res/values/colors.xml` & `themes.xml` | Uygulama başlangıç penceresi ve adaptif ikon renk kaynakları. |
| `app/src/main/res/drawable/*` & `res/mipmap-*/*` | Özel üretilmiş **Joyo** adaptif uygulama ikonu (`ic_launcher`, `ic_launcher_round`) ve karşılama illüstrasyonu (`img_welcome_cafe_*.jpg`). |
| `app/src/main/res/font/fraunces.ttf` & `inter.ttf` | `android-typography` kapsamında yerelleştirilmiş Fraunces (başlıklar) ve Inter (gövde metinleri) yazı tipleri. |

---

### 2.2 Domain Katmanı (`app/src/main/java/com/example/domain/`)

| Dosya | Açıklama ve Yapılan İşlemler |
|---|---|
| `domain/model/AccountModels.kt` | `Gender`, `AccountStatus`, `HostStatus` (`NONE`, `PENDING`, `APPROVED`, `REJECTED`), `UserProfile` (`biometricVerified`, `voiceVerified`, `agencyId`, `hostStatus`), `SessionTokens`, `RegistrationResult`, `InterestCatalog` tanımlandı. |
| `domain/model/FeatureModels.kt` | `CallMode.AUDIO`, `VoiceVibe`, `VoiceIcebreakerCatalog`, `VoiceRoomCategory`, `VoiceRoomSeat`, `VoiceRoomSummary` (`roomLevel`, `seatCapacity`, `isPasswordLocked` eklendi), `VoiceRoomMessage`, `BiometricVerificationStatus`, `AgencySummary`, `HostSpecialty`, `HostApplicationItem`, `DiamondPayoutRequest`, `ReportReason.INAPPROPRIATE_AUDIO`, `ConnectionQuality`, `GiftType`, `WalletSummary`, `UserSettingsPreferences`. |
| `domain/model/SoMatchModels.kt` | **Yeni:** `MatchEntryMode`, `MomentFilter`, `MomentPostItem`, `RichClubTier`, `LevelCatalog` (Zenginlik, Karizma, R1–R10), `StoreCurrency` (`ALTIN`/`PUAN`), `StoreCategory`, `SoMatchStoreCatalog`, `InventoryItemSummary`, `UserEconomyProgress`, `RoomSeatMode` (8–48 koltuk), `PkBattleMode`, `PkDurationOption`, `RoomPkState`, `RoomMusicCatalog`, `RoomEffectsSettings`, `RoomAuditLogItem`, `MissionPeriod`, `MissionTaskItem`, `MiniGameType` (10 sanal puanlı oyun), `MiniGameSpinResult`. |
| `domain/validation/AccountValidators.kt` | 18+ yaş doğrulaması (`isAdult18Plus`), e-posta/şifre/kullanıcı adı/biyografi (150 karakter) ve ilgi alanı (en fazla 5 etiket) doğrulama kuralları. |
| `domain/matching/MatchingEngine.kt` | Karşılıklı filtre uyumu, engellenenler/şikayet edilenlerin çift yönlü dışlanması, son 10 eşleşme koruması, 30 sn (şehir) ve 45 sn (ülke) kademeli filtre gevşetme, yeni üyelere güvenilir eşleşme önceliği, **biyometrik (+20) ve ses (+10) doğrulama puanı önceliği** ve dakikada 20 geçiş / 30 sn bekleme sınırlayıcısı (`NextSwipeRateLimiter`). |

---

### 2.3 Güvenlik, Ses Moderasyonu ve Bildirim Katmanı

| Dosya | Açıklama ve Yapılan İşlemler |
|---|---|
| `security/PasswordHasher.kt` | PBKDF2WithHmacSHA256 tabanlı tuzlu parola özetleme ve doğrulama. |
| `security/TokenManager.kt` | Kısa ömürlü erişim jetonu, yenileme jetonu ve tek cihaz oturum kimliği üretimi. |
| `security/GoogleAuthHelper.kt` | Jetpack `CredentialManager` (`GetSignInWithGoogleOption`) ile Google ile Giriş yardımcısı. |
| `security/BiometricAndVoiceHelper.kt` | **Yeni:** `BiometricAuthHelper` (`BiometricManager` cihaz desteği kontrolü + `FragmentActivity` üzerinde `BiometricPrompt`) ve `VoiceprintRecorder` (`AudioRecord` ile gerçek mikrofon PCM verisi yakalama, RMS hesaplama, SHA-256 ses imzası üretimi). |
| `safety/FrameModerationService.kt` | `SafetyModerator` ses odaklı güvenlik denetimine dönüştürüldü (`evaluateAudioSample`, `AudioSafetyVerdict`, `INAPPROPRIATE_AUDIO`, 500 karakterlik `sanitizePlainText` XSS temizleyici). |
| `notifications/JoyoNotificationHelper.kt` | Android `NotificationChannel` kurulumu ve arkadaşlık isteği / sistem uyarıları için yerel bildirim yardımcısı. |

---

### 2.4 Yerel Veritabanı, Uzak Sözleşmeler ve Repository Katmanı (`app/src/main/java/com/example/data/`)

| Dosya | Açıklama ve Yapılan İşlemler |
|---|---|
| `data/local/Entities.kt` | Room varlıkları: `VoiceRoomEntity` (`roomLevel`, `seatCapacity`, `pinCode` eklendi) ve **7 yeni SoMatch tablosu** (`UserEconomyEntity`, `InventoryItemEntity`, `MomentPostEntity`, `RoomPkEntity`, `RoomAuditLogEntity`, `MissionTaskEntity`, `RoomFollowEntity`) dahil toplam 30 Room varlığı. |
| `data/local/AccountDao.kt` | Hesap, oturum, profil tamamlama, telefon doğrulama, dondurma ve 30 gün sonrası hesap temizleme sorguları. |
| `data/local/FeatureDao.kt` | Eşleşme kuyruğu, görüşme, arkadaşlık, mesajlaşma, cüzdan/elmas, moderasyon, biyometri/ajans/yayıncı/elmas DAO'ları ile **yeni** dinamik koltuk, oda sohbeti temizleme, oda takibi, PK, operasyon günlüğü, ekonomi, envanter, görev ve moment akışı sorguları. |
| `data/local/KarsimaDatabase.kt` | Room veritabanı **`version = 4`** (30 tablo ve `TypeConverters` dahil) olarak güncellendi. |
| `data/local/SessionDataStore.kt` | Aktif oturum jetonları, cihaz kimliği ve kullanıcı ayarları (`defaultVoiceVibe`, `biometricAppLockEnabled`, `voiceNoiseSuppressionEnabled`, güvenlik/bildirim tercihleri). |
| `data/remote/KarsimaApiService.kt` & `SignalingContract.kt` | Üretim sunucusu için Retrofit REST API ve WebRTC ses sinyalleşme / TURN / oda mesajlaşma sözleşmeleri. |
| `data/repository/AccountRepository.kt` | E-posta/Google kayıt-giriş, 18+ kontrolü, profil kaydetme (yeni biyometri/ajans alanlarını koruyarak), telefon doğrulama, token yenileme ve hesap dondurma/silme mantığı. |
| `data/repository/JoyoFeatureRepository.kt` | 1-1 sesli eşleşme kuyruğu, tohum adaylar, sesli sohbet başlatıcı atama, arkadaşlık istekleri, birebir mesajlaşma (Momentler **"Sohbet"** akışı için `allowOpenDm` + karşılıklı engel denetimi), hediye gönderiminde `+Elmas` ve ajans kazancı aktarımı, şikayet/moderasyon işlemleri. |
| `data/repository/VoiceAgencyRepository.kt` | Doğrulanmış ajanslar (`YILDIZ10`, `ANADOLU`, `GURBET24`), biyometrik adımlar, elmas çekimi, dinamik 8–48 koltuklu ve PIN kilitli sesli odalar, oda takibi, PK kapışma motoru (`startRoomPk`/`stopRoomPk` + hediye ile PK skoru artışı), sohbet temizleme, günde 1 kez üye çağırma ve **Operasyon Günlüğü (`recordRoomAudit`)**. |
| `data/repository/SoMatchRepository.kt` | **Yeni:** Üçlü Seviye/R1–R10 ilerlemesi, Hayalet Modu (R5+), Çift Mağaza (Altın/Puan) satın alma & Çantam ekipman kuşanma, Şanslı ID atama, Günlük Coin / Haftalık Elmas görevleri, Moment paylaşımları/beğeni/yorum, eşleşme giriş ücreti kontrolü ve sanal puanlı 10 Mini Oyun motoru. |

---

### 2.5 Tema, Ortak Bileşenler, State Yönetimi ve Ekranlar (`app/src/main/java/com/example/ui/`)

| Dosya | Açıklama ve Yapılan İşlemler |
|---|---|
| `ui/theme/Color.kt`, `Theme.kt`, `Type.kt` | Sıcak mercan / derin gece mavisi / yüksek okunabilirlikli Material 3 renk paleti, `KarsimaCallBackground` ve `Fraunces` + `Inter` tipografi sistemi. |
| `ui/components/KarsimaComponents.kt` | `KarsimaPrimaryButton`, `KarsimaSecondaryButton`, `KarsimaTextField`, `KarsimaInfoCallout`, `KarsimaMessageBanner`, `KvkkPolicyDialog` gibi erişilebilir (48dp dokunma alanı) ortak bileşenler. |
| `ui/state/AccountViewModel.kt` | Giriş, kayıt, doğrulama, profil kurulumu, oturum yenileme, dondurma/silme ve navigasyon adımı (`AppStep`) yönetimi. |
| `ui/state/JoyoViewModel.kt` | 1-1 sesli eşleşme döngüsü, `MatchEntryMode` seçimi, Momentler, Çift Mağaza/Çantam, Üçlü Seviye/R1–R10, Görevler, Mini Oyunlar, dinamik koltuk & PK motoru, `Floating Mini-Player` (`minimizedVoiceRoomId`), müzik/efekt ayarları, biyometri ve ajans yönetimi state akışı. |
| `ui/screens/WelcomeScreen.kt` | Joyo marka açılış ekranı, illüstrasyon, KVKK/18+ vurgusu ve "Başla" CTA butonu. |
| `ui/screens/AuthScreen.kt` | E-posta/şifre kayıt ve girişi, doğum tarihi ile 18+ yaş kapısı, KVKK onay kutusu ve şifre sıfırlama akışı. `GOOGLE_WEB_CLIENT_ID` tanımlı değilse kırık buton göstermemek için Google ile Giriş gizlenir; anahtar eklendiğinde `CredentialManager` butonu otomatik açılır. |
| `ui/screens/ProfileSetupScreen.kt` | Kullanıcı adı, cinsiyet, doğum tarihi, ülke/şehir, Photo Picker avatar yükleme, 150 karakterlik bio, max 5 ilgi alanı etiketi ve isteğe bağlı telefon doğrulama. |
| `ui/screens/PermissionsScreen.kt` | Ses odaklı (`RECORD_AUDIO`) tek izin açıklaması, izin isteme ve reddedilirse ayarlara yönlendirme diyaloğu. |
| `ui/screens/MatchScreens.kt` | **SoMatch Sekme 1 (`HomeMatchTab`):** *Rastgele Sesli*, *1v1 Sesli Arama* (20 Coin/dk), *Yazılı Sohbet* (günlük ücretsiz hak) kartları, yetersiz bakiye yükleme uyarısı, `VoiceVibe` çipleri, biyometri/ajans/oda kısayolları, filtre alt sayfası, `SearchingOverlayScreen` ve `CallEndedScreen`. |
| `ui/screens/MomentsScreen.kt` | **Yeni (SoMatch Sekme 3 — `MomentsTab`):** *Popüler*, *Yeni* ve *Takip Ettiklerin* akışı, `PickVisualMedia` ile fotoğraf + metin paylaşımı, beğeni/yorum ve doğrudan **"Sohbet"** / **"Odaya Katıl"** butonları. |
| `ui/screens/ActiveCallScreen.kt` | **Somatch tarzı 1-1 Sesli Görüşme Ekranı:** Çift taraflı ses dalgası aurası, **Sohbet Başlatıcı** kartı, ses bitrate göstergesi (`48 kbps HD`), mikrofon/hoparlör anahtarları, 500 karakterlik sohbet, `+Elmas` ödüllü hediye çekmecesi, ses güvenliği bildirimi ve **"Sonraki"** butonu. |
| `ui/screens/VoiceRoomsScreen.kt` | **SoMatch Sekme 2:** `VoiceRoomsLobbyTab` (*Popüler* / *Benim*, takip ikonu, PIN kilitli oda girişi, 8–48 koltuklu oda açma diyaloğu) ve `ActiveVoiceRoomScreen` (48 koltuğa kadar kaydırılabilir 4 sütunlu ızgara, koltuk modu değiştirme, PK skor barı & başlat/bitir, yerel müzik çalar, efekt susturma, sohbet silme, günde 1 kez davet, **Operasyon Günlüğü**, Mini Oyun açma ve **Floating Mini-Player** küçültme). |
| `ui/screens/StoreAndClubScreens.kt` | **Yeni:** `StoreAndBagScreen` (**Altın Alanı**, **Puan Alanı**, **Çantam** ve **Şanslı ID**) ile `RichClubAndLevelsScreen` (Zenginlik Lv, Karizma Lv, R1–R10 Zengin Club / Süper Zengin ve R5+ **Hayalet Mod** anahtarı). |
| `ui/screens/MissionsAndMiniGamesScreens.kt` | **Yeni:** `MissionCenterScreen` (Günlük Coin & Haftalık Elmas görevleri) ve `MiniGamesHubScreen` + `PlayMiniGameDialog` (sanal `Oyun Puanı` ile çalışan 10 Mini Oyun). |
| `ui/screens/BiometricVerificationScreen.kt` | 3 adımlı Biyometrik Doğrulama Merkezi (`BiometricPrompt`, `AudioRecord` ses imzası ölçümü, CameraX canlı önizleme / Photo Picker selfie). |
| `ui/screens/AgencyHubScreen.kt` | 3 sekmeli Ajans & Yayıncı Merkezi (*Ajansa Katıl*, *Ajans Kur*, *Yayıncı & Kazanç*: elmas bakiyesi, IBAN çekim talebi ve ajans sahibi için başvuru onay kuyruğu). |
| `ui/screens/SocialScreens.kt` | **SoMatch Sekme 4 (`MessagesTab`):** Üstte canlı **"Partiye Katıl"** sesli oda karuseli, sistem bildirimleri butonu, özel mesajlar (DM), **"Kişiler & Arkadaşlar"** geçişiyle `FriendsTab`, `DirectChatScreen` ve `NotificationsDialog`. |
| `ui/screens/ProfileSettingsTab.kt` | **SoMatch Sekme 5:** Profil özeti, Üçlü Seviye & Şanslı ID rozetleri, Market/Çantam, Zengin Club, Görev Merkezi, Mini Oyunlar, Biyometri/Ajans kısayolları, `HostStatus.APPROVED` rozeti, güvenlik ayarları ve hesap işlemleri. |
| `ui/screens/ModerationAndWalletScreens.kt` | `ModeratorPanelScreen`, `WalletAndVipScreen` (`Jeton` + `Elmas` bakiyesi, VIP yükseltme), `BlockedUsersScreen`. |
| `ui/screens/MainShellScreen.kt` | 5 sekmeli SoMatch alt/yan navigasyonu (`Eşleş`, `Odalar`, `Momentler`, `Mesajlar`, `Profil`), **Floating Mini-Player** çubuğu ve tüm alt ekran rotaları (`STORE`, `RICH_CLUB`, `MISSIONS`, `MINI_GAMES`, `BIOMETRIC`, `AGENCY`, `WALLET`, `MODERATOR`, `BLOCKED_USERS`). |
| `MainActivity.kt` | `BiometricPrompt` desteği için `FragmentActivity` tabanlı ana aktivite; sesli görüşme/oda sırasında `FLAG_SECURE` ekran kaydı koruması ve isteğe bağlı **Biyometrik Uygulama Kilidi** kapısı. |

---

### 2.6 Test Dosyaları (`app/src/test/java/com/example/`)

| Dosya | Kapsam |
|---|---|
| `AccountValidationUnitTest.kt` | 18+ yaş hesabı, e-posta, şifre, kullanıcı adı, 150 karakter bio ve 5 etiket sınırlarının birim testleri (doğrulandı). |
| `MatchingAndSafetyUnitTest.kt` | Karşılıklı filtre uyumu, engelli/son 10 kişi hariç tutma, 30/45 sn kademeli filtre gevşetme, yeni üye + **biyometrik/ses doğrulama önceliği**, dakikada 20 "Sonraki" hız limiti, **ses güvenlik moderasyonu** (`INAPPROPRIATE_AUDIO`, `UNDERAGE_SUSPICION`) ve metin XSS temizleme testleri (doğrulandı). |
| `SoMatchEconomyUnitTest.kt` | **Yeni:** R1–R10 Zengin Club / Süper Zengin ilerlemesi, 8–48 dinamik koltuk modu kilit açılımları, Çift Mağaza (`ALTIN`/`PUAN`) & Şanslı ID benzersizliği ve Play uyumlu 10 sanal puanlı Mini Oyun testleri (doğrulandı). |
| `AccountRepositoryRobolectricTest.kt` | Room içi kayıt/18+ yaş engeli, giriş hız sınırı, hesap dondurma ve 30 günlük silme döngüsü testi. |
| `KarsimaFlowRobolectricTest.kt` | Açılış -> Kayıt (18+ kontrolü) -> Profil kurulumu -> İzin -> Ana ekran uçtan uca Compose akış testi. |
| `ExampleUnitTest.kt` & `ExampleRobolectricTest.kt` | Temel birim ve Robolectric ortam sağlık testleri (`ExampleUnitTest` doğrulandı). |

---

## 3. Üretim (Production) İçin Gerekli Dış Altyapı

Bu sürüm yerelde tam çalışır Room + DataStore + Android ses/biyometri API'leri ile çalışır; canlıyayına alırken aşağıdaki sunucu servislerinin bağlanması gerekir (`data/remote/` içindeki sözleşmelere uygun olarak):

1. **Gerçek Zamanlı Ses ve Oda Sunucusu:** 1-1 ses ve 8 koltuklu Xena tarzı odalar için WebRTC SFU (örn. LiveKit veya mediasoup) + `coturn` STUN/TURN sunucusu.
2. **Sunucu Tarafı Biyometrik & KYC Doğrulama:** Ses imzası eşleştirme ve selfie canlılık kontrolünün sunucuda doğrulanması.
3. **Otomatik Ses Moderasyonu:** Canlı ses akışından küfür/taciz ve reşit olmayan ses tespiti için sunucu tabanlı ses sınıflandırma API'si.
4. **Ödeme ve Yasal Hak Ediş Altyapısı:** Jeton/VIP için Google Play Billing (`BillingClient`), yayıncı elmas çekimleri için vergi/kimlik uyumlu ödeme sağlayıcısı (iyzico/PayTR/banka API).

---

## 4. GitHub'a (`zetsu58/Joyo-turkish`) Kaydetme

AI Studio bulut çalışma ortamında GitHub kimlik doğrulaması / kişisel erişim belirteci bulunmadığından doğrudan ajan içerisinden push yetkisi yoktur. Projeyi [`https://github.com/zetsu58/Joyo-turkish`](https://github.com/zetsu58/Joyo-turkish) deposuna kaydetmek için iki yoldan birini kullanabilirsin:

1. **AI Studio Üzerinden:** Sağ üst menü → **Settings → Push to GitHub** seçeneğinden **`zetsu58/Joyo-turkish`** deposunu bağla.
2. **ZIP İndirip Yerelden Push Etme:** Sağ üst menüden projeyi **ZIP olarak dışa aktar**, klasörü aç ve terminalde şu komutları çalıştır:

```bash
git init
git add .
git commit -m "Joyo sesli sosyal platform, biyometrik dogrulama, sesli odalar ve ajans sistemi"
git branch -M main
git remote add origin https://github.com/zetsu58/Joyo-turkish.git
git push -u origin main
```
