# Mekanisme Status + Statistik per Akun — temuan riset & rancangan terapan

Ditulis 6 Desember 2026 untuk v1.3.0. Semua temuan dari MEMBACA TEKS
source (repo referensi dibaca baca-saja — tidak ada kode/skripnya yang
dijalankan, dibangun, atau disalin; kode v1.3.0 ditulis sendiri).

Dua sumber mekanisme:

- **Referensi Android** = paket Muse Productive Android (Pian),
  `~/workspace/tools/muse-productive-android/` (`skill-android/SKILL.md`,
  `proyek-android/HASIL.md`, source `id.museproductive.android`).
- **Desktop kita** = Muse Hub desktop di folder induk proyek ini
  (`main.js`, `lib/token-usage.js`, `lib/sidebar-token.js`, `index.html`,
  `BEDAH-REPO-SAINGAN.md`).

---

## A. Referensi Android: status titik — TIDAK ada statistik kuota

Repo referensi **tidak punya data pemakaian/kuota/token sama sekali**
(grep `kuota|usage|tokenBar` di seluruh source Java-nya kosong di luar
token hub mereka). Yang mereka punya — dan yang terbukti di lapangan —
adalah **status titik per akun** dengan mekanisme ini:

### A.1 Semantik titik (persis aplikasi Mac 1.0.28)

`HubLogic.titikStatusDariSinyal(muat, login, terkunci)`:

| Titik | Syarat | Arti |
|---|---|---|
| HIJAU `ok` | WebView hidup + login + chat relay terkunci | siap |
| KUNING `warn` | hidup + login, relay belum terkunci | login tapi belum siap penuh |
| MERAH `bad` | halaman login / belum login | belum login |
| ABU `mati` | WebView belum pernah selesai dimuat sesi ini | belum termuat |

Teks jujurnya di `HubEngine.statusOf`: "Online — siap menerima bel",
"Online + login, chat relay belum terkunci", "Belum login",
"Belum termuat sesi ini".

### A.2 Probe login berjalan DI DALAM proses akun

`AccountRuntime.probeLogin()` (proses akun) mengevaluasi JavaScript di
WebView-nya sendiri:

```js
!!document.querySelector(<selector kolom ketik hasil kalibrasi>)
```

Prinsipnya (komentar di kode mereka, pola dari desktop): **halaman login
muse.ai tidak punya kolom ketik chat** — keberadaan kolom ketik di DOM =
login terbukti. Di aplikasi mereka selector-nya berasal dari kalibrasi
relay per akun; intinya adalah probe DOM dari dalam sesi sendiri.

### A.3 Laporan ke proses utama = berkas heartbeat bersama

Sesudah probe, proses akun menulis **berkas JSON heartbeat**
`filesDir/hb/<slug>.json` = `{ts, login}` (`Store.writeHeartbeat`).
Semua proses satu aplikasi berbagi `filesDir` yang sama (suffix data
directory WebView hanya memisahkan profil WebView, bukan filesDir), jadi
proses utama membacanya bebas IPC berkas (`Store.readHeartbeat`):
sinyal `muat` = berkas heartbeat ada (HASIL.md baris 26).

### A.4 Proses utama juga memprobe AKTIF lewat IPC

`RelayClient.probe(slug)` mengirim pesan Messenger `MSG_PROBE` ke
`RelayService` di proses akun → proses akun menjalankan `probeLogin()`
segar → heartbeat diperbarui + balasan langsung. `RelayClient.tersambung
(slug)` memberi tahu apakah service proses akun sedang terikat (proses
hidup saat ini juga).

### A.5 Aturan kejujuran: hijau mensyaratkan proses HIDUP

Perbaikan lapangan 1.1.12 (`AntarLogic.titikGabungan`, HASIL.md §status):
titik pernah berbohong — berkas heartbeat lama tetap dibaca "ada +
login" walau prosesnya sudah mati, jadi titik hijau tampil padahal
belnya gagal. Obatnya: **hijau hanya sah bila proses akun benar-benar
tersambung saat status dimuat**; catatan tersimpan yang basi mentok
kuning dengan teks jujur ("Terkalibrasi — proses belum tersambung").

---

## B. Desktop kita: status dari URL + kuota dari sesi akun sendiri

### B.1 Status (heuristik URL)

