// One instance: content (mods, resource packs, shaders), logs and settings.

import { call, h, svg, toast, toastError, dialog, confirmDialog, fmtBytes, fmtDuration, timeAgo, switchEl } from "./lib.js";
import { I } from "./icons.js";
import { S, go, register, tileEl, play, stop, refreshInstances, groups, loaderText, setArt } from "./store.js";
import { artFor } from "./art.js";
import { iconPicker, categoryChips, clientSupported, LOADER_NAMES } from "./dialogs.js";
import { instanceMenu, stripView } from "./instances.js";

const CONTENT = {
  mods: { label: "Mods", noun: "mod", modrinth: "mod", exts: ["jar"] },
  resourcepacks: { label: "Resource packs", noun: "resource pack", modrinth: "resourcepack", exts: ["zip"] },
  shaderpacks: { label: "Shaders", noun: "shader pack", modrinth: "shader", exts: ["zip"] },
};

export const instanceState = { id: null, tab: null };

/** Version numbers like "mc1.21.1-0.6.5-fabric" shortened for a button: drops the Minecraft version and loader. */
function shortVer(v, mc) {
  const esc = mc.replace(/\./g, "\\.");
  const t = v.replace(new RegExp(`(?:^|[-+_ ])(?:mc)?${esc}(?=$|[-+_ ])|^(?:mc)?${esc}[-+_ ]`, "gi"), "")
    .replace(/(?:^|[-+_ ])mc\d+\.\d+(?:\.\d+)?(?=$|[-+_ ])/gi, "")
    .replace(/(?:^|[-+_ ])(fabric|quilt|forge|neoforge)(?=$|[-+_ ])/gi, "")
    .replace(/^[-+_ ]+|[-+_ ]+$/g, "").replace(/^v(?=\d)/, "");
  return t.length > 18 ? t.slice(0, 17) + "…" : t || v;
}

/** Icon, name and file details for a mod / pack file. `meta` comes from `content_meta`. */
export function contentRow(file, meta = {}, extra = {}) {
  const name = meta.title || file.display_name.replace(/\.(jar|zip)$/i, "");
  const letter = (name.match(/[A-Za-z0-9]/)?.[0] || "?").toUpperCase();
  const icon = h("div.mod-icon", meta.icon ? h("img", { src: meta.icon, alt: "", loading: "lazy", onerror: (e) => e.target.replaceWith(letter) }) : letter);
  const details = [meta.version ? `Version ${meta.version}` : null, file.display_name].filter(Boolean).join("  /  ");
  const title = meta.slug
    ? h("button.mod-name", { title: "Open on modrinth.com", onclick: () => call("open_url", { url: `https://modrinth.com/project/${meta.slug}` }).catch(toastError) }, name)
    : h("span.mod-name", { title: name }, name);
  return h("div.mod-row" + (file.enabled === false ? ".off" : ""), extra.before || null, icon,
    h("div.mod-text", title, h("span.small.muted", { title: file.display_name }, details)),
    ...(extra.after || []));
}

