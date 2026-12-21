# PRD — SaPlayer

**Package:** `com.saplayer.app`
**Platform:** Android (native)
**Versi dokumen:** 1.0
**Tanggal:** 15 Desember 2026

---

## 1. Ringkasan Produk

SaPlayer adalah aplikasi pemutar musik offline untuk Android yang fokus pada tiga hal: **mendukung banyak format audio**, **melacak seluruh file musik** (penyimpanan internal dan kartu memori/SD card) secara otomatis, dan **tampilan segar** dengan banyak pilihan tema gradasi warna cerah yang nyaman di mata. Notifikasi media dibuat kaya fitur dengan animasi, baik dalam mode kecil maupun diperbesar.

### 1.1 Tujuan
- Memutar musik lokal dengan kualitas tinggi dan stabil di latar belakang.
- Menemukan semua file musik di perangkat tanpa pengguna harus mencarinya manual.
- Memberi pengalaman visual yang menyenangkan dan dapat dipersonalisasi.
- Ringan, cepat, dan hemat baterai.

### 1.2 Non-Tujuan (v1.0)
- Streaming online / radio internet.
- Akun pengguna, sinkronisasi cloud, atau fitur sosial.
- Iklan atau pelacakan pengguna.

### 1.3 Target Pengguna
- Pengguna Android yang menyimpan koleksi musik lokal (MP3, FLAC, dll.), termasuk di kartu memori.
- Pengguna yang ingin pemutar yang ringan, bergaya, dan mengutamakan pemutaran lokal tanpa wajib internet.

---

## 2. Spesifikasi Teknis

| Item | Keputusan |
|---|---|
| Bahasa | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Min SDK | 26 (Android 8.0) |
| Target/Compile SDK | Versi stabil terbaru saat proyek dibuat |
| Arsitektur | MVVM + Clean Architecture ringan, Unidirectional Data Flow |
| Dependency Injection | Hilt |
| Audio engine | Media3 (ExoPlayer) + `MediaSessionService` |
| Database | Room (indeks library, playlist, statistik) |
| Penyimpanan preferensi | DataStore |
| Pemuat gambar | Coil |
| Asynchronous | Kotlin Coroutines + Flow |
| Background scan | WorkManager |
| Metadata | MediaStore + pembaca tag (mis. JAudioTagger / TagLib via wrapper) |
| Build | Gradle (Kotlin DSL), GitHub Actions |

### 2.1 Struktur Modul (disarankan)
Satu modul `app` dengan paket terpisah agar mudah dibangun di lingkungan terbatas:

```
com.saplayer.app
├── data        (room, mediastore, scanner, repository)
├── domain      (model, usecase)
├── player      (service, session, notifikasi, equalizer)
├── ui          (screens, components, theme, navigation)
├── widget      (App Widget)
└── di          (Hilt modules)
```

---

## 3. Fitur dan Kebutuhan Fungsional

Prioritas: **P0** wajib v1.0, **P1** sebaiknya ada v1.0, **P2** setelah rilis.

### 3.1 Dukungan Format Audio (P0)
Pemutaran melalui ExoPlayer, dengan format yang didukung:

- **Umum:** MP3, AAC/M4A, OGG (Vorbis), OPUS, WAV
- **Lossless:** FLAC, ALAC, AIFF
- **Lainnya (P2):** WMA (bila didukung perangkat), AMR, MIDI/MID, 3GP, MKA, WEBM audio, APE/WV (opsional, perlu ekstensi decoder)

Kebutuhan:
- FR-1.1: Aplikasi mengenali format dari ekstensi dan MIME type.
- FR-1.2: File yang tidak bisa diputar ditandai dan dilewati otomatis, dengan pesan jelas.
- FR-1.3: Mendukung sample rate tinggi (hingga 192 kHz) dan 24-bit selama didukung perangkat. **(Dipindah ke milestone M6b — Audio Hi-Res)**
- FR-1.4: Pengaturan format yang disertakan atau dikecualikan saat pemindaian.

