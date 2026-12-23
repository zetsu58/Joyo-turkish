# JOYO Google Sign-In ve Google Play Billing — Deneme Öncesi Kontrol Planı

Bu belge, mevcut Android ve backend entegrasyonunu Google Console ayarlarıyla birleştirmek ve ilk lisans testini güvenli biçimde yapmak içindir. Kaynak kodda entegrasyonun bulunması, Google Cloud / Play Console tarafının yapılandırıldığı veya gerçek satın almanın test edildiği anlamına gelmez.

## Sabit uygulama ve ürün sözleşmesi

- Android `applicationId`: `com.aistudio.karsima.mxtqzp`. Firebase ve Play Console Android uygulaması bu kimlikle eşleşmelidir. Kotlin `namespace` değeri paket kimliği değildir.
- Android Google Credential Manager ve backend aynı **Web OAuth Client ID** değerini kullanır: `GOOGLE_WEB_CLIENT_ID`.
- Jeton paketleri (tek seferlik ürün / INAPP): `joyo_coins_100`, `joyo_coins_300`, `joyo_coins_750`.
- Abonelikler (SUBS): `joyo_vip_monthly`, `joyo_vip_plus_monthly`.
- Backend Play ürün kimliklerini kendi sunucu kataloğunda doğrular; Android'den gelen fiyat veya jeton miktarı güvenilir kabul edilmez. Satın alma başlatılırken JOYO kullanıcı UUID'si SHA-256 ile obfuscate edilerek Play'e gönderilir; backend aynı değeri fiş yanıtında doğrular ve başka JOYO hesabına ait fişi reddeder.
- Play satın alma doğrulama endpoint'i: `POST /api/v1/billing/play/verify`.
- Abonelik olay endpoint'i: `POST /api/v1/billing/play/rtdn`.

## 20 maddelik deneme kapısı

### Google ile giriş — 1–8

1. Google Cloud Console'da JOYO için doğru Cloud projesini seçin.
2. OAuth consent screen / Google Auth Platform marka ve kullanıcı erişim ayarlarını tamamlayın; deneme hesaplarını test kullanıcılarına ekleyin (uygulama yayın durumuna göre).
3. Android OAuth istemcisini `com.aistudio.karsima.mxtqzp` ve ilgili debug/release SHA-1/SHA-256 imzalarıyla kaydedin.
4. Aynı Cloud projesinde **Web application OAuth client** oluşturun; Web Client ID'yi kopyalayın. Android kodunda Android Client ID değil, bu Web Client ID kullanılmalıdır.
5. `GOOGLE_WEB_CLIENT_ID` değerini Android AI Studio Secrets / Gradle secrets alanına ve backend hosting secrets alanına aynı şekilde girin.
6. Backend'de `GOOGLE_WEB_CLIENT_ID` ayarlı değilken Google girişinin `503 GOOGLE_SIGN_IN_NOT_CONFIGURED` ile güvenli biçimde kapandığını doğrulayın.
7. Uygulamanın önce backend'e ID token gönderdiğini; mevcut Google hesabının gereksiz yere doğum tarihi/KVKK formuna düşmeden giriş yaptığını doğrulayın.
8. Yeni Google hesabında backend'in 428 kayıt ayrıntısı yanıtı verdiğini, doğum tarihi ve KVKK onayından sonra 18+ kontrolünün uygulandığını doğrulayın. Aynı e-postanın farklı Google subject ile eşleşmesi halinde girişin güvenlik nedeniyle reddedildiğini test edin.


### Google Play Billing — 9–16

9. Play Console'da uygulamanın package name değerinin tam olarak `com.aistudio.karsima.mxtqzp` olduğunu doğrulayın. Mevcut Play uygulaması farklı paket kimliğindeyse bu ayarı değiştirmek yerine önce paket kimliği kararını verin.
10. Üç jeton paketini **one-time product** olarak, iki JOYO PLUS planını **subscription** olarak oluşturun; kimlikleri yukarıdaki sözleşmeyle birebir eşleştirin.
11. Aboneliklerin her biri için etkin aylık base plan ve uygun ülke/bölge fiyatı ekleyin; aktif teklif yoksa uygulama satın almayı açmaz.
12. Google Cloud projesinde **Google Play Developer API**'yi etkinleştirin ve ayrı bir hizmet hesabı oluşturun.
13. Hizmet hesabını Play Console > Kullanıcılar ve izinler bölümünden davet edin; satın alma doğrulama için gerekli finansal veri/sipariş görüntüleme ve sipariş/abonelik yönetme izinlerini verin. JSON anahtarını yalnızca backend secret manager'a koyun.
14. Backend secrets içine `GOOGLE_PLAY_PACKAGE_NAME=com.aistudio.karsima.mxtqzp` ve `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` değerlerini girin. JSON dosyasını GitHub'a veya Android APK'ya koymayın.
15. Uygulamayı Internal testing kanalına yükleyin; lisans test kullanıcılarını ekleyip Play Store opt-in bağlantısından kurun. Sideload edilen sıradan debug APK ile gerçek Play ödeme akışını varsaymayın.
16. Lisans testinde başarılı jeton alımını, abonelik alımını, iptal edilen ödeme akışını, bekleyen ödemeyi, uygulama yeniden açıldığında bekleyen satın alımın yeniden sorgulanmasını, aynı fişin ikinci kez kredi vermemesini, 408/425/429/5xx yanıtlarında aynı fişin aynı idempotency anahtarıyla yeniden denenmesini, başka JOYO hesabına ait fişin reddedilmesini ve abonelik otomatik yenileme durumunun Play verisiyle eşleşmesini deneyin.

