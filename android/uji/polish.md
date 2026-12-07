# Skenario MuMu — Polish P2 Android: wallpaper, tema Sistem, Grid/List, avatar (Task 18)

Fitur: `Tema` mode SISTEM (baca `Configuration.uiMode` saat activity
dibuat; perubahan sistem ikut recreate otomatis Android karena
Main/Pengaturan tidak mendeklarasi `configChanges`) + pemilih
wallpaper (Bawaan + 5 gradasi orisinal XML) + saklar Grid/List di
Pengaturan + avatar custom per akun (SAF galeri -> salin ke
filesDir `avatar-slot<N>.*`, tampil bundar di kartu) + scrape avatar
dari halaman muse.ai (JS skor ala Task 17 -> `HubBridge.onAvatar(url)`
-> simpan URL di roster -> muat bitmap di thread latar + cache
berkas, tanpa library luar). Avatar bawaan pixel tetap default.
Prioritas tampil di kartu: foto custom > URL scrape > pixel-avatar.

Gerbang scrape avatar: hanya dari hostname `muse.ai` persis
(`isMuseAvatarUrl`); halaman login tidak dipindai (scan hanya jalan
bila login terbukti `ya`, lewat `sesudahLoginTerbukti`).

JANGAN login ke akun Muse mana pun selama skenario ini. Slot yang
dipakai adalah slot KOSONG (tanpa login) — hasil yang jujur di sana
adalah: pilihan tampil + tersimpan, wallpaper/Grid berubah, dan
tidak ada avatar scrape palsu dari halaman login. Avatar scrape
nyata + pilih avatar dari galeri di perangkat nyata adalah utang uji
lapangan Owner (SAF picker tidak bisa diotomasi dari luar emulator;
scan halaman login tidak jalan karena gerbang login `ya`).

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/res/drawable/wp_gradasi_*.xml` -> tidak ada.
2. `grep -c "sistem\|wallpaper\|tampilan" .../Preferensi.java` -> 0
   (kunci baru belum ada).
3. `grep -c "onAvatar\|SKRIP_PINDAT_AVATAR" .../AccountRuntime.java`
   -> 0 (scrape avatar belum ada).
4. `javac` atas `PolishTest` -> FAIL, "cannot find symbol": metode
   `Tema.gelapUntukTema`, `Preferensi.normalisasiTema` /
   `normalisasiWallpaper` / `normalisasiTampilan`,
   `AccountRuntime.isMuseAvatarUrl`, `MainActivity.namaBerkasAvatar`
   belum ada.
5. Skenario MuMu: APK HEAD (v1.6.0/code 7, terpasang di MuMu —
   `dumpsys package` memastikan `versionName=1.6.0`, instal ulang
   dari build HEAD sebelum cek) — dump hierarki layar Pengaturan
   menampilkan panel Tampilan dengan segmen Terang/Gelap saja,
   `grep -ciE "sistem|wallpaper|grid"` = 0; Beranda tidak punya
   saklar Grid/List; dialog kelola tekan-lama kartu hanya berisi
   "Ganti Nama" / "Ganti Warna Aksen" / "Hapus Akun" (tidak ada
   "Pilih foto avatar"). Bukti: `v170-polish-red-pengaturan.png`,
   `v170-polish-red-beranda.png`, `v170-polish-red-kelola.png`.
   Catatan: dump hierarki MuMu hanya memuat node yang tampak —
   kartu akun baru terlihat sesudah gulir ke bawah.

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `PolishTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDK=~/workspace/tools/android-sdk
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar:$SDD/json.jar" \
  -d /tmp/polish-test -sourcepath "$SRC:android/build/manual/gen" \
  $SRC/id/gegevision/musehub/Preferensi.java \
  $SRC/id/gegevision/musehub/Tema.java \
  $SRC/id/gegevision/musehub/AccountRuntime.java \
  $SRC/id/gegevision/musehub/MainActivity.java $SDD/PolishTest.java
java -cp "/tmp/polish-test:$SDD/json.jar:$SDK/platforms/android-34/android.jar" \
  PolishTest
