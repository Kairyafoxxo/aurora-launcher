//! CurseForge: search, install and modpack import. Needs a CurseForge API key
//! (Settings → Launcher), since CurseForge doesn't allow keyless access.
//! Projects and files carry a "cf:" prefix so they never mix with Modrinth ids.

use std::collections::{HashMap, HashSet};
use std::io::Read;
use std::path::Path;

use serde::Deserialize;
use serde_json::Value;

use crate::http::{self, Download, Hash};
use crate::instances::{self, Icon, Instance, Loader, ModpackInfo};
use crate::modrinth::{self, Dependency, InstalledItem, SearchHit, SearchQuery, SearchResult, Version, VersionFile};
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{Error, Result};

const API: &str = "https://api.curseforge.com/v1";
const MINECRAFT: u32 = 432;
pub const PREFIX: &str = "cf:";

pub fn is_cf(id: &str) -> bool {
    id.starts_with(PREFIX)
}

fn num(id: &str) -> Result<u64> {
    id.trim_start_matches(PREFIX).parse().map_err(|_| Error::other("That isn't a CurseForge id."))
}

/// The key to use: the player's own, or one built into this copy of Aurora.
pub fn key(setting: &str) -> Option<String> {
    let k = setting.trim();
    if !k.is_empty() {
        return Some(k.to_string());
    }
    option_env!("AURORA_CURSEFORGE_KEY").map(String::from).filter(|k| !k.is_empty())
}

async fn get(client: &reqwest::Client, key: &str, url: &str) -> Result<Value> {
    let r = client.get(url).header("x-api-key", key).header("Accept", "application/json").send().await?;
    if r.status() == reqwest::StatusCode::FORBIDDEN || r.status() == reqwest::StatusCode::UNAUTHORIZED {
        return Err(Error::other("CurseForge refused the API key. Check it in Settings → Launcher."));
    }
    Ok(r.error_for_status()?.json().await?)
}

async fn post(client: &reqwest::Client, key: &str, url: &str, body: Value) -> Result<Value> {
    let r = client.post(url).header("x-api-key", key).json(&body).send().await?;
    if r.status() == reqwest::StatusCode::FORBIDDEN || r.status() == reqwest::StatusCode::UNAUTHORIZED {
        return Err(Error::other("CurseForge refused the API key. Check it in Settings → Launcher."));
    }
    Ok(r.error_for_status()?.json().await?)
}

fn class_id(project_type: &str) -> u32 {
    match project_type {
        "modpack" => 4471,
        "resourcepack" => 12,
        "shader" => 6552,
        _ => 6,
    }
}

fn project_type(class_id: u64) -> &'static str {
    match class_id {
        4471 => "modpack",
        12 => "resourcepack",
        6552 => "shader",
        _ => "mod",
    }
}

/// CurseForge's numbers for loaders.
fn loader_type(name: &str) -> Option<u32> {
    match name {
        "forge" => Some(1),
        "fabric" => Some(4),
        "quilt" => Some(5),
        "neoforge" => Some(6),
        _ => None,
    }
}

pub async fn search(client: &reqwest::Client, key: &str, q: &SearchQuery) -> Result<SearchResult> {
    let sort = match q.sort.as_deref() {
        Some("downloads") => 6,
        Some("newest") => 11,
        Some("updated") => 3,
        _ => 2, // popularity: CurseForge has no "best match"
    };
    let mut url = format!(
        "{API}/mods/search?gameId={MINECRAFT}&classId={}&searchFilter={}&sortField={sort}&sortOrder=desc&index={}&pageSize={}",
        class_id(&q.project_type),
        urlencoding::encode(&q.query),
        q.offset.min(9_950),
        q.limit.clamp(1, 50)
    );
    if let Some(v) = q.game_version.as_ref().filter(|v| !v.is_empty()) {
        url.push_str(&format!("&gameVersion={}", urlencoding::encode(v)));
    }
    if q.project_type == "mod" {
        // The first loader listed is the instance's own (Quilt instances list quilt first).
        if let Some(t) = q.loader.as_deref().and_then(|l| l.split(',').next()).and_then(|l| loader_type(l.trim())) {
            url.push_str(&format!("&modLoaderType={t}"));
        }
    }
    let v = get(client, key, &url).await?;
    let hits = v["data"].as_array().cloned().unwrap_or_default().iter().map(hit).collect();
    let total = v["pagination"]["totalCount"].as_u64().unwrap_or(0).min(10_000) as u32;
    Ok(SearchResult { hits, offset: q.offset, limit: q.limit, total_hits: total })
}

