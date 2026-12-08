# Menjalankan GATEL Connected di Windows

Gunakan Node.js 22.20 atau kompatibel dan PostgreSQL 17. Salin backend/.env.example ke backend/.env secara lokal. Isi DATABASE_URL, JWT_SECRET acak minimal 32 byte, dan MEDIA_DIR. Jangan salin berkas .env ke dokumen, APK, atau Git. Batasi listener ke loopback untuk penggunaan lokal.

## Dengan Docker Compose

Jalankan Docker Desktop yang sudah tersedia. Isi POSTGRES_PASSWORD dan COMPOSE_DATABASE_URL dengan hostname db di berkas .env, lalu jalankan dari backend.

```powershell
docker compose up -d --build
docker compose ps
Invoke-RestMethod http://127.0.0.1:3000/api/v1/ready
docker compose down
```

Volume media dan PostgreSQL persisten. Jangan gunakan opsi penghapusan volume saat shutdown rutin. Port PostgreSQL di-bind ke loopback.

## Tanpa Docker

Gunakan PostgreSQL 17 yang berjalan di loopback. Siapkan role aplikasi dan database milik role tersebut. Untuk runtime biasa, arahkan DATABASE_URL ke database pengembangan. Untuk Supertest, buat database terpisah dengan nama berawalan gatel_test_, migrasikan dahulu, lalu atur TEST_DATABASE_URL ke database tersebut. Gunakan database yang khusus pengujian.

```powershell
Set-Location backend
npm.cmd ci
npm.cmd run build
npm.cmd run migrate
npm.cmd start
```

Ctrl+C menghentikan Express. Hentikan instance PostgreSQL portabel yang Anda kelola dengan pg_ctl stop -D <data-directory> -m fast. Pada QA instance PostgreSQL portabel digunakan tanpa layanan sistem Windows. Jika Compose tidak berjalan, hasil tes portabel tetap dapat diulang dengan PostgreSQL 17 yang sesuai.

## Provisioning admin dan demo

Gunakan shell privat operator. Atur ADMIN_IDENTIFIER, ADMIN_NAME, dan ADMIN_EMAIL. Masukkan ADMIN_PASSWORD dari prompt tersembunyi tanpa menaruhnya pada baris perintah.

```powershell
$secret = Read-Host 'Kata sandi administrator server' -AsSecureString
$env:ADMIN_PASSWORD = [Net.NetworkCredential]::new('', $secret).Password
try { npm.cmd run admin } finally { Remove-Item Env:ADMIN_PASSWORD; $secret.Dispose() }
```

Satu bootstrap dibolehkan. Pemulihan akun admin adalah pekerjaan operator pada instance terotorisasi. Di database sintetis, npm.cmd run seed membuat demo-admin dan demo-worker dengan kata sandi fixture yang tercantum di skrip operator. ALLOW_SIMULATION=true hanya untuk pengembangan dan tes. Produksi menolak flag itu.

Contoh bootstrap database lokal melalui psql sebagai operator PostgreSQL yang sudah tersedia.

```sql
CREATE ROLE gatel LOGIN;
\password gatel
CREATE DATABASE gatel OWNER gatel;
CREATE DATABASE gatel_test_api OWNER gatel;
```

Jalankan migrasi untuk tiap database dengan DATABASE_URL yang sesuai. Jangan arahkan tes integrasi ke database pengguna.
