// Skins: a library of skins you upload yourself, applied to your Microsoft account through
// Minecraft's official profile API, plus switching between capes your account owns.
// Aurora has no skins or capes of its own.

import { call, h, svg, modal, toast, toastError, confirmDialog, popMenu } from "./lib.js";
import { I } from "./icons.js";
import { S, register } from "./store.js";

// ---------- skin images ----------

const loadImage = (src) => new Promise((ok, fail) => {
  const img = new Image();
  img.onload = () => ok(img);
  img.onerror = () => fail(new Error("That image couldn't be read."));
  img.src = src;
});

/** Copies a 64x32 legacy skin into the 64x64 layout (left limbs mirror the right ones), like the game does. */
async function normalize(src) {
  const img = await loadImage(src);
  if (img.naturalHeight !== 32) return src;
  const c = document.createElement("canvas");
  c.width = c.height = 64;
  const g = c.getContext("2d");
  g.drawImage(img, 0, 0);
  const mirror = (sx, sy, w, hh, dx, dy) => {
    g.save(); g.translate(dx + w, dy); g.scale(-1, 1); g.drawImage(img, sx, sy, w, hh, 0, 0, w, hh); g.restore();
  };
  // Leg (0,16) -> (16,48), arm (40,16) -> (32,48): faces swap sides when mirrored.
  for (const [u, v, du, dv] of [[0, 16, 16, 48], [40, 16, 32, 48]]) {
    mirror(u + 4, v, 4, 4, du + 4, dv); mirror(u + 8, v, 4, 4, du + 8, dv);
    mirror(u, v + 4, 4, 12, du + 8, dv + 4); mirror(u + 4, v + 4, 4, 12, du + 4, dv + 4);
    mirror(u + 8, v + 4, 4, 12, du, dv + 4); mirror(u + 12, v + 4, 4, 12, du + 12, dv + 4);
  }
  return c.toDataURL("image/png");
}

/** Slim skins leave the outer column of the right arm empty. */
async function guessSlim(src) {
  try {
    const img = await loadImage(src);
    if (img.naturalHeight !== 64) return false;
    const c = document.createElement("canvas");
    c.width = c.height = 64;
    const g = c.getContext("2d");
    g.drawImage(img, 0, 0);
    const px = g.getImageData(54, 20, 2, 12).data;
    for (let i = 3; i < px.length; i += 4) if (px[i] !== 0) return false;
    return true;
  } catch { return false; }
}

// ---------- the 3D model (CSS boxes textured from the skin) ----------

/** One textured box. (u, v) is the box's corner in the texture; w, hh, d its size in pixels. */
function box(tex, texH, s, [u, v], [w, hh, d], [x, y, z], inflate = 0, extra = "") {
  const el = h("div.sk-box");
  el.style.transform = `translate3d(${x * s}px, ${y * s}px, ${z * s}px) scale3d(${(w + inflate * 2) / w}, ${(hh + inflate * 2) / hh}, ${(d + inflate * 2) / d}) ${extra}`;
  const face = (fu, fv, fw, fh, transform) => {
    const f = h("div.sk-face");
    Object.assign(f.style, {
      width: fw * s + "px", height: fh * s + "px",
      marginLeft: (-fw * s) / 2 + "px", marginTop: (-fh * s) / 2 + "px",
      backgroundImage: `url("${tex}")`,
      backgroundSize: `${64 * s}px ${texH * s}px`,
      backgroundPosition: `${-fu * s}px ${-fv * s}px`,
      transform,
    });
    el.append(f);
  };
  face(u + d, v + d, w, hh, `translateZ(${(d * s) / 2}px)`); // front
  face(u + 2 * d + w, v + d, w, hh, `rotateY(180deg) translateZ(${(d * s) / 2}px)`); // back
  face(u, v + d, d, hh, `rotateY(-90deg) translateZ(${(w * s) / 2}px)`); // right side (viewer's left)
  face(u + d + w, v + d, d, hh, `rotateY(90deg) translateZ(${(w * s) / 2}px)`); // left side
  face(u + d, v, w, d, `rotateX(90deg) translateZ(${(hh * s) / 2}px)`); // top
  face(u + d + w, v, w, d, `rotateX(-90deg) translateZ(${(hh * s) / 2}px) scaleY(-1)`); // bottom
  return el;
}

/**
 * A player model. Returns { el, setYaw }. `s` is the size of one skin pixel on screen.
 * Coordinates: y grows down from the top of the head; the model is centred on its middle.
 */
