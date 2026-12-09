# API GATEL Connected

API memakai prefix /api/v1. Kontrak [OpenAPI 3.1](../backend/openapi.json) merujuk [schema JSON](../backend/schemas.json). Gunakan [contoh HTTP](../backend/requests.http) pada editor yang mendukung berkas HTTP, atau gunakan curl untuk request ekuivalen.

Auth memakai Bearer JWT untuk endpoint privat. Endpoint login dan refresh mengembalikan accessToken serta refreshToken. Daftar memakai limit maksimum 100 dan offset, sedangkan laporan CSV dibatasi hingga 10.000 baris. from/to menerima epoch milidetik atau timestamp ISO UTC. Respons kesalahan memakai error.code dan error.message.

Check-in dan checkout menerima multipart dengan field metadata berisi JSON UTF-8 dan satu part photo bertipe image/jpeg. operationId adalah UUID stabil untuk pengiriman yang sama. GET operations/{operationId} mencari hasil commit milik akun saat ini. Respons 200 menunjukkan replay identik, 201 commit baru, 409 konflik, dan 422 bukti ditolak. Media memakai UUID dan hanya tersedia melalui API terotorisasi. Sensor opsional disimpan sebagai kumpulan per tahap.

Rute mengirim POST ke attendances/{id}/route-points dengan maksimal 50 titik. Respons memisahkan accepted, duplicates, dan rejected. Klien menghapus accepted/duplicates dari antrean dan mempertahankan titik yang belum diterima hingga pengguna menyelesaikan konfliknya. Integrasi API di Android dan Supertest memakai endpoint yang sama.

Aktivitas menerima `photoAddedAt` sebagai epoch milidetik dan mempertahankannya pada respons. Admin dapat menghapus presensi selesai melalui DELETE attendances/{id}; operasi ini menolak presensi aktif dan menghapus bukti/media privat terkait.
