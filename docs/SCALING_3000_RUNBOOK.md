# JOYO — 3,000 eşzamanlı kullanıcı ölçeklendirme planı

## Hedef ve varsayımlar

İlk hedef 3.000 eşzamanlı çevrimiçi kullanıcıdır. Başlangıç kapasite modelinde bunların 300–600'ünün aynı anda sesli odalarda bulunduğu varsayılır. Bu oran ölçülmüş üretim verisi değildir; yük testleriyle doğrulanmalıdır. 3.000 eşzamanlı sesli katılımcı ayrı bir kapasite ve maliyet çalışması gerektirir.

## Mevcut kod tabanı

- Android istemcisi Kotlin/Jetpack Compose'dur.
- API Node.js 22, Fastify ve Prisma kullanır.
- Kalıcı veri PostgreSQL'dedir.
- Sesli oda medyası LiveKit üzerinden taşınır.
- Prisma migration dizininde başlangıç ve devam migration'ları bulunmaktadır.
- API, yapılandırılmış `REDIS_URL` üzerinden ioredis ile dağıtık rate-limit deposunu kullanabilir. Oda presence/event fanout ise henüz Redis üzerinden uygulanmış değildir.
- Android oda katılımcı listesi için polling kullanır; gerçek zamanlı olay altyapısı tamamlanmış değildir.

## Eklenen deployment iskeleti

- `backend/Dockerfile.production`: API imajı; şema değişikliği yapmaz ve başlangıçta `db push` çalıştırmaz.
- `backend/deploy/compose.yaml`: PostgreSQL, Redis, API, ayrı migration görevi ve Caddy reverse proxy.
- `backend/deploy/Caddyfile`: API alan adı için HTTPS reverse proxy.
- `backend/deploy/.env.production.example`: sır içermeyen ortam değişkeni şablonu.

Gerçek sunucuda `.env.production` oluşturulmalı ve yalnızca sunucuda tutulmalıdır. Örnek dosyadaki değerler kullanılabilir parola değildir. Compose, veritabanı URL'sini parola ile birleştirdiği için DB ve Redis parolalarını URL-safe hex olarak üretin: `openssl rand -hex 32`. Her değişken için farklı bir değer kullanın.

## Önemli sınırlamalar

1. Fastify rate-limit Redis üzerinden ortak sayaç kullanacak şekilde bağlanmıştır. Oda presence/event fanout henüz Redis'e bağlanmamıştır. Bu tamamlanmadan çoklu API örneğinde oda katılımcı durumunu ve olaylarını tutarlı dağıttığımızı varsayamayız.
2. Compose başlangıçta tek API örneği çalıştırır. Çoklu API örneğine geçiş, dağıtık rate-limit, ortak presence/event fanout ve bağlantı davranışı tamamlandıktan sonra yapılmalıdır.
3. LiveKit medya sunucuları bu compose dosyasında çalıştırılmaz. LiveKit Cloud veya ayrı, Redis destekli LiveKit dağıtımı seçilmelidir. UDP medya portları, bant genişliği ve oda başına katılımcı sınırları ayrıca planlanmalıdır.
4. Tek PostgreSQL örneği ilk aşama içindir; yüksek erişilebilirlik, replikasyon ve PITR yedekleme daha sonraki üretim gereksinimleridir.
5. Bu dosyalar henüz Docker/Compose üzerinde çalıştırılmamış veya gerçek sunucuda doğrulanmamıştır.
6. `backend/package-lock.json` depoda bulunmadığından Docker imajı `npm install` ile bağımlılık aralıklarını build anında çözer. Üretim öncesi lockfile üretilip depoya eklenmeli ve imaj `npm ci` ile sabitlenmelidir.

## Migration prosedürü

Üretim veritabanında `prisma db push` kullanmayın. Önce yedek alın, migration'ları kod incelemesinden ve staging testinden geçirin, ardından tek seferlik migration görevi çalıştırın:

```bash
docker compose -f backend/deploy/compose.yaml --env-file backend/deploy/.env.production build
docker compose -f backend/deploy/compose.yaml --env-file backend/deploy/.env.production up -d postgres
docker compose -f backend/deploy/compose.yaml --env-file backend/deploy/.env.production --profile ops run --rm migrate
docker compose -f backend/deploy/compose.yaml --env-file backend/deploy/.env.production up -d api caddy
```

Bu komutlar yalnızca örnek prosedürdür; kullanıcı onayı olmadan çalıştırılmamalıdır. Mevcut veritabanında migration geçmişi varsa önce `prisma migrate status` ile durum kontrol edilmeli ve yedek doğrulanmalıdır.

## 3.000 kullanıcıya giden uygulama sırası

### Aşama 1 — Uygulama altyapısı
- Redis istemcisi ve bağlantı yaşam döngüsü.
- Dağıtık rate-limit deposunun staging ve yük testleriyle doğrulanması.
- Oda presence ve event fanout.
- WebSocket bağlantı kimlik doğrulaması, heartbeat ve yeniden bağlanma.
- API'nin stateless davranışının doğrulanması.

### Aşama 2 — Veri ve operasyon
- Prisma bağlantı havuzu değerlerinin gerçek sorgu yüküyle ayarlanması.
- Yavaş sorgu ve bağlantı havuzu metrikleri.
- Otomatik PostgreSQL yedekleme ve geri yükleme tatbikatı.
- Merkezi log, hata izleme ve alarm.

### Aşama 3 — Sesli oda
- LiveKit oda/katılımcı dağıtımı.
- Medya sunucusu CPU, ağ, paket kaybı ve gecikme ölçümü.
- Beklenmeyen kopma ve oda boşaltma testleri.

### Aşama 4 — Yük testi
Kademeler: 100, 500, 1.000, 2.000 ve 3.000 çevrimiçi istemci.
Her kademede oda keşfi, odaya giriş/çıkış, mesajlaşma, roster olayları, token yenileme ve sesli oda katılımcı profilleri ölçülmelidir.

Kabul metrikleri (hedef, ölçüm sonucu değildir):
- API p95 gecikmesi: normal okuma uçlarında 300 ms altı hedef.
- API hata oranı: %1 altı hedef.
- Oda olaylarının istemciye ulaşma gecikmesi: p95 1 saniye altı hedef.
- API örneği kaybında hizmetin devam etmesi.
- PostgreSQL bağlantı havuzu tükenmesi ve Redis kesintisi senaryolarında kontrollü toparlanma.
- Ses kalitesi: gerçek cihazlarda gecikme, jitter ve paket kaybı ölçümü.

## Yayına çıkış kapıları

- [ ] Docker image build başarılı.
- [ ] Prisma validate ve migration status başarılı.
- [ ] Migration staging ortamında uygulanıp geri yükleme denendi.
- [ ] API health ve readiness kontrolleri ayrıldı.
- [ ] Redis tabanlı dağıtık rate-limit test edildi.
- [ ] Redis tabanlı oda presence/event fanout test edildi.
- [ ] Android gerçek cihaz giriş/çıkış ve yeniden bağlanma testleri geçti.
- [ ] 3.000 istemci yük testi raporu mevcut.
- [ ] LiveKit medya kapasitesi test edildi.
- [ ] Yedekleme geri yükleme tatbikatı geçti.
- [ ] Güvenlik ve gizli kimlik kontrolleri geçti.

## Bu commit'in kapsamı

Bu değişiklikler yalnızca kod deposuna dağıtım iskeleti ve çalışma planı ekler. Sunucu oluşturmaz, DNS değiştirmez, migration çalıştırmaz, canlı veritabanına bağlanmaz ve 3.000 kullanıcı kapasitesini kanıtlamaz.
