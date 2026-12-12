'use strict';
// Unit tests for Muse Multi v1.5.0 pure logic. Run: npm test (node --test tests/)
const test = require('node:test');
const assert = require('node:assert/strict');

const { createReplyDetector, truncateSnippet } = require('../lib/reply-detector');
const { createReplyGuard } = require('../lib/reply-guard');
const { createReplyMonitor } = require('../lib/reply-monitor');
const { buildSnapshotScript } = require('../lib/reply-inject');
const stats = require('../lib/reply-stats');
const updater = require('../lib/updater');
const badge = require('../lib/badge');
const { tambahUnduhan, buatEntriUnduhan, parseLogUnduhan, MAKS_LOG_UNDUHAN } = require('../lib/download-log');

// ---------- reply-detector ----------

test('detector: stop button appears then disappears => exactly one finished', () => {
  const d = createReplyDetector();
  const events = [
    d.observe({ stopPresent: true, textLength: 100 }),
    d.observe({ stopPresent: true, textLength: 300 }),
    d.observe({ stopPresent: false, textLength: 500 }),
    d.observe({ stopPresent: false, textLength: 500 }),
  ];
  assert.deepEqual(events, [null, null, 'finished', null]);
});

test('detector: growth without stop button starts, stability finishes', () => {
  const d = createReplyDetector();
  const seq = [
    { stopPresent: false, textLength: 100 },
    { stopPresent: false, textLength: 200 }, // grew >20, streak 1
    { stopPresent: false, textLength: 320 }, // grew >20, streak 2
    { stopPresent: false, textLength: 450 }, // grew >20, streak 3 => answering
    { stopPresent: false, textLength: 450 }, // stable 1
    { stopPresent: false, textLength: 450 }, // stable 2
    { stopPresent: false, textLength: 450 }, // stable 3 => finished
  ];
  const events = seq.map(s => d.observe(s));
  assert.deepEqual(events, [null, null, null, null, null, null, 'finished']);
});

test('detector: stuck stop button — growth then 3 stable samples finishes (hidden view)', () => {
  // Field scenario (3 Dec, fase 1 + Momo probe): in a hidden view the
  // composer Stop button can stay rendered long after the reply text is
  // complete. The finish must come from text stability, not from waiting
  // for the button to disappear.
  const d = createReplyDetector();
  const seq = [
    { stopPresent: true, textLength: 1000 }, // stop seen => answering
    { stopPresent: true, textLength: 1080 }, // reply text lands/grows
    { stopPresent: true, textLength: 1080 }, // stable 1 (stop still stuck)
    { stopPresent: true, textLength: 1080 }, // stable 2
    { stopPresent: true, textLength: 1080 }, // stable 3 => finished
    { stopPresent: true, textLength: 1080 }, // must not fire twice
  ];
  const events = seq.map(s => d.observe(s));
  assert.deepEqual(events, [null, null, null, null, 'finished', null]);
});

test('detector: stop with a long pre-stream pause does not finish before any growth', () => {
  // The Stop button can precede the first token by seconds (agent
  // latency). Stability may only count once text has actually grown
  // during this episode, or that pause becomes a phantom finish.
  const d = createReplyDetector();
  const seq = [
    { stopPresent: true, textLength: 500 },
    { stopPresent: true, textLength: 500 },
    { stopPresent: true, textLength: 500 },
    { stopPresent: true, textLength: 500 },
    { stopPresent: true, textLength: 700 }, // streaming starts
    { stopPresent: true, textLength: 900 },
    { stopPresent: false, textLength: 900 }, // stop gone => finished
  ];
  const events = seq.map(s => d.observe(s));
  assert.deepEqual(events, [null, null, null, null, null, null, 'finished']);
});

test('detector: a mid-stream plateau of 2 stable samples does not finish', () => {
  const d = createReplyDetector();
  const seq = [
    { stopPresent: true, textLength: 100 },
    { stopPresent: true, textLength: 300 }, // growing
    { stopPresent: true, textLength: 300 }, // plateau 1
    { stopPresent: true, textLength: 300 }, // plateau 2 — must NOT finish
    { stopPresent: true, textLength: 600 }, // growth resumes, streak resets
    { stopPresent: false, textLength: 800 }, // stop gone => finished
  ];
  const events = seq.map(s => d.observe(s));
  assert.deepEqual(events, [null, null, null, null, null, 'finished']);
});

test('detector: a prompt burst (2 growing samples) never counts as a reply', () => {
  // The user's own prompt landing in <main> grows the text briefly; that
  // must not start the growth fallback, or the latency pause after it
  // would be misread as a finished reply (review finding I-4).
  const d = createReplyDetector();
  const seq = [
    { stopPresent: false, textLength: 100 },
    { stopPresent: false, textLength: 260 }, // prompt renders, streak 1
    { stopPresent: false, textLength: 340 }, // prompt finishes rendering, streak 2
    { stopPresent: false, textLength: 340 }, // latency: stable
    { stopPresent: false, textLength: 340 }, // latency: stable
    { stopPresent: false, textLength: 340 },
  ];
  const events = seq.map(s => d.observe(s));
  assert.deepEqual(events, [null, null, null, null, null, null]);
  // ...and the real reply afterwards (via the Stop button) still counts once.
  assert.equal(d.observe({ stopPresent: true, textLength: 400 }), null);
  assert.equal(d.observe({ stopPresent: false, textLength: 700 }), 'finished');
});

test('detector: static page never emits finished', () => {
  const d = createReplyDetector();
  for (let i = 0; i < 6; i++) {
    assert.equal(d.observe({ stopPresent: false, textLength: 100 }), null);
  }
});

test('detector: stop held down the whole time never finishes early', () => {
  const d = createReplyDetector();
  assert.equal(d.observe({ stopPresent: true, textLength: 100 }), null);
  assert.equal(d.observe({ stopPresent: true, textLength: 100 }), null);
  assert.equal(d.observe({ stopPresent: true, textLength: 100 }), null);
});

test('detector: a second reply can be detected after the first finishes', () => {
  const d = createReplyDetector();
  d.observe({ stopPresent: true, textLength: 10 });
  assert.equal(d.observe({ stopPresent: false, textLength: 50 }), 'finished');
  d.observe({ stopPresent: true, textLength: 60 });
  assert.equal(d.observe({ stopPresent: false, textLength: 90 }), 'finished');
});

test('truncateSnippet collapses whitespace and caps at 140 chars', () => {
  assert.equal(truncateSnippet('  halo\n\n  dunia  '), 'halo dunia');
  const long = 'x'.repeat(300);
  assert.equal(truncateSnippet(long).length, 140);
  assert.equal(truncateSnippet(''), '');
  assert.equal(truncateSnippet(null), '');
});

// ---------- reply-guard (review finding I-1) ----------

test('guard: accepts a first event from the app origin', () => {
  const g = createReplyGuard({ cooldownMs: 3000 });
  assert.equal(g.accept('a1', 'https://muse.ai/chat/1', 'https://muse.ai', 1000), true);
});

test('guard: rejects events while the tab shows another origin', () => {
  const g = createReplyGuard({ cooldownMs: 3000 });
  assert.equal(g.accept('a1', 'https://evil.example/phish', 'https://muse.ai', 1000), false);
  assert.equal(g.accept('a1', '', 'https://muse.ai', 1000), false);
});

test('guard: cooldown blocks a rapid repeat for the same account only', () => {
  const g = createReplyGuard({ cooldownMs: 3000 });
  assert.equal(g.accept('a1', 'https://muse.ai/chat/1', 'https://muse.ai', 1000), true);
  assert.equal(g.accept('a1', 'https://muse.ai/chat/1', 'https://muse.ai', 2000), false); // 1s later: spam
  assert.equal(g.accept('a2', 'https://muse.ai/chat/9', 'https://muse.ai', 2000), true); // other account unaffected
  assert.equal(g.accept('a1', 'https://muse.ai/chat/1', 'https://muse.ai', 4500), true); // after cooldown
});

// ---------- reply-stats ----------

test('stats: reply while not viewing increments unread and repliesToday', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false);
  stats.recordReply(s, 'a1', false);
  assert.equal(s.accounts.a1.unread, 2);
  assert.equal(s.accounts.a1.repliesToday, 2);
});

test('stats: reply while viewing increments repliesToday only', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', true);
  assert.equal(s.accounts.a1.unread, 0);
  assert.equal(s.accounts.a1.repliesToday, 1);
});

test('stats: markOpened zeroes unread but keeps repliesToday', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false);
  stats.markOpened(s, 'a1');
  assert.equal(s.accounts.a1.unread, 0);
  assert.equal(s.accounts.a1.repliesToday, 1);
});

test('stats: day rollover resets repliesToday, keeps unread', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false);
  const rolled = stats.rolloverIfNeeded(s, '2026-12-04');
  assert.equal(rolled, true);
  assert.equal(s.date, '2026-12-04');
  assert.equal(s.accounts.a1.repliesToday, 0);
  assert.equal(s.accounts.a1.unread, 1);
  assert.equal(stats.rolloverIfNeeded(s, '2026-12-04'), false);
});

test('stats: totals exclude muted accounts from unread total only', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false);
  stats.recordReply(s, 'a2', false);
  stats.recordReply(s, 'a2', false);
  const t = stats.totals(s, [{ id: 'a1', muted: false }, { id: 'a2', muted: true }]);
  assert.equal(t.unreadTotal, 1); // unmuted only (badge number)
  assert.equal(t.unreadAll, 3);
  assert.equal(t.repliesToday, 3);
});

// ---------- activity-history (Task 15: grafik aktivitas 7 hari) ----------
// Grafik menghitung BALASAN per hari (recordReply), bukan sesi dibuka
// (markOpened) — itu tugas lain bila Owner memintanya.

test('activity-history: 7 batang berakhir hari ini, hari kosong 0', () => {
  const { tujuhBatang } = require('../lib/activity-history');
  const h = { '2026-12-01': 3, '2026-12-07': 1 };
  const bars = tujuhBatang(h, '2026-12-07');
  assert.equal(bars.length, 7);
  // Koreksi dari brief: 7 batang berakhir 7 Des = 1–7 Des, jadi batang
  // pertama (1 Des) bernilai 3 — bukan 0. Hari kosong yang benar-benar
  // 0 adalah batang kedua (2 Des, tidak ada di history).
  assert.equal(bars[0].value, 3);
  assert.equal(bars[1].value, 0);
  assert.equal(bars[6].value, 1);
});

test('activity-history: label hari dilewatkan dari pemanggil supaya lib tetap murni', () => {
  const { tujuhBatang } = require('../lib/activity-history');
  const seen = [];
  const bars = tujuhBatang({ '2026-12-07': 2 }, '2026-12-07', (d) => { seen.push(d); return 'Lbl-' + d.slice(8); });
  assert.equal(bars.length, 7);
  assert.equal(bars[6].label, 'Lbl-07');
  assert.equal(bars[6].value, 2);
  assert.deepEqual(seen, ['2026-12-01', '2026-12-02', '2026-12-03', '2026-12-04', '2026-12-05', '2026-12-06', '2026-12-07']);
});

test('activity-history: tambahHari menambah satu hari tanpa mengubah objek asal', () => {
  const { tambahHari } = require('../lib/activity-history');
  const h = { '2026-12-03': 2 };
  const next = tambahHari(h, '2026-12-03');
  assert.equal(next['2026-12-03'], 3);
  assert.equal(h['2026-12-03'], 2); // asal tidak berubah
  assert.equal(tambahHari(h, '2026-12-04')['2026-12-04'], 1);
});

test('stats: recordReply menambah harian pada tanggal dari nowMs', () => {
  const s = stats.emptyStats('2026-12-03');
  assert.deepEqual(s.harian, {});
  // nowMs lokal 3 Des 2026 10:00 (bulan 11 = Desember) — tanggal diambil
  // dari nowMs, bukan dari jam sistem di dalam lib.
  const pagi = new Date(2026, 11, 3, 10, 0, 0).getTime();
  stats.recordReply(s, 'a1', false, pagi);
  stats.recordReply(s, 'a1', true, pagi);
  assert.equal(s.harian['2026-12-03'], 2);
});

test('stats: recordReply tanpa nowMs tidak menyentuh harian', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false);
  assert.deepEqual(s.harian, {});
});

test('stats: harian bertahan melewati rollover, hari baru menumpuk terpisah', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false, new Date(2026, 11, 3, 10, 0, 0).getTime());
  assert.equal(stats.rolloverIfNeeded(s, '2026-12-04'), true);
  assert.equal(s.accounts.a1.repliesToday, 0); // harian ini direset
  assert.equal(s.harian['2026-12-03'], 1); // tapi riwayat harinya tetap
  stats.recordReply(s, 'a1', false, new Date(2026, 11, 4, 9, 0, 0).getTime());
  assert.equal(s.harian['2026-12-04'], 1);
  assert.equal(s.harian['2026-12-03'], 1);
});

test('activity7: kartu ada di Beranda dan string ID/EN lengkap', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('id="activityBars"'), 'wadah batang ada di Beranda');
  assert.ok(html.includes('data-i18n="activity7Title"'), 'judul kartu memakai data-i18n');
  assert.ok(html.includes('data-i18n="activity7Hint"'), 'penjelas kartu memakai data-i18n');
  const dict = require('../lib/i18n-dict');
  for (const k of ['activity7Title', 'activity7Hint', 'daySun', 'dayMon', 'dayTue', 'dayWed', 'dayThu', 'dayFri', 'daySat']) {
    assert.ok(typeof dict.id[k] === 'string' && dict.id[k].length > 0, 'ID ' + k);
    assert.ok(typeof dict.en[k] === 'string' && dict.en[k].length > 0, 'EN ' + k);
  }
});

// ---------- updater ----------

test('updater: normalizeVersion strips v prefix and dash suffix', () => {
  assert.equal(updater.normalizeVersion('v1.5.0-windows'), '1.5.0');
  assert.equal(updater.normalizeVersion('1.5.0'), '1.5.0');
  assert.equal(updater.normalizeVersion('V2.0'), '2.0');
  assert.equal(updater.normalizeVersion('bukan-versi'), null);
  assert.equal(updater.normalizeVersion(''), null);
  assert.equal(updater.normalizeVersion(null), null);
});

test('updater: compareVersions compares numeric segments', () => {
  assert.equal(updater.compareVersions('1.5.0', '1.5.0'), 0);
  assert.equal(updater.compareVersions('1.10.0', '1.9.9'), 1);
  assert.equal(updater.compareVersions('1.4.1', '1.5.0'), -1);
  assert.equal(updater.compareVersions('2.0', '2.0.0'), 0);
});

test('updater: isUpdateAvailable only when latest is strictly newer', () => {
  assert.equal(updater.isUpdateAvailable('v1.6.0', '1.5.0'), true);
  assert.equal(updater.isUpdateAvailable('v1.5.0', '1.5.0'), false);
  assert.equal(updater.isUpdateAvailable('v1.4.0', '1.5.0'), false);
  assert.equal(updater.isUpdateAvailable('sampah', '1.5.0'), false);
});

test('updater: pickAssetUrl prefers exe, then zip, then release page', () => {
  const rel = {
    html_url: 'https://github.com/x/y/releases/tag/v1',
    assets: [
      { name: 'app.zip', browser_download_url: 'https://example.com/app.zip' },
      { name: 'app.exe', browser_download_url: 'https://example.com/app.exe' },
    ],
  };
  assert.equal(updater.pickAssetUrl(rel), 'https://example.com/app.exe');
  const zipOnly = { html_url: 'https://github.com/x/y/releases/tag/v1', assets: [{ name: 'a.zip', browser_download_url: 'https://example.com/a.zip' }] };
  assert.equal(updater.pickAssetUrl(zipOnly), 'https://example.com/a.zip');
  const none = { html_url: 'https://github.com/x/y/releases/tag/v1', assets: [] };
  assert.equal(updater.pickAssetUrl(none), 'https://github.com/x/y/releases/tag/v1');
});

test('updater: shouldAutoCheck respects the 24h cache window', () => {
  const now = Date.parse('2026-12-04T00:00:00Z');
  assert.equal(updater.shouldAutoCheck(0, now), true);
  assert.equal(updater.shouldAutoCheck(now - 23 * 3600 * 1000, now), false);
  assert.equal(updater.shouldAutoCheck(now - 25 * 3600 * 1000, now), true);
});

test('updater: checkForUpdate is disabled and silent when repo is empty', async () => {
  const res = await updater.checkForUpdate({ repo: '', currentVersion: '1.5.0', fetchFn: async () => { throw new Error('must not be called'); } });
  assert.equal(res.status, 'disabled');
});

test('updater: checkForUpdate reports available with download url', async () => {
  const fetchFn = async () => ({
    ok: true,
    json: async () => ({
      tag_name: 'v1.6.0',
      html_url: 'https://github.com/x/y/releases/tag/v1.6.0',
      assets: [{ name: 'MuseMulti.exe', browser_download_url: 'https://example.com/mm.exe' }],
    }),
  });
  const res = await updater.checkForUpdate({ repo: 'x/y', currentVersion: '1.5.0', fetchFn });
  assert.equal(res.status, 'available');
  assert.equal(res.latest, '1.6.0');
  assert.equal(res.url, 'https://example.com/mm.exe');
});

test('updater: checkForUpdate stays silent on network error', async () => {
  const res = await updater.checkForUpdate({ repo: 'x/y', currentVersion: '1.5.0', fetchFn: async () => { throw new Error('offline'); } });
  assert.equal(res.status, 'error');
});

test('updater: checkForUpdate reports current when the latest release is not newer', async () => {
  const fetchFn = async () => ({
    ok: true,
    json: async () => ({ tag_name: 'v1.5.6', html_url: 'https://github.com/x/y/releases/tag/v1.5.6', assets: [] }),
  });
  const same = await updater.checkForUpdate({ repo: 'x/y', currentVersion: '1.5.6', fetchFn });
  assert.equal(same.status, 'current');
  assert.equal(same.latest, '1.5.6');
  const older = await updater.checkForUpdate({ repo: 'x/y', currentVersion: '1.6.0', fetchFn });
  assert.equal(older.status, 'current');
});

test('updater: checkForUpdate reports error on a non-OK response and on a tag-less payload', async () => {
  const notOk = await updater.checkForUpdate({ repo: 'x/y', currentVersion: '1.5.0', fetchFn: async () => ({ ok: false, status: 503, json: async () => ({}) }) });
  assert.equal(notOk.status, 'error');
  const noTag = await updater.checkForUpdate({ repo: 'x/y', currentVersion: '1.5.0', fetchFn: async () => ({ ok: true, json: async () => ({}) }) });
  assert.equal(noTag.status, 'error');
});

// ---------- badge ----------

test('badge: label is null at zero, plain number, 99+ above 99', () => {
  assert.equal(badge.badgeLabel(0), null);
  assert.equal(badge.badgeLabel(-3), null);
  assert.equal(badge.badgeLabel(5), '5');
  assert.equal(badge.badgeLabel(99), '99');
  assert.equal(badge.badgeLabel(120), '99+');
});

test('badge: svg contains the label, null at zero', () => {
  assert.equal(badge.badgeSvg(0), null);
  const svg = badge.badgeSvg(7);
  assert.ok(svg.includes('<svg'));
  assert.ok(svg.includes('>7<'));
  assert.ok(badge.badgeSvg(250).includes('>99+<'));
});

// ---------- activity-order (shell rework, Owner decision 3 Dec 19:04) ----------

const activityOrder = require('../lib/activity-order');
const A = (id, lastActivityAt) => ({ id, lastActivityAt });

test('order: no activity anywhere keeps the existing order', () => {
  const list = [A('a', null), A('b', null), A('c', null)];
  assert.deepEqual(activityOrder.sortAccounts(list).map(x => x.id), ['a', 'b', 'c']);
});

test('order: the account with the latest activity floats to the top', () => {
  const list = [A('a', 100), A('b', 300), A('c', 200)];
  assert.deepEqual(activityOrder.sortAccounts(list).map(x => x.id), ['b', 'c', 'a']);
});

test('order: accounts without activity sink below active ones, keeping add order', () => {
  const list = [A('new1', null), A('a', 100), A('new2', null), A('b', 200)];
  assert.deepEqual(activityOrder.sortAccounts(list).map(x => x.id), ['b', 'a', 'new1', 'new2']);
});

test('order: equal timestamps keep their previous relative order (stable)', () => {
  const list = [A('a', 100), A('b', 100), A('c', 50)];
  assert.deepEqual(activityOrder.sortAccounts(list).map(x => x.id), ['a', 'b', 'c']);
});