`index.html statusOf(acct)` + `main.js needsLogin(url)`: URL halaman
yang termuat di sesi akun dicocokkan ke pola
`/login|signin|sign-in|\/auth/i` → **"Perlu login"** (titik `--warn`);
URL lain yang sudah termuat → **"Sudah login"** (titik `--green`);
belum pernah termuat → **"Belum dibuka"** (titik `--mut`).
Label persis (`lib/i18n-dict.js`): `statusNeedLogin` "Perlu login",
`statusLoggedIn` "Sudah login", `statusNotOpened` "Belum dibuka".

### B.2 Kuota token (v1.5.4) — dibaca PAKAI SESI LOGIN AKUN ITU SENDIRI

Tidak ada API publik; desktop memakai **Next.js Server Action** milik
muse.ai, dipanggil dari proses utama Electron memakai sesi partisi
akun itu (`session.fromPartition('persist:muse-<id>').fetch`):

```
POST https://muse.ai/
Header: Next-Action: <hash aksi 40-hex>
        Content-Type: text/plain;charset=UTF-8
        Origin: https://muse.ai        (wajib — CSRF Next.js)
        Referer: https://muse.ai/
Body:   [{"includeAgreement":true}]
```

- Hash bawaan: `406cd44441421b58cea8309747129141947de9f499`
  (`lib/token-usage.js DEFAULT_ACTION_HASH`). Hash adalah artefak build
  frontend muse.ai — bisa mati saat situs deploy ulang. Penemuan ulang
  (`main.js rediscoverTokenModel`): GET `https://muse.ai/subscriptions`
  (payload SSR-nya bisa langsung membawa datanya), kalau tidak: pindai
  URL chunk JS halaman itu, ambil chunk yang memuat string
  `includeAgreement`, kumpulkan kandidat hash 40-hex terdekat ke jangkar
  itu, coba POST satu per satu (maks 5) — yang menjawab jadi hash baru
  yang disimpan.
- Komentar penting di `tryTokenPost`: probe 3 Des berhasil **dari dalam
  halaman yang login**, tempat browser memasok Origin otomatis — jalur
  proses utama gagal senyap sampai header Origin ditambahkan manual.
- Respons = teks RSC "flight": baris `N:{json}`. Parser
  (`parseSubscriptionResponse`) mencoba JSON utuh, lalu per baris
  (buang prefiks `N:`), mencari objek berisi `subscription.usage` /
  `usage`.

### B.3 Model tampilan: HANYA label server

`toDisplayModel` — aturan keras desktop: model hanya membawa **label
dari server**; angka mentah `topupBalance/topupTotal` sengaja dibuang
karena satuannya tidak diketahui (payload menangkap nilai mentah
40000000 berpasangan label "1B tokens left" — angka turunan apa pun
adalah tebakan). Model wajib lengkap atau null (parsial = menyesatkan):

| Field model | Dari payload |
|---|---|
| `planLabel` | `usageRowLabel` |
| `planName` | `tier.name` (boleh null) |
| `weeklyPercent` | `usage.percentUsed` (dijepit 0–100) |
| `weeklyValueLabel` | `usageRowValueLabel` |
| `resetText` | `statusSubtitle`, atau dari `usage.resetsAt` |
| `quotaStatus` | `usage.quotaStatus` |
| `topupLabel` / `topupValueLabel` | `topupRowLabel` / `topupRowValueLabel` |
| `fetchedAt` | waktu ambil |

### B.4 Cache + kejujuran data basi

`token-cache.json` per akun: `{fetchedAt, stale, model}`. Segarkan saat
Beranda dibuka (semua akun, lewati yang < 5 menit) + saat sesi akun
dibuka. Gagal segar → angka lama tetap tampil tapi ditandai `stale`:
"belum bisa disegarkan — data terakhir {when}" (`tokenStale`). Belum
pernah terbaca → teks redup **"Kuota token: belum dimuat" TANPA bar**
— bar 0% akan mengaku pemakaian terukur yang tidak pernah dimuat
(`lib/sidebar-token.js`).

### B.5 Penampilan

- Kartu Beranda (blok `.tok`): baris 1 = label paket (700) + `.tokbar`
  (84×6px, rel `--panel2` + border inset `--line`, isi `--accent`) +
  label nilai mingguan; baris redup: teks reset; baris redup:
  `topupLabel · topupValueLabel`; baris stale bila basi.