function model(tex, { slim = false, cape = null, s = 8, yaw = -28, pitch = -10 } = {}) {
  const root = h("div.sk-model");
  const rig = h("div.sk-rig");
  root.style.width = 16 * s + "px";
  root.style.height = 32 * s + "px";
  const aw = slim ? 3 : 4;
  const ax = 4 + aw / 2;
  const parts = [
    // [uv, overlay uv, size, centre, inflate]
    [[0, 0], [32, 0], [8, 8, 8], [0, -12, 0], 0.5],
    [[16, 16], [16, 32], [8, 12, 4], [0, -2, 0], 0.25],
    [[40, 16], [40, 32], [aw, 12, 4], [-ax, -2, 0], 0.25],
    [[32, 48], [48, 48], [aw, 12, 4], [ax, -2, 0], 0.25],
    [[0, 16], [0, 32], [4, 12, 4], [-2, 10, 0], 0.25],
    [[16, 48], [0, 48], [4, 12, 4], [2, 10, 0], 0.25],
  ];
  for (const [uv, ov, size, c, inf] of parts) {
    rig.append(box(tex, 64, s, uv, size, c));
    rig.append(box(tex, 64, s, ov, size, c, inf));
  }
  if (cape) {
    // Capes are 64x32 (or larger multiples); the cape box sits behind the shoulders, tilted out a little.
    const capeEl = h("div.sk-cape-pivot");
    capeEl.style.transform = `translate3d(0, ${-8 * s}px, ${-2.5 * s}px) rotateX(-10deg)`;
    const b = box(cape, 32, s, [0, 0], [10, 16, 1], [0, 8, 0], 0, "rotateY(180deg)");
    capeEl.append(b);
    rig.append(capeEl);
  }
  root.append(rig);
  let y = yaw;
  const setYaw = (v) => { y = v; rig.style.transform = `rotateX(${pitch}deg) rotateY(${y}deg)`; };
  setYaw(yaw);
  return { el: root, setYaw, yaw: () => y };
}

/** A model you can turn by dragging (or with the arrow keys). */
function turntable(tex, opts) {
  const m = model(tex, opts);
  const stage = h("div.sk-stage", { tabindex: "0", role: "img", "aria-label": "Skin preview. Drag or use the arrow keys to turn it." }, m.el);
  let drag = null;
  stage.addEventListener("pointerdown", (e) => { drag = { x: e.clientX, yaw: m.yaw() }; stage.setPointerCapture(e.pointerId); stage.classList.add("grabbing"); });
  stage.addEventListener("pointermove", (e) => drag && m.setYaw(drag.yaw + (e.clientX - drag.x) * 0.6));
  const end = () => { drag = null; stage.classList.remove("grabbing"); };
  stage.addEventListener("pointerup", end);
  stage.addEventListener("pointercancel", end);
  stage.addEventListener("keydown", (e) => {
    if (e.key === "ArrowLeft") { m.setYaw(m.yaw() - 15); e.preventDefault(); }
    if (e.key === "ArrowRight") { m.setYaw(m.yaw() + 15); e.preventDefault(); }
  });
  return stage;
}

// ---------- the page ----------

const fileToDataUrl = (file) => new Promise((ok, fail) => {
  const r = new FileReader();
  r.onload = () => ok(r.result);
  r.onerror = () => fail(new Error("That file couldn't be read."));
  r.readAsDataURL(file);
});

