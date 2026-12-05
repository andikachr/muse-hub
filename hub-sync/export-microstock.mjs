#!/usr/bin/env node
// Append the Microstock board to the hub payload.
//
// Usage: export-microstock.mjs <listitems.json> <listkeywords.json> <hub-data.json>
//
// The two inputs are saved results of the Gudang Vektor Space
// actions (slug `antrean-trace-aset`): `listitems` for the asset
// queue and `listkeywords` for the per-keyword production roll-up.
// The Space's declared actions are the only read path — its app.db
// is never touched, exactly like the Bank Konten board reads
// pantau-youtube through getdashboard.
//
// Board content (v1.7):
//   - summary chips computed from the source counts at export time:
//     passed QC, trace queue, not-yet-generated, upload queue.
//     "Not generated yet" follows the office definition settled on
//     2 Dec 2026: an asset still at status `belum` whose source file
//     was never attached — registered is not generated.
//   - awaiting items: the Slate R keywords that have not entered
//     production (a real production decision), plus the three regen
//     cases O03 / O08 / P11 as LOCKED items (held outside the
//     ordinary queue for the R1–R3 regen round).
//   - groups: one row per keyword that has registered assets, with
//     stage chips per pipeline step; then the upload plan grouped
//     by date from the source's own uploadDates roll-up.
//   - decisions on this board are RECORDED ONLY in v1.7: they land
//     in hub-decisions-out.jsonl like any board decision, but no
//     consumer applies them to the Pinkle queue yet. The board's
//     foot note says so, and so does docs/FORMAT-PAPAN.md.
import fs from 'node:fs';

const REGEN_CODES = ['O03', 'O08', 'P11'];
const SLATE_R_KEYWORDS = [
  'english bulldog vector',
  'great wall of china vector',
  'ice cream scoop vector',
  'nail polish vector',
];

function unwrap(raw) {
  const d = raw && typeof raw === 'object' ? raw : {};
  return d.data && typeof d.data === 'object' ? d.data : d;
}

function titleCase(keyword) {
  const base = String(keyword || '').replace(/\s+vector\s*$/i, '').trim();
  return base.replace(/\b\w/g, (c) => c.toUpperCase());
}

const MONTHS_ID = ['Jan', 'Feb', 'Mar', 'Apr', 'Mei', 'Jun', 'Jul', 'Agu', 'Sep', 'Okt', 'Nov', 'Des'];
const MONTHS_EN = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

function dateLabel(iso, lang) {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(String(iso || ''));
  if (!m) return String(iso || '');
  const day = Number(m[3]);
  const mon = Number(m[2]) - 1;
  return lang === 'en' ? `${MONTHS_EN[mon]} ${day}, ${m[1]}` : `${day} ${MONTHS_ID[mon]} ${m[1]}`;
}

