//! Aurora Client: the in-game side of the launcher. Before launch it
//! installs the bundled Aurora Client mod, shares the launcher's theme with it,
//! and keeps a curated set of Modrinth mods installed and up to date.

use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use crate::instances::{self, Instance, Loader};
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{modrinth, Error, Result};

/// Which build of the Aurora Client mod fits an instance.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
#[serde(rename_all = "lowercase")]
pub enum ClientBuild {
    /// Minecraft 26.4.x on Fabric.
    Modern,
    /// Minecraft 1.8.9 on Legacy Fabric.
    Legacy,
    /// Minecraft 1.21.11 on Fabric.
    #[serde(rename = "v121")]
    V121,
}

impl ClientBuild {
    pub fn file_prefix(self) -> &'static str {
        match self {
            ClientBuild::Modern => "aurora-client-modern",
            ClientBuild::Legacy => "aurora-client-legacy",
            ClientBuild::V121 => "aurora-client-121",
        }
    }
}

/// The Aurora Client build for this version and loader, if there is one.
pub fn build_for(mc: &str, loader: &Loader) -> Option<ClientBuild> {
    match loader {
        Loader::Fabric { .. } if mc == "26.4" || mc.starts_with("26.4.") => Some(ClientBuild::Modern),
        Loader::LegacyFabric { .. } if mc == "1.8.9" => Some(ClientBuild::Legacy),
        Loader::Fabric { .. } if mc == "1.21.11" => Some(ClientBuild::V121),
        _ => None,
    }
}

/// A group of curated mods the player can turn on, like OneClient's categories.
#[derive(Debug, Clone, Serialize)]
pub struct Category {
    pub id: &'static str,
    pub title: &'static str,
    pub description: &'static str,
    /// Modrinth slugs for the modern build.
    pub modern: &'static [&'static str],
    /// Modrinth slugs for 1.8.9.
    pub legacy: &'static [&'static str],
    pub default_on: bool,
}

/// Always installed: what the Aurora Client mod itself needs.
pub fn required(build: ClientBuild) -> &'static [&'static str] {
    match build {
        ClientBuild::Modern | ClientBuild::V121 => &["fabric-api"],
        ClientBuild::Legacy => &["legacy-fabric-api"],
    }
}

pub const CATEGORIES: &[Category] = &[
    Category {
        id: "performance",
        title: "Performance",
        description: "Higher, steadier FPS and less memory use.",
        modern: &["sodium", "lithium", "ferrite-core", "entityculling", "immediatelyfast"],
        legacy: &[],
        default_on: true,
    },
    Category {
        id: "menus",
        title: "Mod menu",
        description: "See and configure your mods from the title screen.",
        modern: &["modmenu"],
        legacy: &[],
        default_on: true,
    },
    Category {
        id: "visuals",
        title: "Shaders and visuals",
        description: "Shader pack support and connected textures.",
        modern: &["iris", "continuity"],
        legacy: &[],
        default_on: false,
    },
    Category {
        id: "qol",
        title: "Quality of life",
        description: "Hunger and saturation on the HUD, faster inventory sorting.",
        modern: &["appleskin", "mouse-tweaks"],
        legacy: &[],
        default_on: false,
    },
    Category {
        id: "social",
        title: "Friends and cosmetics",
        description: "Essential: friends, messages, joining friends' worlds, and cosmetics others can see.",
        modern: &["essential"],
        legacy: &[],
        default_on: false,
    },
];

pub fn default_categories() -> Vec<String> {
    CATEGORIES.iter().filter(|c| c.default_on).map(|c| c.id.to_string()).collect()
}

/// Slugs to keep installed for an instance.
pub fn pack_slugs(build: ClientBuild, categories: &[String]) -> Vec<&'static str> {
    let mut out: Vec<&'static str> = required(build).to_vec();
    for c in CATEGORIES.iter().filter(|c| categories.iter().any(|x| x == c.id)) {
        let list = match build {
            ClientBuild::Modern | ClientBuild::V121 => c.modern,
            ClientBuild::Legacy => c.legacy,
        };
        for s in list {
            if !out.contains(s) {
                out.push(s);
            }
        }
    }
    out
}

/// The GitHub repository whose releases carry launcher and Aurora Client updates.
pub const RELEASES_REPO: &str = match option_env!("AURORA_RELEASES_REPO") {
    Some(r) => r,
    None => "Kairyafoxxo/aurora-launcher",
};

