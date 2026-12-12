# Muse Hub Android — HASIL Tahap Bangun

Tanggal: 6 Desember 2026. Status: **APK debug BERHASIL dibangun + terverifikasi
di VM ini.** Vonis lapangan (instal + login 8 akun di HP Owner) = milik Owner;
belum ada perangkat untuk uji di sini, jadi tidak ada klaim fitur jalan di
perangkat beneran.

## Artefak

- APK: `app/build/outputs/apk/debug/app-debug.apk` — **21.051 byte**,
  md5 `2a05e0044f11ff2714add3f13daf0ece`, paket `id.gegevision.musehub`,
  versi **1.0.0 (versionCode 1)**, minSdk 28, targetSdk 34.
- Salinan deliverable: `~/workspace/your_files/Muse-Hub-Android-v1.0.0.apk`
  (md5 identik dengan hasil build).
- Ditandatangani keystore debug tetap proyek (`debug.keystore`, keystore yang
  sama sejak v0.1 — sertifikat CN=Android Debug) → instal timpa antar versi
  aman, sesi login tidak terbuang tiap update.
- Sumber: folder ini — 13 berkas Java orisinal kita (tanpa dependensi luar,
  murni Android framework), pola arsitektur diadaptasi dari repo referensi
  Muse Productive Android (baca-saja; tidak ada kode/skrip mereka yang
  disalin atau dijalankan). Proyek v0.1 lama diarsipkan utuh di `arsip-v01/`.
- Rencana + pemetaan arsitektur: `../RENCANA-APK-HIDUP.md`.

## Yang dibangun (scope V1, terkunci)

1. **8 WebView akun** (Muci/Jojo/Miyung/Ponyo/Milky/Piu/Momo/Bubu) — tiap akun
   **proses Android sendiri** (`android:process=":akun_<slug>"` di manifest,
   activity ASLI per akun — bukan alias, karena `android:process` tidak sah
   di `<activity-alias>`) dengan `WebView.setDataDirectorySuffix("akun-<slug>")`
   yang dipasang di `HubApplication.onCreate()` dari nama proses, sebelum
   WebView apa pun dibuat, di semua proses termasuk proses utama.
   → cookie + penyimpanan login terpisah per akun. Inilah obat kegagalan
   v0.1 (MULTI_PROFILE tidak didukung WebView perangkat uji).
2. **Layar utama**: kisi 8 akun (avatar lingkaran inisial berwarna + nama +
   status jujur "Belum pernah dibuka" / "Sudah pernah dibuka"). Ketuk →
   jendela akun membuka https://muse.ai.
3. **Jendela akun**: bilah atas ramping (nama akun + Muat ulang) + WebView
   penuh. WebView tidak di-destroy saat jendela ditutup — pola tempel/lepas
   (`AccountRuntime` + `MutableContextWrapper`); halaman tetap hidup selama
   proses hidup. Konfigurasi: JavaScript, DOM storage, cookie pihak ketiga,
   multi-window, unduhan lewat DownloadManager ke folder Downloads,
   pemilih berkas, izin mikrofon hanya untuk muse.ai (dikte) bila izin
   aplikasi sudah diberikan. Popup OAuth dibuka sebagai WebView lapis di
   jendela yang sama supaya tetap satu profil cookie. Tombol Kembali:
   tutup popup → riwayat WebView → keluar.
4. **Login dilakukan Owner sendiri** di dalam aplikasi; aplikasi tidak
   menyentuh kata sandi dan tidak menyimpan kredensial apa pun.
5. **TIDAK ada** hub/relay/kalibrasi/notifikasi di V1 — itu fase 2
   (lihat RENCANA-APK-HIDUP.md).

## Toolchain (keadaan terverifikasi hari ini)

- Gradle TIDAK dipakai (daemon loopback korup di VM ini — terbukti sejak v0.1).
- JDK 17 sistem (OpenJDK 17.0.21.1) ✓; Android SDK persisten di
  `~/workspace/tools/android-sdk/` (build-tools 34.0.0, platforms/android-34) ✓.
  Tidak perlu unduh ulang — SDK di workspace bersifat persisten, tidak seperti
  /opt. Bila suatu saat hilang: unduh zip komponen dari dl.google.com
  (sdkmanager gagal di VM ini) dan susun ulang ke folder yang sama.
- Build: `./build-apk.sh` (orisinal proyek ini) — 6 tahap:
  aapt2 compile+link → javac --release 8 → d8 → gabung dex → zipalign →
  apksigner sign+verify. Lolos sekali jalan.

## Verifikasi yang benar-benar jalan di sini

- `aapt2 dump badging`: paket `id.gegevision.musehub`, versionCode 1,
  versionName 1.0.0, sdkVersion 28, targetSdkVersion 34, 3 izin
  (INTERNET, ACCESS_NETWORK_STATE, RECORD_AUDIO) ✓
- `apksigner verify` + `--print-certs`: tanda tangan debug sah ✓
- Isi APK: classes.dex (19.884 byte), AndroidManifest.xml biner,
  resources.arsc, ikon adaptif ✓
- `aapt2 dump xmltree` atas manifest biner di dalam APK: **tepat 8 atribut
  `android:process`** (`:akun_muci` … `:akun_bubu`) + 8 activity akun ✓
- Penanda di dex: `setDataDirectorySuffix`, `https://muse.ai`, `akun-` ✓
- Salinan deliverable md5-identik dengan hasil build ✓

## Yang BELUM terbukti (jujur)

- **Tidak ada uji di perangkat beneran.** Login muse.ai di WebView Android
  (termasuk popup OAuth Google), pemilih berkas, unduhan, dikte, dan rasa
  pakai — semuanya baru bisa divonis Owner di HP-nya.
- 8 proses WebView Chromium yang hidup bersamaan memakan RAM terasa
  (±80–150 MB per proses yang terbuka); Android akan membunuh proses latar —
  sesi login aman di data directory, tapi halaman akun yang terbunuh prosesnya
  akan memuat ulang dari awal saat dibuka lagi.
- Status di layar utama hanya "pernah dibuka" — bukan pemeriksaan sesi
  sungguhan (tidak ada cara sah memeriksanya dari luar WebView).
- Ikon launcher = glif vektor "M" sederhana, bukan ikon kucing Muse Hub
  desktop. Ganti ikon = poles terpisah, tidak mengubah fungsi.

## v1.1.0 (6 Desember 2026) — model slot generik dinamis

Perintah Owner: buang model hardcode 8 nama — Beranda harus bersih seperti
desktop (akun ditambah dari dalam aplikasi), dan source harus layak push ke
GitHub publik (tanpa nama kantor ter-hardcode).

### Artefak

- APK: `app/build/outputs/apk/debug/app-debug.apk` — **25.147 byte**,
  md5 `5d3949df227054b00b6dd7bfed535b5c`, paket `id.gegevision.musehub`,
  versi **1.1.0 (versionCode 2)**, minSdk 28, targetSdk 34.
- Salinan deliverable: `~/workspace/your_files/Muse-Hub-Android-v1.1.0.apk`
  (md5 identik). Keystore debug tetap yang sama → instal timpa dari v1.0.0
  aman (terbukti di MuMu, lihat bawah).

### Yang berubah

1. **12 slot generik**: activity ASLI `Slot1Account`…`Slot12Account`,
   proses `:akun_slot1`…`:akun_slot12`. `HubApplication` menurunkan suffix
   generik dari nama proses (`:akun_slotN` → `akun-slotN`). Kelas
   `Akun.java` + 8 kelas akun bernama DIHAPUS.
2. **Roster = data lokal**: `Roster.java` menyimpan `roster.json` di
   filesDir proses utama — {slot, nama, warna, dibuat, pernahDibuka}.
   Warna avatar deterministik dari nomor slot (`Slot.warnaUntuk`).
3. **Beranda bersih ala desktop**: kosong → judul + penjelasan + tombol
   "Tambah Akun"; terisi → hanya kartu akun yang sudah ditambah + tombol
   tambah. Tambah = dialog nama → slot bebas terendah → kartu muncul.
4. **Kelola**: tekan-lama kartu → Ganti Nama / Hapus Akun (dengan dialog
   konfirmasi). Hapus = entri keluar roster, slot bebas lagi, dan aplikasi
   mengupayakan hapus folder data WebView slot itu
   (`app_webview_akun-slotN` di data dir aplikasi, rekursif best-effort).
   Slot penuh (12) → dialog "Semua slot terpakai" yang jelas.
5. Sisanya sama dengan V1: pola tempel/lepas WebView, popup OAuth satu
   jendela, login diisi user sendiri. Nama tampilan akun diteruskan ke
   jendela akun lewat extra intent (bilah atas menampilkan nama itu).

### Verifikasi (bukti nyata)

- Build pipa manual 6 tahap lolos sekali jalan; `aapt2 dump badging`:
  versionCode 2, versionName 1.1.0, sdk 28/34 ✓; `apksigner verify` sah ✓
- Manifest biner di dalam APK: **tepat 12 atribut `android:process`**
  (`:akun_slot1`…`:akun_slot12`) + 12 activity slot ✓
- **grep source `app/src/main`: nol nama akun kantor** (Muci/Jojo/Miyung/
  Ponyo/Milky/Piu/Momo/Bubu) di kode, resource, maupun string ✓
