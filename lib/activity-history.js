'use strict';
// Riwayat balasan per hari untuk grafik "Aktivitas 7 hari" di Beranda.
//
// Murni: tidak membaca jam sistem, tidak menyentuh berkas, tidak
// memanggil modul lain. Tanggal selalu 'YYYY-MM-DD' (lokal pemanggil).
// Label hari (nama singkat ID/EN) dilewatkan pemanggil sebagai fungsi
// supaya lib ini tidak bergantung pada kamus i18n.

const DAY_MS = 24 * 60 * 60 * 1000;
const DAY_RE = /^(\d{4})-(\d{2})-(\d{2})$/;

// 'YYYY-MM-DD' -> milidetik UTC tengah malam, atau NaN bila tidak valid.
// UTC dipakai supaya hitung mundur 7 hari tidak goyah oleh DST lokal.
function parseDay(dateStr) {
  const m = DAY_RE.exec(String(dateStr || ''));
  if (!m) return NaN;
  return Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
}

function formatDay(utcMs) {
  return new Date(utcMs).toISOString().slice(0, 10);
}

// tambahHari(history, dateStr): salinan baru history dengan hitungan
// hari itu +1. Objek asal tidak diubah; history tak valid = {} kosong.
function tambahHari(history, dateStr) {
  const next = {};
  if (history && typeof history === 'object') {
    for (const k of Object.keys(history)) next[k] = history[k];
  }
  const key = String(dateStr);
  next[key] = (Number.isFinite(next[key]) ? next[key] : 0) + 1;
  return next;
}

// tujuhBatang(history, todayStr, labelHari): 7 batang berakhir hari
// ini, paling lama dulu -> [{ label, value }]. Hari tanpa balasan
// bernilai 0 — bukan hilang dari grafik. labelHari(dateStr) opsional;
// tanpa itu labelnya tanggal itu sendiri ('YYYY-MM-DD').
function tujuhBatang(history, todayStr, labelHari) {
  const todayMs = parseDay(todayStr);
  if (!Number.isFinite(todayMs)) return [];
  const h = (history && typeof history === 'object') ? history : {};
  const bars = [];
  for (let i = 6; i >= 0; i--) {
    const day = formatDay(todayMs - i * DAY_MS);
    const value = Number.isFinite(h[day]) ? h[day] : 0;
    bars.push({
      label: typeof labelHari === 'function' ? labelHari(day) : day,
      value,
    });
  }
  return bars;
}

module.exports = { tambahHari, tujuhBatang };
