'use strict';
// Pixel "game title wordmark" default avatars (v1.5.2).
//
// The Owner picked design no. 1 from mock-ui/avatar-pixel3.html: account
// initials drawn procedurally from a 7x9 bitmap, dark pixel outline,
// vertical gradient fill (white -> the account's light tone), a hard
// pixel shadow, on a rounded tile in the account colour. This module is
// the pure renderer behind it: main.js computes the SVG strings and the
// shell only inserts them (same pattern as lib/badge.js). No account
// name text ever enters the SVG — a name only selects glyphs and its
// palette colour, so there is no new injection surface.
//
// The mock shipped only seven glyphs (M, J, P, B, u, o, i) for its eight
// sample accounts. The full A-Z / a-z set below keeps those seven
// cell-for-cell and draws the rest in the same hand: ~2-cell strokes,
// lowercase bodies on rows 3-8, ascenders reaching the top rows,
// descenders compressed into the 9-row grid.

// 7 columns x 9 rows per glyph, 'X' = lit pixel.
const FONT9 = {
  A: ['.XXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXXX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX'],
  B: ['XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXX..', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.'],
  C: ['.XXXXX.', 'XX...XX', 'XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX...XX', '.XXXXX.'],
  D: ['XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.'],
  E: ['XXXXXXX', 'XX.....', 'XX.....', 'XX.....', 'XXXXXX.', 'XX.....', 'XX.....', 'XX.....', 'XXXXXXX'],
  F: ['XXXXXXX', 'XX.....', 'XX.....', 'XX.....', 'XXXXXX.', 'XX.....', 'XX.....', 'XX.....', 'XX.....'],
  G: ['.XXXXX.', 'XX...XX', 'XX.....', 'XX.....', 'XX..XXX', 'XX...XX', 'XX...XX', 'XX...XX', '.XXXXX.'],
  H: ['XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXXX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX'],
  I: ['XXXXXXX', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..', 'XXXXXXX'],
  J: ['.XXXXX.', '....XX.', '....XX.', '....XX.', '....XX.', '....XX.', '....XX.', 'XX..XX.', '.XXXX..'],
  K: ['XX...XX', 'XX..XX.', 'XX.XX..', 'XXXXX..', 'XX.XX..', 'XX..XX.', 'XX...XX', 'XX...XX', 'XX...XX'],
  L: ['XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX.....', 'XXXXXXX'],
  M: ['X.....X', 'XX...XX', 'X.X.X.X', 'X.X.X.X', 'X..X..X', 'X.....X', 'X.....X', 'X.....X', 'X.....X'],
  N: ['XX...XX', 'XXX..XX', 'XX.X.XX', 'XX.X.XX', 'XX..XXX', 'XX..XXX', 'XX...XX', 'XX...XX', 'XX...XX'],
  O: ['.XXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', '.XXXXX.'],
  P: ['XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.', 'XX.....', 'XX.....', 'XX.....', 'XX.....'],
  Q: ['.XXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX.X.XX', 'XX..XXX', '.XXXXX.', '....XXX'],
  R: ['XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.', 'XX.XX..', 'XX..XX.', 'XX...XX', 'XX...XX'],
  S: ['.XXXXXX', 'XX.....', 'XX.....', 'XX.....', '.XXXXX.', '.....XX', '.....XX', '.....XX', 'XXXXXX.'],
  T: ['XXXXXXX', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..'],
  U: ['XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', '.XXXXX.'],
  V: ['XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', '.XX.XX.', '.XX.XX.', '..XXX..'],
  W: ['X.....X', 'X.....X', 'X.....X', 'X..X..X', 'X..X..X', 'X.X.X.X', 'X.X.X.X', 'XX...XX', 'XX...XX'],
  X: ['XX...XX', '.XX.XX.', '.XX.XX.', '..XXX..', '..XXX..', '.XX.XX.', '.XX.XX.', 'XX...XX', 'XX...XX'],
  Y: ['XX...XX', 'XX...XX', '.XX.XX.', '.XX.XX.', '..XXX..', '...XX..', '...XX..', '...XX..', '...XX..'],
  Z: ['XXXXXXX', '.....XX', '....XX.', '...XX..', '...XX..', '..XX...', '..XX...', '.XX....', 'XXXXXXX'],
  a: ['.......', '.......', '.......', '.XXXXX.', '.....XX', '.XXXXXX', 'XX...XX', 'XX...XX', '.XXXXXX'],
  b: ['XX.....', 'XX.....', 'XX.....', 'XX.....', 'XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XXXXXX.'],
  c: ['.......', '.......', '.......', '.XXXXX.', 'XX...XX', 'XX.....', 'XX.....', 'XX...XX', '.XXXXX.'],
  d: ['.....XX', '.....XX', '.....XX', '.....XX', '.XXXXXX', 'XX...XX', 'XX...XX', 'XX...XX', '.XXXXXX'],
  e: ['.......', '.......', '.......', '.XXXXX.', 'XX...XX', 'XXXXXXX', 'XX.....', 'XX...XX', '.XXXXX.'],
  f: ['...XXXX', '...XX..', '...XX..', '.XXXXX.', '...XX..', '...XX..', '...XX..', '...XX..', '...XX..'],
  g: ['.......', '.......', '.......', '.XXXXXX', 'XX...XX', 'XX...XX', '.XXXXXX', '.....XX', '.XXXXX.'],
  h: ['XX.....', 'XX.....', 'XX.....', 'XX.....', 'XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX'],
  i: ['.......', '..XX...', '..XX...', '.......', '..XX...', '..XX...', '..XX...', '..XX...', '..XX...'],
  j: ['.......', '...XX..', '...XX..', '.......', '...XX..', '...XX..', '...XX..', 'XX.XX..', '.XXXX..'],
  k: ['XX.....', 'XX.....', 'XX.....', 'XX.....', 'XX..XX.', 'XX.XX..', 'XXXX...', 'XX.XX..', 'XX..XX.'],
  l: ['..XX...', '..XX...', '..XX...', '..XX...', '..XX...', '..XX...', '..XX...', '..XX...', '..XXXX.'],
  m: ['.......', '.......', '.......', 'XXX.XXX', 'XX.X.XX', 'XX.X.XX', 'XX.X.XX', 'XX.X.XX', 'XX.X.XX'],
  n: ['.......', '.......', '.......', 'XXXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX'],
  o: ['.......', '.......', '.......', '.XXXXX.', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', '.XXXXX.'],
  p: ['.......', '.......', '.......', 'XXXXXX.', 'XX...XX', 'XX...XX', 'XXXXXX.', 'XX.....', 'XX.....'],
  q: ['.......', '.......', '.......', '.XXXXXX', 'XX...XX', 'XX...XX', '.XXXXXX', '.....XX', '.....XX'],
  r: ['.......', '.......', '.......', 'XX.XXX.', 'XX.XX..', 'XX.....', 'XX.....', 'XX.....', 'XX.....'],
  s: ['.......', '.......', '.......', '.XXXXXX', 'XX.....', '.XXXXX.', '.....XX', '.....XX', 'XXXXXX.'],
  t: ['.......', '...XX..', '...XX..', '.XXXXX.', '...XX..', '...XX..', '...XX..', '...XX..', '....XX.'],
  u: ['.......', '.......', '.......', 'X.....X', 'X.....X', 'X.....X', 'X.....X', 'XX...XX', '.XXXXXX'],
  v: ['.......', '.......', '.......', 'XX...XX', 'XX...XX', 'XX...XX', 'XX...XX', '.XX.XX.', '..XXX..'],
  w: ['.......', '.......', '.......', 'X.....X', 'X.....X', 'X..X..X', 'X..X..X', 'X.X.X.X', 'XX...XX'],
  x: ['.......', '.......', '.......', 'XX...XX', '.XX.XX.', '..XXX..', '..XXX..', '.XX.XX.', 'XX...XX'],
  y: ['.......', '.......', '.......', 'XX...XX', 'XX...XX', '.XX.XX.', '..XXX..', '...XX..', '..XX...'],
  z: ['.......', '.......', '.......', 'XXXXXXX', '....XX.', '...XX..', '..XX...', '.XX....', 'XXXXXXX'],
};

const ROWS = 9;
const GAP = 1; // empty columns between the two glyphs, as in the mock
const OUTLINE_FILL = '#221507'; // the mock's dark pixel outline
const SHADOW_BASE = '#140b02'; // mixed into the tile colour for the shadow

function hexRgb(hex) {
  return [parseInt(hex.slice(1, 3), 16), parseInt(hex.slice(3, 5), 16), parseInt(hex.slice(5, 7), 16)];
}

// Same interpolation the mock used: returns an 'rgb(r,g,b)' string.
function mixHex(a, b, t) {
  const A = hexRgb(a);
  const B = hexRgb(b);
  return 'rgb(' + A.map((v, i) => Math.round(v + (B[i] - v) * t)).join(',') + ')';
}

// Same rule the shell has always used: first word, first letter upper,
// second letter lower ("Muci" -> "Mu", "Muse Akun 1" -> "Mu").
function initialsOf(name) {
  const w = (String(name || '').trim().split(/\s+/)[0]) || 'M';
  return (w[0] || 'M').toUpperCase() + (w[1] ? w[1].toLowerCase() : '');
}

// Geometry in a 200x200 viewBox. The full variant mirrors the mock
// (letters span 85% of the tile width; the hard shadow sits ~2px away at
// a 96px render). The small variant is for the 32px sidebar: letters get
// a bigger cell and the shadow a full display pixel, so the outline and
// letters stay separate instead of melting together (see Ruling R15).
function layoutFor(small) {
  return small ? { cell: 11, shadow: 6 } : { cell: 10, shadow: 4 };
}

function fmt(n) {
  return Number.isInteger(n) ? String(n) : String(Math.round(n * 10) / 10);
}

// One <path> for a whole layer: a subpath per horizontal run of cells.
// `member(r, c)` decides membership over the padded grid (r in -1..ROWS,
// c in -1..cols); (ox, oy) shifts the layer (the shadow offset).
function layerPath(grid, cols, member, x0, y0, cell, ox, oy) {
  let d = '';
  for (let r = -1; r <= ROWS; r++) {
    let c = -1;
    while (c <= cols) {
      if (!member(r, c)) { c++; continue; }
      const start = c;
      while (c <= cols && member(r, c)) c++;
      const len = c - start;
      const x = x0 + (start + 1) * cell + ox;
      const y = y0 + (r + 1) * cell + oy;
      d += 'M' + fmt(x) + ' ' + fmt(y) + 'h' + fmt(len * cell) + 'v' + fmt(cell) + 'h' + fmt(-len * cell) + 'Z';
    }
  }
  return d;
}

const cache = new Map();

function avatarSvg(opts) {
  const { initials, c1, c2, small } = opts || {};
  const key = [initials || '', c1, c2, small ? 's' : 'f'].join('|');
  if (cache.has(key)) return cache.get(key);

  let glyphs = String(initials || '').split('').map(ch => FONT9[ch]).filter(Boolean);
  if (!glyphs.length) glyphs = [FONT9.M, FONT9.u];
  const grid = [];
  for (let r = 0; r < ROWS; r++) grid.push(glyphs.map(g => g[r]).join('.'.repeat(GAP)));
  const cols = grid[0].length;
  const lit = (r, c) => r >= 0 && r < ROWS && c >= 0 && c < cols && grid[r][c] === 'X';
  const inShape = (r, c) => {
    for (let dr = -1; dr <= 1; dr++) for (let dc = -1; dc <= 1; dc++) {
      if (lit(r + dr, c + dc)) return true;
    }
    return false;
  };

  const { cell, shadow } = layoutFor(Boolean(small));
  const W = cols + 2;
  const H = ROWS + 2;
  const x0 = (200 - W * cell) / 2;
  const y0 = (200 - H * cell) / 2;

  let svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">'
    + '<rect width="200" height="200" rx="48" fill="' + c1 + '"/>';
  const shadowD = layerPath(grid, cols, inShape, x0, y0, cell, shadow, shadow);
  if (shadowD) svg += '<path d="' + shadowD + '" fill="' + mixHex(c1, SHADOW_BASE, 0.55) + '" shape-rendering="crispEdges"/>';
  const outlineD = layerPath(grid, cols, (r, c) => inShape(r, c) && !lit(r, c), x0, y0, cell, 0, 0);
  if (outlineD) svg += '<path d="' + outlineD + '" fill="' + OUTLINE_FILL + '" shape-rendering="crispEdges"/>';
  for (let r = 0; r < ROWS; r++) {
    const d = layerPath(grid, cols, (rr, c) => rr === r && lit(rr, c), x0, y0, cell, 0, 0);
    if (d) svg += '<path d="' + d + '" fill="' + mixHex('#ffffff', c2, 0.15 + 0.85 * (r / (ROWS - 1))) + '" shape-rendering="crispEdges"/>';
  }
  svg += '</svg>';
  cache.set(key, svg);
  return svg;
}

module.exports = { FONT9, initialsOf, mixHex, layoutFor, avatarSvg };
