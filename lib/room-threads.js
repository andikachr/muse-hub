'use strict';
// Dedicated room conversations (v1.6.3) — the pure state behind the
// rule that room traffic never lands in an account's working chat.
// Every account gets ONE dedicated conversation in its own session
// that all room sends (broadcast, mention, relay) are delivered
// into; this module is the persisted marker for it: account id ->
// { url, ts } of that conversation, stored as room-threads.json in
// userData. The main process owns the file and the navigation; the
// shape, the defensive parse, and the "is this URL a conversation"
// judgement live here so they are unit-testable.
//
// Clearing the room (the Clear history button) also clears these
// markers, so the next send opens a fresh conversation in every
// account instead of re-entering the old room thread.

function emptyThreads() {
  return { version: 1, threads: {} };
}

// Defensive parse: anything malformed becomes an empty store rather
// than a crash — a corrupt marker file must never take the app down,
// it only costs each account one fresh conversation.
function parseThreads(json) {
  try {
    const parsed = typeof json === 'string' ? JSON.parse(json) : json;
    if (!parsed || typeof parsed !== 'object' || !parsed.threads || typeof parsed.threads !== 'object') {
      return emptyThreads();
    }
    const threads = {};
    for (const [id, v] of Object.entries(parsed.threads)) {
      if (v && typeof v === 'object' && typeof v.url === 'string' && v.url.startsWith('https://')) {
        threads[id] = { url: v.url, ts: Number.isFinite(v.ts) ? v.ts : 0 };
      }
    }
    return { version: 1, threads };
  } catch (_) {
    return emptyThreads();
  }
}

function threadUrlFor(store, accountId) {
  if (!store || typeof store !== 'object' || !store.threads) return null;
  const entry = store.threads[accountId];
  return entry && typeof entry.url === 'string' ? entry.url : null;
}

// Immutable update: returns a new store with the account's dedicated
// conversation recorded.
function withThread(store, accountId, url, ts) {
  const base = store && typeof store === 'object' && store.threads ? store.threads : {};
  return {
    version: 1,
    threads: {
      ...base,
      [accountId]: { url: String(url), ts: Number.isFinite(ts) ? ts : 0 },
    },
  };
}

function withoutThread(store, accountId) {
  const base = store && typeof store === 'object' && store.threads ? { ...store.threads } : {};
  delete base[accountId];
  return { version: 1, threads: base };
}

// Is this URL a conversation page worth remembering as the dedicated
// room thread? It must sit on the app origin, be deeper than the
// home page itself (sending from home is what CREATES the thread —
// home is not one), and not be a sign-in page.
function isThreadUrl(url, homeUrl) {
  if (typeof url !== 'string' || typeof homeUrl !== 'string') return false;
  if (!url.startsWith('https://')) return false;
  if (/login|signin|sign-in|\/auth/i.test(url)) return false;
  let u;
  let h;
  try {
    u = new URL(url);
    h = new URL(homeUrl);
  } catch (_) {
    return false;
  }
  if (u.origin !== h.origin) return false;
  const path = u.pathname.replace(/\/+$/, '');
  const homePath = h.pathname.replace(/\/+$/, '');
  return path.length > homePath.length;
}

const ROOM_THREADS_API = {
  emptyThreads,
  parseThreads,
  threadUrlFor,
  withThread,
  withoutThread,
  isThreadUrl,
};
if (typeof module !== 'undefined' && module.exports) module.exports = ROOM_THREADS_API;
if (typeof self !== 'undefined') self.MUSE_ROOM_THREADS = ROOM_THREADS_API;