register("instance", (main, route) => {
  let inst = S.instances.find((i) => i.id === route.id);
  if (!inst) { go("instances"); return null; }
  const isFabric = inst.loader.type !== "vanilla";
  const tabs = [...(isFabric ? ["mods"] : []), "resourcepacks", "shaderpacks", "logs", "settings"];
  let tab = route.tab && tabs.includes(route.tab) ? route.tab : inst.running ? "logs" : tabs[0];
  instanceState.id = inst.id;

  const page = h("div.page");
  const head = h("section.inst-banner");
  const tabBar = h("div.tabbar");
  const panel = h("div", { role: "tabpanel" });
  page.append(head, tabBar, panel);
  main.append(page);

  let consoleEl = null;

  function drawHead() {
    const busy = S.launching.has(inst.id);
    setArt(inst);
    head.style.backgroundImage = `url("${artFor(inst)}")`;
    const action = inst.running
      ? h("button.btn.large.stop", { onclick: () => stop(inst.id) }, svg(I.stop), "Stop")
      : h("button.btn.large.primary", { disabled: busy, onclick: () => { play(inst.id); } }, busy ? h("div.spin") : svg(I.play), busy ? "Launching" : "Launch");
    const more = h("button.btn.icon.on-art", { "aria-label": "More actions", onclick: () => instanceMenu(more, inst) }, svg(I.more));
    const meta = [];
    if (inst.modpack) meta.push(`${inst.modpack.name} ${inst.modpack.version}`);
    meta.push(inst.running ? "Playing now" : `${fmtDuration(inst.play_time_secs)}. Last played ${timeAgo(inst.last_played).toLowerCase()}.`);
    head.replaceChildren(
      h("button.btn.small.ghost.on-art.back", { onclick: () => go("instances") }, svg(I.back), "Instances"),
      tileEl(inst),
      h("div.grow",
        h("div.row", { style: { marginBottom: "8px" } },
          h("span.tag.on-art", loaderText(inst)),
          isFabric ? h("span.tag.on-art", `Loader ${inst.loader.version}`) : null,
          inst.aurora_client ? h("span.tag.on-art", h("img", { src: "logo.png", alt: "", style: { width: "14px", height: "14px", borderRadius: "4px" } }), "Aurora Client") : null,
          inst.group ? h("span.tag.on-art", inst.group) : null),
        h("h1", inst.name),
        h("p.meta", inst.running ? [h("span.running-dot"), meta.join("  /  ")] : meta.join("  /  "))),
      h("div.actions",
        h("button.btn.icon.on-art", { "aria-label": "Open instance folder", title: "Open folder", onclick: () => call("open_folder", { instance: inst.id }).catch(toastError) }, svg(I.folder)),
        more, action));
  }

  function drawTabs() {
    tabBar.replaceChildren(h("div.seg", { role: "tablist" }, tabs.map((t) =>
      h("button", { role: "tab", "aria-selected": String(t === tab), onclick: () => { tab = t; instanceState.tab = t; drawTabs(); drawPanel(); } },
        CONTENT[t]?.label || (t === "logs" ? "Logs" : "Settings")))));
  }

  function drawPanel() {
    consoleEl = null;
    instanceState.tab = tab;
    if (CONTENT[tab]) return drawContent(tab);
    if (tab === "logs") return drawLogs();
    return drawSettings();
  }

  // ---------- content ----------

  async function drawContent(kind) {
    const c = CONTENT[kind];
    const list = h("div");
    let filter = "";
    const search = h("input.input", { type: "search", placeholder: `Filter ${c.label.toLowerCase()}`, "aria-label": "Filter", oninput: (e) => { filter = e.target.value.toLowerCase(); fill(); } });
    let items = [];
    // Updates from Modrinth, by file name. `checking`/`updating` drive the buttons.
    let updates = {};
    let checked = false, checking = false, updating = null;
    const updBtn = h("button.btn", { onclick: () => checkUpdates(true) });

    panel.replaceChildren(
      h("div.row", { style: { marginBottom: "14px" } },
        h("div.search.grow", svg(I.browse), search),
        updBtn,
        h("button.btn", { onclick: () => call("open_folder", { instance: inst.id, sub: kind }).catch(toastError) }, svg(I.folder), "Folder"),
        h("button.btn", { onclick: addFiles }, svg(I.file), "Add files"),
        h("button.btn.primary", { onclick: () => go("browse", { type: c.modrinth, target: inst.id }) }, svg(I.download), `Get ${c.label.toLowerCase()}`)),
      list);

    async function addFiles() {
      const files = await dialog.open({ multiple: true, filters: [{ name: c.label, extensions: c.exts }] });
      if (!files?.length) return;
      try {
        const n = await call("add_local_content", { id: inst.id, kind, files: [].concat(files) });
        toast(`Added ${n} ${n === 1 ? c.noun : c.noun + "s"}`);
        load();
      } catch (e) { toastError(e); }
    }

    let meta = {};
    let seq = 0;
    async function load() {
      const my = ++seq;
      try { items = await call("list_content", { id: inst.id, kind }); } catch (e) { toastError(e); items = []; }
      fill();
      // Names and icons: first from the files themselves, then from Modrinth.
      for (const remote of [false, true]) {
        try {
          const m = await call("content_meta", { id: inst.id, kind, remote });
          if (my !== seq) return;
          if (m) { meta = m; fill(); }
        } catch { /* keep what's shown */ }
      }
      if (my === seq && items.length) checkUpdates(false);
    }

    function drawUpdBtn() {
      updBtn.disabled = checking || !!updating;
      updBtn.replaceChildren(checking ? h("span.spin.small") : svg(I.refresh), checking ? "Checking…" : "Check for updates");
    }

    async function checkUpdates(byHand) {
      if (checking || updating) return;
      checking = true; drawUpdBtn();
      try {
        const list = await call("check_content_updates", { id: inst.id, kind });
        updates = Object.fromEntries(list.map((u) => [u.file_name, u]));
        checked = true;
        if (byHand && !list.length) toast(`All ${c.label.toLowerCase()} are up to date`);
      } catch (e) {
        if (byHand) toastError(e);
      }
      checking = false; drawUpdBtn(); fill();
    }

    async function runUpdates(files) {
      if (updating) return;
      updating = files.length ? new Set(files) : new Set(Object.keys(updates));
      drawUpdBtn(); fill();
      try {
        const done = await call("apply_content_updates", { id: inst.id, kind, files });
        toast(done.length === 1 ? `Updated ${done[0]}` : `Updated ${done.length} ${c.label.toLowerCase()}`);
      } catch (e) { toastError(e); }
      updating = null; updates = {}; checked = false;
      drawUpdBtn();
      load();
    }

    function updateBanner() {
      const ups = Object.values(updates);
      if (!ups.length) return null;
      const all = updating && updating.size === ups.length;
      return h("div.update-banner",
        h("div.update-badge", svg(I.arrowUp)),
        h("div.grow", h("strong", `${ups.length} ${ups.length === 1 ? "update" : "updates"} available`),
          h("span.small.muted", `Newest versions for Minecraft ${inst.mc_version}. Turned-off ${c.label.toLowerCase()} stay off.`)),
        h("button.btn.primary", { disabled: !!updating, onclick: () => runUpdates([]) },
          all ? h("span.spin.small") : svg(I.download), all ? "Updating…" : "Update all"));
    }

    function updateButton(item) {
      const u = updates[item.file_name];
      if (!u) return null;
      const busy = updating?.has(item.file_name);
      const pre = u.version_type && u.version_type !== "release" && !u.version_number.toLowerCase().includes(u.version_type) ? ` (${u.version_type})` : "";
      return h("button.btn.small.update-btn", {
        disabled: !!updating,
        title: `${u.current_version ? u.current_version + " to " : ""}${u.version_number}${pre}\n${u.new_file}`,
        onclick: () => runUpdates([item.file_name]),
      }, busy ? h("span.spin.small") : svg(I.arrowUp), busy ? "Updating…" : `Update to ${shortVer(u.version_number, inst.mc_version)}${pre}`);
    }

    const nameOf = (i) => (meta[i.file_name]?.title || i.display_name);

    function fill() {
      const shown = items
        .filter((i) => !filter || i.display_name.toLowerCase().includes(filter) || nameOf(i).toLowerCase().includes(filter))
        .sort((a, b) => nameOf(a).localeCompare(nameOf(b), undefined, { sensitivity: "base" }));
      if (!items.length) {
        list.replaceChildren(h("div.empty",
          h("h2", `No ${c.label.toLowerCase()} yet`),
          h("p.muted", `Get them from Modrinth, add files, or drop .${c.exts[0]} files onto this window.`)));
        return;
      }
      const on = items.filter((i) => i.enabled).length;
      const nUp = Object.keys(updates).length;
      list.replaceChildren(
        updateBanner(),
        h("p.small.muted", { style: { marginBottom: "8px" } }, `${items.length} installed, ${on} turned on`
          + (checked && !nUp ? ". All up to date." : "")),
        h("div.list.mod-list", shown.map((item) => {
          const row = contentRow(item, meta[item.file_name], {
            after: [
              updateButton(item),
              h("span.small.muted.size", fmtBytes(item.size)),
              switchEl(item.enabled, async (v) => {
                try {
                  const old = item.file_name;
                  item.file_name = await call("set_content_enabled", { id: inst.id, kind, file: old, enabled: v });
                  if (meta[old]) meta[item.file_name] = meta[old];
                  if (updates[old]) { updates[item.file_name] = { ...updates[old], file_name: item.file_name }; delete updates[old]; }
                  item.enabled = v;
                  row.classList.toggle("off", !v);
                } catch (e) { toastError(e); load(); }
              }, `Turn ${nameOf(item)} on or off`),
              h("button.btn.small.ghost.icon.danger", { "aria-label": `Delete ${nameOf(item)}`, title: "Delete", onclick: async () => {
                if (!(await confirmDialog(`Delete ${nameOf(item)}?`, "The file will be removed from this instance.", "Delete"))) return;
                try { await call("delete_content", { id: inst.id, kind, file: item.file_name }); load(); } catch (e) { toastError(e); }
              } }, svg(I.trash))],
          });
          return row;
        })));
    }
    drawUpdBtn();
    load();
    panel.reload = load;
  }

  // ---------- logs ----------

  function lineEl(line) {
    const cls = line.startsWith("[Aurora]") ? "app-line" : /\b(ERROR|FATAL|Exception)\b/.test(line) ? "err" : /\bWARN\b/.test(line) ? "warn" : "";
    return h("div" + (cls ? "." + cls : ""), line);
  }

  async function drawLogs() {
    consoleEl = h("div.console", { role: "log", "aria-label": "Game log" });
    panel.replaceChildren(
      h("div.row", { style: { marginBottom: "12px" } },
        h("p.muted.grow.small", inst.running ? "Live output from the game." : "Output from the last time this instance ran in Aurora."),
        h("button.btn.small", { onclick: async () => {
          try { await navigator.clipboard.writeText([...consoleEl.children].map((c) => c.textContent).join("\n")); toast("Log copied"); } catch (e) { toastError(e); }
        } }, svg(I.copy), "Copy"),
        h("button.btn.small", { onclick: () => call("open_folder", { instance: inst.id, sub: "logs" }).catch(toastError) }, svg(I.folder), "Log files")),
      consoleEl);
    const lines = await call("get_log", { id: inst.id });
    if (!consoleEl) return;
    if (!lines.length) consoleEl.append(h("div.app-line", "[Aurora] Nothing yet. Press Launch and the game's output appears here."));
    consoleEl.append(...lines.map(lineEl));
    consoleEl.scrollTop = consoleEl.scrollHeight;
  }

  function appendLog(line) {
    if (!consoleEl) return;
    const atBottom = consoleEl.scrollHeight - consoleEl.scrollTop - consoleEl.clientHeight < 40;
    consoleEl.append(lineEl(line));
    while (consoleEl.childElementCount > 3000) consoleEl.firstChild.remove();
    if (atBottom) consoleEl.scrollTop = consoleEl.scrollHeight;
  }

  // ---------- settings ----------

  async function drawSettings() {
    const draft = structuredClone(stripView(inst));
    const st = draft.settings;
    const g = S.settings.java;
    const maxMem = Math.max(2048, Math.floor((S.sys?.total_memory_mb || 8192) / 256) * 256);

    const name = h("input.input", { value: draft.name, maxlength: 60, oninput: (e) => (draft.name = e.target.value) });
    const groupList = "inst-groups";
    const group = h("input.input", { list: groupList, value: draft.group || "", placeholder: "No group", oninput: (e) => (draft.group = e.target.value.trim() || null) });

    let customIcon = inst.icon.type === "custom";
    const iconArea = h("div.field");
    const drawIcon = () => iconArea.replaceChildren(
      h("label", "Icon"),
      iconPicker(customIcon ? null : draft.icon.name, (n) => { draft.icon = { type: "preset", name: n }; customIcon = false; }),
      h("div.row", h("button.btn.small", { onclick: async () => {
        const file = await dialog.open({ multiple: false, filters: [{ name: "Image", extensions: ["png", "jpg", "jpeg", "gif", "webp"] }] });
        if (!file) return;
        try {
          const v = await call("set_instance_icon", { id: inst.id, path: file });
          draft.icon = v.icon;
          await reloadInst();
          toast("Icon updated");
        } catch (e) { toastError(e); }
      } }, svg(I.upload), "Use an image"), customIcon ? h("span.small.muted", "Using a custom image. Pick an icon above to switch back.") : null));
    drawIcon();

    const artArea = h("div.field");
    const drawArtField = () => artArea.replaceChildren(
      h("label", "Banner art"),
      h("div.art-preview", { style: { backgroundImage: `url("${artFor(inst)}")` } }),
      h("div.row",
        h("button.btn.small", { onclick: async () => {
          const file = await dialog.open({ multiple: false, filters: [{ name: "Image", extensions: ["png", "jpg", "jpeg", "gif", "webp"] }] });
          if (!file) return;
          try { await call("set_instance_art", { id: inst.id, path: file }); await reloadInst(); drawArtField(); toast("Banner updated"); } catch (e) { toastError(e); }
        } }, svg(I.image), inst.art_url ? "Change image" : "Use an image"),
        inst.art_url ? h("button.btn.small.ghost", { onclick: async () => {
          try { await call("set_instance_art", { id: inst.id, path: null }); await reloadInst(); drawArtField(); } catch (e) { toastError(e); }
        } }, "Use generated art") : h("span.small.muted", "Generated from this instance's icon. Pick a different icon for a different scene.")));
    drawArtField();

    // Memory
    const memOverride = st.min_memory_mb != null || st.max_memory_mb != null;
    const minR = h("input", { type: "range", min: 256, max: maxMem, step: 256, value: st.min_memory_mb ?? g.min_memory_mb });
    const maxR = h("input", { type: "range", min: 512, max: maxMem, step: 256, value: st.max_memory_mb ?? g.max_memory_mb });
    const memLabel = h("span.display");
    const memBox = h("div.form");
    const syncMem = () => {
      if (+minR.value > +maxR.value) minR.value = maxR.value;
      memLabel.textContent = `${(+minR.value / 1024).toFixed(1)} GB to ${(+maxR.value / 1024).toFixed(1)} GB`;
      if (!memBox.hidden) { st.min_memory_mb = +minR.value; st.max_memory_mb = +maxR.value; }
    };
    minR.oninput = maxR.oninput = syncMem;
    memBox.append(h("div.row", h("span.label", "Allocated"), memLabel), h("div.field", h("label", "Minimum"), minR), h("div.field", h("label", "Maximum"), maxR),
      h("p.hint", `This computer has ${((S.sys?.total_memory_mb || 0) / 1024).toFixed(1)} GB. Most modpacks run well with 4 to 8 GB.`));
    memBox.hidden = !memOverride;
    syncMem();

    // Java
    const javaOverride = !!st.java_path;
    const javaPath = h("input.input", { value: st.java_path || "", placeholder: "Path to java or javaw.exe", oninput: (e) => (st.java_path = e.target.value || null) });
    const javaList = h("div.version-list");
    const javaBox = h("div.form",
      h("div.row", h("div.grow", javaPath),
        h("button.btn", { onclick: async () => { const f = await dialog.open({ multiple: false }); if (f) { javaPath.value = f; st.java_path = f; } } }, "Browse"),
        h("button.btn", { onclick: findJava }, "Find installed")),
      javaList);
    javaBox.hidden = !javaOverride;
    async function findJava() {
      javaList.replaceChildren(h("div.row", h("div.spin"), h("span.muted", "Looking for Java…")));
      const found = await call("detect_java");
      javaList.replaceChildren(...(found.length ? found.map((j) =>
        h("div.version-row", h("span.display", `Java ${j.major}`), h("span.small.muted.grow", j.path),
          h("button.btn.small", { onclick: () => { javaPath.value = j.path; st.java_path = j.path; } }, "Use"))) : [h("p.muted", "No Java installs found.")]));
    }

    const jvm = h("textarea.input", { rows: 3, placeholder: g.jvm_args || "e.g. -XX:+UseG1GC", oninput: (e) => (st.jvm_args = e.target.value.trim() ? e.target.value : null) }, st.jvm_args || "");
    const gameArgs = h("textarea.input", { rows: 2, placeholder: "e.g. --quickPlayMultiplayer play.example.net", oninput: (e) => (st.game_args = e.target.value.trim() ? e.target.value : null) }, st.game_args || "");
    const width = h("input.input", { type: "number", min: 320, max: 7680, placeholder: "854", value: st.width ?? "", oninput: (e) => (st.width = e.target.value ? +e.target.value : null) });
    const height = h("input.input", { type: "number", min: 240, max: 4320, placeholder: "480", value: st.height ?? "", oninput: (e) => (st.height = e.target.value ? +e.target.value : null) });

    // Version
    const mcSel = h("select.input", h("option", { value: draft.mc_version }, draft.mc_version));
    const loaderSel = h("select.input", h("option", { value: draft.loader.version || "" }, draft.loader.version || "Vanilla"));
    call("list_versions", { snapshots: S.settings.launcher.show_snapshots || /w|pre|rc/.test(draft.mc_version) }).then((vs) => {
      mcSel.replaceChildren(...vs.map((v) => h("option", { value: v.id, selected: v.id === draft.mc_version }, v.id)));
    }).catch(() => {});
    const loadLoaders = async () => {
      if (draft.loader.type === "vanilla") return;
      try {
        const ls = await call("fabric_loaders", { mc: mcSel.value, flavorName: draft.loader.type });
        loaderSel.replaceChildren(...ls.slice(0, 40).map((l) => h("option", { value: l.version, selected: l.version === draft.loader.version }, l.stable ? `${l.version}` : `${l.version} (beta)`)));
        if (!ls.some((l) => l.version === draft.loader.version) && ls[0]) { loaderSel.value = (ls.find((l) => l.stable) || ls[0]).version; draft.loader.version = loaderSel.value; }
      } catch {}
    };
    mcSel.onchange = () => { draft.mc_version = mcSel.value; loadLoaders(); };
    loaderSel.onchange = () => (draft.loader.version = loaderSel.value);
    loadLoaders();

    function clientSection() {
      const box = h("section.form-section");
      const draw = () => {
        const ok = clientSupported(draft.mc_version, draft.loader.type);
        const info = S.clientInfo;
        const bundled = draft.loader.type === "legacyfabric" ? info?.legacy_bundled
          : draft.mc_version === "1.21.11" ? info?.v121_bundled : info?.modern_bundled;
        box.replaceChildren(
          h("div.client-head", h("img", { src: "logo.png", alt: "" }),
            h("div.grow", h("h2", "Aurora Client"),
              h("p.small.muted", ok ? "HUD widgets, Aurora menus, zoom, fullbright and toggle sprint. Press Right Shift in game."
                : "Available on Minecraft 26.4 and 1.21.11 with Fabric, and 1.8.9 with Legacy Fabric.")),
            ok ? switchEl(draft.aurora_client, (v) => { draft.aurora_client = v; draw(); }, "Use Aurora Client") : null),
          ok && draft.aurora_client && !bundled ? h("p.hint", { style: { color: "var(--danger)" } },
            "This launcher build doesn't include the Aurora Client mod yet. The curated mods still install; see the README to build the mod.") : null,
          ok && draft.aurora_client && draft.loader.type === "fabric"
            ? h("div.field", h("label", "Curated mods to keep installed and updated"), categoryChips(draft.pack_categories || [], (c) => (draft.pack_categories = c)))
            : null);
      };
      draw();
      return box;
    }

    const save = h("button.btn.primary", { onclick: async () => {
      try {
        await call("update_instance", { instance: draft });
        await reloadInst();
        toast("Instance settings saved");
      } catch (e) { toastError(e); }
    } }, "Save changes");

    panel.replaceChildren(h("div.form",
      h("section.form-section", h("h2", "General"),
        h("div.two", h("div.field", h("label", "Name"), name),
          h("div.field", h("label", "Group"), group, h("datalist", { id: groupList }, groups().map((x) => h("option", { value: x }))))),
        iconArea,
        artArea),
      h("section.form-section", h("h2", "Version"),
        h("div.two", h("div.field", h("label", "Minecraft"), mcSel),
          draft.loader.type !== "vanilla" ? h("div.field", h("label", `${LOADER_NAMES[draft.loader.type] || "Fabric"} version`), loaderSel) : null),
        h("p.hint", "Changing the Minecraft version can break mods and worlds. Back up first.")),
      clientSection(),
      h("section.form-section", h("h2", "Memory"),
        h("div.setting", h("div.text", h("strong", "Use custom memory"), h("span.small.muted", `Default is ${(g.max_memory_mb / 1024).toFixed(1)} GB, set in Settings.`)),
          switchEl(memOverride, (v) => { memBox.hidden = !v; if (v) syncMem(); else { st.min_memory_mb = null; st.max_memory_mb = null; } }, "Use custom memory")),
        memBox),
      h("section.form-section", h("h2", "Java"),
        h("div.setting", h("div.text", h("strong", "Use a specific Java"), h("span.small.muted", "Off: Aurora downloads the Java version Minecraft asks for.")),
          switchEl(javaOverride, (v) => { javaBox.hidden = !v; if (!v) st.java_path = null; else st.java_path = javaPath.value || null; }, "Use a specific Java")),
        javaBox,
        h("div.field", h("label", "JVM arguments"), jvm, h("p.hint", "Leave empty to use the defaults from Settings.")),
        h("div.field", h("label", "Game arguments"), gameArgs)),
      h("section.form-section", h("h2", "Window"),
        h("div.two", h("div.field", h("label", "Width"), width), h("div.field", h("label", "Height"), height)),
        h("div.setting", h("div.text", h("strong", "Start in fullscreen")), switchEl(st.fullscreen, (v) => (st.fullscreen = v), "Start in fullscreen"))),
      h("div.row", save),
      backupsSection(),
      maintenanceSection()));
  }

  // ---------- backups and repair ----------

  function backupsSection() {
    const list = h("div.backup-list");
    const box = h("section.form-section", h("h2", "Settings backups"),
      h("p.hint", "Backups hold mod settings (the config folder), video and control options, and the server list. Mods and worlds aren't included. Aurora also makes one automatically each day you play."),
      list,
      h("div.row", h("button.btn.small", { onclick: async () => {
        try { await call("create_backup", { id: inst.id }); toast("Settings backed up"); load(); } catch (e) { toastError(e); }
      } }, svg(I.download), "Back up now")));
    async function load() {
      let items = [];
      try { items = await call("list_backups", { id: inst.id }); } catch (e) { toastError(e); }
      list.replaceChildren(...(items.length ? items.map((b) => h("div.backup-row",
        h("div", h("strong", new Date(b.created * 1000).toLocaleString()), h("span.small.muted", `${b.automatic ? "Automatic" : "Manual"}  /  ${fmtBytes(b.size)}`)),
        h("div.row",
          h("button.btn.small", { onclick: async () => {
            if (inst.running) return toast("Close Minecraft before restoring settings.", "error");
            if (!(await confirmDialog("Restore these settings?", "Settings in this backup replace the current ones. Your current settings are backed up first, so you can undo this.", "Restore", false))) return;
            try { await call("restore_backup", { id: inst.id, file: b.file }); toast("Settings restored"); load(); } catch (e) { toastError(e); }
          } }, "Restore"),
          h("button.btn.small.ghost.icon.danger", { "aria-label": "Delete backup", title: "Delete", onclick: async () => {
            if (!(await confirmDialog("Delete this backup?", "It can't be recovered."))) return;
            try { await call("delete_backup", { id: inst.id, file: b.file }); load(); } catch (e) { toastError(e); }
          } }, svg(I.trash)))))
        : [h("p.small.muted", "No backups yet.")]));
    }
    load();
    return box;
  }

  function maintenanceSection() {
    return h("section.form-section", h("h2", "Repair"),
      h("div.setting",
        h("div.text", h("strong", "Repair instance"), h("span.small.muted", "Checks every game file and downloads again anything missing or damaged. Your worlds, mods and settings stay as they are.")),
        h("button.btn.small", { onclick: async (e) => {
          if (inst.running) return toast("Close Minecraft before repairing this instance.", "error");
          const b = e.currentTarget; b.disabled = true;
          try { await call("repair_instance", { id: inst.id }); toast("Repair finished. Everything checks out."); }
          catch (err) { toastError(err); }
          finally { b.disabled = false; }
        } }, "Repair")));
  }

  async function reloadInst() {
    await refreshInstances();
    inst = S.instances.find((i) => i.id === route.id) || inst;
    drawHead();
  }

  drawHead();
  drawTabs();
  drawPanel();

  return {
    onEvent(name, p) {
      if (name === "game-log" && p.id === inst.id) appendLog(p.line);
      if (name === "content-changed" && CONTENT[tab]) panel.reload?.();
      if (["instances", "launching", "game-started", "game-exit"].includes(name)) {
        inst = S.instances.find((i) => i.id === route.id) || inst;
        drawHead();
        if (name === "game-started" && p?.id === inst.id && tab !== "logs") { tab = "logs"; drawTabs(); drawPanel(); }
      }
    },
    destroy() { instanceState.id = null; },
  };
});
