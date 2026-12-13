// Interface glyphs (24px stroke icons) and the built-in 8×8 pixel instance icons.

const s = (d, extra = "") =>
  `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" ${extra}>${d}</svg>`;

export const I = {
  library: s(`<rect x="3" y="3" width="7" height="7" rx="1"/><rect x="14" y="3" width="7" height="7" rx="1"/><rect x="3" y="14" width="7" height="7" rx="1"/><rect x="14" y="14" width="7" height="7" rx="1"/>`),
  browse: s(`<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>`),
  settings: s(`<path d="M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1Z"/>`),
  home: s(`<path d="M3 11 12 4l9 7"/><path d="M5 10v10h14V10"/>`),
  image: s(`<rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="9" cy="10" r="2"/><path d="m21 17-5-5-9 8"/>`),
  palette: s(`<path d="M12 3a9 9 0 1 0 0 18c1.1 0 1.6-.8 1.6-1.6 0-.5-.2-.8-.4-1.1-.3-.3-.4-.6-.4-1 0-.9.7-1.5 1.6-1.5H16a5 5 0 0 0 5-5c0-4.4-4-7.8-9-7.8Z"/><circle cx="7.5" cy="11" r="1"/><circle cx="10" cy="7" r="1"/><circle cx="15" cy="7.5" r="1"/>`),
  cpu: s(`<rect x="5" y="5" width="14" height="14" rx="2"/><path d="M9 1v4M15 1v4M9 19v4M15 19v4M1 9h4M1 15h4M19 9h4M19 15h4"/>`),
  info: s(`<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.5"/>`),
  rocket: s(`<path d="M5 15c-1.5 1.3-2 5-2 5s3.7-.5 5-2c.7-.8.7-2.1-.1-2.9a2.1 2.1 0 0 0-2.9-.1Z"/><path d="M12 15l-3-3a15 15 0 0 1 9-9c1.5 0 3 1.5 3 3a15 15 0 0 1-9 9Z"/>`),
  back: s(`<path d="m15 18-6-6 6-6"/>`),
  plus: s(`<path d="M12 5v14M5 12h14"/>`),
  import: s(`<path d="M12 3v12M7 10l5 5 5-5"/><path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"/>`),
  play: `<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.5v15a1 1 0 0 0 1.5.86l12.5-7.5a1 1 0 0 0 0-1.72L8.5 3.64A1 1 0 0 0 7 4.5Z"/></svg>`,
  stop: `<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><rect x="5" y="5" width="14" height="14" rx="2"/></svg>`,
  folder: s(`<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/>`),
  more: s(`<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>`),
  trash: s(`<path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"/>`),
  copy: s(`<rect x="8" y="8" width="13" height="13" rx="2"/><path d="M16 8V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h3"/>`),
  external: s(`<path d="M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/>`),
  user: s(`<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>`),
  min: s(`<path d="M5 12h14"/>`),
  max: s(`<rect x="5" y="5" width="14" height="14" rx="1"/>`),
  close: s(`<path d="M6 6l12 12M18 6 6 18"/>`),
  chevron: s(`<path d="m6 9 6 6 6-6"/>`),
  download: s(`<path d="M12 4v11M7 10l5 5 5-5M5 20h14"/>`),
  heart: s(`<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10Z"/>`),
  star: s(`<path d="m12 3 2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9Z"/>`),
  upload: s(`<path d="M12 20V9M7 14l5-5 5 5M5 4h14"/>`),
  file: s(`<path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8Z"/><path d="M14 3v5h5"/>`),
  bricks: s(`<rect x="3" y="4" width="18" height="16" rx="1.5"/><path d="M3 9.3h18M3 14.7h18M9 4v5.3M15 4v5.3M12 9.3v5.4M6 9.3v5.4M18 9.3v5.4M9 14.7V20M15 14.7V20"/>`),
  hammer: s(`<path d="m14 12-8.5 8.5a2.1 2.1 0 0 1-3-3L11 9"/><path d="m15 13 6-6-3-3-2 1-3-2-3 3 2 3-1 2Z"/>`),
  refresh: s(`<path d="M20 11a8 8 0 0 0-14.9-3.9L4 8.5"/><path d="M4 4v4.5h4.5"/><path d="M4 13a8 8 0 0 0 14.9 3.9l1.1-1.4"/><path d="M20 20v-4.5h-4.5"/>`),
  arrowUp: s(`<path d="M12 19V5"/><path d="m5 12 7-7 7 7"/>`),
  check: s(`<path d="m5 12 5 5 9-10"/>`),
  logo: `<svg viewBox="0 0 8 8" shape-rendering="crispEdges" aria-hidden="true"><rect width="8" height="8" fill="#7a8087"/><rect x="0" y="0" width="3" height="3" fill="#959ba1"/><rect x="5" y="1" width="3" height="2" fill="#666c72"/><rect x="2" y="5" width="4" height="3" fill="#8b9197"/><rect x="4" y="3" width="1" height="1" fill="var(--accent)"/><rect x="1" y="4" width="1" height="1" fill="var(--accent)"/><rect x="6" y="5" width="1" height="1" fill="var(--accent)"/></svg>`,
};

