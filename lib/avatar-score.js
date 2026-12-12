'use strict';
// Avatar scoring (Task 17, ATM Musenatix — polish P2). Pure port of the
// MultimuseBridge avatar probe (bedah §3.2): scan the <img> elements of
// an account page and score them — top-right position, clickable, inside
// a header, and the words avatar/profile. The main process runs the DOM
// scan inside the account view and calls pickAvatarUrl here with plain
// descriptors, so this module never touches Electron or the DOM and is
// unit-testable on its own.
//
// A candidate only wins when it is confident: score >= MIN_SCORE and at
// least one strong signal (header+clickable, an avatar/profile keyword,
// or the top-right corner). A lone header logo must never become an
// avatar — that is why the header bonus alone is not enough.

const MIN_SCORE = 40;

function scoreAvatarImage(img, viewport) {
  if (!img || typeof img.src !== 'string') return -1;
  const src = img.src.trim();
  if (!/^https?:\/\//i.test(src)) return -1; // empty / data: / blob: never win
  const w = Number(img.width) || 0;
  const h = Number(img.height) || 0;
  if (w <= 0 || h <= 0) return -1; // invisible image
  let s = 0;
  if (img.inHeader) s += 40;
  if (img.clickable) s += 30;
  const text = String(img.text || '').toLowerCase();
  if (text.includes('avatar')) s += 25;
  else if (text.includes('profile')) s += 15;
  const vw = viewport && Number(viewport.width) > 0 ? Number(viewport.width) : 1280;
  const vh = viewport && Number(viewport.height) > 0 ? Number(viewport.height) : 800;
  const cx = (Number(img.x) || 0) + w / 2;
  const cy = (Number(img.y) || 0) + h / 2;
  if (cx >= vw * 0.75 && cy <= vh * 0.15) s += 30;
  else if (cx >= vw * 0.6 && cy <= vh * 0.3) s += 10;
  const ratio = w / h;
  if (ratio >= 0.7 && ratio <= 1.4 && w >= 20 && h >= 20 && w <= 120 && h <= 120) s += 10;
  else if (w < 16 || h < 16) s -= 20;
  else if (Math.max(w, h) > 200) s -= 10;
  return s;
}

function strongSignal(img, viewport) {
  const text = String((img && img.text) || '').toLowerCase();
  if (text.includes('avatar') || text.includes('profile')) return true;
  if (img && img.inHeader && img.clickable) return true;
  const vw = viewport && Number(viewport.width) > 0 ? Number(viewport.width) : 1280;
  const vh = viewport && Number(viewport.height) > 0 ? Number(viewport.height) : 800;
  const w = Number(img.width) || 0;
  const h = Number(img.height) || 0;
  const cx = (Number(img.x) || 0) + w / 2;
  const cy = (Number(img.y) || 0) + h / 2;
  return cx >= vw * 0.6 && cy <= vh * 0.3;
}

// Best avatar URL from a list of descriptors, or null when nothing is
// confident enough. Descriptors come from the DOM scan in main.js:
// { src, x, y, width, height, clickable, inHeader, text }.
function pickAvatarUrl(images, viewport) {
  if (!Array.isArray(images) || !images.length) return null;
  let best = null;
  let bestScore = -1;
  for (const img of images) {
    const s = scoreAvatarImage(img, viewport);
    if (s < MIN_SCORE) continue;
    if (!strongSignal(img, viewport)) continue;
    if (s > bestScore) {
      bestScore = s;
      best = img.src.trim();
    }
  }
  return best;
}

// Avatar URLs are only ever stored from muse.ai itself — never from a
// third-party host the page happened to embed. Exact hostname match:
// subdomains (a CDN the app does not control) do not count.
function isMuseAvatarUrl(url) {
  if (typeof url !== 'string' || !url) return false;
  try {
    const u = new URL(url);
    return (u.protocol === 'https:' || u.protocol === 'http:') && u.hostname === 'muse.ai';
  } catch (_) {
    return false;
  }
}

module.exports = { MIN_SCORE, scoreAvatarImage, pickAvatarUrl, isMuseAvatarUrl };
