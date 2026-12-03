'use strict';
// Builds the page-snapshot expression the main process evaluates in each
// account view to detect finished replies.
//
// History: v1.5.0 originally injected a persistent watcher into the page;
// v1.5.1 moved sampling into the main process but kept the original DOM
// heuristics (a Stop-button scan, the <main> text length, and the last
// [data-message-author-role="assistant"] node). A live probe of the real
// muse.ai page (3 Dec, bukti-v153) proved those heuristics read a
// permanently empty page: muse.ai has NO <main> element and no
// data-message-author-role nodes, so the text signal was always 0 and
// the growth path was dead.
//
// The v1.5.3 heuristics come from that probe (Momo's account, one full
// generation observed at ±500ms cadence, visible and hidden):
//   - The chat feed is #hatch-chat-scroll; its innerText grows while a
//     reply streams and settles when it ends — including in a hidden
//     view, whose feed text still advances.
//   - While generating, the composer shows an icon button with
//     aria-label exactly "Stop". It is matched EXACTLY (never by
//     substring): the side panel's separate "Stop task" button appears
//     for background tasks and must not fake a reply episode.
//   - The snippet is the tail of the feed text (the end of the latest
//     message), which is all the notification needs.
// The expression stays stateless: nothing persists between evaluations,
// so no navigation can kill a watcher that does not live in the page.
// When the page has no chat feed (mid-navigation, another muse.ai
// surface), textLength is -1 and the monitor ignores the sample.

function buildSnapshotScript() {
  return `(function () {
  var STOP_EXACT = ['stop', 'stop generating', 'berhenti', 'hentikan'];

  function stopPresent() {
    var els = document.querySelectorAll('button, [role="button"]');
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      var labels = [el.getAttribute('aria-label'), el.getAttribute('title'), el.textContent];
      for (var j = 0; j < labels.length; j++) {
        var t = (labels[j] || '').trim().toLowerCase();
        if (STOP_EXACT.indexOf(t) >= 0) return true;
      }
    }
    return false;
  }

  function feedText() {
    var feed = document.getElementById('hatch-chat-scroll');
    if (feed) return feed.innerText || '';
    var main = document.querySelector('main');
    return main ? (main.innerText || '') : null;
  }

  var text = feedText();
  return {
    stopPresent: stopPresent(),
    textLength: text === null ? -1 : text.length,
    snippet: text === null ? '' : text.replace(/\\s+/g, ' ').trim().slice(-140)
  };
})()`;
}

const SNAPSHOT_SCRIPT = buildSnapshotScript();

module.exports = { buildSnapshotScript, SNAPSHOT_SCRIPT };
