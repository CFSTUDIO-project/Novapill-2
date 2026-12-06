<p align="center">
  <img src="docs/images/hero.png" alt="NOVA PILL: pil hitam dengan aksen crimson di bagian atas layar (ilustrasi desain)" width="100%">
</p>

<h1 align="center">NOVA PILL — Live Island</h1>

<p align="center">
Pil bergaya Dynamic Island untuk Android. Tampil di bagian atas layar dan menampilkan musik dengan lirik tersinkron, timer, panggilan, notifikasi, dan peristiwa HP, lalu membuka panel alat: senter, perekam layar, Notes dan Browser mengambang, Game Boost, dan pembersih. Native Kotlin dan Jetpack Compose.
</p>

<p align="center">
  <a href="https://github.com/CFSTUDIO-project/Novapill-2/releases"><img alt="Rilis terbaru" src="https://img.shields.io/github/v/release/CFSTUDIO-project/Novapill-2?include_prereleases&style=flat-square&labelColor=000000&color=E5173F&label=rilis"></a>
  <a href="https://github.com/CFSTUDIO-project/Novapill-2/actions/workflows/android-build.yml"><img alt="Status build di GitHub Actions" src="https://img.shields.io/github/actions/workflow/status/CFSTUDIO-project/Novapill-2/android-build.yml?style=flat-square&labelColor=000000&label=build"></a>
  <img alt="Uji di perangkat belum" src="https://img.shields.io/badge/uji%20di%20HP-belum-555555?style=flat-square&labelColor=000000">
</p>