```

`MainActivity` merujuk `Roster`/`StatusAkun`/`Slot`/`AccountActivity`/
`Bahasa` se-paket, jadi `javac` butuh `-sourcepath` ke sumber + `R.java`
hasil generate (`android/build/manual/gen` — diregenerasi tiap
`build-apk.sh`). Flag `-encoding UTF-8` wajib. Perintah `java` WAJIB
menaruh `json.jar` SEBELUM `android.jar`: `org.json` di `android.jar`
hanya stub.

Harus lolos semua (lihat `PolishTest.java` — SDD workspace):

- `Tema.gelapUntukTema("terang", true)` -> false; `("gelap", false)` ->
  true; `("sistem", true)` -> true; `("sistem", false)` -> false;
  `(null, true)` -> false; `("aneh", true)` -> false (bawaan terang).
- `Preferensi.normalisasiTema`: null/""/"TERANG"/"sistem"/"gelap" ->
  terang/terang/terang/sistem/gelap; yang lain -> terang.
- `Preferensi.normalisasiWallpaper`: -1 -> 0; 0 -> 0; 3 -> 3; 5 -> 5;
  6 -> 0; 99 -> 0.
- `Preferensi.normalisasiTampilan`: null/""/"GRID"/"grid"/"list" ->
  list/list/grid/grid/list; yang lain -> list.
- `AccountRuntime.isMuseAvatarUrl`: `https://muse.ai/avatar.png` ->
  true; `http://muse.ai/a.jpg` -> true; `https://cdn.muse.ai/a.png`,
  `https://muse.ai.evil.com/a.png`, `https://example.com/a.png`,
  `data:image/png;base64,AAA`, `/avatar.png`, `""`, null -> false.
- `MainActivity.namaBerkasAvatar(3, "image/jpeg")` ->
  `avatar-slot3.jpg`; `(3, "image/png")` -> `avatar-slot3.png`;
  `(3, "image/webp")` -> `avatar-slot3.webp`; `(3, "image/gif")` /
  `(3, null)` / `(3, "text/plain")` -> `avatar-slot3.jpg`.
- `MainActivity.berkasAvatarKustom(filesDir, slot)`: tanpa berkas ->
  null; dengan `avatar-slot2.png` -> berkas itu; `avatar-slot2.jpg`
  menang atas `.png` bila keduanya ada (urutan ekstensi).

### B. Uji JS scan avatar (Node, tanpa perangkat, tanpa login)

Ekstrak `SKRIP_PINDAT_AVATAR` dari `AccountRuntime.java` ke berkas
`.js` (skrip `ekstrak-avatar-js.py` di SDD), lalu:

```bash
node --check /tmp/avatar-scan.js
node .superpowers/sdd/2026-12-07-atm-musenatix/avatar-scan-test.js
```

Harus lolos: `node --check` bersih; dengan DOM tiruan (stub
`document.images`, `location.hostname='muse.ai'`,
`window.HubBridge.onAvatar` penangkap) — img header + bisa diklik +
kata "avatar" menang dan `onAvatar` dipanggil dengan URL-nya; img
tanpa sinyal tidak memanggil; hostname bukan muse.ai -> tidak ada
panggilan sama sekali.

### C. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap v1.6.0/code 7
(naik versi itu Task 19, bukan tugas ini). Verifikasi DEX: string
`SKRIP_PINDAT_AVATAR`, `onAvatar`, `wp_gradasi_`, `avatar-slot`
ada di `classes.dex`; 5 drawable `wp_gradasi_1..5` ada di APK
(`unzip -l` -> `res/*/wp_gradasi_*.xml` — aapt2 mengompilasi XML
drawable ke bentuk biner).

### D. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru (daemon
mati tiap sesi), lalu `adb -s 127.0.0.1:7555 install -r app-debug.apk`
(pakai `adb-mumu.sh` di SDD — connect + perintah dalam satu
pemanggilan ssh). Pastikan MuMu bersih: `pm clear
id.gegevision.musehub` dulu. Tambah 2 akun lewat "+ Tambah akun"
(nama bebas, dipakai live: "Uji" slot 1 dan "UjiDua" slot 2) —
JANGAN buka slotnya untuk login; biarkan tanpa login.

