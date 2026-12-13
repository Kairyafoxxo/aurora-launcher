//! Forge and NeoForge. Modern versions are installed by running their official installer
//! headlessly; very old Forge (1.12.2 and earlier) is unpacked from the installer instead.

use std::io::Read;
use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use crate::fabric::LoaderVersion;
use crate::mojang::VersionJson;
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{http, maven, Error, Result};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Kind {
    Forge,
    NeoForge,
}

impl Kind {
    pub fn name(self) -> &'static str {
        match self {
            Kind::Forge => "Forge",
            Kind::NeoForge => "NeoForge",
        }
    }

    fn maven(self) -> &'static str {
        match self {
            Kind::Forge => "https://maven.minecraftforge.net/net/minecraftforge/forge",
            Kind::NeoForge => "https://maven.neoforged.net/releases/net/neoforged/neoforge",
        }
    }

    fn artifact(self) -> &'static str {
        match self {
            Kind::Forge => "forge",
            Kind::NeoForge => "neoforge",
        }
    }
}

/// The version id Aurora stores a loader install under.
pub fn profile_id(kind: Kind, version: &str) -> String {
    format!("aurora-{}-{version}", kind.artifact())
}

/// NeoForge numbers its builds after the Minecraft version: 1.21.1 → 21.1.x, 26.4 → 26.4.0.x.
fn neoforge_prefix(mc: &str) -> Option<String> {
    let parts: Vec<&str> = mc.split('.').collect();
    if parts.first() == Some(&"1") {
        let minor = parts.get(1)?;
        let patch = parts.get(2).copied().unwrap_or("0");
        Some(format!("{minor}.{patch}."))
    } else {
        let major = parts.first()?;
        let minor = parts.get(1)?;
        let patch = parts.get(2).copied().unwrap_or("0");
        Some(format!("{major}.{minor}.{patch}."))
    }
}

/// Loader versions for a Minecraft version, newest first.
pub async fn versions(client: &reqwest::Client, kind: Kind, mc: &str) -> Result<Vec<LoaderVersion>> {
    let mut out: Vec<LoaderVersion> = match kind {
        Kind::NeoForge => {
            #[derive(Deserialize)]
            struct V {
                versions: Vec<String>,
            }
            let v: V = http::get_json(client, "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge").await?;
            let prefix = neoforge_prefix(mc).unwrap_or_default();
            v.versions
                .into_iter()
                .filter(|s| !prefix.is_empty() && s.starts_with(&prefix) && !s.contains('+'))
                .map(|s| LoaderVersion { stable: !s.contains("-beta") && !s.contains("-alpha"), version: s })
                .collect()
        }
        Kind::Forge => {
            let xml = client
                .get(format!("{}/maven-metadata.xml", kind.maven()))
                .send()
                .await?
                .error_for_status()?
                .text()
                .await?;
            let prefix = format!("{mc}-");
            xml.split("<version>")
                .skip(1)
                .filter_map(|s| s.split("</version>").next())
                .filter(|s| s.starts_with(&prefix))
                .map(|s| LoaderVersion { version: s.to_string(), stable: true })
                .collect()
        }
    };
    out.reverse(); // both lists are oldest first
    if out.is_empty() {
        return Err(Error::NotFound(format!("{} isn't available for Minecraft {mc}.", kind.name())));
    }
    Ok(out)
}

pub async fn latest(client: &reqwest::Client, kind: Kind, mc: &str) -> Result<String> {
    let v = versions(client, kind, mc).await?;
    Ok(v.iter().find(|l| l.stable).or(v.first()).map(|l| l.version.clone()).unwrap_or_default())
}

/// True when this loader version is already installed.
pub fn installed(paths: &Paths, kind: Kind, version: &str) -> bool {
    paths.version_json(&profile_id(kind, version)).is_file()
}

