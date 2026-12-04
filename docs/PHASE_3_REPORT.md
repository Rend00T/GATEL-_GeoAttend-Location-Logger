# GATEL Phase 3 — OpenStreetMap, GPS, dan logger

- [x] Pasang osmdroid dan Play Services Location dengan toolchain Android yang ada.
- [x] Ganti peta operasional dengan MapView, marker, polygon radius, polylines per segmen, dan atribusi.
- [x] Hubungkan izin presisi dan Fused Location dengan verifikasi, formulir admin, logger, dan pengambilan lokasi aktivitas.
- [x] Migrasikan skema SQLite ke versi 2 secara aditif. Pertahankan sesi lama serta provenance DEMO.
- [x] Simpan bukti lokasi dan selfie secara terpisah, dengan hasil selfie tetap simulasi. Simpan koordinat hanya jika berasal dari pembacaan nyata.
- [x] Pisahkan pencatatan dan validasi dari ketersediaan tile.
- [x] Jalankan build debug, unit test, lint, dan tes instrumentasi pada emulator.
- [x] Rekam hasil smoke test dan verifikasi arsip sumber.

## Kebijakan geofence dan logger

Lokasi nyata memerlukan izin presisi dan titik yang dikonfirmasi admin. Gunakan akurasi positif maksimal 30 m, umur maksimal 30 detik berdasarkan elapsed realtime, serta batas permintaan lokasi 15 detik. Jarak dihitung oleh `Location.distanceBetween()`. Posisi dianggap di dalam bila jarak ditambah akurasi berada dalam radius, di luar bila jarak dikurangi akurasi melewati radius, dan meragukan pada kondisi di antaranya. Akurasi adalah estimasi Android. Flag mock yang dilaporkan sistem ditolak di mode nyata. Ini tidak membuktikan keaslian perangkat atau lokasi.

Logger menerima sampel hanya pada sesi yang sesuai dan saat aplikasi terlihat. Pembacaan duplikat, tidak terurut, tidak akurat, pergerakan kurang dari 4 m atau sebagian akurasi, serta laju lebih dari 55 m/detik dikeluarkan. Ambang laju memberi ruang untuk perjalanan kendaraan. Jeda, perubahan interval, dan celah panjang memulai segmen baru. Sampel pertama setiap segmen menambah nol meter. Durasi terakhir yang disimpan dipakai saat pemulihan tanpa menambahkan waktu selama proses mati.

Lihat [panduan OpenStreetMap](OPENSTREETMAP_SETUP.md), [desain database](DATABASE_DESIGN.md), dan [panduan integrasi](INTEGRATION_GUIDE.md).

## Verifikasi yang sudah dijalankan

- `assembleDebug testDebugUnitTest lintDebug connectedDebugAndroidTest --offline` lulus dengan toolchain proyek. Unit test 10 lulus, instrumentasi 5 lulus pada emulator API 37, dan lint mencatat 0 error serta 26 warning.
- Fixture migrasi memakai DDL v1 dari Phase 2 dan baris pada seluruh tujuh tabel. Tes memverifikasi seluruh baris tetap ada, bukti lama dilabeli DEMO, dan `PRAGMA foreign_key_check` bersih. Penginstalan baru memakai skema v2.
- Tes logger memasukkan koordinat uji yang terkontrol, menolak duplikat dan callback saat jeda, memisahkan segmen, serta mengukur jarak antar sampel yang diterima. Tes ini tidak mengukur akurasi GPS perangkat fisik.
- Emulator membuka MapView, menampilkan marker, radius dan atribusi, serta menyimpan konfirmasi titik dari formulir admin. DNS emulator mengembalikan `UnknownHostException` untuk `tile.openstreetmap.org` sehingga tile daring belum tervalidasi. Fused Location tetap memberi pembacaan dan geofence menolak titik di luar radius tanpa tile.
- Seluruh 51 ID layar dicocokkan dengan renderer. Pengujian perangkat fisik belum dilakukan.

## Perubahan kode

- Ditambahkan `FusedPosition`, `GeofenceValidator`, `GatelMap`, `LocationFix`, `LocationPoint`, `VerificationAttempt`, tes kebijakan geofence, fixture migrasi v1 dan tes rute.
- Diperbarui manifest, konfigurasi Gradle, `GatelActivity`, `DatabaseHelper`, model SQLite, kontrak dan implementasi repositori, tes Phase 2 yang memanggil kontrak lama, serta `ReportCsv`.
- Skema tetap tujuh tabel. SQL aditif dan constraint ada di [desain database](DATABASE_DESIGN.md).
- Integrasi Phase 4 dapat memakai `SensorProvider` untuk pembacaan SensorManager dan menyimpan bukti di `sensor_snapshots` dengan sumber yang eksplisit.

## Smoke test lanjutan

Setelah mengonfirmasi titik dari lokasi emulator, alur REAL berhasil melakukan check-in dan check-out dengan pembacaan Fused Location terpisah. Logger menyimpan satu titik saat emulator diam dan mencatat 0 m. Resume diikuti penjedaan otomatis saat aplikasi dipindahkan ke latar belakang. Detail riwayat dapat dibuka setelah checkout dan membedakan GPS nyata dari selfie simulasi. Data koordinat di sini adalah fixture emulator. Perjalanan multi-titik dan perhitungan jarak diverifikasi oleh tes instrumentasi menggunakan sampel yang terkontrol.

- [Formulir lokasi](screenshots/phase3-osm-admin.png)
- [Verifikasi lokasi](screenshots/phase3-osm-geofence.png)
- [Logger](screenshots/phase3-osm-route.png)
- [Riwayat](screenshots/phase3-osm-history.png)

Tangkapan layar menampilkan fallback grid dan overlay karena endpoint tile tidak dapat di-resolve oleh emulator. Rendering basemap daring dan akurasi GPS perangkat fisik masih perlu diverifikasi. Arsip berisi kode, dokumentasi dan tangkapan layar fixture, dengan APK, database lokal, ekspor rute, kunci dan cache dikeluarkan.