# Laporan akhir GATEL v1.0.0

## Hasil akhir

GATEL mendukung presensi lapangan, lokasi dan geofence, pelacakan foreground, aktivitas, snapshot sensor, foto bukti privat, riwayat, dan CSV. Penyerahan akademik ini menggunakan package com.gatel.app, versionCode 2, 51 route ID dan tujuh tabel SQLite v3. Perubahan aplikasi akhir hanya memperbarui metadata versi dan menampilkan versi build pada layar Tentang. Regresi akhir tidak menemukan kendala kritis baru.

## Verifikasi

| Pemeriksaan | Baseline | Final |
| --- | --- | --- |
| APK debug dan release unsigned | Berhasil | Berhasil |
| JVM | 19 lulus | 19 lulus |
| Instrumentasi | 13 lulus | 13 lulus pada emulator-5554 |
| Lint debug | 0 error, 25 warning, 1 hint | 0 error, 25 warning, 1 hint |
| Lint release | Tidak dicatat | 0 error, 24 warning, 1 hint |
| Tanda tangan | Debug lolos verifikasi | Debug v2 lolos verifikasi. Release unsigned |
| Perangkat fisik | Belum tercatat pada laporan 6A | Pemilik melaporkan telah menguji dan tidak menemukan kendala yang menghalangi penggunaan |

Gradle menjalankan assembleDebug, assembleDebugAndroidTest, testDebugUnitTest, lintDebug, assembleRelease, dan lintRelease dalam mode offline. Instrumentasi dijalankan melalui adb dengan serial emulator yang eksplisit. Cakupan mencakup migrasi, integritas SQLite, provisioning admin, rollback, rekonsiliasi foto, akses bukti, snapshot sensor, rute, dan inferensi ML Kit pada fixture 0/1/2 wajah.

Rincian perangkat, sensor per skenario, dan hasil signed release belum diberikan. Tile OSM pada emulator masih memiliki catatan kegagalan DNS dari QA sebelumnya. Laporan ini tidak mengubah status per skenario menjadi PASS. Lihat [matriks](TEST_MATRIX.md), [register bug](BUG_REGISTER.md) dan [panduan penandatanganan](RELEASE_GUIDE.md).

## Metrik dan penyerahan

| Metrik | Nilai |
| --- | --- |
| Sumber Java dan Kotlin di app/src, termasuk varian dan tes | 56 Java, 1 Kotlin |
| Layar dan sensor | 51 ID, 4 jenis sensor |
| SQLite | v3, tujuh tabel |
| APK debug | 56.994.696 byte |
| APK release unsigned | 52.446.273 byte |

Artefak dikelompokkan di GATEL_FINAL_DELIVERABLES di luar proyek. Paket mencakup APK demo, APK unsigned, arsip sumber, arsip review, dan checksum. Metrik ukuran ZIP sumber dicatat dalam FINAL_PROJECT_METRICS.md di arsip review agar ukuran arsip sumber tidak bergantung pada dirinya sendiri.

Dokumentasi mencakup [manual](USER_MANUAL.md), [pemetaan mata kuliah](COURSE_MATERIAL_MAPPING.md), [diagram](diagrams/README.md), [panduan demo](DEMO_GUIDE.md), [aset screenshot](presentation_assets/ASSET_INDEX.md), [handover presentasi](PRESENTATION_HANDOVER.md), dan [Q&A](TECHNICAL_QA.md). Penyerahan lokal ini membekukan cakupan fitur. Pesan commit yang disiapkan `release: finalize GATEL v1.0.0 for Mobile Programming final project`. Signed release dan penerimaan per skenario tetap memerlukan hasil perangkat yang terdokumentasi.


## Versi lanjutan 1.1.0

Laporan ini mempertahankan baseline akhir 1.0.0. Perubahan navigasi, desain dan hasil pengujian versi lanjutan ada di [laporan Phase 8](PHASE_8_REPORT.md).