1. **Tema Sistem ada (3 pilihan):** buka Pengaturan -> panel
   Tampilan menampilkan segmen Terang / Gelap / Sistem, "Terang"
   yang aktif (bawaan). Ketuk "Sistem" -> layar dibangun ulang,
   "Sistem" aktif, `preferensi.json` memuat `"tema":"sistem"`.
   Screenshot `v170-polish-pengaturan.png`.
2. **Wallpaper 5 pilihan tampil:** di panel Tampilan yang sama,
   blok "Wallpaper Beranda" menampilkan 6 pilihan (Bawaan + Gradasi
   1..5) sebagai petak contoh. Ketuk "Gradasi 2" -> pilihan aktif
   berpindah, `preferensi.json` memuat `"wallpaper":2`. Kembali ke
   Beranda -> latar Beranda gradasi biru di belakang kartu (kartu
   tetap panel solid, teks terbaca).
   Screenshot `v170-polish-wallpaper-gradasi2.png` +
   `v170-polish-wallpaper-panel.png` (panel Pengaturan sesudah pilih).
   CATATAN Task 18 r1 (I1): gradasi hanya tampil saat tema
   teresolusi TERANG. Bila tema Gelap (atau Sistem yang resolving
   gelap), Beranda kembali ke `--bg` gelap walau `wallpaper` 1–5
   tersimpan — pilihan tidak hilang, gradasi tampil lagi begitu
   tema kembali terang. Lihat "Fix round 1 — I1" di akhir berkas.
3. **Grid/List mengubah susunan kartu:** di Pengaturan, blok
   "Tampilan kartu" menampilkan segmen Daftar / Grid, "Daftar" aktif
   (bawaan). Ketuk "Grid" -> `preferensi.json` memuat
   `"tampilan":"grid"`. Kembali ke Beranda -> dua kartu akun
   tersusun berdampingan 2 kolom (bukan menumpuk vertikal).
   Screenshot `v170-polish-grid.png`. Ketuk "Daftar" lagi ->
   kartu kembali menumpuk vertikal.
   Screenshot `v170-polish-list.png`.
4. **Avatar custom bisa dipilih (tanpa login):** di Beranda, tekan
   lama kartu "Uji" -> dialog kelola menampilkan "Pilih foto
   avatar". Ketuk itu -> pemilih berkas sistem (SAF) terbuka.
   Brief memperkirakan pemilih ini tidak bisa diotomasi dari luar
   emulator — ternyata BISA: ketuk satu gambar di galeri MuMu
   (`tapxy` ke tengah thumbnail) -> berkas tersalin ke
   `files/avatar-slot1.<ext>` -> kartu menampilkan foto bundar,
   bukan pixel-avatar. Screenshot dialog kelola
   `v170-polish-kelola-avatar.png`, pemilih
   `v170-polish-saf-picker.png`, kartu
   `v170-polish-avatar-kustom.png`.
5. **Tidak ada avatar scrape palsu dari halaman login:** buka slot 1
   (halaman login muse.ai tampil — JANGAN login), tunggu 2 putaran
   probe (±100 detik), tutup jendela akun. Cek berkas:
   `files/roster.json` tetap tanpa kunci `avatarUrl` untuk slot 1;
   tidak ada berkas `files/avatar-cache-slot1.*`.
   Screenshot `v170-polish-tanpa-avatar.png`.
6. **Kembali bawaan + bersih:** di Pengaturan pilih tema Terang,
   wallpaper Bawaan, tampilan Daftar; `pm clear`
   `id.gegevision.musehub` — roster, preferensi, dan cache avatar
   terhapus; tidak ada data akun tersisa.
7. **Room tidak tersentuh:** `room-threads.json` / antrean bel ruang
   tidak berubah selama skenario. Cek: folder `files/ruang/` tidak
   tercipta; tidak ada bel baru untuk slot uji.

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

### A. Self-test JVM `PolishTest`

`javac` + `java` sesuai perintah di atas: **45 LOLOS, 0 GAGAL**
(7 `gelapUntukTema`, 7 `normalisasiTema`, 6 `normalisasiWallpaper`,
6 `normalisasiTampilan`, 9 `isMuseAvatarUrl`, 6 `namaBerkasAvatar`,
4 `berkasAvatarKustom`). Sebelum implementasi, kompilasi yang sama
gagal dengan **45 error "cannot find symbol"** (RED).

