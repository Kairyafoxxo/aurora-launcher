// Applies the Appearance settings to the page.

import { call } from "./lib.js";
import { S, setArt, activeInstance } from "./store.js";
import { setStarMotion, refreshStarColors } from "./starfield.js";

function luminance(hex) {
  const m = /^#?([0-9a-f]{6})$/i.exec(hex.trim());
  if (!m) return 0.5;
  const n = parseInt(m[1], 16);
  const ch = [(n >> 16) & 255, (n >> 8) & 255, n & 255].map((v) => {
    v /= 255;
    return v <= 0.03928 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * ch[0] + 0.7152 * ch[1] + 0.0722 * ch[2];
}

const darkQuery = window.matchMedia("(prefers-color-scheme: dark)");
let bgName = null;

export async function applyTheme(theme) {
  const root = document.documentElement;
  // "aurora" was the old default; it's Space now.
  root.dataset.preset = ["space", "midnight", "deepslate"].includes(theme.preset) ? theme.preset : "space";
  const mode = theme.mode === "system" ? (darkQuery.matches ? "dark" : "light") : theme.mode === "light" ? "light" : "dark";
  root.dataset.mode = mode;
  root.dataset.bevels = String(!!theme.bevels);
  root.dataset.compact = String(!!theme.compact);
  root.dataset.artPages = String(theme.art_on_pages !== false);
  root.dataset.font = theme.font === "system" ? "system" : "display";
  if (theme.font && !["display", "system"].includes(theme.font)) {
    root.style.setProperty("--font", `"${theme.font.replace(/"/g, "")}", "Manrope", system-ui, sans-serif`);
  } else {
    root.style.removeProperty("--font");
  }

  const accent = /^#[0-9a-f]{6}$/i.test(theme.accent) ? theme.accent : "#7c8bff";
  root.style.setProperty("--accent", accent);
  root.style.setProperty("--on-accent", luminance(accent) > 0.28 ? "#0b0d16" : "#ffffff");
  root.style.setProperty("--radius", `${theme.radius ?? 12}px`);
  root.style.setProperty("--bg-dim", String(Math.min(90, theme.background_dim ?? 20) / 100));
  root.style.setProperty("--bg-blur", `${theme.background_blur ?? 0}px`);

  if (theme.background) {
    if (bgName !== theme.background) {
      bgName = theme.background;
      S.bgUrl = await call("background_data_url");
    }
  } else {
    bgName = null;
    S.bgUrl = null;
  }
  setArt(activeInstance());

  document.getElementById("custom-css").textContent = theme.custom_css || "";
  setStarMotion(theme.moving_stars !== false);
  refreshStarColors();
}

darkQuery.addEventListener("change", () => S.settings && S.settings.theme.mode === "system" && applyTheme(S.settings.theme));

export const PRESETS = [
  ["space", "Space", ["#04050a", "#121625", "#e7eaf6"]],
  ["midnight", "Midnight", ["#000000", "#121216", "#ececf1"]],
  ["deepslate", "Deepslate", ["#1b1f24", "#2d343c", "#e9ecef"]],
];

export const ACCENTS = [
  ["Starlight", "#7c8bff"],
  ["Blue", "#3b5bff"],
  ["Aurora green", "#2fd39a"],
  ["Violet", "#8b5cf6"],
  ["Pink", "#ec4899"],
  ["Red", "#ef4444"],
  ["Orange", "#f97316"],
  ["Gold", "#eab308"],
  ["Teal", "#14b8a6"],
];
