# Skenario MuMu — KirimOtomatis (Task 3)

Fitur: `KirimOtomatis` — mesin kirim di WebView slot
(`android/app/src/main/java/id/gegevision/musehub/KirimOtomatis.java`).
Port perilaku `lib/room-send.js` + bedah §3.4; JANGAN menyalin kode Musenatix.

## RED (sebelum implementasi — sudah dibuktikan 7 Des 2026)

1. `grep -r KirimOtomatis android/app/src/main/java` → kosong (tidak ada
   kelas/metode untuk dipanggil).
2. `cd android && ./build-apk.sh` → hijau (baseline, APK v1.6.0/code 7).
3. Tidak ada jalur pemanggil: belum ada UI/activity yang memakai
   `KirimOtomatis`, dan TIDAK dibuatkan activity/intent debug permanen
   untuk tugas ini (ruling pre-flight, lihat "Ruling Step 4" di bawah).

## GREEN yang diharapkan (sesudah implementasi)

1. `cd android && ./build-apk.sh` → hijau; APK tetap v1.6.0/code 7
   (naik versi itu Task 19, bukan tugas ini).
2. Asersi JVM atas `SKRIP_KIRIM` (tanpa perangkat, tanpa login) — jalankan
   dari repo root, sesudah JDK tersedia (`JAVA_HOME=~/workspace/tools/jdk-17.0.21.1+2`):

   ```bash
   SDK=~/workspace/tools/android-sdk
   javac -encoding UTF-8 -cp "$SDK/platforms/android-34/android.jar" \
     -d /tmp/kirim-otomatis-test \
     android/app/src/main/java/id/gegevision/musehub/KirimOtomatis.java
   javac -encoding UTF-8 -cp "/tmp/kirim-otomatis-test:$SDK/platforms/android-34/android.jar" \
     -d /tmp/kirim-otomatis-test /tmp/kirim-otomatis-test/KirimOtomatisTest.java
   java -cp "/tmp/kirim-otomatis-test:/tmp/kirim-otomatis-test/json.jar:$SDK/platforms/android-34/android.jar" \
     KirimOtomatisTest
   ```

   Flag `-encoding UTF-8` wajib di kedua `javac`: komentar sumber
   memakai karakter non-ASCII (—, §) dan encoding default di VM ini
   US-ASCII — tanpa flag itu kompilasi gagal `unmappable character`.
   (`build-apk.sh` sendiri sudah memakai flag yang sama.)

   Perintah `java` WAJIB menaruh `json.jar` SEBELUM `android.jar`:
   `org.json` di `android.jar` hanya stub — tanpa `json.jar` asli di
   depan, `skripKirim` melempar `RuntimeException: Stub!` di
   `JSONObject.quote` dan harness crash (temuan I-1, fix round 1).

   Harus lolos semua:
   - `SKRIP_KIRIM` mengandung `textarea[aria-label="Message"]`
     (composer dicari persis seperti `lib/room-send.js`).
   - `SKRIP_KIRIM` mengandung setter native
     (`HTMLTextAreaElement.prototype` + `getOwnPropertyDescriptor`)
     dan event `input`.
   - `SKRIP_KIRIM` mengandung `execCommand('insertText')`
     (jalur contenteditable).
   - `SKRIP_KIRIM` mengandung tombol kirim (`aria-label` send /
     send message / kirim / kirim pesan) dan fallback Enter.
   - `SKRIP_KIRIM` mengandung langkah verify: composer kosong DAN teks
     muncul di feed `#hatch-chat-scroll`.
   - `SKRIP_PROBE` mengandung deteksi login (URL login/signin/auth
     atau `input[type="password"]`) dan deteksi sibuk (tombol Stop).
   - `skripKirim(teks)` menyisipkan teks sebagai literal JSON yang aman
     (kutip/karakter khusus tidak merusak skrip).
   - Hasil kirim async dibaca via `window.__hubKirim`, BUKAN lewat
     `onReceiveValue` (fix C-1): `SKRIP_KIRIM` menulis hasil lewat
     `.then(r => window.__hubKirim = JSON.stringify(r))` dan `.catch`
     menulis `{ok:false, reason:'not-sent'}`; ada `SKRIP_RESET_KIRIM`
     (`window.__hubKirim=''`) sebelum tiap kirim dan
     `EKSPRESI_BACA_KIRIM` sinkron (`(function(){var o=window.__hubKirim;
     return o||'';})()`); di sumber Java, `jalankanKirim()` mengevaluasi
     skrip kirim dengan callback `null` dan mem-poll `bacaHasilKirim()`.
3. `grep -r "KirimOtomatis" android/app/src/main/java` → hanya
   `KirimOtomatis.java` sendiri (belum ada pemakai; wiring ke
   `AccountRuntime` itu Task 4).

## Ruling Step 4 (pre-flight, mengikat)

Verifikasi MuMu ujung-ke-ujung DITUNDA ke skenario Task 4
(kasus "Broadcast, slot tanpa login → login"). Alasannya: `KirimOtomatis`
belum punya pemanggil UI — membuat activity/intent debug permanen hanya
untuk Task 3 dilarang. Maka untuk Task 3, bukti GREEN = build hijau +
asersi JVM di atas. Yang TIDAK terverifikasi live di Task 3:

- Hasil `login` di slot tanpa login (MuMu) — utang ke Task 4.
- Kirim nyata ke akun login — utang uji lapangan Owner (TIDAK ada login
  ke akun Muse mana pun selama pengerjaan; dilarang oleh rencana).

## Ekspektasi perilaku (yang akan diuji Task 4)

- Slot tanpa login (halaman login muse.ai) → callback
  `hasil(ok=false, via=null, reason="login")`, bukan ok, bukan crash,
  tidak ada pesan terkirim.
- Composer belum siap → detect diulang ≤ 34 kali (jeda 250 ms).
- Akun sedang menjawab (tombol Stop terlihat) → `reason="busy"`.
- Timeout total 60 detik → `reason="not-sent"`.
- Callback dipanggil tepat sekali (guard boolean).
