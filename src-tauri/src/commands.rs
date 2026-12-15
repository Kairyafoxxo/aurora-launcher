//! Everything the UI can ask the Rust side to do.

use std::path::PathBuf;

use launcher_core::accounts::AccountView;
use launcher_core::instances::{self, ContentFile, Icon, Instance, Loader};
use launcher_core::java::{self, FoundJava};
use launcher_core::launch::{self, LaunchOptions};
use launcher_core::modrinth::{self, SearchQuery, SearchResult, Version};
use launcher_core::mrpack::{self, PackSummary};
use launcher_core::settings::{self, Settings};
use launcher_core::{auth, backups, client, content_meta, crash, updates, curseforge, fabric, forge, install, servers, Error, Result};
use serde::Serialize;
use tauri::{AppHandle, Emitter, Manager, State};
use tauri_plugin_opener::OpenerExt;
use tokio::io::{AsyncBufReadExt, BufReader};

use crate::state::{reporter, AppState, Running};

pub type R<T> = std::result::Result<T, Error>;

// ---------- settings & theme ----------

#[tauri::command]
pub fn get_settings(state: State<'_, AppState>) -> Settings {
    state.settings()
}

#[tauri::command]
pub fn save_settings(state: State<'_, AppState>, settings: Settings) -> R<Settings> {
    settings::save(&state.paths, &settings)?;
    crate::discord::configure(&settings.launcher.discord_app_id, settings.launcher.discord_presence);
    *state.settings.lock().unwrap() = settings.clone();
    Ok(settings)
}

/// Copies an image into the theme folder and makes it the background.
#[tauri::command]
pub fn set_background(state: State<'_, AppState>, path: String) -> R<Settings> {
    let src = PathBuf::from(&path);
    let ext = src.extension().and_then(|e| e.to_str()).unwrap_or("").to_ascii_lowercase();
    if !["png", "jpg", "jpeg", "gif", "webp"].contains(&ext.as_str()) {
        return Err(Error::other("Backgrounds must be PNG, JPG, GIF or WebP."));
    }
    if std::fs::metadata(&src)?.len() > 25 * 1024 * 1024 {
        return Err(Error::other("Background images must be under 25 MB."));
    }
    let dir = state.paths.theme_dir();
    std::fs::create_dir_all(&dir)?;
    for e in std::fs::read_dir(&dir)?.flatten() {
        if e.file_name().to_string_lossy().starts_with("background.") {
            let _ = std::fs::remove_file(e.path());
        }
    }
    let name = format!("background.{ext}");
    std::fs::copy(&src, dir.join(&name))?;
    let mut s = state.settings();
    s.theme.background = Some(name);
    save_settings(state, s)
}

#[tauri::command]
pub fn clear_background(state: State<'_, AppState>) -> R<Settings> {
    let mut s = state.settings();
    s.theme.background = None;
    save_settings(state, s)
}

#[tauri::command]
pub fn background_data_url(state: State<'_, AppState>) -> Option<String> {
    let name = state.settings().theme.background?;
    instances::data_url(&state.paths.theme_dir().join(name)).ok()
}

#[derive(Serialize)]
pub struct SystemInfo {
    total_memory_mb: u64,
    data_dir: String,
    os: &'static str,
    version: String,
}

#[tauri::command]
pub fn system_info(app: AppHandle, state: State<'_, AppState>) -> SystemInfo {
    let total = match sysinfo::System::new() {
        Ok(mut sys) => {
            sys.refresh_memory();
            sys.total_memory() / 1024 / 1024
        }
        Err(_) => 8192,
    };
    SystemInfo {
        total_memory_mb: total,
        data_dir: state.paths.root.display().to_string(),
        os: launcher_core::rules::os_name(),
        version: app.package_info().version.to_string(),
    }
}

#[tauri::command]
pub fn detect_java(state: State<'_, AppState>) -> Vec<FoundJava> {
    java::detect_installed(&state.paths)
}

#[tauri::command]
pub fn open_url(app: AppHandle, url: String) -> R<()> {
    if !url.starts_with("https://") {
        return Err(Error::other("Only https links can be opened."));
    }
    app.opener().open_url(url, None::<&str>).map_err(|e| Error::other(e.to_string()))
}

/// Opens the data folder, or a folder inside an instance.
#[tauri::command]
pub fn open_folder(app: AppHandle, state: State<'_, AppState>, instance: Option<String>, sub: Option<String>) -> R<()> {
    let mut p = match &instance {
        Some(id) => instances::game_dir(&state.paths, id),
        None => state.paths.root.clone(),
    };
    if let Some(s) = sub.filter(|s| !s.is_empty()) {
        p = launcher_core::paths::safe_join(&p, &s)?;
    }
    std::fs::create_dir_all(&p)?;
    app.opener().open_path(p.display().to_string(), None::<&str>).map_err(|e| Error::other(e.to_string()))
}

// ---------- versions ----------

#[derive(Serialize)]
pub struct VersionEntry {
    id: String,
    kind: String,
    release_time: String,
}