### 3.2 Pelacakan File Musik (P0)
- FR-2.1: Memindai **penyimpanan internal dan eksternal (SD card/USB OTG)** menggunakan MediaStore sebagai sumber utama.
- FR-2.2: Pemindaian manual lewat **Storage Access Framework** (pilih folder) untuk folder yang tidak terindeks MediaStore, dengan izin persisten (`takePersistableUriPermission`).
- FR-2.3: Pemindaian otomatis saat aplikasi dibuka, dan terjadwal di latar belakang lewat WorkManager.
- FR-2.4: Mendeteksi file baru, dihapus, atau dipindahkan secara inkremental (tidak memindai ulang semuanya).
- FR-2.5: Mendeteksi pemasangan dan pencabutan kartu memori; lagu dari media yang dicabut ditandai tidak tersedia. **(Ditunda)**
- FR-2.6: Pengaturan **sertakan/kecualikan folder**, abaikan file lebih pendek dari N detik (default 30 detik), abaikan folder seperti rekaman suara atau nada dering.
- FR-2.7: Indikator progres pemindaian dan tombol **Pindai ulang**.
- FR-2.8: Penelusuran folder (tampilan pohon folder).

**Catatan izin:**
- Android 13+: `READ_MEDIA_AUDIO`.
- Android 8–12: `READ_EXTERNAL_STORAGE`.
- Hindari `MANAGE_EXTERNAL_STORAGE` bila tidak benar-benar perlu.
- Android 13+: `POST_NOTIFICATIONS`.

### 3.3 Library dan Navigasi (P0)
Tab utama:
- **Lagu** (urut: judul, artis, album, tanggal ditambahkan, durasi, jumlah putar)
- **Album**
- **Artis**
- **Genre**
- **Folder**
- **Playlist**

Kebutuhan:
- FR-3.1: Pencarian cepat (judul, artis, album, folder) dengan hasil instan.
- FR-3.2: Scroll cepat berindeks huruf (A–Z).
- FR-3.3: Filter dan urutan dapat disimpan.
- FR-3.4: Tampilan daftar atau grid untuk album/artis.
- FR-3.5: Sampul album diambil dari tag tertanam atau file gambar di folder (`cover.jpg`, `folder.jpg`), dengan cache.

### 3.4 Pemutaran (P0)
- FR-4.1: Putar, jeda, lanjut, sebelumnya, berikutnya, seek.
- FR-4.2: Mode ulang: tidak ada, satu lagu, semua.
- FR-4.3: Acak (shuffle).
- FR-4.4: Antrean (queue): tambah, putar berikutnya, ubah urutan lewat seret, hapus.
- FR-4.5: Melanjutkan pemutaran terakhir (lagu, posisi, antrean) setelah aplikasi ditutup.
- FR-4.6: **Gapless playback.**
- FR-4.7: **Crossfade** (0–12 detik, dapat diatur).
- FR-4.8: Kecepatan putar (0,5x–2x) dan pitch.
- FR-4.9: Audio focus: jeda saat ada panggilan, turunkan volume (ducking) saat notifikasi suara.
- FR-4.10: Jeda otomatis saat headset dicabut atau Bluetooth terputus; opsional lanjut otomatis saat tersambung.
- FR-4.11: Kontrol tombol headset/Bluetooth (media button).
- FR-4.12: **ReplayGain / normalisasi volume** (P1).
- FR-4.13: Penanda lagu favorit (hati).

### 3.5 Equalizer dan Efek Suara (P0)
- FR-5.1: Equalizer multi-band (mengikuti kemampuan perangkat, umumnya 5 band) dengan **preset** (Normal, Pop, Rock, Jazz, Klasik, Bass Booster, Vokal, dll.) dan preset kustom yang dapat disimpan.
- FR-5.2: **Bass boost** dan **Virtualizer** (surround), dengan slider kekuatan.
- FR-5.3: **Loudness enhancer** / preamp (P1).
- FR-5.4: Efek dapat diaktifkan atau dinonaktifkan global, dan pengaturan tersimpan.
- FR-5.5: Bila efek tidak didukung perangkat, kontrol terkait disembunyikan atau dinonaktifkan dengan keterangan.

### 3.6 Lirik (P0)
- FR-6.1: Membaca lirik tertanam di tag (USLT/SYLT) dan file **`.lrc`** sejajar dengan file lagu.
- FR-6.2: Lirik **sinkron** dengan sorotan baris aktif dan gulir otomatis; ketuk baris untuk lompat.
- FR-6.3: Lirik biasa (tanpa waktu) ditampilkan sebagai teks gulir.
- FR-6.4: Penyesuaian ukuran font lirik dan offset waktu.
- FR-6.5: Tambah atau impor lirik manual dari file `.lrc`/`.txt`.