- Bar ramping sidebar (v1.5.9, `lib/sidebar-token.js`): bar 4px selebar
  kartu + teks `NN%`. **Peringatan** (isi `--warn` #f5b83d, teks
  `--warn-t` #a86e00 tebal) bila `weeklyPercent >= 80` **atau**
  `quotaStatus` terisi dan bukan `SUFFICIENT` (aturan sama di
  `lib/quota-warn.js`).

---

## D. Repo gustitriprayoga/muse-multi — jalur Android yang TERBUKTI (acuan utama)

Dibedah 6 Desember 2026 atas perintah Owner (referensi tampilan token
yang dibagikan Owner 3 Des). **Murni baca teks**: halaman repo publik +
berkas raw (`raw.githubusercontent.com/gustitriprayoga/muse-multi/main/…`).
GitHub API menolak fetch browser (403 — API butuh User-Agent), jadi
metadata diambil dari halaman repo publik; **tidak ada clone, tidak ada
yang dijalankan**. Repo: publik, dibuat 1 Des 2026, commit terakhir
`b458c1c`, v1.3.1 (versionCode 5), 5 commit, Kotlin + Jetpack Compose,
paket `com.museai.container`, isolasi profil via `androidx.webkit`
ProfileStore (bukan proses terpisah seperti kita).

### D.1 Inti: skrip pengamat disuntik ke halaman + bridge JavascriptInterface

`MuseWebViewManager.kt`:

- Setiap WebView akun diberi `addJavascriptInterface(MuseUsageBridge,
  "MuseContainerBridge")` dan pada `onPageFinished` untuk URL muse.ai
  disuntik satu skrip besar `USAGE_OBSERVER_JS`. Skripnya idempoten
  (bendera `window.__museUsageObserverInstalled` dst.) — disuntik ulang
  tiap halaman selesai dimuat tanpa menggandakan diri.
- Skrip memasang fungsi global `window.__museSyncUsageNow(isManual)`
  dan melapor ke native HANYA lewat bridge:
  `MuseContainerBridge.onUsageParsed(jsonString, isManual)` /
  `onSyncFailed()` (khusus manual).

### D.2 Pengambilan utama: Server Action `fetchSubscriptionAction`

`fetchQuotaDirect(isManual)` di dalam skrip:

1. **Resolusi ID aksi** (`resolveSubscriptionActionId`): pindai skrip
   `/_next/static/` yang SUDAH termuat di halaman ini (di-fetch ulang
   dengan `cache:'force-cache'`), cari regex
   `["']([0-9a-f]{40,42})["'][^;\n]{0,120}"fetchSubscriptionAction"` —
   hash 40–42 hex yang berjarak ≤120 karakter sebelum nama aksi harfiah
   `"fetchSubscriptionAction"`. Hasil di-cache di
   `window.__museSubActionId`. Gagal → fallback hash tertanam
   `406cd44441421b58cea8309747129141947de9f499` — **persis hash bawaan
   desktop kita** (dua basis kode independen, hash sama = saling
   menguatkan).
2. **Panggilan**: `fetch('/', {method:'POST', credentials:'include',
   headers:{Accept:'text/x-component',
   'Content-Type':'text/plain;charset=UTF-8',
   'Next-Action': actionId}, body: JSON.stringify([{includeAgreement:
   false}])})`. Relatif ke origin halaman (sesi login halaman itu
   sendiri); `includeAgreement: **false**` (desktop memakai `true` —
   respons tetap memuat field topup menurut parser mereka).
   Fetch memakai `window.__museRawFetch` = fetch asli yang disimpan
   sebelum hook dipasang (lihat D.5).
3. **Parse** (`parseRscText`): teks wajib memuat `"subscription"`;
   per baris buang prefiks `N:` (indeks kolon ≤ 4), `JSON.parse` baris
   berawalan `{`, ambil `parsed.subscription` →
   `parseSubscriptionObject`.

### D.3 Model hasil parse (di JS, ditoleransi — bukan all-or-nothing)

`parseSubscriptionObject(sub)` → null hanya bila KEDUA persen kosong:

| Field | Sumber |
|---|---|
| `planName` | `usageRowLabel`, else `tier.name` |
| `weeklyUsedPercent` (Int) | `usage.percentUsed` dibulatkan; fallback: regex `(\d{1,3})\s*%` dari `usageRowValueLabel` |
| `weeklyResetText` | `statusSubtitle` dengan awalan "Weekly limit resets (on)" DIBUANG (sisa tanggal saja); else `usage.resetsAt` → format `en-US` "Dec 12" |
| `additionalUsedPercent` (Int) | regex `(\d{1,3})\s*%\s*used(?:\s*\(([^)]+)\))?` atas `topupRowValueLabel`; fallback: hitung rasio dari angka mentah `topupBalance/topupTotal` |
| `additionalLeftText` | teks dalam kurung dari label yang sama (sisa absolut versi server, mis. "1B tokens left"); tanpa regex-cocok = seluruh label |
| `additionalPermanent` | true bila `topupTotal>0` / `topupBalance>0` / `topupRowLabel` terisi |

Catatan beda dari desktop: desktop MEMBUANG angka mentah topup (aturan
label-saja); repo ini memakainya sebagai FALLBACK persen Additional
saja — persen adalah rasio tanpa satuan, dan sisa absolut yang tampil
tetap teks label server. Bridge Kotlin (`MuseUsageBridge.
onUsageParsed`) memvalidasi ulang (persen dijepit 0–100, kedua persen
null = ditolak) dan mencap `syncedAtEpochMs = now`.

### D.4 Fallback DOM: pindai panel Usage (inilah yang dulu ditebak clean-room)

Bila aksi gagal, `extractDomUsage()` memindai `document.body.innerText`:
cari baris persis "Usage", ambil ±24 baris sesudahnya (potong di
Language/Appearance/Meta Account/Redeem Invite Code), belah di baris
"Additional tokens", lalu regex `% used`, `weekly limit resets (on)
…`, nama paket (baris pendek pertama tanpa %/weekly/upgrade), dan
`never expires` → permanen. Sebuah `MutationObserver` (debounce
500 ms) menjalankannya otomatis — jadi bila USER membuka Settings →
General sendiri, nilainya tertangkap tanpa aplikasi menavigasi apa pun.
Bedah lama kita (`BEDAH-REPO-SAINGAN.md`) mendeskripsikan pola pindai
Usage ini sebagai mekanisme utama; di kode aslinya ia hanya FALLBACK —
jalur utamanya aksi server D.2.

### D.5 Pemicu sinkron + status sesi dari hook fetch

- Otomatis: `setTimeout 1400 ms` sesudah skrip terpasang
  (`__museSyncUsageNow(false)`); saat WebView akun dibuka lagi dari
  cache, native mengevaluasi `__museSyncUsageNow(false)`; manual:
  `scanUsageNow()` menyuntik ulang + `__museSyncUsageNow(true)`,
  gagal → `onSyncFailed()`.
- Skrip MENGGANTI `window.fetch` dengan pembungkus (asli disimpan di
  `__museRawFetch`): respons `/api/session` → bridge
  `onSessionStatus(vm_state|status, vm_name, expired = HTTP 401)`;
  401 apa pun di muse.ai → expired; respons RSC ke `/`/muse.ai yang
  memuat payload langganan ikut diparse oportunistik; sesudah panggilan
  `/api/hatch/…(chat|message|run|agent|stream)` → sinkron ulang 2,2
  dtk kemudian. Di native, expired tampil sebagai pil merah "Sesi
  Kedaluwarsa", vm_state sebagai `VmStatePill`.
- `emitQuota` mendedupe: payload JSON yang sama tidak dikirim ulang ke
  bridge (kecuali manual).

### D.6 Tampilan kartu + persistensi

`AccountSwitcherScreen.kt` `AccountUsageQuotaSection` (di dalam kartu
akun, hanya bila kuota ada): panel radius 16 berisi header **"Kuota
Token"** + pil nama paket + kanan **"Sync <dd MMM, HH:mm>"**; baris
**Weekly**: kanan `"<pct>% used • Reset <teks>"`, bar 6dp (warna:
≥90 merah, ≥70 kuning, selain itu teal); baris **Additional**
(judul "Additional • Permanen" bila permanen): kanan
`"<pct>% used • <additionalLeftText>"`, bar lavender. `QuotaBarRow`:
bar rel putih, isi min 3% bila persen > 0.
Persistensi (`AccountRepository.kt`): kuota per akun disimpan sebagai
JSON di SharedPreferences bersama akun, termasuk `syncedAtEpochMs` +
`syncedAtText` — **tidak ada bendera stale**; kejujuran mereka = cap
waktu "Sync …" yang selalu terlihat di kartu.

---

## C. Yang diterapkan di Android v1.3.0 (kode sendiri)

Acuan utama = **seksi D** (jalur Android terbukti), semantik status =
gabungan A + B, token tampilan = desktop (B.5) dengan struktur blok dua
bar ala D.6. Arsitektur kita tetap: tiap akun proses sendiri + filesDir
bersama (bukan androidx.webkit, bukan satu proses).

1. **Proses akun memprobe dirinya sendiri** (`AccountRuntime`):
   - Sinyal `muat`: `onPageFinished` pernah tercatat di proses ini.
   - Sinyal login, berurutan kekuatannya:
     (a) probe `/api/session` dari konteks halaman (pola D.5 tanpa
     mengganti fetch situs: fetch langsung sekali per probe) —
     HTTP 200 = login terbukti, 401 = belum login terbukti;
     (b) heuristik URL desktop (B.1): URL login/auth = belum login;
     (c) probe DOM kolom ketik (pola A.2 versi generik: tanpa
     kalibrasi — password field = belum login, kolom ketik chat =
     login). Tanpa bukti → "tak jelas", tidak mengarang.
   - Probe berjalan: tiap halaman selesai dimuat, dan berkala ±45
     detik selama proses akun hidup (heartbeat hanya segar selama
     prosesnya benar-benar hidup — padanan aturan A.5).
2. **Laporan = berkas status bersama** `filesDir/status/slot<N>.json`
   (pola heartbeat A.3): `{ts, muat, login(ya|tidak|takjelas), url,
   kuota{...model D.3..., fetchedAt, stale}}`. Proses utama (Beranda)
   hanya MEMBACA berkas ini.
3. **Kuota: skrip pengamat + bridge, meniru D.1–D.4** (kode JS kita
   sendiri, mekanisme sama): disuntik saat halaman muse.ai selesai
   dimuat; resolusi ID aksi dari skrip `/_next/static/` halaman ini
   dengan jangkar `"fetchSubscriptionAction"` + fallback hash yang
   sama; POST `/` `Next-Action` body `[{includeAgreement:false}]`;
   parse RSC di JS menjadi model D.3; fallback pindai DOM panel Usage
   + MutationObserver; hasil dikirim ke native lewat
   JavascriptInterface `HubBridge.onKuota(json)` — native memvalidasi
   (persen 0–100, minimal satu persen ada), mencap fetchedAt, menulis
   ke berkas status. Pemicu: otomatis ±1,4 dtk sesudah halaman termuat,
   saat jendela akun dibuka lagi, dan dari prober berkala bila model
   berumur > 5 menit. Gagal segar → model lama ditandai `stale`
   (kejujuran desktop B.4; repo D hanya menampilkan cap Sync — kita
   menampilkan keduanya). Yang TIDAK diadopsi: penggantian
   `window.fetch` (D.5) — terlalu invasif untuk halaman login/OAuth;
   kesegaran kita dijaga pemicu di atas.
4. **Semantik titik di kartu** (gabungan A.1 + B.1, label desktop):
   - HIJAU — heartbeat segar (≤ 3 menit) + login terbukti:
     "Sudah login"
   - KUNING — halaman termuat tapi login belum terbukti jelas, ATAU
     data terakhir basi (proses tidak sedang melapor): teks jujur
     menyebut "data terakhir <jam>" bila basi
   - MERAH — halaman login / sesi 401 terbukti (segar): "Perlu login"
   - ABU — belum pernah ada laporan / belum termuat: "Belum dibuka"
5. **Blok kuota di kartu** (struktur D.6, token desktop DESAIN-DESKTOP):
   header "Kuota Token" + nama paket + kanan "Sync <HH.mm>"; baris
   Weekly: `"<pct>% used • Reset <teks>"` + bar (isi `--accent`,
   `--warn` bila ≥80% mengikuti aturan peringatan desktop B.5);
   baris Additional: `"<pct>% used • <sisa teks>"` (+ " • Permanen")
   + bar warna aksen akun; baris stale bila basi; tanpa model →
   "Kuota token: belum dimuat" tanpa bar (aturan B.4). Beranda
   menyegarkan tampilannya berkala selama tampak (±30 detik, hanya
   bila ada berkas status berubah) supaya laporan baru terbaca tanpa
   restart.

### Batas yang disadari sejak awal

- Bukti penuh angka kuota butuh akun yang BENAR-BENAR login; di MuMu
  (tanpa login) yang terbukti adalah pipanya: probe jalan, halaman
  login terdeteksi merah "Perlu login", Beranda menampilkannya.
- Probe berkala pada WebView yang jendelanya ditutup bisa dibekukan
  Chromium (pelajaran keras repo referensi) — bila itu terjadi
  heartbeat berhenti segar dan Beranda jujur menurunkannya ke
  kuning/abu, bukan mengaku hijau.
- Bridge JavascriptInterface terbuka untuk halaman mana pun yang
  termuat di WebView akun; mitigasinya: skrip pengamat hanya aktif di
  hostname muse.ai dan native memvalidasi ketat payload sebelum
  disimpan (persen 0–100, teks dipotong wajar, minimal satu persen
  terbukti ada).
