'use strict';
// Update check against GitHub Releases.
//
// RELEASE_REPO names the GitHub repository whose "latest release" is the
// update source, as 'owner/repo'. It ships EMPTY: with no repository
// configured the feature is completely silent (no network traffic at all).
// Fill it in when this project publishes releases on GitHub.
const RELEASE_REPO = 'andikachr/muse-hub';

const DAY_MS = 24 * 3600 * 1000;

// 'v1.5.0-windows' -> '1.5.0'; returns null for anything that is not a
// plain dotted-number version.
function normalizeVersion(tag) {
  if (typeof tag !== 'string') return null;
  let v = tag.trim().replace(/^v/i, '');
  const dash = v.indexOf('-');
  if (dash >= 0) v = v.slice(0, dash);
  if (!/^\d+(\.\d+)*$/.test(v)) return null;
  return v;
}

// -1 / 0 / 1 comparing dotted numeric versions segment by segment.
function compareVersions(a, b) {
  const pa = String(a).split('.').map(n => parseInt(n, 10) || 0);
  const pb = String(b).split('.').map(n => parseInt(n, 10) || 0);
  const len = Math.max(pa.length, pb.length);
  for (let i = 0; i < len; i++) {
    const diff = (pa[i] || 0) - (pb[i] || 0);
    if (diff !== 0) return diff < 0 ? -1 : 1;
  }
  return 0;
}

function isUpdateAvailable(latestTag, currentVersion) {
  const latest = normalizeVersion(latestTag);
  const current = normalizeVersion(currentVersion);
  if (!latest || !current) return false;
  return compareVersions(latest, current) > 0;
}

// Prefer the installer .exe, then a .zip, then the release page itself.
function pickAssetUrl(release) {
  const assets = release && Array.isArray(release.assets) ? release.assets : [];
  const byExt = ext => assets.find(a => a && typeof a.name === 'string' && a.name.toLowerCase().endsWith(ext) && a.browser_download_url);
  const exe = byExt('.exe');
  if (exe) return exe.browser_download_url;
  const zip = byExt('.zip');
  if (zip) return zip.browser_download_url;
  return release && release.html_url ? release.html_url : null;
}

// The automatic check runs at most once per 24 hours (manual checks are
// not gated by this).
function shouldAutoCheck(lastCheckAt, now) {
  if (!Number.isFinite(lastCheckAt) || lastCheckAt <= 0) return true;
  return now - lastCheckAt >= DAY_MS;
}

// One check. Never throws: every failure mode resolves to a quiet status,
// because an update check must never interrupt the user.
// fetchFn is injectable for tests; in the app it is Electron's net.fetch
// or the global fetch.
async function checkForUpdate({ repo, currentVersion, fetchFn, timeoutMs } = {}) {
  if (!repo) return { status: 'disabled' };
  const doFetch = fetchFn || (typeof fetch === 'function' ? fetch : null);
  if (!doFetch) return { status: 'error' };
  const limit = Number.isFinite(timeoutMs) && timeoutMs > 0 ? timeoutMs : 8000;
  let timer = null;
  try {
    const timeout = new Promise((_, reject) => {
      timer = setTimeout(() => reject(new Error('update check timed out')), limit);
    });
    const res = await Promise.race([
      doFetch('https://api.github.com/repos/' + repo + '/releases/latest', {
        headers: { 'Accept': 'application/vnd.github+json', 'User-Agent': 'MuseMulti' },
      }),
      timeout,
    ]);
    if (!res || !res.ok) return { status: 'error' };
    const release = await res.json();
    if (!release || !release.tag_name) return { status: 'error' };
    if (!isUpdateAvailable(release.tag_name, currentVersion)) {
      return { status: 'current', latest: normalizeVersion(release.tag_name) };
    }
    return {
      status: 'available',
      latest: normalizeVersion(release.tag_name),
      url: pickAssetUrl(release),
    };
  } catch (_) {
    return { status: 'error' };
  } finally {
    if (timer) clearTimeout(timer);
  }
}

module.exports = {
  RELEASE_REPO,
  normalizeVersion,
  compareVersions,
  isUpdateAvailable,
  pickAssetUrl,
  shouldAutoCheck,
  checkForUpdate,
};
