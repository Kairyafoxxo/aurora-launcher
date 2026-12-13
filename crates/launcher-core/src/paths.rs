use std::path::{Component, Path, PathBuf};

use crate::{Error, Result};

/// Folder layout for everything the launcher stores.
///
/// ```text
/// <root>/
///   settings.json  accounts.json
///   instances/<id>/instance.json, icon.png, minecraft/   (game dir)
///   versions/<id>/<id>.json, <id>.jar
///   libraries/  assets/{indexes,objects,virtual,log_configs}
///   natives/<version>/   java/<component>/   cache/
/// ```
#[derive(Debug, Clone)]
pub struct Paths {
    pub root: PathBuf,
}

impl Paths {
    pub fn new(root: impl Into<PathBuf>) -> Self {
        Self { root: root.into() }
    }

    /// Default data folder: `%APPDATA%\Aurora Launcher`, `~/Library/Application Support/Aurora Launcher`,
    /// or `~/.local/share/aurora-launcher`. Dev builds use "Aurora Launcher Dev" so their offline
    /// profiles and test instances never mix with the real launcher's.
    pub fn default_root() -> PathBuf {
        let base = dirs::data_dir().unwrap_or_else(|| PathBuf::from("."));
        let dev = if crate::DEV_BUILD { "-dev" } else { "" };
        if cfg!(target_os = "linux") {
            base.join(format!("aurora-launcher{dev}"))
        } else {
            base.join(if crate::DEV_BUILD { "Aurora Launcher Dev" } else { "Aurora Launcher" })
        }
    }

    pub fn settings_file(&self) -> PathBuf { self.root.join("settings.json") }
    pub fn accounts_file(&self) -> PathBuf { self.root.join("accounts.json") }
    pub fn instances(&self) -> PathBuf { self.root.join("instances") }
    pub fn instance(&self, id: &str) -> PathBuf { self.instances().join(id) }
    pub fn versions(&self) -> PathBuf { self.root.join("versions") }
    pub fn version_dir(&self, id: &str) -> PathBuf { self.versions().join(id) }
    pub fn version_json(&self, id: &str) -> PathBuf { self.version_dir(id).join(format!("{id}.json")) }
    pub fn version_jar(&self, id: &str) -> PathBuf { self.version_dir(id).join(format!("{id}.jar")) }
    pub fn libraries(&self) -> PathBuf { self.root.join("libraries") }
    pub fn assets(&self) -> PathBuf { self.root.join("assets") }
    pub fn natives(&self, version: &str) -> PathBuf { self.root.join("natives").join(version) }
    pub fn java(&self) -> PathBuf { self.root.join("java") }
    pub fn cache(&self) -> PathBuf { self.root.join("cache") }
    pub fn theme_dir(&self) -> PathBuf { self.root.join("theme") }

    pub fn ensure(&self) -> Result<()> {
        for d in [self.instances(), self.versions(), self.libraries(), self.assets(), self.java(), self.cache(), self.theme_dir()] {
            std::fs::create_dir_all(d)?;
        }
        Ok(())
    }
}

/// Joins an untrusted relative path (from a modpack or zip) onto `base`,
/// refusing absolute paths, drive letters and `..` so files can't escape `base`.
pub fn safe_join(base: &Path, rel: &str) -> Result<PathBuf> {
    let rel = rel.replace('\\', "/");
    if rel.is_empty() || rel.starts_with('/') || rel.contains(':') {
        return Err(Error::Modpack(format!("unsafe file path in pack: {rel}")));
    }
    let mut out = base.to_path_buf();
    for c in Path::new(&rel).components() {
        match c {
            Component::Normal(p) => out.push(p),
            Component::CurDir => {}
            _ => return Err(Error::Modpack(format!("unsafe file path in pack: {rel}"))),
        }
    }
    if out == base {
        return Err(Error::Modpack(format!("unsafe file path in pack: {rel}")));
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn safe_join_rejects_escapes() {
        let b = Path::new("/tmp/inst");
        assert!(safe_join(b, "mods/a.jar").is_ok());
        assert!(safe_join(b, "../evil.jar").is_err());
        assert!(safe_join(b, "mods/../../evil").is_err());
        assert!(safe_join(b, "/etc/passwd").is_err());
        assert!(safe_join(b, "C:\\Windows\\x").is_err());
        assert!(safe_join(b, "mods\\..\\..\\x").is_err());
    }
}
