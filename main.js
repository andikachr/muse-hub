const { app, BrowserWindow, WebContentsView, ipcMain, dialog, Menu, session, screen, Notification, shell, nativeImage, net, nativeTheme } = require('electron');
const fs = require('fs');
const path = require('path');
const { pathToFileURL } = require('url');
const { truncateSnippet } = require('./lib/reply-detector');
const { createReplyGuard } = require('./lib/reply-guard');
const { SNAPSHOT_SCRIPT } = require('./lib/reply-inject');
const { createReplyMonitor } = require('./lib/reply-monitor');
const replyStats = require('./lib/reply-stats');
const activityHistory = require('./lib/activity-history');
const updater = require('./lib/updater');
const badge = require('./lib/badge');
const activityOrder = require('./lib/activity-order');
const themeSource = require('./lib/theme-source');
const pixelAvatar = require('./lib/pixel-avatar');
const avatarScore = require('./lib/avatar-score');
const tokenUsageLib = require('./lib/token-usage');
const roomChat = require('./lib/room-chat');
const roomSend = require('./lib/room-send');
const roomThreadsLib = require('./lib/room-threads');
const broadcastLib = require('./lib/broadcast');
const wakeAllLib = require('./lib/wake-all');
const warmCapLib = require('./lib/warm-cap');
const accountMeta = require('./lib/account-meta');
const hubDataLib = require('./lib/hub-data');
const quotaWarn = require('./lib/quota-warn');
const domUsageLib = require('./lib/dom-usage');
const downloadLogLib = require('./lib/download-log');
const i18n = require('./lib/i18n');

const APP_VERSION = require('./package.json').version;

// Windows toast identity. Without an explicit AppUserModelID, Windows
// attributes this unpackaged app's notifications to the generic
// Electron identity and silently drops the toast (the reply-finished
// notification never appeared in the 3 Dec field tests even though the
// finish was recorded). Set it as early as possible — before any
// Notification can be created — and pair it with the Start Menu
// shortcut "Muse Hub" that carries the same AppUserModelID
// (installed alongside v1.5.3), which is what lets Windows show the
// toast under the app's own name.
if (process.platform === 'win32') {
  try { app.setAppUserModelId('com.gegevision.musemulti'); } catch (_) {}
}

// Brand rename guard (v1.5.4): package.json now carries
// productName "Muse Hub", and Electron derives the userData folder
// from productName when one is present — without this pin the app
// would silently start over in a fresh "Muse Hub" folder and every
// saved login (partition persist:muse-<id>) would be stranded in the
// old one. Pin userData to the legacy 'muse-multi' folder explicitly,
// before anything else reads a path. The AppUserModelID above and the
// session partition scheme do NOT change with the brand.
try { app.setPath('userData', path.join(app.getPath('appData'), 'muse-multi')); } catch (_) {}

const HOME_URL = process.env.MUSE_MULTI_URL || 'https://muse.ai';
// The dedicated room conversation is a muse.ai SIDE CHAT (field
// evidence, v1.6.3): the main chat is a single stream at the root
// route and never changes URL, while "New side chat" routes to
// /thread/new and, once the first message is sent, /thread/<id> —
// an addressable conversation the room can call its own.
const THREAD_NEW_URL = 'https://muse.ai/thread/new';
const HOME_ORIGIN = (() => { try { return new URL(HOME_URL).origin; } catch (_) { return ''; } })();
// Main-process acceptance guard for reply-finished events (review I-1):
// the tab must currently show the app origin and each account is rate-
// limited, so page content cannot forge or spam finish events.
const replyGuard = createReplyGuard({ cooldownMs: 3000 });
// Reply-finished detectors, one per account, fed by main-process polling
// (see pollReplies). The state machines live here, not in the page.
const replyMonitor = createReplyMonitor();
// Shell geometry (sidebar layout, Hub-style). These constants MUST match
// the CSS in index.html: sidebar 236px, info panel 264px, session header
// 63px + web strip 34px above the live view.
const SIDE_W = 236;
const INFO_W = 264;
const VIEW_TOP = 97;

const PALETTE = [
  { key: 'blue',   label: 'Biru',   c1: '#2f6fed', c2: '#7aa5ff' },
  { key: 'purple', label: 'Ungu',   c1: '#9b5de5', c2: '#c77dff' },
  { key: 'green',  label: 'Hijau',  c1: '#2f9e6e', c2: '#5ec98f' },
  { key: 'orange', label: 'Oranye', c1: '#e07b39', c2: '#f2a65e' },
  { key: 'pink',   label: 'Pink',   c1: '#e5538a', c2: '#f28bb4' },
  { key: 'teal',   label: 'Toska',  c1: '#2a9d8f', c2: '#57c4b8' },
  { key: 'red',    label: 'Merah',  c1: '#d64550', c2: '#ef7d85' },
  { key: 'gold',   label: 'Emas',   c1: '#c9a227', c2: '#e5c65b' },
];
const AVATAR_EXTS = ['.png', '.jpg', '.jpeg', '.webp', '.gif', '.bmp'];

let win = null;
let accounts = [];
let activeId = 'home';
let lastSessionId = null; // most recently opened account (for the "Sesi akun" nav)
let darkMode = false;
let lang = 'id'; // interface language (ui-prefs.json); 'id' is the default
// Polish P2 (Task 17): wallpaper Beranda + tampilan daftar akun, juga di
// ui-prefs.json. 'bawaan' = token --bg; 'gradasi-1'..'gradasi-4' = gradasi
// CSS orisinal; 'kustom' = gambar pilihan user (wallpaperFile di userData).
let wallpaper = 'bawaan';
let tampilanDaftar = 'grid';
let wallpaperFile = null; // nama berkas di userData, mis. 'wallpaper-kustom.jpg'
let hubDataCustomPath = null; // v1.7: user-chosen hub-data.json location (ui-prefs.json); null = the default in userData
let metaOverrides = {}; // v1.7: division label / accent overrides (account-meta.json in userData), keyed by lower-cased account name
// Interaction holds for the activity re-sort (Ruling R12). Two SEPARATE
// boolean holds, one per source, so one source's stray release can never
// clear the other's hold (review finding I-B): the shell's rename hold
// (IPC ui:busy) and the main process's own context-menu hold.
let holdRename = false;
let holdMenu = false;
let menuHoldSince = 0;
let pendingBump = false; // an activity reorder is waiting for a quiet moment
const views = new Map(); // account id -> WebContentsView
const lastUrls = new Map(); // account id -> last known main-frame URL (login heuristic)
let stats = replyStats.emptyStats('');
let updateInfo = null; // { version, url } when a newer release is known

function todayStr() {
  const d = new Date();
  return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
}
// Label hari singkat untuk grafik aktivitas 7 hari, dari kamus i18n
// sesuai bahasa tampilan saat ini (daySun..daySat). 'YYYY-MM-DD' yang
// tidak valid dikembalikan apa adanya — jangan pernah menebak hari.
const DAY_KEYS = ['daySun', 'dayMon', 'dayTue', 'dayWed', 'dayThu', 'dayFri', 'daySat'];
function labelHari(dateStr) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(dateStr || ''));
  if (!m) return String(dateStr || '');
  const d = new Date(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  if (Number.isNaN(d.getTime())) return String(dateStr);
  return i18n.translate(lang, DAY_KEYS[d.getDay()]);
}
function statsPath() {
  return path.join(app.getPath('userData'), 'stats.json');
}
function loadStats() {
  try {
    const parsed = JSON.parse(fs.readFileSync(statsPath(), 'utf8'));
    if (parsed && typeof parsed === 'object' && parsed.accounts) {
      stats = replyStats.emptyStats(parsed.date || '');
      for (const [id, e] of Object.entries(parsed.accounts)) {
        stats.accounts[id] = {
          unread: Number.isFinite(e.unread) ? e.unread : 0,
          repliesToday: Number.isFinite(e.repliesToday) ? e.repliesToday : 0,
          lastReplyAt: Number.isFinite(e.lastReplyAt) ? e.lastReplyAt : 0,
        };
      }
      // Riwayat balasan per hari (grafik 7 hari): hanya entri tanggal
      // valid berisi angka yang dimuat; sisanya dibuang, bukan ditebak.
      if (parsed.harian && typeof parsed.harian === 'object') {
        for (const [d, n] of Object.entries(parsed.harian)) {
          if (/^\d{4}-\d{2}-\d{2}$/.test(d) && Number.isFinite(n)) stats.harian[d] = n;
        }
      }
    }
  } catch (_) { /* no stats yet */ }
  replyStats.rolloverIfNeeded(stats, todayStr());
}
function saveStats() {
  try { fs.writeFileSync(statsPath(), JSON.stringify(stats, null, 2)); } catch (_) {}
}
// ---------- Token usage (v1.5.4) ----------
// Per-account Muse quota, read with the account's own logged-in
// session via the muse.ai subscription server action. The cache lives
// in token-cache.json in userData: the last known action hash plus, per
// account, the display model from lib/token-usage (server labels only —
// raw topup numbers never enter it). Refresh is background work: it
// must never throw, crash, or block the UI.
let tokenCache = { actionHash: tokenUsageLib.DEFAULT_ACTION_HASH, accounts: {} };
const tokenInflight = new Set();
let refreshAllPromise = null;
function tokenCachePath() {
  return path.join(app.getPath('userData'), 'token-cache.json');
}
// Tangkapan mentah probe kuota cadangan (Task 9): teks /subscriptions
// yang berhasil di-parse DOM-nya, cap 24000 karakter, satu berkas per
// akun — padanan desktop dari `diagnostik/slot<N>.json` Android (Task 10
// yang membaca format ini). Hanya ditulis bila parse DOM berhasil.
function tokenDiagnosticsPath(id) {
  const safe = String(id == null ? '' : id).replace(/[^A-Za-z0-9_-]/g, '_');
  return path.join(app.getPath('userData'), 'token-diagnostics-' + safe + '.txt');
}
function loadTokenCache() {
  try {
    const parsed = JSON.parse(fs.readFileSync(tokenCachePath(), 'utf8'));
    if (parsed && typeof parsed === 'object') {
      if (typeof parsed.actionHash === 'string' && /^[0-9a-f]{40}$/i.test(parsed.actionHash)) {
        tokenCache.actionHash = parsed.actionHash;
      }
      if (parsed.accounts && typeof parsed.accounts === 'object') {
        for (const [id, e] of Object.entries(parsed.accounts)) {
          if (e && typeof e === 'object' && e.model && typeof e.model === 'object') {
            tokenCache.accounts[id] = {
              fetchedAt: Number.isFinite(e.fetchedAt) ? e.fetchedAt : 0,
              stale: e.stale === true,
              model: e.model,
              // 'dom' = angka cadangan dari parse DOM panel Usage (Task 9);
              // selain itu undefined = angka dari Server Action.
              source: e.source === 'dom' ? 'dom' : undefined,
              warnedResetKey: typeof e.warnedResetKey === 'string' ? e.warnedResetKey : null,
            };
          }
        }
      }
    }
  } catch (_) { /* no cache yet */ }
}
function saveTokenCache() {
  try { fs.writeFileSync(tokenCachePath(), JSON.stringify(tokenCache, null, 2)); } catch (_) {}
}
async function fetchWithTimeout(ses, url, opts, ms) {
  const ctl = new AbortController();
  const timer = setTimeout(() => ctl.abort(), ms);
  try {
    const doFetch = typeof ses.fetch === 'function'
      ? ses.fetch.bind(ses)
      : (u, o) => net.fetch(u, { ...o, session: ses });
    return await doFetch(url, { ...(opts || {}), signal: ctl.signal });
  } finally {
    clearTimeout(timer);
  }
}
// One subscription POST with a given action hash. Model or null.
// Origin/Referer are REQUIRED: Next.js server actions reject POSTs
// whose Origin does not match the host (built-in CSRF check), and a
// main-process session fetch carries no page origin of its own. The
// 3 Dec probe call succeeded from inside the logged-in page, where the
// browser supplies Origin automatically; the first v1.5.4 build omitted
// it here and every account's refresh failed silently on the Owner's PC
// (empty token-cache after startup) until the header was added — proven
// live the same night: with Origin set, all accounts answered.
function tokenLog(msg) { try { fs.appendFileSync(path.join(app.getPath('userData'), 'token-refresh.log'), new Date().toISOString() + ' ' + msg + '\n'); } catch (_) {} }
async function tryTokenPost(ses, hash) {
  try {
    const res = await fetchWithTimeout(ses, 'https://muse.ai/', {
      method: 'POST',
      headers: { 'Next-Action': hash, 'Content-Type': 'text/plain;charset=UTF-8', 'Origin': 'https://muse.ai', 'Referer': 'https://muse.ai/' },
      body: '[{"includeAgreement":true}]',
    }, 10000);
    const bodyText = await res.text();
    tokenLog('POST ' + hash.slice(0, 8) + ' status=' + (res && res.status) + ' len=' + bodyText.length + ' head=' + JSON.stringify(bodyText.slice(0, 200)));
    if (!res || res.status !== 200) return null;
    const sub = tokenUsageLib.parseSubscriptionResponse(bodyText);
    if (!sub) return null;
    return tokenUsageLib.toDisplayModel(sub, Date.now());
  } catch (_) {
    return null;
  }
}
// Re-discovery when the known action hash stops working: the hash is a
// build artifact of the muse.ai frontend. Fetch the subscriptions page
// (its SSR body may already carry the payload), otherwise scan its JS
// chunks for the chunk that mentions the action's argument name and
// try the hashes nearest to that anchor. The first candidate that
// answers becomes the new persisted hash. Last resort (Task 9): parse
// the SAME /subscriptions text as a DOM Usage panel — the view is never
// navigated to Settings for this; the fallback only reads the HTML this
// function already fetched. A DOM model is marked `source: 'dom'` on
// the returned object so the caller can store it on the cache entry
// (never silently presented as a Server Action number).
async function rediscoverTokenModel(ses, accountId) {
  try {
    const res = await fetchWithTimeout(ses, 'https://muse.ai/subscriptions', {}, 10000);
    const text = res ? await res.text() : '';
    tokenLog('GET /subscriptions status=' + (res && res.status) + ' url=' + (res && res.url) + ' len=' + text.length + ' anchor=' + text.includes('includeAgreement') + ' usageRowLabel=' + text.includes('usageRowLabel'));
    if (!res || res.status !== 200) return null;
    const sub = tokenUsageLib.parseSubscriptionResponse(text);
    if (sub) {
      const model = tokenUsageLib.toDisplayModel(sub, Date.now());
      if (model) return model;
    }
    const chunkUrls = tokenUsageLib.extractChunkUrls(text, 'https://muse.ai/subscriptions');
    const candidates = []; tokenLog('chunks=' + chunkUrls.length);
    for (const url of chunkUrls) {
      try {
        const cr = await fetchWithTimeout(ses, url, {}, 8000);
        if (!cr || cr.status !== 200) continue;
        const chunkText = await cr.text();
        if (!chunkText.includes('includeAgreement')) continue; tokenLog('anchor chunk ' + url);
        for (const h of tokenUsageLib.findActionCandidates(chunkText)) {
          if (!candidates.includes(h)) candidates.push(h);
        }
      } catch (_) { /* one bad chunk must not stop the scan */ }
    }
    for (const hash of candidates.slice(0, 8)) {
      const model = await tryTokenPost(ses, hash);
      if (model) {
        tokenCache.actionHash = hash;
        return model;
      }
    }
    // Cadangan terakhir: panel Usage dari teks /subscriptions yang sama.
    // parseDomUsage mengembalikan null (bukan model salah) bila penanda
    // tidak ditemukan — halaman Settings yang sudah berubah tidak boleh
    // menghasilkan angka karangan.
    const domModel = domUsageLib.parseDomUsage(text);
    if (domModel) {
      domModel.fetchedAt = Date.now();
      domModel.source = 'dom';
      if (accountId != null) {
        try { fs.writeFileSync(tokenDiagnosticsPath(accountId), text.slice(0, 24000)); } catch (_) {}
      }
      return domModel;
    }
  } catch (_) { /* fall through: caller marks the old entry stale */ }
  return null;
}
// Quota-low warning (v1.5.6): after a successful refresh, toast ONCE
// per reset cycle when an account's Weekly usage runs low (lib/quota-
// warn decides; the cycle key it toasted for is persisted in the token
// cache, so refreshes never re-toast within the same cycle). Muted
// accounts stay silent, exactly like reply-finished toasts — and an
// untoasted warning is not marked, so unmuting can still surface it.
function maybeWarnQuota(id, model) {
  const acct = accounts.find(a => a.id === id);
  if (!acct || acct.muted) return;
  const entry = tokenCache.accounts[id];
  if (!quotaWarn.shouldToast(entry, model)) return;
  if (!Notification.isSupported()) return;
  const ev = quotaWarn.evaluateQuota(model);
  const reset = typeof model.resetText === 'string' ? model.resetText : '';
  const body = ev.reason === 'percent'
    ? i18n.translate(lang, 'quotaWarnPercent', { percent: Math.round(model.weeklyPercent), reset }).trim()
    : i18n.translate(lang, 'quotaWarnStatus', { reset }).trim();
  const notif = new Notification({ title: acct.name, body, silent: false });
  notif.on('click', () => {
    if (win && !win.isDestroyed()) {
      if (win.isMinimized()) win.restore();
      win.show();
      win.focus();
    }
    switchTo(id);
  });
  notif.show();
  entry.warnedResetKey = quotaWarn.resetKeyOf(model);
  saveTokenCache();
}

