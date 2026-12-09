# Arsitektur backend GATEL

GATEL Connected memakai Android → Retrofit/OkHttp → Express → Prisma 7 → PostgreSQL 17. PostgreSQL memegang akun, lokasi, sesi presensi, perjalanan, bukti, dan laporan. Android masih mengelola permission, Fused Location Provider, geofence pra-submit, CameraX, ML Kit, sensor, dan OpenStreetMap. Backend menerima foto yang sudah dinormalisasi dan metadata terikat ke attempt. Railway, cloud AI, dan layanan berbayar tidak digunakan.

PostgreSQL menyimpan User, RefreshSession, Bootstrap, Location, Attendance, AttendanceEvidence, SensorSnapshot, Media, Activity, LocationLog, dan Operation. Migrasi menambah satu indeks parsial presensi aktif per pekerja. Worker mendapat data milik sendiri. Admin dapat meninjau presensi terpusat, mengonfirmasi titik dan melihat foto terotorisasi.

SQLite Connected menyimpan snapshot akun dan server, operasi yang belum pasti, batch rute lokal, serta riwayat diagnostik sensor yang diisolasi menurut server dan akun. PNG/JPEG pribadi tidak masuk ke cache snapshot. JPEG pengiriman yang belum pasti berada di penyimpanan privat hingga server memberi hasil definitif. Layar sukses menunggu hasil commit. Lihat [kontrak API](API_DOCUMENTATION.md) dan [arsitektur data](DATABASE_MIGRATION_STRATEGY.md).
