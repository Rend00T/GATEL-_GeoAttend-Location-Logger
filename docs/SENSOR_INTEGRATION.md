# Integrasi sensor Android

`AndroidSensorProvider` menggunakan `SensorManager.getDefaultSensor()` dan `SensorEventListener`. Registrasi menggunakan sekitar 25 Hz untuk akselerometer dan giroskop, serta `SENSOR_DELAY_NORMAL` untuk sensor cahaya dan proximity. Laju sebenarnya ditentukan framework dan perangkat. Keempat sensor bersifat opsional. GATEL tidak menambahkan izin Android untuk sensor ini.

| Sensor | Tipe Android | Narasi pembacaan |
| --- | --- | --- |
| Akselerometer | TYPE_ACCELEROMETER | X/Y/Z dan magnitudo dalam m/s², termasuk gravitasi |
| Cahaya sekitar | TYPE_LIGHT | Intensitas sekitar dalam lux |
| Proximity | TYPE_PROXIMITY | Dekat/jauh relatif terhadap rentang sensor. Device bisa melaporkan nilai biner. |
| Giroskop | TYPE_GYROSCOPE | X/Y/Z dan magnitudo kecepatan sudut dalam rad/s |

Provider menyalin nilai event, memeriksa hasil registrasi dan angka non-finite, serta memakai timestamp monotonic framework. Waktu persisten dihitung dari usia event terhadap elapsed realtime. Sensor opsional yang tidak tersedia atau gagal diregistrasi memiliki status tersendiri.

`SensorController` menggabungkan langganan sesuai layar. F01 memakai empat sensor saat pemantauan aktif. F02–F05 meminta sensor terkait. C03–C05 memakai sensor untuk kesiapan perangkat. C02 hanya meminta akselerometer jika gestur GPS diaktifkan. Tema otomatis memiliki alasan langganan cahaya sendiri, termasuk saat dashboard dijeda. `onPause()` melepas seluruh listener. Pindah akun atau mode membersihkan buffer. Pref mode DEMO hanya berlaku di build debug. Mode REAL tidak memakai fallback sintetis.

Snapshot UI diperbarui sekitar 4 Hz, grafik Compose sekitar 2 Hz. Riwayat memakai waktu pengukuran dengan maksimum 240 titik dan jendela sampel 45 detik. Perubahan langganan memberi pemisah segmen. Grafik menampilkan magnitudo vektor, lux, atau step dekat/jauh dari sampel yang sama. Dashboard membekukan tampilan saat pengguna menjeda pemantauan.

C04 mengambil snapshot saat tindakan selfie simulasi. Sensor kontinu yang lewat 2 detik dianggap kedaluwarsa. Nilai on-change dapat tetap dipakai selama langganan yang sama dan pengukuran berasal dari percobaan saat ini. Timestamp sampel tidak dinaikkan secara sintetis. Data yang hilang memakai nilai SQL NULL. Pembacaan dan kondisi kesiapan hanya memberi panduan perangkat.

`SQLiteOperations` memasukkan snapshot bersama ID bukti check-in atau checkout dalam transaksi yang sama. Riwayat membaca nilai tersimpan dan menghormati akses pemilik/admin. CSV hanya menyertakan jumlah sensor terbaca dan sumber, tanpa detail pembacaan. Skema tetap versi 2.

Untuk Phase 5, gunakan `SensorController.DeviceReadiness` sebagai konteks pra-capture dan `SensorController.capture()` untuk snapshot yang diikat ke percobaan. Provenance kamera, deteksi wajah, sensor, dan GPS tetap terpisah.

[Android Developers Sensors Overview](https://developer.android.com/develop/sensors-and-location/sensors/sensors_overview)