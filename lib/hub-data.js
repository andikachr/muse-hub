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
//
// v1.7 — generic work boards (Papan Kerja). The payload may carry a
// `boards` array: each board is rendered from data alone (name, icon
// name, summary chips, decision buttons, groups of items), so a new
// board never needs an app change. The Stok Konten board is the
// first board through this path; when a payload has no boards (the
// v1 exports), the Stok Konten board is synthesized from the legacy
// fields so old exports keep rendering. The format is documented in
// docs/FORMAT-PAPAN.md. Two decision rules differ on purpose:
//   - legacy canDecide (v1.6.4): a held item blocks ACC only;
//   - board canDecideBoard (v1.7): a LOCKED item blocks EVERY
//     decision, and the decision must be one the board configures.
// Board decisions are recorded in the same outbox file with a
// generic row shape ({decision_id, board_id, item_id, decision,
// at}); stock-board rows also carry video_id so the existing sync
// consumer keeps applying them to Bank Konten unchanged.

const DECISIONS = ['acc', 'revisi', 'tunda'];
const STOCK_BOARD_ID = 'stok-konten';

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

function cleanText(v) { return typeof v === 'string' ? v : ''; }

function cleanBoardChip(c) {
  if (!isObj(c)) return null;
  return {
    label_id: cleanText(c.label_id),
    label_en: cleanText(c.label_en) || cleanText(c.label_id),
    tone: typeof c.tone === 'string' ? c.tone : '',
  };
}

function cleanBoardItem(it) {
  if (!isObj(it) || typeof it.id !== 'string' || !it.id || typeof it.title !== 'string') return null;
  return {
    id: it.id,
    title: it.title,
    title_en: typeof it.title_en === 'string' ? it.title_en : null,
    detail_id: cleanText(it.detail_id),
    detail_en: cleanText(it.detail_en) || cleanText(it.detail_id),
    tags: (Array.isArray(it.tags) ? it.tags : [])
      .filter(t => isObj(t) && typeof t.text === 'string')
      .map(t => ({
        text: t.text,
        text_en: typeof t.text_en === 'string' ? t.text_en : null,
        tone: typeof t.tone === 'string' ? t.tone : '',
      })),
    chips: (Array.isArray(it.chips) ? it.chips : []).map(cleanBoardChip).filter(Boolean),
    status_key: typeof it.status_key === 'string' ? it.status_key : '',
    awaiting: it.awaiting === true,
    locked: it.locked === true,
    lock_note_id: typeof it.lock_note_id === 'string' ? it.lock_note_id : null,
    lock_note_en: typeof it.lock_note_en === 'string' ? it.lock_note_en : null,
    video_id: Number.isFinite(it.video_id) ? it.video_id : null,
    planned_at: typeof it.planned_at === 'string' ? it.planned_at : null,
  };
}

function cleanBoardGroup(g) {
  if (!isObj(g)) return null;
  return {
    id: typeof g.id === 'string' ? g.id : '',
    title_id: cleanText(g.title_id),
    title_en: cleanText(g.title_en) || cleanText(g.title_id),
    sub_id: cleanText(g.sub_id),
    sub_en: cleanText(g.sub_en) || cleanText(g.sub_id),
    // 'chips': one row per group, items as chips inside it (the
    // stock board's channel rows). 'rows': one row per item (the
    // microstock keyword rows). Anything else falls back to 'rows'.
    layout: g.layout === 'chips' ? 'chips' : 'rows',
    items: (Array.isArray(g.items) ? g.items : []).map(cleanBoardItem).filter(Boolean),
  };
}

