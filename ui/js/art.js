// Generated banner art: a planet rising over the horizon in deep space, lit from one
// side, with thin orbit lines and sometimes a ring or a moon. The planet's colors come
// from the instance's icon and its shape from the instance id, so each gets its own scene.

const PALETTES = {
  // lit side, mid tone, night side, atmosphere glow
  indigo: { lit: "#a9b6ff", mid: "#3b4bb0", dark: "#070a22", glow: "#7c8bff", bands: true },
  teal:   { lit: "#8ff3d0", mid: "#1f7a6a", dark: "#03140f", glow: "#4fe0b5", bands: false },
  ice:    { lit: "#d6f5ff", mid: "#4a9cc4", dark: "#04121c", glow: "#8fdcff", bands: false },
  amber:  { lit: "#ffd9a6", mid: "#b5623a", dark: "#1a0905", glow: "#ffad6b", bands: true },
  ember:  { lit: "#ffb79a", mid: "#c2382a", dark: "#1c0303", glow: "#ff6a4d", bands: false },
  violet: { lit: "#dcc6ff", mid: "#6a3fc0", dark: "#0c0520", glow: "#b48cff", bands: true },
  steel:  { lit: "#e2e8f2", mid: "#5b6b80", dark: "#080c12", glow: "#a8b8d0", bands: false },
};

