'use strict';
// Account identity metadata (v1.6.3): the division/role label and the
// accent colour each known account carries in the sidebar, the room
// member strip, and its room bubbles. The map is keyed by account
// NAME (trimmed, case-insensitive) because that is the identity the
// Owner set up; it lives in this one module so renaming a division
// or re-picking a colour is a one-line change. Accent hues follow the
// mock the Owner approved for v1.6.3, which in turn follows each
// account's pixel-avatar tones. Unknown names fall back to the
// account's own palette colour for the accent and no role label —
// the UI never invents a division for an account it does not know.

const BY_NAME = {
  jojo: { role: 'Mashiro Game Dev', accent: '#f48fb1' },
  piu: { role: 'Kane Trades', accent: '#ffb74d' },
  miyung: { role: 'Pican Dev', accent: '#4db6ac' },
  ponyo: { role: 'Hoshi Picks + Ao Media', accent: '#ba68c8' },
  milky: { role: 'Hikari Works', accent: '#81c784' },
  momo: { role: 'Cadangan cabang', accent: '#64b5f6' },
  bubu: { role: 'Cadangan cabang', accent: '#e57373' },
  muci: { role: 'Kantor pusat', accent: '#ffd54f' },
};

// The app palette's primary tones (main.js PALETTE c1 values), keyed
// the same way, for accounts the name map does not know.
const COLOR_ACCENTS = {
  blue: '#2f6fed',
  purple: '#9b5de5',
  green: '#2f9e6e',
  orange: '#e07b39',
  pink: '#e5538a',
  teal: '#2a9d8f',
  red: '#d64550',
  gold: '#c9a227',
};

const ACCENT_RE = /^#[0-9a-fA-F]{6}$/;

// v1.7: the map above is now only the DEFAULT. The Owner can edit a
// division label or accent colour in Settings; the live values are
// stored in account-meta.json in userData and passed in here as
// `overrides` — a plain object keyed by lower-cased account name,
// each value { role?, accent? }. An override wins per field; a field
// it does not carry keeps the default. Parsing is defensive: a
// hand-edited or half-written file must never break the sidebar.
function cleanOverride(v) {
  if (!v || typeof v !== 'object' || Array.isArray(v)) return null;
  const out = {};
  if (typeof v.role === 'string' && v.role.trim()) out.role = v.role.trim().slice(0, 60);
  if (typeof v.accent === 'string' && ACCENT_RE.test(v.accent.trim())) out.accent = v.accent.trim().toLowerCase();
  return Object.keys(out).length ? out : null;
}

function parseMetaOverrides(text) {
  try {
    const raw = typeof text === 'string' ? JSON.parse(text) : text;
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return {};
    const out = {};
    for (const [name, v] of Object.entries(raw)) {
      const clean = cleanOverride(v);
      if (clean) out[String(name).trim().toLowerCase()] = clean;
    }
    return out;
  } catch (_) {
    return {};
  }
}

function metaFor(account, overrides) {
  const name = String((account && account.name) || '').trim().toLowerCase();
  const known = BY_NAME[name];
  let base;
  if (known) base = { role: known.role, accent: known.accent };
  else {
    const accent = COLOR_ACCENTS[account && account.color] || COLOR_ACCENTS.blue;
    base = { role: '', accent };
  }
  const ov = overrides && typeof overrides === 'object' ? cleanOverride(overrides[name]) : null;
  if (!ov) return base;
  return {
    role: typeof ov.role === 'string' ? ov.role : base.role,
    accent: typeof ov.accent === 'string' ? ov.accent : base.accent,
  };
}

// One member-strip status for an account, from the room state the
// main process already tracks. Priority is deliberate: an account
// producing a reply right now outranks a stale failure mark, which
// outranks the plain login heuristic.
//   answering — a room reply from this account is being generated
//   failed    — its latest room delivery failed
//   online    — signed in (the app's last-URL heuristic says so)
//   idle      — none of the above
function memberStatus({ answering, failed, loggedIn }) {
  if (answering) return 'answering';
  if (failed) return 'failed';
  if (loggedIn) return 'online';
  return 'idle';
}

module.exports = { BY_NAME, COLOR_ACCENTS, ACCENT_RE, cleanOverride, parseMetaOverrides, metaFor, memberStatus };
