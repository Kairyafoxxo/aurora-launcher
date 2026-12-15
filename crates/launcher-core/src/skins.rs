//! The Skins page: a library of skins the player uploads themselves, applied to their account
//! through Mojang's official profile API, plus switching between capes the account owns.
//!
//! Aurora offers no skins or capes of its own. Skins live in `<data>/skins/` as PNGs with a small
//! index; applying one uploads it to the player's Minecraft profile, so it shows everywhere.

use std::path::{Path, PathBuf};

use serde::{Deserialize, Serialize};

use crate::paths::Paths;
use crate::{Error, Result};

const PROFILE: &str = "https://api.minecraftservices.com/minecraft/profile";
/// Mojang's own upload limit is generous; real skins are a few KB.
const MAX_BYTES: usize = 256 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Variant {
    /// Steve-style arms (4 pixels wide).
    Classic,
    /// Alex-style arms (3 pixels wide).
    Slim,
}

impl Variant {
    fn api(self) -> &'static str {
        match self {
            Variant::Classic => "classic",
            Variant::Slim => "slim",
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SavedSkin {
    pub id: String,
    pub name: String,
    pub variant: Variant,
    /// Unix seconds.
    pub added: u64,
    /// SHA-1 of the PNG, to spot duplicates and match the account's current skin.
    pub sha1: String,
}

/// A saved skin with its image, for the page.
#[derive(Debug, Clone, Serialize)]
pub struct SkinView {
    #[serde(flatten)]
    pub skin: SavedSkin,
    pub image: String,
}

fn dir(paths: &Paths) -> PathBuf {
    paths.root.join("skins")
}

fn index_file(paths: &Paths) -> PathBuf {
    dir(paths).join("skins.json")
}

fn png_file(paths: &Paths, id: &str) -> Result<PathBuf> {
    if id.is_empty() || !id.chars().all(|c| c.is_ascii_alphanumeric() || c == '-') {
        return Err(Error::other("Unknown skin"));
    }
    Ok(dir(paths).join(format!("{id}.png")))
}

fn load(paths: &Paths) -> Vec<SavedSkin> {
    std::fs::read(index_file(paths)).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default()
}

fn save(paths: &Paths, skins: &[SavedSkin]) -> Result<()> {
    std::fs::create_dir_all(dir(paths))?;
    let tmp = index_file(paths).with_extension("json.tmp");
    std::fs::write(&tmp, serde_json::to_vec_pretty(skins)?)?;
    std::fs::rename(tmp, index_file(paths))?;
    Ok(())
}

fn data_url(bytes: &[u8]) -> String {
    use base64::Engine;
    format!("data:image/png;base64,{}", base64::engine::general_purpose::STANDARD.encode(bytes))
}

/// Checks a skin PNG: 64x64, or the older 64x32 layout.
pub fn check_png(bytes: &[u8]) -> Result<(u32, u32)> {
    const SIG: [u8; 8] = [0x89, b'P', b'N', b'G', 0x0d, 0x0a, 0x1a, 0x0a];
    if bytes.len() < 24 || bytes[..8] != SIG || &bytes[12..16] != b"IHDR" {
        return Err(Error::other("Skins have to be PNG images."));
    }
    if bytes.len() > MAX_BYTES {
        return Err(Error::other("That image is too big to be a skin (over 256 KB)."));
    }
    let w = u32::from_be_bytes([bytes[16], bytes[17], bytes[18], bytes[19]]);
    let h = u32::from_be_bytes([bytes[20], bytes[21], bytes[22], bytes[23]]);
    if w != 64 || (h != 64 && h != 32) {
        return Err(Error::other(format!("That image is {w}x{h}. Minecraft skins are 64x64 (or the older 64x32).")));
    }
    Ok((w, h))
}

pub fn list(paths: &Paths) -> Vec<SkinView> {
    load(paths)
        .into_iter()
        .filter_map(|s| {
            let bytes = std::fs::read(png_file(paths, &s.id).ok()?).ok()?;
            Some(SkinView { image: data_url(&bytes), skin: s })
        })
        .collect()
}

fn sha1(bytes: &[u8]) -> String {
    use sha1::{Digest, Sha1};
    hex::encode(Sha1::digest(bytes))
}

/// Adds a skin PNG to the library (or returns the existing entry for the same image).
pub fn add(paths: &Paths, bytes: &[u8], name: &str, variant: Option<Variant>) -> Result<SkinView> {
    check_png(bytes)?;
    let mut skins = load(paths);
    let hash = sha1(bytes);
    if let Some(s) = skins.iter().find(|s| s.sha1 == hash) {
        return Ok(SkinView { skin: s.clone(), image: data_url(bytes) });
    }
    let id = format!("{}-{}", crate::instances::now(), &hash[..8]);
    let name = name.trim();
    let skin = SavedSkin {
        id: id.clone(),
        name: if name.is_empty() { format!("Skin {}", skins.len() + 1) } else { name.chars().take(40).collect() },
        variant: variant.unwrap_or(Variant::Classic),
        added: crate::instances::now(),
        sha1: hash,
    };
    std::fs::create_dir_all(dir(paths))?;
    std::fs::write(png_file(paths, &id)?, bytes)?;
    skins.push(skin.clone());
    save(paths, &skins)?;
    Ok(SkinView { skin, image: data_url(bytes) })
}

pub fn add_file(paths: &Paths, path: &Path, variant: Option<Variant>) -> Result<SkinView> {
    let bytes = std::fs::read(path)?;
    let name = path.file_stem().map(|s| s.to_string_lossy().replace(['_', '-'], " ")).unwrap_or_default();
    add(paths, &bytes, &name, variant)
}

pub fn update(paths: &Paths, id: &str, name: Option<&str>, variant: Option<Variant>) -> Result<()> {
    let mut skins = load(paths);
    let s = skins.iter_mut().find(|s| s.id == id).ok_or_else(|| Error::NotFound("Skin not found".into()))?;
    if let Some(n) = name.map(str::trim).filter(|n| !n.is_empty()) {
        s.name = n.chars().take(40).collect();
    }
    if let Some(v) = variant {
        s.variant = v;
    }
    save(paths, &skins)
}

pub fn remove(paths: &Paths, id: &str) -> Result<()> {
    let mut skins = load(paths);
    skins.retain(|s| s.id != id);
    let _ = std::fs::remove_file(png_file(paths, id)?);
    save(paths, &skins)
}

// ---------- the account's profile ----------

#[derive(Debug, Clone, Serialize)]
pub struct OwnedCape {
    pub id: String,
    pub name: String,
    pub active: bool,
    pub image: Option<String>,
}

#[derive(Debug, Clone, Serialize)]
pub struct Profile {
    pub uuid: String,
    pub name: String,
    /// The skin on the account now (data URL), and its arm style.
    pub skin: Option<String>,
    pub variant: Variant,
    /// Which saved skin matches the account's skin, if any.
    pub saved_id: Option<String>,
    pub capes: Vec<OwnedCape>,
}

async fn image(client: &reqwest::Client, url: &str) -> Option<Vec<u8>> {
    // Only Mojang's texture server.
    let u = reqwest::Url::parse(url).ok()?;
    if u.host_str() != Some("textures.minecraft.net") {
        return None;
    }
    let mut u = u;
    let _ = u.set_scheme("https");
    client.get(u).send().await.ok()?.error_for_status().ok()?.bytes().await.ok().map(|b| b.to_vec())
}

async fn read_profile(paths: &Paths, client: &reqwest::Client, v: serde_json::Value) -> Result<Profile> {
    let skins = v["skins"].as_array().cloned().unwrap_or_default();
    let active = skins.iter().find(|s| s["state"] == "ACTIVE").or(skins.first());
    let (mut skin, mut variant, mut saved_id) = (None, Variant::Classic, None);
    if let Some(s) = active {
        variant = if s["variant"].as_str().unwrap_or("").eq_ignore_ascii_case("slim") { Variant::Slim } else { Variant::Classic };
        if let Some(bytes) = image(client, s["url"].as_str().unwrap_or("")).await {
            let hash = sha1(&bytes);
            saved_id = load(paths).into_iter().find(|x| x.sha1 == hash).map(|x| x.id);
            skin = Some(data_url(&bytes));
        }
    }
    let mut capes = vec![];
    for c in v["capes"].as_array().cloned().unwrap_or_default() {
        capes.push(OwnedCape {
            id: c["id"].as_str().unwrap_or_default().to_string(),
            name: c["alias"].as_str().unwrap_or("Cape").to_string(),
            active: c["state"] == "ACTIVE",
            image: image(client, c["url"].as_str().unwrap_or("")).await.map(|b| data_url(&b)),
        });
    }
    Ok(Profile {
        uuid: v["id"].as_str().unwrap_or_default().to_string(),
        name: v["name"].as_str().unwrap_or_default().to_string(),
        skin,
        variant,
        saved_id,
        capes,
    })
}

async fn checked(resp: reqwest::Response, what: &str) -> Result<serde_json::Value> {
    let status = resp.status();
    if status.as_u16() == 401 {
        return Err(Error::Auth("Your sign-in has expired. Sign in again under Accounts.".into()));
    }
    if status.as_u16() == 429 {
        return Err(Error::other("Minecraft says to slow down. Wait a minute, then try again."));
    }
    if !status.is_success() {
        let body = resp.text().await.unwrap_or_default();
        let msg = serde_json::from_str::<serde_json::Value>(&body)
            .ok()
            .and_then(|v| v["errorMessage"].as_str().or(v["error"].as_str()).map(String::from))
            .unwrap_or_else(|| format!("HTTP {status}"));
        return Err(Error::other(format!("Couldn't {what}: {msg}")));
    }
    if status.as_u16() == 204 {
        return Ok(serde_json::Value::Null);
    }
    Ok(resp.json().await?)
}

pub async fn profile(paths: &Paths, client: &reqwest::Client, token: &str) -> Result<Profile> {
    let v = checked(client.get(PROFILE).bearer_auth(token).send().await?, "load your profile").await?;
    read_profile(paths, client, v).await
}

/// Uploads a saved skin to the account.
pub async fn apply(paths: &Paths, client: &reqwest::Client, token: &str, id: &str) -> Result<Profile> {
    let skin = load(paths).into_iter().find(|s| s.id == id).ok_or_else(|| Error::NotFound("Skin not found".into()))?;
    let bytes = std::fs::read(png_file(paths, id)?)?;
    check_png(&bytes)?;
    let part = reqwest::multipart::Part::bytes(bytes).file_name("skin.png").mime_str("image/png")?;
    let form = reqwest::multipart::Form::new().text("variant", skin.variant.api()).part("file", part);
    let v = checked(client.post(format!("{PROFILE}/skins")).bearer_auth(token).multipart(form).send().await?, "change your skin").await?;
    if v.is_null() {
        return profile(paths, client, token).await;
    }
    read_profile(paths, client, v).await
}

/// Shows one of the account's own capes, or none.
pub async fn set_cape(paths: &Paths, client: &reqwest::Client, token: &str, cape: Option<&str>) -> Result<Profile> {
    let url = format!("{PROFILE}/capes/active");
    let resp = match cape {
        Some(id) => client.put(&url).bearer_auth(token).json(&serde_json::json!({ "capeId": id })).send().await?,
        None => client.delete(&url).bearer_auth(token).send().await?,
    };
    let v = checked(resp, "change your cape").await?;
    if v.is_null() {
        return profile(paths, client, token).await;
    }
    read_profile(paths, client, v).await
}

#[cfg(test)]
mod tests {
    use super::*;

    fn png(w: u32, h: u32) -> Vec<u8> {
        let mut b = vec![0x89, b'P', b'N', b'G', 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 13];
        b.extend_from_slice(b"IHDR");
        b.extend_from_slice(&w.to_be_bytes());
        b.extend_from_slice(&h.to_be_bytes());
        b.extend_from_slice(&[8, 6, 0, 0, 0]);
        b
    }

    #[test]
    fn skin_sizes() {
        assert!(check_png(&png(64, 64)).is_ok());
        assert!(check_png(&png(64, 32)).is_ok());
        assert!(check_png(&png(128, 128)).is_err());
        assert!(check_png(b"GIF89a not a png at all...").is_err());
    }

    #[test]
    fn library_add_rename_remove() {
        let dir = tempfile::tempdir().unwrap();
        let paths = Paths::new(dir.path());
        let a = add(&paths, &png(64, 64), "My skin", Some(Variant::Slim)).unwrap();
        // Same image again: no duplicate.
        let again = add(&paths, &png(64, 64), "Copy", None).unwrap();
        assert_eq!(a.skin.id, again.skin.id);
        assert_eq!(list(&paths).len(), 1);
        update(&paths, &a.skin.id, Some("Renamed"), Some(Variant::Classic)).unwrap();
        let l = list(&paths);
        assert_eq!(l[0].skin.name, "Renamed");
        assert_eq!(l[0].skin.variant, Variant::Classic);
        remove(&paths, &a.skin.id).unwrap();
        assert!(list(&paths).is_empty());
        assert!(png_file(&paths, "../evil").is_err());
    }
}
