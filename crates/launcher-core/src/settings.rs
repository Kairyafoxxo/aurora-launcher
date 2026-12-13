use serde::{Deserialize, Serialize};

use crate::paths::Paths;
use crate::Result;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    pub theme: Theme,
    pub java: JavaDefaults,
    pub launcher: LauncherOptions,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct Theme {
    /// Palette family: "space", "midnight" or "deepslate" ("aurora" is the old name of space).
    pub preset: String,
    /// "dark" or "light"
    pub mode: String,
    /// Accent color as a hex string.
    pub accent: String,
    /// File name inside the data folder's `theme/` directory.
    pub background: Option<String>,
    /// 0–90: how much the background is darkened (or lightened in light mode).
    pub background_dim: u8,
    /// Background blur in px.
    pub background_blur: u8,
    /// Corner roundness in px (0 = square, like blocks).
    pub radius: u8,
    /// "display" (bundled), "system" or any installed font family name.
    pub font: String,
    /// Bevelled block-style buttons and tiles.
    pub bevels: bool,
    /// Show the instance art faded in at the top of pages other than Home.
    pub art_on_pages: bool,
    /// Smaller cards and paddings.
    pub compact: bool,
    /// Extra CSS appended after the built-in styles.
    pub custom_css: String,
    /// Animated starfield (drift, parallax, shooting stars). Off: a still starfield.
    pub moving_stars: bool,
}

impl Default for Theme {
    fn default() -> Self {
        Self {
            preset: "space".into(),
            mode: "dark".into(),
            accent: "#7c8bff".into(),
            background: None,
            background_dim: 20,
            background_blur: 0,
            radius: 10,
            font: "display".into(),
            bevels: false,
            art_on_pages: true,
            compact: false,
            custom_css: String::new(),
            moving_stars: true,
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct JavaDefaults {
    pub min_memory_mb: u32,
    pub max_memory_mb: u32,
    pub jvm_args: String,
    /// Use this Java for every instance instead of the auto-downloaded one.
    pub java_path: Option<String>,
}

impl Default for JavaDefaults {
    fn default() -> Self {
        Self { min_memory_mb: 512, max_memory_mb: 4096, jvm_args: String::new(), java_path: None }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct LauncherOptions {
    /// Azure app (client) ID used for Microsoft sign-in.
    pub azure_client_id: String,
    /// "keep", "minimize" or "close" after the game starts.
    pub after_launch: String,
    pub concurrent_downloads: usize,
    pub show_snapshots: bool,
    /// Look for a new launcher version when the launcher opens.
    pub check_updates: bool,
    /// Show what you're playing on your Discord profile.
    pub discord_presence: bool,
    /// The Discord application whose name and art the presence shows.
    pub discord_app_id: String,
    /// CurseForge API key (CurseForge requires one for search and downloads).
    pub curseforge_api_key: String,
}

impl Default for LauncherOptions {
    fn default() -> Self {
        Self {
            azure_client_id: option_env!("AURORA_AZURE_CLIENT_ID").unwrap_or("").to_string(),
            after_launch: "keep".into(),
            concurrent_downloads: 16,
            show_snapshots: false,
            check_updates: true,
            discord_presence: true,
            discord_app_id: option_env!("AURORA_DISCORD_APP_ID").unwrap_or("").to_string(),
            curseforge_api_key: String::new(),
        }
    }
}

impl Default for Settings {
    fn default() -> Self {
        Self { theme: Theme::default(), java: JavaDefaults::default(), launcher: LauncherOptions::default() }
    }
}

pub fn load(paths: &Paths) -> Settings {
    let mut s: Settings = std::fs::read(paths.settings_file())
        .ok()
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_default();
    migrate(&mut s.theme);
    s
}

/// The space makeover: themes still on the old Aurora defaults move to the new ones.
/// A color or roundness the player picked themselves is kept.
fn migrate(t: &mut Theme) {
    if t.preset == "aurora" {
        t.preset = "space".into();
        if t.accent.eq_ignore_ascii_case("#3b5bff") {
            t.accent = "#7c8bff".into();
        }
        if t.radius == 12 {
            t.radius = 10;
        }
    }
}

#[cfg(test)]
mod migrate_tests {
    use super::*;

    #[test]
    fn old_defaults_become_space() {
        let mut t = Theme { preset: "aurora".into(), accent: "#3B5BFF".into(), radius: 12, ..Theme::default() };
        migrate(&mut t);
        assert_eq!((t.preset.as_str(), t.accent.as_str(), t.radius), ("space", "#7c8bff", 10));
        let mut mine = Theme { preset: "aurora".into(), accent: "#ec4899".into(), radius: 4, ..Theme::default() };
        migrate(&mut mine);
        assert_eq!((mine.preset.as_str(), mine.accent.as_str(), mine.radius), ("space", "#ec4899", 4));
    }
}

pub fn save(paths: &Paths, s: &Settings) -> Result<()> {
    std::fs::create_dir_all(&paths.root)?;
    let tmp = paths.settings_file().with_extension("tmp");
    std::fs::write(&tmp, serde_json::to_vec_pretty(s)?)?;
    std::fs::rename(tmp, paths.settings_file())?;
    Ok(())
}
