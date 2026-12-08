# Laporan QA GATEL 6A dan persiapan 6B

Pekerjaan memprioritaskan penyiapan admin untuk instalasi baru, konsistensi foto dan presensi, kesiapan kamera, dan kesegaran sensor. Aplikasi tetap menggunakan 51 ID layar, tujuh tabel SQLite v3, OpenStreetMap, dan alur izin foreground.

## Baseline dan QA

| Verifikasi | Baseline | Akhir 6A |
| --- | --- | --- |
| assembleDebug dan assembleRelease | Berhasil | Berhasil |
| testDebugUnitTest | 19 lulus | 19 lulus |
| connectedDebugAndroidTest pada emulator API 37 | 10 lulus | 13 lulus |
| lintDebug | 0 error, 26 warning, 1 hint | 0 error, 25 warning, 1 hint |

Gradle Wrapper dijalankan dengan task di atas menggunakan cache offline. Warning tersisa mencakup target API, Compose BOM, overdraw, resource lama, konstruktor custom view dan lokalisasi string. Tidak ada penekanan peringatan global. Tanda tangan APK debug lolos apksigner verify. APK release unsigned. Penandatanganan produksi dan pemasangan signed masih PENDING.

## Temuan dan perbaikan

- **P0 — setup admin.** Instalasi baru dapat membuat admin melalui A05 oleh custodian yang bertanggung jawab. Setup memerlukan penanda database baru dan tabel akun kosong, menutup akses dalam transaksi yang sama, dan memakai PasswordHasher yang sudah ada. Tes dua permintaan paralel, hash, penutupan permanen dan penolakan database lama lulus. Uji UI release signed masih PENDING. Instalasi lama tanpa admin tidak diberi akses elevasi otomatis.
- **P1 — foto dan DB.** Checkout baru memperbarui status pelacakan proses setelah SQLite selesai. Rekonsiliasi file dan pembacaan referensi memakai transaksi yang berseri dengan write. Jika finalisasi melempar exception, foto dipertahankan sampai rekonsiliasi dapat memeriksa referensi. Rollback insert dan orphan-versus-referenced memakai fixture. Fault injection saat akhir commit masih PENDING.
- **P1 — kamera dan sensor.** Capture menunggu stream CameraX. Observer dilepas bersama use case. Sampel aktif dihapus ketika berhenti dan listener menolak event sebelum awal registrasi. Rebind provider demo serta pendaftaran akselerometer framework dijalankan di emulator.
- **P1 — jaringan dan perangkat.** Emulator gagal meresolusikan tile.openstreetmap.org. Pengujian lokasi asli, tile, kamera depan, empat sensor fisik, shake GPS dan auto dark mode masih PENDING.
- **P2 — UI.** Audit sumber mempertahankan hubungan 51 route IDs. A05 mengakomodasi setup; atribusi OSM dipindah ke string resource. Uji visual emulator menemukan tombol konfirmasi nonaktif masih memakai warna aktif. Tombol utama kini memiliki warna berdasarkan status enabled. Audit visual semua layar, ukuran font besar, tema kontras dan TalkBack belum lengkap.

## Cakupan fungsi

Regresi GPS, geofence dan rute memakai fix terkontrol. Pada UI emulator, admin mengonfirmasi titik uji. Fix dalam radius mengaktifkan lanjut selfie. Setelah lokasi emulator dipindah, dua lonjakan akselerometer memicu GPS baru pada jarak 375 m dan menonaktifkan lanjut selfie. Tes ML Kit memakai model bundled dan fixture 0, 1, 2 wajah. Uji presensi memverifikasi check-in dan checkout dengan foto berbeda dan GPS fixture, snapshot sensor, serta izin baca worker/admin dan penolakan akun lain. Integrity check dan foreign key check dijalankan pada SQLite fixture. Skenario UI lengkap memakai selfie satu wajah, GPS fisik, pelacakan, CRUD dan SAF CSV masih memerlukan pengujian ponsel.

## Bukti emulator

Kamera belakang emulated berhasil menampilkan stream sintetis. Izin diberikan, foto nol wajah ditolak, tombol konfirmasi berstatus disabled, dan retake menghapus file staging. Setelah aplikasi dipindah ke latar belakang, dumpsys media.camera tidak menunjukkan klien kamera aktif. Empat masukan sensor emulator terlihat pada layar kesiapan. Screenshot kedua merekam kondisi sebelum pembaruan warna tombol nonaktif.

- [Preview CameraX](screenshots/phase6-camera-stream.png)
- [Penolakan nol wajah](screenshots/phase6-camera-no-face.png)

## Dokumen dan penerimaan

- [Register bug](BUG_REGISTER.md)
- [Matriks hasil dan pengujian tertunda](TEST_MATRIX.md)
- [Pemetaan materi Pemrograman Mobile](COURSE_MATERIAL_MAPPING.md)
- [Panduan pengujian ponsel 6B](PHYSICAL_DEVICE_TESTING.md)
- [Panduan rilis](RELEASE_GUIDE.md)
- [Panduan demo](DEMO_GUIDE.md)

Tidak ada perangkat fisik tersambung pada saat QA. Selesaikan checklist 6B dengan akun uji, lalu kirim hasil yang lolos dan gagal untuk perbaikan terarah pada 6C. Untuk persiapan presentasi Phase 7, dokumentasikan hasil hardware yang terverifikasi, jalankan ulang demo menyeluruh, dan siapkan APK signed setelah temuan kritis tertutup.