// Jalur cadangan render (9 Des 2026): muse.ai redeploy Turbopack,
// hash Server Action lama 409 "Server Action unavailable" dan chunk
// action-nya lazy — tidak ada di HTML awal /subscriptions, jadi
// rediscover tidak menemukan hash baru. Halaman dirender beneran di
// view tersembunyi sesi akun itu: teks panel Usage dibaca
// (parseDomUsage) dan header Next-Action POST yang lewat ditangkap
// supaya hash baru tersimpan untuk refresh cepat berikutnya.
const tokenHeaderWatch = new Set();
function watchTokenHeaders(ses) {
  const key = ses.storagePath || String(ses.id || '');
  if (tokenHeaderWatch.has(key)) return;
  tokenHeaderWatch.add(key);
  try {
    ses.webRequest.onBeforeSendHeaders({ urls: ['https://muse.ai/*'] }, (details, cb) => {
      try {
        if (details.method === 'POST') {
          const h = details.requestHeaders || {};
          const na = h['Next-Action'] || h['next-action'];
          if (na && /^[0-9a-f]{40}$/i.test(na) && na !== tokenCache.actionHash) {
            tokenLog('captured Next-Action ' + na);
            tokenCache.actionHash = na;
            saveTokenCache();
          }
        }
      } catch (_) {}
      cb({ requestHeaders: details.requestHeaders });
    });
  } catch (_) {}
}
async function renderedTokenModel(id) {
  const ses = session.fromPartition('persist:muse-' + id);
  watchTokenHeaders(ses);
  const view = new WebContentsView({ webPreferences: { session: ses, contextIsolation: true, sandbox: true, backgroundThrottling: false } });
  try {
    if (win && !win.isDestroyed()) { win.contentView.addChildView(view); view.setBounds({ x: 0, y: 0, width: 1, height: 1 }); }
    await view.webContents.loadURL('https://muse.ai/subscriptions');
    const deadline = Date.now() + 20000;
    let text = '';
    while (Date.now() < deadline) {
      text = await view.webContents.executeJavaScript('document.body ? document.body.innerText : ""').catch(() => '');
      if (text && text.includes('% used')) break;
      await new Promise(r => setTimeout(r, 1000));
    }
    tokenLog('rendered ' + id + ' len=' + (text || '').length + ' hasPct=' + !!(text && text.includes('% used')));
    const domModel = domUsageLib.parseDomUsage(text || '');
    if (domModel) {
      domModel.fetchedAt = Date.now();
      domModel.source = 'dom';
      try { fs.writeFileSync(tokenDiagnosticsPath(id), (text || '').slice(0, 24000)); } catch (_) {}
      return domModel;
    }
    // Hash mungkin baru tertangkap dari jaringan halaman ini.
    const model = await tryTokenPost(ses, tokenCache.actionHash);
    if (model) return model;
  } catch (e) {
    tokenLog('rendered ERR ' + id + ' ' + (e && e.message));
  } finally {
    try { if (win && !win.isDestroyed()) win.contentView.removeChildView(view); } catch (_) {}
    try { view.webContents.close(); } catch (_) {}
  }
  return null;
}

async function refreshAccountToken(id) {
  if (tokenInflight.has(id)) return;
  tokenInflight.add(id);
  try {
    const ses = session.fromPartition('persist:muse-' + id);
    let model = await tryTokenPost(ses, tokenCache.actionHash);
    if (!model) model = await rediscoverTokenModel(ses, id);
    if (!model) model = await renderedTokenModel(id);
    if (model) {
      const prev = tokenCache.accounts[id];
      // Sumber angka tinggal di ENTRI cache, bukan di dalam model —
      // model yang tersimpan tetap berbentuk toDisplayModel. 'dom'
      // hanya bila model ini memang datang dari parse DOM (Task 9);
      // model Server Action tidak pernah membawa source.
      const source = model.source === 'dom' ? 'dom' : undefined;
      if (model.source) delete model.source;
      tokenCache.accounts[id] = {
        fetchedAt: model.fetchedAt,
        stale: false,
        model,
        source,
        warnedResetKey: prev && typeof prev.warnedResetKey === 'string' ? prev.warnedResetKey : null,
      };
    } else if (tokenCache.accounts[id]) {
      // Keep showing the last known numbers, honestly marked stale.
      tokenCache.accounts[id].stale = true;
    }
    saveTokenCache();
    sendState();
    if (model) maybeWarnQuota(id, model);
  } catch (_) {
    // Background refresh: never throw, never crash, never block the UI.
  } finally {
    tokenInflight.delete(id);
  }
}
// Sequential on purpose (one account session at a time), deduped while
// a run is in flight. Accounts fetched < 5 minutes ago are skipped
// unless forced.
function refreshAllTokens({ force } = {}) {
  if (refreshAllPromise) return refreshAllPromise;
  refreshAllPromise = (async () => {
    try {
      for (const acct of accounts) {
        const entry = tokenCache.accounts[acct.id];
        if (!force && entry && Number.isFinite(entry.fetchedAt) && Date.now() - entry.fetchedAt < 5 * 60 * 1000) continue;
        await refreshAccountToken(acct.id);
      }
    } catch (_) { /* background only */ }
  })();
  refreshAllPromise.then(() => { refreshAllPromise = null; }, () => { refreshAllPromise = null; });
  return refreshAllPromise;
}

function needsLogin(url) {
  return typeof url === 'string' && /login|signin|sign-in|\/auth/i.test(url);
}
function statsTotals() {
  return replyStats.totals(stats, accounts);
}

const WALLPAPERS = ['bawaan', 'gradasi-1', 'gradasi-2', 'gradasi-3', 'gradasi-4', 'kustom'];
const WALLPAPER_EXTS = ['.png', '.jpg', '.jpeg', '.webp', '.gif', '.bmp'];
function wallpaperIsValid(v) {
  return WALLPAPERS.includes(v) ? v : 'bawaan';
}
function wallpaperFilePath() {
  if (!wallpaperFile) return null;
  // Nama berkas hanya dari pilihan yang pernah disimpan di sini — tidak
  // pernah dari input luar — jadi tidak ada path traversal.
  const name = String(wallpaperFile).replace(/[^A-Za-z0-9._-]/g, '');
  if (!name || !WALLPAPER_EXTS.includes(path.extname(name).toLowerCase())) return null;
  const p = path.join(app.getPath('userData'), name);
  try { return fs.existsSync(p) ? p : null; } catch (_) { return null; }
}
function wallpaperUrlFor() {
  if (wallpaper !== 'kustom') return null;
  const p = wallpaperFilePath();
  return p ? pathToFileURL(p).href : null;
}
function setWallpaper(next) {
  wallpaper = wallpaperIsValid(next);
  savePrefs();
  sendState();
  return wallpaper;
}
function setTampilanDaftar(next) {
  tampilanDaftar = next === 'list' ? 'list' : 'grid';
  savePrefs();
  sendState();
  return tampilanDaftar;
}
async function pickWallpaper() {
  const res = await dialog.showOpenDialog(win, {
    title: i18n.translate(lang, 'dlgPickWallpaper'),
    properties: ['openFile'],
    filters: [{ name: i18n.translate(lang, 'dlgImages'), extensions: ['png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp'] }],
  });
  if (res.canceled || !res.filePaths || !res.filePaths[0]) return { ok: false, reason: 'cancelled' };
  const srcPath = res.filePaths[0];
  const ext = path.extname(srcPath).toLowerCase();
  if (!WALLPAPER_EXTS.includes(ext)) return { ok: false, reason: 'bad-type' };
  const destName = 'wallpaper-kustom' + ext;
  try {
    // Gambar disalin ke userData (bukan path asli user) — persis pola
    // avatar: berkas asli boleh dipindah/dihapus tanpa merusak tampilan.
    const old = wallpaperFilePath();
    if (old && path.basename(old) !== destName) {
      try { fs.unlinkSync(old); } catch (_) {}
    }
    fs.copyFileSync(srcPath, path.join(app.getPath('userData'), destName));
  } catch (_) { return { ok: false, reason: 'error' }; }
  wallpaperFile = destName;
  wallpaper = 'kustom';
  savePrefs();
  sendState();
  return { ok: true };
}
function clearWallpaper() {
  const p = wallpaperFilePath();
  if (p) {
    try { fs.unlinkSync(p); } catch (_) {}
  }
  wallpaperFile = null;
  wallpaper = 'bawaan';
  savePrefs();
  sendState();
  return { ok: true };
}
function prefsPath() {
  return path.join(app.getPath('userData'), 'ui-prefs.json');
}
function loadPrefs() {
  try {
    const parsed = JSON.parse(fs.readFileSync(prefsPath(), 'utf8'));
    if (parsed && typeof parsed === 'object') {
      darkMode = parsed.darkMode === true;
      lang = i18n.normalizeLang(parsed.lang);
      wallpaper = wallpaperIsValid(parsed.wallpaper);
      tampilanDaftar = parsed.tampilanDaftar === 'list' ? 'list' : 'grid';
      wallpaperFile = typeof parsed.wallpaperFile === 'string' && parsed.wallpaperFile.trim()
        ? parsed.wallpaperFile.trim() : null;
      hubDataCustomPath = typeof parsed.hubDataPath === 'string' && parsed.hubDataPath.trim()
        ? parsed.hubDataPath : null;
    }
  } catch (_) { /* no prefs yet: light theme + Bahasa Indonesia are the defaults */ }
  loadMetaOverrides();
  // Applied at startup, before the window and any view exist, so the first
  // page a view loads already sees the right color scheme.
  applyThemeSource();
}
function savePrefs() {
  try {
    fs.writeFileSync(prefsPath(), JSON.stringify({ darkMode, lang, hubDataPath: hubDataCustomPath, wallpaper, tampilanDaftar, wallpaperFile }, null, 2));
  } catch (_) {}
}
// v1.7: division label / accent overrides live in their own file in
// userData (account-meta.json) so the Settings editor can rewrite
// them without touching the rest of the preferences. The built-in
// map in lib/account-meta.js stays the default for every account.
function metaOverridesPath() {
  return path.join(app.getPath('userData'), 'account-meta.json');
}
function loadMetaOverrides() {
  try {
    metaOverrides = accountMeta.parseMetaOverrides(fs.readFileSync(metaOverridesPath(), 'utf8'));
  } catch (_) { metaOverrides = {}; }
}
function saveMetaOverrides() {
  try { fs.writeFileSync(metaOverridesPath(), JSON.stringify(metaOverrides, null, 2)); } catch (_) {}
}
// Log unduhan (Task 13, ATM Musenatix): hasil akhir unduhan tiap akun,
// tersimpan di download-log.json di userData (cap 200, terlama dibuang).
// Entri hanya dibuat saat event 'done' DownloadItem — state 'mengunduh'
// tidak disimpan. Dipasang sekali per sesi di createView.
let downloadLog = [];
const downloadWatchSessions = new Set();
function downloadLogPath() {
  return path.join(app.getPath('userData'), 'download-log.json');
}
function loadDownloadLog() {
  try {
    downloadLog = downloadLogLib.parseLogUnduhan(fs.readFileSync(downloadLogPath(), 'utf8'));
  } catch (_) { downloadLog = []; }
}
function saveDownloadLog() {
  try { fs.writeFileSync(downloadLogPath(), JSON.stringify(downloadLog, null, 2)); } catch (_) {}
}
// The dark-mode toggle drives nativeTheme.themeSource, which is what
// Chromium reports to web content for `prefers-color-scheme`. Accounts on
// muse.ai whose appearance follows the system therefore flip together with
// the shell — the frame and the page can no longer disagree. Existing
// webContents pick the change up live via the nativeTheme 'updated' event
// (verified by the scheme harness); no page CSS is ever injected.
function applyThemeSource() {
  try { nativeTheme.themeSource = themeSource.themeSourceFor(darkMode); } catch (_) {}
}
function setDarkMode(on) {
  darkMode = on === true;
  savePrefs();
  applyThemeSource();
  if (win && !win.isDestroyed()) win.setBackgroundColor(themeSource.windowBackgroundFor(darkMode));
  sendState();
}
function setLang(next) {
  lang = i18n.normalizeLang(next);
  savePrefs();
  sendState(); // the shell re-renders every string from the shared dictionary
  return lang;
}