test('order: missing/invalid timestamps count as no activity', () => {
  const list = [{ id: 'x' }, { id: 'y', lastActivityAt: 'kemarin' }, A('z', 10)];
  assert.deepEqual(activityOrder.sortAccounts(list).map(x => x.id), ['z', 'x', 'y']);
});

test('order: recordActivity stamps the account and moves it to the top without mutating input', () => {
  const list = [A('a', 100), A('b', null), A('c', 200)];
  const next = activityOrder.recordActivity(list, 'b', 500);
  assert.deepEqual(next.map(x => x.id), ['b', 'c', 'a']);
  assert.equal(next[0].lastActivityAt, 500);
  assert.deepEqual(list.map(x => x.id), ['a', 'b', 'c']); // input untouched
  assert.equal(list[1].lastActivityAt, null);
});

test('order: recordActivity on an unknown id only re-sorts', () => {
  const list = [A('a', 100), A('b', 200)];
  const next = activityOrder.recordActivity(list, 'zzz', 500);
  assert.deepEqual(next.map(x => x.id), ['b', 'a']);
});

// ---------- stats: lastReplyAt (shell rework, info panel honesty) ----------

test('stats: recordReply stamps lastReplyAt when a timestamp is given', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false, 1700000000000);
  assert.equal(s.accounts.a1.lastReplyAt, 1700000000000);
  stats.recordReply(s, 'a1', true); // no timestamp: previous stamp kept
  assert.equal(s.accounts.a1.lastReplyAt, 1700000000000);
});

test('stats: day rollover keeps lastReplyAt', () => {
  const s = stats.emptyStats('2026-12-03');
  stats.recordReply(s, 'a1', false, 1700000000000);
  stats.rolloverIfNeeded(s, '2026-12-04');
  assert.equal(s.accounts.a1.lastReplyAt, 1700000000000);
});

// ---------- theme-source: dark mode must reach the web content ----------
// The shell toggle drives Electron's nativeTheme.themeSource so pages that
// follow the system appearance (muse.ai accounts set to "system") flip with
// the app. themeSourceFor/windowBackgroundFor are the pure mapping behind it.

const themeSource = require('../lib/theme-source');

test('theme: dark mode on maps to the dark theme source', () => {
  assert.equal(themeSource.themeSourceFor(true), 'dark');
});

test('theme: dark mode off maps to the light theme source', () => {
  assert.equal(themeSource.themeSourceFor(false), 'light');
});

test('theme: non-boolean input falls back to light', () => {
  assert.equal(themeSource.themeSourceFor(undefined), 'light');
  assert.equal(themeSource.themeSourceFor(null), 'light');
  assert.equal(themeSource.themeSourceFor('dark'), 'light');
});

test('theme: window background stays paired with the source', () => {
  assert.equal(themeSource.windowBackgroundFor(true), '#17181d');
  assert.equal(themeSource.windowBackgroundFor(false), '#f2f3f5');
});

// ---------- version display ----------

test('shell footer version matches package.json version', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const pkg = require('../package.json');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('Muse Hub v' + pkg.version + ' '), 'footer Beranda menyebut versi paket');
  assert.ok(html.includes('id="sideVer">v' + pkg.version + '<'), 'status sidebar menyebut versi paket');
});

// ---------- reply-monitor (main-process polling) ----------

test('monitor: stop appear then disappear finishes once, with the snapshot snippet', () => {
  const m = createReplyMonitor();
  assert.equal(m.observe('a', { stopPresent: true, textLength: 100, snippet: '' }), null);
  assert.equal(m.observe('a', { stopPresent: true, textLength: 300, snippet: '' }), null);
  assert.deepEqual(m.observe('a', { stopPresent: false, textLength: 500, snippet: 'isi balasan' }), { snippet: 'isi balasan' });
  assert.equal(m.observe('a', { stopPresent: false, textLength: 500, snippet: 'isi balasan' }), null);
});

test('monitor: growth then stability finishes without a stop button', () => {
  const m = createReplyMonitor();
  const seq = [100, 200, 320, 460, 460, 460, 460].map(len => m.observe('a', { stopPresent: false, textLength: len, snippet: 'x' }));
  assert.deepEqual(seq.map(s => (s ? 'finished' : null)), [null, null, null, null, null, null, 'finished']);
});

test('monitor: a snapshot with textLength -1 (no feed on the page) is ignored mid-episode', () => {
  // The snapshot reports -1 when the page has no chat feed (mid-navigation,
  // another muse.ai surface). Such a sample must not feed the detector:
  // coerced to 0 it would fake a huge text change and corrupt the episode.
  const m = createReplyMonitor();
  assert.equal(m.observe('a', { stopPresent: true, textLength: 1000, snippet: '' }), null); // latch
  assert.equal(m.observe('a', { stopPresent: true, textLength: -1 }), null); // ignored entirely
  assert.equal(m.observe('a', { stopPresent: true, textLength: 1080, snippet: '' }), null); // growth
  assert.equal(m.observe('a', { stopPresent: true, textLength: 1080, snippet: '' }), null); // stable 1
  assert.equal(m.observe('a', { stopPresent: true, textLength: 1080, snippet: '' }), null); // stable 2
  assert.deepEqual(m.observe('a', { stopPresent: true, textLength: 1080, snippet: 'ekor balasan' }), { snippet: 'ekor balasan' }); // stable 3
});

test('monitor: accounts are isolated — one can be mid-reply while another finishes', () => {
  const m = createReplyMonitor();
  assert.equal(m.observe('a', { stopPresent: true, textLength: 10, snippet: '' }), null);
  assert.equal(m.observe('b', { stopPresent: true, textLength: 10, snippet: '' }), null);
  assert.deepEqual(m.observe('b', { stopPresent: false, textLength: 60, snippet: 'b selesai' }), { snippet: 'b selesai' });
  assert.equal(m.observe('a', { stopPresent: true, textLength: 80, snippet: '' }), null);
  assert.deepEqual(m.observe('a', { stopPresent: false, textLength: 90, snippet: 'a selesai' }), { snippet: 'a selesai' });
});

test('monitor: malformed snapshots are ignored and forget() resets an account', () => {
  const m = createReplyMonitor();
  assert.equal(m.observe('a', null), null);
  assert.equal(m.observe('a', 'bukan objek'), null);
  assert.equal(m.observe('', { stopPresent: true, textLength: 1 }), null);
  assert.equal(m.observe('a', { stopPresent: true, textLength: 10 }), null); // answering
  m.forget('a');
  // After forget, the previously latched "answering" state is gone: a
  // stop-absent snapshot must NOT produce a (stale) finish.
  assert.equal(m.observe('a', { stopPresent: false, textLength: 10 }), null);
});

// ---------- pixel-avatar (v1.5.2, "Wordmark judul game" default avatars) ----------

const pixelAvatar = require('../lib/pixel-avatar');

test('pixel font: every letter A-Z and a-z exists on the 7x9 grid', () => {
  const letters = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz';
  for (const ch of letters) {
    const g = pixelAvatar.FONT9[ch];
    assert.ok(g, 'glif hilang: ' + ch);
    assert.equal(g.length, 9, ch + ' harus 9 baris');
    for (const row of g) {
      assert.equal(row.length, 7, ch + ' baris harus 7 kolom: "' + row + '"');
      assert.match(row, /^[X.]+$/, ch + ' hanya boleh X dan titik');
    }
    assert.ok(g.some(row => row.includes('X')), ch + ' tidak boleh kosong total');
  }
});

test('pixel font: the seven mock glyphs are preserved cell-for-cell', () => {
  // The Owner picked design no. 1 from mock-ui/avatar-pixel3.html; its
  // original glyphs (M, J, P, B, u, o, i) must not drift by a single cell.
  assert.deepEqual(pixelAvatar.FONT9.M, ['X.....X', 'XX...XX', 'X.X.X.X', 'X.X.X.X', 'X..X..X', 'X.....X', 'X.....X', 'X.....X', 'X.....X']);
  assert.deepEqual(pixelAvatar.FONT9.J, ['.XXXXX.', '....XX.', '....XX.', '....XX.', '....XX.', '....XX.', '....XX.', 'XX..XX.', '.XXXX..']);
  assert.deepEqual(pixelAvatar.FONT9.P, ['XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.', 'XX.....', 'XX.....', 'XX.....', 'XX.....']);
  assert.deepEqual(pixelAvatar.FONT9.B, ['XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXX..', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.']);
  assert.deepEqual(pixelAvatar.FONT9.u, ['.......', '.......', '.......', 'X.....X', 'X.....X', 'X.....X', 'X.....X', 'XX...XX', '.XXXXXX']);
  assert.deepEqual(pixelAvatar.FONT9.o, ['.......', '.......', '.......', '.XXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', '.XXXXX.']);
  assert.deepEqual(pixelAvatar.FONT9.i, ['.......', '..XX...', '..XX...', '.......', '..XX...', '..XX...', '..XX...', '..XX...', '..XX...']);
});

test('pixel avatar: initialsOf follows the shell rule (first word, mixed case)', () => {
  assert.equal(pixelAvatar.initialsOf('Muci'), 'Mu');
  assert.equal(pixelAvatar.initialsOf('Jojo'), 'Jo');
  assert.equal(pixelAvatar.initialsOf('Muse Akun 1'), 'Mu'); // first word only
  assert.equal(pixelAvatar.initialsOf('  Piu  '), 'Pi');
  assert.equal(pixelAvatar.initialsOf('X'), 'X');
  assert.equal(pixelAvatar.initialsOf(''), 'M');
});

test('pixel avatar: mixHex interpolates rgb channels with rounding', () => {
  assert.equal(pixelAvatar.mixHex('#000000', '#ffffff', 0), 'rgb(0,0,0)');
  assert.equal(pixelAvatar.mixHex('#000000', '#ffffff', 1), 'rgb(255,255,255)');
  assert.equal(pixelAvatar.mixHex('#000000', '#ffffff', 0.5), 'rgb(128,128,128)');
  assert.equal(pixelAvatar.mixHex('#ffffff', '#e5c65b', 1), 'rgb(229,198,91)');
});

test('pixel avatar: svg carries tile, outline, shadow and the vertical gradient', () => {
  const svg = pixelAvatar.avatarSvg({ initials: 'Mu', c1: '#c9a227', c2: '#e5c65b' });
  assert.ok(svg.startsWith('<svg'), 'diawali elemen svg');
  assert.ok(svg.includes('viewBox="0 0 200 200"'));
  assert.ok(svg.includes('fill="#c9a227"'), 'ubin memakai warna akun c1');
  assert.ok(svg.includes('fill="#221507"'), 'garis tepi piksel gelap mock');
  const shadow = pixelAvatar.mixHex('#c9a227', '#140b02', 0.55);
  assert.ok(svg.includes('fill="' + shadow + '"'), 'bayangan keras warna campuran c1');
  const top = pixelAvatar.mixHex('#ffffff', '#e5c65b', 0.15);
  const bottom = pixelAvatar.mixHex('#ffffff', '#e5c65b', 1);
  assert.notEqual(top, bottom);
  assert.ok(svg.includes('fill="' + top + '"'), 'baris atas gradasi dekat putih');
  assert.ok(svg.includes('fill="' + bottom + '"'), 'baris bawah gradasi mencapai c2');
  assert.ok(svg.includes('crispEdges'), 'piksel harus tegas, tidak dihaluskan');
});

test('pixel avatar: small variant enlarges letters and uses a ~1px display shadow', () => {
  const full = pixelAvatar.layoutFor(false);
  const small = pixelAvatar.layoutFor(true);
  assert.ok(small.cell > full.cell, 'varian kecil: sel huruf lebih besar');
  assert.ok(small.shadow > full.shadow, 'varian kecil: geser bayangan lebih besar dalam satuan viewBox (≈1px pada 32px)');
  const a = pixelAvatar.avatarSvg({ initials: 'Mu', c1: '#c9a227', c2: '#e5c65b' });
  const b = pixelAvatar.avatarSvg({ initials: 'Mu', c1: '#c9a227', c2: '#e5c65b', small: true });
  assert.notEqual(a, b);
  assert.ok(b.includes('fill="#221507"'), 'outline dipertahankan di varian kecil');
});

test('pixel avatar: unknown characters are skipped, empty initials fall back to Mu', () => {
  const only = pixelAvatar.avatarSvg({ initials: 'A1', c1: '#2f6fed', c2: '#7aa5ff' });
  const single = pixelAvatar.avatarSvg({ initials: 'A', c1: '#2f6fed', c2: '#7aa5ff' });
  assert.equal(only, single);
  const fallback = pixelAvatar.avatarSvg({ initials: '', c1: '#2f6fed', c2: '#7aa5ff' });
  const mu = pixelAvatar.avatarSvg({ initials: 'Mu', c1: '#2f6fed', c2: '#7aa5ff' });
  assert.equal(fallback, mu);
});

test('snapshot script: carries the page heuristics and returns a plain object literal', () => {
  const src = buildSnapshotScript();
  assert.match(src, /stopPresent/);
  assert.match(src, /textLength/);
  assert.match(src, /snippet/);
  // The real muse.ai page (probed live 3 Dec): the chat feed is
  // #hatch-chat-scroll; there is NO <main> and no data-message-author-role
  // node — the v1.5.0/1.5.1 heuristics read a permanently empty page.
  assert.match(src, /hatch-chat-scroll/);
  assert.doesNotMatch(src, /data-message-author-role/);
  // "Stop task" (the side panel's task button) must NOT count as the
  // composer stop: exact label match only, so an autonomous background
  // task cannot fake a reply episode.
  assert.match(src, /STOP_EXACT/);
  assert.doesNotMatch(src, /stop task/);
  // Stateless by design: nothing may persist between evaluations.
  assert.doesNotMatch(src, /__museMultiWatcher|MutationObserver|setInterval|console\.log/);
});


// ---------- token-usage (v1.5.4) ----------

const tokenUsage = require('../lib/token-usage');

const MOMO_RSC = "0:{\"a\":\"$@1\",\"q\":\"\",\"i\":false}\n1:{\"success\":true,\"subscription\":{\"subscriptionType\":\"FREE\",\"tier\":{\"tierId\":\"hatch_free\",\"name\":\"Muse Free\",\"tierCode\":\"HATCH_FREE\",\"isPaid\":false,\"rank\":0},\"usage\":{\"state\":\"METERED\",\"percentUsed\":0,\"resetsAt\":1796809403,\"quotaStatus\":\"SUFFICIENT\"},\"statusSubtitle\":\"Weekly limit resets on 9 Dec\",\"usageRowLabel\":\"Free plan\",\"usageRowValueLabel\":\"0% used\",\"usageRowFooter\":null,\"billingSubtitle\":null,\"topupBalance\":40000000,\"topupTotal\":40000000,\"topupRowLabel\":\"Additional tokens\",\"topupRowValueLabel\":\"0% used (1B tokens left)\",\"topupEligible\":false,\"isEligibleToPurchase\":null,\"entryPointCtaLabel\":\"Upgrade\",\"managementActions\":{\"primaryCta\":null,\"managementRows\":[]},\"complimentaryRedeemPage\":null,\"complimentaryOffer\":null,\"agreement\":null}}";

test('token: parseSubscriptionResponse reads the real Momo RSC payload', () => {
  const sub = tokenUsage.parseSubscriptionResponse(MOMO_RSC);
  assert.ok(sub, 'subscription harus ditemukan');
  assert.equal(sub.usageRowLabel, 'Free plan');
  const model = tokenUsage.toDisplayModel(sub, 1796300000000);
  assert.deepEqual(model, {
    planLabel: 'Free plan',
    planName: 'Muse Free',
    weeklyPercent: 0,
    weeklyValueLabel: '0% used',
    resetText: 'Weekly limit resets on 9 Dec',
    quotaStatus: 'SUFFICIENT',
    topupLabel: 'Additional tokens',
    topupValueLabel: '0% used (1B tokens left)',
    fetchedAt: 1796300000000,
  });
  // HARD RULE: raw topup numbers must never reach the display model —
  // their unit is unknown (40000000 vs the server label "1B tokens left").
  assert.ok(!JSON.stringify(model).includes('40000000'));
  assert.ok(!('topupBalance' in model) && !('topupTotal' in model));
});

test('token: parse failures all return null and never throw', () => {
  assert.equal(tokenUsage.parseSubscriptionResponse(''), null);
  assert.equal(tokenUsage.parseSubscriptionResponse('sampah'), null);
  assert.equal(tokenUsage.parseSubscriptionResponse(null), null);
  assert.equal(tokenUsage.parseSubscriptionResponse(undefined), null);
  assert.equal(tokenUsage.parseSubscriptionResponse('1:{"success":false,"subscription":{"usage":{}}}'), null);
  assert.equal(tokenUsage.parseSubscriptionResponse('{"success":true,"lainnya":{}}'), null);
  assert.equal(tokenUsage.parseSubscriptionResponse('{"subscription":{"tanpaUsage":true}}'), null);
});

test('token: toDisplayModel returns null when a required field is missing', () => {
  const base = tokenUsage.parseSubscriptionResponse(MOMO_RSC);
  const noLabel = JSON.parse(JSON.stringify(base)); delete noLabel.usageRowLabel;
  assert.equal(tokenUsage.toDisplayModel(noLabel, 1), null);
  const noPct = JSON.parse(JSON.stringify(base)); noPct.usage.percentUsed = 'nol';
  assert.equal(tokenUsage.toDisplayModel(noPct, 1), null);
  const noTopupLabel = JSON.parse(JSON.stringify(base)); delete noTopupLabel.topupRowLabel;
  assert.equal(tokenUsage.toDisplayModel(noTopupLabel, 1), null);
  const noTopupValue = JSON.parse(JSON.stringify(base)); delete noTopupValue.topupRowValueLabel;
  assert.equal(tokenUsage.toDisplayModel(noTopupValue, 1), null);
  assert.equal(tokenUsage.toDisplayModel(null, 1), null);
});

test('token: weeklyPercent is clamped to 0..100 and resetText falls back to resetsAt', () => {
  const sub = tokenUsage.parseSubscriptionResponse(MOMO_RSC);
  const over = JSON.parse(JSON.stringify(sub)); over.usage.percentUsed = 140; over.statusSubtitle = null;
  const m = tokenUsage.toDisplayModel(over, 5);
  assert.equal(m.weeklyPercent, 100);
  assert.ok(m.resetText.startsWith('Weekly limit resets '), 'resetText dari epoch resetsAt: ' + m.resetText);
  const bare = JSON.parse(JSON.stringify(sub)); bare.statusSubtitle = null; delete bare.usage.resetsAt;
  assert.equal(tokenUsage.toDisplayModel(bare, 5).resetText, '');
});

test('token: findActionCandidates sorts by distance to the anchor and dedupes', () => {
  const hFar = 'a'.repeat(40);
  const hNear = 'b'.repeat(40);
  const hMid = 'c'.repeat(40);
  const text = hFar + ' ' + 'x'.repeat(60) + ' includeAgreement ' + hNear + ' ' + hMid + ' ' + hNear;
  const found = tokenUsage.findActionCandidates(text);
  assert.equal(found[0], hNear, 'hash terdekat ke anchor harus pertama');
  assert.deepEqual([...found].sort(), [hFar, hMid, hNear].sort());
  assert.equal(found.filter(h => h === hNear).length, 1, 'dedupe bekerja');
  assert.equal(tokenUsage.DEFAULT_ACTION_HASH, '406cd44441421b58cea8309747129141947de9f499');
});

test('token: extractChunkUrls returns only absolute chunk script URLs', () => {
  const html = '<script src="/_next/static/chunks/abc-123.js"></script>' +
    '<script src="https://muse.ai/_next/static/chunks/def-456.js"></script>' +
    '<script src="/_next/static/immutable/chunks/ghi-789.js"></script>' +
    '<script src="/lainnya/bukan-chunk.js"></script>' +
    '<link href="/_next/static/chunks/bukan-script.css">';
  const urls = tokenUsage.extractChunkUrls(html, 'https://muse.ai/subscriptions');
  assert.deepEqual(urls, [
    'https://muse.ai/_next/static/chunks/abc-123.js',
    'https://muse.ai/_next/static/chunks/def-456.js',
    'https://muse.ai/_next/static/immutable/chunks/ghi-789.js',
  ]);
});

// ---------- rename guards (v1.5.4: Muse Multi -> Muse Hub, brand surface only) ----------

test('rename: package identity — productName Muse Hub, name stays muse-multi, version 1.8.2', () => {
  const pkg = require('../package.json');
  assert.equal(pkg.productName, 'Muse Hub');
  assert.equal(pkg.name, 'muse-multi');
  assert.equal(pkg.version, '1.8.2');
});

test('rename: shell carries the new brand and the exact footer', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('<title>Muse Hub</title>'));
  assert.ok(html.includes('Muse Hub v1.8.2 &middot; &copy; 2026 Pican Dev by GegeVision'));
});

