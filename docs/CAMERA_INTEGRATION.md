# Integrasi kamera

CameraX 1.7.0 menggunakan camera-core, camera-camera2, camera-lifecycle dan camera-view. C04 meminta CAMERA melalui Activity Result API. C03 tetap terbuka pada perangkat tanpa sensor opsional. Penolakan izin memberikan tindakan untuk mencoba lagi atau membuka pengaturan aplikasi.

CameraController mengikat Preview dan ImageCapture ke LifecycleOwner melalui ProcessCameraProvider. PreviewView menampilkan kamera. Kamera depan diprioritaskan, dengan pilihan beralih ketika kedua kamera tersedia. Panduan oval membantu pengguna memosisikan wajah. Pengguna mengambil satu gambar melalui Ambil selfie.

Status internal mengikuti IDLE → INITIALIZING → READY → CAPTURING → ANALYZING → RESULT. Kegagalan masuk ke ERROR. Pengendali melepaskan use case dan observer ketika meninggalkan kamera. Generasi operasi menolak callback yang sudah kedaluwarsa setelah perpindahan, pembatalan, atau retake. Izin, peninjauan, penyimpanan dan status kehadiran dikelola oleh GatelActivity. Tema otomatis menunda rekreasi saat alur selfie atau konfirmasi berlangsung.

ImageCapture menulis JPEG privat. Normalisasi, decoding terbatas, hashing dan ML Kit berjalan asinkron. Kegagalan kamera, storage, gambar dan inferensi dapat dipulihkan dengan mencoba lagi. C05 memperlihatkan hasil deteksi aktual. Staging dibersihkan bila bukti ditinggalkan.

[Catatan rilis CameraX](https://developer.android.com/jetpack/androidx/releases/camera)

