// The live starfield behind the launcher: three depth layers that drift and follow the
// mouse a little (parallax), stars that twinkle, and the occasional shooting star.
// Holds still when the system asks for reduced motion or "Moving stars" is off, and
// pauses while the window is hidden.

const LAYERS = [
  // depth: how far it moves with the mouse; drift: px per second; size and brightness
  { share: 0.58, depth: 6, drift: 1.6, size: [0.5, 1.0], alpha: [0.25, 0.6] },
  { share: 0.32, depth: 14, drift: 3.4, size: [0.8, 1.4], alpha: [0.4, 0.8] },
  { share: 0.10, depth: 28, drift: 6.5, size: [1.2, 2.0], alpha: [0.65, 1.0] },
];
const DENSITY = 1 / 5200; // stars per CSS pixel of window area

const reduce = window.matchMedia("(prefers-reduced-motion: reduce)");
let canvas, ctx, stars = [], shooters = [];
let w = 0, h = 0, dpr = 1;
let mouse = { x: 0, y: 0 }, eased = { x: 0, y: 0 };
let raf = 0, last = 0, nextShooter = 0;
let moving = true;
let wanted = true; // the "Moving stars" setting

const rand = (a, b) => a + Math.random() * (b - a);

function resize() {
  dpr = Math.min(2, window.devicePixelRatio || 1);
  w = window.innerWidth;
  h = window.innerHeight;
  canvas.width = Math.round(w * dpr);
  canvas.height = Math.round(h * dpr);
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  const total = Math.round(w * h * DENSITY);
  stars = [];
  LAYERS.forEach((L, li) => {
    for (let i = 0; i < total * L.share; i++) {
      stars.push({
        layer: li,
        x: Math.random() * w,
        y: Math.random() * h,
        r: rand(...L.size),
        a: rand(...L.alpha),
        tw: rand(0.6, 2.2), // twinkle speed
        ph: Math.random() * Math.PI * 2,
        // a few stars carry a faint tint of the accent or warm white
        tint: Math.random() < 0.12 ? "accent" : Math.random() < 0.15 ? "warm" : null,
      });
    }
  });
  if (!running()) draw(0);
}

function accentRgb() {
  const v = getComputedStyle(document.documentElement).getPropertyValue("--accent").trim();
  const m = /^#?([0-9a-f]{6})$/i.exec(v);
  if (!m) return [124, 139, 255];
  const n = parseInt(m[1], 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}
let accent = [124, 139, 255];

function spawnShooter(t) {
  // Enter from the top or right edge, travel down-left.
  const fromTop = Math.random() < 0.6;
  const x = fromTop ? rand(w * 0.3, w * 1.05) : w + 20;
  const y = fromTop ? -20 : rand(-20, h * 0.45);
  const angle = rand(Math.PI * 0.72, Math.PI * 0.86); // pointing down-left
  const speed = rand(700, 1100);
  shooters.push({ x, y, vx: Math.cos(angle) * speed, vy: Math.sin(angle) * speed, born: t, life: rand(0.7, 1.1), len: rand(90, 170) });
  nextShooter = t + rand(4.5, 11);
}

function draw(t) {
  ctx.clearRect(0, 0, w, h);
  const [ar, ag, ab] = accent;
  for (const s of stars) {
    const L = LAYERS[s.layer];
    let x = s.x - eased.x * L.depth;
    let y = s.y - eased.y * L.depth;
    if (moving) x -= (t * L.drift) % (w + 40);
    x = ((x % (w + 40)) + w + 40) % (w + 40) - 20;
    y = ((y % (h + 40)) + h + 40) % (h + 40) - 20;
    const tw = moving ? 0.72 + 0.28 * Math.sin(t * s.tw + s.ph) : 1;
    const alpha = s.a * tw;
    ctx.fillStyle = s.tint === "accent" ? `rgba(${ar},${ag},${ab},${alpha})` : s.tint === "warm" ? `rgba(255,236,214,${alpha})` : `rgba(235,240,255,${alpha})`;
    if (s.r > 1.5) {
      // bright stars get a soft halo
      ctx.globalAlpha = 0.18 * tw;
      ctx.beginPath();
      ctx.arc(x, y, s.r * 3.2, 0, Math.PI * 2);
      ctx.fill();
      ctx.globalAlpha = 1;
    }
    ctx.beginPath();
    ctx.arc(x, y, s.r, 0, Math.PI * 2);
    ctx.fill();
  }

  if (!moving) return;
  for (let i = shooters.length - 1; i >= 0; i--) {
    const sh = shooters[i];
    const age = t - sh.born;
    if (age > sh.life) { shooters.splice(i, 1); continue; }
    const x = sh.x + sh.vx * age, y = sh.y + sh.vy * age;
    const sp = Math.hypot(sh.vx, sh.vy);
    const tx = x - (sh.vx / sp) * sh.len, ty = y - (sh.vy / sp) * sh.len;
    const fade = Math.min(1, age / 0.12) * Math.min(1, (sh.life - age) / 0.3);
    const g = ctx.createLinearGradient(x, y, tx, ty);
    g.addColorStop(0, `rgba(255,255,255,${0.95 * fade})`);
    g.addColorStop(0.25, `rgba(${ar},${ag},${ab},${0.45 * fade})`);
    g.addColorStop(1, "rgba(255,255,255,0)");
    ctx.strokeStyle = g;
    ctx.lineWidth = 1.4;
    ctx.lineCap = "round";
    ctx.beginPath();
    ctx.moveTo(x, y);
    ctx.lineTo(tx, ty);
    ctx.stroke();
  }
}

function frame(ms) {
  const t = ms / 1000;
  const dt = last ? Math.min(0.1, t - last) : 0;
  last = t;
  // Ease toward the mouse so parallax glides instead of snapping.
  const k = 1 - Math.pow(0.002, dt);
  eased.x += (mouse.x - eased.x) * k;
  eased.y += (mouse.y - eased.y) * k;
  if (t > nextShooter) spawnShooter(t);
  draw(t);
  raf = requestAnimationFrame(frame);
}

const running = () => raf !== 0;

function start() {
  if (running() || !moving || document.hidden) return;
  last = 0;
  nextShooter = performance.now() / 1000 + rand(1.5, 4);
  raf = requestAnimationFrame(frame);
}

function stopLoop() {
  if (raf) cancelAnimationFrame(raf);
  raf = 0;
}

/** Turns motion on or off (setting, reduced motion) and redraws. */
export function setStarMotion(on) {
  wanted = on;
  apply();
}

function apply() {
  moving = wanted && !reduce.matches;
  accent = accentRgb();
  if (!canvas) return;
  if (moving) start();
  else { stopLoop(); draw(0); }
}

export function refreshStarColors() {
  accent = accentRgb();
  if (canvas && !running()) draw(0);
}

export function initStarfield() {
  canvas = document.getElementById("stars");
  if (!canvas) return;
  ctx = canvas.getContext("2d");
  accent = accentRgb();
  resize();
  window.addEventListener("resize", resize);
  window.addEventListener("mousemove", (e) => {
    // -1..1 from the window center
    mouse.x = (e.clientX / w) * 2 - 1;
    mouse.y = (e.clientY / h) * 2 - 1;
  }, { passive: true });
  document.addEventListener("visibilitychange", () => (document.hidden ? stopLoop() : start()));
  reduce.addEventListener("change", apply);
  moving = wanted && !reduce.matches;
  if (moving) start();
  else draw(0);
}
