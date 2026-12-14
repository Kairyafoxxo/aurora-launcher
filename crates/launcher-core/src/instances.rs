//! Instances: separate game folders, each with its own version, loader, mods and settings.

use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

use serde::{Deserialize, Serialize};

use crate::paths::Paths;
use crate::{Error, Result};

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum Loader {
    Vanilla,
    Fabric { version: String },
    /// Legacy Fabric, for old versions such as 1.8.9.
    LegacyFabric { version: String },
    Quilt { version: String },
    Forge { version: String },
    NeoForge { version: String },
}

impl Loader {
    /// The mod loader flavor and its version, if any.
    pub fn fabric(&self) -> Option<(crate::fabric::Flavor, &str)> {
        match self {
            Loader::Fabric { version } => Some((crate::fabric::Flavor::Fabric, version)),
            Loader::LegacyFabric { version } => Some((crate::fabric::Flavor::LegacyFabric, version)),
            Loader::Quilt { version } => Some((crate::fabric::Flavor::Quilt, version)),
            _ => None,
        }
    }

    /// Forge or NeoForge and its version, if this is one of those.
    pub fn forge(&self) -> Option<(crate::forge::Kind, &str)> {
        match self {
            Loader::Forge { version } => Some((crate::forge::Kind::Forge, version)),
            Loader::NeoForge { version } => Some((crate::forge::Kind::NeoForge, version)),
            _ => None,
        }
    }

