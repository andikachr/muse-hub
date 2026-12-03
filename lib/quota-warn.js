'use strict';
// Quota-low warning logic (v1.5.6). Pure functions over the token
// display model from lib/token-usage — no I/O, no Electron.
//
// A warning is active when the Weekly usage reaches WARN_THRESHOLD
// percent, or when the server reports a quota status other than
// SUFFICIENT (e.g. the quota is exhausted). The toast is anti-spammed
// per reset cycle: the cycle is identified by the server's own reset
// label (resetText, e.g. "Weekly limit resets on 9 Dec"), which
// changes when a new cycle begins. The caller persists the cycle key
// it last toasted for; shouldToast compares.

const WARN_THRESHOLD = 80;

function evaluateQuota(model) {
  if (!model || typeof model !== 'object') return { warn: false, reason: null };
  if (Number.isFinite(model.weeklyPercent) && model.weeklyPercent >= WARN_THRESHOLD) {
    return { warn: true, reason: 'percent' };
  }
  if (typeof model.quotaStatus === 'string' && model.quotaStatus && model.quotaStatus !== 'SUFFICIENT') {
    return { warn: true, reason: 'status' };
  }
  return { warn: false, reason: null };
}

function resetKeyOf(model) {
  if (!model || typeof model !== 'object') return '';
  return typeof model.resetText === 'string' ? model.resetText : '';
}

// entry: the persisted per-account token-cache entry (may be null or
// carry warnedResetKey from an earlier toast).
function shouldToast(entry, model) {
  if (!evaluateQuota(model).warn) return false;
  const warned = entry && typeof entry.warnedResetKey === 'string' ? entry.warnedResetKey : null;
  return warned !== resetKeyOf(model);
}

module.exports = { WARN_THRESHOLD, evaluateQuota, resetKeyOf, shouldToast };
