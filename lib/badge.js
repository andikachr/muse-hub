'use strict';
// Taskbar badge artwork for the total unread count.
//
// badgeLabel: null when there is nothing to show (badge removed),
// '99+' for anything above 99. badgeSvg renders the red disc used as the
// overlay image source (the shell draws it to a canvas to get a PNG).

function badgeLabel(total) {
  const n = Number.isFinite(total) ? Math.floor(total) : 0;
  if (n <= 0) return null;
  return n > 99 ? '99+' : String(n);
}

function badgeSvg(total) {
  const label = badgeLabel(total);
  if (!label) return null;
  const fontSize = label.length >= 3 ? 13 : label.length === 2 ? 17 : 20;
  return '<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32" viewBox="0 0 32 32">'
    + '<circle cx="16" cy="16" r="15" fill="#d64550" stroke="#ffffff" stroke-width="2"/>'
    + '<text x="16" y="17" text-anchor="middle" dominant-baseline="central" '
    + 'font-family="Segoe UI, Arial, sans-serif" font-weight="700" font-size="' + fontSize + '" fill="#ffffff">'
    + label + '</text></svg>';
}

module.exports = { badgeLabel, badgeSvg };