test('rename: userData is pinned to the legacy muse-multi folder and the AUMID is unchanged', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  assert.ok(main.includes("app.setPath('userData'"), 'pin userData harus ada');
  assert.ok(main.includes("'muse-multi'"), 'pin menunjuk folder lama muse-multi');
  assert.ok(main.includes('com.gegevision.musemulti'), 'AUMID tidak berubah');
});

test('settings: shell has the Pengaturan nav, page and the three social URLs', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('Pengaturan'));
  assert.ok(html.includes('https://instagram.com/indikichristiiwin'));
  assert.ok(html.includes('https://www.threads.com/@indikichristiiwin'));
  assert.ok(html.includes('https://www.tiktok.com/@indikichristiiwin'));
});

// ---------- v1.5.6 polish: brand sweep + richer Pengaturan ----------

test('brand sweep: no stray Claude label remains in the app source', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const root = path.join(__dirname, '..');
  const files = ['index.html', 'main.js', 'preload.js'];
  for (const f of fs.readdirSync(path.join(root, 'lib'))) {
    // lib/changelog.js is exempt: the curated update log quotes the old
    // "AKUN CLAUDE" label on purpose, as history — it is not a UI label.
    if (f.endsWith('.js') && f !== 'changelog.js') files.push(path.join('lib', f));
  }
  for (const rel of files) {
    const src = fs.readFileSync(path.join(root, rel), 'utf8');
    assert.ok(!src.includes('Claude'), rel + ' tidak boleh memuat sisa merek "Claude"');
    assert.ok(!src.includes('CLAUDE'), rel + ' tidak boleh memuat sisa merek "CLAUDE"');
  }
  const html = fs.readFileSync(path.join(root, 'index.html'), 'utf8');
  assert.ok(html.includes('AKUN MUSE'), 'label kepala daftar akun = AKUN MUSE');
});

test('settings: Pengaturan carries Pembaruan, Data & Sesi and Pintasan Keyboard sections', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('<h2 data-i18n="updTitle">Pembaruan</h2>'));
  assert.ok(html.includes('id="setUpdBtn"'), 'tombol Cek pembaruan di Pengaturan');
  assert.ok(html.includes('Cek pembaruan'));
  assert.ok(html.includes('id="setUpdStatus"'), 'status hasil cek di Pengaturan');
  assert.ok(html.includes('id="setUpdOpen"'), 'tombol buka halaman rilis saat ada versi baru');
  assert.ok(html.includes('<h2 data-i18n="dataTitle">Data &amp; Sesi</h2>'));
  assert.ok(html.includes('%APPDATA%\\muse-multi'), 'lokasi data disebut apa adanya');
  assert.ok(html.includes('<h2 data-i18n="keysTitle">Pintasan Keyboard</h2>'));
  // Pintasan nyata dari handleKeys di main.js — jangan mengarang.
  assert.ok(html.includes('Ctrl+Tab'));
  assert.ok(html.includes('Ctrl+Shift+Tab'));
  assert.ok(html.includes('Ctrl+T'));
  assert.ok(html.includes('Ctrl+1'));
});

// ---------- quota-warn (v1.5.6: chip token sesi + peringatan kuota) ----------

const quotaWarn = require('../lib/quota-warn');

test('quota-warn: evaluateQuota fires at >=80% or a non-SUFFICIENT status only', () => {
  assert.deepEqual(quotaWarn.evaluateQuota(null), { warn: false, reason: null });
  assert.deepEqual(quotaWarn.evaluateQuota({ weeklyPercent: 79, quotaStatus: 'SUFFICIENT' }), { warn: false, reason: null });
  assert.deepEqual(quotaWarn.evaluateQuota({ weeklyPercent: 80, quotaStatus: 'SUFFICIENT' }), { warn: true, reason: 'percent' });
  assert.deepEqual(quotaWarn.evaluateQuota({ weeklyPercent: 100, quotaStatus: 'SUFFICIENT' }), { warn: true, reason: 'percent' });
  assert.deepEqual(quotaWarn.evaluateQuota({ weeklyPercent: 10, quotaStatus: 'INSUFFICIENT' }), { warn: true, reason: 'status' });
  assert.deepEqual(quotaWarn.evaluateQuota({ weeklyPercent: 10, quotaStatus: null }), { warn: false, reason: null });
  assert.deepEqual(quotaWarn.evaluateQuota({ weeklyPercent: 10, quotaStatus: '' }), { warn: false, reason: null });
});

test('quota-warn: toast is anti-spammed per reset cycle', () => {
  const model = { weeklyPercent: 90, quotaStatus: 'SUFFICIENT', resetText: 'Weekly limit resets on 9 Dec' };
  assert.equal(quotaWarn.resetKeyOf(model), 'Weekly limit resets on 9 Dec');
  assert.equal(quotaWarn.resetKeyOf({}), '');
  assert.equal(quotaWarn.resetKeyOf(null), '');
  assert.equal(quotaWarn.shouldToast(null, model), true);
  assert.equal(quotaWarn.shouldToast({}, model), true);
  assert.equal(quotaWarn.shouldToast({ warnedResetKey: 'Weekly limit resets on 9 Dec' }, model), false);
  assert.equal(quotaWarn.shouldToast({ warnedResetKey: 'Weekly limit resets on 2 Dec' }, model), true);
  assert.equal(quotaWarn.shouldToast(null, { weeklyPercent: 10, quotaStatus: 'SUFFICIENT', resetText: 'x' }), false);
});

// ---------- i18n (v1.5.6: Bahasa Indonesia / English) ----------

const i18n = require('../lib/i18n');

test('i18n: the ID and EN dictionaries carry exactly the same keys', () => {
  const idKeys = Object.keys(i18n.DICTS.id).sort();
  const enKeys = Object.keys(i18n.DICTS.en).sort();
  assert.deepEqual(enKeys, idKeys);
  for (const k of idKeys) {
    assert.equal(typeof i18n.DICTS.id[k], 'string', 'ID ' + k);
    assert.ok(i18n.DICTS.id[k].length > 0, 'ID ' + k + ' tidak kosong');
    assert.equal(typeof i18n.DICTS.en[k], 'string', 'EN ' + k);
    assert.ok(i18n.DICTS.en[k].length > 0, 'EN ' + k + ' tidak kosong');
  }
});

test('i18n: normalizeLang keeps known languages and falls back to id', () => {
  assert.equal(i18n.normalizeLang('en'), 'en');
  assert.equal(i18n.normalizeLang('id'), 'id');
  assert.equal(i18n.normalizeLang('fr'), 'id');
  assert.equal(i18n.normalizeLang(''), 'id');
  assert.equal(i18n.normalizeLang(null), 'id');
  assert.equal(i18n.normalizeLang(undefined), 'id');
});

test('i18n: translate interpolates vars and falls back safely', () => {
  assert.equal(i18n.translate('id', 'updCurrent', { v: '1.5.6' }), 'Sudah versi terbaru (v1.5.6).');
  assert.equal(i18n.translate('en', 'updCurrent', { v: '1.5.6' }), 'You are on the latest version (v1.5.6).');
  assert.equal(i18n.translate('en', 'chipUnread', { n: 3 }), '3 unread');
  assert.equal(i18n.translate('xx', 'navHome'), 'Beranda');
  assert.equal(i18n.translate('en', 'kunciTidakAda'), 'kunciTidakAda');
});

test('i18n: language choice is persisted in ui-prefs and exposed to the shell', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  assert.ok(main.includes('normalizeLang(parsed.lang)'), 'loadPrefs memuat bahasa tersimpan');
  assert.ok(main.includes('lang,'), 'savePrefs menyimpan bahasa bersama darkMode');
  assert.ok(main.includes("'prefs:set-lang'"), 'IPC ganti bahasa terdaftar');
  assert.ok(main.includes('lang,'), 'publicState membawa lang');
  const preload = fs.readFileSync(path.join(__dirname, '..', 'preload.js'), 'utf8');
  assert.ok(preload.includes('setLang'), 'preload menjembatani setLang');
});

test('i18n + chip: shell loads the shared dictionary and renders the session token chip', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('lib/i18n-dict.js'), 'shell memuat kamus bersama');
  assert.ok(html.includes('data-i18n'), 'string statis shell memakai data-i18n');
  assert.ok(html.includes('id="langIdBtn"') && html.includes('id="langEnBtn"'), 'pilihan bahasa ada di Pengaturan');
  assert.ok(html.includes('tokchip'), 'chip token ramping ada untuk kepala sesi');
});

// ---------- changelog (v1.5.7: Catatan Pembaruan; v1.5.8: hanya yang berhasil) ----------

const changelog = require('../lib/changelog');

test('changelog: entries are sorted newest first with unique versions', () => {
  assert.ok(Array.isArray(changelog.ENTRIES) && changelog.ENTRIES.length >= 8);
  const versions = changelog.ENTRIES.map(e => e.version);
  assert.equal(new Set(versions).size, versions.length, 'versi tidak boleh ganda');
  const cmp = require('../lib/updater').compareVersions;
  for (let i = 1; i < versions.length; i++) {
    assert.ok(cmp(versions[i - 1], versions[i]) > 0, versions[i - 1] + ' harus lebih baru dari ' + versions[i]);
  }
});

test('changelog: covers the shipped releases from 1.5.0 through the current package version', () => {
  const pkg = require('../package.json');
  const versions = changelog.ENTRIES.map(e => e.version);
  // v1.5.1 is intentionally absent (Owner rule, v1.5.8): the update log
  // lists only changes that shipped successfully, so a version number
  // can be skipped without an entry.
  for (const v of ['1.5.0', '1.5.2', '1.5.3', '1.5.4', '1.5.5', '1.5.6', '1.5.7', pkg.version]) {
    assert.ok(versions.includes(v), 'entri v' + v + ' wajib ada');
  }
  assert.equal(versions[0], pkg.version, 'entri teratas = versi paket saat ini');
});

test('changelog: every entry is bilingual with matching bullet counts', () => {
  for (const e of changelog.ENTRIES) {
    assert.ok(/^\d{4}-\d{2}-\d{2}$/.test(e.date), 'tanggal ISO untuk v' + e.version);
    for (const lang of ['id', 'en']) {
      assert.ok(Array.isArray(e[lang]), 'v' + e.version + ' punya daftar ' + lang);
      assert.ok(e[lang].length >= 1 && e[lang].length <= 4, 'v' + e.version + ' ' + lang + ': 1-4 butir');
      for (const b of e[lang]) {
        assert.equal(typeof b, 'string');
        assert.ok(b.trim().length >= 20, 'v' + e.version + ' ' + lang + ': butir terlalu pendek: ' + b);
      }
    }
    assert.equal(e.id.length, e.en.length, 'v' + e.version + ': jumlah butir ID = EN');
  }
});

test('changelog: success-only rule — no v1.5.1 entry (Owner rule, v1.5.8)', () => {
  const versions = changelog.ENTRIES.map(e => e.version);
  assert.ok(!versions.includes('1.5.1'), 'v1.5.1 tidak boleh tampil di catatan pembaruan');
  const e153 = changelog.ENTRIES.find(e => e.version === '1.5.3');
  assert.ok(e153, 'v1.5.3 tetap ada dengan keberhasilannya sendiri');
  assert.ok(e153.id.some(b => b.startsWith('Perbaikan:')), 'v1.5.3 ID punya butir Perbaikan:');
  assert.ok(e153.en.some(b => b.startsWith('Fix:')), 'v1.5.3 EN punya butir Fix:');
});

test('changelog: no failure-marking phrases anywhere in the entries (ID & EN)', () => {
  // Owner rule (v1.5.8): the update log shows only what shipped
  // successfully. These phrases mark a failed or insufficient attempt;
  // the list is deliberately specific so neutral words stay allowed.
  const bannedId = ['gagal', 'belum cukup', 'tidak cukup', 'digantikan', 'belum berhasil', 'tidak berhasil', 'terlewat'];
  const bannedEn = ['failed', 'failure', 'did not', "didn't", 'not enough', 'was replaced', 'superseded', 'could still be missed'];
  for (const e of changelog.ENTRIES) {
    for (const b of e.id) {
      const low = b.toLowerCase();
      for (const w of bannedId) assert.ok(!low.includes(w), 'v' + e.version + ' ID memuat frasa gagal "' + w + '": ' + b);
    }
    for (const b of e.en) {
      const low = b.toLowerCase();
      for (const w of bannedEn) assert.ok(!low.includes(w), 'v' + e.version + ' EN memuat frasa gagal "' + w + '": ' + b);
    }
  }
  // The panel's own intro copy follows the same rule.
  const dict = require('../lib/i18n-dict');
  for (const w of bannedId) assert.ok(!dict.id.logBody.toLowerCase().includes(w), 'logBody ID memuat frasa gagal "' + w + '"');
  for (const w of bannedEn) assert.ok(!dict.en.logBody.toLowerCase().includes(w), 'logBody EN memuat frasa gagal "' + w + '"');
});

test('changelog: shell loads the data file and renders the panel from it', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('lib/changelog.js'), 'shell memuat lib/changelog.js');
  assert.ok(html.includes('id="logPanel"'), 'panel Catatan Pembaruan ada di Pengaturan');
  assert.ok(html.includes('id="changelogList"'), 'wadah daftar changelog ada');
  assert.ok(html.includes('id="setLogBtn"'), 'tautan dari panel Pembaruan ada');
  assert.ok(html.includes('MUSE_CHANGELOG'), 'renderer membaca data changelog bersama');
});

// ---------- sidebar token bar (v1.5.9: bar kuota kecil di daftar akun sidebar) ----------

const sidebarToken = require('../lib/sidebar-token');

test('sidebar-token: bar model appears when weekly percent data exists', () => {
  assert.deepEqual(
    sidebarToken.sidebarTokenModel({ weeklyPercent: 37, quotaStatus: 'SUFFICIENT' }),
    { kind: 'bar', percent: 37, label: '37%', warn: false });
  assert.deepEqual(
    sidebarToken.sidebarTokenModel({ weeklyPercent: 0, quotaStatus: 'SUFFICIENT' }),
    { kind: 'bar', percent: 0, label: '0%', warn: false });
  // Percent is clamped into 0..100 and the label rounds like the other surfaces.
  assert.deepEqual(
    sidebarToken.sidebarTokenModel({ weeklyPercent: 130.4, quotaStatus: 'SUFFICIENT' }),
    { kind: 'bar', percent: 100, label: '100%', warn: true });
  assert.deepEqual(
    sidebarToken.sidebarTokenModel({ weeklyPercent: 41.6, quotaStatus: 'SUFFICIENT' }),
    { kind: 'bar', percent: 41.6, label: '42%', warn: false });
});

test('sidebar-token: empty model (dim text, NO bar) when token data is missing', () => {
  // A fake 0% bar would lie: without a loaded model the shell shows the
  // "not loaded yet" text instead.
  assert.deepEqual(sidebarToken.sidebarTokenModel(null), { kind: 'empty' });
  assert.deepEqual(sidebarToken.sidebarTokenModel(undefined), { kind: 'empty' });
  assert.deepEqual(sidebarToken.sidebarTokenModel({}), { kind: 'empty' });
  assert.deepEqual(sidebarToken.sidebarTokenModel({ weeklyPercent: NaN }), { kind: 'empty' });
  assert.deepEqual(sidebarToken.sidebarTokenModel({ weeklyPercent: '37' }), { kind: 'empty' });
  assert.deepEqual(sidebarToken.sidebarTokenModel('bukan objek'), { kind: 'empty' });
});

test('sidebar-token: warn follows the shared quota-warn rule (>=80% or non-SUFFICIENT)', () => {
  const cases = [
    { weeklyPercent: 79, quotaStatus: 'SUFFICIENT' },
    { weeklyPercent: 80, quotaStatus: 'SUFFICIENT' },
    { weeklyPercent: 100, quotaStatus: 'SUFFICIENT' },
    { weeklyPercent: 10, quotaStatus: 'INSUFFICIENT' },
    { weeklyPercent: 10, quotaStatus: null },
    { weeklyPercent: 10, quotaStatus: '' },
    { weeklyPercent: 0, quotaStatus: 'SUFFICIENT' },
    { weeklyPercent: 92.5, quotaStatus: 'SUFFICIENT' },
  ];
  for (const c of cases) {
    const m = sidebarToken.sidebarTokenModel(c);
    assert.equal(m.kind, 'bar');
    assert.equal(m.warn, quotaWarn.evaluateQuota(c).warn,
      'warn harus sama dengan lib/quota-warn untuk ' + JSON.stringify(c));
  }
});

test('sidebar-token: model tracks refreshed data (same account, new numbers)', () => {
  const before = sidebarToken.sidebarTokenModel({ weeklyPercent: 12, quotaStatus: 'SUFFICIENT' });
  const after = sidebarToken.sidebarTokenModel({ weeklyPercent: 92, quotaStatus: 'SUFFICIENT' });
  assert.equal(before.percent, 12);
  assert.equal(before.warn, false);
  assert.equal(after.percent, 92);
  assert.equal(after.label, '92%');
  assert.equal(after.warn, true);
});

test('sidebar-token: shell renders the sidebar bar from the shared model + dict', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('<script src="lib/sidebar-token.js"></script>'), 'shell memuat lib/sidebar-token.js');
  assert.ok(html.includes('MUSE_SIDEBAR_TOKEN'), 'renderer membaca model bersama');
  assert.ok(html.includes('sidebarTokenModel'), 'renderSidebar memakai sidebarTokenModel');
  assert.ok(html.includes('tokside'), 'baris bar token sidebar ada (kelas tokside)');
  assert.ok(html.includes("t('tokenSideEmpty')"), 'keadaan kosong memakai teks kamus tokenSideEmpty');
  const dict = require('../lib/i18n-dict');
  assert.equal(dict.id.tokenSideEmpty, 'Token belum dimuat');
  assert.equal(dict.en.tokenSideEmpty, 'Token not loaded yet');
});

// ---------- app icon (v1.5.10: ikon kucing melingkar di ubin biru) ----------

test('icon: assets/icon.ico carries the full Windows size ladder', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const buf = fs.readFileSync(path.join(__dirname, '..', 'assets', 'icon.ico'));
  assert.equal(buf.readUInt16LE(0), 0, 'reserved harus 0');
  assert.equal(buf.readUInt16LE(2), 1, 'type harus 1 (ikon)');
  const count = buf.readUInt16LE(4);
  const sizes = [];
  for (let i = 0; i < count; i++) {
    const w = buf[6 + i * 16];
    sizes.push(w === 0 ? 256 : w);
  }
  assert.deepEqual(sizes.sort((a, b) => a - b), [16, 20, 24, 32, 40, 48, 64, 128, 256]);
});

test('icon: assets/icon.png is the 1024 master', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const buf = fs.readFileSync(path.join(__dirname, '..', 'assets', 'icon.png'));
  assert.equal(buf.subarray(1, 4).toString('ascii'), 'PNG');
  assert.equal(buf.readUInt32BE(16), 1024, 'lebar master 1024');
  assert.equal(buf.readUInt32BE(20), 1024, 'tinggi master 1024');
});

test('icon: main window is wired to the app icon assets', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  assert.ok(main.includes("'assets', 'icon.ico'"), 'jendela memakai icon.ico di Windows');
  assert.ok(main.includes("'assets', 'icon.png'"), 'jendela memakai icon.png di platform lain');
});

test('icon: in-app surfaces show the cat icon, not the old lightning mark (v1.5.11)', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(
    html.includes('<div class="mark"><img src="assets/icon.png"'),
    'mark di header sidebar memakai ikon kucing'
  );
  assert.ok(html.includes('about-brand'), 'panel Tentang di Pengaturan memakai ikon kucing');
  assert.ok(!html.includes('4.5 13.5H11'), 'path SVG petir lama sudah tidak ada di shell');
});

// ---------- room chat (v1.6.0) ----------

const roomChat = require('../lib/room-chat');
const roomSend = require('../lib/room-send');

