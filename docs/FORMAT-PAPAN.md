# Format Papan Kerja — Kontrak Data Muse Hub

Dokumen ini adalah kontrak resmi antara pengekspor data (cron
`muci-hub-sync` di VM kantor) dan aplikasi Muse Hub. Mulai v1.7,
panel papan di aplikasi dirender generik dari data: berapa pun
papannya, nama dan ikonnya datang dari data, bukan dari kode
aplikasi. Siapa pun yang mau menambah papan baru cukup menulis
pengekspor yang menghasilkan bentuk di bawah ini — aplikasi tidak
perlu diubah.

Dua berkas terlibat:

| Berkas | Arah | Isi |
| --- | --- | --- |
| `hub-data.json` | VM → PC (AppData) | Semua papan + panel Daftar Skill |
| `hub-decisions-out.jsonl` | PC → VM | Keputusan yang diklik pengguna, satu baris JSON per keputusan |

Lokasi bawaan `hub-data.json` di PC:
`%APPDATA%\muse-multi\hub-data.json`. Pengguna bisa mengganti
lokasinya di Pengaturan → Sumber Data Papan; pilihan disimpan di
`ui-prefs.json` pada AppData yang sama. Berkas keputusan selalu
ditulis di folder AppData, apa pun lokasi sumber datanya.

---

## 1. Amplop `hub-data.json`

```json
{
  "kind": "muse-hub-data",
  "version": 2,
  "exported_at": "2026-12-05T13:00:00+09:00",
  "bank_refreshed_at": "…",
  "boards": [ /* papan, lihat §2 */ ],
  "skills": { "…": "panel Daftar Skill, formatnya sendiri" },

  "summary": { "…": "bidang warisan papan Stok Konten (v1)" },
  "awaiting": [ "…" ],
  "channels": [ "…" ]
}
```

- `version: 2` menandai payload berisi `boards`. Bidang warisan
  (`summary`, `awaiting`, `channels`) tetap dikirim supaya pembaca
  lama dan konsumen sinkron lama tidak rusak. Bila `boards` tidak
  ada, aplikasi menyusun papan Stok Konten dari bidang warisan itu.
- `exported_at` ditampilkan di kepala papan ("diperbarui …").

## 2. Papan

```json
{
  "id": "microstock",
  "name_id": "Microstock",
  "name_en": "Microstock",
  "icon": "image",
  "sub_id": "Baris keterangan di bawah judul",
  "sub_en": "Subtitle line under the title",
  "summary": [
    { "key": "lulus_qc", "label_id": "lulus QC", "label_en": "passed QC", "value": 189, "tone": "green" }
  ],
  "decisions": [
    { "id": "acc", "label_id": "ACC", "label_en": "Approve", "to": "produksi" }
  ],
  "awaiting_title_id": "MENUNGGU KEPUTUSAN",
  "awaiting_title_en": "AWAITING A DECISION",
  "awaiting_empty_id": "Teks bila seksi menunggu kosong.",
  "awaiting_empty_en": "Text when the awaiting section is empty.",
  "groups_title_id": "STOK PER CHANNEL",
  "groups_title_en": "STOCK BY CHANNEL",
  "groups_sub_id": "slot tayang JST",
  "groups_sub_en": "air slots in JST",
  "foot_id": "Catatan kaki papan.",
  "foot_en": "Board footnote.",
  "awaiting": [ /* item, lihat §3 */ ],
  "groups": [ /* kelompok, lihat §4 */ ]
}
```

- `id` — pengenal stabil papan (huruf kecil, tanda hubung). Dipakai
  di berkas keputusan; jangan diganti setelah papan live.
- `name_id` / `name_en` — nama papan dalam dua bahasa. Semua teks
  tampilan papan memakai pola ini: pengekspor menghitung labelnya
  dalam Bahasa Indonesia dan Inggris.
- `icon` — nama ikon SVG garis yang digambar aplikasi. Nilai yang
  dikenal: `film`, `image`, `chart`, `book`, `grid`, `layers`.
  Nilai lain jatuh ke `grid`.