/// Installs a Forge or NeoForge version (if it isn't already) and returns its version profile.
/// `java` runs the installer; the vanilla version must already be installed.
pub async fn install(
    paths: &Paths,
    client: &reqwest::Client,
    kind: Kind,
    mc: &str,
    version: &str,
    java: &Path,
    rep: &Reporter,
) -> Result<VersionJson> {
    let id = profile_id(kind, version);
    if let Ok(b) = std::fs::read(paths.version_json(&id)) {
        if let Ok(j) = serde_json::from_slice::<VersionJson>(&b) {
            return Ok(j);
        }
    }
    let name = kind.name();
    let file = format!("{}-{version}-installer.jar", kind.artifact());
    let installer = paths.cache().join(kind.artifact()).join(&file);
    if !installer.is_file() {
        let url = format!("{}/{version}/{file}", kind.maven());
        http::download_all(client, vec![http::Download::new(url, installer.clone(), http::Hash::None)], 1, &format!("Downloading the {name} installer"), rep).await?;
    }

    let (profile, version_json) = read_installer(&installer)?;
    let mut json: VersionJson = if let Some(info) = profile.get("versionInfo") {
        // Old Forge: the installer just holds the profile and the Forge jar.
        rep.report(&format!("Installing {name}"), 0, 1);
        let mut info = info.clone();
        legacy_fix_libraries(&mut info);
        let coord = profile["install"]["path"].as_str().ok_or_else(|| Error::other("This Forge installer is missing its install path."))?;
        let inner = profile["install"]["filePath"].as_str().ok_or_else(|| Error::other("This Forge installer is missing its Forge jar."))?;
        let dest = paths.libraries().join(maven::coord_to_path(coord).ok_or_else(|| Error::other("bad Forge coordinate"))?);
        extract_entry(&installer, inner, &dest)?;
        serde_json::from_value(info)?
    } else {
        // Modern: run the official installer against Aurora's data folder.
        let vj = version_json.ok_or_else(|| Error::other(format!("This {name} installer has no version profile.")))?;
        let installer_id = vj["id"].as_str().unwrap_or_default().to_string();
        run_installer(paths, &installer, java, name, rep).await?;
        let written = paths.version_json(&installer_id);
        let bytes = std::fs::read(&written).map_err(|_| Error::other(format!("The {name} installer finished but didn't create its version profile.")))?;
        serde_json::from_slice(&bytes)?
    };
    // Keep the profile under Aurora's own id; it still inherits from vanilla.
    if json.inherits_from.is_none() {
        json.inherits_from = Some(mc.to_string());
    }
    std::fs::create_dir_all(paths.version_dir(&id))?;
    std::fs::write(paths.version_json(&id), serde_json::to_vec_pretty(&json)?)?;
    rep.report(&format!("{name} installed"), 1, 1);
    Ok(json)
}

fn read_installer(installer: &Path) -> Result<(serde_json::Value, Option<serde_json::Value>)> {
    let mut zip = zip::ZipArchive::new(std::fs::File::open(installer)?).map_err(|e| Error::other(format!("The installer is damaged ({e}). Try again.")))?;
    let mut read = |name: &str| -> Option<serde_json::Value> {
        let mut f = zip.by_name(name).ok()?;
        let mut s = String::new();
        f.read_to_string(&mut s).ok()?;
        serde_json::from_str(&s).ok()
    };
    let profile = read("install_profile.json").ok_or_else(|| Error::other("This installer has no install profile."))?;
    let version = read("version.json");
    Ok((profile, version))
}

fn extract_entry(zip_path: &Path, entry: &str, dest: &Path) -> Result<()> {
    let mut zip = zip::ZipArchive::new(std::fs::File::open(zip_path)?).map_err(|e| Error::other(e.to_string()))?;
    let mut f = zip.by_name(entry).map_err(|_| Error::other(format!("The installer is missing {entry}.")))?;
    let mut buf = vec![];
    f.read_to_end(&mut buf)?;
    if let Some(p) = dest.parent() {
        std::fs::create_dir_all(p)?;
    }
    std::fs::write(dest, buf)?;
    Ok(())
}

