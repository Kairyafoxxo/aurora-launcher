//! Works out why the game closed with an error, in words a player can act on.

use std::path::{Path, PathBuf};
use std::time::SystemTime;

use serde::Serialize;

#[derive(Debug, Clone, Serialize)]
pub struct CrashReport {
    /// One line: what went wrong.
    pub title: String,
    /// What to do about it, most likely fix first.
    pub hints: Vec<String>,
    /// The most useful part of the crash report or log.
    pub excerpt: String,
    /// The crash report or JVM error file, if the game wrote one.
    pub file: Option<PathBuf>,
}

/// Looks at the crash report, JVM error file and log from a game that just closed.
/// Returns None for a normal exit.
pub fn analyze(game_dir: &Path, started: SystemTime, exit_code: Option<i32>, log: &[String]) -> Option<CrashReport> {
    let report = newest_since(&game_dir.join("crash-reports"), started, |n| n.starts_with("crash-") && n.ends_with(".txt"));
    let jvm = newest_since(game_dir, started, |n| n.starts_with("hs_err_pid") && n.ends_with(".log"));
    if exit_code == Some(0) && report.is_none() && jvm.is_none() {
        return None;
    }
    // Killed with Stop (or the OS) and nothing written: not a crash.
    if exit_code.is_none() && report.is_none() && jvm.is_none() {
        return None;
    }

    let report_text = report.as_ref().and_then(|p| std::fs::read_to_string(p).ok()).unwrap_or_default();
    let log_text = log.join("\n");
    let all = format!("{report_text}\n{log_text}");

    let mut title = String::from("Minecraft closed unexpectedly");
    let mut hints = vec![];

    if let Some(mods) = fabric_dependency_problems(&log_text) {
        title = "Some mods are missing what they need".into();
        hints.push("Fabric couldn't load your mods. Install or update the mods listed below, or turn off the ones that need them.".into());
        return Some(CrashReport { title, hints, excerpt: mods, file: report });
    }
    if all.contains("java.lang.OutOfMemoryError") {
        title = "Minecraft ran out of memory".into();
        hints.push("Give the instance more memory in its Settings tab (try 2 GB more), or remove some heavy mods.".into());
    }
    if all.contains("Could not reserve enough space for object heap") || all.contains("Invalid maximum heap size") {
        title = "Java couldn't get the memory you asked for".into();
        hints.push("Lower the maximum memory in the instance's Settings tab, to at most about half of your computer's RAM.".into());
    }
    if all.contains("UnsupportedClassVersionError") || all.contains("compiled by a more recent version of the Java Runtime") {
        title = "A mod needs a newer Java".into();
        hints.push("Clear the custom Java path in the instance's Settings so Aurora picks the right Java, or remove the mod made for a newer Minecraft.".into());
    }
    if all.contains("MixinApplyError") || all.contains("InvalidInjectionException") || all.contains("Mixin apply") {
        title = "Two mods conflict".into();
        if let Some(m) = mixin_culprit(&all) {
            hints.push(format!("The problem started in the mod \"{m}\". Update it, or turn it off and try again."));
        } else {
            hints.push("A mod couldn't change the game the way it expected. Update your mods, or turn off recently added ones.".into());
        }
    }
    if all.contains("GLFW error 65542") || all.contains("GLFW error 65543") || all.contains("does not appear to support OpenGL")
        || all.contains("Pixel format not accelerated")
    {
        title = "Your graphics driver couldn't start Minecraft".into();
        hints.push("Update your graphics driver from your GPU maker's website (NVIDIA, AMD or Intel).".into());
    }
    if jvm.is_some() && hints.is_empty() {
        title = "Java itself crashed".into();
        hints.push("This is usually a graphics driver or a shader mod. Update your graphics driver, or turn off shaders and Sodium/Iris and try again.".into());
    }
    if let Some(culprit) = suspected_mod(&report_text) {
        hints.push(format!("The crash report points at the mod \"{culprit}\"."));
    }
    if hints.is_empty() {
        hints.push("Check the excerpt below or the full crash report. If you added a mod recently, turn it off and try again.".into());
        hints.push("Repair the instance (Settings tab) if the game files might be damaged.".into());
    }

    let excerpt = if !report_text.is_empty() { report_excerpt(&report_text) } else { log_excerpt(log) };
    Some(CrashReport { title, hints, excerpt, file: report.or(jvm) })
}

fn newest_since(dir: &Path, since: SystemTime, matches: impl Fn(&str) -> bool) -> Option<PathBuf> {
    let mut best: Option<(SystemTime, PathBuf)> = None;
    for e in std::fs::read_dir(dir).ok()?.flatten() {
        let name = e.file_name().to_string_lossy().to_string();
        if !matches(&name) {
            continue;
        }
        let Ok(modified) = e.metadata().and_then(|m| m.modified()) else { continue };
        if modified >= since && best.as_ref().map_or(true, |(t, _)| modified > *t) {
            best = Some((modified, e.path()));
        }
    }
    best.map(|(_, p)| p)
}