/// How often the launcher asks GitHub for a newer Aurora Client mod.
const CLIENT_UPDATE_EVERY_SECS: u64 = 3600;

/// Version numbers from a jar named like `aurora-client-modern-1.0.12.jar`.
pub fn jar_version(name: &str, prefix: &str) -> Option<Vec<u64>> {
    let rest = name.strip_prefix(prefix)?.strip_prefix('-')?.strip_suffix(".jar")?;
    rest.split('.').map(|p| p.parse().ok()).collect()
}

fn version_text(v: &[u64]) -> String {
    v.iter().map(|n| n.to_string()).collect::<Vec<_>>().join(".")
}

/// The newest copy of the mod for a build across `dirs` (bundled with the launcher or
/// downloaded by the updater).
pub fn bundled_jar(dirs: &[PathBuf], build: ClientBuild) -> Option<PathBuf> {
    let mut best: Option<(Vec<u64>, PathBuf)> = None;
    for d in dirs {
        let Ok(rd) = std::fs::read_dir(d) else { continue };
        for e in rd.flatten() {
            let p = e.path();
            let n = p.file_name().and_then(|n| n.to_str()).unwrap_or("");
            let Some(v) = jar_version(n, build.file_prefix()) else { continue };
            if best.as_ref().map_or(true, |(bv, _)| v > *bv) {
                best = Some((v, p));
            }
        }
    }
    best.map(|(_, p)| p)
}

#[derive(Deserialize)]
struct GhRelease {
    assets: Vec<GhAsset>,
}

#[derive(Deserialize)]
struct GhAsset {
    name: String,
    browser_download_url: String,
    size: u64,
    #[serde(default)]
    digest: Option<String>,
}

/// Downloads a newer Aurora Client mod from the latest GitHub release into `dest_dir`,
/// at most once an hour. Returns the new version when it updated.
pub async fn update_client_jar(
    client: &reqwest::Client,
    dirs: &[PathBuf],
    dest_dir: &Path,
    build: ClientBuild,
) -> Result<Option<String>> {
    let prefix = build.file_prefix();
    let stamp = dest_dir.join(format!(".{prefix}-checked"));
    let last: u64 = std::fs::read_to_string(&stamp).ok().and_then(|s| s.trim().parse().ok()).unwrap_or(0);
    if instances::now().saturating_sub(last) < CLIENT_UPDATE_EVERY_SECS {
        return Ok(None);
    }
    std::fs::create_dir_all(dest_dir)?;
    let _ = std::fs::write(&stamp, instances::now().to_string());

    let current = bundled_jar(dirs, build)
        .and_then(|p| jar_version(p.file_name()?.to_str()?, prefix))
        .unwrap_or_default();
    let release: GhRelease =
        crate::http::get_json(client, &format!("https://api.github.com/repos/{RELEASES_REPO}/releases/latest")).await?;
    let Some((version, asset)) = release
        .assets
        .iter()
        .filter_map(|a| jar_version(&a.name, prefix).map(|v| (v, a)))
        .max_by(|a, b| a.0.cmp(&b.0))
    else {
        return Ok(None);
    };
    if version <= current {
        return Ok(None);
    }
    let allowed = format!("https://github.com/{RELEASES_REPO}/releases/download/");
    if !asset.browser_download_url.starts_with(&allowed) || asset.name.contains('/') || asset.name.contains('\\') {
        return Err(Error::other("The Aurora Client update came from an unexpected address."));
    }
    let bytes = client.get(&asset.browser_download_url).send().await?.error_for_status()?.bytes().await?;
    if bytes.len() as u64 != asset.size {
        return Err(Error::other("The Aurora Client update download was incomplete."));
    }
    if let Some(want) = asset.digest.as_deref().and_then(|d| d.strip_prefix("sha256:")) {
        use sha2::{Digest, Sha256};
        let got = format!("{:x}", Sha256::digest(&bytes));
        if !got.eq_ignore_ascii_case(want) {
            return Err(Error::other("The Aurora Client update failed its checksum."));
        }
    }
    let dest = dest_dir.join(&asset.name);
    let tmp = dest_dir.join(format!("{}.part", asset.name));
    std::fs::write(&tmp, &bytes)?;
    std::fs::rename(&tmp, &dest)?;
    // Older downloads of the same build aren't needed any more.
    for e in std::fs::read_dir(dest_dir)?.flatten() {
        let n = e.file_name().to_string_lossy().to_string();
        if n != asset.name && jar_version(&n, prefix).is_some() {
            let _ = std::fs::remove_file(e.path());
        }
    }
    Ok(Some(version_text(&version)))
}

