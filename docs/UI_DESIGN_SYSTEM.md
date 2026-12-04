# Design system GATEL

Identitas GATEL menggunakan simbol pin lokasi dan tanda centang. Nama lengkapnya GeoAttend & Location Logger. Antarmuka memberi prioritas pada status presensi, langkah verifikasi berikutnya, dan kontrol perekaman.

| Token | Terang | Gelap |
| --- | --- | --- |
| Brand | `#0D6256` | `#0D6256` |
| Latar | `#F3F6F5` | `#101C19` |
| Permukaan | `#FFFFFF` | `#1B2D28` |
| Teks | `#182C28` | `#ECF8F3` |
| Teks sekunder | `#526761` | `#B3C9C0` |
| Batas | `#DDE5E1` | `#375048` |
| Aksen | `#10B981` | `#34D399` |
| Galat | `#B42328` | `#FF888A` |

Figma menyediakan gaya Display 40, Heading 1–3 32/26/22, Title 18, Body 16/14/12, Caption 11, Button 14, dan Label 12. Judul menggunakan Poppins, sedangkan isi memakai Roboto. Android memuat Poppins SemiBold untuk judul utama dan menggunakan keluarga sans-serif sistem untuk isi. File lisensi Poppins disertakan dalam APK.

Gunakan grid dasar 4 dp, padding layar 20 dp, jarak utama 8–24 dp, radius kartu 16 dp, ikon navigasi 24 dp dan area sentuh minimal 48 dp. Status perlu label teks agar maknanya tetap terbaca tanpa mengandalkan warna.

Figma memakai dua koleksi warna karena koleksi awal tidak menerima mode kedua. Bagian gelap memakai token dari koleksinya sendiri. Pustaka visual memuat tombol, input, kartu, navigasi, pemuatan, dialog, peta, dan indikator verifikasi yang dapat diedit. Komponen Android dibangun dari Material Views, layout XML, helper tampilan, drawable vektor dan grafik Compose.

[Lihat desain dan komponen di Figma](https://www.figma.com/design/kYKM2gE5SL1ZzWKk51Qv1O?node-id=2-16).
## Revisi Android v1.1.0

Warna teal, surface dan tema gelap yang ada dipertahankan. Navigasi menggunakan empat tab untuk tiap peran. Ringkasan, tombol utama dan keadaan kosong memakai bahasa tugas pengguna. Panel progresif memuat peta, bukti dan diagnostik dengan aksi yang menjelaskan status buka atau tutup. Lihat [spesifikasi](UI_UX_REVISION_SPEC.md).