function cleanBoard(b) {
  if (!isObj(b) || typeof b.id !== 'string' || !b.id) return null;
  return {
    id: b.id,
    name_id: cleanText(b.name_id) || b.id,
    name_en: cleanText(b.name_en) || cleanText(b.name_id) || b.id,
    icon: typeof b.icon === 'string' && b.icon ? b.icon : 'grid',
    sub_id: cleanText(b.sub_id),
    sub_en: cleanText(b.sub_en) || cleanText(b.sub_id),
    summary: (Array.isArray(b.summary) ? b.summary : [])
      .filter(c => isObj(c) && Number.isFinite(c.value))
      .map(c => ({
        key: typeof c.key === 'string' ? c.key : '',
        label_id: cleanText(c.label_id),
        label_en: cleanText(c.label_en) || cleanText(c.label_id),
        value: c.value,
        tone: typeof c.tone === 'string' ? c.tone : '',
      })),
    decisions: (Array.isArray(b.decisions) ? b.decisions : [])
      .filter(x => isObj(x) && typeof x.id === 'string' && x.id)
      .map(x => ({
        id: x.id,
        label_id: cleanText(x.label_id) || x.id,
        label_en: cleanText(x.label_en) || cleanText(x.label_id) || x.id,
        to: typeof x.to === 'string' ? x.to : null,
      })),
    awaiting_title_id: cleanText(b.awaiting_title_id),
    awaiting_title_en: cleanText(b.awaiting_title_en) || cleanText(b.awaiting_title_id),
    groups_title_id: cleanText(b.groups_title_id),
    groups_title_en: cleanText(b.groups_title_en) || cleanText(b.groups_title_id),
    groups_sub_id: cleanText(b.groups_sub_id),
    groups_sub_en: cleanText(b.groups_sub_en) || cleanText(b.groups_sub_id),
    awaiting_empty_id: cleanText(b.awaiting_empty_id),
    awaiting_empty_en: cleanText(b.awaiting_empty_en) || cleanText(b.awaiting_empty_id),
    foot_id: cleanText(b.foot_id),
    foot_en: cleanText(b.foot_en) || cleanText(b.foot_id),
    awaiting: (Array.isArray(b.awaiting) ? b.awaiting : []).map(cleanBoardItem).filter(Boolean),
    groups: (Array.isArray(b.groups) ? b.groups : []).map(cleanBoardGroup).filter(Boolean),
  };
}

