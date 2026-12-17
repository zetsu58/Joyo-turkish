# JOYO — Profesyonel kalite denetimi

Denetim tarihi: 2026-12-17  
Depo: zetsu58/Joyo-turkish / main  
Kapsam: kaynak kodu ve mevcut proje belgeleri; bu belge fiziksel cihaz testi veya yayın onayı değildir.

## Yönetici özeti

JOYO'nun ürün kapsamı geniş: Kotlin + Jetpack Compose istemci, Fastify/TypeScript API, Prisma/PostgreSQL, LiveKit ses altyapısı, sosyal akış, cüzdan ve ajans modülleri. Ancak ekran/endpoint varlığı üretim işlevselliğini kanıtlamaz. Mevcut belgeler Android ve backend derlemesinin, Prisma doğrulamasının, canlı API testlerinin ve iki cihazlı ses testlerinin henüz çalıştırılmadığını açıkça belirtiyor.

**Genel karar: üretime hazır değil.** Öncelik yeni özellik eklemek değil; güvenlik, gerçek zamanlı tutarlılık, finansal doğruluk, hata toparlama ve test kanıtlarını tamamlamaktır.

## Görsel kalite ve etkileşim standardı

Google Play / Android kalite ölçütleriyle karşılaştırıldığında aşağıdaki kriterler tüm ana ekranlarda zorunlu kabul edilmelidir:

- 360 dp dar ekran, büyük ekran, farklı ekran yoğunlukları ve sistem font ölçeklerinde taşma olmaması.
- Dokunma hedefleri en az 48 dp; küçük metinde en az 4.5:1, büyük metin ve grafiklerde en az 3:1 kontrast.
- İkon-only kontrollerde anlamlı TalkBack açıklaması; dekoratif görsellerin erişilebilirlik ağacını kirletmemesi.
- Yükleniyor, boş, hata, çevrimdışı, tekrar dene ve işlem başarılı durumlarının her ekranda tasarlanması.
- Kart, rozet, ikon, tipografi, boşluk, köşe yarıçapı ve animasyonların ortak tasarım token'larıyla yönetilmesi; ekranlar arasında rastgele stil farkı olmaması.
- Görsel ağırlığı yüksek odalarda katılımcı avatarları, koltuklar, isim/rozet ve moderasyon aksiyonları küçük ekranlarda üst üste binmemeli. Gizli kullanıcı adı, profil bağlantısı veya gerçek hesap kimliği üzerinden açığa çıkmamalı.
- Coin Bank ve ajans ekranlarında bakiye, stok, bekleyen işlem ve tamamlanan işlem birbirinden görsel olarak ayrılmalı; tutarlar ve işlem geçmişi sunucu cevabına dayanmalı.

Kaynak kodu taraması tek başına uygulamanın gerçek piksel kalitesini, animasyon akıcılığını veya cihazdaki taşmaları doğrulayamaz. Bunun için güncel APK'nın gerçek cihaz ekran kayıtları ve ekran görüntüleri gerekir.

## Kritik bulgular — P0

### 1. Gerçek zamanlı oda katılımcı listesi ve olay akışı eksik
Mevcut Android LiveKit entegrasyonu kullanıcının kendi koltuk/rol yetkisini periyodik yeniliyor. Bu, diğer katılımcıların katılma/ayrılma, mikrofon durumu, koltuk değişimi ve moderasyon olaylarını bütün cihazlarda anlık ve tutarlı göstermeye yetmez.

Gerekli düzeltme:
- Oda olayları için doğrulanmış WebSocket/realtime kanal veya LiveKit participant event + sunucu olay kaynağı.
- Sunucu otoriter roster: opaque participant ID, görünen ad, rol, seatIndex, hidden flag (yalnızca maskelenmiş sunum), mic publish state.
- Join/leave/promote/demote/mute/kick/host-transfer olayları sürümlü ve idempotent olmalı.
- Bağlantı kopunca REST snapshot ile state reconciliation; yeniden bağlanınca eski yetkiler kesinlikle geri gelmemeli.
- Gizli kullanıcı için tüm oda API'lerinde gerçek username/userId sızıntısı test edilmeli.

