//! Maven coordinates like `net.fabricmc:fabric-loader:0.16.9` → file paths.

/// Converts `group:artifact:version[:classifier][@ext]` to a repo-relative path.
pub fn coord_to_path(coord: &str) -> Option<String> {
    let (coord, ext) = match coord.split_once('@') {
        Some((c, e)) => (c, e),
        None => (coord, "jar"),
    };
    let parts: Vec<&str> = coord.split(':').collect();
    if parts.len() < 3 {
        return None;
    }
    let (group, artifact, version) = (parts[0], parts[1], parts[2]);
    let classifier = parts.get(3).map(|c| format!("-{c}")).unwrap_or_default();
    Some(format!(
        "{}/{artifact}/{version}/{artifact}-{version}{classifier}.{ext}",
        group.replace('.', "/")
    ))
}

/// `group:artifact` (plus classifier) — used to de-duplicate libraries across versions.
pub fn coord_key(coord: &str) -> String {
    let coord = coord.split('@').next().unwrap_or(coord);
    let parts: Vec<&str> = coord.split(':').collect();
    match parts.len() {
        0..=2 => coord.to_string(),
        3 => format!("{}:{}", parts[0], parts[1]),
        _ => format!("{}:{}:{}", parts[0], parts[1], parts[3]),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn paths() {
        assert_eq!(
            coord_to_path("net.fabricmc:fabric-loader:0.16.9").unwrap(),
            "net/fabricmc/fabric-loader/0.16.9/fabric-loader-0.16.9.jar"
        );
        assert_eq!(
            coord_to_path("org.lwjgl:lwjgl:3.3.3:natives-linux").unwrap(),
            "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3-natives-linux.jar"
        );
        assert_eq!(coord_to_path("a.b:c:1@zip").unwrap(), "a/b/c/1/c-1.zip");
        assert!(coord_to_path("bad").is_none());
    }

    #[test]
    fn keys() {
        assert_eq!(coord_key("org.ow2.asm:asm:9.6"), "org.ow2.asm:asm");
        assert_eq!(coord_key("org.lwjgl:lwjgl:3.3.3:natives-linux"), "org.lwjgl:lwjgl:natives-linux");
    }
}