### B. Uji JS scan avatar (Node)

`ekstrak-avatar-js.py` -> `/tmp/avatar-scan.js` (1.863 karakter);
`node --check` bersih; `avatar-scan-test.js`: **5 LOLOS, 0 GAGAL**
(avatar header+klik+"avatar" menang; tanpa sinyal -> diam; hostname
bukan muse.ai -> diam; `data:` diabaikan; URL sama tidak dilaporkan
dua kali).

### C. Build

`./build-apk.sh` hijau 6/6, apksigner verify lolos; APK tetap
v1.6.0/code 7. DEX memuat `SKRIP_PINDAT_AVATAR`, `onAvatar`,
`wp_gradasi_`, `avatar-slot`, `wallpaper`, `sistem`; `unzip -l`
memuat `res/drawable/wp_gradasi_1..5.xml`.

### D. Skenario MuMu (slot kosong, tanpa login)

- **Tema Sistem (3 pilihan):** panel Tampilan menampilkan segmen
  Terang / Gelap / Sistem, "Terang" aktif (bawaan). Ketuk "Sistem"
  -> layar dibangun ulang, `preferensi.json` =
  `{"gelap":false,"tema":"sistem","wallpaper":0,"tampilan":"list",...}`
  (`v170-polish-pengaturan.png`). Sistem MuMu saat itu terang,
  jadi tampilan tetap terang — resolusi Sistem-ke-gelap belum
  teramati live (lihat utang uji).
- **Wallpaper 5 pilihan tampil:** blok "Wallpaper Beranda"
  menampilkan Bawaan + Gradasi 1..5 (`v170-polish-wallpaper-panel.png`).
  Ketuk "Gradasi 2" -> `preferensi.json` `"wallpaper":2`; Beranda
  berlatar gradasi biru di belakang kartu, kartu tetap panel solid
  putih, teks terbaca (`v170-polish-wallpaper-gradasi2.png`,
  `v170-polish-wallpaper-kartu.png`).
- **Grid/List mengubah susunan kartu:** ketuk "Grid" ->
  `preferensi.json` `"tampilan":"grid"`; Beranda menampilkan dua
  kartu berdampingan 2 kolom (`v170-polish-grid.png`). Ketuk
  "Daftar" lagi -> kartu kembali menumpuk vertikal
  (`v170-polish-list.png`).
- **Avatar custom bisa dipilih (tanpa login) — TERNYATA BISA LIVE:**
  dialog kelola tekan-lama menampilkan "Pilih foto avatar"
  (`v170-polish-kelola-avatar.png`); ketuk itu -> pemilih berkas
  sistem (SAF) terbuka (`v170-polish-saf-picker.png`); ketuk satu
  gambar di galeri -> berkas tersalin ke
  `files/avatar-slot1.png` (1.470.385 byte) dan kartu "Uji"
  menampilkan foto bundar dipotong tengah, bukan pixel-avatar
  (`v170-polish-avatar-kustom.png`); kartu "UjiDua" tetap
  pixel-avatar. Jadi jalur SAF + salin + tampil terbukti
  ujung-ke-ujung di MuMu — lebih kuat dari perkiraan brief.
- **Tidak ada avatar scrape palsu dari halaman login:** slot 1
  dibuka (halaman login muse.ai, JANGAN login), status
  `{"login":"tidak","url":"https://muse.ai/"}`; sesudah 2+ putaran
  probe (±100 detik) dan jendela ditutup, `roster.json` tetap tanpa
  kunci `avatarUrl` untuk kedua slot; satu-satunya berkas avatar
  adalah `avatar-slot1.png` (foto custom, memang diharapkan);
  tidak ada `avatar-cache-slot*`.
- **Kembali bawaan + bersih:** tema Terang, wallpaper Bawaan,
  tampilan Daftar dipilih ulang -> `preferensi.json` kembali
  `{"tema":"terang","wallpaper":0,"tampilan":"list"}`; `pm clear`
  -> `Success`, `files/` hilang.
