use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Arc;

use futures::{stream, StreamExt, TryStreamExt};
use sha1::{Digest, Sha1};
use sha2::Sha512;
use tokio::io::AsyncWriteExt;

use crate::progress::Reporter;
use crate::{Error, Result};

pub fn client() -> reqwest::Client {
    reqwest::Client::builder()
        .user_agent(crate::user_agent())
        .connect_timeout(std::time::Duration::from_secs(20))
        .build()
        .expect("http client")
}

#[derive(Debug, Clone, PartialEq)]
pub enum Hash {
    Sha1(String),
    Sha512(String),
    None,
}

/// A file to fetch into place.
#[derive(Debug, Clone)]
pub struct Download {
    pub urls: Vec<String>,
    pub path: PathBuf,
    pub hash: Hash,
    pub size: Option<u64>,
}

impl Download {
    pub fn new(url: impl Into<String>, path: impl Into<PathBuf>, hash: Hash) -> Self {
        Self { urls: vec![url.into()], path: path.into(), hash, size: None }
    }
}

pub fn sha1_file(path: &Path) -> Result<String> {
    let mut h = Sha1::new();
    let mut f = std::fs::File::open(path)?;
    std::io::copy(&mut f, &mut h)?;
    Ok(hex::encode(h.finalize()))
}

pub fn sha512_file(path: &Path) -> Result<String> {
    let mut h = Sha512::new();
    let mut f = std::fs::File::open(path)?;
    std::io::copy(&mut f, &mut h)?;
    Ok(hex::encode(h.finalize()))
}

/// True if the file already exists with the expected hash (or size, if no hash).
pub fn is_valid(d: &Download) -> bool {
    let Ok(meta) = std::fs::metadata(&d.path) else { return false };
    if let Some(sz) = d.size {
        if meta.len() != sz {
            return false;
        }
    }
    match &d.hash {
        Hash::Sha1(h) => sha1_file(&d.path).map(|x| x.eq_ignore_ascii_case(h)).unwrap_or(false),
        Hash::Sha512(h) => sha512_file(&d.path).map(|x| x.eq_ignore_ascii_case(h)).unwrap_or(false),
        Hash::None => meta.len() > 0,
    }
}

async fn fetch_one(client: &reqwest::Client, d: &Download, bytes: &AtomicU64) -> Result<()> {
    if let Some(parent) = d.path.parent() {
        tokio::fs::create_dir_all(parent).await?;
    }
    let mut last_err = None;
    for attempt in 0..3 {
        for url in &d.urls {
            match fetch_to(client, url, d, bytes).await {
                Ok(()) => return Ok(()),
                Err(e) => {
                    log::warn!("download {url} failed (attempt {attempt}): {e}");
                    last_err = Some(e);
                }
            }
        }
        tokio::time::sleep(std::time::Duration::from_millis(400 * (attempt + 1))).await;
    }
    Err(last_err.unwrap_or_else(|| Error::other("no download URL")))
}

/// Where a download is written before it's checked: the full name plus ".part".
/// (Replacing the extension instead made "jvm.cfg" and "jvm.lib", or "java.exe" and "java.dll",
/// share one temporary file, so parallel downloads could write into each other's finished file.)
pub(crate) fn part_path(path: &Path) -> PathBuf {
    let mut name = path.as_os_str().to_owned();
    name.push(".part");
    PathBuf::from(name)
}

async fn fetch_to(client: &reqwest::Client, url: &str, d: &Download, bytes: &AtomicU64) -> Result<()> {
    let resp = client.get(url).send().await?.error_for_status()?;
    let tmp = part_path(&d.path);
    let mut file = tokio::fs::File::create(&tmp).await?;
    let mut body = resp.bytes_stream();
    while let Some(chunk) = body.next().await {
        let chunk = chunk?;
        bytes.fetch_add(chunk.len() as u64, Ordering::Relaxed);
        file.write_all(&chunk).await?;
    }
    file.flush().await?;
    drop(file);
    let ok = match &d.hash {
        Hash::Sha1(h) => sha1_file(&tmp)?.eq_ignore_ascii_case(h),
        Hash::Sha512(h) => sha512_file(&tmp)?.eq_ignore_ascii_case(h),
        Hash::None => true,
    };
    if !ok {
        let _ = tokio::fs::remove_file(&tmp).await;
        return Err(Error::HashMismatch { path: d.path.display().to_string() });
    }
    tokio::fs::rename(&tmp, &d.path).await?;
    Ok(())
}