function storePath() {
  return path.join(app.getPath('userData'), 'accounts.json');
}
function avatarsDir() {
  const dir = path.join(app.getPath('userData'), 'avatars');
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}
function colorOf(acct) {
  return PALETTE.find(p => p.key === acct.color) || PALETTE[0];
}
function loadAccounts() {
  try {
    const parsed = JSON.parse(fs.readFileSync(storePath(), 'utf8'));
    if (Array.isArray(parsed) && parsed.length) {
      accounts = parsed.map((a, i) => ({
        id: String(a.id),
        name: String(a.name || 'Muse Akun ' + (i + 1)),
        color: PALETTE.some(p => p.key === a.color) ? a.color : PALETTE[i % PALETTE.length].key,
        avatar: a.avatar || null,
        // Avatar hasil scrape (Task 17): URL di muse.ai, bukan berkas.
        // Hanya http(s) yang dimuat; URL lain dari berkas lama dibuang.
        avatarRemote: typeof a.avatarRemote === 'string' && /^https?:\/\//i.test(a.avatarRemote) ? a.avatarRemote : null,
        lastOpenedAt: Number.isFinite(a.lastOpenedAt) ? a.lastOpenedAt : null,
        lastActivityAt: Number.isFinite(a.lastActivityAt) ? a.lastActivityAt : null,
        muted: a.muted === true,
        pantauBalasan: a.pantauBalasan !== false,
      }));
      // Restore the activity order persisted in the timestamps
      // (Owner decision 3 Dec 19:04 — see lib/activity-order.js).
      accounts = activityOrder.sortAccounts(accounts);
      return;
    }
  } catch (_) { /* fall through to default */ }
  accounts = [{ id: 'akun-' + Date.now(), name: 'Muse Akun 1', color: 'blue', avatar: null, avatarRemote: null, lastOpenedAt: null, lastActivityAt: null, muted: false, pantauBalasan: true }];
}
function saveAccounts() {
  try { fs.writeFileSync(storePath(), JSON.stringify(accounts, null, 2)); } catch (_) {}
}
// Member strip state for the room header (v1.6.3): one live status
// per account, from state the app already tracks — the answering set
// (Stop-signal driven), the latest room delivery result per account,
// and the sign-in heuristic. The priority rules live in
// lib/account-meta.js memberStatus.
function roomMembersState() {
  const lastFail = new Map();
  for (let i = roomHistory.entries.length - 1; i >= 0; i--) {
    const e = roomHistory.entries[i];
    if (!e || e.kind !== 'out' || !Array.isArray(e.targets)) continue;
    for (const tg of e.targets) {
      if (!lastFail.has(tg.id)) lastFail.set(tg.id, tg.status === 'failed');
    }
    if (lastFail.size >= accounts.length) break;
  }
  return accounts.map(a => ({
    id: a.id,
    name: a.name,
    status: accountMeta.memberStatus({
      answering: roomAnswering.has(a.id),
      failed: lastFail.get(a.id) === true,
      loggedIn: !needsLogin(lastUrls.get(a.id)),
    }),
  }));
}
function publicState() {
  const t = statsTotals();
  return {
    accounts: accounts.map(a => {
      const entry = stats.accounts[a.id] || { unread: 0, repliesToday: 0, lastReplyAt: 0 };
      const col = colorOf(a);
      // Default face: the pixel wordmark (v1.5.2), pre-rendered here like
      // the taskbar badge SVG. Accounts with a custom photo keep it —
      // avatarUrl wins in the shell and no SVG is computed for them.
      // Foto lokal (pilih gambar) menang atas URL hasil scrape; keduanya
      // menggantikan pixel-avatar (Task 17).
      const initials = pixelAvatar.initialsOf(a.name);
      const meta = accountMeta.metaFor(a, metaOverrides);
      const avatarUrl = a.avatar
        ? pathToFileURL(path.join(avatarsDir(), a.avatar)).href
        : (a.avatarRemote || null);
      return {
        id: a.id,
        name: a.name,
        role: meta.role,
        accent: meta.accent,
        metaCustom: Boolean(metaOverrides[String(a.name || '').trim().toLowerCase()]),
        color: col,
        avatarUrl,
        avatarSvg: avatarUrl ? null : pixelAvatar.avatarSvg({ initials, c1: col.c1, c2: col.c2 }),
        avatarSvgSm: avatarUrl ? null : pixelAvatar.avatarSvg({ initials, c1: col.c1, c2: col.c2, small: true }),
        lastOpenedAt: a.lastOpenedAt || null,
        lastActivityAt: a.lastActivityAt || null,
        muted: a.muted === true,
        pantauBalasan: a.pantauBalasan !== false,
        unread: entry.unread,
        repliesToday: entry.repliesToday,
        lastReplyAt: entry.lastReplyAt || null,
        needsLogin: needsLogin(lastUrls.get(a.id)),
        url: lastUrls.get(a.id) || null,
        tokenUsage: tokenCache.accounts[a.id]
          ? { ...tokenCache.accounts[a.id].model, stale: tokenCache.accounts[a.id].stale, source: tokenCache.accounts[a.id].source }
          : null,
      };
    }),
    activeId,
    lastSessionId,
    darkMode,
    lang,
    wallpaper,
    tampilanDaftar,
    wallpaperUrl: wallpaperUrlFor(),
    wallpaperCustom: Boolean(wallpaperFilePath()),
    stats: {
      accountCount: accounts.length,
      needsLoginCount: accounts.filter(a => needsLogin(lastUrls.get(a.id))).length,
      repliesToday: t.repliesToday,
      unreadTotal: t.unreadAll,
      // 7 batang balasan per hari, berakhir hari ini (label hari dari
      // kamus i18n sesuai bahasa tampilan). Dihitung di sini supaya
      // shell tinggal menggambar — tanpa logika tanggal di renderer.
      activity7: activityHistory.tujuhBatang(stats.harian || {}, todayStr(), labelHari),
    },
    badgeSvg: badge.badgeSvg(t.unreadTotal),
    hubSource: { path: hubDataPath(), isDefault: !hubDataCustomPath },
    releaseRepo: updater.RELEASE_REPO,
    update: updateInfo,
    updateEnabled: Boolean(updater.RELEASE_REPO),
    version: APP_VERSION,
    room: {
      messages: roomHistory.entries.slice(-200),
      unread: roomUnread,
      answering: [...roomAnswering]
        .map(id => (accounts.find(a => a.id === id) || {}).name)
        .filter(Boolean),
      answeringIds: [...roomAnswering],
      members: roomMembersState(),
      sending: roomProgress,
    },
    broadcast: {
      sending: broadcastProgress,
      last: broadcastLastRun,
      history: broadcastHistory.slice(-5),
    },
    wakeAll: {
      lastAt: wakeLastAt,
      ...wakeAllLib.bolehBangunkan(wakeLastAt, Date.now()),
      last: wakeLastRun,
    },
    downloads: downloadLog.slice(-200),
  };
}
function refreshBadge() {
  // The taskbar overlay image is drawn by the shell (it owns a canvas);
  // here the main process only mirrors the count to platforms that take a
  // numeric badge directly.
  try { app.setBadgeCount(statsTotals().unreadTotal); } catch (_) { /* unsupported platform */ }
}
function sendState() {
  if (win && !win.isDestroyed()) win.webContents.send('state', publicState());
  refreshBadge();
}
// Parked placement for a non-active account view (v1.6.2): the view
// stays VISIBLE at its full content size, shifted down so only its
// top row (1px) lands on the window's last row. Chromium keeps such
// a view fully alive — document.visibilityState reads 'visible' and
// requestAnimationFrame runs (VM probe on Electron 33.2: ~142 frames
// in 2.5s parked, versus 0 for a setVisible(false) view or one moved
// fully outside the window, both of which read 'hidden') — so the
// muse.ai chat UI materializes and keeps updating in the background
// while the user never sees the account page. Room sends rely on
// this: since v1.6.2 they never present the account's view at all.
function parkedBoundsFor(width, height, w, h) {
  return { x: SIDE_W, y: Math.max(VIEW_TOP, height - 1), width: w, height: h };
}
function layout() {
  if (!win || win.isDestroyed()) return;
  const { width, height } = win.getContentBounds();
  const w = Math.max(0, width - SIDE_W - INFO_W);
  const h = Math.max(0, height - VIEW_TOP);
  for (const [id, view] of views) {
    if (id === activeId) {
      view.setBounds({ x: SIDE_W, y: VIEW_TOP, width: w, height: h });
    } else {
      view.setBounds(parkedBoundsFor(width, height, w, h));
    }
    view.setVisible(true);
  }
}
// Reply detection is sampled from the main process, not from inside the
// page. The v1.5.0 design ran a timer + MutationObserver in the page;
// Chromium throttles both while a WebContentsView is hidden, which made
// finish events arrive late (a stale transition flushed the moment the
// tab was shown again, where it was consumed as "viewing") or never (a
// reply that starts and ends between throttled samples). Field evidence,
// Owner's PC 3 Dec 19:41: the only recorded finish landed 0.56s after
// the Piu tab was opened, and the genuine finish of the reply he was
// waiting for was never recorded. An executeJavaScript evaluation is
// not a page timer — it runs on demand whatever the view's visibility —
// and the snapshot expression is stateless, so no navigation can kill a
// watcher that no longer lives in the page. Two v1.5.3 additions make
// the sampled DOM itself trustworthy in a hidden view: the snapshot
// reads the real muse.ai signals (#hatch-chat-scroll + the exact "Stop"
// label — the old <main>/assistant-role heuristics read an empty page),
// and createView disables background throttling so a hidden view's DOM
// keeps advancing instead of freezing mid-reply.
// Saklar pengawas balasan per akun (ATM Musenatix Task 11): akun yang
// pantauBalasan-nya false tidak dipantau — poller tetap mengambil
// snapshot-nya (tangkapan room/relay butuh itu), tapi cabang pengawas
// (replyGuard + handleReplyFinished: statistik, urutan aktivitas,
// notifikasi) dilewati. Default true: akun lama tanpa flag tetap dipantau.
function pantauAktif(acct) {
  return !acct || acct.pantauBalasan !== false;
}
// Snapshot yang sedang dieksekusi (id -> timestamp mulai). pruneWarmViews
// tidak menghancurkan view yang snapshot-nya sedang berjalan di putaran
// poll yang sama; entri yang lebih tua dari batas dianggap basi (janji
// snapshot yang tidak pernah selesai) dan dibuang di prune.
const snapshotInFlight = new Map();
const SNAPSHOT_INFLIGHT_MAX_MS = 10000;
const REPLY_POLL_MS = 1500;
function pollReplies() {
  // Room sends that never see a finish (page closed, reply interrupted)
  // expire so a much later unrelated finish is never misread as theirs.
  for (const [pid, p] of roomPending) {
    if (Date.now() - p.ts > ROOM_PENDING_MAX_MS) {
      roomPending.delete(pid);
      if (roomAnswering.delete(pid)) sendState();
    }
  }
  for (const [id, view] of views) {
    const wc = view.webContents;
    if (!wc || wc.isDestroyed()) continue;
    const url = wc.getURL();
    if (!url || !url.startsWith(HOME_ORIGIN)) continue;
    snapshotInFlight.set(id, Date.now());
    wc.executeJavaScript(SNAPSHOT_SCRIPT).then((snap) => {
      if (!snap || typeof snap !== 'object') return;
      // Room "sedang menjawab" indicator: the composer's exact Stop
      // button is the same generation signal the detector keys on;
      // while a room send is pending for this account, its presence
      // means that account is producing the room's reply right now.
      // Cleared on capture or pending expiry — not on Stop flicker —
      // so the indicator never blinks during tool-call pauses.
      if (roomPending.has(id) && snap.stopPresent === true && !roomAnswering.has(id)) {
        roomAnswering.add(id);
        sendState();
      }
      const hit = replyMonitor.observe(id, snap);
      if (!hit) return;
      // Room Chat capture: a finish on an account with a pending room
      // send IS a room reply — the pending entry only exists because
      // this app sent that message, so this runs independent of the
      // anti-forgery guard below (which gates stats and toasts).
      if (roomPending.has(id)) captureRoomReply(id, truncateSnippet(hit.snippet));
      // Saklar pengawas (Task 11): akun yang pantauBalasan-nya mati
      // tidak masuk cabang pengawas (statistik, urutan aktivitas,
      // notifikasi). Snapshot + tangkapan room di atas tetap jalan —
      // relay bukan urusan saklar ini.
      if (!pantauAktif(accounts.find(a => a.id === id))) return;
      if (!replyGuard.accept(id, wc.getURL(), HOME_ORIGIN, Date.now())) return;
      handleReplyFinished(id, truncateSnippet(hit.snippet));
    }).catch(() => { /* page mid-navigation: skip this round */ })
      .finally(() => { snapshotInFlight.delete(id); });
  }
}
// Activity ordering (Owner decision 3 Dec 19:04): a finished reply bumps
// its account to the top of the sidebar list. The timestamp is stamped and
// saved immediately (it must survive a mid-interaction quit), but the
// visible re-sort is deferred while the Owner is interacting with the
// list (rename in the shell, context menu open) and flushed afterwards.
function noteActivity(id) {
  const acct = accounts.find(a => a.id === id);
  if (!acct) return;
  acct.lastActivityAt = Date.now();
  saveAccounts();
  pendingBump = true;
  flushBump();
}
function flushBump() {
  if (!pendingBump) return;
  // Watchdog (I-B): a native context menu never legitimately stays open
  // for 30s — if its close event was lost, release the hold instead of
  // silently killing the activity ordering until restart.
  if (holdMenu && Date.now() - menuHoldSince > 30000) holdMenu = false;
  if (holdRename || holdMenu) return;
  pendingBump = false;
  const sorted = activityOrder.sortAccounts(accounts);
  const changed = sorted.some((a, i) => a !== accounts[i]);
  accounts = sorted;
  if (changed) saveAccounts();
  sendState();
}
function setUiBusy(on) {
  // Boolean hold, not a counter: repeated sets are idempotent, and this
  // source can only ever release its OWN hold.
  holdRename = on === true;
  flushBump();
}

function handleReplyFinished(id, snippet) {
  const acct = accounts.find(a => a.id === id);
  if (!acct) return;
  replyStats.rolloverIfNeeded(stats, todayStr());
  const viewing = activeId === id;
  replyStats.recordReply(stats, id, viewing, Date.now());
  saveStats();
  noteActivity(id);
  if (!viewing && !acct.muted && Notification.isSupported()) {
    const notif = new Notification({
      title: acct.name,
      body: snippet || i18n.translate(lang, 'replyDoneDefault'),
      silent: false,
    });
    notif.on('click', () => {
      if (win && !win.isDestroyed()) {
        if (win.isMinimized()) win.restore();
        win.show();
        win.focus();
      }
      switchTo(id);
    });
    notif.show();
  }
  sendState();
}

// ---------- Room Chat (v1.6.0) ----------
// One shared room across all accounts. The Owner posts once in the
// room; the message is sent through each target account's own muse.ai
// session (that account's view + its own composer — see
// lib/room-send.js), sequentially, one account at a time like the token
// refresh. Each account's reply is captured by the same reply poller
// that powers the notifications: when the detector reports a finish on
// an account with a pending room send, the reply text is diffed out of
// the feed (lib/room-chat.js replyDelta) and appended to the room
// timeline with the account's name. Finishes with no pending room send
// are never pulled into the room. History persists in
// room-history.json in userData and is reloaded at startup.
let roomHistory = roomChat.emptyHistory();
// account id -> { outId, baseline, text, ts, round, chainId } — the
// round/chainId pair is the relay state (v1.6.1): an Owner send is
// round 0 with no chain; a relay send carries its round and chain so
// the reply it prompts can continue (or close) the same chain.
const roomPending = new Map();
// Room extras (v1.6.1): unread badge counter for the room nav (reset
// when the room is opened), the set of accounts currently generating
// a room reply (the "sedang menjawab" indicator, driven by the same
// Stop signal the reply detector samples), the live fan-out progress
// ({ done, total } while a broadcast/relay is being sent, else null),
// and the cooperative cancel flag for the in-flight fan-out.
let roomUnread = 0;
const roomAnswering = new Set();
let roomProgress = null;
let roomCancelRequested = false;
// Broadcast (ATM Musenatix Task 2): riwayat ringkas (maks 50 run
// terakhir, broadcast-history.json), progres live, bendera batal
// kooperatif, penjaga satu-run-dalam-satu-waktu, dan run terakhir
// (buat daftar hasil di dialog). Polanya sama dengan roomProgress /
// roomCancelRequested di atas — hanya saja Broadcast TIDAK memakai
// roomThreads dan tidak menunggu balasan.
let broadcastHistory = [];
let broadcastProgress = null;
let broadcastCancelRequested = false;
let broadcastInFlight = false;
let broadcastLastRun = null;
let broadcastSeq = 0;
// Bangunkan Semua (ATM Musenatix Task 5): kapan terakhir minimal satu
// notifikasi terkirim (ms epoch, wake-all.json di userData) + hasil
// bangun terakhir (buat keterangan di tombol Beranda). lastAt HANYA
// ditulis bila minimal satu notifikasi terkirim — percobaan yang tidak
// mengirim apa-apa tidak memulai cooldown.
let wakeLastAt = null;
let wakeLastRun = null;
const ROOM_PENDING_MAX_MS = 10 * 60 * 1000;
let roomSeq = 0;
function roomEntryId(prefix) {
  roomSeq += 1;
  return prefix + '-' + Date.now().toString(36) + '-' + roomSeq;
}
function roomHistoryPath() {
  return path.join(app.getPath('userData'), 'room-history.json');
}
function loadRoomHistory() {
  try {
    roomHistory = roomChat.parseHistory(fs.readFileSync(roomHistoryPath(), 'utf8'));
  } catch (_) {
    roomHistory = roomChat.emptyHistory();
  }
}
function saveRoomHistory() {
  try { fs.writeFileSync(roomHistoryPath(), JSON.stringify(roomHistory, null, 2)); } catch (_) {}
}
// ---------- Riwayat Broadcast (Task 2) ----------
// broadcast-history.json menyimpan entri ringkas (bentuk Task 1:
// broadcastHistoryEntry) dari 50 run terakhir saja.
function broadcastHistoryPath() {
  return path.join(app.getPath('userData'), 'broadcast-history.json');
}
function loadBroadcastHistory() {
  try {
    const parsed = JSON.parse(fs.readFileSync(broadcastHistoryPath(), 'utf8'));
    broadcastHistory = Array.isArray(parsed)
      ? parsed.filter(e => e && typeof e === 'object').slice(-50)
      : [];
  } catch (_) {
    broadcastHistory = [];
  }
}
function saveBroadcastHistory() {
  try { fs.writeFileSync(broadcastHistoryPath(), JSON.stringify(broadcastHistory, null, 2)); } catch (_) {}
}
// ---------- Bangunkan Semua (ATM Musenatix Task 5) ----------
// wake-all.json menyimpan { lastAt } saja — kapan terakhir minimal
// satu notifikasi terkirim. Berkas korup / belum ada = belum pernah.
function wakeAllPath() {
  return path.join(app.getPath('userData'), 'wake-all.json');
}
function loadWakeAll() {
  try {
    const parsed = JSON.parse(fs.readFileSync(wakeAllPath(), 'utf8'));
    wakeLastAt = parsed && Number.isFinite(Number(parsed.lastAt)) ? Number(parsed.lastAt) : null;
  } catch (_) {
    wakeLastAt = null;
  }
}
function saveWakeAll() {
  try { fs.writeFileSync(wakeAllPath(), JSON.stringify({ lastAt: wakeLastAt }, null, 2)); } catch (_) {}
}
// Satu notifikasi sistem per akun yang sedang login, kliknya membuka
// tepat akun itu (pola handleReplyFinished: pulihkan/fokuskan jendela
// lalu switchTo). Akun yang dimute dilewati dan dicatat dengan alasan
// 'muted' (konsisten dengan Broadcast dan handleReplyFinished);
// akun yang URL-nya halaman login, dan akun yang belum pernah dibuka
// (belum ada URL tercatat), dilewati dan dicatat di hasil — tidak
// pernah dilaporkan terkirim. Tanpa suara kustom (bunyi sistem).
// Cooldown 5 menit ditegakkan di sini: selama belum boleh, tidak ada
// notifikasi yang dikirim dan lastAt tidak berubah.
function bangunkanSemua() {
  const now = Date.now();
  const cek = wakeAllLib.bolehBangunkan(wakeLastAt, now);
  if (!cek.boleh) {
    const res = { terkirim: [], dilewati: accounts.map(a => a.id), alasan: 'cooldown', sisaMs: cek.sisaMs };
    wakeLastRun = { ...res, ts: now };
    sendState();
    return res;
  }
  const terkirim = [];
  const dilewati = [];
  const alasanPerAkun = {};
  for (const acct of accounts) {
    const url = lastUrls.get(acct.id);
    const alasanLewat = wakeAllLib.alasanLewatiBangunkan(acct, url, needsLogin);
    if (alasanLewat) { dilewati.push(acct.id); alasanPerAkun[acct.id] = alasanLewat; continue; }
    if (!Notification.isSupported()) { dilewati.push(acct.id); alasanPerAkun[acct.id] = 'tanpa-notifikasi'; continue; }
    const notif = new Notification({
      title: acct.name,
      body: i18n.translate(lang, 'bangunkanBody'),
      silent: false,
    });
    notif.on('click', () => {
      if (win && !win.isDestroyed()) {
        if (win.isMinimized()) win.restore();
        win.show();
        win.focus();
      }
      switchTo(acct.id);
    });
    notif.show();
    terkirim.push(acct.id);
  }
  let alasan = null;
  if (terkirim.length === 0) {
    alasan = 'tidak-ada-akun-login';
  } else {
    wakeLastAt = now;
    saveWakeAll();
  }
  const res = { terkirim, dilewati, alasan, sisaMs: 0 };
  wakeLastRun = { ...res, dilewati: dilewati.map(id => ({ id, reason: alasanPerAkun[id] || null })), ts: now };
  sendState();
  return res;
}
// ---------- Dedicated room conversations (v1.6.3) ----------
// Room sends never land in whatever working chat an account happens
// to have open. Each account owns ONE dedicated conversation for
// room traffic; its URL is remembered in room-threads.json (pure
// shape in lib/room-threads.js) and the account's parked view is
// navigated to it before a send. With no marker yet, the send starts
// from the home page, whose composer opens a brand-new conversation
// — that conversation then becomes the dedicated one. Clearing the
// room clears the markers too, so the next send starts fresh
// conversations everywhere.
let roomThreads = roomThreadsLib.emptyThreads();
function roomThreadsPath() {
  return path.join(app.getPath('userData'), 'room-threads.json');
}
function loadRoomThreads() {
  try {
    roomThreads = roomThreadsLib.parseThreads(fs.readFileSync(roomThreadsPath(), 'utf8'));
  } catch (_) {
    roomThreads = roomThreadsLib.emptyThreads();
  }
}
function saveRoomThreads() {
  try { fs.writeFileSync(roomThreadsPath(), JSON.stringify(roomThreads, null, 2)); } catch (_) {}
}
// The full room reset behind the Clear history button (v1.6.3):
// timeline, unread counter, and the dedicated-thread markers all go
// together — a cleared room starts completely fresh, including one
// new dedicated conversation per account on the next send.
function clearRoomData() {
  roomHistory = roomChat.emptyHistory();
  roomUnread = 0;
  roomThreads = roomThreadsLib.emptyThreads();
  saveRoomHistory();
  saveRoomThreads();
  sendState();
}
// ---------- Hub data panels (v1.6.4) ----------
// Stok Konten + Daftar Skill render hub-data.json from userData: a
// compact export of the office Bank Konten board and the installed
// skill catalogue, produced on the office VM and pushed to this PC
// by the hub sync job. The VM accepts no inbound connections, so the
// Hub never fetches anything itself — it reads the newest pushed
// copy, and the panel's refresh button simply re-reads the file.
// Decisions from the Menunggu ACC cards go the other way: appended
// to hub-decisions-out.jsonl here, picked up by the same sync job,
// applied to Bank Konten on the VM, and acknowledged back through
// hub-decisions-ack.json. The pure shapes live in lib/hub-data.js.
function hubDataDefaultPath() {
  return path.join(app.getPath('userData'), 'hub-data.json');
}
function hubDataPath() {
  // v1.7: the Settings data-source choice (a pref) wins over the
  // default location the office sync delivers to.
  return hubDataLib.resolveDataPath(hubDataCustomPath, hubDataDefaultPath());
}
function hubOutboxPath() {
  return path.join(app.getPath('userData'), 'hub-decisions-out.jsonl');
}
function hubAckPath() {
  return path.join(app.getPath('userData'), 'hub-decisions-ack.json');
}
function readHubAckIds() {
  try {
    const ack = JSON.parse(fs.readFileSync(hubAckPath(), 'utf8'));
    if (ack && Array.isArray(ack.applied)) return ack.applied.filter(x => typeof x === 'string');
  } catch (_) { /* no ack file yet: nothing applied */ }
  return [];
}
function readHubState() {
  let data = null;
  try { data = hubDataLib.parseHubData(fs.readFileSync(hubDataPath(), 'utf8')); } catch (_) { data = null; }
  let rows = [];
  try { rows = hubDataLib.parseOutbox(fs.readFileSync(hubOutboxPath(), 'utf8')); } catch (_) { rows = []; }
  const ackIds = readHubAckIds();
  return {
    data,
    pending: hubDataLib.pendingMap(rows, ackIds),
    pendingBoard: hubDataLib.pendingBoardMap(rows, ackIds),
    source: { path: hubDataPath(), isDefault: !hubDataCustomPath },
  };
}
let hubDecisionSeq = 0;
// v1.7 generic board decision writer. The board and the item are
// looked up in the CURRENT export first, and the v1.7 rule is
// enforced here in the main process, not only in the shell: a
// locked item rejects every decision, and the decision must be one
// the board configures. The row lands in the same outbox file in
// the documented generic shape; stock items also carry video_id so
// the sync consumer keeps applying them to Bank Konten unchanged.
function appendBoardDecision(boardId, itemId, decision) {
  const { data } = readHubState();
  const found = data ? hubDataLib.findBoardItem(data, boardId, itemId) : null;
  if (!found) return { ok: false, reason: 'not-found' };
  if (!hubDataLib.canDecideBoard(found.board, found.item, decision)) {
    return { ok: false, reason: found.item.locked ? 'locked' : 'blocked' };
  }
  hubDecisionSeq += 1;
  const entry = hubDataLib.buildDecisionRow({
    boardId, itemId, decision,
    videoId: found.item.video_id,
    seq: hubDecisionSeq,
    now: new Date(),
  });
  try {
    fs.appendFileSync(hubOutboxPath(), JSON.stringify(entry) + '\n');
  } catch (_) {
    return { ok: false, reason: 'error' };
  }
  const after = readHubState();
  return { ok: true, pending: after.pending, pendingBoard: after.pendingBoard };
}