const ROOM_ACCOUNTS = [
  { id: 'akun-piu', name: 'Piu' },
  { id: 'akun-jojo', name: 'Jojo' },
  { id: 'akun-muse-akun-1', name: 'Muse Akun 1' },
  { id: 'akun-pi', name: 'Pi' },
];

test('room: parseMentions finds one @name and ignores unknown mentions', () => {
  assert.deepEqual(roomChat.parseMentions('halo @Piu, tolong cek', ROOM_ACCOUNTS), ['akun-piu']);
  assert.deepEqual(roomChat.parseMentions('halo @TidakAda', ROOM_ACCOUNTS), []);
  assert.deepEqual(roomChat.parseMentions('tidak ada mention di sini', ROOM_ACCOUNTS), []);
});

test('room: parseMentions is case-insensitive and matches several names', () => {
  assert.deepEqual(
    roomChat.parseMentions('@piu dan @JOJO rapat ya', ROOM_ACCOUNTS),
    ['akun-piu', 'akun-jojo']
  );
});

test('room: parseMentions matches a full name with spaces, longest first', () => {
  assert.deepEqual(roomChat.parseMentions('tolong @Muse Akun 1 cek ini', ROOM_ACCOUNTS), ['akun-muse-akun-1']);
  // "@Piu" must not match the account named "Pi" (boundary rule), and
  // "@Pi" alone must match only Pi.
  assert.deepEqual(roomChat.parseMentions('@Piu', ROOM_ACCOUNTS), ['akun-piu']);
  assert.deepEqual(roomChat.parseMentions('@Pi, halo', ROOM_ACCOUNTS), ['akun-pi']);
});

test('room: parseMentions @semua / @all means every account', () => {
  const all = ROOM_ACCOUNTS.map(a => a.id);
  assert.deepEqual(roomChat.parseMentions('@semua kumpul', ROOM_ACCOUNTS), all);
  assert.deepEqual(roomChat.parseMentions('hey @all', ROOM_ACCOUNTS), all);
});

test('room: resolveTargets — a mention wins over the picker', () => {
  const r = roomChat.resolveTargets('@Jojo saja', ROOM_ACCOUNTS, ['akun-piu']);
  assert.deepEqual(r, { ids: ['akun-jojo'], via: 'mention' });
});

test('room: resolveTargets — picker subset, default all, broadcast fan-out', () => {
  assert.deepEqual(
    roomChat.resolveTargets('halo', ROOM_ACCOUNTS, ['akun-jojo', 'akun-piu']),
    { ids: ['akun-piu', 'akun-jojo'], via: 'picker' } // account order, not click order
  );
  const all = roomChat.resolveTargets('halo semua', ROOM_ACCOUNTS, null);
  assert.deepEqual(all.ids, ROOM_ACCOUNTS.map(a => a.id));
  assert.equal(all.via, 'all');
  assert.deepEqual(roomChat.resolveTargets('halo', ROOM_ACCOUNTS, ['akun-gaib']).ids, []);
});

test('room: outgoing entry starts every target pending; status updates are immutable', () => {
  const e = roomChat.outgoingEntry({ id: 'm1', ts: 100, text: 'halo', targetIds: ['akun-piu', 'akun-jojo'], accounts: ROOM_ACCOUNTS });
  assert.equal(e.kind, 'out');
  assert.deepEqual(e.targets.map(t => t.status), ['pending', 'pending']);
  assert.equal(e.targets[0].name, 'Piu');
  const e2 = roomChat.setTargetStatus(e, 'akun-piu', 'failed', 'login');
  assert.equal(e2.targets[0].status, 'failed');
  assert.equal(e2.targets[0].reason, 'login');
  assert.equal(e2.targets[1].status, 'pending');
  assert.equal(e.targets[0].status, 'pending', 'entri asal tidak berubah');
});

test('room: reply entry attributes the reply to its account', () => {
  const r = roomChat.replyEntry({ id: 'm2', ts: 200, accountId: 'akun-jojo', accountName: 'Jojo', text: 'siap.', inReplyTo: 'm1' });
  assert.equal(r.kind, 'in');
  assert.equal(r.from, 'akun-jojo');
  assert.equal(r.name, 'Jojo');
  assert.equal(r.inReplyTo, 'm1');
});

test('room: replyDelta isolates the reply and strips the echoed prompt', () => {
  const pre = 'Percakapan lama\nHalo, apa kabar?';
  const post = pre + '\nTes ruang obrolan — balas singkat: siap.\nsiap.';
  assert.equal(roomChat.replyDelta(pre, post, 'Tes ruang obrolan — balas singkat: siap.'), 'siap.');
  // Nothing new isolated -> empty (caller falls back to the snippet).
  assert.equal(roomChat.replyDelta(pre, pre, 'x'), '');
  assert.equal(roomChat.replyDelta('', '', 'x'), '');
  // Unrelated divergence keeps the new tail as-is.
  assert.equal(roomChat.replyDelta('abc', 'xyz baru', 'q'), 'xyz baru');
});

test('room: history appends, caps, and round-trips through JSON', () => {
  let h = roomChat.emptyHistory();
  for (let i = 0; i < 5; i++) {
    h = roomChat.appendEntry(h, roomChat.replyEntry({ id: 'e' + i, ts: i, accountId: 'akun-piu', accountName: 'Piu', text: 't' + i, inReplyTo: null }), 3);
  }
  assert.deepEqual(h.entries.map(e => e.id), ['e2', 'e3', 'e4'], 'cap memotong dari depan');
  const back = roomChat.parseHistory(JSON.stringify(h));
  assert.deepEqual(back.entries.map(e => e.id), ['e2', 'e3', 'e4']);
  assert.deepEqual(roomChat.parseHistory('bukan json'), { version: 1, entries: [] });
  assert.deepEqual(roomChat.parseHistory('{"entries":[{"id":7,"kind":"x"}]}'), { version: 1, entries: [] });
});

test('room: send scripts are built safely (text is JSON-escaped, probe targets the composer)', () => {
  const s = roomSend.buildSendScript('halo "dunia"\nbaris kedua');
  assert.ok(s.includes(JSON.stringify('halo "dunia"\nbaris kedua')), 'teks disisipkan sebagai literal JSON');
  assert.ok(s.includes('HTMLTextAreaElement'), 'memakai setter bawaan untuk field terkontrol');
  assert.ok(roomSend.buildComposerProbeScript().includes('aria-label'), 'probe mencari komposer berlabel');
  assert.ok(roomSend.buildFeedTextScript().includes('hatch-chat-scroll'), 'feed memakai elemen yang sama dengan snapshot balasan');
});

test('room: wiring — main, preload, and shell carry the room', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const preload = fs.readFileSync(path.join(__dirname, '..', 'preload.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(main.includes("ipcMain.handle('room:send'"), 'main menangani room:send');
  assert.ok(main.includes('room-history.json'), 'riwayat ruang persisten di userData');
  assert.ok(preload.includes('sendRoom'), 'preload mengekspos sendRoom');
  assert.ok(html.includes('id="roomPage"'), 'shell punya halaman Ruang Obrolan');
  assert.ok(html.includes('id="navRoom"'), 'shell punya nav Ruang Obrolan');
});

test('room: capReplyText leaves short replies untouched and visibly caps long ones', () => {
  assert.equal(roomChat.capReplyText('siap.', 8000), 'siap.');
  const long = 'x'.repeat(9000);
  const capped = roomChat.capReplyText(long, 8000);
  assert.equal(capped.length, 8002);
  assert.ok(capped.endsWith('\n\u2026'));
  assert.equal(roomChat.capReplyText('', 8000), '');
});

test('room: replyDelta anchors on the last sent message, immune to feed re-renders', () => {
  const sent = 'Tes ruang obrolan Muse Hub — balas singkat: siap.';
  // The same message exists earlier in history (a previous test run);
  // the feed head re-rendered (relative timestamps changed), so a
  // prefix diff would break immediately — the anchor must still
  // isolate exactly the newest reply.
  const pre = 'obrolan lama\n23:04 | You: | ' + sent + ' | siap';
  const post = 'obrolan lama (dirender ulang)\n0:02 | You: | ' + sent + ' | siap';
  assert.equal(roomChat.replyDelta(pre, post, sent), 'siap');
  // No verbatim anchor (message re-rendered differently) -> the
  // prefix-diff fallback still applies.
  assert.equal(roomChat.replyDelta('abc', 'abcdef', 'tak-ada'), 'def');
});

// ---------- room relay (v1.6.1, stage 2) ----------

test('relay: a reply mentioning another account forms a chain at round 1', () => {
  const plan = roomChat.planRelay({
    replyText: 'Siap, @Jojo lanjutkan.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-piu', round: 0, chainId: null, replyId: 'in-1',
  });
  assert.equal(plan.action, 'relay');
  assert.deepEqual(plan.targetIds, ['akun-jojo']);
  assert.equal(plan.round, 1);
  assert.equal(plan.chainId, 'in-1', 'rantai pertama memakai id balasan pemicu sebagai chainId');
});

test('relay: the chain continues with the same chainId at round 2', () => {
  const plan = roomChat.planRelay({
    replyText: '@Pi giliranmu.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-jojo', round: 1, chainId: 'in-1', replyId: 'in-2',
  });
  assert.equal(plan.action, 'relay');
  assert.equal(plan.round, 2);
  assert.equal(plan.chainId, 'in-1');
  assert.deepEqual(plan.targetIds, ['akun-pi']);
});

test('relay: the 3-round cap closes the chain instead of relaying a 4th hop', () => {
  assert.equal(roomChat.RELAY_MAX_ROUNDS, 3);
  const atCap = roomChat.planRelay({
    replyText: '@Piu lagi.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-pi', round: 3, chainId: 'in-1', replyId: 'in-4',
  });
  assert.equal(atCap.action, 'capped');
  assert.equal(atCap.chainId, 'in-1');
  const lastAllowed = roomChat.planRelay({
    replyText: '@Piu lagi.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-pi', round: 2, chainId: 'in-1', replyId: 'in-3',
  });
  assert.equal(lastAllowed.action, 'relay');
  assert.equal(lastAllowed.round, 3);
});

test('relay: self-mentions never relay to the sender', () => {
  const onlySelf = roomChat.planRelay({
    replyText: '@Piu aku sendiri.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-piu', round: 0, chainId: null, replyId: 'in-9',
  });
  assert.equal(onlySelf.action, 'none');
  const selfPlusOther = roomChat.planRelay({
    replyText: '@Piu dan @Jojo ya.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-piu', round: 0, chainId: null, replyId: 'in-9',
  });
  assert.equal(selfPlusOther.action, 'relay');
  assert.deepEqual(selfPlusOther.targetIds, ['akun-jojo']);
});

test('relay: a target named twice in one reply is targeted once per round', () => {
  const plan = roomChat.planRelay({
    replyText: '@Jojo @Jojo @Jojo lanjutkan.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-piu', round: 0, chainId: null, replyId: 'in-9',
  });
  assert.deepEqual(plan.targetIds, ['akun-jojo']);
});

test('relay: a reply without any mention goes nowhere', () => {
  const plan = roomChat.planRelay({
    replyText: 'Siap, sudah beres.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-piu', round: 0, chainId: null, replyId: 'in-9',
  });
  assert.deepEqual(plan, { action: 'none' });
});

test('relay: @semua in a reply relays to every other account, never the sender', () => {
  const plan = roomChat.planRelay({
    replyText: '@semua dengar ini.',
    accounts: ROOM_ACCOUNTS, senderId: 'akun-jojo', round: 1, chainId: 'in-1', replyId: 'in-2',
  });
  assert.equal(plan.action, 'relay');
  assert.deepEqual(plan.targetIds, ['akun-piu', 'akun-muse-akun-1', 'akun-pi']);
});

test('relay: relay entry carries the original sender attribution and survives a history round-trip', () => {
  const e = roomChat.relayEntry({
    id: 'out-r1', ts: 300, text: 'Siap, @Jojo lanjutkan.',
    targetIds: ['akun-jojo'], accounts: ROOM_ACCOUNTS,
    fromId: 'akun-piu', fromName: 'Piu', round: 1, chainId: 'in-1', inReplyTo: 'in-1',
  });
  assert.equal(e.kind, 'out');
  assert.equal(e.from, 'akun-piu');
  assert.deepEqual(e.relay, { fromId: 'akun-piu', fromName: 'Piu', round: 1, chainId: 'in-1', inReplyTo: 'in-1' });
  assert.deepEqual(e.targets.map(t => t.status), ['pending']);
  const h = roomChat.appendEntry(roomChat.emptyHistory(), e);
  const back = roomChat.parseHistory(JSON.stringify(h));
  assert.equal(back.entries.length, 1);
  assert.equal(back.entries[0].relay.fromName, 'Piu');
});

test('relay: markChainClosed flags a reply entry immutably', () => {
  const r = roomChat.replyEntry({ id: 'in-4', ts: 400, accountId: 'akun-pi', accountName: 'Pi', text: '@Piu lagi.', inReplyTo: 'out-r3' });
  const closed = roomChat.markChainClosed(r);
  assert.equal(closed.chainClosed, true);
  assert.equal(r.chainClosed, undefined, 'entri asal tidak berubah');
  const h = roomChat.appendEntry(roomChat.emptyHistory(), closed);
  const back = roomChat.parseHistory(JSON.stringify(h));
  assert.equal(back.entries[0].chainClosed, true);
});

test('relay: relaySendText wraps the forwarded text with its attribution', () => {
  const wrapped = roomChat.relaySendText('Siap, @Jojo lanjutkan.', 'Piu');
  assert.ok(wrapped.includes('Piu'), 'nama pengirim asal disebut');
  assert.ok(wrapped.includes('Siap, @Jojo lanjutkan.'), 'teks asli utuh di dalam bungkus');
  assert.ok(wrapped.length > 'Siap, @Jojo lanjutkan.'.length, 'ada awalan atribusi');
});

test('relay: wiring — main relays from captures and the shell renders relay entries', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(main.includes('planRelay'), 'main merencanakan relay dari balasan tertangkap');
  assert.ok(main.includes('MUSE_MULTI_TEST_RELAY'), 'hook uji lapangan relay ada');
  assert.ok(html.includes('roomRelayTag'), 'shell menampilkan penanda relay');
  assert.ok(html.includes('roomChainDone'), 'shell menampilkan penanda rantai selesai');
});

test('room autocomplete: mentionContext finds the @-token at the caret', () => {
  assert.deepEqual(roomChat.mentionContext('halo @Pi', 8), { start: 5, query: 'Pi' });
  assert.deepEqual(roomChat.mentionContext('@Muse Ak', 9), { start: 0, query: 'Muse Ak' });
  assert.deepEqual(roomChat.mentionContext('halo @Pi, cek', 8), { start: 5, query: 'Pi' });
  assert.deepEqual(roomChat.mentionContext('halo @', 6), { start: 5, query: '' });
  assert.deepEqual(roomChat.mentionContext('halo @Pi dan @Jo', 16), { start: 13, query: 'Jo' });
  assert.equal(roomChat.mentionContext('halo dunia', 10), null);
  assert.equal(roomChat.mentionContext('halo @Pi', 3), null, 'karet sebelum @ bukan konteks mention');
});

test('room autocomplete: suggestMentions filters by prefix, case-insensitive, space names included', () => {
  assert.deepEqual(roomChat.suggestMentions('halo @mu', 8, ROOM_ACCOUNTS).map(a => a.id), ['akun-muse-akun-1']);
  assert.deepEqual(roomChat.suggestMentions('halo @', 6, ROOM_ACCOUNTS).map(a => a.id), ROOM_ACCOUNTS.map(a => a.id));
  assert.deepEqual(roomChat.suggestMentions('halo @x', 7, ROOM_ACCOUNTS), []);
  assert.deepEqual(roomChat.suggestMentions('halo', 4, ROOM_ACCOUNTS), []);
  assert.deepEqual(roomChat.suggestMentions('@P', 2, ROOM_ACCOUNTS).map(a => a.id), ['akun-piu', 'akun-pi']);
});

test('room autocomplete: applyMention replaces the token and places the caret after it', () => {
  assert.deepEqual(roomChat.applyMention('halo @Pi', 8, 'Piu'), { text: 'halo @Piu ', caret: 10 });
  assert.deepEqual(roomChat.applyMention('@Mu halo', 3, 'Muse Akun 1'), { text: '@Muse Akun 1 halo', caret: 12 });
  assert.deepEqual(roomChat.applyMention('halo', 4, 'Piu'), { text: 'halo', caret: 4 }, 'tanpa konteks mention teks tidak berubah');
});

test('room progress: markTargetsCancelled flags only still-pending targets, immutably', () => {
  let e = roomChat.outgoingEntry({ id: 'm9', ts: 1, text: 'halo', targetIds: ['akun-piu', 'akun-jojo', 'akun-pi'], accounts: ROOM_ACCOUNTS });
  e = roomChat.setTargetStatus(e, 'akun-piu', 'sent', null);
  const c = roomChat.markTargetsCancelled(e, ['akun-jojo', 'akun-pi', 'akun-piu']);
  assert.deepEqual(c.targets.map(t => t.status), ['sent', 'cancelled', 'cancelled'], 'yang sudah terkirim tidak pernah ditulis ulang jadi dibatalkan');
  assert.equal(c.targets[1].reason, 'cancelled');
  assert.deepEqual(e.targets.map(t => t.status), ['sent', 'pending', 'pending'], 'entri asal tidak berubah');
});

test('room unread: nextRoomUnread counts arrivals only while the room is not being viewed', () => {
  assert.equal(roomChat.nextRoomUnread(0, false), 1);
  assert.equal(roomChat.nextRoomUnread(2, false), 3);
  assert.equal(roomChat.nextRoomUnread(5, true), 0);
  assert.equal(roomChat.nextRoomUnread(0, true), 0);
});

test('room capture: stableFeedText needs two equal consecutive samples', () => {
  assert.equal(roomChat.stableFeedText(['a', 'ab', 'ab']), 'ab');
  assert.equal(roomChat.stableFeedText(['a', 'ab']), null);
  assert.equal(roomChat.stableFeedText([null, 'x', 'x']), 'x');
  assert.equal(roomChat.stableFeedText(['x', null]), null);
  assert.equal(roomChat.stableFeedText([]), null);
  assert.equal(roomChat.stableFeedText(['sama']), null, 'satu sampel belum cukup');
});

test('room extras wiring: clear + cancel IPC, nav badge, progress row, suggest box (v1.6.1)', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const preload = fs.readFileSync(path.join(__dirname, '..', 'preload.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(main.includes("ipcMain.handle('room:clear'"), 'main menangani room:clear');
  assert.ok(main.includes("ipcMain.handle('room:cancel'"), 'main menangani room:cancel');
  assert.ok(preload.includes('clearRoom'), 'preload mengekspos clearRoom');
  assert.ok(preload.includes('cancelRoomSend'), 'preload mengekspos cancelRoomSend');
  assert.ok(html.includes('id="roomClearBtn"'), 'tombol bersihkan riwayat ada di ruang');
  assert.ok(html.includes('id="navRoomBadge"'), 'lencana belum-dibaca ada di nav ruang');
  assert.ok(html.includes('id="roomProgress"'), 'baris progres pengiriman ada di ruang');
  assert.ok(html.includes('id="roomSuggest"'), 'kotak saran @mention ada di ruang');
  assert.ok(html.includes('lib/room-chat.js'), 'shell memuat logika mention dari lib yang sama');
});

test('room UI: group-chat look — no target picker, header shows the member count (v1.6.1)', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(!html.includes('id="roomTargets"'), 'pemilih target "Kirim ke" sudah tidak ada');
  assert.ok(!html.includes('roomSel'), 'state pemilih target sudah tidak ada di shell');
  assert.ok(html.includes('id="roomMembers"'), 'header ruang menampilkan jumlah anggota');
  assert.ok(html.includes('sendRoom(text, null)'), 'pengiriman selalu dari teks saja (mention/broadcast)');
});

// ---------- v1.6.2: hidden scrollbars, settings copy, no-glitch room sends ----------

test('v1.6.2: the shell hides every scrollbar but keeps scrolling', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('scrollbar-width:none'), 'shell memakai scrollbar-width:none');
  assert.ok(html.includes('::-webkit-scrollbar'), 'shell menyembunyikan scrollbar webkit');
  assert.ok(html.includes('display:none'), 'aturan scrollbar webkit menyembunyikan tampilan');
});

