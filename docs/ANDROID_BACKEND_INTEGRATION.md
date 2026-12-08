# Android dan server GATEL

Build debug default memakai http://10.0.2.2:3000/api/v1/ pada emulator. Pada perangkat USB, jalankan adb -s <serial> reverse tcp:3000 tcp:3000 lalu build dengan -PgatelDebugApiUrl=http://127.0.0.1:3000/api/v1/. Untuk LAN sintetis, set -PgatelDebugLanHost=<IPv4 privat laptop> dan -PgatelDebugApiUrl=http://<IPv4 privat laptop>:3000/api/v1/. Konfigurasi jaringan debug hanya menambahkan host itu ke allowlist. Binding backend ke IP privat adalah pengaturan operator. Gunakan HTTPS untuk akun dan gambar pribadi.

Build release menerima -PgatelReleaseApiUrl=https://<host>/api/v1/. Tanpa URL, APK tetap dapat dirakit dan layar login memberi pesan konfigurasi saat dicoba. TLS memakai trust dan hostname verification standar. Build release menolak HTTP. Varian debug -PgatelLegacyDemo=true menjalankan repository lokal untuk demonstrasi lama secara eksplisit.

Sesi diisolasi per URL server. Access token di memori. Mode Ingat saya menyimpan refresh token melalui AES-GCM dengan kunci Android Keystore. Refresh diserialisasi. Cache SQLite diakses berdasarkan URL dan ID akun. Setelah proses mati, akses cache memerlukan identitas server yang baru diverifikasi. Saat jaringan gagal di tengah sesi, snapshot terakhir bisa ditampilkan dengan label cache. Presensi dan mutasi tetap menunggu keputusan server.

Tombol Segarkan data server tersedia untuk admin dan pekerja. Jika pengiriman belum pasti, buka Periksa status pengiriman sebelum pengiriman baru. Android mempertahankan UUID dan berkas yang sama saat retry. Jika rute menunggu saat checkout, sambungkan ke server atau pilih Buang titik rute tertunda secara eksplisit dari layar checkout.
