# Panduan rilis GATEL

Build debug untuk QA. Jalankan gradlew.bat assembleRelease untuk memperoleh app-release-unsigned.apk. Penandatanganan rilis dikelola pemilik proyek menggunakan keystore privat di luar repositori. Gunakan pengaturan Android Studio atau apksigner dari Build Tools, lalu jalankan apksigner verify --verbose pada APK hasil penandatanganan. Verifikasi pembaruan menggunakan identitas penandatangan yang sama. Hindari menyimpan keystore, password maupun riwayat perintah berisi password dalam proyek.

Pada instalasi baru, orang yang menguasai penyiapan perangkat membuka GATEL dan menyelesaikan penyiapan lokal sebelum menyerahkan perangkat. Masukkan ID unik, nama, email, dan kata sandi unik minimal 12 karakter dengan huruf dan angka. Ulangi kata sandi dan konfirmasi tanggung jawab penyiapan. Masuk memakai akun baru dan konfirmasi titik kerja melalui menu admin. Daftarkan pekerja melalui pendaftaran biasa. Pengelola perangkat dipercaya untuk menjalankan penyiapan sebelum akses pengguna lain. Setup publik yang dibiarkan terbuka pada perangkat bersama tidak cocok untuk deployment.

Setup tertutup secara transaksional setelah pembuatan akun. Database yang dibuat pada versi lebih lama tidak memperoleh setup hanya karena admin hilang atau nonaktif. Tidak ada pemulihan peran otomatis. Instalasi lama tanpa admin perlu proses migrasi terotorisasi pada tahap deployment berikutnya dengan data tetap dipertahankan. Release tidak menyemai akun debug.

Penandatanganan produksi, pemasangan APK bertanda tangan dan penerimaan hardware masih PENDING.


## GATEL v1.0.0

Versi APK 1.0.0, versionCode 2. APK demo bertanda tangan debug dapat dipasang pada perangkat uji yang kompatibel. APK release unsigned adalah keluaran build untuk penandatanganan.

1. Buka Build → Generate Signed Bundle / APK di Android Studio, pilih APK, lalu modul app.
2. Pilih keystore resmi pemilik. Untuk rilis pertama, buat keystore dan alias melalui Create new, simpan di luar proyek, dan cadangkan secara aman. Gunakan keystore yang sama untuk pembaruan rilis.
3. Pilih variant release dan hasilkan APK. Periksa dengan `apksigner verify --verbose <signed.apk>`.
4. Pasang pada perangkat uji yang sesuai menggunakan `adb -s <serial> install <signed.apk>`, lalu uji instalasi bersih, setup admin, dan alur presensi. Gunakan perangkat terpisah jika tanda tangan berbeda.
5. Catat hasil penerimaan. Paket ini tidak mencakup signed release produksi.
