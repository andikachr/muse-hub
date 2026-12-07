# Skenario MuMu — Diagnostik probe kuota per slot (Task 10)

Fitur: `DiagnosticsActivity.java` (layar diagnostik per slot) +
`Diagnostik.java` (tulis/baca `diagnostik/slot<N>.json` atomik, cap
teks 24000 karakter) + bridge tangkapan lewat `onKuota` (skrip
pengamat menyimpan `window.__hubTangkapanTerakhir` dan `kirim()`
melampirkannya ke model — tanpa metode bridge baru, perubahan
`SKRIP_PENGAMAT` paling kecil) + tombol "Lihat diagnostik" di tiap
kartu slot Beranda (`MainActivity`).

Aturan yang diuji: bila berkas tangkapan belum ada, layar menampilkan
teks jujur verbatim "Belum ada tangkapan probe untuk slot ini." (bukan
teks kosong yang menyesatkan) + tombol tutup; bila ada, layar
menampilkan sumber (`aksi`/`dom`) + waktu tangkapan + teks mentah
monospace yang bisa digulir + tombol salin. JANGAN login ke akun Muse
mana pun selama skenario ini. Slot yang dipakai adalah slot KOSONG
(tanpa login). Tidak menyentuh room/relay. Jalur yang butuh login
(tangkapan `aksi`/`dom` dari halaman login) dibuktikan lewat
kegagalan jujur — berkas tidak ada — dan dicatat sebagai utang uji
lapangan Owner.

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/DiagnosticsActivity.java`
   → `No such file or directory`.
2. `ls android/app/src/main/java/id/gegevision/musehub/Diagnostik.java`
   → `No such file or directory`.
3. `grep -c "Lihat diagnostik\|diagLihat" .../MainActivity.java
   .../Bahasa.java` → 0 (tombol belum ada).
4. `grep -c "__hubTangkapanTerakhir" .../Kuota.java` → 0 (skrip
   pengamat belum menyimpan tangkapan).
5. `javac` atas `DiagnostikTest` → FAIL (kelas `Diagnostik` belum ada).
6. Skenario MuMu: Beranda APK v1.6.0/code 7 (build Task 9) tidak
   menampilkan tombol "Lihat diagnostik" di kartu slot 1 — buka slot 1
   lalu kembali ke Beranda tetap tidak ada tombolnya (bukti:
   `v170-diagnostik-red.png`).

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `DiagnostikTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDD/json.jar" -d /tmp/diagnostik-test \
  $SRC/id/gegevision/musehub/Diagnostik.java $SDD/DiagnostikTest.java
