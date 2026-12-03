'use strict';
// Interface language logic (v1.5.6). The dictionaries themselves live
// in lib/i18n-dict.js — a UMD file shared verbatim with the shell page
// (which loads it via <script>), so main and renderer can never drift.
// This module only adds: the language list, normalization of stored
// values, and {placeholder} interpolation.

const DICTS = require('./i18n-dict');

const LANGS = ['id', 'en'];
const DEFAULT_LANG = 'id';

function normalizeLang(value) {
  return LANGS.includes(value) ? value : DEFAULT_LANG;
}

function dictFor(lang) {
  return DICTS[normalizeLang(lang)] || DICTS[DEFAULT_LANG];
}

// translate(lang, key, {var: value}) — unknown keys fall back to the
// default language, then to the key itself; placeholders without a
// matching var are left untouched.
function translate(lang, key, vars) {
  const dict = dictFor(lang);
  let s = typeof dict[key] === 'string' ? dict[key]
    : typeof DICTS[DEFAULT_LANG][key] === 'string' ? DICTS[DEFAULT_LANG][key]
    : String(key);
  if (vars) {
    for (const [k, v] of Object.entries(vars)) {
      s = s.split('{' + k + '}').join(String(v));
    }
  }
  return s;
}

module.exports = { LANGS, DEFAULT_LANG, DICTS, normalizeLang, dictFor, translate };
