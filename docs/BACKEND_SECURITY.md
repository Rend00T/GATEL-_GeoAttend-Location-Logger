# Keamanan dan privasi

Password memakai Argon2id, access token JWT berlaku 10 menit, dan refresh token acak disimpan sebagai digest. Rotasi, logout, dan replay ditangani menurut keluarga token di PostgreSQL. Backend membatasi request autentikasi dan upload. Worker tidak dapat memilih role. Bootstrap admin hanya melalui operator.

Backend mengotorisasi per objek dan menolak presensi simulasi pada konfigurasi produksi. Geofence serta hash dihitung kembali server. Hasil ML Kit yang dilaporkan klien bukan inferensi server. Batas yang tersisa mencakup integritas klien dan spoofing perangkat yang tidak bisa dipastikan dengan hash. GATEL tidak menyediakan identitas wajah, liveness, atau attestation.

Media disimpan dengan UUID pada direktori privat. Pengambilan foto membutuhkan token dan akses pada relasi presensi, profil, atau aktivitas. Worker tidak dapat memperoleh foto akun lain. Foto orphan direkonsiliasi setelah sehari. Simpan HTTPS untuk perangkat nyata, jangan log token atau foto, dan jangan mengekspos port PostgreSQL ke publik. Kelola masa simpan, cadangan, TLS, dan monitoring sesuai kebijakan operator sebelum deployment publik.
