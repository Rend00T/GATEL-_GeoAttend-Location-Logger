# Matriks pengujian GATEL

PASS berlaku untuk metode dan lingkungan yang tercatat. PENDING memerlukan pengujian terpisah.

| Area | Metode dan hasil |
| --- | --- |
| Build dan lint | PASS Gradle debug, JVM, lint, Android instrumentation dan assembleRelease unsigned |
| Admin baru | PASS Android database fixture baru, mismatch kata sandi, dua request bersamaan, verifikasi hash dan penutupan setelah admin dihapus |
| Database lama | PASS fixture tanpa penanda tidak membuka setup. Migrasi v1→v2→v3 dan v1→v3 diuji |
| Integritas | PASS SQLite integrity_check dan foreign_key_check pada fixture. Database pengguna pribadi berada di luar uji |
| Auth dan otorisasi | PASS regresi akun, sesi, batas akses lintas pengguna dan akses admin lokal |
| Persistensi foto | PASS hash berubah atau file tidak tersedia menolak penyimpanan sesuai kebijakan. Dua foto disimpan dengan ID berbeda. Rollback bukti dan rekonsiliasi diuji |
| GPS, geofence dan route | PASS kebijakan JVM dan RealRouteTest dengan LocationFix terkontrol. Pengukuran fisik dan shake GPS PENDING |
| Sensor | PASS kebijakan, penyimpanan snapshot, serta stop/rebind menggunakan provider demo terkontrol. Empat sensor fisik dan tema otomatis PENDING |
| AI | PASS ML Kit bundled pada fixture 0, 1, dan 2 wajah. Foto satu wajah end-to-end pada kamera fisik PENDING |
| UI | Audit sumber mencakup inventaris 51 ID. PASS izin kamera, stream kamera belakang sintetis, nol wajah dan retake menghapus staging pada emulator. Audit visual semua layar, ukuran font, TalkBack dan layar kecil PENDING |
| OSM | PENDING render tile live dan kontrol peta pada jaringan ponsel. GPS tetap dijalankan terpisah |
| Rilis | PASS assembleRelease. Penandatanganan produksi, instalasi hasil signed dan provisioning melalui UI rilis PENDING |
| Full workflow | Penyimpanan check-in/checkout terpisah diverifikasi pada tes. Checklist fisik mencakup login, GPS, kamera, aktivitas CRUD, tracking, riwayat dan CSV SAF |
| 6C | PENDING laporan ponsel, reproduksi, perbaikan, regresi dan keputusan rilis |




## Penerimaan v1.0.0

Build debug dan release unsigned, 19 JVM, 13 instrumentasi pada emulator-5554, dan lint debug 0 error, 25 warning, 1 hint. Lint release 0 error, 24 warning, 1 hint. APK debug berhasil diverifikasi dengan apksigner. Pemilik melaporkan telah menguji perangkat fisik dan tidak menemukan hambatan. Status per skenario fisik tetap belum terverifikasi karena hasil terperinci tidak tersedia. Instalasi signed release tetap PENDING.


## Regresi UI v1.1.0

[Phase 8](PHASE_8_REPORT.md) memisahkan hasil build, pengujian emulator dan verifikasi fisik. Pengujian perangkat fisik pemilik sebelumnya mengacu pada baseline v1.0.0.
