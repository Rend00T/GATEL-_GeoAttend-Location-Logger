# Pengujian ponsel Android GATEL

Status seluruh uji di bawah **PENDING**. Gunakan ponsel Android API 24+ dan akun uji. Gunakan foto sendiri dengan persetujuan untuk pengujian. Simpan bukti pribadi di perangkat.

1. Unduh atau temukan app-debug.apk dari hasil build. Jangan hapus instalasi lama jika menyimpan data. Jika tanda tangan berbeda, gunakan perangkat uji lain.
2. Pada Pengaturan ponsel, buka Tentang ponsel dan ketuk Nomor bentukan tujuh kali. Aktifkan USB debugging di Opsi developer.
3. Sambungkan dengan kabel data, buka kunci ponsel, lalu setujui sidik jari RSA untuk komputer yang Anda percayai.
4. Dari PowerShell di folder proyek, jalankan perintah berikut. Ganti SERIAL dengan nilai di kolom pertama, lalu buka GATEL.

```powershell
$adb = "$env:LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
& $adb devices -l
& $adb -s SERIAL install -r 'app/build/outputs/apk/debug/app-debug.apk'
& $adb -s SERIAL shell am start -n com.gatel.app/.AuthActivity
```

Status unauthorized berarti dialog RSA belum disetujui. Daftar kosong biasanya berarti kabel hanya mendukung daya, pengaturan belum aktif, atau driver USB belum terpasang. Jika ada emulator, selalu gunakan -s SERIAL.

| Langkah | Tindakan di ponsel | Hasil yang diharapkan |
| --- | --- | --- |
| 1 | Masuk sebagai admin debug, buka pengaturan lokasi, pilih titik uji pada peta dan simpan. Buat akun pekerja uji atau masuk sebagai worker. Keluar-masuk untuk memeriksa peran. | Admin dapat mengonfirmasi koordinat. Pekerja hanya memiliki menu pekerja. Mode GPS, sensor dan selfie menunjukkan REAL. |
| 2 | Buka lokasi uji dengan internet. Zoom, geser, pilih marker, lalu coba tanpa jaringan. | Tile, marker, radius, dan atribusi OSM terlihat saat tile tersedia. Jika tile gagal, GPS dan validasi radius tetap bisa digunakan. |
| 3 | Beri izin lokasi presisi. Minta pembaruan di dalam radius, lalu ulangi dari luar radius. Uji juga izin lokasi perkiraan. | GPS presisi dan segar membuka langkah berikutnya di dalam radius. Di luar radius atau dengan izin perkiraan alur menunggu data yang valid. |
| 4 | Aktifkan shake-to-refresh dan goyangkan ponsel pada C02, kemudian diam. Ulangi saat opsi mati. | Satu pembaruan terlihat saat gestur memenuhi ambang dan pengaturan aktif. Gerakan yang sama tidak memicu pembaruan saat opsi mati. |
| 5 | Buka monitor sensor dan lakukan pengujian satu per satu. Goyangkan ponsel, tutupi lalu terangi sensor cahaya, dekatkan telapak tangan, lalu putar perangkat. | Akselerometer, lux, status dekat/jauh dan giroskop berubah sesuai sensor tersedia. Grafik mengikuti pengukuran. Sensor absen memiliki status yang jelas. |
| 6 | Pilih tema otomatis. Ubah cahaya dari gelap ke terang dan uji lagi ketika kamera aktif. | Tema berubah setelah ambang stabil, dengan penundaan ketika kamera atau konfirmasi aktif. |
| 7 | Dari kesiapan perangkat, buka kamera. Tolak izin sekali, lalu beri izin. Uji kamera depan, rotasi, pergantian kamera jika tersedia, dan kembali setelah membuka aplikasi lain. | Preview muncul setelah izin. Kamera dilepas saat keluar dan dapat dibuka kembali. Upaya lama tidak mengonfirmasi foto baru. |
| 8 | Ambil foto tanpa wajah, dua wajah yang berizin, dan satu wajah. Ambil ulang. Uji deteksi offline dengan GPS yang masih memenuhi syarat. | Nol atau beberapa wajah memblokir konfirmasi. Satu wajah bisa dikonfirmasi bila bukti GPS masih valid. Foto tampil dengan orientasi benar. Retake mengganti bukti sementara. |
| 9 | Konfirmasi check-in. Mulai pelacakan, berjalan keluar ruangan, jeda, lanjutkan dan hentikan. Pindahkan aplikasi ke latar belakang. | Satu sesi aktif dibuat. Titik dan jarak bertambah selama pelacakan aktif dan sesuai kualitas GPS. Waktu di latar belakang tidak dihitung sebagai perjalanan aktif. |
| 10 | Buat aktivitas, lihat, ubah judul, lalu hapus satu entri uji. | Tambah, baca, ubah, hapus berhasil selama sesi aktif dan hanya pada akun yang berwenang. |
| 11 | Lakukan checkout di dalam geofence dengan GPS baru dan selfie baru. Tekan konfirmasi dua kali dengan cepat. | Sesi selesai sekali. Bukti check-in dan checkout tersimpan terpisah. Pelacakan berhenti. |
| 12 | Buka riwayat setelah menutup dan membuka aplikasi. Baca kedua foto dan snapshot sensor. Beralih akun, lalu coba sebagai admin yang sah. | Kedua foto dan snapshot terbaca oleh pemilik serta admin sah. Akun pekerja lain tidak memiliki akses. |
| 13 | Ekspor CSV melalui pemilih dokumen ke lokasi uji. Buka file dengan aplikasi teks. | CSV UTF-8 memuat sumber GPS, kamera, AI, pelacakan dan sensor. Foto, jalur privat, dan kredensial tidak muncul. |

Untuk debug bersih, akun demo ada di README. Gunakan lokasi uji yang dikonfirmasi dan ganti ke mode REAL sebelum langkah hardware. Untuk build rilis, lakukan setup custodian sesuai [panduan rilis](RELEASE_GUIDE.md).

## Melaporkan hasil

Catat model ponsel, versi Android, versi APK, nomor langkah, PASS/FAIL/PENDING, prasyarat, langkah reproduksi, hasil aktual, hasil yang diharapkan, dan waktu kejadian. Sebutkan sensor yang tidak didukung. Kirim tangkapan layar yang sudah disamarkan dan log singkat di sekitar kegagalan. Hilangkan kata sandi, nama, foto wajah, lokasi presisi dan ID akun.

```powershell
& $adb -s SERIAL shell getprop ro.build.version.release
& $adb -s SERIAL shell getprop ro.product.model
& $adb -s SERIAL shell dumpsys package com.gatel.app | Select-String 'versionName|versionCode'
$appPid = (& $adb -s SERIAL shell pidof com.gatel.app).Trim()
if ($appPid) { & $adb -s SERIAL logcat -d -t 250 --pid=$appPid > gatel-log-sanitasi.txt }
& $adb -s SERIAL logcat -b crash -d -t 80
```

Pada 6C, temuan digunakan untuk reproduksi, perbaikan, regresi, pembuatan ulang APK, pembaruan matriks dan keputusan kesiapan.


## Status penerimaan v1.0.0

Pemilik melaporkan telah menguji aplikasi pada ponsel fisik dan tidak melaporkan kendala yang menghalangi penggunaan. Checklist di atas tetap menjadi daftar skenario yang hasilnya belum terverifikasi per langkah. Pengujian ulang otomatis dilakukan di emulator-5554.