    /// The name players know the loader by.
    pub fn display_name(&self) -> &'static str {
        match self {
            Loader::Vanilla => "Vanilla",
            Loader::Fabric { .. } => "Fabric",
            Loader::LegacyFabric { .. } => "Legacy Fabric",
            Loader::Quilt { .. } => "Quilt",
            Loader::Forge { .. } => "Forge",
            Loader::NeoForge { .. } => "NeoForge",
        }
    }

    /// Modrinth loader names whose mods work here (Quilt also runs Fabric mods).
    pub fn modrinth_names(&self) -> Vec<&'static str> {
        match self {
            Loader::Quilt { .. } => vec!["quilt", "fabric"],
            other => other.modrinth_name().into_iter().collect(),
        }
    }
    /// Modrinth's loader name, used to filter mods.
    pub fn modrinth_name(&self) -> Option<&'static str> {
        match self {
            Loader::Fabric { .. } => Some("fabric"),
            Loader::LegacyFabric { .. } => Some("legacy-fabric"),
            Loader::Quilt { .. } => Some("quilt"),
            Loader::Forge { .. } => Some("forge"),
            Loader::NeoForge { .. } => Some("neoforge"),
            Loader::Vanilla => None,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum Icon {
    /// One of the UI's built-in icons, by name.
    Preset { name: String },
    /// `icon.png` (or other image) inside the instance folder.
    Custom { file: String },
}

impl Default for Icon {
    fn default() -> Self {
        Icon::Preset { name: "grass".into() }
    }
}

/// Per-instance overrides. `None` means "use the global default".
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct InstanceSettings {
    pub min_memory_mb: Option<u32>,
    pub max_memory_mb: Option<u32>,
    pub java_path: Option<String>,
    pub jvm_args: Option<String>,
    pub game_args: Option<String>,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub fullscreen: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ModpackInfo {
    pub name: String,
    pub version: String,
    #[serde(default)]
    pub project_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Instance {
    pub id: String,
    pub name: String,
    pub mc_version: String,
    pub loader: Loader,
    #[serde(default)]
    pub group: Option<String>,
    #[serde(default)]
    pub icon: Icon,
    /// Custom banner art file inside the instance folder (shown on Home and cards).
    #[serde(default)]
    pub art: Option<String>,
    #[serde(default)]
    pub favorite: bool,
    #[serde(default)]
    pub created: u64,
    #[serde(default)]
    pub last_played: Option<u64>,
    #[serde(default)]
    pub play_time_secs: u64,
    #[serde(default)]
    pub settings: InstanceSettings,
    #[serde(default)]
    pub modpack: Option<ModpackInfo>,
    /// Install and keep the Aurora Client mod and curated pack in this instance.
    #[serde(default)]
    pub aurora_client: bool,
    /// Set once Aurora Client has been turned on by default (or chosen) for this instance,
    /// so turning it off later sticks. Older instances without it get it switched on once.
    #[serde(default)]
    pub aurora_client_set: bool,
    /// Curated pack categories to keep installed (see `client::CATEGORIES`).
    #[serde(default)]
    pub pack_categories: Vec<String>,
}

pub fn now() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0)
}

pub fn game_dir(paths: &Paths, id: &str) -> PathBuf {
    paths.instance(id).join("minecraft")
}

fn meta_file(paths: &Paths, id: &str) -> PathBuf {
    paths.instance(id).join("instance.json")
}

fn slugify(name: &str) -> String {
    let s: String = name
        .chars()
        .map(|c| if c.is_ascii_alphanumeric() { c.to_ascii_lowercase() } else { '-' })
        .collect();
    let s = s.split('-').filter(|p| !p.is_empty()).collect::<Vec<_>>().join("-");
    if s.is_empty() { "instance".into() } else { s.chars().take(40).collect() }
}

fn unique_id(paths: &Paths, name: &str) -> String {
    let base = slugify(name);
    let mut id = base.clone();
    let mut n = 2;
    while paths.instance(&id).exists() {
        id = format!("{base}-{n}");
        n += 1;
    }
    id
}

pub fn list(paths: &Paths) -> Result<Vec<Instance>> {
    let mut out = vec![];
    let Ok(rd) = std::fs::read_dir(paths.instances()) else { return Ok(out) };
    for e in rd.flatten() {
        let f = e.path().join("instance.json");
        if let Ok(b) = std::fs::read(&f) {
            match serde_json::from_slice::<Instance>(&b) {
                Ok(i) => out.push(client_on_by_default(paths, i)),
                Err(err) => log::warn!("skipping broken {}: {err}", f.display()),
            }
        }
    }
    out.sort_by(|a, b| b.last_played.unwrap_or(b.created).cmp(&a.last_played.unwrap_or(a.created)));
    Ok(out)
}

pub fn get(paths: &Paths, id: &str) -> Result<Instance> {
    let b = std::fs::read(meta_file(paths, id)).map_err(|_| Error::NotFound(format!("Instance {id} not found")))?;
    Ok(client_on_by_default(paths, serde_json::from_slice(&b)?))
}

/// Aurora Client is built in: every instance has it on unless the player turned it off.
/// Instances from before that (including imported modpacks) are switched on once.
fn client_on_by_default(paths: &Paths, mut inst: Instance) -> Instance {
    if !inst.aurora_client_set {
        inst.aurora_client = true;
        inst.aurora_client_set = true;
        let _ = save(paths, &inst);
    }
    inst
}

pub fn save(paths: &Paths, inst: &Instance) -> Result<()> {
    let dir = paths.instance(&inst.id);
    std::fs::create_dir_all(&dir)?;
    let tmp = dir.join("instance.json.tmp");
    std::fs::write(&tmp, serde_json::to_vec_pretty(inst)?)?;
    std::fs::rename(tmp, meta_file(paths, &inst.id))?;
    Ok(())
}

pub fn create(paths: &Paths, name: &str, mc_version: &str, loader: Loader, group: Option<String>, icon: Icon) -> Result<Instance> {
    let name = name.trim();
    let inst = Instance {
        id: unique_id(paths, if name.is_empty() { mc_version } else { name }),
        name: if name.is_empty() { format!("Minecraft {mc_version}") } else { name.to_string() },
        mc_version: mc_version.to_string(),
        loader,
        group: group.filter(|g| !g.trim().is_empty()),
        icon,
        art: None,
        favorite: false,
        created: now(),
        last_played: None,
        play_time_secs: 0,
        settings: InstanceSettings::default(),
        modpack: None,
        aurora_client: true,
        aurora_client_set: true,
        pack_categories: vec![],
    };
    std::fs::create_dir_all(game_dir(paths, &inst.id))?;
    save(paths, &inst)?;
    Ok(inst)
}

pub fn delete(paths: &Paths, id: &str) -> Result<()> {
    let dir = paths.instance(id);
    if !dir.starts_with(paths.instances()) || id.is_empty() || id.contains(['/', '\\', '.']) {
        return Err(Error::other("invalid instance id"));
    }
    std::fs::remove_dir_all(dir)?;
    Ok(())
}

pub fn duplicate(paths: &Paths, id: &str) -> Result<Instance> {
    let mut inst = get(paths, id)?;
    let new_id = unique_id(paths, &format!("{} copy", inst.name));
    copy_dir(&paths.instance(id), &paths.instance(&new_id))?;
    inst.id = new_id;
    inst.name = format!("{} (copy)", inst.name);
    inst.created = now();
    inst.last_played = None;
    inst.play_time_secs = 0;
    save(paths, &inst)?;
    Ok(inst)
}

fn copy_dir(src: &Path, dst: &Path) -> Result<()> {
    std::fs::create_dir_all(dst)?;
    for e in std::fs::read_dir(src)?.flatten() {
        let to = dst.join(e.file_name());
        if e.file_type()?.is_dir() {
            copy_dir(&e.path(), &to)?;
        } else {
            std::fs::copy(e.path(), to)?;
        }
    }
    Ok(())
}

fn checked_image(image: &Path, max_mb: u64, what: &str) -> Result<String> {
    let meta = std::fs::metadata(image)?;
    if meta.len() > max_mb * 1024 * 1024 {
        return Err(Error::other(format!("{what} images must be under {max_mb} MB.")));
    }
    let ext = image.extension().and_then(|e| e.to_str()).unwrap_or("png").to_ascii_lowercase();
    if !["png", "jpg", "jpeg", "gif", "webp"].contains(&ext.as_str()) {
        return Err(Error::other(format!("{what} images must be PNG, JPG, GIF or WebP.")));
    }
    Ok(ext)
}

/// Removes earlier `<stem>.*` files so switching formats doesn't leave old images behind.
fn remove_variants(dir: &Path, stem: &str) {
    if let Ok(rd) = std::fs::read_dir(dir) {
        for e in rd.flatten() {
            let n = e.file_name().to_string_lossy().to_string();
            if n.starts_with(&format!("{stem}.")) && n != "instance.json" {
                let _ = std::fs::remove_file(e.path());
            }
        }
    }
}

/// Copies an image into the instance folder and points the icon at it.
pub fn set_custom_icon(paths: &Paths, id: &str, image: &Path) -> Result<Instance> {
    let ext = checked_image(image, 4, "Icon")?;
    let mut inst = get(paths, id)?;
    let file = format!("icon.{ext}");
    let bytes = std::fs::read(image)?;
    remove_variants(&paths.instance(id), "icon");
    std::fs::write(paths.instance(id).join(&file), bytes)?;
    inst.icon = Icon::Custom { file };
    save(paths, &inst)?;
    Ok(inst)
}

/// Sets (or with `None`, clears) the instance's banner art.
pub fn set_art(paths: &Paths, id: &str, image: Option<&Path>) -> Result<Instance> {
    let mut inst = get(paths, id)?;
    match image {
        Some(image) => {
            let ext = checked_image(image, 25, "Banner")?;
            let file = format!("art.{ext}");
            let bytes = std::fs::read(image)?;
            remove_variants(&paths.instance(id), "art");
            std::fs::write(paths.instance(id).join(&file), bytes)?;
            inst.art = Some(file);
        }
        None => {
            remove_variants(&paths.instance(id), "art");
            inst.art = None;
        }
    }
    save(paths, &inst)?;
    Ok(inst)
}

pub fn art_data_url(paths: &Paths, inst: &Instance) -> Option<String> {
    inst.art.as_ref().and_then(|f| data_url(&paths.instance(&inst.id).join(f)).ok())
}

/// Reads a file as a `data:` URL so the UI can show it without file-system access.
pub fn data_url(path: &Path) -> Result<String> {
    use base64::Engine;
    let b = std::fs::read(path)?;
    let ext = path.extension().and_then(|e| e.to_str()).unwrap_or("png").to_ascii_lowercase();
    let mime = match ext.as_str() {
        "jpg" | "jpeg" => "image/jpeg",
        "gif" => "image/gif",
        "webp" => "image/webp",
        _ => "image/png",
    };
    Ok(format!("data:{mime};base64,{}", base64::engine::general_purpose::STANDARD.encode(b)))
}

pub fn icon_data_url(paths: &Paths, inst: &Instance) -> Option<String> {
    match &inst.icon {
        Icon::Custom { file } => data_url(&paths.instance(&inst.id).join(file)).ok(),
        Icon::Preset { .. } => None,
    }
}

/// A mod, resource pack or shader pack file inside an instance.
#[derive(Debug, Clone, Serialize)]
pub struct ContentFile {
    pub file_name: String,
    /// Name without `.disabled`.
    pub display_name: String,
    pub enabled: bool,
    pub size: u64,
}

/// Folders the UI may list: `mods`, `resourcepacks`, `shaderpacks`.
pub fn content_dir(paths: &Paths, id: &str, kind: &str) -> Result<PathBuf> {
    match kind {
        "mods" | "resourcepacks" | "shaderpacks" => Ok(game_dir(paths, id).join(kind)),
        _ => Err(Error::other("unknown content folder")),
    }
}

pub fn list_content(paths: &Paths, id: &str, kind: &str) -> Result<Vec<ContentFile>> {
    let dir = content_dir(paths, id, kind)?;
    let mut out = vec![];
    let Ok(rd) = std::fs::read_dir(&dir) else { return Ok(out) };
    for e in rd.flatten() {
        let name = e.file_name().to_string_lossy().to_string();
        let meta = e.metadata()?;
        if name.starts_with('.') || (meta.is_dir() && kind == "mods") {
            continue;
        }
        let enabled = !name.ends_with(".disabled");
        out.push(ContentFile {
            display_name: name.trim_end_matches(".disabled").to_string(),
            file_name: name,
            enabled,
            size: meta.len(),
        });
    }
    out.sort_by_key(|c| c.display_name.to_lowercase());
    Ok(out)
}

fn checked_file(paths: &Paths, id: &str, kind: &str, file_name: &str) -> Result<PathBuf> {
    if file_name.contains(['/', '\\']) || file_name.starts_with('.') {
        return Err(Error::other("invalid file name"));
    }
    Ok(content_dir(paths, id, kind)?.join(file_name))
}

/// Enables or disables by adding/removing the `.disabled` suffix. Returns the new file name.
pub fn set_content_enabled(paths: &Paths, id: &str, kind: &str, file_name: &str, enabled: bool) -> Result<String> {
    let path = checked_file(paths, id, kind, file_name)?;
    let new_name = if enabled {
        file_name.trim_end_matches(".disabled").to_string()
    } else if file_name.ends_with(".disabled") {
        file_name.to_string()
    } else {
        format!("{file_name}.disabled")
    };
    std::fs::rename(&path, path.with_file_name(&new_name))?;
    Ok(new_name)
}

pub fn delete_content(paths: &Paths, id: &str, kind: &str, file_name: &str) -> Result<()> {
    let path = checked_file(paths, id, kind, file_name)?;
    if path.is_dir() {
        std::fs::remove_dir_all(path)?;
    } else {
        std::fs::remove_file(path)?;
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn create_list_toggle_delete() {
        let tmp = tempfile::tempdir().unwrap();
        let paths = Paths::new(tmp.path());
        paths.ensure().unwrap();
        let a = create(&paths, "My Pack!", "1.21.1", Loader::Fabric { version: "0.16.9".into() }, Some("Survival".into()), Icon::default()).unwrap();
        assert_eq!(a.id, "my-pack");
        let b = create(&paths, "My Pack!", "1.20.1", Loader::Vanilla, None, Icon::default()).unwrap();
        assert_eq!(b.id, "my-pack-2");
        assert_eq!(list(&paths).unwrap().len(), 2);

        let mods = content_dir(&paths, &a.id, "mods").unwrap();
        std::fs::create_dir_all(&mods).unwrap();
        std::fs::write(mods.join("sodium.jar"), b"x").unwrap();
        let n = set_content_enabled(&paths, &a.id, "mods", "sodium.jar", false).unwrap();
        assert_eq!(n, "sodium.jar.disabled");
        let c = list_content(&paths, &a.id, "mods").unwrap();
        assert!(!c[0].enabled);
        assert_eq!(c[0].display_name, "sodium.jar");
        assert!(checked_file(&paths, &a.id, "mods", "../instance.json").is_err());

        let d = duplicate(&paths, &a.id).unwrap();
        assert!(content_dir(&paths, &d.id, "mods").unwrap().join("sodium.jar.disabled").exists());
        delete(&paths, &a.id).unwrap();
        assert_eq!(list(&paths).unwrap().len(), 2);
        assert!(delete(&paths, "../x").is_err());
    }
}

#[cfg(test)]
mod client_default_tests {
    use super::*;

    #[test]
    fn aurora_client_is_on_by_default_once() {
        let dir = tempfile::tempdir().unwrap();
        let paths = Paths::new(dir.path());
        let mut inst = create(&paths, "Pack", "1.21.11", Loader::Vanilla, None, Icon::Preset { name: "grass".into() }).unwrap();
        // Like an instance saved by an older launcher: off, never decided.
        inst.aurora_client = false;
        inst.aurora_client_set = false;
        save(&paths, &inst).unwrap();
        assert!(get(&paths, &inst.id).unwrap().aurora_client);
        // The player turns it off: that sticks.
        let mut off = get(&paths, &inst.id).unwrap();
        off.aurora_client = false;
        save(&paths, &off).unwrap();
        assert!(!get(&paths, &inst.id).unwrap().aurora_client);
    }
}
