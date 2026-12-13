//! Updates for the mods, resource packs and shaders in an instance.
//!
//! Every file Modrinth recognises (see [`content_meta`]) is checked with
//! `POST /version_files/update`, which returns the newest version of each project for the
//! instance's Minecraft version and loader. If that version's file isn't the one on disk,
//! there's an update. This covers files from Aurora, modpacks, or added by hand.

use std::collections::HashMap;

use serde::{Deserialize, Serialize};

use crate::content_meta;
use crate::http::{self, Download, Hash};
use crate::instances::{self, Instance};
use crate::modrinth::{self, Version};
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{Error, Result};

const API: &str = "https://api.modrinth.com/v2";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ContentUpdate {
    /// The file on disk now (may end in `.disabled`).
    pub file_name: String,
    pub project_id: String,
    pub title: String,
    pub current_version: Option<String>,
    pub version_id: String,
    pub version_number: String,
    /// `release`, `beta` or `alpha`.
    pub version_type: String,
    pub new_file: String,
    url: String,
    sha1: String,
    size: u64,
}

/// Loader names Modrinth uses for each content folder.
fn loaders(inst: &Instance, kind: &str) -> Vec<&'static str> {
    match kind {
        "mods" => inst.loader.modrinth_names(),
        "resourcepacks" => vec!["minecraft"],
        "shaderpacks" => vec!["iris", "optifine", "canvas", "vanilla"],
        _ => vec![],
    }
}

/// Files in `kind` (mods, resourcepacks, shaderpacks) that have a newer version on Modrinth.
pub async fn check(paths: &Paths, client: &reqwest::Client, inst: &Instance, kind: &str) -> Result<Vec<ContentUpdate>> {
    instances::content_dir(paths, &inst.id, kind)?;
    let loaders = loaders(inst, kind);
    if loaders.is_empty() {
        return Ok(vec![]);
    }
    let files = content_meta::identify_files(paths, client, &inst.id, kind).await?;
    let known: Vec<&(String, String, content_meta::FileMeta)> = files.iter().filter(|(_, _, m)| m.project_id.is_some()).collect();
    if known.is_empty() {
        return Ok(vec![]);
    }

    let mut latest: HashMap<String, Version> = HashMap::new();
    let hashes: Vec<&str> = known.iter().map(|(_, s, _)| s.as_str()).collect();
    for chunk in hashes.chunks(400) {
        let body = serde_json::json!({ "hashes": chunk, "algorithm": "sha1", "loaders": loaders, "game_versions": [inst.mc_version] });
        let r: HashMap<String, Version> = client.post(format!("{API}/version_files/update")).json(&body).send().await?.error_for_status()?.json().await?;
        latest.extend(r);
    }

    let mut out = vec![];
    for (name, sha, meta) in known {
        let Some(v) = latest.get(sha) else { continue };
        // Already the newest: one of its files is this file.
        if v.files.iter().any(|f| f.hashes.get("sha1").is_some_and(|h| h.eq_ignore_ascii_case(sha))) {
            continue;
        }
        let Some(f) = v.files.iter().find(|f| f.primary).or(v.files.first()) else { continue };
        let Some(new_sha) = f.hashes.get("sha1") else { continue };
        if f.filename.contains(['/', '\\']) || f.filename.starts_with('.') {
            continue;
        }
        out.push(ContentUpdate {
            file_name: name.clone(),
            project_id: v.project_id.clone(),
            title: meta.title.clone().unwrap_or_else(|| name.clone()),
            current_version: meta.version.clone(),
            version_id: v.id.clone(),
            version_number: v.version_number.clone(),
            version_type: v.version_type.clone(),
            new_file: f.filename.clone(),
            url: f.url.clone(),
            sha1: new_sha.clone(),
            size: f.size,
        });
    }
    out.sort_by(|a, b| a.title.to_lowercase().cmp(&b.title.to_lowercase()));
    Ok(out)
}

/// Updates the named files (all available updates when `files` is empty).
/// New files are downloaded and checked first; old ones are only replaced once every
/// download has worked. Files that were turned off stay off. Returns the updated titles.
pub async fn apply(paths: &Paths, client: &reqwest::Client, inst: &Instance, kind: &str, files: &[String], rep: &Reporter) -> Result<Vec<String>> {
    let updates: Vec<ContentUpdate> = check(paths, client, inst, kind).await?.into_iter().filter(|u| files.is_empty() || files.contains(&u.file_name)).collect();
    if updates.is_empty() {
        rep.finish("Everything is up to date");
        return Ok(vec![]);
    }
    let dir = instances::content_dir(paths, &inst.id, kind)?;
    let staging = paths.instance(&inst.id).join(".update-staging");
    let _ = std::fs::remove_dir_all(&staging);
    std::fs::create_dir_all(&staging)?;

    let label = if updates.len() == 1 { format!("Updating {}", updates[0].title) } else { format!("Updating {} files", updates.len()) };
    let downloads = updates
        .iter()
        .enumerate()
        // One subfolder each, in case two updates share a file name.
        .map(|(i, u)| Download { urls: vec![u.url.clone()], path: staging.join(i.to_string()).join(&u.new_file), hash: Hash::Sha1(u.sha1.clone()), size: Some(u.size) })
        .collect();
    if let Err(e) = http::download_all(client, downloads, 6, &label, rep).await {
        let _ = std::fs::remove_dir_all(&staging);
        return Err(e);
    }

    let mut idx = modrinth::load_index(paths, &inst.id);
    let mut done = vec![];
    for (i, u) in updates.iter().enumerate() {
        let old = dir.join(&u.file_name);
        if !old.exists() {
            continue; // Deleted while downloading.
        }
        let off = u.file_name.ends_with(".disabled");
        let dest = dir.join(if off { format!("{}.disabled", u.new_file) } else { u.new_file.clone() });
        if dest != old && dest.exists() {
            // Another file already has the new name; leave both alone.
            continue;
        }
        std::fs::remove_file(&old)?;
        std::fs::rename(staging.join(i.to_string()).join(&u.new_file), &dest)?;
        if let Some(item) = idx.items.iter_mut().find(|it| it.project_id == u.project_id) {
            item.version_id = u.version_id.clone();
            item.file_name = u.new_file.clone();
        }
        done.push(u.title.clone());
    }
    let _ = std::fs::remove_dir_all(&staging);
    modrinth::save_index(paths, &inst.id, &idx)?;
    rep.finish(&match done.len() {
        0 => "Nothing was updated".to_string(),
        1 => format!("Updated {}", done[0]),
        n => format!("Updated {n} files"),
    });
    if done.is_empty() && !updates.is_empty() {
        return Err(Error::other("Files changed while updating. Check again."));
    }
    Ok(done)
}
