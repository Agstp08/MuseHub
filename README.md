# MuseHub

Aplikasi Android native (Kotlin + Gradle) untuk koordinasi multi-akun Muse dan grup otomatis Rumi–Boone–Muse di 1 HP. Tema gelap, ringan.

## Keamanan
- Tanpa reverse-engineering protokol Meta, tanpa proxy pool/rotasi IP, tanpa modul closed-source, tanpa mengambil/mengirim cookie ke luar.
- Tab web Muse login langsung di https://muse.ai/ via WebView resmi AndroidX ProfileStore (MULTI_PROFILE), sesi terisolasi per akun.
- `android:allowBackup="false"`, minSdk 24, compileSdk 34, JDK 17.
- API key Grup Otomatis diisi sendiri oleh pengguna, disimpan lokal terenkripsi (EncryptedSharedPreferences), tidak di-hardcode dan tidak ikut ekspor.

## Fitur
1. **Tab Multi-Akun Muse** — tab bar Rumi/Boone/Muse + tambah/ubah/hapus akun, Back/Forward/Reload, peringatan bila WebView belum mendukung MULTI_PROFILE, upload file (onShowFileChooser), download ke Download HP (DownloadManager).
2. **Tab Grup Otomatis** — API kompatibel OpenAI / Gemini REST (endpoint, model, API key sendiri), 3 persona yang bisa diedit, mode Estafet / Review Flow / Paralel, batas 1–3 putaran, tombol Stop, indikator mengetik, tombol 1-ketuk "Kirim Hasil ke Tab Muse" (salin ke clipboard + pindah tab).
3. **Riwayat & Backup Lokal** — Room/SQLite lokal, ekspor/impor JSON (akun, prompt, riwayat — tanpa cookie dan tanpa API key).

## Build APK
Push ke `main` atau jalankan manual workflow **Build MuseHub APK** (`.github/workflows/build-apk.yml`). Hasilnya artifact **`musehub-debug-apk`** berisi `app-debug.apk` di tab Actions → run → Artifacts.
