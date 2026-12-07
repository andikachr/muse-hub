# PETA GAP PARITAS — Muse Hub Desktop (v1.8.0) vs APK Android (v1.7.0)

Arahan Owner 6 Des 2026: lantai fitur APK = paritas dengan Muse Hub
desktop ("Minimal fitur dll nya kaya versi desktop"). Peta ini
inventarisasi fitur desktop (dari source desktop di repo ini +
dokumen rilis v1.8.0) lawan keadaan APK sesudah v1.7.0, supaya
putaran paritas bisa langsung jalan dari sini.

Status: **ADA** (setara, mungkin beda mekanik) · **SEBAGIAN** ·
**BELUM**.

| # | Fitur desktop (v1.8.0) | APK v1.7.0 | Catatan paritas |
|---|---|---|---|
| 1 | Manajer sesi multi-akun: banyak akun login, terisolasi, ganti cepat | **ADA** | Inti sejak v1.0; APK: 12 slot dinamis, isolasi per proses + suffix direktori WebView. Desktop memakai profil Electron per akun. |
| 2 | Beranda kisi kartu akun (nama, avatar, status) | **ADA** | APK daftar kartu vertikal; desktop kisi. Selisih tampilan minor. |
| 3 | Bilah token/kuota per akun (Weekly %, Additional, sisa absolut, teks reset, pil paket) | **ADA** | v1.3.0, mekanisme sama (observer JS + aksi langganan). Angka asli menunggu uji login lapangan Owner. |
| 4 | Titik status akun jujur (login / perlu login / basi / belum dibuka) | **ADA** | v1.3.0, semantik sama: hijau hanya dari laporan segar. |
| 5 | Ruang Obrolan: umpan bersama, gelembung aksen per akun + pil relay, strip anggota, relay maks 3 ronde | **ADA** | v1.4.0. Beda mekanik: desktop mengirim lewat side chat khusus per akun di muse.ai; APK ruang lokal di perangkat + bel berupa pita konteks di jendela akun. Semantik mention/ronde/rantai identik. |
| 6 | Pengantaran relay OTOMATIS ke chat akun (akun benar-benar menerima & membalas di sesinya) | **BELUM** | Butuh kalibrasi DOM 3 ketuk per akun pada sesi login nyata (kontrak Fase 2) + penjaga referensi (konfirmasi hanya tombol YA, sidik balon, restore tanpa bendera tangkapan). Tidak bisa dibuktikan di MuMu tanpa login. Batu bangunannya SUDAH ada sejak v1.7.0: `KirimOtomatis` (kirim + verifikasi, Task 3) dan Broadcast Android (Task 4) — keduanya terbukti di MuMu tanpa login; yang belum ada adalah kalibrasi kirim ke chat akun di sesi login nyata. Broadcast BUKAN relay. |
| 7 | Notifikasi balasan relay selesai | **BELUM** | Heuristik DOM (berhenti mengetik / balon final) — bergantung #6. Sementara APK punya lencana "N bel menunggu" di Beranda + pita bel (SEBAGIAN untuk kebutuhan "ada yang menunggu"). Pengawas pesan v1.7.0 (baris #23) memberi notifikasi balasan selesai di perangkat sendiri, BUKAN notifikasi balasan relay — baris ini tetap BELUM. |
| 8 | Papan Kerja generik (papan dirender dari data `hub-data.json` payload v2, kontrak docs/FORMAT-PAPAN.md) | **ADA** | v1.6.0: renderer generik dari payload v2 lokal (+ fallback warisan v1). Beda mekanik pipa: desktop menerima kiriman sinkron cron; APK menerima berkas yang sama lewat impor manual (panel #13) — keputusan Muci: snapshot tidak naik ke tempat publik, tidak ada jalur sinkron rekaan. |
| 9 | Papan Stok Konten + tombol keputusan (ACC/Revisi/Tunda) + tulis-balik + item terkunci (DITAHAN) | **ADA** | v1.6.0: aksi mengikuti konfigurasi payload, item terkunci mati dua lapis (UI + lapisan data), keputusan tertulis ke `hub-decisions-out.jsonl` format persis desktop; tulis-balik ke kantor = ekspor berkas itu (share sheet) untuk diterapkan sinkron desktop. |
| 10 | Papan Microstock (data antrean Pinkle; keputusannya di desktop pun masih catat-saja) | **ADA** | v1.6.0: tampil + catat keputusan, sama seperti desktop v1.7 (record-only, tertulis di catatan kaki papannya). |
| 11 | Daftar Skill (panel katalog skill) | **ADA** | v1.6.0: dari panel skill payload yang sama (248+, 5 kelompok, 8 nama + "+N lagi"). Desktop sendiri tidak punya kotak pencarian di panel ini — APK pun tidak mengarangnya. |
| 12 | Pengaturan: label divisi + warna aksen bisa diedit | **SEBAGIAN** | v1.5.0: warna aksen per akun bisa diganti dari menu tekan-lama kartu (palet 8 warna desktop, ✓ pada warna aktif, tersimpan di roster dan dipakai avatar/gelembung/bar jendela). Label divisi: nama/ikon papan tampil dari payload sejak v1.6.0, tetapi panel edit label divisi ala Pengaturan desktop belum ada padanannya di APK. |
| 13 | Pengaturan: Sumber Data Papan (lokasi hub-data.json bisa diganti) | **ADA** | v1.6.0: panel Sumber Data Papan — impor berkas (SAF) ke penyimpanan aplikasi + status cap waktu/isi + ekspor berkas keputusan. Beda mekanik wajar: desktop mengganti JALUR berkas di PC; APK mengganti ISI berkas lokal lewat impor ulang. |
| 14 | Pengaturan: Bahasa ID/EN | **ADA** | v1.5.0: string UI utama ID/EN mengikuti kamus desktop lib/i18n-dict.js bila ada; pilihan tersimpan, berlaku ke semua layar. Teks protokol relay + label server kuota tidak diterjemahkan (sama seperti desktop). |
| 15 | Mode gelap | **ADA** | v1.5.0: token gelap desktop persis (DESAIN-DESKTOP.md), pilihan Terang/Gelap tersimpan dan berlaku ke Beranda, Pengaturan, Ruang, dan chrome jendela akun. |
| 16 | Panel Catatan Pembaruan (changelog dalam aplikasi) | **ADA** | v1.5.0: riwayat rilis APK dibundel per versi (sumber HASIL-APK.md), aturan desktop R23 — hanya keberhasilan; v0.1 yang ditolak Owner sengaja tidak dicatat. Entri versi terpasang bertanda pil "Versi kamu". |
| 17 | Cek pembaruan | **ADA** | v1.5.0: cek API publik GitHub (tanpa kredensial) vs versi terpasang, status jujur + tautan rilis. Rilis GitHub adalah paket DESKTOP — fungsi ini penunjuk status saja, TIDAK menawarkan unduh APK (koreksi dari catatan lama di baris ini). |
| 18 | Ikon aplikasi + avatar piksel per akun | **ADA** | Karya kucing resmi yang sama; avatar piksel porting dari lib/pixel-avatar.js sejak v1.2.0. |
| 19 | Broadcast ke semua akun (dialog/pemilih, hasil per akun, riwayat) | **ADA** | v1.7.0: desktop dialog Broadcast + riwayat kiriman (Task 1–2); APK layar Broadcast + `KirimOtomatis` (Task 3–4). Beda mekanik: desktop mengirim lewat view akun aktif; APK lewat WebView per slot + deteksi login (`login`/`no-composer`/`busy`). Kirim nyata (`ok`) ke akun login belum terbukti di lapangan — utang uji. BUKAN relay (#6/#7 tetap BELUM). |
| 20 | Bangunkan Semua (bangunkan semua akun login sekaligus) | **ADA** | v1.7.0: desktop notifikasi Windows per akun + cooldown 5 menit + akun muted dilewati (Task 5); APK notifikasi per slot (id 9201–9212) + tombol Lanjutkan (Task 6). Notifikasi nyata + ketuk-membuka-slot yang tepat + persistensi cooldown belum terbukti live — utang uji. |
| 21 | Batas tampilan/sesi hangat (warm-cap) | **ADA** | v1.7.0: desktop `pruneWarmViews` menutup view lama tanpa menghapus data login (Task 7); APK `cool()` membekukan proses slot + `hangat.json` bertahan (Task 8). Perilaku nyata di lapangan (RAM turun, login awet, log `[warm-cap]`) belum diobservasi — utang uji. |
| 22 | Probe kuota cadangan (DOM) + diagnostik | **ADA** | v1.7.0: desktop fallback `dariDom()` + penanda "Cadangan · DOM" di kartu/chip/sidebar (Task 9); APK `Diagnostik.java` + tombol Diagnostik di kartu kuota, tangkapan cap 24.000 karakter (Task 10). Apakah HTML `/subscriptions` benar-benar memuat panel Usage di halaman login belum terbukti — utang uji. |
| 23 | Pengawas pesan (saklar pantau + notifikasi balasan selesai) | **ADA** | v1.7.0: desktop saklar Pantau per kartu + guard snapshot di tengah prune (Task 11); APK `PengawasPesan` + chime 0,6 dtk + notifikasi 9300+slot, default MATI (Task 12). Lonceng/notifikasi live belum terbukti; vonis Owner tertunda soal event prompt dari perangkat lain yang tidak dijawab ~2 menit. |
| 24 | Log unduhan per akun/slot | **SEBAGIAN** | v1.7.0: desktop panel Log Unduhan cap 200 + `will-download` (Task 13); APK `LogUnduhanActivity` + `DownloadListener` + peralihan mengunduh → selesai/gagal (Task 14). SEBAGIAN: unduhan `blob:` TIDAK diimplementasi di APK (keputusan plan — butuh hook fetch global yang terlalu invasif); desktop menangkap blob-anchor biasa. Jalur tulis live di APK belum terbukti ujung-ke-ujung — utang uji. |
| 25 | Grafik batang 7 hari | **ADA** | v1.7.0: desktop batang 7 hari di statistik balasan (Task 15); APK grafik Aktivitas 7 hari dari `activity.json` (Task 16). Label hari 7–13 Des 2026 terverifikasi; sesi lewat jalur selain `bukaAkun()` tidak dihitung (sesuai spec). |
| 26 | Polish tampilan: wallpaper, tema Sistem, Grid/List | **ADA** | v1.7.0: desktop wallpaper gradasi + kustom + Grid/List (Task 17); APK wallpaper gradasi (nonaktif saat tema gelap — perbaikan Task 18 r1), tema Sistem, Grid/List (Task 18). Satu set gradasi untuk dua tema adalah keputusan sadar (kartu gelap tetap terbaca di atas gradasi terang). |
| 27 | Polish avatar: foto kustom + ambil dari halaman akun | **SEBAGIAN** | v1.7.0: desktop foto kustom (disalin ke userData) + scrape avatar dari halaman akun dengan skor sinyal (Task 17); APK foto kustom via SAF + unduh avatar latar ke roster (Task 18). SEBAGIAN: scrape avatar NYATA di akun login belum terbukti di lapangan di kedua platform — skor/pemilih terbukti lewat tes + MuMu slot kosong. |

## Usulan urutan putaran paritas (dari yang paling mandiri)

1. ~~**Pengaturan dasar + mode gelap + bahasa ID/EN** (#12 sebagian,
   #14, #15) — mandiri, tidak butuh pipa data baru.~~ **SELESAI —
   APK v1.5.0, 6 Des 2026** (lihat HASIL-APK.md seksi v1.5.0).
2. ~~**Catatan Pembaruan + Cek pembaruan** (#16, #17) — sumber rilis
   GitHub yang sudah ada.~~ **SELESAI — APK v1.5.0, 6 Des 2026**
   (dibangun dalam putaran yang sama dengan nomor 1).
3. ~~**Papan Kerja generik + Stok Konten + Microstock** (#8, #9, #10,
   #13) — satu putaran besar; prasyarat: keputusan pipa data
   VM → HP (dan tulis-baliknya).~~ **SELESAI — APK v1.6.0,
   6 Des 2026** (keputusan pipa: impor manual SAF + ekspor berkas
   keputusan; lihat HASIL-APK.md seksi v1.6.0).
4. ~~**Daftar Skill** (#11) — mengikuti pipa data putaran 3.~~
   **SELESAI — APK v1.6.0, 6 Des 2026** (dibangun dalam putaran
   yang sama dengan nomor 3).
5. **Relay otomatis penuh** (#6, #7) — prasyarat: perangkat dengan
   sesi login nyata untuk kalibrasi; ini sisa kontrak Fase 2 yang
   tertunda, bukan bagian paritas tampilan.
6. ~~**ATM Musenatix** (#19–#27: Broadcast, Bangunkan Semua,
   warm-cap, probe cadangan, pengawas, log unduhan, grafik 7 hari,
   polish) — satu putaran, dua platform sekaligus.~~ **SELESAI —
   APK v1.7.0 + desktop v1.8.0, 7 Des 2026** (lihat HASIL-APK.md
   seksi v1.7.0; #6/#7 tetap BELUM — relay bukan bagian putaran
   ini).