fn hit(m: &Value) -> SearchHit {
    SearchHit {
        project_id: format!("{PREFIX}{}", m["id"].as_u64().unwrap_or(0)),
        slug: m["slug"].as_str().unwrap_or("").to_string(),
        title: m["name"].as_str().unwrap_or("").to_string(),
        description: m["summary"].as_str().unwrap_or("").to_string(),
        icon_url: m["logo"]["thumbnailUrl"].as_str().filter(|s| !s.is_empty()).map(String::from),
        downloads: m["downloadCount"].as_f64().unwrap_or(0.0) as u64,
        follows: m["thumbsUpCount"].as_u64().unwrap_or(0),
        author: m["authors"][0]["name"].as_str().unwrap_or("").to_string(),
        categories: m["categories"].as_array().map(|a| a.iter().filter_map(|c| c["name"].as_str().map(String::from)).collect()).unwrap_or_default(),
        project_type: project_type(m["classId"].as_u64().unwrap_or(6)).to_string(),
        date_modified: m["dateModified"].as_str().unwrap_or("").to_string(),
    }
}

fn file_to_version(f: &Value) -> Version {
    let mod_id = f["modId"].as_u64().unwrap_or(0);
    let mut game_versions = vec![];
    let mut loaders = vec![];
    for g in f["gameVersions"].as_array().into_iter().flatten().filter_map(|g| g.as_str()) {
        if g.chars().next().is_some_and(|c| c.is_ascii_digit()) {
            game_versions.push(g.to_string());
        } else if ["Forge", "NeoForge", "Fabric", "Quilt"].contains(&g) {
            loaders.push(g.to_lowercase());
        }
    }
    let mut hashes = HashMap::new();
    for h in f["hashes"].as_array().into_iter().flatten() {
        if h["algo"].as_u64() == Some(1) {
            if let Some(v) = h["value"].as_str() {
                hashes.insert("sha1".to_string(), v.to_string());
            }
        }
    }
    let name = f["displayName"].as_str().unwrap_or("").to_string();
    Version {
        id: format!("{PREFIX}{}", f["id"].as_u64().unwrap_or(0)),
        project_id: format!("{PREFIX}{mod_id}"),
        name: name.clone(),
        version_number: name,
        game_versions,
        loaders,
        files: vec![VersionFile {
            url: f["downloadUrl"].as_str().unwrap_or("").to_string(),
            filename: f["fileName"].as_str().unwrap_or("").to_string(),
            primary: true,
            hashes,
            size: f["fileLength"].as_u64().unwrap_or(0),
        }],
        dependencies: f["dependencies"]
            .as_array()
            .into_iter()
            .flatten()
            .filter(|d| d["relationType"].as_u64() == Some(3))
            .map(|d| Dependency { version_id: None, project_id: Some(format!("{PREFIX}{}", d["modId"].as_u64().unwrap_or(0))), dependency_type: "required".into() })
            .collect(),
        date_published: f["fileDate"].as_str().unwrap_or("").to_string(),
        version_type: match f["releaseType"].as_u64() {
            Some(2) => "beta".into(),
            Some(3) => "alpha".into(),
            _ => "release".into(),
        },
    }
}

/// A project's files, newest first, optionally only those for a game version and loader.
pub async fn versions(client: &reqwest::Client, key: &str, project_id: &str, loader: Option<&str>, game_version: Option<&str>) -> Result<Vec<Version>> {
    let mut url = format!("{API}/mods/{}/files?pageSize=50", num(project_id)?);
    if let Some(v) = game_version.filter(|v| !v.is_empty()) {
        url.push_str(&format!("&gameVersion={}", urlencoding::encode(v)));
    }
    if let Some(t) = loader.and_then(loader_type) {
        url.push_str(&format!("&modLoaderType={t}"));
    }
    let v = get(client, key, &url).await?;
    Ok(v["data"].as_array().into_iter().flatten().map(file_to_version).collect())
}

async fn mod_info(client: &reqwest::Client, key: &str, project_id: &str) -> Result<Value> {
    Ok(get(client, key, &format!("{API}/mods/{}", num(project_id)?)).await?["data"].clone())
}

fn blocked(title: &str, slug: &str, class: &str) -> Error {
    Error::other(format!(
        "The author of {title} doesn't allow downloads from other launchers. Download it from curseforge.com/minecraft/{class}/{slug} and drop the file on the instance."
    ))
}