test('v1.6.2: account views get the same hidden-scrollbar CSS injected', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  assert.ok(main.includes('insertCSS'), 'main menyuntikkan CSS ke view akun');
  assert.ok(main.includes('HIDE_SCROLLBAR_CSS'), 'CSS sembunyi-scrollbar punya konstanta sendiri');
});

test('v1.6.2: non-active account views stay parked visible, never hidden', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  assert.ok(main.includes('parkedBoundsFor'), 'layout memakai batas parkir untuk view non-aktif');
  const layoutSeg = main.slice(main.indexOf('function layout()'), main.indexOf('// Reply detection'));
  assert.ok(layoutSeg.includes('parkedBoundsFor'), 'layout() memarkir view non-aktif');
  assert.ok(!layoutSeg.includes('setVisible(id === activeId)'), 'logika sembunyi-total lama sudah tidak ada');
});

test('v1.6.2: room sends never present an account view', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const sendSeg = main.slice(main.indexOf('async function roomSendToAccount'), main.indexOf('// One room send at a time'));
  assert.ok(sendSeg.length > 100, 'segmen kirim per akun ditemukan');
  assert.ok(!sendSeg.includes('switchTo('), 'roomSendToAccount tidak menampilkan view akun');
  const fanSeg = main.slice(main.indexOf('async function roomSendMessage'), main.indexOf('function createView'));
  assert.ok(fanSeg.length > 100, 'segmen fan-out ditemukan');
  assert.ok(!fanSeg.includes('switchTo('), 'fan-out broadcast/relay tidak berpindah pandangan');
  assert.ok(!fanSeg.includes('prevActiveId'), 'blok pulihkan-pandangan sudah dihapus');
});

// ---------- v1.6.3: dedicated room conversations, roles/accents, search, export ----------

const accountMeta = require('../lib/account-meta');
const roomThreads = require('../lib/room-threads');

test('v1.6.3 account-meta: the eight known accounts carry their division and accent', () => {
  const want = {
    Jojo: ['Mashiro Game Dev', '#f48fb1'],
    Piu: ['Kane Trades', '#ffb74d'],
    Miyung: ['Pican Dev', '#4db6ac'],
    Ponyo: ['Hoshi Picks + Ao Media', '#ba68c8'],
    Milky: ['Hikari Works', '#81c784'],
    Momo: ['Cadangan cabang', '#64b5f6'],
    Bubu: ['Cadangan cabang', '#e57373'],
    Muci: ['Kantor pusat', '#ffd54f'],
  };
  for (const [name, [role, accent]] of Object.entries(want)) {
    assert.deepEqual(accountMeta.metaFor({ name, color: 'blue' }), { role, accent }, name);
  }
  // Matching is by trimmed, case-insensitive name.
  assert.equal(accountMeta.metaFor({ name: '  piu ' }).role, 'Kane Trades');
  assert.equal(accountMeta.metaFor({ name: 'JOJO' }).accent, '#f48fb1');
});

test('v1.6.3 account-meta: unknown accounts fall back to their palette colour and no role', () => {
  assert.deepEqual(accountMeta.metaFor({ name: 'Zorro', color: 'red' }), { role: '', accent: '#d64550' });
  assert.deepEqual(accountMeta.metaFor({ name: 'Zorro' }), { role: '', accent: '#2f6fed' });
  assert.deepEqual(accountMeta.metaFor(null), { role: '', accent: '#2f6fed' });
  assert.deepEqual(accountMeta.metaFor({}), { role: '', accent: '#2f6fed' });
});

test('v1.6.3 account-meta: memberStatus priority is answering > failed > online > idle', () => {
  assert.equal(accountMeta.memberStatus({ answering: true, failed: true, loggedIn: true }), 'answering');
  assert.equal(accountMeta.memberStatus({ answering: false, failed: true, loggedIn: true }), 'failed');
  assert.equal(accountMeta.memberStatus({ answering: false, failed: false, loggedIn: true }), 'online');
  assert.equal(accountMeta.memberStatus({ answering: false, failed: false, loggedIn: false }), 'idle');
  assert.equal(accountMeta.memberStatus({}), 'idle');
});

test('v1.6.3 room-threads: store round-trips and updates are immutable', () => {
  let s = roomThreads.emptyThreads();
  assert.equal(roomThreads.threadUrlFor(s, 'a1'), null);
  const url = 'https://muse.ai/chat/abc-123';
  s = roomThreads.withThread(s, 'a1', url, 42);
  assert.equal(roomThreads.threadUrlFor(s, 'a1'), url);
  const back = roomThreads.parseThreads(JSON.stringify(s));
  assert.equal(roomThreads.threadUrlFor(back, 'a1'), url);
  assert.equal(back.threads.a1.ts, 42);
  const s2 = roomThreads.withoutThread(s, 'a1');
  assert.equal(roomThreads.threadUrlFor(s2, 'a1'), null);
  assert.equal(roomThreads.threadUrlFor(s, 'a1'), url, 'store lama tidak ikut berubah');
});

test('v1.6.3 room-threads: parse is defensive — malformed data becomes an empty store', () => {
  assert.deepEqual(roomThreads.parseThreads('bukan json'), { version: 1, threads: {} });
  assert.deepEqual(roomThreads.parseThreads('{"threads":null}'), { version: 1, threads: {} });
  assert.deepEqual(roomThreads.parseThreads(null), { version: 1, threads: {} });
  const mixed = roomThreads.parseThreads(JSON.stringify({
    threads: {
      good: { url: 'https://muse.ai/chat/x', ts: 7 },
      bad: { url: 'http://bukan-https.example/x', ts: 1 },
      worse: { nope: true },
    },
  }));
  assert.equal(roomThreads.threadUrlFor(mixed, 'good'), 'https://muse.ai/chat/x');
  assert.equal(roomThreads.threadUrlFor(mixed, 'bad'), null);
  assert.equal(roomThreads.threadUrlFor(mixed, 'worse'), null);
});

test('v1.6.3 room-threads: isThreadUrl accepts only real conversation pages on the app origin', () => {
  const home = 'https://muse.ai';
  assert.equal(roomThreads.isThreadUrl('https://muse.ai/chat/abc', home), true);
  assert.equal(roomThreads.isThreadUrl('https://muse.ai/', home), false, 'beranda bukan percakapan');
  assert.equal(roomThreads.isThreadUrl('https://muse.ai', home), false);
  assert.equal(roomThreads.isThreadUrl('https://example.com/chat/abc', home), false, 'origin lain ditolak');
  assert.equal(roomThreads.isThreadUrl('https://muse.ai/login', home), false, 'halaman masuk ditolak');
  assert.equal(roomThreads.isThreadUrl('', home), false);
  assert.equal(roomThreads.isThreadUrl(null, home), false);
});

test('v1.6.3 room search: filterMessages matches text and sender names, blank query returns all', () => {
  const entries = [
    roomChat.replyEntry({ id: 'i1', ts: 1, accountId: 'akun-piu', accountName: 'Piu', text: 'cek XAUUSD pagi ini', inReplyTo: 'o1' }),
    roomChat.replyEntry({ id: 'i2', ts: 2, accountId: 'akun-jojo', accountName: 'Jojo', text: 'mock dermaga lagi dibuat', inReplyTo: 'o1' }),
    roomChat.relayEntry({
      id: 'o2', ts: 3, text: 'lanjutkan ya', targetIds: ['akun-jojo'], accounts: ROOM_ACCOUNTS,
      fromId: 'akun-piu', fromName: 'Piu', round: 1, chainId: 'c1', inReplyTo: 'i1',
    }),
  ];
  assert.equal(roomChat.filterMessages(entries, '').length, 3);
  assert.equal(roomChat.filterMessages(entries, '   ').length, 3);
  assert.deepEqual(roomChat.filterMessages(entries, 'xauusd').map(e => e.id), ['i1']);
  assert.deepEqual(roomChat.filterMessages(entries, 'DERMAGA').map(e => e.id), ['i2'], 'pencarian tidak peka huruf besar/kecil');
  assert.deepEqual(roomChat.filterMessages(entries, 'piu').map(e => e.id), ['i1', 'o2'], 'nama pengirim ikut dicari, termasuk pengirim relay');
  assert.deepEqual(roomChat.filterMessages(entries, 'tidak-ada'), []);
  assert.deepEqual(roomChat.filterMessages(null, 'x'), []);
});

test('v1.6.3 room export: exportMarkdown renders owner, reply, relay direction and failures', () => {
  const entries = [
    roomChat.outgoingEntry({ id: 'o1', ts: 1764900000000, text: 'halo semua', targetIds: ['akun-piu'], accounts: ROOM_ACCOUNTS }),
    roomChat.replyEntry({ id: 'i1', ts: 1764900060000, accountId: 'akun-piu', accountName: 'Piu', text: 'siap.', inReplyTo: 'o1' }),
    roomChat.relayEntry({
      id: 'o2', ts: 1764900120000, text: 'lanjutkan ya', targetIds: ['akun-jojo'], accounts: ROOM_ACCOUNTS,
      fromId: 'akun-piu', fromName: 'Piu', round: 2, chainId: 'c1', inReplyTo: 'i1',
    }),
  ];
  entries[0] = roomChat.setTargetStatus(entries[0], 'akun-piu', 'failed', 'login');
  const md = roomChat.exportMarkdown(entries, {
    title: 'Ruang Obrolan Muse Hub', you: 'Kamu', relay: 'Relay', round: 'Ronde {n}', chainDone: 'Rantai relay ditutup.',
  });
  assert.ok(md.startsWith('# Ruang Obrolan Muse Hub'));
  assert.ok(md.includes('**Kamu**'), 'entri pemilik memakai label pemilik');
  assert.ok(md.includes('**Piu**'), 'entri balasan memakai nama akun');
  assert.ok(md.includes('Piu \u2192 Jojo'), 'arah relay tampil di kepala entri ekspor');
  assert.ok(md.includes('Relay \u00B7 Ronde 2'), 'penanda relay + ronde ikut tampil');
  assert.ok(md.includes('Piu: failed'), 'target yang gagal dicatat di bawah pesannya');
  assert.ok(md.includes('halo semua') && md.includes('siap.') && md.includes('lanjutkan ya'));
  assert.equal(roomChat.exportMarkdown([], { title: 'X' }), '# X\n');
  assert.equal(typeof roomChat.exportMarkdown(null, null), 'string');
});

