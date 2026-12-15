// Modals: new instance, modpack import, accounts.

import { call, h, svg, modal, toast, toastError, dialog, listen, switchEl } from "./lib.js";
import { I, PRESET_NAMES, pixelSvg } from "./icons.js";
import { S, go, groups, refreshInstances, refreshAccounts, headEl, render, dispatch } from "./store.js";

export function iconPicker(selected, onPick) {
  const grid = h("div.icon-grid", { role: "group", "aria-label": "Icon" });
  const draw = () => {
    grid.replaceChildren(
      ...PRESET_NAMES.map((name) =>
        h("button", { type: "button", title: name, "aria-pressed": String(name === selected), onclick: () => { selected = name; onPick(name); draw(); } },
          h("div.tile.block", svg(pixelSvg(name))))));
  };
  draw();
  return grid;
}

function groupInput(value = "") {
  const id = "groups-" + Math.random().toString(36).slice(2);
  return [
    h("input.input", { list: id, value, placeholder: "No group", maxlength: 40 }),
    h("datalist", { id }, groups().map((g) => h("option", { value: g }))),
  ];
}

// ---------- new instance ----------

/** Same rule as the launcher core: 26.4 and 1.21.11 on Fabric, 1.8.9 on Legacy Fabric. */
export function clientSupported(mc, loader) {
  return (loader === "fabric" && (mc === "26.4" || mc.startsWith("26.4.") || mc === "1.21.11")) || (loader === "legacyfabric" && mc === "1.8.9");
}

/** Legacy Fabric covers 1.3 through 1.13.2. */
export function isLegacyVersion(mc) {
  const m = /^1\.(\d+)/.exec(mc);
  return !!m && +m[1] < 14;
}

/** Category chips for the curated pack, like OneClient's setup. */
export function categoryChips(selected, onChange) {
  const info = S.clientInfo;
  const wrap = h("div.chips", { role: "group", "aria-label": "Mod categories" });
  const draw = () => wrap.replaceChildren(...(info?.categories || []).map((c) => {
    const on = selected.includes(c.id);
    return h("button.chip", { type: "button", "aria-pressed": String(on), title: c.description, onclick: () => {
      selected = on ? selected.filter((x) => x !== c.id) : [...selected, c.id];
      onChange(selected);
      draw();
    } }, on ? svg(I.check) : null, h("span", h("strong", c.title), h("small", c.description)));
  }));
  draw();
  return wrap;
}

export const LOADER_NAMES = { vanilla: "Vanilla", fabric: "Fabric", legacyfabric: "Legacy Fabric", quilt: "Quilt", forge: "Forge", neoforge: "NeoForge" };

