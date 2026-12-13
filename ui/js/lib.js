// Small helpers shared by every view. No framework: plain DOM.

const T = window.__TAURI__;

// Let views pass null/false to replaceChildren for "nothing here" (the DOM would print "null").
const nativeReplace = Element.prototype.replaceChildren;
Element.prototype.replaceChildren = function (...nodes) {
  return nativeReplace.apply(this, nodes.flat(Infinity).filter((n) => n != null && n !== false && n !== ""));
};

/** Calls a Rust command. Errors come back as plain strings. */
export async function call(cmd, args = {}) {
  try {
    return await T.core.invoke(cmd, args);
  } catch (e) {
    throw new Error(typeof e === "string" ? e : e?.message || String(e));
  }
}

export const listen = (event, fn) => T.event.listen(event, (e) => fn(e.payload));
export const dialog = T.dialog;
export const win = () => T.window.getCurrentWindow();

/**
 * Builds an element. Text children are always inserted as text, never HTML,
 * so names and descriptions from Modrinth or modpacks can't inject markup.
 *   h("button.btn.primary", { onclick }, "Play")
 */
export function h(spec, attrs, ...children) {
  if (attrs == null || typeof attrs !== "object" || attrs instanceof Node || Array.isArray(attrs)) {
    if (attrs != null) children.unshift(attrs);
    attrs = {};
  }
  const [tag, ...classes] = spec.split(".");
  const el = document.createElement(tag || "div");
  if (classes.length) el.className = classes.join(" ");
  for (const [k, v] of Object.entries(attrs)) {
    if (v == null || v === false) continue;
    if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
    else if (k === "class") el.className += (el.className ? " " : "") + v;
    else if (k === "style" && typeof v === "object") Object.assign(el.style, v);
    else if (k === "value") el.value = v;
    else if (k === "checked") el.checked = !!v;
    else el.setAttribute(k, v === true ? "" : v);
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c == null || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

/** Trusted SVG markup from icons.js only. */
export function svg(markup) {
  const t = document.createElement("template");
  t.innerHTML = markup.trim();
  return t.content.firstChild;
}

export function clear(el, ...children) {
  el.replaceChildren();
  append(el, children);
  return el;
}

export function fmtNum(n) {
  if (n >= 1e6) return (n / 1e6).toFixed(n >= 1e7 ? 0 : 1) + "M";
  if (n >= 1e3) return (n / 1e3).toFixed(n >= 1e4 ? 0 : 1) + "k";
  return String(n);
}

export function fmtBytes(b) {
  if (b >= 1 << 20) return (b / (1 << 20)).toFixed(1) + " MB";
  if (b >= 1 << 10) return Math.round(b / (1 << 10)) + " KB";
  return b + " B";
}

export function fmtDuration(secs) {
  if (!secs) return "Not played yet";
  const h = Math.floor(secs / 3600), m = Math.floor((secs % 3600) / 60);
  return h ? `${h} h ${m} min played` : `${Math.max(m, 1)} min played`;
}

export function timeAgo(unix) {
  if (!unix) return "Never";
  const s = Date.now() / 1000 - unix;
  if (s < 60) return "Just now";
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  if (s < 86400 * 30) return `${Math.floor(s / 86400)} days ago`;
  return new Date(unix * 1000).toLocaleDateString();
}


// ---------- toasts + progress ----------

const toastLayer = () => document.getElementById("toasts");

export function toast(message, kind = "info", timeout = 4500) {
  const el = h("div.toast" + (kind === "error" ? ".error" : ""),
    h("div.top", h("span", message), h("button.x", { "aria-label": "Dismiss", onclick: () => el.remove() }, "✕")));
  toastLayer().append(el);
  if (kind !== "error" && timeout) setTimeout(() => el.remove(), timeout);
  return el;
}

export const toastError = (e) => toast(e?.message || String(e), "error");

const tasks = new Map();

/** Renders `progress` events from Rust as one bar per task. */
export function onProgress(p) {
  let t = tasks.get(p.task);
  if (!t) {
    const label = h("span");
    const bar = h("div.bar", h("i"));
    const el = h("div.toast", h("div.top", label), bar);
    toastLayer().append(el);
    t = { el, label, bar };
    tasks.set(p.task, t);
  }
  const speed = p.speed && !p.finished ? `  ${fmtBytes(p.speed)}/s` : "";
  t.label.textContent = (p.total > 1 && !p.finished ? `${p.label} (${p.done}/${p.total})` : p.label) + speed;
  const pct = p.total ? Math.min(100, (p.done / p.total) * 100) : 0;
  t.bar.classList.toggle("indeterminate", p.total <= 1 && !p.finished);
  t.bar.firstChild.style.width = pct + "%";
  if (p.finished) {
    tasks.delete(p.task);
    const failed = /failed/i.test(p.label);
    if (failed) {
      t.el.classList.add("error");
      t.bar.remove();
      t.el.querySelector(".top").append(h("button.x", { "aria-label": "Dismiss", onclick: () => t.el.remove() }, "✕"));
    } else {
      setTimeout(() => t.el.remove(), 1800);
    }
  }
}

// ---------- modal + menu ----------

export function modal({ title, body, actions = [], wide = false, onClose }) {
  const layer = h("div.modal-layer");
  const close = () => { layer.remove(); document.removeEventListener("keydown", esc); onClose?.(); };
  const esc = (e) => e.key === "Escape" && close();
  document.addEventListener("keydown", esc);
  layer.addEventListener("mousedown", (e) => e.target === layer && close());
  const box = h("div.modal" + (wide ? ".wide" : ""), { role: "dialog", "aria-modal": "true", "aria-label": title },
    h("div.modal-head", h("h2", title), h("button.btn.ghost.icon.small", { "aria-label": "Close", onclick: close }, "✕")),
    body,
    actions.length ? h("div.modal-foot", actions) : null);
  layer.append(box);
  document.body.append(layer);
  setTimeout(() => box.querySelector("input, select, textarea, .btn.primary")?.focus(), 30);
  return { close, box };
}

export function confirmDialog(title, message, yes = "Delete", danger = true) {
  return new Promise((resolve) => {
    let done = false;
    const m = modal({
      title,
      body: h("p.muted", message),
      onClose: () => !done && resolve(false),
      actions: [
        h("button.btn.ghost", { onclick: () => m.close() }, "Cancel"),
        h("button.btn" + (danger ? ".danger.solid" : ".primary"), { onclick: () => { done = true; m.close(); resolve(true); } }, yes),
      ],
    });
  });
}

export function popMenu(anchor, items) {
  document.querySelector(".menu")?.remove();
  const r = anchor.getBoundingClientRect();
  const menu = h("div.menu", { role: "menu" },
    items.map((it) => h("button" + (it.danger ? ".danger" : ""), { role: "menuitem", onclick: () => { menu.remove(); it.action(); } },
      it.icon ? svg(it.icon) : null, it.label)));
  document.body.append(menu);
  const mw = menu.offsetWidth, mh = menu.offsetHeight;
  menu.style.left = Math.min(r.left, innerWidth - mw - 8) + "px";
  menu.style.top = (r.bottom + mh + 8 > innerHeight ? r.top - mh - 4 : r.bottom + 4) + "px";
  setTimeout(() => document.addEventListener("mousedown", function off(e) {
    if (!menu.contains(e.target)) { menu.remove(); document.removeEventListener("mousedown", off); }
  }), 0);
}

export function switchEl(checked, onchange, label) {
  return h("span.switch", h("input", { type: "checkbox", role: "switch", "aria-label": label, checked, onchange: (e) => onchange(e.target.checked) }));
}
