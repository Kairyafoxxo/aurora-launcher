//! Builds the `java ...` command line for a prepared version.

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::process::Stdio;

use crate::accounts::LaunchAuth;
use crate::install::Prepared;
use crate::paths::Paths;
use crate::rules::Features;
use crate::Result;

#[derive(Debug, Clone)]
pub struct LaunchOptions {
    pub java: PathBuf,
    pub min_memory_mb: u32,
    pub max_memory_mb: u32,
    pub extra_jvm_args: Vec<String>,
    pub extra_game_args: Vec<String>,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub fullscreen: bool,
    pub game_dir: PathBuf,
    pub auth: LaunchAuth,
}

/// Splits a user-typed argument string, keeping "quoted parts" together.
pub fn split_args(s: &str) -> Vec<String> {
    let mut out = vec![];
    let mut cur = String::new();
    let mut quote: Option<char> = None;
    let mut has = false;
    for c in s.chars() {
        match (quote, c) {
            (Some(q), c) if c == q => quote = None,
            (None, '"' | '\'') => {
                quote = Some(c);
                has = true;
            }
            (None, c) if c.is_whitespace() => {
                if has {
                    out.push(std::mem::take(&mut cur));
                    has = false;
                }
            }
            (_, c) => {
                cur.push(c);
                has = true;
            }
        }
    }
    if has {
        out.push(cur);
    }
    out
}

fn substitute(s: &str, vars: &HashMap<&str, String>) -> String {
    let mut out = String::with_capacity(s.len());
    let mut rest = s;
    while let Some(start) = rest.find("${") {
        out.push_str(&rest[..start]);
        let after = &rest[start + 2..];
        match after.find('}') {
            Some(end) => {
                let key = &after[..end];
                match vars.get(key) {
                    Some(v) => out.push_str(v),
                    None => out.push_str(&rest[start..start + 2 + end + 1]),
                }
                rest = &after[end + 1..];
            }
            None => {
                out.push_str(&rest[start..]);
                rest = "";
            }
        }
    }
    out.push_str(rest);
    out
}

pub fn classpath_separator() -> &'static str {
    if cfg!(windows) { ";" } else { ":" }
}

/// Returns (java executable, arguments).
pub fn build_args(paths: &Paths, p: &Prepared, o: &LaunchOptions) -> (PathBuf, Vec<String>) {
    let cp = p
        .classpath
        .iter()
        .map(|x| x.display().to_string())
        .collect::<Vec<_>>()
        .join(classpath_separator());
    let assets_root = paths.assets();
    let game_assets = p.legacy_assets_dir.clone().unwrap_or_else(|| assets_root.clone());

    let mut vars: HashMap<&str, String> = HashMap::new();
    vars.insert("auth_player_name", o.auth.username.clone());
    vars.insert("version_name", p.json.id.clone());
    vars.insert("game_directory", o.game_dir.display().to_string());
    vars.insert("assets_root", assets_root.display().to_string());
    vars.insert("game_assets", game_assets.display().to_string());
    vars.insert("assets_index_name", p.assets_index.clone());
    vars.insert("auth_uuid", o.auth.uuid.clone());
    vars.insert("auth_access_token", o.auth.access_token.clone());
    vars.insert("auth_session", format!("token:{}:{}", o.auth.access_token, o.auth.uuid));
    vars.insert("auth_xuid", o.auth.xuid.clone());
    vars.insert("clientid", String::new());
    vars.insert("user_type", o.auth.user_type.clone());
    vars.insert("user_properties", "{}".into());
    vars.insert("version_type", p.json.kind.clone().unwrap_or_else(|| "release".into()));
    vars.insert("natives_directory", p.natives_dir.display().to_string());
    vars.insert("launcher_name", crate::LAUNCHER_NAME.into());
    vars.insert("launcher_version", crate::LAUNCHER_VERSION.into());
    vars.insert("classpath", cp);
    vars.insert("classpath_separator", classpath_separator().into());
    vars.insert("library_directory", paths.libraries().display().to_string());
    vars.insert("resolution_width", o.width.unwrap_or(854).to_string());
    vars.insert("resolution_height", o.height.unwrap_or(480).to_string());

    let feats = Features { has_custom_resolution: o.width.is_some() && o.height.is_some(), is_demo_user: false };

    let mut args: Vec<String> = vec![format!("-Xms{}M", o.min_memory_mb.min(o.max_memory_mb)), format!("-Xmx{}M", o.max_memory_mb)];
    args.extend(o.extra_jvm_args.iter().cloned());
    if let Some((arg, path)) = &p.log_config {
        args.push(arg.replace("${path}", &path.display().to_string()));
    }

    let modern = p.json.arguments.as_ref().filter(|a| !a.jvm.is_empty() || !a.game.is_empty());
    let mut game: Vec<String> = vec![];
    match modern {
        Some(a) => {
            for x in &a.jvm {
                args.extend(x.resolve(&feats).iter().map(|s| substitute(s, &vars)));
            }
            args.push(p.json.main_class.clone().unwrap_or_default());
            for x in &a.game {
                game.extend(x.resolve(&feats).iter().map(|s| substitute(s, &vars)));
            }
            if p.json.minecraft_arguments.is_some() && a.game.is_empty() {
                game.extend(legacy_game(p, &vars));
            }
        }
        None => {
            if cfg!(target_os = "macos") {
                args.push("-XstartOnFirstThread".into());
            }
            args.push(format!("-Djava.library.path={}", p.natives_dir.display()));
            args.push("-cp".into());
            args.push(vars["classpath"].clone());
            args.push(p.json.main_class.clone().unwrap_or_default());
            game.extend(legacy_game(p, &vars));
            if let (Some(w), Some(h)) = (o.width, o.height) {
                game.extend(["--width".into(), w.to_string(), "--height".into(), h.to_string()]);
            }
        }
    }
    if o.fullscreen {
        game.push("--fullscreen".into());
    }
    game.extend(o.extra_game_args.iter().cloned());
    args.extend(game);
    (o.java.clone(), args)
}

