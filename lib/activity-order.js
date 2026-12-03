'use strict';
// Sidebar account ordering by latest reply activity.
//
// Owner decision (3 Dec 2026, 19:04): the sidebar account list reorders
// itself — when a reply finishes on an account, that account moves to the
// top, like a chat list. Only reply-finished events feed this ordering
// (main.js stamps `lastActivityAt` nowhere else); clicks and navigation
// never move the list.
//
// Accounts carry `lastActivityAt` (ms epoch) or null when they have never
// had activity. Sorting rules:
//   - accounts with activity come first, newest activity first;
//   - accounts without activity follow, in their existing (add) order;
//   - ties keep the previous relative order (stable sort).

function activityTs(acct) {
  const t = acct && acct.lastActivityAt;
  return Number.isFinite(t) ? t : null;
}

// Returns a NEW array; the input is not mutated.
function sortAccounts(list) {
  return (Array.isArray(list) ? list : [])
    .map((acct, i) => ({ acct, i }))
    .sort((a, b) => {
      const ta = activityTs(a.acct);
      const tb = activityTs(b.acct);
      if (ta === null && tb === null) return a.i - b.i;
      if (ta === null) return 1; // a has no activity: sinks below b
      if (tb === null) return -1;
      if (tb !== ta) return tb - ta; // newest first
      return a.i - b.i;
    })
    .map(x => x.acct);
}

// Stamp `id` with activity at `nowMs` and return the re-sorted NEW array.
// The input array and its objects are not mutated. Unknown ids simply get
// the re-sort.
function recordActivity(list, id, nowMs) {
  const stamped = (Array.isArray(list) ? list : []).map(acct =>
    acct && acct.id === id ? { ...acct, lastActivityAt: nowMs } : acct
  );
  return sortAccounts(stamped);
}

module.exports = { sortAccounts, recordActivity };
