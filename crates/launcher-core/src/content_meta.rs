//! Names, icons and Modrinth projects for the files in an instance's
//! mods / resourcepacks / shaderpacks folders, however they got there
//! (Aurora, a modpack, or dropped in by hand).
//!
//! Two sources:
//! - The file itself: `fabric.mod.json`, `quilt.mod.json`, `mods.toml` or a pack's `pack.png`. Works offline.
//! - Modrinth: each file's SHA-1 is looked up with `POST /version_files`, which gives the project,
//!   its title and its icon.
//!
//! Results are cached per instance in `content-meta.json`, keyed by file hash, and
//! file hashes are cached by name, size and modified time, so a folder is only read once.

use std::collections::{HashMap, HashSet};
use std::io::Read;
use std::path::Path;

use serde::{Deserialize, Serialize};

use crate::instances;
use crate::paths::Paths;
use crate::{http, Result};

const API: &str = "https://api.modrinth.com/v2";
/// Embedded icons bigger than this are skipped (they're stored in the cache as data URLs).
const MAX_ICON_BYTES: usize = 192 * 1024;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct FileMeta {
    /// Project name (Modrinth title, or the name inside the file).
    pub title: Option<String>,
    /// Icon URL (Modrinth CDN) or a `data:` URL read from the file.
    pub icon: Option<String>,
    pub project_id: Option<String>,
    pub slug: Option<String>,
    pub version: Option<String>,
    pub description: Option<String>,
    /// Whether Modrinth has been asked about this hash (found or not).
    #[serde(default)]
    pub checked_remote: bool,
}

#[derive(Debug, Default, Serialize, Deserialize)]
struct Cache {
    /// "name|size|mtime" (name without `.disabled`) to SHA-1.
    #[serde(default)]
    files: HashMap<String, String>,
    /// SHA-1 to what's known about it.
    #[serde(default)]
    meta: HashMap<String, FileMeta>,
}

fn cache_path(paths: &Paths, id: &str) -> std::path::PathBuf {
    paths.instance(id).join("content-meta.json")
}

fn load_cache(paths: &Paths, id: &str) -> Cache {
    std::fs::read(cache_path(paths, id)).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default()
}

fn save_cache(paths: &Paths, id: &str, c: &Cache) {
    let _ = std::fs::write(cache_path(paths, id), serde_json::to_vec(c).unwrap_or_default());
}