### 3.7 Sleep Timer (P0)
- FR-7.1: Timer hitung mundur (preset 5/10/15/30/45/60 menit dan kustom).
- FR-7.2: Opsi **berhenti setelah lagu saat ini selesai** dan **setelah N lagu**.
- FR-7.3: Volume mengecil perlahan (fade-out) di akhir timer.
- FR-7.4: Sisa waktu terlihat di layar pemutar dan notifikasi.
- FR-7.5: Opsi goyang HP untuk menambah waktu (P2).

### 3.8 Tag Editor (P1)
- FR-8.1: Edit judul, artis, album, album artis, genre, tahun, nomor trek, dan lirik.
- FR-8.2: Ganti sampul album dari galeri.
- FR-8.3: Penyuntingan massal beberapa lagu (artis/album/genre).
- FR-8.4: Menulis ke file di internal maupun SD card (lewat SAF), dengan penanganan izin tulis dan pesan galat jelas.
- FR-8.5: Pembaruan indeks library setelah penyuntingan.
- FR-8.6: Format yang didukung penyuntingan: MP3 (ID3v2), FLAC, M4A, OGG; format lain bersifat baca saja.

### 3.9 Playlist (P0)
- FR-9.1: Buat, ubah nama, hapus playlist.
- FR-9.2: Tambah, hapus, urutkan ulang lagu.
- FR-9.3: Playlist otomatis: **Favorit, Terakhir ditambahkan, Paling sering diputar, Terakhir diputar**.
- FR-9.4: Impor dan ekspor playlist **M3U/M3U8** (P1).
- FR-9.5: Playlist cerdas berbasis aturan (P2).

### 3.10 Widget Layar Utama (P1)
- FR-10.1: Widget ukuran kecil (4x1): sampul, judul, kontrol dasar.
- FR-10.2: Widget sedang (4x2) dan besar (4x4): sampul besar, kontrol lengkap, progres.
- FR-10.3: Widget mengikuti tema aplikasi dan diperbarui real-time.
- FR-10.4: Ketuk widget membuka aplikasi.
- Diimplementasikan dengan Jetpack Glance.

### 3.11 Fitur Tambahan (P1/P2)
- Statistik pendengaran (lagu/artis teratas, total waktu putar) — P1
- Berbagi file lagu lewat share sheet — P1
- Atur sebagai nada dering — P1
- Hapus lagu dari perangkat (dengan konfirmasi dan izin sistem) — P1
- Mode pemutar mini di layar library — P0
- Visualizer audio (spektrum/gelombang) di layar pemutar — P2
- Dukungan Android Auto — P2
- Chromecast — di luar cakupan
- Pencadangan dan pemulihan pengaturan/playlist (ekspor ke file) — P2
- Pintasan aplikasi (App Shortcuts): lanjut putar, acak semua, favorit — P1

---

## 4. Notifikasi Media (P0)

Berbasis `MediaStyle` Media3 dengan `MediaSession`, ditampilkan sebagai notifikasi pemutaran di bilah notifikasi dan layar kunci.

### 4.1 Tampilan Kecil (collapsed)
- Sampul album, judul, artis.
- Hingga 3 tombol aksi: sebelumnya, putar/jeda, berikutnya.
- Warna latar notifikasi mengikuti **warna dominan sampul** (palet) dan tema yang aktif.

### 4.2 Tampilan Diperbesar (expanded)
- Sampul besar, judul, artis, album.
- **Bilah progres** yang bergerak dan dapat di-seek (bila didukung sistem).
- Hingga 5 tombol aksi: acak, sebelumnya, putar/jeda, berikutnya, ulang. Alternatifnya, favorit dan tutup, dengan pilihan tombol dapat diatur pengguna.
- Teks sisa waktu sleep timer bila aktif.

### 4.3 Animasi
Sistem Android membatasi animasi pada notifikasi standar. Pendekatan:

1. **Animasi yang dijamin tersedia (standar):**
   - Transisi ikon putar ↔ jeda.
   - Perubahan sampul dan teks saat berganti lagu.
   - Bilah progres bergerak.