test('v1.6.3 wiring: dedicated threads, export, strip and search are carried end to end', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const preload = fs.readFileSync(path.join(__dirname, '..', 'preload.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(main.includes('room-threads.json'), 'penanda percakapan ruang persisten di userData');
  assert.ok(main.includes('ensureRoomThread'), 'kirim ruang menavigasi ke percakapan khusus');
  assert.ok(main.includes('clearRoomData'), 'bersihkan riwayat mereset penanda percakapan');
  assert.ok(main.includes("ipcMain.handle('room:export'"), 'main menangani room:export');
  assert.ok(main.includes('showSaveDialog'), 'ekspor memakai dialog simpan native');
  assert.ok(preload.includes('exportRoom'), 'preload mengekspos exportRoom');
  assert.ok(html.includes('id="roomStrip"'), 'shell punya strip anggota');
  assert.ok(html.includes('id="roomSearchInput"'), 'shell punya kolom cari ruang');
  assert.ok(html.includes('id="roomExportBtn"'), 'shell punya tombol Ekspor');
  assert.ok(html.includes('filterMessages'), 'shell menyaring timeline dengan logika bersama');
  // The @name chip row above the composer was refused by the Owner:
  // it must not exist in the shell.
  assert.ok(!html.includes('roomChips'), 'tidak ada deretan chip @nama di atas komposer');
  assert.ok(!html.includes('chipSemua'), 'tidak ada chip @Semua');
});

test('v1.6.3 i18n: the new room keys exist in both dictionaries', () => {
  const dict = require('../lib/i18n-dict');
  const keys = ['roomMembersAnswering', 'roomMember_online', 'roomMember_answering', 'roomMember_idle',
    'roomMember_failed', 'roomSearchBtn', 'roomSearchPlaceholder', 'roomSearchClose', 'roomSearchNone',
    'roomExportBtn', 'roomExported', 'roomExportFailed', 'roomExportTitle'];
  for (const lang of ['id', 'en']) {
    for (const k of keys) {
      assert.equal(typeof dict[lang][k], 'string', lang + '.' + k + ' harus ada');
      assert.ok(dict[lang][k].length > 0, lang + '.' + k + ' tidak boleh kosong');
    }
  }
});

// ---------- hub data (v1.6.4: Stok Konten + Daftar Skill) ----------

const hubData = require('../lib/hub-data');

const HUB_SAMPLE = JSON.stringify({
  kind: 'muse-hub-data',
  version: 1,
  exported_at: '2026-12-05T12:20:00+09:00',
  bank_refreshed_at: '2026-12-04T23:15:50.855Z',
  summary: { ready: 20, scheduled: 3, awaiting: 1, on_hold: 4, pipeline: 24, published: 105 },
  awaiting: [
    { id: 201, channel_id: 5, channel_name: 'Why Japan?', title: 'Why Japan? Ep 09', format: 'video', planned_at: '2026-12-06T03:00:00.000Z', on_hold: false, arc_name: null, arc_part: null },
    { id: 202, channel_id: 9, channel_name: 'SeandainyaPOV', title: 'Kereta Langit Part 6', format: 'shorts', planned_at: null, on_hold: true, arc_name: 'Kereta Langit', arc_part: 6 },
  ],
  channels: [
    { id: 5, name: 'Why Japan?', handle: '@why.japandaily', language: 'EN', daily_target: 2, pipeline: [
      { id: 201, title: 'Why Japan? Ep 09', status: 'awaiting_verdict', planned_at: '2026-12-06T03:00:00.000Z', uploaded: true, scheduled: false, on_hold: false, arc_name: null, arc_part: null, format: 'video' },
      { id: 203, title: 'Why Japan? Ep 10', status: 'ready', planned_at: '2026-12-06T06:30:00.000Z', uploaded: false, scheduled: false, on_hold: false, arc_name: null, arc_part: null, format: 'video' },
    ] },
  ],
  skills: {
    total: 5,
    groups: [
      { id: 'trading', name_id: 'Trading', name_en: 'Trading', desc_id: 'd', desc_en: 'd', count: 3, names: ['kane-trades-position-sizer', 'kane-trades-journal-core', 'kane-trades-postmortem'] },
      { id: 'umum', name_id: 'Umum', name_en: 'General', desc_id: 'd', desc_en: 'd', count: 2, names: ['documents', 'scheduling'] },
    ],
  },
});

test('hub-data: parse accepts a valid payload and keeps the panels\u2019 fields', () => {
  const d = hubData.parseHubData(HUB_SAMPLE);
  assert.ok(d, 'payload valid harus lolos');
  assert.equal(d.summary.ready, 20);
  assert.equal(d.awaiting.length, 2);
  assert.equal(d.channels[0].pipeline.length, 2);
  assert.equal(d.skills.total, 5);
  assert.equal(d.skills.groups[0].names.length, 3);
});

test('hub-data: parse rejects garbage, wrong kind, and non-object skills', () => {
  assert.equal(hubData.parseHubData('bukan json'), null);
  assert.equal(hubData.parseHubData('{"kind":"lain"}'), null);
  assert.equal(hubData.parseHubData(''), null);
  assert.equal(hubData.parseHubData(null), null);
  const bad = JSON.parse(HUB_SAMPLE); bad.skills = 42;
  assert.equal(hubData.parseHubData(JSON.stringify(bad)), null);
});

test('hub-data: summarize recomputes the chips from channels when summary is absent', () => {
  const raw = JSON.parse(HUB_SAMPLE);
  delete raw.summary;
  const d = hubData.parseHubData(JSON.stringify(raw));
  const s = hubData.summarize(d);
  // channel sample: 1 awaiting + 1 ready; the held awaiting card counts as held, not ready
  assert.equal(s.awaiting, 2);
  assert.equal(s.on_hold, 1);
  assert.equal(s.ready, 1);
  assert.equal(s.scheduled, 0);
});

test('hub-data: summarize prefers the exporter summary when present', () => {
  const d = hubData.parseHubData(HUB_SAMPLE);
  const s = hubData.summarize(d);
  assert.deepEqual(s, { ready: 20, scheduled: 3, awaiting: 1, on_hold: 4, pipeline: 24, published: 105 });
});

test('hub-data: decisions outbox parses line by line and skips broken lines', () => {
  const text = [
    JSON.stringify({ decision_id: 'd1', video_id: 201, decision: 'acc', at: '2026-12-05T12:21:00+09:00' }),
    'baris rusak',
    JSON.stringify({ decision_id: 'd2', video_id: 202, decision: 'tunda', at: '2026-12-05T12:22:00+09:00' }),
    JSON.stringify({ video_id: 203, decision: 'acc' }),
    '',
  ].join('\n');
  const rows = hubData.parseOutbox(text);
  assert.equal(rows.length, 2);
  assert.equal(rows[0].decision_id, 'd1');
  assert.equal(rows[1].decision, 'tunda');
});

test('hub-data: pendingMap drops decisions the VM already acknowledged', () => {
  const rows = hubData.parseOutbox([
    JSON.stringify({ decision_id: 'd1', video_id: 201, decision: 'acc', at: 'x' }),
    JSON.stringify({ decision_id: 'd2', video_id: 202, decision: 'tunda', at: 'y' }),
    JSON.stringify({ decision_id: 'd3', video_id: 201, decision: 'revisi', at: 'z' }),
  ].join('\n'));
  const pending = hubData.pendingMap(rows, ['d1']);
  assert.equal(pending['201'].decision_id, 'd3', 'keputusan terakhir per video yang berlaku');
  assert.equal(pending['202'].decision, 'tunda');
  assert.equal(pending['999'], undefined);
});

test('hub-data: canDecide blocks ACC on held arc stock but allows Revisi and Tunda', () => {
  const held = { on_hold: true };
  const free = { on_hold: false };
  assert.equal(hubData.canDecide(held, 'acc'), false);
  assert.equal(hubData.canDecide(held, 'revisi'), true);
  assert.equal(hubData.canDecide(held, 'tunda'), true);
  assert.equal(hubData.canDecide(free, 'acc'), true);
  assert.equal(hubData.canDecide(free, 'bogus'), false);
});

test('hub-data: planLabel reads planned_at as a JST slot (today / tomorrow / date)', () => {
  // 2026-12-05 12:00 JST == 2026-12-05T03:00:00Z
  const now = Date.parse('2026-12-05T03:00:00.000Z');
  const today = hubData.planLabel('2026-12-05T09:00:00.000Z', now); // 18:00 JST today
  assert.equal(today.kind, 'today');
  assert.equal(today.time, '18.00');
  const tomorrow = hubData.planLabel('2026-12-05T15:30:00.000Z', now); // 00:30 JST tomorrow
  assert.equal(tomorrow.kind, 'tomorrow');
  assert.equal(tomorrow.time, '00.30');
  const later = hubData.planLabel('2026-12-08T09:30:00.000Z', now); // 8 Dec 18:30 JST
  assert.equal(later.kind, 'date');
  assert.equal(later.day, 8);
  assert.equal(later.month, 12);
  assert.equal(hubData.planLabel(null, now).kind, 'none');
});

test('v1.6.4 wiring: nav entries, panels, IPC and preload for Stok Konten + Daftar Skill', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const preload = fs.readFileSync(path.join(__dirname, '..', 'preload.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('id="navStock"'), 'shell punya menu Stok Konten');
  assert.ok(html.includes('id="navSkills"'), 'shell punya menu Daftar Skill');
  assert.ok(html.includes('id="stockPage"'), 'shell punya panel Stok Konten');
  assert.ok(html.includes('id="skillsPage"'), 'shell punya panel Daftar Skill');
  assert.ok(html.includes('renderStock'), 'shell merender panel stok');
  assert.ok(html.includes('renderSkills'), 'shell merender panel skill');
  assert.ok(main.includes("ipcMain.handle('hub:get'"), 'main menangani hub:get');
  assert.ok(main.includes("ipcMain.handle('hub:decide'"), 'main menangani hub:decide');
  assert.ok(main.includes('hub-data.json'), 'main membaca berkas data hub dari userData');
  assert.ok(main.includes('hub-decisions-out.jsonl'), 'main menulis antrean keputusan hub');
  assert.ok(preload.includes('getHubData'), 'preload mengekspos getHubData');
  assert.ok(preload.includes('decideHub'), 'preload mengekspos decideHub');
});

test('v1.6.4 i18n: the stock and skill keys exist in both dictionaries', () => {
  const dict = require('../lib/i18n-dict');
  const keys = ['navStock', 'navSkills', 'navNew', 'stockTitle', 'stockSub', 'stockRefresh', 'stockRefreshing',
    'stockReady', 'stockScheduled', 'stockAwaiting', 'stockHeld', 'stockAwaitTitle', 'stockAwaitHint',
    'stockChannelsTitle', 'stockEmpty', 'stockNoData', 'stockNoDataHint', 'stockDecisionAcc',
    'stockDecisionRevise', 'stockDecisionPostpone', 'stockDecisionRecorded', 'stockHeldWarn',
    'stockHeldTag', 'stockPillReady', 'stockPillScheduled', 'stockPillAwaiting', 'stockPillHeld',
    'stockPillProduction', 'stockPillScript', 'stockPillQueued', 'stockToday', 'stockTomorrow',
    'stockPerDay', 'skillsTitle', 'skillsSub', 'skillsTotal', 'skillsCustomFirst', 'skillsEmpty', 'skillsMore'];
  for (const lang of ['id', 'en']) {
    for (const k of keys) {
      assert.equal(typeof dict[lang][k], 'string', lang + '.' + k + ' harus ada');
      assert.ok(dict[lang][k].length > 0, lang + '.' + k + ' tidak boleh kosong');
    }
  }
});

// ---------- v1.7: generic work boards (Papan Kerja) ----------

const HUB_V2_SAMPLE = JSON.stringify({
  kind: 'muse-hub-data',
  version: 2,
  exported_at: '2026-12-05T13:20:00+09:00',
  bank_refreshed_at: '2026-12-05T04:00:00.000Z',
  summary: { ready: 20, scheduled: 3, awaiting: 1, on_hold: 4, pipeline: 24, published: 105 },
  awaiting: [],
  channels: [],
  skills: { total: 0, groups: [] },
  boards: [
    {
      id: 'stok-konten', name_id: 'Stok Konten', name_en: 'Content Stock', icon: 'film',
      sub_id: 'Isi Bank Konten kantor, tampil di sini', sub_en: 'The office Content Bank, shown here',
      summary: [{ key: 'ready', label_id: 'siap tayang', label_en: 'ready to air', value: 20, tone: 'blue' }],
      decisions: [
        { id: 'acc', label_id: 'ACC', label_en: 'Approve', to: 'ready' },
        { id: 'revisi', label_id: 'Revisi', label_en: 'Revise', to: 'in_production' },
        { id: 'tunda', label_id: 'Tunda', label_en: 'Postpone', to: null },
      ],
      awaiting_title_id: 'MENUNGGU ACC', awaiting_title_en: 'AWAITING APPROVAL',
      awaiting_empty_id: 'kosong', awaiting_empty_en: 'empty',
      foot_id: 'kaki', foot_en: 'foot',
      awaiting: [
        { id: 'v201', title: 'Ep 09', detail_id: 'slot besok 12.00', detail_en: 'slot tomorrow 12.00', tags: [{ text: 'Why Japan?', tone: '' }], chips: [], status_key: 'awaiting', awaiting: true, locked: false, lock_note_id: null, lock_note_en: null, video_id: 201, planned_at: null },
      ],
      groups: [
        { id: 'ch5', title_id: 'Why Japan?', title_en: 'Why Japan?', sub_id: '12.00', sub_en: '12.00', items: [
          { id: 'v201', title: 'Ep 09', detail_id: '', detail_en: '', tags: [], chips: [{ label_id: 'Menunggu ACC', label_en: 'Awaiting approval', tone: 'jadwal' }], status_key: 'awaiting', awaiting: false, locked: false, lock_note_id: null, lock_note_en: null, video_id: 201, planned_at: '2026-12-06T03:00:00.000Z' },
        ] },
      ],
    },
    {
      id: 'microstock', name_id: 'Microstock', name_en: 'Microstock', icon: 'image',
      sub_id: 'Papan dari antrean Pinkle Vault', sub_en: 'Board from the Pinkle Vault queue',
      summary: [{ key: 'lulus_qc', label_id: 'lulus QC', label_en: 'passed QC', value: 189, tone: 'green' }],
      decisions: [
        { id: 'acc', label_id: 'ACC', label_en: 'Approve', to: 'produksi' },
        { id: 'revisi', label_id: 'Revisi', label_en: 'Revise', to: null },
        { id: 'tunda', label_id: 'Tunda', label_en: 'Postpone', to: null },
      ],
      awaiting_title_id: 'MENUNGGU KEPUTUSAN', awaiting_title_en: 'AWAITING A DECISION',
      awaiting_empty_id: 'kosong', awaiting_empty_en: 'empty',
      foot_id: 'kaki', foot_en: 'foot',
      awaiting: [
        { id: 'kw-36', title: 'Great Wall of China — set 12 aset', detail_id: 'd', detail_en: 'd', tags: [{ text: 'SLATE R', tone: '' }], chips: [], status_key: 'belum', awaiting: true, locked: false, lock_note_id: null, lock_note_en: null, video_id: null, planned_at: null },
        { id: 'aset-O03', title: 'Set O03 — kasus regen khusus', detail_id: 'd', detail_en: 'd', tags: [{ text: 'TERKUNCI — REGEN DITAHAN', tone: 'red' }], chips: [], status_key: 'belum', awaiting: true, locked: true, lock_note_id: 'Dipegang di luar antrean biasa.', lock_note_en: 'Held outside the regular queue.', video_id: null, planned_at: null },
      ],
      groups: [
        { id: 'keywords', title_id: 'KELOMPOK PER KEYWORD', title_en: 'GROUPS BY KEYWORD', sub_id: 'jalur aset per set', sub_en: 'asset path per set', items: [
          { id: 'kw-46', title: 'Corn Hole', detail_id: 'Slate Q3 · 12 aset', detail_en: 'Slate Q3 · 12 assets', tags: [], chips: [{ label_id: 'Lulus QC', label_en: 'Passed QC', tone: 'qc' }], status_key: 'lulus_qc', awaiting: false, locked: false, lock_note_id: null, lock_note_en: null, video_id: null, planned_at: null },
        ] },
      ],
    },
  ],
});

test('v1.7 boards: parse accepts a v2 payload and keeps both boards whole', () => {
  const d = hubData.parseHubData(HUB_V2_SAMPLE);
  assert.ok(d, 'payload v2 harus lolos');
  assert.equal(d.boards.length, 2);
  assert.equal(d.boards[0].id, 'stok-konten');
  assert.equal(d.boards[1].id, 'microstock');
  assert.equal(d.boards[1].icon, 'image');
  assert.equal(d.boards[1].summary[0].value, 189);
  assert.equal(d.boards[1].decisions.length, 3);
  assert.equal(d.boards[1].awaiting.length, 2);
  assert.equal(d.boards[1].awaiting[1].locked, true);
  assert.equal(d.boards[1].groups[0].items[0].chips[0].tone, 'qc');
});

test('v1.7 boards: a legacy v1 payload synthesizes the Stok Konten board', () => {
  const d = hubData.parseHubData(HUB_SAMPLE);
  assert.ok(d);
  assert.equal(d.boards.length, 1, 'payload lama tetap menghasilkan satu papan');
  const b = d.boards[0];
  assert.equal(b.id, 'stok-konten');
  assert.equal(b.icon, 'film');
  assert.deepEqual(b.decisions.map(x => x.id), ['acc', 'revisi', 'tunda']);
  assert.equal(b.awaiting.length, 2);
  const held = b.awaiting.find(i => i.video_id === 202);
  assert.equal(held.locked, true, 'item ditahan menjadi item terkunci di papan generik');
  const free = b.awaiting.find(i => i.video_id === 201);
  assert.equal(free.locked, false);
  assert.equal(b.groups.length, 1, 'kelompok berasal dari channel');
  assert.equal(b.groups[0].items.length, 2);
  assert.equal(b.summary.find(c => c.key === 'ready').value, 20, 'chip dari ringkasan ekspor');
});

test('v1.7 boards: a malformed boards field degrades to the synthesized board, never null', () => {
  const raw = JSON.parse(HUB_SAMPLE);
  raw.boards = 'bukan array';
  const d = hubData.parseHubData(JSON.stringify(raw));
  assert.ok(d);
  assert.equal(d.boards.length, 1);
  assert.equal(d.boards[0].id, 'stok-konten');
  const raw2 = JSON.parse(HUB_V2_SAMPLE);
  raw2.boards = [{ id: 42 }, { name_id: 'tanpa id' }, raw2.boards[1]];
  const d2 = hubData.parseHubData(JSON.stringify(raw2));
  assert.equal(d2.boards.length, 1, 'papan tanpa id string dibuang');
  assert.equal(d2.boards[0].id, 'microstock');
});

test('v1.8.1 boards: an explicit empty boards array is respected, no board synthesized', () => {
  const raw = JSON.parse(HUB_V2_SAMPLE);
  raw.boards = [];
  const d = hubData.parseHubData(JSON.stringify(raw));
  assert.ok(d);
  assert.equal(d.boards.length, 0, 'boards kosong eksplisit = tidak ada papan');
});

test('v1.7 boards: findBoardItem locates items across boards and misses cleanly', () => {
  const d = hubData.parseHubData(HUB_V2_SAMPLE);
  const hit = hubData.findBoardItem(d, 'microstock', 'kw-36');
  assert.ok(hit);
  assert.equal(hit.board.id, 'microstock');
  assert.equal(hit.item.title, 'Great Wall of China — set 12 aset');
  const inGroup = hubData.findBoardItem(d, 'microstock', 'kw-46');
  assert.ok(inGroup, 'item di kelompok juga ketemu');
  assert.equal(hubData.findBoardItem(d, 'microstock', 'tidak-ada'), null);
  assert.equal(hubData.findBoardItem(d, 'papan-hantu', 'kw-36'), null);
  assert.equal(hubData.findBoardItem(null, 'microstock', 'kw-36'), null);
});

test('v1.7 boards: canDecideBoard — a locked item rejects EVERY decision', () => {
  const d = hubData.parseHubData(HUB_V2_SAMPLE);
  const board = d.boards[1];
  const locked = board.awaiting[1];
  const free = board.awaiting[0];
  for (const dec of ['acc', 'revisi', 'tunda']) {
    assert.equal(hubData.canDecideBoard(board, locked, dec), false, 'terkunci menolak ' + dec);
    assert.equal(hubData.canDecideBoard(board, free, dec), true, 'bebas menerima ' + dec);
  }
  assert.equal(hubData.canDecideBoard(board, free, 'bogus'), false, 'keputusan di luar konfigurasi papan ditolak');
  assert.equal(hubData.canDecideBoard(null, free, 'acc'), false);
  assert.equal(hubData.canDecideBoard(board, null, 'acc'), false);
});

test('v1.7 boards: generic outbox rows parse, map to board keys, and drop acked ids', () => {
  const text = [
    JSON.stringify({ decision_id: 'g1', board_id: 'microstock', item_id: 'kw-36', decision: 'acc', at: '2026-12-05T13:21:00+09:00' }),
    JSON.stringify({ decision_id: 'g2', board_id: 'microstock', item_id: 'kw-36', decision: 'tunda', at: '2026-12-05T13:22:00+09:00' }),
    JSON.stringify({ decision_id: 'g3', board_id: 'microstock', item_id: 'aset-O03', decision: 'acc', at: 'x' }),
    JSON.stringify({ decision_id: 'l1', video_id: 201, decision: 'revisi', at: 'y' }),
    JSON.stringify({ decision_id: 'g4', board_id: 'microstock', decision: 'acc' }),
    'baris rusak',
  ].join('\n');
  const rows = hubData.parseOutbox(text);
  assert.equal(rows.length, 4, 'baris generik + lama lolos, baris tanpa item_id dibuang');
  const pending = hubData.pendingBoardMap(rows, ['g3']);
  assert.equal(pending['microstock:kw-36'].decision_id, 'g2', 'keputusan terbaru per item yang berlaku');
  assert.equal(pending['microstock:aset-O03'], undefined, 'yang sudah di-ack hilang');
  assert.equal(pending['stok-konten:v201'].decision, 'revisi', 'baris lama dipetakan ke papan stok');
});

test('v1.7 boards: buildDecisionRow emits the documented generic shape', () => {
  const row = hubData.buildDecisionRow({ boardId: 'microstock', itemId: 'kw-36', decision: 'acc', seq: 7, now: new Date('2026-12-05T04:23:00.000Z') });
  assert.equal(row.board_id, 'microstock');
  assert.equal(row.item_id, 'kw-36');
  assert.equal(row.decision, 'acc');
  assert.equal(row.at, '2026-12-05T04:23:00.000Z');
  assert.ok(row.decision_id.startsWith('hd-'));
  assert.equal('video_id' in row, false, 'tanpa video_id bila item bukan video');
  const vrow = hubData.buildDecisionRow({ boardId: 'stok-konten', itemId: 'v201', decision: 'revisi', videoId: 201, seq: 8, now: new Date('2026-12-05T04:24:00.000Z') });
  assert.equal(vrow.video_id, 201, 'item stok membawa video_id untuk konsumen lama');
});

test('v1.7 hub source: resolveDataPath prefers a chosen file, falls back to the default', () => {
  assert.equal(hubData.resolveDataPath('/lain/hub-data.json', '/app/hub-data.json'), '/lain/hub-data.json');
  assert.equal(hubData.resolveDataPath('', '/app/hub-data.json'), '/app/hub-data.json');
  assert.equal(hubData.resolveDataPath(null, '/app/hub-data.json'), '/app/hub-data.json');
  assert.equal(hubData.resolveDataPath('   ', '/app/hub-data.json'), '/app/hub-data.json');
  assert.equal(hubData.resolveDataPath(42, '/app/hub-data.json'), '/app/hub-data.json');
});

test('v1.7 meta: overrides parse defensively and win over the built-in map', () => {
  const am = require('../lib/account-meta');
  assert.deepEqual(am.parseMetaOverrides('bukan json'), {});
  assert.deepEqual(am.parseMetaOverrides(''), {});
  const ov = am.parseMetaOverrides(JSON.stringify({
    jojo: { role: 'Divisi Baru', accent: '#123abc' },
    piu: { accent: 'bukan-warna' },
    miyung: { role: 42 },
    rando: { role: 'Tim Rando', accent: '#AABBCC' },
  }));
  assert.deepEqual(ov.jojo, { role: 'Divisi Baru', accent: '#123abc' });
  assert.equal(ov.piu, undefined, 'aksen tidak sah: entri dibuang');
  assert.equal(ov.miyung, undefined, 'label bukan string: entri dibuang');
  assert.equal(ov.rando.accent, '#aabbcc', 'aksen dinormalkan huruf kecil');
  const acct = { name: 'Jojo', color: 'pink' };
  assert.deepEqual(am.metaFor(acct), { role: 'Mashiro Game Dev', accent: '#f48fb1' }, 'tanpa override = bawaan lama');
  assert.deepEqual(am.metaFor(acct, ov), { role: 'Divisi Baru', accent: '#123abc' }, 'override menang');
  assert.deepEqual(am.metaFor({ name: 'Rando', color: 'blue' }, ov), { role: 'Tim Rando', accent: '#aabbcc' }, 'akun tak dikenal pun bisa diberi label');
  assert.deepEqual(am.metaFor(acct, { jojo: { role: 'Cuma Label' } }), { role: 'Cuma Label', accent: '#f48fb1' }, 'override sebagian: bidang lain tetap bawaan');
});

test('v1.7 wiring: board nav, meta editor, data source and generic decide are carried end to end', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const preload = fs.readFileSync(path.join(__dirname, '..', 'preload.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('id="boardNav"'), 'sidebar punya wadah navigasi papan');
  assert.ok(html.includes('data-i18n="boardSection"'), 'judul seksi PAPAN KERJA dari kamus');
  assert.ok(!html.includes('id="boardAdd"'), 'tidak ada tombol tambah di samping PAPAN KERJA');
  assert.ok(html.includes('activeBoardId'), 'shell melacak papan aktif');
  assert.ok(html.includes('renderBoardNav'), 'shell membangun navigasi papan dari data');
  assert.ok(html.includes('BOARD_ICONS'), 'shell memetakan nama ikon data ke SVG garis');
  assert.ok(html.includes('id="metaEditorList"'), 'Pengaturan punya editor label divisi');
  assert.ok(html.includes('id="hubSourcePath"'), 'Pengaturan menampilkan lokasi berkas data papan');
  assert.ok(html.includes('id="hubSourcePickBtn"'), 'Pengaturan punya tombol pilih berkas data');
  assert.ok(main.includes("ipcMain.handle('meta:set'"), 'main menangani meta:set');
  assert.ok(main.includes("ipcMain.handle('meta:reset'"), 'main menangani meta:reset');
  assert.ok(main.includes("ipcMain.handle('hub:pick-source'"), 'main menangani hub:pick-source');
  assert.ok(main.includes("ipcMain.handle('hub:reset-source'"), 'main menangani hub:reset-source');
  assert.ok(main.includes('account-meta.json'), 'main menyimpan override meta di AppData');
  assert.ok(main.includes('appendBoardDecision'), 'main punya penulis keputusan generik');
  assert.ok(preload.includes('setAccountMeta'), 'preload mengekspos setAccountMeta');
  assert.ok(preload.includes('resetAccountMeta'), 'preload mengekspos resetAccountMeta');
  assert.ok(preload.includes('pickHubSource'), 'preload mengekspos pickHubSource');
  assert.ok(preload.includes('resetHubSource'), 'preload mengekspos resetHubSource');
});

test('v1.7 home: Beranda renders accounts as a responsive card grid, not a long list', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(/\.rows\s*\{[^}]*display:grid/.test(html), 'wadah akun Beranda adalah grid');
  assert.ok(html.includes('grid-template-columns:repeat(auto-fill,minmax(288px,1fr))'), 'kolom grid menyesuaikan lebar jendela');
  assert.ok(html.includes("top.className = 'htop'"), 'kartu punya baris atas (foto + nama + chip)');
  assert.ok(html.includes("foot.className = 'hfoot'"), 'kartu punya baris bawah untuk tombol buka');
  assert.ok(html.includes("rl.className = 'role'"), 'kartu menampilkan label divisi dari meta akun');
  assert.ok(html.includes('row.appendChild(tokenBlock(acct))'), 'kartu tetap memuat blok token yang sama');
  assert.ok(html.includes("ds.textContent = st.label + ' \\u00B7 ' + lastOpenedLabel(acct)"), 'kartu tetap memuat status + aktivitas terakhir');
  assert.ok(html.includes('\n  loadHubData();'), 'data papan dimuat sekali saat mulai supaya navigasi PAPAN KERJA lengkap sejak awal');
});

test('v1.7 settings order: functional panels sit above informational ones (Owner rule)', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  const section = html.slice(html.indexOf('id="settingsPage"'), html.indexOf('id="roomPage"'));
  const pos = (marker) => section.indexOf(marker);
  const order = ['updTitle', 'boardSourceTitle', 'metaTitle', 'langTitle', 'logTitle', 'dataTitle', 'keysTitle', 'about-brand', 'socTitle', 'srcTitle'];
  for (let i = 1; i < order.length; i++) {
    assert.ok(pos(order[i - 1]) !== -1 && pos(order[i]) !== -1, 'penanda panel ada: ' + order[i]);
    assert.ok(pos(order[i - 1]) < pos(order[i]), order[i - 1] + ' harus di atas ' + order[i]);
  }
});

test('v1.7 i18n: the board, source and meta keys exist in both dictionaries', () => {
  const dict = require('../lib/i18n-dict');
  const keys = ['boardSection', 'boardUpdated', 'boardAwaitHint', 'boardNoData', 'boardNoDataHint',
    'boardSourceTitle', 'boardSourceBody', 'boardSourcePick', 'boardSourceReset', 'boardSourceDefault',
    'boardSourceCustom', 'metaTitle', 'metaBody', 'metaSave', 'metaReset', 'metaSaved', 'metaRoleLabel',
    'metaAccentLabel', 'boardRecorded'];
  for (const lang of ['id', 'en']) {
    for (const k of keys) {
      assert.equal(typeof dict[lang][k], 'string', lang + '.' + k + ' harus ada');
      assert.ok(dict[lang][k].length > 0, lang + '.' + k + ' tidak boleh kosong');
    }
  }
});

// ---------- broadcast (ATM Musenatix Task 1: logika murni) ----------

const broadcast = require('../lib/broadcast');
const { selectBroadcastTargets, newBroadcastRun, recordBroadcastResult,
  summarizeBroadcastRun, broadcastHistoryEntry, MAX_BROADCAST_TEXT, isBroadcastStartUrl } = broadcast;

test('broadcast: target hanya akun terpilih yang tidak dimute', () => {
  const accounts = [
    { id: 'a1', name: 'Jojo', muted: false },
    { id: 'a2', name: 'Piu', muted: true },
    { id: 'a3', name: 'Milky', muted: false },
  ];
  assert.deepEqual(selectBroadcastTargets(accounts, ['a1', 'a2', 'a3']), ['a1', 'a3']);
});

test('broadcast: ringkasan menghitung ok/gagal per akun', () => {
  const run = newBroadcastRun('r1', 'halo', ['a1', 'a2']);
  recordBroadcastResult(run, 'a1', { ok: true, via: 'button' });
  recordBroadcastResult(run, 'a2', { ok: false, reason: 'login' });
  assert.deepEqual(summarizeBroadcastRun(run), {
    total: 2, ok: 1, gagal: 1,
    perAkun: [
      { id: 'a1', status: 'ok', reason: null, via: 'button' },
      { id: 'a2', status: 'gagal', reason: 'login', via: null },
    ],
  });
});

test('broadcast: teks dipotong ke MAX_BROADCAST_TEXT tanpa throw', () => {
  assert.equal(MAX_BROADCAST_TEXT, 2000);
  const run = newBroadcastRun('r2', 'x'.repeat(2500), ['a1']);
  assert.equal(run.text.length, 2000);
  assert.equal(run.text, 'x'.repeat(2000));
});

test('broadcast: recordBroadcastResult menolak id di luar target', () => {
  const run = newBroadcastRun('r3', 'halo', ['a1']);
  const before = JSON.stringify(run);
  const returned = recordBroadcastResult(run, 'a9', { ok: true, via: 'button' });
  assert.equal(returned, run);
  assert.equal(JSON.stringify(run), before);
  assert.deepEqual(summarizeBroadcastRun(run).perAkun,
    [{ id: 'a1', status: 'pending', reason: null, via: null }]);
});

test('broadcast: ringkasan mengurutkan perAkun mengikuti urutan target', () => {
  const run = newBroadcastRun('r4', 'halo', ['a2', 'a1']);
  recordBroadcastResult(run, 'a1', { ok: true, via: 'enter' });
  recordBroadcastResult(run, 'a2', { ok: false, reason: 'busy' });
  const summary = summarizeBroadcastRun(run);
  assert.deepEqual(summary.perAkun.map((p) => p.id), ['a2', 'a1']);
  assert.deepEqual(summary, {
    total: 2, ok: 1, gagal: 1,
    perAkun: [
      { id: 'a2', status: 'gagal', reason: 'busy', via: null },
      { id: 'a1', status: 'ok', reason: null, via: 'enter' },
    ],
  });
});

test('broadcast: entri riwayat meringkas run', () => {
  const run = newBroadcastRun('r5', 'halo', ['a1', 'a2']);
  recordBroadcastResult(run, 'a1', { ok: true, via: 'button' });
  recordBroadcastResult(run, 'a2', { ok: false, reason: 'no-composer' });
  const entry = broadcastHistoryEntry(run);
  assert.equal(entry.id, 'r5');
  assert.equal(entry.ts, run.createdAt);
  assert.equal(entry.text, 'halo');
  assert.equal(entry.total, 2);
  assert.equal(entry.ok, 1);
  assert.equal(entry.gagal, 1);
});

// ---------- broadcast: navigasi chat-baru (Task 2) ----------
// Penjaga murni jalur Broadcast: kirim Broadcast SELALU mulai dari
// halaman home (chat baru), tidak pernah dari thread room. Helper ini
// yang dipakai broadcastToAccount di main.js sebelum navigasi.

test('broadcast: isBroadcastStartUrl true hanya untuk home, bukan thread room', () => {
  assert.equal(typeof isBroadcastStartUrl, 'function');
  assert.equal(isBroadcastStartUrl('https://muse.ai', 'https://muse.ai'), true);
  assert.equal(isBroadcastStartUrl('https://muse.ai/', 'https://muse.ai'), true);
  assert.equal(isBroadcastStartUrl('https://muse.ai/', 'https://muse.ai/'), true);
  // Thread room (percakapan khusus ruang) BUKAN titik mulai Broadcast.
  assert.equal(isBroadcastStartUrl('https://muse.ai/thread/abc123', 'https://muse.ai'), false);
  assert.equal(isBroadcastStartUrl('https://muse.ai/thread/new', 'https://muse.ai'), false);
  // Halaman login dan origin lain juga bukan.
  assert.equal(isBroadcastStartUrl('https://muse.ai/login', 'https://muse.ai'), false);
  assert.equal(isBroadcastStartUrl('https://example.com/', 'https://muse.ai'), false);
  assert.equal(isBroadcastStartUrl(null, 'https://muse.ai'), false);
  assert.equal(isBroadcastStartUrl('https://muse.ai', null), false);
});

test('broadcast: dialog Beranda membawa tombol + dialog Broadcast', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('id="broadcastHomeBtn"'), 'tombol Broadcast di Beranda');
  assert.ok(html.includes('id="wakeAllHomeBtn"'), 'tombol Bangunkan Semua di Beranda');
  assert.ok(html.includes('id="broadcastDlg"'), 'dialog Broadcast');
  assert.ok(html.includes('id="broadcastText"'), 'textarea Broadcast');
  assert.ok(html.includes('maxlength="2000"'), 'batas teks 2000');
  assert.ok(html.includes('Cek Muse Talk ya, ada pesan baru di sana.'), 'preset 1 verbatim');
  assert.ok(html.includes('Lapor progres terakhir kamu di Muse Talk ya.'), 'preset 2 verbatim');
  assert.ok(html.includes('Cek Stok Konten ya, ada yang nunggu ACC owner.'), 'preset 3 verbatim');
  assert.ok(html.includes('id="broadcastSendBtn"'), 'tombol Kirim Broadcast');
  assert.ok(html.includes('id="broadcastResults"'), 'daftar hasil per akun');
});