function main() {
  const [itemsPath, keywordsPath, hubPath] = process.argv.slice(2);
  const itemsData = unwrap(JSON.parse(fs.readFileSync(itemsPath, 'utf8')));
  const keywordsData = unwrap(JSON.parse(fs.readFileSync(keywordsPath, 'utf8')));
  const payload = JSON.parse(fs.readFileSync(hubPath, 'utf8'));

  const counts = itemsData.counts || {};
  const items = Array.isArray(itemsData.items) ? itemsData.items : [];
  const keywords = Array.isArray(keywordsData.keywords) ? keywordsData.keywords : [];
  const uploadDates = Array.isArray(itemsData.uploadDates) ? itemsData.uploadDates : [];

  const num = (v) => (Number.isFinite(v) ? v : 0);
  const notGenerated = items.filter((i) => i.status === 'belum' && !i.source_attached).length;

  // Per-keyword source split (registered vs actually in the trace
  // queue) from the item rows, keyed by keyword_id.
  const perKeyword = new Map();
  const slateOf = new Map();
  for (const i of items) {
    if (!Number.isFinite(i.keyword_id)) continue;
    const agg = perKeyword.get(i.keyword_id) || { belumNoSrc: 0, belumSrc: 0 };
    if (i.status === 'belum') {
      if (i.source_attached) agg.belumSrc += 1; else agg.belumNoSrc += 1;
    }
    perKeyword.set(i.keyword_id, agg);
    const m = /^([A-Z]\d+)-/.exec(String(i.code || ''));
    if (m && !slateOf.has(i.keyword_id)) slateOf.set(i.keyword_id, m[1]);
  }

  const awaiting = [];
  for (const kw of keywords) {
    if (!SLATE_R_KEYWORDS.includes(kw.keyword) || num(kw.variants) > 0) continue;
    const note = kw.note || kw.signal || '';
    awaiting.push({
      id: 'kw-' + kw.id,
      title: titleCase(kw.keyword) + ' — set ' + num(kw.target_variants || 12) + ' aset',
      title_en: titleCase(kw.keyword) + ' — set of ' + num(kw.target_variants || 12) + ' assets',
      detail_id: (note ? note + ' · ' : '') + 'Keyword riset Pinkle, belum masuk produksi · target ' + num(kw.target_variants || 12) + ' varian flat satu subjek, latar putih.',
      detail_en: (note ? note + ' · ' : '') + 'A Pinkle research keyword, not in production yet · target ' + num(kw.target_variants || 12) + ' flat single-subject variants on a white background.',
      tags: [
        { text: 'SLATE R', tone: '' },
        { text: 'KEYWORD BARU', text_en: 'NEW KEYWORD', tone: '' },
      ],
      chips: [],
      status_key: 'belum',
      awaiting: true,
      locked: false,
      lock_note_id: null,
      lock_note_en: null,
      video_id: null,
      planned_at: null,
    });
  }
  for (const code of REGEN_CODES) {
    const item = items.find((i) => i.code === code);
    if (!item) continue;
    awaiting.push({
      id: 'aset-' + code,
      title: 'Set ' + code + ' — kasus regen khusus',
      title_en: 'Set ' + code + ' — special regen case',
      detail_id: item.name || '',
      detail_en: item.name || '',
      tags: [
        { text: 'SLATE ' + code.charAt(0), tone: '' },
        { text: 'TERKUNCI — REGEN DITAHAN', text_en: 'LOCKED — REGEN HELD', tone: 'red' },
      ],
      chips: [],
      status_key: 'belum',
      awaiting: true,
      locked: true,
      lock_note_id: 'Dipegang di luar antrean biasa. Set ini masuk daftar regen khusus; semua keputusan mati sampai hasil regennya selesai dicek.',
      lock_note_en: 'Held outside the regular queue. This set is on the special regen list; every decision stays off until its regen result has been checked.',
      video_id: null,
      planned_at: null,
    });
  }

  const stageChips = (kw) => {
    const agg = perKeyword.get(kw.id) || { belumNoSrc: 0, belumSrc: 0 };
    const total = num(kw.variants);
    const stages = [
      { n: agg.belumNoSrc, id: 'Belum digenerate', en: 'Not generated yet', tone: 'raw', key: 'belum' },
      { n: agg.belumSrc, id: 'Antrean trace', en: 'Trace queue', tone: 'trace', key: 'antrean_trace' },
      { n: num(kw.menunggu_qc), id: 'Menunggu QC', en: 'Waiting for QC', tone: 'trace', key: 'menunggu_qc' },
      { n: num(kw.lulus_qc), id: 'Lulus QC', en: 'Passed QC', tone: 'qc', key: 'lulus_qc' },
      { n: num(kw.antre_upload), id: 'Terjadwal upload', en: 'Scheduled to upload', tone: 'jadwal', key: 'terjadwal' },
      { n: num(kw.terunggah), id: 'Terunggah', en: 'Uploaded', tone: 'up', key: 'terunggah' },
    ];
    return stages.filter((s) => s.n > 0).map((s) => ({
      label_id: s.id + (total > 0 && s.n < total ? ' · ' + s.n : ''),
      label_en: s.en + (total > 0 && s.n < total ? ' · ' + s.n : ''),
      tone: s.tone,
      _key: s.key,
    }));
  };

  const keywordItems = keywords
    .filter((kw) => num(kw.variants) > 0)
    .sort((a, b) => a.id - b.id)
    .map((kw) => {
      const chips = stageChips(kw);
      const slate = slateOf.get(kw.id);
      return {
        id: 'kw-' + kw.id,
        title: titleCase(kw.keyword),
        detail_id: (slate ? 'Slate ' + slate + ' · ' : '') + num(kw.variants) + ' aset',
        detail_en: (slate ? 'Slate ' + slate + ' · ' : '') + num(kw.variants) + ' assets',
        tags: [],
        chips: chips.map(({ _key, ...c }) => c),
        status_key: chips.length ? chips[chips.length - 1]._key : 'belum',
        awaiting: false,
        locked: false,
        lock_note_id: null,
        lock_note_en: null,
        video_id: null,
        planned_at: null,
      };
    });

  const uploadItems = uploadDates.map((u) => ({
    id: 'up-' + u.date,
    title: dateLabel(u.date, 'id'),
    title_en: dateLabel(u.date, 'en'),
    detail_id: num(u.count) + ' aset',
    detail_en: num(u.count) + ' assets',
    tags: [],
    chips: [{ label_id: 'Terjadwal upload', label_en: 'Scheduled to upload', tone: 'jadwal' }],
    status_key: 'terjadwal',
    awaiting: false,
    locked: false,
    lock_note_id: null,
    lock_note_en: null,
    video_id: null,
    planned_at: null,
  }));

  const board = {
    id: 'microstock',
    name_id: 'Microstock',
    name_en: 'Microstock',
    icon: 'image',
    sub_id: 'Papan dari antrean Pinkle Vault — generate, trace, QC, sampai upload',
    sub_en: 'Board from the Pinkle Vault queue — generate, trace, QC, through to upload',
    summary: [
      { key: 'lulus_qc', label_id: 'lulus QC', label_en: 'passed QC', value: num(counts.lulus_qc), tone: 'green' },
      { key: 'antrean_trace', label_id: 'antrean trace', label_en: 'in the trace queue', value: num(counts.antrean_trace), tone: 'blue' },
      { key: 'belum_digenerate', label_id: 'belum digenerate', label_en: 'not generated yet', value: notGenerated, tone: 'amber' },
      { key: 'antrean_upload', label_id: 'antrean upload', label_en: 'in the upload queue', value: num(counts.antrean_upload), tone: '' },
    ],
    decisions: [
      { id: 'acc', label_id: 'ACC', label_en: 'Approve', to: 'produksi' },
      { id: 'revisi', label_id: 'Revisi', label_en: 'Revise', to: null },
      { id: 'tunda', label_id: 'Tunda', label_en: 'Postpone', to: null },
    ],
    awaiting_title_id: 'MENUNGGU KEPUTUSAN',
    awaiting_title_en: 'AWAITING A DECISION',
    awaiting_empty_id: 'Belum ada yang menunggu keputusan di papan ini.',
    awaiting_empty_en: 'Nothing is waiting on a decision on this board.',
    groups_title_id: '',
    groups_title_en: '',
    groups_sub_id: '',
    groups_sub_en: '',
    foot_id: 'Papan ini membaca antrean Gudang Vektor yang sama dengan dasbor Pinkle. Keputusan di papan ini baru tercatat di PC ini — belum ada jalur yang menerapkannya ke antrean Pinkle.',
    foot_en: 'This board reads the same Gudang Vektor queue as the Pinkle dashboard. Decisions on this board are only recorded on this PC — nothing applies them to the Pinkle queue yet.',
    awaiting,
    groups: [
      {
        id: 'keywords',
        title_id: 'KELOMPOK PER KEYWORD',
        title_en: 'GROUPS BY KEYWORD',
        sub_id: 'jalur aset per set',
        sub_en: 'asset path per set',
        layout: 'rows',
        items: keywordItems,
      },
      {
        id: 'rencana-upload',
        title_id: 'RENCANA UPLOAD',
        title_en: 'UPLOAD PLAN',
        sub_id: 'kelompok per tanggal',
        sub_en: 'grouped by date',
        layout: 'rows',
        items: uploadItems,
      },
    ],
  };

  payload.boards = (Array.isArray(payload.boards) ? payload.boards : [])
    .filter((b) => b && b.id !== 'microstock');
  payload.boards.push(board);
  fs.writeFileSync(hubPath, JSON.stringify(payload, null, 1));
  console.log('microstock ok: chips',
    board.summary.map((c) => c.key + '=' + c.value).join(' '),
    '| awaiting', board.awaiting.length,
    '| keyword rows', keywordItems.length,
    '| upload groups', uploadItems.length);
}

main();