2. **Animasi tambahan lewat `RemoteViews` kustom** (opsional, dapat diaktifkan di Pengaturan):
   - Equalizer bar bergerak kecil saat musik diputar (menggunakan `ViewFlipper` / bingkai gambar bergantian atau `AnimatedVectorDrawable` yang didukung `RemoteViews`).
   - Sampul berputar ala piringan hitam (dengan pembaruan bingkai berkala yang hemat baterai).
   - Transisi geser/pudar antar lagu (`ViewFlipper` dengan animasi in/out).
3. **Catatan:** animasi berbasis pembaruan bingkai berkala harus dibatasi frekuensinya, dinonaktifkan saat penghemat baterai aktif, dan dapat dimatikan di Pengaturan. Fallback ke notifikasi `MediaStyle` standar bila RemoteViews kustom tidak kompatibel.

### 4.4 Layar Kunci dan Perangkat Lain
- Kontrol dan sampul di layar kunci (sesuai pengaturan privasi).
- Integrasi Quick Settings media player dan perangkat Bluetooth (metadata AVRCP).

### 4.5 Kebutuhan
- FR-N1: Notifikasi bergaya layanan latar depan (`foregroundServiceType="mediaPlayback"`) dengan kanal notifikasi `playback`.
- FR-N2: Pengaturan: gaya notifikasi (Standar / Kaya animasi), warna dinamis, tombol aksi yang ditampilkan.
- FR-N3: Notifikasi dapat ditutup saat jeda, dan layanan berhenti dengan benar.
- FR-N4: Tanpa kebocoran baterai: pembaruan UI notifikasi hanya saat ada perubahan atau interval yang wajar.

---

## 5. Desain dan Tema

### 5.1 Prinsip Visual
- Gradasi warna **cerah namun lembut**, kontras teks memenuhi WCAG AA (rasio minimal 4,5:1).
- Sudut membulat, kartu halus, bayangan tipis, ruang kosong lega.
- Animasi halus (durasi 200–400 ms), tidak mengganggu performa.
- Mendukung mode **terang**, **gelap**, dan **AMOLED hitam murni**; dan mengikuti sistem.

### 5.2 Pilihan Tema Awal (minimal 8)

| # | Nama Tema | Gradasi (mulai → akhir) | Nuansa |
|---|---|---|---|
| 1 | **Sunrise Peach** | `#FF9A8B` → `#FFD3A5` | Hangat, ceria |
| 2 | **Ocean Breeze** | `#4FACFE` → `#00F2FE` | Segar, tenang |
| 3 | **Mint Fresh** | `#43E97B` → `#38F9D7` | Alami, ringan |
| 4 | **Lavender Dream** | `#A18CD1` → `#FBC2EB` | Lembut, elegan |
| 5 | **Sunset Glow** | `#F6D365` → `#FDA085` | Hangat, nyaman |
| 6 | **Berry Pop** | `#F093FB` → `#F5576C` | Berani, enerjik |
| 7 | **Sky Candy** | `#84FAB0` → `#8FD3F4` | Cerah, bersih |
| 8 | **Aurora Night** | `#667EEA` → `#764BA2` | Gelap berkelas |
| 9 | **Dynamic Cover** | Diambil dari warna dominan sampul album (Palette API / Material You) | Menyesuaikan lagu |
| 10 | **Material You** | Warna wallpaper sistem (Android 12+) | Personal |

Nilai warna di atas adalah titik awal; dapat disesuaikan saat implementasi agar lolos pengecekan kontras.

### 5.3 Komponen Tema
- Gradasi dipakai di: latar layar pemutar, tombol utama, bilah progres, header, dan widget.
- Pengguna dapat memilih tema, mode terang/gelap, dan **intensitas gradasi** (halus/penuh).
- Pratinjau tema langsung sebelum diterapkan.
- Pemilihan tema tersimpan dan diterapkan seketika tanpa memulai ulang aplikasi.

### 5.4 Layar Utama

| Layar | Isi |
|---|---|
| **Beranda / Library** | Tab Lagu, Album, Artis, Genre, Folder, Playlist; mini player di bawah |
| **Pemutar (Now Playing)** | Sampul besar, judul/artis, progres, kontrol, antrean, lirik, favorit, sleep timer, EQ, menu lainnya |
| **Antrean** | Daftar antrean dengan seret untuk atur ulang |
| **Pencarian** | Pencarian lintas kategori |
| **Detail Album/Artis/Playlist** | Daftar lagu, tombol putar semua / acak |
| **Equalizer** | Slider band, preset, bass boost, virtualizer |
| **Lirik** | Tampilan penuh lirik sinkron |
| **Tag Editor** | Formulir edit metadata |
| **Pengaturan** | Tema, pemindaian, pemutaran, notifikasi, tampilan, tentang |
| **Onboarding** | Pengantar singkat + permintaan izin |

