# Skenario MuMu — Grafik aktivitas 7 hari Android (Task 16)

Fitur: `Aktivitas` (murni: tambah hari, potong riwayat > 30 hari,
`tujuhBatang(peta, hariIni)` -> 7 batang; berkas `activity.json`
`{YYYY-MM-DD: n}` di filesDir, tulis atomik) + hitung di
`MainActivity.bukaAkun()` (satu sesi dibuka = +1 hari ini) + kartu
"Aktivitas 7 hari" di Beranda (7 batang vertikal, tinggi
proporsional, label hari singkat + angka, token `Tema`; batang 0
tetap tampil sebagai garis dasar, bukan hilang).

Arti grafik Android SENGAJA BERBEDA dari desktop (Task 15):
Android menghitung SESI DIBUKA per hari (titik hitung
`bukaAkun()`), BUKAN balasan. Balasan sudah dihitung Task 12,
jangan ganda — jangan samakan dengan grafik desktop (balasan
per hari). JANGAN login ke akun Muse mana pun selama skenario
ini. Slot yang dipakai adalah slot KOSONG (tanpa login).
Grafik dengan data sesi nyata adalah utang uji lapangan Owner.

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/Aktivitas.java`
   -> tidak ada.
2. `javac` atas `AktivitasTest` -> FAIL: kelas `Aktivitas` tidak
   ada (lihat bukti di laporan Task 16).
3. `grep -c "Aktivitas\|activity.json" .../MainActivity.java` -> 0
   (kartu + titik hitung belum ada).
4. Skenario MuMu: kartu "Aktivitas 7 hari" belum ada di Beranda
   APK HEAD (v1.6.0/code 7, terpasang di MuMu — `dumpsys package`
   memastikan `versionName=1.6.0`); dump hierarki Beranda tidak
   memuat teks "Aktivitas 7 hari"; bukti:
   `v170-aktivitas-red-beranda.png`.

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `AktivitasTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDK=~/workspace/tools/android-sdk
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar:$SDD/json.jar" \
  -d /tmp/aktivitas-test -sourcepath "$SRC" \
  $SRC/id/gegevision/musehub/Aktivitas.java $SDD/AktivitasTest.java
java -cp "/tmp/aktivitas-test:$SDD/json.jar:$SDK/platforms/android-34/android.jar" \
  AktivitasTest
