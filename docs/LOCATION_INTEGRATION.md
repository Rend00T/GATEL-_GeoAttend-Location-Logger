# Integrasi lokasi Phase 3

`FusedPosition` menggunakan FusedLocationProviderClient dari Play Services Location 21.4.0. Pembacaan sekali menggunakan `CurrentLocationRequest` prioritas tinggi dengan timeout 15 detik dan cache paling lama 5 detik. Perekaman mengurutkan batch menurut elapsed realtime dan menolak callback setelah pembatalan. `LocationFix` membawa koordinat, akurasi horizontal, waktu pengukuran, elapsed realtime, dan flag mock. Tampilan membedakan lokasi perangkat yang ditolak, belum tersedia, atau memerlukan izin presisi.

Izin lokasi diminta saat pekerja atau admin menekan tindakan lokasi. Android menerima permintaan izin kasar dan presisi bersama. Penolakan dan izin kasar ditangani dengan penjelasan dan tautan ke pengaturan. Fused Location membutuhkan Google Play Services dan layanan lokasi aktif. Aplikasi tidak meminta izin lokasi latar belakang.

`GeofenceValidator` membatasi umur pengukuran ke 30 detik dan akurasi ke 30 m. `Location.distanceBetween()` menghitung jarak terhadap koordinat SQLite. Lokasi di dalam hanya bila estimasi jarak ditambah akurasi masih dalam radius. Posisi dekat batas membutuhkan pengukuran ulang. Flag mock ditolak di mode nyata. Flag tersebut tidak memberi jaminan terhadap pemalsuan lokasi.

Admin harus mengonfirmasi koordinat untuk mengaktifkannya bagi sesi REAL. Data lokasi contoh dan koordinat yang belum dikonfirmasi tetap dapat ditinjau admin. Checkout memakai koordinat serta radius snapshot sesi lama. Sesi DEMO yang sedang terbuka tetap memakai GPS DEMO saat checkout. GPS REAL selalu memakai provider perangkat. Selfie simulasi hanya digunakan untuk alur akademik di build debug.

Bukti check-in dan checkout tersimpan terpisah dalam transaksi SQLite, dengan sumber lokasi dan sumber selfie tersendiri. Bila pekerja secara eksplisit mengambil lokasi kegiatan, koordinat nyata yang masih memenuhi aturan kualitas disimpan. Kegiatan tetap dapat disimpan ketika koordinat tidak tersedia.