// ---------- wake-all (ATM Musenatix Task 5: cooldown Bangunkan Semua) ----------
// Logika murni di lib/wake-all.js: cooldown 5 menit (300000 ms) antara
// dua kali Bangunkan Semua; akun yang belum pernah dibangunkan boleh.
const wakeAllLib = require('../lib/wake-all');
const { bolehBangunkan, COOLDOWN_MS, alasanLewatiBangunkan } = wakeAllLib;

test('wake-all: cooldown 5 menit menghalangi bangun kedua', () => {
  assert.deepEqual(bolehBangunkan(1000, 1000 + 299999), { boleh: false, sisaMs: 1 });
  assert.deepEqual(bolehBangunkan(1000, 1000 + 300000), { boleh: true, sisaMs: 0 });
  assert.deepEqual(bolehBangunkan(null, 5000), { boleh: true, sisaMs: 0 });
});

test('wake-all: COOLDOWN_MS 5 menit', () => {
  assert.equal(COOLDOWN_MS, 300000);
});

// Fix round 1/5 (review I1): akun muted dikecualikan dari Bangunkan
// Semua — sama seperti Broadcast (lib/broadcast.js) dan
// handleReplyFinished (main.js) — dengan alasan 'muted'. Mute dicek
// dulu, sebelum login/belum-dibuka: akun yang dibisukan memang tidak
// boleh menerima notifikasi apa pun, apa pun status loginnya.
test('wake-all: akun muted dilewati dengan alasan muted', () => {
  const loginUrl = u => /login|signin/i.test(u || '');
  assert.equal(alasanLewatiBangunkan({ id: 'a', muted: true }, 'https://muse.ai/', loginUrl), 'muted');
  assert.equal(alasanLewatiBangunkan({ id: 'a', muted: true }, undefined, loginUrl), 'muted');
  assert.equal(alasanLewatiBangunkan({ id: 'a', muted: true }, 'https://muse.ai/login', loginUrl), 'muted');
  assert.equal(alasanLewatiBangunkan({ id: 'a', muted: false }, undefined, loginUrl), 'belum-dibuka');
  assert.equal(alasanLewatiBangunkan({ id: 'a', muted: false }, 'https://muse.ai/login', loginUrl), 'login');
  assert.equal(alasanLewatiBangunkan({ id: 'a', muted: false }, 'https://muse.ai/', loginUrl), null);
  assert.equal(alasanLewatiBangunkan({ id: 'a' }, 'https://muse.ai/', loginUrl), null);
});

test('wake-all: Bangunkan Semua mengecualikan akun muted (main + eligible)', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(main.includes('alasanLewatiBangunkan(acct, url, needsLogin)'), 'bangunkanSemua memakai saringan murni (termasuk muted)');
  assert.ok(html.includes('a.url && !a.needsLogin && !a.muted'), 'eligible mengecualikan akun muted');
});

test('wake-all: tombol Beranda memanggil wakeAll + ada keterangan cooldown', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('id="wakeAllHomeBtn"'), 'tombol Bangunkan Semua di Beranda');
  assert.ok(html.includes('wakeAll()'), 'klik tombol memanggil museMulti.wakeAll()');
  assert.ok(html.includes('id="wakeAllStatus"'), 'keterangan hasil/cooldown di samping tombol');
  assert.ok(html.includes('wakeAllCooldown'), 'label cooldown dipakai');
  // Isi notifikasi + string hasil ada di kedua bahasa (paritas ID/EN
  // ditegakkan tes i18n di atas; di sini pastikan isinya tidak kosong).
  assert.ok(i18n.DICTS.id.bangunkanBody && i18n.DICTS.id.bangunkanBody.length > 0, 'bangunkanBody ID');
  assert.ok(i18n.DICTS.en.bangunkanBody && i18n.DICTS.en.bangunkanBody.length > 0, 'bangunkanBody EN');
  assert.ok(i18n.DICTS.id.wakeAllCooldown && i18n.DICTS.en.wakeAllCooldown, 'wakeAllCooldown ID+EN');
});

// ---------- warm-cap (ATM Musenatix Task 7: warm-cap 3 view) ----------
// Logika murni di lib/warm-cap.js: dari daftar akun hangat (yang
// punya view), pilih korban prune — yang terlama dulu — sampai tersisa
// WARM_CAP = 3. Akun aktif dan akun dengan kirim tertunda (roomPending)
// TIDAK PERNAH jadi korban; bila pengecualian itu membuat hangat tetap
// di atas cap, biarkan di atas cap (bukan menghancurkan kirim).
const warmCapLib = require('../lib/warm-cap');
const { pilihKorbanWarm, WARM_CAP } = warmCapLib;

test('warm-cap: prune menjaga 3 terbaru, aktif, dan pending', () => {
  const accounts = [
    { id: 'a1', lastActivityAt: 1000 },
    { id: 'a2', lastActivityAt: 2000 },
    { id: 'a3', lastActivityAt: 3000 },
    { id: 'a4', lastActivityAt: 4000 },
    { id: 'a5', lastActivityAt: 5000 },
  ];
  assert.deepEqual(pilihKorbanWarm(accounts, 'a5', new Set(['a1'])), ['a2', 'a3']);
});

test('warm-cap: WARM_CAP 3 dan tanpa pengecualian korban = 2 terlama', () => {
  assert.equal(WARM_CAP, 3);
  const accounts = [
    { id: 'a1', lastActivityAt: 1000 },
    { id: 'a2', lastActivityAt: 2000 },
    { id: 'a3', lastActivityAt: 3000 },
    { id: 'a4', lastActivityAt: 4000 },
    { id: 'a5', lastActivityAt: 5000 },
  ];
  assert.deepEqual(pilihKorbanWarm(accounts, 'a5', new Set()), ['a1', 'a2']);
});

test('warm-cap: pending tidak pernah jadi korban walau hangat tetap di atas cap', () => {
  const accounts = [
    { id: 'a1', lastActivityAt: 1000 },
    { id: 'a2', lastActivityAt: 2000 },
    { id: 'a3', lastActivityAt: 3000 },
    { id: 'a4', lastActivityAt: 4000 },
    { id: 'a5', lastActivityAt: 5000 },
  ];
  // a1, a2, a3 pending + a5 aktif: hanya a4 yang boleh jadi korban,
  // hangat tersisa 4 (> cap) — itu yang benar, bukan menghancurkan kirim.
  assert.deepEqual(pilihKorbanWarm(accounts, 'a5', new Set(['a1', 'a2', 'a3'])), ['a4']);
});

test('warm-cap: akun tanpa aktivitas (null) diurutkan paling lama', () => {
  const accounts = [
    { id: 'a1', lastActivityAt: null },
    { id: 'a2', lastActivityAt: 2000 },
    { id: 'a3', lastActivityAt: 3000 },
    { id: 'a4', lastActivityAt: 4000 },
  ];
  assert.deepEqual(pilihKorbanWarm(accounts, 'a4', new Set()), ['a1']);
});

test('warm-cap: pendingIds boleh Set atau array', () => {
  const accounts = [
    { id: 'a1', lastActivityAt: 1000 },
    { id: 'a2', lastActivityAt: 2000 },
    { id: 'a3', lastActivityAt: 3000 },
    { id: 'a4', lastActivityAt: 4000 },
  ];
  assert.deepEqual(pilihKorbanWarm(accounts, 'a4', ['a1']), ['a2']);
  assert.deepEqual(pilihKorbanWarm(accounts, 'a4', undefined), ['a1']);
});

test('warm-cap: pruneWarmViews di main.js mengikuti jalur hapus view + dipanggil di switchTo dan sesudah fan-out', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  // Badan pruneWarmViews SAJA (bukan seluruh main.js): keempat langkah
  // hapus view juga ada di removeAccount, jadi assertion terhadap
  // seluruh berkas akan lolos walau badan prune dikosongkan.
  const pruneStart = main.indexOf('function pruneWarmViews()');
  assert.ok(pruneStart !== -1, 'pruneWarmViews didefinisikan');
  const pruneBody = main.slice(pruneStart, main.indexOf('\n}\n', pruneStart));
  // Jalur hapus view yang sama seperti removeAccount: lepas dari window,
  // hancurkan webContents, hapus dari views, lupakan monitor — tapi
  // TANPA clearStorageData (sesi/partisi tetap, cookie/login awet).
  assert.ok(pruneBody.includes('win.contentView.removeChildView(view)'), 'prune: lepas view dari window');
  assert.ok(pruneBody.includes('view.webContents.close()'), 'prune: hancurkan webContents');
  assert.ok(pruneBody.includes('views.delete(id)'), 'prune: hapus dari views');
  assert.ok(pruneBody.includes('replyMonitor.forget(id)'), 'prune: lupakan monitor balasan');
  assert.ok(!pruneBody.includes('clearStorageData'),
    'prune TIDAK menghapus sesi — cookie/login awet');
  // Titik panggil: switchTo ketiga cabangnya (settings/room/stock/skills,
  // home, akun) — masing-masing satu panggilan sesudah activeId ditetapkan.
  const switchToBody = main.slice(main.indexOf('function switchTo(id)'), main.indexOf('function reorderAccounts'));
  const switchToCalls = (switchToBody.match(/pruneWarmViews\(\)/g) || []).length;
  assert.ok(switchToCalls >= 3,
    `switchTo memanggil pruneWarmViews di ketiga cabang (ditemukan ${switchToCalls})`);
  // Sesudah fan-out: panggilan prune harus berada di dalam blok finally
  // tiap fungsi fan-out (bukan sekadar ada di badan fungsi).
  const finallyCallsPrune = (body, name) => {
    const finallyIdx = body.indexOf('finally {');
    assert.ok(finallyIdx !== -1, `${name} punya blok finally`);
    assert.ok(body.slice(finallyIdx).includes('pruneWarmViews()'),
      `${name} memanggil pruneWarmViews di dalam finally`);
  };
  const roomSendBody = main.slice(main.indexOf('async function roomSendMessage'), main.indexOf('async function roomRelayFanout'));
  finallyCallsPrune(roomSendBody, 'roomSendMessage');
  const relayBody = main.slice(main.indexOf('async function roomRelayFanout'), main.indexOf('async function broadcastToAccount'));
  finallyCallsPrune(relayBody, 'roomRelayFanout');
  const bcBody = main.slice(main.indexOf('async function jalankanBroadcast'), main.indexOf('const HIDE_SCROLLBAR_CSS'));
  finallyCallsPrune(bcBody, 'jalankanBroadcast');
});

// ---------- dom-usage (ATM Musenatix Task 9: probe kuota cadangan via DOM) ----------

test('dom-usage: parse panel Usage yang lengkap', () => {
  const text = 'Settings\nGeneral\nUsage\nPro plan\n45% used\nWeekly limit resets on Dec 12\nAdditional tokens\n10% used (1B tokens left)\nNever expires';
  const m = parseDomUsage(text);
  assert.equal(m.weeklyPercent, 45);
  assert.equal(m.planLabel, 'Pro plan');
});
test('dom-usage: tanpa penanda → null, bukan model salah', () => {
  assert.equal(parseDomUsage('Beranda\nObrolan baru\nTidak ada yang relevan'), null);
});

const { parseDomUsage } = require('../lib/dom-usage');

test('dom-usage: masukan HTML mentah /subscriptions ikut ter-parse', () => {
  const html = '<html><body><div>Settings</div><div>Usage</div><div>Pro plan</div>'
    + '<div>45% used</div><div>Weekly limit resets on Dec 12</div>'
    + '<div>Additional tokens</div><div>10% used (1B tokens left)</div>'
    + '<div>Never expires</div></body></html>';
  const m = parseDomUsage(html);
  assert.equal(m.weeklyPercent, 45);
  assert.equal(m.planLabel, 'Pro plan');
  assert.equal(m.resetText, 'Weekly limit resets on Dec 12');
  assert.equal(m.topupValueLabel, '10% used (1B tokens left)');
  assert.equal(m.additionalPermanent, true);
});
test('dom-usage: blok dipotong di Language — persen sesudahnya diabaikan', () => {
  assert.equal(parseDomUsage('Settings\nUsage\nPro plan\nLanguage\n99% used'), null);
});
test('dom-usage: hanya persen topup → model, weeklyPercent null', () => {
  const m = parseDomUsage('Settings\nUsage\nPro plan\nAdditional tokens\n10% used (1B tokens left)\nNever expires');
  assert.equal(m.weeklyPercent, null);
  assert.equal(m.planLabel, 'Pro plan');
  assert.equal(m.topupLabel, 'Additional tokens');
});
test('dom-usage: persen dijepit 0..100 seperti model server', () => {
  const m = parseDomUsage('Settings\nUsage\nPro plan\n150% used');
  assert.equal(m.weeklyPercent, 100);
});
test('dom-usage: model mingguan-saja → label topup null, bukan "null"', () => {
  // I-1: bila panel Usage tidak memuat blok "Additional tokens", kedua
  // label topup null. Renderer wajib tidak merendernya (lihat tes wiring
  // tokenBlock di bawah) — di sini dikunci bentuk modelnya.
  const m = parseDomUsage('Settings\nUsage\nPro plan\n150% used');
  assert.equal(m.topupLabel, null);
  assert.equal(m.topupValueLabel, null);
});
test('dom-usage: label mingguan turun dari persen yang sudah dijepit (M-1)', () => {
  // Bar dijepit ke 100% tapi label mentah "150% used" bertentangan
  // dengannya — label wajib mengikuti nilai yang sudah dijepit.
  const m = parseDomUsage('Settings\nUsage\nPro plan\n150% used');
  assert.equal(m.weeklyValueLabel, '100% used');
  const ok = parseDomUsage('Settings\nUsage\nPro plan\n45% used');
  assert.equal(ok.weeklyValueLabel, '45% used');
});
test('dom-usage: tokenBlock hanya merender baris topup bila kedua label ada', () => {
  // I-1: string-assertion ala Task 7 — tokenBlock di index.html merender
  // l3 tanpa syarat (`tu.topupLabel + ' · ' + tu.topupValueLabel`) sehingga
  // model mingguan-saja menampilkan literal "null · null".
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  const start = html.indexOf('function tokenBlock');
  assert.ok(start !== -1, 'tokenBlock didefinisikan');
  const body = html.slice(start, html.indexOf('function ', start + 1));
  const l3 = body.indexOf('l3.textContent = tu.topupLabel');
  assert.ok(l3 !== -1, 'baris topup l3 masih dirender tokenBlock');
  const guard = body.indexOf('if (tu.topupLabel && tu.topupValueLabel)');
  assert.ok(guard !== -1, 'l3 digerbang if (tu.topupLabel && tu.topupValueLabel)');
  assert.ok(guard < l3, 'gerbang label topup berdiri sebelum baris l3');
});
test('dom-usage: wiring main.js — fallback DOM + diagnostik + source dom', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const redisStart = main.indexOf('async function rediscoverTokenModel');
  assert.ok(redisStart !== -1, 'rediscoverTokenModel didefinisikan');
  const redisBody = main.slice(redisStart, main.indexOf('\n}\n', redisStart));
  assert.ok(redisBody.includes('parseDomUsage(text)'), 'fallback memanggil parseDomUsage pada teks /subscriptions yang sama');
  assert.ok(redisBody.includes("domModel.source = 'dom'"), 'model DOM ditandai source dom');
  assert.ok(redisBody.includes('tokenDiagnosticsPath'), 'tangkapan mentah ditulis ke token-diagnostics-<id>.txt');
  assert.ok(redisBody.includes('24000'), 'diagnostik di-cap 24000 karakter');
  assert.ok(!redisBody.includes('/settings'), 'fallback TIDAK menavigasi ke Settings');
  const refreshStart = main.indexOf('async function refreshAccountToken');
  const refreshBody = main.slice(refreshStart, main.indexOf('\n}\n', refreshStart));
  assert.ok(refreshBody.includes('rediscoverTokenModel(ses, id)'), 'refresh meneruskan id akun ke rediscover');
  assert.ok(refreshBody.includes("model.source === 'dom'"), 'refresh menyimpan source dom di entri cache');
  assert.ok(main.includes('source: e.source === \'dom\' ? \'dom\' : undefined'), 'loadTokenCache memulihkan source');
  assert.ok(main.includes('source: tokenCache.accounts[a.id].source'), 'sendState meneruskan source ke renderer');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes("tu.source === 'dom'"), 'kartu kuota memeriksa source dom');
  assert.ok(html.includes("t('tokenSourceDom')"), 'kartu kuota memakai string i18n tokenSourceDom');
  assert.ok(html.includes('domsrc'), 'penanda cadangan punya kelas domsrc');
  const dict = require('../lib/i18n-dict');
  assert.equal(dict.id.tokenSourceDom, 'Cadangan · DOM');
  assert.equal(dict.en.tokenSourceDom, 'Fallback · DOM');
});