---

## 6. Pengaturan Aplikasi

- **Tampilan:** tema, mode gelap/AMOLED, intensitas gradasi, tata letak daftar, ukuran sampul.
- **Library:** folder disertakan/dikecualikan, durasi minimum, pindai ulang, format yang dipindai.
- **Pemutaran:** gapless, crossfade, ReplayGain, lanjut otomatis, perilaku headset, kecepatan default.
- **Audio:** equalizer, bass boost, virtualizer.
- **Notifikasi:** gaya (Standar / Kaya animasi), warna dinamis, tombol yang ditampilkan, tampilkan di layar kunci.
- **Lirik:** ukuran font, offset, sumber lirik.
- **Cadangan:** ekspor dan impor pengaturan dan playlist.
- **Tentang:** versi, lisensi sumber terbuka, kebijakan privasi.

---

## 7. Kebutuhan Non-Fungsional

| Aspek | Target |
|---|---|
| Waktu buka aplikasi (cold start) | ≤ 2 detik pada perangkat menengah |
| Pemindaian | 5.000 lagu ≤ 60 detik pada pemindaian awal; berikutnya inkremental |
| Penggunaan memori | Stabil dengan library hingga 50.000 lagu (gunakan Paging) |
| Baterai | Tanpa wake lock berlebih, animasi notifikasi dibatasi |
| Stabilitas | Tingkat bebas crash ≥ 99,5% |
| Aksesibilitas | Label konten TalkBack, target sentuh ≥ 48 dp, dukungan ukuran font besar |
| Lokalisasi | Bahasa Indonesia dan Inggris sejak awal (resource string) |
| Privasi | Tanpa pelacakan, tanpa iklan; data lokal tetap di perangkat. Lirik online opsional (default mati) hanya mengirim judul, artis, album, dan durasi ke LRCLIB. |
| Keamanan | Izin seminimal mungkin; akses jaringan hanya untuk lirik online opsional mulai M5b (`INTERNET` + `ACCESS_NETWORK_STATE`, default mati) |
| Ukuran APK | Sasaran ≤ 25 MB (dengan R8/shrink) |

---

## 8. Izin Android

| Izin | Keperluan |
|---|---|
| `READ_MEDIA_AUDIO` (API 33+) | Membaca file audio |
| `READ_EXTERNAL_STORAGE` (maks API 32) | Membaca file audio di versi lama |
| `POST_NOTIFICATIONS` (API 33+) | Menampilkan notifikasi pemutaran |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Layanan pemutaran latar belakang |
| `WAKE_LOCK` | Menjaga pemutaran saat layar mati (dikelola Media3) |
| `MODIFY_AUDIO_SETTINGS` | Efek audio |
| `BLUETOOTH_CONNECT` (API 31+) | Mendeteksi perangkat Bluetooth (opsional) |
| `WRITE_SETTINGS` | Hanya bila fitur nada dering diaktifkan |
| `INTERNET` | Lirik online opsional (khusus M5b; default mati) |
| `ACCESS_NETWORK_STATE` | Deteksi koneksi dan opsi "hanya Wi-Fi" untuk lirik online (khusus M5b) |

Catatan: izin `INTERNET` dan `ACCESS_NETWORK_STATE` tidak ditambahkan sebelum milestone M5b.

---

## 9. Alur Pengembangan dan Build (GitHub Actions)

Karena pengembangan dilakukan lewat HP (Acode + Alpine Linux + opencode) dan build hanya lewat GitHub Actions, proyek harus dirancang **ramah-build-jarak-jauh**.

### 9.1 Prinsip
- Seluruh build **tidak bergantung** pada Android Studio atau emulator lokal.
- Gunakan **Gradle Wrapper** (`gradlew`) yang di-commit ke repositori.
- Gunakan **version catalog** (`libs.versions.toml`) agar versi dependensi terpusat.
- Perubahan kecil dan sering di-commit agar galat build mudah dilacak.
- Log galat dari Actions menjadi umpan balik utama; format pesan galat harus mudah disalin ke agent opencode.