fn data_url(bytes: &[u8], name: &str) -> String {
    use base64::Engine;
    let mime = if name.to_ascii_lowercase().ends_with(".jpg") || name.to_ascii_lowercase().ends_with(".jpeg") { "image/jpeg" } else { "image/png" };
    format!("data:{mime};base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes))
}

fn read_entry<R: Read + std::io::Seek>(zip: &mut zip::ZipArchive<R>, name: &str, limit: usize) -> Option<Vec<u8>> {
    let name = name.trim_start_matches('/');
    let f = zip.by_name(name).ok()?;
    if f.size() as usize > limit {
        return None;
    }
    let mut out = Vec::with_capacity(f.size() as usize);
    f.take(limit as u64 + 1).read_to_end(&mut out).ok()?;
    Some(out)
}

/// Picks the largest icon from a Fabric/Quilt `icon` field (a path, or a map of size to path).
fn icon_path(v: &serde_json::Value) -> Option<String> {
    match v {
        serde_json::Value::String(s) => Some(s.clone()),
        serde_json::Value::Object(m) => m
            .iter()
            .filter_map(|(k, v)| Some((k.parse::<u32>().unwrap_or(0), v.as_str()?.to_string())))
            .max_by_key(|(k, _)| *k)
            .map(|(_, p)| p),
        _ => None,
    }
}

/// `key = "value"` from a TOML file, without a TOML parser (first match wins).
fn toml_str(text: &str, key: &str) -> Option<String> {
    text.lines().find_map(|l| {
        let l = l.trim();
        let rest = l.strip_prefix(key)?.trim_start().strip_prefix('=')?.trim();
        let rest = rest.strip_prefix('"')?;
        Some(rest[..rest.find('"')?].to_string())
    })
}

/// What the file says about itself.
fn read_embedded(path: &Path) -> FileMeta {
    let mut m = FileMeta::default();
    let Ok(f) = std::fs::File::open(path) else { return m };
    let Ok(mut zip) = zip::ZipArchive::new(std::io::BufReader::new(f)) else { return m };
    let mut icon: Option<String> = None;

    if let Some(j) = read_entry(&mut zip, "fabric.mod.json", 512 * 1024).and_then(|b| serde_json::from_slice::<serde_json::Value>(&b).ok()) {
        m.title = j["name"].as_str().map(String::from);
        m.version = j["version"].as_str().map(String::from);
        m.description = j["description"].as_str().map(String::from);
        icon = icon_path(&j["icon"]);
    } else if let Some(j) = read_entry(&mut zip, "quilt.mod.json", 512 * 1024).and_then(|b| serde_json::from_slice::<serde_json::Value>(&b).ok()) {
        let q = &j["quilt_loader"];
        m.title = q["metadata"]["name"].as_str().map(String::from);
        m.version = q["version"].as_str().map(String::from);
        m.description = q["metadata"]["description"].as_str().map(String::from);
        icon = icon_path(&q["metadata"]["icon"]);
    } else if let Some(t) = read_entry(&mut zip, "META-INF/neoforge.mods.toml", 512 * 1024)
        .or_else(|| read_entry(&mut zip, "META-INF/mods.toml", 512 * 1024))
        .and_then(|b| String::from_utf8(b).ok())
    {
        m.title = toml_str(&t, "displayName");
        m.version = toml_str(&t, "version").filter(|v| !v.contains("${"));
        icon = toml_str(&t, "logoFile");
    } else if let Some(j) = read_entry(&mut zip, "pack.mcmeta", 256 * 1024).and_then(|b| serde_json::from_slice::<serde_json::Value>(&b).ok()) {
        m.description = j["pack"]["description"].as_str().map(String::from);
    }
    let icon = icon.or_else(|| zip.by_name("pack.png").ok().map(|_| "pack.png".to_string()));
    if let Some(p) = icon {
        if let Some(b) = read_entry(&mut zip, &p, MAX_ICON_BYTES) {
            m.icon = Some(data_url(&b, &p));
        }
    }
    m
}

/// File names in a content folder, with each file's SHA-1, reading only files not seen before.
fn hashes(paths: &Paths, id: &str, kind: &str, cache: &mut Cache) -> Vec<(String, String)> {
    let Ok(dir) = instances::content_dir(paths, id, kind) else { return vec![] };
    let Ok(rd) = std::fs::read_dir(&dir) else { return vec![] };
    let mut out = vec![];
    let mut keep = HashSet::new();
    for e in rd.flatten() {
        let Ok(meta) = e.metadata() else { continue };
        if !meta.is_file() {
            continue;
        }
        let name = e.file_name().to_string_lossy().to_string();
        if name.starts_with('.') {
            continue;
        }
        let mtime = meta.modified().ok().and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok()).map(|d| d.as_secs()).unwrap_or(0);
        let key = format!("{kind}/{}|{}|{mtime}", name.trim_end_matches(".disabled"), meta.len());
        let sha = match cache.files.get(&key) {
            Some(s) => s.clone(),
            None => match http::sha1_file(&e.path()) {
                Ok(s) => {
                    cache.files.insert(key.clone(), s.clone());
                    s
                }
                Err(_) => continue,
            },
        };
        keep.insert(key);
        if !cache.meta.contains_key(&sha) {
            cache.meta.insert(sha.clone(), read_embedded(&e.path()));
        }
        out.push((name, sha));
    }
    // Forget files from this folder that are gone.
    let prefix = format!("{kind}/");
    cache.files.retain(|k, _| !k.starts_with(&prefix) || keep.contains(k));
    out
}

/// What's known about each file, by file name, from the files alone. Fast and offline.
pub fn local(paths: &Paths, id: &str, kind: &str) -> HashMap<String, FileMeta> {
    let mut cache = load_cache(paths, id);
    let files = hashes(paths, id, kind, &mut cache);
    save_cache(paths, id, &cache);
    files.into_iter().filter_map(|(n, s)| Some((n, cache.meta.get(&s)?.clone()))).collect()
}

#[derive(Deserialize)]
struct RemoteVersion {
    project_id: String,
    #[serde(default)]
    version_number: String,
}

#[derive(Deserialize, Clone)]
struct RemoteProject {
    id: String,
    slug: String,
    title: String,
    #[serde(default)]
    description: String,
    #[serde(default)]
    icon_url: Option<String>,
}

/// Like [`local`], and also asks Modrinth about files it hasn't checked yet.
/// If Modrinth can't be reached, returns what's known locally.
pub async fn identify(paths: &Paths, client: &reqwest::Client, id: &str, kind: &str) -> Result<HashMap<String, FileMeta>> {
    Ok(identify_files(paths, client, id, kind).await?.into_iter().map(|(n, _, m)| (n, m)).collect())
}

