# Pemetaan materi Pemrograman Mobile

Berkas di materi/ memberi konteks topik perkuliahan. Pemetaan ini mengikuti sumber yang dapat ditelusuri dan hasil dalam [matriks pengujian](TEST_MATRIX.md).

| Materi | Implementasi dan lokasi | Bukti dan status |
| --- | --- | --- |
| Pengantar Android, struktur, manifest, Gradle | app/src/main, AndroidManifest.xml, app/build.gradle dan Gradle Wrapper. Manifest mendeklarasikan launcher, Activity internal, dan izin | Build debug dan unsigned release. Terimplementasi |
| Activity dan Lifecycle | AuthActivity, MainActivity, GatelActivity.onPostCreate/onResume/onPause/onStop | Audit sumber, pengujian emulator kamera. Terimplementasi |
| Fragment | ContentFragment menginflasi fragment_content.xml. GatelActivity mengisi kontainer Fragment | Audit sumber dan kompilasi. Terimplementasi |
| Intent eksplisit dan implisit | GatelActivity berpindah host melalui Intent eksplisit. ACTION_CREATE_DOCUMENT, ACTION_OPEN_DOCUMENT dan URI atribusi OSM memakai intent implisit | Audit sumber. UI SAF fisik PENDING |
| XML, widget, event dan layout | activity_main.xml memakai ConstraintLayout. GatelActivity memakai LinearLayout, TextView, EditText, CheckBox, dan MaterialButton dengan listener | Audit sumber dan layar emulator. RelativeLayout tidak ditemukan |
| Java dan Kotlin | GatelActivity.java mengintegrasikan SensorChart.kt. Compose merender grafik melalui SensorChart | Build Java/Kotlin dan audit sumber. Respons sensor fisik PENDING |
| SharedPreferences | SessionManager menyimpan preferensi serta sesi lokal dan LegacyMigration mengelola migrasi | Regresi autentikasi dan audit sumber. Terimplementasi |
| SQLiteOpenHelper, Cursor dan CRUD | DatabaseHelper membuat tujuh tabel. SQLiteOperations menggunakan transaksi dan Cursor untuk lokasi, aktivitas, kehadiran dan bukti | Tes integritas, migrasi, otorisasi dan transaksi. Terimplementasi |
| ListView, custom ArrayAdapter dan Dialog | GatelActivity.history dan helper choose/confirm. Riwayat memakai ArrayAdapter dengan getView khusus | Audit sumber. Terimplementasi |
| Kamera Android | CameraController.bind/take, PreviewView dan ImageCapture | Emulator belakang sintetis. Kamera depan fisik PENDING |
| Peta, marker, koordinat | GatelMap.marker/geofence/route memakai osmdroid dan GeoPoint. FusedPosition memberi GPS | OSM menggantikan SDK Google untuk konsep peta. Tile di jaringan fisik PENDING |
| Jarak dan geofence | GeofenceValidator.evaluate memakai Location.distanceBetween, tipe LocationFix dan kebijakan kualitas | JVM dan Android RealRouteTest. Terimplementasi |
| SensorManager, listener dan lifecycle | AndroidSensorProvider.monitor/onSensorChanged/close dan SensorController memilih akselerometer, ambient light, proximity dan giroskop | Tes siklus subscription, snapshot dan kebijakan. Hardware PENDING |
| Shake dan auto dark | SensorPolicies.ShakeDetector/LightThemePolicy dan GatelActivity.sensorRefresh | Tes kebijakan. Gestur dan cahaya fisik PENDING |
| AI Face Detection | MlKitFaceVerifier dan FaceValidationPolicy | Inferensi bundled aktual pada fixture 0/1/2. Terimplementasi |



## Bukti akhir

Lihat [laporan final](FINAL_PROJECT_REPORT.md), [diagram](diagrams/README.md) dan [indeks screenshot](presentation_assets/ASSET_INDEX.md). Pengujian perangkat hanya dilaporkan secara umum oleh pemilik.

## Cakupan v1.1.0

ListView dan ArrayAdapter riwayat, Activity/Fragment, penyimpanan, serta Compose sensor tetap dipakai. Lokasi masuk ke alur presensi, peta melalui Aktivitas dan detail, serta sensor melalui Profil. Lihat [revisi UI/UX](UI_UX_REVISION_SPEC.md).
