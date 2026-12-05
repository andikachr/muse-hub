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
// tests require() it; the shell also loads it with a classic <script>
// tag, but only for the composer @mention autocomplete — the timeline
// itself renders the entries the main process hands it in
// publicState().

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

// ---- Relay (v1.6.1, stage 2: accounts talking to each other) ----
// When a captured room reply @-mentions another account, the room
// forwards that reply to the mentioned account as a new room send,
// attributed to the account that wrote it. The mentioned account's
// reply is captured into the same timeline, and the chain continues
// while replies keep mentioning further accounts — up to a hard cap
// of RELAY_MAX_ROUNDS relay hops per chain. A round is one relay hop
// generation: the Owner's own message is round 0, the first forward
// is round 1, and a reply captured at round 3 that still mentions
// someone closes the chain instead of relaying a fourth hop.

const RELAY_MAX_ROUNDS = 3;

// One relay outgoing entry: shaped like an Owner outgoing entry (so
// target statuses, persistence, and rendering all reuse the stage-1
// machinery), but `from` is the sending account and a `relay` block
// carries the attribution: who sent it, which round, which chain,
// and which captured reply triggered it.
function relayEntry({ id, ts, text, targetIds, accounts, fromId, fromName, round, chainId, inReplyTo }) {
  const base = outgoingEntry({ id, ts, text, targetIds, accounts });
  return {
    ...base,
    from: String(fromId),
    relay: {
      fromId: String(fromId),
      fromName: String(fromName || fromId),
      round: Number.isFinite(round) ? round : 0,
      chainId: chainId ? String(chainId) : null,
      inReplyTo: inReplyTo ? String(inReplyTo) : null,
    },
  };
}

// Decide what happens after a room reply is captured. Only a
// @mention can start or continue a relay; the sender is removed from
// its own targets (an account never relays to itself), and mentions
// already dedupe (an account is never targeted twice in one round).
// `round` is the round of the send that prompted this reply (Owner
// sends are round 0). Returns one of:
//   { action: 'relay', targetIds, round, chainId } — forward it on
//   { action: 'capped', chainId } — mentions exist but the cap is hit
//   { action: 'none' } — nothing to forward
function planRelay({ replyText, accounts, senderId, round, chainId, replyId }) {
  const list = Array.isArray(accounts) ? accounts : [];
  const targets = parseMentions(replyText, list).filter(id => id !== senderId);
  if (!targets.length) return { action: 'none' };
  const chain = chainId ? String(chainId) : (replyId ? String(replyId) : null);
  const r = Number.isFinite(round) ? round : 0;
  if (r >= RELAY_MAX_ROUNDS) return { action: 'capped', chainId: chain };
  return { action: 'relay', targetIds: targets, round: r + 1, chainId: chain };
}

// The text actually delivered into the target account's session: the
// sender's reply verbatim, preceded by a short attribution header so
// the receiving account knows this is a room forward and who wrote
// it. (The timeline shows the reply verbatim; only the delivered
// copy carries the header — and the reply capture anchors on this
// exact delivered text.)
function relaySendText(text, fromName) {
  const body = String(text == null ? '' : text);
  return '[Ruang Obrolan Muse Hub] Pesan dari @' + String(fromName || '') + ' untukmu:\n\n' + body;
}

// Immutable flag on a captured reply entry: its relay chain reached
// the round cap and was closed — the timeline marks it as finished.
function markChainClosed(entry) {
  if (!entry || typeof entry !== 'object') return entry;
  return { ...entry, chainClosed: true };
}

// ---- Composer @mention autocomplete (v1.6.1) ----
// Pure text logic behind the composer's suggestion list: where the
// active @-token is, which accounts it matches, and how choosing one
// rewrites the text. The shell owns the dropdown DOM; everything
// decidable lives here so it is unit-testable.

