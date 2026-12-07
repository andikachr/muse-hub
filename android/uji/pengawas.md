# Skenario MuMu — Pengawas pesan baru + chime (Task 12)

Fitur: `PengawasPesan` (logika murni: baseline vs sampel -> event;
event bila tumbuh >= 20 karakter lalu stabil 3 sampel berturut-turut,
cermin `lib/reply-detector.js` yang diadaptasi ke kadensi probe
Android 45 detik) + `chime.wav` (sintesis Python, dua nada sinus
880 Hz -> 1320 Hz, ±0,6 dtk) + evaluasi snapshot feed di
`AccountRuntime` (tiap putaran probe 45 dtk + saat `onPageFinished`,
hanya bila login `ya`) + `Notifikasi.pesanBaru(slot, nama, snippet)`
+ toggle "Notifikasi pesan akun" di Pengaturan (default MATI, sama
seperti Musenatix) + cooldown 5 menit per slot (`Preferensi`).

Gerbang notifikasi (semua harus lolos): event dari pengawas DAN
jendela akun tidak sedang tampil (`host == null`) DAN toggle aktif
DAN cooldown slot lewat. Notifikasi: judul nama akun, isi cuplikan
balasan (maks. 140 karakter), ketuk -> buka slot itu; disertai bunyi
chime dari `res/raw/chime.wav`. JANGAN login ke akun Muse mana pun
selama skenario ini. Slot yang dipakai adalah slot KOSONG (tanpa
login) — hasil yang jujur di sana adalah "tidak ada notifikasi
palsu". Tidak menyentuh `room-threads.json` / antrean bel ruang.
Notifikasi pesan nyata + chime nyata adalah utang uji lapangan
Owner (butuh akun login).

## RED (sebelum implementasi — dibuktikan 7 Des 2026)

1. `ls android/app/src/main/java/id/gegevision/musehub/PengawasPesan.java`
   -> tidak ada.
2. `ls android/app/src/main/res/raw/chime.wav android/tools/buat-chime.py`
   -> tidak ada.
3. `grep -c "notifikasiPesan" .../PengaturanActivity.java
   .../Preferensi.java` -> 0 (toggle belum ada).
4. `javac` atas `PengawasPesanTest` -> FAIL, 52 error
   "cannot find symbol": kelas `PengawasPesan` tidak ada, metode
   `Preferensi.bolehPesan` / `Notifikasi.idPesanBaru` / konstanta
   `PESAN_COOLDOWN_MS` tidak ada.
5. Skenario MuMu: panel "Notifikasi pesan akun" belum ada di
   Pengaturan APK HEAD (v1.6.0/code 7, terpasang di MuMu —
   `dumpsys package` memastikan `versionName=1.6.0`) — dump
   hierarki layar Pengaturan hanya menampilkan panel Pembaruan /
   Tampilan / Bahasa, `grep -i "notifikasi|pesan akun"` kosong;
   bukti: `v170-pengawas-red-pengaturan.png`.

## GREEN yang diharapkan (sesudah implementasi)

### A. Self-test JVM `PengawasPesanTest` (tanpa perangkat, tanpa login)

