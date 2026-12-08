# Laporan Phase 5 GATEL

## Implementasi

Phase 5 menghubungkan C03, C04, dan C05 ke CameraX 1.7.0 dan ML Kit Face Detection bundled 16.1.7. Pekerja memberikan izin lalu mengambil foto secara eksplisit. Model menghitung wajah pada JPEG privat yang sama dengan foto yang disimpan. Tepat satu wajah memenuhi syarat. Nol atau beberapa wajah, kesalahan inferensi, gambar berubah atau tidak tersedia, dan bukti kedaluwarsa memerlukan pengambilan ulang. Deteksi ini menghitung wajah. Verifikasi identitas, liveness, dan pencegahan replay berada di luar cakupan.

SQLite v3 menambahkan kolom dan indeks unik parsial tanpa menghapus tujuh tabel. Bukti masuk dan keluar punya ID, foto, waktu serta sumber GPS, kamera, dan AI masing-masing. Metadata sensor menyimpan ketersediaan, nilai, sumber dan waktu pengukurannya. Kamera mencatat waktu permintaan dan callback penyimpanan, dengan sensor kontinu dalam jendela capture dan sensor on-change terbatas pada subscription aktif. GPS diperbarui bila kedaluwarsa. Foto disimpan dengan nama UUID, digest diperiksa sebelum publish, dan rollback menghapus file yang tidak direferensikan. G02 dan I06 membuka dua bukti lama melalui otorisasi lokal. CSV merangkum sumber komponen dan tidak menyertakan isi maupun rujukan ke foto.

Release menerima bukti kamera, AI dan GPS nyata. Demo diaktifkan eksplisit melalui build debug dan tetap terbaca di riwayat. Sesi demo lama yang belum selesai dapat ditutup melalui debug. Perangkat tanpa keempat sensor opsional tetap dapat mengambil foto.

## Perubahan sumber

- Baru di aplikasi utama: CameraController, AttendancePhotoStore, FaceEvidence, FaceValidationPolicy, MlKitFaceVerifier, AttendanceEvidence dan aturan pengecualian backup.
- Disesuaikan: sumber Gradle dan manifest, GatelActivity, DatabaseHelper, VerificationAttempt, OperationalRepository, SQLiteOperations, SensorController dan ReportCsv.
- Pengujian: FaceValidationPolicyTest, PrivatePhotoEvidenceTest, perluasan VersionTwoMigrationTest, serta fixture potret publik NASA.
- Dokumen: panduan kamera, deteksi AI dan desain penyimpanan foto, laporan ini, serta pembaruan README, handover, arsitektur, integrasi, database, keamanan, inventaris dan checklist.

## Verifikasi

| Pemeriksaan | Hasil |
| --- | --- |
| Baseline Phase 4 | Build debug, JVM dan lint berhasil sebelum perubahan |
| `gradlew.bat assembleDebug testDebugUnitTest lintDebug assembleRelease --offline` | Berhasil. 19 tes JVM lulus. Lint 0 error, 26 warning dan 1 hint |
| `gradlew.bat connectedDebugAndroidTest --offline` | 10 tes Android lulus di emulator API 37 |
| ML Kit aktual | Gambar uji menghasilkan 0, 1, dan 2 wajah sesuai ekspektasi. Uji penyimpanan memakai deteksi aktual dengan GPS demo |
| Migrasi | Instalasi baru, v1→v2→v3 bertahap dan v1→v3 langsung. Data tujuh tabel, hash fixture, foreign key, dan provenance historis diuji |
| Bukti dan isolasi | JPEG yang diubah ditolak, kegagalan penulisan bukti me-rollback perubahan, dua foto tersimpan terpisah, pekerja lain ditolak dan admin sah dapat membaca |
| Release | APK unsigned berhasil dirakit, dengan kebijakan REAL/DEMO diuji pada JVM dan kondisi penolakan di repositori |
| Regresi | Tes lama untuk registrasi dan auth, isolasi, geofence/rute, bukti, CSV dan sensor dipertahankan |

Warning lint yang tersisa meliputi target API, versi Compose BOM, overdraw, resource yang tidak digunakan, konstruktor custom view, dan string UI hardcoded. Build mencatat peringatan deprecations dari toolchain serta native library yang dipaketkan tanpa strip. APK release belum ditandatangani atau diuji pemasangannya.

## Emulator dan perangkat fisik

Emulator GatelDemo menggunakan kamera belakang emulated dengan pola sintetis, tanpa kamera depan atau webcam. Uji UI mencakup login worker, geofence demo, C03 dengan empat input sensor dari emulator, penolakan dan pemberian izin CAMERA, preview CameraX, pengambilan gambar nol wajah, penonaktifan konfirmasi dan penghapusan staging saat retake. APK dan tes fixture menguji alur melalui jalur berbeda. Konfirmasi UI dengan foto satu wajah, kamera depan, pergantian kamera, shake-to-refresh, pembacaan GPS fisik dan tile OpenStreetMap aktual belum tervalidasi dalam Phase 5. Emulator sebelumnya mengalami kegagalan DNS untuk tile OSM. Perilaku tema dan sensor selama capture di perangkat fisik memerlukan uji lanjutan.

Tidak ada perangkat fisik tersambung. Checklist perangkat untuk Phase 6:

- Tolak izin dan pulihkan. Coba kamera depan dan belakang, rotasi, retake, pergantian aplikasi dan pemulihan tema.
- Uji foto tanpa wajah, dengan satu wajah dan beberapa wajah. Ulangi deteksi sambil memutus jaringan.
- Uji GPS presisi di dalam dan di luar geofence, shake-to-refresh, serta sensor fisik, termasuk perangkat dengan sensor opsional yang tidak lengkap.
- Selesaikan check-in, pelacakan dan checkout dengan dua foto. Buka ulang aplikasi dan periksa kedua bukti, CSV SAF, serta isolasi akun.
- Validasi OpenStreetMap pada jaringan perangkat, versi rilis bertanda tangan dan proses penyediaan admin.

## Bukti visual

- [Kesiapan perangkat](screenshots/phase5-device-readiness.png)
- [Pemulihan setelah izin kamera ditolak](screenshots/phase5-permission-denied.png)
- [Preview CameraX dengan pola sintetis](screenshots/phase5-camera-preview.png)
- [Penolakan nol wajah](screenshots/phase5-no-face.png)

Arsip review menyertakan kode, konfigurasi build, pengujian dan dokumentasi. Foto pengguna, APK, cache, basis data perangkat dan konfigurasi lokal ada di luar arsip.

