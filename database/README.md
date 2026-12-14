# Menyiapkan database Muani (MySQL 5.7)

Gunakan skema dan bootstrap ini pada database kosong. Skrip ini membuat instalasi baru, bukan memigrasikan database atau saldo yang sudah ada.

Urutan:
1. Buat database kosong untuk instalasi lokal sendiri. Aktifkan SQL strict mode dan foreign key checks. Jalankan `01-schema.mysql57.sql`, lalu `02-catalog.mysql57.sql`. Katalog adalah definisi instrumen baru, bukan transaksi atau harga buatan. Sembilan listing Swap: empat perpetual kripto dan lima referensi CFD yang tidak menerima order baru.
2. Buat satu akun anggota biasa dari root repo: `python3 -I database/bootstrap.py "$(command -v mysql)" --port 33306 --database muani --user bootstrap_operator`. Gunakan akun DB operator instalasi baru yang dapat login lewat TCP loopback dengan izin DML dan `CREATE ROUTINE`, `ALTER ROUTINE`, `EXECUTE` pada skema `muani`. Jangan pakai akun runtime `muani_oss` untuk bootstrap. Perintah meminta input di terminal lokal, tanpa password bawaan. Saldo awal bisa diatur; default contoh **10.000 USDT Spot + 10.000 USDT Futures**. Pengulangan pada database yang sudah punya akun/ledger ditolak tanpa saldo ganda.
3. Sebelum menjalankan Swap, aktifkan `tm.futures.shared-usdt=true` sesuai marker di katalog. Saldo Futures tersimpan di pool USDT, bukan di dompet per kontrak. Ledger mencatat saldo awal dan transfer; bootstrap tidak membuat order, fill, iklan OTC, atau candle.

`spot_order_outbox` menyimpan perintah Spot baru dan cancel sebelum pengiriman ke Kafka. `spot_order_fill` menyimpan dua sisi fill bersama mutasi saldo dan ledger dalam satu transaksi MySQL. Riwayat fill lama dari MongoDB tidak diimpor.

`bootstrap.py` memerlukan TCP loopback, port eksplisit selain `3306`, dan nama database `muani` atau `muani_<suffix>`. Skrip menyimpan hash PBKDF2-HMAC-SHA256, bukan kata sandi. Untuk akses web, aktifkan `MUANI_AUTH_OPERATOR_ONLY=true` dan gunakan gateway yang tidak meneruskan rute registrasi dan perubahan kata sandi legacy.