Jalankan dari repo root, sesudah JDK tersedia
(`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

```bash
SDK=~/workspace/tools/android-sdk
SDD=.superpowers/sdd/2026-12-07-atm-musenatix
SRC=android/app/src/main/java
javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar:$SDD/json.jar" \
  -d /tmp/pengawas-test -sourcepath "$SRC:android/build/manual/gen" \
  $SRC/id/gegevision/musehub/Preferensi.java \
  $SRC/id/gegevision/musehub/Notifikasi.java \
  $SRC/id/gegevision/musehub/PengawasPesan.java $SDD/PengawasPesanTest.java
java -cp "/tmp/pengawas-test:$SDD/json.jar:$SDK/platforms/android-34/android.jar" \
  PengawasPesanTest
```

`Notifikasi` merujuk `Roster`/`StatusAkun`/`Slot`/`AccountActivity`/
`Bahasa` se-paket, jadi `javac` butuh `-sourcepath` ke sumber + `R.java`
hasil generate (`android/build/manual/gen` — sudah ada dari build
sebelumnya; `build-apk.sh` meregenerasinya tiap build). Flag
`-encoding UTF-8` wajib: komentar sumber memakai karakter non-ASCII.
Perintah `java` WAJIB menaruh `json.jar` SEBELUM `android.jar`:
`org.json` di `android.jar` hanya stub (temuan I-1 Task 3).

Harus lolos semua (lihat `PengawasPesanTest.java` — SDD workspace):

- baseline "abc" -> sampel "abc" = null; sampel pertama diadopsi diam-diam.
- tumbuh +30 lalu stabil 3x = event, snippet = ekor sampel; tidak dobel.
- sampel tanpa feed (-1) = null, baseline tidak rusak (panjang/ekor/
  streak tetap; tumbuh sesudah -1 tetap diukur dari baseline lama).
- streak tumbuh 3x -> menjawab; stabil 3x saat menjawab = event.
- Stop hadir -> menjawab; Stop hilang = event (jalur cepat).
- Stop hadir + stabil tanpa tumbuh = null (jeda latensi agen).
- teks menyusut = reset, bukan event; stabil sesudah reset = null.
- baseline kosong + sampel 500 karakter = null (adopsi diam-diam).
- -1 di tengah menjawab tidak merusak streak stabil (event tetap
  datang di stabil ke-3).
- baseline JSON pulang-pergi (persistensi berkas status).
- cooldown pesan: `bolehPesan(1000, 1000+299999)` -> false, sisa 1 ms;
  `bolehPesan(1000, 1000+300000)` -> true; `bolehPesan(0, 5000)` ->
  true (belum pernah = 0); `PESAN_COOLDOWN_MS` = 300000.
- id notifikasi pesan baru unik per slot 1-12 dan di luar rentang id
  progres Broadcast (9100-9199) dan bangunkan (9200-9212).

### B. Build

```bash
cd android && ./build-apk.sh
```

Harus hijau (6/6 tahap, apksigner verify lolos); APK tetap v1.6.0/code 7
(naik versi itu Task 19, bukan tugas ini). Verifikasi DEX: string
`SKRIP_SNAPSHOT_FEED`, `pesanBaru`, dan `notifikasiPesan` ada di
`classes.dex`; `chime.wav` ada di APK (`unzip -l` ->
`res/.../chime.wav` atau entri raw).

### C. Skenario MuMu (slot kosong, tanpa login)

Persiapan: `adb connect 127.0.0.1:7555` di tiap sesi SSH baru (daemon mati
tiap sesi), lalu `adb -s 127.0.0.1:7555 install -r app-debug.apk`.
Pastikan MuMu bersih: belum ada akun di roster. Tambah 2 akun lewat
"+ Tambah akun" (nama bebas, dipakai live: "Uji" slot 1 dan "UjiDua"
slot 2 — `adb shell input text` memotong spasi, jadi pakai nama tanpa
spasi) — JANGAN buka slotnya untuk login; biarkan tanpa login.

1. **Toggle ada + default MATI:** buka Pengaturan -> panel
   "Notifikasi pesan akun" tampil, pilihan "Mati" yang aktif.
   Screenshot `v170-pengawas-pengaturan.png`.
2. **Toggle mati (default) -> tidak ada notifikasi:** biarkan toggle
   MATI. Buka slot 1 (halaman login muse.ai tampil — JANGAN login),
   tunggu 2 putaran probe (±100 detik), tutup jendela akun, tunggu
   1 putaran lagi. Cek shade notifikasi: 0 notifikasi dari Muse Hub.
   Cek berkas: `files/status/pengawas-slot1.json` TIDAK tercipta
   (snapshot hanya dievaluasi bila login `ya`).
   Screenshot shade `v170-pengawas-shade-mati.png`.
3. **Toggle hidup + slot tanpa login -> tidak ada notifikasi palsu:**
   nyalakan toggle ("Hidup"), kembali ke Beranda. Buka slot 2
   (halaman login — JANGAN login), tunggu 2 putaran probe, tutup
   jendela, tunggu 1 putaran lagi. Cek shade: 0 notifikasi.
   Cek berkas: `files/status/pengawas-slot2.json` TIDAK tercipta;
   `files/preferensi.json` memuat `"notifikasiPesan":true`.
   Screenshot shade `v170-pengawas-shade-hidup.png` +
   Pengaturan `v170-pengawas-toggle-hidup.png`.
4. **Kembali MATI + bersih:** matikan toggle lagi, `pm clear`
   `id.gegevision.musehub` — roster, preferensi, status, dan data
   WebView terhapus; tidak ada data akun tersisa.
5. **Room tidak tersentuh:** `room-threads.json` / antrean bel ruang
   tidak berubah selama skenario. Cek: folder `files/ruang/` tidak
   tercipta; tidak ada bel baru untuk slot uji.

## Hasil live (7 Des 2026, APK v1.6.0/code 7 — build terakhir)

- Toggle ada + default MATI: panel "Notifikasi" tampil di Pengaturan
  (sesudah Bahasa, sebelum Sumber Data Papan), label "Notifikasi
  pesan akun", segmen "Mati" aktif (biru) / "Hidup" — default MATI
  terbukti visual (`v170-pengawas-pengaturan.png`,
  `v170-pengawas-pengaturan-bawah.png`).
- Toggle MATI (slot 1 "Uji", tanpa login): slot dibuka (halaman login
  muse.ai, JANGAN login), 2+ putaran probe berjalan (status
  `{"login":"tidak","url":"https://muse.ai/"}`), jendela ditutup,
  1 putaran lagi. Shade: "NO NOTIFICATIONS"
  (`v170-pengawas-shade-mati.png`); `dumpsys notification` ->
  `key='id.gegevision.musehub', numPostedByApp=0`;
  `files/status/pengawas-slot1.json` TIDAK tercipta (snapshot hanya
  dievaluasi bila login `ya`).
- Toggle HIDUP (slot 2 "UjiDua", tanpa login): ketuk "Hidup" ->
  segmen "Hidup" aktif (biru), `preferensi.json` =
  `{"gelap":false,"bahasa":"id","wakeLastAt":0,"notifikasiPesan":true}`
  (`v170-pengawas-toggle-hidup.png`). Slot dibuka (halaman login),
  2+ putaran probe, ditutup, 1 putaran lagi. Shade: "NO NOTIFICATIONS"
  (`v170-pengawas-shade-hidup.png`); `dumpsys notification` ->
  `key='id.gegevision.musehub', numPostedByApp=0` (angka `numPostedByApp=2`
  yang sempat muncul di grep kasar adalah catatan aplikasi lain /
  `__global`, bukan Muse Hub — dicek ulang dengan grep per-key);
  `files/status/pengawas-slot2.json` TIDAK tercipta;
  `preferensi.json` tetap `"notifikasiPesan":true`, `wakeLastAt` 0.
- Kembali MATI + bersih: ketuk "Mati" -> `preferensi.json`
  `"notifikasiPesan":false`; `pm clear` -> `Success`, `files/`
  tidak ada lagi.
- Room tidak tersentuh: `files/ruang/` tidak tercipta selama skenario;
  tidak ada bel baru untuk slot uji.
- Catatan: izin notifikasi sistem di instalasi segar ini
  `importance=NONE userSet=false` (belum pernah diputuskan) — 0
  notifikasi di atas terbukti di tingkat aplikasi (tidak ada evaluasi
  snapshot untuk slot tanpa login + tidak ada pemanggilan kirim),
  bukan karena izin; izin TIDAK diputuskan selama skenario (tidak ada
  dialog yang dipicu — pesanBaru tidak meminta izin sendiri).

## Yang TIDAK terverifikasi live (utang uji lapangan)

- Notifikasi pesan baru nyata per akun login + bunyi chime nyata +
  ketuk notifikasi membuka slot yang tepat — TIDAK ada login ke akun
  Muse mana pun selama pengerjaan (dilarang rencana); utang uji
  lapangan Owner. Jalur kirim notifikasi + chime baru terbukti di
  tingkat kode + kompilasi + DEX + self-test JVM, belum dieksekusi
  di perangkat login.
- Cooldown 5 menit per slot menahan notifikasi kedua — tidak bisa
  dibuktikan tanpa akun login, karena `pesanTerakhirMs` hanya ditulis
  bila ada event + semua gerbang lolos. Logika cooldownnya terbukti
  di JVM (`PengawasPesanTest`), bukan live.
- Snapshot feed di halaman login yang teksnya berubah-ubah (banner
  dinamis) — tidak teramati; evaluasi snapshot dijaga gerbang login
  `ya`, jadi halaman login tidak dievaluasi sama sekali.
