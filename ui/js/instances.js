// Instances: every instance, grouped, as art cards.

import { call, h, svg, popMenu, confirmDialog, toastError } from "./lib.js";
import { I, pixelSvg } from "./icons.js";
import { S, go, register, tileEl, play, stop, refreshInstances, render, loaderText, setActiveInstance } from "./store.js";
import { artFor } from "./art.js";
import { newInstanceDialog, pickMrpack } from "./dialogs.js";

function loadCollapsed() {
  try { return new Set(JSON.parse(localStorage.getItem("collapsed-groups") || "[]")); } catch { return new Set(); }
}
function saveCollapsed(set) {
  try { localStorage.setItem("collapsed-groups", JSON.stringify([...set])); } catch {}
}

/** The UI adds icon_url/art_url/running; the Rust Instance struct doesn't have them. */
export function stripView(v) {
  const { icon_url, art_url, running, ...rest } = v;
  return rest;
}

export function instanceMenu(anchor, inst) {
  popMenu(anchor, [
    { label: inst.running ? "Stop" : "Launch", icon: inst.running ? I.stop : I.play, action: () => (inst.running ? stop(inst.id) : play(inst.id)) },
    { label: "Show on Home", icon: I.home, action: () => { setActiveInstance(inst.id); go("home"); } },
    { label: inst.favorite ? "Remove from favorites" : "Add to favorites", icon: I.star, action: async () => {
      await call("update_instance", { instance: { ...stripView(inst), favorite: !inst.favorite } });
      await refreshInstances(); render();
    } },
    { label: "Open folder", icon: I.folder, action: () => call("open_folder", { instance: inst.id }).catch(toastError) },
    { label: "Duplicate", icon: I.copy, action: async () => {
      try { await call("duplicate_instance", { id: inst.id }); await refreshInstances(); render(); } catch (e) { toastError(e); }
    } },
    { label: "Delete", icon: I.trash, danger: true, action: () => deleteInstance(inst) },
  ]);
}

export async function deleteInstance(inst) {
  const ok = await confirmDialog(`Delete ${inst.name}?`, "Its worlds, mods, screenshots and settings will be removed from this computer. This can't be undone.", "Delete instance");
  if (!ok) return;
  try {
    await call("delete_instance", { id: inst.id });
    await refreshInstances();
    go("instances");
  } catch (e) { toastError(e); }
}

function quickButton(inst) {
  const busy = S.launching.has(inst.id);
  if (inst.running) {
    return h("button.btn.small.stop", { "aria-label": `Stop ${inst.name}`, onclick: (e) => { e.stopPropagation(); stop(inst.id); } }, svg(I.stop), "Stop");
  }
  return h("button.btn.small.primary", { "aria-label": `Launch ${inst.name}`, disabled: busy, onclick: (e) => { e.stopPropagation(); play(inst.id); } },
    busy ? h("div.spin") : svg(I.play), busy ? "Launching" : "Launch");
}

function card(inst) {
  const el = h("div.card", { role: "button", tabindex: 0, "aria-label": inst.name,
    onclick: () => go("instance", { id: inst.id }),
    onkeydown: (e) => e.key === "Enter" && e.target === el && go("instance", { id: inst.id }),
    oncontextmenu: (e) => { e.preventDefault(); instanceMenu(el, inst); } },
    h("div.banner", { style: { backgroundImage: `url("${artFor(inst)}")` } }),
    h("div.quick" + (inst.running || S.launching.has(inst.id) ? ".running" : ""), quickButton(inst)),
    h("div.body",
      tileEl(inst),
      h("div.info",
        h("div.name", inst.name),
        h("div.small.muted", inst.running ? [h("span.running-dot"), "Playing now"] : loaderText(inst)))));
  return el;
}

register("instances", (main) => {
  const collapsed = loadCollapsed();
  let filter = "";
  const page = h("div.page");
  main.append(page);

  const search = h("input.input", { type: "search", placeholder: "Search instances", "aria-label": "Search instances", style: { width: "240px" },
    oninput: (e) => { filter = e.target.value.toLowerCase(); drawGroups(); } });
  const groupsEl = h("div");

  function draw() {
    const list = S.instances;
    page.replaceChildren(
      h("div.page-head",
        h("div", h("h1", "Instances"), h("p.muted", list.length === 1 ? "1 instance" : `${list.length} instances`)),
        h("div.row",
          list.length ? h("div.search", svg(I.browse), search) : null,
          h("button.btn", { onclick: pickMrpack }, svg(I.import), "Import .mrpack"),
          h("button.btn.primary", { onclick: newInstanceDialog }, svg(I.plus), "New instance"))),
      list.length ? groupsEl : h("div.empty",
        h("div.tile", svg(pixelSvg("grass"))),
        h("h2", "No instances yet"),
        h("p.muted", "Create one, or drop a .mrpack file anywhere in this window to import a modpack."),
        h("div.row", h("button.btn", { onclick: pickMrpack }, "Import .mrpack"), h("button.btn.primary", { onclick: newInstanceDialog }, "New instance"))));
    drawGroups();
  }

  function drawGroups() {
    const list = S.instances.filter((i) => !filter || i.name.toLowerCase().includes(filter) || i.mc_version.includes(filter) || (i.group || "").toLowerCase().includes(filter));
    const sections = [];
    const favs = list.filter((i) => i.favorite);
    if (favs.length) sections.push(["Favorites", favs]);
    const named = [...new Set(list.map((i) => i.group).filter(Boolean))].sort((a, b) => a.localeCompare(b));
    for (const g of named) sections.push([g, list.filter((i) => i.group === g)]);
    const loose = list.filter((i) => !i.group);
    if (loose.length) sections.push([named.length || favs.length ? "Ungrouped" : "All instances", loose]);

    groupsEl.replaceChildren(...sections.map(([name, items]) => {
      const open = !collapsed.has(name);
      const head = h("button.group-head", { "aria-expanded": String(open), onclick: () => {
        open ? collapsed.add(name) : collapsed.delete(name);
        saveCollapsed(collapsed);
        drawGroups();
      } }, svg(I.chevron), h("h2", name), h("span.count", String(items.length)));
      return h("section.group", head, open ? h("div.grid", items.map(card)) : null);
    }));
    if (filter && !list.length) groupsEl.replaceChildren(h("p.muted", `No instances match "${filter}".`));
  }

  draw();
  return {
    onEvent(name) {
      if (["instances", "launching", "game-started", "game-exit"].includes(name)) {
        const keep = search.value, focused = document.activeElement === search;
        draw();
        search.value = keep;
        if (focused) search.focus();
      }
    },
  };
});