fn class_slug(project_type: &str) -> &'static str {
    match project_type {
        "modpack" => "modpacks",
        "resourcepack" => "texture-packs",
        "shader" => "shaders",
        _ => "mc-mods",
    }
}

/// Installs a project (and its required dependencies) into an instance.
pub async fn install_into(paths: &Paths, client: &reqwest::Client, key: &str, inst: &Instance, project_id: &str, version_id: Option<&str>, rep: &Reporter) -> Result<Vec<String>> {
    let mut idx = modrinth::load_index(paths, &inst.id);
    let mut seen: HashSet<String> = idx.items.iter().map(|i| i.project_id.clone()).collect();
    let mut queue = vec![(project_id.to_string(), version_id.map(String::from), true)];
    let mut installed = vec![];
    let gd = instances::game_dir(paths, &inst.id);
    let loader = inst.loader.modrinth_name();

    while let Some((pid, vid, explicit)) = queue.pop() {
        if !explicit && seen.contains(&pid) {
            continue;
        }
        let m = mod_info(client, key, &pid).await?;
        let title = m["name"].as_str().unwrap_or("This project").to_string();
        let ptype = project_type(m["classId"].as_u64().unwrap_or(6));
        if ptype == "mod" && loader.is_none() {
            return Err(Error::other("This is a vanilla instance. Mods need a modded instance."));
        }
        let folder = modrinth::folder_for(ptype)?;
        let ver = match &vid {
            Some(v) => file_to_version(&get(client, key, &format!("{API}/mods/{}/files/{}", num(&pid)?, num(v)?)).await?["data"]),
            None => versions(client, key, &pid, if ptype == "mod" { loader } else { None }, Some(&inst.mc_version))
                .await?
                .into_iter()
                .next()
                .ok_or_else(|| Error::NotFound(format!("{title} has no file for Minecraft {} with {}.", inst.mc_version, inst.loader.display_name())))?,
        };
        let file = &ver.files[0];
        if file.url.is_empty() {
            return Err(blocked(&title, m["slug"].as_str().unwrap_or(""), class_slug(ptype)));
        }
        if file.filename.is_empty() || file.filename.contains(['/', '\\']) {
            return Err(Error::other("CurseForge sent a bad file name."));
        }
        if let Some(old) = idx.items.iter().find(|i| i.project_id == pid).cloned() {
            let _ = std::fs::remove_file(gd.join(&old.folder).join(&old.file_name));
            let _ = std::fs::remove_file(gd.join(&old.folder).join(format!("{}.disabled", old.file_name)));
            idx.items.retain(|i| i.project_id != pid);
        }
        let hash = file.hashes.get("sha1").map(|h| Hash::Sha1(h.clone())).unwrap_or(Hash::None);
        let dest = gd.join(folder).join(&file.filename);
        http::download_all(client, vec![Download { urls: vec![file.url.clone()], path: dest, hash, size: Some(file.size).filter(|s| *s > 0) }], 1, &format!("Installing {title}"), rep).await?;
        idx.items.push(InstalledItem { project_id: pid.clone(), version_id: ver.id.clone(), file_name: file.filename.clone(), folder: folder.into(), title: title.clone() });
        seen.insert(pid.clone());
        installed.push(title);
        for d in &ver.dependencies {
            if let Some(p) = &d.project_id {
                if !seen.contains(p) {
                    queue.push((p.clone(), None, false));
                }
            }
        }
    }
    modrinth::save_index(paths, &inst.id, &idx)?;
    rep.finish("Installed");
    Ok(installed)
}

// ---------- modpacks ----------

#[derive(Deserialize)]
struct Manifest {
    minecraft: ManifestMc,
    name: String,
    #[serde(default)]
    version: String,
    files: Vec<ManifestFile>,
}

#[derive(Deserialize)]
struct ManifestMc {
    version: String,
    #[serde(rename = "modLoaders", default)]
    mod_loaders: Vec<ManifestLoader>,
}

#[derive(Deserialize)]
struct ManifestLoader {
    id: String,
    #[serde(default)]
    primary: bool,
}

#[derive(Deserialize)]
struct ManifestFile {
    #[serde(rename = "projectID")]
    project_id: u64,
    #[serde(rename = "fileID")]
    file_id: u64,
    #[serde(default = "yes")]
    required: bool,
}

fn yes() -> bool {
    true
}

/// True for a CurseForge modpack zip (it has a manifest.json).
pub fn is_pack(path: &Path) -> bool {
    read_manifest(path).is_ok()
}

