//! Server browser: the server lists saved in each instance, favorites, and live status
//! through Minecraft's Server List Ping.

use std::path::Path;
use std::time::{Duration, Instant};

use serde::{Deserialize, Serialize};
use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;

use crate::paths::Paths;
use crate::{Error, Result};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct SavedServer {
    pub name: String,
    pub address: String,
    /// Server icon as a data: URL, when the list has one.
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub icon: Option<String>,
}

#[derive(Debug, Clone, Serialize)]
pub struct ServerStatus {
    /// The server's message of the day, without color codes.
    pub motd: String,
    pub online: u32,
    pub max: u32,
    pub version: String,
    pub protocol: i32,
    pub ping_ms: u64,
    pub icon: Option<String>,
}

// ---------- favorites ----------

fn favorites_file(paths: &Paths) -> std::path::PathBuf {
    paths.root.join("servers.json")
}

pub fn favorites(paths: &Paths) -> Vec<SavedServer> {
    std::fs::read(favorites_file(paths)).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default()
}

pub fn save_favorites(paths: &Paths, list: &[SavedServer]) -> Result<()> {
    std::fs::write(favorites_file(paths), serde_json::to_vec_pretty(list)?)?;
    Ok(())
}

pub fn add_favorite(paths: &Paths, name: &str, address: &str) -> Result<Vec<SavedServer>> {
    let address = address.trim();
    parse_address(address)?;
    let mut list = favorites(paths);
    if !list.iter().any(|s| s.address.eq_ignore_ascii_case(address)) {
        let name = if name.trim().is_empty() { address.to_string() } else { name.trim().to_string() };
        list.push(SavedServer { name, address: address.to_string(), icon: None });
        save_favorites(paths, &list)?;
    }
    Ok(list)
}

pub fn remove_favorite(paths: &Paths, address: &str) -> Result<Vec<SavedServer>> {
    let mut list = favorites(paths);
    list.retain(|s| !s.address.eq_ignore_ascii_case(address));
    save_favorites(paths, &list)?;
    Ok(list)
}

// ---------- servers.dat (NBT) ----------

/// Reads the multiplayer server list a game folder keeps in servers.dat.
pub fn read_servers_dat(game_dir: &Path) -> Vec<SavedServer> {
    let Ok(bytes) = std::fs::read(game_dir.join("servers.dat")) else { return vec![] };
    parse_servers_dat(&bytes).unwrap_or_default()
}

fn parse_servers_dat(bytes: &[u8]) -> Option<Vec<SavedServer>> {
    let mut r = Nbt { b: bytes, i: 0 };
    if r.u8()? != 10 {
        return None; // root must be a compound
    }
    r.string()?; // root name
    let mut out = vec![];
    // Walk the root compound looking for the "servers" list of compounds.
    loop {
        let tag = r.u8()?;
        if tag == 0 {
            break;
        }
        let name = r.string()?;
        if tag == 9 && name == "servers" {
            let elem = r.u8()?;
            let len = r.i32()?;
            if elem != 10 {
                for _ in 0..len {
                    r.skip(elem)?;
                }
                continue;
            }
            for _ in 0..len.max(0) {
                let mut s = SavedServer { name: String::new(), address: String::new(), icon: None };
                loop {
                    let t = r.u8()?;
                    if t == 0 {
                        break;
                    }
                    let key = r.string()?;
                    if t == 8 {
                        let v = r.string()?;
                        match key.as_str() {
                            "name" => s.name = v,
                            "ip" => s.address = v,
                            "icon" if !v.is_empty() => s.icon = Some(format!("data:image/png;base64,{v}")),
                            _ => {}
                        }
                    } else {
                        r.skip(t)?;
                    }
                }
                if !s.address.is_empty() {
                    if s.name.is_empty() {
                        s.name = s.address.clone();
                    }
                    out.push(s);
                }
            }
        } else {
            r.skip(tag)?;
        }
    }
    Some(out)
}

/// A tiny reader for uncompressed, big-endian NBT.
struct Nbt<'a> {
    b: &'a [u8],
    i: usize,
}

