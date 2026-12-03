# Muse Hub

Satu aplikasi desktop untuk banyak akun Muse. Tiap akun punya tab dan sesi loginnya sendiri — tersimpan lokal di PC kamu dan terpisah satu sama lain — jadi kamu bisa berpindah akun tanpa keluar-masuk berulang kali.

![Muse Hub](https://img.shields.io/badge/platform-Windows-blue)

## Fitur

- **Banyak akun, satu aplikasi** — tiap akun Muse berjalan di sesinya sendiri (partisi terpisah), login tetap tersimpan di PC dan tidak tercampur antar-akun.
- **Notifikasi balasan selesai** — toast Windows saat balasan akun selesai, lengkap dengan penghitung belum dibaca per akun, badge angka di taskbar, dan daftar akun yang naik sendiri mengikuti aktivitas terbaru.
- **Kuota token per akun** — Beranda menampilkan paket, pemakaian batas mingguan, dan sisa token tambahan tiap akun, dibaca langsung dari data akun itu sendiri.
- **Mode gelap menyatu** — satu saklar mengatur tema kerangka aplikasi sekaligus isi muse.ai (lewat preferensi warna sistem).
- **Avatar piksel bawaan** — inisial akun digambar sebagai wordmark piksel bergaya judul game; foto kustom per akun juga didukung.
- **Cek update** — aplikasi memeriksa rilis terbaru di repo ini dan menawarkan unduhan; tidak pernah memasang apa pun secara otomatis.

## Instalasi

1. Unduh `MuseHub-v<versi>-portable.zip` dari halaman [Releases](../../releases).
2. Ekstrak ke folder mana pun.
3. Jalankan `MuseMulti.exe`.

Aplikasi ini portable — tanpa installer. Semua data (akun, sesi, statistik) tersimpan lokal di `%APPDATA%\muse-multi` di PC kamu sendiri; menghapus folder program tidak menghapus data itu.

## Pengembangan

```bash
npm install
npm start   # menjalankan aplikasi (Electron)
npm test    # test logika (node --test)
```

Kode sumber aplikasi desktop ada di berkas akar (`main.js`, `preload.js`, `index.html`, `lib/`). Folder `android/` berisi sumber eksperimen Android.

## Kredit

Dikembangkan oleh **Pican Dev — Gege Vision**.

## Disclaimer

Muse Hub adalah aplikasi pribadi dan **bukan produk resmi Meta**. Muse adalah layanan dan merek milik Meta. Login selalu dilakukan di halaman Muse sendiri — aplikasi ini tidak pernah melihat atau menyimpan kata sandi kamu. Memakai banyak akun sekaligus sepenuhnya tanggung jawab pemakai.
