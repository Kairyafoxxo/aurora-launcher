//! Modrinth modpack (`.mrpack`) import.
//! Spec: https://support.modrinth.com/en/articles/8802351-modrinth-modpack-format-mrpack

use std::collections::HashMap;
use std::io::Read;
use std::path::Path;

use serde::{Deserialize, Serialize};

use crate::http::{self, Download, Hash};
use crate::instances::{self, Icon, Instance, Loader, ModpackInfo};
use crate::paths::{safe_join, Paths};
use crate::progress::Reporter;
use crate::{Error, Result};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PackIndex {
    pub format_version: u32,
    pub game: String,
    pub version_id: String,
    pub name: String,
    #[serde(default)]
    pub summary: Option<String>,
    #[serde(default)]
    pub files: Vec<PackFile>,
    pub dependencies: HashMap<String, String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PackFile {
    pub path: String,
    pub hashes: HashMap<String, String>,
    #[serde(default)]
    pub env: Option<HashMap<String, String>>,
    pub downloads: Vec<String>,
    #[serde(default)]
    pub file_size: Option<u64>,
}

/// Hosts Modrinth allows in packs. Anything else is refused so a pack
/// can't make the launcher fetch from arbitrary servers.
const ALLOWED_HOSTS: &[&str] = &["cdn.modrinth.com", "github.com", "raw.githubusercontent.com", "gitlab.com"];

fn url_allowed(url: &str) -> bool {
    let Some(rest) = url.strip_prefix("https://") else { return false };
    let host = rest.split(['/', '?', '#']).next().unwrap_or("").split(':').next().unwrap_or("");
    ALLOWED_HOSTS.contains(&host)
}

/// What the import dialog shows before installing.
#[derive(Debug, Clone, Serialize)]
pub struct PackSummary {
    pub name: String,
    pub version: String,
    pub summary: Option<String>,
    pub mc_version: String,
    pub loader: String,
    pub loader_version: Option<String>,
    pub file_count: usize,
    pub supported: bool,
    pub problem: Option<String>,
}

pub fn read_index(path: &Path) -> Result<PackIndex> {
    let mut z = zip::ZipArchive::new(std::fs::File::open(path)?)?;
    let mut s = String::new();
    z.by_name("modrinth.index.json")
        .map_err(|_| Error::Modpack("This file isn't a Modrinth modpack (no modrinth.index.json).".into()))?
        .read_to_string(&mut s)?;
    let idx: PackIndex = serde_json::from_str(&s)?;
    if idx.game != "minecraft" {
        return Err(Error::Modpack(format!("This pack is for {}, not Minecraft.", idx.game)));
    }
    if idx.format_version != 1 {
        return Err(Error::Modpack(format!("Unsupported pack format version {}.", idx.format_version)));
    }
    Ok(idx)
}

/// Works out the loader from the pack's dependencies.
pub fn loader_of(idx: &PackIndex) -> std::result::Result<Loader, String> {
    let d = &idx.dependencies;
    Ok(if let Some(v) = d.get("fabric-loader") {
        Loader::Fabric { version: v.clone() }
    } else if let Some(v) = d.get("quilt-loader") {
        Loader::Quilt { version: v.clone() }
    } else if let Some(v) = d.get("neoforge") {
        Loader::NeoForge { version: v.clone() }
    } else if let Some(v) = d.get("forge") {
        // Modrinth lists only Forge's own number; Forge's maven wants "<mc>-<forge>".
        let mc = d.get("minecraft").cloned().unwrap_or_default();
        Loader::Forge { version: if v.starts_with(&format!("{mc}-")) { v.clone() } else { format!("{mc}-{v}") } }
    } else {
        Loader::Vanilla
    })
}

pub fn summarize(path: &Path) -> Result<PackSummary> {
    let idx = read_index(path)?;
    let mc = idx.dependencies.get("minecraft").cloned().unwrap_or_default();
    let (loader, loader_version, problem) = match loader_of(&idx) {
        Ok(Loader::Vanilla) => ("Vanilla".to_string(), None, None),
        Ok(l) => {
            let v = l.fabric().map(|(_, v)| v.to_string()).or_else(|| l.forge().map(|(_, v)| v.to_string()));
            (l.display_name().to_string(), v, None)
        }
        Err(e) => ("Unsupported".to_string(), None, Some(e)),
    };
    let problem = problem.or_else(|| mc.is_empty().then(|| "The pack doesn't say which Minecraft version it needs.".into()));
    Ok(PackSummary {
        name: idx.name.clone(),
        version: idx.version_id.clone(),
        summary: idx.summary.clone(),
        mc_version: mc,
        loader,
        loader_version,
        file_count: idx.files.len(),
        supported: problem.is_none(),
        problem,
    })
}

/// Files that should be downloaded for the client.
pub fn client_downloads(idx: &PackIndex, game_dir: &Path) -> Result<Vec<Download>> {
    let mut out = vec![];
    for f in &idx.files {
        if f.env.as_ref().and_then(|e| e.get("client")).map(|c| c == "unsupported").unwrap_or(false) {
            continue;
        }
        let dest = safe_join(game_dir, &f.path)?;
        let urls: Vec<String> = f.downloads.iter().filter(|u| url_allowed(u)).cloned().collect();
        if urls.is_empty() {
            return Err(Error::Modpack(format!(
                "{} is hosted somewhere Modrinth packs aren't allowed to download from.",
                f.path
            )));
        }
        let hash = f
            .hashes
            .get("sha512")
            .map(|h| Hash::Sha512(h.clone()))
            .or_else(|| f.hashes.get("sha1").map(|h| Hash::Sha1(h.clone())))
            .ok_or_else(|| Error::Modpack(format!("{} has no hash", f.path)))?;
        out.push(Download { urls, path: dest, hash, size: f.file_size });
    }
    Ok(out)
}

/// Extracts `overrides/` then `client-overrides/` into the game folder.
pub fn extract_overrides(pack: &Path, game_dir: &Path) -> Result<usize> {
    let mut z = zip::ZipArchive::new(std::fs::File::open(pack)?)?;
    let mut count = 0;
    for prefix in ["overrides/", "client-overrides/"] {
        for i in 0..z.len() {
            let mut e = z.by_index(i)?;
            let name = e.name().replace('\\', "/");
            let Some(rel) = name.strip_prefix(prefix) else { continue };
            if rel.is_empty() {
                continue;
            }
            let out = safe_join(game_dir, rel)?;
            if e.is_dir() {
                std::fs::create_dir_all(&out)?;
                continue;
            }
            if let Some(p) = out.parent() {
                std::fs::create_dir_all(p)?;
            }
            let mut f = std::fs::File::create(&out)?;
            std::io::copy(&mut e, &mut f)?;
            count += 1;
        }
    }
    Ok(count)
}

/// Imports a .mrpack as a new instance. Cleans up if anything fails.
pub async fn import(
    paths: &Paths,
    client: &reqwest::Client,
    pack: &Path,
    name: Option<String>,
    group: Option<String>,
    concurrency: usize,
    rep: &Reporter,
) -> Result<Instance> {
    rep.report("Reading modpack", 0, 1);
    let idx = read_index(pack)?;
    let loader = loader_of(&idx).map_err(Error::Modpack)?;
    let mc = idx
        .dependencies
        .get("minecraft")
        .cloned()
        .ok_or_else(|| Error::Modpack("The pack doesn't say which Minecraft version it needs.".into()))?;

    let name = name.filter(|n| !n.trim().is_empty()).unwrap_or_else(|| idx.name.clone());
    let mut inst = instances::create(paths, &name, &mc, loader, group, Icon::Preset { name: "chest".into() })?;
    inst.modpack = Some(ModpackInfo { name: idx.name.clone(), version: idx.version_id.clone(), project_id: None });
    instances::save(paths, &inst)?;

    let result: Result<()> = async {
        let gd = instances::game_dir(paths, &inst.id);
        let dls = client_downloads(&idx, &gd)?;
        http::download_all(client, dls, concurrency, &format!("Downloading {} files", idx.name), rep).await?;
        rep.report("Copying pack settings", 0, 1);
        let pack = pack.to_path_buf();
        tokio::task::spawn_blocking(move || extract_overrides(&pack, &gd))
            .await
            .map_err(|e| Error::other(e.to_string()))??;
        Ok(())
    }
    .await;

    if let Err(e) = result {
        let _ = instances::delete(paths, &inst.id);
        return Err(e);
    }
    rep.finish(&format!("Imported {}", idx.name));
    Ok(inst)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    fn make_pack(dir: &Path, index: &str, extra: &[(&str, &[u8])]) -> std::path::PathBuf {
        let p = dir.join("t.mrpack");
        let mut z = zip::ZipWriter::new(std::fs::File::create(&p).unwrap());
        let o: zip::write::SimpleFileOptions = Default::default();
        z.start_file("modrinth.index.json", o).unwrap();
        z.write_all(index.as_bytes()).unwrap();
        for (n, b) in extra {
            z.start_file(*n, o).unwrap();
            z.write_all(b).unwrap();
        }
        z.finish().unwrap();
        p
    }

    const INDEX: &str = r#"{"formatVersion":1,"game":"minecraft","versionId":"1.0.0","name":"Test Pack",
      "files":[
        {"path":"mods/sodium.jar","hashes":{"sha1":"aa","sha512":"bb"},"env":{"client":"required","server":"unsupported"},
         "downloads":["https://cdn.modrinth.com/data/x/sodium.jar"],"fileSize":10},
        {"path":"mods/server-only.jar","hashes":{"sha1":"cc"},"env":{"client":"unsupported","server":"required"},
         "downloads":["https://cdn.modrinth.com/data/y/s.jar"],"fileSize":10}],
      "dependencies":{"minecraft":"1.21.1","fabric-loader":"0.16.9"}}"#;

    #[test]
    fn reads_and_filters() {
        let t = tempfile::tempdir().unwrap();
        let p = make_pack(t.path(), INDEX, &[("overrides/config/a.txt", b"hi"), ("client-overrides/options.txt", b"o")]);
        let s = summarize(&p).unwrap();
        assert!(s.supported);
        assert_eq!(s.loader, "Fabric");
        assert_eq!(s.mc_version, "1.21.1");
        let idx = read_index(&p).unwrap();
        let gd = t.path().join("game");
        let d = client_downloads(&idx, &gd).unwrap();
        assert_eq!(d.len(), 1, "server-only file skipped");
        assert_eq!(d[0].hash, Hash::Sha512("bb".into()));
        assert_eq!(extract_overrides(&p, &gd).unwrap(), 2);
        assert_eq!(std::fs::read(gd.join("config/a.txt")).unwrap(), b"hi");
        assert!(gd.join("options.txt").exists());
    }

    #[test]
    fn rejects_bad_packs() {
        let t = tempfile::tempdir().unwrap();
        let bad_path = INDEX.replace("mods/sodium.jar", "../../evil.jar");
        let p = make_pack(t.path(), &bad_path, &[]);
        assert!(client_downloads(&read_index(&p).unwrap(), &t.path().join("g")).is_err());

        let bad_host = INDEX.replace("https://cdn.modrinth.com/data/x/sodium.jar", "http://evil.example/x.jar");
        let p = make_pack(t.path(), &bad_host, &[]);
        assert!(client_downloads(&read_index(&p).unwrap(), &t.path().join("g")).is_err());

        // NeoForge and Forge packs are supported now; Forge versions get the Minecraft prefix.
        let neo = INDEX.replace("fabric-loader", "neoforge");
        let p = make_pack(t.path(), &neo, &[]);
        let s = summarize(&p).unwrap();
        assert!(s.supported);
        assert_eq!(s.loader, "NeoForge");
        let forge = INDEX.replace("\"fabric-loader\":\"0.16.9\"", "\"forge\":\"52.0.1\"");
        let p = make_pack(t.path(), &forge, &[]);
        assert_eq!(summarize(&p).unwrap().loader_version.as_deref(), Some("1.21.1-52.0.1"));

        let p = make_pack(t.path(), INDEX, &[("overrides/../../escape.txt", b"x")]);
        assert!(extract_overrides(&p, &t.path().join("g2")).is_err());
    }

    #[test]
    fn hosts() {
        assert!(url_allowed("https://cdn.modrinth.com/data/a"));
        assert!(!url_allowed("https://cdn.modrinth.com.evil.com/a"));
        assert!(!url_allowed("http://cdn.modrinth.com/a"));
    }
}
