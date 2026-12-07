# Skenario MuMu — Bangunkan Semua via notifikasi sistem (Task 6)

Fitur: `Notifikasi.bangunkanSlot` / `bangunkanSemua` + tombol
"Bangunkan Semua" di Beranda (`MainActivity`) + kunci `wakeLastAt`
di `Preferensi` (cooldown 5 menit). Per slot login-`ya` satu
notifikasi sistem di kanal `acc_msgs` ("Akun Muse"): judul nama akun,
isi "Pesan baru di salah satu akun Muse" (netral, tanpa isi pesan);
ketuk notifikasi → buka slot itu (`SlotNAccount` + `EXTRA_SLOT`).
Slot `takjelas` / `tidak` dilewati + dicatat; akun muted
DIKECUALIKAN di desktop (Task 5) — di Android TIDAK ADA flag muted
di `Roster`/`StatusAkun` (dicek 7 Des 2026: grep `muted|bisu` di
`Roster.java`, `StatusAkun.java`, `Slot.java` → 0 hasil), jadi tidak
ada yang dikecualikan atas dasar itu; ini perbedaan platform, bukan
cacat. JANGAN login ke akun Muse mana pun selama skenario ini.
Slot yang dipakai adalah slot KOSONG (tanpa login) — hasil yang jujur
di sana adalah "tidak ada akun login yang bisa dibangunkan", 0
notifikasi. Tidak menyentuh `room-threads.json` / antrean bel ruang.

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/Notifikasi.java`
   → ADA (dibuat minimal di Task 4), tapi:
   `grep -c bangunkanSlot .../Notifikasi.java` → 0 (hanya javadoc
   "Yang BELUM ada ... bangunkanSlot / bangunkanSemua / pesanBaru").
2. `grep -c wakeLastAt .../Preferensi.java` → 0 (kunci belum ada).
3. `grep -c bangunkanSemua .../MainActivity.java` → 0 (tombol belum ada).
4. `javac` atas `BangunkanTest` → FAIL (metode `bolehBangunkan` /
   `idBangunkan` belum ada).
5. Skenario MuMu: tombol "Bangunkan Semua" belum ada di Beranda —
   tidak bisa diketuk.

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `BangunkanTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDK=~/workspace/tools/android-sdk
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar:$SDD/json.jar" \
  -d /tmp/bangunkan-test -sourcepath "$SRC:android/build/manual/gen" \
  $SRC/id/gegevision/musehub/Preferensi.java \
  $SRC/id/gegevision/musehub/Notifikasi.java $SDD/BangunkanTest.java
java -cp "/tmp/bangunkan-test:$SDD/json.jar:$SDK/platforms/android-34/android.jar" \
  BangunkanTest
