'use strict';
// Room Chat (v1.6.0) — pure logic for the shared room that spans every
// Muse account in the Hub. One room, one timeline: the Owner posts
// once, the message fans out to each target account's own muse.ai
// session (the main process does the sending in each account view), and
// each account's reply is pulled back into the same timeline with the
// answering account's name attached.
//
// Everything in this module is pure (no Electron, no I/O) so the whole
// model — mention parsing, target resolution, reply extraction, and the
// persisted history shape — is unit-testable. The main process owns the
// side effects: it keeps the history object, writes room-history.json,
// performs the sends, and feeds this module the page texts.
//
// UMD like lib/i18n-dict.js / lib/changelog.js: the main process and the
// tests require() it; the shell does not load it (the shell renders the
// entries the main process hands it in publicState()).

// Words that mean "every account" as a mention, in either UI language.
const ALL_WORDS = ['semua', 'all', 'everyone'];

function normText(s) {
  return String(s == null ? '' : s).replace(/\s+/g, ' ').trim();
}

// Find the accounts a message text @-mentions. Account names may contain
// spaces ("Muse Akun 1"), so matching is by full name, longest first, on
// the text right after an '@'. Case-insensitive. A mention counts only
// when the name is followed by a non-name character or the end of the
// text, so "@Piu" does not match an account named "Pi".
// '@semua' / '@all' mention every account. Unknown mentions are ignored.
// Returns account ids in account order, each at most once.
function parseMentions(text, accounts) {
  const raw = String(text == null ? '' : text);
  const list = Array.isArray(accounts) ? accounts : [];
  const ids = new Set();
  const lower = raw.toLowerCase();
  for (const w of ALL_WORDS) {
    let at = lower.indexOf('@' + w);
    while (at >= 0) {
      const after = lower.charAt(at + 1 + w.length);
      if (after === '' || /[^a-z0-9]/.test(after)) {
        for (const a of list) ids.add(a.id);
        break;
      }
      at = lower.indexOf('@' + w, at + 1);
    }
  }
  const byLen = [...list].sort((a, b) => String(b.name).length - String(a.name).length);
  for (const acct of byLen) {
    const name = String(acct.name || '').toLowerCase();
    if (!name) continue;
    let at = lower.indexOf('@' + name);
    while (at >= 0) {
      const after = raw.charAt(at + 1 + name.length);
      if (after === '' || /[^A-Za-z0-9]/.test(after)) {
        ids.add(acct.id);
        break;
      }
      at = lower.indexOf('@' + name, at + 1);
    }
  }
  return list.filter(a => ids.has(a.id)).map(a => a.id);
}

// Decide who a room message goes to. A @mention in the text always wins
// over the composer picker — what you wrote is what you meant. Without a
// mention, the picker decides: 'all' (or null/undefined) means every
// account; an array means exactly those accounts (unknown ids dropped,
// account order preserved).
function resolveTargets(text, accounts, selected) {
  const list = Array.isArray(accounts) ? accounts : [];
  const mentioned = parseMentions(text, list);
  if (mentioned.length) return { ids: mentioned, via: 'mention' };
  if (Array.isArray(selected)) {
    const want = new Set(selected);
    return { ids: list.filter(a => want.has(a.id)).map(a => a.id), via: 'picker' };
  }
  return { ids: list.map(a => a.id), via: 'all' };
}

// One outgoing (Owner) room entry. Every target starts 'pending'; the
// main process updates each target's status as its send resolves.
function outgoingEntry({ id, ts, text, targetIds, accounts }) {
  const byId = new Map((accounts || []).map(a => [a.id, a]));
  return {
    id: String(id),
    ts: Number.isFinite(ts) ? ts : 0,
    kind: 'out',
    from: 'owner',
    text: String(text == null ? '' : text),
    targets: (targetIds || []).map(tid => ({
      id: tid,
      name: byId.has(tid) ? String(byId.get(tid).name) : String(tid),
      status: 'pending',
      reason: null,
    })),
  };
}

// One incoming entry: a reply captured from an account's feed, attributed
// to that account and linked to the outgoing entry that prompted it.
function replyEntry({ id, ts, accountId, accountName, text, inReplyTo }) {
  return {
    id: String(id),
    ts: Number.isFinite(ts) ? ts : 0,
    kind: 'in',
    from: String(accountId),
    name: String(accountName || accountId),
    text: String(text == null ? '' : text),
    inReplyTo: inReplyTo ? String(inReplyTo) : null,
  };
}