fn read_manifest(path: &Path) -> Result<Manifest> {
    let mut z = zip::ZipArchive::new(std::fs::File::open(path)?)?;
    let mut f = z.by_name("manifest.json").map_err(|_| Error::Modpack("This isn't a CurseForge modpack (no manifest.json).".into()))?;
    let mut s = String::new();
    f.read_to_string(&mut s)?;
    serde_json::from_str(&s).map_err(|e| Error::Modpack(format!("The modpack's manifest is broken: {e}")))
}

fn manifest_loader(m: &Manifest) -> Result<Loader> {
    let l = m.minecraft.mod_loaders.iter().find(|l| l.primary).or(m.minecraft.mod_loaders.first());
    let Some(l) = l else { return Ok(Loader::Vanilla) };
    let (name, v) = l.id.split_once('-').ok_or_else(|| Error::Modpack(format!("Unknown loader {}", l.id)))?;
    Ok(match name {
        "forge" => Loader::Forge { version: format!("{}-{v}", m.minecraft.version) },
        "neoforge" => Loader::NeoForge { version: v.to_string() },
        "fabric" => Loader::Fabric { version: v.to_string() },
        "quilt" => Loader::Quilt { version: v.to_string() },
        other => return Err(Error::Modpack(format!("This pack uses {other}, which Aurora doesn't support."))),
    })
}

/// Name, version, Minecraft and loader of a CurseForge pack, for the import dialog.
pub fn summarize(path: &Path) -> Result<crate::mrpack::PackSummary> {
    let m = read_manifest(path)?;
    let (loader, loader_version, problem) = match manifest_loader(&m) {
        Ok(Loader::Vanilla) => ("Vanilla".to_string(), None, None),
        Ok(l) => {
            let v = l.fabric().map(|(_, v)| v.to_string()).or_else(|| l.forge().map(|(_, v)| v.to_string()));
            (l.display_name().to_string(), v, None)
        }
        Err(e) => ("Unsupported".into(), None, Some(e.to_string())),
    };
    Ok(crate::mrpack::PackSummary {
        name: m.name.clone(),
        version: m.version.clone(),
        summary: None,
        mc_version: m.minecraft.version.clone(),
        loader,
        loader_version,
        file_count: m.files.len(),
        supported: problem.is_none(),
        problem,
    })
}

/// Imports a CurseForge modpack zip as a new instance. Returns the instance and the names of
/// files the pack's authors don't allow other launchers to download (to fetch by hand).
pub async fn import(paths: &Paths, client: &reqwest::Client, key: &str, pack: &Path, name: Option<String>, group: Option<String>, concurrency: usize, rep: &Reporter) -> Result<(Instance, Vec<String>)> {
    rep.report("Reading modpack", 0, 1);
    let m = read_manifest(pack)?;
    let loader = manifest_loader(&m)?;
    let name = name.filter(|n| !n.trim().is_empty()).unwrap_or_else(|| m.name.clone());
    let mut inst = instances::create(paths, &name, &m.minecraft.version, loader, group, Icon::Preset { name: "chest".into() })?;
    inst.modpack = Some(ModpackInfo { name: m.name.clone(), version: m.version.clone(), project_id: None });
    instances::save(paths, &inst)?;

    let result: Result<Vec<String>> = async {
        let gd = instances::game_dir(paths, &inst.id);
        let wanted: Vec<&ManifestFile> = m.files.iter().filter(|f| f.required).collect();
        let mut blocked = vec![];
        let mut dls = vec![];
        for chunk in wanted.chunks(500) {
            rep.report("Looking up pack files", 0, 1);
            let ids: Vec<u64> = chunk.iter().map(|f| f.file_id).collect();
            let files = post(client, key, &format!("{API}/mods/files"), serde_json::json!({ "fileIds": ids })).await?;
            let mod_ids: Vec<u64> = chunk.iter().map(|f| f.project_id).collect();
            let mods = post(client, key, &format!("{API}/mods"), serde_json::json!({ "modIds": mod_ids, "filterPcOnly": false })).await?;
            let classes: HashMap<u64, u64> = mods["data"].as_array().into_iter().flatten()
                .map(|m| (m["id"].as_u64().unwrap_or(0), m["classId"].as_u64().unwrap_or(6))).collect();
            for f in files["data"].as_array().into_iter().flatten() {
                let file_name = f["fileName"].as_str().unwrap_or("").to_string();
                if file_name.is_empty() || file_name.contains(['/', '\\']) {
                    continue;
                }
                let folder = modrinth::folder_for(project_type(*classes.get(&f["modId"].as_u64().unwrap_or(0)).unwrap_or(&6)))
                    .unwrap_or("mods");
                match f["downloadUrl"].as_str().filter(|u| !u.is_empty()) {
                    Some(url) => {
                        let sha1 = f["hashes"].as_array().into_iter().flatten().find(|h| h["algo"].as_u64() == Some(1)).and_then(|h| h["value"].as_str());
                        dls.push(Download {
                            urls: vec![url.to_string()],
                            path: gd.join(folder).join(&file_name),
                            hash: sha1.map(|h| Hash::Sha1(h.to_string())).unwrap_or(Hash::None),
                            size: f["fileLength"].as_u64().filter(|s| *s > 0),
                        });
                    }
                    None => blocked.push(file_name),
                }
            }
        }
        http::download_all(client, dls, concurrency, &format!("Downloading {} files", m.name), rep).await?;
        rep.report("Copying pack settings", 0, 1);
        let pack = pack.to_path_buf();
        let gd2 = gd.clone();
        tokio::task::spawn_blocking(move || crate::mrpack::extract_overrides(&pack, &gd2)).await.map_err(|e| Error::other(e.to_string()))??;
        Ok(blocked)
    }
    .await;
    match result {
        Ok(blocked) => {
            rep.finish(&format!("Imported {}", m.name));
            Ok((inst, blocked))
        }
        Err(e) => {
            let _ = instances::delete(paths, &inst.id);
            Err(e)
        }
    }
}