// A URL worth remembering as the room thread: a real conversation
// route — never the /thread/new creation page itself.
function isRoomThreadUrl(url) {
  if (!roomThreadsLib.isThreadUrl(url, HOME_URL)) return false;
  return !/\/thread\/new\/?$/.test(url || '');
}
function recordRoomThread(accountId, url) {
  if (!isRoomThreadUrl(url)) return;
  if (roomThreadsLib.threadUrlFor(roomThreads, accountId) === url) return;
  roomThreads = roomThreadsLib.withThread(roomThreads, accountId, url, Date.now());
  saveRoomThreads();
}
// Bring the account's parked view onto its dedicated room
// conversation — a muse.ai side chat. Resolves { fresh: true } when
// no marker exists yet: the view is routed to the new-side-chat page
// and the caller sends there, recording the /thread/<id> the send
// creates. Navigation is loadURL on the parked view only; the view
// on screen is never touched, and the account's main chat is never
// the room's home.
async function ensureRoomThread(view, acct) {
  const wc = view.webContents;
  const stored = roomThreadsLib.threadUrlFor(roomThreads, acct.id);
  const current = wc.getURL() || '';
  if (stored) {
    if (current !== stored) {
      wc.loadURL(stored);
      await waitViewLoaded(view, 20000);
    }
    return { fresh: false };
  }
  if (current !== THREAD_NEW_URL) {
    wc.loadURL(THREAD_NEW_URL);
    await waitViewLoaded(view, 20000);
  }
  return { fresh: true };
}
// The home page first paints a placeholder composer; the real chat
// UI materializes on its own or after a click into the composer area
// (the same nudge the v1.6.0 room diagnostic used). Poll the probe,
// click once if the real composer has not shown up, then let the
// caller's normal probe loop judge the result — this helper never
// fails a send by itself.
async function materializeHomeComposer(view) {
  const realScript = `(function () {
    var all = document.querySelectorAll('textarea');
    for (var i = 0; i < all.length; i++) {
      var t = all[i];
      if ((t.getAttribute('aria-label') || '') !== 'Message') continue;
      var visible = !!(t.offsetParent || t.getClientRects().length);
      return { found: true, visible: visible, placeholder: t.hasAttribute('data-hatch-composer-prehydration-input') };
    }
    var ed = document.querySelector('[contenteditable="true"]');
    return { found: !!ed, visible: !!ed, placeholder: false };
  })()`;
  const probeReal = async () => {
    const p = await execInView(view, realScript);
    return !!(p && p.found && p.visible && !p.placeholder);
  };
  const t0 = Date.now();
  while (Date.now() - t0 < 8000) {
    if (await probeReal()) return;
    await sleepMs(700);
  }
  await execInView(view, `(function () {
    var all = document.querySelectorAll('textarea');
    var ta = null;
    for (var i = 0; i < all.length; i++) { if ((all[i].getAttribute('aria-label') || '') === 'Message') { ta = all[i]; break; } }
    if (!ta) return { clicked: false };
    var node = ta;
    for (var d = 0; d < 4 && node; d++) { try { node.click(); } catch (e) {} node = node.parentElement; }
    try { ta.focus(); } catch (e) {}
    return { clicked: true };
  })()`);
  const t1 = Date.now();
  while (Date.now() - t1 < 12000) {
    if (await probeReal()) return;
    await sleepMs(700);
  }
}
function roomSetTargetStatus(entryId, accountId, status, reason) {
  const entry = roomHistory.entries.find(e => e.id === entryId);
  if (!entry) return;
  roomHistory = roomChat.replaceEntry(roomHistory, roomChat.setTargetStatus(entry, accountId, status, reason));
  saveRoomHistory();
  sendState();
}
async function captureRoomReply(id, snippet) {
  const pending = roomPending.get(id);
  if (!pending) return;
  roomPending.delete(id);
  const acct = accounts.find(a => a.id === id);
  if (!acct) return;
  // Dedicated-thread bookkeeping (v1.6.3): if the send path could
  // not record the conversation URL (its route settled late), the
  // capture path does it now — the view is sitting on the room
  // thread while its reply is being read.
  const threadView = views.get(id);
  if (threadView && !threadView.webContents.isDestroyed()) {
    recordRoomThread(id, threadView.webContents.getURL() || '');
  }
  let replyText = '';
  const view = views.get(id);
  if (view && !view.webContents.isDestroyed()) {
    // Stability-verified capture (v1.6.1): the detector can declare
    // a finish one sample before the reply's last chunk lands, and a
    // long mid-reply pause (thinking, tool call) can look finished
    // while more text is still coming. So the feed is re-read until
    // two consecutive samples are identical (lib/room-chat.js
    // stableFeedText) before anything is extracted. If the feed
    // never settles inside the window, the pending send is RE-ARMED
    // and nothing is captured — the detector will fire again when
    // the reply truly finishes, and a partial reply never enters
    // the timeline.
    const samples = [];
    let stable = null;
    const deadline = Date.now() + 20000;
    while (Date.now() < deadline) {
      const cur = await execInView(view, roomSend.buildFeedTextScript());
      if (typeof cur === 'string') {
        samples.push(cur);
        stable = roomChat.stableFeedText(samples);
        if (stable !== null) break;
      }
      await sleepMs(1500);
    }
    if (stable === null && samples.length) {
      roomPending.set(id, { ...pending, ts: Date.now() });
      return;
    }
    if (typeof stable === 'string') replyText = roomChat.replyDelta(pending.baseline, stable, pending.text);
  }
  if (!replyText) replyText = snippet || '';
  replyText = roomChat.capReplyText(replyText, 8000);
  roomAnswering.delete(id);
  roomUnread = roomChat.nextRoomUnread(roomUnread, activeId === 'room');
  const replyId = roomEntryId('in');
  roomHistory = roomChat.appendEntry(roomHistory, roomChat.replyEntry({
    id: replyId,
    ts: Date.now(),
    accountId: id,
    accountName: acct.name,
    text: replyText,
    inReplyTo: pending.outId,
  }));
  saveRoomHistory();
  sendState();
  // Relay (v1.6.1, stage 2): a captured reply that @-mentions another
  // account is forwarded to that account as a new room send from this
  // one. Pure planning lives in lib/room-chat.js planRelay; this is
  // only the wiring. A capped chain is marked closed on this reply
  // entry and nothing further is sent from it.
  const plan = roomChat.planRelay({
    replyText,
    accounts,
    senderId: id,
    round: pending.round,
    chainId: pending.chainId,
    replyId,
  });
  if (plan.action === 'relay') {
    roomRelayFanout({
      fromId: id, fromName: acct.name, text: replyText, plan, inReplyTo: replyId,
    }).catch(() => {});
  } else if (plan.action === 'capped') {
    const entry = roomHistory.entries.find(e => e.id === replyId);
    if (entry) {
      roomHistory = roomChat.replaceEntry(roomHistory, roomChat.markChainClosed(entry));
      saveRoomHistory();
      sendState();
    }
  }
}
function sleepMs(ms) { return new Promise(r => setTimeout(r, ms)); }
async function execInView(view, script) {
  // executeJavaScript can stall indefinitely on a page that is
  // navigating or whose renderer is wedged; every room-path call goes
  // through this timeout so a single stuck page can never freeze the
  // whole fan-out.
  try {
    return await Promise.race([
      view.webContents.executeJavaScript(script),
      new Promise(r => setTimeout(() => r(null), 20000)),
    ]);
  } catch (_) { return null; }
}
async function waitViewLoaded(view, timeoutMs) {
  const wc = view.webContents;
  const t0 = Date.now();
  while (wc.isLoading() && Date.now() - t0 < timeoutMs) await sleepMs(300);
}
// Send the room message into one account's session. Resolves to
// { status: 'sent' } once the page accepted the message (a reply is
// then expected and tracked in roomPending), or { status: 'failed',
// reason } with a stable reason code the shell translates:
// login | no-composer | busy | not-sent | prev-pending | error.
async function roomSendToAccount(acct, text, outId, pendingExtra) {
  const id = acct.id;
  // One outstanding room message per account: a second send waits for
  // the first reply, so a reply can never be attributed to the wrong
  // outgoing message.
  const wait0 = Date.now();
  while (roomPending.has(id) && Date.now() - wait0 < 90000) await sleepMs(1000);
  if (roomPending.has(id)) return { status: 'failed', reason: 'prev-pending' };
  let view = views.get(id);
  if (!view) {
    view = createView(acct); // loads parked in the background (see layout())
    await waitViewLoaded(view, 20000);
  }
  // The view is NEVER presented for a room send (v1.6.2). Until
  // v1.6.1 this presented the account's view, because a view that
  // had never been shown kept muse.ai's chat UI unmaterialized (the
  // pre-hydration textarea, no feed, no send button — 4 Dec field
  // diagnosis). Parked views (layout()) stay Chromium-visible at a
  // 1px strip, so the page materializes and stays live in the
  // background: the probe below simply waits for the real composer
  // exactly as it did while the view was on screen, and the user's
  // current view — normally the room itself — never leaves the
  // screen during a send.
  const wc = view.webContents;
  // Dedicated room conversation first (v1.6.3): navigate the parked
  // view to the account's room thread (or to the home page when none
  // exists yet) so this send can never land in a working chat. A
  // fresh start also needs the home composer nudged awake.
  const nav = await ensureRoomThread(view, acct);
  if (nav.fresh) await materializeHomeComposer(view);
  // Wait for the REAL, idle composer: on the app origin, logged in (a
  // login page has no composer), composer actually visible (the chat
  // UI materialized), and not mid-reply (sending into an in-progress
  // reply would scramble attribution).
  let probe = null;
  const deadline = Date.now() + 30000;
  for (;;) {
    const url = wc.getURL();
    if (url && needsLogin(url)) return { status: 'failed', reason: 'login' };
    probe = await execInView(view, roomSend.buildComposerProbeScript());
    const snap = await execInView(view, SNAPSHOT_SCRIPT);
    const idle = !snap || snap.stopPresent !== true;
    if (probe && probe.hasComposer && probe.composerVisible && idle) break;
    if (Date.now() > deadline) {
      return { status: 'failed', reason: probe && probe.hasComposer ? 'busy' : 'no-composer' };
    }
    await sleepMs(700);
  }
  // Wait for the feed itself to settle before taking the baseline: a
  // freshly created (or freshly loaded) view is still painting the
  // account's existing conversation, and a baseline taken mid-paint
  // makes the reply diff swallow the whole history (proven in the
  // first v1.6.0 field test, 4 Dec: captures of 10–20k chars of old
  // conversation and welcome text instead of the actual replies).
  let baseline = '';
  {
    let prev = null;
    const feedDeadline = Date.now() + 15000;
    for (;;) {
      const cur = await execInView(view, roomSend.buildFeedTextScript());
      if (typeof cur === 'string') {
        if (cur === prev) { baseline = cur; break; }
        prev = cur;
        baseline = cur;
      }
      if (Date.now() > feedDeadline) break;
      await sleepMs(1200);
    }
  }
  const res = await execInView(view, roomSend.buildSendScript(text));
  if (!res || res.ok !== true) {
    return { status: 'failed', reason: res && res.reason === 'no-composer' ? 'no-composer' : 'not-sent' };
  }
  if (nav.fresh) {
    // The send just opened a brand-new conversation: wait for the
    // page to route onto it and remember it as this account's
    // dedicated room thread. If the route never settles, the capture
    // path records the URL instead — a missing marker only costs one
    // more fresh conversation, never a send into a working chat,
    // because the next send starts from home again.
    const t0 = Date.now();
    while (Date.now() - t0 < 20000) {
      const url = wc.getURL() || '';
      if (isRoomThreadUrl(url)) {
        recordRoomThread(id, url);
        break;
      }
      await sleepMs(600);
    }
  }
  roomPending.set(id, {
    outId,
    baseline,
    text,
    ts: Date.now(),
    round: pendingExtra && Number.isFinite(pendingExtra.round) ? pendingExtra.round : 0,
    chainId: pendingExtra && pendingExtra.chainId ? String(pendingExtra.chainId) : null,
  });
  return { status: 'sent' };
}
// One room send at a time, process-wide. Two overlapping fan-outs
// would fight over the same account views and pendings (a second
// broadcast fired during the first v1.6.0 field test, 4 Dec, from a
// still-unidentified second invocation); the guard makes any repeat
// invocation a clean no-op instead of a scrambled second send.
let roomSendInFlight = false;
async function roomSendMessage(text, selected) {
  const clean = String(text == null ? '' : text).trim();
  if (!clean) return { ok: false, reason: 'empty' };
  if (roomSendInFlight) return { ok: false, reason: 'busy' };
  roomSendInFlight = true;
  try {
    const targets = roomChat.resolveTargets(clean, accounts, selected);
    if (!targets.ids.length) return { ok: false, reason: 'no-targets' };
    const entry = roomChat.outgoingEntry({
      id: roomEntryId('out'), ts: Date.now(), text: clean, targetIds: targets.ids, accounts,
    });
    roomHistory = roomChat.appendEntry(roomHistory, entry);
    saveRoomHistory();
    // Progress + cooperative cancel (v1.6.1): the room shows
    // "done of total" while the fan-out runs; a cancel request stops
    // the queue BETWEEN accounts — the send in flight finishes, the
    // rest are marked 'cancelled' in one immutable update, and what
    // already sent keeps its truthful status.
    roomCancelRequested = false;
    roomProgress = { done: 0, total: targets.ids.length };
    sendState();
    // Sequential fan-out, one account session at a time — parallel
    // composer automation across eight live views is exactly the kind
    // of burst this app avoids everywhere else too. Sends run against
    // the accounts' parked background views (see roomSendToAccount);
    // the view on screen is never touched.
    for (let i = 0; i < targets.ids.length; i++) {
      if (roomCancelRequested) {
        const now = roomHistory.entries.find(e => e.id === entry.id);
        if (now) {
          roomHistory = roomChat.replaceEntry(roomHistory, roomChat.markTargetsCancelled(now, targets.ids.slice(i)));
          saveRoomHistory();
          sendState();
        }
        break;
      }
      const tid = targets.ids[i];
      const acct = accounts.find(a => a.id === tid);
      let res;
      try {
        res = acct ? await roomSendToAccount(acct, clean, entry.id) : { status: 'failed', reason: 'error' };
      } catch (_) {
        res = { status: 'failed', reason: 'error' };
      }
      roomProgress = { done: i + 1, total: targets.ids.length };
      roomSetTargetStatus(entry.id, tid, res.status, res.reason || null);
    }
    return { ok: true, id: entry.id };
  } finally {
    roomSendInFlight = false;
    roomProgress = null;
    sendState();
    pruneWarmViews(); // warm-cap 3: fan-out room selesai, dinginkan yang terlama
  }
}
// Relay fan-out (v1.6.1): forward one account's captured reply to the
// accounts it mentioned, as a new room send attributed to that
// account. Mirrors roomSendMessage's discipline exactly: the relay
// entry is recorded BEFORE the fan-out, sends run sequentially under
// the same single-flight guard (a relay waits for an Owner send — or
// another relay — already in flight rather than fighting it over the
// views), each target's pending carries the chain's round + chainId,
// and sends run against the parked background views, so the view on
// screen is never touched. If the slot never frees, the reply simply
// stays in the timeline unrelayed.
async function roomRelayFanout({ fromId, fromName, text, plan, inReplyTo }) {
  const wait0 = Date.now();
  while (roomSendInFlight && Date.now() - wait0 < 180000) await sleepMs(1000);
  if (roomSendInFlight) return;
  roomSendInFlight = true;
  try {
    const entry = roomChat.relayEntry({
      id: roomEntryId('out'), ts: Date.now(), text,
      targetIds: plan.targetIds, accounts,
      fromId, fromName, round: plan.round, chainId: plan.chainId, inReplyTo,
    });
    roomHistory = roomChat.appendEntry(roomHistory, entry);
    saveRoomHistory();
    // Same progress + cancel discipline as an Owner broadcast.
    roomCancelRequested = false;
    roomProgress = { done: 0, total: plan.targetIds.length };
    sendState();
    const wrapped = roomChat.relaySendText(text, fromName);
    for (let i = 0; i < plan.targetIds.length; i++) {
      if (roomCancelRequested) {
        const now = roomHistory.entries.find(e => e.id === entry.id);
        if (now) {
          roomHistory = roomChat.replaceEntry(roomHistory, roomChat.markTargetsCancelled(now, plan.targetIds.slice(i)));
          saveRoomHistory();
          sendState();
        }
        break;
      }
      const tid = plan.targetIds[i];
      const acct = accounts.find(a => a.id === tid);
      let res;
      try {
        res = acct
          ? await roomSendToAccount(acct, wrapped, entry.id, { round: plan.round, chainId: plan.chainId })
          : { status: 'failed', reason: 'error' };
      } catch (_) {
        res = { status: 'failed', reason: 'error' };
      }
      roomProgress = { done: i + 1, total: plan.targetIds.length };
      roomSetTargetStatus(entry.id, tid, res.status, res.reason || null);
    }
  } finally {
    roomSendInFlight = false;
    roomProgress = null;
    sendState();
    pruneWarmViews(); // warm-cap 3: fan-out relay selesai, dinginkan yang terlama
  }
}
// ---------- Broadcast ke semua akun (ATM Musenatix Task 2) ----------
// Kirim Broadcast ke satu akun. Resolves { ok: true, via } atau
// { ok: false, reason } dengan alasan persis login | no-composer |
// busy | not-sent | prev-pending. Cermin roomSendToAccount KECUALI:
// view parked dinavigasi ke HOME (https://muse.ai/, chat baru),
// BUKAN ke thread room — jalur ini TIDAK PERNAH menyentuh
// roomThreads / room-threads.json, tidak mencatat roomPending (tidak
// ada balasan yang ditunggu), dan tidak mengambil baseline feed.
async function broadcastToAccount(acct, text) {
  const id = acct.id;
  // Balasan room yang masih ditunggu di akun ini: kirim Broadcast
  // sekarang akan mengacaukan atribusi balasan itu, jadi tolak jujur.
  if (roomPending.has(id)) return { ok: false, reason: 'prev-pending' };
  let view = views.get(id);
  if (!view) {
    view = createView(acct); // loads parked in the background (see layout())
    await waitViewLoaded(view, 20000);
  }
  const wc = view.webContents;
  // Chat baru: mulai dari home. Bila view sudah di home, jangan
  // navigasi ulang (navigasi ulang membuang composer yang sudah
  // termaterialisasi).
  if (!broadcastLib.isBroadcastStartUrl(wc.getURL() || '', HOME_URL)) {
    wc.loadURL(HOME_URL);
    await waitViewLoaded(view, 20000);
  }
  // Bangunkan composer home bila halaman ini bukan halaman login
  // (akun yang belum login langsung ketahuan di probe loop di bawah).
  if (!needsLogin(wc.getURL() || '')) await materializeHomeComposer(view);
  // Tunggu composer NYATA + idle, pola roomSendToAccount: probe
  // ≤30 dtk; login bila URL login, busy bila composer ada tapi tidak
  // idle, no-composer bila composer tidak ada.
  let probe = null;
  const deadline = Date.now() + 30000;
  for (;;) {
    const url = wc.getURL();
    if (url && needsLogin(url)) return { ok: false, reason: 'login' };
    probe = await execInView(view, roomSend.buildComposerProbeScript());
    const snap = await execInView(view, SNAPSHOT_SCRIPT);
    const idle = !snap || snap.stopPresent !== true;
    if (probe && probe.hasComposer && probe.composerVisible && idle) break;
    if (Date.now() > deadline) {
      return { ok: false, reason: probe && probe.hasComposer ? 'busy' : 'no-composer' };
    }
    await sleepMs(700);
  }
  const res = await execInView(view, roomSend.buildSendScript(text));
  if (!res || res.ok !== true) {
    return { ok: false, reason: res && res.reason === 'no-composer' ? 'no-composer' : 'not-sent' };
  }
  return { ok: true, via: res.via || 'button' };
}
// Tampilan satu run buat renderer: ringkasan + nama akun per target.
function broadcastRunView(run) {
  const summary = broadcastLib.summarizeBroadcastRun(run);
  return {
    id: run.id,
    ts: run.createdAt,
    text: run.text,
    total: summary.total,
    ok: summary.ok,
    gagal: summary.gagal,
    perAkun: summary.perAkun.map(p => ({
      id: p.id,
      name: (accounts.find(a => a.id === p.id) || {}).name || p.id,
      status: p.status,
      reason: p.reason,
      via: p.via,
    })),
  };
}
// Satu Broadcast dalam satu waktu, process-wide. Sekuensial per
// target (satu akun dalam satu waktu, seperti roomSendMessage),
// hormati bendera batal (sisa target dicatat 'dibatalkan'), tulis
// broadcast-history.json (50 run terakhir), kirim state ke renderer
// tiap hasil supaya dialog menampilkan progres + hasil per akun.
async function jalankanBroadcast(text, selectedIds) {
  const clean = String(text == null ? '' : text).trim();
  if (!clean) return { ok: false, reason: 'empty' };
  if (broadcastInFlight) return { ok: false, reason: 'busy' };
  const targetIds = broadcastLib.selectBroadcastTargets(accounts, selectedIds);
  if (!targetIds.length) return { ok: false, reason: 'no-targets' };
  broadcastInFlight = true;
  try {
    broadcastSeq += 1;
    const run = broadcastLib.newBroadcastRun(
      'bc-' + Date.now().toString(36) + '-' + broadcastSeq, clean, targetIds);
    broadcastCancelRequested = false;
    broadcastProgress = { done: 0, total: targetIds.length };
    broadcastLastRun = broadcastRunView(run);
    sendState();
    for (let i = 0; i < targetIds.length; i++) {
      const tid = targetIds[i];
      if (broadcastCancelRequested) {
        // Sisa target dicatat 'dibatalkan' — jujur, bukan hilang.
        for (let j = i; j < targetIds.length; j++) {
          broadcastLib.recordBroadcastResult(run, targetIds[j], { ok: false, reason: 'dibatalkan' });
        }
        broadcastProgress = { done: i, total: targetIds.length };
        broadcastLastRun = broadcastRunView(run);
        sendState();
        break;
      }
      const acct = accounts.find(a => a.id === tid);
      let res;
      try {
        res = acct ? await broadcastToAccount(acct, clean) : { ok: false, reason: 'not-sent' };
      } catch (_) {
        res = { ok: false, reason: 'not-sent' };
      }
      broadcastLib.recordBroadcastResult(run, tid, res);
      broadcastProgress = { done: i + 1, total: targetIds.length };
      broadcastLastRun = broadcastRunView(run);
      sendState();
    }
    broadcastHistory = broadcastHistory
      .concat([broadcastLib.broadcastHistoryEntry(run)]).slice(-50);
    saveBroadcastHistory();
    broadcastLastRun = broadcastRunView(run);
    return { ok: true, id: run.id, summary: broadcastLib.summarizeBroadcastRun(run) };
  } finally {
    broadcastInFlight = false;
    broadcastProgress = null;
    sendState();
    pruneWarmViews(); // warm-cap 3: fan-out Broadcast selesai, dinginkan yang terlama
  }
}

