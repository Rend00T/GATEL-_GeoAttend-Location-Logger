# Register temuan GATEL

| ID | Prioritas | Reproduksi dan hasil sebelumnya | Penyebab | Perbaikan dan verifikasi | Status |
| --- | --- | --- | --- | --- | --- |
| G6-01 | P0 | Instalasi rilis baru. Coba siapkan titik presensi. Tidak ada akun admin bawaan atau jalur setup. | Pendaftaran hanya membuat pekerja dan release seed kosong. | Setup custodian memakai penanda database baru, transaksi dan hash. Tes persaingan dua setup, penutupan permanen dan penolakan database lama. | Diimplementasikan, penerimaan APK signed PENDING |
| G6-02 | P1 | Audit finalisasi checkout. Kegagalan finalisasi berpotensi meninggalkan state proses berbeda dari SQLite. Belum ada fault injection untuk akhir COMMIT. | State tracking diubah sebelum endTransaction selesai. | Pindahkan perubahan state setelah finalisasi dan pertahankan file jika hasil commit tidak diketahui. Tes rollback insert lama tetap berjalan. | Diperkuat, fault injection akhir commit PENDING |
| G6-03 | P1 | Buka kamera dan amati state selama binding. READY sebelumnya mengikuti bind, sebelum stream pertama. | State binding dan state preview disatukan. | Pantau status streaming PreviewView, lepas observer saat berpindah generasi. | Diimplementasikan |
| G6-04 | P1 | Audit stop dan rebind sensor. Callback sebelum subscription baru berpotensi diterima setelah rebind. | Cache latest bertahan saat stop dan provider tidak menyaring timestamp awal subscription. | Hapus cache aktif ketika stop dan tolak event sensor yang timestamp-nya mendahului registrasi. | Diimplementasikan, uji sensor fisik PENDING |
| G6-05 | P1 | Tile OSM tidak terlihat pada lingkungan emulator yang sebelumnya bermasalah DNS. | Akses jaringan emulator belum terbukti berfungsi untuk tile. | Pertahankan cache HTTPS, atribusi dan pemisahan render dari GPS. | PENDING pada jaringan ponsel |
| G6-06 | P2 | Lint menandai string UI hardcoded, custom view dan versi SDK/Compose. | Implementasi UI programatis dan dependensi baseline. | Tinjau peringatan, perbaiki lint yang terkait secara terbatas. | Sebagian terbuka |
| G6-07 | P2 | Kamera emulator menghasilkan nol wajah. Tombol konfirmasi berstatus disabled tetapi warna tombol sama dengan status aktif. | Tint aksi utama statis. | Gunakan warna tombol dan teks berdasarkan enabled. | Diperbaiki pada sumber |



## Penutupan regresi akhir

Regresi final lulus tanpa temuan kritis baru. G6-05 tetap terbuka untuk pembuktian tile pada jaringan perangkat. Pengujian UI signed release untuk G6-01, fault injection finalisasi commit pada G6-02, dan audit aksesibilitas menyeluruh masih terbatas. Laporan umum pemilik tidak mengubah status per kasus.