### 2. Gizli kimlik API seviyesinde uçtan uca kanıtlanmamış
LiveKit token'ında room-scoped opaque identity kullanımı mevcut. Buna rağmen roadmap, tüm room-facing API yanıtlarında gizli kullanıcı maskelemesinin ve otomatik reconnect davranışının henüz test edilmediğini belirtiyor. Tek bir endpointteki maskeleme yeterli değildir.

Gerekli düzeltme:
- Oda listesi, roster, chat, hediye, istek kuyruğu, moderasyon, bildirim ve log payload'larında veri sızıntısı testleri.
- Gizli kimlik aç/kapat işlemi sırasında mevcut LiveKit oturumunun güvenli yenilenmesi.
- Host/moderatör aksiyonları gerçek kullanıcı kimliğini arayüzde göstermeden opaque iç kimliğe bağlanmalı.

### 3. Ses yetkisi ve oda yaşam döngüsü
20 saniyelik yetki/koltuk sorgulaması geçici tutarlılık sağlar; anlık rol iptali garantisi değildir. Heartbeat/ghost member temizliği ve LiveKit webhook tabanlı oturum muhasebesi eksik.

Gerekli düzeltme:
- Sunucu tarafında anlık publish revoke ve participant removal.
- Heartbeat/TTL ile çöken istemcilerin koltuklarının serbest bırakılması.
- LiveKit webhook imza doğrulama, duplicate event deduplication, süre hesaplama ve oda kapatma uzlaştırması.
- 2–3 cihazla aynı anda katılma, kapasite sınırı, host ayrılması, ağ kesintisi ve tekrar bağlanma testleri.

### 4. Finansal işlemler ve Coin Bank
Cüzdan ve bazı ödeme/hediye ledger altyapıları var; ancak Coin Bank dealer/stock ve admin review ekranları eksik. Ajans komisyonlarında tarihsel üyelik snapshot ve geç gelen hediye düzeltmeleri de muhasebe riski olarak belgelenmiş.

Gerekli düzeltme:
- Coin Bank stok hareketleri için değiştirilemez, kaynak belge bağlantılı hareket defteri ve tam sayfalama/export.
- Her kredi/debit için idempotency key, atomik stok + cüzdan + ledger transaction ve reconciliation.
- Ajans komisyonunu dönem kapanışında tarihsel üyelik snapshot'ı ile hesaplama; geç gelen hediye/iptal düzeltme akışı.
- Gerçek ödeme sağlayıcısı mutabakatı olmadan Coin Bank satışını veya nakit çekimi aktif etme.
- Android UI'da yalnızca sunucu bakiyesi göster; yerel demo/fallback bakiyesi gösterme.

## Yüksek öncelikli bulgular — P1

- **Sosyal güvenlik:** kalıcı engelleme, rapor inceleme kuyruğu, itiraz, spam/rate-limit, DM okuma/yazma yetkisi ve Moment görünürlük kuralları uçtan uca tamamlanmalı.
- **Medya:** S3/R2 anahtarları yapılandırılmalı; dosya türü/boyutu yanında gerçek içerik doğrulama, zararlı içerik tarama, orphan cleanup, CDN/cache ve imzalı URL yenileme test edilmeli.
- **Ajans:** aile sohbeti Android ekranı, realtime teslimat, rapor/silme/retention; bayi ve admin stok onay ekranları tamamlanmalı.
- **Bildirim:** push token kaydı, mesaj/istek/oda daveti bildirimleri, deep link ve kullanıcı tercihleri.
- **Kimlik doğrulama:** hesap silme, token rotation, cihaz oturumu iptali, e-posta doğrulama ve KVKK rıza akışları test edilmeli.
- **Gözlemlenebilirlik:** crash/ANR raporu, API correlation ID, structured logs, latency/error dashboard ve hassas veri redaksiyonu.
- **Performans:** Release + R8 profilinde cold start, feed scroll, oda açılışı ve resim listesi ölçülmeli; Baseline Profile ve Compose recomposition/Perfetto izleriyle optimize edilmeli.

## P2 — ürün kalitesi ve farklılaşma