- `summary` — chip ringkasan di kepala papan. `value` adalah angka
  yang DIHITUNG pengekspor dari sumbernya saat ekspor, bukan angka
  ketikan. `tone`: `blue`, `green`, `amber`, `red`, atau kosong.
- `decisions` — aksi keputusan yang sah untuk papan ini (§5).
  Tombol di kartu menunggu dirender dari daftar ini.
- `awaiting` — item yang menunggu keputusan pengguna; dirender
  sebagai kartu besar di seksi menunggu.
- `groups` — kelompok isi papan di bawah seksi menunggu.
- `groups_title_id/en` boleh kosong bila kelompoknya sudah
  berjudul sendiri (pola papan Microstock); aplikasi menyembunyikan
  kepala kelompok papan bila keduanya kosong.
- `foot_id/en` — catatan kaki: sumber data papan + keadaan jalur
  keputusan papan itu (diterapkan otomatis atau baru tercatat).

## 3. Item

```json
{
  "id": "kw-9",
  "title": "English Bulldog — set 12 aset",
  "title_en": "English Bulldog — set of 12 assets",
  "detail_id": "Baris rincian di bawah judul item.",
  "detail_en": "Detail line under the item title.",
  "tags": [
    { "text": "SLATE R", "text_en": null, "tone": "" },
    { "text": "TERKUNCI — REGEN DITAHAN", "text_en": "LOCKED — REGEN HELD", "tone": "red" }
  ],
  "chips": [
    { "label_id": "Lulus QC", "label_en": "Passed QC", "tone": "qc" }
  ],
  "status_key": "belum",
  "awaiting": true,
  "locked": true,
  "lock_note_id": "Alasan item ini terkunci.",
  "lock_note_en": "Why this item is locked.",
  "video_id": null,
  "planned_at": null
}
```

- `id` — pengenal stabil item DI DALAM papannya. Pasangan
  (`board_id`, `item_id`) adalah alamat item di berkas keputusan.
- `title` wajib; `title_en` boleh `null` (jatuh ke `title`).
- `tags` — label kecil di atas judul kartu. `tone: "red"` untuk
  penanda terkunci/ditahan.
- `chips` — pil status di dalam baris/chip item. `tone` yang
  dikenal aplikasi: `slot`, `siap`, `jadwal`, `produksi`, `tahan`,
  `gen`, `trace`, `qc`, `up`, `raw`; tone lain tampil polos.
- `status_key` — kunci status bebas dari pengekspor (dipakai
  konsumen keputusan untuk tahu keadaan item saat keputusan
  dicatat; aplikasi sendiri tidak menafsirkannya).
- `awaiting` — `true` bila item ini juga muncul di seksi menunggu
  papannya (item menunggu hidup di daftar `awaiting` papan; bendera
  ini untuk konsumen data).
- `locked` — **item terkunci: SEMUA tombol keputusannya nonaktif di
  UI, dan proses utama menolak mencatat keputusan apa pun untuknya**
  (lihat §5). `lock_note_id/en` menjelaskan alasannya di kartu.
- `video_id` — khusus papan Stok Konten: id video di Bank Konten,
  supaya konsumen sinkron lama tetap bisa menerapkan keputusan.
  Papan lain mengisi `null`.
- `planned_at` — ISO 8601 waktu rencana (mis. slot tayang), bila
  ada; selain itu `null`.

## 4. Kelompok

```json
{
  "id": "keywords",
  "title_id": "KELOMPOK PER KEYWORD",
  "title_en": "GROUPS BY KEYWORD",
  "sub_id": "jalur aset per set",
  "sub_en": "asset path per set",
  "layout": "rows",
  "items": [ /* item */ ]
}
```

- `layout: "rows"` — satu baris per item (judul + rincian + chip).
- `layout: "chips"` — item tampil sebagai chip ringkas di dalam
  satu kotak kelompok (pola stok per channel: banyak video, satu
  baris per video di dalam kotak channel-nya).

