# Skenario MuMu — warm-cap 3 + seksi Sesi (Task 8)

Fitur: `Hangat.java` (registri warm `hangat.json` + `pilihKorban` cap 3)
+ `AccountRuntime.cool()` (detach + `WebView.destroy()`, cookie tetap di
data directory) + intent COOL (`id.gegevision.musehub.COOL` +
`EXTRA_SLOT`) + seksi "Sesi & Memori" di Beranda (`MainActivity`) +
prune ke cap 3 saat kembali ke Beranda (`onResume`).

Aturan yang diuji: korban prune = terlama dulu, KECUALI slot yang
sedang dibuka / punya bel ruang tertunda / sedang dikirim Broadcast
(review focus 3 rencana). Slot yang di-cool tidak punya WebView lagi →
tidak ada snapshot → tidak ada notifikasi palsu (ruling pre-flight
Task 8 ↔ Task 12); baseline tetap di berkas status. Cookie login TIDAK
dihapus `cool()` — tidak ada pemanggilan `CookieManager.removeAllCookies`
di mana pun di jalur ini. JANGAN login ke akun Muse mana pun selama
skenario ini. Slot yang dipakai adalah slot KOSONG (tanpa login).
Tidak menyentuh `room-threads.json` / antrean bel room (kecuali bel
yang sengaja dibuat di langkah 7 untuk menguji pengecualian prune).

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/Hangat.java`
   → `No such file or directory`.
2. `grep -c "cool()\|ACTION_COOL" .../AccountRuntime.java
   .../AccountActivity.java` → 0 (tidak ada `cool()` / intent COOL).
3. `grep -c "Sesi & Memori\|sesiJudul" .../MainActivity.java
   .../Bahasa.java` → 0 (seksi Sesi belum ada).
4. `javac` atas `HangatTest` → FAIL (kelas `Hangat` belum ada).
5. Skenario MuMu: Beranda APK v1.6.0/code 7 (build Task 6) tidak
   menampilkan seksi "Sesi & Memori" — buka slot 1–2 lalu kembali ke
   Beranda tetap tidak ada daftar warm (bukti: `v170-sesi-red.png`).

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `HangatTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDD/json.jar" -d /tmp/hangat-test \
  $SRC/id/gegevision/musehub/Hangat.java $SDD/HangatTest.java