/// Theme values the in-game client reads from config/aurora-client/theme.json.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ThemeSync {
    pub accent: String,
    pub mode: String,
    pub preset: String,
}

/// Copies the bundled mod into `mods/`, replacing any other Aurora Client jar.
pub fn install_mod(game_dir: &Path, jar: &Path) -> Result<()> {
    let mods = game_dir.join("mods");
    std::fs::create_dir_all(&mods)?;
    let name = jar.file_name().and_then(|n| n.to_str()).unwrap_or("aurora-client.jar").to_string();
    for e in std::fs::read_dir(&mods)?.flatten() {
        let n = e.file_name().to_string_lossy().to_string();
        let base = n.trim_end_matches(".disabled");
        if base.starts_with("aurora-client-") && base.ends_with(".jar") && n != name {
            let _ = std::fs::remove_file(e.path());
        }
    }
    let dest = mods.join(&name);
    let same = std::fs::metadata(&dest).map(|m| m.len()).ok() == std::fs::metadata(jar).map(|m| m.len()).ok()
        && crate::http::sha1_file(&dest).ok() == crate::http::sha1_file(jar).ok();
    if !same {
        std::fs::copy(jar, dest)?;
    }
    Ok(())
}

pub fn write_theme(game_dir: &Path, theme: &ThemeSync) -> Result<()> {
    let dir = game_dir.join("config").join("aurora-client");
    std::fs::create_dir_all(&dir)?;
    std::fs::write(dir.join("theme.json"), serde_json::to_vec_pretty(theme)?)?;
    Ok(())
}

/// How often the curated pack is checked for updates.
const UPDATE_EVERY_SECS: u64 = 6 * 3600;

fn stamp_file(paths: &Paths, id: &str) -> PathBuf {
    paths.instance(id).join("pack-checked")
}

#[derive(Debug, Default, Serialize, Deserialize)]
struct Stamp {
    checked: u64,
    slugs: Vec<String>,
}

/// Where the player's custom cape image lives in the launcher's data folder.
pub fn cape_file(paths: &Paths) -> PathBuf {
    paths.theme_dir().join("cape.png")
}

/// Reads width and height from a PNG header, or explains why the file isn't usable as a cape.
pub fn check_cape_png(bytes: &[u8]) -> Result<(u32, u32)> {
    const SIG: [u8; 8] = [0x89, b'P', b'N', b'G', 0x0d, 0x0a, 0x1a, 0x0a];
    if bytes.len() < 24 || bytes[..8] != SIG || &bytes[12..16] != b"IHDR" {
        return Err(Error::other("The cape has to be a PNG image."));
    }
    if bytes.len() > 2 * 1024 * 1024 {
        return Err(Error::other("The cape image is over 2 MB. Use a smaller PNG (64x32 is standard)."));
    }
    let w = u32::from_be_bytes([bytes[16], bytes[17], bytes[18], bytes[19]]);
    let h = u32::from_be_bytes([bytes[20], bytes[21], bytes[22], bytes[23]]);
    if w < 64 || w != h * 2 || w % 64 != 0 || w > 2048 {
        return Err(Error::other(format!(
            "The cape image is {w}x{h}. Capes use the 64x32 cape layout (or 128x64, 256x128 and so on)."
        )));
    }
    Ok((w, h))
}

/// The custom cape as a data URL for the launcher's preview, if one is set.
pub fn cape_data_url(paths: &Paths) -> Option<String> {
    use base64::Engine;
    let bytes = std::fs::read(cape_file(paths)).ok()?;
    Some(format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes)))
}

/// Saves (or with `None`, removes) the player's custom cape image.
pub fn set_cape(paths: &Paths, image: Option<&Path>) -> Result<bool> {
    let dest = cape_file(paths);
    match image {
        Some(src) => {
            let bytes = std::fs::read(src)?;
            check_cape_png(&bytes)?;
            std::fs::create_dir_all(paths.theme_dir())?;
            std::fs::write(&dest, bytes)?;
            Ok(true)
        }
        None => {
            let _ = std::fs::remove_file(&dest);
            Ok(false)
        }
    }
}