## 5. Aksi keputusan & item terkunci

Setiap papan menyatakan aksi keputusannya sendiri:

```json
{ "id": "acc", "label_id": "ACC", "label_en": "Approve", "to": "ready" }
```

- `id` — pengenal aksi (`acc`, `revisi`, `tunda` adalah pakem
  kantor; papan baru boleh memakai id sendiri).
- `label_id/en` — teks tombol.
- `to` — status tujuan yang dimaksud aksi ini di sistem sumbernya
  (mis. `ready` di Bank Konten), atau `null` bila aksi ini tidak
  mengubah status (mis. `tunda` = catat saja).

Aturan penolakan, ditegakkan di dua lapis:

1. **UI**: item `locked: true` → semua tombol keputusan nonaktif.
2. **Proses utama**: keputusan untuk item terkunci ditolak dan
   tidak ditulis ke berkas keluar; keputusan dengan `id` yang tidak
   ada di `decisions` papannya juga ditolak.

## 6. Berkas keputusan keluar — `hub-decisions-out.jsonl`

Satu baris JSON per keputusan yang diklik, ditambahkan (append) apa
adanya; baris tidak pernah diubah setelah ditulis:

```json
{"decision_id":"3f2a…","board_id":"microstock","item_id":"kw-9","decision":"acc","at":"2026-12-05T13:05:00.000Z"}
```

- `decision_id` — UUID acak per klik (kunci idempotensi konsumen).
- `board_id`, `item_id` — alamat item (§2, §3).
- `decision` — `id` aksi dari `decisions` papan.
- `at` — waktu klik (ISO 8601, UTC).
- Baris dari papan Stok Konten juga membawa `video_id` (angka id
  Bank Konten) supaya konsumen lama tetap jalan tanpa perubahan.

Konsumen saat ini:

| Papan | Konsumen | Keadaan |
| --- | --- | --- |
| `stok-konten` | cron `muci-hub-sync` → Bank Konten (`savevideo`) | **Live.** `acc` → status `ready`, `revisi` → `in_production`, `tunda` → dicatat saja. Item terkunci (ditahan) tidak pernah diterapkan sebagai `acc`. Penerapan diakui lewat `hub-decisions-ack.json`; yang gagal tidak diakui dan dicoba lagi pada sinkron berikutnya. |
| `microstock` | — | **Baru tercatat (v1.7).** Belum ada jalur yang menerapkan keputusan papan ini ke antrean Pinkle. Berkas keluarnya adalah catatan keputusan yang menunggu konsumen; jangan menganggap keputusan Microstock sudah berlaku di Pinkle. |

## 7. Pengekspor yang ada

| Papan | Pengekspor | Sumber (jalur sah) |
| --- | --- | --- |
| `stok-konten` | `hub-sync/trim-dashboard.py` | Space `pantau-youtube`, action `getdashboard` |
| `microstock` | `hub-sync/export-microstock.mjs` | Space `antrean-trace-aset` (Gudang Vektor), action `listitems` + `listkeywords` |
| Daftar Skill | `hub-sync/export-skills.mjs` | Folder skill kantor (bukan papan; bidang `skills`) |

Aturan keras: pengekspor membaca sumbernya lewat action/ekspor
resmi Space pemilik data. Membaca `app.db` Space secara langsung
dilarang — bentuk data internal Space bukan kontrak.

Definisi angka papan Microstock mengikuti dasbor Pinkle:

- **belum digenerate** = aset berstatus `belum` yang berkas
  sumbernya belum pernah terlampir (`source_attached` salah).
  Terdaftar di antrean bukan berarti sudah digenerate.
- **antrean trace** = hitungan sumber `counts.antrean_trace`
  (aset `belum` yang sumbernya sudah terlampir + yang menunggu QC).
- **lulus QC** dan **antrean upload** = `counts.lulus_qc` dan
  `counts.antrean_upload` dari sumber yang sama.
- Kelompok rencana upload memakai roll-up `uploadDates` sumber.
