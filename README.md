# Muani Exchange

Exchange aset digital yang bisa dipasang sendiri. Muani menyediakan antarmuka ID/EN, data pasar, Spot dengan matcher lokal, Futures dengan margin USDT bersama, serta saldo dan transfer internal berbasis ledger MySQL. TradFi menampilkan grafik dan kuotasi referensi HTX untuk emas, perak, EUR/USD, GBP/USD, dan USD/JPY; tidak mengirim order CFD.

**[Buka demo live — muani.rasio.ai](https://muani.rasio.ai/)** · Grafik dan data pasar bisa dilihat tanpa login.

## Screenshot desktop

### Market

![Halaman Market Muani dengan daftar aset dan harga dalam IDR](docs/screenshots/market-desktop.png)

### Futures BTC/USDT

![Grafik candlestick, volume, dan buku order Futures BTC/USDT di Muani](docs/screenshots/futures-desktop.png)

Screenshot diambil tanpa login dengan snapshot data pasar publik.

## Struktur repo

| Direktori | Isi |
|---|---|
| `muani-web/` | Frontend Muani, aset, dan lockfile |
| `backend/` | Layanan akun, pasar, Spot, Futures, katalog OTC, dan registry Java |
| `database/` | Skema, katalog instrumen, dan bootstrap akun pada database baru |
| `infra/` | Panduan build, konfigurasi runtime, dan contoh gateway Nginx |

## Instalasi

1. Siapkan database dan broker terisolasi. Ikuti [panduan database](database/README.md) untuk membuat satu akun biasa dengan saldo awal di ledger instalasi sendiri. Tidak ada kredensial bawaan, data akun, atau saldo demo yang disalin.
2. Ikuti [panduan build dan gateway](infra/README.md) serta [panduan menjalankan layanan](infra/runtime/README.md). Baseline yang diuji: JDK 8 dan 21, Node 24, MySQL 5.7, MongoDB 4.4, Redis, Kafka 2.8, dan Eureka. Dependensi legacy ini bukan rekomendasi untuk menjalankan produksi tanpa pembaruan dan isolasi.
3. Login dengan akun bootstrap. Saldo bootstrap hanya berlaku pada instalasi tersebut; bukan deposit on-chain atau klaim atas dana eksternal.

Registrasi publik, eksekusi CFD, deposit/withdraw on-chain, dan mutasi P2P tidak dibuka. Harga referensi dari luar bukan likuiditas pada buku Spot lokal. Program admin, agent, custody, Robot, Chat, Options, dan frontend lain tidak disertakan.

## Verifikasi

- **Debian 12:** build kedua reaktor Java dan frontend, 2 tes Java legacy, 36 tes frontend, dan pengecekan HTML awal Spot/Futures ID/EN lulus. Tes unit Boot 2 tidak dijalankan.
- **Runtime Debian terisolasi:** bootstrap MySQL baru, login, saldo ledger, transfer dua arah Spot↔Futures, serta pasang dan batal order limit Spot dengan refund lulus. Fill Spot, rollback/restart matcher, dan buka/tutup posisi Futures dengan harga uji telah dicek terpisah di lingkungan lokal, bukan bagian dari smoke Debian.
- **Pembaruan TradFi:** 37 tes frontend dan 6 tes Java pada reaktor Swap lulus. Grafik dan kuotasi kelima instrumen terverifikasi lewat HTTPS di demo. Aktifkan feed baca-saja dengan mengikuti [panduan runtime](infra/runtime/README.md).
- **Sebelum produksi:** uji pemulihan DB, broker, dan WAL dari backup serta pantau ruang penyimpanan. Jangan arahkan bootstrap ke database yang sudah dipakai atau menghapus WAL/offset saat restart.

## Lisensi dan aset

Kode didistribusikan di bawah [GNU AGPL v3](LICENSE). Jika menjalankan versi modifikasi melalui jaringan, ikuti kewajiban menyediakan source yang sesuai dengan versi yang dijalankan.

Ikon aset digital di `muani-web/public/assets/market-icons/` dan `muani-web/public/assets/market-coins/` serta badge provider adalah penanda pihak ketiga. Sebagian file ikon berasal dari katalog publik Bitget. Pencantuman tidak menyiratkan afiliasi, dukungan, atau pemberian hak atas merek dan karya pihak ketiga melalui AGPL. Tombol Google dan Apple bukan integrasi OAuth. Atribusi dan lisensi font Inter, IBM Plex Mono, dan Pulse ada di [OFL.txt](muani-web/public/assets/rasio/fonts/OFL.txt).
