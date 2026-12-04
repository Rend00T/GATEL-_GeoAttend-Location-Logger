# Desain logger lokasi

`stopped → running → paused → running → stopped`. Sesi presensi aktif milik pekerja diperlukan untuk mutasi logger. `FusedPosition` hanya berlangganan ketika Activity terlihat dan nomor generasi callback cocok. SQLiteOperations memeriksa ID sesi, pemilik, state, nomor segmen, dan waktu mulai monotonic saat memasukkan titik. Callback dihentikan pada jeda, hentikan, logout, checkout, dan saat Activity berhenti. Saat izin hilang atau tidak ada sampel layak sepanjang watchdog, logger dijeda. Pengguna melanjutkan secara eksplisit.

Interval 5, 10, dan 30 detik merupakan permintaan sampling. Mengubah interval menutup segmen sebelumnya dan membuka yang baru tanpa mengubah jarak historis. Jeda, pergantian interval, dan celah yang panjang tidak dihubungkan dengan garis lurus. Titik pertama di tiap segmen tidak menambah jarak. Lihat [laporan Phase 3](PHASE_3_REPORT.md) untuk ambang filter.

SQLite mencatat titik REAL, akurasi, timestamp, elapsed realtime, dan ID segmen dalam `location_logs`. Penambahan titik dan agregat jarak serta jumlah titik bersifat transaksional. Jarak adalah penjumlahan `Location.distanceBetween()` antar titik yang diterima pada segmen yang sama. Logger DEMO mempertahankan metrik simulasi tanpa menulis koordinat buatan.

Durasi live untuk segmen REAL memakai elapsed realtime. Durasi di-checkpoint saat titik diterima atau saat mengganti state. Setelah proses mati, sesi running dipulihkan sebagai paused dengan durasi yang sudah dicatat. Riwayat memuat rute berdasarkan ID presensi yang dipilih dan aturan akses akun.