- Penanda dex: `setDataDirectorySuffix`, `akun-slot`, `roster.json`,
  `https://muse.ai` ✓
- **Instal ke MuMu** (PC Owner, adb 127.0.0.1:7555): `install -r` Success,
  dumpsys membuktikan versionCode 2 / versionName 1.1.0 terpasang timpa
  di atas v1.0.0 ✓
- **Alur dinamis diuji ujung-ke-ujung via adb UI automation** (screenshot
  tersimpan di folder proyek ini):
  - `v110-01-beranda-kosong.png` — Beranda bersih: nol kartu, hanya judul +
    penjelasan + tombol Tambah Akun ✓
  - `v110-02-roster-satu-akun.png` — sesudah tambah akun bernama "Tes":
    kartu "Tes" muncul (avatar T, warna slot 1, "Belum pernah dibuka") ✓
  - `v110-04-jendela-akun-tes.png` — ketuk kartu: jendela akun berjudul
    "Tes" membuka halaman login muse.ai ✓
  - `ps -A` di emulator membuktikan proses terpisah hidup bersamaan:
    `id.gegevision.musehub` (utama) + `id.gegevision.musehub:akun_slot1` ✓
  - `v110-03-beranda-bersih-lagi.png` — hapus "Tes" lewat tekan-lama →
    Hapus Akun → konfirmasi: Beranda kosong lagi + toast "Akun dihapus" ✓

### Sisa batas (jujur)

- **Langit-langit 12 slot** adalah batas mekanisme proses: proses Android
  harus dideklarasikan di manifest saat build, tidak bisa ditambah runtime.
  Menambah slot = build baru. Di dalam 12 slot itu akun bebas berganti.
- **Penghapusan folder data WebView saat akun dihapus bersifat
  best-effort**: dilakukan proses utama secara rekursif, tapi (a) aplikasi
  tidak `debuggable`, jadi folder data tidak bisa diintip dari luar untuk
  membuktikan bersih tuntas; (b) bila proses slot sedang hidup saat akun
  dihapus, WebView di proses itu masih memegang sesinya di memori —
  cookie di disk terhapus, tapi sesi proses yang berjalan baru hilang saat
  prosesnya mati (dibunuh sistem / aplikasi ditutup penuh).
- Roster berupa JSON polos di filesDir — cukup untuk label tampilan;
  bukan brankas kredensial (aplikasi memang tidak menyimpan kredensial).
- Vonis login beneran di HP Owner tetap berlaku seperti V1: di MuMu
  halaman login muse.ai terbukti termuat di jendela slot; login sampai
  masuk belum diuji (itu langkah Owner sendiri).

## v1.2.0 (6 Desember 2026) — UI/UX disamakan dengan Muse Hub desktop

Perintah Owner: samakan UI/UX Android dengan desktop dulu (push GitHub
ditunda sampai selaras). Token desain diekstrak persis dari source desktop
dan ditulis ke `DESAIN-DESKTOP.md` di folder ini — ringkasannya:

### Token yang disamakan (sumber desktop → penerapan Android)

