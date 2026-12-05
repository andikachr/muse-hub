'use strict';
// Hub data panels (v1.6.4) — the pure logic behind the Stok Konten
// (content stock) and Daftar Skill (skill list) panels.
//
// The panels render ONE file: hub-data.json in userData, a compact
// export of the office Bank Konten board plus the installed skill
// catalogue. The file is produced on the office VM and pushed to this
// PC by the hub sync job (the VM accepts no inbound connections, so
// the Hub never fetches — it only reads the newest pushed copy).
// Decisions taken on a Menunggu ACC card travel the other way: the
// main process appends them to hub-decisions-out.jsonl in userData,
// the sync job picks the file up, applies each decision to Bank
// Konten, and pushes hub-decisions-ack.json back; acknowledged
// decisions stop showing as pending here.
//
// Everything in this module is pure and unit-tested; the main process
// owns the files, the shell owns the rendering.

const DECISIONS = ['acc', 'revisi', 'tunda'];

function isObj(v) { return v != null && typeof v === 'object' && !Array.isArray(v); }

function cleanVideoRow(v) {
  if (!isObj(v) || !Number.isFinite(v.id) || typeof v.title !== 'string') return null;
  return {
    id: v.id,
    title: v.title,
    status: typeof v.status === 'string' ? v.status : 'ready',
    format: v.format === 'shorts' ? 'shorts' : 'video',
    planned_at: typeof v.planned_at === 'string' ? v.planned_at : null,
    uploaded: v.uploaded === true,
    scheduled: v.scheduled === true,
    on_hold: v.on_hold === true,
    arc_name: typeof v.arc_name === 'string' ? v.arc_name : null,
    arc_part: Number.isFinite(v.arc_part) ? v.arc_part : null,
  };
}

// Defensive parse of the pushed export. Anything malformed becomes
// null (the panels then show their "no data yet" state) — a corrupt
// or half-written sync file must never take the app down.
function parseHubData(text) {
  try {
    const d = typeof text === 'string' ? JSON.parse(text) : text;
    if (!isObj(d) || d.kind !== 'muse-hub-data') return null;
    if (!Array.isArray(d.channels) || !Array.isArray(d.awaiting)) return null;
    if (!isObj(d.skills) || !Array.isArray(d.skills.groups)) return null;
    const channels = [];
    for (const ch of d.channels) {
      if (!isObj(ch) || !Number.isFinite(ch.id) || typeof ch.name !== 'string') continue;
      const pipeline = (Array.isArray(ch.pipeline) ? ch.pipeline : []).map(cleanVideoRow).filter(Boolean);
      channels.push({
        id: ch.id,
        name: ch.name,
        handle: typeof ch.handle === 'string' ? ch.handle : null,
        language: ch.language === 'EN' ? 'EN' : 'ID',
        daily_target: Number.isFinite(ch.daily_target) ? ch.daily_target : null,
        pipeline,
      });
    }
    const awaiting = d.awaiting.map((v) => {
      const row = cleanVideoRow(v);
      if (!row) return null;
      row.channel_id = Number.isFinite(v.channel_id) ? v.channel_id : null;
      row.channel_name = typeof v.channel_name === 'string' ? v.channel_name : '';
      return row;
    }).filter(Boolean);
    const groups = [];
    for (const g of d.skills.groups) {
      if (!isObj(g) || typeof g.id !== 'string' || !Array.isArray(g.names)) continue;
      groups.push({
        id: g.id,
        name_id: typeof g.name_id === 'string' ? g.name_id : g.id,
        name_en: typeof g.name_en === 'string' ? g.name_en : g.id,
        desc_id: typeof g.desc_id === 'string' ? g.desc_id : '',
        desc_en: typeof g.desc_en === 'string' ? g.desc_en : '',
        count: Number.isFinite(g.count) ? g.count : g.names.length,
        names: g.names.filter((n) => typeof n === 'string'),
      });
    }
    const summary = isObj(d.summary) ? d.summary : null;
    return {
      kind: 'muse-hub-data',
      version: Number.isFinite(d.version) ? d.version : 1,
      exported_at: typeof d.exported_at === 'string' ? d.exported_at : null,
      bank_refreshed_at: typeof d.bank_refreshed_at === 'string' ? d.bank_refreshed_at : null,
      summary,
      awaiting,
      channels,
      skills: {
        total: Number.isFinite(d.skills.total) ? d.skills.total : groups.reduce((s, g) => s + g.count, 0),
        groups,
      },
    };
  } catch (_) {
    return null;
  }
}

