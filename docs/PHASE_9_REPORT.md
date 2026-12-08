# Laporan Phase 9 · GATEL v2.0.0-rc.1

## Yang berjalan

GATEL Connected menyimpan data operasional di PostgreSQL. Admin server mengonfirmasi titik dan melihat presensi terpusat. Worker mendapatkan lokasi yang sama melalui Android dan menyelesaikan check-in, rute, aktivitas, dan checkout. Riwayat membuka foto privat dan provenance per tahap. Android tetap menjalankan GPS, CameraX, ML Kit, sensor, dan UI Phase 8. Package com.gatel.app tetap sama. APK memakai versionCode 4.

| Area | Implementasi |
| --- | --- |
| Backend | Express 5.1, TypeScript 5.9, Prisma 7.10.1 dan PostgreSQL 17.12, dengan npm lockfile |
| Data pusat | User, RefreshSession, Bootstrap, Location, Attendance, AttendanceEvidence, SensorSnapshot, Media, Activity, LocationLog, dan Operation |
| Sesi | Admin hanya melalui operator. Worker daftar melalui API. JWT akses, refresh rotation, penyimpanan digest dan Keystore Android |
| Bukti | Geofence server, JPEG privat, digest dihitung ulang, kebijakan satu wajah berdasarkan laporan ML Kit klien, idempotensi |
| Android | Retrofit/OkHttp, repository terhubung, SQLite terpisah untuk snapshot berlabel, pending operation dan antrean rute |
| Legacy | Database v3 dan foto lama tetap ada, tanpa migrasi identitas atau unggahan otomatis |
| Laporan | Filter periode, status, ketepatan waktu, dan pekerja untuk admin. CSV UTF-8 dengan proteksi formula |

## Hasil verifikasi

- Kedua migrasi diterapkan ke database PostgreSQL terisolasi. Bootstrap admin pertama berhasil pada database kosong dan pengulangan ditolak.
- 6 tes backend lulus, termasuk Supertest pada PostgreSQL, idempotensi paralel, rotasi dan reuse token, otorisasi lintas pekerja, foto privat dan orphan, rute dan laporan. npm audit --omit=dev melaporkan 0 kerentanan saat diperiksa.
- Build Android debug/release dan APK instrumentasi berhasil. 22 tes JVM dan 14 tes Android lulus. Lint debug 0 error, 28 warning, 1 hint. Lint release 0 error, 29 warning, 1 hint.
- Di emulator-5556, test Android terhubung memakai admin dan worker yang berbeda pada server Express yang sama. Admin membuat dan mengonfirmasi lokasi. Worker mengambil lokasi, menjalankan inferensi ML Kit pada foto fixture publik, menyimpan check-in, aktivitas, dan rute, lalu checkout dengan foto baru. Admin membaca kedua bukti, foto dan CSV terfilter. GPS adalah fixture sintetis yang dicatat sebagai DEMO. Akun, presensi, bukti, media, aktivitas dan titik rute berasal dari database PostgreSQL uji.
- UI emulator membuka dasbor admin, lokasi terpusat dan pemilih lokasi pekerja. [Dasbor admin](screenshots/phase9-admin-server.png) · [Lokasi admin](screenshots/phase9-lokasi-server.png) · [Beranda pekerja](screenshots/phase9-pekerja-server.png) · [Lokasi pekerja](screenshots/phase9-lokasi-pekerja.png)

## Penerimaan dan penyerahan

Versi ini RC. Pengujian fisik dua ponsel, pemasangan release bertanda tangan dan deployment publik masih pending. APK debug menggunakan endpoint pengembangan emulator. APK release unsigned memerlukan URL HTTPS yang dikonfigurasi sebelum distribusi dan penandatanganan. Docker Compose tersedia sebagai konfigurasi. Daemon Docker lokal tidak dapat dijangkau saat QA, sehingga pengujian memakai PostgreSQL portabel yang berjalan di loopback.

Batas kepercayaan ML Kit dijelaskan dalam [keamanan backend](BACKEND_SECURITY.md). Panduan setup PostgreSQL, migrasi, startup Express dan provisioning ada di [setup backend](BACKEND_SETUP.md). Lihat [kontrak API](API_DOCUMENTATION.md), [Android](ANDROID_BACKEND_INTEGRATION.md), dan [protokol dua perangkat](MULTI_DEVICE_TESTING.md).

APK debug dan release unsigned, arsip backend, arsip review, serta SHA-256 berada di GATEL_PHASE9_DELIVERABLES di luar proyek. Artefak v1.1.0 dipertahankan.

Pada smoke test kamera melalui UI v2, emulator membuka validasi lokasi, tetapi Fused Location Provider tidak mengembalikan fix yang layak pada uji injeksi tersebut. Jalur kamera UI sampai foto berhasil belum terverifikasi. Verifikasi foto yang lulus menggunakan ML Kit di instrumentasi Android dengan fixture publik dan pengiriman HTTP sebenarnya. Pengujian hardware mengikuti panduan dua perangkat.

Uji offline UI juga lulus. Setelah proses Express uji dihentikan, sesi yang sudah terautentikasi tetap menampilkan snapshot tersimpan dengan label data terakhir. [Tampilan cache](screenshots/phase9-cache-offline.png)
