// Settings: appearance, Java and memory, Microsoft sign-in, launcher behavior.

import { call, h, svg, toast, toastError, dialog, switchEl } from "./lib.js";
import { I } from "./icons.js";
import { S, register } from "./store.js";
import { applyTheme, ACCENTS, PRESETS } from "./theme.js";
import { checkForUpdate } from "./updater.js";

let saveTimer = null;
function persist() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(async () => {
    try { S.settings = await call("save_settings", { settings: S.settings }); } catch (e) { toastError(e); }
  }, 250);
}

const SECTIONS = [
  ["appearance", "Appearance", I.palette],
  ["java", "Java and memory", I.cpu],
  ["accounts", "Microsoft sign-in", I.user],
  ["client", "Aurora Client", I.star],
  ["launcher", "Launcher", I.rocket],
  ["about", "About", I.info],
];

let section = "appearance";

register("settings", (main) => {
  const s = S.settings;
  const page = h("div.page");
  const content = h("div.form");
  const nav = h("nav.side-nav", { "aria-label": "Settings sections" });
  let query = "";
  const search = h("input.input.settings-search", { type: "search", placeholder: "Search settings", "aria-label": "Search settings",
    oninput: (e) => { query = e.target.value.trim().toLowerCase(); drawNav(); drawSection(); } });
  main.append(page);
  page.append(
    h("div.page-head", h("div", h("h1", "Settings"), h("p.muted", "Changes save as you make them.")), search),
    h("div.settings-layout", nav, content));

  const FNS = () => ({ appearance, java, accounts, client, launcher, about });

  function drawNav() {
    nav.replaceChildren(...SECTIONS.map(([id, label, icon]) =>
      h("button", { "aria-current": String(!query && id === section), onclick: () => { section = id; query = ""; search.value = ""; drawNav(); drawSection(); } }, svg(icon), label)));
  }

  function drawSection() {
    if (!query) {
      content.replaceChildren(...FNS()[section]());
      return;
    }
    // Searching: every section, showing only the settings that match.
    const found = [];
    for (const [id, label] of SECTIONS) {
      for (const sec of FNS()[id]()) {
        if (filterSection(sec, label)) found.push(sec);
      }
    }
    content.replaceChildren(...(found.length ? found : [h("div.empty", h("strong", "No settings match"), h("p.muted", "Try another word, like \"memory\" or \"theme\"."))]));
  }

  /** Hides the rows of a section that don't match the search; false if nothing matches. */
  function filterSection(sec, sectionLabel) {
    const heading = sec.querySelector("h2");
    const headText = `${sectionLabel} ${heading?.textContent || ""}`.toLowerCase();
    if (headText.includes(query)) {
      if (heading) heading.textContent = `${sectionLabel}: ${heading.textContent}`;
      return true;
    }
    let any = false;
    for (const row of [...sec.children]) {
      if (row === heading) continue;
      const hit = row.textContent.toLowerCase().includes(query) || [...row.querySelectorAll("[aria-label],[placeholder]")]
        .some((el) => (el.getAttribute("aria-label") || el.getAttribute("placeholder") || "").toLowerCase().includes(query));
      row.hidden = !hit;
      any ||= hit;
    }
    if (any && heading) heading.textContent = `${sectionLabel}: ${heading.textContent}`;
    else if (any) sec.prepend(h("h2", sectionLabel));
    return any;
  }

  // ---------- helpers ----------

  const setting = (title, desc, control) =>
    h("div.setting", h("div.text", h("strong", title), desc ? h("span.small.muted", desc) : null), control);

  function slider(value, min, max, step, onInput, fmt) {
    const out = h("span.small.muted", { style: { minWidth: "56px", textAlign: "right" } }, fmt(value));
    const r = h("input", { type: "range", min, max, step, value, style: { width: "220px" }, oninput: (e) => { out.textContent = fmt(+e.target.value); onInput(+e.target.value); } });
    return h("div.row", r, out);
  }

  function seg(options, value, onPick) {
    const el = h("div.seg");
    const draw = (v) => el.replaceChildren(...options.map(([k, l]) => h("button", { "aria-pressed": String(k === v), onclick: () => { onPick(k); draw(k); } }, l)));
    draw(value);
    return el;
  }

  // ---------- sections ----------

  function appearance() {
    const t = s.theme;
    const changed = () => { applyTheme(t); persist(); };

    const presets = h("div.presets");
    const drawPresets = () => presets.replaceChildren(...PRESETS.map(([id, name, cols]) =>
      h("button.preset", { "aria-pressed": String(t.preset === id), onclick: () => { t.preset = id; drawPresets(); changed(); } },
        h("div.swatch-row", cols.map((c) => h("i", { style: { background: c } })), h("i", { style: { background: t.accent } })),
        h("span", name))));
    drawPresets();

    const custom = h("input", { type: "color", value: t.accent, "aria-label": "Custom accent color", oninput: (e) => { t.accent = e.target.value; drawSwatches(); drawPresets(); changed(); } });
    const swatches = h("div.swatches");
    const drawSwatches = () => swatches.replaceChildren(...ACCENTS.map(([name, hex]) =>
      h("button.swatch", { title: name, "aria-label": name, "aria-pressed": String(hex.toLowerCase() === t.accent.toLowerCase()), style: { background: hex },
        onclick: () => { t.accent = hex; custom.value = hex; drawSwatches(); drawPresets(); changed(); } })), custom);
    drawSwatches();

    const bgPreview = h("div.bg-preview");
    const bgButtons = h("div.row");
    async function drawBg() {
      bgPreview.style.backgroundImage = S.bgUrl ? `url("${S.bgUrl}")` : "none";
      bgPreview.textContent = S.bgUrl ? "" : "Using instance art";
      bgButtons.replaceChildren(
        h("button.btn.small", { onclick: async () => {
          const f = await dialog.open({ multiple: false, filters: [{ name: "Image", extensions: ["png", "jpg", "jpeg", "gif", "webp"] }] });
          if (!f) return;
          try { S.settings = await call("set_background", { path: f }); Object.assign(t, S.settings.theme); await applyTheme(t); drawBg(); } catch (e) { toastError(e); }
        } }, svg(I.image), t.background ? "Change image" : "Choose image"),
        t.background ? h("button.btn.small.ghost", { onclick: async () => {
          S.settings = await call("clear_background"); Object.assign(t, S.settings.theme); await applyTheme(t); drawBg();
        } }, "Use instance art") : null);
    }
    drawBg();

    const fontInput = h("input.input", { placeholder: "Any installed font", value: ["display", "system"].includes(t.font) ? "" : t.font,
      style: { width: "200px" }, onchange: (e) => { t.font = e.target.value.trim() || "display"; changed(); } });

    const css = h("textarea.input", { rows: 9, spellcheck: "false", placeholder: ":root {\n  --page: #0d1117;\n  --radius: 4px;\n}\n.hero h1 { font-size: 72px; }",
      oninput: (e) => { t.custom_css = e.target.value; changed(); } }, t.custom_css);

    return [
      h("section.form-section", h("h2", "Theme"),
        presets,
        setting("Moving stars", "Stars drift with your mouse, twinkle, and sometimes shoot across. Off: a still starfield.",
          switchEl(t.moving_stars !== false, (v) => { t.moving_stars = v; changed(); }, "Moving stars")),
        setting("Mode", null, seg([["dark", "Dark"], ["light", "Light"], ["system", "System"]], t.mode, (v) => { t.mode = v; changed(); })),
        h("div.field", h("label", "Accent color"), swatches)),
      h("section.form-section", h("h2", "Background"),
        h("div.setting", h("div.text", h("strong", "Background image"), h("span.small.muted", "Replaces the instance art behind Home and every page.")), bgPreview),
        bgButtons,
        setting("Show art on every page", "Off: only Home shows art.", switchEl(t.art_on_pages, (v) => { t.art_on_pages = v; changed(); }, "Show art on every page")),
        setting("Dimming", "Higher keeps text easier to read.", slider(t.background_dim, 0, 90, 5, (v) => { t.background_dim = v; changed(); }, (v) => `${v}%`)),
        setting("Blur", null, slider(t.background_blur, 0, 30, 1, (v) => { t.background_blur = v; changed(); }, (v) => `${v} px`))),
      h("section.form-section", h("h2", "Interface"),
        setting("Corner roundness", "0 gives square corners.", slider(t.radius, 0, 20, 1, (v) => { t.radius = v; changed(); }, (v) => `${v} px`)),
        setting("Compact layout", "Smaller cards and spacing.", switchEl(t.compact, (v) => { t.compact = v; changed(); }, "Compact layout")),
        setting("Block bevels", "Raised, block-like edges on icons and buttons.", switchEl(t.bevels, (v) => { t.bevels = v; changed(); }, "Block bevels")),
        setting("Font", "Aurora's own fonts, your system font, or any installed font.",
          h("div.row", seg([["display", "Aurora"], ["system", "System"]], ["display", "system"].includes(t.font) ? t.font : "", (v) => { t.font = v; fontInput.value = ""; changed(); }), fontInput))),
      h("section.form-section", h("h2", "Custom CSS"),
        css,
        h("p.hint", "Applied on top of the built-in styles. Colors and sizes are CSS variables on :root: --page, --card, --component, --border, --text, --muted, --accent, --radius, --font."),
        h("div.row", h("button.btn.small.ghost", { onclick: () => {
          Object.assign(t, { preset: "space", mode: "dark", accent: "#7c8bff", moving_stars: true, background_dim: 20, background_blur: 0, radius: 10, font: "display", bevels: false, compact: false, art_on_pages: true, custom_css: "" });
          changed(); toast("Appearance reset"); drawSection();
        } }, "Reset appearance"))),
    ];
  }

  function java() {
    const j = s.java;
    const maxMem = Math.max(2048, Math.floor((S.sys?.total_memory_mb || 8192) / 256) * 256);
    const memOut = h("span", { style: { fontWeight: 600 } });
    const sync = () => (memOut.textContent = `${(j.min_memory_mb / 1024).toFixed(1)} GB to ${(j.max_memory_mb / 1024).toFixed(1)} GB`);
    sync();
    const minR = h("input", { type: "range", min: 256, max: maxMem, step: 256, value: j.min_memory_mb, oninput: (e) => { j.min_memory_mb = Math.min(+e.target.value, j.max_memory_mb); sync(); persist(); } });
    const maxR = h("input", { type: "range", min: 512, max: maxMem, step: 256, value: j.max_memory_mb, oninput: (e) => { j.max_memory_mb = +e.target.value; if (j.min_memory_mb > j.max_memory_mb) { j.min_memory_mb = j.max_memory_mb; minR.value = j.max_memory_mb; } sync(); persist(); } });
    const javaPath = h("input.input", { value: j.java_path || "", placeholder: "Automatic (recommended)", oninput: (e) => { j.java_path = e.target.value.trim() || null; persist(); } });
    const found = h("div.version-list");
    return [
      h("section.form-section", h("h2", "Memory"),
        h("p.muted.small", "Default for every instance. Each instance can override it in its own settings."),
        h("div.row", h("span.label", "Allocated"), memOut),
        h("div.field", h("label", "Minimum"), minR),
        h("div.field", h("label", "Maximum"), maxR),
        h("p.hint", `This computer has ${((S.sys?.total_memory_mb || 0) / 1024).toFixed(1)} GB of memory.`)),
      h("section.form-section", h("h2", "Java"),
        h("div.row", h("div.grow", javaPath), h("button.btn", { onclick: async () => {
          found.replaceChildren(h("div.row", h("div.spin"), h("span.muted", "Looking for Java…")));
          const list = await call("detect_java");
          found.replaceChildren(...(list.length ? list.map((x) => h("div.version-row", h("strong", `Java ${x.major}`), h("span.small.muted.grow", x.path),
            h("button.btn.small", { onclick: () => { javaPath.value = x.path; j.java_path = x.path; persist(); } }, "Use"))) : [h("p.muted", "No Java installs found.")]));
        } }, "Find installed")),
        h("p.hint", "Leave empty and Aurora downloads the exact Java version each Minecraft version needs."),
        found,
        h("div.field", h("label", "Default JVM arguments"),
          h("textarea.input", { rows: 3, placeholder: "-XX:+UseG1GC -XX:+ParallelRefProcEnabled", oninput: (e) => { j.jvm_args = e.target.value; persist(); } }, j.jvm_args))),
    ];
  }

  function accounts() {
    const l = s.launcher;
    return [
      h("section.form-section", h("h2", "Microsoft sign-in"),
        h("div.field", h("label", "Azure application (client) ID"),
          h("input.input", { value: l.azure_client_id, placeholder: "00000000-0000-0000-0000-000000000000", spellcheck: "false", oninput: (e) => { l.azure_client_id = e.target.value.trim(); persist(); } }),
          h("p.hint", "Aurora signs in through your own Azure app registration. The README has step-by-step instructions, including Mojang's approval step for new apps."))),
    ];
  }

  function client() {
    const preview = h("div.cape-preview", { role: "img", "aria-label": "Custom cape preview" });
    const buttons = h("div.row");
    let url = null;
    function draw() {
      preview.style.backgroundImage = url ? `url("${url}")` : "none";
      preview.textContent = url ? "" : "None";
      buttons.replaceChildren(
        h("button.btn.small", { onclick: async () => {
          const f = await dialog.open({ multiple: false, filters: [{ name: "PNG image", extensions: ["png"] }] });
          if (!f) return;
          try { url = await call("set_cape", { path: f }); draw(); toast("Custom cape saved. Pick Custom on the Cape tab in game."); } catch (e) { toastError(e); }
        } }, svg(I.image), url ? "Change image" : "Choose image"),
        url ? h("button.btn.small.ghost", { onclick: async () => {
          try { url = await call("set_cape", { path: null }); draw(); } catch (e) { toastError(e); }
        } }, "Remove") : null);
    }
    call("cape_info").then((u) => { url = u; draw(); }).catch(toastError);
    draw();
    return [
      h("section.form-section", h("h2", "Cape"),
        h("div.setting",
          h("div.text", h("strong", "Custom cape"),
            h("span.small.muted", "A PNG in the standard 64x32 cape layout (HD sizes like 128x64 work too). In game, open Aurora settings (Right Shift), go to Cape and pick Custom. Only you can see it.")),
          preview),
        buttons),
    ];
  }

  function launcher() {
    const l = s.launcher;
    return [
      h("section.form-section", h("h2", "Launcher"),
        setting("When a game starts", null, seg([["keep", "Stay open"], ["minimize", "Minimize"], ["close", "Hide until it closes"]], l.after_launch, (v) => { l.after_launch = v; persist(); })),
        setting("Check for updates", "Look for a new launcher version when it opens. Aurora Client updates itself before each launch either way.",
          switchEl(l.check_updates, (v) => { l.check_updates = v; persist(); }, "Check for updates")),
        setting("Show snapshots", "Include snapshot versions when creating instances.", switchEl(l.show_snapshots, (v) => { l.show_snapshots = v; persist(); }, "Show snapshots")),
        setting("Parallel downloads", "Lower this on slow or unstable connections.", slider(l.concurrent_downloads, 1, 32, 1, (v) => { l.concurrent_downloads = v; persist(); }, (v) => String(v)))),
      h("section.form-section", h("h2", "CurseForge"),
        h("div.field", h("label", "CurseForge API key"),
          h("input.input", { type: "password", value: l.curseforge_api_key || "", placeholder: "Paste your key", autocomplete: "off", style: { maxWidth: "420px" },
            oninput: (e) => { l.curseforge_api_key = e.target.value.trim(); persist(); } }),
          h("p.hint", "Lets you browse and install from CurseForge and import CurseForge modpacks. Get a free key at console.curseforge.com (sign in, then API keys). Modrinth works without one."))),
      h("section.form-section", h("h2", "Discord"),
        setting("Show what you're playing", "Your Discord profile shows the instance you're playing and for how long. Needs the Discord app open.",
          switchEl(l.discord_presence, (v) => { l.discord_presence = v; persist(); }, "Show what you're playing on Discord")),
        h("div.field", h("label", "Discord application ID"),
          h("input.input", { value: l.discord_app_id || "", placeholder: "e.g. 1316800000000000000", inputmode: "numeric", style: { maxWidth: "320px" },
            oninput: (e) => { l.discord_app_id = e.target.value.replace(/[^0-9]/g, ""); persist(); } }),
          h("p.hint", "Discord shows the name and image of this application. Create one free at discord.com/developers/applications, name it \"Aurora Launcher\", and upload an image called \"aurora\" under Rich Presence art."))),
    ];
  }

  function about() {
    return [
      h("section.form-section",
        h("div.row", h("img", { src: "logo.png", alt: "", style: { width: "56px", height: "56px", borderRadius: "14px" } }),
          h("div", h("h2", "Aurora Launcher"), h("p.muted", `Version ${S.sys?.version || ""}`))),
        h("p.muted.small", `Data folder: ${S.sys?.data_dir || ""}`),
        h("div.row",
          h("button.btn", { onclick: async (e) => {
            const b = e.currentTarget; b.disabled = true; b.lastChild.textContent = "Checking…";
            await checkForUpdate(true);
            b.disabled = false; b.lastChild.textContent = "Check for updates";
          } }, svg(I.download), h("span", "Check for updates")),
          h("button.btn", { onclick: () => call("open_folder", {}).catch(toastError) }, svg(I.folder), "Open data folder"))),
    ];
  }

  drawNav();
  drawSection();
});