- **Room tidak tersentuh:** `files/ruang/` tidak tercipta selama
  skenario; tidak ada bel baru untuk slot uji.

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Avatar scrape nyata dari halaman muse.ai akun login (menyimpan
  `avatarUrl` + bitmap cache tampil di kartu): TIDAK ada login ke
  akun Muse mana pun selama pengerjaan (dilarang rencana). Yang
  terbukti: skor JS di halaman tiruan (Node), gerbang hostname
  (JVM), dan tidak ada scrape palsu dari halaman login (MuMu).
  Perlu uji lapangan Owner di perangkat login: buka akun -> tunggu
  1 putaran probe -> avatar tampil di kartu.
- Perubahan tema Sistem mengikuti perubahan sistem perangkat
  (terang -> gelap sistem saat aplikasi hidup): butuh mengubah tema
  sistem perangkat saat aplikasi hidup; di MuMu hanya dibuktikan
  pilihan "Sistem" tersimpan + berlaku saat activity dibuat (tema
  sistem MuMu saat itu terang, jadi tampilan tetap terang).
  Resolusi `gelapUntukTema("sistem", ...)` sendiri terbukti di JVM.
- "Hapus foto avatar" di dialog kelola: itemnya tampil kondisional
  (hanya bila ada avatar) dan kodenya mengikuti pola hapus yang
  sama, tapi kliknya belum dieksekusi live — foto custom slot uji
  dihapus lewat `pm clear` di akhir skenario, bukan lewat item itu.

## Fix round 1 — I1: wallpaper dimatikan saat tema gelap (7 Des 2026)

Perbaikan yang dipilih (dari 4 opsi brief): **opsi 4 — nonaktifkan
wallpaper saat hasil resolusi gelap**. Alasan: perubahan terkecil
(satu gerbang kondisi + satu fungsi murni `Tema.wallpaperAktif`),
tanpa aset baru, tanpa risiko ada teks di luar kartu yang terlewat
(opsi 3 butuh menyentuh tiap TextView), dan paling mudah dibuktikan
(screenshot gelap + terang). Pilihan wallpaper di `Preferensi`
TIDAK diubah — kembali terang, gradasi tampil lagi.

### Skenario MuMu tambahan (slot kosong, tanpa login)

1. `pm clear` -> tambah "Uji" slot 1, "UjiDua" slot 2 (tanpa login).
2. Pengaturan -> ketuk "Gelap" -> `preferensi.json`
   `{"gelap":true,"tema":"gelap","wallpaper":0,...}`.
3. Di panel Wallpaper ketuk "Gradasi 2" -> `preferensi.json`
   `{"gelap":true,"tema":"gelap","wallpaper":2,...}`.
4. Kembali ke Beranda -> latar BUKAN gradasi melainkan `--bg`
   gelap (`#17181D`); judul "Beranda" putih terang, subnote,
   label "PAPAN KERJA", dan kartu gelap semua terbaca.
   Screenshot `v170-polish-gelap-wallpaper.png`.
5. Gulir ke bawah -> "Pilih Akun" putih terang, kartu "Uji" /
   "UjiDua", kaki "Kapasitas 12 akun…" (MUT), judul + sub
   "Sesi & Memori" semua terbaca di atas latar gelap.
   Screenshot `v170-polish-gelap-wallpaper-pilih-akun.png`.
6. Kontrol positif (wallpaper tidak rusak): Pengaturan -> ketuk
   "Terang" -> `preferensi.json`
   `{"gelap":false,"tema":"terang","wallpaper":2,...}` (pilihan
   gradasi bertahan) -> Beranda berlatar gradasi biru lagi, teks
   terbaca. Screenshot `v170-polish-terang-wallpaper-kontrol.png`.
7. Bersih: `pm clear` -> `Success`, `files/` hilang.

### Hasil tes round 1

- Self-test JVM `PolishTest`: **52 LOLOS, 0 GAGAL** (45 lama +
  7 baru `Tema.wallpaperAktif`: bawaan+terang mati, gradasi
  2/5+terang aktif, gradasi 1/2+gelap mati, di luar rentang mati,
  negatif mati). Perintah sama seperti §A.
- Build `./build-apk.sh`: hijau 6/6, apksigner verify lolos; APK
  tetap v1.6.0/code 7, 383.237 byte (tanpa aset baru, ukuran sama).
