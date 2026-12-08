# Deteksi wajah di perangkat

Dependensi bundled com.google.mlkit:face-detection:16.1.7 menyertakan model dengan aplikasi. Inferensi menggunakan InputImage dari representasi JPEG privat yang telah dinormalisasi orientasinya dan dibatasi ukuran decodenya. SHA-256 mengikat hasil ke byte gambar yang dipertahankan. Detector ditutup setelah operasi selesai.

FaceDetector dikonfigurasi ACCURATE, dengan landmark, contour dan classification dimatikan. FaceValidationPolicy menerima tepat satu wajah. Nol wajah, lebih dari satu wajah, gagal inferensi, file tidak tersedia atau berubah, bukti kedaluwarsa, serta percobaan yang tidak cocok menolak konfirmasi. Tidak ada skor persentase, persyaratan ekspresi, atau pemindaian live. Pengenalan wajah dan liveness berada di luar cakupan.

Tes Android menjalankan detector bundled menggunakan gambar solid, potret tunggal, dan dua salinan potret yang dibuat saat pengujian. Aset nasa-astronaut.png berasal dari scikit-image 0.25.2 dan menampilkan Eileen Collins dalam foto NASA domain publik. Aset dipakai untuk pengujian dan tidak dipaketkan ke APK aplikasi utama.

- [ML Kit Face Detection Android](https://developers.google.com/ml-kit/vision/face-detection/android)
- [Sumber dan atribusi fixture NASA](https://scikit-image.org/docs/stable/api/skimage.data.html#skimage.data.astronaut)