register("skins", (main) => {
  const account = () => S.accounts.find((a) => a.active);
  const st = { skins: [], profile: null, profileError: null, selected: null, busy: false };
  const page = h("div.page.skins-page");
  const left = h("section.sk-current");
  const right = h("section.sk-library");
  const fileInput = h("input", { type: "file", accept: "image/png", multiple: true, hidden: true, onchange: (e) => { addFiles([...e.target.files]); e.target.value = ""; } });
  main.append(page);
  page.append(
    h("div.page-head",
      h("div", h("h1", "Skins"), h("p.muted", "Upload your own skins, keep them here, and put one on your Minecraft account in a click."))),
    h("div.sk-layout", left, right),
    fileInput);

  // Drop skins anywhere on the page.
  page.addEventListener("dragover", (e) => { if ([...(e.dataTransfer?.items || [])].some((i) => i.kind === "file")) { e.preventDefault(); page.classList.add("dropping"); } });
  page.addEventListener("dragleave", (e) => { if (e.target === page || !page.contains(e.relatedTarget)) page.classList.remove("dropping"); });
  page.addEventListener("drop", (e) => { e.preventDefault(); page.classList.remove("dropping"); addFiles([...e.dataTransfer.files]); });

  async function addFiles(files) {
    let last = null;
    for (const f of files) {
      if (!/\.png$/i.test(f.name) && f.type !== "image/png") { toast(`${f.name} isn't a PNG, so it can't be a skin.`, "error"); continue; }
      try {
        const data = await fileToDataUrl(f);
        const slim = await guessSlim(data);
        last = await call("skins_add", { data, name: f.name.replace(/\.png$/i, "").replace(/[_-]+/g, " "), variant: slim ? "slim" : "classic" });
      } catch (e) { toastError(e); }
    }
    if (last) { st.selected = last.id; await loadSkins(); toast(files.length > 1 ? "Skins added" : "Skin added"); }
  }

  // Files dropped onto the window (the app hands over paths, not file contents).
  async function addPaths(paths) {
    let last = null;
    for (const path of paths) {
      if (!/\.png$/i.test(path)) { toast(`${path.split(/[\\/]/).pop()} isn't a PNG, so it can't be a skin.`, "error"); continue; }
      try {
        last = await call("skins_add_file", { path });
        if (await guessSlim(last.image)) await call("skins_update", { id: last.id, variant: "slim" });
      } catch (e) { toastError(e); }
    }
    if (last) { st.selected = last.id; await loadSkins(); toast(paths.length > 1 ? "Skins added" : "Skin added"); }
  }

  async function loadSkins() {
    try { st.skins = await call("skins_list"); } catch (e) { toastError(e); }
    for (const s of st.skins) s.tex = await normalize(s.image).catch(() => s.image);
    if (st.selected && !st.skins.some((s) => s.id === st.selected)) st.selected = null;
    draw();
  }

  async function loadProfile() {
    const acc = account();
    st.profile = null; st.profileError = null;
    if (!acc || acc.kind !== "microsoft") { draw(); return; }
    st.loadingProfile = true; draw();
    try {
      st.profile = await call("skins_profile", { account: acc.uuid });
      if (st.profile.skin) st.profile.tex = await normalize(st.profile.skin).catch(() => st.profile.skin);
    } catch (e) { st.profileError = e?.message || String(e); }
    st.loadingProfile = false;
    draw();
  }

  async function apply(skin) {
    const acc = account();
    st.busy = true; draw();
    try {
      st.profile = await call("skins_apply", { id: skin.id, account: acc.uuid });
      if (st.profile.skin) st.profile.tex = await normalize(st.profile.skin).catch(() => st.profile.skin);
      toast(`Skin applied to ${acc.username}`);
    } catch (e) { toastError(e); }
    st.busy = false; draw();
  }

  async function setCape(id) {
    st.busy = true; draw();
    try {
      st.profile = await call("skins_set_cape", { cape: id, account: account().uuid });
      if (st.profile.skin) st.profile.tex = await normalize(st.profile.skin).catch(() => st.profile.skin);
      toast(id ? "Cape changed" : "Cape hidden");
    } catch (e) { toastError(e); }
    st.busy = false; draw();
  }

  const activeCape = () => st.profile?.capes.find((c) => c.active);

  function drawLeft() {
    const acc = account();
    const sel = st.skins.find((s) => s.id === st.selected);
    const showing = sel || (st.profile?.tex ? { tex: st.profile.tex, variant: st.profile.variant } : null);
    const children = [];
    children.push(h("div.sk-who",
      h("span.small.muted", sel ? "Previewing" : "On your account"),
      h("strong", sel ? sel.name : (st.profile?.name || acc?.username || "No account"))));
    if (showing) {
      children.push(turntable(showing.tex, { slim: showing.variant === "slim", cape: activeCape()?.image || null, s: 8 }));
    } else {
      children.push(h("div.sk-stage.sk-placeholder", h("p.muted", st.loadingProfile ? "Loading your skin…" : "Pick a skin to preview it.")));
    }

    const canApply = acc?.kind === "microsoft";
    if (sel) {
      const applied = st.profile?.saved_id === sel.id;
      children.push(h("div.sk-controls",
        h("div.seg", { role: "group", "aria-label": "Arm style" },
          ["classic", "slim"].map((v) => h("button", {
            "aria-pressed": String(sel.variant === v),
            onclick: async () => { try { await call("skins_update", { id: sel.id, variant: v }); sel.variant = v; draw(); } catch (e) { toastError(e); } },
          }, v === "classic" ? "Wide arms" : "Slim arms"))),
        h("div.row",
          h("button.btn.ghost", { onclick: () => { st.selected = null; draw(); } }, "Back to current"),
          h("button.btn.primary", { disabled: !canApply || st.busy || applied, onclick: () => apply(sel) },
            applied ? svg(I.check) : null, applied ? "On your account" : st.busy ? "Applying…" : "Apply skin"))));
    }
    if (!acc || acc.kind !== "microsoft") {
      children.push(h("p.sk-note", acc ? "Offline profiles can't wear uploaded skins. Switch to your Microsoft account to apply one." : "Sign in with your Microsoft account to apply skins."));
    } else if (st.profileError) {
      children.push(h("p.sk-note", st.profileError, " ", h("button.linkish", { onclick: loadProfile }, "Try again")));
    }

    if (st.profile && st.profile.capes.length) {
      const cur = activeCape();
      children.push(h("div.sk-capes",
        h("h3", "Cape"),
        h("div.sk-cape-row",
          h("button.sk-cape" + (!cur ? ".on" : ""), { "aria-pressed": String(!cur), disabled: st.busy, onclick: () => cur && setCape(null), title: "No cape" }, h("span.sk-cape-none"), h("span.small", "None")),
          st.profile.capes.map((c) => h("button.sk-cape" + (c.active ? ".on" : ""), {
            "aria-pressed": String(c.active), disabled: st.busy, title: c.name, onclick: () => !c.active && setCape(c.id),
          }, capeThumb(c.image), h("span.small", c.name))))));
    } else if (st.profile) {
      children.push(h("p.small.muted.sk-capes-empty", "Capes your account owns, like Migrator or event capes, show up here."));
    }
    left.replaceChildren(...children);
  }

  function capeThumb(src) {
    const el = h("span.sk-cape-img");
    if (src) Object.assign(el.style, { backgroundImage: `url("${src}")` });
    return el;
  }

  function skinCard(s) {
    const applied = st.profile?.saved_id === s.id;
    const card = h("div.sk-card" + (st.selected === s.id ? ".selected" : ""),
      h("button.sk-card-hit", { "aria-label": `Preview ${s.name}`, "aria-pressed": String(st.selected === s.id), onclick: () => { st.selected = s.id; draw(); } }),
      h("div.sk-card-model", model(s.tex, { slim: s.variant === "slim", s: 4, yaw: -24 }).el),
      h("div.sk-card-foot",
        h("div.sk-card-name", h("strong", s.name), h("span.small.muted", applied ? "On your account" : s.variant === "slim" ? "Slim arms" : "Wide arms")),
        h("button.btn.ghost.icon.small", { "aria-label": `More for ${s.name}`, onclick: (e) => popMenu(e.currentTarget, [
          { label: "Rename", icon: I.file, action: () => rename(s) },
          { label: "Delete", icon: I.trash, danger: true, action: () => remove(s) },
        ]) }, svg(I.more))));
    if (applied) card.append(h("span.sk-badge", svg(I.check)));
    return card;
  }

  function rename(s) {
    const input = h("input.input", { value: s.name, maxlength: "40", "aria-label": "Skin name" });
    const save = async () => {
      try { await call("skins_update", { id: s.id, name: input.value }); m.close(); loadSkins(); } catch (e) { toastError(e); }
    };
    input.addEventListener("keydown", (e) => e.key === "Enter" && save());
    const m = modal({ title: "Rename skin", body: input, actions: [
      h("button.btn.ghost", { onclick: () => m.close() }, "Cancel"),
      h("button.btn.primary", { onclick: save }, "Save"),
    ] });
  }

  async function remove(s) {
    if (!(await confirmDialog("Delete skin?", `${s.name} will be removed from your library. Your account keeps whatever skin it has on now.`))) return;
    try { await call("skins_remove", { id: s.id }); loadSkins(); } catch (e) { toastError(e); }
  }

  async function saveCurrent() {
    try {
      const v = await call("skins_add", { data: st.profile.skin, name: `${st.profile.name}'s skin`, variant: st.profile.variant });
      st.selected = v.id;
      loadSkins();
    } catch (e) { toastError(e); }
  }

  function drawRight() {
    const head = h("div.sk-lib-head", h("h2", "Your skins"), h("span.small.muted", st.skins.length ? `${st.skins.length} saved` : ""));
    const add = h("button.sk-card.sk-add", { onclick: () => fileInput.click() },
      svg(I.upload), h("strong", "Add a skin"), h("span.small.muted", "Drop a PNG here or pick one. 64×64 or 64×32."));
    const cards = [add];
    if (st.profile?.skin && !st.profile.saved_id) {
      cards.push(h("button.sk-card.sk-add.sk-save-current", { onclick: saveCurrent },
        h("div.sk-card-model", model(st.profile.tex, { slim: st.profile.variant === "slim", s: 4, yaw: -24 }).el),
        h("strong", "Save current skin"), h("span.small.muted", "Keep the skin on your account in your library.")));
    }
    cards.push(...st.skins.slice().reverse().map(skinCard));
    right.replaceChildren(head, h("div.sk-grid", cards));
  }

  function draw() { drawLeft(); drawRight(); }

  draw();
  loadSkins();
  loadProfile();
  return {
    onEvent(name, p) {
      if (name === "accounts") loadProfile();
      if (name === "skin-files") addPaths(p.paths);
    },
  };
});
