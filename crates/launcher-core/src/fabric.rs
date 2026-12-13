//! Fabric and Legacy Fabric loader metadata. Both run the same meta API
//! (meta.fabricmc.net and meta.legacyfabric.net), so one client serves both.

use serde::{Deserialize, Serialize};

use crate::mojang::VersionJson;
use crate::{http, Result};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Flavor {
    /// Fabric, for Minecraft 1.14 and newer.
    Fabric,
    /// Legacy Fabric, for 1.3–1.13.2 (1.8.9 and friends).
    LegacyFabric,
    /// Quilt: a Fabric fork with the same profile format (meta.quiltmc.org).
    Quilt,
}

impl Flavor {
    fn meta(self) -> &'static str {
        match self {
            Flavor::Fabric => "https://meta.fabricmc.net/v2",
            Flavor::LegacyFabric => "https://meta.legacyfabric.net/v2",
            Flavor::Quilt => "https://meta.quiltmc.org/v3",
        }
    }

    pub fn name(self) -> &'static str {
        match self {
            Flavor::Fabric => "Fabric",
            Flavor::LegacyFabric => "Legacy Fabric",
            Flavor::Quilt => "Quilt",
        }
    }

    pub(crate) fn id_prefix(self) -> &'static str {
        match self {
            Flavor::Fabric => "fabric-loader",
            Flavor::LegacyFabric => "legacyfabric-loader",
            Flavor::Quilt => "quilt-loader",
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct GameVersion {
    pub version: String,
    pub stable: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LoaderVersion {
    pub version: String,
    #[serde(default)]
    pub stable: bool,
}

#[derive(Debug, Clone, Deserialize)]
struct LoaderEntry {
    loader: LoaderVersion,
}

/// Minecraft versions this loader supports.
pub async fn game_versions(client: &reqwest::Client, flavor: Flavor) -> Result<Vec<GameVersion>> {
    http::get_json(client, &format!("{}/versions/game", flavor.meta())).await
}

/// Loader versions available for one Minecraft version, newest first.
pub async fn loader_versions(client: &reqwest::Client, flavor: Flavor, mc: &str) -> Result<Vec<LoaderVersion>> {
    let v: Vec<LoaderEntry> =
        http::get_json(client, &format!("{}/versions/loader/{}", flavor.meta(), urlencoding::encode(mc))).await?;
    let mut out: Vec<LoaderVersion> = v.into_iter().map(|e| e.loader).collect();
    if flavor == Flavor::Quilt {
        // Quilt has no "stable" flag; pre-releases say so in the version.
        for l in out.iter_mut() {
            l.stable = !l.version.contains("-beta") && !l.version.contains("-alpha") && !l.version.contains("-rc");
        }
    }
    Ok(out)
}

/// Newest stable loader for a Minecraft version (falls back to newest of any kind).
pub async fn latest_loader(client: &reqwest::Client, flavor: Flavor, mc: &str) -> Result<String> {
    let v = loader_versions(client, flavor, mc).await?;
    v.iter()
        .find(|l| l.stable)
        .or(v.first())
        .map(|l| l.version.clone())
        .ok_or_else(|| crate::Error::NotFound(format!("{} doesn't support Minecraft {mc}.", flavor.name())))
}

pub fn profile_id(flavor: Flavor, mc: &str, loader: &str) -> String {
    format!("{}-{loader}-{mc}", flavor.id_prefix())
}

/// Launcher profile JSON; it `inheritsFrom` the vanilla version.
pub async fn profile(client: &reqwest::Client, flavor: Flavor, mc: &str, loader: &str) -> Result<VersionJson> {
    let url = format!(
        "{}/versions/loader/{}/{}/profile/json",
        flavor.meta(),
        urlencoding::encode(mc),
        urlencoding::encode(loader)
    );
    http::get_json(client, &url).await
}
