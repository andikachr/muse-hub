'use strict';
// Logika murni warm-cap (ATM Musenatix Task 7): pilih korban prune
// dari daftar akun yang sedang hangat (punya view), supaya yang hangat
// tinggal WARM_CAP = 3 — sama seperti Musenatix.
//
// Modul ini tidak tahu apa-apa soal Electron, view, atau window
// (itu urusan main.js: pruneWarmViews). Ia hanya menjawab, dari MRU
// (acct.lastActivityAt via noteActivity): akun mana yang boleh
// didinginkan, terlama dulu.
//
// Aturan yang mengikat (rencana + review focus 3):
// - Korban = kelebihan di atas cap, diurutkan lastActivityAt menaik
//   (terlama dulu). Akun tanpa aktivitas (null) dihitung paling lama.
// - activeId TIDAK PERNAH jadi korban (tab yang sedang dipakai).
// - Id di pendingIds (roomPending — kirim tertunda) TIDAK PERNAH jadi
//   korban. Bila pengecualian ini membuat hangat tetap di atas cap,
//   biarkan di atas cap — main.js mencatatnya di log, bukan
//   menghancurkan kirim yang sedang berjalan.
// - pendingIds boleh Set (seperti yang dipakai main.js: new Set dari
//   roomPending.keys()) atau array; undefined/null = tidak ada yang
//   pending.

const WARM_CAP = 3;

// accounts: array { id, lastActivityAt } — hanya akun yang sedang
// hangat (punya view) yang boleh masuk; akun dingin tidak punya view
// untuk dihancurkan. activeId: id akun yang sedang tampil (atau
// 'home'/'settings'/... bila bukan akun — tidak ada yang cocok).
// pendingIds: Set/array id akun dengan kirim tertunda, atau
// undefined. cap: default WARM_CAP.
// Kembali: array id korban, terlama dulu.
function pilihKorbanWarm(accounts, activeId, pendingIds, cap = WARM_CAP) {
  const list = Array.isArray(accounts) ? accounts : [];
  const capNum = Number(cap);
  const batas = Number.isFinite(capNum) && capNum >= 0 ? capNum : WARM_CAP;
  const kelebihan = list.length - batas;
  if (kelebihan <= 0) return [];
  const pending = pendingIds instanceof Set
    ? pendingIds
    : new Set(Array.isArray(pendingIds) ? pendingIds : []);
  // MRU menaik: terlama dulu. null/undefined/invalid = 0 (paling lama,
  // konsisten dengan addAccount: "no activity yet: sorts below active
  // accounts"). Sortir stabil: seri menjaga urutan daftar masuk.
  const terurut = [...list].sort((a, b) => {
    const ta = Number(a && a.lastActivityAt) || 0;
    const tb = Number(b && b.lastActivityAt) || 0;
    return ta - tb;
  });
  const korban = [];
  for (const acct of terurut) {
    if (korban.length >= kelebihan) break;
    if (!acct || acct.id == null) continue;
    if (acct.id === activeId) continue;
    if (pending.has(acct.id)) continue;
    korban.push(acct.id);
  }
  return korban;
}

module.exports = { WARM_CAP, pilihKorbanWarm };