// Scrollbars are never shown anywhere in Muse Hub (Owner, v1.6.2).
// The shell hides its own through the global CSS in index.html; an
// account's muse.ai page gets the same treatment with this CSS
// injected into its view. Scrolling itself is untouched — wheel,
// trackpad, and keyboard all keep working, there is just no bar.
const HIDE_SCROLLBAR_CSS = '::-webkit-scrollbar{width:0!important;height:0!important;display:none!important}*{scrollbar-width:none!important}';
const viewCssKeys = new Map(); // webContents id -> insertCSS key
function injectViewCss(view) {
  const wc = view.webContents;
  if (!wc || wc.isDestroyed()) return;
  const prev = viewCssKeys.get(wc.id);
  if (prev) {
    viewCssKeys.delete(wc.id);
    try { wc.removeInsertedCSS(prev); } catch (_) { /* page already gone */ }
  }
  wc.insertCSS(HIDE_SCROLLBAR_CSS)
    .then(key => { if (!wc.isDestroyed()) viewCssKeys.set(wc.id, key); })
    .catch(() => { /* a page mid-navigation rejects; the next load retries */ });
}

function createView(acct) {
  const ses = session.fromPartition('persist:muse-' + acct.id);
  const view = new WebContentsView({
    webPreferences: {
      session: ses,
      contextIsolation: true,
      sandbox: true,
      // Reply detection reads the page's DOM, and Chromium freezes most
      // of a hidden page's rendering (timers throttled, rAF stopped):
      // in the v1.5.2 field test the muse.ai feed text still advanced
      // while hidden, but the composer Stop button stayed rendered for
      // over a minute after the reply had finished, so the finish was
      // only ever seen the moment the tab was shown again. With
      // background throttling off, a hidden view keeps rendering like a
      // visible one — proven live on the Owner's PC (3 Dec, Momo probe:
      // feed growth and the Stop button's disappearance both observed
      // while the view was hidden). Cost: hidden views keep their
      // timers/animations running; the pages are near-idle chat UIs.
      backgroundThrottling: false,
    },
  });
  view.webContents.on('before-input-event', handleKeys);
  // Log unduhan (Task 13): sekali per sesi — createView bisa dipanggil
  // ulang saat warm-cap menghancurkan lalu membuat ulang view, tapi
  // sesinya sama (partisi persist:muse-<id>), jadi tanpa guard ini
  // listener menumpuk dan satu unduhan tercatat berkali-kali.
  // Hanya hasil akhir yang disimpan ('done' -> selesai/gagal/dibatalkan);
  // perilaku unduhannya sendiri tidak diubah: dialog simpan bawaan
  // Chromium tetap muncul, tidak ada setSavePath di sini.
  // BATAS blob: (diuji 7 Des 2026, Electron 33.4.11, halaman lokal):
  // unduhan blob: yang dipicu klik anchor oleh JS halaman TERTANGKAP
  // oleh will-download — lihat lib/download-log.js + laporan Task 13.
  if (!downloadWatchSessions.has(acct.id)) {
    downloadWatchSessions.add(acct.id);
    ses.on('will-download', (_event, item) => {
      const id = 'dl-' + Date.now().toString(36) + '-'
        + Math.random().toString(36).slice(2, 8);
      item.once('done', (_e, doneState) => {
        downloadLog = downloadLogLib.tambahUnduhan(downloadLog,
          downloadLogLib.buatEntriUnduhan({
            id,
            accountId: acct.id,
            filename: item.getFilename(),
            url: item.getURL(),
            doneState,
            bytesReceived: item.getReceivedBytes(),
            totalBytes: item.getTotalBytes(),
            ts: Date.now(),
          }));
        saveDownloadLog();
        sendState();
      });
    });
  }
  view.webContents.setWindowOpenHandler(({ url }) => {
    view.webContents.loadURL(url); // keep popups (e.g. sign-in) inside the same tab
    return { action: 'deny' };
  });
  // Push state when the login heuristic flips, and on every full
  // navigation: the sidebar shell shows the account's URL/status, which
  // must not sit stale after the first load. In-page SPA navigations are
  // frequent, so those still only push on a flip — every state push makes
  // the shell re-render, which would disturb an in-progress rename
  // (review finding I-3; the shell also defers renders while renaming).
  const trackUrl = (fullNav) => (_e, url) => {
    const wasLogin = needsLogin(lastUrls.get(acct.id));
    lastUrls.set(acct.id, url);
    if (fullNav || needsLogin(url) !== wasLogin) sendState();
  };
  view.webContents.on('did-navigate', trackUrl(true));
  view.webContents.on('did-navigate-in-page', trackUrl(false));
  // Re-assert the hidden-scrollbar CSS on every full load: inserted
  // CSS does not survive a cross-document navigation.
  view.webContents.on('did-finish-load', () => injectViewCss(view));
  win.contentView.addChildView(view);
  views.set(acct.id, view);
  view.webContents.loadURL(HOME_URL);
  // Place the view right away: layout() parks it (visible, 1px strip)
  // so its page materializes in the background from the first moment
  // instead of waiting for the user to open the tab once.
  layout();
  return view;
}
// Warm-cap 3 (ATM Musenatix Task 7): dingin-kan view yang paling lama
// tidak aktif sampai yang hangat tinggal WARM_CAP = 3 — sama seperti
// Musenatix. Korban dipilih murni di lib/warm-cap.js (MRU via
// acct.lastActivityAt); akun aktif dan akun dengan kirim room tertunda
// (roomPending) TIDAK PERNAH jadi korban.
//
// Penghancuran view mengikuti jalur hapus view yang ada di
// removeAccount — lepas view dari window + hancurkan webContents +
// views.delete(id) + replyMonitor.forget(id) — KECUALI tanpa
// menghapus data sesi dan tanpa menghapus akun: sesi (partisi
// persist:muse-<id>) TETAP, jadi cookie/login awet; view dibuat ulang
// malas saat dibutuhkan (createView sudah malas, dipanggil switchTo).
// View yang sedang dipolling balasan aman: pollReplies melewati
// webContents yang sudah hancur (wc.isDestroyed()) dan mengabaikan
// executeJavaScript yang gagal di tengah jalan.
// Bila pengecualian (aktif + pending) membuat hangat tetap di atas
// cap, biarkan di atas cap dan catat di log — jangan menghancurkan
// kirim yang sedang berjalan.
function pruneWarmViews() {
  if (!win || win.isDestroyed()) return [];
  // Guard Task 11: view yang snapshot-nya sedang dieksekusi di putaran
  // poll yang sama tidak boleh jadi korban — korbannya dilewati putaran
  // prune ini, bukan dihancurkan di tengah executeJavaScript. Entri
  // basi (janji snapshot yang tidak pernah selesai) dibuang supaya
  // prune tidak macet selamanya.
  const now = Date.now();
  for (const [id, ts] of snapshotInFlight) {
    if (now - ts > SNAPSHOT_INFLIGHT_MAX_MS) snapshotInFlight.delete(id);
  }
  const warmAccounts = accounts.filter(a => views.has(a.id));
  const victims = warmCapLib.pilihKorbanWarm(
    warmAccounts, activeId, new Set(roomPending.keys()))
    .filter(id => !snapshotInFlight.has(id));
  for (const id of victims) {
    const view = views.get(id);
    if (view) {
      try { win.contentView.removeChildView(view); } catch (_) {}
      try { view.webContents.close(); } catch (_) {}
      views.delete(id);
    }
    replyMonitor.forget(id);
  }
  if (victims.length) layout();
  const warmLeft = accounts.filter(a => views.has(a.id)).length;
  if (warmLeft > warmCapLib.WARM_CAP) {
    console.log(`[warm-cap] hangat tetap ${warmLeft} (cap ${warmCapLib.WARM_CAP}): `
      + `akun aktif + kirim tertunda dikecualikan dari prune, bukan dihancurkan`);
  }
  return victims;
}
function switchTo(id) {
  if (id === 'settings' || id === 'room' || id === 'stock' || id === 'skills') {
    // The settings page, the room, and the two hub data panels live
    // only in the shell: no account view matches them, so layout()
    // hides every view. lastSessionId is untouched — "Sesi akun"
    // still returns to the most recent account.
    activeId = id;
    if (id === 'room') roomUnread = 0; // opening the room reads it
    layout();
    sendState();
    pruneWarmViews();
    return;
  }
  if (id === 'home') {
    activeId = 'home';
    layout();
    sendState();
    refreshAllTokens(); // Beranda is where quotas are read: freshen them
    pruneWarmViews();
    return;
  }
  const acct = accounts.find(a => a.id === id);
  if (!acct) return;
  if (!views.has(id)) createView(acct); // lazy: a tab's web page loads only when first opened
  activeId = id;
  lastSessionId = id;
  acct.lastOpenedAt = Date.now();
  replyStats.markOpened(stats, id);
  saveStats();
  saveAccounts();
  layout();
  sendState();
  refreshAccountToken(id); // opening a session re-pulls its quota (deduped in flight)
  pruneWarmViews(); // warm-cap 3: akun yang baru dibuka jadi yang terbaru
}
function reorderAccounts(ids) {
  if (!Array.isArray(ids)) return false;
  const byId = new Map(accounts.map(a => [a.id, a]));
  if (ids.length !== accounts.length || !ids.every(id => byId.has(id))) return false;
  accounts = ids.map(id => byId.get(id));
  saveAccounts();
  sendState();
  return true;
}
function loadAllAccounts() {
  let loaded = 0;
  for (const acct of accounts) {
    if (!views.has(acct.id)) {
      createView(acct); // loads the page parked in the background (see layout())
      loaded++;
    }
  }
  layout();
  return { total: accounts.length, loaded };
}
function cycle(dir) {
  const ids = ['home', ...accounts.map(a => a.id)];
  const i = ids.indexOf(activeId);
  switchTo(ids[(i + dir + ids.length) % ids.length]);
}
function handleKeys(event, input) {
  if (input.type !== 'keyDown' || !input.control) return;
  if (input.key === 'Tab') {
    cycle(input.shift ? -1 : 1);
    event.preventDefault();
  } else if (input.key === 't') {
    addAccount();
    event.preventDefault();
  } else if (/^[1-9]$/.test(input.key)) {
    const acct = accounts[Number(input.key) - 1];
    if (acct) {
      switchTo(acct.id);
      event.preventDefault();
    }
  }
}
function addAccount() {
  const acct = {
    id: 'akun-' + Date.now(),
    name: 'Muse Akun ' + (accounts.length + 1),
    color: PALETTE[accounts.length % PALETTE.length].key,
    avatar: null,
    avatarRemote: null,
    lastOpenedAt: null,
    lastActivityAt: null, // no activity yet: sorts below active accounts
    muted: false,
    pantauBalasan: true,
  };
  accounts.push(acct);
  saveAccounts();
  switchTo(acct.id);
}
function setColor(id, key) {
  const acct = accounts.find(a => a.id === id);
  if (!acct || !PALETTE.some(p => p.key === key)) return;
  acct.color = key;
  saveAccounts();
  sendState();
}
function setAvatarFromFile(id, srcPath) {
  const acct = accounts.find(a => a.id === id);
  if (!acct) return false;
  const ext = path.extname(srcPath).toLowerCase();
  if (!AVATAR_EXTS.includes(ext)) return false;
  const destName = id + ext;
  try {
    if (acct.avatar && acct.avatar !== destName) {
      try { fs.unlinkSync(path.join(avatarsDir(), acct.avatar)); } catch (_) {}
    }
    fs.copyFileSync(srcPath, path.join(avatarsDir(), destName));
  } catch (_) { return false; }
  acct.avatar = destName;
  saveAccounts();
  sendState();
  return true;
}
function clearAvatar(id) {
  const acct = accounts.find(a => a.id === id);
  if (!acct || (!acct.avatar && !acct.avatarRemote)) return;
  if (acct.avatar) {
    try { fs.unlinkSync(path.join(avatarsDir(), acct.avatar)); } catch (_) {}
  }
  acct.avatar = null;
  acct.avatarRemote = null; // hapus juga URL hasil scrape: kembali ke pixel-avatar
  saveAccounts();
  sendState();
}
// ---------- Avatar scrape (Task 17) ----------
// Pindai <img> di halaman akun yang sedang dibuka, beri skor lewat
// lib/avatar-score.js (port MultimuseBridge bedah §3.2), simpan URL
// terbaik di akun. Hanya bila akun sudah dibuka (view ada) dan halaman
// yang tampil memang muse.ai. URL di luar hostname muse.ai ditolak —
// halaman tidak boleh menanam avatar dari host lain ke akun.
// Hasil scrape MENGGANTIKAN foto lokal: foto lokal dihapus supaya avatar
// dari halaman langsung tampil di kartu + sidebar sesudahnya.
const AVATAR_SCAN_SCRIPT = `(function () {
  var out = [];
  var vw = window.innerWidth || 1280;
  var vh = window.innerHeight || 800;
  var imgs = document.querySelectorAll('img');
  for (var i = 0; i < imgs.length && out.length < 200; i++) {
    var im = imgs[i];
    // URL absolut hasil resolve browser (currentSrc/src), BUKAN atribut
    // mentah: atribut bisa relatif ('/avatar.jpg') dan penilai di
    // lib/avatar-score.js menolak URL relatif — avatar relatif tidak
    // akan pernah menang. currentSrc ikut menghormati srcset.
    var src = im.currentSrc || im.src || '';
    if (!src) continue;
    var r = im.getBoundingClientRect();
    if (!r || r.width <= 0 || r.height <= 0) continue;
    var header = null;
    try { header = im.closest('header, [role="banner"]'); } catch (e) {}
    var click = null;
    try { click = im.closest('a, button, [role="button"]'); } catch (e) {}
    var txt = [im.getAttribute('alt') || '', im.getAttribute('title') || '', im.className || '', src].join(' ');
    out.push({ src: src, x: r.left, y: r.top, width: r.width, height: r.height, clickable: !!click, inHeader: !!header, text: txt });
  }
  return { images: out, viewport: { width: vw, height: vh } };
})()`;
async function scrapeAvatar(id) {
  const acct = accounts.find(a => a.id === id);
  if (!acct) return { ok: false, reason: 'not-found' };
  const view = views.get(id);
  if (!view || view.webContents.isDestroyed()) return { ok: false, reason: 'not-opened' };
  const url = view.webContents.getURL() || '';
  if (!url.startsWith(HOME_ORIGIN)) return { ok: false, reason: 'offsite' };
  const res = await execInView(view, AVATAR_SCAN_SCRIPT);
  if (!res || !Array.isArray(res.images)) return { ok: false, reason: 'error' };
  const best = avatarScore.pickAvatarUrl(res.images, res.viewport);
  if (!best) return { ok: false, reason: 'none' };
  if (!avatarScore.isMuseAvatarUrl(best)) return { ok: false, reason: 'offsite' };
  if (acct.avatar) {
    try { fs.unlinkSync(path.join(avatarsDir(), acct.avatar)); } catch (_) {}
    acct.avatar = null;
  }
  acct.avatarRemote = best;
  saveAccounts();
  sendState();
  return { ok: true, url: best };
}
async function pickAvatar(id) {
  const res = await dialog.showOpenDialog(win, {
    title: i18n.translate(lang, 'dlgPickAvatar'),
    properties: ['openFile'],
    filters: [{ name: i18n.translate(lang, 'dlgImages'), extensions: ['png', 'jpg', 'jpeg', 'webp', 'gif', 'bmp'] }],
  });
  if (!res.canceled && res.filePaths && res.filePaths[0]) setAvatarFromFile(id, res.filePaths[0]);
}
async function confirmRemove(acct) {
  const res = await dialog.showMessageBox(win, {
    type: 'warning',
    buttons: [i18n.translate(lang, 'dlgCancel'), i18n.translate(lang, 'deleteAccountBtn')],
    defaultId: 0,
    cancelId: 0,
    title: i18n.translate(lang, 'deleteAccountBtn'),
    message: i18n.translate(lang, 'dlgDeleteMsg', { name: acct.name }),
    detail: i18n.translate(lang, 'dlgDeleteDetail'),
  });
  return res.response === 1;
}
async function removeAccount(id) {
  const idx = accounts.findIndex(a => a.id === id);
  if (idx < 0) return;
  const view = views.get(id);
  if (view) {
    try { win.contentView.removeChildView(view); } catch (_) {}
    try { view.webContents.close(); } catch (_) {}
    views.delete(id);
  }
  try { await session.fromPartition('persist:muse-' + id).clearStorageData(); } catch (_) {}
  const [removed] = accounts.splice(idx, 1);
  delete tokenCache.accounts[id];
  saveTokenCache();
  replyMonitor.forget(id);
  roomPending.delete(id);
  replyStats.dropAccount(stats, id);
  saveStats();
  lastUrls.delete(id);
  if (removed && removed.avatar) {
    try { fs.unlinkSync(path.join(avatarsDir(), removed.avatar)); } catch (_) {}
  }
  if (!accounts.length) {
    accounts.push({ id: 'akun-' + Date.now(), name: 'Muse Akun 1', color: 'blue', avatar: null, avatarRemote: null, lastOpenedAt: null, lastActivityAt: null, muted: false, pantauBalasan: true });
  }
  saveAccounts();
  if (activeId === id) activeId = 'home';
  if (lastSessionId === id) lastSessionId = null;
  layout();
  sendState();
}
function showContextMenu(id) {
  const acct = accounts.find(a => a.id === id);
  if (!acct) return;
  const template = [
    { label: i18n.translate(lang, 'renameBtn'), click: () => { switchTo(id); win.webContents.send('accounts:rename-request', id); } },
    { label: i18n.translate(lang, 'menuPickAvatar'), click: () => pickAvatar(id) },
    // Ambil avatar dari halaman (Task 17): hanya bisa bila akun sudah
    // dibuka — tanpa view, tidak ada halaman yang bisa dipindai.
    {
      label: i18n.translate(lang, 'menuScrapeAvatar'),
      enabled: views.has(id),
      click: () => scrapeAvatar(id),
    },
  ];
  if (acct.avatar || acct.avatarRemote) template.push({ label: i18n.translate(lang, 'menuClearAvatar'), click: () => clearAvatar(id) });
  template.push({
    label: i18n.translate(lang, 'menuColor'),
    submenu: PALETTE.map(p => ({
      label: i18n.translate(lang, 'color_' + p.key),
      type: 'radio',
      checked: colorOf(acct).key === p.key,
      click: () => setColor(id, p.key),
    })),
  });
  template.push({ type: 'separator' });
  template.push({
    label: acct.muted ? i18n.translate(lang, 'menuUnmuteNotif') : i18n.translate(lang, 'menuMuteNotif'),
    click: () => { acct.muted = !acct.muted; saveAccounts(); sendState(); },
  });
  // Saklar pengawas balasan (Task 11): per akun, di sebelah Bisukan —
  // mematikan pengawas saja, bukan relay/room (lihat pollReplies).
  template.push({
    label: pantauAktif(acct) ? i18n.translate(lang, 'menuPantauOff') : i18n.translate(lang, 'menuPantauOn'),
    click: () => { acct.pantauBalasan = !pantauAktif(acct); saveAccounts(); sendState(); },
  });
  template.push({
    label: i18n.translate(lang, 'menuReloadTab'),
    click: () => { const v = views.get(id); if (v) v.webContents.reload(); },
  });
  template.push({ type: 'separator' });
  template.push({
    label: i18n.translate(lang, 'deleteAccountBtn'),
    click: async () => { if (await confirmRemove(acct)) removeAccount(id); },
  });
  const menu = Menu.buildFromTemplate(template);
  // While the native menu is open the Owner is interacting with the list:
  // hold any pending activity re-sort until it closes (Ruling R12).
  menu.addListener('menu-will-show', () => { holdMenu = true; menuHoldSince = Date.now(); });
  menu.addListener('menu-will-close', () => { holdMenu = false; flushBump(); });
  menu.popup({ window: win });
}