- **Warna kerangka** (`index.html` `:root`, tema terang bawaan desktop):
  `--bg #f2f3f5`, `--panel #ffffff`, `--panel2 #f7f8fa`, `--line #e7e9ec`,
  `--txt #17191d`, `--sub #6b7280`, `--mut #9aa0aa`, `--accent #2f7bff`,
  `--green #22c55e`, `--danger #f04438`. Android v1.0/v1.1 memakai tema
  gelap navy buatannya sendiri (#10151C/#1B2430) — kini dibuang; seluruh
  permukaan memakai token di atas (kelas `Tema.java`). Status bar +
  navigation bar ikut `--bg`/`--panel` dengan ikon gelap.
- **Komposisi Beranda** (`index.html` `#homePage`): baris merek ala `.logo`
  sidebar (mark kucing 28dp radius 8 + "Muse Hub" 15sp/700) → baris judul
  `.crumb` ("Beranda" 21sp/700 + tombol `.btn.primary` "+ Tambah akun"
  rata kanan) → `.subnote` 13sp `--sub` line-height 1.55 → seksi
  `.secttl` "Pilih Akun" 16sp/700 → kartu → panel disclaimer `.panel`
  (radius 16, padding 18, isi teks desktop dengan "PC ini" → "perangkat
  ini") → `.footer` 12sp `--mut` tengah.
- **Kartu akun** (`.rowitem`): panel putih radius 14, padding 12/14/11,
  avatar 38dp, nama 14sp/600, baris status pola `.dot`+`.st` sidebar
  (titik 7dp hijau `--green` / redup `--mut` + teks 11.5sp `--mut`).
  Di HP kartu jadi satu kolom lebar penuh (kisi desktop min 288px/kolom
  memang menyisakan satu kolom di lebar HP).
- **Tombol** (`.btn`): putih + border `--line`, 13.5sp/600, padding 8×14,
  radius 9; `.btn.primary` latar `--accent` teks putih; `.btn.small`
  padding 5×10, 12.5sp, radius 8. Efek tekan memakai ripple ke `--panel2`
  (padanan hover desktop).
- **Keadaan kosong**: panel pola `.hubempty` desktop (radius 14, padding
  22×18, judul 16sp/700, isi 13.5sp `--sub` line-height 1.6).
- **Avatar akun**: diporting utuh dari avatar piksel bawaan desktop
  (v1.5.2, `lib/pixel-avatar.js`) ke Canvas — ubin radius 24% berisi
  inisial piksel 7×9 (tabel glif `Font9.java` DIHASILKAN dari FONT9
  desktop, bukan transkripsi tangan), outline `#221507`, bayangan keras
  `mix(c1,#140b02,.55)`, gradasi huruf `mix(#fff,c2,.15+.85·r/8)`,
  inisial ala `initialsOf` (kata pertama, kapital + huruf kedua kecil).
- **Palet avatar** = `PALETTE` desktop (`main.js`): 8 pasangan c1/c2
  (blue `#2f6fed/#7aa5ff`, purple `#9b5de5/#c77dff`, green
  `#2f9e6e/#5ec98f`, orange `#e07b39/#f2a65e`, pink `#e5538a/#f28bb4`,
  teal `#2a9d8f/#57c4b8`, red `#d64550/#ef7d85`, gold `#c9a227/#e5c65b`),
  dipilih berurutan per nomor slot — menggantikan palet buatan v1.1.
- **Ikon launcher**: karya kucing resmi yang sama dengan desktop —
  `icon-concepts/kit-final/icon-1024.png` (md5 identik dengan
  `assets/icon.png` desktop) di-scale ke mipmap mdpi–xxxhdpi +
  `ic_launcher_round` (potongan lingkaran) + ikon adaptif (latar
  `#2F7BFF` = biru karya = `--accent`, foreground karya diskalakan ke
  zona aman). Glif vektor "M" lama dihapus. Mark yang sama dipakai di
  baris merek Beranda (PNG khusus `drawable-xxxhdpi/ic_brand.png`,
  karena `@mipmap/ic_launcher` API 26+ menunjuk XML adaptif dan tidak
  bisa di-decode jadi Bitmap).
- **Chrome jendela akun**: bilah `--panel` dengan garis bawah `--line`
  (nuansa `.webstrip` desktop): tombol kembali `.btn.small`, avatar
  piksel mini 28dp (aksen akun itu), nama 14sp/600 `--txt`, tombol
  "Muat ulang" `.btn.small` di kanan.

### Verifikasi (bukti nyata)

- Build pipa manual 6 tahap lolos; `aapt2 dump badging`: versionCode 3,
  versionName **1.2.0**, sdk 28/34 ✓; `apksigner verify` sah (keystore
  debug tetap yang sama) ✓. APK final **251.727 byte**,
  md5 `11c10b961971eb17660f1b50d9b3f3e9` (salinan deliverable
  `~/workspace/your_files/Muse-Hub-Android-v1.2.0.apk`).
- **Instal -r ke MuMu** (adb PC Owner, 127.0.0.1:7555): Success;
  dumpsys membuktikan versionCode 3 / 1.2.0 ✓.
- **Alur dinamis diuji ulang ujung-ke-ujung** (screenshot di folder ini):
  - `v120-01-beranda-kosong.png` — Beranda terang: mark kucing + judul +
    tombol utama + panel kosong + disclaimer + footer ✓
  - `v120-02-roster-satu-akun.png` — tambah "Tes": kartu putih dengan
    avatar piksel "Te" ubin biru `#2f6fed` + titik status redup ✓
  - `v120-03-jendela-akun.png` — jendela akun: bilah putih (kembali ‹,
    avatar mini, "Tes", Muat ulang) di atas halaman login muse.ai ✓
  - `v120-04-beranda-bersih-lagi.png` — hapus "Tes" lewat tekan-lama →
    Beranda kosong lagi + toast "Akun dihapus" (ikon toast = kucing
    biru, ikon launcher baru terbukti hidup) ✓
- **Tanpa regresi fungsi**: roster dinamis, tambah/ganti nama (dialog
  kelola yang sama), hapus akun + bebas slot, isolasi per-proses, dan
  WebView tempel/lepas tidak disentuh selain pewarnaan bilah — seluruh
  alur di atas berjalan di build ini.

### Yang TIDAK bisa disamakan persis (jujur)

- **Mode gelap desktop belum diporting.** Desktop punya saklar gelap
  (`body.dark`, tokennya tercatat di DESAIN-DESKTOP.md); Android v1.2.0
  mengikuti tema bawaan desktop saja (terang). Menambah saklar = fitur
  baru, bukan penyelarasan, jadi ditunda.
- **Bayangan kartu** desktop (`0 1px 3px rgba(23,25,29,.06)`) diganti
  border 1dp `--line` tanpa bayangan: bayangan CSS selembut itu tidak
  punya padanan persis di drawable Android; border adalah pendekatan
  visual terdekat (sidebar desktop sendiri memakai pola inset border
  yang sama untuk keadaan aktif).
- **Tile statistik + kuota Beranda desktop tidak ada di Android** —
  desktop menampilkannya dari data sesi/token yang hanya ada di proses
  utama Electron; Android memang tidak membaca token akun (di luar
  scope, sama seperti V1).
- **Font**: desktop memakai Segoe UI; Android memakai font sistem
  perangkat (Roboto di MuMu) — padanan `system-ui` di CSS desktop,
  bukan penyimpangan token.
- **Strip web 34px terpisah** (`.webstrip`) digabung ke bilah akun
  52dp: di HP dua bilah bertumpuk memakan ruang WebView; nama sesi +
  titik/URL strip tidak ditampilkan karena AccountRuntime tidak
  mengekspos status muat ke bilah (yang tampil nama akun + aksennya,
  sesuai kebutuhan).

## Langkah Owner berikutnya

1. Salin `Muse-Hub-Android-v1.1.0.apk` ke HP, instal (izinkan "instal dari
   sumber tidak dikenal" untuk pengelola berkas yang dipakai). Ini APK
   bertanda tangan debug — cukup untuk uji lapangan, bukan untuk sebar.
   (Di MuMu PC Owner, v1.1.0 sudah terinstal + teruji alur dinamisnya.)
2. Buka Muse Hub → **Tambah Akun** → beri nama tampilan → ketuk kartunya →
   **login** dengan akun Muse masing-masing (Owner sendiri yang login,
   seperti biasa). Ulangi untuk akun lain (maks 12).
3. Uji balik lagi ke akun yang sudah login: sesi harus tetap masuk (tidak
   minta login ulang) dan tidak tertukar dengan akun lain — itu bukti
   isolasi per-proses bekerja di perangkat.
4. Laporkan hasil lapangan (login bisa/tidak, sesi tertukar/tidak, ada
   crash/tidak) untuk perbaikan versi berikutnya.

---

# HASIL v1.3.0 — Status + Statistik (Kuota Token) per Akun

Dibangun 6 Des 2026 atas teguran Owner bahwa statistik per akun belum
pernah dikerjakan, padahal repo referensi yang ia bagikan membuktikan
bisa. Mekanisme lengkap + bukti berkas: `MEKANISME-STATISTIK.md`.

## Acuan mekanisme (dibedah murni baca teks, tidak ada yang dijalankan)

- **gustitriprayoga/muse-multi** (referensi tampilan token yang Owner
  bagikan 3 Des; acuan utama jalur Android): skrip pengamat disuntikkan
  ke WebView akun yang login → resolusi ID Server Action
  `fetchSubscriptionAction` dari chunk JS halaman sendiri (fallback hash
  `406cd4…f499` — identik dengan DEFAULT_ACTION_HASH desktop kita) →
  POST `/` dari dalam sesi → parse RSC → model kuota → dilaporkan ke
  UI native lewat JavascriptInterface. Cadangan: pindai DOM halaman
  "Usage" + MutationObserver.
- **Pian (Muse Productive Android)**: status titik dari probe login di
  dalam proses akun (composer chat ada = login) + berkas heartbeat
  bersama yang dibaca proses utama; aturan kejujuran: hijau hanya dari
  sinyal segar — berkas basi mentok kuning.
- **Desktop Muse Hub**: label status + model label-server untuk kuota,
  ambang peringatan 80%, penanda basi ("belum bisa disegarkan — data
  terakhir …"), dan teks "Kuota token: belum dimuat" tanpa bar bila
  belum pernah ada data.

## Yang dibangun (kode ditulis sendiri, Java polos nol dependensi)

- `Kuota.java` — skrip pengamat versi kita (resolusi aksi + hash
  cadangan yang sama, POST `/` `includeAgreement:false`, parse RSC di
  JS, fallback DOM "Usage" + MutationObserver, dedupe, lapor hanya via
  `HubBridge.onKuota`), model kuota (Weekly %, teks reset, Additional
  %, sisa absolut dari label server, penanda permanen, `fetchedAt`,
  `stale`), probe login DOM + probe sesi `/api/session`.
- `StatusAkun.java` — berkas status bersama `status/slot<N>.json`
  {ts, muat, login, url, kuota} ditulis proses akun, dibaca Beranda;
  vonis 4 keadaan (hijau "Sudah login" hanya bila laporan segar ≤3
  menit; merah "Perlu login"; kuning untuk basi/tak jelas; abu
  "Belum dibuka"/"Belum termuat sesi ini"). Hijau TIDAK PERNAH lahir
  dari laporan basi.
- `AccountRuntime.java` — prober berkala 45 detik di proses akun
  (heuristik URL → probe `/api/session` → probe DOM), suntik pengamat
  di `onPageFinished` muse.ai, pemicu kuota berkebijakan (hanya saat
  login terbukti; cache <5 menit dipakai ulang; jeda minimum 60 detik;
  kegagalan → model lama ditandai basi, angka tidak dihapus/dikarang).
- `MainActivity.java` — kartu akun: titik + teks status berwarna
  semantik desktop, lalu blok "Kuota Token": nama paket + cap "Sync
  HH.mm", bar Weekly (aksen; kuning `--warn` + teks `--warn-t` tebal
  bila ≥80% atau status kuota bukan SUFFICIENT) dengan label
  "% used • Reset …", bar Additional (warna palet slot) dengan label
  "% used • <sisa dari label server>" + " • Permanen" bila berlaku,
  baris basi bila gagal segar. Tanpa model: "Kuota token: belum
  dimuat" tanpa bar. Beranda menyegarkan diri tiap 30 detik hanya bila
  berkas status berubah tandanya. Hapus akun kini juga menghapus
  berkas statusnya.
- Token warna baru di `Tema.java`: `WARN #F5B83D`, `WARN_T #A86E00`
  (pasangan peringatan tema terang desktop).

Catatan perubahan dari catatan v1.2.0 di atas: kalimat "Android memang
tidak membaca token akun" kini tidak berlaku untuk KUOTA — v1.3.0
membaca kuota dari DALAM sesi login akun itu sendiri (pola repo
referensi), bukan dari berkas token; kredensial tetap tidak pernah
dibaca/disimpan aplikasi.

## Verifikasi (MuMu, 6 Des 2026)

- Build pipa manual 6 tahap lolos sekali jalan; APK 264.015 byte,
  md5 `19a71303d0b1f90603634b78e5248e29`; badging
  `versionCode='4' versionName='1.3.0'`; `apksigner verify` OK;
  salinan `~/workspace/your_files/Muse-Hub-Android-v1.3.0.apk`
  md5 identik. Dex memuat penanda mekanisme baru
  (`fetchSubscriptionAction`, `__hubSyncKuota`, `api/session`).
- Instal `-r` ke MuMu (127.0.0.1:7555) Success; dumpsys:
  versionCode=4, versionName=1.3.0.
- Alur dinamis dibuktikan ulang dengan akun uji "Tes" (screenshot
  awalan `v130-` di folder ini):
  1. `v130-01-kartu-baru.png` — kartu baru: titik abu "Belum dibuka"
     + "Kuota token: belum dimuat" (elemen baru tampil, tanpa angka).
  2. `v130-02-jendela-akun.png` — jendela akun (proses sendiri)
     memuat halaman login muse.ai.
  3. `v130-03-status-login.png` — kembali ke Beranda, kartu berubah
     jadi titik MERAH "Perlu login": probe proses akun → berkas
     status → render Beranda TERBUKTI jalan ujung-ke-ujung; kuota
     tetap jujur "belum dimuat".
  4. `v130-04-bersih.png` — akun uji dihapus, Beranda bersih lagi.
- **Batas bukti (jujur):** angka kuota asli (persen Weekly/Additional,
  titik hijau "Sudah login") BELUM terbukti di MuMu karena tidak ada
  akun yang login di emulator — yang terbukti adalah seluruh pipa
  plumbing-nya pada jalur belum-login. Bukti penuh butuh uji lapangan
  Owner: login satu akun di HP/emulator, tunggu ±1 menit, kartu harus
  menampilkan titik hijau + blok Kuota Token berisi angka dari sesi
  itu. Hash aksi cadangan bisa berubah saat frontend muse.ai berganti
  bangun; resolusi dari chunk halaman adalah jalur utama dan hash
  hanya cadangan — bila keduanya gagal, kartu jujur menampilkan data
  terakhir bertanda basi, bukan angka karangan.

---

# HASIL v1.4.0 — Fase 2: Ruang Obrolan + Relay "Bel" (versionCode 5)

Perintah Owner 6 Des 2026 ("Ruang obrolan dll"). Lingkup mengikuti
kontrak Fase 2 di RENCANA-APK-HIDUP.md + semantik ruang DESKTOP
(lib/room-chat.js dibaca dari source): parse mention nama penuh /
@semua, relay dibatasi MAKS 3 ronde, balasan pada ronde 3 yang masih
menyebut akun lain MENUTUP rantai (bukan hop ke-4), teks antar
`[Ruang Obrolan Muse Hub] Pesan dari @<nama> untukmu:`.

## Keputusan lingkup (jujur, dicatat sebelum bangun)

DIBANGUN: ruang lokal satu perangkat + relay bel dengan semantik
desktop penuh. TIDAK dibangun putaran ini: **kalibrasi 3 ketuk +
pengantaran DOM otomatis ke chat muse.ai + notifikasi balasan
selesai** — ketiganya hanya bisa dikalibrasi dan dibuktikan pada sesi
login nyata di perangkat; MuMu tidak punya akun login, jadi membangunnya
sekarang berarti mengarang bukti. Ruang juga SENGAJA lokal (bukan
server): pola berkas bersama yang sama dengan status v1.3.0, tanpa
server baru, tanpa token.

## Yang dibangun (kode sendiri, Java polos nol dependensi)

- `RuangObrolan.java` — model + mesin bersama semua proses:
  umpan `filesDir/ruang/pesan.jsonl` (satu baris JSON per pesan;
  jenis pesan | catatan), antrean bel per akun
  `filesDir/ruang/bel-slot<N>.json` (dedupe per pesan, bendera
  terlihat), `uraiMention()` = port parseMentions desktop,
  `rencana()` = port planRelay desktop (MAKS_RONDE 3 + rantai),
  `teksAntar()` = port teks antar desktop persis.
- `RuangActivity.java` (proses utama) — layar ruang: kepala +
  strip anggota .mchip (avatar piksel + nama + titik status hidup),
  umpan gelembung .rmsg (aksen kiri warna akun, nama berwarna, pil
  "Relay · Pengirim → Target · Ronde n", jam kanan, sudut kiri-bawah
  5), catatan sistem miring di tengah, pemilih pengirim (menulis
  sebagai akun terpilih), composer pil radius 22 + Kirim. Umpan
  disegarkan polling sidik berkas ±2 dtk. Tekan-lama gelembung =
  bel manual ke akun lain (semantik ronde sama). Sesudah bel
  terkirim ada tawaran membuka jendela target.
- `AccountActivity.java` — pita bel di atas WebView: bel tertua
  tampil sebagai strip konteks (judul "Pesan dari ruang — dari X ·
  Ronde n" + teks antar persis desktop + tombol Balas di Ruang /
  Tutup). Pertama tampil → satu catatan "‹akun› membuka bel dari
  ‹pengirim›" ditulis PROSES AKUN itu ke umpan. Balas membuka ruang
  dengan konteks rantai (pengirim terkunci ke akun ini); cek berkala
  5 dtk selama jendela tampak.
- `MainActivity.java` — tombol "Ruang Obrolan" di Beranda (+ lencana
  "· N bel menunggu"), footer v1.4.0; hapus akun ikut membersihkan
  data ruang slot itu. Manifest: `.RuangActivity` proses utama.

## Verifikasi (MuMu, 6 Des 2026 — bukti `v140-*` di folder ini)

- Build pipa manual lolos sekali jalan; APK 276.303 byte, md5
  `264f3ac5996fc4be4fe0fbf0ecd746a7`; badging versionCode='5'
  versionName='1.4.0'; apksigner OK; terpasang `-r` di MuMu
  (dumpsys cocok). Salinan `~/workspace/your_files/Muse-Hub-Android-v1.4.0.apk`.
- Alur dibuktikan ujung-ke-ujung dengan dua akun uji (Alfa, Beta):
  1. `v140-01-beranda.png` — Beranda bersih v1.4.0 + tombol ruang.
  2. `v140-02-ruang-kosong.png` — ruang kosong: strip anggota,
     keadaan kosong, pemilih pengirim, composer.
  3. Pesan Alfa "@Beta halo…" → dialog "Bel terkirim"; ketuk Buka
     Beta → `v140-03-pita-bel-beta.png`: pita bel tampil di jendela
     Beta dengan teks antar persis desktop, "Ronde 1".
  4. Balas di Ruang → `v140-04-konteks-balas.png`: konteks balasan
     terpasang, catatan "Beta membuka bel dari Alfa" ditulis proses
     Beta ke umpan bersama (lintas-proses terbukti), status Beta di
     strip berubah "Perlu login" dari berkas prosesnya sendiri.
  5. Rantai penuh di `v140-05-rantai-tutup.png`: Ronde 1→2→3 jalan
     dua arah (pil relay + catatan bel/membuka bel lengkap); upaya
     ronde ke-4 DITOLAK — "Rantai relay ditutup — batas 3 ronde
     tercapai." muncul sebagai catatan umpan DAN catatan di dalam
     gelembungnya, tanpa bel baru.
  6. `v140-06-bersih.png` — sesudah uji: data aplikasi dibersihkan
     (pm clear), MuMu kembali kosong.
- Fungsi lama tidak regresi: tambah akun dinamis, kartu status/kuota
  v1.3.0, jendela akun per proses — semua tampil normal selama uji.

## Batas bukti (jujur)

- Yang terbukti: seluruh plumbing ruang + relay di perangkat (umpan
  bersama lintas-proses, bel, pita konteks, rantai 3 ronde + tutup).
- Yang BELUM terbukti: balasan ASLI dari akun Muse yang login —
  MuMu tanpa login; pita bel berhenti di konteks, pengantaran ke
  chat muse.ai-nya menunggu kalibrasi pada sesi nyata (putaran
  berikut, lihat PETA-PARITAS.md). Ruang bersifat lokal satu
  perangkat — bukan sinkron antar-perangkat seperti hub referensi.

# HASIL v1.5.0 — Putaran Paritas A: Pengaturan + Mode Gelap + Bahasa + Catatan & Cek Pembaruan (versionCode 6)

Putaran paritas A dari PETA-PARITAS.md (arahan Owner: lantai fitur
APK = paritas desktop). Item: #12 (sebagian), #14, #15, #16, #17.

## Artefak

- APK `~/workspace/your_files/Muse-Hub-Android-v1.5.0.apk` —
  292.687 byte, md5 `89fd7b7b48e91400fcb8f66ef6aae8ef`;
  badging versionCode='6' versionName='1.5.0', minSdk 28/targetSdk
  34; apksigner verify OK; package + keystore debug sama seperti
  putaran sebelumnya.

## Keputusan lingkup (dicatat sebelum/selama bangun)

- Preferensi disimpan sebagai berkas JSON bersama di filesDir
  (`preferensi.json`, pola yang sama dengan StatusAkun) — BUKAN
  SharedPreferences, karena aplikasi ini multi-proses dan pola
  berkas bersama sudah terbukti di v1.3/v1.4. Bawaan: Terang + ID
  (sama seperti desktop); berkas rusak → kembali ke bawaan, tidak
  pernah crash.
- Tema gelap memakai token desktop PERSIS dari DESAIN-DESKTOP.md
  (bg #17181D, panel #1F2126, panel2 #26282F, side #1B1C21, line
  #2F3138, txt #ECEEF2, sub #A3A8B0, mut #71767F, aksen tetap
  #2F7BFF; GREEN_BG gelap = komposit padat #1F382E di atas panel).
  Implementasi: field token `Tema` menjadi statik yang diisi
  `Tema.muat(ctx)` dari tabel TERANG/GELAP — semua layar yang sudah
  ada langsung ikut tanpa ditulis ulang.
- Panel Pengaturan mengikuti urutan desktop sejauh masuk akal di
  HP: Pembaruan → Tampilan → Bahasa → Catatan Pembaruan → Data &
  Sesi → Tentang → Sosial Media → Kode Sumber. Yang SENGAJA
  dilewati putaran ini: Sumber Data Papan + Label Divisi & Warna
  Aksen versi panel (bergantung papan #8; warna aksen akun ditangani
  lewat menu kartu, lihat #12) dan Pintasan Keyboard (tidak relevan
  di HP).
- Cek Pembaruan = PENUNJUK STATUS SAJA. Rilis GitHub repo
  andikachr/muse-hub adalah paket DESKTOP; panel menampilkan status
  jujur (terbaru / ada versi baru + tautan rilis / gagal cek) dan
  catatan bahwa Android dibagikan terpisah sebagai APK. Tidak ada
  unduhan apa pun dari panel ini.
- Catatan Pembaruan dibundel di APK (sumber: HASIL-APK.md ini),
  aturan desktop R23: hanya keberhasilan. v0.1 (draf awal yang
  ditolak Owner) sengaja TIDAK dicatat.

## Yang dibangun (kode sendiri, Java polos nol dependensi)

- `Preferensi.java` — baca/tulis `preferensi.json` {gelap, bahasa}.
- `Versi.java` — sumber nama/kode versi di sisi Java (1.5.0 / 6;
  pasangan build-apk.sh).
- `Bahasa.java` — pemegang bahasa aktif + kamus `t(kunci)` untuk
  Beranda/Ruang/Jendela Akun/Status/Pengaturan; istilah mengikuti
  lib/i18n-dict.js desktop bila ada. Teks protokol relay
  (RuangObrolan.teksAntar) dan label server kuota TIDAK
  diterjemahkan — sama seperti desktop.
- `CatatanRilis.java` — riwayat 1.0.0 → 1.5.0 (ID + EN).
- `PengaturanActivity.java` — layar Pengaturan 8 panel; cek
  pembaruan via HttpURLConnection ke API publik GitHub (timeout 8
  dtk, User-Agent "MuseHub-Android", normalisasi + banding versi
  porting dari lib/updater.js desktop).
- Diubah: `Tema.java` (token mutabel dua mode + `aturBar`),
  `Slot.java` (nama kunci palet + pemetaan warna↔indeks),
  `StatusAkun.java` (teks vonis lewat Bahasa), `MainActivity.java`
  (tombol "Pengaturan" di bilah merek; avatar + bilah Additional
  memakai warna roster; menu tekan-lama kartu + item "Ganti Warna
  Aksen" dengan dialog 8 warna), `RuangActivity.java` (tema +
  warna roster + lokalisasi), `AccountActivity.java` (tema +
  warna roster di bilah + lokalisasi), `AndroidManifest.xml`
  (.PengaturanActivity), `build-apk.sh` (6 / 1.5.0).

## Bug yang ditemukan saat verifikasi (dan diperbaiki putaran ini)

- Struktur pertama PengaturanActivity (kolom akar + ScrollView
  berbobot + bilah berbungkus) RUNTUH di MuMu: hanya tombol Kembali
  yang tampil (bukti `v150-02-pengaturan-rusak-awal.png`, tanpa
  crash di logcat). Ditulis ulang mengikuti pola Beranda yang
  terbukti (ScrollView akar + satu kolom) → tampil penuh. Konsekuensi
  pola ini: bilah atas Pengaturan ikut tergulir bersama isi, sama
  seperti bilah merek Beranda.
- Pelajaran proses: dua kali edit gagal karena berkas di disk
  berbeda dari ingatan (API Preferensi + isi dialog MainActivity).
  Sesudah itu semua edit didahului baca ulang teks persis berkas.

## Verifikasi (MuMu, 6 Des 2026 — bukti `v150-*` di folder ini)

- Build pipa manual lolos; terpasang `-r` di MuMu (dumpsys cocok
  6/1.5.0); semua tangkapan diperiksa dengan mata sendiri.
- `v150-01` Beranda terang bawaan + tombol Pengaturan; footer
  v1.5.0. `v150-03` Pengaturan lengkap (Pembaruan/Tampilan/Bahasa).
- `v150-04` Cek Pembaruan BEKERJA dari MuMu: "Ada versi baru:
  v1.7.0." + tombol "Buka halaman rilis" — versi desktop tampil apa
  adanya, tanpa tawaran APK.
- `v150-08` Panel Catatan Pembaruan: entri 1.5.0–1.0.0, pil hijau
  "Versi kamu" di versi terpasang.
- `v150-10/11/12` Mode Gelap: Pengaturan, Beranda, Ruang Obrolan —
  token gelap desktop; segmen "Gelap" aktif; bilah status ikut.
- `v150-14/15` Bahasa English: Pengaturan + Beranda sepenuhnya EN
  mengikuti kamus desktop ("Settings", "Check for updates", "Home",
  "Chat Room", "No accounts yet", dst).
- Regresi + aksen (akun uji Alfa/Beta, mode gelap + EN):
  `v150-17` dua kartu: status "Not opened yet", "Token quota: not
  loaded yet" — tidak regresi. `v150-18/19` menu tekan-lama memuat
  "Change Accent Colour"; dialog 8 warna dengan ✓ di Blue (aktif).
  `v150-20` avatar Alfa berubah MERAH sesudah memilih Red, Beta
  tetap ungu — warna tersimpan di roster. `v150-21` relay ruang:
  gelembung Alfa beraksen merah, catatan "Bell sent to Beta ·
  Round 1", dialog bel EN. `v150-22` jendela Beta: bar gelap,
  avatar ungu roster, pita bel EN + teks protokol persis desktop,
  WebView login muse.ai di proses Beta sendiri.
- `v150-23` sesudah uji: pm clear — MuMu kembali bersih (terang,
  ID, roster kosong), sama seperti awal putaran.

## Batas bukti (jujur)

- Cek Pembaruan hanya penunjuk status (lihat keputusan lingkup);
  angka kuota asli + titik hijau "Sudah login" tetap BELUM terbukti
  — MuMu tanpa akun login; uji lapangan Owner (pasang APK, login,
  tunggu ±1 menit) masih terutang sejak v1.3.0.
- Tema berlaku ke chrome aplikasi; permukaan WebView jendela akun
  adalah halaman muse.ai itu sendiri (di luar tema aplikasi, sama
  seperti desktop).
- Pengantaran relay otomatis ke chat akun (#6/#7) tetap putaran
  berikutnya per PETA-PARITAS.md. (Papan kerja #8–#11 + #13
  SELESAI di v1.6.0 — lihat seksi berikutnya.)

# HASIL v1.6.0 — Putaran Paritas B: Papan Kerja + Daftar Skill + Sumber Data Papan (versionCode 7)

Putaran paritas B dari PETA-PARITAS.md (arahan Owner: lantai fitur
APK = paritas desktop). Item: #8, #9, #10, #11, #13.

## Artefak

- APK `~/workspace/your_files/Muse-Hub-Android-v1.6.0.apk` —
  313.167 byte, md5 `751325fd32f12e7f37a86e08550db3ac`;
  badging versionCode='7' versionName='1.6.0', minSdk 28/targetSdk
  34; apksigner verify OK; package + keystore debug sama seperti
  putaran sebelumnya.

## Keputusan lingkup (dari Muci, dijalankan apa adanya)

- VM kantor tidak bisa dijangkau perangkat dan snapshot hub-data
  TIDAK BOLEH naik ke tempat publik (isinya judul konten belum
  tayang + antrean Pinkle). Maka TIDAK ADA jalur sinkron otomatis
  yang dikarang: aplikasi membaca `hub-data.json` (payload v2,
  format PERSIS desktop per docs/FORMAT-PAPAN.md) dari penyimpanan
  lokal aplikasi; berkasnya masuk lewat tombol **Impor berkas…**
  (pemilih berkas Android/SAF) di panel Pengaturan → Sumber Data
  Papan, disalin ke filesDir, dan diganti dengan impor ulang.
- Keputusan papan dicatat ke berkas keluar lokal
  `hub-decisions-out.jsonl` di filesDir — format baris PERSIS
  desktop (`hub-data.js` buildDecisionRow): decision_id
  "hd-"+base36(ms)+"-"+seq, board_id, item_id, decision, at ISO
  UTC, plus video_id khusus item stok-konten. Panel yang sama punya
  tombol **Ekspor keputusan** (share sheet Android, berkas diserve
  provider berkas internal tidak-terekspor) supaya berkasnya bisa
  diteruskan ke PC/VM kantor dan diterapkan sinkron berikutnya.
- Penegakan kunci dua lapis seperti desktop: tombol item terkunci
  nonaktif di UI DAN `DataPapan.catat()` menolak di lapisan data.
  Aksi keputusan divalidasi terhadap konfigurasi `decisions` papan
  di payload — tidak ada aksi rekaan.

## Yang dibangun (kode sendiri, Java polos nol dependensi)

- `DataPapan.java` — model + pengurai payload v2 (papan, chip
  ringkasan, item menunggu, kelompok, tag/chip, panel skill) +
  fallback payload v1 warisan (port `boardsFromLegacy` desktop:
  papan Stok Konten disusun dari summary lama, on_hold → terkunci)
  + label rencana/gaya planLabel desktop (hari ini/besok/tanggal,
  zona JST) + catatan keputusan (baca/tulis berkas keluar, himpunan
  tercatat, hitung menunggu-belum-diputus) + impor SAF tervalidasi
  (batas 16 MB, berkas lama utuh bila impor gagal).
- `PapanActivity.java` — renderer papan GENERIK mengikuti
  FORMAT-PAPAN (kepala papan, chip ringkasan kisi 2 kolom, seksi
  menunggu + kartu keputusan, kelompok layout chips/rows, catatan
  kaki papan) + panel Daftar Skill (kartu kelompok: ikon, hitungan,
  deskripsi, 8 nama pertama + "+N lagi") + keadaan tanpa data
  (penjelasan + tombol ke Sumber Data Papan). Penyegaran otomatis
  saat tanda data berubah (mtime/ukuran berkas + jumlah keputusan +
  mode tema) — keputusan yang baru diambil langsung mengubah kartu
  menjadi "Tercatat — menunggu sinkron".
- `IkonPapan.java` — ikon garis papan/kelompok skill digambar
  Canvas dari set path SVG desktop (film/image/chart/book/grid/
  layers), stroke 2, ujung bundar.
- `AlirLayout.java` — ViewGroup alir (flex-wrap) untuk tag, pil,
  dan chip video.
- `PenyediaBerkas.java` — ContentProvider kerangka murni (tanpa
  androidx FileProvider) yang hanya menyajikan berkas keputusan
  keluar, baca-saja, untuk share sheet; tidak diekspor.
- `MainActivity.java` — seksi PAPAN KERJA di Beranda (tanpa ikon
  "+"): satu kartu per papan dari data (ikon + nama dari payload +
  lencana merah jumlah menunggu yang belum diputus, padanan
  `.bcnt` desktop) + kartu Daftar Skill; tanpa data, kartu bawaan
  Stok Konten seperti fallback renderBoardNav desktop. Tanda
  penyegaran berkala Beranda kini juga memuat mtime data papan +
  jumlah keputusan.
- `PengaturanActivity.java` — panel Sumber Data Papan disisipkan
  mengikuti urutan desktop (sesudah Bahasa, sebelum Catatan
  Pembaruan): teks jujur jalur manual + larangan membagikan berkas,
  baris status berkas aktif (cap "diperbarui …" + jumlah papan +
  item menunggu), tombol Impor (ACTION_OPEN_DOCUMENT) dan Ekspor
  (ACTION_SEND), baris jumlah keputusan tercatat; dukungan gulir
  langsung ke panel ini dari tombol di layar papan kosong.
- `Bahasa.java` — string papan/skill/sumber-data ID/EN mengikuti
  kamus desktop (label data sendiri tetap dari payload _id/_en).
- `CatatanRilis.java` + `Versi.java` + `build-apk.sh` — entri
  1.6.0 (aturan R23) dan versi 1.6.0 / kode 7.

## Verifikasi (MuMu, 6 Des 2026 — bukti `v160-*` di folder ini)

Berkas uji = hub-data.json ASLI dari hub-sync (60.958 byte,
exported_at 2026-12-06T13:09:01+09:00) didorong ke filesDir via
adb root (impor SAF tidak bisa diotomasi dari luar; jalurnya
sendiri tertulis di panel dan memakai pemilih berkas standar).

- `v160-01` Beranda: seksi PAPAN KERJA — kartu Stok Konten,
  Microstock berlencana merah **7**, Daftar Skill.
- `v160-02` Papan Microstock: chip **189 lulus QC · 51 antrean
  trace · 48 belum digenerate · 79 antrean upload** — persis
  payload; sub papan memuat "diperbarui hari ini 13.09 JST".
- `v160-03` keputusan ACC pada item kw-9 (English Bulldog):
  kartu berubah "Tercatat — menunggu sinkron" dan berkas keluar
  terbukti berisi barisnya:
  `{"decision_id":"hd-mxbc3iqz-0","board_id":"microstock","item_id":"kw-9","decision":"acc","at":"2026-12-06T04:21:14.795Z"}`.
- `v160-05` item terkunci aset-O03: strip merah, tag "TERKUNCI —
  REGEN DITAHAN", catatan kunci merah, dan dump UI membuktikan
  ketiga tombolnya `enabled=false` (tiga kartu lain enabled=true).
- `v160-04` kelompok per keyword (layout rows): pil nada qc/
  jadwal/gen/up tampil per data.
- `v160-06` Papan Stok Konten: chip 20 siap tayang · 1 sudah
  terjadwal · 0 menunggu ACC · 4 ditahan (pipeline 24 video di
  kelompok per channel; published 105 ada di summary warisan
  payload, bukan chip papan — sama seperti desktop), seksi
  MENUNGGU ACC kosong dengan teks penjelas, chip video per channel
  berisi judul + slot ("4/12 18.00") + pil Siap/Terjadwal/Ditahan.
- `v160-07` Daftar Skill: "248+ skill terpasang, kebagi 5
  kelompok" + kartu Video & Motion 30 · Microstock 11 ·
  Penerbitan 13 (+ Trading 3 · Umum 191 di bawahnya), nama
  monospace 8 pertama + "+N lagi" — persis payload.
- `v160-09` panel Sumber Data Papan: status "Berkas aktif …
  diperbarui hari ini 13.09 JST · 2 papan · 7 item menunggu
  keputusan", tombol Impor/Ekspor aktif, "1 keputusan tercatat di
  berkas keluar (hub-decisions-out.jsonl)".
- `v160-10` mode Gelap + English: papan Microstock utuh berbahasa
  payload _en ("passed QC", "Approve/Revise/Postpone", "Recorded —
  waiting for sync") dengan token gelap desktop.
- `v160-11` regresi Ruang Obrolan (gelap + EN) normal.
- `v160-12/13` sesudah pm clear: MuMu bersih (terang, ID, roster
  kosong); Beranda menampilkan kartu bawaan Stok Konten + Daftar
  Skill tanpa lencana; layar papan tanpa data menampilkan
  penjelasan + tombol "Buka Sumber Data Papan". filesDir aplikasi
  terverifikasi kosong dari data uji.

## Batas bukti (jujur)

- Impor SAF dan share sheet Ekspor TIDAK di-klik-tuntas di MuMu
  (pemilih berkas/lembar bagikan emulator tidak diotomasi);
  mekanik salin-impor + provider ekspor tertulis mengikuti pola
  Android standar dan impor terbukti setara lewat berkas yang sama
  didorong ke filesDir. Uji ketuk manual di HP Owner menutup sisa
  ini.
- Keputusan di HP bersifat catat-saja sampai berkas keluar
  diteruskan ke PC/VM dan diterapkan sinkron desktop — sama
  persis batas desktop untuk papan Microstock (record-only);
  untuk Stok Konten, desktop menerapkannya dari berkas keputusan
  yang sama formatnya.
- Angka kuota asli + titik hijau "Sudah login" tetap belum
  terbukti (utang uji lapangan Owner sejak v1.3.0, tidak berubah
  putaran ini).

# HASIL v1.7.0 — ATM Musenatix: Broadcast + Bangunkan Semua + warm-cap + probe cadangan + pengawas + log unduhan + grafik 7 hari + polish (versionCode 8)

Putaran ATM Musenatix dari PETA-PARITAS.md (Task 1–18; baris #19–#27).
Desktop padanannya rilis v1.8.0. Bukan relay: #6/#7 PETA tetap BELUM
— Broadcast dan `KirimOtomatis` di bawah ini adalah batu bangunannya,
bukan pengantaran relay otomatis.

## Artefak

- APK `app/build/outputs/apk/debug/app-debug.apk` — 387.333 byte,
  md5 `58ad086db533408e9fa97062a918daf3`; badging versionCode='8'
  versionName='1.7.0', minSdk 28/targetSdk 34; apksigner verify OK;
  package + keystore debug sama seperti putaran sebelumnya. (Salinan
  ke `~/workspace/your_files/Muse-Hub-Android-v1.7.0.apk` + push
  source adalah tugas Task 20, bukan putaran ini.)

## Yang dibangun (kode sendiri, Java polos nol dependensi)

- `KirimOtomatis.java` (Task 3) — pengirim pesan ke WebView slot:
  skrip isi-komposer + kirim + verifikasi, hasil ditulis ke
  `window.__hubKirim` lalu dibaca poll sinkron 250 ms s.d. 60 dtk;
  deteksi login per slot (`login`/`no-composer`/`busy`) lewat
  `SKRIP_PROBE` + `detect()`.
- `BroadcastActivity.java` + `BroadcastJob.java` (Task 4) — layar
  Broadcast: pilih slot, kirim berurutan dengan progres per akun,
  ringkasan hasil, tombol Lanjutkan untuk job terputus; notifikasi
  progres lewat `Notifikasi.java` minimal (kanal + `progresBroadcast()`
  + `mintaIzin()` dipakai ulang Task 6).
- `Notifikasi.java` (Task 6) — Bangunkan Semua: satu notifikasi per
  slot login-`ya` (id 9201–9212), isi verbatim, `PendingIntent` ke
  kelas slot + `EXTRA_SLOT`; cooldown 5 menit; `wakeLastAt` hanya
  bila `terkirim > 0`.
- `Hangat.java` (Task 8) — warm-cap: `cool()` membekukan proses
  slot + registri `hangat.json` bertahan; korban = slot terlama yang
  tidak dikecualikan (slot ber-bel dan yang sedang Broadcast
  selamat); prober berhenti sesudah cool.
- `Diagnostik.java` + `DiagnosticsActivity.java` (Task 10) — probe
  kuota cadangan: tangkapan panel pemakaian dari halaman langganan,
  murni + atomik + cap 24.000 karakter; tombol Diagnostik di tiap
  kartu kuota; layar jujur bila tidak ada tangkapan.
- `PengawasPesan.java` (Task 12) — pengawas balasan: snapshot port
  dari `lib/reply-inject.js` desktop, evaluasi tiap probe 45 dtk +
  `onPageFinished` hanya bila login `ya`; chime 0,6 dtk
  (`res/raw/chime.wav`, 880/1319 Hz) + notifikasi id 9300+slot;
  toggle default MATI.
- `LogUnduhan.java` + `LogUnduhanActivity.java` (Task 14) — log
  unduhan: JSONL cap 200, entri `{id, slot, nama, url, state, sebab,
  ts}`; `DownloadListener` yang sudah ada dicatat (awal `mengunduh`
  → `selesai`/`gagal` lewat `DownloadManager.Query`); tombol "Log
  Unduhan" di Beranda. `blob:` TIDAK diimplementasi (keputusan plan
  — butuh hook fetch global yang terlalu invasif); URL `blob:` yang
  sampai ke listener dicatat `gagal` dengan sebab jujur.
- `Aktivitas.java` (Task 16) — grafik aktivitas 7 hari dari
  `activity.json` (ditulis `catatBuka` di `bukaAkun()`); label hari
  7–13 Des 2026 terverifikasi.
- Polish (Task 18) — wallpaper gradasi + tema Sistem + Grid/List +
  avatar kustom (SAF) + unduh avatar latar ke roster (`Roster.java`
  + field `avatarUrl`); wallpaper NONAKTIF saat tema gelap
  (perbaikan Task 18 r1 — kontras teks di bawah ambang WCAG bila
  gradasi terang dipakai di tema gelap).
- `CatatanRilis.java` + `Versi.java` + `build-apk.sh` — entri 1.7.0
  (aturan R23) dan versi 1.7.0 / kode 8.

## Verifikasi (MuMu, 7 Des 2026 — bukti `v170-*` di folder repo)

Semua skenario dijalankan dengan slot uji TANPA login (akun asli
Owner/cabang tidak pernah dipakai). JVM self-test dari source
diulang independen per task oleh koordinator/reviewer.

- Broadcast (Task 3–4): `KirimOtomatis` asersi JVM 56/56;
  `ProbeLoginTest` 10/10 + `BroadcastJobTest` 34/34.
  `v170-broadcast-layar` layar Broadcast; `v170-broadcast-slot`
  pemilih slot; `v170-broadcast-tanpa-izin` tanpa izin notifikasi;
  `v170-broadcast-hasil-login` hasil per slot tanpa login;
  `v170-broadcast-lanjutkan` tombol Lanjutkan.
- Bangunkan Semua (Task 6): `v170-bangunkan-beranda` tombol di
  Beranda; `v170-bangunkan-dua-akun` dua akun; `v170-bangunkan-izin`
  + `v170-bangunkan-izin2` alur minta izin; `v170-bangunkan-shade`
  shade notifikasi; `v170-bangunkan-tanpa-login` slot tanpa login;
  `v170-bangunkan-tolak` izin ditolak; `v170-bangunkan-tambah`
  tambah akun.
- Warm-cap (Task 8): JVM 31/31; `v170-sesi-*` (11 layar: awal,
  satu/dua sesi, cap, bersih, bel, tutup, ruang-tulis) +
  `hangat.json` dibaca sebagai root — korban prune = slot terlama
  yang tidak dikecualikan, slot ber-bel selamat.
- Probe cadangan (Task 10): JVM `DiagnostikTest` 25/25;
  `v170-diagnostik-red` tanpa tombol (RED); `v170-diagnostik-tombol`
  tombol di bawah blok kuota; `v170-diagnostik-kosong` layar jujur.
- Pengawas (Task 12): JVM `PengawasPesanTest` 45/45 + regresi
  `BangunkanTest` 11/11; `v170-pengawas-pengaturan` +
  `v170-pengawas-pengaturan-bawah` panel Notifikasi segmen Mati
  aktif (default MATI); `v170-pengawas-toggle-hidup` sesudah
  dinyalakan; `v170-pengawas-shade-mati` + `v170-pengawas-shade-hidup`
  shade "NO NOTIFICATIONS" di kedua kondisi;
  `v170-pengawas-red-pengaturan` RED. Chime diverifikasi byte-per-byte
  (MD5 `d2830bbdf2327b7eef9e6e01aeb74c15`, 0,600 dtk).
- Log unduhan (Task 14): JVM `LogUnduhanTest` 60/60;
  `v170-unduhan-beranda` tombol di bawah "Bangunkan Semua";
  `v170-unduhan-kosong` layar kosong jujur; `v170-unduhan-entri`
  entri seed `mengunduh` berubah live jadi `Gagal` + "Sebab: tidak
  diketahui" saat layar dibuka; `v170-unduhan-slot1` (+ `-bawah`,
  `-bawah2`) slot tanpa login tanpa tautan unduhan;
  `v170-unduhan-red-beranda` RED.
- Grafik 7 hari (Task 16): JVM `AktivitasTest` 49/49;
  `v170-aktivitas-awal` (+ `-bawah`) 7 angka 0 + garis dasar;
  `v170-aktivitas-satu` Sen = 1; `v170-aktivitas-dua` Sen = 2;
  `v170-aktivitas-red-beranda` RED.
- Polish (Task 18): JVM `PolishTest` 52/52;
  `v170-polish-wallpaper-panel` + `v170-polish-wallpaper-kartu` +
  `v170-polish-wallpaper-gradasi2` wallpaper; `v170-polish-grid` /
  `v170-polish-list` Grid/List; `v170-polish-pengaturan` +
  `v170-polish-red-pengaturan` panel Pengaturan; `v170-polish-avatar-kustom`
  + `v170-polish-saf-picker` foto kustom via SAF (ujung-ke-ujung);
  `v170-polish-kelola-avatar` + `v170-polish-red-kelola` kelola
  avatar; `v170-polish-gelap-wallpaper` +
  `v170-polish-gelap-wallpaper-pilih-akun` tema gelap + wallpaper:
  "Beranda" dan "Pilih Akun" terbaca di atas latar gelap tanpa
  gradasi (perbaikan r1); `v170-polish-terang-wallpaper-kontrol`
  kontrol terang: gradasi tampil lagi.
- Build akhir putaran ini: `./build-apk.sh` hijau 6/6, APK 387.333
  byte (naik dari 383.237 byte Task 18 — hanya selisih versi +
  entri changelog), badging versionCode='8' versionName='1.7.0'.

## Batas bukti (jujur)

- Kirim nyata ke akun login (`ok`) BELUM terbukti — semua bukti
  Broadcast di atas memakai slot tanpa login (hasil `login` /
  `no-composer` yang jujur). Uji lapangan Owner.
- Notifikasi nyata per akun login + ketuk membuka slot yang tepat +
  persistensi cooldown melewati restart BELUM terbukti live.
- Perilaku warm-cap nyata di lapangan (RAM turun, login awet sesudah
  `cool()`, log `[warm-cap]`) BELUM diobservasi; cookie login awet
  sesudah `cool()` masih utang.
- Tampilan nyata penanda "Cadangan · DOM" + apakah HTML
  `/subscriptions` benar-benar memuat panel Usage di halaman login
  BELUM terbukti.
- Pengawas/chime live BELUM terbukti; vonis Owner tertunda: prompt
  dari perangkat lain/Broadcast yang tidak dijawab Muse dalam
  ~2 menit akan event sekali (cuplikan ekor prompt) — mengikuti
  kalimat normatif brief secara harfiah, didokumentasikan di javadoc
  + laporan Task 12 beserta opsi perbaikannya.
- Log unduhan live BELUM terbukti ujung-ke-ujung: jalur tulis
  `onDownloadStart`, peralihan `mengunduh` → `selesai`, pemanggilan
  listener untuk `blob:`, tampilan 200 entri + tema gelap + EN —
  semua masih utang lapangan. Slot tanpa login menampilkan landing
  muse.ai TANPA tautan unduhan, sehingga langkah unduh-live
  dinyatakan GAGAL-TERBATAS sesuai skenario Task 14.
- Scrape avatar NYATA di akun login BELUM terbukti (skor/pemilih
  terbukti lewat tes + MuMu slot kosong).
- Angka kuota asli + titik hijau "Sudah login" tetap belum terbukti
  (utang uji lapangan Owner sejak v1.3.0, tidak berubah putaran ini).
- Impor SAF dan share sheet Ekspor (v1.6.0) tetap belum di-klik-tuntas
  di MuMu; transisi tema Sistem terang→gelap saat aplikasi hidup
  belum diobservasi live.

## Verifikasi akhir Task 20 (7–8 Des 2026)

- Suite desktop: `npm test` — **220 pass, 0 fail** (diulang dari
  sumber HEAD `54b3eed`, tanpa perubahan kode).
- Build ulang dari sumber yang sama: `./build-apk.sh` hijau 6/6, APK
  387.333 byte, badging versionCode='8' versionName='1.7.0',
  `apksigner verify` OK. **Catatan md5:** build ini TIDAK
  byte-reproducible — tiga build berurutan dari sumber identik
  menghasilkan tiga md5 berbeda (Task 19: `58ad086db533408e9fa97062a918daf3`;
  rebuild Task 20 pertama: `8f67b66617a78c0a8fa6084f0df5949c`;
  rebuild Task 20 kedua: `58fe6c6f2aa87fd10fe3379fdfce44f3`), ukuran
  tetap 387.333 byte. Penyebab yang paling mungkin: stempel waktu
  entri zip (`classes.dex`) yang ikut ke tanda tangan. APK yang
  disalin ke `~/workspace/your_files/Muse-Hub-Android-v1.7.0.apk`
  adalah rebuild kedua Task 20, md5
  `58fe6c6f2aa87fd10fe3379fdfce44f3` — md5 itulah yang berlaku untuk
  berkas kiriman, bukan md5 Task 19 di atas.
- Sapu MuMu regresi di APK final: **SEBAGIAN — TERHALANG PC.**
  APK final terinstal di MuMu (`Success: streamed 387333 bytes`,
  `versionName=1.7.0` terverifikasi via `dumpsys package`) dan
  Beranda kosong tampil benar sesudah `pm clear`
  (`v170-regresi-beranda-kosong.png`: tombol Ruang Obrolan,
  Broadcast, Bangunkan Semua, Log Unduhan, papan Stok Konten +
  Daftar Skill, Aktivitas 7 hari semua 0). Sesudah itu koneksi SSH
  ke PC Owner putus total (proxy CONNECT ditutup, dicoba ulang
  berkali-kali ±40 menit, terakhir 8 Des 00:11 JST) sehingga
  langkah Broadcast / Bangunkan / warm-cap / Ruang Obrolan /
  Papan di APK final TIDAK sempat dijalankan. Bukti per fitur
  tetap yang dari Task 4–18 di build v1.6.0/code 7; satu-satunya
  perubahan kode antara build itu dan final adalah angka versi +
  entri changelog (Task 19, commit `54b3eed`), jadi risiko
  regresi dinilai rendah — tapi sapu penuh di APK final tetap
  UTANG dan wajib diulang koordinator begitu PC kembali online,
  sebelum vonis akhir — **SUDAH DILAKUKAN 8 Des 2026 (sapu regresi
  penuh di bawah, utang LUNAS).** Roster MuMu saat putus tidak diketahui
  (skrip tambah akun sempat gagal `uiautomator dump` sebelum
  putus); MuMu WAJIB `pm clear` dulu sebelum sapu ulang.
  Yang TIDAK berubah: tidak ada login akun Muse mana pun selama
  verifikasi ini; semua utang uji lapangan di atas tetap utang
  Owner.

# Sapu regresi APK final v1.7.0 di MuMu (8 Des 2026 — utang Task 20 LUNAS)

Dilakukan 8 Des 2026, 07:02–08:11 JST, oleh Muci. APK final
`~/workspace/your_files/Muse-Hub-Android-v1.7.0.apk` (387.333 byte,
md5 `58fe6c6f2aa87fd10fe3379fdfce44f3`) di-scp ke PC lalu `install -r`
(Success: streamed 387333 bytes); dumpsys membuktikan versionCode=8 /
versionName=1.7.0. Seluruh skenario memakai 4 slot uji KOSONG (Uji,
UjiDua, UjiTiga, UjiEmpat) — tidak ada login akun Muse mana pun.

## Hasil per skenario (semua LOLOS)

1. **Beranda kosong sesudah pm clear** — tombol Ruang Obrolan,
   Broadcast, Bangunkan Semua, Log Unduhan; Papan Kerja (Stok Konten +
   Daftar Skill); Aktivitas 7 hari semua 0. Footer "Muse Hub v1.7.0 ·
   © 2026 Pican Dev by GegeVision". (`v170-regresi-01`, `-26`, `-27`)
2. **Broadcast** — layar lengkap (3 chip preset, 4 slot); chip "Cek
   Muse Talk" mengisi textarea verbatim `Cek Muse Talk ya, ada pesan
   baru di sana.`; Kirim nonaktif (enabled=false) saat 0 slot dipilih;
   kirim ke 2 slot kosong → job `job-1796681534769-4877`, keduanya
   `gagal/login`, ringkasan "Selesai — total 2 · terkirim 0 · gagal 2";
   `files/ruang/` tidak tercipta (room tidak tersentuh).
   (`v170-regresi-03`, `-04`)
3. **Bangunkan Semua** — izin notifikasi diminta sekali saat pertama
   buka Broadcast (dijawab ALLOW, importance=DEFAULT userSet=true);
   ketuk Bangunkan → 0 notifikasi (`dumpsys notification`
   NotificationRecord: 0; shade "NO NOTIFICATIONS"); `preferensi.json`
   bahkan tidak tercipta (cooldown tidak dikonsumsi). Toast "Tidak ada
   akun login…" tidak sempat tertangkap visual (latensi SSH > durasi
   toast) — hasil fungsionalnya identik dengan bukti Task 6
   (`v170-bangunkan-tanpa-login.png`). (`v170-regresi-05`, `-06`)
4. **Warm-cap** — 0 warm ("0 WebView terbuka"); buka slot 1–2 →
   hangat.json {1,2}; slot 3 → {1,2,3}; slot 4 → prune korban slot 1
   (terlama) → {2,3,4}; Tutup manual baris UjiDua → {3,4}; buka ulang
   slot 1 (korban) → {3,4,1} tanpa error; buka slot 2 → prune korban
   slot 3 → {4,1,2}; bel tertunda untuk slot 4 → buka slot 3 → korban
   slot 1 (bukan slot 4) → {4,2,3}, bel tetap terlihat:false. Seksi
   Sesi menampilkan baris "Warm di RAM • <durasi>" + Tutup per slot.
   (`v170-regresi-07`, `-08`, `-08b`, `-09`, `-09b`, `-11`)
5. **Ruang Obrolan + relay** — rantai penuh dua arah: R1 Uji
   "@UjiEmpat halo bel" → bel slot 4 (ronde 1); pita bel di jendela
   UjiEmpat dengan teks antar verbatim desktop + "Balas di Ruang";
   konteks balasan "Membalas bel dari Uji · Ronde 1" + catatan
   "UjiEmpat membuka bel dari Uji" (ditulis proses slot 4 —
   lintas-proses terbukti); R2 UjiEmpat "@Uji balas ronde dua" → bel
   slot 1 (ronde 2); R3 Uji "@UjiDua balas ronde tiga" → bel slot 2
   (ronde 3); R4 UjiDua "@UjiEmpat balas ronde empat" → DITOLAK: pesan
   tercatat dengan `"rantaiDitutup":true` + catatan "Rantai relay
   ditutup — batas 3 ronde tercapai." (muncul di gelembung DAN sebagai
   catatan umpan), tidak ada bel baru untuk slot 4.
   (`v170-regresi-10`, `-12`, `-13`, `-14`)
6. **Papan** — hub-data.json ASLI hub-sync (exported 07:27 JST, 67.361
   byte, 2 papan) didorong ke filesDir via adb push. Stok Konten: chip
   25 siap tayang · 0 sudah terjadwal · 0 menunggu ACC · 5 ditahan,
   "diperbarui hari ini 07.27 JST", chip video per channel. Microstock:
   chip 189 lulus QC · 51 antrean trace · 48 belum digenerate · 79
   antrean upload; keputusan ACC pada kw-9 (English Bulldog) → kartu
   "Tercatat — menunggu sinkron" + baris tercatat di
   hub-decisions-out.jsonl (`hd-mxdv9n3w-0`, microstock, kw-9, acc);
   lencana Microstock di Beranda turun 7 → 6. Daftar Skill: "254+
   skill terpasang, kebagi 5 kelompok", Video & Motion 30, Microstock
   10. (`v170-regresi-15`, `-16`, `-17`)
7. **Pengaturan + polish** — "Versi terpasang: v1.7.0"; tema Gelap
   diterapkan penuh (Pengaturan + Beranda, segmen Gelap aktif); tema
   kembali Terang; Bahasa English → "Settings" dst. lalu kembali ID;
   pengawas "Notifikasi pesan akun" Hidup → `notifikasiPesan:true` di
   preferensi.json lalu dikembalikan Mati (bawaan); saklar Grid → kartu
   2 kolom (tampilan:"grid"); wallpaper Gradasi 2 (gradasi biru muda,
   kartu tetap solid, teks terbaca); Log Unduhan "Belum ada unduhan";
   Diagnostik Slot 1 "Belum ada tangkapan probe untuk slot ini.";
   Aktivitas 7 hari naik 0 → 2 → 8 seiring sesi dibuka hari ini.
   (`v170-regresi-18` s.d. `-25`)
8. **Kebersihan + stabilitas** — logcat sepanjang sapu: nol FATAL /
   AndroidRuntime untuk musehub. Sesudah sapu: `pm clear` → Success,
   `files/` hilang, 0 proses musehub; buka ulang → Beranda kosong
   terang/ID. (`v170-regresi-27`)

## Catatan proses (bukan cacat produk)

- Dua kali aplikasi sempat keluar ke launcher MuMu karena skrip sapu
  menekan BACK saat sudah di Beranda (urutan perintah sapu, bukan
  crash) — proses tetap hidup, data utuh, dilanjutkan dengan `am start`
  biasa.
- Susunan Beranda v1.7.0 berubah dari v1.5.0: seksi "Pilih Akun" kini
  berada DI BAWAH Aktivitas 7 hari (dulu tepat di bawah tombol Ruang
  Obrolan). Bukan regresi — kartu tampil normal setelah gulir.
- Teks panel Sumber Data Papan menampilkan hitungan menunggu dari
  payload (7) walau 1 keputusan sudah tercatat; lencana Beranda yang
  menampilkan hitungan hidup (6). Perilaku ini sama dengan v1.6.0
  (`v160-09`), bukan perubahan.
- Toast Bangunkan tidak tertangkap visual kali ini (lihat butir 3 di
  atas); bukti fungsional lengkap.

## Yang tetap utang uji lapangan Owner (tidak berubah)

Broadcast `ok` end-to-end ke akun login, notifikasi Bangunkan nyata +
ketuk membuka slot yang tepat, persistensi cooldown melewati restart,
pengawas/chime live, angka kuota asli + titik hijau "Sudah login",
scrape avatar nyata, cookie login awet sesudah `cool()`, impor SAF +
share sheet Ekspor, transisi tema Sistem terang→gelap saat aplikasi
hidup.

Screenshot sapu ini: `v170-regresi-*.png` di repo root (31 berkas:
01–27, termasuk 05b, 08b, 09b, plus `v170-regresi-beranda-kosong.png`).
