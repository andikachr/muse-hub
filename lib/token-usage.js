'use strict';
// Token-usage reading for muse.ai accounts (v1.5.4).
//
// The subscription state comes from a Next.js Server Action on
// https://muse.ai/ (POST body [{"includeAgreement":true}], header
// Next-Action: <action hash>). The response is RSC "flight" text: lines
// of the form `N:{json}`. The action hash is a build artifact of the
// muse.ai frontend and can change when the site redeploys, so callers
// re-discover it from the page's JS chunks (findActionCandidates /
// extractChunkUrls below) when the known hash stops working.
//
// HARD RULE for the display model: it carries ONLY the server's own
// labels. The raw topupBalance/topupTotal numbers are deliberately
// dropped — their unit is unknown (the captured payload pairs the raw
// value 40000000 with the server label "1B tokens left"), so any number
// derived from them would be a guess presented as fact.

const DEFAULT_ACTION_HASH = '406cd44441421b58cea8309747129141947de9f499';

function isObj(v) { return v !== null && typeof v === 'object'; }

function subscriptionFrom(parsed) {
  if (!isObj(parsed)) return null;
  if (parsed.success === false) return null;
  const sub = isObj(parsed.subscription) ? parsed.subscription : parsed;
  if (isObj(sub) && isObj(sub.usage)) return sub;
  return null;
}

// Parse an RSC flight response (or a plain JSON body) into the raw
// subscription object. Returns null for anything unusable; never throws.
function parseSubscriptionResponse(text) {
  try {
    if (typeof text !== 'string' || !text) return null;
    const whole = subscriptionFrom(safeParse(text));
    if (whole) return whole;
    for (const rawLine of text.split(/\r?\n/)) {
      const line = rawLine.replace(/^\d+:/, '');
      if (!line || line[0] !== '{') continue;
      const sub = subscriptionFrom(safeParse(line));
      if (sub) return sub;
    }
    return null;
  } catch (_) {
    return null;
  }
}

function safeParse(s) {
  try { return JSON.parse(s); } catch (_) { return null; }
}

function isStr(v) { return typeof v === 'string' && v.length > 0; }

// Build the ONLY shape the shell may render. Returns null when a
// required field is missing — a partial quota display would mislead.
function toDisplayModel(sub, fetchedAt) {
  try {
    if (!isObj(sub) || !isObj(sub.usage)) return null;
    if (!isStr(sub.usageRowLabel)) return null;
    if (!Number.isFinite(sub.usage.percentUsed)) return null;
    if (!isStr(sub.topupRowLabel) || !isStr(sub.topupRowValueLabel)) return null;
    let resetText = '';
    if (isStr(sub.statusSubtitle)) {
      resetText = sub.statusSubtitle;
    } else if (Number.isFinite(sub.usage.resetsAt)) {
      const d = new Date(sub.usage.resetsAt * 1000);
      if (!Number.isNaN(d.getTime())) {
        resetText = 'Weekly limit resets ' + d.toLocaleDateString('id-ID', { day: 'numeric', month: 'short', year: 'numeric' });
      }
    }
    return {
      planLabel: sub.usageRowLabel,
      planName: isObj(sub.tier) && isStr(sub.tier.name) ? sub.tier.name : null,
      weeklyPercent: Math.min(100, Math.max(0, sub.usage.percentUsed)),
      weeklyValueLabel: isStr(sub.usageRowValueLabel) ? sub.usageRowValueLabel : null,
      resetText,
      quotaStatus: isStr(sub.usage.quotaStatus) ? sub.usage.quotaStatus : null,
      topupLabel: sub.topupRowLabel,
      topupValueLabel: sub.topupRowValueLabel,
      fetchedAt: Number.isFinite(fetchedAt) ? fetchedAt : null,
    };
  } catch (_) {
    return null;
  }
}

// Find candidate Next-Action hashes (40 hex chars) in a JS chunk,
// ordered by proximity to the anchor string (the action's argument
// name) so the most plausible hash is tried first. Without the anchor,
// plain occurrence order. Unique, at most 8.
function findActionCandidates(chunkText, anchor = 'includeAgreement') {
  if (typeof chunkText !== 'string' || !chunkText) return [];
  const anchorIdx = [];
  if (typeof anchor === 'string' && anchor) {
    let i = chunkText.indexOf(anchor);
    while (i !== -1) { anchorIdx.push(i); i = chunkText.indexOf(anchor, i + anchor.length); }
  }
  const seen = new Map(); // hash -> first index
  const re = /(?<![0-9a-fA-F])[0-9a-fA-F]{40}(?![0-9a-fA-F])/g;
  let m;
  while ((m = re.exec(chunkText)) !== null) {
    if (!seen.has(m[0])) seen.set(m[0], m.index);
  }
  const list = [...seen.entries()].map(([hash, idx]) => {
    let dist = 0;
    if (anchorIdx.length) {
      dist = Math.min(...anchorIdx.map(a => Math.abs(idx - a)));
    }
    return { hash, idx, dist };
  });
  list.sort((a, b) => (a.dist - b.dist) || (a.idx - b.idx));
  return list.slice(0, 8).map(x => x.hash);
}

// Absolute, unique URLs of the page's Next.js chunk scripts, at most 200.
// Chunk path changed 8 Dec 2026: /_next/static/chunks/ became
// /_next/static/immutable/chunks/ (Turbopack) and the old exact filter
// matched nothing, so hash re-discovery silently found zero chunks and
// every account stayed stale. Accept any /_next/static/ .js script.
function extractChunkUrls(html, baseUrl) {
  if (typeof html !== 'string' || !html) return [];
  const out = [];
  const seen = new Set();
  const re = /<script\b[^>]*\bsrc\s*=\s*["']([^"']+)["']/gi;
  let m;
  while ((m = re.exec(html)) !== null) {
    const src = m[1];
    if (!src.includes('/_next/static/')) continue;
    let url;
    try { url = new URL(src, baseUrl); } catch (_) { continue; }
    if (!url.pathname.endsWith('.js')) continue;
    if (seen.has(url.href)) continue;
    seen.add(url.href);
    out.push(url.href);
    if (out.length >= 200) break;
  }
  return out;
}

module.exports = {
  DEFAULT_ACTION_HASH,
  parseSubscriptionResponse,
  toDisplayModel,
  findActionCandidates,
  extractChunkUrls,
};