impl Nbt<'_> {
    fn take(&mut self, n: usize) -> Option<&[u8]> {
        let s = self.b.get(self.i..self.i.checked_add(n)?)?;
        self.i += n;
        Some(s)
    }
    fn u8(&mut self) -> Option<u8> {
        self.take(1).map(|s| s[0])
    }
    fn u16(&mut self) -> Option<u16> {
        self.take(2).map(|s| u16::from_be_bytes([s[0], s[1]]))
    }
    fn i32(&mut self) -> Option<i32> {
        self.take(4).map(|s| i32::from_be_bytes([s[0], s[1], s[2], s[3]]))
    }
    fn string(&mut self) -> Option<String> {
        let n = self.u16()? as usize;
        Some(String::from_utf8_lossy(self.take(n)?).into_owned())
    }
    fn skip(&mut self, tag: u8) -> Option<()> {
        match tag {
            1 => drop(self.take(1)?),
            2 => drop(self.take(2)?),
            3 | 5 => drop(self.take(4)?),
            4 | 6 => drop(self.take(8)?),
            7 => {
                let n = self.i32()?.max(0) as usize;
                self.take(n)?;
            }
            8 => drop(self.string()?),
            9 => {
                let t = self.u8()?;
                let n = self.i32()?.max(0);
                for _ in 0..n {
                    self.skip(t)?;
                }
            }
            10 => loop {
                let t = self.u8()?;
                if t == 0 {
                    break;
                }
                self.string()?;
                self.skip(t)?;
            },
            11 => {
                let n = self.i32()?.max(0) as usize;
                self.take(n.checked_mul(4)?)?;
            }
            12 => {
                let n = self.i32()?.max(0) as usize;
                self.take(n.checked_mul(8)?)?;
            }
            _ => return None,
        }
        Some(())
    }
}

// ---------- Server List Ping ----------

/// Splits "host", "host:port" or "[v6]:port". Port defaults to 25565.
pub fn parse_address(address: &str) -> Result<(String, Option<u16>)> {
    let a = address.trim();
    if a.is_empty() || a.contains(char::is_whitespace) || a.contains('/') {
        return Err(Error::other("That doesn't look like a server address."));
    }
    if let Some(rest) = a.strip_prefix('[') {
        let (host, port) = rest.split_once(']').ok_or_else(|| Error::other("That doesn't look like a server address."))?;
        let port = port.strip_prefix(':').map(|p| p.parse::<u16>()).transpose().map_err(|_| Error::other("The port must be a number."))?;
        return Ok((host.to_string(), port));
    }
    match a.rsplit_once(':') {
        Some((host, port)) if !host.contains(':') => {
            let port = port.parse::<u16>().map_err(|_| Error::other("The port must be a number."))?;
            Ok((host.to_string(), Some(port)))
        }
        _ => Ok((a.to_string(), None)),
    }
}

/// Where to connect: SRV records (_minecraft._tcp) are used when no port is given.
async fn resolve(host: &str, port: Option<u16>) -> (String, u16) {
    if let Some(p) = port {
        return (host.to_string(), p);
    }
    if host.parse::<std::net::IpAddr>().is_err() {
        if let Ok(builder) = hickory_resolver::TokioResolver::builder_tokio() {
            if let Ok(resolver) = builder.build() {
                if let Ok(Ok(lookup)) =
                    tokio::time::timeout(Duration::from_secs(3), resolver.srv_lookup(format!("_minecraft._tcp.{host}."))).await
                {
                    for rec in lookup.answers() {
                        if let hickory_resolver::proto::rr::RData::SRV(srv) = &rec.data {
                            let target = srv.target.to_utf8();
                            return (target.trim_end_matches('.').to_string(), srv.port);
                        }
                    }
                }
            }
        }
    }
    (host.to_string(), 25565)
}

fn put_varint(buf: &mut Vec<u8>, mut v: i32) {
    loop {
        let mut b = (v & 0x7f) as u8;
        v = ((v as u32) >> 7) as i32;
        if v != 0 {
            b |= 0x80;
        }
        buf.push(b);
        if v == 0 {
            break;
        }
    }
}

