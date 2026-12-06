# Token Desain Muse Hub Desktop — sumber untuk penyelarasan Android

Diekstrak 6 Des 2026 dari source desktop di `~/workspace/gege-vision/pican-dev/muse-multi/`.
Semua nilai di bawah disalin persis dari berkas yang disebut; tidak ada nilai
tebakan. Tema bawaan desktop adalah TERANG (`:root`); mode gelap adalah varian
lewat `body.dark` — Android v1.2.0 mengikuti tema bawaan (terang).

## 1. Variabel warna kerangka — `index.html` baris 12–30 (`<style>` `:root` / `body.dark`)

| Token | Terang (`:root`) | Gelap (`body.dark`) | Dipakai untuk |
|---|---|---|---|
| `--bg` | `#f2f3f5` | `#17181d` | latar jendela/halaman |
| `--panel` | `#ffffff` | `#1f2126` | permukaan kartu/panel |
| `--panel2` | `#f7f8fa` | `#26282f` | permukaan sekunder, hover, strip web |
| `--side` | `#fafbfc` | `#1b1c21` | latar sidebar |
| `--line` | `#e7e9ec` | `#2f3138` | garis tepi/border |
| `--txt` | `#17191d` | `#eceef2` | teks utama |
| `--sub` | `#6b7280` | `#a3a8b0` | teks sekunder |
| `--mut` | `#9aa0aa` | `#71767f` | teks redup (peran, status, footer) |
| `--accent` | `#2f7bff` | `#2f7bff` (tetap) | tombol utama, aksen merek |
| `--green` | `#22c55e` | `#22c55e` (tetap) | titik status ok |
| `--green-d` | `#12805c` | `#4ade80` | teks chip ok |
| `--green-bg` | `#e5f7ec` | `rgba(34,197,94,.14)` | latar chip ok |
| `--danger` | `#f04438` | `#f04438` (tetap) | bahaya/lencana |
| `--warn` | `#f5b83d` | `#f5b83d` (tetap) | titik peringatan |
| `--warn-t` | `#a86e00` | `#f5b83d` | teks peringatan |
| `--shadow` | `0 1px 3px rgba(23,25,29,.06)` | `0 1px 3px rgba(0,0,0,.35)` | bayangan kartu/panel |

Font shell: `"Segoe UI", system-ui, -apple-system, sans-serif` (`index.html` body).
Warna latar jendela main process: `#f2f3f5` terang / `#17181d` gelap
(`lib/theme-source.js` → `windowBackgroundFor`) — sama dengan `--bg`.

## 2. Beranda — `index.html` `#homePage` + markup baris 429–455

- Padding halaman: `20px 26px 28px`; halaman bisa digulir.
- Baris judul (`.crumb`): `h1` **21px, weight 700** ("Beranda"); tombol-tombol
  rata kanan (`margin-left:auto`, gap 9px). Tombol utamanya
  `.btn.primary` berlabel "+ Tambah akun".
- `.subnote`: **13px**, warna `--sub`, `line-height 1.55`, max-width 760px,
  margin-top 6px. Isi: "Satu aplikasi buat semua akun Muse kamu. Tiap akun
  login di sesinya sendiri dan tetap tersimpan di PC ini — pilih akun di
  sidebar kiri buat membuka sesinya, atau buka dari kartu di bawah. …"
- Judul seksi (`.secttl`): **16px, weight 700**, margin-top 16px ("Pilih Akun").
- Kisi kartu (`.rows`): grid `repeat(auto-fill, minmax(288px, 1fr))`,
  gap 12px, margin-top 12px.
- Panel disclaimer (`.panel`): latar `--panel`, radius **16px**, padding 18px,
  bayangan `--shadow`, margin-top 16px; `h2` 16px/700; `p` 13.5px `--sub`
  line-height 1.6. Judulnya "Sebelum mulai, baca ini dulu".
- `.footer`: margin-top 20px, tengah, **12px**, warna `--mut`
  ("Muse Hub v1.7.0 · © 2026 Pican Dev by GegeVision").
- Panel keadaan kosong generik (`.hubempty`, dipakai panel hub): latar
  `--panel`, radius **14px**, padding 22px 18px; `h2` 16px/700; `p` 13.5px
  `--sub` line-height 1.6 margin-top 6px.

## 3. Kartu akun Beranda — `index.html` `.rowitem`

- Latar `--panel`, radius **14px**, bayangan `--shadow`,
  padding **12px 14px 11px**, susunan kolom gap 6px; baris atas (`.htop`)
  flex gap 11px, avatar sejajar tengah.