java -cp "/tmp/hangat-test:$SDD/json.jar" HangatTest
```

`Hangat` murni (hanya `org.json` + `java.io`) — tidak butuh
`android.jar` sama sekali. `-encoding UTF-8` wajib (komentar sumber
memakai karakter non-ASCII). Diharapkan: **31 lolos, 0 gagal** (cap 3
dari 5 warm → 2 korban terlama; aktif+pending tidak pernah jadi korban;
pengecualian boleh membuat hangat tetap di atas cap; round-trip JSON
`hangat.json` sama; `tandai`/`hapus`; durasi ID + EN).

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

Cara baca berkas perangkat (berlaku untuk semua langkah di bawah):
`adb shell` di MuMu berjalan sebagai root, jadi baca langsung dengan
`cat` — JANGAN pakai `run-as id.gegevision.musehub` (gagal: paket tidak
debuggable). Perintahnya, via helper dari SDD workspace:

```bash
./adb-mumu.sh shell cat /data/data/id.gegevision.musehub/files/hangat.json
```

Untuk berkas lain ganti nama berkasnya, mis.
`.../files/ruang/bel-slot1.json`, `.../files/ruang/pesan.jsonl`.
Untuk melihat isi folder: `./adb-mumu.sh shell ls
/data/data/id.gegevision.musehub/files/ruang/`. Bila `cat`
mengembalikan "No such file or directory", berkasnya memang belum
tercipta — itu bukan error izin (bila bukan root, yang muncul adalah
"Permission denied").
Tambah 4 akun lewat "+ Tambah akun" (nama bebas, dipakai live: "Uji"
slot 1, "UjiDua" slot 2, "UjiTiga" slot 3, "UjiEmpat" slot 4 —
`adb shell input text` memotong spasi, jadi pakai nama tanpa spasi) —
JANGAN login; biarkan tanpa login. Buka slot = ketuk kartunya, tunggu
halaman muse.ai termuat, lalu kembali ke Beranda (tombol kembali ‹ /
`adb shell input keyevent 4`).

1. **Seksi ada, 0 warm:** Beranda menampilkan judul "Sesi & Memori"
   + teks jujur verbatim "Menutup tab RAM melepaskan memori WebView
   tanpa menghapus cookie login akun." + teks "0 WebView terbuka".
   (`v170-sesi-nol.png`)
2. **1 warm:** buka slot 1 → kembali ke Beranda. Seksi Sesi menampilkan
   1 baris: nama "Uji" + "Warm di RAM • <durasi>" (durasi nyata dari
   `warmedAt`, mis. "0 dtk"/"1 mnt" — bukan angka karangan) + tombol
   "Tutup". Berkas `files/hangat.json` (baca dengan perintah `cat`
   sebagai root di atas) berisi 1 entri `{slot: 1, warmedAt: ...}`.
   (`v170-sesi-satu.png`)
3. **2 warm:** buka slot 2 → kembali. Seksi menampilkan 2 baris warm
   (Uji, UjiDua); `hangat.json` 2 entri (cek dengan perintah baca
   berkas di atas).
   (`v170-sesi-dua.png`)
4. **Tutup manual dari seksi Sesi:** ketuk "Tutup" pada baris Uji.
   Baris Uji hilang dari seksi (tinggal UjiDua); kartu akun Uji TETAP
   ada di roster Beranda (slot tidak terhapus); `hangat.json` tinggal
   1 entri (slot 2) — cek dengan perintah baca berkas di atas. Buka
   slot 1 lagi → warm lagi, halaman muse.ai termuat tanpa error.
   (`v170-sesi-tutup.png`)
5. **Warm-cap 3 (prune saat kembali ke Beranda):** buka slot 1, 2, 3, 4
   berurutan (masing-masing kembali dulu ke Beranda sebelum membuka
   berikutnya, supaya `warmedAt` berurutan). Sesudah membuka slot 4 dan
   kembali ke Beranda, prune berjalan: korban = terlama (slot 1) →
   seksi Sesi menampilkan 3 warm (UjiDua, UjiTiga, UjiEmpat);
   `hangat.json` 3 entri, slot 1 TIDAK ada (cek dengan perintah baca
   berkas di atas). Slot 1 tetap ada di roster
   dan bisa dibuka lagi (WebView dibuat ulang malas).
   (`v170-sesi-cap.png`)
6. **Buka-tutup ulang tidak error:** sesudah langkah 5, buka slot 1
   (korban prune) → halaman termuat; kembali → seksi menampilkan warm
   lagi (prune berikutnya mengorbankan yang terlama saat itu). Tidak ada
   crash, tidak ada "WebView sudah di-destroy" di log (`adb logcat`).
7. **Bel tertunda tidak pernah jadi korban (pengecualian prune):**
   Keadaan awal langkah ini: warm `{4,1,2}` (hasil langkah 6 — slot 4
   terlama, slot 2 terbaru). Dari Ruang Obrolan, tulis pesan sebagai
   UjiDua yang menyebut @Uji (bel untuk slot 1). Buka slot 3 (UjiTiga)
   — warm ke-4 — lalu kembali ke Beranda. Prune: slot 1 dikecualikan
   (bel tertunda) → korban = slot 4 (terlama yang tidak dikecualikan).
   Seksi menampilkan warm slot 1, 2, 3; `hangat.json` berisi `{1,2,3}`
   (cek dengan perintah baca berkas di atas) dan TIDAK berisi slot 4.
   Bel slot 1 tetap tertunda (pita bel masih muncul saat slot 1 dibuka
   — JANGAN ketuk Balas/Tutup bel selama langkah ini, supaya bel tetap
   tertunda).
   Aturan umum (berlaku untuk urutan buka apa pun, bukan hanya urutan
   di atas): korban = slot terlama di antara yang tidak dikecualikan;
   slot ber-bel tidak pernah jadi korban.
8. **Room tidak tersentuh:** `room-threads.json` tidak berubah selama
   langkah 1–6 (cool/prune tidak menulis ke berkas room); satu-satunya
   bel baru adalah bel yang sengaja dibuat di langkah 7. Cek: tidak ada
   bel baru untuk slot 2/3/4 — `./adb-mumu.sh shell ls
   /data/data/id.gegevision.musehub/files/ruang/` hanya menampilkan
   `bel-slot1.json` + `pesan.jsonl`, dan `cat` berkas
   `bel-slot2.json`/`bel-slot3.json`/`bel-slot4.json` mengembalikan
   "No such file or directory".
9. **MuMu bersih sesudahnya:** `adb shell pm clear id.gegevision.musehub`
   — roster, hangat, status, dan data WebView terhapus (`files/` tidak
   ada lagi); tidak ada data akun tersisa.

Screenshot: `v170-sesi-*.png` di repo root.

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- `HangatTest`: **31 lolos, 0 gagal** (JVM, tanpa perangkat).
- Build `./build-apk.sh` hijau 6/6; APK `app-debug.apk` 333.647 byte
  (sebelumnya 329.551). Verifikasi DEX: `Hangat`, `pilihKorban`,
  `formatDurasi`, `ACTION_COOL` / `id.gegevision.musehub.COOL`,
  `sesiJudul`, `Sesi & Memori`, `Warm di RAM`, `0 WebView terbuka`
  semuanya ada; `grep removeAllCookies` di sumber → 0 hasil (cookie
  tidak pernah dihapus). Versi tetap 1.6.0/code 7 (Task 19).
- RED MuMu: Beranda APK lama (Task 6) tidak punya seksi Sesi
  (`v170-sesi-red.png`).
- Langkah 1 (0 warm): judul "Sesi & Memori" + teks jujur verbatim +
  "0 WebView terbuka" (`v170-sesi-nol-bawah.png`).
- Langkah 2 (1 warm): buka Uji → `hangat.json`
  `{"warm":[{"slot":1,"warmedAt":1796641320392}]`; seksi menampilkan
  "Uji / Warm di RAM • 18 dtk" + Tutup (`v170-sesi-satu.png`).
  Kartu Uji: "Perlu login" (prober jujur, slot kosong).
- Langkah 3 (2 warm): buka UjiDua → `hangat.json` 2 entri; seksi
  "Warm di RAM • 2 mnt" (Uji) + "• 12 dtk" (UjiDua)
  (`v170-sesi-dua.png`).
- Langkah 4 (tutup manual): ketuk Tutup baris Uji → `hangat.json`
  tinggal slot 2; seksi tinggal "UjiDua / Warm di RAM • 1 mnt";
  roster tetap 4 akun; kartu Uji berubah jadi "Perlu login · data
  terakhir 20.02" (prober berhenti sesudah `cool()` — perilaku jujur
  StatusAkun, bukan cacat) (`v170-sesi-tutup.png`).
- Langkah 5 (warm-cap, run 1 — GAGAL, temuan live): sesudah buka
  slot 1–2, entri slot 2 hilang dari `hangat.json` padahal proses
  `:akun_slot2` masih hidup — prosesnya BEKU (`do_freezer_trap` di
  `ps`) sehingga heartbeat prober basi (> 3 menit) dan prune
  membersihkannya sebagai "basi". Perbaikan: `prosesSlotHidup()`
  kini juga mengecek proses berjalan via
  `ActivityManager.getRunningAppProcesses()` (proses beku tetap
  memegang WebView hangatnya di RAM). Rebuild + reinstall, uji ulang:
  buka UjiDua, UjiTiga, UjiEmpat, Uji → `hangat.json`
  `[{3,...},{4,...},{1,...}]` — korban = slot 2 (terlama);
  `hangat.json` 3 entri, cap terjaga. Status slot 2 berhenti di
  `ts` 1796641885777 (prober mati sesudah `cool()`); RSS proses slot 2
  ±24 MB lebih rendah dari slot lain (WebView sudah di-destroy,
  prosesnya sendiri tetap ter-cache) (`v170-sesi-cap.png`).
- Langkah 6 (buka-tutup ulang): buka UjiDua (korban prune) → WebView
  baru dibuat tanpa error; kembali → `hangat.json` `{4,1,2}`
  (korban berikutnya = slot 3, terlama saat itu). Logcat proses slot 2:
  tidak ada FATAL / `destroyed` / `IllegalState`.
- Langkah 7 (bel tidak jadi korban): pesan ruang dari UjiDua
  "@Uji halo bel" → dialog "Bel terkirim", jawab NANTI SAJA →
  `files/ruang/bel-slot1.json` ada (`terlihat: false`). Buka UjiTiga
  (warm ke-4) → prune: slot 1 DIKECUALIKAN, korban = slot 4 (terlama
  yang tidak dikecualikan). `hangat.json` `{1,2,3}`; seksi menampilkan
  "Uji • 7 mnt", "UjiDua • 5 mnt", "UjiTiga • 13 dtk"
  (`v170-sesi-bel.png`). Bel slot 1 tetap tertunda sesudah prune.
- Langkah 8 (room tidak tersentuh): `files/ruang/` hanya berisi
  `bel-slot1.json` + `pesan.jsonl` (yang sengaja dibuat langkah 7);
  tidak ada bel untuk slot 2/3/4; folder `broadcast/` bahkan tidak
  pernah tercipta selama semua run (tidak ada job Broadcast).
- Langkah 9 (MuMu bersih): `pm clear id.gegevision.musehub` → `files/`
  tidak ada lagi; 0 proses musehub; buka ulang → "Belum ada akun"
  (`v170-sesi-bersih.png`).
- Catatan proses beku (observasi, relevan Task 12): proses slot yang
  di-cache dibekukan Android — heartbeat prober berhenti sehingga
  kartu akun yang WebView-nya masih hangat pun tampil "data terakhir"
  (kuning) sesudah ±3 menit. Seksi Sesi tidak terpengaruh (membaca
  `hangat.json`, bukan heartbeat). Pengawas Task 12 perlu mengingat
  ini: slot hangat yang beku tidak menghasilkan snapshot baru.

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Cookie login awet sesudah `cool()` + buka ulang (slot login tetap
  login) — TIDAK ada login ke akun Muse mana pun selama pengerjaan
  (dilarang rencana); utang uji lapangan Owner. Jalur `cool()` hanya
  terbukti di slot kosong: WebView di-destroy, entri hangat hilang,
  slot bisa dibuka lagi tanpa error.
- Pengecualian Broadcast-mengirim dari prune — tidak bisa dibuat live
  tanpa Broadcast yang sedang berjalan di jendela prune; aturan
  dijaga `Hangat.pilihKorban` (kecuali) + guard `cool()` dan dibuktikan
  JVM (asersi kecuali pending) + review kode.
- Durasi warm yang panjang (jam) — live hanya terlihat "dtk"/"mnt";
  format jam dibuktikan JVM (`formatDurasi`).
