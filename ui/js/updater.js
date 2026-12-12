// Launcher updates: a card in the corner when a new version is out, installed on request.

import { call, h, listen, modal, toast, toastError, fmtBytes, svg } from "./lib.js";
import { I } from "./icons.js";
import { S } from "./store.js";

let card = null;
let busy = false;

/** Checks GitHub for a newer launcher. `manual` shows the result even when there's nothing new. */
export async function checkForUpdate(manual = false) {
  let info;
  try {
    info = await call("check_launcher_update");
  } catch (e) {
    if (manual) toastError(e);
    return null;
  }
  if (info) showCard(info);
  else if (manual) toast(`You're on the newest version (${S.sys?.version || ""}).`);
  return info;
}

function showCard(info) {
  card?.remove();
  const bar = h("div.bar", h("i"));
  const status = h("span.small.muted", `You have ${info.current}.`);
  const updateBtn = h("button.btn.primary.small", { onclick: install }, "Update and restart");
  const laterBtn = h("button.btn.ghost.small", { onclick: () => card.remove() }, "Later");
  const notesBtn = info.notes ? h("button.btn.ghost.small", { onclick: () => showNotes(info) }, "What's new") : null;
  bar.hidden = true;

  card = h("div.update-card", { role: "status" },
    h("div.update-head", h("span.update-icon", svg(I.download)),
      h("div", h("strong", `Aurora Launcher ${info.version} is out`), status)),
    bar,
    h("div.row", updateBtn, notesBtn, laterBtn));
  document.body.append(card);

  async function install() {
    if (busy) return;
    if (S.instances?.some((i) => i.running)) {
      toast("Close Minecraft before updating the launcher.", "error");
      return;
    }
    busy = true;
    updateBtn.disabled = laterBtn.disabled = true;
    bar.hidden = false;
    bar.classList.add("indeterminate");
    status.textContent = "Downloading…";
    const stop = await listen("update-progress", (p) => {
      if (!p.total) return;
      bar.classList.remove("indeterminate");
      bar.firstChild.style.width = `${Math.min(100, (p.downloaded / p.total) * 100)}%`;
      status.textContent = `Downloading… ${fmtBytes(p.downloaded)} of ${fmtBytes(p.total)}`;
    });
    try {
      await call("install_launcher_update");
      status.textContent = "Installing. The launcher will restart.";
    } catch (e) {
      busy = false;
      updateBtn.disabled = laterBtn.disabled = false;
      bar.hidden = true;
      status.replaceChildren(
        "The update didn't install. ",
        h("a", { href: "#", onclick: (ev) => { ev.preventDefault(); call("open_url", { url: info.url }); } }, "Download it from GitHub"),
        ".");
      toastError(e);
    } finally {
      stop?.();
    }
  }
}

function showNotes(info) {
  modal({
    title: `What's new in ${info.version}`,
    wide: true,
    body: h("div.release-notes", info.notes),
    actions: [h("button.btn.ghost", { onclick: () => call("open_url", { url: info.url }) }, svg(I.external), "Open on GitHub")],
  });
}
