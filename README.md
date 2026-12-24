# MuseHub

Aplikasi Android native (Kotlin + Gradle) untuk satu HP:

1. **Tab Multi-Akun Muse (terisolasi)** — tab Rumi, Boone, Muse (tambah/ubah/hapus),
   login langsung di https://muse.ai/ lewat WebView resmi dengan profil
   terisolasi AndroidX `MULTI_PROFILE`. Back/Forward/Reload, upload file
   (video/gambar/dokumen), download ke folder Download HP.
2. **Tab Grup Otomatis** — Rumi, Boone, dan Muse saling balas otomatis lewat
   API resmi pilihan pengguna (OpenAI-compatible atau Gemini REST), dengan
   tampilan chat terang ala Apple iMessage: gelembung biru/abu, reaksi emoji
   (ketuk gelembung), balas kutip, indikator "sedang mengetik", dan centang
   terkirim/dibaca. Pola grup aman dari repo multi-agent sebelumnya — review
   berurutan, relay berbatas giliran, commander membagi tugas dengan pemilik
   dan urutan jelas, panel status agen — tanpa cookie, tanpa proxy, dan
   tanpa akun tambahan. Mode Estafet relay, Review berurutan, Paralel, dan
   Commander; batas 1–3 putaran; tombol Stop; salin hasil final lalu pindah
   ke tab akun Muse.
3. **Riwayat & Backup Lokal** — SQLite lokal untuk akun, system prompt, dan
   riwayat. Ekspor/impor JSON tanpa cookie dan tanpa API key. Tampilan terang ala Apple iMessage.

## Keamanan

- Tanpa reverse-engineering protokol Meta, tanpa proxy/rotasi IP,
  tanpa modul closed-source, tanpa mengambil/mengirim cookie ke luar.
- `android:allowBackup="false"`, minSdk 24, compileSdk 34, JDK 17.
- API key diisi sendiri oleh pengguna dan disimpan terenkripsi di perangkat
  (EncryptedSharedPreferences). Tidak ada key yang di-hardcode.
- Bila WebView HP belum mendukung `MULTI_PROFILE`, aplikasi menampilkan
  peringatan bahwa sesi antar akun bisa tercampur.

## Build

GitHub Actions `.github/workflows/build-apk.yml` membangun APK debug dan
mengunggahnya sebagai artifact **`musehub-debug-apk`** pada setiap push ke
`main` atau lewat *Run workflow* manual.

Lokal: JDK 17 + Gradle 8.7 + Android SDK 34, lalu `gradle assembleDebug`.
