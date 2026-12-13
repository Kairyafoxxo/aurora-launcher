//! launcher-core: everything Aurora Launcher needs to install and launch Minecraft: Java Edition.
//!
//! This crate has no Tauri dependency, so it can be tested, reused in a CLI,
//! or swapped under a different UI.

/// True in private dev builds (the `dev` feature): offline profiles without a Microsoft
/// account and a separate data folder. Release builds never set it.
pub const DEV_BUILD: bool = cfg!(feature = "dev");

pub mod accounts;
pub mod auth;
pub mod backups;
pub mod client;
pub mod content_meta;
pub mod crash;
pub mod curseforge;
pub mod error;
pub mod fabric;
pub mod forge;
pub mod http;
pub mod install;
pub mod instances;
pub mod java;
pub mod launch;
pub mod maven;
pub mod modrinth;
pub mod mojang;
pub mod mrpack;
pub mod paths;
pub mod updates;
pub mod progress;
pub mod rules;
pub mod servers;
pub mod settings;

pub use error::{Error, Result};
pub use reqwest;

/// Shown to Mojang, Modrinth and Fabric in the User-Agent header.
pub const LAUNCHER_NAME: &str = "Aurora Launcher";
pub const LAUNCHER_VERSION: &str = env!("CARGO_PKG_VERSION");

pub fn user_agent() -> String {
    format!("aurora-launcher/{LAUNCHER_VERSION} (github.com/your-name/aurora-launcher)")
}
