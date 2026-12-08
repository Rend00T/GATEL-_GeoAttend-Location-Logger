# Laporan Phase 8 · GATEL v1.1.0

## Perubahan

Pekerja memakai Beranda, Aktivitas, Riwayat, dan Profil. Beranda menunjukkan status menurut hari Jakarta. Aktivitas mempertemukan perjalanan dan catatan pekerjaan. Diagnostik berada di Profil, sedangkan simulasi dikendalikan dari panel demonstrasi khusus debug. Admin tetap memiliki empat tab untuk pengelolaan lokal.

C02 memberikan status lokasi dan aksi lanjut, dengan peta serta detail yang dapat dibuka. Satu lokasi aktif yang terkonfirmasi melewati pemilih. Permintaan otomatis terkait upaya, dan callback GPS memperbarui tampilan tanpa membangun ulang halaman. C03 menjadi opsional. C04 memakai arahan sensor singkat dan C05 menaruh detail di dalam panel. C07 menggunakan satu konfirmasi. Riwayat memakai filter gabungan dan membuka bukti, perjalanan, aktivitas serta detail sensor sesuai kebutuhan.

Package com.gatel.app, SQLite v3, otorisasi repository, verifikasi geofence, CameraX, ML Kit, aturan satu wajah, media privat dan pelacakan foreground dipertahankan. Akun dan data terpasang tetap kompatibel dengan tanda tangan yang sama. [Spesifikasi dan jumlah langkah](UI_UX_REVISION_SPEC.md)

## Verifikasi

| Pemeriksaan | Hasil |
| --- | --- |
| Gradle assembleDebug, testDebugUnitTest, lintDebug, assembleRelease, lintRelease, assembleDebugAndroidTest | Berhasil |
| JVM | 22 lulus, termasuk tes pilihan lokasi, gate GPS dan batas hari Jakarta |
| Instrumentasi | 13 lulus di emulator-5554 |
| Lint | Debug 0 error, 28 warning, 1 hint. Release 0 error, 27 warning, 1 hint |
| APK | v1.1.0, versionCode 3. Tanda tangan debug terverifikasi. APK release unsigned |
| Alur demo | Worker login, 4 tab, check-in langsung ke selfie setelah validasi, mulai pelacakan, tambah catatan, checkout satu konfirmasi, panel bukti historis, dan login admin tercapai pada emulator |

Pengujian perangkat fisik v1.1.0 belum dijalankan. Alur demo memakai GPS dan selfie simulasi. Tes instrumentasi tetap mencakup inferensi ML Kit pada fixture publik, rollback, migrasi dan kontrol akses. Verifikasi preview hardware pada UI baru memerlukan sumber kamera uji. Peta emulator telah dibuka. Tile live tidak dikonfirmasi.

## Bukti dan desain

| Sebelum v1.0.0 | Sesudah v1.1.0 di emulator |
| --- | --- |
| [Beranda baseline](screenshots/phase2-dashboard.png) | [Sebelum check-in](screenshots/phase8-beranda-awal.png), [bertugas](screenshots/phase8-beranda-bertugas.png), [selesai](screenshots/phase8-beranda-selesai.png) |
| [Validasi lokasi baseline](screenshots/phase3-osm-geofence.png) | [Validasi demo](screenshots/phase8-validasi-lokasi.png), [tinjau selfie demo](screenshots/phase8-tinjau-selfie-demo.png) |
| [Pelacakan baseline](screenshots/phase3-osm-route.png) | [Aktivitas](screenshots/phase8-aktivitas-aktif.png), [akses peta](screenshots/phase8-perjalanan.png) |
| [Detail baseline](screenshots/phase4-historical-evidence.png) | [Panel bukti](screenshots/phase8-bukti.png), [riwayat](screenshots/phase8-riwayat.png) |
| [Sensor baseline](screenshots/phase4-sensor-dashboard.png) | [Profil](screenshots/phase8-profil.png), [pengaturan](screenshots/phase8-pengaturan.png), [diagnostik](screenshots/phase8-diagnostik.png), [admin](screenshots/phase8-admin.png) |

Enam frame referensi yang dapat diedit tersedia pada [halaman Figma Phase 8](https://www.figma.com/design/kYKM2gE5SL1ZzWKk51Qv1O?node-id=12-379). Frame awal dipertahankan. Screenshot di atas berasal dari aplikasi Android. Paket Phase 8 berada di luar proyek dan terpisah dari artefak v1.0.0.


Navigasi dan alur utama juga dibuka pada emulator sekitar 412dp dan 360dp, serta sekitar 320dp dengan tema gelap dan font 1,3×. Input catatan memakai keyboard emulator. Bukti visual tersedia untuk [360dp](screenshots/phase8-360dp-terang.png) dan [320dp, gelap, font diperbesar](screenshots/phase8-320dp-gelap-font-besar.png). Pemeriksaan ukuran ini mencakup Beranda dan Aktivitas, dengan audit layar lain pada ukuran standar emulator.

Uji izin kamera pada emulator membuka dialog runtime dan menolak izin. Layar tetap memberikan opsi pemulihan. Webcam host tidak dibuka. [Layar izin kamera](screenshots/phase8-izin-kamera.png) · [Peta validasi yang diperluas](screenshots/phase8-validasi-peta.png)

Di jalur GPS nyata pada emulator, setelah memilih satu dari beberapa lokasi, aplikasi meminta izin dan menerima fix tanpa tombol Segarkan lokasi. Fix emulator berada di luar geofence. Kasus lokasi tunggal dan deduplikasi juga tercakup pada tes JVM. Jalur GPS nyata di dalam geofence hingga foto berhasil belum diverifikasi pada revisi ini.