// The @-token being typed at the caret: the last '@' before the
// caret, with the text between it and the caret as the query. The
// query may contain spaces — account names do ("Muse Akun 1") — so
// it runs until the caret, not until whitespace. Returns null when
// there is no '@' before the caret (or the span crosses a newline).
function mentionContext(text, caret) {
  const s = String(text == null ? '' : text);
  const c = Number.isFinite(caret) ? Math.max(0, Math.min(caret, s.length)) : s.length;
  const head = s.slice(0, c);
  const at = head.lastIndexOf('@');
  if (at < 0) return null;
  const query = head.slice(at + 1);
  if (query.includes('\n')) return null;
  return { start: at, query };
}

// Accounts whose name starts with the active query (case-insensitive;
// an empty query lists everyone). No active token -> no suggestions.
function suggestMentions(text, caret, accounts) {
  const ctx = mentionContext(text, caret);
  if (!ctx) return [];
  const list = Array.isArray(accounts) ? accounts : [];
  const q = ctx.query.toLowerCase();
  return list.filter(a => String(a && a.name || '').toLowerCase().startsWith(q)).slice(0, 8);
}

// Replace the active @-token with the full '@Name' mention. A single
// separating space follows the mention unless the text already has
// whitespace there; the returned caret sits right after the mention
// (and that space), ready to keep typing. Without an active token
// the text is returned unchanged.
function applyMention(text, caret, name) {
  const s = String(text == null ? '' : text);
  const c = Number.isFinite(caret) ? Math.max(0, Math.min(caret, s.length)) : s.length;
  const ctx = mentionContext(s, c);
  if (!ctx) return { text: s, caret: c };
  const suffix = s.slice(c);
  const inserted = '@' + String(name == null ? '' : name);
  const glue = suffix === '' ? ' ' : (/^\s/.test(suffix) ? '' : ' ');
  return {
    text: s.slice(0, ctx.start) + inserted + glue + suffix,
    caret: ctx.start + inserted.length + glue.length,
  };
}

// ---- Broadcast progress / cancel + room unread (v1.6.1) ----

// Immutable batch update for a cancelled fan-out: targets still
// 'pending' become 'cancelled'; targets already sent or failed keep
// their truthful status — a cancel never rewrites history.
function markTargetsCancelled(entry, ids) {
  if (!entry || entry.kind !== 'out' || !Array.isArray(entry.targets)) return entry;
  const set = new Set(ids || []);
  return {
    ...entry,
    targets: entry.targets.map(t => (set.has(t.id) && t.status === 'pending'
      ? { ...t, status: 'cancelled', reason: 'cancelled' }
      : t)),
  };
}

// The room nav badge counter: a captured reply bumps it only while
// the Owner is NOT looking at the room; opening the room zeroes it.
function nextRoomUnread(count, viewingRoom) {
  const n = Number.isFinite(count) && count > 0 ? Math.floor(count) : 0;
  return viewingRoom ? 0 : n + 1;
}

// ---- Stability-verified reply capture (v1.6.1) ----

