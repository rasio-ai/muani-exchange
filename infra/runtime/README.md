# Menjalankan layanan Muani

Build JAR sesuai [panduan build](../README.md). Jalankan perintah dari root repo ini. Gunakan JDK 8 untuk layanan Spring Boot 1.5 dan JDK 21 untuk matcher Spot (Spring Boot 2.7).

| Overlay | Port loopback | Jalur |
|---|---:|---|
| `service-registry.properties` | 37000 | `/eureka/` |
| `account-api.properties` | 26001 | `/uc` |
| `spot-market-service.properties` | 26002 | `/market` |
| `spot-trading-api.properties` | 26003 | `/exchange` |
| `spot-matching-engine.properties` | 26004 | `/monitor` (internal) |
| `swap-trading-service.properties` | 26005 | `/swap` |
| `otc-api.properties` | 26006 | `/otc` |

1. Siapkan instans loopback baru:
   - MySQL `33306`: impor skema dan katalog dari [panduan database](../../database/README.md) ke DB `muani`, pakai strict SQL mode dan InnoDB. Gunakan akun runtime `muani_oss` tanpa hak DDL.
   - Mongo `37017`: buat user `muani_oss` di DB autentikasi/data `muani_oss` dengan role `readWrite` pada DB itu. Gunakan akun provisioning; pada instans baru tanpa akun, inisialisasi user sebelum mengaktifkan autentikasi, dengan bind loopback dan tanpa membuka port ke jaringan. Aktifkan autentikasi sebelum menjalankan backend.
   - Redis `36379`: autentikasi wajib. Gunakan DB `1` yang sama untuk sesi lintas layanan. Siapkan `notify-keyspace-events Egx` dan izinkan Spring Session membacanya via `CONFIG GET`.
   - Kafka `39092`: gunakan broker terisolasi dengan advertised listener loopback, kompatibel dengan klien 0.10.2 dan 3.1. Baseline Kafka 2.8 memakai ZooKeeper loopback, `offsets.topic.replication.factor=1`, dan `auto.create.topics.enable=true` untuk topik lain. Sebelum layanan Java hidup, buat `muani-spot-command` dan `muani-spot-settlement` masing-masing **satu partisi**, replication factor `1`, `cleanup.policy=delete`, `retention.ms=-1`, `retention.bytes=-1`. Gunakan satu instans Spot API, matcher dan Market untuk outbox berurutan; jangan reset offset atau hapus WAL/ledger saat restart.
2. Isi `MUANI_DB_PASSWORD`, `MUANI_MONGO_PASSWORD`, `MUANI_REDIS_PASSWORD` melalui environment proses, bukan file atau argumen. Penggantian lokal opsional: `MUANI_DB_PORT`, `MUANI_MONGO_PORT`, `MUANI_REDIS_PORT`, `MUANI_KAFKA_PORT`, `MUANI_DB_NAME`, `MUANI_DB_USER`, `MUANI_STATE_DIR` (default `./database/data`). Gunakan direktori WAL tersendiri untuk matcher, simpan isinya saat restart, dan pertahankan `tm.futures.shared-usdt=true` sesuai marker katalog.
3. Dari root repo, jalankan satu proses per terminal atau unit service. Mulai registry; tunggu `curl -fsS http://127.0.0.1:37000/eureka/apps` berhasil. Mulai Market sebelum matcher, kemudian layanan lain. Gunakan fungsi Bash ini pada setiap terminal, dengan `JDK8_HOME` dan `JDK21_HOME` berisi path JDK absolut:

   ```bash
   start_muani() {
       local java="$1/bin/java" jar="$2" overlay="$3" runtime="file://$(pwd -P)/infra/runtime"
       "$java" -Dspring.session.redis.namespace=muani-oss -jar "$jar" \
         --spring.config.name=muani-oss \
         "--spring.config.location=$runtime/common.properties,$runtime/$overlay.properties"
   }
   # Contoh registry (terminal pertama):
   start_muani "$JDK8_HOME" backend/service-registry/target/cloud.jar service-registry
   ```

   | JDK | JAR relatif terhadap `backend/` | Nama overlay (tanpa `.properties`) |
   |---|---|---|
   | 8 | `service-registry/target/cloud.jar` | `service-registry` |
   | 8 | `spot-market-service/target/market.jar` | `spot-market-service` |
   | 21 | `spot-boot2/spot-matching-engine/target/exchange.jar` | `spot-matching-engine` |
   | 8 | `account-api/target/ucenter-api.jar` | `account-api` |
   | 8 | `spot-trading-api/target/exchange-api.jar` | `spot-trading-api` |
   | 8 | `swap-trading-service/target/contract-swap-api.jar` | `swap-trading-service` |
   | 8 | `otc-api/target/otc-api.jar` | `otc-api` |

   Periksa status `UP` di Eureka dan `"ready":true` dari `curl -fsS 'http://127.0.0.1:26004/monitor/book-digest?symbol=BTC%2FUSDT'` sebelum mencoba order. Flag namespace JVM harus sama untuk seluruh layanan berbagi sesi.