- Canlı altyazı/çeviri: yalnızca açık rıza ile ve oda bazında kapatılabilir.
- Host co-host / zamanlanmış konuşmacı sırası ve güvenli host devri.
- İlgi alanı ve dil tabanlı oda keşfi, arama ve etiketler.
- Profilde sabitlenmiş Moment, kazanılmış rozetler ve gizlilik kontrollü ziyaretçi ayarları.
- Erişilebilirlik: canlı altyazı, büyük kontrol modu, azaltılmış hareket, TalkBack iyileştirmeleri.
- Güvenli oda modu: yavaş mod, takipçi kısıtı, yeni hesap kısıtı ve geçici oda kilidi.

## Test ve çıkış kapıları

Aşağıdakiler kanıtlanmadan sürüm yayınlanmamalı:
1. `./gradlew :app:assembleDebug`, `./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug`.
2. Backend `npm run db:validate` ve `npm run build`.
3. Migration'ların kontrollü veritabanında uygulanması ve rollback/backup planı.
4. İki/üç fiziksel cihazla ses, Bluetooth, arka plan, bağlantı kopması, host ayrılması ve yetki iptali testleri.
5. Play Billing lisans testi, satın alma iptali/voided purchase, hediye ve Coin Bank mutabakat testleri.
6. OWASP MASVS/MASTG temelinde mobil güvenlik testi.
7. 7 dil, açık/koyu tema, 360 dp, büyük font, TalkBack ve 48 dp hedef denetimi.
8. Play Store Data safety, yaş derecelendirmesi, gizlilik/KVKK metinleri ve içerik moderasyon prosedürü.

Her test kaydında cihaz modeli, Android sürümü, uygulama sürümü, tarih, sonuç ve hata bağlantısı bulunmalı. Checklist kutusunun işaretli olması test kanıtı değildir.

## Öğrenme kaynakları — makale ve video

### Resmî makaleler / standartlar
- Android Core App Quality: https://developer.android.com/docs/quality-guidelines/core-app-quality
- Android Technical Quality: https://developer.android.com/quality/technical
- Jetpack Compose Performance: https://developer.android.com/develop/ui/compose/performance
- Compose Best Practices: https://developer.android.com/develop/ui/compose/performance/bestpractices
- OWASP MASVS: https://mas.owasp.org/MASVS/
- OWASP MASTG: https://mas.owasp.org/MASTG/
- LiveKit Android SDK: https://docs.livekit.io/home/client/connect/

### Videolar
- Android Developers — Outperform yourself in Compose (Perfetto, recomposition tracing, stability): https://www.youtube.com/watch?v=t5ujT_o8qj0
- NowSecure — OWASP MASVS and MASTG Explained: https://www.youtube.com/watch?v=3DW14eEOvn0

Önerilen sıra: önce Compose performans videosu ve Android kalite rehberi; sonra MASVS/MASTG; ardından LiveKit bağlantı/participant event dokümantasyonu. Bunlar JOYO'nun kullandığı Kotlin/Compose, LiveKit ve güvenlik alanlarıyla doğrudan ilişkilidir.

## Bu denetimin sınırları

Bu incelemede kaynak kodu ve mevcut proje belgeleri okundu; internet kaynakları karşılaştırma için kullanıldı. Android/TypeScript derlemesi, Prisma doğrulaması, veritabanı migration'ı, canlı servis çağrısı, APK çalıştırma, fiziksel cihaz veya ekran görüntüsü incelemesi yapılmadı. Bu nedenle burada “düzeltildi” denilen bir konu ancak ilgili commit ve test kanıtı oluştuğunda tamamlandı sayılmalıdır.


## 2026-12-17 uygulama ilerleme kaydı

Bu denetimden sonra oda katılımcı listesi için ilk güvenli API katmanı eklendi:

