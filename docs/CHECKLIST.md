# Checklist pelaksanaan

- [x] Inspeksi folder proyek dan verifikasi akses tulis Figma.
- [x] Brand, token desain, 34 keluarga komponen Figma, dan inventaris 51 layar.
- [x] Frame terang dan gelap, varian GPS/selfie, serta koneksi prototipe utama.
- [x] Proyek Android native, resource tema, Activity, Fragment dan grafik Compose.
- [x] Rute autentikasi, pekerja, admin, presensi, peta, sensor, profil, riwayat dan aktivitas.
- [x] Penyimpanan demo, perubahan sesi, CRUD lokal dan ekspor CSV.
- [x] Panduan proyek, design system, inventaris, dan panduan integrasi.
- [x] APK debug dibuat. Empat unit test lulus. Android lint mencatat 0 error dan 17 warning.
- [x] Emulator 360 × 800 dp. Verifikasi login pekerja, penolakan GPS dan selfie, check-in, jeda dan lanjut pelacakan, pembuatan aktivitas, check-out, dan pembukaan riwayat.
- [x] Emulator. Verifikasi login admin, pembuatan serta pengarsipan lokasi, dan pembukaan daftar presensi pekerja.
- [x] Inspeksi visual Figma untuk beranda, lokasi, kamera, dan contoh gelap. Audit tambahan terhenti pada batas panggilan MCP paket Starter.
- [x] Pergantian tema terang/gelap, pembukaan detail sensor dari dasbor, dan rendering grafik Compose di emulator.
- [x] Penyimpanan CSV melalui pemilih dokumen Android dan verifikasi header serta baris presensi selesai.
- [x] Pemeriksaan batas container dan navigasi pada viewport emulator 320 dp dan 412 dp.
- [ ] Verifikasi visual setiap state pada berbagai ukuran layar dan skala font.

## Phase 2

See [Phase 2 verification](PHASE_2_REPORT.md) for the implementation and acceptance checklist.


Phase 3 status and executed checks appear in [the Phase 3 report](PHASE_3_REPORT.md).


## Phase 4

See [Phase 4 checklist and verification](PHASE_4_REPORT.md) for sensor implementation and build results.

## Phase 5 implementation

- [x] CameraX permission, preview, capture and lifecycle
- [x] Bundled ML Kit face count and per-capture binding
- [x] Private staging, schema 3 and transaction recovery
- [x] Capture-time sensors, authorized historical photos and independent CSV sources
- [x] Phase 5 build and verification tracked in [the report](PHASE_5_REPORT.md)
- [ ] Physical device verification

## Stabilization checklist

- [x] Baseline Gradle build, lint and Android tests
- [x] Controlled initial local administrator setup and database integrity tests
- [x] Photo transaction, camera readiness and sensor subscription updates
- [x] Automated QA and academic mapping
- [x] Debug APK and physical-device checklist
- [ ] Physical-device acceptance
- [ ] Production signing and signed release installation
- [ ] Apply findings in 6C and refresh release readiness

## Penyerahan akhir

- [x] Terapkan versi 1.0.0 dan versionCode 2.
- [x] Jalankan regresi build, JVM, lint dan instrumentasi emulator.
- [x] Catat laporan pengujian umum pemilik.
- [x] Siapkan dokumen, diagram, aset aman dan dua arsip.
- [ ] Verifikasi skenario fisik dengan catatan per langkah.
- [ ] Tanda tangani release dengan keystore pemilik dan uji instalasinya.
