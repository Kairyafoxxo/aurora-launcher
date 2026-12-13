// Browse Modrinth: mods, modpacks, resource packs and shaders.

import { call, h, svg, modal, toast, toastError, fmtNum, timeAgo } from "./lib.js";
import { I } from "./icons.js";
import { S, go, register, refreshInstances, dispatch } from "./store.js";
import { contentRow } from "./instance.js";
import { LOADER_NAMES } from "./dialogs.js";

const TYPES = [
  ["mod", "Mods"],
  ["modpack", "Modpacks"],
  ["resourcepack", "Resource packs"],
  ["shader", "Shaders"],
];
const SORTS = [["relevance", "Best match"], ["downloads", "Most downloaded"], ["follows", "Most followed"], ["newest", "Newest"], ["updated", "Recently updated"]];

// Modrinth's own categories for each kind of project (from /v2/tag/category).
const CATEGORIES = {
  mod: ["adventure", "cursed", "decoration", "economy", "equipment", "food", "game-mechanics", "library", "magic", "management", "minigame", "mobs", "optimization", "social", "storage", "technology", "transportation", "utility", "worldgen"],
  modpack: ["adventure", "challenging", "combat", "kitchen-sink", "lightweight", "magic", "multiplayer", "optimization", "quests", "technology"],
  resourcepack: ["blocks", "combat", "cursed", "decoration", "entities", "environment", "equipment", "fonts", "gui", "items", "modded", "models", "realistic", "simplistic", "themed", "tweaks", "utility", "vanilla-like", "audio", "locale", "core-shaders"],
  shader: ["vanilla-like", "semi-realistic", "realistic", "fantasy", "cartoon", "cursed", "atmosphere", "bloom", "colored-lighting", "foliage", "path-tracing", "pbr", "reflections", "shadows", "potato", "low", "medium", "high", "screenshot"],
};
const CAT_LABEL = { "game-mechanics": "Game mechanics", "kitchen-sink": "Kitchen sink", "vanilla-like": "Vanilla-like", "semi-realistic": "Semi-realistic",
  "colored-lighting": "Colored lighting", "path-tracing": "Path tracing", pbr: "PBR", gui: "GUI", "core-shaders": "Core shaders", worldgen: "World generation",
  potato: "Potato PC", low: "Low impact", medium: "Medium impact", high: "High impact", screenshot: "Screenshot only" };
const catLabel = (c) => CAT_LABEL[c] || c[0].toUpperCase() + c.slice(1);
const ALL_CATS = new Set(Object.values(CATEGORIES).flat());
const BUILDER_VIEWS = [["builders", "All"], ["builders-tools", "Tools"], ["builders-schematics", "Schematics"], ["builders-blocks", "Blocks"],
  ["builders-macaw", "Macaw's"], ["builders-furniture", "Furniture"]];

const MODRINTH_LOADERS = { fabric: "fabric", legacyfabric: "legacy-fabric", quilt: "quilt,fabric", forge: "forge", neoforge: "neoforge" };

let memory = { type: "mod", query: "", sort: "relevance", target: null, source: "modrinth", categories: [], preset: null, hideInstalled: false };

