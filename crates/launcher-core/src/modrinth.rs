//! Modrinth API: search, versions, installing mods / resource packs / shaders / modpacks.

use std::collections::HashSet;

use serde::{Deserialize, Serialize};

use crate::http::{self, Download, Hash};
use crate::instances::{self, Instance};
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{Error, Result};

const API: &str = "https://api.modrinth.com/v2";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchHit {
    pub project_id: String,
    pub slug: String,
    pub title: String,
    pub description: String,
    #[serde(default)]
    pub icon_url: Option<String>,
    pub downloads: u64,
    #[serde(default)]
    pub follows: u64,
    pub author: String,
    #[serde(default)]
    pub categories: Vec<String>,
    pub project_type: String,
    #[serde(default)]
    pub date_modified: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchResult {
    pub hits: Vec<SearchHit>,
    pub offset: u32,
    pub limit: u32,
    pub total_hits: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VersionFile {
    pub url: String,
    pub filename: String,
    pub primary: bool,
    pub hashes: std::collections::HashMap<String, String>,
    pub size: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Dependency {
    pub version_id: Option<String>,
    pub project_id: Option<String>,
    pub dependency_type: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Version {
    pub id: String,
    pub project_id: String,
    pub name: String,
    pub version_number: String,
    pub game_versions: Vec<String>,
    pub loaders: Vec<String>,
    pub files: Vec<VersionFile>,
    #[serde(default)]
    pub dependencies: Vec<Dependency>,
    #[serde(default)]
    pub date_published: String,
    #[serde(default)]
    pub version_type: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Project {
    pub id: String,
    pub slug: String,
    pub title: String,
    pub description: String,
    pub project_type: String,
    #[serde(default)]
    pub icon_url: Option<String>,
    #[serde(default)]
    pub body: String,
}

#[derive(Debug, Clone, Default, Deserialize)]
pub struct SearchQuery {
    pub query: String,
    /// mod, modpack, resourcepack, shader
    pub project_type: String,
    pub game_version: Option<String>,
    pub loader: Option<String>,
    /// relevance, downloads, follows, newest, updated
    pub sort: Option<String>,
    pub offset: u32,
    pub limit: u32,
    /// Modrinth categories that must all match (e.g. `decoration`, `optimization`).
    #[serde(default)]
    pub categories: Vec<String>,
    /// A ready-made filter: `builders` (the hand-picked builder mods) or
    /// `builders-<group>` for one group of [`BUILDER_GROUPS`].
    #[serde(default)]
    pub preset: Option<String>,
}

/// Hand-picked building and decoration mods (Modrinth slugs), grouped for the
/// "For builders" filter. Modrinth's own "decoration" category is mostly visual
/// and world-generation mods, so builders get this list instead.
pub const BUILDER_GROUPS: &[(&str, &[&str])] = &[
    ("tools", &["axiom", "dbtools", "worldedit", "effortless-building", "effortless", "jakes-build-tools", "chais-build-tools", "mech-trowel"]),
    ("schematics", &["litematica", "syncmatica", "schematicpreview", "buildprint", "blueprints"]),
    ("blocks", &["rechiseled", "chisel-reborn", "chipped", "twigs", "dawn-of-time", "artsandcrafts", "urban-decor", "ytones", "spelunkers-palette"]),
    ("macaw", &["macaws-windows", "macaws-fences-and-walls", "macaws-bridges", "macaws-doors", "macaws-roofs", "macaws-stairs",
        "macaws-furniture", "macaws-trapdoors", "macaws-paths-and-pavings", "macaws-paintings", "macaws-lights-and-lamps", "macaws-holidays"]),
    ("furniture", &["handcrafted", "another-furniture", "cluttered", "supplementaries", "comforts", "paladins-furniture",
        "ketkets-furnicraft", "furnitury", "immersive-furniture", "every-compat"]),
];

/// Slug to project id, filled the first time a builder filter is used.
static BUILDER_IDS: std::sync::Mutex<Option<std::collections::HashMap<String, String>>> = std::sync::Mutex::new(None);

async fn builder_ids(client: &reqwest::Client) -> Result<std::collections::HashMap<String, String>> {
    if let Some(m) = BUILDER_IDS.lock().unwrap().clone() {
        return Ok(m);
    }
    let slugs: Vec<&str> = BUILDER_GROUPS.iter().flat_map(|(_, s)| s.iter().copied()).collect();
    let mut m = std::collections::HashMap::new();
    for chunk in slugs.chunks(25) {
        for p in projects(client, chunk).await? {
            m.insert(p.slug.clone(), p.id);
        }
    }
    *BUILDER_IDS.lock().unwrap() = Some(m.clone());
    Ok(m)
}

/// Facet groups for a preset: `builders` (every group) or `builders-<group>`.
async fn preset_facets(client: &reqwest::Client, preset: &str) -> Result<Vec<Vec<String>>> {
    let Some(rest) = preset.strip_prefix("builders") else { return Ok(vec![]) };
    let group = rest.strip_prefix('-');
    let ids = builder_ids(client).await?;
    let facet: Vec<String> = BUILDER_GROUPS
        .iter()
        .filter(|(g, _)| group.map_or(true, |x| x == *g))
        .flat_map(|(_, slugs)| slugs.iter())
        .filter_map(|slug| ids.get(*slug).map(|id| format!("project_id:{id}")))
        .collect();
    if facet.is_empty() {
        return Err(Error::other("Couldn't load the builder mod list from Modrinth"));
    }
    Ok(vec![facet])
}

pub async fn search(client: &reqwest::Client, q: &SearchQuery) -> Result<SearchResult> {
    let mut facets: Vec<Vec<String>> = vec![vec![format!("project_type:{}", q.project_type)]];
    if let Some(v) = q.game_version.as_ref().filter(|v| !v.is_empty()) {
        facets.push(vec![format!("versions:{v}")]);
    }
    if q.project_type == "mod" {
        // The target instance's loader(s), comma-separated (Quilt also runs Fabric mods).
        let l = q.loader.clone().unwrap_or_else(|| "fabric".into());
        facets.push(l.split(',').map(|x| format!("categories:{}", x.trim())).collect());
    } else if q.project_type == "modpack" {
        // Packs Aurora can install.
        let l = q.loader.clone().unwrap_or_else(|| "fabric,quilt,forge,neoforge".into());
        facets.push(l.split(',').map(|x| format!("categories:{}", x.trim())).collect());
    }
    for c in &q.categories {
        facets.push(vec![format!("categories:{c}")]);
    }
    if let Some(p) = q.preset.as_deref().filter(|_| q.project_type == "mod") {
        facets.extend(preset_facets(client, p).await?);
    }
    let facets = serde_json::to_string(&facets)?;
    let url = format!(
        "{API}/search?query={}&facets={}&index={}&offset={}&limit={}",
        urlencoding::encode(&q.query),
        urlencoding::encode(&facets),
        q.sort.as_deref().unwrap_or("relevance"),
        q.offset,
        q.limit.clamp(1, 100)
    );
    http::get_json(client, &url).await
}

pub async fn project(client: &reqwest::Client, id: &str) -> Result<Project> {
    http::get_json(client, &format!("{API}/project/{}", urlencoding::encode(id))).await
}

pub async fn versions(client: &reqwest::Client, project_id: &str, loaders: &[&str], game_versions: &[&str]) -> Result<Vec<Version>> {
    let mut url = format!("{API}/project/{}/version", urlencoding::encode(project_id));
    let mut params = vec![];
    if !loaders.is_empty() {
        params.push(format!("loaders={}", urlencoding::encode(&serde_json::to_string(loaders)?)));
    }
    if !game_versions.is_empty() {
        params.push(format!("game_versions={}", urlencoding::encode(&serde_json::to_string(game_versions)?)));
    }
    if !params.is_empty() {
        url = format!("{url}?{}", params.join("&"));
    }
    http::get_json(client, &url).await
}

pub async fn version(client: &reqwest::Client, id: &str) -> Result<Version> {
    http::get_json(client, &format!("{API}/version/{}", urlencoding::encode(id))).await
}

/// Record of what Aurora installed from Modrinth, so the browser can show "Installed".
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct ContentIndex {
    pub items: Vec<InstalledItem>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct InstalledItem {
    pub project_id: String,
    pub version_id: String,
    pub file_name: String,
    pub folder: String,
    pub title: String,
}

fn index_path(paths: &Paths, id: &str) -> std::path::PathBuf {
    paths.instance(id).join("content-index.json")
}

pub fn load_index(paths: &Paths, id: &str) -> ContentIndex {
    let mut idx: ContentIndex = std::fs::read(index_path(paths, id))
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default();
    // Drop entries whose files were deleted by hand.
    let gd = instances::game_dir(paths, id);
    idx.items.retain(|i| {
        let p = gd.join(&i.folder).join(&i.file_name);
        p.exists() || p.with_file_name(format!("{}.disabled", i.file_name)).exists()
    });
    idx
}

pub(crate) fn save_index(paths: &Paths, id: &str, idx: &ContentIndex) -> Result<()> {
    std::fs::write(index_path(paths, id), serde_json::to_vec_pretty(idx)?)?;
    Ok(())
}

pub(crate) fn folder_for(project_type: &str) -> Result<&'static str> {
    match project_type {
        "mod" => Ok("mods"),
        "resourcepack" => Ok("resourcepacks"),
        "shader" => Ok("shaderpacks"),
        other => Err(Error::other(format!("Can't install {other} into an instance"))),
    }
}

fn loaders_for(project_type: &str, inst: &Instance) -> Vec<&'static str> {
    match project_type {
        "mod" => inst.loader.modrinth_names(),
        _ => vec![],
    }
}

/// Installs a project (and its required dependencies) into an instance.
/// `version_id` picks a specific version; otherwise the newest compatible one.
pub async fn install_into(
    paths: &Paths,
    client: &reqwest::Client,
    inst: &Instance,
    project_id: &str,
    version_id: Option<&str>,
    rep: &Reporter,
) -> Result<Vec<String>> {
    let mut idx = load_index(paths, &inst.id);
    let mut seen: HashSet<String> = idx.items.iter().map(|i| i.project_id.clone()).collect();
    let mut queue = vec![(project_id.to_string(), version_id.map(String::from), true)];
    let mut installed = vec![];
    let gd = instances::game_dir(paths, &inst.id);

    while let Some((pid, vid, explicit)) = queue.pop() {
        if !explicit && seen.contains(&pid) {
            continue;
        }
        let proj = project(client, &pid).await?;
        if proj.project_type == "mod" && inst.loader.modrinth_name().is_none() {
            return Err(Error::other("This is a vanilla instance. Mods need a Fabric or Legacy Fabric instance."));
        }
        let folder = folder_for(&proj.project_type)?;
        let ver = match &vid {
            Some(v) => version(client, v).await?,
            None => {
                let vs = versions(client, &proj.id, &loaders_for(&proj.project_type, inst), &[&inst.mc_version]).await?;
                vs.into_iter()
                    .next()
                    .ok_or_else(|| Error::NotFound(format!("{} has no version for Minecraft {}.", proj.title, inst.mc_version)))?
            }
        };
        let file = ver
            .files
            .iter()
            .find(|f| f.primary)
            .or(ver.files.first())
            .ok_or_else(|| Error::NotFound(format!("{} has no files", proj.title)))?;
        if file.filename.contains(['/', '\\']) {
            return Err(Error::other("bad file name from Modrinth"));
        }

        // Replace an older version of the same project, keeping it off if the player turned it off.
        let mut was_disabled = false;
        if let Some(old) = idx.items.iter().find(|i| i.project_id == proj.id).cloned() {
            let p = gd.join(&old.folder).join(&old.file_name);
            let off = p.with_file_name(format!("{}.disabled", old.file_name));
            was_disabled = off.exists() && !p.exists();
            let _ = std::fs::remove_file(&p);
            let _ = std::fs::remove_file(off);
            idx.items.retain(|i| i.project_id != proj.id);
        }

        let hash = file
            .hashes
            .get("sha512")
            .map(|h| Hash::Sha512(h.clone()))
            .or_else(|| file.hashes.get("sha1").map(|h| Hash::Sha1(h.clone())))
            .unwrap_or(Hash::None);
        let dest = gd.join(folder).join(&file.filename);
        rep.report(&format!("Installing {}", proj.title), 0, 1);
        http::download_all(client, vec![Download { urls: vec![file.url.clone()], path: dest.clone(), hash, size: Some(file.size) }], 1, &format!("Installing {}", proj.title), rep).await?;
        if was_disabled {
            std::fs::rename(&dest, dest.with_file_name(format!("{}.disabled", file.filename)))?;
        }

        idx.items.push(InstalledItem {
            project_id: proj.id.clone(),
            version_id: ver.id.clone(),
            file_name: file.filename.clone(),
            folder: folder.to_string(),
            title: proj.title.clone(),
        });
        seen.insert(proj.id.clone());
        installed.push(proj.title.clone());

        for d in ver.dependencies.iter().filter(|d| d.dependency_type == "required") {
            match (&d.project_id, &d.version_id) {
                (Some(p), v) if !seen.contains(p) => queue.push((p.clone(), v.clone(), false)),
                (None, Some(v)) => {
                    let dv = version(client, v).await?;
                    if !seen.contains(&dv.project_id) {
                        queue.push((dv.project_id, Some(dv.id), false));
                    }
                }
                _ => {}
            }
        }
    }
    save_index(paths, &inst.id, &idx)?;
    rep.finish("Installed");
    Ok(installed)
}

/// Downloads a modpack's .mrpack and imports it as a new instance.
pub async fn install_modpack(
    paths: &Paths,
    client: &reqwest::Client,
    project_id: &str,
    version_id: Option<&str>,
    group: Option<String>,
    concurrency: usize,
    rep: &Reporter,
) -> Result<Instance> {
    let proj = project(client, project_id).await?;
    if proj.project_type != "modpack" {
        return Err(Error::other(format!("{} isn't a modpack", proj.title)));
    }
    let ver = match version_id {
        Some(v) => version(client, v).await?,
        None => versions(client, &proj.id, &["fabric"], &[])
            .await?
            .into_iter()
            .next()
            .ok_or_else(|| Error::NotFound(format!("{} has no Fabric versions.", proj.title)))?,
    };
    let file = ver
        .files
        .iter()
        .find(|f| f.primary && f.filename.ends_with(".mrpack"))
        .or_else(|| ver.files.iter().find(|f| f.filename.ends_with(".mrpack")))
        .ok_or_else(|| Error::NotFound("This version has no .mrpack file".into()))?;
    let tmp = paths.cache().join(format!("{}.mrpack", ver.id));
    let hash = file.hashes.get("sha512").map(|h| Hash::Sha512(h.clone())).unwrap_or(Hash::None);
    http::download_all(client, vec![Download { urls: vec![file.url.clone()], path: tmp.clone(), hash, size: Some(file.size) }], 1, &format!("Downloading {}", proj.title), rep).await?;

    let icon_url = proj.icon_url.clone();
    let mut inst = crate::mrpack::import(paths, client, &tmp, None, group, concurrency, rep).await;
    let _ = std::fs::remove_file(&tmp);
    if let Ok(i) = &mut inst {
        if let Some(mp) = &mut i.modpack {
            mp.project_id = Some(proj.id.clone());
        }
        // Use the pack's icon.
        if let Some(url) = icon_url {
            let ext = url.rsplit('.').next().filter(|e| ["png", "jpg", "jpeg", "gif", "webp"].contains(e)).unwrap_or("png").to_string();
            let file = format!("icon.{ext}");
            let p = paths.instance(&i.id).join(&file);
            if http::download_all(client, vec![Download::new(url, p, Hash::None)], 1, "Icon", &Reporter::noop()).await.is_ok() {
                i.icon = instances::Icon::Custom { file };
            }
        }
        instances::save(paths, i)?;
    }
    inst
}

/// Projects looked up by slug or id in one request.
pub async fn projects(client: &reqwest::Client, ids: &[&str]) -> Result<Vec<Project>> {
    let q = serde_json::to_string(ids)?;
    http::get_json(client, &format!("{API}/projects?ids={}", urlencoding::encode(&q))).await
}

/// Makes sure each project (by slug) is installed at its newest compatible version.
/// Missing or incompatible projects are reported, not treated as errors.
pub async fn ensure_projects(
    paths: &Paths,
    client: &reqwest::Client,
    inst: &Instance,
    slugs: &[&str],
    rep: &Reporter,
) -> Result<Vec<String>> {
    let mut notes = vec![];
    if slugs.is_empty() {
        return Ok(notes);
    }
    let found = projects(client, slugs).await?;
    let installed = load_index(paths, &inst.id);
    // Mods that came with a modpack or were added by hand: leave them alone, and never add a
    // second copy (two Fabric APIs, say, would stop the game from starting).
    let ours: std::collections::HashSet<&str> = installed.items.iter().map(|i| i.project_id.as_str()).collect();
    let already: std::collections::HashSet<String> = crate::content_meta::identify(paths, client, &inst.id, "mods")
        .await
        .map(|m| m.into_values().filter_map(|f| f.project_id).collect())
        .unwrap_or_default();
    for slug in slugs {
        let Some(proj) = found.iter().find(|p| p.slug == *slug || p.id == *slug) else {
            notes.push(format!("{slug} isn't on Modrinth"));
            continue;
        };
        if already.contains(&proj.id) && !ours.contains(proj.id.as_str()) {
            continue;
        }
        let loaders = loaders_for(&proj.project_type, inst);
        let latest = match versions(client, &proj.id, &loaders, &[&inst.mc_version]).await {
            Ok(v) => v.into_iter().next(),
            Err(e) => {
                notes.push(format!("{}: {e}", proj.title));
                continue;
            }
        };
        let Some(latest) = latest else {
            notes.push(format!("{} has no version for Minecraft {} yet", proj.title, inst.mc_version));
            continue;
        };
        if installed.items.iter().any(|i| i.project_id == proj.id && i.version_id == latest.id) {
            continue;
        }
        if let Err(e) = install_into(paths, client, inst, &proj.id, Some(&latest.id), rep).await {
            notes.push(format!("{}: {e}", proj.title));
        }
    }
    Ok(notes)
}

#[cfg(test)]
mod builder_tests {
    #[test]
    fn builder_list_has_no_duplicates() {
        let all: Vec<&str> = super::BUILDER_GROUPS.iter().flat_map(|(_, s)| s.iter().copied()).collect();
        let set: std::collections::HashSet<_> = all.iter().collect();
        assert_eq!(all.len(), set.len());
        assert_eq!(all.len(), 44);
    }
}
