# OpenStreetMap di GATEL

Phase 3 menggunakan **osmdroid 6.1.20** untuk peta native Android dan **Play Services Location 21.4.0** untuk lokasi perangkat. Konfigurasi ini dapat dibangun tanpa API key, proyek cloud, billing, atau SHA-1 peta. Perangkat perlu Google Play Services untuk Fused Location. Hasil pemeriksaan lokasi dan data rute di SQLite tidak bergantung pada respons server tile.

## Mencoba peta dan presensi

1. Instal APK debug pada emulator dengan Google Play Services atau perangkat Android yang kompatibel.
2. Masuk sebagai admin debug. Buka **Kelola lokasi**. Ketuk peta, geser pin, masukkan koordinat manual, atau pilih **Gunakan lokasi perangkat**. Periksa radius dan konfirmasi koordinat secara eksplisit sebelum menyimpan.
3. Masuk sebagai pekerja. Pilih titik yang sudah dikonfirmasi admin. Peta lokasi dan radius geofence langsung tampil sebelum Anda melanjutkan presensi. Aplikasi mencoba mengambil lokasi otomatis; gunakan **Perbarui lokasi** untuk mencoba lagi jika diperlukan. Berikan izin presisi saat diminta.
4. Perekaman berjalan dari tombol pelacakan ketika aplikasi terlihat. Gunakan **Jeda pelacakan**, **Lanjutkan pelacakan**, atau **Hentikan pelacakan**. Saat aplikasi beralih ke latar belakang, perekaman dijeda.
5. Mode GPS simulasi tersedia melalui pengaturan debug untuk sesi baru. Sesi DEMO lama tetap menggunakan mode aslinya saat check-out. Presensi dengan selfie simulasi dibatasi ke debug.

## Tile dan kebijakan penggunaan

- Endpoint adalah `https://tile.openstreetmap.org/{z}/{x}/{y}.png`, dan User-Agent mengidentifikasi GATEL serta paket Androidnya.
- Atribusi **© OpenStreetMap contributors** muncul persis di bawah peta dan membuka informasi hak cipta OSM. Cache tile memakai direktori privat aplikasi dan pengelolaan kedaluwarsa osmdroid.
- GATEL tidak menawarkan unduhan massal atau prefetch untuk penggunaan offline. Tile yang kosong dapat terjadi karena internet, layanan jarak jauh atau cache kosong. Pin, radius, hasil lokasi, dan ringkasan rute tetap tersedia dengan data lokal. Tile standar merupakan layanan dengan kapasitas terbatas. [Kebijakan tile OpenStreetMap](https://operations.osmfoundation.org/policies/tiles/)
- Proyek osmdroid diarsipkan sejak 20 November 2024. Versi yang disematkan adalah rilis stabil terakhir yang didokumentasikan upstream. Pantau kompatibilitas dan keamanan sebelum penggunaan publik. Jika perlu mengganti renderer, isolasi perubahan pada `GatelMap` dan gunakan sumber tile dengan ketentuan yang sesuai. [Repositori osmdroid](https://github.com/osmdroid/osmdroid)

Tile yang diminta dapat mengungkap area peta yang dilihat kepada penyedia tile. Data presensi, titik rute, dan foto kegiatan disimpan di perangkat. CSV standar tidak menyertakan koordinat terperinci.