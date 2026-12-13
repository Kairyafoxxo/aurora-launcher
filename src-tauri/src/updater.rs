//! Launcher self-update from GitHub Releases (signed with the updater key).

use std::sync::Mutex;

use serde::Serialize;
use tauri::{AppHandle, Emitter, State};
use tauri_plugin_updater::{Update, UpdaterExt};

use crate::commands::R;
use crate::state::AppState;
use launcher_core::Error;

/// The update found by the last check, kept so "Update" installs exactly what was shown.
static PENDING: Mutex<Option<Update>> = Mutex::new(None);

#[derive(Serialize)]
pub struct UpdateInfo {
    version: String,
    current: String,
    notes: Option<String>,
    /// Release page, for people who'd rather download it themselves.
    url: String,
}

#[derive(Clone, Serialize)]
struct UpdateProgress {
    downloaded: u64,
    total: Option<u64>,
}

fn err(e: impl std::fmt::Display) -> Error {
    Error::other(e.to_string())
}

/// Checks GitHub for a newer launcher. Returns null when this is the newest.
#[tauri::command]
pub async fn check_launcher_update(app: AppHandle) -> R<Option<UpdateInfo>> {
    // A dev build must never replace itself with the public release.
    if launcher_core::DEV_BUILD {
        return Err(Error::other("Dev builds don't update themselves. Ask for a new dev build instead."));
    }
    let update = app.updater().map_err(err)?.check().await.map_err(|e| {
        Error::other(format!("Couldn't check for updates: {e}"))
    })?;
    let info = update.as_ref().map(|u| UpdateInfo {
        version: u.version.clone(),
        current: u.current_version.clone(),
        notes: u.body.clone(),
        url: format!("https://github.com/{}/releases/latest", launcher_core::client::RELEASES_REPO),
    });
    *PENDING.lock().unwrap() = update;
    Ok(info)
}

/// Downloads and installs the update found by the last check, then restarts.
#[tauri::command]
pub async fn install_launcher_update(app: AppHandle, state: State<'_, AppState>) -> R<()> {
    if launcher_core::DEV_BUILD {
        return Err(Error::other("Dev builds don't update themselves."));
    }
    if !state.running.lock().unwrap().is_empty() {
        return Err(Error::other("Close Minecraft before updating the launcher."));
    }
    let update = PENDING
        .lock()
        .unwrap()
        .clone()
        .ok_or_else(|| Error::other("No update is waiting. Check for updates first."))?;
    let mut downloaded = 0u64;
    let app2 = app.clone();
    update
        .download_and_install(
            move |chunk, total| {
                downloaded += chunk as u64;
                let _ = app2.emit("update-progress", UpdateProgress { downloaded, total });
            },
            || {},
        )
        .await
        .map_err(|e| Error::other(format!("The update couldn't be installed: {e}")))?;
    app.restart();
}