- Avatar: **38×38px** (`.ini` lingkaran / `img.ava` lingkaran / `.pix` ubin piksel).
- Nama (`.nm`): **14px, weight 600**, satu baris elipsis.
- Peran (`.role`): **11.5px**, warna `--mut`, margin-top 1px, line-height 1.35.
- Deskripsi (`.ds`): 12.5px, warna `--mut`.
- Di sidebar (`.acct`): padding 8px 10px, radius 9px, gap 10px; avatar 32×32
  (inisial 11.5px); nama 14px/600; peran & status 11.5px `--mut`; titik
  status (`.dot`) **7×7px** lingkaran, `--mut` bawaan, `--green` saat ok,
  `--warn` saat peringatan.

## 4. Tombol & chip — `index.html` `.btn` / `.chip`

- `.btn`: latar `--panel`, border 1px `--line`, warna `--txt`,
  **13.5px weight 600**, padding **8px 14px**, radius **9px**;
  hover → latar `--panel2`.
- `.btn.primary`: latar `--accent` (`#2f7bff`), border `--accent`, teks putih;
  hover opacity .92.
- `.btn.small`: padding 5px 10px, 12.5px, radius 8px. `.btn.danger`: teks `--danger`.
- `.chip`: 11px weight 700, radius 8px, padding 2px 8px;
  ok = `--green-bg`/`--green-d`; gray = `--panel2`/`--sub` + inset border `--line`;
  warn = `rgba(245,184,61,.16)`/`--warn-t`; bad = `rgba(240,68,56,.12)`/`--danger`.

## 5. Merek & ikon

- Baris logo sidebar (`.logo`): mark **28×28px radius 8px** + nama **15px**
  weight 700 (line-height 1.2), gap 9px. Mark memakai `assets/icon.png`.
- `assets/icon.png` **identik byte-per-byte** (md5 `a46b8574e21c4c8966f45718644b45b2`)
  dengan `icon-concepts/kit-final/icon-1024.png` — kucing putih melingkar di
  atas biru `#2f7bff` (piksel terukur RGB 47,123,255 = `--accent`), karya
  1024×1024 RGBA dengan sudut membulat bawaan karya.
- Kit final lengkap di `icon-concepts/kit-final/` (icon-16…1024, icon.ico,
  mark-alpha.png).

## 6. Avatar akun — palet + piksel wordmark

Palet akun (`main.js` baris 71–80, `PALETTE`; akun dipilih berurutan
`PALETTE[i % 8]` — `main.js:405`):

| key | c1 (ubin) | c2 (gradasi terang) |
|---|---|---|
| blue | `#2f6fed` | `#7aa5ff` |
| purple | `#9b5de5` | `#c77dff` |
| green | `#2f9e6e` | `#5ec98f` |
| orange | `#e07b39` | `#f2a65e` |
| pink | `#e5538a` | `#f28bb4` |
| teal | `#2a9d8f` | `#57c4b8` |
| red | `#d64550` | `#ef7d85` |
| gold | `#c9a227` | `#e5c65b` |

Nama generik warna yang sama juga ada di `lib/account-meta.js`
(`COLOR_ACCENTS`, nilai c1 yang sama). Akun yang dikenal namanya membawa
aksen pastel sendiri di `account-meta.js` `BY_NAME` (jojo `#f48fb1`,
piu `#ffb74d`, miyung `#4db6ac`, ponyo `#ba68c8`, milky `#81c784`,
momo `#64b5f6`, bubu `#e57373`, muci `#ffd54f`) — itu aksen label/ruang,
bukan warna ubin avatar.

Avatar bawaan (v1.5.2, `lib/pixel-avatar.js`): ubin sudut membulat
(`rx=48` pada viewBox 200 ≈ 24%) berisi inisial piksel 7×9:
- Inisial (`initialsOf`): kata pertama nama; huruf pertama kapital + huruf
  kedua kecil ("Muci" → "Mu"); bawaan "Mu" bila kosong.
- Geometri varian penuh: sel 10 satuan, bayangan keras offset 4 satuan,
  grid digeser 1 sel dari tepi; huruf menempati 85% lebar ubin.
- Lapisan: ubin isi `c1` → bayangan bentuk huruf diperluas (dilasi 3×3)
  warna `mix(c1, #140b02, 0.55)` → outline huruf `#221507` →
  huruf terisi gradasi per baris `mix(#ffffff, c2, 0.15 + 0.85·r/8)`.

## 7. Chrome jendela sesi — `index.html` `.webstrip` + `main.js` VIEW_TOP

- Geometri shell: header sesi 63px + strip web 34px (`main.js:69` VIEW_TOP=97).
- `.webstrip`: tinggi **34px**, latar `--panel2`, border bawah 1px `--line`,
  padding 0 18px, gap 8px, teks **12.5px** `--sub`; titik kunci 8×8 lingkaran
  (`--mut`, `--green` saat ok); nama sesi **weight 600** warna `--txt`;
  tombol navigasi rata kanan: 26×26px, radius 7px, tanpa latar/border bawaan,
  hover latar `--panel` + border `--line`.
