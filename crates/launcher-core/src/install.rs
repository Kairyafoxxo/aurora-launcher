//! Downloads everything a version needs: version JSON, client jar, libraries,
//! natives, assets and the logging config.

use std::io::Read;
use std::path::{Path, PathBuf};

use crate::http::{self, Download, Hash};
use crate::mojang::{self, AssetIndex, VersionJson, VersionManifest};
use crate::paths::Paths;
use crate::progress::Reporter;
use crate::{fabric, Error, Result};

/// A version ready to launch.
#[derive(Debug, Clone)]
pub struct Prepared {
    pub json: VersionJson,
    pub vanilla_id: String,
    pub client_jar: PathBuf,
    pub classpath: Vec<PathBuf>,
    pub natives_dir: PathBuf,
    pub assets_index: String,
    /// For pre-1.7 versions, the flat folder assets are copied into.
    pub legacy_assets_dir: Option<PathBuf>,
    pub log_config: Option<(String, PathBuf)>,
    pub java_component: String,
    pub java_major: u32,
}

pub async fn manifest(paths: &Paths, client: &reqwest::Client) -> Result<VersionManifest> {
    http::get_json_cached(client, mojang::MANIFEST_URL, &paths.cache().join("version_manifest_v2.json")).await
}

/// Loads (and caches) the vanilla version JSON.
pub async fn vanilla_json(paths: &Paths, client: &reqwest::Client, id: &str) -> Result<VersionJson> {
    let file = paths.version_json(id);
    if file.is_file() {
        if let Ok(j) = serde_json::from_slice::<VersionJson>(&std::fs::read(&file)?) {
            return Ok(j);
        }
    }
    let m = manifest(paths, client).await?;
    let entry = m
        .versions
        .iter()
        .find(|v| v.id == id)
        .ok_or_else(|| Error::NotFound(format!("Minecraft {id} doesn't exist in Mojang's version list.")))?;
    let mut dl = Download::new(entry.url.clone(), file.clone(), entry.sha1.clone().map(Hash::Sha1).unwrap_or(Hash::None));
    dl.size = None;
    http::download_all(client, vec![dl], 1, "Fetching version info", &Reporter::noop()).await?;
    Ok(serde_json::from_slice(&std::fs::read(&file)?)?)
}

async fn fabric_json(paths: &Paths, client: &reqwest::Client, flavor: fabric::Flavor, mc: &str, loader: &str) -> Result<VersionJson> {
    let id = fabric::profile_id(flavor, mc, loader);
    let file = paths.version_json(&id);
    if file.is_file() {
        if let Ok(j) = serde_json::from_slice::<VersionJson>(&std::fs::read(&file)?) {
            return Ok(j);
        }
    }
    let j = fabric::profile(client, flavor, mc, loader).await?;
    std::fs::create_dir_all(paths.version_dir(&id))?;
    std::fs::write(&file, serde_json::to_vec_pretty(&j)?)?;
    Ok(j)
}

/// A mod loader profile layered on top of vanilla.
#[derive(Debug, Clone)]
pub enum LoaderProfile<'a> {
    /// Fabric, Legacy Fabric or Quilt, fetched from their meta servers.
    Fabric(fabric::Flavor, &'a str),
    /// A profile already installed in versions/ (Forge, NeoForge).
    Installed(String),
}

impl<'a> LoaderProfile<'a> {
    pub fn of(loader: &'a crate::instances::Loader) -> Option<Self> {
        if let Some((kind, v)) = loader.forge() {
            return Some(LoaderProfile::Installed(crate::forge::profile_id(kind, v)));
        }
        loader.fabric().map(|(f, v)| LoaderProfile::Fabric(f, v))
    }
}

/// Installs (or verifies) a version. `loader` adds a mod loader on top.
pub async fn prepare(
    paths: &Paths,
    client: &reqwest::Client,
    mc: &str,
    loader: Option<LoaderProfile<'_>>,
    game_dir: &Path,
    concurrency: usize,
    rep: &Reporter,
) -> Result<Prepared> {
    prepare_with(paths, client, mc, loader, game_dir, concurrency, rep, false).await
}

