'use strict';
// Logika murni Broadcast: kirim satu pesan ke beberapa akun sekaligus.
//
// Modul ini tidak tahu apa-apa soal Electron, DOM, atau pengiriman nyata
// (itu urusan main.js / room-send.js). Ia hanya mengatur siapa targetnya,
// mencatat hasil per akun, dan meringkas jalannya satu broadcast run.
//
// Alasan gagal memakai kosakata yang sama dengan pengirim per akun:
//   'login' | 'no-composer' | 'busy' | 'not-sent' | 'prev-pending' | 'dibatalkan'
// ('no-composer' / 'not-sent' dari lib/room-send.js; sisanya dari
// roomSendToAccount di main.js.)

const MAX_BROADCAST_TEXT = 2000;

// Target = id yang dipilih pengguna DAN akunnya tidak dimute. Urutan
// mengikuti urutan roster (accounts), bukan urutan klik, supaya stabil.
function selectBroadcastTargets(accounts, selectedIds) {
  const selected = new Set(Array.isArray(selectedIds) ? selectedIds : []);
  const targets = [];
  for (const acct of Array.isArray(accounts) ? accounts : []) {
    if (!acct || selected.has(acct.id) === false) continue;
    if (acct.muted) continue;
    targets.push(acct.id);
  }
  return targets;
}

// Satu run broadcast baru. Teks dipotong ke MAX_BROADCAST_TEXT (tanpa throw)
// supaya pesan yang terlalu panjang tetap terkirim sebagian, bukan gagal.
// `targetIds` disimpan apa adanya — summarizeBroadcastRun mengurutkan
// perAkun mengikuti urutan ini, bukan urutan hasil masuk.
function newBroadcastRun(id, text, targetIds) {
  const safeText = text == null ? '' : String(text);
  return {
    id: String(id),
    text: safeText.slice(0, MAX_BROADCAST_TEXT),
    createdAt: Date.now(),
    targetIds: Array.isArray(targetIds) ? targetIds.slice() : [],
    results: {},
  };
}

// Mencatat hasil kirim untuk satu akun. `result` berbentuk
// { ok: true, via: 'button' | 'enter' } atau { ok: false, reason: <alasan> }.
// Id di luar target ditolak mentah-mentah: run dikembalikan tanpa perubahan,
// supaya hasil nyasar (mis. akun dihapus dari target di tengah jalan) tidak
// mengotori ringkasan.
function recordBroadcastResult(run, accountId, result) {
  if (!run || !Array.isArray(run.targetIds) || run.targetIds.indexOf(accountId) === -1) {
    return run;
  }
  const res = result || {};
  run.results[accountId] = {
    ok: res.ok === true,
    reason: res.ok === true ? null : (res.reason == null ? null : String(res.reason)),
    via: res.ok === true ? (res.via == null ? null : String(res.via)) : null,
  };
  return run;
}

// Ringkasan run: total target, jumlah ok/gagal, dan status per akun.
// Akun yang belum ada hasilnya berstatus 'pending' (bukan gagal).
// Urutan perAkun mengikuti urutan target run.
function summarizeBroadcastRun(run) {
  const targetIds = run && Array.isArray(run.targetIds) ? run.targetIds : [];
  const perAkun = [];
  let ok = 0;
  let gagal = 0;
  for (const id of targetIds) {
    const res = run && run.results ? run.results[id] : undefined;
    if (!res) {
      perAkun.push({ id, status: 'pending', reason: null, via: null });
    } else if (res.ok) {
      ok += 1;
      perAkun.push({ id, status: 'ok', reason: null, via: res.via == null ? null : res.via });
    } else {
      gagal += 1;
      perAkun.push({ id, status: 'gagal', reason: res.reason == null ? null : res.reason, via: null });
    }
  }
  return { total: targetIds.length, ok, gagal, perAkun };
}

// Entri ringkas untuk riwayat broadcast (disimpan main.js ke histori).
function broadcastHistoryEntry(run) {
  const summary = summarizeBroadcastRun(run);
  return {
    id: run.id,
    ts: run.createdAt,
    text: run.text,
    total: summary.total,
    ok: summary.ok,
    gagal: summary.gagal,
  };
}

// Titik mulai Broadcast: halaman home (chat baru). URL dinormalisasi
// (garis miring akhir diabaikan) lalu dibandingkan persis dengan home:
// thread room (/thread/<id>), /thread/new, halaman login, dan origin
// lain semuanya BUKAN titik mulai. broadcastToAccount di main.js
// memakai ini sebelum memutuskan perlu navigasi ke home atau tidak.
function isBroadcastStartUrl(url, homeUrl) {
  if (typeof url !== 'string' || typeof homeUrl !== 'string') return false;
  const norm = (u) => {
    try {
      const parsed = new URL(u);
      return parsed.origin + parsed.pathname.replace(/\/+$/, '');
    } catch (_) { return null; }
  };
  const a = norm(url);
  const b = norm(homeUrl);
  return a !== null && b !== null && a === b;
}

module.exports = {
  MAX_BROADCAST_TEXT,
  selectBroadcastTargets,
  newBroadcastRun,
  recordBroadcastResult,
  summarizeBroadcastRun,
  broadcastHistoryEntry,
  isBroadcastStartUrl,
};
