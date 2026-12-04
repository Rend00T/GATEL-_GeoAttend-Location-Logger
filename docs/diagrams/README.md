# Diagram GATEL

- [ERD SQLite v3](ERD.mmd)
- [Arsitektur](SYSTEM_ARCHITECTURE.mmd)
- [Use case](USE_CASE.mmd)
- [Alur presensi](ATTENDANCE_FLOW.mmd)
- [Sequence presensi](ATTENDANCE_SEQUENCE.mmd)
- [Pelacakan GPS](GPS_TRACKING_FLOW.mmd)
- [Deteksi wajah](AI_FACE_DETECTION_FLOW.mmd)

ERD memuat kolom skema setelah migrasi v2 dan v3. Relasi kegiatan ke presensi memakai FK komposit attendance_id dan user_id. Satu bukti diizinkan per kombinasi tahap dan presensi. Indeks parsial membatasi sesi terbuka per pengguna, attempt ID, dan capture ID. [Catatan database](../DATABASE_DESIGN.md)

Diagram diserahkan sebagai sumber Mermaid. Ekspor grafis belum dijalankan.