#[tauri::command]
pub async fn list_versions(state: State<'_, AppState>, snapshots: bool) -> R<Vec<VersionEntry>> {
    let m = install::manifest(&state.paths, &state.http).await?;
    Ok(m.versions
        .into_iter()
        .filter(|v| v.kind == "release" || (snapshots && v.kind == "snapshot"))
        .map(|v| VersionEntry { id: v.id, kind: v.kind, release_time: v.release_time })
        .collect())
}

fn flavor(name: &str) -> fabric::Flavor {
    match name {
        "legacyfabric" => fabric::Flavor::LegacyFabric,
        "quilt" => fabric::Flavor::Quilt,
        _ => fabric::Flavor::Fabric,
    }
}

fn forge_kind(name: &str) -> Option<forge::Kind> {
    match name {
        "forge" => Some(forge::Kind::Forge),
        "neoforge" => Some(forge::Kind::NeoForge),
        _ => None,
    }
}

/// Loader versions for any supported loader (Fabric, Legacy Fabric, Quilt, Forge, NeoForge).
#[tauri::command]
pub async fn fabric_loaders(state: State<'_, AppState>, mc: String, flavor_name: Option<String>) -> R<Vec<fabric::LoaderVersion>> {
    let name = flavor_name.as_deref().unwrap_or("fabric");
    if let Some(kind) = forge_kind(name) {
        return forge::versions(&state.http, kind, &mc).await;
    }
    fabric::loader_versions(&state.http, flavor(name), &mc).await
}

#[derive(Serialize)]
pub struct ClientInfo {
    categories: &'static [client::Category],
    default_categories: Vec<String>,
    /// Whether this launcher build has the mod jars for each build.
    modern_bundled: bool,
    legacy_bundled: bool,
    v121_bundled: bool,
}

/// What the UI needs to offer Aurora Client in instances.
#[tauri::command]
pub fn client_info(state: State<'_, AppState>) -> ClientInfo {
    let dirs = state.client_jars.lock().unwrap().clone();
    ClientInfo {
        categories: client::CATEGORIES,
        default_categories: client::default_categories(),
        modern_bundled: client::bundled_jar(&dirs, client::ClientBuild::Modern).is_some(),
        legacy_bundled: client::bundled_jar(&dirs, client::ClientBuild::Legacy).is_some(),
        v121_bundled: client::bundled_jar(&dirs, client::ClientBuild::V121).is_some(),
    }
}

// ---------- instances ----------

#[derive(Serialize)]
pub struct InstanceView {
    #[serde(flatten)]
    instance: Instance,
    icon_url: Option<String>,
    art_url: Option<String>,
    running: bool,
}

fn view(state: &AppState, i: Instance) -> InstanceView {
    InstanceView {
        icon_url: instances::icon_data_url(&state.paths, &i),
        art_url: instances::art_data_url(&state.paths, &i),
        running: state.is_running(&i.id),
        instance: i,
    }
}

#[tauri::command]
pub fn list_instances(state: State<'_, AppState>) -> R<Vec<InstanceView>> {
    Ok(instances::list(&state.paths)?.into_iter().map(|i| view(&state, i)).collect())
}

#[tauri::command]
pub fn get_instance(state: State<'_, AppState>, id: String) -> R<InstanceView> {
    Ok(view(&state, instances::get(&state.paths, &id)?))
}

#[tauri::command]
pub async fn create_instance(
    state: State<'_, AppState>,
    name: String,
    mc_version: String,
    loader: String,
    loader_version: Option<String>,
    group: Option<String>,
    icon: Option<String>,
    aurora_client: Option<bool>,
    pack_categories: Option<Vec<String>>,
) -> R<InstanceView> {
    let loader = match loader.as_str() {
        "fabric" | "legacyfabric" | "quilt" => {
            let fl = flavor(&loader);
            let v = match loader_version.filter(|v| !v.is_empty()) {
                Some(v) => v,
                None => fabric::latest_loader(&state.http, fl, &mc_version).await?,
            };
            match fl {
                fabric::Flavor::LegacyFabric => Loader::LegacyFabric { version: v },
                fabric::Flavor::Quilt => Loader::Quilt { version: v },
                fabric::Flavor::Fabric => Loader::Fabric { version: v },
            }
        }
        "forge" | "neoforge" => {
            let kind = forge_kind(&loader).unwrap();
            let v = match loader_version.filter(|v| !v.is_empty()) {
                Some(v) => v,
                None => forge::latest(&state.http, kind, &mc_version).await?,
            };
            if kind == forge::Kind::Forge { Loader::Forge { version: v } } else { Loader::NeoForge { version: v } }
        }
        _ => Loader::Vanilla,
    };
    let icon = Icon::Preset { name: icon.unwrap_or_else(|| "grass".into()) };
    let mut i = instances::create(&state.paths, &name, &mc_version, loader, group, icon)?;
    if client::build_for(&i.mc_version, &i.loader).is_some() {
        i.aurora_client = aurora_client.unwrap_or(true);
        i.pack_categories = pack_categories.unwrap_or_else(client::default_categories);
        instances::save(&state.paths, &i)?;
    }
    Ok(view(&state, i))
}

