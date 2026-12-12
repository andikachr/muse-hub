'use strict';
// Logika murni Bangunkan Semua (ATM Musenatix Task 5): cooldown antar
// dua kali membangunkan semua akun.
//
// Modul ini tidak tahu apa-apa soal Electron, notifikasi, atau akun
// (itu urusan main.js). Ia hanya menjawab: bolehkah membangunkan
// sekarang, dan berapa lama lagi bila belum boleh. Jam disuntik
// (nowMs) supaya tesnya deterministik.

const COOLDOWN_MS = 5 * 60 * 1000; // 300000 ms = 5 menit

// lastAt = ms epoch saat terakhir minimal satu notifikasi terkirim,
// atau null bila belum pernah. nowMs = jam saat ini (ms epoch).
// Kembali { boleh, sisaMs } — sisaMs 0 bila boleh.
function bolehBangunkan(lastAt, nowMs) {
  if (lastAt == null || !Number.isFinite(Number(lastAt))) {
    return { boleh: true, sisaMs: 0 };
  }
  const sisaMs = Number(lastAt) + COOLDOWN_MS - nowMs;
  if (sisaMs <= 0) return { boleh: true, sisaMs: 0 };
  return { boleh: false, sisaMs };
}

// Alasan sebuah akun dilewati Bangunkan Semua — 'muted' |
// 'belum-dibuka' | 'login' — atau null bila akun boleh dibangunkan.
// `needsLogin` disuntik dari main.js supaya modul ini tetap murni
// (fungsi yang sama dipakai publicState dan bangunkanSemua).
//
// Urutan saringan mengikuti semantik produk: akun muted dikecualikan
// DULU, sebelum login/belum-dibuka — sama seperti Broadcast
// (lib/broadcast.js: selectBroadcastTargets) dan handleReplyFinished
// (main.js): tombol mute berlabel "Bisukan notifikasi", jadi akun yang
// dibisukan tidak boleh menerima notifikasi apa pun, apa pun status
// loginnya. Dukungan notifikasi (Notification.isSupported) TIDAK di
// sini: itu keadaan lingkungan Electron, tetap dicek di main.js.
function alasanLewatiBangunkan(acct, url, needsLogin) {
  if (acct && acct.muted) return 'muted';
  if (!url) return 'belum-dibuka';
  if (typeof needsLogin === 'function' && needsLogin(url)) return 'login';
  return null;
}

module.exports = { COOLDOWN_MS, bolehBangunkan, alasanLewatiBangunkan };
