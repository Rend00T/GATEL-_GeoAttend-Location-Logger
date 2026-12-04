# Panduan rilis GATEL

Build debug untuk QA. Jalankan gradlew.bat assembleRelease untuk memperoleh app-release-unsigned.apk. Penandatanganan rilis dikelola pemilik proyek menggunakan keystore privat di luar repositori. Gunakan pengaturan Android Studio atau apksigner dari Build Tools, lalu jalankan apksigner verify --verbose pada APK hasil penandatanganan. Verifikasi pembaruan menggunakan identitas penandatangan yang sama. Hindari menyimpan keystore, password maupun riwayat perintah berisi password dalam proyek.

Pada instalasi baru, orang yang menguasai penyiapan perangkat membuka GATEL dan menyelesaikan penyiapan lokal sebelum menyerahkan perangkat. Masukkan ID unik, nama, email, dan kata sandi unik minimal 12 karakter dengan huruf dan angka. Ulangi kata sandi dan konfirmasi tanggung jawab penyiapan. Masuk memakai akun baru dan konfirmasi titik kerja melalui menu admin. Daftarkan pekerja melalui pendaftaran biasa. Pengelola perangkat dipercaya untuk menjalankan penyiapan sebelum akses pengguna lain. Setup publik yang dibiarkan terbuka pada perangkat bersama tidak cocok untuk deployment.

Setup tertutup secara transaksional setelah pembuatan akun. Database yang dibuat pada versi lebih lama tidak memperoleh setup hanya karena admin hilang atau nonaktif. Tidak ada pemulihan peran otomatis. Instalasi lama tanpa admin perlu proses migrasi terotorisasi pada tahap deployment berikutnya dengan data tetap dipertahankan. Release tidak menyemai akun debug.

Penandatanganan produksi, pemasangan APK bertanda tangan dan penerimaan hardware masih PENDING.