/// Like [`prepare`], but throws away cached version files, checks every asset's hash and
/// unpacks natives again: fixes damaged installs.
pub async fn repair(
    paths: &Paths,
    client: &reqwest::Client,
    mc: &str,
    loader: Option<LoaderProfile<'_>>,
    game_dir: &Path,
    concurrency: usize,
    rep: &Reporter,
) -> Result<Prepared> {
    rep.report("Clearing cached version files", 0, 1);
    let _ = std::fs::remove_file(paths.version_json(mc));
    if let Some(LoaderProfile::Fabric(flavor, l)) = &loader {
        let _ = std::fs::remove_dir_all(paths.version_dir(&fabric::profile_id(*flavor, mc, l)));
    }
    let _ = std::fs::remove_dir_all(paths.natives(mc));
    prepare_with(paths, client, mc, loader, game_dir, concurrency, rep, true).await
}

#[allow(clippy::too_many_arguments)]
async fn prepare_with(
    paths: &Paths,
    client: &reqwest::Client,
    mc: &str,
    loader: Option<LoaderProfile<'_>>,
    game_dir: &Path,
    concurrency: usize,
    rep: &Reporter,
    deep: bool,
) -> Result<Prepared> {
    paths.ensure()?;
    rep.report("Fetching version info", 0, 1);
    let vanilla = vanilla_json(paths, client, mc).await?;
    let json = match &loader {
        Some(LoaderProfile::Fabric(flavor, l)) => mojang::merge(vanilla.clone(), fabric_json(paths, client, *flavor, mc, l).await?),
        Some(LoaderProfile::Installed(id)) => {
            let bytes = std::fs::read(paths.version_json(id)).map_err(|_| Error::other("The mod loader isn't installed yet. Launch again to install it."))?;
            mojang::merge(vanilla.clone(), serde_json::from_slice(&bytes)?)
        }
        None => vanilla.clone(),
    };

    let mut downloads = vec![];

    // Client jar
    let client_jar = paths.version_jar(mc);
    let client_ref = json
        .downloads
        .as_ref()
        .and_then(|d| d.get("client"))
        .ok_or_else(|| Error::other(format!("Minecraft {mc} has no client download")))?;
    downloads.push(Download {
        urls: vec![client_ref.url.clone()],
        path: client_jar.clone(),
        hash: client_ref.sha1.clone().map(Hash::Sha1).unwrap_or(Hash::None),
        size: client_ref.size,
    });

    // Libraries
    let mut classpath = vec![];
    let mut natives = vec![];
    for lib in &json.libraries {
        for r in lib.resolve(&json.libraries) {
            let path = paths.libraries().join(&r.path);
            if let Some(url) = &r.url {
                downloads.push(Download {
                    urls: vec![url.clone()],
                    path: path.clone(),
                    hash: r.sha1.clone().map(Hash::Sha1).unwrap_or(Hash::None),
                    size: r.size,
                });
            }
            if r.extract_native {
                natives.push((path, r.exclude.clone()));
            } else if !classpath.contains(&path) {
                classpath.push(path);
            }
        }
    }
    // Forge and NeoForge expect the game jar under their own version name.
    let jar_on_classpath = match &loader {
        Some(LoaderProfile::Installed(id)) => paths.version_jar(id),
        _ => client_jar.clone(),
    };
    classpath.push(jar_on_classpath.clone());

    // Logging config (has the log4shell fix)
    let mut log_config = None;
    if let Some(lc) = json.logging.as_ref().and_then(|l| l.client.as_ref()) {
        let name = lc.file.id.clone().unwrap_or_else(|| "client-log4j.xml".into());
        let p = paths.assets().join("log_configs").join(&name);
        downloads.push(Download::new(lc.file.url.clone(), p.clone(), lc.file.sha1.clone().map(Hash::Sha1).unwrap_or(Hash::None)));
        log_config = Some((lc.argument.clone(), p));
    }

    // Asset index
    let ai = json.asset_index.clone().ok_or_else(|| Error::other("version has no asset index"))?;
    let index_path = paths.assets().join("indexes").join(format!("{}.json", ai.id));
    http::download_all(
        client,
        vec![Download { urls: vec![ai.url.clone()], path: index_path.clone(), hash: ai.sha1.clone().map(Hash::Sha1).unwrap_or(Hash::None), size: ai.size }],
        1,
        "Fetching asset index",
        rep,
    )
    .await?;
    let index: AssetIndex = serde_json::from_slice(&std::fs::read(&index_path)?)?;

    rep.report("Downloading game files", 0, downloads.len() as u64);
    http::download_all(client, downloads, concurrency, "Downloading game files", rep).await?;
    if jar_on_classpath != client_jar {
        let same = std::fs::metadata(&jar_on_classpath).map(|m| m.len()).ok() == std::fs::metadata(&client_jar).map(|m| m.len()).ok();
        if !same {
            std::fs::copy(&client_jar, &jar_on_classpath)?;
        }
    }

    let mut asset_dls = vec![];
    for obj in index.objects.values() {
        let sub = &obj.hash[..2];
        asset_dls.push(Download {
            urls: vec![format!("{}/{sub}/{}", mojang::RESOURCES_URL, obj.hash)],
            path: paths.assets().join("objects").join(sub).join(&obj.hash),
            hash: Hash::Sha1(obj.hash.clone()),
            size: Some(obj.size),
        });
    }
    // Asset files are content-addressed; a size check is enough for files already present.
    // Repair checks every hash instead.
    let (present, missing): (Vec<_>, Vec<_>) = asset_dls.into_iter().partition(|d| {
        !deep && std::fs::metadata(&d.path).map(|m| Some(m.len()) == d.size).unwrap_or(false)
    });
    let _ = present;
    http::download_all(client, missing, concurrency, "Downloading assets", rep).await?;

    // Natives (old style)
    let natives_dir = paths.natives(mc);
    std::fs::create_dir_all(&natives_dir)?;
    for (jar, exclude) in &natives {
        extract_natives(jar, &natives_dir, exclude)?;
    }

    // Very old versions read assets from a flat folder
    let mut legacy_assets_dir = None;
    if index.r#virtual || index.map_to_resources {
        let target = if index.map_to_resources {
            game_dir.join("resources")
        } else {
            paths.assets().join("virtual").join(&ai.id)
        };
        rep.report("Preparing legacy assets", 0, 1);
        for (name, obj) in &index.objects {
            let dst = crate::paths::safe_join(&target, name)?;
            if dst.exists() {
                continue;
            }
            if let Some(p) = dst.parent() {
                std::fs::create_dir_all(p)?;
            }
            let src = paths.assets().join("objects").join(&obj.hash[..2]).join(&obj.hash);
            std::fs::copy(src, dst)?;
        }
        legacy_assets_dir = Some(target);
    }

    let (java_component, java_major) = match &json.java_version {
        Some(j) => (j.component.clone(), j.major_version),
        None => ("jre-legacy".to_string(), 8),
    };

    rep.finish("Ready");
    Ok(Prepared {
        vanilla_id: mc.to_string(),
        json,
        client_jar,
        classpath,
        natives_dir,
        assets_index: ai.id,
        legacy_assets_dir,
        log_config,
        java_component,
        java_major,
    })
}

fn extract_natives(jar: &Path, dir: &Path, exclude: &[String]) -> Result<()> {
    let f = std::fs::File::open(jar)?;
    let mut z = zip::ZipArchive::new(f)?;
    for i in 0..z.len() {
        let mut e = z.by_index(i)?;
        let name = e.name().to_string();
        if e.is_dir() || exclude.iter().any(|x| name.starts_with(x.as_str())) || name.starts_with("META-INF") {
            continue;
        }
        let Some(rel) = e.enclosed_name() else { continue };
        let out = dir.join(rel);
        if out.exists() {
            continue;
        }
        if let Some(p) = out.parent() {
            std::fs::create_dir_all(p)?;
        }
        let mut buf = vec![];
        e.read_to_end(&mut buf)?;
        std::fs::write(out, buf)?;
    }
    Ok(())
}
