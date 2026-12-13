// Entry point: window chrome, navigation, global events, drag and drop.

import { call, listen, svg, win, onProgress, toast, toastError, h, modal } from "./lib.js";
import { I } from "./icons.js";
import { S, go, render, dispatch, refreshInstances, refreshAccounts } from "./store.js";
import { applyTheme } from "./theme.js";
import { accountsDialog, importDialog } from "./dialogs.js";
import { instanceState } from "./instance.js";
import "./home.js";
import "./instances.js";
import "./browse.js";
import "./servers.js";
import "./settings.js";
import { checkForUpdate } from "./updater.js";
import { initStarfield } from "./starfield.js";

function chrome() {
  document.querySelectorAll("[data-icon]").forEach((el) => el.replaceWith(svg(I[el.dataset.icon])));
  document.getElementById("win-min").append(svg(I.min));
  document.getElementById("win-max").append(svg(I.max));
  document.getElementById("win-close").append(svg(I.close));
  document.getElementById("win-min").onclick = () => win().minimize();
  document.getElementById("win-max").onclick = () => win().toggleMaximize();
  document.getElementById("win-close").onclick = () => win().close();
  document.querySelectorAll(".navbar [data-route]").forEach((b) => (b.onclick = () => go(b.dataset.route)));
  document.getElementById("account-btn").onclick = accountsDialog;
}

const CONTENT_EXT = { mods: ["jar"], resourcepacks: ["zip"], shaderpacks: ["zip"] };

function dragAndDrop() {
  const zone = document.getElementById("dropzone");
  const text = document.getElementById("dropzone-text");
  const target = () => (S.route.name === "instance" && CONTENT_EXT[instanceState.tab] ? instanceState.tab : null);

  listen("tauri://drag-enter", () => {
    const t = target();
    text.textContent = t ? `Drop files to add them to ${{ mods: "Mods", resourcepacks: "Resource packs", shaderpacks: "Shaders" }[t]}, or a .mrpack to import` : "Drop a .mrpack file to import it";
    zone.classList.add("show");
  });
  listen("tauri://drag-leave", () => zone.classList.remove("show"));
  listen("tauri://drag-drop", async (p) => {
    zone.classList.remove("show");
    const paths = p.paths || [];
    const pack = paths.find((f) => f.toLowerCase().endsWith(".mrpack")) || (!t && paths.find((f) => f.toLowerCase().endsWith(".zip")));
    if (pack) return importDialog(pack);
    const t = target();
    if (!t) return toast("Drop .mrpack files here to import modpacks. To add mods, open an instance's Mods tab first.");
    const files = paths.filter((f) => CONTENT_EXT[t].some((e) => f.toLowerCase().endsWith("." + e)));
    if (!files.length) return toast(`Only .${CONTENT_EXT[t].join(", .")} files can go there.`);
    try {
      const n = await call("add_local_content", { id: instanceState.id, kind: t, files });
      toast(`Added ${n} file${n === 1 ? "" : "s"}`);
      dispatch("content-changed", {});
    } catch (e) { toastError(e); }
  });
}

async function main() {
  chrome();
  initStarfield();
  S.settings = await call("get_settings");
  await applyTheme(S.settings.theme);
  S.sys = await call("system_info");
  if (S.sys?.dev) {
    document.body.dataset.dev = "true";
    document.querySelector(".brand")?.append(h("span.dev-badge", { title: "Private dev build: offline profiles work without signing in, and it doesn't update itself." }, "DEV"));
  }
  S.clientInfo = await call("client_info").catch(() => null);
  await Promise.all([refreshInstances(), refreshAccounts()]);

  listen("progress", onProgress);
  listen("game-log", (p) => dispatch("game-log", p));
  for (const ev of ["game-started", "game-exit"]) {
    listen(ev, async (p) => {
      await refreshInstances();
      dispatch(ev, p);
      if (ev === "game-exit" && p.crash) crashDialog(p);
    });
  }
  listen("login-finished", () => refreshAccounts());
  listen("pack-blocked", (p) => {
    const inst = S.instances.find((i) => i.id === p.id);
    modal({
      title: "Some files need downloading by hand",
      body: h("div.form",
        h("p", `The authors of these files don't allow other launchers to download them. Download each from CurseForge and drop it on ${inst?.name || "the instance"}'s Mods tab.`),
        h("pre.crash-excerpt", p.files.join("\n")),
        h("p.small.muted", "The list is also saved as manual-downloads.txt in the instance folder.")),
    });
  });
  dragAndDrop();

  // Frost the navbar once content scrolls under it.
  const main_ = document.getElementById("main");
  main_.addEventListener("scroll", () => document.body.classList.toggle("scrolled", main_.scrollTop > 8), { passive: true });

  // Keep the custom right-click menu; block the webview's default one elsewhere.
  document.addEventListener("contextmenu", (e) => {
    if (!e.target.closest("input, textarea, .console")) e.preventDefault();
  });

  go("home");

  // Look for a new launcher version a few seconds after start-up, so it doesn't slow opening.
  if (S.settings.launcher.check_updates && !S.sys?.dev) setTimeout(() => checkForUpdate(false), 4000);
}

/** Explains a crash in plain words, with the likely fix first. */
function crashDialog(p) {
  const inst = S.instances.find((i) => i.id === p.id);
  const c = p.crash;
  const m = modal({
    title: c.title,
    wide: true,
    body: h("div.crash",
      h("p.muted", `${inst?.name || "Minecraft"} closed${p.code != null ? ` with exit code ${p.code}` : ""}.`),
      h("ul.crash-hints", c.hints.map((t) => h("li", t))),
      c.excerpt ? h("pre.crash-excerpt", c.excerpt) : null),
    actions: [
      h("button.btn.ghost", { onclick: async () => {
        try { await navigator.clipboard.writeText(`${c.title}\n\n${c.hints.join("\n")}\n\n${c.excerpt}`); toast("Copied"); } catch { toast("Couldn't copy", "error"); }
      } }, svg(I.copy), "Copy details"),
      c.file ? h("button.btn.ghost", { onclick: () => call("open_folder", { instance: p.id, sub: "crash-reports" }).catch(toastError) }, svg(I.folder), "Crash reports") : null,
      h("button.btn.primary", { onclick: () => { m.close(); go("instance", { id: p.id, tab: "logs" }); } }, "Open logs"),
    ],
  });
}

main().catch((e) => {
  document.getElementById("main").textContent = "Aurora couldn't start: " + e.message;
});
