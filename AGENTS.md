# Aturan Proyek SaPlayer (package com.saplayer.app)

## ATURAN KERAS — LINGKUNGAN TIDAK BISA BUILD
Lingkungan kerja ini adalah terminal Alpine Linux di HP. Build dan debug HANYA bisa lewat GitHub Actions.

DILARANG:
- Menjalankan `./gradlew`, `gradle`, `kotlinc`, `javac`, atau perintah build/tes apa pun secara lokal.
- Meng-install JDK, Android SDK, Gradle, emulator, atau alat build lain.
- Mengunduh file besar (SDK, distribusi Gradle, dependensi) ke perangkat.

BOLEH:
- Membaca dan mengedit file, membuat file baru.
- `git add`, `git commit`, `git push`.
- Pengecekan singkat versi dependensi lewat `curl` ke repositori Maven (satu kali per dependensi, jangan berlebihan).

## Alur Kerja
1. Tulis atau ubah kode sesuai tugas.
2. Periksa sintaks dan impor dengan membaca ulang kode secara teliti (tanpa menjalankan build).
3. `git commit` dengan pesan jelas, lalu `git push`.
4. BERHENTI. Tunggu pengguna menempelkan log dari GitHub Actions.
5. Perbaiki error dari log tersebut, ulangi dari langkah 3.

## Konvensi Proyek
- Rujukan utama: `PRD-SaPlayer.md`. Kerjakan SATU milestone per sesi, mulai dari M0.
- Kotlin + Jetpack Compose + Material 3, minSdk 26, Hilt, Room, DataStore, Media3.
- Gradle Kotlin DSL dengan version catalog (`gradle/libs.versions.toml`).
- Pakai versi dependensi yang sudah pasti ada; jangan mengira-ngira nama artefak.
- Commit kecil dan sering; satu perubahan logis per commit.
- Setiap perubahan harus bisa dibangun di GitHub Actions tanpa langkah manual lokal.
- Izin `INTERNET` dan `ACCESS_NETWORK_STATE` hanya ditambahkan pada milestone M5b (lirik online opsional). Jangan tambahkan izin jaringan apa pun sebelum M5b.
- Jangan menyentuh file di luar folder proyek.

## Rencana lirik online (M5b)
- Lirik online bersifat opsional dan mati secara default; pemutaran lokal tetap berfungsi penuh tanpa internet.
- Sumber utama: LRCLIB (gratis, tanpa API key); kirim User-Agent yang jelas.
- Hasil pencarian disimpan di Room sehingga pemutaran berikutnya dapat menampilkan lirik secara offline.
- Data yang dikirim hanya judul, artis, album, dan durasi.
- Sediakan opsi "hanya Wi-Fi".
- Hasil kosong juga di-cache agar tidak mencari berulang.