export async function newInstanceDialog() {
  let snapshots = S.settings.launcher.show_snapshots;
  let loader = "fabric";
  let icon = "grass";
  let auroraClient = true;
  let categories = [...(S.clientInfo?.default_categories || [])];

  const name = h("input.input", { placeholder: "My world", maxlength: 60 });
  const version = h("select.input", h("option", "Loading versions…"));
  const loaderVersion = h("select.input");
  const loaderLabel = h("label", "Fabric loader");
  const loaderField = h("div.field", loaderLabel, loaderVersion);
  const [groupEl, groupList] = groupInput();
  const create = h("button.btn.primary", { disabled: true }, "Create instance");
  const clientBox = h("section.client-box");

  const LOADERS = [["vanilla", "Vanilla"], ["fabric", "Fabric"], ["quilt", "Quilt"], ["forge", "Forge"], ["neoforge", "NeoForge"], ["legacyfabric", "Legacy Fabric"]];
  const loaderSeg = h("div.seg");
  const drawSeg = () => loaderSeg.replaceChildren(...LOADERS.map(([l, label]) =>
    h("button", { type: "button", "aria-pressed": String(l === loader), onclick: () => setLoader(l) }, label)));

  function setLoader(l) {
    loader = l;
    drawSeg();
    loaderField.hidden = l === "vanilla";
    loaderLabel.textContent = `${LOADER_NAMES[l] || "Fabric"} version`;
    loadLoaders();
    drawClient();
    const hint = document.getElementById("forge-hint");
    if (hint) hint.hidden = !(l === "forge" || l === "neoforge");
  }

  function drawClient() {
    const ok = clientSupported(version.value || "", loader);
    if (!ok) {
      clientBox.replaceChildren(h("div.client-head", h("img", { src: "logo.png", alt: "" }),
        h("div", h("strong", "Aurora Client"), h("p.small.muted", "Available on Minecraft 26.4 and 1.21.11 with Fabric, and 1.8.9 with Legacy Fabric."))));
      return;
    }
    clientBox.replaceChildren(
      h("div.client-head", h("img", { src: "logo.png", alt: "" }),
        h("div.grow", h("strong", "Aurora Client"), h("p.small.muted", "HUD widgets, Aurora menus, zoom, fullbright and toggle sprint. Press Right Shift in game.")),
        switchEl(auroraClient, (v) => { auroraClient = v; drawClient(); }, "Include Aurora Client")),
      auroraClient && loader === "fabric" ? h("div.field", h("label", "Also install"), categoryChips(categories, (c) => (categories = c))) : null);
  }

  async function loadVersions() {
    try {
      const list = await call("list_versions", { snapshots });
      version.replaceChildren(...list.map((v) => h("option", { value: v.id }, v.kind === "snapshot" ? `${v.id} (snapshot)` : v.id)));
      create.disabled = false;
      onVersion();
    } catch (e) {
      version.replaceChildren(h("option", "Couldn't load versions"));
      toastError(e);
    }
  }

  function onVersion() {
    // Old versions use Legacy Fabric; new ones use Fabric.
    if (loader === "fabric" && isLegacyVersion(version.value)) setLoader("legacyfabric");
    else if (loader === "legacyfabric" && !isLegacyVersion(version.value)) setLoader("fabric");
    else { loadLoaders(); drawClient(); }
  }

  async function loadLoaders() {
    if (loader === "vanilla") { create.disabled = false; return; }
    loaderVersion.replaceChildren(h("option", { value: "" }, "Loading…"));
    try {
      const list = await call("fabric_loaders", { mc: version.value, flavorName: loader });
      if (!list.length) {
        loaderVersion.replaceChildren(h("option", { value: "" }, `${LOADER_NAMES[loader]} doesn't support this version`));
        create.disabled = true;
        return;
      }
      create.disabled = false;
      const stable = list.find((l) => l.stable) || list[0];
      loaderVersion.replaceChildren(...list.slice(0, 40).map((l) =>
        h("option", { value: l.version, selected: l === stable }, l === stable ? `${l.version} (recommended)` : l.version)));
    } catch {
      loaderVersion.replaceChildren(h("option", { value: "" }, `${LOADER_NAMES[loader]} doesn't support this version`));
      create.disabled = loader === "forge" || loader === "neoforge";
    }
  }
  version.addEventListener("change", onVersion);
  drawSeg();
  drawClient();

  const m = modal({
    title: "New instance",
    wide: true,
    body: h("div.form",
      h("div.field", h("label", "Name"), name),
      h("div.field", h("label", "Mod loader"), loaderSeg),
      h("div.two",
        h("div.field", h("label", "Minecraft version"), version,
          h("label.row.small.muted", switchEl(snapshots, (v) => { snapshots = v; loadVersions(); }, "Show snapshots"), "Show snapshots")),
        loaderField),
      h("p.hint", { hidden: true, id: "forge-hint" }, "Forge and NeoForge are installed the first time you play, which takes a minute or two."),
      clientBox,
      h("div.field", h("label", "Group"), groupEl, groupList),
      h("div.field", h("label", "Icon"), iconPicker(icon, (n) => (icon = n)))),
    actions: [h("button.btn.ghost", { onclick: () => m.close() }, "Cancel"), create],
  });

  create.onclick = async () => {
    create.disabled = true;
    create.textContent = "Creating…";
    try {
      const inst = await call("create_instance", {
        name: name.value || version.value,
        mcVersion: version.value,
        loader,
        loaderVersion: loader === "vanilla" ? null : loaderVersion.value || null,
        group: groupEl.value || null,
        icon,
        auroraClient,
        packCategories: categories,
      });
      m.close();
      await refreshInstances();
      go("instance", { id: inst.id });
    } catch (e) {
      toastError(e);
      create.disabled = false;
      create.textContent = "Create instance";
    }
  };
  loadVersions();
}

// ---------- .mrpack import ----------

export async function pickMrpack() {
  const path = await dialog.open({ multiple: false, filters: [{ name: "Modpack (Modrinth .mrpack or CurseForge .zip)", extensions: ["mrpack", "zip"] }] });
  if (path) importDialog(path);
}

export async function importDialog(path) {
  let summary;
  try {
    summary = await call("mrpack_summary", { path });
  } catch (e) {
    return toastError(e);
  }
  const name = h("input.input", { value: summary.name, maxlength: 60 });
  const [groupEl, groupList] = groupInput("Modpacks");
  const go_ = h("button.btn.primary", { disabled: !summary.supported }, "Import modpack");

  const m = modal({
    title: "Import modpack",
    body: h("div.form",
      h("div",
        h("h2", summary.name),
        h("div.row", { style: { marginTop: "8px" } },
          h("span.tag.accent", summary.loader === "Fabric" ? `Fabric ${summary.loader_version}` : summary.loader),
          h("span.tag", `Minecraft ${summary.mc_version || "?"}`),
          h("span.tag", `Version ${summary.version}`),
          h("span.tag", `${summary.file_count} files to download`)),
        summary.summary ? h("p.muted", { style: { marginTop: "10px" } }, summary.summary) : null),
      summary.problem ? h("p", { style: { color: "var(--danger)" } }, summary.problem) : null,
      h("div.field", h("label", "Instance name"), name),
      h("div.field", h("label", "Group"), groupEl, groupList)),
    actions: [h("button.btn.ghost", { onclick: () => m.close() }, "Cancel"), go_],
  });

  go_.onclick = async () => {
    m.close();
    try {
      const inst = await call("import_mrpack", { path, name: name.value, group: groupEl.value || null });
      toast(`Imported ${inst.name}`);
      await refreshInstances();
      go("instance", { id: inst.id });
    } catch (e) {
      toastError(e);
    }
  };
}

