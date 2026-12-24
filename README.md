# Diehao · MuseHub

Aplikasi Android native (Kotlin + Gradle). Tampilan utama **Diehao sama persis**
(Bahasa Indonesia, gaya Apple Liquid Glass, pengaman tugas aktif), digabung
**Grup Chat Otomatis MuseHub** (Rumi–Boone–Muse saling balas via API resmi)
dan tab multi-akun Muse terisolasi, dalam 1 HP. Tema gelap, ringan.

## Agen (6 slot)
lelampah, Boone, Rumi, Sam, plus **2 slot agen baru aman: Agen 6 dan Agen 7**
(siap tersambung ke Markas begitu didaftarkan di backend Markas; tanpa API
key, cookie, proxy, data diri, atau rekening). Tambah agen lain tetap bisa
dari Diehao: Saya → Agen API / CLI.

## Keamanan
- Tanpa reverse-engineering protokol Meta, tanpa proxy pool/rotasi IP, tanpa modul closed-source, tanpa mengambil/mengirim cookie ke luar.
- Tab Diehao: isi dibundel lokal (`assets/www`), dilayani dari origin lokal `https://diehao.local/`; WebView hanya membuka berkas lokal, tautan luar & unduhan diblokir pengaman. Jaringan Diehao hanya lewat jembatan native `MarkasBridge`: HTTPS ke `markas.lelampah.my.id` dengan allowlist `/api/login`, `/api/dm`, `/api/message`. PIN Markas diisi sendiri, tidak disimpan.
- Tab web Muse login langsung di https://muse.ai/ via WebView resmi AndroidX ProfileStore (MULTI_PROFILE), sesi terisolasi per akun.
- `android:allowBackup="false"`, minSdk 24, compileSdk 34, JDK 17.
- API key Grup Chat diisi sendiri oleh pengguna, disimpan lokal terenkripsi (EncryptedSharedPreferences), tidak di-hardcode dan tidak ikut ekspor.

## Fitur
1. **Tab Diehao** — tampilan asli Diehao Bahasa Indonesia Liquid Glass: Pesan/Kontak/Saya, pindah agen cepat (lelampah/Boone/Rumi/Sam/Agen 6/Agen 7), kirim tugas ke agen lewat backend Markas, pengaman tugas (data diri/rekening/cookie/proxy/kontrol komputer ditolak).
2. **Tab Akun Muse** — tab bar 6 agen + tambah/ubah/hapus akun, Back/Forward/Reload, peringatan bila WebView belum mendukung MULTI_PROFILE, upload file (onShowFileChooser), download ke Download HP (DownloadManager).
3. **Tab Grup Chat (Grup Otomatis)** — API kompatibel OpenAI / Gemini REST (endpoint, model, API key sendiri), 3 persona Rumi/Boone/Muse yang bisa diedit, mode Estafet / Review Flow / Paralel, batas 1–3 putaran, tombol Stop, indikator mengetik, tombol 1-ketuk "Kirim Hasil ke Tab Muse" (salin ke clipboard + pindah tab).
4. **Riwayat & Backup Lokal** — Room/SQLite lokal, ekspor/impor JSON (akun, prompt, riwayat — tanpa cookie dan tanpa API key).

## Build APK
Push ke `main` atau jalankan manual workflow **Build MuseHub APK** (`.github/workflows/build-apk.yml`). Hasilnya artifact **`musehub-debug-apk`** berisi `app-debug.apk` di tab Actions → run → Artifacts.
