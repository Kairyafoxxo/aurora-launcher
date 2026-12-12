//! Mojang's `rules` blocks, which switch libraries and arguments on or off per OS/feature.

use std::collections::HashMap;

use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Rule {
    pub action: String,
    #[serde(default)]
    pub os: Option<OsRule>,
    #[serde(default)]
    pub features: Option<HashMap<String, bool>>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct OsRule {
    pub name: Option<String>,
    pub arch: Option<String>,
    pub version: Option<String>,
}

/// Mojang's name for the current OS.
pub fn os_name() -> &'static str {
    if cfg!(target_os = "windows") {
        "windows"
    } else if cfg!(target_os = "macos") {
        "osx"
    } else {
        "linux"
    }
}

pub fn is_arm64() -> bool {
    cfg!(target_arch = "aarch64")
}

#[derive(Debug, Clone, Default)]
pub struct Features {
    pub has_custom_resolution: bool,
    pub is_demo_user: bool,
}

impl Features {
    fn get(&self, k: &str) -> bool {
        match k {
            "has_custom_resolution" => self.has_custom_resolution,
            "is_demo_user" => self.is_demo_user,
            _ => false, // quick play etc. stay off
        }
    }
}

fn os_matches(os: &OsRule) -> bool {
    if let Some(n) = &os.name {
        if n != os_name() {
            return false;
        }
    }
    if let Some(a) = &os.arch {
        let ok = match a.as_str() {
            "x86" => cfg!(target_arch = "x86"),
            "x86_64" | "amd64" => cfg!(target_arch = "x86_64"),
            "arm64" | "aarch64" => is_arm64(),
            _ => false,
        };
        if !ok {
            return false;
        }
    }
    // os.version is a regex against the OS version (only used for very old macOS); ignore.
    true
}

/// Applies rules in order; the last matching rule wins. No rules means allowed.
pub fn allowed(rules: &[Rule], feats: &Features) -> bool {
    if rules.is_empty() {
        return true;
    }
    let mut result = false;
    for r in rules {
        let mut matches = true;
        if let Some(os) = &r.os {
            matches &= os_matches(os);
        }
        if let Some(f) = &r.features {
            matches &= f.iter().all(|(k, v)| feats.get(k) == *v);
        }
        if matches {
            result = r.action == "allow";
        }
    }
    result
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rule(action: &str, os: Option<&str>) -> Rule {
        Rule { action: action.into(), os: os.map(|n| OsRule { name: Some(n.into()), arch: None, version: None }), features: None }
    }

    #[test]
    fn last_match_wins() {
        let f = Features::default();
        assert!(allowed(&[], &f));
        assert!(allowed(&[rule("allow", None)], &f));
        // classic "everything except osx"
        let r = vec![rule("allow", None), rule("disallow", Some("osx"))];
        assert_eq!(allowed(&r, &f), os_name() != "osx");
        // only this OS
        assert!(allowed(&[rule("allow", Some(os_name()))], &f));
        assert!(!allowed(&[rule("allow", Some("nope"))], &f));
    }

    #[test]
    fn features() {
        let mut fm = HashMap::new();
        fm.insert("has_custom_resolution".to_string(), true);
        let r = vec![Rule { action: "allow".into(), os: None, features: Some(fm) }];
        assert!(!allowed(&r, &Features::default()));
        assert!(allowed(&r, &Features { has_custom_resolution: true, ..Default::default() }));
    }
}
