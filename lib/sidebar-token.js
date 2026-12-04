// Sidebar token bar model for Muse Hub (v1.5.9). Single source of
// truth: the main process require()s this file for tests, the shell
// page loads it with a classic <script> tag (window.MUSE_SIDEBAR_TOKEN).
//
// The sidebar account list carries a slim token bar under each
// account's name + status. The bar is fed by the SAME display model
// the Home cards, info panel and session chip use (lib/token-usage,
// carried on state as acct.tokenUsage) — this module only decides how
// that model appears in the sidebar:
//
//   - usable model  -> { kind: 'bar', percent, label, warn }
//   - no model yet  -> { kind: 'empty' } and the shell shows the dim
//     "Token belum dimuat" text WITHOUT a bar. A 0% bar would claim a
//     measured usage that was never loaded.
//
// The warn rule mirrors lib/quota-warn exactly (Weekly >= 80% OR a
// server quota status other than SUFFICIENT); the test suite
// cross-checks both implementations on the same input matrix so the
// two can never drift apart silently.
(function (root, factory) {
  const data = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = data;
  root.MUSE_SIDEBAR_TOKEN = data;
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  const WARN_THRESHOLD = 80; // same value as lib/quota-warn

  function sidebarTokenModel(tokenUsage) {
    if (!tokenUsage || typeof tokenUsage !== 'object') return { kind: 'empty' };
    const raw = tokenUsage.weeklyPercent;
    if (!Number.isFinite(raw)) return { kind: 'empty' };
    const percent = Math.min(100, Math.max(0, raw));
    const statusWarn = typeof tokenUsage.quotaStatus === 'string'
      && tokenUsage.quotaStatus !== '' && tokenUsage.quotaStatus !== 'SUFFICIENT';
    return {
      kind: 'bar',
      percent,
      label: Math.round(percent) + '%',
      warn: percent >= WARN_THRESHOLD || statusWarn,
    };
  }

  return { sidebarTokenModel, WARN_THRESHOLD };
});
