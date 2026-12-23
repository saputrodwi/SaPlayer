# P0 Gaps — Audit PRD

Daftar item P0 yang belum selesai, diurutkan dari perubahan terkecil. FR-4.8 diletakkan paling atas sebagai titik mulai Batch 1.

Keputusan cakupan:
- **Item 5 (FR-1.3, audio hi-res 192 kHz/24-bit)** dipindah ke milestone **M6b — Audio Hi-Res**.
- **Item 16 (§3.1 format WMA/MIDI/APE/WV)** diturunkan menjadi **P2**.
- **Item 3 (FR-2.5, deteksi mount/unmount kartu memori)** **ditunda**.

## Checklist

- [x] 1. **FR-4.8** — kecepatan putar 0,5x–2x, pitch, dan preferensi kecepatan default belum ada. **(selesai)**
- [x] 2. **§8 / FR-5.1–5.2** — izin `MODIFY_AUDIO_SETTINGS` untuk efek audio belum dideklarasikan di manifest. **(selesai)**
- [ ] 3. **FR-2.5** — deteksi pemasangan/pencabutan kartu memori (receiver mount/unmount) belum ada; lagu hilang baru ditandai saat scan berikutnya. **(ditunda)**
- [x] 4. **FR-1.2** — file gagal diputar belum ditandai dan belum dilewati otomatis; saat ini hanya menampilkan snackbar galat. **(selesai)**
- [ ] 5. **FR-1.3** — belum ada konfigurasi audio sink untuk output high-res 192 kHz/24-bit (float output); perlu konfigurasi dan verifikasi perangkat. **(dipindah ke M6b — Audio Hi-Res)**
- [ ] 6. **FR-1.4** — pengaturan format audio yang disertakan/dikecualikan saat pemindaian belum ada.
- [x] 7. **FR-3.2** — scroll cepat berindeks huruf A–Z belum ada. **(selesai)**
- [x] 8. **FR-3.3** — filter dan urutan yang dapat disimpan belum ada; tab Lagu juga belum punya 6 pilihan urutan (judul, artis, album, tanggal ditambahkan, durasi, jumlah putar). **(selesai)**
- [x] 9. **FR-3.4** — tampilan daftar/grid untuk Album dan Artis (serta pengaturan ukuran sampul) belum ada. **(selesai)**
- [x] 10. **§3.3 tab utama** — tab **Genre** belum ada; model `Song`/Room dan scanner belum menyimpan metadata genre. **(selesai)**
- [ ] 11. **FR-2.6** — pengaturan folder disertakan/dikecualikan dan durasi minimum yang dapat diubah belum ada (baru aturan hardcoded 30 detik + daftar folder diabaikan).
- [x] 12. **FR-4.4** — tambah ke antrean, putar berikutnya, dan ubah urutan dengan seret belum ada (baru hapus item dan mengganti antrean). **(selesai)**
- [x] 13. **FR-4.10** — opsi lanjut otomatis saat headset/Bluetooth tersambung kembali belum ada; jeda saat putus sudah ditangani `setHandleAudioBecomingNoisy(true)`. **(selesai)**
- [ ] 14. **FR-4.5** — pemulihan sesi terakhir (lagu, posisi, antrean) setelah aplikasi ditutup belum ada.
- [x] 15. **FR-3.5** — sampul album dari tag tertanam / `cover.jpg` / `folder.jpg` dengan cache belum ada di library/Now Playing; loader sampul saat ini hanya dipakai notifikasi dan widget. **(selesai)**
- [ ] 16. **§3.1 format lainnya** — decoder ekstensi untuk WMA, MIDI, APE/WV belum ada; kode baru mengenali ekstensi/MIME-nya (WMA kondisional perangkat, APE/WV opsional). **[BESAR — diturunkan menjadi P2]**