/// Saves edits from the instance settings page. The id can't change.
#[tauri::command]
pub fn update_instance(state: State<'_, AppState>, instance: Instance) -> R<InstanceView> {
    let current = instances::get(&state.paths, &instance.id)?;
    let mut next = instance;
    next.created = current.created;
    next.play_time_secs = current.play_time_secs;
    next.last_played = current.last_played;
    next.art = current.art;
    next.aurora_client_set = true; // the player's choice from here on
    if next.name.trim().is_empty() {
        next.name = current.name;
    }
    instances::save(&state.paths, &next)?;
    Ok(view(&state, next))
}

#[tauri::command]
pub fn delete_instance(state: State<'_, AppState>, id: String) -> R<()> {
    if state.is_running(&id) {
        return Err(Error::other("Stop the game before deleting this instance."));
    }
    instances::delete(&state.paths, &id)
}

#[tauri::command]
pub fn duplicate_instance(state: State<'_, AppState>, id: String) -> R<InstanceView> {
    Ok(view(&state, instances::duplicate(&state.paths, &id)?))
}

#[tauri::command]
pub fn set_instance_icon(state: State<'_, AppState>, id: String, path: String) -> R<InstanceView> {
    Ok(view(&state, instances::set_custom_icon(&state.paths, &id, &PathBuf::from(path))?))
}

/// Sets the instance's banner art from an image file, or clears it when `path` is null.
#[tauri::command]
pub fn set_instance_art(state: State<'_, AppState>, id: String, path: Option<String>) -> R<InstanceView> {
    let p = path.map(PathBuf::from);
    Ok(view(&state, instances::set_art(&state.paths, &id, p.as_deref())?))
}

#[tauri::command]
pub fn list_content(state: State<'_, AppState>, id: String, kind: String) -> R<Vec<ContentFile>> {
    instances::list_content(&state.paths, &id, &kind)
}

#[tauri::command]
pub fn set_content_enabled(state: State<'_, AppState>, id: String, kind: String, file: String, enabled: bool) -> R<String> {
    instances::set_content_enabled(&state.paths, &id, &kind, &file, enabled)
}

#[tauri::command]
pub fn delete_content(state: State<'_, AppState>, id: String, kind: String, file: String) -> R<()> {
    instances::delete_content(&state.paths, &id, &kind, &file)
}

/// Copies files the player picked or dropped into mods/resourcepacks/shaderpacks.
#[tauri::command]
pub fn add_local_content(state: State<'_, AppState>, id: String, kind: String, files: Vec<String>) -> R<usize> {
    let dir = instances::content_dir(&state.paths, &id, &kind)?;
    std::fs::create_dir_all(&dir)?;
    let mut n = 0;
    for f in files {
        let src = PathBuf::from(&f);
        if let Some(name) = src.file_name() {
            if src.is_file() {
                std::fs::copy(&src, dir.join(name))?;
                n += 1;
            }
        }
    }
    Ok(n)
}

// ---------- modpacks ----------

#[tauri::command]
pub fn mrpack_summary(path: String) -> R<PackSummary> {
    let p = PathBuf::from(path);
    if curseforge::is_pack(&p) {
        return curseforge::summarize(&p);
    }
    mrpack::summarize(&p)
}

fn cf_key(state: &AppState) -> Result<String> {
    curseforge::key(&state.settings().launcher.curseforge_api_key).ok_or_else(|| {
        Error::other("CurseForge needs an API key. Add yours in Settings → Launcher → CurseForge.")
    })
}

/// Whether CurseForge can be used (an API key is set or built in).
#[tauri::command]
pub fn curseforge_available(state: State<'_, AppState>) -> bool {
    curseforge::key(&state.settings().launcher.curseforge_api_key).is_some()
}

#[derive(Serialize, Clone)]
struct PackBlocked {
    id: String,
    files: Vec<String>,
}

/// Tells the UI about files a CurseForge pack's authors don't let other launchers download.
fn report_blocked(app: &AppHandle, state: &AppState, inst: &Instance, files: Vec<String>) {
    if files.is_empty() {
        return;
    }
    let list = files.join("\n");
    let _ = std::fs::write(state.paths.instance(&inst.id).join("manual-downloads.txt"), &list);
    let _ = app.emit("pack-blocked", PackBlocked { id: inst.id.clone(), files });
}

#[tauri::command]
pub async fn import_mrpack(app: AppHandle, state: State<'_, AppState>, path: String, name: Option<String>, group: Option<String>) -> R<InstanceView> {
    let rep = reporter(&app, format!("import:{path}"));
    let p = PathBuf::from(&path);
    let i = if curseforge::is_pack(&p) {
        match cf_key(&state) {
            Ok(key) => curseforge::import(&state.paths, &state.http, &key, &p, name, group, state.concurrency(), &rep).await.map(|(i, blocked)| {
                report_blocked(&app, &state, &i, blocked);
                i
            }),
            Err(e) => Err(e),
        }
    } else {
        mrpack::import(&state.paths, &state.http, &p, name, group, state.concurrency(), &rep).await
    };
    if let Err(e) = &i {
        rep.finish(&format!("Import failed: {e}"));
    }
    Ok(view(&state, i?))
}