```

`Notifikasi` kini merujuk `Roster`/`StatusAkun`/`Slot`/`AccountActivity`/
`Bahasa` se-paket, jadi `javac` butuh `-sourcepath` ke sumber + `R.java`
hasil generate (`android/build/manual/gen` — sudah ada dari build
sebelumnya; `build-apk.sh` meregenerasinya tiap build). Kompilasi hanya
dua berkas (pola Task 4) gagal: 10 error "package Roster does not
exist" dkk. — dibuktikan saat GREEN pertama.

Flag `-encoding UTF-8` wajib di kedua `javac`: komentar sumber memakai
karakter non-ASCII (—, §) dan encoding default di VM ini US-ASCII.
Perintah `java` WAJIB menaruh `json.jar` SEBELUM `android.jar`:
`org.json` di `android.jar` hanya stub (temuan I-1 Task 3).

Harus lolos semua (lihat `BangunkanTest.java` — SDD workspace):

- Cooldown (cermin tes desktop Task 5 `lib/wake-all.js`):
  `bolehBangunkan(1000, 1000+299999)` → false, sisa 1 ms;
  `bolehBangunkan(1000, 1000+300000)` → true;
  `bolehBangunkan(0, 5000)` → true (belum pernah = 0).
- Id notifikasi bangunkan unik per slot 1–12 dan di luar rentang id
  progres Broadcast (9100–9199): `idBangunkan(1) != idBangunkan(2)`,
  `idBangunkan(12) != idBangunkan(1)`, semua `>= 9200`.

### B. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap v1.6.0/code 7
(naik versi itu Task 19, bukan tugas ini). Verifikasi DEX: string
`bangunkanSlot`, `wakeLastAt`, dan `Pesan baru di salah satu akun Muse`
ada di `classes.dex`.

### C. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru (daemon mati
tiap sesi), lalu `adb -s 127.0.0.1:7555 install -r app-debug.apk`.
Pastikan MuMu bersih: belum ada akun di roster. Tambah 2 akun lewat
"+ Tambah akun" (nama bebas, dipakai live: "Uji" slot 1 dan "UjiDua"
slot 2 — `adb shell input text` memotong spasi, jadi pakai nama tanpa
spasi) — JANGAN buka slotnya untuk login; biarkan tanpa login.

1. **Tombol ada:** Beranda menampilkan tombol "Bangunkan Semua"
   (di bawah tombol Broadcast). Ketuk → dialog izin notifikasi muncul
   (bila belum pernah diputuskan — izin sudah pernah diputuskan di run
   Broadcast Task 4, maka dialog TIDAK muncul lagi dan langsung ke
   langkah 2; ini perilaku sistem, bukan cacat).
2. **Tanpa akun login → 0 notifikasi:** sesudah izin diputuskan,
   hasil "Tidak ada akun login yang bisa dibangunkan." tampil (toast/
   dialog). Cek shade notifikasi: 0 notifikasi dari Muse Hub. Cek
   `files/preferensi.json`: `wakeLastAt` tetap 0 / tidak berubah —
   cooldown TIDAK dikonsumsi bila tidak ada notifikasi yang terkirim
   (paritas desktop Task 5: `wakeLastAt` hanya ditulis bila
   `terkirim.length > 0`).
3. **Cooldown menahan tekan kedua — bila ada yang terkirim:**
   LANGKAH INI HANYA BERLAKU BILA ADA AKUN LOGIN (tidak ada di run
   ini — lihat "Yang TIDAK terverifikasi live"). Bila suatu saat ada
   akun login: tekan kedua dalam 5 menit → ditolak + tampil sisa
   waktu menit:detik ("Tunggu 4:59 lagi…"); tidak ada notifikasi baru.
4. **Izin ditolak = keterangan, bukan crash:** bila dialog izin dijawab
   "DON'T ALLOW" (hanya mungkin di instalasi segar — di run ini izin
   sudah diputuskan ALLOW/DENY di Task 4, jadi langkah ini dilewati):
   ketuk tombol → keterangan "Izin notifikasi ditolak…" tampil,
   aplikasi tidak crash, 0 notifikasi, `wakeLastAt` tidak berubah.
5. **Room tidak tersentuh:** `room-threads.json` / antrean bel ruang tidak
   berubah selama Bangunkan Semua. Cek: folder `files/ruang/` tidak
   tercipta; tidak ada bel baru untuk slot uji.
6. **MuMu bersih sesudahnya:** `adb shell pm clear id.gegevision.musehub`
   — roster, preferensi, status, dan data WebView terhapus (`files/`
   tidak ada lagi); tidak ada data akun tersisa.

Screenshot: `v170-bangunkan-*.png` di repo root (tombol Beranda,
hasil "tidak ada akun login", shade 0 notifikasi).

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- Tombol "Bangunkan Semua" ada di Beranda, di bawah tombol Broadcast
  (`v170-bangunkan-beranda.png`). Akun uji "Uji" slot 1 + "UjiDua"
  slot 2 ditambah lewat "+ Tambah akun"; keduanya `pernahDibuka: false`
  (roster.json), tidak pernah dibuka/login.
- Ketuk pertama → dialog izin "Allow Muse Hub to send you
  notifications?" muncul (`v170-bangunkan-izin.png`). Dijawab
  "DON'T ALLOW" → toast "Izin notifikasi ditolak — tidak ada
  notifikasi bangunkan yang dikirim. Nyalakan izin notifikasi aplikasi
  ini di Pengaturan perangkat bila menginginkannya."
  (`v170-bangunkan-tolak.png`); tidak crash; `dumpsys notification` →
  `importance=NONE userSet=true`.
- Ketuk kedua → dialog izin muncul LAGI (tolak pertama tidak memblokir
  tanya ulang). Dijawab "ALLOW" → toast "Tidak ada akun login yang
  bisa dibangunkan." (`v170-bangunkan-tanpa-login.png`).
- 0 notifikasi: `dumpsys notification` → `NotificationRecord: 0` untuk
  Muse Hub; shade notifikasi tampil "NO NOTIFICATIONS"
  (`v170-bangunkan-shade.png`).
- Cooldown TIDAK dikonsumsi: `files/preferensi.json` bahkan tidak
  tercipta (tidak ada `simpan()` yang terpanggil — wajar: tidak ada
  notifikasi terkirim, `wakeLastAt` tetap 0 bawaan). Kedua slot
  dilewati dengan alasan `takjelas` (tidak ada berkas
  `files/status/slot<N>.json` — slot belum pernah dibuka, jadi
  `StatusAkun.baca` mengembalikan `takjelas`).
- Room tidak tersentuh: `files/ruang/` tidak ada; `files/` hanya berisi
  `roster.json`.
- MuMu bersih sesudahnya: `pm clear` → `Success`, `files/` tidak ada lagi.

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Notifikasi nyata per akun login + ketuk notifikasi membuka slot yang
  tepat — TIDAK ada login ke akun Muse mana pun selama pengerjaan
  (dilarang rencana); utang uji lapangan Owner. Jalur kirim notifikasi
  baru terbukti di tingkat kode + kompilasi + DEX, belum dieksekusi di
  perangkat login.
- Cooldown menahan tekan kedua (langkah C.3) — tidak bisa dibuktikan
  tanpa akun login, karena `wakeLastAt` hanya ditulis bila minimal satu
  notifikasi terkirim. Logika cooldownnya terbukti di JVM
  (`BangunkanTest`), bukan live.
- Jalur tolak izin (langkah C.4) — izin sudah diputuskan di instalasi
  yang sama saat Task 4, jadi dialog tidak muncul lagi di run ini;
  perilaku tolak hanya terbukti di kode (`izinAda` + keterangan UI),
  bukan lewat dialog live di Task 6.
