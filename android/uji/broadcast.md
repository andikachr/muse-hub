# Skenario MuMu — Broadcast ke semua akun (Task 4)

Fitur: `BroadcastActivity` + `BroadcastJob` + mode tersembunyi slot
(`android/app/src/main/java/id/gegevision/musehub/BroadcastActivity.java`,
`BroadcastJob.java`, wiring `AccountActivity`/`AccountRuntime`/`MainActivity`).
Broadcast membuka chat BARU di tiap akun (bukan thread room) — sama seperti
Musenatix; tidak menyentuh `room-threads.json` / antrean bel ruang.
JANGAN login ke akun Muse mana pun selama skenario ini. Slot yang dipakai
adalah slot KOSONG (tanpa login) — hasil yang jujur di sana adalah `login`.

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/BroadcastJob.java`
   → tidak ada (`No such file or directory`).
2. `grep -rn Broadcast android/app/src/main/java android/app/src/main/AndroidManifest.xml`
   → hanya komentar di `KirimOtomatis.java` ("Pemakai: Task 4 ...") — tidak ada
   activity, job, atau tombol Broadcast.
3. `grep -c kirimPesan android/app/src/main/java/id/gegevision/musehub/AccountRuntime.java`
   → 0 (belum ada `AccountRuntime.kirimPesan()`).
4. `javac` atas `BroadcastJobTest` → FAIL (kelas belum ada).
5. Skenario MuMu: tombol Broadcast belum ada di Beranda — tidak bisa dibuka.

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `BroadcastJob` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDK=~/workspace/tools/android-sdk
javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar:/tmp/broadcast-test/json.jar" \
  -d /tmp/broadcast-test \
  android/app/src/main/java/id/gegevision/musehub/BroadcastJob.java
javac -encoding UTF-8 -cp "/tmp/broadcast-test:$SDK/platforms/android-34/android.jar:/tmp/broadcast-test/json.jar" \
  -d /tmp/broadcast-test /tmp/broadcast-test/BroadcastJobTest.java
java -cp "/tmp/broadcast-test:/tmp/broadcast-test/json.jar:$SDK/platforms/android-34/android.jar" \
  BroadcastJobTest
```

Flag `-encoding UTF-8` wajib di kedua `javac`: komentar sumber memakai
karakter non-ASCII (—, §) dan encoding default di VM ini US-ASCII.
Perintah `java` WAJIB menaruh `json.jar` SEBELUM `android.jar`:
`org.json` di `android.jar` hanya stub (temuan I-1 Task 3).

Harus lolos semua (lihat `BroadcastJobTest.java` — `/tmp/broadcast-test/`):

- Job baru berstatus `menunggu` per slot; belum selesai; belum dibatalkan.
- Tulis hasil ok slot 1 + gagal `login` slot 2 → ringkasan
  `{total 2, ok 1, gagal 1}`; selesai sesudah semua terminal.
- Batal menandai sisa slot `dibatalkan` (yang sudah ok tetap ok);
  flag `cancelled` true; selesai.
- Serialisasi round-trip JSON sama (termasuk status/alasan/via per slot);
  berkas `job-<id>.json` ada; tidak ada `.tmp` tersisa (tulis atomik).
- Teks dipotong ke `MAX_TEXT = 2000`.
- `belumSelesai(dir)` hanya mengembalikan job yang belum selesai
  (untuk tombol Lanjutkan).
- Hasil untuk slot di luar target ditolak tanpa perubahan.
- `ProbeLoginTest` (8 asersi, `/tmp/broadcast-test/ProbeLoginTest.java`):
  `SKRIP_PROBE` memindai tombol + tautan, mengenali teks `log in` /
  `sign in`, dan `login` di hasil probe mencakup `loginBtn`; sinyal lama
  (URL login, input password, tombol Stop, composer) tetap ada.

### B. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap v1.6.0/code 7
(naik versi itu Task 19, bukan tugas ini).

### C. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru (daemon mati
tiap sesi), lalu `adb -s 127.0.0.1:7555 install -r app-debug.apk`.
Pastikan MuMu bersih: belum ada akun di roster. Tambah 2 akun lewat
"+ Tambah akun" (nama bebas, dipakai live: "Uji" slot 1 dan "UjiDua"
slot 2 — `adb shell input text` memotong spasi, jadi pakai nama tanpa
spasi) — JANGAN buka slotnya untuk login; biarkan tanpa login.

1. **Tombol ada:** Beranda menampilkan tombol "Broadcast". Ketuk →
   layar Broadcast terbuka (judul "Broadcast", textarea pesan, 3 chip
   preset, daftar slot, tombol Kirim + Batal).
2. **0 akun dipilih → Kirim nonaktif:** tanpa centang satu pun, tombol
   Kirim nonaktif (abu-abu / tidak bisa diketuk). Isi teks saja tidak
   mengaktifkannya.
3. **Chip preset:** ketuk chip "Cek Muse Talk" → textarea terisi verbatim
   `Cek Muse Talk ya, ada pesan baru di sana.` Chip "Lapor Progres" →
   `Lapor progres terakhir kamu di Muse Talk ya.` Chip "Cek Stok" →
   `Cek Stok Konten ya, ada yang nunggu ACC owner.`
4. **Kirim ke slot kosong → `login` per slot:** centang kedua slot,
   isi teks (atau pakai chip), ketuk Kirim. Progres berjalan `1/2` lalu
   `2/2`. Hasil per slot: `Gagal: login` untuk kedua slot (BUKAN ok,
   BUKAN crash, tidak ada pesan terkirim). Ringkasan: total 2, ok 0,
   gagal 2.