// A captured reply is only trusted once the account's feed text has
// stopped moving: the last two samples must be identical strings.
// (The reply detector can declare a finish one sample before the
// final chunk of text lands, and a long tool-call pause can look
// finished mid-reply; the capture re-checks the feed itself instead
// of trusting the first read.)
function stableFeedText(samples) {
  if (!Array.isArray(samples) || samples.length < 2) return null;
  const last = samples[samples.length - 1];
  const prev = samples[samples.length - 2];
  if (typeof last !== 'string' || typeof prev !== 'string') return null;
  return last === prev ? last : null;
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

// ---- Room search + export (v1.6.3) ----

// Filter the timeline to the entries a search query matches. The
// match is a plain case-insensitive substring over the message text
// and the sender's name (for a relay entry, the relay sender's
// name). An empty or blank query returns every entry — searching
// never hides anything until the Owner actually types.
function filterMessages(entries, query) {
  const list = Array.isArray(entries) ? entries : [];
  const q = String(query == null ? '' : query).trim().toLowerCase();
  if (!q) return [...list];
  return list.filter(e => {
    if (!e || typeof e !== 'object') return false;
    const name = e.kind === 'out' && e.relay ? e.relay.fromName : e.name;
    return String(e.text || '').toLowerCase().includes(q)
      || String(name || '').toLowerCase().includes(q);
  });
}

function exportTime(ts) {
  const d = new Date(Number.isFinite(ts) ? ts : 0);
  const p = n => String(n).padStart(2, '0');
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
    + ' ' + p(d.getHours()) + ':' + p(d.getMinutes());
}

// Render the whole room history as one tidy Markdown document (the
// Export button in the room header). All wording comes from the
// caller (the main process passes its translated labels), so this
// stays pure: title, the Owner's display name, the relay word and
// the round word. Relay entries show their direction — sender, then
// the accounts the message was forwarded to — exactly like the
// timeline's header pill.
function exportMarkdown(entries, labels) {
  const L = labels && typeof labels === 'object' ? labels : {};
  const title = String(L.title || 'Muse Hub Chat Room');
  const you = String(L.you || 'You');
  const relayWord = String(L.relay || 'Relay');
  const roundWord = String(L.round || 'Round {n}');
  const out = ['# ' + title, ''];
  const list = Array.isArray(entries) ? entries : [];
  for (const e of list) {
    if (!e || typeof e !== 'object') continue;
    const when = exportTime(e.ts);
    if (e.kind === 'out' && e.relay && typeof e.relay === 'object') {
      const targets = (Array.isArray(e.targets) ? e.targets : []).map(tg => tg.name).join(', ');
      const dir = targets
        ? String(e.relay.fromName || '') + ' \u2192 ' + targets
        : String(e.relay.fromName || '');
      out.push('**' + dir + '** \u00B7 ' + relayWord + ' \u00B7 '
        + roundWord.split('{n}').join(String(e.relay.round)) + ' \u00B7 ' + when);
    } else if (e.kind === 'out') {
      out.push('**' + you + '** \u00B7 ' + when);
    } else {
      out.push('**' + String(e.name || e.from || '') + '** \u00B7 ' + when);
    }
    out.push('');
    out.push(String(e.text || ''));
    if (e.kind === 'out' && Array.isArray(e.targets)) {
      const missed = e.targets.filter(tg => tg.status === 'failed' || tg.status === 'cancelled');
      if (missed.length) {
        out.push('');
        out.push('_' + missed.map(tg => tg.name + ': ' + tg.status).join(' \u00B7 ') + '_');
      }
    }
    if (e.chainClosed && typeof L.chainDone === 'string' && L.chainDone) {
      out.push('');
      out.push('_' + L.chainDone + '_');
    }
    out.push('');
    out.push('---');
    out.push('');
  }
  return out.join('\n');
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

const ROOM_CHAT_API = {
  ALL_WORDS,
  HISTORY_CAP,
  RELAY_MAX_ROUNDS,
  normText,
  parseMentions,
  resolveTargets,
  outgoingEntry,
  replyEntry,
  relayEntry,
  planRelay,
  relaySendText,
  markChainClosed,
  mentionContext,
  suggestMentions,
  applyMention,
  markTargetsCancelled,
  nextRoomUnread,
  stableFeedText,
  filterMessages,
  exportMarkdown,
  setTargetStatus,
  replyDelta,
  capReplyText,
  emptyHistory,
  appendEntry,
  replaceEntry,
  parseHistory,
};
if (typeof module !== 'undefined' && module.exports) module.exports = ROOM_CHAT_API;
// The shell loads this file with a classic <script> tag too (like
// lib/changelog.js): the composer autocomplete uses the same mention
// logic the main process sends with, so the two can never drift.
if (typeof self !== 'undefined') self.MUSE_ROOM_CHAT = ROOM_CHAT_API;