// ---------- Modrinth ----------

#[tauri::command]
pub async fn modrinth_search(state: State<'_, AppState>, query: SearchQuery, source: Option<String>) -> R<SearchResult> {
    if source.as_deref() == Some("curseforge") {
        return curseforge::search(&state.http, &cf_key(&state)?, &query).await;
    }
    modrinth::search(&state.http, &query).await
}

/// Versions of a project, filtered to what fits the instance (if one is given).
#[tauri::command]
pub async fn modrinth_versions(state: State<'_, AppState>, project_id: String, instance: Option<String>, project_type: String) -> R<Vec<Version>> {
    if curseforge::is_cf(&project_id) {
        let key = cf_key(&state)?;
        let i = instance.map(|id| instances::get(&state.paths, &id)).transpose()?;
        let loader = i.as_ref().filter(|_| project_type == "mod").and_then(|i| i.loader.modrinth_name());
        return curseforge::versions(&state.http, &key, &project_id, loader, i.as_ref().map(|i| i.mc_version.as_str())).await;
    }
    match instance {
        Some(id) => {
            let i = instances::get(&state.paths, &id)?;
            let loaders: Vec<&str> = if project_type == "mod" { i.loader.modrinth_names() } else { vec![] };
            modrinth::versions(&state.http, &project_id, &loaders, &[&i.mc_version]).await
        }
        None => {
            let loaders: Vec<&str> = if project_type == "mod" { vec!["fabric"] } else { vec![] };
            modrinth::versions(&state.http, &project_id, &loaders, &[]).await
        }
    }
}

#[tauri::command]
pub async fn modrinth_install(app: AppHandle, state: State<'_, AppState>, instance: String, project_id: String, version_id: Option<String>) -> R<Vec<String>> {
    let i = instances::get(&state.paths, &instance)?;
    let rep = reporter(&app, format!("install:{project_id}"));
    let r = if curseforge::is_cf(&project_id) {
        match cf_key(&state) {
            Ok(key) => curseforge::install_into(&state.paths, &state.http, &key, &i, &project_id, version_id.as_deref(), &rep).await,
            Err(e) => Err(e),
        }
    } else {
        modrinth::install_into(&state.paths, &state.http, &i, &project_id, version_id.as_deref(), &rep).await
    };
    if let Err(e) = &r {
        rep.finish(&format!("Install failed: {e}"));
    }
    r
}

#[tauri::command]
pub async fn modrinth_install_modpack(app: AppHandle, state: State<'_, AppState>, project_id: String, version_id: Option<String>, group: Option<String>) -> R<InstanceView> {
    let rep = reporter(&app, format!("pack:{project_id}"));
    let r = if curseforge::is_cf(&project_id) {
        match cf_key(&state) {
            Ok(key) => curseforge::install_modpack(&state.paths, &state.http, &key, &project_id, version_id.as_deref(), group, state.concurrency(), &rep)
                .await
                .map(|(i, blocked)| {
                    report_blocked(&app, &state, &i, blocked);
                    i
                }),
            Err(e) => Err(e),
        }
    } else {
        modrinth::install_modpack(&state.paths, &state.http, &project_id, version_id.as_deref(), group, state.concurrency(), &rep).await
    };
    if let Err(e) = &r {
        rep.finish(&format!("Install failed: {e}"));
    }
    Ok(view(&state, r?))
}

/// Modrinth project ids in an instance: ones Aurora installed, plus any file in the
/// matching folder that Modrinth recognises (from a modpack, or added by hand).
#[tauri::command]
pub async fn installed_projects(state: State<'_, AppState>, instance: String, project_type: Option<String>) -> R<Vec<String>> {
    let mut ids: Vec<String> = modrinth::load_index(&state.paths, &instance).items.into_iter().map(|i| i.project_id).collect();
    let kind = match project_type.as_deref().unwrap_or("mod") {
        "resourcepack" => "resourcepacks",
        "shader" => "shaderpacks",
        _ => "mods",
    };
    if let Ok(found) = content_meta::identify(&state.paths, &state.http, &instance, kind).await {
        ids.extend(found.into_values().filter_map(|m| m.project_id));
    }
    ids.sort();
    ids.dedup();
    Ok(ids)
}

/// Files in an instance folder (mods, resourcepacks, shaderpacks) with a newer version on Modrinth.
#[tauri::command]
pub async fn check_content_updates(state: State<'_, AppState>, id: String, kind: String) -> R<Vec<updates::ContentUpdate>> {
    let i = instances::get(&state.paths, &id)?;
    updates::check(&state.paths, &state.http, &i, &kind).await
}

