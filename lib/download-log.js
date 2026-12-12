'use strict';
// Log unduhan (Task 13, ATM Musenatix) — modul murni, tanpa Electron.
//
// Satu entri mencatat HASIL AKHIR sebuah unduhan dari satu akun:
//   { id, accountId, filename, url, state, bytesReceived, totalBytes, reason, ts }
// state: 'selesai' | 'gagal' | 'dibatalkan'. State 'mengunduh' TIDAK
// pernah disimpan — hanya hasil akhir yang masuk log.
// reason: null bila selesai; kalau tidak, state mentah event 'done'
// Electron ('interrupted' | 'cancelled'). Electron 33 tidak menyediakan
// getLastError() pada DownloadItem, jadi tidak ada pesan sebab yang
// lebih rinci dari ini — panel menampilkan alasan itu apa adanya.
//
// BATAS YANG DICATAT — hasil uji, 7 Des 2026, Electron 33.4.11:
// unduhan `blob:` yang dipicu klik anchor oleh JS halaman TERTANGKAP
// oleh `will-download` (diuji di halaman lokal: anchor download ke
// URL.createObjectURL(blob) -> will-download fired, done completed,
// berkas tersimpan utuh). Jadi kasus blob-anchor biasa MASUK log.
// Yang belum teruji: jalur pemicu blob lain (mis. downloadURL,
// service worker, menu konteks simpan) dan halaman muse.ai yang asli
// — itu tetap utang uji lapangan. Batas ini dicatat, bukan diakali
// dengan menyuntik skrip ke halaman akun.

const MAKS_LOG_UNDUHAN = 200;

// Petakan state event 'done' Electron ke label log.
const DONE_STATE_KE_LOG = {
  completed: 'selesai',
  cancelled: 'dibatalkan',
  interrupted: 'gagal',
};
const STATE_LOG_VALID = new Set(['selesai', 'gagal', 'dibatalkan']);

function buatEntriUnduhan(raw) {
  const r = raw && typeof raw === 'object' ? raw : {};
  const state = DONE_STATE_KE_LOG[r.doneState] || 'gagal';
  return {
    id: String(r.id || ''),
    accountId: String(r.accountId || ''),
    filename: String(r.filename || ''),
    url: String(r.url || ''),
    state,
    bytesReceived: Number.isFinite(r.bytesReceived) ? r.bytesReceived : 0,
    totalBytes: Number.isFinite(r.totalBytes) ? r.totalBytes : 0,
    // Selesai tidak butuh sebab; gagal/dibatalkan menyimpan state mentahnya.
    // doneState yang tidak dikenal / hilang dicatat 'unknown' — bukan ditebak
    // sebagai 'interrupted' (fix round 1, review M-2).
    reason: state === 'selesai' ? null : String(r.doneState || 'unknown'),
    ts: Number.isFinite(r.ts) ? r.ts : Date.now(),
  };
}

// Tambah satu entri; bila melewati cap, entri terlama dibuang.
function tambahUnduhan(log, entri) {
  const next = Array.isArray(log) ? log.slice() : [];
  next.push(entri);
  return next.length > MAKS_LOG_UNDUHAN
    ? next.slice(next.length - MAKS_LOG_UNDUHAN)
    : next;
}

// Baca berkas log dengan aman: JSON rusak, bukan array, atau entri cacat
// (tanpa id, state di luar tiga label, tanpa ts) dibuang tanpa melempar.
function parseLogUnduhan(text) {
  let parsed;
  try {
    parsed = JSON.parse(text);
  } catch (_) {
    return [];
  }
  if (!Array.isArray(parsed)) return [];
  return parsed.filter(e => e && typeof e === 'object'
    && typeof e.id === 'string' && e.id
    && typeof e.accountId === 'string'
    && typeof e.filename === 'string'
    && STATE_LOG_VALID.has(e.state)
    && Number.isFinite(e.ts));
}

module.exports = { MAKS_LOG_UNDUHAN, buatEntriUnduhan, tambahUnduhan, parseLogUnduhan };
