# GATEL 1.1.0 · Spesifikasi revisi UI/UX

## Navigasi

| Pengguna | Tab utama |
| --- | --- |
| Worker | Beranda, Aktivitas, Riwayat, Profil |
| Admin | Beranda, Lokasi, Presensi, Profil |

B01–B03 menampilkan ringkasan berdasarkan hari Jakarta dan sesi aktif. E01 menggabungkan perjalanan dan catatan pekerjaan. D01–D04 diakses melalui Aktivitas dan pelacakan. F01–F06 berada di Profil → Diagnostik perangkat. B04 adalah keadaan kosong. A02 memberi pengantar singkat; A03–A04 opsional. C03 adalah detail kesiapan opsional.

## Alur presensi

- Satu lokasi nyata yang aktif dan dikonfirmasi langsung membuka C02. Beberapa lokasi memakai pemilih C01. Data lokasi kosong dijelaskan sebelum upaya dibuat.
- C02 menunjukkan status lokasi, jarak, dan tindakan lanjut. Map dan data teknis dapat dibuka. Permintaan otomatis dibatasi pada upaya yang disengaja. Refresh manual dan shake tetap tersedia.
- C04 menampilkan preview dan panduan singkat dari sensor. C05 menunjukkan foto, keputusan jumlah wajah, serta retake dan konfirmasi.
- C07 menjadi satu konfirmasi checkout. Checkout tetap memakai snapshot lokasi sesi, GPS baru, foto baru, dan snapshot sensor baru.

## Desain dan informasi progresif

Teal #0D6256, permukaan terang #FFFFFF, latar #F3F6F5, teks #182C28, aksen #B6F1DB, dan token tema gelap yang sudah dipakai aplikasi. Tombol dan navigasi memakai komponen Material. Keadaan invalid menggunakan teks dan status kontrol. Konten detail membuka panel di tempat untuk menjaga fokus dan scroll.

Riwayat mempertahankan ListView dan filter gabungan. Detail menyajikan ringkasan terlebih dahulu. Panel bukti dan perjalanan memuat data saat dibuka. Foto, sensor, dan provenance tetap mengikuti otorisasi repository. Rincian rekam kamera dan sensor hanya muncul ketika relevan.

## Referensi

[Figma baseline](https://www.figma.com/design/kYKM2gE5SL1ZzWKk51Qv1O) tetap menjadi referensi. Revisi didokumentasikan di sini dan memakai tangkapan layar emulator aktual pada [laporan Phase 8](PHASE_8_REPORT.md).


Halaman [GATEL · Phase 8](https://www.figma.com/design/kYKM2gE5SL1ZzWKk51Qv1O?node-id=12-379) berisi enam frame referensi yang dapat diedit. Frame tersebut menggambarkan Beranda, validasi, tinjau selfie, Aktivitas, detail presensi dan Profil. Bukti QA aplikasi menggunakan screenshot emulator yang terpisah.

## Interaksi wajib sampai transaksi

| Alur | v1.0.0 | v1.1.0 |
| --- | --- | --- |
| Check-in dengan satu lokasi layak | 6 | 4 |
| Check-in dengan beberapa lokasi | 6 | 5 |
| Checkout | 6 | 5 |

Hitungan mulai dari tombol check-in atau checkout hingga konfirmasi pada C05, untuk izin sudah diberikan, GPS sukses, dan tepat satu wajah. Hitungan berasal dari alur layar yang dibandingkan. Untuk satu lokasi, C01 dilewati. C03 tidak wajib. C07 tidak memunculkan dialog kedua.