/// Updates the given files, or every file with an update when `files` is empty.
#[tauri::command]
pub async fn apply_content_updates(app: AppHandle, state: State<'_, AppState>, id: String, kind: String, files: Vec<String>) -> R<Vec<String>> {
    let i = instances::get(&state.paths, &id)?;
    let rep = reporter(&app, format!("update:{id}:{kind}"));
    let r = updates::apply(&state.paths, &state.http, &i, &kind, &files, &rep).await;
    if let Err(e) = &r {
        rep.finish(&format!("Update failed: {e}"));
    }
    r
}

/// Name, icon and Modrinth project for each file in a content folder, by file name.
/// With `remote` false, only what the files say about themselves (fast, offline).
#[tauri::command]
pub async fn content_meta(state: State<'_, AppState>, id: String, kind: String, remote: bool) -> R<std::collections::HashMap<String, content_meta::FileMeta>> {
    instances::content_dir(&state.paths, &id, &kind)?;
    if remote {
        content_meta::identify(&state.paths, &state.http, &id, &kind).await
    } else {
        let (p, i, k) = (state.paths.clone(), id.clone(), kind.clone());
        tauri::async_runtime::spawn_blocking(move || content_meta::local(&p, &i, &k)).await.map_err(|e| Error::other(e.to_string()))
    }
}

// ---------- accounts ----------

#[tauri::command]
pub async fn list_accounts(state: State<'_, AppState>) -> R<Vec<AccountView>> {
    Ok(state.accounts.lock().await.views())
}

#[derive(Serialize, Clone)]
struct LoginFinished {
    ok: bool,
    username: Option<String>,
    error: Option<String>,
}

/// Starts Microsoft sign-in. Returns the code to show; the result arrives as a `login-finished` event.
#[tauri::command]
pub async fn ms_login_start(app: AppHandle, state: State<'_, AppState>) -> R<auth::DeviceCode> {
    let client_id = state.settings().launcher.azure_client_id;
    let dc = auth::start_device_code(&state.http, &client_id).await?;
    let dc2 = dc.clone();
    let app2 = app.clone();
    let handle = tokio::spawn(async move {
        let st = app2.state::<AppState>();
        let result = auth::poll_device_code(&st.http, &client_id, &dc2).await;
        let payload = match result {
            Ok(login) => {
                let name = login.username.clone();
                let mut acc = st.accounts.lock().await;
                acc.upsert_microsoft(login);
                match acc.save(&st.paths) {
                    Ok(()) => LoginFinished { ok: true, username: Some(name), error: None },
                    Err(e) => LoginFinished { ok: false, username: None, error: Some(e.to_string()) },
                }
            }
            Err(e) => LoginFinished { ok: false, username: None, error: Some(e.to_string()) },
        };
        let _ = app2.emit("login-finished", payload);
    });
    if let Some(old) = state.login_task.lock().unwrap().replace(handle.abort_handle()) {
        old.abort();
    }
    Ok(dc)
}

#[tauri::command]
pub fn ms_login_cancel(state: State<'_, AppState>) {
    if let Some(h) = state.login_task.lock().unwrap().take() {
        h.abort();
    }
}

#[tauri::command]
pub async fn add_offline_account(state: State<'_, AppState>, name: String) -> R<Vec<AccountView>> {
    let mut acc = state.accounts.lock().await;
    acc.add_offline(name.trim())?;
    acc.save(&state.paths)?;
    Ok(acc.views())
}

#[tauri::command]
pub async fn remove_account(state: State<'_, AppState>, uuid: String) -> R<Vec<AccountView>> {
    let mut acc = state.accounts.lock().await;
    acc.remove(&uuid);
    acc.save(&state.paths)?;
    Ok(acc.views())
}

#[tauri::command]
pub async fn set_active_account(state: State<'_, AppState>, uuid: String) -> R<Vec<AccountView>> {
    let mut acc = state.accounts.lock().await;
    acc.set_active(&uuid)?;
    acc.save(&state.paths)?;
    Ok(acc.views())
}

// ---------- launching ----------

#[derive(Serialize, Clone)]
struct LogLine<'a> {
    id: &'a str,
    line: String,
}

#[derive(Serialize, Clone)]
struct GameEvent {
    id: String,
    code: Option<i32>,
    /// Why it crashed, when it did.
    #[serde(skip_serializing_if = "Option::is_none")]
    crash: Option<crash::CrashReport>,
}

#[tauri::command]
pub fn get_log(state: State<'_, AppState>, id: String) -> Vec<String> {
    state.logs.lock().unwrap().get(&id).map(|b| b.iter().cloned().collect()).unwrap_or_default()
}

/// The instance's or launcher's Java if one is set, else the runtime this version asks for.
async fn pick_java(
    state: &AppState,
    inst: &Instance,
    settings: &Settings,
    prepared: &install::Prepared,
    rep: &launcher_core::progress::Reporter,
) -> Result<PathBuf> {
    let java_override = inst.settings.java_path.clone().or(settings.java.java_path.clone()).filter(|p| !p.trim().is_empty());
    Ok(match java_override {
        Some(p) => PathBuf::from(p),
        None => java::ensure_runtime(&state.paths, &state.http, &prepared.java_component, prepared.java_major, state.concurrency(), rep).await?,
    })
}

