# MuseHub

Aplikasi Android native (Kotlin + Gradle) untuk satu HP:

1. **Tab Multi-Akun Muse (terisolasi)** — tab Rumi, Boone, Muse (tambah/ubah/hapus),
   login langsung di https://muse.ai/ lewat WebView resmi dengan profil
   terisolasi AndroidX `MULTI_PROFILE`. Back/Forward/Reload, upload file
   (video/gambar/dokumen), download ke folder Download HP.
2. **Tab Grup ala WA** — daftar grup, buat grup nama + foto (emoji/galeri),
   tambah/keluarkan anggota, Anda admin, pesan gelembung, balas kutip,
   reaksi, centang terkirim/dibaca, lampiran gambar dan pesan suara
   terkirim ke Markas (maks ±400KB), dokumen dicatat namanya karena server
   Markas hanya menerima gambar/suara. Default **Grup Markas tanpa API key**: topik dikirim ke room
   Markas Lelampah, Rumi, Boone, Muse saling balas otomatis berurutan
   (Rumi → Boone → Muse review final) di sana
   dan balasannya tampil di aplikasi. PIN Markas diisi sekali oleh pengguna,
   tidak disimpan; hanya token sesi yang disimpan terenkripsi. API resmi
   pilihan pengguna (OpenAI-compatible atau Gemini REST) tetap tersedia
   sebagai pilihan opsional, dengan
   tampilan chat latar hitam ala WA dark, teks terang: gelembung biru/abu, reaksi emoji
   (ketuk gelembung), balas kutip, indikator "sedang mengetik", dan centang
   terkirim/dibaca. Pola grup aman dari repo multi-agent sebelumnya — review
   berurutan, relay berbatas giliran, commander membagi tugas dengan pemilik
   dan urutan jelas, panel status agen — tanpa cookie, tanpa proxy, dan
   tanpa akun tambahan. Mode Estafet relay, Review berurutan, Broadcast, dan
   Commander; anggota grup bisa ditambah, diubah nama/perannya, dan dihapus
   (default 3: Rumi, Boone, Muse; anggota tambahan persona lokal Grup API,
   room Markas tetap 3 agen itu); pilih agen aktif per grup, simpan/muat preset grup lokal,
   batas giliran terhitung per run; batas 1–3 putaran; tombol Stop; salin hasil final lalu pindah
   ke tab akun Muse.
3. **Riwayat & Backup Lokal** — SQLite lokal untuk akun, system prompt, dan
   riwayat. Ekspor/impor JSON tanpa cookie dan tanpa API key. Latar hitam ala WA dark, teks terang nyaman.

## Keamanan

- Tanpa reverse-engineering protokol Meta, tanpa proxy/rotasi IP,
  tanpa modul closed-source, tanpa mengambil/mengirim cookie ke luar.
- `android:allowBackup="false"`, minSdk 24, compileSdk 34, JDK 17.
- API key opsional, diisi sendiri oleh pengguna dan disimpan terenkripsi di
  perangkat (EncryptedSharedPreferences). Tidak ada key yang di-hardcode.
- PIN Markas tidak di-hardcode dan tidak disimpan; hanya token sesi Markas
  yang disimpan terenkripsi di perangkat.
- Bila WebView HP belum mendukung `MULTI_PROFILE`, aplikasi menampilkan
  peringatan bahwa sesi antar akun bisa tercampur.

## Build

GitHub Actions `.github/workflows/build-apk.yml` membangun APK release
**bertanda tangan tetap** dan mengunggahnya sebagai artifact **`musehub-apk`**
pada setiap push ke `main` atau lewat *Run workflow* manual.

Sejak v1.7 semua build memakai keystore yang sama, disimpan sebagai GitHub
Actions Secrets (`MUSEHUB_KEYSTORE_B64`, `MUSEHUB_KEYSTORE_PASSWORD`,
`MUSEHUB_KEY_ALIAS`, `MUSEHUB_KEY_PASSWORD`) — keystore dan kata sandi tidak
masuk repo. Dulu tiap build CI memakai kunci debug acak sehingga update
bentrok ("paket ini bentrok dengan paket yang sudah ada"). Karena tanda
tangannya berubah, v1.7 memakai paket baru `id.lelampah.musehub2` (label
"MuseHub 1.7") yang terpasang **berdampingan** dengan versi lama — tidak perlu
uninstall, data dan login aplikasi lama tetap utuh. Di aplikasi baru, login
tab Muse dan isi PIN Markas sekali; sesudah itu token sesi Markas tersimpan
terenkripsi dan masuk otomatis. Update berikutnya memakai paket dan
keystore yang sama sehingga bisa langsung menimpa.

Lokal: JDK 17 + Gradle 8.7 + Android SDK 34, set env `MUSEHUB_KEYSTORE_PATH`,
`MUSEHUB_KEYSTORE_PASSWORD`, `MUSEHUB_KEY_ALIAS`, `MUSEHUB_KEY_PASSWORD`,
lalu `gradle assembleRelease`.

## Duplikat fitur grup repo multi-agent — versi aman

Pengalaman fitur grup `ldjx7/multi-agent-account-manager` ditiru semaksimal
yang aman, mekanismenya diganti:

| Fitur repo asal | Di MuseHub (aman) |
|---|---|
| Grup multi-AI | Grup Rumi/Boone/Muse, pilih agen aktif, preset grup tersimpan lokal |
| Broadcast ke semua akun | Mode Broadcast: satu topik ke semua agen aktif via API resmi |
| Relay antaragen | Mode Estafet relay, tiap agen membaca + mengutip balasan sebelumnya |
| Review berurutan | Mode Review: penyusun → reviewer kritik → revisi berbatas putaran |
| Commander membagi tugas | Mode Commander: bagi tugas pemilik/urutan → relay → review final |
| Panel status akun | Panel status agen: siap/menunggu/mengetik/selesai + rencana commander |
| Batas giliran | Batas putaran 1–3 + batas total panggilan API terhitung per run |
| Reaksi, kutip, typing, centang | Gelembung iMessage: reaksi emoji, balas kutip, typing, ✓/✓✓ |

Yang **tidak** ditiru: impor/sinkronisasi cookie, proxy per akun/rotasi IP,
protokol tidak resmi/reverse-engineering, modul Pro tertutup, kendali
komputer/MCP, dan akun tambahan. Sesi Muse tetap login langsung di
WebView resmi `muse.ai` dengan profil terisolasi; grup berjalan lewat
API resmi pilihan pengguna dengan key terenkripsi lokal.