### Abonelik olayları ve denetim — 17–20

17. Google Cloud Pub/Sub'da RTDN topic oluşturun; Play Console'da aynı topic'e gerçek zamanlı geliştirici bildirimlerini bağlayın.
18. Pub/Sub push subscription'ı OIDC token ile koruyun; audience ve service account e-posta değerlerini `GOOGLE_PLAY_RTDN_PUSH_AUDIENCE` ve `GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL` olarak backend secrets'a girin.
19. Abonelik yenileme/iptal/süre sonu olaylarının RTDN ile backend'e ulaştığını ve VIP süresinin Google Play Developer API'den yeniden okunarak güncellendiğini doğrulayın.
20. Test siparişlerinde tekrar fiş, farklı kullanıcıya ait token, yanlış ürün/paket adı, iptal/iade ve eşleşmeyen voided purchase senaryolarını kontrol edin. Coin-pack voided purchase otomatik geri alınmaz; eşleşen kayıt yetkili yönetici tarafından manuel reconciliation ile işlenir. VIP iadesi/itiraz otomasyonu ve banka ödemesi entegrasyonu mevcut kapsamda tamamlanmış değildir.

## Backend ve Android bağlantı değerleri

Backend secret manager:
- `GOOGLE_WEB_CLIENT_ID`
- `GOOGLE_PLAY_PACKAGE_NAME`
- `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`
- RTDN kullanıldığında: `GOOGLE_PLAY_RTDN_PUSH_AUDIENCE`, `GOOGLE_PLAY_RTDN_PUSH_SERVICE_ACCOUNT_EMAIL`
- RTDN migration'ları, veritabanı yedeği ve kontrollü migration incelemesi tamamlanmadan push aboneliğini etkinleştirmeyin.

Android build secrets:
- `GOOGLE_WEB_CLIENT_ID`
- `KARSIMA_API_BASE_URL` — gerçek HTTPS backend adresi; placeholder veya HTTP production adresi kullanılamaz.

## Firebase Cloud Messaging (Google push) — ayrıca bağlanacak

- Firebase projesinde Android uygulamasını tam application ID `com.aistudio.karsima.mxtqzp` ile kaydedin ve `google-services.json` dosyasını `app/google-services.json` konumuna ekleyin. Dosyanın repo politikasına göre gizli tutulmasını sağlayın; servis hesabı anahtarını bu dosyaya koymayın.
- Backend secret manager'a aynı Firebase projesi için `FIREBASE_PROJECT_ID`, FCM gönderme yetkili servis hesabının `FIREBASE_SERVICE_ACCOUNT_JSON` değeri ve 32-byte base64 `FCM_TOKEN_ENCRYPTION_KEY` girilmelidir.
- FCM kaynak kodu var; gerçek Firebase projesi, Android config, backend secrets, Prisma migration ve cihazlar arası push teslimi henüz doğrulanmadı. Detaylar: `docs/FCM_ANDROID_SETUP.md`.

## İlk deneme sırası

1. Önce backend'i test ortamında ayağa kaldırın, migration'ları kontrollü uygulayın ve `/health/ready` sonucunu doğrulayın.
2. Android'e HTTPS `KARSIMA_API_BASE_URL` ve Web Client ID verip debug APK oluşturun.
3. E-posta kayıt/giriş, Google giriş, e-posta doğrulama ve token yenilemeyi deneyin.
4. Play Internal testing build'i ve lisans test kullanıcısıyla ödeme senaryolarını deneyin.
5. Başarılı/başarısız test kanıtlarını kaydetmeden gerçek kullanıcılara ücretli ürün açmayın.

## Henüz doğrulanmamış olanlar

- Bu plan kaynak kod değişikliği değildir; Google Cloud / Play Console ayarları kullanıcı/operatör hesabı erişimi gerektirir.
- Bu depoda bu oturumda Gradle derlemesi, backend TypeScript build'i, Prisma migration uygulaması veya gerçek Google test satın alımı çalıştırılmadı.
- Android cüzdanın oda hediyesi ve tüm ekonomi akışlarıyla uçtan uca sunucu otoritesine taşınması ayrı bir release gate'tir.