/// Re-downloads anything damaged or missing for an instance and reinstalls Aurora Client.
#[tauri::command]
pub async fn repair_instance(app: AppHandle, state: State<'_, AppState>, id: String) -> R<()> {
    if state.is_running(&id) {
        return Err(Error::other("Close Minecraft before repairing this instance."));
    }
    let settings = state.settings();
    let inst = instances::get(&state.paths, &id)?;
    let game_dir = instances::game_dir(&state.paths, &id);
    let rep = reporter(&app, format!("repair:{id}"));
    let result: Result<()> = async {
        install::repair(&state.paths, &state.http, &inst.mc_version, install::LoaderProfile::of(&inst.loader), &game_dir, state.concurrency(), &rep).await?;
        if inst.aurora_client {
            let dirs = state.client_jars.lock().unwrap().clone();
            let theme = client::ThemeSync {
                accent: settings.theme.accent.clone(),
                mode: settings.theme.mode.clone(),
                preset: settings.theme.preset.clone(),
            };
            client::prepare(&state.paths, &state.http, &inst, &dirs, &theme, &rep).await?;
        }
        Ok(())
    }
    .await;
    rep.finish(if result.is_ok() { "Repaired" } else { "Repair failed" });
    result
}

// ---------- servers ----------

#[derive(Serialize)]
pub struct ServerEntry {
    name: String,
    address: String,
    icon: Option<String>,
    favorite: bool,
    /// Instances whose server list has it.
    instances: Vec<String>,
}

/// Favorites plus every server saved in an instance's multiplayer list.
#[tauri::command]
pub fn list_servers(state: State<'_, AppState>) -> R<Vec<ServerEntry>> {
    let mut out: Vec<ServerEntry> = servers::favorites(&state.paths)
        .into_iter()
        .map(|s| ServerEntry { name: s.name, address: s.address, icon: s.icon, favorite: true, instances: vec![] })
        .collect();
    for inst in instances::list(&state.paths)? {
        for s in servers::read_servers_dat(&instances::game_dir(&state.paths, &inst.id)) {
            match out.iter_mut().find(|e| e.address.eq_ignore_ascii_case(&s.address)) {
                Some(e) => {
                    if e.icon.is_none() {
                        e.icon = s.icon;
                    }
                    if !e.instances.contains(&inst.id) {
                        e.instances.push(inst.id.clone());
                    }
                }
                None => out.push(ServerEntry { name: s.name, address: s.address, icon: s.icon, favorite: false, instances: vec![inst.id.clone()] }),
            }
        }
    }
    Ok(out)
}

#[tauri::command]
pub async fn ping_server(address: String) -> R<servers::ServerStatus> {
    servers::ping(&address).await
}

#[tauri::command]
pub fn add_favorite_server(state: State<'_, AppState>, name: String, address: String) -> R<()> {
    servers::add_favorite(&state.paths, &name, &address).map(|_| ())
}

#[tauri::command]
pub fn remove_favorite_server(state: State<'_, AppState>, address: String) -> R<()> {
    servers::remove_favorite(&state.paths, &address).map(|_| ())
}

#[tauri::command]
pub fn list_backups(state: State<'_, AppState>, id: String) -> R<Vec<backups::Backup>> {
    backups::list(&state.paths, &id)
}

#[tauri::command]
pub fn create_backup(state: State<'_, AppState>, id: String) -> R<backups::Backup> {
    backups::create(&state.paths, &id, false)
}

#[tauri::command]
pub fn restore_backup(state: State<'_, AppState>, id: String, file: String) -> R<()> {
    if state.is_running(&id) {
        return Err(Error::other("Close Minecraft before restoring settings."));
    }
    backups::restore(&state.paths, &id, &file)
}

#[tauri::command]
pub fn delete_backup(state: State<'_, AppState>, id: String, file: String) -> R<()> {
    backups::delete(&state.paths, &id, &file)
}

#[tauri::command]
pub fn kill_instance(state: State<'_, AppState>, id: String) {
    if let Some(r) = state.running.lock().unwrap().get_mut(&id) {
        if let Some(tx) = r.kill.take() {
            let _ = tx.send(());
        }
    }
}