- `GET /api/v1/rooms/:roomId/participants` yalnızca odaya kayıtlı üyeye açık.
- Yanıtta gerçek `userId` yerine oda kapsamlı HMAC tabanlı `participantKey` kullanılıyor.
- Gizli kimlikte görünen ad `Gizli Kişi`; normal kullanıcı adı gizli modda yanıtlanmıyor.
- Engellenen oda üyeleri, karşılıklı engelleme ilişkisi olan kullanıcının roster yanıtından çıkarılıyor.
- Android Retrofit DTO/API sözleşmesi ve repository üzerinden roster alma fonksiyonu eklendi.

İlgili commitler: `4613109`, `09482e9`, `850d3e0`, `1749f00`.

**Henüz tamamlanmayan kısım:** Bu roster verisi henüz oda ekranının state akışına bağlanmadı; LiveKit participant event'leri, periyodik snapshot uzlaştırması ve promote/demote işlemlerinde gerçek kullanıcı ID'sini istemciye açmadan opaque participant key çözümlemesi ayrıca tamamlanmalı. Bu nedenle bu commitler gerçek zamanlı roster özelliğinin tamamlandığı anlamına gelmez. Derleme ve API testleri de çalıştırılmadı.

## 2026-12-17 implementation progress — remote room roster

- Connected the privacy-safe `GET /api/v1/rooms/:roomId/participants` response to Android room state.
- The active and minimized room now refreshes the server roster every 12 seconds; the refresh job is cancelled and roster state cleared when the user leaves.
- The participants sheet uses the server roster when it has been fetched, including a valid empty roster, and shows only display name, role, and seat number. The UI does not use or expose the opaque `participantKey` as a user ID and does not attach moderation actions to it.
- Existing local roster remains a fallback until the first server snapshot arrives or when the app is in offline preview mode.
- This is periodic snapshot reconciliation, not a real-time event stream. LiveKit participant events, server-pushed role/mute/seat changes, secure moderation action identifiers, reconnect recovery, and token refresh remain outstanding.
- Verification: GitHub file writes were re-fetched and SHA-verified. No Gradle build, Kotlin compile, unit test, backend integration test, APK install, or physical-device test was run. Production readiness is not established.
- Follow-up correction: the server roster now preserves the `MODERATOR` role instead of collapsing it into `LISTENER`; the Android participant sheet labels and visually distinguishes moderators. This is role display only; it does not grant new server privileges.


## 2026-12-17 takip düzeltmesi — oda moderasyon yanıtları

- Katılımcı listesi, konuşmacı yükseltme ve konuşmacı indirme yanıtları aynı oda-kapsamlı HMAC `participantKey` üreticisini kullanıyor.
- Promote/demote başarı yanıtlarından ham `targetUserId` kaldırıldı. Böylece bu aksiyonların cevabı gizli kullanıcının hesap UUID'sini istemciye geri sızdırmıyor.
- Yetkilendirme hâlâ sunucu tarafında oda sahibi kontrolüne dayanıyor; istemciden gelen hedef UUID'si bu aşamada istek sözleşmesinde duruyor. Opaque anahtar ile hedef çözümleme ve Android moderasyon akışı henüz uçtan uca bağlanmış değildir.
- Kaynak değişikliği GitHub `main` dalına yazıldı ve yeniden okunarak doğrulanmalıdır. Backend derlemesi, otomatik test veya cihaz testi bu değişiklik için çalıştırılmış sayılmaz.


## 2026-12-17 takip düzeltmesi — opaque moderasyon hedefi

- Promote/demote endpoint'leri artık `participantKey` kabul ediyor; anahtar sunucuda aynı oda ve üye kümesi içinde HMAC ile doğrulanıp gerçek üye kaydına çözülüyor.
- Anahtar karşılaştırması `timingSafeEqual` ile yapılıyor; geçersiz veya odada bulunmayan anahtar `ROOM_MEMBER_NOT_FOUND` döndürüyor.
- Mevcut Android akışını kırmamak için `targetUserId` geriye dönük uyumluluk seçeneği olarak kaldı. Her istekte bu iki alandan tam olarak biri gönderilmek zorunda.
- Android istek DTO'su artık `participantKey` alanını taşıyabiliyor. Mevcut konuşmacı istek kuyruğu ve koltuk yönetimi çağrıları hâlâ UUID yolunu kullanıyor; gerçek istemci akışında opaque anahtara geçiş ayrıca bağlanmalı.
- Değişiklikler GitHub `main` dalına yazıldı. Derleme ve test sonucu değildir.
## 2026-12-17 takip düzeltmesi — Android opaque moderasyon entegrasyonu