// The Stok Konten board, synthesized from the legacy payload fields.
// Used when an export predates boards (v1) or its boards field is
// malformed: the panel must render exactly what v1.6.4 rendered.
// Wording here mirrors the v1.6.4 i18n strings so the synthesized
// board reads the same in both languages.
function boardsFromLegacy(legacy) {
  const s = summarize(legacy);
  const chipDefs = [
    { key: 'ready', value: s.ready, tone: 'blue', label_id: 'siap tayang', label_en: 'ready to air' },
    { key: 'scheduled', value: s.scheduled, tone: 'green', label_id: 'sudah terjadwal', label_en: 'scheduled' },
    { key: 'awaiting', value: s.awaiting, tone: 'amber', label_id: 'menunggu ACC', label_en: 'awaiting approval' },
    { key: 'on_hold', value: s.on_hold, tone: 'red', label_id: 'ditahan — stok busur', label_en: 'held — arc stock' },
  ];
  const pillFor = (v) => {
    if (v.on_hold) return { tone: 'tahan', label_id: 'Ditahan', label_en: 'Held' };
    if (v.status === 'awaiting_verdict') return { tone: 'jadwal', label_id: 'Menunggu ACC', label_en: 'Awaiting approval' };
    if (v.scheduled) return { tone: 'jadwal', label_id: 'Terjadwal', label_en: 'Scheduled' };
    if (v.status === 'in_production') return { tone: 'produksi', label_id: 'Diproduksi', label_en: 'In production' };
    if (v.status === 'script') return { tone: 'produksi', label_id: 'Naskah', label_en: 'Script' };
    if (v.status === 'queued') return { tone: 'siap', label_id: 'Antre', label_en: 'Queued' };
    return { tone: 'siap', label_id: 'Siap', label_en: 'Ready' };
  };
  const awaiting = legacy.awaiting.map(v => {
    const detail = (v.arc_name ? v.arc_name + (v.arc_part ? ' · Part ' + v.arc_part : '') + ' · ' : '')
      + (v.planned_at ? 'slot ' + v.planned_at.slice(0, 10) : 'slot belum diatur');
    return cleanBoardItem({
      id: 'v' + v.id,
      title: v.title,
      detail_id: detail,
      detail_en: detail,
      tags: [
        { text: v.channel_name || '', tone: '' },
        { text: v.format === 'shorts' ? 'SHORTS' : 'VIDEO PANJANG', tone: '' },
      ].concat(v.on_hold ? [{ text: 'DITAHAN — STOK BUSUR', tone: 'red' }] : []),
      chips: [],
      status_key: v.on_hold ? 'on_hold' : 'awaiting',
      awaiting: true,
      locked: v.on_hold === true,
      lock_note_id: v.on_hold ? 'Jangan tayang duluan.' : null,
      lock_note_en: v.on_hold ? 'Do not air this ahead of its turn.' : null,
      video_id: v.id,
      planned_at: v.planned_at,
    });
  });
  const groups = legacy.channels.map(ch => {
    const times = [];
    for (const v of ch.pipeline) {
      const p = planLabel(v.planned_at, Date.now());
      if (p.kind !== 'none' && !times.includes(p.time)) times.push(p.time);
    }
    const sub = times.length ? times.sort().join(' · ') : (ch.daily_target ? ch.daily_target + ' video / hari' : '');
    return {
      id: 'ch' + ch.id,
      title_id: ch.name,
      title_en: ch.name,
      sub_id: sub,
      sub_en: sub,
      layout: 'chips',
      items: ch.pipeline.map(v => {
        const pill = pillFor(v);
        const chips = [];
        const slot = planLabel(v.planned_at, Date.now());
        if (slot.kind !== 'none') {
          const txt = slot.kind === 'today' ? slot.time
            : slot.kind === 'tomorrow' ? 'besok ' + slot.time
            : slot.day + '/' + slot.month + ' ' + slot.time;
          const txtEn = slot.kind === 'today' ? slot.time
            : slot.kind === 'tomorrow' ? 'tomorrow ' + slot.time
            : slot.day + '/' + slot.month + ' ' + slot.time;
          chips.push({ label_id: txt, label_en: txtEn, tone: 'slot' });
        }
        chips.push({ label_id: pill.label_id, label_en: pill.label_en, tone: pill.tone });
        return cleanBoardItem({
          id: 'v' + v.id,
          title: v.title,
          detail_id: '', detail_en: '', tags: [], chips,
          status_key: v.status,
          awaiting: false, locked: false,
          video_id: v.id, planned_at: v.planned_at,
        });
      }),
    };
  });
  return [cleanBoard({
    id: STOCK_BOARD_ID,
    name_id: 'Stok Konten',
    name_en: 'Content Stock',
    icon: 'film',
    sub_id: 'Isi Bank Konten kantor, tampil di sini',
    sub_en: 'The office Content Bank, shown here',
    summary: chipDefs,
    decisions: [
      { id: 'acc', label_id: 'ACC', label_en: 'Approve', to: 'ready' },
      { id: 'revisi', label_id: 'Revisi', label_en: 'Revise', to: 'in_production' },
      { id: 'tunda', label_id: 'Tunda', label_en: 'Postpone', to: null },
    ],
    awaiting_title_id: 'MENUNGGU ACC',
    awaiting_title_en: 'AWAITING APPROVAL',
    groups_title_id: 'STOK PER CHANNEL',
    groups_title_en: 'STOCK BY CHANNEL',
    groups_sub_id: 'slot tayang JST',
    groups_sub_en: 'air slots in JST',
    awaiting_empty_id: 'Belum ada yang menunggu keputusan. Semua stok sudah jelas statusnya.',
    awaiting_empty_en: 'Nothing is waiting on a decision. Every stock item has a clear status.',
    foot_id: 'Angka dan status mengikuti Bank Konten — panel ini cuma jendela lain ke data yang sama, bukan salinan terpisah. Keputusan di kartu tercatat di PC ini, lalu diterapkan ke Bank Konten pada sinkron berikutnya.',
    foot_en: 'Counts and statuses follow the Content Bank — this panel is another window onto the same data, not a separate copy. A decision recorded on a card is applied to the Content Bank at the next sync.',
    awaiting,
    groups,
  })].filter(Boolean);
}

// Find one item on one board — the awaiting cards first, then the
// group rows (a stock video lives in both places under the same id).
function findBoardItem(data, boardId, itemId) {
  if (!data || !Array.isArray(data.boards)) return null;
  const board = data.boards.find(b => b.id === boardId);
  if (!board) return null;
  const inAwaiting = board.awaiting.find(i => i.id === itemId);
  if (inAwaiting) return { board, item: inAwaiting };
  for (const g of board.groups) {
    const hit = g.items.find(i => i.id === itemId);
    if (hit) return { board, item: hit };
  }
  return null;
}

