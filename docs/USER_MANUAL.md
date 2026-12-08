# Manual pengguna GATEL

Pasang APK demo pada Android API 24+. Gunakan perangkat uji lain jika tanda tangan instalasi lama berbeda. Akun debug ada di README. Pada release yang telah ditandatangani, custodian menyiapkan admin di instalasi baru yang memenuhi syarat.

## Admin

Buka Kelola lokasi, tambah atau edit titik, atur radius dan jam, konfirmasi koordinat, lalu simpan. Buka Presensi pekerja untuk meninjau bukti yang diizinkan.

## Worker

1. Daftar atau masuk. Pilih mode REAL untuk perangkat.
2. Buka Check-in, pilih titik, beri izin lokasi presisi, dan segarkan hingga fix berada dalam radius.
3. Buka kamera, beri izin, ambil satu wajah dan konfirmasi. Ambil ulang jika hasil atau masa berlaku gagal.
4. Mulai atau jeda pelacakan selama aplikasi berjalan di latar depan. Tambah, edit atau hapus aktivitas pada sesi aktif.
5. Untuk checkout, gunakan titik sesi dan ambil fix serta foto baru.
6. Buka riwayat lalu ekspor CSV melalui pemilih dokumen Android.

Jika izin ditolak permanen, pulihkan di Pengaturan Android. Jika tile kosong, periksa jaringan dan status GPS secara terpisah. Sensor yang absen ditandai pada UI. Untuk sesi demo lama, gunakan build debug. Laporkan masalah tanpa menyertakan selfie, koordinat privat, atau password. [Checklist ponsel](PHYSICAL_DEVICE_TESTING.md)

## Langkah v1.1.0

Pada Beranda, tekan Check-in, pilih lokasi bila diminta, tunggu validasi GPS, lalu lanjutkan langsung ke kamera. Kesiapan perangkat adalah rincian opsional. Setelah memulai presensi, buka Aktivitas untuk perjalanan atau catatan pekerjaan. Check-out memerlukan satu konfirmasi sebelum GPS dan foto baru. Buka Profil untuk diagnostik dan pengaturan demonstrasi pada APK debug.