// Immutable target-status update: returns a new entry (the history keeps
// entries by value so a render can never mutate stored state by accident).
function setTargetStatus(entry, accountId, status, reason) {
  if (!entry || entry.kind !== 'out' || !Array.isArray(entry.targets)) return entry;
  return {
    ...entry,
    targets: entry.targets.map(t => (t.id === accountId
      ? { ...t, status, reason: reason ? String(reason) : null }
      : t)),
  };
}

// Extract the assistant's reply from two feed texts: the feed as it was
// right before our message was sent (preText) and the feed after the
// reply finished (postText). The new material is whatever follows the
// longest common prefix; our own message echoes at the head of that new
// material (the feed renders the sent prompt above the reply), so a
// leading copy of sentText is stripped. Returns '' when nothing new can
// be isolated — callers fall back to the detector's snippet.
function replyDelta(preText, postText, sentText) {
  const pre = String(preText == null ? '' : preText);
  const post = String(postText == null ? '' : postText);
  if (!post) return '';
  const sent = String(sentText == null ? '' : sentText).trim();
  // Anchor first: the reply is whatever follows the LAST occurrence
  // of the message we sent. The chat feed is a virtualized list —
  // when a new message lands, earlier items re-render (relative
  // timestamps change, items remount), so a prefix diff breaks early
  // and swallows old conversation into the "reply" (field run 5,
  // 4 Dec: captures of 1.3k–8k chars of history ending in the actual
  // one-word reply). The anchor is immune to all of that.
  if (sent) {
    const idx = post.toLowerCase().lastIndexOf(sent.toLowerCase());
    if (idx >= 0) {
      let tail = post.slice(idx + sent.length).trim();
      tail = tail.replace(/^[\s|·•]+/, '').trim();
      tail = tail.replace(/^assistant message:\s*/i, '').trim();
      if (tail) return tail;
    }
  }
  // Fallback: longest-common-prefix diff (the sent message may have
  // been re-rendered in a form the anchor cannot find verbatim).
  let i = 0;
  const max = Math.min(pre.length, post.length);
  while (i < max && pre.charAt(i) === post.charAt(i)) i++;
  let delta = post.slice(i).trim();
  if (sent && delta.toLowerCase().startsWith(sent.toLowerCase())) {
    delta = delta.slice(sent.length).trim();
  }
  return delta;
}

// Safety cap for a captured reply: a genuine reply is a message, not
// a whole feed. Anything past the cap is cut and the cut is VISIBLE
// in the timeline (an ellipsis line), never silent.
function capReplyText(text, max) {
  const s = String(text == null ? '' : text);
  const limit = Number.isFinite(max) && max > 0 ? max : 8000;
  if (s.length <= limit) return s;
  return s.slice(0, limit).trimEnd() + '\n\u2026';
}

// ---- History (persisted as room-history.json in userData) ----

const HISTORY_CAP = 500;

function emptyHistory() {
  return { version: 1, entries: [] };
}

function appendEntry(history, entry, cap) {
  const base = history && Array.isArray(history.entries) ? history.entries : [];
  const limit = Number.isFinite(cap) && cap > 0 ? cap : HISTORY_CAP;
  const entries = [...base, entry];
  return { version: 1, entries: entries.slice(-limit) };
}

function replaceEntry(history, entry) {
  const base = history && Array.isArray(history.entries) ? history.entries : [];
  return { version: 1, entries: base.map(e => (e && e.id === entry.id ? entry : e)) };
}

// Defensive parse: anything malformed becomes an empty history rather
// than a crash — a corrupt room file must never take the app down.
function parseHistory(json) {
  try {
    const parsed = typeof json === 'string' ? JSON.parse(json) : json;
    if (!parsed || typeof parsed !== 'object' || !Array.isArray(parsed.entries)) return emptyHistory();
    const entries = parsed.entries.filter(e => e && typeof e === 'object'
      && typeof e.id === 'string' && (e.kind === 'out' || e.kind === 'in'));
    return { version: 1, entries: entries.slice(-HISTORY_CAP) };
  } catch (_) {
    return emptyHistory();
  }
}

module.exports = {
  ALL_WORDS,
  HISTORY_CAP,
  normText,
  parseMentions,
  resolveTargets,
  outgoingEntry,
  replyEntry,
  setTargetStatus,
  replyDelta,
  capReplyText,
  emptyHistory,
  appendEntry,
  replaceEntry,
  parseHistory,
};
