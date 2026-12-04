# Pengujian sensor

JVM menguji ambang dan durasi stabilitas, guncangan dan cooldown, hysteresis cahaya, batas proximity, dan validasi snapshot. Tes instrumentasi memeriksa callback API Android untuk akselerometer bila tersedia, jalur sensor tidak tersedia, transaksi rollback, kepemilikan, rekaman masuk/keluar terpisah, preservasi sumber, dan nilai SQL NULL untuk data hilang. Lihat [hasil Phase 4](PHASE_4_REPORT.md) untuk eksekusi aktual.

## Checklist perangkat fisik

1. Buka F01 dan catat tipe sensor yang benar-benar tersedia. Perangkat presentasi bisa memiliki tiga atau empat sensor.
2. Letakkan perangkat datar, ubah orientasi, lalu goyangkan dengan sengaja. Periksa magnitudo, stabilitas, grafik dan penghitung.
3. Tutup sensor cahaya, kemudian arahkan ke cahaya yang lebih terang. Uji tema otomatis, zona hysteresis dan penundaan selama perekaman rute.
4. Dekatkan tangan ke sensor proximity, lalu jauhkan. Putar perangkat dan periksa giroskop. Pastikan sensor yang tidak tersedia tampil sesuai status.
5. Coba jeda/resume, navigasi, rotasi dan latar belakang. Periksa listener dilepas dan grafik menggunakan waktu sampel.
6. Check-in dan checkout di lokasi uji terkonfirmasi. Buka detail presensi, periksa status dan waktu snapshot terpisah. Pastikan kamera tetap berlabel simulasi. Coba GPS outdoor dan tile OpenStreetMap dengan koneksi berfungsi.