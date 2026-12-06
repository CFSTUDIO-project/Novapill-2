# NOVA PILL V3: laporan akhir

Laporan ini mengikuti format laporan V2. Satu hal harus jelas sejak awal: **lapisan Android (Compose, overlay, kamera, MediaProjection, notifikasi, Shizuku, pemasang pembaruan) sudah berhasil dikompilasi dan di-build di GitHub Actions (APK debug dan release jadi, unit test lulus), tetapi belum dijalankan di perangkat.** Build hijau membuktikan kode bisa dikompilasi dan dikemas, bukan bahwa fiturnya bekerja di HP. Yang dijalankan sungguhan: 409 unit test logika murni (lokal) serta build dan unit test Gradle di CI. Hasilnya ada di repositori (cabang `v3`, pull request #2) dan sebagai pre-release **3.0.0-beta.1** di halaman Releases.

## 1. RINGKASAN PERBAIKAN V3

- Animasi buka dan tutup pil ditulis ulang: gerak dibaca saat tata letak dan penggambaran (bukan komposisi), membuka memakai pegas lembut, menutup memakai pegas teredam kritis, isi muncul saat pil cukup besar, dan jendela baru mengecil setelah gerak selesai.
- Loncatan pil ke samping saat menutup diperbaiki di akar: jendela overlay kini bingkai tetap dan pil ditempatkan di dalamnya, dengan penangkap sentuhan terpisah untuk pil yang diciutkan.
- Musik: kartu musik, kartu lirik, dan pil musik ringkas sesuai foto referensi; cahaya dan bingkai berwarna lagu; latar sampul diburamkan (bisa diatur); **lirik karaoke [Beta]** dengan saklar ON/OFF.
- Bentuk Island atau Notch (Notch juga menyala sendiri di landscape), seni cuaca vektor yang nyata, dan halaman *Style & effects*.
- Panel kontrol sendiri (Volume, Display, Internet, Bluetooth, Focus) dengan mesin shell Shizuku untuk saklar langsung.
- Jendela mengambang: Notes (SQLite), Browser (WebView), Apps dengan jendela freeform sungguhan (Shizuku), semua di satu bingkai bersama; kalkulator tidak lagi crash.
- Game Boost: frame rate sungguhan, CPU, GPU, memori, suhu, HUD game, boost dan pemulihannya.
- Cleaner: cache aplikasi dan file sampah sungguhan dengan ukuran nyata dan konfirmasi sebelum hapus permanen.
- Kontrol tepi layar (volume dan kecerahan), peristiwa HP di pil (charger, baterai, mode suara, Jangan Ganggu).
- Fitur Updates: cek rilis GitHub, catatan rilis, unduh dengan layar loading, verifikasi, pasang; tombol abu-abu saat sudah terbaru; hiasan.
- Proses rilis: workflow *Publish release*, kunci tanda tangan bersama yang disematkan, tipe APK release yang tidak bisa di-debug (lebih mulus), catatan rilis dua bahasa, dan pre-release 3.0.0-beta.1.
- Crash log yang bisa dilihat, dibagikan, dan dihapus di *About & Debug*.
- README (Inggris dan Indonesia) ditulis ulang, CHANGELOG, checklist uji manual, dan panduan rilis (`docs/RELEASING.md`).

## 2. PERMINTAAN PENGGUNA DAN STATUSNYA

| Permintaan | Hasil | Status |
|---|---|---|
| UI sendiri untuk volume, Wi-Fi, dan sejenisnya | Panel kontrol sendiri + mesin shell (step 9) | IMPLEMENTED, DEVICE TEST PENDING |
| Kalkulator mengambang crash | Diperbaiki, plus kartu Tools ringkas (step 1) | IMPLEMENTED, DEVICE TEST PENDING |
| Panel Tools kembali ke pil idle | Diperbaiki (step 1 dan 3) | IMPLEMENTED, DEVICE TEST PENDING |
| Freeform sungguhan | Jendela Apps + mesin freeform lewat Shizuku (step 10) | IMPLEMENTED, DEVICE TEST PENDING (butuh Shizuku dan perangkat yang mendukung) |
| Notes dan Browser mengambang | Step 7 dan 8 | IMPLEMENTED, DEVICE TEST PENDING |
| Game Boost dengan FPS sungguhan | Step 11 | IMPLEMENTED, DEVICE TEST PENDING (FPS, CPU, GPU butuh Shizuku) |
| Pembersih sampah sungguhan | Step 12 | IMPLEMENTED, DEVICE TEST PENDING |
| Bar volume dan kecerahan di tepi layar | Step 6 | IMPLEMENTED, DEVICE TEST PENDING |
| Pengaturan gaya Notch dan notch landscape | Step 3 dan 5 | IMPLEMENTED, DEVICE TEST PENDING |
| UI musik dan lirik seperti foto | Step 4 | IMPLEMENTED, DEVICE TEST PENDING |
| Bingkai berwarna lagu, pil musik ringkas | Step 4 dan 5 | IMPLEMENTED, DEVICE TEST PENDING |
| Cuaca vektor nyata | Step 3 | IMPLEMENTED, DEVICE TEST PENDING |
| Blur bisa diatur | Step 5 | IMPLEMENTED, DEVICE TEST PENDING |
| Animasi mulus, tutup tanpa glitch | Step 3 dan 15 | IMPLEMENTED, DEVICE TEST PENDING |
| Fitur Updates dengan layar loading dan tombol abu-abu | Step 13 | IMPLEMENTED, DEVICE TEST PENDING |
| Ide lain bergaya Dynamic Island | Peristiwa HP (step 14) | IMPLEMENTED, DEVICE TEST PENDING |
| Lirik karaoke ON/OFF dengan label [Beta] | Step 15 | IMPLEMENTED, DEVICE TEST PENDING (perkiraan untuk file berwaktu per baris) |
| Pre-release agar bisa diunduh langsung | Step 16 dan 18: workflow, catatan, APK release | TERBIT 2026-12-06 (bagian 7); APK-nya belum dipasang di HP, DEVICE TEST PENDING |
| Buka dan tutup lebih mulus lagi | Step 15 | IMPLEMENTED, DEVICE TEST PENDING |
| Teks pre-release agar orang tahu | `docs/release-notes/3.0.0-beta.1.md` (Inggris dan Indonesia) | TERBIT bersama rilis (8.166 karakter) |

## 3. RIWAYAT COMMIT (cabang `v3`, dari `main` di `6730da1`)

| Commit | Tanggal | Isi |
|---|---|---|
| `6730da1` | 2026-11-28 | Step 1: kalkulator mengambang dan kartu Tools ringkas diperbaiki |
| `3267d12` | 2026-11-29 | Step 2 (bagian): logika murni untuk perintah shell, tugas freeform, FPS nyata, CPU/GPU, Wi-Fi, ikon baru |
| `c85b6e0` | 2026-11-29 | Step 3: pil berkedip ke samping saat menutup diperbaiki (bingkai tetap, penempatan absolut, penangkap sentuhan), gaya Notch, pengaturan baru |
| `b266b38` | 2026-11-29 | Perbaikan kompilasi IslandRoot, cuaca nyata dan ikon cuaca bergerak |
| `2318638` | 2026-11-29 | Step 4: kartu musik dan lirik sesuai foto, pil musik ringkas, tombol beranimasi |
| `5a6eac9` | 2026-11-29 | Perbaikan impor di Panels |
| `f9b4a61` | 2026-11-30 | Step 5: halaman Style & effects (kartu Island/Notch, blur, cahaya warna, gerak cuaca) |
| `4e60173` | 2026-11-30 | Step 6: bar volume dan kecerahan di tepi, halaman Edge controls |
| `a1df966` | 2026-12-01 | Step 7: jendela Notes (SQLite), bingkai jendela bersama, tile Notes |
| `669cd0f` | 2026-12-01 | Step 8: jendela Browser (WebView), situs terbaru, situs desktop, unduhan |
| `6323462` | 2026-12-02 | Step 9: panel kontrol sendiri dan mesin shell Shizuku |
| `54c580f` | 2026-12-02 | Step 10: jendela Apps dan mesin freeform sungguhan |
| `00e4a7e` | 2026-12-03 | Step 11: Game Boost |
| `a800570` | 2026-12-03 | Step 12: Cleaner |
| `9c69912` | 2026-12-04 | Step 13: halaman Updates, alur pasang, hiasan, kunci debug yang disematkan |
| `84e22b9` | 2026-12-04 | Perbaikan build halaman Updates (kilau memakai alpha biasa) |
| `79ab88f` | 2026-12-04 | Step 14: peristiwa HP di pil |
| `269a59d` | 2026-12-05 | Step 15: karaoke [Beta] dan buka/tutup lebih mulus |
| `037c119` | 2026-12-05 | Step 16: persiapan pre-release 3.0.0-beta.1 |
| `51e7242` | 2026-12-05 | Step 17: dokumen (CHANGELOG, panduan rilis, checklist uji, laporan V3) |
| `d487f11` | 2026-12-05 | Step 18: workflow rilis menerima rilis buatan tangan; status pre-release dijujurkan. **Tag `v3.0.0-beta.1` menunjuk commit ini.** |

Sampai step 18, 20 commit di PR #2: 128 file berubah, 19.078 baris ditambah dan 694 dihapus dibandingkan `main` (`6730da1`). Step 19 hanya mencatat hasil rilis di dokumen.

## 4. ANIMASI BUKA DAN TUTUP

**Akar masalah yang ditemukan:**
1. Nilai animasi dibaca saat komposisi, jadi setiap frame merekomposisi panel yang sedang membesar.
2. Pegas terlalu cepat dan kurang teredam, jadi pil memantul.
3. Isi panel muncul sebelum wadahnya cukup besar, jadi terlihat "pop".
4. Membuka dan menutup memakai pegas yang sama.
5. Jendela overlay dikecilkan dengan jeda yang tidak terkait dengan fisika pegas, sehingga bisa terpotong atau berkedip.

**Perbaikan:**
- `PillMorph` menyimpan lebar, tinggi, radius sudut, dan titik tengah sebagai empat `Animatable`, dibaca hanya di fase tata letak, penempatan, dan gambar. Animasi tidak merekomposisi panel.
- Membuka: pegas lembut (redaman 0,88, kekakuan 230). Menutup: pegas teredam kritis (redaman 1,0, kekakuan 420), jadi tanpa pantulan. Dengan *Reduce motion*: tween 140 ms.
- Isi muncul sesuai ukuran pil (`IslandMotion.reveal`, `contentAlpha`, `contentScale`), bukan sesuai waktu. Pergantian kartu memakai crossfade 170 ms.
- Jendela mengecil setelah `SETTLE_MS` (640 ms; 240 ms untuk reduce motion), dari konstanta yang sama.
- Bingkai jendela tetap dan pil ditempatkan di dalamnya, jadi tidak ada loncatan ke samping saat menutup (step 3).

**Bukti:** `IslandMotionTest` (11 tes) mensimulasikan pegas secara numerik: pegas membuka sudah tenang sebelum jendela boleh mengecil dan hanya melewati batas sedikit, pegas menutup tidak pernah di bawah ukuran akhirnya dan tidak lebih lambat dari membuka, serta rampa `reveal` tidak melompat. **Belum terbukti:** rasa geraknya di layar sungguhan. Angka-angkanya mungkin perlu disetel setelah uji di perangkat.

## 5. MUSIK, LIRIK, KARAOKE

- Kartu musik dan kartu lirik mengikuti foto referensi; pil ringkas menampilkan baris lirik saat ini; bingkai dan cahaya mengikuti warna lagu; latar sampul diburamkan dan bisa diatur.
- **Karaoke fill [Beta]:** baris saat ini menyala huruf demi huruf dengan cahaya lembut dan tepi depan yang halus. `KaraokeFill.filledChars` (murni, 14 tes) menghitung berapa huruf yang sudah terisi: tepat bila file lirik punya waktu per kata, perkiraan bila hanya per baris (90 ms per huruf, minimum 900 ms, maksimum 7 detik, dan jarak 8 detik untuk baris terakhir). Digambar hanya di fase gambar, tanpa rekomposisi per frame. Saklar ON/OFF ada di *Settings, Music, Lyrics look* dan di tampilan lirik, berlabel [Beta], dan mati saat *Reduce motion* menyala.
- Label jujur: **Word sync**, **Line sync**, **Unsynced lyrics**. Teks tanpa waktu tidak pernah menggulir sendiri.

## 6. ALAT SISTEM

- **Panel kontrol** (Volume, Display, Internet, Bluetooth, Focus) digambar NOVA PILL. Saklar langsung Wi-Fi, data seluler, mode pesawat, Bluetooth, dan mode gelap memakai mesin shell Shizuku; tanpa Shizuku panel memberi tahu dan membuka halaman Android. Perintah dan hasilnya diuji sebagai logika murni.
- **Jendela mengambang** berbagi satu bingkai (geser, ubah ukuran, tutup). Notes disimpan di SQLite. Browser memakai WebView. Apps membuka aplikasi di jendela freeform sungguhan lewat Shizuku bila perangkat mendukung.
- **Game Boost:** FPS, CPU, GPU dibaca lewat Shizuku dan diparse dengan logika murni yang diuji; tanpa Shizuku meter menulis tidak tersedia. Boost mengatur Game Mode dan refresh rate lalu memulihkannya.
- **Cleaner:** aturan sampah diuji; pembersihan cache aplikasi lain butuh Shizuku; pencarian di penyimpanan bersama butuh All files access; ada konfirmasi sebelum penghapusan permanen.
- **Kontrol tepi layar** dan **peristiwa HP** (aturan peristiwa diuji sebagai logika murni).

## 7. UPDATES DAN RILIS

- **Updates:** `UpdateRules.evaluate` memilih rilis yang lebih baru (versi uji coba hanya bila diminta, atau bila aplikasi yang terpasang sendiri adalah versi uji), `UpdateEngine` menjalankan cek, unduh, verifikasi (ukuran, SHA-256 bila ada, nama paket, version code tidak lebih lama, kunci tanda tangan sama), lalu PackageInstaller. Catatan rilis dibaca oleh `ReleaseNotes.parse`; bagian di antara penanda `<!-- app-notes:start -->` dan `<!-- app-notes:end -->` saja yang tampil di aplikasi, sehingga halaman GitHub bebas memuat sambutan, cara pasang, dan terjemahan.
- **Kunci tanda tangan:** semua build ditandatangani dengan `app/debug.keystore` yang disimpan di repositori, jadi setiap build menimpa build sebelumnya. Kunci ini publik dan tidak membuktikan siapa pembuat file. Build dari sebelum 3.0.0-beta.1 memakai kunci acak dan harus dihapus sekali.
- **Tipe release:** rilis GitHub memakai tipe `release` (tidak bisa di-debug, tanpa penciutan), yang jauh lebih mulus untuk animasi Compose daripada tipe debug, ditandatangani dengan kunci bersama yang sama. CI membangunnya di setiap run (`nova-pill-release-apk`).
- **Workflow `Publish release`:** dijalankan oleh tag `vX.Y.Z[-label.N]`, memeriksa tag sama dengan `versionName`, menjalankan unit test, membangun APK release, menamainya `NOVA-PILL-<versi>.apk`, dan membuat rilis dengan catatan dari `docs/release-notes/<versi>.md`; versi dengan tanda hubung terbit sebagai pre-release. Panduannya di `docs/RELEASING.md`.
- **Pre-release 3.0.0-beta.1: TERBIT (2026-12-06 07:21 WIB)**, <https://github.com/CFSTUDIO-project/Novapill-2/releases/tag/v3.0.0-beta.1>. Sesi tempat saya bekerja menolak push tag (HTTP 403; cabang `v3` bisa dipush), dan karena itu penolakan kebijakan, saya tidak mencari jalan memutar. Pemilik repo membuat rilisnya sendiri di halaman Releases. Percobaan pertama salah target: tag terbuat di `main` (`6730da1`) yang belum punya workflow, jadi tidak ada yang berjalan; rilis dan tag dihapus. Percobaan kedua memakai Target `v3`: tag menunjuk `d487f11`, workflow *Publish release* berjalan otomatis (run 47587284759, sekitar 3,5 menit, sukses): menjalankan unit test, membangun APK release, lalu menambahkan `NOVA-PILL-3.0.0-beta.1.apk` (8.167.074 byte, sha256 `ff42b56a…80c6` menurut GitHub), mengisi deskripsi yang dikosongkan dengan catatan dua bahasa (8.166 karakter), dan menjaga label pre-release. Ini sekaligus uji sungguhan pertama untuk cabang "rilis sudah ada" di workflow. **Belum diuji:** memasang APK itu di HP, dan alur pembaruan dalam aplikasi (butuh beta.2 dengan versionCode lebih tinggi).

## 8. PENGUJIAN

**Dijalankan:**
- 409 unit test logika murni lokal (kompilasi `kotlinc` + JUnit lewat skrip lokal): hasil OK. Cakupan: codec pengaturan dan migrasi, state machine, layout, matematika gerak (simulasi pegas), torch tracker, state machine perekam, kalkulator, geometri jendela, teks, filter dan dedup notifikasi, parser lirik, sinkron, karaoke, dan pencocok lagu, timer, JSON, kode cuaca, rute, perintah shell dan hasilnya, parser FPS, CPU, GPU, dan Wi-Fi, aturan Cleaner, logika Notes dan Browser, meter game, peristiwa HP, aturan pembaruan dan pembaca catatan rilis. Total 38 file tes; `PeekTimerTest` hanya berjalan di CI karena butuh `kotlinx-coroutines-test`.
- Pemeriksaan statis lokal (impor, simbol proyek, pemanggilan konstruktor, resource): hanya sisa positif palsu yang sudah dikenal (`BuildConfig` dan `R` yang dibuat saat build).
- Build GitHub Actions: step 14 (commit `79ab88f`, run push 47327589115 dan PR 47327598246), step 15 (commit `269a59d`, run push 47504843983 dan PR 47504848030), semuanya hijau: `:app:assembleDebug`, `:app:testDebugUnitTest`, Android Lint. Step 16 (commit `037c119`, run push 47531117822 dan PR 47531122548): hijau, termasuk langkah baru *Build release APK* (pertama kali varian release dikompilasi), *Upload release APK*, unit test, dan Android Lint. Step 17 (`51e7242`, run 47531759484 dan 47531763755) dan step 18 (`d487f11`, run 47585169848 dan 47585172843): hijau. Workflow *Publish release* pada tag `v3.0.0-beta.1` (run 47587284759): sukses dan menerbitkan rilis.
- Run yang pernah gagal dan sudah diperbaiki: kompilasi halaman Updates gagal karena `AnimatedVisibility` di dalam `ColumnScope` (run 47270960896; diganti alpha biasa di `84e22b9`); beberapa kesalahan nama kecil (`Permissions.canInstall` menjadi `canInstallApps`, bentrok nama kelas privat `Tone` menjadi `ButtonTone`) ditemukan dan diperbaiki oleh CI.

**Tidak dijalankan:**
- Pengujian di perangkat fisik atau emulator.
- Alur pasang pembaruan sungguhan (butuh dua rilis berurutan di HP).
- Review independen oleh agen lain.

## 9. KETERBATASAN

- Build hijau tidak menjamin perilaku di HP: semua yang butuh perangkat perlu diuji dengan `docs/MANUAL_TEST_CHECKLIST.md`.
- Overlay tidak bisa tampil di atas sebagian layar sistem; sebagian produsen membatasi overlay dan layanan latar.
- Konten yang diblokir untuk tangkapan layar terekam hitam; audio internal tidak didukung.
- Karaoke adalah perkiraan untuk file lirik berwaktu per baris.
- FPS, CPU, GPU, saklar langsung jaringan dan Bluetooth, jendela aplikasi freeform sungguhan, dan pembersihan cache aplikasi lain butuh Shizuku; freeform juga bergantung perangkat.
- Kunci tanda tangan bersama itu publik. Build dengan kunci lain tidak bisa dipasang di atasnya.
- Sesi kerja saya hanya bisa mendorong cabang: push tag ditolak (HTTP 403) dan unduhan artefak Actions diblokir. Karena itu rilis dibuat oleh pemilik repo di halaman Releases, dan saya tidak bisa mengirim APK-nya lewat chat.
- Repositori belum punya file `LICENSE`; sampai pemilik memilih lisensi, semua hak dilindungi.

## 10. STATUS AKHIR PER FITUR

| Fitur | Status |
|---|---|
| Build Gradle seluruh aplikasi + unit test di GitHub Actions | DONE & VERIFIED (lihat bagian 8) |
| State machine pulau, prioritas kartu, codec pengaturan, migrasi 1 dan 2 ke 3 | DONE & VERIFIED (logika saja) |
| Matematika pegas buka/tutup, aturan isi karaoke, aturan pembaruan, parser catatan rilis | DONE & VERIFIED (logika saja) |
| Gerak buka dan tutup di layar | IMPLEMENTED, DEVICE TEST PENDING |
| Kartu musik, lirik, pil musik ringkas, bingkai warna lagu | IMPLEMENTED, DEVICE TEST PENDING |
| Lirik karaoke [Beta] | IMPLEMENTED, DEVICE TEST PENDING |
| Island, Notch, notch landscape, blur, cahaya warna | IMPLEMENTED, DEVICE TEST PENDING |
| Cuaca vektor dan panel idle | IMPLEMENTED, DEVICE TEST PENDING |
| Peek notifikasi, balas dari peek | IMPLEMENTED, DEVICE TEST PENDING (balas hanya bila notifikasi menyediakan) |
| Peristiwa HP | IMPLEMENTED, DEVICE TEST PENDING |
| Panel kontrol sendiri | IMPLEMENTED, DEVICE TEST PENDING (saklar langsung butuh Shizuku) |
| Notes dan Browser mengambang | IMPLEMENTED, DEVICE TEST PENDING |
| Apps dan freeform sungguhan | IMPLEMENTED, DEVICE TEST PENDING (Shizuku dan perangkat yang mendukung) |
| Game Boost | IMPLEMENTED, DEVICE TEST PENDING (FPS, CPU, GPU butuh Shizuku) |
| Cleaner | IMPLEMENTED, DEVICE TEST PENDING |
| Kontrol tepi layar | IMPLEMENTED, DEVICE TEST PENDING |
| Updates (cek, unduh, verifikasi, pasang) | IMPLEMENTED, DEVICE TEST PENDING |
| Crash log di About & Debug | IMPLEMENTED, DEVICE TEST PENDING |
| Flashlight, perekam layar, kalkulator, fitur lama 1.0 dan 2.0 | IMPLEMENTED, DEVICE TEST PENDING (uji ulang) |
| Audio internal perekam | NOT SUPPORTED |
| Workflow rilis | DONE & VERIFIED (run 47587284759 sukses dan menerbitkan rilis) |
| Pre-release 3.0.0-beta.1 di halaman Releases | DONE & VERIFIED sebagai rilis (APK, catatan, label); memasang APK-nya di HP: DEVICE TEST PENDING |

Tidak ada fitur yang diberi label DONE & VERIFIED hanya karena tampilannya atau karena berhasil dikompilasi; label itu di tabel ini hanya dipakai untuk logika yang dijalankan unit test dan untuk build di CI.

## 11. CATATAN TENTANG PERINTAH YANG DIMINTA

Permintaan V3 menyebut `/deep-research`, `/import-memory`, dan `/skill-creator`. Riset dilakukan langsung. `/import-memory` dan `/skill-creator` **tidak dijalankan**: keduanya tidak diperlukan untuk membangun aplikasi, dan permintaannya tidak menyertakan memori untuk diimpor maupun skill yang harus dibuat. `/find-skills` hanya dipakai untuk mencari, tanpa memasang apa pun.