/// Old profiles point at retired hosts and list server-only libraries.
fn legacy_fix_libraries(info: &mut serde_json::Value) {
    if let Some(libs) = info["libraries"].as_array_mut() {
        libs.retain(|l| l["clientreq"].as_bool() != Some(false) || l["serverreq"].is_null());
        for l in libs.iter_mut() {
            if let Some(obj) = l.as_object_mut() {
                obj.remove("checksums");
                obj.remove("serverreq");
                obj.remove("clientreq");
                if let Some(url) = obj.get("url").and_then(|u| u.as_str()) {
                    let fixed = url
                        .replace("http://files.minecraftforge.net/maven/", "https://maven.minecraftforge.net/")
                        .replace("https://files.minecraftforge.net/maven/", "https://maven.minecraftforge.net/")
                        .replace("http://", "https://");
                    obj.insert("url".into(), serde_json::Value::String(fixed));
                }
            }
        }
        // The Forge jar itself was just unpacked; don't try to download it.
        for l in libs.iter_mut() {
            let name = l["name"].as_str().unwrap_or("").to_string();
            if name.starts_with("net.minecraftforge:forge:") {
                if let Some(obj) = l.as_object_mut() {
                    obj.remove("url");
                    obj.insert("downloads".into(), serde_json::json!({ "artifact": {
                        "path": maven::coord_to_path(&name).unwrap_or_default(), "url": "" } }));
                }
            }
        }
    }
}

async fn run_installer(paths: &Paths, installer: &Path, java: &Path, name: &str, rep: &Reporter) -> Result<()> {
    rep.report(&format!("Installing {name} (this can take a minute)"), 0, 1);
    // The installer expects a launcher profile file in the folder it installs to.
    let profiles = paths.root.join("launcher_profiles.json");
    if !profiles.exists() {
        std::fs::write(&profiles, br#"{"profiles":{},"settings":{},"version":3}"#)?;
    }
    let mut cmd = tokio::process::Command::new(java);
    cmd.arg("-jar").arg(installer).arg("--installClient").arg(&paths.root).current_dir(paths.cache());
    #[cfg(windows)]
    {
        cmd.creation_flags(0x0800_0000); // no console window
    }
    let out = cmd.output().await.map_err(|e| Error::other(format!("Couldn't run the {name} installer: {e}")))?;
    if !out.status.success() {
        let log = String::from_utf8_lossy(&out.stdout);
        let tail: Vec<&str> = log.lines().rev().take(8).collect();
        let tail: Vec<&str> = tail.into_iter().rev().collect();
        return Err(Error::other(format!("The {name} installer failed:\n{}", tail.join("\n"))));
    }
    Ok(())
}

/// Where the copy of the game jar lives for a loader version (Forge expects it under its own name).
pub fn jar_copy(paths: &Paths, id: &str) -> PathBuf {
    paths.version_jar(id)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn neoforge_prefixes() {
        assert_eq!(neoforge_prefix("1.21.1").as_deref(), Some("21.1."));
        assert_eq!(neoforge_prefix("1.21").as_deref(), Some("21.0."));
        assert_eq!(neoforge_prefix("26.4").as_deref(), Some("26.4.0."));
        assert_eq!(neoforge_prefix("26.1.2").as_deref(), Some("26.1.2."));
    }

    #[test]
    fn legacy_libraries() {
        let mut info = serde_json::json!({"libraries": [
            {"name": "net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9", "url": "http://files.minecraftforge.net/maven/"},
            {"name": "com.typesafe.akka:akka-actor_2.11:2.3.3", "url": "http://files.minecraftforge.net/maven/", "clientreq": true, "serverreq": true},
            {"name": "lzma:lzma:0.0.1", "serverreq": true, "clientreq": false}
        ]});
        legacy_fix_libraries(&mut info);
        let libs = info["libraries"].as_array().unwrap();
        assert_eq!(libs.len(), 2);
        assert_eq!(libs[1]["url"], "https://maven.minecraftforge.net/");
        assert!(libs[0].get("url").is_none());
        assert_eq!(libs[0]["downloads"]["artifact"]["url"], "");
    }
}