/// Downloads a modpack from CurseForge and imports it.
pub async fn install_modpack(paths: &Paths, client: &reqwest::Client, key: &str, project_id: &str, file_id: Option<&str>, group: Option<String>, concurrency: usize, rep: &Reporter) -> Result<(Instance, Vec<String>)> {
    let m = mod_info(client, key, project_id).await?;
    let title = m["name"].as_str().unwrap_or("Modpack").to_string();
    let ver = match file_id {
        Some(f) => file_to_version(&get(client, key, &format!("{API}/mods/{}/files/{}", num(project_id)?, num(f)?)).await?["data"]),
        None => versions(client, key, project_id, None, None).await?.into_iter().next().ok_or_else(|| Error::NotFound(format!("{title} has no files.")))?,
    };
    let file = &ver.files[0];
    if file.url.is_empty() {
        return Err(blocked(&title, m["slug"].as_str().unwrap_or(""), "modpacks"));
    }
    let dest = paths.cache().join("curseforge").join(format!("{}.zip", num(&ver.id)?));
    http::download_all(client, vec![Download::new(file.url.clone(), dest.clone(), Hash::None)], 1, &format!("Downloading {title}"), rep).await?;
    let (mut inst, blocked) = import(paths, client, key, &dest, Some(title), group, concurrency, rep).await?;
    if let Some(info) = inst.modpack.as_mut() {
        info.project_id = Some(project_id.to_string());
        instances::save(paths, &inst)?;
    }
    Ok((inst, blocked))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn maps_files() {
        let f = serde_json::json!({"id": 5, "modId": 9, "displayName": "JEI 15.2", "fileName": "jei.jar", "downloadUrl": null,
            "fileLength": 100, "gameVersions": ["1.20.1", "Forge", "Client"], "hashes": [{"value": "abc", "algo": 1}, {"value": "x", "algo": 2}],
            "dependencies": [{"modId": 3, "relationType": 3}, {"modId": 4, "relationType": 2}], "releaseType": 2});
        let v = file_to_version(&f);
        assert_eq!(v.id, "cf:5");
        assert_eq!(v.project_id, "cf:9");
        assert_eq!(v.game_versions, ["1.20.1"]);
        assert_eq!(v.loaders, ["forge"]);
        assert_eq!(v.files[0].url, "");
        assert_eq!(v.files[0].hashes["sha1"], "abc");
        assert_eq!(v.dependencies.len(), 1);
        assert_eq!(v.version_type, "beta");
    }

    #[test]
    fn manifest_loaders() {
        let m: Manifest = serde_json::from_str(r#"{"minecraft":{"version":"1.20.1","modLoaders":[{"id":"forge-47.2.0","primary":true}]},
            "name":"Pack","version":"1.0","files":[{"projectID":1,"fileID":2}],"overrides":"overrides"}"#).unwrap();
        assert!(matches!(manifest_loader(&m).unwrap(), Loader::Forge { version } if version == "1.20.1-47.2.0"));
        assert!(m.files[0].required);
    }
}