// ---------- accounts ----------

export function accountsDialog() {
  const body = h("div.form");
  let unlisten = null;
  let signInError = null; // shown at the top until the next attempt
  const m = modal({ title: "Accounts", body, onClose: () => { unlisten?.(); unlisten = null; dispatch("accounts", {}); } });

  const cleanup = () => { unlisten?.(); unlisten = null; };

  async function drawList() {
    await refreshAccounts();
    const hasMs = S.accounts.some((a) => a.kind === "microsoft");
    const canOffline = hasMs;
    const offlineName = h("input.input", { placeholder: "Player name", maxlength: 16, disabled: !canOffline });
    const addOffline = h("button.btn", { disabled: !canOffline, onclick: async () => {
      try { S.accounts = await call("add_offline_account", { name: offlineName.value }); drawList(); render(); }
      catch (e) { toastError(e); }
    } }, "Add offline profile");

    body.replaceChildren(
      signInError ? h("div.callout.bad", { role: "alert" }, h("strong", "Couldn't sign in"), h("span", signInError.replace(/^Sign-in failed:\s*/, ""))) : null,
      S.accounts.length
        ? h("div.form", S.accounts.map((a) =>
            h("div.account" + (a.active ? ".active" : ""),
              h("div.head", headEl(a, 36)),
              h("div.grow", h("div.display", a.username), h("div.small.muted", a.kind === "microsoft" ? "Microsoft account" : "Offline profile, singleplayer and LAN only")),
              a.active ? h("span.tag.accent", svg(I.check), "Playing") :
                h("button.btn.small", { onclick: async () => { S.accounts = await call("set_active_account", { uuid: a.uuid }); drawList(); } }, "Use"),
              h("button.btn.small.ghost.icon.danger", { "aria-label": `Remove ${a.username}`, title: "Remove", onclick: async () => {
                S.accounts = await call("remove_account", { uuid: a.uuid }); drawList();
              } }, svg(I.trash)))))
        : h("p.muted", "Sign in with the Microsoft account that owns Minecraft: Java Edition."),
      h("button.btn.primary", { onclick: startMicrosoft }, "Sign in with Microsoft"),
      h("div.field",
        h("label", "Offline profile"),
        h("div.row", h("div.grow", offlineName), addOffline),
        h("p.hint", hasMs ? "For singleplayer and LAN under a different name. Your Microsoft account is checked for Minecraft each time you play."
          : "Unlocks after you add a Microsoft account that owns Minecraft: Java Edition.")),
      h("p.small.muted", "Aurora is an independent, third-party launcher. Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft."),
    );
  }

  async function startMicrosoft() {
    if (!S.settings.launcher.azure_client_id) {
      body.replaceChildren(
        h("p", "Microsoft sign-in needs an Azure client ID. Add it in Settings, under Microsoft sign-in. The README explains how to get one."),
        h("div.row", h("button.btn.primary", { onclick: () => { m.close(); go("settings"); } }, "Open Settings"),
          h("button.btn.ghost", { onclick: drawList }, "Back")));
      return;
    }
    signInError = null;
    body.replaceChildren(h("div.row", h("div.spin"), h("span.muted", "Contacting Microsoft…")));
    let dc;
    try {
      dc = await call("ms_login_start");
    } catch (e) {
      signInError = e?.message || String(e);
      return drawList();
    }
    const copy = h("button.btn.small", { onclick: async () => { try { await navigator.clipboard.writeText(dc.user_code); copy.textContent = "Copied"; } catch {} } }, svg(I.copy), "Copy");
    body.replaceChildren(
      h("p", "Open the sign-in page and enter this code:"),
      h("div.code-box", h("span.code", dc.user_code), copy),
      h("button.btn.primary", { onclick: () => call("open_url", { url: dc.verification_uri }).catch(toastError) }, svg(I.external), "Open sign-in page"),
      h("div.row", h("div.spin"), h("span.muted.small", "Waiting for you to finish signing in. This window updates by itself.")),
      h("button.btn.ghost", { onclick: () => { call("ms_login_cancel"); cleanup(); drawList(); } }, "Cancel"));
    try { await navigator.clipboard.writeText(dc.user_code); copy.textContent = "Copied"; } catch {}

    cleanup();
    unlisten = await listen("login-finished", async (r) => {
      cleanup();
      if (r.ok) toast(`Signed in as ${r.username}`);
      else signInError = typeof r.error === "string" ? r.error : (r.error?.message || "Sign-in failed.");
      drawList();
    });
  }

  drawList();
}
