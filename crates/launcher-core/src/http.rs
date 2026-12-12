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

async fn fetch_one(client: &reqwest::Client, d: &Download) -> Result<()> {
    if let Some(parent) = d.path.parent() {
        tokio::fs::create_dir_all(parent).await?;
    }
    let mut last_err = None;
    for attempt in 0..3 {
        for url in &d.urls {
            match fetch_to(client, url, d).await {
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

async fn fetch_to(client: &reqwest::Client, url: &str, d: &Download) -> Result<()> {
    let resp = client.get(url).send().await?.error_for_status()?;
    let tmp = d.path.with_extension("part");
    let mut file = tokio::fs::File::create(&tmp).await?;
    let mut body = resp.bytes_stream();
    while let Some(chunk) = body.next().await {
        file.write_all(&chunk?).await?;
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
    rep.report(label, 0, total);
    stream::iter(items.into_iter().map(|d| {
        let done = done.clone();
        let client = client.clone();
        let rep = rep.clone();
        let label = label.to_string();
        async move {
            let d2 = d.clone();
            let valid = tokio::task::spawn_blocking(move || is_valid(&d2)).await.unwrap_or(false);
            if !valid {
                fetch_one(&client, &d).await?;
            }
            let n = done.fetch_add(1, Ordering::Relaxed) + 1;
            if n % 8 == 0 || n == total {
                rep.report(&label, n, total);
            }
            Ok::<(), Error>(())
        }
    }))
    .buffer_unordered(concurrency.max(1))
    .try_collect::<()>()
    .await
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
