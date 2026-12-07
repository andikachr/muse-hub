# Skenario MuMu — Log unduhan Android (Task 14)

Fitur: `LogUnduhan` (murni JSONL + cap 200, berkas
`unduhan/log.jsonl`, entri `{id, slot, nama, url, state, sebab,
ts}`) + `LogUnduhanActivity` (layar log; kosong -> teks jujur
"Belum ada unduhan") + pencatatan di `DownloadListener` yang
sudah ada di `AccountRuntime` (awal `mengunduh` -> perbarui ke
`selesai`/`gagal` lewat `DownloadManager.Query` saat
`MainActivity.onResume()` dan saat layar log dibuka; bila query
tidak memberi sebab, sebab = `tidak diketahui`, bukan karangan)
+ tombol "Log Unduhan" di Beranda (di bawah "Bangunkan Semua").
JANGAN login ke akun Muse mana pun selama skenario ini. Slot
yang dipakai adalah slot KOSONG (tanpa login). Unduhan nyata
dari halaman login adalah utang uji lapangan Owner.

Keputusan blob (diambil di plan, dicatat di ledger
`progress.md`): `blob: tidak diimplementasi — butuh hook fetch
global yang terlalu invasif; DownloadManager saja`.
`WebViewClient.shouldInterceptRequest` TIDAK bisa membaca isi
blob — itu fakta, bukan yang diakali. Yang dilakukan langkah
ini: bila `DownloadListener` menerima URL `blob:`, entri
dicatat `gagal` dengan sebab jujur "skema blob: tidak didukung
DownloadManager" (DownloadManager hanya menerima http/https) —
isi blob TIDAK diunduh dan TIDAK ada jembatan
`HubBridge.onBlobChunk` (butuh hook `fetch` global, dilarang).
Apakah `DownloadListener` WebView ini terpanggil untuk unduhan
`blob:` belum terverifikasi live (butuh halaman uji yang tidak
bisa dimuat slot tanpa login / tanpa address bar) — utang uji
lapangan, lihat bagian bawah.

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/LogUnduhan.java`
   -> tidak ada.
2. `ls android/app/src/main/java/id/gegevision/musehub/LogUnduhanActivity.java`
   -> tidak ada.
3. `javac` atas `LogUnduhanTest` -> FAIL: kelas `LogUnduhan`
   tidak ada (lihat bukti di laporan Task 14).
4. Skenario MuMu: layar Log Unduhan belum ada di APK HEAD
   (v1.6.0/code 7, terpasang di MuMu — `dumpsys package`
   memastikan `versionName=1.6.0`): `am start -n
   id.gegevision.musehub/.LogUnduhanActivity` gagal
   ("Activity not started, unable to resolve Intent"); dump
   hierarki Beranda tidak memuat teks "Log Unduhan"; bukti:
   `v170-unduhan-red-beranda.png`.

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `LogUnduhanTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDK=~/workspace/tools/android-sdk
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar:$SDD/json.jar" \
  -d /tmp/logunduhan-test -sourcepath "$SRC" \
  $SRC/id/gegevision/musehub/LogUnduhan.java $SDD/LogUnduhanTest.java
java -cp "/tmp/logunduhan-test:$SDD/json.jar:$SDK/platforms/android-34/android.jar" \
  LogUnduhanTest
