// App-wide state, a tiny router, and the art backdrop.

import { call, h, svg, toastError } from "./lib.js";
import { pixelSvg } from "./icons.js";
import { artFor } from "./art.js";

export const S = {
  settings: null,
  accounts: [],
  instances: [],
  sys: null,
  route: { name: "home" },
  launching: new Set(),
  bgUrl: null, // custom background from Settings, as a data URL
  clientInfo: null, // Aurora Client categories and which mod builds are bundled
};

const views = {};
let current = null;

export function register(name, fn) {
  views[name] = fn;
}

export function go(name, params = {}) {
  S.route = { name, ...params };
  render();
}

/** Re-renders the current page. Views return { onEvent?, destroy? } to react to live events. */
export function render() {
  const main = document.getElementById("main");
  current?.destroy?.();
  main.replaceChildren();
  main.scrollTop = 0;
  document.body.classList.remove("scrolled");
  document.body.dataset.route = S.route.name;
  const top = S.route.name === "instance" ? "instances" : S.route.name;
  document.querySelectorAll(".navbar [data-route]").forEach((b) => {
    if (b.dataset.route === top) b.setAttribute("aria-current", "page");
    else b.removeAttribute("aria-current");
  });
  current = views[S.route.name]?.(main, S.route) || null;
  if (!current?.setsArt) setArt(activeInstance());
}

export function dispatch(event, payload) {
  current?.onEvent?.(event, payload);
}

// ---------- active instance (the one Home shows) ----------

export function activeInstance() {
  let id = null;
  try { id = localStorage.getItem("active-instance"); } catch {}
  return S.instances.find((i) => i.id === id) || S.instances.find((i) => i.last_played) || S.instances[0] || null;
}

export function setActiveInstance(id) {
  try { localStorage.setItem("active-instance", id); } catch {}
}

/** Shows art behind the app: the custom background if set, else this instance's art. */
export function setArt(inst) {
  const url = S.bgUrl || artFor(inst);
  document.documentElement.style.setProperty("--art", `url("${url}")`);
}

// ---------- data ----------

export async function refreshInstances() {
  S.instances = await call("list_instances");
  return S.instances;
}

export async function refreshAccounts() {
  S.accounts = await call("list_accounts");
  renderAvatar();
  dispatch("accounts", {});
  return S.accounts;
}

export const activeAccount = () => S.accounts.find((a) => a.active);

export function headEl(acc, size = 40) {
  if (acc?.kind === "microsoft") {
    return h("img", { src: `https://mc-heads.net/avatar/${acc.uuid}/${size}`, alt: "", onerror: (e) => e.target.replaceWith(acc.username[0].toUpperCase()) });
  }
  return acc ? acc.username[0].toUpperCase() : svg(`<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/></svg>`);
}

export function renderAvatar() {
  const slot = document.getElementById("avatar");
  if (!slot) return;
  const acc = activeAccount();
  slot.replaceChildren(headEl(acc, 28));
  slot.parentElement.title = acc ? `Playing as ${acc.username}` : "Add an account";
}

/** Instance icon tile: custom image or a built-in pixel icon. */
export function tileEl(inst, extra = "") {
  const t = h("div.tile.block" + extra);
  if (inst.icon_url) t.append(h("img", { src: inst.icon_url, alt: "" }));
  else t.append(svg(pixelSvg(inst.icon?.name)));
  return t;
}

export async function play(id, server = null) {
  if (S.launching.has(id)) return;
  S.launching.add(id);
  setActiveInstance(id);
  dispatch("launching", { id });
  try {
    await call("launch_instance", { id, server });
  } catch (e) {
    toastError(e);
  } finally {
    S.launching.delete(id);
    await refreshInstances();
    dispatch("instances", {});
  }
}

export const stop = (id) => call("kill_instance", { id });

export const groups = () => [...new Set(S.instances.map((i) => i.group).filter(Boolean))].sort((a, b) => a.localeCompare(b));

export function loaderText(inst) {
  const name = { fabric: "Fabric", legacyfabric: "Legacy Fabric", quilt: "Quilt", forge: "Forge", neoforge: "NeoForge" }[inst.loader.type] || "Vanilla";
  return `${name} ${inst.mc_version}`;
}

export const isModded = (inst) => inst.loader.type !== "vanilla";
