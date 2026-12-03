'use strict';
// Pure mapping behind the shell's dark-mode toggle.
//
// The toggle must reach the WEB content, not just the shell CSS: muse.ai
// accounts whose appearance is set to "system" follow the
// `prefers-color-scheme` media query, and in Electron that query is driven
// by `nativeTheme.themeSource` in the main process. So flipping the toggle
// sets themeSource from this mapping — no CSS is ever injected into pages.

function themeSourceFor(darkMode) {
  return darkMode === true ? 'dark' : 'light';
}

function windowBackgroundFor(darkMode) {
  // Window background behind the shell, paired with the theme source so the
  // frame never flashes the opposite scheme while views load.
  return darkMode === true ? '#17181d' : '#f2f3f5';
}

module.exports = { themeSourceFor, windowBackgroundFor };