// The four stat chips. Prefer the exporter's own summary (it counts
// the whole board); fall back to counting what the payload carries.
function summarize(data) {
  if (!data) return { ready: 0, scheduled: 0, awaiting: 0, on_hold: 0, pipeline: 0, published: 0 };
  if (data.summary) {
    const s = data.summary;
    const num = (v) => (Number.isFinite(v) ? v : 0);
    return {
      ready: num(s.ready), scheduled: num(s.scheduled), awaiting: num(s.awaiting),
      on_hold: num(s.on_hold), pipeline: num(s.pipeline), published: num(s.published),
    };
  }
  let ready = 0;
  let scheduled = 0;
  let onHold = 0;
  let pipeline = 0;
  const heldIds = new Set();
  for (const ch of data.channels) {
    for (const v of ch.pipeline) {
      pipeline += 1;
      if (v.scheduled) scheduled += 1;
      if (v.on_hold) { onHold += 1; heldIds.add(v.id); }
      else if (v.status === 'ready') ready += 1;
    }
  }
  for (const v of data.awaiting) {
    if (v.on_hold && !heldIds.has(v.id)) onHold += 1;
  }
  return { ready, scheduled, awaiting: data.awaiting.length, on_hold: onHold, pipeline, published: 0 };
}

// One decision line in hub-decisions-out.jsonl. Broken lines are
// skipped, never fatal — the file is append-only and may be read
// while the sync job is halfway through copying it.
function parseOutbox(text) {
  const rows = [];
  if (typeof text !== 'string') return rows;
  for (const line of text.split('\n')) {
    const t = line.trim();
    if (!t) continue;
    try {
      const r = JSON.parse(t);
      if (isObj(r) && typeof r.decision_id === 'string' && Number.isFinite(r.video_id)
        && DECISIONS.includes(r.decision)) {
        rows.push({ decision_id: r.decision_id, video_id: r.video_id, decision: r.decision, at: typeof r.at === 'string' ? r.at : null });
      }
    } catch (_) { /* skip the broken line */ }
  }
  return rows;
}

// videoId -> the decision still waiting for the sync job to apply
// it. Acknowledged decision ids drop out; when a video was decided
// more than once, the newest decision is the one that counts.
function pendingMap(rows, ackIds) {
  const ack = new Set(Array.isArray(ackIds) ? ackIds : []);
  const out = {};
  for (const r of rows || []) {
    if (ack.has(r.decision_id)) continue;
    out[String(r.video_id)] = r;
  }
  return out;
}

// The held-arc rule from the mockup: an item flagged TAHAN (arc
// stock) must not be ACC'd from this panel — its ACC button stays
// disabled. Revisi and Tunda remain available.
function canDecide(item, decision) {
  if (!DECISIONS.includes(decision)) return false;
  if (item && item.on_hold && decision === 'acc') return false;
  return true;
}

const JST_MS = 9 * 60 * 60 * 1000;

function jstParts(ms) {
  const d = new Date(ms + JST_MS);
  return {
    y: d.getUTCFullYear(), m: d.getUTCMonth() + 1, d: d.getUTCDate(),
    hh: d.getUTCHours(), mm: d.getUTCMinutes(),
  };
}

function pad2(n) { return String(n).padStart(2, '0'); }

// planned_at (ISO, UTC) read as a Tokyo slot label: today / tomorrow
// / a calendar date, plus the HH.MM wall time in JST. Month and day
// numbers are returned raw — the shell localizes the wording.
function planLabel(iso, nowMs) {
  if (typeof iso !== 'string') return { kind: 'none' };
  const ms = Date.parse(iso);
  if (!Number.isFinite(ms)) return { kind: 'none' };
  const p = jstParts(ms);
  const n = jstParts(Number.isFinite(nowMs) ? nowMs : Date.now());
  const time = pad2(p.hh) + '.' + pad2(p.mm);
  const dayDiff = Math.round(
    (Date.UTC(p.y, p.m - 1, p.d) - Date.UTC(n.y, n.m - 1, n.d)) / 86400000,
  );
  if (dayDiff === 0) return { kind: 'today', time };
  if (dayDiff === 1) return { kind: 'tomorrow', time };
  return { kind: 'date', time, day: p.d, month: p.m, year: p.y };
}

(function (root, factory) {
  const data = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = data;
  root.MUSE_HUB_DATA = data;
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';
  return { DECISIONS, parseHubData, summarize, parseOutbox, pendingMap, canDecide, planLabel };
});
