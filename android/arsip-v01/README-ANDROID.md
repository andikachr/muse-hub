# Muse Multi Mobile (Android) — v0.1

Versi Android dari Muse Multi desktop. Satu Activity, tab akun di atas,
tiap akun membuka https://muse.ai di WebView-nya sendiri.

## Cara build di VM ini (TANPA Gradle)

Gradle TIDAK bisa dipakai di VM kantor: koneksi loopback TCP proses Java
diintersep runtime (uji Java murni membaca banner "muse:..." alih-alih data
server lokal), sehingga protokol client<->daemon Gradle selalu korup
("Unexpected type tag 109"). Karena itu build memakai pipeline manual:

    bash build-manual.sh

Isi pipeline: javac -> d8 -> aapt2 link -> sisip classes.dex -> zipalign ->
apksigner (kunci debug yang dibuat otomatis di build-manual/debug.keystore).

Di mesin normal (PC/Mac/Linux biasa), proyek Gradle standar di folder ini
(settings.gradle, app/build.gradle, AGP 8.5.2) juga bisa dipakai:
`gradle assembleDebug`.

## Toolchain (terpasang 2 Des 2026)

- JDK 17: `apt install openjdk-17-jdk-headless`
- Gradle 8.9: ~/workspace/tools/gradle/ (terpasang, tapi tak terpakai — lihat atas)
- Android SDK: ~/workspace/tools/android-sdk/
  - cmdline-tools dari dl.google.com (sdkmanager GAGAL di VM ini: bug
    tunneling proxy JDK; komponen SDK diunduh manual via curl dari
    katalog resmi repository2-1.xml lalu disusun manual)
  - platforms/android-34, build-tools/34.0.0, platform-tools
- Dependensi: androidx.webkit:webkit:1.11.0 (AAR dari Google Maven,
  classes.jar di libs/), androidx.annotation 1.2.0 (libs/)

## BATASAN JUJUR — baca sebelum berharap

1. **Partisi sesi per akun TIDAK setara desktop.** Electron memakai
   session partition per akun yang benar-benar terisolasi. Android WebView
   tidak punya itu.
2. Yang v0.1 lakukan: bila WebView di HP mendukung
   `WebViewFeature.MULTI_PROFILE` (androidx.webkit), tiap akun dipasangi
   profil bernama sendiri (`ProfileStore` + `WebViewCompat.setProfile`)
   → cookie & penyimpanan terpisah per profil. Ini dukungan dari penyedia
   WebView (umumnya Chrome WebView versi baru), BUKAN jaminan.
3. Bila fitur itu TIDAK didukung perangkat, semua akun berbagi profil
   default → **cookie/login bisa bercampur antar akun**. Aplikasi
   menampilkan peringatan ini di layarnya sendiri (baris status di bawah
   tab), jujur sesuai keadaan perangkat.
4. `WebView.setDataDirectorySuffix` bukan jalan keluar: hanya berlaku
   untuk proses terpisah dan mengunci satu suffix per proses.
5. Semua WebView akun yang pernah dibuka disimpan di RAM selama aplikasi
   hidup — banyak akun = berat. Belum ada pemusnahan WebView latar.
6. Belum diuji di perangkat Android fisik/emulator (VM ini tanpa emulator);
   verifikasi sejauh ini: kompilasi bersih, dex memuat MainActivity +
   ProfileStore/WebViewCompat, signature debug terverifikasi apksigner,
   badging aapt2 benar (paket com.gegevision.musemulti, versi 0.1,
   minSdk 26, targetSdk 34).
7. APK ditandatangani kunci DEBUG — hanya untuk uji/sideload, bukan rilis
   Play Store.

## Fitur v0.1

- Tab akun: tambah akun (nama bebas), ganti tab, tekan-lama tab untuk hapus
  akun (profil ikut dihapus bila multi-profile aktif).
- Nama akun tersimpan persisten (SharedPreferences).
- Tombol Back menavigasi mundur di WebView aktif.
- Baris status di dalam aplikasi menyatakan mode profil perangkat itu.