```

Perintah `java` WAJIB menaruh `json.jar` SEBELUM `android.jar`:
`org.json` di `android.jar` hanya stub (temuan I-1 Task 3).
Flag `-encoding UTF-8` wajib: komentar sumber memakai karakter
non-ASCII. `Aktivitas` murni (tanpa impor Android) sehingga
tidak butuh stub kelas `R`.

Harus lolos semua (lihat `AktivitasTest.java` — SDD workspace):

- fixture `{2026-12-01:3, 2026-12-07:1}` per 7 Des -> 7 batang,
  pertama 3 (label Sel, 1 Des), hari kosong 2 Des = 0,
  terakhir 1 (label Sen, 7 Des). Koreksi aritmetika plan:
  batang pertama BUKAN 0 — 7 batang berakhir 7 Des = 1-7 Des.
- hari di luar jendela (30 Nov = 9) tidak muncul; total = 2.
- `tambahHari`: salinan baru, asal tidak diubah; hari baru = 1;
  tanggal tak valid tidak menambah.
- `potong` per 7 Des: 1 Nov dibuang (> 30 hari), 8 Nov (hari
  ke-30) + 7 Des disimpan; asal tidak diubah.
- label hari: 7 Des Sen, 1 Des Sel, 6 Des Min; tak valid -> "".
  `tujuhBatang` hariIni tak valid -> kosong; peta null -> 7
  batang semua 0.
- `catatBuka` + `baca`: round-trip berkas; dua kali hari yang
  sama -> 2, hari lain -> 1; `activity.json` ada; tidak ada
  `.tmp` tertinggal; `catatBuka` memotong riwayat lama di
  berkas (1 Okt hilang, 7 Des jadi 2).
- baca berkas korup -> peta kosong; entri cacat (kunci bukan
  tanggal / nilai negatif) dilewati, entri baik tetap terbaca.
- validasi: dir null / tanggal tak valid -> false; tanggal tak
  valid tidak membuat berkas dan tidak mengubah hitungan.

### B. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap
v1.6.0/code 7 (naik versi itu Task 19, bukan tugas ini).
Verifikasi DEX: string `Aktivitas`, `activity.json`, dan
`tujuhBatang` ada di `classes.dex`.

### C. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru
(daemon mati tiap sesi), lalu `adb -s 127.0.0.1:7555 install -r
app-debug.apk` (lewat helper `.superpowers/sdd/2026-12-07-atm-musenatix/adb-mumu.sh`).
Pastikan MuMu bersih: `pm clear id.gegevision.musehub` dulu
(supaya riwayat lama tidak ikut). Tambah 1 akun lewat
"+ Tambah akun" (nama bebas, dipakai live: "Uji" slot 1) —
JANGAN buka slotnya untuk login; biarkan tanpa login.

1. **Beranda awal -> 7 batang semua 0, jujur:** Beranda
   menampilkan kartu "Aktivitas 7 hari" dengan 7 batang
   (semua angka 0) + keterangan "Sesi dibuka per hari".
   Berkas `files/activity.json` BELUM tercipta (belum ada
   sesi dibuka = tidak ada berkas, bukan berkas berisi nol
   palsu). Screenshot `v170-aktivitas-awal.png`.
2. **Buka slot 1 -> hari ini = 1:** ketuk kartu slot 1
   (halaman login muse.ai tampil — JANGAN login), kembali ke
   Beranda. Kartu menampilkan hari ini (label hari ini,
   mis. Sen) = 1, enam hari lain tetap 0. Berkas
   `files/activity.json` memuat `{<hari-ini>: 1}`.
   Screenshot `v170-aktivitas-satu.png`.
3. **Buka lagi slot 1 -> hari ini = 2:** ketuk kartu slot 1
   lagi, kembali ke Beranda. Hari ini = 2 (sesi dibuka
   dihitung tiap buka, bukan sekali per hari).
   Screenshot `v170-aktivitas-dua.png`.
4. **Kembali bersih:** `pm clear id.gegevision.musehub` —
   roster, preferensi, status, dan `activity.json`
   terhapus; tidak ada data akun tersisa.
5. **Room tidak tersentuh:** `room-threads.json` / antrean bel
   ruang tidak berubah selama skenario. Cek: folder
   `files/ruang/` tidak tercipta; tidak ada bel baru untuk
   slot uji.

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- Beranda awal (slot 1 "Uji" sudah ditambah, belum pernah dibuka):
  kartu "Aktivitas 7 hari" tampil di bawah seksi Papan Kerja
  dengan 7 angka 0 + keterangan "Sesi dibuka per hari, tujuh
  hari terakhir."; sesudah digulir, 7 batang tampil sebagai
  garis dasar biru + label Sel Rab Kam Jum Sab Min Sen
  (1 Des = Selasa s.d. 7 Des = Senin — urutan benar).
  Berkas `files/activity.json` BELUM tercipta.
  Screenshot `v170-aktivitas-awal.png`,
  `v170-aktivitas-awal-bawah.png`.
- Buka slot 1 (halaman login muse.ai tampil — JANGAN login),
  kembali ke Beranda: hari ini (Sen) = 1, batang penuh biru,
  enam hari lain tetap 0. Berkas `files/activity.json` memuat
  `{"2026-12-07":1}`; tidak ada `activity.json.tmp` tertinggal.
  Screenshot `v170-aktivitas-satu.png`.
- Buka slot 1 sekali lagi, kembali ke Beranda: hari ini = 2
  (sesi dibuka dihitung tiap buka). Berkas memuat
  `{"2026-12-07":2}`. Screenshot `v170-aktivitas-dua.png`.
- Kembali bersih: `pm clear` -> `Success`, `files/` hilang.
- Room tidak tersentuh: `files/ruang/` tidak tercipta selama
  skenario; tidak ada bel baru untuk slot uji.

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Grafik dengan data sesi nyata lintas hari (batang bergeser
  saat ganti hari, riwayat > 30 hari terpotong di perangkat):
  belum diuji — butuh menunggu pergantian hari nyata.
  Logikanya terbukti di JVM.
- Tampilan kartu di tema gelap + bahasa Inggris: belum dilihat
  mata. String UI baru ini sengaja literal Indonesia
  (`Bahasa.java` di luar daftar file Step 5 brief); paritas
  EN adalah tindak lanjut satu file bila Owner memintanya.
  Label hari singkat (Sen/Sel/...) juga literal Indonesia
  di `Aktivitas.labelHari`.
- Hitung sesi dibuka untuk akun yang SUDAH login: tidak bisa
  dibuktikan tanpa login (larangan keras). Titik hitungnya
  (`bukaAkun()`) sama untuk slot login maupun kosong — yang
  terbukti live di sini adalah slot kosong.