fn legacy_game(p: &Prepared, vars: &HashMap<&str, String>) -> Vec<String> {
    p.json
        .minecraft_arguments
        .as_deref()
        .unwrap_or_default()
        .split_whitespace()
        .map(|s| substitute(s, vars))
        .collect()
}

/// Starts the game with stdout/stderr piped so the UI can show the log.
pub fn spawn(java: &Path, args: &[String], game_dir: &Path) -> Result<tokio::process::Child> {
    std::fs::create_dir_all(game_dir)?;
    let mut cmd = tokio::process::Command::new(java);
    cmd.args(args).current_dir(game_dir).stdin(Stdio::null()).stdout(Stdio::piped()).stderr(Stdio::piped());
    #[cfg(windows)]
    {
        cmd.creation_flags(0x08000000); // CREATE_NO_WINDOW
    }
    Ok(cmd.spawn()?)
}

/// Hides the access token in logs/args shown to the player.
pub fn redact(args: &[String], token: &str) -> Vec<String> {
    args.iter()
        .map(|a| if token.len() > 4 && a.contains(token) { a.replace(token, "<hidden>") } else { a.clone() })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::mojang::VersionJson;

    fn prepared(json: &str) -> Prepared {
        Prepared {
            json: serde_json::from_str::<VersionJson>(json).unwrap(),
            vanilla_id: "x".into(),
            client_jar: "/d/versions/x/x.jar".into(),
            classpath: vec!["/d/libraries/a.jar".into(), "/d/versions/x/x.jar".into()],
            natives_dir: "/d/natives/x".into(),
            assets_index: "17".into(),
            legacy_assets_dir: None,
            log_config: Some(("-Dlog4j.configurationFile=${path}".into(), "/d/assets/log_configs/c.xml".into())),
            java_component: "java-runtime-delta".into(),
            java_major: 21,
        }
    }

    fn opts() -> LaunchOptions {
        LaunchOptions {
            java: "/usr/bin/java".into(),
            min_memory_mb: 512,
            max_memory_mb: 4096,
            extra_jvm_args: split_args("-XX:+UseG1GC \"-Dfoo=a b\""),
            extra_game_args: vec![],
            width: Some(1280),
            height: Some(720),
            fullscreen: false,
            game_dir: "/d/instances/i/minecraft".into(),
            auth: LaunchAuth { username: "Steve".into(), uuid: "u".into(), access_token: "secrettoken".into(), user_type: "msa".into(), xuid: "0".into() },
        }
    }

    #[test]
    fn modern_args() {
        let p = prepared(r#"{"id":"1.21.1","mainClass":"net.minecraft.client.main.Main","type":"release",
          "arguments":{"jvm":["-Djava.library.path=${natives_directory}","-cp","${classpath}"],
          "game":["--username","${auth_player_name}","--accessToken","${auth_access_token}",
            {"rules":[{"action":"allow","features":{"has_custom_resolution":true}}],"value":["--width","${resolution_width}","--height","${resolution_height}"]},
            {"rules":[{"action":"allow","features":{"is_quick_play_singleplayer":true}}],"value":["--quickPlaySingleplayer","${quickPlaySingleplayer}"]}]}}"#);
        let (_, a) = build_args(&Paths::new("/d"), &p, &opts());
        assert_eq!(a[0], "-Xms512M");
        assert!(a.contains(&"-Dfoo=a b".to_string()));
        assert!(a.contains(&"-Dlog4j.configurationFile=/d/assets/log_configs/c.xml".to_string()));
        let cp_i = a.iter().position(|x| x == "-cp").unwrap();
        assert_eq!(a[cp_i + 1], format!("/d/libraries/a.jar{}/d/versions/x/x.jar", classpath_separator()));
        let main_i = a.iter().position(|x| x == "net.minecraft.client.main.Main").unwrap();
        assert_eq!(&a[main_i + 1..main_i + 3], ["--username", "Steve"]);
        assert!(a.contains(&"1280".to_string()));
        assert!(!a.iter().any(|x| x.contains("quickPlay")));
        let red = redact(&a, "secrettoken");
        assert!(!red.iter().any(|x| x.contains("secrettoken")));
    }

    #[test]
    fn legacy_args() {
        let p = prepared(r#"{"id":"1.8.9","mainClass":"net.minecraft.client.main.Main",
            "minecraftArguments":"--username ${auth_player_name} --session ${auth_session} --assetIndex ${assets_index_name}"}"#);
        let (_, a) = build_args(&Paths::new("/d"), &p, &opts());
        assert!(a.contains(&"-Djava.library.path=/d/natives/x".to_string()));
        assert!(a.contains(&"token:secrettoken:u".to_string()));
        assert!(a.ends_with(&["--width".into(), "1280".into(), "--height".into(), "720".into()]));
    }

    #[test]
    fn splitting() {
        assert_eq!(split_args("  -a  'b c' \"\" d"), vec!["-a", "b c", "", "d"]);
    }
}