const BY_ICON = {
  grass: "teal", flower: "teal", log: "amber", chest: "amber", stone: "steel", sword: "steel",
  gem: "ice", water: "ice", snow: "ice", ore: "indigo", lava: "ember", netherrack: "ember", endstone: "violet",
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

const cache = new Map();
const f = (n) => n.toFixed(1);

/** Returns a data: URL with an SVG scene for this instance. */
export function generatedArt(inst) {
  const key = `${inst.id}|${inst.icon?.name}`;
  if (cache.has(key)) return cache.get(key);
  const p = PALETTES[BY_ICON[inst.icon?.name] || "indigo"];
  const r = rng(inst.id || "aurora");
  const W = 1600, H = 900;

  // Planet: a big disc whose top arc forms a horizon on the right.
  const R = 560 + r() * 260;
  const cx = W * (0.62 + r() * 0.22);
  const cy = H + R * (0.18 + r() * 0.3);
  const lightAngle = -2.2 + r() * 0.6; // light from the upper left
  const lx = 0.5 + Math.cos(lightAngle) * 0.45, ly = 0.5 + Math.sin(lightAngle) * 0.45;

  let stars = "";
  for (let i = 0; i < 160; i++) {
    const x = r() * W, y = r() * H * 0.85, s = r() < 0.08 ? 1.6 : r() < 0.4 ? 1 : 0.6;
    stars += `<circle cx="${f(x)}" cy="${f(y)}" r="${s}" fill="#eef2ff" opacity="${(0.25 + r() * 0.6).toFixed(2)}"/>`;
  }

  // Thin orbit lines around the planet.
  let orbits = "";
  const orbitCount = 2 + Math.floor(r() * 2);
  const tilt = -14 + r() * 10;
  let moon = "";
  for (let i = 0; i < orbitCount; i++) {
    const rx = R * (1.25 + i * 0.32 + r() * 0.08), ry = rx * (0.16 + r() * 0.06);
    orbits += `<ellipse cx="${f(cx)}" cy="${f(cy - R * 0.55)}" rx="${f(rx)}" ry="${f(ry)}" fill="none" stroke="#dfe5ff" stroke-opacity="${(0.07 + i * 0.015).toFixed(3)}" stroke-width="1.2" transform="rotate(${f(tilt)} ${f(cx)} ${f(cy - R * 0.55)})"/>`;
    if (i === orbitCount - 1) {
      // A moon sitting on the outer orbit, on the far side from the planet's light.
      const a = Math.PI * (1.08 + r() * 0.28);
      const mx = cx + Math.cos(a) * rx, my = cy - R * 0.55 + Math.sin(a) * ry;
      const rad = (tilt * Math.PI) / 180, ox = cx, oy = cy - R * 0.55;
      const tx = ox + (mx - ox) * Math.cos(rad) - (my - oy) * Math.sin(rad);
      const ty = oy + (mx - ox) * Math.sin(rad) + (my - oy) * Math.cos(rad);
      const mr = 10 + r() * 14;
      if (tx > 40 && tx < W - 40 && ty > 40 && ty < H - 40) {
        moon = `<circle cx="${f(tx)}" cy="${f(ty)}" r="${f(mr)}" fill="url(#moon)"/>`;
      }
    }
  }

  // Surface bands for gas giants.
  let bands = "";
  if (p.bands) {
    for (let i = 0; i < 6; i++) {
      const y = cy - R + R * (0.12 + i * 0.11 + r() * 0.05);
      bands += `<ellipse cx="${f(cx)}" cy="${f(y)}" rx="${f(R * 1.05)}" ry="${f(8 + r() * 26)}" fill="${i % 2 ? p.lit : p.dark}" opacity="${(0.05 + r() * 0.08).toFixed(2)}"/>`;
    }
  }

  const ring = r() < 0.45
    ? `<ellipse cx="${f(cx)}" cy="${f(cy - R * 0.08)}" rx="${f(R * 1.55)}" ry="${f(R * 0.22)}" fill="none" stroke="${p.lit}" stroke-opacity=".18" stroke-width="14" transform="rotate(${f(tilt + 4)} ${f(cx)} ${f(cy)})"/>
<ellipse cx="${f(cx)}" cy="${f(cy - R * 0.08)}" rx="${f(R * 1.55)}" ry="${f(R * 0.22)}" fill="none" stroke="${p.lit}" stroke-opacity=".5" stroke-width="1.4" transform="rotate(${f(tilt + 4)} ${f(cx)} ${f(cy)})"/>`
    : "";

  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} ${H}" preserveAspectRatio="xMidYMid slice">
<defs>
<radialGradient id="sky" cx="${f(cx / W)}" cy="1" r="1.1"><stop offset="0" stop-color="${p.glow}" stop-opacity=".16"/><stop offset=".55" stop-color="${p.glow}" stop-opacity=".03"/><stop offset="1" stop-color="#04050a" stop-opacity="0"/></radialGradient>
<radialGradient id="body" cx="${f(lx)}" cy="${f(ly)}" r=".85"><stop offset="0" stop-color="${p.lit}"/><stop offset=".45" stop-color="${p.mid}"/><stop offset="1" stop-color="${p.dark}"/></radialGradient>
<linearGradient id="night" x1="${f(lx)}" y1="${f(ly)}" x2="${f(1 - lx)}" y2="${f(1 - ly)}"><stop offset=".45" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".75"/></linearGradient>
<linearGradient id="rim" x1="${f(lx)}" y1="${f(ly)}" x2="${f(1 - lx)}" y2="${f(1 - ly)}"><stop offset="0" stop-color="${p.lit}" stop-opacity=".95"/><stop offset=".5" stop-color="${p.glow}" stop-opacity=".25"/><stop offset=".75" stop-color="${p.glow}" stop-opacity="0"/></linearGradient>
<radialGradient id="moon" cx=".3" cy=".3" r=".8"><stop offset="0" stop-color="#f2f4fb"/><stop offset=".6" stop-color="#7a8096"/><stop offset="1" stop-color="#14161f"/></radialGradient>
<filter id="haze" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="22"/></filter>
<clipPath id="disc"><circle cx="${f(cx)}" cy="${f(cy)}" r="${f(R)}"/></clipPath>
</defs>
<rect width="${W}" height="${H}" fill="#04050a"/>
<rect width="${W}" height="${H}" fill="url(#sky)"/>
${stars}
${orbits}
<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(R + 10)}" fill="none" stroke="${p.glow}" stroke-opacity=".35" stroke-width="30" filter="url(#haze)"/>
<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(R)}" fill="url(#body)"/>
<g clip-path="url(#disc)">${bands}<rect x="${f(cx - R)}" y="${f(cy - R)}" width="${f(R * 2)}" height="${f(R * 2)}" fill="url(#night)"/></g>
<circle cx="${f(cx)}" cy="${f(cy)}" r="${f(R - 1)}" fill="none" stroke="url(#rim)" stroke-width="2.5"/>
${ring}
${moon}
</svg>`;
  const url = "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg);
  cache.set(key, url);
  return url;
}

/** Custom banner if the player set one, otherwise generated art. */
export const artFor = (inst) => (inst ? inst.art_url || generatedArt(inst) : generatedArt({ id: "aurora-home", icon: { name: "ore" } }));