### 9.2 Workflow yang Disarankan

**a) `build-debug.yml`** — dipicu setiap `push` dan `pull_request`
1. Checkout kode
2. Setup JDK 17 (Temurin)
3. Setup Gradle (dengan cache)
4. `./gradlew assembleDebug`
5. Unggah APK debug sebagai artifact (`SaPlayer-debug.apk`)

**b) `lint-test.yml`** — dipicu `push`
1. `./gradlew lintDebug testDebugUnitTest`
2. Unggah laporan lint dan tes sebagai artifact

**c) `build-release.yml`** — dipicu tag `v*` atau manual (`workflow_dispatch`)
1. Dekode keystore dari GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`)
2. `./gradlew assembleRelease bundleRelease`
3. Tanda tangan (signing) APK/AAB
4. Unggah artifact dan opsional buat GitHub Release

### 9.3 Contoh Kerangka Workflow Debug

```yaml
name: Build Debug
on:
  push:
    branches: [ main ]
  pull_request:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: 17
      - uses: gradle/actions/setup-gradle@v4
      - run: chmod +x gradlew
      - run: ./gradlew assembleDebug --stacktrace
      - uses: actions/upload-artifact@v4
        with:
          name: SaPlayer-debug
          path: app/build/outputs/apk/debug/*.apk
```

### 9.4 Alur Kerja Harian
1. Edit kode lewat Acode / opencode di terminal.
2. `git commit` dan `git push` ke cabang kerja.
3. GitHub Actions membangun dan mengunggah APK debug.
4. Unduh APK dari tab Actions di HP, instal, dan uji.
5. Bila build gagal, salin log galat ke opencode untuk perbaikan.

### 9.5 Pertimbangan Khusus
- **ATURAN KERAS: dilarang build, kompilasi, atau menjalankan Gradle di lingkungan lokal (Alpine/HP).** Jangan install JDK, Android SDK, Gradle, atau emulator secara lokal. Satu-satunya cara build dan debug adalah GitHub Actions. Agent hanya boleh: edit file, `git commit`, `git push`, lalu berhenti dan menunggu log dari pengguna.
- Pengecekan versi dependensi lewat `curl` ke repositori Maven boleh, secukupnya saja, atau lebih baik pakai versi yang sudah pasti ada.
- Gunakan `--stacktrace` dan `--warning-mode all` di CI agar diagnosis mudah.
- Tambahkan **tes unit** untuk logika inti (scanner, parser lirik, penyortiran) karena uji di perangkat lambat dilakukan lewat siklus build.
- Sediakan **build variant** `debug` dengan applicationId suffix `.debug` agar dapat terpasang berdampingan dengan rilis.
- Atur R8/ProGuard dengan aturan untuk Hilt, Room, dan Media3 sejak awal agar build rilis tidak rusak.

---

## 10. Rencana Rilis (Milestone)

| Milestone | Isi | Hasil |
|---|---|---|
| **M0 — Fondasi** | Proyek Gradle, Hilt, Compose, tema dasar, workflow GitHub Actions debug | APK kosong terbangun di Actions |
| **M1 — Pemutar inti** | Service Media3, MediaSession, notifikasi standar, kontrol dasar, antrean | Dapat memutar satu lagu di latar belakang |
| **M2 — Library** | Pemindai MediaStore + SAF, Room, tab Lagu/Album/Artis/Folder, pencarian | Semua lagu internal dan SD card muncul |
| **M3 — UI dan tema** | Layar pemutar, mini player, 8+ tema, mode gelap/AMOLED | Tampilan utama lengkap |
| **M4 — Fitur audio** | Equalizer, bass boost, virtualizer, gapless, crossfade, sleep timer | Pengalaman audio lengkap |
| **M5 — Lirik, playlist, favorit** | Lirik sinkron, playlist, playlist otomatis, M3U | Fitur personalisasi |
| **M5b — Lirik online (opsional)** | Lirik online dari LRCLIB (default mati), opsi hanya Wi-Fi, cache Room termasuk hasil kosong, izin `INTERNET` + `ACCESS_NETWORK_STATE` | Lirik online opsional dapat dipakai offline setelah di-cache |
| **M6 — Notifikasi kaya dan widget** | Notifikasi berekspansi dan beranimasi, widget 3 ukuran | Fitur khas SaPlayer |
| **M6b — Audio Hi-Res** | Dukungan output high-res 192 kHz/24-bit (FR-1.3) | Audio resolusi tinggi selama didukung perangkat |
| **M7 — Tag editor dan pelengkap** | Tag editor, statistik, nada dering, berbagi, pintasan | Fitur P1 selesai |
| **M8 — Penyelesaian** | Optimasi, aksesibilitas, lokalisasi, uji perangkat, rilis | Rilis v1.0 |

---

## 11. Metrik Keberhasilan

- Tingkat bebas crash ≥ 99,5%.
- Waktu pemindaian dan cold start sesuai target bagian 7.
- Seluruh format utama (MP3, FLAC, AAC/M4A, OGG, OPUS, WAV) terputar tanpa galat pada perangkat uji.
- Lagu di SD card terdeteksi pada ≥ 95% kasus uji.
- Pengguna dapat berganti tema kurang dari 3 ketukan dari layar mana pun.

---

## 12. Risiko dan Mitigasi

| Risiko | Dampak | Mitigasi |
|---|---|---|
| Pembatasan akses SD card (Scoped Storage) | Lagu tidak terlacak / tag tak bisa ditulis | MediaStore + SAF dengan izin persisten; pesan panduan jelas |
| Animasi notifikasi dibatasi sistem | Tampilan tidak sesuai harapan | Gaya standar sebagai dasar, RemoteViews kustom sebagai opsi dengan fallback |
| Efek audio berbeda tiap perangkat | EQ/virtualizer tidak tersedia | Deteksi kemampuan dan sembunyikan kontrol tak didukung |
| Pembatasan baterai pabrikan (OEM) | Pemutaran dihentikan sistem | Panduan pengecualian optimasi baterai, layanan latar depan yang benar |
| Format langka (APE/WV) tak didukung ExoPlayer | Lagu tidak terputar | Tandai tidak didukung; pertimbangkan ekstensi decoder pada P2 |
| Siklus uji lambat (hanya via GitHub Actions) | Pengembangan melambat | Commit kecil, tes unit, log CI jelas, build variant debug |
| Hak cipta sampul/lirik | Masalah hukum | Lirik lokal dari file pengguna diprioritaskan; lirik online opsional (default mati) hanya dari LRCLIB dan di-cache di Room; sampul tidak diunduh dari internet |

---

## 13. Di Luar Cakupan v1.0

- Streaming online, podcast, atau radio internet
- Akun, sinkronisasi cloud, dan fitur sosial
- Pengunduhan sampul dari internet
- Dukungan iOS/desktop
- Chromecast / Wear OS

---

## 14. Pertanyaan Terbuka

1. Apakah SaPlayer akan dirilis di Google Play atau dibagikan sebagai APK langsung?
2. Apakah ingin ikon dan identitas visual (logo) dibuat dalam fase berikutnya?
3. Apakah dukungan Android Auto dan visualizer ingin dipercepat ke v1.0?
4. Apakah diperlukan bahasa lain selain Indonesia dan Inggris?

---

## 15. Lampiran — Prompt Awal untuk opencode (Ringkas)

> PENTING: lingkungan ini tidak bisa build. JANGAN menjalankan `./gradlew`, JANGAN install JDK/Android SDK/Gradle, dan JANGAN mencoba build atau menjalankan tes secara lokal. Build hanya terjadi di GitHub Actions. Tugasmu hanya menulis kode, `git commit`, `git push`, lalu berhenti dan menunggu log error dari pengguna. Baca juga AGENTS.md.
>
> Buat proyek Android bernama SaPlayer, package `com.saplayer.app`, Kotlin + Jetpack Compose + Material 3, minSdk 26, Hilt, Room, DataStore, Media3. Gunakan Gradle Kotlin DSL dengan version catalog. Siapkan GitHub Actions `build-debug.yml` yang menjalankan `./gradlew assembleDebug` dan mengunggah APK debug sebagai artifact. Karena tidak bisa membangun `gradlew` secara lokal, buat file wrapper (`gradlew`, `gradle/wrapper/gradle-wrapper.properties`) secara manual, atau biarkan workflow membuatnya dengan `gradle/actions/setup-gradle` dan `gradle wrapper`. Mulai dari milestone M0 di PRD-SaPlayer.md, lalu lanjut berurutan satu milestone per sesi. Commit kecil per fitur.