> **Versi 3.0.0, masih diuji.** Pre-release pertama, **3.0.0-beta.1**, bisa diunduh di [Releases](https://github.com/CFSTUDIO-project/Novapill-2/releases). Seluruh proyek berhasil di-build di GitHub Actions dan unit test lulus, tetapi belum ada yang menjalankannya di HP sungguhan, jadi setiap fitur yang butuh perangkat masih berstatus menunggu uji. Tabel [Status](#status) menjelaskan apa yang sudah terverifikasi dan apa yang belum. Versi Inggris: [README.md](README.md).

## Isi

[Unduh dan pasang](#unduh-dan-pasang) · [Yang baru di 3.0.0](#yang-baru-di-300) · [Tur fitur](#tur-fitur) · [Cara kerja](#cara-kerja) · [Gerak buka dan tutup](#gerak-buka-dan-tutup) · [Prioritas kartu](#prioritas-kartu) · [Peta pengaturan](#peta-pengaturan) · [Izin](#izin) · [Shizuku](#shizuku) · [Build di GitHub](#build-di-github) · [Rilis dan pembaruan](#rilis-dan-pembaruan) · [Pengujian](#pengujian) · [Status](#status) · [Batasan](#batasan) · [Privasi](#privasi) · [Struktur proyek](#struktur-proyek)

## Unduh dan pasang

1. Buka [Releases](https://github.com/CFSTUDIO-project/Novapill-2/releases) dan pilih yang terbaru. Rilis bertanda **Pre-release** adalah versi uji coba. Untuk mencoba build yang belum dirilis, buka run **Android build** hijau terbaru di tab Actions dan unduh artefak `nova-pill-release-apk` (zip berisi APK).
2. Unduh `NOVA-PILL-<versi>.apk` dari bagian **Assets** lewat HP kamu. Butuh Android 8.0 atau lebih baru.
3. Kalau NOVA PILL lama sudah terpasang, hapus dulu. Build uji sebelumnya memakai kunci tanda tangan yang berbeda, dan Android tidak pernah memasang aplikasi di atas aplikasi dengan kunci lain. Pengaturan lama ikut terhapus. Build mulai 3.0.0-beta.1 memakai kunci yang sama, jadi saling menimpa dengan mulus.
4. Buka file-nya dan izinkan pemasangan dari browser atau pengelola file bila Android bertanya.
5. Buka aplikasi dan ikuti pengaturan awal. Beri izin *Tampil di atas aplikasi lain* lebih dulu; pil muncul begitu izin diberikan. Lalu *Akses notifikasi* untuk peek notifikasi dan musik.
6. Sebagian HP menghentikan aplikasi latar belakang dengan agresif. Kalau pil hilang, kecualikan NOVA PILL dari optimasi baterai.

Setelah terpasang, *Settings, Updates* mencari rilis baru dari repositori ini, menampilkan apa yang berubah, dan memasangnya.

## Yang baru di 3.0.0

- **Pembaruan dari dalam aplikasi.** Cek, baca isi rilis, unduh, verifikasi, dan pasang, dengan layar loading dan tombol abu-abu saat sudah terbaru.
- **Musik dan lirik didesain ulang**, dengan pil ringkas yang menampilkan baris lirik saat ini, cahaya berwarna lagu, latar sampul yang diburamkan, dan **lirik karaoke [Beta]**.
- **Buka dan tutup pil jauh lebih mulus**, dan loncatan ke samping saat menutup sudah hilang.
- **Bentuk Island atau Notch**; Notch juga menyala sendiri di landscape.
- **Panel kontrol sendiri** untuk Volume, Display, Internet, Bluetooth, dan Focus.
- **Jendela mengambang Notes, Browser, dan Apps**, dan kalkulator mengambang yang tidak lagi crash.
- **Game Boost** dengan frame rate, CPU, GPU, memori, dan suhu yang nyata, HUD game, dan boost yang dikembalikan setelahnya.
- **Cleaner** untuk cache aplikasi dan file sampah, dengan ukuran nyata dan konfirmasi sebelum menghapus permanen.
- **Kontrol tepi layar:** bar volume dan kecerahan yang keluar dari tepi layar.
- **Peristiwa HP:** charger, baterai penuh dan rendah, mode suara, dan Jangan Ganggu diumumkan di pil.
- **Seni cuaca nyata** untuk kotamu, crash log yang bisa dibaca dan dibagikan, dan banyak perbaikan kecil.

Versi 3.0.0, version code 3, skema pengaturan 3. Pengaturan dari 1.0 dan 2.0 dimigrasikan otomatis.

## Tur fitur

**Island atau Notch.** Pilih bentuknya di *Settings, Style & effects*. Island adalah pil bulat. Notch lebih datar, menempel di tepi atas dan melebar ke tepi itu dengan telinga melengkung kecil, seperti notch kamera. Di landscape, Notch bisa menyala sendiri. Latar sampul yang diburamkan, cahaya berwarna, dan gerak cuaca masing-masing bisa diatur atau dimatikan. Warna bingkai mengikuti warna lagu yang sedang diputar.

**Musik, lirik, dan karaoke.** Kartu musik menampilkan sampul di belakang kontrol, judul dan artis, bar seek, dan tombol transport. Tombol lirik membuka kartu lirik: baris besar yang tersinkron, baris saat ini tebal dan baris lain memudar menurut jaraknya, dengan bar kecil untuk menggeser waktu per 50 ms. Pil yang diciutkan menampilkan baris saat ini. Lirik berasal dari file `.lrc` yang diimpor atau dari LRCLIB bila kamu menyalakannya. File dengan waktu per kata menampilkan **Word sync**, waktu per baris menampilkan **Line sync**, dan teks biasa menampilkan **Unsynced lyrics** dan tidak menggulir sendiri. Tidak ada yang dikarang.

**Karaoke fill [Beta].** Baris saat ini menyala huruf demi huruf saat dinyanyikan ("L", "Lo", "Lov", "Love"), dengan cahaya lembut dan tepi depan yang halus, jadi warnanya mengalir masuk, bukan menyala per huruf. Bisa dinyalakan atau dimatikan di *Settings, Music, Lyrics look* dan dari tampilan lirik. Ditandai Beta karena kebanyakan file lirik hanya punya waktu per baris: pada file seperti itu huruf mengikuti perkiraan dari panjang baris dan jarak ke baris berikutnya. File dengan waktu per kata diikuti dengan tepat. Mati saat *Reduce motion* menyala.

**Idle.** Jam saja, jam + baterai, atau baris penuh: jam, cuaca, dan persen baterai (bawaan). Di HP dengan cutout kamera, pil melebar di sekeliling cutout. Cuaca dari Open-Meteo dengan status memuat, offline, dan basi yang eksplisit, dan ikon cuaca kotamu digambar sebagai vektor yang bergerak: awan, matahari, hujan, hujan deras, salju, dan badai.

**Notifikasi dan peristiwa HP.** Pil menampilkan nama aplikasi, pengirim (atau judul percakapan), dan pratinjau satu baris. Tiga tingkat privasi: hanya nama aplikasi; aplikasi + pengirim; ditambah pratinjau satu baris (maks. 120 karakter). Notifikasi rahasia atau yang masuk saat perangkat terkunci selalu hanya menampilkan nama aplikasi. Notifikasi yang sama tidak diulang. Tombol **Balas** muncul hanya bila notifikasi punya aksi balas. **Peristiwa HP** memakai peek yang sama: charger terpasang, baterai penuh, baterai rendah di 20, 10, dan 5 persen, mode suara berubah, dan Jangan Ganggu. Masing-masing punya saklar di *Settings, Notifications*. Isi pesan hanya ada di memori selama peek tampil: tidak disimpan, tidak di-log, tidak diunggah.

**Panel cepat dan panel kontrol.** Ketuk pil untuk membuka panel cepat: dua halaman tile yang bisa disembunyikan satu per satu. *Quick*: Flashlight, Stopwatch, Record, Alarms, Calendar, Phone. *More*: Internet, Bluetooth, Focus, Volume, Display, Camera, Calculator, Notes, Browser, Apps, Game, Clean, Settings, dan timer rekam manual. Volume, Display, Internet, Bluetooth, dan Focus membuka **panel kontrol yang digambar NOVA PILL sendiri**, bukan panel Android: empat tingkat volume dan mode suara; kecerahan, batas waktu layar, dan mode gelap; Wi-Fi, data seluler, dan mode pesawat; Bluetooth; dan Focus (Jangan Ganggu). Wi-Fi, data seluler, mode pesawat, Bluetooth, dan mode gelap berpindah langsung bila [Shizuku](#shizuku) berjalan dan diizinkan. Tanpa itu, panel memberi tahu dan membuka halaman Android. Tile yang tidak bisa jalan di HP ini memberi tahu, bukan pura-pura.

**Jendela mengambang.** Semuanya satu bingkai: geser lewat bar, ubah ukuran dari sudut, tutup dengan X. *Notes*: disimpan di database lokal; cari, ganti nama, sematkan, simpan otomatis, tempel dari clipboard, bagikan. *Browser*: jendela WebView; cari atau ketik alamat, mundur dan maju, situs desktop, unduhan, dan situs terbaru. *Apps*: daftar aplikasimu dan membukanya di **jendela mengambang sungguhan** (mode freeform Android lewat [Shizuku](#shizuku)), lalu menempelkannya ke separuh kiri, separuh kanan, atau besar. *Kalkulator*: digambar NOVA PILL sendiri.

**Game Boost.** Meter **frame rate, CPU, GPU, memori, dan suhu** secara langsung, dan HUD kecil yang melayang di atas game. Frame rate, CPU, dan GPU dibaca lewat [Shizuku](#shizuku); tanpa itu meter menulis tidak tersedia, bukan angka karangan. **Boost** mengatur Game Mode dan refresh rate lalu mengembalikan semuanya saat selesai. Bisa mulai sendiri saat game dibuka (butuh *Usage access*).

**Cleaner.** Mencari cache aplikasi, file sementara, log, thumbnail lama, dan installer, masing-masing dengan ukuran nyata. Hanya yang kamu nyalakan yang dibersihkan, dan ada konfirmasi sebelum penghapusan permanen. Membersihkan cache aplikasi lain butuh [Shizuku](#shizuku); pencarian file di penyimpanan bersama butuh *All files access*. Tile Clean membersihkan cache aplikasi dengan satu ketukan.

**Kontrol tepi layar.** Bar tipis keluar dari tepi layar; geser untuk mengubah volume atau kecerahan. Pilih sisi dan tingginya. Mengubah kecerahan butuh izin *Ubah pengaturan sistem* yang kamu beri sendiri di Android.

**Updates.** Halaman ini bertanya ke rilis GitHub repositori ini (hanya repositori ini) soal versi yang lebih baru. Bila ada, ia menampilkan catatan rilis, ukuran, dan tanggal, plus tombol **Install now**. Tombol itu mengunduh APK dengan layar progres, memeriksa ukuran, checksum SHA-256 bila GitHub mencantumkannya, nama paket, bahwa version code tidak lebih lama dari yang terpasang, dan bahwa ditandatangani dengan kunci yang sama, lalu menyerahkannya ke pemasang Android. Android tetap meminta konfirmasi setiap pemasangan dan pengaturanmu tetap ada. Tombol abu-abu saat sudah terbaru. Cek saat aplikasi dibuka berjalan paling banyak dua kali sehari dan bisa dimatikan. Versi uji coba selalu ditawari versi uji berikutnya; pemasangan lain bisa ikut lewat *Include pre-releases*.

**Senter.** Status senter dilacak per kamera yang punya flash, dalam lima keadaan: *tidak ada flash, tidak diketahui, mati, nyala, sibuk*. Tekanan mengirim permintaan dan ditandai *pending*; tile menulis On atau Off hanya setelah layanan kamera melaporkannya. Bila tidak ada laporan dalam 1,8 detik, tile menampilkan "belum terkonfirmasi". Pada Android 13 ke atas ada slider kekuatan bila perangkat mendukung. (Ini menggantikan perilaku 1.0 yang menulis "On" tetap.)

**Perekam layar.** Memakai MediaProjection; Android meminta persetujuan setiap kali, begitu juga aplikasi. Foreground service memegang rekaman sehingga tetap jalan saat kamu keluar dari aplikasi. Status: Idle, Preparing, Recording, Stopping, Saved, Error; timer di pil hanya berjalan saat perekam benar-benar merekam. Opsi: 720p/1080p, 30/60 fps, mikrofon, hitung mundur 0/3/5 detik, dan sembunyikan pil saat merekam. Hasil: MP4 di `Movies/NOVA-PILL` lewat MediaStore. **Audio internal tidak didukung**; hanya mikrofon.

**Dari 1.0 dan 2.0.** Timer dan stopwatch, peek panggilan dengan Answer dan Decline, peek notifikasi dengan filter per aplikasi, layout landscape dengan posisi dan ukurannya sendiri, pemilih aplikasi, pengaturan tampilan, gerak, dan perilaku, serta visualizer audio.

## Cara kerja

<p align="center"><img src="docs/images/architecture.png" alt="Arsitektur: sumber, koordinator, UI (ilustrasi desain)" width="100%"></p>

- **`core/`**: Kotlin murni tanpa import Android (state machine, matematika timer, torch tracker, state machine perekam, kalkulator, geometri jendela, pembuat dan pembaca perintah shell, parser FPS/CPU/GPU/Wi-Fi, aturan sampah, logika notes dan browser, aturan peristiwa HP, aturan pembaruan). Bagian inilah yang diuji unit test.
- **`settings/` dan `data/`**: satu objek `NovaSettings` imutabel dengan codec berversi (skema 3; skema 1 dan 2 dimigrasikan saat dibaca), disimpan di DataStore. Notes ada di database SQLite kecil.
- **Sumber**: sesi media, notification listener, timer/stopwatch, callback senter kamera, layanan perekam, baterai, cuaca, peristiwa HP, pemantau game.
- **`IslandCoordinator`**: satu sumber kebenaran; menerapkan state machine, membangun `IslandUi` imutabel dan ukuran jendela, dan menyediakan `IslandActions`.
- **`overlay/ui/`**: UI Compose yang hanya menggambar `IslandUi` dan memanggil `IslandActions`, di jendela `TYPE_APPLICATION_OVERLAY`. Ukuran jendela berasal dari `IslandLayout`, fungsi yang sama dengan yang dipakai UI, jadi jendela dan isinya tidak bisa menyimpang.
- **`system/` dan `shell/`**: bagian yang berbicara ke Android: panel kontrol, mesin freeform, Game Boost, pembersih, peristiwa HP, dan mesin pembaruan. Yang butuh akses lebih tinggi lewat [Shizuku](#shizuku) dan memberi tahu bila tidak ada.

## Gerak buka dan tutup

Jendela overlay adalah bingkai tetap yang hanya membesar atau mengecil di sekitar pil; pilnya digambar di dalamnya. Itulah yang menghilangkan loncatan ke samping saat menutup.

- Lebar, tinggi, radius sudut, dan titik tengah pil adalah empat nilai animasi yang dibaca saat tata letak dan penggambaran, tidak pernah saat komposisi. Animasi yang berjalan tidak merekomposisi panel sama sekali.
- Membuka memakai pegas lembut. Menutup memakai pegas teredam kritis, jadi berhenti tanpa memantul.
- Isi muncul saat pil sudah cukup besar untuk memuatnya (`IslandMotion.reveal`), bukan muncul sebelum wadahnya terbuka. Isi lama memudar sementara isi baru muncul, sekitar 170 ms.
- Jendela baru mengecil setelah gerakan selesai; jedanya diambil dari konstanta yang sama dengan pegas.
- Dengan *Reduce motion* menyala, transisi yang sama lebih singkat dan tanpa lewat batas.

Konstanta dan matematika pegas ada di `IslandMotion`. Unit test-nya mensimulasikan pegas secara numerik: pegas membuka sudah tenang sebelum jendela boleh mengecil dan hanya melewati batas sedikit, dan pegas menutup tidak pernah melewati ukuran akhirnya. Rasa geraknya di layar sungguhan masih harus dikonfirmasi di perangkat.

## Prioritas kartu

Bila beberapa hal berebut pil, satu kartu menang, dengan urutan: **timer selesai, media, timer, rekam, stopwatch, alat**. Notifikasi, panggilan, dan peristiwa HP adalah peek: mengambil pil beberapa detik lalu kartu aktif kembali.

## Peta pengaturan

18 bagian: General, Appearance, Style & effects, Edge controls, Behavior, Notifications, Music, Quick panel, Screen recorder, Record indicator, Floating windows, Game Boost, Cleaner, Landscape, Utilities, Updates, Privacy & Permissions, About & Debug (versi, status, diagnostik, dan crash log).

## Izin

| Izin atau akses | Dipakai untuk | Bila ditolak |
|---|---|---|
| Tampil di atas aplikasi lain (`SYSTEM_ALERT_WINDOW`) | Menggambar pil, jendela mengambang, HUD game, dan bar tepi | Pil tidak bisa tampil |
| Akses notifikasi (listener) | Peek notifikasi dan musik | Tidak ada peek notifikasi dan musik; sisanya jalan |
| Kirim notifikasi (Android 13+) | Notifikasi layanan, timer, dan rekaman | Notifikasi layanan disembunyikan sistem |
| Foreground service (`specialUse`, `mediaProjection`, `microphone`) | Menjaga pil tetap hidup; merekam layar dan suara | Rekaman tidak bisa mulai |
| Rekam audio | Mikrofon di rekaman | Rekaman tanpa suara |
| Lokasi perkiraan | Cuaca lokal (opsional) | Cuaca menampilkan keadaan tidak tersedia |
| Internet, status jaringan dan Wi-Fi | Cuaca, lirik, Updates, jendela Browser, panel Internet | Fitur itu menampilkan keadaan offline |
| Bluetooth connect (Android 12+) | Panel Bluetooth | Panel menampilkan lebih sedikit |
| Receive boot completed | Memulihkan pil setelah restart | Mulai manual |
| Deteksi rekam layar (Android 15+) | Sinyal rekam milik Android untuk indikator rekam | Timer manual tetap jalan |
| Akses Jangan Ganggu (diberi manual) | Mengganti Focus dan mode Silent di panel | Panel memintanya, atau [Shizuku](#shizuku) bisa menggantikannya |
| Ubah pengaturan sistem (`WRITE_SETTINGS`, diberi manual) | Bar kecerahan tepi dan panel Display | Kecerahan tidak bisa diubah dari aplikasi |
| Usage access (`PACKAGE_USAGE_STATS`, diberi manual) | Menyembunyikan pil di aplikasi tertentu, memulai Game Boost saat game dibuka, ukuran cache tiap aplikasi | Tiga hal itu tidak jalan |
| All files access (`MANAGE_EXTERNAL_STORAGE`, diberi manual) | Hanya pencarian file sementara, log, dan installer di Cleaner | Pencarian itu mati; tidak ada yang dibaca |
| Pasang aplikasi tak dikenal (`REQUEST_INSTALL_PACKAGES`) | Hanya Updates, untuk menyerahkan rilis ke pemasang Android | Kamu tetap bisa membuka halaman rilis dan memasang file-nya sendiri |

Persetujuan tangkap layar milik sistem terpisah dan ditanyakan setiap kali merekam. Android mengonfirmasi setiap pemasangan pembaruan di dialognya sendiri.

## Shizuku

[Shizuku](https://shizuku.rikka.app/) adalah aplikasi terpisah yang memungkinkan aplikasi lain menjalankan beberapa perintah sistem dengan izinmu. NOVA PILL tidak pernah membutuhkannya untuk mulai, dan tidak ada yang rusak tanpanya: setiap fitur yang membutuhkannya memberi tahu dan membuka halaman Android. Dengan Shizuku berjalan dan diizinkan kamu mendapat: meter frame rate, CPU, dan GPU di Game Boost; saklar langsung Wi-Fi, data seluler, mode pesawat, Bluetooth, dan mode gelap di panel kontrol; jendela aplikasi mengambang sungguhan di Apps; dan pembersihan cache aplikasi lain di Cleaner. Perintahnya berjalan di HP kamu saja, dan hanya saat kamu menekan sesuatu.

## Build di GitHub

1. Dorong proyek ke repositori. Buka tab **Actions** dan workflow **Android build**.
2. Ia menyiapkan JDK 17, Android SDK, dan Gradle, membangun APK debug (`:app:assembleDebug`) dan APK release (`:app:assembleRelease`), menjalankan unit test (`:app:testDebugUnitTest`) dan Android Lint, lalu mengunggah APK sebagai artefak **`nova-pill-debug-apk`** dan **`nova-pill-release-apk`** beserta laporan tes dan lint.
3. Kedua APK ditandatangani dengan satu kunci bersama yang disimpan di repositori (`app/debug.keystore`), jadi setiap build menimpa build sebelumnya. Kunci itu publik dan tidak membuktikan siapa yang membuat file; tidak ada rahasia yang dibutuhkan atau disimpan. Tipe release tidak bisa di-debug sehingga animasi terasa lebih mulus; tidak ada yang diciutkan atau diganti namanya.

Terakhir diverifikasi di GitHub Actions: commit `d487f11` (2026-12-06), kedua run Android build hijau: APK debug dan APK release jadi, unit test lulus, dan Android Lint selesai. Workflow rilis pertama kali berjalan pada tag `v3.0.0-beta.1` (run 47587284759): menjalankan unit test, membangun APK release, dan melampirkan `NOVA-PILL-3.0.0-beta.1.apk` serta catatannya ke pre-release. Commit sesudahnya hanya mengubah dokumentasi. Belum ada yang memasang APK itu di HP.

## Rilis dan pembaruan

Rilis dibuat dengan mendorong tag seperti `v3.0.0-beta.1`. Workflow **Publish release** memeriksa tag sama dengan `versionName`, menjalankan unit test, membangun APK release, menamainya `NOVA-PILL-<versi>.apk`, dan membuat rilis GitHub dengan catatan dari `docs/release-notes/<versi>.md`. Versi dengan tanda hubung (misalnya `3.0.0-beta.1`) terbit sebagai **pre-release**. Halaman *Updates* di aplikasi membaca rilis-rilis ini. Kalau tag tidak bisa dipush dari tempat kamu bekerja, buat rilisnya di halaman Releases; workflow lalu menambahkan APK dan mengisi yang kamu kosongkan. Panduan langkah demi langkah, termasuk aturan `versionCode`, ada di [`docs/RELEASING.md`](docs/RELEASING.md).

## Pengujian

- **Dijalankan lokal:** 409 unit test untuk logika bebas Android, dikompilasi dengan `kotlinc` dan dijalankan dengan JUnit: codec pengaturan dan migrasinya, state machine, matematika layout dan gerak (termasuk simulasi pegas numerik), torch tracker, state machine perekam, kalkulator, geometri jendela, teks notifikasi, filter dan dedup, parser lirik, sinkron, karaoke, dan pencocok lagu, matematika timer, pembantu JSON, kode cuaca, rute pengaturan, perintah shell dan hasilnya, parser FPS, CPU, GPU, dan Wi-Fi, aturan Cleaner, logika Notes dan Browser, meter game, peristiwa HP, serta aturan pembaruan dan pembaca catatan rilis.
- **Terverifikasi di GitHub Actions:** build Gradle mengompilasi seluruh lapisan Android, menghasilkan APK, dan menjalankan unit test yang sama ditambah `PeekTimerTest`, yang butuh `kotlinx-coroutines-test`. Android Lint juga berjalan dan laporannya diunggah.
- **Belum diuji:** semua yang butuh runtime Android: jendela overlay, animasi di layar sungguhan, senter kamera, MediaProjection, MediaStore, notification listener, Shizuku, pemasang, DataStore, SQLite, WebView, dan UI Compose secara utuh. Build hijau membuktikan kode bisa dikompilasi dan dikemas, bukan bahwa ia bekerja di HP.
- **Bagianmu:** [`docs/MANUAL_TEST_CHECKLIST.md`](docs/MANUAL_TEST_CHECKLIST.md) berisi yang perlu dicoba di perangkat. [`docs/V3_REPORT.md`](docs/V3_REPORT.md) adalah laporan lengkap perubahan dan status tiap fitur.

## Status

Label: **SELESAI & TERVERIFIKASI**, **DIIMPLEMENTASIKAN, MENUNGGU UJI DI PERANGKAT**, **SEBAGIAN**, **TIDAK DIDUKUNG**, **BELUM DIIMPLEMENTASIKAN**. Perilaku di perangkat tidak pernah disebut terverifikasi hanya karena kode bisa dikompilasi atau terlihat benar; "terverifikasi" berarti tes atau run CI benar-benar berjalan dan lulus.

| Area | Status |
|---|---|
| Build Gradle seluruh aplikasi dan unit test di GitHub Actions | SELESAI & TERVERIFIKASI (commit `d487f11`) |
| State machine pulau dan prioritas kartu, codec pengaturan dan migrasi | SELESAI & TERVERIFIKASI (hanya logikanya) |
| Gerak buka dan tutup | DIIMPLEMENTASIKAN, MENUNGGU UJI (matematika pegas diuji) |
| Kartu musik dan lirik, pil musik ringkas | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Lirik karaoke [Beta] | DIIMPLEMENTASIKAN, MENUNGGU UJI (perkiraan untuk file berwaktu per baris; aturan isi diuji) |
| Island dan Notch, notch landscape, blur, cahaya warna | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Seni cuaca dan panel idle | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Peek notifikasi, balas dari peek | DIIMPLEMENTASIKAN, MENUNGGU UJI (balas hanya bila notifikasi menyediakan) |
| Peristiwa HP | DIIMPLEMENTASIKAN, MENUNGGU UJI (aturan diuji) |
| Panel kontrol (Volume, Display, Internet, Bluetooth, Focus) | DIIMPLEMENTASIKAN, MENUNGGU UJI (saklar langsung butuh Shizuku) |
| Notes dan Browser mengambang | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Jendela Apps, freeform sungguhan | DIIMPLEMENTASIKAN, MENUNGGU UJI (butuh Shizuku dan perangkat yang mendukung freeform) |
| Game Boost (meter, HUD, boost) | DIIMPLEMENTASIKAN, MENUNGGU UJI (frame rate, CPU, GPU butuh Shizuku) |
| Cleaner | DIIMPLEMENTASIKAN, MENUNGGU UJI (aturan diuji) |
| Kontrol tepi layar | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Updates: cek, unduh, verifikasi, pasang | DIIMPLEMENTASIKAN, MENUNGGU UJI (aturan diuji) |
| Workflow rilis (tag, build, terbit) | SELESAI & TERVERIFIKASI (run 47587284759 menerbitkan pre-release 3.0.0-beta.1) |
| Senter mengikuti status nyata | DIIMPLEMENTASIKAN, MENUNGGU UJI (tracker diuji) |
| Perekam layar (video ke `Movies/NOVA-PILL`, mikrofon) | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Audio internal perekam | TIDAK DIDUKUNG |
| Kalkulator mengambang internal | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Pengaturan 18 bagian, crash log | DIIMPLEMENTASIKAN, MENUNGGU UJI |
| Fitur dari 1.0 dan 2.0 | DIIMPLEMENTASIKAN, MENUNGGU UJI (uji ulang setelah 3.0) |

## Batasan

- Overlay tidak bisa menggambar di atas sebagian layar sistem (misalnya layar kunci di banyak perangkat, dialog aman, permintaan izin).
- Tangkapan layar konten terlindungi (aplikasi yang memblokir screenshot, video DRM) menjadi hitam. Itu aturan Android, bukan bug.
- Tidak ada audio perangkat di rekaman.
- Karaoke adalah perkiraan untuk file lirik yang hanya berwaktu per baris. Itu sebabnya ditandai Beta.
- Meter frame rate, CPU, dan GPU, saklar langsung jaringan dan Bluetooth, jendela aplikasi mengambang sungguhan, dan pembersihan cache aplikasi lain butuh Shizuku.
- Freeform juga bergantung perangkat. Bila tidak ada, aplikasi dibuka biasa.
- Balas dari peek hanya bila aplikasi lain menyediakan aksi balas.
- Cuaca butuh internet dan, untuk cuaca lokal, lokasi perkiraan.
- Android 8 dan 9: rekaman disimpan di folder Movies milik aplikasi, bukan folder galeri bersama.
- Sebagian produsen membatasi overlay dan layanan latar belakang lebih dari yang diwajibkan Android; pengaturan optimasi baterai mungkin perlu diubah.
- Build ditandatangani dengan kunci publik bersama. Saling menimpa bisa, tetapi kunci itu tidak membuktikan siapa pembuat file, dan build dengan kunci lain tidak bisa dipasang di atasnya.

## Privasi

- Tanpa akun, tanpa analitik, tanpa iklan. Crash log disimpan hanya di HP dan dibagikan hanya bila kamu menekan *Share crash log*.
- Isi notifikasi dibaca dari sistem hanya untuk menampilkan peek. Ia tetap di memori, tidak disimpan, tidak di-log, tidak dikirim.
- Permintaan jaringan: cuaca (koordinat perkiraan, ke Open-Meteo), lirik (judul, artis, dan durasi lagu, ke LRCLIB, hanya bila kamu menyalakannya), cek dan unduhan pembaruan (ke GitHub, yang melihat alamat IP dan versi aplikasi dan Android; bisa dimatikan), dan situs yang kamu buka di jendela Browser. Tidak ada yang lain yang keluar dari perangkat.
- Notes dan situs terbaru Browser disimpan di perangkat. Cleaner membaca nama dan ukuran file hanya di perangkat dan menampilkannya padamu; ia hanya menghapus yang kamu konfirmasi.
- Rekaman layar disimpan di perangkat saja. Aplikasi tidak pernah mengunggahnya.

## Struktur proyek

```
app/src/main/java/app/novapill/android/
  core/        logika murni: state machine, timer, torch tracker, perekam, kalkulator, geometri,
               perintah shell dan parser, aturan sampah, logika notes dan browser, peristiwa HP, aturan pembaruan
  settings/    model dan codec NovaSettings (skema 3, migrasi dari 1 dan 2)
  data/        repositori DataStore, database notes, preferensi browser
  overlay/     jendela pulau, koordinator, layout, gerak, jendela mengambang, bar tepi
  overlay/ui/  UI Compose: root, panel, panel cepat, media, lirik, karaoke, jendela mengambang
  media/       pemantau sesi media
  lyrics/      parser LRC, sinkron, karaoke, pencocok lagu, repositori LRCLIB
  notif/       hub listener, kebijakan teks, dedup, filter, balas cepat
  record/      layanan perekam MediaProjection, layar persetujuan, hub
  service/     foreground service, boot receiver, channel, receiver timer, notification listener
  shell/       persiapan dan shell Shizuku
  system/      panel kontrol, mesin freeform, Game Boost, pembersih, peristiwa HP, mesin pembaruan
  perm/        pembantu izin
  util/        senter, cuaca, baterai, volume, jam, crash log, pembantu JSON, aplikasi sistem
  ui/          layar aplikasi (intro, wizard, dashboard, pengaturan), tema, komponen
app/src/test/  unit test untuk logika di atas
docs/          checklist uji manual, laporan V2 dan V3, catatan rilis, panduan rilis, gambar
.github/workflows/android-build.yml, release.yml
```

## Lisensi

Belum ada lisensi yang dipilih. Sampai pemilik menambahkan file `LICENSE`, semua hak dilindungi.

## Kredit

[Open-Meteo](https://open-meteo.com/) untuk data cuaca, [LRCLIB](https://lrclib.net/) untuk lirik tersinkron, [Shizuku](https://shizuku.rikka.app/) untuk integrasi opsional, serta Kotlin, AndroidX, Jetpack Compose, OkHttp, dan kotlinx.coroutines.