Gateway lokal harus menjaga origin tunggal. Rute STOMP WebSocket: `/market/market-ws/websocket` dan `/swap/swap-ws/websocket`. Jangan buka WS ke publik sebelum server membatasi klien ke topik pasar publik; upgrade HTTP saja tidak membatasi topik. Jangan buka registry, matcher, actuator, RPC kustodi, mutasi OTC, SMS atau CAPTCHA. Batasi egress proses ke loopback kecuali akses feed yang dipilih. Alamat bind saja tidak membatasi koneksi keluar. SMTP hanya diarahkan ke `127.0.0.1:21025`; biarkan tanpa relay atau gunakan penampung lokal tanpa penerusan.

Feed eksternal mati secara bawaan. Untuk data Spot referensi, set `tm.feed.htx-spot.enabled=true` pada Market dan izinkan HTTPS ke `api-aws.huobi.pro`. Untuk mark dan riwayat Futures kripto, contoh rute publik pada Swap: `tm.feed.bitget=BTC/USDT:BTCUSDT,ETH/USDT:ETHUSDT,LTC/USDT:LTCUSDT,SOL/USDT:SOLUSDT`. Izinkan HTTPS/WSS Swap hanya ke `api.bitget.com` dan `ws.bitget.com` untuk feed ini. Jangan tambahkan CFD ke rute mark. Swap tetap menolak order yang memerlukan harga saat mark tidak segar.

Untuk grafik dan kuotasi TradFi, aktifkan `tm.feed.tradfi-reference.enabled=true` pada Swap dan izinkan HTTPS keluar ke `api.hbdm.vn`. Gateway contoh menyediakan `GET /swap/reference/history` dan `GET /swap/reference/quote` untuk lima instrumen. Perubahan, high, dan low memakai jendela 24 jam yang berakhir pada candle 5 menit terakhir yang sudah ditutup. Turnover 24 jam diambil langsung dari HTX dalam USDT. Mark, bid/ask, dan statistik punya waktu dan batas umur sendiri. Kuotasi ini tidak mengubah rute `tm.feed.htx-swap`, mark matcher, order, atau ledger. Riwayat dibatasi 1.000 candle terakhir per interval.

Pada kegagalan settlement, Market berhenti sebelum ACK (`71`); matcher berhenti pada kesalahan WAL/matching/publish (`70`, `72`, `73`). Periksa log terisolasi, pulihkan DB/broker, hidupkan Market sebelum matcher. Jangan lewati pesan atau ubah saldo untuk memaksa proses berjalan. Pantau ruang disk untuk WAL dan data broker yang dipakai saat replay. Matcher menolak perintah baru ketika ruang WAL kurang dari 256 MiB. Tidak ada migrasi otomatis dari format WAL lama.

Pada Linux, kecualikan port broker `39092` dari rentang port sementara (`net.ipv4.ip_local_reserved_ports`), gabungkan dengan daftar host yang sudah ada. Saat broker mati, klien yang memakai port tersebut sebagai port sumber dapat menghalangi broker bind kembali. Pantau ruang disk; `No space left on device` dapat mematikan MongoDB dan Kafka sekalipun JVM aplikasi masih berjalan.

Cek konfigurasi tanpa build atau startup: `python3 -I infra/runtime/check-overlays.py`.
