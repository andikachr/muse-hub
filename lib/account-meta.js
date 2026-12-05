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

function metaFor(account) {
  const name = String((account && account.name) || '').trim().toLowerCase();
  const known = BY_NAME[name];
  if (known) return { role: known.role, accent: known.accent };
  const accent = COLOR_ACCENTS[account && account.color] || COLOR_ACCENTS.blue;
  return { role: '', accent };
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

module.exports = { BY_NAME, COLOR_ACCENTS, metaFor, memberStatus };