function updateCachePath() {
  return path.join(app.getPath('userData'), 'update-check.json');
}
function loadUpdateCache() {
  try {
    const parsed = JSON.parse(fs.readFileSync(updateCachePath(), 'utf8'));
    if (parsed && typeof parsed === 'object') return parsed;
  } catch (_) { /* no cache yet */ }
  return {};
}
function saveUpdateCache(cache) {
  try { fs.writeFileSync(updateCachePath(), JSON.stringify(cache, null, 2)); } catch (_) {}
}
// One update check. Silent by design: with RELEASE_REPO empty nothing is
// fetched at all; on any error the user sees nothing.
async function runUpdateCheck() {
  if (!updater.RELEASE_REPO) return { status: 'disabled' };
  const res = await updater.checkForUpdate({
    repo: updater.RELEASE_REPO,
    currentVersion: APP_VERSION,
    fetchFn: (url, opts) => net.fetch(url, opts),
  });
  const cache = loadUpdateCache();
  cache.lastCheckAt = Date.now();
  cache.status = res.status;
  if (res.status === 'available') {
    updateInfo = { version: res.latest, url: res.url };
    cache.latest = res.latest;
    cache.url = res.url;
  } else if (res.status === 'current') {
    updateInfo = null;
    cache.latest = res.latest;
    cache.url = null;
  }
  saveUpdateCache(cache);
  sendState();
  return res;
}

function windowStatePath() {
  return path.join(app.getPath('userData'), 'window-state.json');
}
function loadWindowState() {
  try {
    const s = JSON.parse(fs.readFileSync(windowStatePath(), 'utf8'));
    // The floor matches the window minimum (I-A): a smaller saved state
    // would leave the session view at width 0 under the sidebar geometry.
    if (s && Number.isFinite(s.width) && Number.isFinite(s.height) && s.width >= 800 && s.height >= 560) return s;
  } catch (_) { /* no saved state yet */ }
  return null;
}
function saveWindowState() {
  if (!win || win.isDestroyed()) return;
  try {
    const b = win.getNormalBounds(); // normal (non-maximized) bounds, restored on next launch
    fs.writeFileSync(windowStatePath(), JSON.stringify({ ...b, isMaximized: win.isMaximized() }));
  } catch (_) {}
}
function boundsOnScreen(b) {
  if (!Number.isFinite(b.x) || !Number.isFinite(b.y)) return false;
  return screen.getAllDisplays().some(d => {
    const wa = d.workArea;
    return b.x < wa.x + wa.width && b.x + b.width > wa.x && b.y < wa.y + wa.height && b.y + b.height > wa.y;
  });
}
let winStateTimer = null;
function queueSaveWindowState() {
  if (winStateTimer) clearTimeout(winStateTimer);
  winStateTimer = setTimeout(saveWindowState, 300);
}

function createWindow() {
  const saved = loadWindowState();
  const opts = {
    width: saved ? saved.width : 1280,
    height: saved ? saved.height : 860,
    minWidth: 800, // sidebar 236 + info panel 264 + a usable session view
    minHeight: 560,
    title: 'Muse Hub',
    // App icon (v1.5.10): curled-cat mark on a blue tile. Windows takes the
    // multi-size .ico (16-256, small sizes use the simplified cut); other
    // platforms take the 1024 PNG master.
    icon: process.platform === 'win32'
      ? path.join(__dirname, 'assets', 'icon.ico')
      : path.join(__dirname, 'assets', 'icon.png'),
    backgroundColor: themeSource.windowBackgroundFor(darkMode),
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      sandbox: false,
    },
  };
  if (saved && boundsOnScreen(saved)) {
    opts.x = saved.x;
    opts.y = saved.y;
  }
  win = new BrowserWindow(opts);
  if (saved && saved.isMaximized) win.maximize();
  win.setMenuBarVisibility(false);
  win.loadFile('index.html');
  win.webContents.on('before-input-event', handleKeys);
  activeId = 'home'; // start page first; account views are created lazily on first open
  win.on('resize', () => { layout(); queueSaveWindowState(); });
  win.on('move', queueSaveWindowState);
  win.on('focus', () => flushBump()); // a pending re-sort gets a fresh chance
  win.on('close', saveWindowState);
  win.webContents.on('did-finish-load', () => {
    // A reloaded shell starts with no rename in progress: release a rename
    // hold whose release message died with the old renderer (I-B).
    holdRename = false;
    layout();
    sendState();
    maybeScreenshot();
  });
}

