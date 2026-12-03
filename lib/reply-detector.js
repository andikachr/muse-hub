'use strict';
// Pure reply-finished detector for Muse Multi.
//
// Written from scratch for this project. The main process samples two
// page signals per account (see lib/reply-inject.js for how they are
// read) and this state machine turns them into one 'finished' event per
// completed reply:
//   - stopPresent: the composer's Stop button exists only while Muse
//     is generating a reply;
//   - textLength: the length of the chat feed's text, which grows while
//     a reply streams in.
//
// State machine:
//   idle --(stop button present)--> answering
//   idle --(text grows > GROW_MIN chars on GROW_CHECKS consecutive
//          samples)--> answering        (fallback if Stop is missed)
//   answering --(stop button just disappeared)--> finished   (fast path)
//   answering --(text unchanged on STABLE_CHECKS consecutive samples,
//          after the text has grown at least once in this episode)-->
//          finished                     (stability path)
//
// Why two finish paths: on the real muse.ai page in a HIDDEN view, the
// feed text still advances and settles (proven live, 3 Dec), but the
// composer Stop button can stay rendered for a minute or more after
// the reply is complete — its removal only flushes when the view is
// shown again. v1.5.0–v1.5.2 waited for that removal (or for a <main>
// element that does not exist on muse.ai) and so never fired while
// hidden. The stability path fires from the text alone; the stop path
// keeps the visible-view latency at one sample.
//
// Why stability requires growth first: the Stop button can precede the
// first streamed token by seconds (agent latency). Without the growth
// condition, that pause — stop present, text static — would read as a
// finished reply that has not even started.
//
// observe() returns 'finished' exactly once per completed reply, else
// null. Self-contained (no module-scope references beyond its own
// constants): the tested code is the shipped code.
function createReplyDetector() {
  var GROW_MIN = 20;
  // 3 consecutive growth samples: a single user prompt landing in the
  // feed is a one/two-sample jump; sustained growth over 3 samples is
  // streaming, not the prompt (review finding I-4).
  var GROW_CHECKS = 3;
  // 3 stable samples (≈4.5s at the 1.5s poll cadence): mid-stream
  // plateaus observed on the real page last ~2s, so 2 would be too few.
  var STABLE_CHECKS = 3;
  var state = 'idle';
  var prevStop = false;
  var prevLen = null;
  var growStreak = 0;
  var stableStreak = 0;
  var grew = false; // text has grown at least once in this episode

  function resetEpisode() {
    growStreak = 0;
    stableStreak = 0;
    grew = false;
  }

  function observe(snap) {
    var stop = !!(snap && snap.stopPresent);
    var len = snap && isFinite(snap.textLength) ? Math.max(0, Math.floor(snap.textLength)) : 0;
    var finished = false;

    if (state === 'answering') {
      if (prevStop && !stop) {
        finished = true; // fast path: the Stop button was there, now gone
      } else if (prevLen !== null && len !== prevLen) {
        if (len > prevLen) grew = true;
        stableStreak = 0;
      } else if (grew) {
        stableStreak += 1;
        if (stableStreak >= STABLE_CHECKS) finished = true;
      }
      if (finished) {
        state = 'idle';
        resetEpisode();
      }
    } else if (stop) {
      state = 'answering';
      resetEpisode();
    } else if (prevLen !== null && len - prevLen > GROW_MIN) {
      growStreak += 1;
      if (growStreak >= GROW_CHECKS) {
        state = 'answering';
        resetEpisode();
        grew = true; // the growth that latched us is real streaming
      }
    } else {
      growStreak = 0;
    }

    prevStop = stop;
    prevLen = len;
    return finished ? 'finished' : null;
  }

  return {
    observe: observe,
    getState: function () { return state; },
  };
}

// Collapse whitespace and cap a reply snippet for notification text.
function truncateSnippet(text, max) {
  var limit = isFinite(max) && max > 0 ? Math.floor(max) : 140;
  var clean = String(text == null ? '' : text).replace(/\s+/g, ' ').trim();
  return clean.length > limit ? clean.slice(0, limit) : clean;
}

module.exports = { createReplyDetector, truncateSnippet };