async fn read_varint(s: &mut TcpStream) -> Result<i32> {
    let mut out = 0i32;
    for i in 0..5 {
        let b = s.read_u8().await?;
        out |= ((b & 0x7f) as i32) << (7 * i);
        if b & 0x80 == 0 {
            return Ok(out);
        }
    }
    Err(Error::other("The server sent a bad response."))
}

fn packet(id: i32, body: &[u8]) -> Vec<u8> {
    let mut inner = vec![];
    put_varint(&mut inner, id);
    inner.extend_from_slice(body);
    let mut out = vec![];
    put_varint(&mut out, inner.len() as i32);
    out.extend(inner);
    out
}

/// Asks a server for its MOTD, player count, version and icon.
pub async fn ping(address: &str) -> Result<ServerStatus> {
    let (host, port) = parse_address(address)?;
    let (conn_host, conn_port) = resolve(&host, port).await;
    tokio::time::timeout(Duration::from_secs(6), ping_inner(&host, &conn_host, conn_port))
        .await
        .map_err(|_| Error::other("The server didn't answer in time."))?
}

async fn ping_inner(host: &str, conn_host: &str, port: u16) -> Result<ServerStatus> {
    let mut s = TcpStream::connect((conn_host, port))
        .await
        .map_err(|e| Error::other(format!("Couldn't reach the server ({e}).")))?;
    s.set_nodelay(true).ok();

    // Handshake (next state 1 = status), then the status request.
    let mut hs = vec![];
    put_varint(&mut hs, -1); // protocol version: "any"
    put_varint(&mut hs, host.len() as i32);
    hs.extend_from_slice(host.as_bytes());
    hs.extend_from_slice(&port.to_be_bytes());
    put_varint(&mut hs, 1);
    let mut out = packet(0, &hs);
    out.extend(packet(0, &[]));
    let sent = Instant::now();
    s.write_all(&out).await?;

    let len = read_varint(&mut s).await?;
    if !(1..=4 * 1024 * 1024).contains(&len) {
        return Err(Error::other("The server sent a bad response."));
    }
    let ping_ms = sent.elapsed().as_millis() as u64;
    let id = read_varint(&mut s).await?;
    if id != 0 {
        return Err(Error::other("The server sent a bad response."));
    }
    let json_len = read_varint(&mut s).await?;
    if !(0..=len).contains(&json_len) {
        return Err(Error::other("The server sent a bad response."));
    }
    let mut json = vec![0u8; json_len as usize];
    s.read_exact(&mut json).await?;
    let v: serde_json::Value = serde_json::from_slice(&json)?;

    // A ping packet gives a better latency figure than the status reply (which can be slow to build).
    let mut ping_ms = ping_ms;
    let start = Instant::now();
    if s.write_all(&packet(1, &0i64.to_be_bytes())).await.is_ok() {
        if let Ok(Ok(_)) = tokio::time::timeout(Duration::from_secs(2), read_varint(&mut s)).await {
            ping_ms = start.elapsed().as_millis() as u64;
        }
    }

    Ok(ServerStatus {
        motd: strip_codes(&chat_text(&v["description"])),
        online: v["players"]["online"].as_u64().unwrap_or(0) as u32,
        max: v["players"]["max"].as_u64().unwrap_or(0) as u32,
        version: strip_codes(v["version"]["name"].as_str().unwrap_or("")),
        protocol: v["version"]["protocol"].as_i64().unwrap_or(-1) as i32,
        ping_ms,
        icon: v["favicon"].as_str().filter(|f| f.starts_with("data:image/")).map(String::from),
    })
}

/// Flattens a chat component (string, object or array) into plain text.
fn chat_text(v: &serde_json::Value) -> String {
    match v {
        serde_json::Value::String(s) => s.clone(),
        serde_json::Value::Array(a) => a.iter().map(chat_text).collect(),
        serde_json::Value::Object(o) => {
            let mut s = o.get("text").and_then(|t| t.as_str()).unwrap_or("").to_string();
            if let Some(extra) = o.get("extra") {
                s.push_str(&chat_text(extra));
            }
            s
        }
        _ => String::new(),
    }
}

