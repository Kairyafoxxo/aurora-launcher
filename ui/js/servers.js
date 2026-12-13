// Servers: your favorites and every server saved in your instances, with live status.

import { call, h, svg, modal, toast, toastError, fmtNum } from "./lib.js";
import { I, pixelSvg } from "./icons.js";
import { S, register, play, activeInstance } from "./store.js";

const statusCache = new Map(); // address -> { at, status | error }

register("servers", (main) => {
  const page = h("div.page");
  const list = h("div.server-list");
  main.append(page);
  page.append(
    h("div.page-head",
      h("div", h("h1", "Servers"), h("p.muted", "Your favorites and the servers saved in your instances. Join one to launch straight into it.")),
      h("div.row",
        h("button.btn", { onclick: () => load(true) }, "Refresh"),
        h("button.btn.primary", { onclick: addDialog }, svg(I.plus), "Add server"))),
    list);

  async function load(force = false) {
    let items = [];
    try { items = await call("list_servers"); } catch (e) { toastError(e); }
    if (!items.length) {
      list.replaceChildren(h("div.empty",
        h("strong", "No servers yet"),
        h("p.muted", "Add a server you play on, or add servers in Minecraft's multiplayer list and they'll show up here."),
        h("button.btn.primary", { onclick: addDialog }, svg(I.plus), "Add server")));
      return;
    }
    list.replaceChildren(...items.map((s) => card(s, force)));
  }

  function card(s, force) {
    const icon = h("div.server-icon", s.icon ? h("img", { src: s.icon, alt: "" }) : svg(pixelSvg("grass")));
    const motd = h("p.server-motd.muted", "Checking…");
    const meta = h("div.server-meta");
    const pick = instancePicker(s);
    const el = h("article.server-card",
      icon,
      h("div.server-main",
        h("div.server-title", h("strong", s.name), h("span.small.muted", s.address)),
        motd,
        meta),
      h("div.server-actions",
        pick,
        h("button.btn.primary.small", { onclick: () => {
          const id = pick.value;
          if (!id) return toast("Create an instance first.", "error");
          play(id, s.address);
        } }, svg(I.play), "Join"),
        h("button.btn.small.ghost.icon" + (s.favorite ? ".fav" : ""), {
          "aria-label": s.favorite ? "Remove from favorites" : "Add to favorites",
          title: s.favorite ? "Remove from favorites" : "Add to favorites",
          onclick: async () => {
            try {
              if (s.favorite) await call("remove_favorite_server", { address: s.address });
              else await call("add_favorite_server", { name: s.name, address: s.address });
              load();
            } catch (e) { toastError(e); }
          } }, svg(I.star))));
    status(s.address, force).then((r) => {
      if (r.error) {
        motd.textContent = r.error;
        meta.replaceChildren(h("span.badge.off", "Offline"));
        return;
      }
      const st = r.status;
      if (st.icon && !s.icon) icon.replaceChildren(h("img", { src: st.icon, alt: "" }));
      motd.textContent = st.motd || "No message";
      meta.replaceChildren(
        h("span.badge.on", `${fmtNum(st.online)} / ${fmtNum(st.max)} online`),
        h("span.small.muted", `${st.ping_ms} ms`),
        st.version ? h("span.small.muted", st.version) : null);
    });
    return el;
  }

  /** Instances to join with; ones that already list this server come first. */
  function instancePicker(s) {
    const sel = h("select.input.small", { "aria-label": "Instance to join with" });
    const preferred = S.instances.filter((i) => s.instances.includes(i.id));
    const others = S.instances.filter((i) => !s.instances.includes(i.id));
    const fallback = preferred[0] || activeInstance();
    for (const i of [...preferred, ...others]) {
      sel.append(h("option", { value: i.id, selected: fallback && i.id === fallback.id }, `${i.name} (${i.mc_version})`));
    }
    return sel;
  }

  function addDialog() {
    const name = h("input.input", { placeholder: "My server", maxlength: 60 });
    const address = h("input.input", { placeholder: "play.example.net", maxlength: 255 });
    const m = modal({
      title: "Add server",
      body: h("div.form",
        h("div.field", h("label", "Address"), address, h("p.hint", "Include the port if it isn't 25565, like play.example.net:25570.")),
        h("div.field", h("label", "Name (optional)"), name)),
      actions: [
        h("button.btn.ghost", { onclick: () => m.close() }, "Cancel"),
        h("button.btn.primary", { onclick: async () => {
          try {
            await call("add_favorite_server", { name: name.value, address: address.value });
            m.close();
            load(true);
          } catch (e) { toastError(e); }
        } }, "Add server"),
      ],
    });
    setTimeout(() => address.focus(), 30);
  }

  load();
});

async function status(address, force) {
  const c = statusCache.get(address);
  if (!force && c && Date.now() - c.at < 60_000) return c;
  let r;
  try { r = { at: Date.now(), status: await call("ping_server", { address }) }; }
  catch (e) { r = { at: Date.now(), error: e?.message || String(e) }; }
  statusCache.set(address, r);
  return r;
}