#[tauri::command]
pub async fn launch_instance(app: AppHandle, state: State<'_, AppState>, id: String, server: Option<String>) -> R<()> {
    if state.is_running(&id) {
        return Err(Error::other("This instance is already running."));
    }
    let settings = state.settings();
    let mut inst = instances::get(&state.paths, &id)?;
    let game_dir = instances::game_dir(&state.paths, &id);
    let rep = reporter(&app, format!("launch:{id}"));

    let result: Result<()> = async {
        // Credentials first, so a sign-in problem shows before a long download.
        let auth = {
            let mut acc = state.accounts.lock().await;
            acc.launch_auth(&state.paths, &state.http, &settings.launcher.azure_client_id).await?
        };

        // A daily safety copy of the instance's settings (mod configs, options, servers).
        if let Err(e) = backups::auto_daily(&state.paths, &id) {
            state.push_log(&id, format!("[Aurora] Couldn't back up settings: {e}"));
        }

        // Forge and NeoForge: run their installer once, using the Java this version needs.
        if let Some((kind, v)) = inst.loader.forge() {
            if !forge::installed(&state.paths, kind, v) {
                let vanilla = install::prepare(&state.paths, &state.http, &inst.mc_version, None, &game_dir, state.concurrency(), &rep).await?;
                let java = pick_java(&state, &inst, &settings, &vanilla, &rep).await?;
                forge::install(&state.paths, &state.http, kind, &inst.mc_version, v, &java, &rep).await?;
            }
        }

        let prepared = install::prepare(
            &state.paths,
            &state.http,
            &inst.mc_version,
            install::LoaderProfile::of(&inst.loader),
            &game_dir,
            state.concurrency(),
            &rep,
        )
        .await?;

        // Aurora Client: bundled mod, theme for in-game menus, curated pack.
        let mut client_notes = vec![];
        if inst.aurora_client {
            let dirs = state.client_jars.lock().unwrap().clone();
            let theme = client::ThemeSync {
                accent: settings.theme.accent.clone(),
                mode: settings.theme.mode.clone(),
                preset: settings.theme.preset.clone(),
            };
            client_notes = client::prepare(&state.paths, &state.http, &inst, &dirs, &theme, &rep).await?;
        }

        let java = pick_java(&state, &inst, &settings, &prepared, &rep).await?;

        let jvm = inst.settings.jvm_args.clone().unwrap_or(settings.java.jvm_args.clone());
        let opts = LaunchOptions {
            java,
            min_memory_mb: inst.settings.min_memory_mb.unwrap_or(settings.java.min_memory_mb),
            max_memory_mb: inst.settings.max_memory_mb.unwrap_or(settings.java.max_memory_mb),
            extra_jvm_args: launch::split_args(&jvm),
            extra_game_args: launch::split_args(inst.settings.game_args.as_deref().unwrap_or("")),
            width: inst.settings.width,
            height: inst.settings.height,
            fullscreen: inst.settings.fullscreen,
            game_dir: game_dir.clone(),
            auth: auth.clone(),
        };
        let (java, mut args) = launch::build_args(&state.paths, &prepared, &opts);
        if let Some(addr) = server.as_deref().filter(|a| !a.trim().is_empty()) {
            servers::parse_address(addr)?;
            args.extend(servers::join_args(&inst.mc_version, addr.trim()));
            state.push_log(&id, format!("[Aurora] Joining {addr}"));
        }

        state.logs.lock().unwrap().insert(id.clone(), Default::default());
        let header = format!("[Aurora] {} {}", java.display(), launch::redact(&args, &auth.access_token).join(" "));
        state.push_log(&id, header);
        for note in client_notes {
            state.push_log(&id, format!("[Aurora] {note}"));
        }

        rep.report("Starting Minecraft", 1, 1);
        let mut child = launch::spawn(&java, &args, &game_dir)?;
        let (tx, rx) = tokio::sync::oneshot::channel();
        state.running.lock().unwrap().insert(id.clone(), Running { kill: Some(tx) });

        inst.last_played = Some(instances::now());
        instances::save(&state.paths, &inst)?;
        let _ = app.emit("game-started", GameEvent { id: id.clone(), code: None, crash: None });
        crate::discord::playing(&inst.name, &format!("Minecraft {}{}", inst.mc_version, match &inst.loader {
            Loader::Vanilla => String::new(),
            l => format!(" with {}", l.display_name()),
        }));

        // Stream stdout and stderr to the UI.
        let token = auth.access_token.clone();
        for stream in [child.stdout.take().map(|s| Box::new(s) as Box<dyn tokio::io::AsyncRead + Unpin + Send>),
                       child.stderr.take().map(|s| Box::new(s) as Box<dyn tokio::io::AsyncRead + Unpin + Send>)]
            .into_iter()
            .flatten()
        {
            let app = app.clone();
            let id = id.clone();
            let token = token.clone();
            tokio::spawn(async move {
                let mut lines = BufReader::new(stream).lines();
                while let Ok(Some(line)) = lines.next_line().await {
                    let line = if token.len() > 4 { line.replace(&token, "<hidden>") } else { line };
                    app.state::<AppState>().push_log(&id, line.clone());
                    let _ = app.emit("game-log", LogLine { id: &id, line });
                }
            });
        }

        // Wait for exit (or a Stop click) in the background.
        let app2 = app.clone();
        let id2 = id.clone();
        let started = std::time::Instant::now();
        let game_dir2 = game_dir.clone();
        tokio::spawn(async move {
            let mut stopped = false;
            let status = tokio::select! {
                s = child.wait() => s,
                _ = rx => { stopped = true; let _ = child.kill().await; child.wait().await }
            };
            let st = app2.state::<AppState>();
            st.running.lock().unwrap().remove(&id2);
            if let Ok(mut i) = instances::get(&st.paths, &id2) {
                i.play_time_secs += started.elapsed().as_secs();
                let _ = instances::save(&st.paths, &i);
            }
            let code = status.ok().and_then(|s| s.code());
            st.push_log(&id2, format!("[Aurora] Game closed (exit code {})", code.map(|c| c.to_string()).unwrap_or("?".into())));
            // Give the game a moment to finish writing its crash report.
            tokio::time::sleep(std::time::Duration::from_millis(300)).await;
            let crash = if stopped {
                None
            } else {
                let log: Vec<String> = st.logs.lock().unwrap().get(&id2).map(|b| b.iter().cloned().collect()).unwrap_or_default();
                let since = std::time::SystemTime::now() - started.elapsed();
                crash::analyze(&game_dir2, since, code, &log)
            };
            let _ = app2.emit("game-exit", GameEvent { id: id2, code, crash });
            if st.running.lock().unwrap().is_empty() {
                crate::discord::in_launcher();
            }

            let after = st.settings().launcher.after_launch;
            if let Some(w) = app2.get_webview_window("main") {
                if after == "close" && st.running.lock().unwrap().is_empty() {
                    app2.exit(0);
                } else if after != "keep" {
                    let _ = w.show();
                    let _ = w.unminimize();
                }
            }
        });

        match settings.launcher.after_launch.as_str() {
            "minimize" => {
                if let Some(w) = app.get_webview_window("main") {
                    let _ = w.minimize();
                }
            }
            "close" => {
                // Hide now; quit when the game closes (keeps the log pipe open).
                if let Some(w) = app.get_webview_window("main") {
                    let _ = w.hide();
                }
            }
            _ => {}
        }
        Ok(())
    }
    .await;

    match &result {
        Ok(()) => rep.finish("Minecraft started"),
        Err(e) => rep.finish(&format!("Launch failed: {e}")),
    }
    result
}