/// Copies the custom cape into the game folder where the mod reads it, or removes a stale one.
fn sync_cape(paths: &Paths, game_dir: &Path) -> Result<()> {
    let src = cape_file(paths);
    let dest = game_dir.join("config").join("aurora-client").join("cape.png");
    if src.is_file() {
        std::fs::create_dir_all(dest.parent().unwrap())?;
        std::fs::copy(&src, &dest)?;
    } else if dest.exists() {
        std::fs::remove_file(&dest)?;
    }
    Ok(())
}

/// Everything Aurora Client needs before launch. Returns notes worth showing in the log;
/// only a missing bundled mod is an error, since nothing else stops the game from starting.
pub async fn prepare(
    paths: &Paths,
    client: &reqwest::Client,
    inst: &Instance,
    jar_dirs: &[PathBuf],
    theme: &ThemeSync,
    rep: &Reporter,
) -> Result<Vec<String>> {
    let mut notes = vec![];
    let Some(build) = build_for(&inst.mc_version, &inst.loader) else {
        notes.push(format!(
            "Aurora Client supports Fabric on 26.4 and 1.21.11, and Legacy Fabric on 1.8.9; this instance is {} {}. Skipping it.",
            loader_name(&inst.loader),
            inst.mc_version
        ));
        return Ok(notes);
    };
    let game_dir = instances::game_dir(paths, &inst.id);

    // A newer Aurora Client may be out before the next launcher update.
    rep.report("Checking for Aurora Client updates", 0, 1);
    match update_client_jar(client, jar_dirs, &paths.root.join("client-jars"), build).await {
        Ok(Some(v)) => notes.push(format!("Updated Aurora Client to {v}.")),
        Ok(None) => {}
        Err(e) => notes.push(format!("Couldn't check for Aurora Client updates ({e}). Using the installed version.")),
    }

    match bundled_jar(jar_dirs, build) {
        Some(jar) => install_mod(&game_dir, &jar)?,
        None => notes.push(format!(
            "The Aurora Client mod ({}) isn't bundled with this build of the launcher. See the README to build it.",
            build.file_prefix()
        )),
    }
    write_theme(&game_dir, theme)?;
    if let Err(e) = sync_cape(paths, &game_dir) {
        notes.push(format!("Couldn't copy your custom cape into the game ({e})."));
    }

    // Curated pack: check at most every few hours, or right away if the selection changed.
    let slugs = pack_slugs(build, &inst.pack_categories);
    let stamp: Stamp = std::fs::read(stamp_file(paths, &inst.id))
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default();
    let same_selection = stamp.slugs == slugs.iter().map(|s| s.to_string()).collect::<Vec<_>>();
    let due = instances::now().saturating_sub(stamp.checked) > UPDATE_EVERY_SECS;
    if same_selection && !due {
        return Ok(notes);
    }
    rep.report("Updating Aurora Client mods", 0, 1);
    match modrinth::ensure_projects(paths, client, inst, &slugs, rep).await {
        Ok(more) => {
            notes.extend(more);
            let s = Stamp { checked: instances::now(), slugs: slugs.iter().map(|s| s.to_string()).collect() };
            let _ = std::fs::write(stamp_file(paths, &inst.id), serde_json::to_vec(&s)?);
        }
        // Offline or Modrinth down: play with what's installed.
        Err(e) => notes.push(format!("Couldn't check Aurora Client mods for updates ({e}). Playing with what's installed.")),
    }
    Ok(notes)
}

fn loader_name(l: &Loader) -> &'static str {
    l.display_name()
}

#[cfg(test)]
mod cape_tests {
    use super::*;

