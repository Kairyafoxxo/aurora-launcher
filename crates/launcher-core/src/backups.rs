//! Backups of an instance's settings: mod configs, options and the server list.

use std::io::{Read, Write};
use std::path::{Path, PathBuf};

use serde::Serialize;

use crate::paths::{safe_join, Paths};
use crate::{instances, Error, Result};

/// What a backup holds, relative to the game folder.
const INCLUDE_FILES: &[&str] = &["options.txt", "optionsof.txt", "optionsshaders.txt", "servers.dat"];
const INCLUDE_DIRS: &[&str] = &["config"];
/// Automatic backups kept per instance (manual ones are never removed automatically).
const KEEP_AUTO: usize = 10;

#[derive(Debug, Clone, Serialize)]
pub struct Backup {
    pub file: String,
    pub created: u64,
    pub size: u64,
    pub automatic: bool,
}

fn dir(paths: &Paths, id: &str) -> PathBuf {
    paths.instance(id).join("backups")
}

pub fn list(paths: &Paths, id: &str) -> Result<Vec<Backup>> {
    let mut out = vec![];
    let Ok(rd) = std::fs::read_dir(dir(paths, id)) else { return Ok(out) };
    for e in rd.flatten() {
        let name = e.file_name().to_string_lossy().to_string();
        if !name.ends_with(".zip") {
            continue;
        }
        let meta = e.metadata()?;
        let created = meta
            .modified()
            .ok()
            .and_then(|t| t.duration_since(std::time::UNIX_EPOCH).ok())
            .map(|d| d.as_secs())
            .unwrap_or(0);
        out.push(Backup { automatic: name.starts_with("auto-"), file: name, created, size: meta.len() });
    }
    out.sort_by(|a, b| b.created.cmp(&a.created));
    Ok(out)
}

/// Zips the instance's settings. Returns the new backup.
pub fn create(paths: &Paths, id: &str, automatic: bool) -> Result<Backup> {
    let game = instances::game_dir(paths, id);
    let d = dir(paths, id);
    std::fs::create_dir_all(&d)?;
    let stamp = chrono_like_stamp();
    let name = format!("{}{stamp}.zip", if automatic { "auto-" } else { "backup-" });
    let path = d.join(&name);
    let tmp = d.join(format!("{name}.part"));
    {
        let f = std::fs::File::create(&tmp)?;
        let mut zip = zip::ZipWriter::new(f);
        let opts = zip::write::SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);
        for f in INCLUDE_FILES {
            let p = game.join(f);
            if p.is_file() {
                zip.start_file(*f, opts).map_err(zip_err)?;
                zip.write_all(&std::fs::read(&p)?)?;
            }
        }
        for dname in INCLUDE_DIRS {
            add_dir(&mut zip, &game, &game.join(dname), opts)?;
        }
        zip.finish().map_err(zip_err)?;
    }
    std::fs::rename(&tmp, &path)?;
    if automatic {
        prune(paths, id)?;
    }
    list(paths, id)?
        .into_iter()
        .find(|b| b.file == name)
        .ok_or_else(|| Error::other("The backup wasn't saved."))
}

fn add_dir(zip: &mut zip::ZipWriter<std::fs::File>, root: &Path, dir: &Path, opts: zip::write::SimpleFileOptions) -> Result<()> {
    let Ok(rd) = std::fs::read_dir(dir) else { return Ok(()) };
    for e in rd.flatten() {
        let p = e.path();
        let ft = e.file_type()?;
        if ft.is_symlink() {
            continue;
        }
        if ft.is_dir() {
            add_dir(zip, root, &p, opts)?;
        } else if ft.is_file() {
            let rel = p.strip_prefix(root).map_err(|_| Error::other("bad path"))?;
            let rel = rel.to_string_lossy().replace('\\', "/");
            zip.start_file(rel, opts).map_err(zip_err)?;
            zip.write_all(&std::fs::read(&p)?)?;
        }
    }
    Ok(())
}

/// Puts a backup's files back. Settings saved after the backup are replaced; mods aren't touched.
/// A backup of the current settings is made first, so a restore can be undone.
pub fn restore(paths: &Paths, id: &str, file: &str) -> Result<()> {
    let path = backup_path(paths, id, file)?;
    create(paths, id, true)?;
    let game = instances::game_dir(paths, id);
    let mut zip = zip::ZipArchive::new(std::fs::File::open(&path)?).map_err(zip_err)?;
    for i in 0..zip.len() {
        let mut entry = zip.by_index(i).map_err(zip_err)?;
        if entry.is_dir() {
            continue;
        }
        let name = entry.name().to_string();
        let top = name.split('/').next().unwrap_or("");
        if !INCLUDE_FILES.contains(&name.as_str()) && !INCLUDE_DIRS.contains(&top) {
            continue; // only ever write settings files
        }
        let dest = safe_join(&game, &name)?;
        if let Some(p) = dest.parent() {
            std::fs::create_dir_all(p)?;
        }
        let mut buf = vec![];
        entry.read_to_end(&mut buf)?;
        std::fs::write(dest, buf)?;
    }
    Ok(())
}

