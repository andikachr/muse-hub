'use strict';
// Main-process reply monitor: one pure detector (lib/reply-detector.js)
// per account, fed by page snapshots the main process samples from each
// account view on a poll (see lib/reply-inject.js for why sampling moved
// out of the page). Pure logic — no Electron imports — so the polling
// behaviour is unit-testable with scripted snapshot sequences.

const { createReplyDetector } = require('./reply-detector');

function createReplyMonitor() {
  const detectors = new Map();

  function detectorFor(id) {
    let d = detectors.get(id);
    if (!d) {
      d = createReplyDetector();
      detectors.set(id, d);
    }
    return d;
  }

  // Feed one sampled snapshot for an account. Returns { snippet } on the
  // sample where a reply finished, otherwise null. A missing or malformed
  // snapshot is ignored (the poller skips pages mid-navigation) — and so
  // is a snapshot whose textLength is not a finite number >= 0: the
  // snapshot script reports -1 when the page has no chat feed, and
  // feeding that to the detector (which would coerce it to 0) would fake
  // a huge text change and corrupt the episode in progress.
  function observe(id, snapshot) {
    if (!id || !snapshot || typeof snapshot !== 'object') return null;
    if (typeof snapshot.textLength !== 'number' || !Number.isFinite(snapshot.textLength) || snapshot.textLength < 0) return null;
    const event = detectorFor(id).observe({
      stopPresent: snapshot.stopPresent === true,
      textLength: snapshot.textLength,
    });
    if (event !== 'finished') return null;
    return { snippet: typeof snapshot.snippet === 'string' ? snapshot.snippet : '' };
  }

  function forget(id) {
    detectors.delete(id);
  }

  return { observe, forget };
}

module.exports = { createReplyMonitor };