/// Like [`identify`], as (file name, SHA-1, what's known) for each file.
pub async fn identify_files(paths: &Paths, client: &reqwest::Client, id: &str, kind: &str) -> Result<Vec<(String, String, FileMeta)>> {
    let (paths2, id2, kind2) = (paths.clone(), id.to_string(), kind.to_string());
    let (mut cache, files) = tokio::task::spawn_blocking(move || {
        let mut cache = load_cache(&paths2, &id2);
        let files = hashes(&paths2, &id2, &kind2, &mut cache);
        (cache, files)
    })
    .await
    .map_err(|e| crate::Error::other(e.to_string()))?;

    let unchecked: Vec<String> = files
        .iter()
        .map(|(_, s)| s.clone())
        .filter(|s| cache.meta.get(s).map(|m| !m.checked_remote).unwrap_or(true))
        .collect::<HashSet<_>>()
        .into_iter()
        .collect();

    if !unchecked.is_empty() {
        if let Ok(found) = lookup(client, &unchecked).await {
            for sha in &unchecked {
                let m = cache.meta.entry(sha.clone()).or_default();
                m.checked_remote = true;
                if let Some((v, p)) = found.get(sha) {
                    m.project_id = Some(p.id.clone());
                    m.slug = Some(p.slug.clone());
                    m.title = Some(p.title.clone());
                    if !p.description.is_empty() {
                        m.description = Some(p.description.clone());
                    }
                    if p.icon_url.is_some() {
                        m.icon = p.icon_url.clone();
                    }
                    if !v.version_number.is_empty() {
                        m.version = Some(v.version_number.clone());
                    }
                }
            }
        }
    }
    save_cache(paths, id, &cache);
    Ok(files.into_iter().filter_map(|(n, s)| { let m = cache.meta.get(&s)?.clone(); Some((n, s, m)) }).collect())
}

/// SHA-1 to (version, project) for every hash Modrinth knows.
async fn lookup(client: &reqwest::Client, hashes: &[String]) -> Result<HashMap<String, (RemoteVersion, RemoteProject)>> {
    let mut versions: HashMap<String, RemoteVersion> = HashMap::new();
    for chunk in hashes.chunks(400) {
        let body = serde_json::json!({ "hashes": chunk, "algorithm": "sha1" });
        let r: HashMap<String, RemoteVersion> = client.post(format!("{API}/version_files")).json(&body).send().await?.error_for_status()?.json().await?;
        versions.extend(r);
    }
    let ids: Vec<String> = versions.values().map(|v| v.project_id.clone()).collect::<HashSet<_>>().into_iter().collect();
    let mut projects: HashMap<String, RemoteProject> = HashMap::new();
    for chunk in ids.chunks(80) {
        let q = serde_json::to_string(chunk)?;
        let r: Vec<RemoteProject> = http::get_json(client, &format!("{API}/projects?ids={}", urlencoding::encode(&q))).await?;
        projects.extend(r.into_iter().map(|p| (p.id.clone(), p)));
    }
    Ok(versions.into_iter().filter_map(|(sha, v)| Some((sha, (projects.get(&v.project_id).cloned()?, v)))).map(|(s, (p, v))| (s, (v, p))).collect())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn toml_values() {
        let t = "modLoader=\"javafml\"\n[[mods]]\nmodId=\"x\"\nversion=\"${file.jarVersion}\"\ndisplayName = \"Macaw's Roofs\"\nlogoFile=\"logo.png\"\n";
        assert_eq!(toml_str(t, "displayName").as_deref(), Some("Macaw's Roofs"));
        assert_eq!(toml_str(t, "logoFile").as_deref(), Some("logo.png"));
    }

    #[test]
    fn icon_picks_largest() {
        let v = serde_json::json!({"16": "a.png", "128": "b.png", "64": "c.png"});
        assert_eq!(icon_path(&v).as_deref(), Some("b.png"));
    }

    #[test]
    fn reads_fabric_jar() {
        let dir = tempfile::tempdir().unwrap();
        let p = dir.path().join("m.jar");
        let f = std::fs::File::create(&p).unwrap();
        let mut z = zip::ZipWriter::new(f);
        let o = zip::write::SimpleFileOptions::default();
        use std::io::Write;
        z.start_file("fabric.mod.json", o).unwrap();
        z.write_all(br#"{"schemaVersion":1,"id":"m","name":"My Mod","version":"1.2","icon":"assets/m/icon.png"}"#).unwrap();
        z.start_file("assets/m/icon.png", o).unwrap();
        z.write_all(b"\x89PNG fake").unwrap();
        z.finish().unwrap();
        let m = read_embedded(&p);
        assert_eq!(m.title.as_deref(), Some("My Mod"));
        assert_eq!(m.version.as_deref(), Some("1.2"));
        assert!(m.icon.unwrap().starts_with("data:image/png;base64,"));
    }
}