pub fn delete(paths: &Paths, id: &str, file: &str) -> Result<()> {
    std::fs::remove_file(backup_path(paths, id, file)?)?;
    Ok(())
}

/// Makes an automatic backup if the newest one is more than a day old.
pub fn auto_daily(paths: &Paths, id: &str) -> Result<Option<Backup>> {
    let newest_auto = list(paths, id)?.into_iter().find(|b| b.automatic).map(|b| b.created).unwrap_or(0);
    if instances::now().saturating_sub(newest_auto) < 24 * 3600 {
        return Ok(None);
    }
    let game = instances::game_dir(paths, id);
    if !game.join("options.txt").exists() && !game.join("config").exists() {
        return Ok(None); // never played: nothing to back up
    }
    create(paths, id, true).map(Some)
}

fn prune(paths: &Paths, id: &str) -> Result<()> {
    let autos: Vec<Backup> = list(paths, id)?.into_iter().filter(|b| b.automatic).collect();
    for b in autos.into_iter().skip(KEEP_AUTO) {
        let _ = std::fs::remove_file(dir(paths, id).join(&b.file));
    }
    Ok(())
}

fn backup_path(paths: &Paths, id: &str, file: &str) -> Result<PathBuf> {
    if file.contains('/') || file.contains('\\') || !file.ends_with(".zip") || file.starts_with('.') {
        return Err(Error::other("That isn't one of this instance's backups."));
    }
    let p = dir(paths, id).join(file);
    if !p.is_file() {
        return Err(Error::NotFound(format!("Backup {file} not found")));
    }
    Ok(p)
}

fn zip_err(e: zip::result::ZipError) -> Error {
    Error::other(format!("Backup file problem: {e}"))
}

/// A sortable, filename-safe UTC timestamp like 2026-12-12_19-04-05.
fn chrono_like_stamp() -> String {
    let secs = instances::now();
    let days = secs / 86_400;
    let (y, m, d) = civil_from_days(days as i64);
    let rem = secs % 86_400;
    format!("{y:04}-{m:02}-{d:02}_{:02}-{:02}-{:02}", rem / 3600, (rem / 60) % 60, rem % 60)
}

/// Days since 1970-01-01 to a calendar date (Howard Hinnant's algorithm).
fn civil_from_days(z: i64) -> (i64, u32, u32) {
    let z = z + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z.rem_euclid(146_097);
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = (doy - (153 * mp + 2) / 5 + 1) as u32;
    let m = if mp < 10 { mp + 3 } else { mp - 9 } as u32;
    (if m <= 2 { y + 1 } else { y }, m, d)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn dates() {
        assert_eq!(civil_from_days(0), (1970, 1, 1));
        assert_eq!(civil_from_days(20_434), (2025, 12, 12));
    }

    #[test]
    fn backup_and_restore() {
        let root = std::env::temp_dir().join(format!("aurora-bk-{}", std::process::id()));
        let paths = Paths::new(&root);
        paths.ensure().unwrap();
        let id = "testinst";
        let game = instances::game_dir(&paths, id);
        std::fs::create_dir_all(game.join("config/aurora-client")).unwrap();
        std::fs::write(game.join("options.txt"), "fov:70").unwrap();
        std::fs::write(game.join("config/aurora-client/settings.json"), "{\"a\":1}").unwrap();
        let b = create(&paths, id, false).unwrap();
        std::fs::write(game.join("options.txt"), "fov:110").unwrap();
        std::fs::write(game.join("config/aurora-client/settings.json"), "{\"a\":2}").unwrap();
        restore(&paths, id, &b.file).unwrap();
        assert_eq!(std::fs::read_to_string(game.join("options.txt")).unwrap(), "fov:70");
        assert_eq!(std::fs::read_to_string(game.join("config/aurora-client/settings.json")).unwrap(), "{\"a\":1}");
        // restoring made an automatic backup of the state before it
        assert!(list(&paths, id).unwrap().iter().any(|b| b.automatic));
        assert!(restore(&paths, id, "../../etc/passwd.zip").is_err());
        let _ = std::fs::remove_dir_all(root);
    }
}