// The v1.7 decision rule: a locked item rejects EVERY decision (the
// Owner's correction over the v1.6.4 ACC-only block), and the
// decision must be one the board itself configures in its data.
function canDecideBoard(board, item, decisionId) {
  if (!board || !item) return false;
  if (item.locked) return false;
  return board.decisions.some(d => d.id === decisionId);
}

// One outbox row in the documented generic shape. video_id rides
// along only for stock-board items, so the existing sync consumer
// (which keys on video_id) keeps applying stock decisions unchanged.
function buildDecisionRow({ boardId, itemId, decision, videoId, seq, now }) {
  const at = (now instanceof Date ? now : new Date()).toISOString();
  const row = {
    decision_id: 'hd-' + Date.parse(at).toString(36) + '-' + (Number.isFinite(seq) ? seq : 0),
    board_id: boardId,
    item_id: itemId,
    decision,
    at,
  };
  if (Number.isFinite(videoId)) row.video_id = videoId;
  return row;
}

// "board:item" -> the decision still waiting for a consumer.
// Acknowledged ids drop out; the newest decision per item wins.
// Legacy rows (no board fields) map onto the stock board so an
// outbox written by v1.6.4 still shows its pending state here.
function pendingBoardMap(rows, ackIds) {
  const ack = new Set(Array.isArray(ackIds) ? ackIds : []);
  const out = {};
  for (const r of rows || []) {
    if (ack.has(r.decision_id)) continue;
    const boardId = typeof r.board_id === 'string' ? r.board_id : STOCK_BOARD_ID;
    const itemId = typeof r.item_id === 'string' ? r.item_id : ('v' + r.video_id);
    out[boardId + ':' + itemId] = r;
  }
  return out;
}

// The data-source setting: a user-chosen hub-data.json path wins;
// anything else (blank, non-string) falls back to the default path
// in userData where the office sync delivers its pushes.
function resolveDataPath(customPath, defaultPath) {
  if (typeof customPath === 'string' && customPath.trim()) return customPath.trim();
  return defaultPath;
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
    const parsed = {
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
    // v1.7 boards: parse the data-driven boards when the export
    // carries them; otherwise synthesize the stock board from the
    // legacy fields so v1 exports render unchanged. An explicit
    // empty boards array is intentional (v1.8.1, Owner order): the
    // exporter removed every board, so no board is synthesized and
    // the sidebar hides the whole section.
    const boards = (Array.isArray(d.boards) ? d.boards : []).map(cleanBoard).filter(Boolean);
    parsed.boards = Array.isArray(d.boards) ? boards : boardsFromLegacy(parsed);
    return parsed;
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
// while the sync job is halfway through copying it. Two row shapes
// are accepted: the v1.6.4 legacy row ({decision_id, video_id,
// decision}) and the v1.7 generic row ({decision_id, board_id,
// item_id, decision, video_id?}). A generic row's decision id is
// free-form text — each board configures its own decision set, so
// membership is enforced when the row is written (canDecideBoard),
// not when it is read back.
function parseOutbox(text) {
  const rows = [];
  if (typeof text !== 'string') return rows;
  for (const line of text.split('\n')) {
    const t = line.trim();
    if (!t) continue;
    try {
      const r = JSON.parse(t);
      if (!isObj(r) || typeof r.decision_id !== 'string') continue;
      const at = typeof r.at === 'string' ? r.at : null;
      if (typeof r.board_id === 'string' && typeof r.item_id === 'string'
        && typeof r.decision === 'string' && r.decision) {
        const row = { decision_id: r.decision_id, board_id: r.board_id, item_id: r.item_id, decision: r.decision, at };
        if (Number.isFinite(r.video_id)) row.video_id = r.video_id;
        rows.push(row);
      } else if (Number.isFinite(r.video_id) && DECISIONS.includes(r.decision)) {
        rows.push({ decision_id: r.decision_id, video_id: r.video_id, decision: r.decision, at });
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
  return {
    DECISIONS, STOCK_BOARD_ID, parseHubData, summarize, parseOutbox, pendingMap, canDecide, planLabel,
    cleanBoard, cleanBoardItem, boardsFromLegacy, findBoardItem, canDecideBoard, buildDecisionRow,
    pendingBoardMap, resolveDataPath,
  };
});