// ---------- skins ----------

use launcher_core::skins::{self, Variant};

/// The Microsoft account to use for skins: the one asked for, or the active one.
async fn skin_token(state: &State<'_, AppState>, account: Option<String>) -> Result<String> {
    let client_id = state.settings().launcher.azure_client_id;
    let mut acc = state.accounts.lock().await;
    let uuid = account.or_else(|| acc.active.clone()).ok_or_else(|| Error::Auth("Sign in with Microsoft to change your skin.".into()))?;
    Ok(acc.verified_login(&state.paths, &state.http, &client_id, &uuid, false).await?.access_token)
}

#[tauri::command]
pub fn skins_list(state: State<'_, AppState>) -> R<Vec<skins::SkinView>> {
    Ok(skins::list(&state.paths))
}

/// Adds an uploaded skin. `data` is the PNG, base64-encoded by the page.
#[tauri::command]
pub fn skins_add(state: State<'_, AppState>, data: String, name: String, variant: Option<Variant>) -> R<skins::SkinView> {
    use base64::Engine;
    let b64 = data.split_once("base64,").map(|(_, b)| b).unwrap_or(&data);
    let bytes = base64::engine::general_purpose::STANDARD.decode(b64.trim()).map_err(|_| Error::other("That file couldn't be read."))?;
    Ok(skins::add(&state.paths, &bytes, &name, variant)?)
}

/// Adds a skin from a file dropped on the window.
#[tauri::command]
pub fn skins_add_file(state: State<'_, AppState>, path: PathBuf) -> R<skins::SkinView> {
    Ok(skins::add_file(&state.paths, &path, None)?)
}

#[tauri::command]
pub fn skins_update(state: State<'_, AppState>, id: String, name: Option<String>, variant: Option<Variant>) -> R<()> {
    Ok(skins::update(&state.paths, &id, name.as_deref(), variant)?)
}

#[tauri::command]
pub fn skins_remove(state: State<'_, AppState>, id: String) -> R<()> {
    Ok(skins::remove(&state.paths, &id)?)
}

#[tauri::command]
pub async fn skins_profile(state: State<'_, AppState>, account: Option<String>) -> R<skins::Profile> {
    let token = skin_token(&state, account).await?;
    Ok(skins::profile(&state.paths, &state.http, &token).await?)
}

#[tauri::command]
pub async fn skins_apply(state: State<'_, AppState>, id: String, account: Option<String>) -> R<skins::Profile> {
    let token = skin_token(&state, account).await?;
    Ok(skins::apply(&state.paths, &state.http, &token, &id).await?)
}

#[tauri::command]
pub async fn skins_set_cape(state: State<'_, AppState>, cape: Option<String>, account: Option<String>) -> R<skins::Profile> {
    let token = skin_token(&state, account).await?;
    Ok(skins::set_cape(&state.paths, &state.http, &token, cape.as_deref()).await?)
}
