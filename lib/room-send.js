'use strict';
// Page scripts for Room Chat sending (v1.6.0). The main process
// evaluates these expressions inside an account's muse.ai view — the
// same stateless-snapshot pattern as lib/reply-inject.js (nothing is
// installed in the page, so no navigation can kill a watcher).
//
// The composer facts come from the 3 Dec live probe of the real muse.ai
// page (bukti-v153): the chat feed is #hatch-chat-scroll and the
// composer is textarea[aria-label="Message"]. The composer is a
// controlled React field, so the send script sets its value through the
// native prototype setter and dispatches a real input event — assigning
// .value directly would leave React's state empty and the message would
// silently not send. Success is verified, not assumed: after triggering
// the send the script waits until the composer reads empty.

// Probe: is there a composer on this page at all, and is it the REAL
// (materialized) one? A logged-out account sits on the sign-in page,
// which has no composer. A page whose view has never been live keeps
// its chat UI unmaterialized: the Message textarea exists but is not
// visible and there is no chat feed — sends into it go nowhere
// (field diagnosis, 4 Dec). Since v1.6.2 account views are parked
// Chromium-visible in the background (see layout() in main.js), so
// the UI materializes without the view ever coming to the front;
// composerVisible / hasFeed let the caller wait for the real UI.
function buildComposerProbeScript() {
  return `(function () {
  function findComposer() {
    var tas = document.querySelectorAll('textarea');
    for (var i = 0; i < tas.length; i++) {
      if ((tas[i].getAttribute('aria-label') || '') === 'Message') return tas[i];
    }
    if (tas.length) return tas[0];
    return document.querySelector('[contenteditable="true"]');
  }
  var c = findComposer();
  var visible = !!(c && (c.offsetParent || c.getClientRects().length));
  return { hasComposer: !!c, composerVisible: visible, hasFeed: !!document.getElementById('hatch-chat-scroll'), url: location.href };
})()`;
}

// The feed's full text (same feed element as the reply snapshot), or
// null when the page has no chat feed. Used for the pre-send baseline
// and the post-finish capture that lib/room-chat.js diffs.
function buildFeedTextScript() {
  return `(function () {
  var feed = document.getElementById('hatch-chat-scroll');
  if (feed) return feed.innerText || '';
  var main = document.querySelector('main');
  return main ? (main.innerText || '') : null;
})()`;
}

// Send one message through the page's own composer. Resolves to
// { ok: true, via: 'button' | 'enter' } once the composer has cleared
// (the page accepted the message), or { ok: false, reason } with
// reason 'no-composer' | 'not-sent'.
// Cold-page lesson (field runs 1–3, 4 Dec): on a freshly loaded view
// the composer subtree is still settling — the send button enables
// late and re-renders replace the node. A single 400ms wait + one
// click raced that and read as 'not-sent' on every cold account,
// while warm accounts sent fine. So: poll for an ENABLED button with
// fresh queries, click, then verify over a longer window with one
// re-click if the text is still sitting there.
function buildSendScript(text) {
  const literal = JSON.stringify(String(text == null ? '' : text));
  return `(async function () {
  var TEXT = ${literal};
  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  function findComposer() {
    var tas = document.querySelectorAll('textarea');
    for (var i = 0; i < tas.length; i++) {
      if ((tas[i].getAttribute('aria-label') || '') === 'Message') return tas[i];
    }
    if (tas.length) return tas[0];
    return document.querySelector('[contenteditable="true"]');
  }
  function composerText(c) {
    if (!c) return null;
    if (c.tagName === 'TEXTAREA' || c.tagName === 'INPUT') return c.value;
    return c.innerText || '';
  }
  function findSendButton() {
    var btns = document.querySelectorAll('button, [role="button"]');
    for (var i = 0; i < btns.length; i++) {
      var l = (btns[i].getAttribute('aria-label') || '').trim().toLowerCase();
      if (l === 'send' || l === 'send message' || l === 'kirim' || l === 'kirim pesan') return btns[i];
    }
    return null;
  }
  function buttonEnabled(b) {
    return !!b && !b.disabled && b.getAttribute('aria-disabled') !== 'true';
  }
  var c = findComposer();
  if (!c) return { ok: false, reason: 'no-composer' };
  c.focus();
  if (c.tagName === 'TEXTAREA' || c.tagName === 'INPUT') {
    var proto = c.tagName === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
    var desc = Object.getOwnPropertyDescriptor(proto, 'value');
    if (desc && desc.set) desc.set.call(c, TEXT); else c.value = TEXT;
  } else {
    document.execCommand('selectAll', false, null);
    document.execCommand('insertText', false, TEXT);
  }
  c.dispatchEvent(new InputEvent('input', { bubbles: true, inputType: 'insertText', data: TEXT }));
  var btn = null;
  for (var i = 0; i < 24; i++) {
    await sleep(250);
    btn = findSendButton();
    if (buttonEnabled(btn)) break;
    btn = null;
  }
  var via = null;
  if (btn) {
    btn.click();
    via = 'button';
  } else {
    var opts = { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true };
    c.dispatchEvent(new KeyboardEvent('keydown', opts));
    c.dispatchEvent(new KeyboardEvent('keypress', opts));
    c.dispatchEvent(new KeyboardEvent('keyup', opts));
    via = 'enter';
  }
  var reclicked = false;
  for (var j = 0; j < 20; j++) {
    await sleep(250);
    var now = composerText(findComposer());
    if (now === null || now === '') return { ok: true, via: via };
    if (!reclicked && j === 9) {
      reclicked = true;
      var b2 = findSendButton();
      if (buttonEnabled(b2)) { b2.click(); via = 'button'; }
    }
  }
  return { ok: false, reason: 'not-sent' };
})()`;
}

module.exports = { buildComposerProbeScript, buildFeedTextScript, buildSendScript };