Bu turda Android konuşmacı kuyruğu ve koltuk yönetimi, opaque katılımcı anahtarını uçtan uca kullanacak şekilde bağlandı:

1. Backend'e `POST /api/v1/rooms/:roomId/participants/key` eklendi. Oda sahibi veya atanmış moderatör, odanın üyesi olan hedef hesabın oda kapsamlı anahtarını alabilir; yanıt hesap UUID'sini içermez.
2. Moderasyon yetkisi backend'de oda üyeliğindeki `MODERATOR` rolüyle doğrulanır. İstemcinin yerel rol beyanı yetki kaynağı değildir.
3. Oda kapatma endpoint'i yalnızca oda sahibine açık bırakıldı; moderatör yetkisi oda kapatma yetkisine genişletilmedi.
4. Android tarafına katılımcı anahtarı çözümleme istek/yanıt DTO'ları eklendi.
5. Retrofit promote/demote çağrıları artık sunucunun JSON onay yanıtını ve atanan koltuk bilgisini okuyacak şekilde tipli yanıt kullanıyor.
6. Repository, yerel hedef hesabı API'ye doğrudan promote/demote hedefi olarak göndermek yerine önce oda kapsamlı `participantKey` alıyor.
7. Konuşmacı isteği onayı ve koltuktan indirme istekleri artık `participantKey` gönderiyor; promote yanıtındaki koltuk numarası yerel hedef koltukla karşılaştırılıyor.
8. Konuşmacı isteği onaylanmadan önce isteğin aynı odaya ait ve `PENDING` durumda olduğu kontrol ediliyor.

**Sınırlar ve doğrulama:** GitHub `main` üzerindeki dört dosya yeniden okunarak SHA düzeyinde doğrulandı. Backend/Android derlemesi, birim veya entegrasyon testleri, gerçek API çağrısı ve cihaz testi çalıştırılmadı. Konuşmacı isteği durumunda eşzamanlı çift onay/race-condition koruması ayrıca test edilmelidir. Canlı ortamda moderatörlük yetkisi ve LiveKit izin senkronizasyonu doğrulanmadan üretim hazır kabul edilmemelidir.
## 2026-12-17 test hazırlığı — sesli oda sağlamlaştırma paketi

- Sesli oda leave, roster, token, opaque-key, promote ve demote uç noktalarına ayrı hız sınırları eklendi; join sınırı korunuyor.
- Promote: zaten koltukta olan kullanıcı reddedilir; koltuk/rol yalnızca beklenen eski durum eşleşiyorsa değiştirilir; LiveKit hatasında geri alma da koşullu yapılır.
- Demote: koltukta olmayan kullanıcı reddedilir; durum geçişi koşullu yapılır; LiveKit hata telafisi yalnızca beklenen yeni durum hâlâ geçerliyse uygulanır.
- Android roster yenilemesi başarısızlıkta 12–60 saniye aralığında artan bekleme kullanır ve yeni oda yenilemesi başlarken eski oda listesini temizler.
- LiveKit yetki yenileme işi yeni oda için yeniden başlatılır; önceki oda için geç gelen yetki/bağlantı yanıtları yeni oda durumunu değiştiremez.
- Aktif odanın LiveKit bağlantısı kopmuşsa istemci yeni sunucu token'ı alarak yeniden bağlanır ve roster/yetki senkronizasyonunu başlatır.
- 15 senaryolu staging kontrol listesi `docs/VOICE_ROOM_SMOKE_TEST.md` dosyasına eklendi.

**Doğrulama sınırı:** Değişiklikler GitHub `main` dalına yazıldı; backend, Android ViewModel, readiness, audit ve smoke-test dosyaları yeniden okunarak içerik/SHA düzeyinde doğrulandı. Bu turda build, test, migration, deploy, gerçek LiveKit çağrısı veya fiziksel cihaz denemesi yapılmadı.