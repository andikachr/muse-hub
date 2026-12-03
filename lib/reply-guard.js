'use strict';

// Acceptance guard for reply-finished events arriving from a tab, living
// in the main process. The in-page marker channel can in principle be
// imitated by page content, so the main process re-checks two things
// before an event is allowed to touch stats or fire a notification:
//   1. the tab must currently be showing the app origin — a page on any
//      other origin (e.g. a link opened inside the tab) cannot report;
//   2. a per-account cooldown — one account cannot report two finishes
//      within the cooldown window, which caps notification spam.
// Pure logic (no Electron imports) so it is unit-testable.

function createReplyGuard(options) {
  const cooldownMs = options && typeof options.cooldownMs === 'number' ? options.cooldownMs : 3000;
  const lastAcceptedAt = new Map();

  function accept(accountId, currentUrl, appOrigin, now) {
    if (!accountId || typeof currentUrl !== 'string' || !currentUrl) return false;
    if (typeof appOrigin !== 'string' || !appOrigin) return false;
    if (currentUrl.indexOf(appOrigin) !== 0) return false;
    const t = typeof now === 'number' ? now : Date.now();
    const last = lastAcceptedAt.get(accountId);
    if (last !== undefined && t - last < cooldownMs) return false;
    lastAcceptedAt.set(accountId, t);
    return true;
  }

  return { accept };
}

module.exports = { createReplyGuard };