fn strip_codes(s: &str) -> String {
    let mut out = String::new();
    let mut chars = s.chars();
    while let Some(c) = chars.next() {
        if c == '\u{a7}' {
            chars.next();
        } else {
            out.push(c);
        }
    }
    out.trim().to_string()
}

/// Launch arguments that join a server straight away.
pub fn join_args(mc_version: &str, address: &str) -> Vec<String> {
    let legacy = mc_version
        .strip_prefix("1.")
        .and_then(|r| r.split('.').next())
        .and_then(|m| m.parse::<u32>().ok())
        .map_or(false, |minor| minor < 20);
    if legacy {
        let (host, port) = parse_address(address).unwrap_or((address.to_string(), None));
        vec!["--server".into(), host, "--port".into(), port.unwrap_or(25565).to_string()]
    } else {
        vec!["--quickPlayMultiplayer".into(), address.to_string()]
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn nbt_string(out: &mut Vec<u8>, s: &str) {
        out.extend_from_slice(&(s.len() as u16).to_be_bytes());
        out.extend_from_slice(s.as_bytes());
    }

    #[test]
    fn reads_servers_dat() {
        let mut b = vec![10];
        nbt_string(&mut b, "");
        b.push(9);
        nbt_string(&mut b, "servers");
        b.push(10);
        b.extend_from_slice(&2i32.to_be_bytes());
        for (name, ip) in [("Hypixel", "mc.hypixel.net"), ("Local", "localhost:25566")] {
            b.push(8);
            nbt_string(&mut b, "name");
            nbt_string(&mut b, name);
            b.push(8);
            nbt_string(&mut b, "ip");
            nbt_string(&mut b, ip);
            b.push(1);
            nbt_string(&mut b, "acceptTextures");
            b.push(1);
            b.push(0);
        }
        b.push(0);
        let list = parse_servers_dat(&b).unwrap();
        assert_eq!(list.len(), 2);
        assert_eq!(list[0].name, "Hypixel");
        assert_eq!(list[1].address, "localhost:25566");
        assert!(parse_servers_dat(&b[..10]).is_none());
    }

    #[test]
    fn addresses() {
        assert_eq!(parse_address("mc.hypixel.net").unwrap(), ("mc.hypixel.net".into(), None));
        assert_eq!(parse_address("play.x.net:25570").unwrap(), ("play.x.net".into(), Some(25570)));
        assert_eq!(parse_address("[::1]:25565").unwrap(), ("::1".into(), Some(25565)));
        assert!(parse_address("bad host").is_err());
        assert_eq!(join_args("1.8.9", "a.net:1234"), ["--server", "a.net", "--port", "1234"]);
        assert_eq!(join_args("26.4", "a.net"), ["--quickPlayMultiplayer", "a.net"]);
    }

    #[test]
    fn motd_text() {
        let v: serde_json::Value = serde_json::from_str(r#"{"text":"§aHello ","extra":[{"text":"world"}]}"#).unwrap();
        assert_eq!(strip_codes(&chat_text(&v)), "Hello world");
    }

    #[tokio::test]
    async fn pings_a_fake_server() {
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let port = listener.local_addr().unwrap().port();
        tokio::spawn(async move {
            let (mut s, _) = listener.accept().await.unwrap();
            // read handshake + status request
            let _ = read_varint(&mut s).await.map(|n| n as usize);
            let mut buf = [0u8; 256];
            let _ = s.read(&mut buf).await;
            let json = r#"{"version":{"name":"Paper 26.4","protocol":800},"players":{"max":100,"online":7},"description":{"text":"Hi"}}"#;
            let mut body = vec![];
            put_varint(&mut body, json.len() as i32);
            body.extend_from_slice(json.as_bytes());
            s.write_all(&packet(0, &body)).await.unwrap();
            let _ = s.read(&mut buf).await;
            s.write_all(&packet(1, &0i64.to_be_bytes())).await.unwrap();
        });
        let st = ping(&format!("127.0.0.1:{port}")).await.unwrap();
        assert_eq!(st.online, 7);
        assert_eq!(st.max, 100);
        assert_eq!(st.motd, "Hi");
        assert_eq!(st.version, "Paper 26.4");
    }
}