/// Fabric's "Incompatible mods found!" block, cleaned up.
fn fabric_dependency_problems(log: &str) -> Option<String> {
    let start = log.find("Incompatible mods found!").or_else(|| log.find("Incompatible mod set!"))?;
    let lines: Vec<&str> = log[start..]
        .lines()
        .skip(1)
        .map(|l| l.trim())
        .filter(|l| l.starts_with("- ") || l.starts_with("Mod '") || l.contains("requires") || l.contains("is incompatible"))
        .take(12)
        .collect();
    if lines.is_empty() {
        return None;
    }
    Some(lines.join("\n"))
}

fn mixin_culprit(text: &str) -> Option<String> {
    for line in text.lines() {
        if let Some(i) = line.find("from mod ") {
            let rest = &line[i + 9..];
            let id: String = rest.chars().take_while(|c| c.is_alphanumeric() || *c == '_' || *c == '-').collect();
            if !id.is_empty() {
                return Some(id);
            }
        }
    }
    None
}

/// Fabric adds "Suspected Mods: Name (id)" to crash reports.
fn suspected_mod(report: &str) -> Option<String> {
    let i = report.find("Suspected Mod")?;
    let line = report[i..].lines().next()?;
    let v = line.split_once(':')?.1.trim();
    if v.is_empty() || v.eq_ignore_ascii_case("none") {
        // Values can be on the following lines, indented.
        let next = report[i..].lines().nth(1)?.trim();
        return (!next.is_empty() && !next.starts_with("Stacktrace")).then(|| next.to_string());
    }
    Some(v.to_string())
}

fn report_excerpt(report: &str) -> String {
    let mut out = vec![];
    let mut lines = report.lines().peekable();
    while let Some(l) = lines.next() {
        if l.starts_with("Description:") {
            out.push(l.to_string());
            out.push(String::new());
            // The exception and the top of its stack trace.
            for l in lines.by_ref().skip_while(|l| l.trim().is_empty()).take(14) {
                out.push(l.to_string());
            }
            break;
        }
    }
    if out.is_empty() {
        out = report.lines().take(20).map(String::from).collect();
    }
    out.join("\n")
}

fn log_excerpt(log: &[String]) -> String {
    // The first error and what follows it, else the last lines.
    if let Some(i) = log.iter().position(|l| l.contains("Exception") || l.contains("/ERROR]") || l.contains("Error:")) {
        return log[i..log.len().min(i + 16)].join("\n");
    }
    log[log.len().saturating_sub(16)..].join("\n")
}

#[cfg(test)]
mod tests {
    use super::*;

    fn dir() -> PathBuf {
        let d = std::env::temp_dir().join(format!("aurora-crash-{}-{}", std::process::id(), rand_suffix()));
        std::fs::create_dir_all(d.join("crash-reports")).unwrap();
        d
    }

    fn rand_suffix() -> u128 {
        std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_nanos()
    }

    #[test]
    fn normal_exit_is_not_a_crash() {
        let d = dir();
        assert!(analyze(&d, SystemTime::now(), Some(0), &[]).is_none());
        assert!(analyze(&d, SystemTime::now(), None, &[]).is_none());
    }

    #[test]
    fn missing_dependency() {
        let d = dir();
        let log: Vec<String> = [
            "[main/ERROR]: Incompatible mods found!",
            "net.fabricmc.loader.impl.FormattedException: Some of your mods are incompatible with the game or each other!",
            "A potential solution has been determined, this may resolve your problem:",
            "\t - Install fabric-api, any version.",
            "More details:",
            "\t - Mod 'Sodium' (sodium) 0.6.0 requires any version of fabric-api, which is missing!",
        ]
        .iter()
        .map(|s| s.to_string())
        .collect();
        let r = analyze(&d, SystemTime::now(), Some(1), &log).unwrap();
        assert!(r.title.contains("missing"), "{}", r.title);
        assert!(r.excerpt.contains("fabric-api"), "{}", r.excerpt);
    }

    #[test]
    fn crash_report_with_suspect() {
        let d = dir();
        let started = SystemTime::now() - std::time::Duration::from_secs(5);
        std::fs::write(
            d.join("crash-reports").join("crash-2026-12-12_19.00.00-client.txt"),
            "---- Minecraft Crash Report ----\nTime: now\nDescription: Rendering overlay\n\njava.lang.NullPointerException: oops\n\tat a.b(c.java:1)\n\nA detailed walkthrough\n-- Head --\nSuspected Mods: Cool Mod (coolmod)\n",
        )
        .unwrap();
        let r = analyze(&d, started, Some(-1), &[]).unwrap();
        assert!(r.excerpt.contains("NullPointerException"));
        assert!(r.hints.iter().any(|h| h.contains("coolmod")), "{:?}", r.hints);
        assert!(r.file.is_some());
    }

    #[test]
    fn out_of_memory() {
        let d = dir();
        let log = vec!["Exception in thread \"Render thread\" java.lang.OutOfMemoryError: Java heap space".to_string()];
        let r = analyze(&d, SystemTime::now(), Some(1), &log).unwrap();
        assert!(r.title.contains("memory"));
    }
}