5. **Batal di tengah → sisa `dibatalkan`:** Jendela slot tampil di depan
   selama tiap kirim, jadi tombol Batal hanya terjangkau (a) sebelum
   activity slot muncul (proses dingin, <1 dtk — tidak bisa diandalkan)
   atau (b) di jeda ≤1 dtk antar-slot (poll BroadcastActivity tiap 1 dtk).
   Cara yang terbukti: jalankan Kirim, lalu pantau berkas job tiap ~300 ms
   sampai slot 1 terminal dan spam ketuk Batal (`input tap` ke koordinat
   tombol Batal, 12× selang 300 ms) — skrip PowerShell
   `.superpowers/sdd/2026-12-07-atm-musenatix/batal-test.ps1` melakukan
   ini. Hasil yang benar: slot yang sudah terminal MEMPERTAHANKAN
   hasilnya (mis. `gagal/login`), sisa slot `Dibatalkan`,
   `cancelled: true`. Catatan: percobaan pertama menunjukkan race —
   `batalkan()` memakai job di memori (tertinggal ≤1 dtk dari berkas)
   sehingga hasil `login` slot 1 sempat tertimpa `dibatalkan`; sudah
   diperbaiki (`batalkan()` baca ulang job dari berkas dulu) dan
   dibuktikan ulang live.
6. **Lanjutkan job:** buat job, matikan aplikasi di tengah jalan
   (tutup dari recent apps / `adb shell am force-stop`), buka lagi
   Broadcast → tombol "Lanjutkan" muncul untuk job yang belum selesai.
   Ketuk → job dilanjutkan dari slot yang belum terminal; hasil akhirnya
   tetap `login` per slot kosong. Skrip PowerShell
   `.superpowers/sdd/2026-12-07-atm-musenatix/lanjutkan-test.ps1`
   melakukan force-stop tepat saat slot 1 selesai + slot 2 `mengirim`.
7. **Room tidak tersentuh:** `room-threads.json` / antrean bel ruang tidak
   berubah selama Broadcast (Broadcast membuka chat baru, bukan thread
   room). Cek: folder `files/ruang/` bahkan tidak pernah tercipta selama
   semua run Broadcast; tidak ada bel baru untuk slot uji.
8. **MuMu bersih sesudahnya:** `adb shell pm clear id.gegevision.musehub`
   — roster, job, status, dan data WebView terhapus (`files/` tidak ada
   lagi); tidak ada data akun tersisa.

Screenshot: `v170-broadcast-*.png` di repo root (layar Broadcast,
hasil `login`, tombol Lanjutkan).

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- Run 1 (sebelum perbaikan probe): job `job-1796637094088-8609` →
  slot 1 + 2 `gagal/no-composer`. Penyebab: landing page muse.ai saat
  belum login (URL biasa `https://muse.ai/`, tanpa input password)
  menampilkan tombol "Log in" yang tidak dikenali `SKRIP_PROBE` lama.
  Bukti visual: `v170-broadcast-slot.png` (halaman slot: tombol
  "Log in", teks "Log in or create an account"). Perbaikan:
  `SKRIP_PROBE` kini juga mendeteksi tombol/tautan "Log in"/"Sign in"
  (`KirimOtomatis.java` + asersi `ProbeLoginTest`, 8/8).
- Run 2 (sesudah perbaikan): job `job-1796637463793-5611` → slot 1 + 2
  `gagal/login`; ringkasan "Selesai — total 2 · terkirim 0 · gagal 2"
  (`v170-broadcast-hasil-login.png`). Utang live Task 3 LUNAS.
- Batal: job `job-1796637882838-8039` → slot 1 `gagal/login`
  (dipertahankan), slot 2 `dibatalkan`, `cancelled: true`.
- Lanjutkan: job `job-1796637919239-3363` — force-stop saat slot 1
  `gagal/login` + slot 2 `mengirim`; buka ulang → tombol "Lanjutkan job
  yang belum selesai (1/2)" tampil (`v170-broadcast-lanjutkan.png`);
  sesudah Lanjutkan, slot 2 `gagal/login`, job selesai.
- Izin notifikasi: dialog muncul saat pertama buka Broadcast; jawab
  "DON'T ALLOW" → Broadcast tetap jalan, catatan "Izin notifikasi
  ditolak…" tampil (`v170-broadcast-tanpa-izin.png`). Catatan sempat
  tampil prematur selagi dialog masih terbuka — diperbaiki (catatan
  hanya sesudah `onRequestPermissionsResult` / migrasi dari sesi lama).
- Status prober slot sendiri (`files/status/slot<N>.json`) konsisten:
  `login: "tidak"`, URL `https://muse.ai/` untuk kedua slot kosong.

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Kirim nyata ke akun login (`ok` via `button`/`enter`) — TIDAK ada login
  ke akun Muse mana pun selama pengerjaan (dilarang rencana); utang uji
  lapangan Owner.
- `not-sent` palsu dari verify ketat (watch item M-2 Task 3: feed
  `indexOf(TEXT)` persis): bila skenario di atas melihat `not-sent` di
  slot yang seharusnya bisa kirim, periksa M-2 dulu sebelum mengubah
  apa pun. Di slot tanpa login, hasil yang benar adalah `login`, bukan
  `not-sent` — `not-sent` di sana berarti ada yang salah di jalur
  detect, bukan M-2.
