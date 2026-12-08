# Desain bukti foto presensi

AttendancePhotoStore menggunakan files/attendance_evidence/staging dan committed. File memakai UUID dan pemeriksaan direktori canonical. Foto dinormalisasi menjadi JPEG dengan orientasi yang diterapkan, metadata awal dilepas saat enkode, dan referensi SQLite hanya menyimpan ID opaque untuk bukti baru. Tidak ada galeri publik, FileProvider bukti presensi, blob SQLite, atau unggahan.

Pada konfirmasi, SQLiteOperations memeriksa pengguna dan situs atau snapshot checkout, usia GPS, geofence, kepemilikan upaya, sumber, dan SHA-256. File staging diterbitkan dengan rename dalam filesystem internal yang sama sebelum row bukti dibuat. Kehadiran, bukti dan sensor disimpan dalam satu transaksi SQLite. Rollback biasa menghapus file hasil publish. Rekonsiliasi startup menghapus orphan melewati 24 jam dan mempertahankan referensi yang diketahui SQLite. Rejected image dibersihkan saat retake atau keluar dari alur, dengan rekonsiliasi sebagai pemulihan setelah process death.

C05 menampilkan staging sementara. G02 dan I06 mengambil metadata dan thumbnail asinkron melalui query yang memeriksa akun. Pekerja membaca riwayat sendiri. Admin lokal yang sah dapat membaca riwayat pekerja. Referensi rusak, hilang atau historis tanpa foto memiliki pesan di UI. CSV hanya berisi ringkasan.

Waktu input meliputi permintaan capture, callback penyimpanan CameraX, hasil ML, pengukuran GPS dan waktu konfirmasi. Callback penyimpanan memberikan batas waktu aplikasi terhadap capture. Continuous sensor menggunakan jendela mulai dua detik sebelum request sampai satu detik sesudah callback. On-change dapat memakai pengukuran sebelumnya dari subscription aktif dan percobaan yang sama. Sampel lama tidak diberikan timestamp baru. Bukti selfie memiliki batas 120 detik dengan waktu monotonic saat operasi hidup. GPS mengikuti batas freshness Phase 3. Proses mati membatalkan upaya yang belum dikomit.

Bukti committed dipertahankan selama direferensikan riwayat. Hapus data aplikasi untuk menghapus basis data lokal dan berkas bersama-sama. Perangkat rooted atau proses yang telah dimodifikasi berada di luar jaminan perlindungan aplikasi. Hash lokal tidak memberikan attestasi server.

