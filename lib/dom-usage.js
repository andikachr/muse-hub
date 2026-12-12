'use strict';
// Parser murni teks panel Usage → model kuota cadangan (ATM Musenatix
// Task 9). Port dari `dariDom()` di
// android/app/src/main/java/id/gegevision/musehub/Kuota.java — regex dan
// langkahnya sama: baris "Usage", ±24 baris, potong di
// Language/Appearance/Meta Account/Redeem Invite Code, belah di
// "Additional tokens", regex `% used`, `weekly limit resets (on)`, nama
// paket = baris pendek pertama tanpa %/weekly/upgrade, `never expires`
// → permanen. Kembalikan null bila kedua persen kosong — jangan pernah
// mengarang model dari halaman tanpa penanda (review focus 4).
//
// Bentuk model mengikuti `toDisplayModel` di lib/token-usage.js (label
// server saja, angka mentah topup dibuang), ditambah satu kolom dari
// Kuota.java yang tidak punya padanan di model server:
// `additionalPermanent` (boolean, true bila blok Additional memuat
// "Never expires"). Kolom ini tidak dirender — ia hanya menjaga
// informasi "permanen" dari port tetap utuh, dan tangkapan mentah
// lengkapnya tersimpan di berkas diagnostik (main.js).
//
// Dua penyesuaian port, dicatat jujur:
// - Masukan boleh teks polos (innerText, seperti yang dibaca
//   MutationObserver Android) ATAU HTML mentah (seperti yang di-GET
//   `rediscoverTokenModel` dari /subscriptions): bila masukan tampak
//   seperti HTML, tag dilucuti dulu menjadi baris-baris teks. Tanpa ini
//   parser tidak akan pernah menemukan baris "Usage" di HTML.
// - Persen dijepit 0..100 (sama seperti `toDisplayModel` dan
//   `Model.dariPayloadBridge` di Kuota.java); `dariDom()` mentah tidak
//   menjepit, tapi model tampilan desktop tidak pernah memuat >100.
//   `weeklyValueLabel` diturunkan dari persen yang sudah dijepit
//   (fix M-1 review Task 9), supaya label tidak bertentangan dengan bar.
// - `resetText` dikembalikan dalam bentuk label lengkap
//   ("Weekly limit resets on Dec 12"), bukan tanggal saja seperti
//   `weeklyResetText` Kuota.java — supaya tampilannya identik dengan
//   model server (`toDisplayModel` memakai `statusSubtitle` utuh) dan
//   kunci dedup `quota-warn.resetKeyOf` tetap bekerja.

function decodeEntities(s) {
  return s
    .replace(/&nbsp;/gi, ' ')
    .replace(/&amp;/gi, '&')
    .replace(/&lt;/gi, '<')
    .replace(/&gt;/gi, '>')
    .replace(/&quot;/gi, '"')
    .replace(/&#39;|&apos;/gi, "'")
    .replace(/&#(\d+);/g, (_, code) => {
      const n = Number(code);
      return Number.isFinite(n) && n > 0 && n < 0x110000
        ? String.fromCodePoint(n)
        : '';
    });
}

// Bila masukan adalah HTML, lucuti tag menjadi pemisah baris supaya
// langkah berikutnya (yang bekerja per baris) melihat teks yang sama
// seperti innerText. Teks polos lewat tanpa perubahan.
function toLines(text) {
  let s = text;
  if (s.includes('<') && s.includes('>')) {
    s = s
      .replace(/<script[\s\S]*?<\/script>/gi, '\n')
      .replace(/<style[\s\S]*?<\/style>/gi, '\n')
      .replace(/<[^>]+>/g, '\n');
    s = decodeEntities(s);
  }
  return s.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
}

function clampPercent(n) {
  if (n === null || n === undefined || Number.isNaN(n)) return null;
  return Math.min(100, Math.max(0, Math.round(n)));
}

// text: innerText panel Usage (atau HTML mentah halaman /subscriptions).
// Kembali: { planLabel, weeklyPercent, weeklyValueLabel, resetText,
//   topupLabel, topupValueLabel, additionalPermanent } atau null.
function parseDomUsage(text) {
  try {
    if (typeof text !== 'string' || !text) return null;
    if (text.indexOf('% used') === -1 && text.indexOf('Weekly limit') === -1) {
      return null;
    }
    const lines = toLines(text);
    let ui = -1;
    for (let i = 0; i < lines.length; i++) {
      if (/^usage$/i.test(lines[i])) { ui = i; break; }
    }
    const slice = ui >= 0 ? lines.slice(ui + 1, ui + 24) : lines;
    let end = slice.length;
    for (let j = 0; j < slice.length; j++) {
      if (/^(language|appearance|meta account|redeem invite code)$/i.test(slice[j])) {
        end = j;
        break;
      }
    }
    const block = slice.slice(0, end);
    let ai = -1;
    for (let k = 0; k < block.length; k++) {
      if (/additional\s+tokens/i.test(block[k])) { ai = k; break; }
    }
    const wl = ai >= 0 ? block.slice(0, ai) : block;
    const al = ai >= 0 ? block.slice(ai) : [];
    const wt = wl.join('\n');
    const at = al.join('\n');
    const wpm = wt.match(/(\d{1,3})\s*%\s*used/i);
    const wrm = wt.match(/weekly\s+limit\s+resets?(?:\s+on)?\s+([^\n]+)/i);
    let plan = '';
    for (let p = 0; p < wl.length; p++) {
      const ln = wl[p];
      if (/%|\bweekly\b|\bupgrade\b|\bnever expires\b/i.test(ln)) continue;
      if (ln.length >= 2 && ln.length <= 36) { plan = ln; break; }
    }
    const apm = at.match(/(\d{1,3})\s*%\s*used(?:\s*\(([^)]+)\))?/i);
    const alm = at.match(/\(([^)]*(?:left|tokens)[^)]*)\)/i);
    const weeklyPercent = clampPercent(wpm ? parseInt(wpm[1], 10) : null);
    const topupPercent = clampPercent(apm ? parseInt(apm[1], 10) : null);
    if (weeklyPercent === null && topupPercent === null) return null;
    // Reset dalam bentuk label lengkap, seperti statusSubtitle server.
    // `wrm` menangkap sisa baris sesudah "resets (on)"; awalan "on"
    // dipertahankan hanya bila memang ada di teks sumber.
    let resetText = '';
    if (wrm) {
      const hadOn = /\bon\b/i.test(wrm[0].slice(0, wrm[0].length - wrm[1].length));
      resetText = 'Weekly limit resets' + (hadOn ? ' on' : '') + ' ' + wrm[1].trim();
    }
    return {
      planLabel: plan,
      weeklyPercent,
      weeklyValueLabel: wpm ? weeklyPercent + '% used' : null,
      resetText,
      topupLabel: ai >= 0 ? block[ai].slice(0, 60) : null,
      topupValueLabel: apm ? apm[0] : (alm ? alm[1].trim() : null),
      additionalPermanent: /never\s+expires/i.test(at),
    };
  } catch (_) {
    return null;
  }
}

module.exports = { parseDomUsage };
