# Demo GATEL

Untuk demonstrasi hardware gunakan [checklist ponsel](PHYSICAL_DEVICE_TESTING.md). Siapkan dua akun uji, titik presensi yang dikonfirmasi, dan jaringan dengan tile OSM. Demonstrasikan masuk, izin dan sensor, GPS, foto check-in, pelacakan dan CRUD, foto checkout, riwayat, serta ekspor.

Untuk walkthrough emulator, build debug menyediakan pilihan GPS dan selfie demo yang terpisah pada Pengaturan. Sebutkan komponen mana yang memakai simulasi. Kamera belakang sintetis memungkinkan demonstrasi CameraX dan penolakan nol wajah. Gambar uji ML Kit 0/1/2 ada di instrumentation tests. Peta boleh kosong jika jaringan emulator gagal. Hasil penerimaan ponsel hanya dicatat setelah benar-benar dijalankan.


## Urutan presentasi v1.0.0

Siapkan titik uji melalui admin. Tampilkan GPS, grafik sensor dan kamera, lalu check-in, rute, satu aktivitas, checkout, bukti dan CSV. Sediakan [screenshot emulator](presentation_assets/ASSET_INDEX.md) jika jaringan atau hardware menghambat demo. Jelaskan bahwa demo APK bertanda tangan debug, simulasi adalah mode eksplisit, dan pemilik melaporkan pengujian ponsel secara umum.

## Demo v1.1.0

Tunjukkan empat tab. Jalankan Check-in dan lanjutkan langsung dari status lokasi ke selfie. Tampilkan Aktivitas untuk perjalanan dan catatan kerja. Selesaikan checkout dan buka panel bukti dari Riwayat. Diagnostik ada di Profil, dan switch debug berada di panel Pengaturan demonstrasi.
