//! Java runtimes: Mojang's official runtimes first, Adoptium as a fallback
//! (e.g. Linux on ARM, which Mojang doesn't ship), plus detection of installed Javas.

use std::collections::HashMap;
use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use crate::http::{self, Download, Hash};
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{Error, Result};

const MOJANG_RUNTIMES: &str =
    "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";

fn mojang_platform() -> Option<&'static str> {
    let arm = cfg!(target_arch = "aarch64");
    let x86 = cfg!(target_arch = "x86");
    if cfg!(target_os = "windows") {
        Some(if arm { "windows-arm64" } else if x86 { "windows-x86" } else { "windows-x64" })
    } else if cfg!(target_os = "macos") {
        Some(if arm { "mac-os-arm64" } else { "mac-os" })
    } else if cfg!(target_os = "linux") {
        if arm { None } else if x86 { Some("linux-i386") } else { Some("linux") }
    } else {
        None
    }
}

#[derive(Debug, Deserialize)]
struct RuntimeEntry {
    manifest: RuntimeManifestRef,
}

#[derive(Debug, Deserialize)]
struct RuntimeManifestRef {
    url: String,
}

#[derive(Debug, Deserialize)]
struct RuntimeManifest {
    files: HashMap<String, RuntimeFile>,
}

#[derive(Debug, Deserialize)]
struct RuntimeFile {
    #[serde(rename = "type")]
    kind: String,
    #[serde(default)]
    executable: bool,
    #[serde(default)]
    downloads: Option<RuntimeDownloads>,
    #[serde(default)]
    target: Option<String>,
}

#[derive(Debug, Deserialize)]
struct RuntimeDownloads {
    raw: crate::mojang::FileRef,
}

pub fn java_exe_name() -> &'static str {
    if cfg!(windows) { "javaw.exe" } else { "java" }
}

/// Finds `bin/java` inside an extracted runtime folder.
pub fn find_java_bin(dir: &Path) -> Option<PathBuf> {
    let exe = java_exe_name();
    let candidates = [
        dir.join("bin").join(exe),
        dir.join("jre.bundle/Contents/Home/bin").join(exe),
        dir.join("Contents/Home/bin").join(exe),
    ];
    if let Some(p) = candidates.into_iter().find(|p| p.is_file()) {
        return Some(p);
    }
    // One level down (Adoptium archives have a versioned top folder)
    for e in std::fs::read_dir(dir).ok()?.flatten() {
        if e.path().is_dir() {
            for c in [e.path().join("bin").join(exe), e.path().join("Contents/Home/bin").join(exe)] {
                if c.is_file() {
                    return Some(c);
                }
            }
        }
    }
    None
}

/// Returns a Java executable for the given Mojang component, downloading it if needed.
pub async fn ensure_runtime(
    paths: &Paths,
    client: &reqwest::Client,
    component: &str,
    major: u32,
    concurrency: usize,
    rep: &Reporter,
) -> Result<PathBuf> {
    let dir = paths.java().join(component);
    // v2: runtimes installed before the download fix may have damaged files (two files could share
    // a temporary name). Those get checked against Mojang's hashes once and repaired.
    let marker = dir.join(".aurora-complete-v2");
    if marker.exists() {
        if let Some(bin) = find_java_bin(&dir) {
            return Ok(bin);
        }
    }

    let mojang = match mojang_platform() {
        Some(platform) => install_mojang(paths, client, platform, component, &dir, concurrency, rep).await,
        None => Err(Error::NotFound("no Mojang runtime for this platform".into())),
    };
    if let Err(e) = mojang {
        log::warn!("Mojang runtime {component} unavailable ({e}); trying Adoptium");
        install_adoptium(paths, client, major, &dir, rep).await?;
    }
    std::fs::write(&marker, b"ok")?;
    find_java_bin(&dir).ok_or_else(|| Error::other(format!("Java {major} installed but java executable not found")))
}

async fn install_mojang(
    paths: &Paths,
    client: &reqwest::Client,
    platform: &str,
    component: &str,
    dir: &Path,
    concurrency: usize,
    rep: &Reporter,
) -> Result<()> {
    let all: HashMap<String, HashMap<String, Vec<RuntimeEntry>>> =
        http::get_json_cached(client, MOJANG_RUNTIMES, &paths.cache().join("java-runtimes.json")).await?;
    let entry = all
        .get(platform)
        .and_then(|p| p.get(component))
        .and_then(|v| v.first())
        .ok_or_else(|| Error::NotFound(format!("{component} not offered for {platform}")))?;
    let manifest: RuntimeManifest = http::get_json(client, &entry.manifest.url).await?;

    std::fs::create_dir_all(dir)?;
    let mut downloads = vec![];
    let mut executables = vec![];
    let mut links = vec![];
    for (rel, f) in &manifest.files {
        let target = crate::paths::safe_join(dir, rel).map_err(|_| Error::other("bad runtime path"))?;
        match f.kind.as_str() {
            "directory" => std::fs::create_dir_all(&target)?,
            "file" => {
                if let Some(d) = &f.downloads {
                    let mut dl = Download::new(d.raw.url.clone(), target.clone(), d.raw.sha1.clone().map(Hash::Sha1).unwrap_or(Hash::None));
                    dl.size = d.raw.size;
                    downloads.push(dl);
                    if f.executable {
                        executables.push(target);
                    }
                }
            }
            "link" => {
                if let Some(t) = &f.target {
                    links.push((target, t.clone()));
                }
            }
            _ => {}
        }
    }
    http::download_all(client, downloads, concurrency, &format!("Downloading Java ({component})"), rep).await?;

    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        for p in executables {
            let _ = std::fs::set_permissions(&p, std::fs::Permissions::from_mode(0o755));
        }
        for (link, target) in links {
            let _ = std::fs::remove_file(&link);
            let _ = std::os::unix::fs::symlink(target, link);
        }
    }
    #[cfg(not(unix))]
    let _ = (executables, links);
    Ok(())
}

