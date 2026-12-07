'use strict';
// Per-account reply statistics: unread counters and replies-per-day.
//
// Plain serializable state, persisted by main.js to stats.json:
//   { date: 'YYYY-MM-DD', accounts: { <id>: { unread: 0, repliesToday: 0 } },
//     harian: { 'YYYY-MM-DD': n } }
// "repliesToday" rolls over when the local date changes; "unread" persists
// until the account's tab is opened (markOpened). "harian" is the reply
// history the home page's 7-day activity chart reads: one count per
// calendar day across ALL accounts, never reset by the rollover — only
// the per-account repliesToday counter resets. A reply counts here, a
// tab being opened (markOpened) does not.

const { tambahHari } = require('./activity-history');

function emptyStats(dateStr) {
  return { date: String(dateStr || ''), accounts: {}, harian: {} };
}

function ensure(statsObj, id) {
  if (!statsObj.accounts[id]) statsObj.accounts[id] = { unread: 0, repliesToday: 0, lastReplyAt: 0 };
  return statsObj.accounts[id];
}

// Returns true when a rollover happened.
function rolloverIfNeeded(statsObj, dateStr) {
  if (statsObj.date === dateStr) return false;
  statsObj.date = String(dateStr);
  for (const id of Object.keys(statsObj.accounts)) {
    statsObj.accounts[id].repliesToday = 0;
  }
  return true;
}

// 'YYYY-MM-DD' (local time) for a timestamp, or '' when unusable.
// Local getters on purpose: the caller's todayStr() uses the same
// local calendar, so a reply stamped at 23:55 lands on the same day
// the home page shows. Never called with "now" — only with nowMs.
function dateStrOf(ms) {
  const d = new Date(ms);
  if (!Number.isFinite(d.getTime())) return '';
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}

// A reply finished on account `id`. `viewing` is true when the user is
// already looking at that account's tab: the reply still counts for the
// day, but it is not "unread". `nowMs` (optional) stamps lastReplyAt so
// the info panel can honestly say when the last reply finished, and
// decides which day the reply counts toward in `harian`. Without a
// usable nowMs the day is unknown, so harian is left untouched.
function recordReply(statsObj, id, viewing, nowMs) {
  const entry = ensure(statsObj, id);
  entry.repliesToday += 1;
  if (!viewing) entry.unread += 1;
  if (Number.isFinite(nowMs)) {
    entry.lastReplyAt = nowMs;
    const day = dateStrOf(nowMs);
    if (day) statsObj.harian = tambahHari(statsObj.harian || {}, day);
  }
}

function markOpened(statsObj, id) {
  ensure(statsObj, id).unread = 0;
}

function dropAccount(statsObj, id) {
  delete statsObj.accounts[id];
}

// Totals for the home page and the taskbar badge. The badge number counts
// only accounts that are not muted; repliesToday counts everything.
function totals(statsObj, accountList) {
  let unreadTotal = 0;
  let unreadAll = 0;
  let repliesToday = 0;
  for (const acct of accountList || []) {
    const entry = statsObj.accounts[acct.id];
    if (!entry) continue;
    unreadAll += entry.unread;
    if (!acct.muted) unreadTotal += entry.unread;
    repliesToday += entry.repliesToday;
  }
  return { unreadTotal, unreadAll, repliesToday };
}

module.exports = { emptyStats, ensure, rolloverIfNeeded, recordReply, markOpened, dropAccount, totals };
