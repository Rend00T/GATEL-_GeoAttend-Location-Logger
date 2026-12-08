# Tanya jawab teknis GATEL

| Pertanyaan | Jawaban |
| --- | --- |
| Mengapa SQLite? | Penyimpanan lokal terstruktur dengan transaksi dan migrasi v1 hingga v3. |
| Bagaimana password disimpan? | PBKDF2 dengan salt acak per akun. Sesi menyimpan ID lokal dan akun dicek ulang. |
| Siapa dapat menjadi admin? | Custodian pada instalasi yang memenuhi syarat, satu kali secara transaksional. |
| Bagaimana geofence bekerja? | Fix presisi yang segar dibandingkan dengan pusat serta radius. Checkout memakai snapshot sesi. |
| Mengapa tile bisa kosong? | Tile HTTPS butuh DNS dan akses jaringan, atau cache. GPS beroperasi terpisah. |
| Bagaimana pelacakan dibatasi? | Fix melewati validasi kualitas, urutan, serta segmen. Pelacakan dibatasi pada foreground. |
| Apakah sensor wajib? | Sensor memberi panduan dan snapshot opsional. Ketiadaannya tercatat. |
| Apakah AI mengenali orang? | Model menghitung wajah. Identitas, liveness dan ketahanan replay di luar cakupan. |
| Bagaimana hubungan foto dan SQLite? | JPEG privat disiapkan dan dicek digest. Rollback dan rekonsiliasi menangani orphan. |
| Apa yang ada di CSV? | Ringkasan dan provenance melalui SAF dengan perlindungan formula. |
| Apa bukti hardware? | Pemilik melaporkan telah menguji tanpa kendala yang menghalangi. Rincian per skenario dan signed release belum tersedia. |