// Test hook: when MUSE_MULTI_SHOT is set, capture the shell (and the active
// view, if one is open) to PNG files, then quit. Used only for verification.
let shotDone = false;
let grabStarted = false;
function maybeScreenshot() {
  const out = process.env.MUSE_MULTI_SHOT;
  if (!out || shotDone) return;
  shotDone = true;
  const grab = async () => {
    // grab is scheduled twice (3s + a 30s hard fallback for slow shell
    // loads). Visual hooks are idempotent, but the room field test
    // SENDS a real message: a second grab must never re-run it, and
    // must never app.quit() from under a still-running first grab
    // (exactly what the 30s fallback did in field runs 1–2, 4 Dec).
    if (grabStarted) return;
    grabStarted = true;
    try {
      if (process.env.MUSE_MULTI_TEST_COLOR && accounts.length) {
        setColor(accounts[0].id, process.env.MUSE_MULTI_TEST_COLOR);
      }
      if (process.env.MUSE_MULTI_TEST_AVATAR && accounts.length) {
        setAvatarFromFile(accounts[0].id, process.env.MUSE_MULTI_TEST_AVATAR);
      }
      if (process.env.MUSE_MULTI_TEST_COLOR || process.env.MUSE_MULTI_TEST_AVATAR) {
        await new Promise(r => setTimeout(r, 900)); // let the shell repaint with the new state
      }
      if (process.env.MUSE_MULTI_TEST_OPEN && accounts.length) {
        switchTo(accounts[0].id);
        await new Promise(r => setTimeout(r, 2500));
      }
      if (process.env.MUSE_MULTI_TEST_REORDER && accounts.length >= 2) {
        // Move the last account to the front; with 2 accounts this swaps them.
        const ids = accounts.map(a => a.id);
        ids.unshift(ids.pop());
        reorderAccounts(ids);
        await new Promise(r => setTimeout(r, 600));
      }
      if (process.env.MUSE_MULTI_TEST_LOADALL) {
        loadAllAccounts();
        await new Promise(r => setTimeout(r, 1500));
      }
      if (process.env.MUSE_MULTI_TEST_SCHEME && accounts.length) {
        // Dark-mode proof: drive the real toggle path against a probe page
        // (MUSE_MULTI_URL points at uji-scheme.html) and record what the
        // page itself reports for prefers-color-scheme at each step.
        const probe = async () => {
          const v = views.get(activeId);
          if (!v) return null;
          return v.webContents.executeJavaScript(`({
            dark: matchMedia('(prefers-color-scheme: dark)').matches,
            bg: getComputedStyle(document.body).backgroundColor,
            changes: window.__schemeChanges || 0,
            loadStamp: window.__loadStamp || null,
            stateText: (document.getElementById('state') || {}).textContent || null
          })`).catch(() => null);
        };
        switchTo(accounts[0].id);
        await new Promise(r => setTimeout(r, 2500));
        const seq = {};
        seq.initial = await probe();
        seq.initialThemeSource = nativeTheme.themeSource;
        setDarkMode(true);
        await new Promise(r => setTimeout(r, 1000));
        seq.afterDark = await probe();
        const v = views.get(activeId);
        if (v) {
          const img = await v.webContents.capturePage();
          fs.writeFileSync(out.replace(/\.png$/, '-darkview.png'), img.toPNG());
        }
        setDarkMode(false);
        await new Promise(r => setTimeout(r, 1000));
        seq.afterLight = await probe();
        // Leave the persisted preference exactly as the run found it.
        setDarkMode(seq.initialThemeSource === 'dark');
        try { fs.writeFileSync(out + '.scheme.json', JSON.stringify(seq, null, 2)); } catch (_) {}
      }
      if (process.env.MUSE_MULTI_TEST_REPLY && accounts.length) {
        // Owner's field scenario, reproduced: open the account (the mock
        // page at MUSE_MULTI_URL starts a simulated reply ~1s after
        // load), go back to Beranda so the view is hidden, and wait for
        // the main-process poller to record the finish as UNREAD.
        const id = accounts[0].id;
        switchTo(id);
        await new Promise(r => setTimeout(r, 1500));
        switchTo('home');
        const t0 = Date.now();
        let entry = null;
        while (Date.now() - t0 < 30000) {
          entry = stats.accounts[id] || null;
          if (entry && entry.repliesToday >= 1 && entry.unread >= 1) break;
          await new Promise(r => setTimeout(r, 500));
        }
        entry = stats.accounts[id] || null;
        const okReply = !!(entry && entry.repliesToday >= 1 && entry.unread >= 1);
        try { fs.writeFileSync(out + '.reply.json', JSON.stringify({ ok: okReply, entry, elapsedMs: Date.now() - t0 }, null, 2)); } catch (_) {}
      }
      if (process.env.MUSE_MULTI_TEST_LANG) {
        setLang(process.env.MUSE_MULTI_TEST_LANG);
        await new Promise(r => setTimeout(r, 400));
      }
      if (process.env.MUSE_MULTI_TEST_SETTINGS) {
        switchTo('settings');
        await new Promise(r => setTimeout(r, 900));
      }
      if (process.env.MUSE_MULTI_TEST_ROOMPAGE) {
        switchTo('room');
        await new Promise(r => setTimeout(r, 900));
      }
      if (process.env.MUSE_MULTI_TEST_ROOMDIAG && accounts.length) {
        // Diagnostic for the room send path: dump the live composer
        // DOM of the first account, run the real send script once,
        // then dump again — facts, not theories, when sends fail.
        const acct = accounts[0];
        let view = views.get(acct.id);
        if (!view) {
          view = createView(acct);
          await waitViewLoaded(view, 20000);
        }
        switchTo(acct.id); // make the view VISIBLE, like a user opening the tab
        await new Promise(r => setTimeout(r, 2000));
        const dumpScript = `(function () {
          function vis(el) { return !!(el && (el.offsetParent || el.getClientRects().length)); }
          var tas = Array.prototype.map.call(document.querySelectorAll('textarea'), function (t) {
            return { label: t.getAttribute('aria-label'), placeholder: t.getAttribute('placeholder'), visible: vis(t), prehydration: t.hasAttribute('data-hatch-composer-prehydration-input'), value: (t.value || '').slice(0, 60) };
          });
          var eds = Array.prototype.map.call(document.querySelectorAll('[contenteditable="true"]'), function (e) {
            return { label: e.getAttribute('aria-label'), role: e.getAttribute('role'), visible: vis(e), text: (e.innerText || '').slice(0, 60) };
          });
          var btns = Array.prototype.map.call(document.querySelectorAll('button, [role="button"]'), function (b) {
            return (b.getAttribute('aria-label') || '').trim();
          }).filter(function (x) { return !!x; });
          var feed = document.getElementById('hatch-chat-scroll');
          var ta = null;
          var all = document.querySelectorAll('textarea');
          for (var i = 0; i < all.length; i++) { if ((all[i].getAttribute('aria-label') || '') === 'Message') { ta = all[i]; break; } }
          var chain = '';
          var node = ta;
          for (var d = 0; d < 5 && node; d++) {
            chain += '<' + node.tagName.toLowerCase() + (node.className && typeof node.className === 'string' ? ' class="' + node.className.slice(0, 60) + '"' : '') + (node.getAttribute && node.getAttribute('role') ? ' role="' + node.getAttribute('role') + '"' : '') + '>';
            node = node.parentElement;
          }
          var taHtml = '';
          var wrap = ta;
          for (var w = 0; w < 3 && wrap && wrap.parentElement; w++) wrap = wrap.parentElement;
          if (wrap) taHtml = (wrap.outerHTML || '').slice(0, 1500);
          var clickables = Array.prototype.map.call(document.querySelectorAll('div, span, a'), function (e) {
            var t = (e.innerText || '').trim();
            if (!t || t.length > 40) return null;
            if (!/message|chat|ask|tanya/i.test(t)) return null;
            if (!vis(e)) return null;
            return { tag: e.tagName, text: t.slice(0, 40), cls: (typeof e.className === 'string' ? e.className.slice(0, 50) : '') };
          }).filter(function (x) { return !!x; }).slice(0, 12);
          return { url: location.href, textareas: tas, editables: eds, buttons: btns.slice(0, 80), feedLen: feed ? (feed.innerText || '').length : -1, feedTail: feed ? (feed.innerText || '').slice(-300) : '', taChain: chain, taHtml: taHtml, clickables: clickables };
        })()`;
        let probe = null;
        const dl = Date.now() + 30000;
        for (;;) {
          probe = await execInView(view, roomSend.buildComposerProbeScript());
          if (probe && probe.hasComposer) break;
          if (Date.now() > dl) break;
          await new Promise(r => setTimeout(r, 700));
        }
        const before = await execInView(view, dumpScript);
        // Poll for hydration: a composer that is no longer the
        // prehydration placeholder (or a contenteditable, or the
        // chat feed appearing) marks the real UI.
        let hydrated = null;
        const hl = Date.now() + 20000;
        for (;;) {
          const d = await execInView(view, dumpScript);
          if (d) {
            const real = (d.textareas || []).some(t => !t.prehydration) || (d.editables || []).length > 0 || d.feedLen >= 0;
            if (real) { hydrated = d; break; }
          }
          if (Date.now() > hl) { hydrated = d; break; }
          await new Promise(r => setTimeout(r, 2000));
        }
        // Experiment: click into the composer and its ancestors —
        // the home page may open the real chat UI in response, like
        // a user's click would.
        await execInView(view, `(function () {
          var all = document.querySelectorAll('textarea');
          var ta = null;
          for (var i = 0; i < all.length; i++) { if ((all[i].getAttribute('aria-label') || '') === 'Message') { ta = all[i]; break; } }
          if (!ta) return { clicked: false };
          var node = ta;
          for (var d = 0; d < 4 && node; d++) {
            try { node.click(); } catch (e) {}
            node = node.parentElement;
          }
          try { ta.focus(); } catch (e) {}
          return { clicked: true };
        })()`);
        await new Promise(r => setTimeout(r, 3500));
        const afterClick = await execInView(view, dumpScript);
        const sendRes = await execInView(view, roomSend.buildSendScript('Tes diagnostik ruang obrolan — abaikan pesan ini.'));
        await new Promise(r => setTimeout(r, 3000));
        const after = await execInView(view, dumpScript);
        switchTo('room');
        try {
          fs.writeFileSync(out + '.diag.json', JSON.stringify({ account: acct.name, probe, sendRes, before, hydrated, afterClick, after }, null, 2));
        } catch (_) {}
      }
      if (process.env.MUSE_MULTI_TEST_ROOM && accounts.length) {
        // Field test: send ONE clearly-a-test broadcast through the
        // real room path, then wait for the accounts' replies to be
        // captured back into the room timeline. The generic capture
        // below then photographs the room page itself. A fresh lock
        // file in userData makes any second app instance skip the
        // test send entirely (the first field run, 4 Dec, saw the
        // broadcast fire twice).
        const lockPath = path.join(app.getPath('userData'), 'room-test.lock');
        let lockFresh = false;
        try {
          lockFresh = Date.now() - fs.statSync(lockPath).mtimeMs < 10 * 60 * 1000;
        } catch (_) { /* no lock yet */ }
        if (!lockFresh) {
          try { fs.writeFileSync(lockPath, String(Date.now())); } catch (_) {}
          switchTo('room');
          await new Promise(r => setTimeout(r, 800));
          const msg = process.env.MUSE_MULTI_TEST_ROOM_TEXT || 'Tes ruang obrolan Muse Hub — balas singkat: siap.';
          const res = await roomSendMessage(msg, null);
          const t0 = Date.now();
          while (roomPending.size && Date.now() - t0 < 180000) {
            await new Promise(r => setTimeout(r, 2000));
          }
          await new Promise(r => setTimeout(r, 1200));
          try {
            fs.writeFileSync(out + '.room.json', JSON.stringify({
              send: res,
              pendingLeft: [...roomPending.keys()],
              entries: roomHistory.entries.slice(-16),
            }, null, 2));
          } catch (_) {}
        }
      }
      if (process.env.MUSE_MULTI_TEST_RELAY && accounts.length >= 2) {
        // Field test for the stage-2 relay: send ONE room message to a
        // single account (MUSE_MULTI_TEST_RELAY_FROM, default the
        // first account) whose text instructs it to reply mentioning
        // another account (MUSE_MULTI_TEST_RELAY_TO, default the
        // second). The relay must then deliver to that account on its
        // own and its reply must land in the same timeline. The
        // instruction text deliberately contains no literal @mention
        // of the target — an @name in the OUTGOING text would make
        // resolveTargets send the first message straight to the
        // target instead of the source account. Own lock file, same
        // anti-double-fire discipline as the room test.
        const lockPath = path.join(app.getPath('userData'), 'relay-test.lock');
        let lockFresh = false;
        try {
          lockFresh = Date.now() - fs.statSync(lockPath).mtimeMs < 10 * 60 * 1000;
        } catch (_) { /* no lock yet */ }
        if (!lockFresh) {
          try { fs.writeFileSync(lockPath, String(Date.now())); } catch (_) {}
          const from = accounts.find(a => a.name === process.env.MUSE_MULTI_TEST_RELAY_FROM) || accounts[0];
          const to = accounts.find(a => a.name === process.env.MUSE_MULTI_TEST_RELAY_TO && a.id !== from.id)
            || accounts.find(a => a.id !== from.id);
          switchTo('room');
          await new Promise(r => setTimeout(r, 800));
          const msg = process.env.MUSE_MULTI_TEST_RELAY_TEXT
            || ('Tes relay ruang obrolan Muse Hub — balas HANYA dengan pola ini: kata "Siap," lalu nama akun '
              + to.name + ' didahului tanda @, lalu kata "lanjutkan."');
          const res = await roomSendMessage(msg, [from.id]);
          // Wait for the whole chain to settle: pendings empty AND
          // no fan-out in flight, three polls in a row. A plain
          // pending-count wait is not enough — between the source
          // reply's capture and the relay send landing in the target
          // account there is a gap where no pending exists yet, and
          // quitting there cuts the relay mid-flight (field run 2,
          // 5 Dec: the relay entry was left 'pending' forever).
          const t0 = Date.now();
          let idlePolls = 0;
          while (Date.now() - t0 < 240000) {
            if (roomPending.size === 0 && !roomSendInFlight) {
              idlePolls += 1;
              if (idlePolls >= 3) break;
            } else {
              idlePolls = 0;
            }
            await new Promise(r => setTimeout(r, 2000));
          }
          await new Promise(r => setTimeout(r, 1500));
          try {
            fs.writeFileSync(out + '.relay.json', JSON.stringify({
              send: res,
              from: from.name,
              to: to.name,
              pendingLeft: [...roomPending.keys()],
              entries: roomHistory.entries.slice(-20),
            }, null, 2));
          } catch (_) {}
        }
      }
      if (process.env.MUSE_MULTI_TEST_URLWATCH && accounts.length) {
        // One-off diagnostic (v1.6.3 field work): watch what the
        // muse.ai page itself does around a real room send — URL,
        // location, links and buttons — so the dedicated-thread
        // design rests on the app's actual routing, not guesses.
        const lockPath = path.join(app.getPath('userData'), 'urlwatch-test.lock');
        let lockFresh = false;
        try { lockFresh = Date.now() - fs.statSync(lockPath).mtimeMs < 10 * 60 * 1000; } catch (_) {}
        if (!lockFresh) {
          try { fs.writeFileSync(lockPath, String(Date.now())); } catch (_) {}
          const R = { steps: {} };
          try {
            const acct = accounts.find(a => a.name === (process.env.MUSE_MULTI_TEST_URLWATCH_NAME || 'Piu')) || accounts[0];
            R.account = acct.name;
            loadAllAccounts();
            await new Promise(r => setTimeout(r, 25000));
            const view = views.get(acct.id);
            switchTo(acct.id);
            await new Promise(r => setTimeout(r, 3000));
            const dumpScript = `(function () {
              function vis(el) { return !!(el && (el.offsetParent || el.getClientRects().length)); }
              var anchors = [];
              var seen = {};
              document.querySelectorAll('a[href]').forEach(function (a) {
                var h = a.getAttribute('href') || '';
                if (seen[h]) return; seen[h] = 1;
                anchors.push({ href: h.slice(0, 120), text: (a.innerText || '').trim().slice(0, 40), visible: vis(a) });
              });
              var btns = [];
              var seenB = {};
              document.querySelectorAll('button, [role="button"]').forEach(function (b) {
                var l = (b.getAttribute('aria-label') || (b.innerText || '').trim().slice(0, 40) || '').trim();
                if (!l || seenB[l]) return; seenB[l] = 1;
                btns.push({ label: l, visible: vis(b) });
              });
              var feed = document.getElementById('hatch-chat-scroll');
              var feedText = feed ? (feed.innerText || '') : '';
              return {
                href: location.href,
                title: document.title,
                anchors: anchors.slice(0, 60),
                buttons: btns.slice(0, 80),
                feedChildren: feed ? feed.querySelectorAll('*').length : -1,
                feedHead: feedText.slice(0, 300),
                feedTail: feedText.slice(-500),
                feedHasWorkMarker: feedText.indexOf('Catatan kerja uji v163') >= 0,
                feedHasRoomText: feedText.indexOf('Tes ruang v163') >= 0,
                feedHasFreshText: feedText.indexOf('Tes ruang v163 sesudah') >= 0,
              };
            })()`;
            R.steps.before = await execInView(view, dumpScript);
            R.steps.urlBefore = view.webContents.getURL();
            const res = await roomSendMessage('Tes pantau URL v163 — balas singkat: terpantau.', [acct.id]);
            R.steps.send = res;
            const samples = [];
            for (let i = 0; i < 20; i++) {
              await new Promise(r => setTimeout(r, 3000));
              const href = await execInView(view, 'location.href');
              samples.push({ t: (i + 1) * 3, url: view.webContents.getURL(), href });
              if (roomPending.size === 0 && !roomSendInFlight && i > 4) break;
            }
            R.steps.samples = samples;
            R.steps.after = await execInView(view, dumpScript);
            R.steps.threadMarker = roomThreadsLib.threadUrlFor(roomThreads, acct.id);
            // Probe the "Chats" affordance: does it open a panel with
            // separately addressable side chats?
            const clickChats = await execInView(view, `(function () {
              var els = document.querySelectorAll('button, [role="button"]');
              for (var i = 0; i < els.length; i++) {
                var l = ((els[i].getAttribute('aria-label') || '') + ' ' + (els[i].innerText || '')).trim();
                if (l.indexOf('Chats') === 0) { els[i].click(); return { clicked: l.slice(0, 60) }; }
              }
              return { clicked: null };
            })()`);
            R.steps.chatsClick = clickChats;
            await new Promise(r => setTimeout(r, 3500));
            R.steps.chatsPanel = await execInView(view, dumpScript);
            R.steps.chatsPanelText = await execInView(view, `(document.body ? (document.body.innerText || '').slice(0, 1800) : null)`);
            const clickNew = await execInView(view, `(function () {
              var els = document.querySelectorAll('button, [role="button"], a');
              for (var i = 0; i < els.length; i++) {
                var l = ((els[i].getAttribute('aria-label') || '') + ' ' + (els[i].innerText || '')).trim();
                if (/new (side )?chat|side chat baru|chat baru/i.test(l)) { els[i].click(); return { clicked: l.slice(0, 60) }; }
              }
              return { clicked: null };
            })()`);
            R.steps.newChatClick = clickNew;
            if (clickNew && clickNew.clicked) {
              await new Promise(r => setTimeout(r, 3500));
              R.steps.afterNewChat = await execInView(view, dumpScript);
              R.steps.urlAfterNewChat = view.webContents.getURL();
            }
          } catch (e) {
            R.error = String(e && e.stack || e);
          }
          try { fs.writeFileSync(out + '.urlwatch.json', JSON.stringify(R, null, 2)); } catch (_) {}
          switchTo('room');
          await new Promise(r => setTimeout(r, 900));
        }
      }
      if (process.env.MUSE_MULTI_TEST_ROOM163 && accounts.length >= 2) {
        // Field test for v1.6.3 (dedicated room conversations). One
        // run proves four things against the REAL accounts:
        //  (1) a working chat is built directly in the source
        //      account's view, then a room message to that account —
        //      its reply must be captured while the account's view
        //      sits on a DIFFERENT conversation (the dedicated room
        //      thread), and the working chat, revisited afterwards,
        //      must contain none of the room text;
        //  (2) the reply lands in the room timeline;
        //  (3) the reply's @mention relays one hop to the target
        //      account and its reply is captured too;
        //  (4) after a full room clear, the next room send opens a
        //      FRESH dedicated conversation (a different URL).
        // Own lock file, same anti-double-fire discipline as the
        // other room hooks. All evidence goes to the .room163.json
        // sidecar; the generic capture photographs the room page.
        const lockPath = path.join(app.getPath('userData'), 'room163-test.lock');
        let lockFresh = false;
        try {
          lockFresh = Date.now() - fs.statSync(lockPath).mtimeMs < 10 * 60 * 1000;
        } catch (_) { /* no lock yet */ }
        if (!lockFresh) {
          try { fs.writeFileSync(lockPath, String(Date.now())); } catch (_) {}
          const R = { steps: {} };
          const settle = async (view, timeoutMs) => {
            let prev = null;
            const t0 = Date.now();
            for (;;) {
              const cur = await execInView(view, roomSend.buildFeedTextScript());
              if (typeof cur === 'string') {
                if (cur === prev) return cur;
                prev = cur;
              }
              if (Date.now() - t0 > timeoutMs) return prev || '';
              await new Promise(r => setTimeout(r, 1500));
            }
          };
          const waitChainIdle = async (timeoutMs) => {
            const t0 = Date.now();
            let idle = 0;
            while (Date.now() - t0 < timeoutMs) {
              if (roomPending.size === 0 && !roomSendInFlight) {
                idle += 1;
                if (idle >= 3) return true;
              } else idle = 0;
              await new Promise(r => setTimeout(r, 2000));
            }
            return false;
          };
          try {
            const from = accounts.find(a => a.name === (process.env.MUSE_MULTI_TEST_ROOM163_FROM || 'Piu')) || accounts[0];
            const to = accounts.find(a => a.name === (process.env.MUSE_MULTI_TEST_ROOM163_TO || 'Jojo') && a.id !== from.id)
              || accounts.find(a => a.id !== from.id);
            R.from = from.name;
            R.to = to.name;
            loadAllAccounts();
            await new Promise(r => setTimeout(r, 3000));
            const view = views.get(from.id);
            const wc = view.webContents;
            // (0) The "working chat": one direct send in the view,
            // NOT through the room path.
            await materializeHomeComposer(view);
            let probe = null;
            const pdl = Date.now() + 120000;
            let nudged = false;
            for (;;) {
              probe = await execInView(view, roomSend.buildComposerProbeScript());
              if (probe && probe.hasComposer && probe.composerVisible) break;
              if (Date.now() > pdl) break;
              if (!nudged && Date.now() > pdl - 80000) {
                nudged = true;
                await materializeHomeComposer(view);
              }
              await new Promise(r => setTimeout(r, 700));
            }
            R.steps.workProbe = probe;
            const workMarker = 'Catatan kerja uji v163 — abaikan, ini catatan internal. Balas singkat: oke kerja.';
            const workRes = await execInView(view, roomSend.buildSendScript(workMarker));
            R.steps.workSend = workRes;
            await settle(view, 150000);
            const workUrl = wc.getURL() || '';
            R.steps.workUrl = workUrl;
            R.steps.workIsThread = roomThreadsLib.isThreadUrl(workUrl, HOME_URL);
            // (1)+(2)+(3) Room message to the source account only;
            // the instruction text carries no literal @mention of
            // the target (same trick as the relay hook).
            switchTo('room');
            await new Promise(r => setTimeout(r, 800));
            const msg = 'Tes ruang v163 Muse Hub — balas HANYA dengan pola ini: kata "Siap," lalu nama akun '
              + to.name + ' didahului tanda @, lalu kata "lanjutkan."';
            const res = await roomSendMessage(msg, [from.id]);
            R.steps.roomSend = res;
            R.steps.chainIdle = await waitChainIdle(300000);
            const threadUrl = roomThreadsLib.threadUrlFor(roomThreads, from.id);
            R.steps.roomThreadUrl = threadUrl;
            R.steps.fromUrlAfter = views.get(from.id) ? views.get(from.id).webContents.getURL() : null;
            R.steps.threadDiffersFromWork = !!(threadUrl && workUrl && threadUrl !== workUrl);
            const relayEntry = roomHistory.entries.find(e => e.kind === 'out' && e.relay && e.relay.fromId === from.id);
            R.steps.relayEntry = relayEntry ? { round: relayEntry.relay.round, targets: relayEntry.targets.map(tg => ({ name: tg.name, status: tg.status })) } : null;
            R.steps.toThreadUrl = roomThreadsLib.threadUrlFor(roomThreads, to.id);
            R.steps.toReplied = roomHistory.entries.some(e => e.kind === 'in' && e.from === to.id);
            R.steps.fromReplied = roomHistory.entries.some(e => e.kind === 'in' && e.from === from.id);
            // (1b) Revisit the working chat: it must hold the work
            // exchange and none of the room text.
            wc.loadURL(workUrl);
            await waitViewLoaded(view, 20000);
            const workFeed = await settle(view, 60000);
            R.steps.workFeedHasMarker = workFeed.includes('Catatan kerja uji v163');
            R.steps.workFeedHasRoomText = workFeed.includes('Tes ruang v163');
            // (4) Clear everything, then one more room send: a fresh
            // dedicated conversation must appear.
            clearRoomData();
            R.steps.threadsAfterClear = roomThreadsLib.threadUrlFor(roomThreads, from.id);
            const res2 = await roomSendMessage('Tes ruang v163 sesudah riwayat dibersihkan — balas singkat: segar.', [from.id]);
            R.steps.freshSend = res2;
            R.steps.freshChainIdle = await waitChainIdle(240000);
            const freshUrl = roomThreadsLib.threadUrlFor(roomThreads, from.id);
            R.steps.freshThreadUrl = freshUrl;
            R.steps.freshDiffers = !!(freshUrl && threadUrl && freshUrl !== threadUrl);
            R.entries = roomHistory.entries.slice(-12);
          } catch (e) {
            R.error = String(e && e.stack || e);
          }
          try { fs.writeFileSync(out + '.room163.json', JSON.stringify(R, null, 2)); } catch (_) {}
          switchTo('room');
          await new Promise(r => setTimeout(r, 900));
        }
      }
      if (process.env.MUSE_MULTI_TEST_LASTOPEN && accounts.length) {
        switchTo(accounts[0].id); // stamps lastOpenedAt on the first account
        await new Promise(r => setTimeout(r, 600));
        switchTo('home'); // back to Beranda so the card label shows in the capture
        await new Promise(r => setTimeout(r, 600));
      }
      if (process.env.MUSE_MULTI_TEST_RENAME && activeId !== 'home') {
        win.webContents.send('accounts:rename-request', activeId);
        await new Promise(r => setTimeout(r, 800));
      }
      if (process.env.MUSE_MULTI_TEST_HUB) {
        // Smoke hook for the v1.6.4 panels: open the requested panel
        // ('stock' or 'skills') and record what the data layer sees,
        // so the capture proves the panel rendered the pushed export.
        // v1.7 values: 'board:<id>' opens the boards page and clicks
        // that board's nav anchor in the shell; 'settings' opens
        // Pengaturan (the meta editor + data source panels live
        // there).
        const hubEnv = process.env.MUSE_MULTI_TEST_HUB;
        const boardTarget = hubEnv.startsWith('board:') ? hubEnv.slice('board:'.length) : null;
        const target = hubEnv === 'skills' ? 'skills' : hubEnv === 'settings' ? 'settings' : 'stock';
        switchTo(target);
        await new Promise(r => setTimeout(r, 1500));
        if (hubEnv === 'settings') {
          // Bring the v1.7 panels (data source + meta editor) into
          // the capture — they sit below the update panels.
          try {
            await win.webContents.executeJavaScript(
              '(() => { const n = document.getElementById(\'metaEditorList\'); if (n) { n.scrollIntoView({ block: \'center\' }); return true; } return false; })()',
            );
          } catch (_) {}
          await new Promise(r => setTimeout(r, 700));
        }
        if (boardTarget) {
          try {
            await win.webContents.executeJavaScript(
              '(() => { const a = document.querySelector(\'[data-board="' + boardTarget + '"]\'); if (a) { a.click(); return true; } return false; })()',
            );
          } catch (_) {}
          await new Promise(r => setTimeout(r, 1200));
        }
        try {
          const hs = readHubState();
          fs.writeFileSync(out + '.hub.json', JSON.stringify({
            panel: target,
            board: boardTarget,
            hasData: !!hs.data,
            exported_at: hs.data ? hs.data.exported_at : null,
            summary: hs.data ? hubDataLib.summarize(hs.data) : null,
            skillTotal: hs.data ? hs.data.skills.total : null,
            pending: Object.keys(hs.pending).length,
            boards: hs.data ? hs.data.boards.map(b => ({
              id: b.id, awaiting: b.awaiting.length,
              groups: b.groups.length,
              items: b.groups.reduce((n, g) => n + g.items.length, 0),
            })) : [],
            source: hs.source,
          }, null, 2));
        } catch (_) {}
      }
      const shell = await win.webContents.capturePage();
      fs.writeFileSync(out.replace(/\.png$/, '-shell.png'), shell.toPNG());
      const active = views.get(activeId);
      if (active) {
        const img = await active.webContents.capturePage();
        fs.writeFileSync(out, img.toPNG());
      }
    } catch (e) {
      try { fs.writeFileSync(out + '.err.txt', String(e)); } catch (_) {}
    }
    app.quit();
  };
  setTimeout(grab, 3000);
  setTimeout(grab, 30000); // hard fallback
}