    #[test]
    fn jar_versions() {
        let p = "aurora-client-modern";
        assert_eq!(jar_version("aurora-client-modern-1.0.12.jar", p), Some(vec![1, 0, 12]));
        assert_eq!(jar_version("aurora-client-modern-1.0.12-sources.jar", p), None);
        assert_eq!(jar_version("aurora-client-legacy-1.0.12.jar", p), None);
        assert!(jar_version("aurora-client-modern-1.0.10.jar", p) > jar_version("aurora-client-modern-1.0.9.jar", p));

        let dir = std::env::temp_dir().join(format!("aurora-jars-{}", std::process::id()));
        let (a, b) = (dir.join("a"), dir.join("b"));
        std::fs::create_dir_all(&a).unwrap();
        std::fs::create_dir_all(&b).unwrap();
        std::fs::write(a.join("aurora-client-modern-1.0.9.jar"), b"x").unwrap();
        std::fs::write(b.join("aurora-client-modern-1.0.10.jar"), b"x").unwrap();
        let best = bundled_jar(&[a, b], ClientBuild::Modern).unwrap();
        assert!(best.ends_with("aurora-client-modern-1.0.10.jar"));
        let _ = std::fs::remove_dir_all(dir);
    }

    fn png(w: u32, h: u32) -> Vec<u8> {
        let mut b = vec![0x89, b'P', b'N', b'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 13];
        b.extend_from_slice(b"IHDR");
        b.extend_from_slice(&w.to_be_bytes());
        b.extend_from_slice(&h.to_be_bytes());
        b.extend_from_slice(&[8, 6, 0, 0, 0]);
        b
    }

    #[test]
    fn cape_sizes() {
        assert!(check_cape_png(&png(64, 32)).is_ok());
        assert!(check_cape_png(&png(256, 128)).is_ok());
        assert!(check_cape_png(&png(64, 64)).is_err());
        assert!(check_cape_png(&png(100, 50)).is_err());
        assert!(check_cape_png(b"GIF89a not a png at all...").is_err());
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn builds() {
        let fab = Loader::Fabric { version: "0.20.1".into() };
        let leg = Loader::LegacyFabric { version: "0.18.3".into() };
        assert_eq!(build_for("26.4", &fab), Some(ClientBuild::Modern));
        assert_eq!(build_for("26.4.1", &fab), Some(ClientBuild::Modern));
        assert_eq!(build_for("26.40", &fab), None);
        assert_eq!(build_for("1.8.9", &leg), Some(ClientBuild::Legacy));
        assert_eq!(build_for("1.8.9", &fab), None);
        assert_eq!(build_for("26.4", &Loader::Vanilla), None);
    }

    #[test]
    fn slugs() {
        let s = pack_slugs(ClientBuild::Modern, &["performance".into(), "menus".into()]);
        assert_eq!(s[0], "fabric-api");
        assert!(s.contains(&"sodium") && s.contains(&"modmenu"));
        assert!(!s.contains(&"iris"));
        assert_eq!(pack_slugs(ClientBuild::Legacy, &default_categories()), vec!["legacy-fabric-api"]);
    }

    #[test]
    fn jar_install_replaces_old() {
        let t = tempfile::tempdir().unwrap();
        let bundle = t.path().join("bundle");
        std::fs::create_dir_all(&bundle).unwrap();
        std::fs::write(bundle.join("aurora-client-modern-1.0.0.jar"), b"new").unwrap();
        std::fs::write(bundle.join("aurora-client-modern-1.0.0-sources.jar"), b"src").unwrap();
        let jar = bundled_jar(&[t.path().join("missing"), bundle.clone()], ClientBuild::Modern).unwrap();
        assert!(jar.ends_with("aurora-client-modern-1.0.0.jar"));
        assert!(bundled_jar(&[bundle], ClientBuild::Legacy).is_none());

        let game = t.path().join("game");
        std::fs::create_dir_all(game.join("mods")).unwrap();
        std::fs::write(game.join("mods/aurora-client-modern-0.9.0.jar"), b"old").unwrap();
        std::fs::write(game.join("mods/sodium.jar"), b"keep").unwrap();
        install_mod(&game, &jar).unwrap();
        assert!(!game.join("mods/aurora-client-modern-0.9.0.jar").exists());
        assert!(game.join("mods/sodium.jar").exists());
        assert_eq!(std::fs::read(game.join("mods/aurora-client-modern-1.0.0.jar")).unwrap(), b"new");

        write_theme(&game, &ThemeSync { accent: "#3b5bff".into(), mode: "dark".into(), preset: "aurora".into() }).unwrap();
        let v: serde_json::Value = serde_json::from_slice(&std::fs::read(game.join("config/aurora-client/theme.json")).unwrap()).unwrap();
        assert_eq!(v["accent"], "#3b5bff");
    }
}
