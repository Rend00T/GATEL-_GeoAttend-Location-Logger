# Uji dua perangkat

Siapkan backend dan database yang sama. Gunakan HTTPS untuk data nyata. Untuk data uji sintetis, gunakan ADB reverse atau LAN debug yang telah diizinkan. Pasang APK pada dua ponsel dan catat versi serta URL backend.

1. Di A, masuk sebagai admin server. Buat satu lokasi uji, atur pusat dan radius, lalu konfirmasi koordinat.
2. Di B, daftar atau masuk sebagai worker. Segarkan Beranda. Periksa lokasi muncul di pemilih.
3. Di B, beri izin GPS presisi, berada di dalam geofence, buka CameraX, ambil satu wajah, dan konfirmasi.
4. Di A, segarkan Presensi pekerja. Periksa lokasi, waktu, bukti foto yang berwenang dan snapshot sensor yang tersedia.
5. Di B, mulai pelacakan, berjalan, jeda, tambah atau ubah aktivitas, lalu checkout dengan fix dan foto baru.
6. Di A, muat ulang riwayat, buka kedua foto dan ekspor CSV. Uji dengan akun pekerja berbeda untuk memastikan detail tidak terlihat.
7. Ulangi dengan gangguan jaringan. Periksa label cache, retry, dan hasil operasi yang belum pasti. Pastikan presensi tidak muncul dua kali.

Uji ponsel fisik v2 masih pending. Jangan memakai foto atau posisi asli pada server HTTP. Saat melaporkan kegagalan, gunakan tangkapan layar yang disamarkan.
