# GATEL Phase 4 — Sensor Android

- [x] Verifikasi baseline Phase 3.
- [x] Implementasi empat sensor, subscription lifecycle, buffer, dan chart Compose.
- [x] Tambahkan evaluasi gerak, rotasi, proximity, pencahayaan, guncangan dan tema otomatis.
- [x] Hubungkan F01–F06 serta panduan C03–C05 dengan sensor yang tersedia.
- [x] Simpan snapshot masuk/keluar dalam transaksi presensi dengan schema v2.
- [x] Tampilkan provenance historis dan ringkasan CSV.
- [x] Jalankan build debug, kompilasi release, lint, JVM dan tes instrumentasi.
- [x] Selesaikan smoke test sensor dan presensi pada emulator.

Phase 4 menambah SensorSnapshot, AndroidSensorProvider, DemoSensorProvider, SensorController, SensorHistory, dan SensorPolicies. SensorChart menerima sampel dari Java. GatelActivity menghubungkan lifecycle, monitoring, tema dan kesiapan. VerificationAttempt dan repositori memasang snapshot pada bukti presensi. Dokumentasi teknis ada di [integrasi sensor](SENSOR_INTEGRATION.md), [kebijakan](SENSOR_POLICIES.md), dan [pengujian](SENSOR_TESTING.md).

## Verifikasi otomatis

- `assembleDebug testDebugUnitTest lintDebug connectedDebugAndroidTest compileReleaseJavaWithJavac --offline` berhasil.
- 16 tes JVM dan 7 tes instrumentasi lulus. Tes baru mencakup aturan sensor, registrasi callback Android, nilai hilang NULL, pemisahan bukti check-in dan checkout, provenance campuran, akses antarpengguna, dan rollback saat penulisan snapshot gagal.
- Lint debug mencatat 0 error, 26 warning dan 1 hint. Peringatan mencakup lokalisasi string, konstruktor view untuk tooling, overdraw, resource, advisory target/versi dependensi dan aturan backup.
- Tes regresi mencakup migrasi v1 ke v2, rollback bukti, verifikasi geofence, serta jarak antar titik dan pemisahan segmen rute. Pemeriksaan statis mencocokkan seluruh 51 screen ID.
- Emulator API 37 melaporkan akselerometer, cahaya sekitar, proximity, dan giroskop virtual, semuanya terlihat tersedia di dashboard Android. Perangkat fisik tidak terhubung. Konektivitas tile OSM masih terkendala DNS emulator untuk `tile.openstreetmap.org`.

## Batasan

Kamera dan deteksi wajah tetap simulasi. Hasil dari SensorManager di emulator adalah pembacaan sensor virtual. Akurasi, noise, dan ketersediaan sensor fisik belum diperiksa. Tes JVM memeriksa debounce guncangan dan hysteresis, dengan pengujian gestur fisik dan pengaruhnya terhadap GPS tetap terbuka. Peta tetap memakai OpenStreetMap pada osmdroid. Gunakan kontrak kesiapan sensor sebagai panduan pra-capture Phase 5 dengan provenance kamera dan deteksi wajah yang terpisah.

## Smoke test emulator

Sensor virtual Goldfish terlihat sebagai 4/4 sensor tersedia. Input akselerometer menimbulkan puncak pada grafik dan satu guncangan tercatat. Cahaya 340 lux tampil sebagai terang, perubahan proximity memindahkan status dekat/jauh, dan perubahan giroskop menampilkan magnitudo sekitar 0,75 rad/s. Jeda menghentikan pemantauan dashboard. Tema otomatis berubah gelap pada 15 lux, tetap gelap pada 50 lux, dan kembali terang pada 130 lux.

Skenario presensi memakai GPS DEMO, selfie DEMO, dan pembacaan dari SensorManager emulator. Ringkasan check-in maupun checkout menunjukkan 4/4 pembacaan. Riwayat menampilkan dua kelompok snapshot dengan waktu pengukuran masing-masing. GPS dan penulisan rute REAL turut diuji melalui regresi instrumentasi dengan fixture lokasi terkontrol.

- [Dashboard sensor](screenshots/phase4-sensor-dashboard.png)
- [Grafik akselerometer dan guncangan](screenshots/phase4-accelerometer-chart.png)
- [Grafik cahaya](screenshots/phase4-light-chart.png)
- [Proximity dekat](screenshots/phase4-proximity-near.png)
- [Grafik giroskop](screenshots/phase4-gyroscope.png)
- [Kesiapan perangkat](screenshots/phase4-readiness.png)
- [Snapshot check-in dan checkout](screenshots/phase4-historical-evidence.png)