// 8×8 pixel icons. Each letter maps to a color in `p`.
const PIXELS = {
  grass: { p: { G: "#6fb342", g: "#5a9a34", d: "#8b5a3c", D: "#6f4630", b: "#9c6b4b" },
    rows: ["GgGGgGGg", "gGgGGgGG", "GdgGdGgd", "dDddDdbd", "ddbdDddD", "DddDdbdd", "dbdddDdd", "ddDdbddD"] },
  stone: { p: { s: "#8a8f94", S: "#6f757b", l: "#a3a8ad" },
    rows: ["sSslssSs", "ssSsslss", "lsssSsss", "sSsssslS", "ssslsSss", "sSsssssl", "ssSlsSss", "lsssssSs"] },
  log: { p: { b: "#6b4f2e", w: "#c49a62", W: "#9e7444" },
    rows: ["bbbbbbbb", "bwwwwwwb", "bwWWWWwb", "bwWwwWwb", "bwWwwWwb", "bwWWWWwb", "bwwwwwwb", "bbbbbbbb"] },
  chest: { p: { o: "#5e3c19", c: "#b07a3a", C: "#8f5f2b", K: "#d9dde0" },
    rows: ["oooooooo", "occcccco", "oCCCCCCo", "oooKKooo", "occKKcco", "occcccco", "oCCCCCCo", "oooooooo"] },
  gem: { p: { n: "#20282f", A: "#c4fff7", B: "#4fd1c5", C: "#2a9d93" },
    rows: ["nnnnnnnn", "nnABBAnn", "nABCCBAn", "ABCCCCBA", "nBCCCCBn", "nnBCCBnn", "nnnBBnnn", "nnnnnnnn"] },
  ore: { p: { s: "#8a8f94", S: "#6f757b", y: "#f3c74b" },
    rows: ["sSssSsss", "syysssSs", "sySssyys", "sssSsyss", "SssssSss", "ssyySsss", "sSysssyS", "sssssyys"] },
  sword: { p: { n: "#20282f", M: "#dfe5e8", m: "#9aa4ab", h: "#8b5a3c" },
    rows: ["nnnnnnMm", "nnnnnMmM", "nnnnMmMn", "nhnMmMnn", "nnhmMnnn", "nnhhnnnn", "nhnnhnnn", "hnnnnnnn"] },
  flower: { p: { g: "#4e8a32", r: "#e0533d", y: "#f5d04a", s: "#2f6b1f" },
    rows: ["gggggggg", "ggrrrggg", "grryrrgg", "ggrrrggg", "gggsgggg", "ggssgggg", "gggssggg", "gggsgggg"] },
  water: { p: { w: "#3d6fd6", W: "#2f58b3", l: "#6b97f0" },
    rows: ["wWwwlwww", "wwlwWwWw", "Wwwwwlww", "wlWwwwwW", "wwwlwWww", "wWwwwwlw", "lwwWwwww", "wwwwlwWw"] },
  lava: { p: { w: "#e8691f", W: "#c4471a", l: "#ffb12e" },
    rows: ["wWwwlwww", "wwlwWwWw", "Wwwwwlww", "wlWwwwwW", "wwwlwWww", "wWwwwwlw", "lwwWwwww", "wwwwlwWw"] },
  snow: { p: { w: "#f4f8fb", W: "#dbe6ee", l: "#c3d4e1" },
    rows: ["wWwwwwlw", "wwwlwwww", "Wwwwwwww", "wwwWwlww", "wlwwwwwW", "wwwwlwww", "wWwwwwwl", "wwwlwWww"] },
  endstone: { p: { e: "#e6e2a8", E: "#cfc98a", p: "#b8b27a" },
    rows: ["eEeepeEe", "eeEeeeep", "peeeEeee", "eeepeeEe", "EeeeeeEe", "eepeEeee", "eEeeeepe", "eeeEpeee"] },
  netherrack: { p: { r: "#7a2f2f", R: "#963c37", d: "#561f1f" },
    rows: ["rRrdrrRr", "rrdrRrrd", "Rrrrrdrr", "rdRrrrRr", "rrrdRrrd", "dRrrrrdr", "rrRdrRrr", "rdrrrrRd"] },
};

export const PRESET_NAMES = Object.keys(PIXELS);

export function pixelSvg(name) {
  const icon = PIXELS[name] || PIXELS.grass;
  let rects = "";
  icon.rows.forEach((row, y) => {
    [...row].forEach((ch, x) => {
      rects += `<rect x="${x}" y="${y}" width="1.02" height="1.02" fill="${icon.p[ch] || "#000"}"/>`;
    });
  });
  return `<svg viewBox="0 0 8 8" shape-rendering="crispEdges" aria-hidden="true">${rects}</svg>`;
}