java -cp "/tmp/diagnostik-test:$SDD/json.jar" DiagnostikTest
```

`Diagnostik` murni (hanya `org.json` + `java.io`) — tidak butuh
`android.jar` sama sekali. `-encoding UTF-8` wajib (komentar sumber
memakai karakter non-ASCII). Diharapkan: **lolos semua, 0 gagal**
(cap 24000 karakter dipotong saat tulis; tulis atomik — berkas lama
utuh bila tulis gagal; baca kembali `{slot, ts, sumber, teks}`;
sumber selain `aksi`/`dom` ditolak; slot tidak valid ditolak).

### B. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap v1.6.0/code 7
(naik versi itu Task 19, bukan tugas ini).

### C. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru (daemon mati
tiap sesi — helper `.superpowers/sdd/2026-12-07-atm-musenatix/adb-mumu.sh`
melakukan connect + perintah dalam satu pemanggilan ssh), lalu
`adb -s 127.0.0.1:7555 install -r app-debug.apk`.
Pastikan MuMu bersih: `adb shell pm clear id.gegevision.musehub`.

Cara baca berkas perangkat: `adb shell` di MuMu berjalan sebagai root,
jadi baca langsung dengan `cat` — JANGAN pakai `run-as
id.gegevision.musehub` (gagal: paket tidak debuggable). Perintahnya,
via helper dari SDD workspace:

```bash
./adb-mumu.sh shell cat /data/data/id.gegevision.musehub/files/diagnostik/slot1.json
```

Bila `cat` mengembalikan "No such file or directory", berkasnya memang
belum tercipta — itu bukan error izin (bila bukan root, yang muncul
adalah "Permission denied").

Tambah 1 akun lewat "+ Tambah akun" (nama bebas, dipakai live: "Uji"
slot 1 — `adb shell input text` memotong spasi, jadi pakai nama tanpa
spasi) — JANGAN login; biarkan tanpa login. Buka slot = ketuk kartunya,
tunggu halaman muse.ai termuat, lalu kembali ke Beranda (tombol kembali
‹ / `adb shell input keyevent 4`).

1. **Tombol ada di tiap kartu slot:** Beranda menampilkan tombol
   "Lihat diagnostik" di bawah blok kuota pada kartu akun Uji.
   (`v170-diagnostik-tombol.png`)
2. **Layar jujur saat belum ada tangkapan:** ketuk "Lihat diagnostik"
   pada kartu Uji. Layar Diagnostik menampilkan judul + teks jujur
   verbatim "Belum ada tangkapan probe untuk slot ini." + tombol
   "Tutup". Berkas `files/diagnostik/slot1.json` TIDAK ada (cek dengan
   perintah `cat` sebagai root di atas — "No such file or directory").
   (`v170-diagnostik-kosong.png`)
3. **Tombol Tutup kembali ke Beranda:** ketuk "Tutup" di layar
   Diagnostik. Kembali ke Beranda; kartu Uji tetap ada; tidak ada
   crash, tidak ada FATAL di log (`adb logcat`).
4. **MuMu bersih sesudahnya:** `adb shell pm clear id.gegevision.musehub`
   — roster, status, dan data WebView terhapus (`files/` tidak ada
   lagi); tidak ada data akun tersisa.

Screenshot: `v170-diagnostik-*.png` di repo root.

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- `DiagnostikTest`: **25 lolos, 0 gagal** (JVM, tanpa perangkat).
  RED JVM dibuktikan dulu: `javac` gagal `file not found:
  Diagnostik.java` sebelum kelas ditulis.
- Build `./build-apk.sh` hijau 6/6; APK `app-debug.apk` 337.743 byte
  (sebelumnya 333.647). Verifikasi DEX: `DiagnosticsActivity`,
  `Diagnostik`, `__hubTangkapanTerakhir`, `Lihat diagnostik`,
  `Belum ada tangkapan probe untuk slot ini` semuanya ada. Versi tetap
  1.6.0/code 7 (Task 19).
- RED MuMu: Beranda APK Task 9 tidak punya tombol "Lihat diagnostik"
  di kartu Uji (`v170-diagnostik-red.png`); `files/diagnostik/` tidak
  ada; `ui.py list` tidak menemukan teks "diagnostik"/"Lihat".
- Langkah 1 (tombol ada): kartu Uji menampilkan "Lihat diagnostik"
  di bawah blok kuota (`v170-diagnostik-tombol.png`); `ui.py list`
  menemukannya sebagai TextView klik di (154,1044).
- Langkah 2 (layar jujur): ketuk tombol → layar "Diagnostik kuota —
  Slot 1" + teks verbatim "Belum ada tangkapan probe untuk slot ini."
  + tombol "Tutup" (`v170-diagnostik-kosong.png`); `cat
  .../files/diagnostik/slot1.json` → "No such file or directory".
- Langkah 3 (Tutup kembali): ketuk "Tutup" → kembali ke Beranda;
  kartu Uji + tombol "Lihat diagnostik" tetap ada; logcat proses
  utama: 0 FATAL.
- Langkah 4 (MuMu bersih): `pm clear id.gegevision.musehub` →
  `files/` tidak ada lagi; buka ulang → "Belum ada akun".

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Tangkapan `aksi`/`dom` yang sesungguhnya (sumber + waktu + teks
  mentah di layar Diagnostik, tombol Salin menyalin isi berkas) —
  TIDAK ada login ke akun Muse mana pun selama pengerjaan (dilarang
  rencana); jalur tulis `diagnostik/slot<N>.json` hanya terbukti di
  slot kosong lewat ketidakadaan berkas yang jujur. Utang uji lapangan
  Owner: buka slot yang sudah login, picu sinkron kuota, lalu buka
  Diagnostik dan pastikan sumber/waktu/teks tampil dan Salin bekerja.
- Cap 24000 karakter di perangkat — dibuktikan JVM (`DiagnostikTest`),
  bukan live.
