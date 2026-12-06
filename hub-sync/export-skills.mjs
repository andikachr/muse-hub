#!/usr/bin/env node
// Merge the installed skill catalogue into the hub payload.
//
// Usage: export-skills.mjs <staging.json> <out-hub-data.json>
//
// Scans ~/workspace/custom-skills and /opt/muse/skills for SKILL.md
// files. On a name clash the custom skill wins (the office rule:
// custom skills take precedence over built-ins for the same domain).
// Grouping is by the explicit rules below; anything unmatched lands
// in Umum. The panel renders exactly what this export produces, so
// the counts on the PC always match the catalogue on this VM.
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';

const CUSTOM_DIR = path.join(os.homedir(), 'workspace', 'custom-skills');
const BUILTIN_DIR = '/opt/muse/skills';

const VIDEO_SET = new Set([
  'bang-motion', 'ai-video-explainer', 'ai-video-explainer-strict-visual',
  'make-2d-video', 'directing-stickman-videos', 'new-video',
  'long-form-motion-graphic-by-nalarka', 'motion-canvas', 'ai-motion-studio',
  'animate', 'audio-design', 'meme-factory',
]);
const MICROSTOCK_SET = new Set([
  'project-hunter', 'image-search', 'canvas-design', 'logo-design',
  'smb-product-shots', 'remember-products', 'shopping', 'marketplaces',
  'style-tryon', 'groceries', 'invoice-organizer',
]);
const PENERBITAN_SET = new Set([
  'humanizer', 'antislop', 'antislop-copywriting', 'antislop-human',
  'copywriting', 'copy-editing', 'content-research-writer', 'email-sequence',
  'generate-podcast', 'spoken-audio', 'transcribe-recordings',
  'meeting-follow-up', 'knowledge-organization', 'documents',
]);

function groupOf(name) {
  if (name.startsWith('kane-trades-')) return 'trading';
  if (name.startsWith('remotion') || name.startsWith('motion-')
    || name.startsWith('anatomy') || name.startsWith('hairline-')
    || VIDEO_SET.has(name)) return 'video';
  if (MICROSTOCK_SET.has(name)) return 'microstock';
  if (PENERBITAN_SET.has(name)) return 'penerbitan';
  return 'umum';
}

const GROUP_META = [
  { id: 'video', name_id: 'Video & Motion', name_en: 'Video & Motion',
    desc_id: 'Produksi video divisi konten — Remotion, motion graphic, sampai QC frame.',
    desc_en: 'Content-division video production — Remotion, motion graphics, through to frame QC.' },
  { id: 'microstock', name_id: 'Microstock', name_en: 'Microstock',
    desc_id: 'Jalur Pinkle Vault — riset keyword, bikin aset, urus metadata.',
    desc_en: 'The Pinkle Vault lane — keyword research, asset making, metadata.' },
  { id: 'penerbitan', name_id: 'Penerbitan', name_en: 'Publishing',
    desc_id: 'Meja Nichi Press — naskah, poles bahasa, dan urusan terbit.',
    desc_en: 'The Nichi Press desk — manuscripts, language polish, and publishing matters.' },
  { id: 'trading', name_id: 'Trading', name_en: 'Trading',
    desc_id: 'Paket Kane Trades buat Piu — simulasi kertas XAUUSD saja, uang asli belum jalan.',
    desc_en: 'The Kane Trades kit for Piu — XAUUSD paper simulation only, no real money yet.' },
  { id: 'umum', name_id: 'Umum', name_en: 'General',
    desc_id: 'Perkakas lintas divisi — rencana kerja, dokumen, email, jadwal, dan hal-hal operasional lain.',
    desc_en: 'Cross-division tools — work plans, documents, email, schedules, and other operations.' },
];

function scan(dir) {
  const found = new Map();
  let entries = [];
  try { entries = fs.readdirSync(dir, { withFileTypes: true }); } catch { return found; }
  for (const e of entries) {
    if (!e.isDirectory()) continue;
    const skillFile = path.join(dir, e.name, 'SKILL.md');
    if (!fs.existsSync(skillFile)) continue;
    let name = e.name;
    try {
      const head = fs.readFileSync(skillFile, 'utf8').slice(0, 2000);
      const m = head.match(/^---[\s\S]*?^name:\s*["']?([^\n"']+)["']?\s*$/m);
      if (m) name = m[1].trim();
    } catch { /* keep the folder name */ }
    found.set(name, true);
  }
  return found;
}

const names = scan(CUSTOM_DIR);
for (const n of scan(BUILTIN_DIR).keys()) {
  if (!names.has(n)) names.set(n, true);
}

const byGroup = new Map(GROUP_META.map(g => [g.id, []]));
for (const n of names.keys()) byGroup.get(groupOf(n)).push(n);

const groups = GROUP_META.map(g => ({
  ...g,
  count: byGroup.get(g.id).length,
  names: byGroup.get(g.id).sort(),
}));

const [stagingPath, outPath] = process.argv.slice(2);
const payload = JSON.parse(fs.readFileSync(stagingPath, 'utf8'));
payload.skills = { total: names.size, groups };
fs.writeFileSync(outPath, JSON.stringify(payload, null, 1));
console.log('skills ok: total', names.size,
  '| groups', groups.map(g => g.id + '=' + g.count).join(' '),
  '| bytes', fs.statSync(outPath).size);