/// Downloads everything that isn't already valid on disk, `concurrency` at a time.
pub async fn download_all(
    client: &reqwest::Client,
    items: Vec<Download>,
    concurrency: usize,
    label: &str,
    rep: &Reporter,
) -> Result<()> {
    let total = items.len() as u64;
    let done = Arc::new(AtomicU64::new(0));
    let bytes = Arc::new(AtomicU64::new(0));
    rep.report(label, 0, total);

    // Report progress and speed twice a second while downloading.
    let finished = Arc::new(std::sync::atomic::AtomicBool::new(false));
    let ticker = {
        let (done, bytes, finished, rep, label) = (done.clone(), bytes.clone(), finished.clone(), rep.clone(), label.to_string());
        tokio::spawn(async move {
            let mut last_bytes = 0u64;
            let mut last = std::time::Instant::now();
            let mut speed = 0f64;
            while !finished.load(Ordering::Relaxed) {
                tokio::time::sleep(std::time::Duration::from_millis(500)).await;
                let b = bytes.load(Ordering::Relaxed);
                let dt = last.elapsed().as_secs_f64().max(0.001);
                let now_speed = (b - last_bytes) as f64 / dt;
                speed = if speed == 0.0 { now_speed } else { speed * 0.6 + now_speed * 0.4 };
                last_bytes = b;
                last = std::time::Instant::now();
                if finished.load(Ordering::Relaxed) {
                    break;
                }
                if b > 0 {
                    rep.report_speed(&label, done.load(Ordering::Relaxed), total, speed as u64);
                } else {
                    rep.report(&label, done.load(Ordering::Relaxed), total); // only checking files
                }
            }
        })
    };

    let result = stream::iter(items.into_iter().map(|d| {
        let done = done.clone();
        let bytes = bytes.clone();
        let client = client.clone();
        async move {
            let d2 = d.clone();
            let valid = tokio::task::spawn_blocking(move || is_valid(&d2)).await.unwrap_or(false);
            if !valid {
                fetch_one(&client, &d, &bytes).await?;
            }
            done.fetch_add(1, Ordering::Relaxed);
            Ok::<(), Error>(())
        }
    }))
    .buffer_unordered(concurrency.max(1))
    .try_collect::<()>()
    .await;
    finished.store(true, Ordering::Relaxed);
    ticker.abort();
    if result.is_ok() {
        rep.report(label, total, total);
    }
    result
}

pub async fn get_json<T: serde::de::DeserializeOwned>(client: &reqwest::Client, url: &str) -> Result<T> {
    Ok(client.get(url).send().await?.error_for_status()?.json().await?)
}

/// Fetches JSON and keeps a copy in `cache`; falls back to the copy when offline.
pub async fn get_json_cached<T: serde::de::DeserializeOwned>(
    client: &reqwest::Client,
    url: &str,
    cache: &Path,
) -> Result<T> {
    match client.get(url).send().await.and_then(|r| r.error_for_status()) {
        Ok(r) => {
            let bytes = r.bytes().await?;
            if let Some(p) = cache.parent() {
                let _ = std::fs::create_dir_all(p);
            }
            let _ = std::fs::write(cache, &bytes);
            Ok(serde_json::from_slice(&bytes)?)
        }
        Err(e) => match std::fs::read(cache) {
            Ok(b) => Ok(serde_json::from_slice(&b)?),
            Err(_) => Err(e.into()),
        },
    }
}

#[cfg(test)]
mod part_tests {
    use super::part_path;
    use std::path::Path;

    #[test]
    fn temporary_names_never_collide() {
        assert_ne!(part_path(Path::new("lib/jvm.cfg")), part_path(Path::new("lib/jvm.lib")));
        assert_ne!(part_path(Path::new("bin/java.exe")), part_path(Path::new("bin/java.dll")));
        assert_eq!(part_path(Path::new("lib/jvm.cfg")), Path::new("lib/jvm.cfg.part"));
    }
}

