// Generated banner art: an aurora over blocky mountains, tinted by the
// instance's icon and shaped by its id, so every instance gets its own scene.

const PALETTES = {
  night:   { sky: ["#070b1d", "#13204a", "#24376b"], aurora: ["#46e6b0", "#5b8cff", "#a97bff"], hills: ["#1d2b52", "#131d3a", "#0b1126"], stars: true },
  forest:  { sky: ["#061614", "#0f2f37", "#1d4f5a"], aurora: ["#5cf2a0", "#2fd3c4", "#7cd4ff"], hills: ["#163a37", "#0e2726", "#071816"], stars: true },
  ice:     { sky: ["#0a1830", "#1d4673", "#4c8cc0"], aurora: ["#9ff4ff", "#5ad7ff", "#b6c8ff"], hills: ["#3b6a95", "#25496e", "#14304d"], stars: true },
  dusk:    { sky: ["#1b1033", "#5b2a63", "#e0795e"], aurora: ["#ffb36b", "#ff7fa8", "#c68bff"], hills: ["#3a2049", "#251530", "#150b1d"], stars: false },
  ember:   { sky: ["#1a0606", "#4a1210", "#a3361b"], aurora: ["#ff9b3d", "#ff5a36", "#ffd15c"], hills: ["#4a1714", "#2e0d0c", "#190606"], stars: false },
  void:    { sky: ["#0b0716", "#241640", "#45306d"], aurora: ["#e8e27a", "#b88cff", "#7f6bff"], hills: ["#2a1f45", "#1a132d", "#0d0919"], stars: true },
  steel:   { sky: ["#0c1117", "#1f2a36", "#3b4a5a"], aurora: ["#8fd1ff", "#c3d3e6", "#76f0d0"], hills: ["#2a3644", "#1a232e", "#0e141b"], stars: true },
};

const BY_ICON = {
  grass: "forest", flower: "forest", log: "dusk", chest: "dusk", stone: "steel", sword: "steel",
  gem: "ice", water: "ice", snow: "ice", ore: "night", lava: "ember", netherrack: "ember", endstone: "void",
};

function rng(seedStr) {
  let h = 2166136261;
  for (const c of seedStr) h = Math.imul(h ^ c.charCodeAt(0), 16777619);
  return () => {
    h += 0x6d2b79f5;
    let t = h;
    t = Math.imul(t ^ (t >>> 15), t | 1);
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function ridge(r, W, base, amp, step) {
  // Stepped silhouette: flat runs like stacked blocks.
  let h = amp * (0.3 + r() * 0.5);
  let d = `M0 ${900}`;
  for (let x = 0; x <= W; x += step) {
    h = Math.max(amp * 0.1, Math.min(amp, h + (r() - 0.5) * amp * 0.55));
    const y = Math.round(base - h);
    d += ` L${x} ${y} L${x + step} ${y}`;
  }
  return d + ` L${W} 900 Z`;
}

function ribbon(r, W, y0, amp, phase) {
  let d = "";
  for (let x = -40; x <= W + 40; x += 40) {
    const y = y0 + Math.sin(x / 210 + phase) * amp + Math.sin(x / 90 + phase * 2) * amp * 0.25;
    d += (d ? " L" : "M") + `${x} ${y.toFixed(1)}`;
  }
  return d;
}

const cache = new Map();

/** Returns a data: URL with an SVG scene for this instance. */
export function generatedArt(inst) {
  const key = `${inst.id}|${inst.icon?.name}`;
  if (cache.has(key)) return cache.get(key);
  const pal = PALETTES[BY_ICON[inst.icon?.name] || "night"];
  const r = rng(inst.id || "aurora");
  const W = 1600;

  let stars = "";
  if (pal.stars) {
    for (let i = 0; i < 90; i++) {
      const x = Math.round(r() * W), y = Math.round(r() * 420), s = r() < 0.15 ? 3 : 2;
      stars += `<rect x="${x}" y="${y}" width="${s}" height="${s}" fill="#fff" opacity="${(0.25 + r() * 0.6).toFixed(2)}"/>`;
    }
  }

  let ribbons = "";
  pal.aurora.forEach((c, i) => {
    const path = ribbon(r, W, 210 + i * 60 + r() * 50, 50 + r() * 50, r() * 6);
    ribbons += `<path d="${path}" stroke="${c}" stroke-width="${110 - i * 25}" fill="none" opacity="${0.35 - i * 0.06}" filter="url(#b1)"/>`;
    ribbons += `<path d="${path}" stroke="${c}" stroke-width="${18 - i * 4}" fill="none" opacity="${0.55 - i * 0.1}" filter="url(#b2)"/>`;
  });

  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} 900" preserveAspectRatio="xMidYMid slice">
<defs>
<linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${pal.sky[0]}"/><stop offset=".6" stop-color="${pal.sky[1]}"/><stop offset="1" stop-color="${pal.sky[2]}"/></linearGradient>
<filter id="b1" x="-10%" y="-50%" width="120%" height="200%"><feGaussianBlur stdDeviation="34"/></filter>
<filter id="b2" x="-10%" y="-50%" width="120%" height="200%"><feGaussianBlur stdDeviation="6"/></filter>
</defs>
<rect width="${W}" height="900" fill="url(#s)"/>
${stars}${ribbons}
<path d="${ridge(r, W, 700, 330, 64)}" fill="${pal.hills[0]}"/>
<path d="${ridge(r, W, 800, 260, 48)}" fill="${pal.hills[1]}"/>
<path d="${ridge(r, W, 900, 170, 40)}" fill="${pal.hills[2]}"/>
</svg>`;
  const url = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg);
  cache.set(key, url);
  return url;
}

/** Custom banner if the player set one, otherwise generated art. */
export const artFor = (inst) => (inst ? inst.art_url || generatedArt(inst) : generatedArt({ id: "aurora-home", icon: { name: "ore" } }));