```

Perintah `java` WAJIB menaruh `json.jar` SEBELUM `android.jar`:
`org.json` di `android.jar` hanya stub (temuan I-1 Task 3).
Flag `-encoding UTF-8` wajib: komentar sumber memakai karakter
non-ASCII. `LogUnduhan` murni (tanpa impor Android) sehingga
tidak butuh stub kelas `R`.

Harus lolos semua (lihat `LogUnduhanTest.java` — SDD workspace):

- baca berkas belum ada -> daftar kosong, bukan null.
- round-trip: semua bidang entri sama sesudah tulis + baca.
- entri gagal menyimpan sebab (`ERROR_FILE_ERROR`).
- tambah 205 entri -> tersisa 200, terlama (id 1..5) dibuang,
  id 6 jadi yang terlama, id 205 ada, urutan kronologis.
- cap tepat 200 -> tetap 200.
- perbarui `mengunduh` -> `selesai` (sebab null);
  `mengunduh` -> `gagal` tanpa sebab -> sebab
  "tidak diketahui".
- entri terminal (`selesai`/`gagal`) tidak bisa diperbarui lagi;
  id tak dikenal -> false; state tujuan aneh -> false.
- `sebabDariKode`: 1001 `ERROR_FILE_ERROR`, 1002
  `ERROR_UNHANDLED_HTTP_CODE`, 1004 `ERROR_HTTP_DATA_ERROR`,
  1005 `ERROR_TOO_MANY_REDIRECTS`, 1006
  `ERROR_INSUFFICIENT_SPACE`, 1007 `ERROR_DEVICE_NOT_FOUND`,
  1008 `ERROR_CANNOT_RESUME`, 1009 `ERROR_BLOCKED`, 1000
  `ERROR_UNKNOWN`, -1 dan kode asing -> "tidak diketahui".
- validasi tambah: slot 0/13, state aneh, nama null, url
  kosong, ts 0, entri null ditolak; berkas tak tercipta.
- baris korup + entri cacat (state aneh) dilewati, entri baik
  tetap terbaca; tidak ada berkas `.tmp` tertinggal.

### B. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap
v1.6.0/code 7 (naik versi itu Task 19, bukan tugas ini).
Verifikasi DEX: string `LogUnduhan`, `log.jsonl`, dan
`segarkanStatusUnduhan` ada di `classes.dex`.

### C. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru
(daemon mati tiap sesi), lalu `adb -s 127.0.0.1:7555 install -r
app-debug.apk` (lewat helper `.superpowers/sdd/2026-12-07-atm-musenatix/adb-mumu.sh`).
Pastikan MuMu bersih: `pm clear id.gegevision.musehub` dulu
(supaya log lama tidak ikut). Tambah 1 akun lewat
"+ Tambah akun" (nama bebas, dipakai live: "Uji" slot 1) —
JANGAN buka slotnya untuk login; biarkan tanpa login.

1. **Tombol ada di Beranda:** Beranda menampilkan tombol
   "Log Unduhan" di bawah "Bangunkan Semua".
   Screenshot `v170-unduhan-beranda.png`.
2. **Layar kosong jujur:** ketuk "Log Unduhan" -> layar
   menampilkan "Belum ada unduhan" (bukan layar kosong / daftar
   palsu) + tombol Tutup. Berkas `files/unduhan/log.jsonl`
   TIDAK tercipta (tidak ada unduhan = tidak ada berkas).
   Screenshot `v170-unduhan-kosong.png`.
3. **Unduh berkas http biasa dari halaman uji (tanpa login):**
   buka slot 1 (halaman muse.ai tampil — JANGAN login). Bila
   halaman yang tampil memuat tautan unduhan berkas biasa
   (mis. tautan unduh aplikasi/dokumen), ketuk tautan itu dan
   biarkan DownloadManager bekerja. Kembali ke Beranda (status
   disegarkan di `onResume()`), buka Log Unduhan -> entri
   tercatat dengan nama berkas + `Slot 1` + state `selesai`
   (atau `mengunduh` bila masih berjalan — jujur sesuai
   keadaan). Screenshot `v170-unduhan-entri.png`. Cek berkas:
   `files/unduhan/log.jsonl` memuat entri `{id, slot, nama,
   url, state, sebab, ts}` yang cocok.
   - Bila halaman yang tampil TIDAK memuat tautan unduhan
     apa pun (slot WebView tidak punya address bar, jadi
     halaman uji lokal tidak bisa dimuat): langkah ini
     DITULIS GAGAL-TERBATAS, bukan pura-pura berhasil.
     Pengganti yang sah: tulis satu entri `mengunduhan`
     dengan id DownloadManager yang tidak ada ke
     `log.jsonl` sebagai root, buka Log Unduhan (render +
     refresh lewat query: id tak ditemukan ->
     `gagal`/`tidak diketahui`), dan catat di laporan bahwa
     jalur tulis `onDownloadStart` hanya terbukti di tingkat
     kode + kompilasi + DEX, belum dieksekusi live.
   - Bila DownloadManager menolak tanpa login: catat
     sebabnya di laporan (dari toast / entri `gagal`),
     bukan pura-pura berhasil.
4. **Kembali bersih:** `pm clear id.gegevision.musehub` —
   roster, preferensi, status, dan log unduhan terhapus;
   tidak ada data akun tersisa.
5. **Room tidak tersentuh:** `room-threads.json` / antrean bel
   ruang tidak berubah selama skenario. Cek: folder
   `files/ruang/` tidak tercipta; tidak ada bel baru untuk
   slot uji.

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- Tombol ada di Beranda: "Log Unduhan" tampil di bawah
  "Bangunkan Semua" (hierarki: 1 kemunculan;
  `v170-unduhan-beranda.png`).
- Layar kosong jujur: ketuk tombol -> "Belum ada unduhan" +
  tombol Tutup (`v170-unduhan-kosong.png`); folder
  `files/unduhan/` TIDAK tercipta (tidak ada unduhan = tidak
  ada berkas).
- Slot 1 "Uji" (tanpa login): halaman muse.ai tampil, JANGAN
  login. Halaman landing yang tampil TIDAK memuat tautan
  unduhan berkas apa pun (dua layar digulir: formulir login,
  "Learn more", seksi marketing "Every user receives their
  own cloud computer..." — tanpa tautan unduh;
  `v170-unduhan-slot1.png`, `v170-unduhan-slot1-bawah2.png`).
  Slot WebView tidak punya address bar, jadi halaman uji
  lokal tidak bisa dimuat — langkah C.3 DINYATAKAN
  GAGAL-TERBATAS sesuai skenario, bukan pura-pura berhasil.
- Pengganti yang sah (render + refresh): 3 entri ditulis
  sebagai root ke `files/unduhan/log.jsonl` — satu
  `mengunduh` id 42424242 (id DownloadManager yang tidak
  ada), satu `selesai`, satu `gagal` sebab
  `ERROR_FILE_ERROR`. Buka Log Unduhan -> ketiganya tampil
  terbaru di atas dengan lencana warna (Gagal merah, Selesai
  hijau) + "Sebab: ..." (`v170-unduhan-entri.png`). Isi
  berkas sesudah dibuka: entri 42424242 berubah
  `mengunduh` -> `gagal` + sebab `tidak diketahui`
  (query DownloadManager tak menemukan id itu) — jalur
  refresh `segarkanStatusUnduhan` + `perbarui` TERBUKTI
  live di perangkat. Hierarki layar memuat ketiga nama
  berkas + "tidak diketahui" + `ERROR_FILE_ERROR`, tanpa
  "Mengunduh" tersisa.
- Kembali bersih: `pm clear` -> `Success`, `files/` tidak
  ada lagi.
- Room tidak tersentuh: `files/ruang/` tidak tercipta selama
  skenario; tidak ada bel baru untuk slot uji.

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Unduhan nyata dari halaman muse.ai yang sudah login: belum
  diuji, sesuai aturan (dilarang login akun Muse mana pun dari
  sini). Yang perlu dicek Owner: unduh berkas dari satu akun,
  lalu buka Beranda -> Log Unduhan dan pastikan entri muncul
  dengan nama berkas, slot, dan status yang benar.
- Jalur tulis `onDownloadStart` -> `log.jsonl` ujung-ke-ujung
  di perangkat: hanya terbukti bila langkah C.3 di atas
  berhasil dieksekusi live; bila tidak, yang terbukti hanya
  kode + kompilasi + DEX + render/refresh dari berkas yang
  ditulis sebagai root.
- Apakah `DownloadListener` WebView terpanggil untuk unduhan
  `blob:` (tombol halaman yang membuat `URL.createObjectURL`
  lalu klik anchor `download`): belum teruji live — butuh
  halaman uji yang tidak bisa dimuat slot tanpa login.
  Konsekuensi yang sudah diputuskan: isi blob TIDAK diunduh
  (butuh hook `fetch` global yang dilarang); bila listener
  terpanggil, entri tercatat `gagal` dengan sebab jujur.
- Peralihan `mengunduh` -> `selesai` lewat query di
  `onResume()` untuk unduhan yang selesai di latar: hanya
  terbukti bila ada unduhan live; logika querynya terbukti
  di tingkat kode + refresh id-tak-dikenal -> `gagal` /
  "tidak diketahui".
- Tampilan layar log dengan banyak entri (200) + tema gelap +
  bahasa Inggris: belum dilihat mata. String UI baru ini
  sengaja literal Indonesia (di luar daftar file Step 5
  brief tidak ada `Bahasa.java`); paritas EN adalah tindak
  lanjut satu file bila Owner memintanya.
