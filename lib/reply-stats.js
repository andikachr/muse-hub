'use strict';
// Per-account reply statistics: unread counters and replies-per-day.
//
// Plain serializable state, persisted by main.js to stats.json:
//   { date: 'YYYY-MM-DD', accounts: { <id>: { unread: 0, repliesToday: 0 } } }
// "repliesToday" rolls over when the local date changes; "unread" persists
// until the account's tab is opened (markOpened).

function emptyStats(dateStr) {
  return { date: String(dateStr || ''), accounts: {} };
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

// A reply finished on account `id`. `viewing` is true when the user is
// already looking at that account's tab: the reply still counts for the
// day, but it is not "unread". `nowMs` (optional) stamps lastReplyAt so
// the info panel can honestly say when the last reply finished.
function recordReply(statsObj, id, viewing, nowMs) {
  const entry = ensure(statsObj, id);
  entry.repliesToday += 1;
  if (!viewing) entry.unread += 1;
  if (Number.isFinite(nowMs)) entry.lastReplyAt = nowMs;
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
