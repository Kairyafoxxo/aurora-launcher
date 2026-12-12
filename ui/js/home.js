// Home: the selected instance over full-window art, with recent instances below.

import { h, svg, timeAgo, fmtDuration } from "./lib.js";
import { I } from "./icons.js";
import { S, go, register, tileEl, play, stop, activeInstance, setActiveInstance, setArt, loaderText } from "./store.js";
import { artFor } from "./art.js";
import { newInstanceDialog, pickMrpack } from "./dialogs.js";
import { instanceMenu } from "./instances.js";

register("home", (main) => {
  const root = h("div.home");
  main.append(root);

  function draw() {
    const inst = activeInstance();
    setArt(inst);

    if (!inst) {
      root.replaceChildren(
        h("section.hero",
          h("h1", "Welcome to Aurora"),
          h("p.sub", "Create an instance, import a .mrpack, or grab a modpack from Browse."),
          h("div.actions",
            h("button.btn.primary", { onclick: newInstanceDialog }, svg(I.plus), "New instance"),
            h("button.btn.on-art", { onclick: pickMrpack }, svg(I.import), "Import .mrpack"),
            h("button.btn.ghost.on-art", { onclick: () => go("browse", { type: "modpack" }) }, "Browse modpacks"))));
      return;
    }

    const busy = S.launching.has(inst.id);
    const action = inst.running
      ? h("button.btn.stop", { onclick: () => stop(inst.id) }, svg(I.stop), "Stop")
      : h("button.btn.primary", { disabled: busy, onclick: () => play(inst.id) }, busy ? h("div.spin") : null, busy ? "Launching" : "Launch");

    const sub = [loaderText(inst)];
    if (inst.aurora_client) sub.push("Aurora Client");
    if (inst.modpack) sub.push(`${inst.modpack.name} ${inst.modpack.version}`);
    sub.push(inst.last_played ? `Played ${timeAgo(inst.last_played).toLowerCase()}` : "Never played");

    const recents = S.instances.slice(0, 3);
    root.replaceChildren(
      h("section.hero", { "aria-label": inst.name },
        h("h1", inst.name),
        h("p.sub", sub.join("  /  ")),
        h("div.actions",
          action,
          h("button.btn.ghost.on-art.icon", { "aria-label": "Instance settings", title: "Instance settings", onclick: () => go("instance", { id: inst.id }) }, svg(I.settings))),
        inst.running ? h("div.running", h("span.running-dot"), "Playing now") : null),
      h("section.recents", { "aria-label": "Recent instances" },
        recents.map((i) => recentCard(i, i.id === inst.id)),
        S.instances.length <= 3
          ? h("button.recent.add", { onclick: newInstanceDialog }, h("div", svg(I.plus), "New instance"))
          : h("button.recent.add", { onclick: () => go("instances") }, h("div", svg(I.library), `All ${S.instances.length} instances`))));
  }

  function recentCard(inst, active) {
    const card = h("div.recent", {
      role: "button", tabindex: 0, "aria-pressed": String(active), "aria-label": `Select ${inst.name}`,
      style: { backgroundImage: `url("${artFor(inst)}")` },
      onclick: () => { setActiveInstance(inst.id); draw(); },
      ondblclick: () => play(inst.id),
      onkeydown: (e) => { if (e.key === "Enter" && e.target === card) { setActiveInstance(inst.id); draw(); } },
      oncontextmenu: (e) => { e.preventDefault(); instanceMenu(card, inst); },
    },
      h("div.quick", inst.running
        ? h("button.btn.small.stop", { onclick: (e) => { e.stopPropagation(); stop(inst.id); } }, "Stop")
        : h("button.btn.small.on-art", { onclick: (e) => { e.stopPropagation(); play(inst.id); } }, svg(I.play), "Launch")),
      h("div.body",
        tileEl(inst),
        h("div.grow",
          h("div.name", inst.name),
          h("div.meta", inst.running ? [h("span.running-dot"), "Playing now"] : inst.play_time_secs ? `${loaderText(inst)}  /  ${fmtDuration(inst.play_time_secs)}` : loaderText(inst)))));
    return card;
  }

  draw();
  return {
    setsArt: true,
    onEvent(name) {
      if (["instances", "launching", "game-started", "game-exit"].includes(name)) draw();
    },
  };
});