register("browse", (main, route) => {
  if (route.type && route.type !== memory.type) { memory.type = route.type; memory.categories = []; memory.preset = null; }
  if (route.target) memory.target = route.target;
  const page = h("div.page");
  main.append(page);

  let offset = 0;
  let total = 0;
  let installed = new Set();
  let installedCount = 0;
  let redraws = [];
  const refreshInstalled = async () => { await loadInstalled(); drawNote(targetInst()); redraws.forEach((f) => f()); };
  let busy = new Set();
  let timer = null;
  let seq = 0;

  const typeSeg = h("div.seg", { role: "group", "aria-label": "Content type" });
  const sourceSeg = h("div.seg", { role: "group", "aria-label": "Source" });
  const subtitle = h("p.muted");
  const search = h("input.input", { type: "search", placeholder: "Search", value: memory.query, "aria-label": "Search",
    oninput: (e) => { memory.query = e.target.value; clearTimeout(timer); timer = setTimeout(() => load(true), 300); } });
  const sort = h("select.input", { "aria-label": "Sort", onchange: (e) => { memory.sort = e.target.value; load(true); } },
    SORTS.map(([v, l]) => h("option", { value: v, selected: v === memory.sort }, l)));
  const target = h("select.input", { "aria-label": "Install into", onchange: (e) => { memory.target = e.target.value || null; installed = new Set(); installedCount = 0; load(true); refreshInstalled(); } });
  const cats = h("div.cat-bar", { role: "group", "aria-label": "Categories" });
  const note = h("div.browse-note");
  const results = h("div.results");
  const more = h("div", { style: { marginTop: "16px" } });

  page.append(
    h("div.page-head", h("div", h("h1", "Browse"), subtitle), h("div.row", sourceSeg, typeSeg)),
    h("div.filters", h("div.search", svg(I.browse), search), sort, target),
    cats, note, results, more);

  function drawCats() {
    if (memory.source !== "modrinth") { cats.hidden = true; return; }
    cats.hidden = false;
    const toggle = (c) => {
      memory.categories = memory.categories.includes(c) ? memory.categories.filter((x) => x !== c) : [...memory.categories, c];
      drawCats(); load(true);
    };
    const builders = memory.type === "mod"
      ? h("button.cat.builders", { "aria-pressed": String(!!memory.preset), title: "Hand-picked building mods: Axiom, WorldEdit, Litematica, Macaw's, Handcrafted and more",
          onclick: () => { memory.preset = memory.preset ? null : "builders"; drawCats(); load(true); } }, svg(I.bricks), "For builders")
      : null;
    const chips = CATEGORIES[memory.type].map((c) =>
      h("button.cat", { "aria-pressed": String(memory.categories.includes(c)), onclick: () => toggle(c) }, catLabel(c)));
    const clear = memory.categories.length || memory.preset
      ? h("button.cat.clear", { onclick: () => { memory.categories = []; memory.preset = null; drawCats(); load(true); } }, svg(I.close), "Clear")
      : null;
    cats.replaceChildren(
      h("div.cat-row", builders, ...chips, clear),
      memory.preset ? h("div.builder-panel",
        svg(I.hammer),
        h("div.grow", h("strong", "Builder mods"),
          h("span.small.muted", "Hand-picked: build tools, schematics, building blocks, Macaw's mods and furniture.")),
        h("div.seg.small", { role: "group", "aria-label": "Builder mods" }, BUILDER_VIEWS.map(([v, l]) =>
          h("button", { "aria-pressed": String(memory.preset === v), onclick: () => { memory.preset = v; drawCats(); load(true); } }, l)))) : null);
  }

  function drawNote(t) {
    const forInstance = memory.type !== "modpack" && t;
    const text = memory.type === "modpack"
      ? "Fabric, Quilt, Forge and NeoForge modpacks. Installing one creates a new instance."
        + (memory.source === "curseforge" ? " Some CurseForge packs have files you'll need to download yourself." : "")
      : forInstance ? `Showing results for Minecraft ${t.mc_version}${memory.type === "mod" ? ` with ${LOADER_NAMES[t.loader.type] || "Fabric"}` : ""}.`
      : memory.type === "mod" ? "Create a modded instance to install mods." : "Create an instance to install these.";
    const kind = { mod: "mods", resourcepack: "resourcepacks", shader: "shaderpacks" }[memory.type];
    const noun = { mod: ["mod", "mods"], resourcepack: ["resource pack", "resource packs"], shader: ["shader pack", "shader packs"] }[memory.type];
    note.replaceChildren(h("span.small.muted.grow", text),
      forInstance && installedCount ? h("div.row", { style: { gap: "8px" } },
        h("button.btn.small.ghost", { onclick: () => installedDialog(t, kind, noun) }, svg(I.check),
          `${installedCount} ${installedCount === 1 ? noun[0] : noun[1]} already in ${t.name}`),
        h("label.check-label.small", h("input", { type: "checkbox", checked: memory.hideInstalled,
          onchange: (e) => { memory.hideInstalled = e.target.checked; load(true); } }), "Hide installed")) : null);
  }

  async function installedDialog(t, kind, noun) {
    const list = h("div.mod-list", h("div.row", h("div.spin"), h("span.muted", "Reading your " + noun[1] + "…")));
    modal({ title: `In ${t.name}`, wide: true, body: h("div.form",
      h("p.muted", `Everything in this instance's ${noun[1]} folder, including ones from modpacks or added by hand.`), list),
      actions: [h("button.btn", { onclick: (e) => { e.target.closest(".modal-layer").remove(); go("instance", { id: t.id, tab: kind }); } }, `Manage ${noun[1]}`)] });
    try {
      const [files, meta] = await Promise.all([call("list_content", { id: t.id, kind }), call("content_meta", { id: t.id, kind, remote: true })]);
      const rows = files.map((f) => ({ f, m: meta?.[f.file_name] || {} }))
        .sort((a, b) => (a.m.title || a.f.display_name).localeCompare(b.m.title || b.f.display_name, undefined, { sensitivity: "base" }));
      list.replaceChildren(...(rows.length ? rows.map(({ f, m }) => contentRow(f, m)) : [h("p.muted", "Nothing yet.")]));
    } catch (e) {
      list.replaceChildren(h("p.muted", e.message));
    }
  }

  function eligibleTargets() {
    return S.instances.filter((i) => memory.type !== "mod" || i.loader.type !== "vanilla");
  }

  function drawControls() {
    const sourceName = memory.source === "curseforge" ? "CurseForge" : "Modrinth";
    subtitle.textContent = `Mods, modpacks, resource packs and shaders from ${sourceName}`;
    search.placeholder = `Search ${sourceName}`;
    sourceSeg.replaceChildren(...[["modrinth", "Modrinth"], ["curseforge", "CurseForge"]].map(([v, l]) => h("button", { "aria-pressed": String(v === memory.source), onclick: async () => {
      if (v === "curseforge" && !(await call("curseforge_available").catch(() => false))) {
        modal({ title: "CurseForge needs an API key", body: h("div.form",
          h("p", "CurseForge only lets apps use its catalog with an API key. Get a free one at console.curseforge.com (sign in, then API keys), and paste it into Settings → Launcher → CurseForge."),
          h("p.muted.small", "Modrinth works without a key.")),
          actions: [h("button.btn.primary", { onclick: (e) => { e.target.closest(".modal-layer").remove(); go("settings"); } }, "Open settings")] });
        return;
      }
      memory.source = v; drawControls(); drawCats(); load(true);
    } }, l)));
    typeSeg.replaceChildren(...TYPES.map(([v, l]) => h("button", { "aria-pressed": String(v === memory.type), onclick: async () => {
      if (v !== memory.type) { memory.categories = []; memory.preset = null; }
      memory.type = v; drawControls(); drawCats(); installed = new Set(); installedCount = 0; load(true); refreshInstalled();
    } }, l)));
    const opts = eligibleTargets();
    if (memory.type === "modpack") {
      target.hidden = true;
    } else {
      target.hidden = false;
      if (memory.target && !opts.some((i) => i.id === memory.target)) memory.target = null;
      if (!memory.target && opts[0]) memory.target = opts[0].id;
      target.replaceChildren(
        ...(opts.length ? opts.map((i) => h("option", { value: i.id, selected: i.id === memory.target }, `Into ${i.name}`)) : [h("option", { value: "" }, "No matching instance")]));
    }
  }

  const targetInst = () => S.instances.find((i) => i.id === memory.target);

  async function loadInstalled() {
    installed = new Set(memory.target && memory.type !== "modpack"
      ? await call("installed_projects", { instance: memory.target, projectType: memory.type }).catch(() => []) : []);
    installedCount = 0;
    if (memory.target && memory.type !== "modpack") {
      const kind = { mod: "mods", resourcepack: "resourcepacks", shader: "shaderpacks" }[memory.type];
      installedCount = (await call("list_content", { id: memory.target, kind }).catch(() => [])).length;
    }
  }

  async function load(reset) {
    const my = ++seq;
    if (reset) { offset = 0; results.replaceChildren(h("div.row", h("div.spin"), h("span.muted", "Searching…"))); }
    const t = targetInst();
    const forInstance = memory.type !== "modpack" && t;
    drawNote(t);
    try {
      const r = await call("modrinth_search", { source: memory.source, query: {
        query: memory.query, project_type: memory.type, game_version: forInstance ? t.mc_version : null,
        loader: forInstance ? MODRINTH_LOADERS[t.loader.type] || null : null, sort: memory.sort, offset, limit: 20,
        categories: memory.source === "modrinth" ? memory.categories : [], preset: memory.source === "modrinth" && memory.type === "mod" ? memory.preset : null } });
      if (my !== seq) return;
      total = r.total_hits;
      if (reset) { results.replaceChildren(); redraws = []; }
      const hits = memory.hideInstalled && forInstance ? r.hits.filter((x) => !installed.has(x.project_id)) : r.hits;
      if (!r.hits.length && reset) results.append(h("div.empty", h("h2", "Nothing found"),
        h("p.muted", memory.categories.length || memory.preset ? "Try fewer categories, other words, or a different sort." : "Try other words, or a different sort.")));
      else if (!hits.length && reset) results.append(h("p.muted", "You already have everything on this page. Show more to keep looking."));
      results.append(...hits.map(row));
      offset += r.hits.length;
      more.replaceChildren(offset < total ? h("button.btn", { onclick: () => load(false) }, `Show more (${fmtNum(total - offset)} left)`) : "");
    } catch (e) {
      if (my !== seq) return;
      results.replaceChildren(h("div.empty", h("h2", "Couldn't reach Modrinth"), h("p.muted", e.message), h("button.btn", { onclick: () => load(true) }, "Try again")));
    }
  }

  function row(hit) {
    const icon = h("div.tile.block", hit.icon_url ? h("img", { src: hit.icon_url, alt: "", loading: "lazy" }) : null);
    const actions = h("div.row");
    const tagSlot = h("span.tag-slot");
    const el = h("article.result", icon,
      h("div",
        h("div.row", { style: { gap: "8px" } },
          h("button.title", { style: { all: "unset", cursor: "pointer", fontFamily: "var(--font-display)", fontWeight: 600, fontSize: "16px" },
            title: hit.project_id.startsWith("cf:") ? "Open on curseforge.com" : "Open on modrinth.com",
            onclick: () => call("open_url", { url: hit.project_id.startsWith("cf:")
              ? `https://www.curseforge.com/minecraft/${{ mod: "mc-mods", modpack: "modpacks", resourcepack: "texture-packs", shader: "shaders" }[hit.project_type] || "mc-mods"}/${hit.slug}`
              : `https://modrinth.com/${hit.project_type}/${hit.slug}` }).catch(toastError) }, hit.title),
          h("span.small.muted", `by ${hit.author}`),
          tagSlot),
        h("p.desc", hit.description),
        h("div.stats",
          h("span", svg(I.download), fmtNum(hit.downloads)),
          h("span", svg(I.heart), fmtNum(hit.follows)),
          h("span", `Updated ${timeAgo(Date.parse(hit.date_modified) / 1000).toLowerCase()}`),
          ...(hit.categories || []).filter((c) => ALL_CATS.has(c)).slice(0, 4).map((c) => h("span.cat-tag", catLabel(c))))),
      actions);
    const drawActions = () => {
      const isBusy = busy.has(hit.project_id);
      const has = installed.has(hit.project_id);
      el.classList.toggle("has", has);
      tagSlot.replaceChildren(has ? h("span.tag.accent.installed-tag", svg(I.check), "Installed") : "");
      const noTarget = memory.type !== "modpack" && !targetInst();
      actions.replaceChildren(
        h("button.btn.small.ghost", { onclick: () => versionsDialog(hit, drawActions), disabled: noTarget }, "Versions"),
        h("button.btn.small" + (has ? ".installed" : ".primary"), { disabled: isBusy || noTarget || has, title: has ? "Already in this instance. Use Versions to pick another version." : null, onclick: () => install(hit, null, drawActions) },
          isBusy ? h("div.spin") : has ? svg(I.check) : svg(I.download), isBusy ? "Installing" : has ? "Installed" : memory.type === "modpack" ? "Install pack" : "Install"));
    };
    drawActions();
    redraws.push(drawActions);
    return el;
  }

  async function install(hit, versionId, redraw) {
    busy.add(hit.project_id); redraw();
    try {
      if (memory.type === "modpack") {
        const inst = await call("modrinth_install_modpack", { projectId: hit.project_id, versionId, group: "Modpacks" });
        await refreshInstances();
        toast(`${inst.name} is ready to play`);
        dispatch("instances", {});
      } else {
        const names = await call("modrinth_install", { instance: memory.target, projectId: hit.project_id, versionId });
        const t = targetInst();
        toast(names.length > 1 ? `Installed ${names[0]} and ${names.length - 1} required ${names.length === 2 ? "dependency" : "dependencies"} into ${t?.name}` : `Installed ${names[0]} into ${t?.name}`);
        await refreshInstalled();
      }
    } catch (e) {
      toastError(e);
    } finally {
      busy.delete(hit.project_id); redraw();
    }
  }

  async function versionsDialog(hit, redraw) {
    const list = h("div.version-list", h("div.row", h("div.spin"), h("span.muted", "Loading versions…")));
    const m = modal({ title: hit.title, wide: true, body: h("div.form",
      h("p.muted", memory.type === "modpack" ? "Pick the pack version to install as a new instance." : `Versions that work with ${targetInst()?.name}.`), list) });
    try {
      const vs = await call("modrinth_versions", { projectId: hit.project_id, instance: memory.type === "modpack" ? null : memory.target, projectType: memory.type });
      list.replaceChildren(...(vs.length ? vs.slice(0, 60).map((v) =>
        h("div.version-row",
          h("div.grow", h("div.display", v.name || v.version_number),
            h("div.small.muted", `${v.version_number}. Minecraft ${v.game_versions.slice(-3).join(", ")}. ${v.version_type !== "release" ? v.version_type + "." : ""}`)),
          h("button.btn.small", { onclick: () => { m.close(); install(hit, v.id, redraw); } }, "Install"))) : [h("p.muted", "No compatible versions.")]));
    } catch (e) {
      list.replaceChildren(h("p.muted", e.message));
    }
  }

  drawControls();
  drawCats();
  load(true);
  refreshInstalled();
  setTimeout(() => search.focus(), 50);
  return {
    onEvent(name) { if (name === "instances") drawControls(); },
  };
});