app.whenReady().then(() => {
  loadAccounts();
  loadStats();
  loadTokenCache();
  loadRoomHistory();
  loadRoomThreads();
  loadBroadcastHistory();
  loadWakeAll();
  loadDownloadLog();
  loadPrefs();

  ipcMain.handle('accounts:switch', (_e, id) => switchTo(id));
  ipcMain.handle('accounts:load-all', () => loadAllAccounts());
  ipcMain.handle('accounts:reorder', (_e, ids) => reorderAccounts(ids));
  ipcMain.handle('accounts:add', () => addAccount());
  ipcMain.handle('accounts:remove-confirm', async (_e, id) => {
    const acct = accounts.find(a => a.id === id);
    if (acct && (await confirmRemove(acct))) await removeAccount(id);
  });
  ipcMain.handle('accounts:rename', (_e, id, name) => {
    const acct = accounts.find(a => a.id === id);
    const clean = String(name || '').trim().slice(0, 40);
    if (acct && clean) {
      acct.name = clean;
      saveAccounts();
      sendState();
    }
  });
  ipcMain.on('accounts:context-menu', (_e, id) => showContextMenu(id));
  ipcMain.on('ui:busy', (_e, on) => setUiBusy(on === true));
  ipcMain.handle('prefs:set-dark', (_e, on) => setDarkMode(on === true));
  ipcMain.handle('prefs:set-lang', (_e, next) => setLang(next));
  ipcMain.handle('prefs:set-wallpaper', (_e, next) => setWallpaper(next));
  ipcMain.handle('prefs:set-tampilan', (_e, next) => setTampilanDaftar(next));
  ipcMain.handle('prefs:pick-wallpaper', () => pickWallpaper());
  ipcMain.handle('prefs:clear-wallpaper', () => clearWallpaper());
  ipcMain.handle('accounts:pick-avatar', (_e, id) => pickAvatar(id));
  ipcMain.handle('accounts:scrape-avatar', (_e, id) => scrapeAvatar(id));
  ipcMain.handle('accounts:toggle-mute', (_e, id) => {
    const acct = accounts.find(a => a.id === id);
    if (!acct) return false;
    acct.muted = !acct.muted;
    saveAccounts();
    sendState();
    return acct.muted;
  });
  ipcMain.handle('accounts:open-external', (_e, id) => {
    const url = lastUrls.get(id) || HOME_URL;
    if (typeof url === 'string' && /^https?:\/\//i.test(url)) {
      shell.openExternal(url);
      return true;
    }
    return false;
  });
  ipcMain.on('badge:set', (_e, pngDataUrl) => {
    if (!win || win.isDestroyed()) return;
    if (!pngDataUrl) {
      try { win.setOverlayIcon(null); } catch (_) {}
      return;
    }
    try {
      const img = nativeImage.createFromDataURL(String(pngDataUrl));
      if (!img.isEmpty()) {
        const total = statsTotals().unreadTotal;
        win.setOverlayIcon(img, i18n.translate(lang, 'unreadTitle', { n: total > 99 ? '99+' : total }));
      }
    } catch (_) { /* overlay is cosmetic; never let it break the app */ }
  });
  ipcMain.handle('tokens:refresh', async () => {
    await refreshAllTokens({ force: true });
    return { ok: true };
  });
  ipcMain.handle('room:send', (_e, payload) => roomSendMessage(
    payload && payload.text,
    payload && payload.selected
  ));
  // Cooperative cancel of the in-flight room fan-out: the send already
  // running finishes; the accounts not yet attempted are marked
  // 'cancelled' by the fan-out loop itself.
  ipcMain.handle('room:cancel', () => {
    roomCancelRequested = true;
    return true;
  });
  // Broadcast ke semua akun (Task 2): kirim sebagai chat baru per
  // akun, sekuensial, dengan progres + batal kooperatif (sisa target
  // dicatat 'dibatalkan' oleh jalankanBroadcast).
  ipcMain.handle('broadcast:send', (_e, payload) => jalankanBroadcast(
    payload && payload.text,
    payload && payload.selected
  ));
  ipcMain.handle('broadcast:cancel', () => {
    broadcastCancelRequested = true;
    return true;
  });
  // Bangunkan Semua (Task 5): satu notifikasi sistem per akun login,
  // kliknya membuka akun itu; cooldown 5 menit, lastAt di wake-all.json.
  ipcMain.handle('wake-all:send', () => bangunkanSemua());
  // Clear the whole room: native confirmation first (same pattern as
  // account removal), then the timeline and room-history.json are
  // emptied, and the dedicated-thread markers are reset (v1.6.3) so
  // the next send opens a fresh room conversation in every account.
  // Working chats in the account sessions are NOT touched.
  ipcMain.handle('room:clear', async () => {
    const res = await dialog.showMessageBox(win, {
      type: 'warning',
      buttons: [i18n.translate(lang, 'dlgCancel'), i18n.translate(lang, 'roomClearBtn')],
      defaultId: 0,
      cancelId: 0,
      title: i18n.translate(lang, 'roomClearBtn'),
      message: i18n.translate(lang, 'roomClearMsg'),
      detail: i18n.translate(lang, 'roomClearDetail'),
    });
    if (res.response !== 1) return false;
    clearRoomData();
    return true;
  });
  // Export the room history as a Markdown file (v1.6.3): the wording
  // comes from the interface dictionary, the rendering is the pure
  // lib/room-chat.js exportMarkdown, and the destination is the
  // Owner's pick in the native save dialog.
  ipcMain.handle('room:export', async () => {
    const md = roomChat.exportMarkdown(roomHistory.entries, {
      title: i18n.translate(lang, 'roomExportTitle'),
      you: i18n.translate(lang, 'roomYou'),
      relay: i18n.translate(lang, 'roomRelayTag'),
      round: i18n.translate(lang, 'roomRelayRound'),
      chainDone: i18n.translate(lang, 'roomChainDone'),
    });
    const stamp = todayStr();
    const res = await dialog.showSaveDialog(win, {
      defaultPath: 'ruang-obrolan-' + stamp + '.md',
      filters: [{ name: 'Markdown', extensions: ['md'] }],
    });
    if (res.canceled || !res.filePath) return { ok: false, reason: 'cancelled' };
    try {
      fs.writeFileSync(res.filePath, md);
      return { ok: true };
    } catch (_) {
      return { ok: false, reason: 'error' };
    }
  });
  // Hub data panels (v1.6.4): the shell reads the newest pushed
  // export and records ACC decisions into the outbox (see the hub
  // helpers above). Reading is a plain file read — no network.
  ipcMain.handle('hub:get', () => readHubState());
  ipcMain.handle('hub:decide', (_e, payload) => {
    // v1.7 generic shape: { boardId, itemId, decision }. The v1.6.4
    // shape ({ videoId, decision }) is still accepted and mapped
    // onto the stock board, so nothing that recorded decisions the
    // old way breaks.
    if (payload && typeof payload.boardId === 'string' && typeof payload.itemId === 'string'
      && typeof payload.decision === 'string') {
      return appendBoardDecision(payload.boardId, payload.itemId, payload.decision);
    }
    const videoId = payload && Number(payload.videoId);
    const decision = payload && payload.decision;
    if (!Number.isFinite(videoId) || !hubDataLib.DECISIONS.includes(decision)) {
      return { ok: false, reason: 'invalid' };
    }
    return appendBoardDecision(hubDataLib.STOCK_BOARD_ID, 'v' + videoId, decision);
  });
  // v1.7 data source: pick another hub-data.json for the boards to
  // read. The candidate file must parse as hub data before it is
  // accepted — a wrong pick can never blank the panels silently.
  ipcMain.handle('hub:pick-source', async () => {
    const res = await dialog.showOpenDialog(win, {
      properties: ['openFile'],
      filters: [{ name: 'JSON', extensions: ['json'] }],
    });
    if (res.canceled || !res.filePaths || !res.filePaths.length) return { ok: false, reason: 'cancelled' };
    const picked = res.filePaths[0];
    let parsed = null;
    try { parsed = hubDataLib.parseHubData(fs.readFileSync(picked, 'utf8')); } catch (_) { parsed = null; }
    if (!parsed) return { ok: false, reason: 'invalid-file' };
    hubDataCustomPath = picked;
    savePrefs();
    sendState();
    return { ok: true, path: picked, isDefault: false };
  });
  ipcMain.handle('hub:reset-source', () => {
    hubDataCustomPath = null;
    savePrefs();
    sendState();
    return { ok: true, path: hubDataPath(), isDefault: true };
  });
  // v1.7 division label / accent editor. Overrides are keyed by the
  // account NAME (the identity the meta map uses), validated through
  // the same cleaner that parses the stored file.
  ipcMain.handle('meta:set', (_e, payload) => {
    const acct = accounts.find(a => a.id === (payload && payload.accountId));
    if (!acct) return { ok: false, reason: 'not-found' };
    const clean = accountMeta.cleanOverride({ role: payload.role, accent: payload.accent });
    if (!clean) return { ok: false, reason: 'invalid' };
    const key = String(acct.name || '').trim().toLowerCase();
    metaOverrides = { ...metaOverrides, [key]: clean };
    saveMetaOverrides();
    sendState();
    return { ok: true };
  });
  ipcMain.handle('meta:reset', (_e, payload) => {
    const acct = accounts.find(a => a.id === (payload && payload.accountId));
    if (!acct) return { ok: false, reason: 'not-found' };
    const key = String(acct.name || '').trim().toLowerCase();
    if (metaOverrides[key]) {
      const next = { ...metaOverrides };
      delete next[key];
      metaOverrides = next;
      saveMetaOverrides();
    }
    sendState();
    return { ok: true };
  });
  // External links from the settings page: https only, and only the
  // handful of hosts the shell itself names. Anything else is refused.
  ipcMain.handle('app:open-url', (_e, url) => {
    try {
      const u = new URL(String(url || ''));
      const allowed = new Set(['instagram.com', 'www.instagram.com', 'threads.com', 'www.threads.com', 'tiktok.com', 'www.tiktok.com', 'github.com']);
      if (u.protocol === 'https:' && allowed.has(u.hostname)) {
        shell.openExternal(u.href);
        return true;
      }
    } catch (_) { /* malformed URL: refuse */ }
    return false;
  });
  ipcMain.handle('update:check', () => runUpdateCheck());
  ipcMain.handle('update:open', () => {
    if (updateInfo && typeof updateInfo.url === 'string' && updateInfo.url.startsWith('https://')) {
      shell.openExternal(updateInfo.url);
      return true;
    }
    return false;
  });
  ipcMain.handle('nav', (_e, action) => {
    const view = views.get(activeId);
    if (!view) return;
    const wc = view.webContents;
    if (action === 'back' && wc.navigationHistory.canGoBack()) wc.navigationHistory.goBack();
    if (action === 'forward' && wc.navigationHistory.canGoForward()) wc.navigationHistory.goForward();
    if (action === 'reload') wc.reload();
    if (action === 'home') wc.loadURL(HOME_URL);
  });

  createWindow();

  // Token quotas: first refresh of the run, in the background (accounts
  // without a live login simply stay "belum dimuat").
  refreshAllTokens();

  // Reply-finish polling (see pollReplies): main-process timers are not
  // subject to page throttling, so this keeps its cadence whatever the
  // views' visibility.
  setInterval(pollReplies, REPLY_POLL_MS);

  // Automatic update check: at most once per 24 hours, and only when a
  // release repository is configured (shipped empty = fully silent).
  if (updater.RELEASE_REPO) {
    const cache = loadUpdateCache();
    if (cache.latest && updater.isUpdateAvailable(cache.latest, APP_VERSION) && cache.url) {
      updateInfo = { version: cache.latest, url: cache.url };
    }
    if (updater.shouldAutoCheck(cache.lastCheckAt || 0, Date.now())) {
      runUpdateCheck().catch(() => {});
    }
  }
});

app.on('window-all-closed', () => app.quit());