// ---------- pantau balasan (ATM Musenatix Task 11: saklar pengawas per akun) ----------
// Pengawas desktop SUDAH ADA (pollReplies + replyMonitor + Notification
// di handleReplyFinished). Task ini hanya mengendalikannya per akun:
// flag pantauBalasan (default true) + guard supaya pruneWarmViews tidak
// menghancurkan view yang snapshot-nya sedang dieksekusi di putaran
// poll yang sama. Helper pantauAktif tinggal di main.js (tidak bisa
// di-require langsung karena main.js menarik Electron) — tes
// mengekstrak dan mengevaluasi badan fungsinya, pola yang sama dengan
// string-assertion main.js di Task 7/9.
const _fs11 = require('node:fs');
const _path11 = require('node:path');
function _main11() {
  return _fs11.readFileSync(_path11.join(__dirname, '..', 'main.js'), 'utf8');
}
function _loadPantauAktif() {
  const main = _main11();
  const start = main.indexOf('function pantauAktif(');
  assert.ok(start !== -1, 'pantauAktif didefinisikan di main.js');
  const end = main.indexOf('\n}\n', start);
  assert.ok(end !== -1, 'pantauAktif punya penutup fungsi');
  const src = main.slice(start, end + 3);
  return new Function(src + '\nreturn pantauAktif;')();
}

test('pantau-balasan: pantauAktif false hanya bila flag false eksplisit', () => {
  const pantauAktif = _loadPantauAktif();
  assert.equal(pantauAktif({ pantauBalasan: false }), false, 'flag false = mati');
  assert.equal(pantauAktif({ pantauBalasan: true }), true, 'flag true = hidup');
  assert.equal(pantauAktif({}), true, 'akun lama tanpa flag = hidup (default true)');
  assert.equal(pantauAktif(undefined), true, 'akun tak dikenal = hidup');
  assert.equal(pantauAktif(null), true, 'akun null = hidup');
});

test('pantau-balasan: pollReplies melewati cabang pengawas bila saklar mati, tapi tangkapan room tetap jalan', () => {
  const main = _main11();
  const start = main.indexOf('function pollReplies()');
  assert.ok(start !== -1, 'pollReplies didefinisikan');
  const body = main.slice(start, main.indexOf('\n}\n', start));
  const gate = body.indexOf('pantauAktif(');
  assert.ok(gate !== -1, 'pollReplies memanggil pantauAktif');
  // Relay TIDAK ikut dimatikan: tangkapan room berjalan sebelum gerbang.
  const capture = body.indexOf('captureRoomReply(');
  assert.ok(capture !== -1 && capture < gate,
    'tangkapan room berjalan sebelum gerbang pantau (relay tidak ikut dimatikan)');
  const fin = body.indexOf('handleReplyFinished(');
  assert.ok(fin !== -1 && fin > gate,
    'handleReplyFinished hanya dipanggil sesudah gerbang pantau');
});

test('pantau-balasan: prune tidak menghancurkan view yang snapshot-nya sedang dieksekusi', () => {
  const main = _main11();
  const pollStart = main.indexOf('function pollReplies()');
  const pollBody = main.slice(pollStart, main.indexOf('\n}\n', pollStart));
  assert.ok(pollBody.includes('snapshotInFlight.set(id'),
    'pollReplies menandai snapshot yang sedang berjalan');
  assert.ok(pollBody.includes('.finally(') && pollBody.includes('snapshotInFlight.delete(id'),
    'tanda in-flight dibersihkan saat snapshot selesai/gagal');
  const pruneStart = main.indexOf('function pruneWarmViews()');
  assert.ok(pruneStart !== -1, 'pruneWarmViews didefinisikan');
  const pruneBody = main.slice(pruneStart, main.indexOf('\n}\n', pruneStart));
  assert.ok(pruneBody.includes('snapshotInFlight'),
    'pruneWarmViews memeriksa snapshotInFlight');
  assert.ok(pruneBody.includes('SNAPSHOT_INFLIGHT_MAX_MS'),
    'prune membuang entri in-flight basi supaya tidak macet selamanya');
  assert.ok(pruneBody.includes('.filter(id => !snapshotInFlight.has(id))'),
    'korban yang sedang di-snapshot dilewati putaran prune ini');
});

test('pantau-balasan: flag tersimpan di accounts.json (default true) dan diteruskan ke renderer', () => {
  const main = _main11();
  assert.ok(main.includes('pantauBalasan: a.pantauBalasan !== false'),
    'loadAccounts/publicState menormalkan flag, default true');
  assert.ok(main.includes('pantauBalasan: true'),
    'akun baru dibuat dengan pantauBalasan true');
});

test('pantau-balasan: menu konteks per akun memuat saklar pantau', () => {
  const main = _main11();
  const menuStart = main.indexOf('function showContextMenu(id)');
  assert.ok(menuStart !== -1, 'showContextMenu didefinisikan');
  const menuBody = main.slice(menuStart, main.indexOf('\n}\n', menuStart));
  assert.ok(menuBody.includes('menuPantauOff') && menuBody.includes('menuPantauOn'),
    'menu memakai string menuPantauOff/menuPantauOn');
  assert.ok(menuBody.includes('pantauBalasan = !'),
    'menu membalik flag pantauBalasan');
  assert.ok(menuBody.includes('saveAccounts()'),
    'menu menyimpan sesudah membalik flag');
});

test('pantau-balasan: string ID/EN ada dan tidak kosong', () => {
  const dict = require('../lib/i18n-dict');
  assert.equal(dict.id.menuPantauOff, 'Matikan pantau balasan');
  assert.equal(dict.en.menuPantauOff, 'Turn off reply watch');
  assert.equal(dict.id.menuPantauOn, 'Nyalakan pantau balasan');
  assert.equal(dict.en.menuPantauOn, 'Turn on reply watch');
  assert.equal(dict.id.chipPantauOff, 'Pantau mati');
  assert.equal(dict.en.chipPantauOff, 'Watch off');
  assert.equal(dict.id.sessPantauOffSuffix, 'pantau balasan mati');
  assert.equal(dict.en.sessPantauOffSuffix, 'reply watch off');
});

test('pantau-balasan: kartu Beranda dan header sesi menunjukkan status pantau mati', () => {
  const html = _fs11.readFileSync(_path11.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes("t('chipPantauOff')"), 'kartu memakai chipPantauOff');
  assert.ok(html.includes('acct.pantauBalasan === false'), 'kartu memeriksa flag pantauBalasan');
  assert.ok(html.includes("t('sessPantauOffSuffix')"), 'header sesi memakai sessPantauOffSuffix');
});

// ---------- download-log (Task 13: log unduhan) ----------

test('download-log: cap 200 membuang yang terlama', () => {
  let log = [];
  for (let i = 0; i < 205; i++) log = tambahUnduhan(log, { id: 'd' + i, accountId: 'a1', filename: 'f' + i, state: 'selesai', ts: i });
  assert.equal(log.length, 200);
  assert.equal(log[0].id, 'd5');
});

test('download-log: MAKS_LOG_UNDUHAN adalah 200', () => {
  assert.equal(MAKS_LOG_UNDUHAN, 200);
});

test('download-log: buatEntriUnduhan memetakan state done Electron ke label log', () => {
  const ok = buatEntriUnduhan({
    id: 'd1', accountId: 'a1', filename: 'laporan.pdf', url: 'https://contoh.test/laporan.pdf',
    doneState: 'completed', bytesReceived: 1234, totalBytes: 1234, ts: 1700000000000,
  });
  assert.equal(ok.state, 'selesai');
  assert.equal(ok.reason, null);
  assert.equal(ok.filename, 'laporan.pdf');
  const gagal = buatEntriUnduhan({
    id: 'd2', accountId: 'a1', filename: 'foto.png', url: 'blob:https://contoh.test/x',
    doneState: 'interrupted', bytesReceived: 10, totalBytes: 500, ts: 1700000000001,
  });
  assert.equal(gagal.state, 'gagal');
  assert.equal(gagal.reason, 'interrupted');
  const batal = buatEntriUnduhan({
    id: 'd3', accountId: 'a1', filename: 'arsip.zip', url: 'https://contoh.test/arsip.zip',
    doneState: 'cancelled', bytesReceived: 0, totalBytes: 900, ts: 1700000000002,
  });
  assert.equal(batal.state, 'dibatalkan');
  assert.equal(batal.reason, 'cancelled');
});

test('download-log: parseLogUnduhan aman terhadap berkas rusak dan entri cacat', () => {
  assert.deepEqual(parseLogUnduhan('bukan json'), []);
  assert.deepEqual(parseLogUnduhan('{"bukan":"array"}'), []);
  assert.deepEqual(parseLogUnduhan(''), []);
  const campur = parseLogUnduhan(JSON.stringify([
    { id: 'd1', accountId: 'a1', filename: 'a.pdf', state: 'selesai', ts: 1 },
    { id: 'd2', accountId: 'a1', filename: 'b.pdf', state: 'mengunduh', ts: 2 },
    { filename: 'tanpa-id.pdf', state: 'selesai', ts: 3 },
    'bukan-objek',
  ]));
  assert.equal(campur.length, 1);
  assert.equal(campur[0].id, 'd1');
});

test('download-log: main.js memasang will-download sekali per sesi di createView', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  assert.ok(main.includes("ses.on('will-download'"), 'createView memasang will-download pada sesi akun');
  assert.ok(main.includes('download-log.json'), 'log ditulis ke download-log.json di userData');
  assert.ok(main.includes('downloadLog'), 'main.js memakai lib/download-log.js');
});

test('download-log: panel Unduhan ada di Pengaturan dan string ID/EN lengkap', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('id="downloadLogList"'), 'panel Unduhan punya wadah daftar');
  assert.ok(html.includes('data-i18n="dlTitle"'), 'panel memakai string dlTitle');
  assert.ok(html.includes("t('dlEmpty')"), 'panel memakai string dlEmpty');
  const dict = require('../lib/i18n-dict');
  for (const k of ['dlTitle', 'dlBody', 'dlEmpty', 'dlDone', 'dlFailed', 'dlCancelled',
    'dlReasonInterrupted', 'dlReasonCancelled', 'dlUnknownFile', 'dlUnknownAccount']) {
    assert.equal(typeof dict.id[k], 'string', 'ID ' + k);
    assert.ok(dict.id[k].length > 0, 'ID ' + k + ' tidak kosong');
    assert.equal(typeof dict.en[k], 'string', 'EN ' + k);
    assert.ok(dict.en[k].length > 0, 'EN ' + k + ' tidak kosong');
  }
});

// Fix round 1 (review I-1): dlBody lama menyatakan unduhan blob: "kadang
// tidak tercatat", padahal uji batas Task 13 membuktikan blob-anchor biasa
// TERTANGKAP will-download (blob:http://... -> completed 9/9, berkas utuh).
// String baru menghapus klaim itu; ID dan EN tetap konsisten maknanya.
test('download-log: dlBody jujur — tanpa klaim blob yang terbantahkan, ID/EN konsisten', () => {
  const dict = require('../lib/i18n-dict');
  assert.equal(dict.id.dlBody, 'Unduhan dari halaman akun yang selesai, gagal, atau dibatalkan — paling banyak 200 entri terakhir.');
  assert.equal(dict.en.dlBody, 'Downloads from account pages that finished, failed, or were cancelled — the latest 200 entries at most.');
  assert.ok(!dict.id.dlBody.includes('blob'), 'dlBody ID tidak menyebut blob');
  assert.ok(!dict.en.dlBody.includes('blob'), 'dlBody EN tidak menyebut blob');
});

test('download-log: teks cadangan dlBody di index.html sama dengan string ID baru', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  assert.ok(html.includes('data-i18n="dlBody">Unduhan dari halaman akun yang selesai, gagal, atau dibatalkan — paling banyak 200 entri terakhir.<'), 'teks cadangan dlBody mengikuti string ID baru');
  assert.ok(!html.includes('blob:'), 'index.html tidak lagi memuat klaim blob di panel Unduhan');
});

// Fix round 1 (review M-2, opsional): doneState tak dikenal / hilang tidak
// boleh ditebak sebagai 'interrupted' — sebab yang dicatat harus jujur.
test('download-log: doneState tak dikenal tidak ditebak sebagai interrupted', () => {
  const tanpaState = buatEntriUnduhan({
    id: 'd9', accountId: 'a1', filename: 'x.bin', url: 'https://contoh.test/x.bin',
    ts: 1700000000009,
  });
  assert.equal(tanpaState.state, 'gagal');
  assert.equal(tanpaState.reason, 'unknown');
  const aneh = buatEntriUnduhan({
    id: 'd10', accountId: 'a1', filename: 'y.bin', url: 'https://contoh.test/y.bin',
    doneState: 'aneh', ts: 1700000000010,
  });
  assert.equal(aneh.state, 'gagal');
  assert.equal(aneh.reason, 'aneh');
});

// ---------- avatar-score (Task 17: ATM Musenatix — polish P2) ----------
// Port skor avatar MultimuseBridge (bedah §3.2): posisi kanan-atas +
// bisa diklik + di header + kata avatar/profile. Logika murni diekstrak
// ke lib/avatar-score.js supaya bisa diuji tanpa Electron.
const { scoreAvatarImage, pickAvatarUrl, isMuseAvatarUrl } = require('../lib/avatar-score');

const VP = { width: 1280, height: 800 };

test('avatar-score: img di header + bisa diklik + kata "avatar" menang atas img lain', () => {
  const imgs = [
    { src: 'https://muse.ai/logo.png', x: 20, y: 20, width: 120, height: 40, clickable: false, inHeader: true, text: 'logo muse' },
    { src: 'https://muse.ai/content.jpg', x: 300, y: 300, width: 400, height: 300, clickable: false, inHeader: false, text: 'ilustrasi' },
    { src: 'https://muse.ai/avatars/u1.png', x: 1180, y: 16, width: 40, height: 40, clickable: true, inHeader: true, text: 'avatar pengguna' },
  ];
  assert.equal(pickAvatarUrl(imgs, VP), 'https://muse.ai/avatars/u1.png');
});

test('avatar-score: kanan-atas mengalahkan kiri-bawah bila sinyal lain sama', () => {
  const atas = { src: 'https://muse.ai/a.png', x: 1200, y: 12, width: 40, height: 40, clickable: false, inHeader: false, text: 'foto' };
  const bawah = { src: 'https://muse.ai/b.png', x: 20, y: 700, width: 40, height: 40, clickable: false, inHeader: false, text: 'foto' };
  assert.ok(scoreAvatarImage(atas, VP) > scoreAvatarImage(bawah, VP));
  assert.equal(pickAvatarUrl([bawah, atas], VP), 'https://muse.ai/a.png');
});

test('avatar-score: kata "profile" ikut memberi skor, di bawah "avatar"', () => {
  const a = { src: 'https://muse.ai/a.png', x: 1200, y: 12, width: 40, height: 40, clickable: false, inHeader: false, text: 'avatar' };
  const p = { src: 'https://muse.ai/p.png', x: 1200, y: 12, width: 40, height: 40, clickable: false, inHeader: false, text: 'profile picture' };
  assert.ok(scoreAvatarImage(a, VP) > scoreAvatarImage(p, VP));
  assert.ok(scoreAvatarImage(p, VP) > 0);
});

test('avatar-score: img tanpa sinyal (konten biasa) tidak diterima — null', () => {
  const imgs = [
    { src: 'https://muse.ai/content.jpg', x: 300, y: 300, width: 400, height: 300, clickable: false, inHeader: false, text: 'ilustrasi' },
  ];
  assert.equal(pickAvatarUrl(imgs, VP), null);
});

test('avatar-score: src kosong / data: diabaikan; daftar kosong mengembalikan null', () => {
  const imgs = [
    { src: '', x: 1200, y: 12, width: 40, height: 40, clickable: true, inHeader: true, text: 'avatar' },
    { src: 'data:image/png;base64,AAAA', x: 1200, y: 12, width: 40, height: 40, clickable: true, inHeader: true, text: 'avatar' },
  ];
  assert.equal(pickAvatarUrl(imgs, VP), null);
  assert.equal(pickAvatarUrl([], VP), null);
});

test('avatar-score: isMuseAvatarUrl hanya menerima hostname muse.ai persis', () => {
  assert.equal(isMuseAvatarUrl('https://muse.ai/avatars/u1.png'), true);
  assert.equal(isMuseAvatarUrl('https://muse.ai/a.png?x=1'), true);
  assert.equal(isMuseAvatarUrl('https://cdn.muse.ai/a.png'), false);
  assert.equal(isMuseAvatarUrl('https://muse.ai.evil.test/a.png'), false);
  assert.equal(isMuseAvatarUrl('https://evil.test/a.png'), false);
  assert.equal(isMuseAvatarUrl('/avatars/u1.png'), false);
  assert.equal(isMuseAvatarUrl(''), false);
  assert.equal(isMuseAvatarUrl(null), false);
});

// Regresi Task 17 (ditemukan uji e2e halaman mock 7 Des): pemindai avatar
// di main.js WAJIB mengirim URL absolut ke lib/avatar-score.js — atribut
// src mentah bisa relatif ('/avatar.jpg') dan penilai menolak URL
// relatif, sehingga avatar yang sah tidak pernah menang ('none').
test('avatar-score: AVATAR_SCAN_SCRIPT memakai URL absolut (currentSrc/src)', () => {
  const fs = require('node:fs');
  const path = require('node:path');
  const main = fs.readFileSync(path.join(__dirname, '..', 'main.js'), 'utf8');
  const m = /AVATAR_SCAN_SCRIPT = `([\s\S]*?)`;/ .exec(main);
  assert.ok(m, 'AVATAR_SCAN_SCRIPT ada di main.js');
  assert.ok(m[1].includes('currentSrc'), 'scan memakai currentSrc (URL absolut hasil resolve)');
  assert.ok(!m[1].includes("getAttribute('src')"), 'scan tidak lagi memakai atribut src mentah');
});