async fn install_adoptium(paths: &Paths, client: &reqwest::Client, major: u32, dir: &Path, rep: &Reporter) -> Result<()> {
    let os = if cfg!(target_os = "windows") { "windows" } else if cfg!(target_os = "macos") { "mac" } else { "linux" };
    let arch = if cfg!(target_arch = "aarch64") { "aarch64" } else if cfg!(target_arch = "x86") { "x86" } else { "x64" };
    let url = format!("https://api.adoptium.net/v3/binary/latest/{major}/ga/{os}/{arch}/jre/hotspot/normal/eclipse");
    let ext = if cfg!(windows) { "zip" } else { "tar.gz" };
    let archive = paths.cache().join(format!("adoptium-{major}.{ext}"));
    rep.report(&format!("Downloading Java {major}"), 0, 1);
    http::download_all(client, vec![Download::new(url, archive.clone(), Hash::None)], 1, &format!("Downloading Java {major}"), rep).await?;
    let dir = dir.to_path_buf();
    tokio::task::spawn_blocking(move || -> Result<()> {
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir)?;
        let f = std::fs::File::open(&archive)?;
        if archive.extension().and_then(|e| e.to_str()) == Some("zip") {
            zip::ZipArchive::new(f)?.extract(&dir)?;
        } else {
            tar::Archive::new(flate2::read::GzDecoder::new(f)).unpack(&dir)?;
        }
        let _ = std::fs::remove_file(&archive);
        Ok(())
    })
    .await
    .map_err(|e| Error::other(e.to_string()))??;
    Ok(())
}

#[derive(Debug, Clone, Serialize)]
pub struct FoundJava {
    pub path: String,
    pub version: String,
    pub major: u32,
}

/// Parses the major version out of `java -version` output.
pub fn parse_version(output: &str) -> Option<(String, u32)> {
    let start = output.find("version \"")? + 9;
    let rest = &output[start..];
    let ver = &rest[..rest.find('"')?];
    let mut parts = ver.split(['.', '_', '-', '+']);
    let first: u32 = parts.next()?.parse().ok()?;
    let major = if first == 1 { parts.next()?.parse().ok()? } else { first };
    Some((ver.to_string(), major))
}

pub fn probe(path: &Path) -> Option<FoundJava> {
    // Use java (not javaw) to read the version; javaw has no console output on Windows.
    let probe_path = if cfg!(windows) { path.with_file_name("java.exe") } else { path.to_path_buf() };
    let mut cmd = std::process::Command::new(&probe_path);
    cmd.arg("-version");
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        cmd.creation_flags(0x08000000); // CREATE_NO_WINDOW
    }
    let out = cmd.output().ok()?;
    let text = String::from_utf8_lossy(&out.stderr).to_string() + &String::from_utf8_lossy(&out.stdout);
    let (version, major) = parse_version(&text)?;
    Some(FoundJava { path: path.display().to_string(), version, major })
}

/// Looks for Java installs in the usual places.
pub fn detect_installed(paths: &Paths) -> Vec<FoundJava> {
    let mut roots: Vec<PathBuf> = vec![paths.java()];
    if let Ok(h) = std::env::var("JAVA_HOME") {
        roots.push(PathBuf::from(h));
    }
    if cfg!(windows) {
        for base in ["C:\\Program Files\\Java", "C:\\Program Files\\Eclipse Adoptium", "C:\\Program Files\\Microsoft", "C:\\Program Files\\Zulu"] {
            roots.push(PathBuf::from(base));
        }
    } else if cfg!(target_os = "macos") {
        roots.push(PathBuf::from("/Library/Java/JavaVirtualMachines"));
    } else {
        roots.push(PathBuf::from("/usr/lib/jvm"));
        roots.push(PathBuf::from("/usr/java"));
    }

    let mut bins: Vec<PathBuf> = vec![];
    for r in roots {
        if let Some(b) = find_java_bin(&r) {
            bins.push(b);
        }
        if let Ok(rd) = std::fs::read_dir(&r) {
            for e in rd.flatten() {
                if let Some(b) = find_java_bin(&e.path()) {
                    bins.push(b);
                }
            }
        }
    }
    if let Some(path_var) = std::env::var_os("PATH") {
        for d in std::env::split_paths(&path_var) {
            let b = d.join(java_exe_name());
            if b.is_file() {
                bins.push(b);
            }
        }
    }
    let mut seen = std::collections::HashSet::new();
    bins.into_iter()
        .filter_map(|b| {
            let canon = std::fs::canonicalize(&b).unwrap_or(b.clone());
            if seen.insert(canon) { probe(&b) } else { None }
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn versions() {
        assert_eq!(parse_version("openjdk version \"21.0.5\" 2024-10-15").unwrap().1, 21);
        assert_eq!(parse_version("java version \"1.8.0_421\"").unwrap().1, 8);
        assert_eq!(parse_version("openjdk version \"17\" 2021-09-14").unwrap().1, 17);
        assert!(parse_version("garbage").is_none());
    }
}
