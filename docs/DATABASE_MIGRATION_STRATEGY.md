# Strategi migrasi database

Skema Android gatel.db v3 dan jalur v1→v2→v3 dipertahankan. Akun lokal, role admin, foto dan catatan historis tidak diimpor. Cache baru gatel_connected.db memakai scope URL dan ID akun dan tidak mencampur ID historis dengan ID server. Pengguna terhubung harus mendaftar ulang atau memakai akun yang disiapkan operator.

Untuk mengekspor catatan lama, gunakan Ekspor CSV di aplikasi v1.1.0 sebelum upgrade, atau gunakan build debug berkonfigurasi gatelLegacyDemo yang membuka penyimpanan lama dengan kredensial lokal. Penyimpanan Android kompatibel saat package dan tanda tangan sama. Jangan downgrade atau hapus data sebagai bagian dari migrasi.

PostgreSQL mempunyai migrasi versi sendiri. Jalankan prisma migrate deploy melalui npm.cmd run migrate. Indeks parsial membatasi satu presensi aktif, kunci tahap membatasi satu bukti per tahap, kunci operasi membatasi replay ke akun, dan kunci route membatasi duplikasi per segmen. Foto privat disimpan di filesystem persisten dengan referensi Media. Cadangkan volume database dan media secara berpasangan.
