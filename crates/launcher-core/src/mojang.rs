//! Mojang version manifest and version JSON (also used for Fabric profiles via `inheritsFrom`).

use std::collections::{HashMap, HashSet};

use serde::{Deserialize, Serialize};

use crate::maven;
use crate::rules::{self, Features, Rule};

pub const MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
pub const RESOURCES_URL: &str = "https://resources.download.minecraft.net";
pub const LIBRARIES_URL: &str = "https://libraries.minecraft.net/";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VersionManifest {
    pub latest: Latest,
    pub versions: Vec<ManifestEntry>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Latest {
    pub release: String,
    pub snapshot: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ManifestEntry {
    pub id: String,
    #[serde(rename = "type")]
    pub kind: String,
    pub url: String,
    pub release_time: String,
    #[serde(default)]
    pub sha1: Option<String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionJson {
    pub id: String,
    #[serde(default)]
    pub inherits_from: Option<String>,
    #[serde(default)]
    pub main_class: Option<String>,
    #[serde(default)]
    pub arguments: Option<Arguments>,
    /// Pre-1.13 style: one space-separated string.
    #[serde(default)]
    pub minecraft_arguments: Option<String>,
    #[serde(default)]
    pub libraries: Vec<Library>,
    #[serde(default)]
    pub asset_index: Option<AssetIndexRef>,
    #[serde(default)]
    pub assets: Option<String>,
    #[serde(default)]
    pub downloads: Option<HashMap<String, FileRef>>,
    #[serde(default)]
    pub java_version: Option<JavaVersion>,
    #[serde(default)]
    pub logging: Option<Logging>,
    #[serde(rename = "type", default)]
    pub kind: Option<String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Arguments {
    #[serde(default)]
    pub game: Vec<Argument>,
    #[serde(default)]
    pub jvm: Vec<Argument>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(untagged)]
pub enum Argument {
    Plain(String),
    Ruled { rules: Vec<Rule>, value: ArgValue },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(untagged)]
pub enum ArgValue {
    One(String),
    Many(Vec<String>),
}

impl Argument {
    pub fn resolve(&self, feats: &Features) -> Vec<String> {
        match self {
            Argument::Plain(s) => vec![s.clone()],
            Argument::Ruled { rules, value } => {
                if !rules::allowed(rules, feats) {
                    return vec![];
                }
                match value {
                    ArgValue::One(s) => vec![s.clone()],
                    ArgValue::Many(v) => v.clone(),
                }
            }
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FileRef {
    #[serde(default)]
    pub sha1: Option<String>,
    #[serde(default)]
    pub size: Option<u64>,
    pub url: String,
    #[serde(default)]
    pub path: Option<String>,
    #[serde(default)]
    pub id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AssetIndexRef {
    pub id: String,
    pub sha1: Option<String>,
    pub size: Option<u64>,
    pub url: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct JavaVersion {
    pub component: String,
    pub major_version: u32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Logging {
    pub client: Option<LoggingClient>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LoggingClient {
    pub argument: String,
    pub file: FileRef,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Library {
    pub name: String,
    #[serde(default)]
    pub downloads: Option<LibraryDownloads>,
    /// Maven repo base, used by Fabric libraries.
    #[serde(default)]
    pub url: Option<String>,
    #[serde(default)]
    pub sha1: Option<String>,
    #[serde(default)]
    pub size: Option<u64>,
    #[serde(default)]
    pub rules: Vec<Rule>,
    /// Old-style natives: os name → classifier (may contain `${arch}`).
    #[serde(default)]
    pub natives: Option<HashMap<String, String>>,
    #[serde(default)]
    pub extract: Option<Extract>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct LibraryDownloads {
    #[serde(default)]
    pub artifact: Option<FileRef>,
    #[serde(default)]
    pub classifiers: Option<HashMap<String, FileRef>>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct Extract {
    #[serde(default)]
    pub exclude: Vec<String>,
}

/// A library file that should exist on disk for the current platform.
#[derive(Debug, Clone)]
pub struct ResolvedLib {
    pub path: String, // relative to libraries/
    pub url: Option<String>,
    pub sha1: Option<String>,
    pub size: Option<u64>,
    /// Old-style native jar: unzip into natives dir instead of adding to classpath.
    pub extract_native: bool,
    pub exclude: Vec<String>,
}

impl Library {
    /// Classifier-style "natives-<os>[-arch]" in the coordinate (1.19+ style).
    fn native_suffix(&self) -> Option<&str> {
        let parts: Vec<&str> = self.name.split(':').collect();
        parts.get(3).copied().filter(|c| c.starts_with("natives-"))
    }

    pub fn resolve(&self, all: &[Library]) -> Vec<ResolvedLib> {
        let feats = Features::default();
        if !rules::allowed(&self.rules, &feats) {
            return vec![];
        }

        // 1.19+ natives are separate libraries; pick the right CPU variant.
        if let Some(cls) = self.native_suffix() {
            let arm = cls.ends_with("-arm64") || cls.ends_with("-aarch_64");
            let x86 = cls.ends_with("-x86");
            if rules::is_arm64() {
                if x86 {
                    return vec![];
                }
                if !arm {
                    // generic variant: skip if an arm64 one exists for the same artifact
                    let base = self.name.rsplit_once(':').map(|x| x.0).unwrap_or("");
                    let has_arm = all.iter().any(|l| {
                        l.name.starts_with(base) && (l.name.ends_with("-arm64") || l.name.ends_with("-aarch_64"))
                    });
                    if has_arm {
                        return vec![];
                    }
                }
            } else if arm || (x86 && cfg!(target_arch = "x86_64")) {
                return vec![];
            }
        }

        let mut out = vec![];

        // Main artifact
        if let Some(a) = self.downloads.as_ref().and_then(|d| d.artifact.as_ref()) {
            let path = a.path.clone().or_else(|| maven::coord_to_path(&self.name));
            if let Some(path) = path {
                out.push(ResolvedLib {
                    path,
                    url: if a.url.is_empty() { None } else { Some(a.url.clone()) },
                    sha1: a.sha1.clone(),
                    size: a.size,
                    extract_native: false,
                    exclude: vec![],
                });
            }
        } else if self.natives.is_none() {
            // Fabric-style: name + maven url
            if let Some(path) = maven::coord_to_path(&self.name) {
                let base = self.url.clone().unwrap_or_else(|| LIBRARIES_URL.to_string());
                let base = if base.ends_with('/') { base } else { format!("{base}/") };
                out.push(ResolvedLib {
                    url: Some(format!("{base}{path}")),
                    path,
                    sha1: self.sha1.clone(),
                    size: self.size,
                    extract_native: false,
                    exclude: vec![],
                });
            }
        }

        // Old-style natives
        if let Some(natives) = &self.natives {
            if let Some(cls) = natives.get(rules::os_name()) {
                let arch = if cfg!(target_pointer_width = "64") { "64" } else { "32" };
                let cls = cls.replace("${arch}", arch);
                let file = self
                    .downloads
                    .as_ref()
                    .and_then(|d| d.classifiers.as_ref())
                    .and_then(|c| c.get(&cls));
                let coord = format!("{}:{}", self.name, cls);
                if let Some(f) = file {
                    if let Some(path) = f.path.clone().or_else(|| maven::coord_to_path(&coord)) {
                        out.push(ResolvedLib {
                            path,
                            url: Some(f.url.clone()),
                            sha1: f.sha1.clone(),
                            size: f.size,
                            extract_native: true,
                            exclude: self.extract.as_ref().map(|e| e.exclude.clone()).unwrap_or_default(),
                        });
                    }
                }
            }
        }
        out
    }
}

/// Merges a child profile (e.g. Fabric) onto its parent (vanilla).
/// Child libraries win when both define the same `group:artifact`.
pub fn merge(parent: VersionJson, child: VersionJson) -> VersionJson {
    let mut seen = HashSet::new();
    let mut libs = vec![];
    for l in child.libraries.iter().chain(parent.libraries.iter()) {
        if seen.insert(maven::coord_key(&l.name)) {
            libs.push(l.clone());
        }
    }
    let arguments = match (parent.arguments, child.arguments) {
        (Some(mut p), Some(c)) => {
            p.game.extend(c.game);
            p.jvm.extend(c.jvm);
            Some(p)
        }
        (p, c) => c.or(p),
    };
    VersionJson {
        id: child.id,
        inherits_from: None,
        main_class: child.main_class.or(parent.main_class),
        arguments,
        minecraft_arguments: child.minecraft_arguments.or(parent.minecraft_arguments),
        libraries: libs,
        asset_index: child.asset_index.or(parent.asset_index),
        assets: child.assets.or(parent.assets),
        downloads: child.downloads.or(parent.downloads),
        java_version: child.java_version.or(parent.java_version),
        logging: child.logging.or(parent.logging),
        kind: child.kind.or(parent.kind),
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AssetIndex {
    pub objects: HashMap<String, AssetObject>,
    #[serde(default)]
    pub r#virtual: bool,
    #[serde(default)]
    pub map_to_resources: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct AssetObject {
    pub hash: String,
    pub size: u64,
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_modern_args_and_merges_fabric() {
        let vanilla: VersionJson = serde_json::from_str(r#"{
            "id":"1.21.1","mainClass":"net.minecraft.client.main.Main",
            "arguments":{"game":["--username","${auth_player_name}",
                {"rules":[{"action":"allow","features":{"has_custom_resolution":true}}],"value":["--width","${resolution_width}"]}],
              "jvm":["-cp","${classpath}"]},
            "libraries":[{"name":"org.ow2.asm:asm:9.3","downloads":{"artifact":{"path":"org/ow2/asm/asm/9.3/asm-9.3.jar","url":"https://x/asm.jar","sha1":"a","size":1}}}],
            "javaVersion":{"component":"java-runtime-delta","majorVersion":21}
        }"#).unwrap();
        let fabric: VersionJson = serde_json::from_str(r#"{
            "id":"fabric-loader-0.16.9-1.21.1","inheritsFrom":"1.21.1",
            "mainClass":"net.fabricmc.loader.impl.launch.knot.KnotClient",
            "arguments":{"game":[],"jvm":["-DFabricMcEmu= net.minecraft.client.main.Main "]},
            "libraries":[{"name":"org.ow2.asm:asm:9.7","url":"https://maven.fabricmc.net/"},
                         {"name":"net.fabricmc:fabric-loader:0.16.9","url":"https://maven.fabricmc.net/"}]
        }"#).unwrap();
        let m = merge(vanilla, fabric);
        assert_eq!(m.main_class.as_deref(), Some("net.fabricmc.loader.impl.launch.knot.KnotClient"));
        assert_eq!(m.libraries.len(), 2, "asm should be de-duplicated, keeping Fabric's");
        assert_eq!(m.libraries[0].name, "org.ow2.asm:asm:9.7");
        assert_eq!(m.arguments.as_ref().unwrap().jvm.len(), 3);
        assert_eq!(m.java_version.unwrap().major_version, 21);

        let r = m.libraries[1].resolve(&m.libraries);
        assert_eq!(r[0].url.as_deref(), Some("https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.16.9/fabric-loader-0.16.9.jar"));

        let args = &m.arguments.unwrap().game;
        let off: Vec<String> = args.iter().flat_map(|a| a.resolve(&Features::default())).collect();
        assert_eq!(off, vec!["--username", "${auth_player_name}"]);
        let on: Vec<String> = args.iter().flat_map(|a| a.resolve(&Features { has_custom_resolution: true, ..Default::default() })).collect();
        assert_eq!(on.len(), 4);
    }

    #[test]
    fn old_style_natives() {
        let lib: Library = serde_json::from_str(r#"{
            "name":"org.lwjgl.lwjgl:lwjgl-platform:2.9.4",
            "natives":{"linux":"natives-linux","windows":"natives-windows-${arch}","osx":"natives-osx"},
            "extract":{"exclude":["META-INF/"]},
            "downloads":{"classifiers":{
                "natives-linux":{"path":"l.jar","url":"u-linux","sha1":"x","size":1},
                "natives-windows-64":{"path":"w.jar","url":"u-win","sha1":"x","size":1},
                "natives-osx":{"path":"o.jar","url":"u-osx","sha1":"x","size":1}}}
        }"#).unwrap();
        let r = lib.resolve(&[]);
        assert_eq!(r.len(), 1);
        assert!(r[0].extract_native);
        assert_eq!(r[0].exclude, vec!["META-INF/"]);
    }
}
