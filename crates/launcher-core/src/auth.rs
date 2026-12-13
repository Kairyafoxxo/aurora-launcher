//! Microsoft → Xbox Live → XSTS → Minecraft sign-in, using the OAuth device-code flow
//! (the player types a short code at microsoft.com/link; no redirect server needed).

use serde::{Deserialize, Serialize};
use serde_json::json;

use crate::{Error, Result};

const MS_DEVICE: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode";
const MS_TOKEN: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token";
const SCOPE: &str = "XboxLive.signin offline_access";

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DeviceCode {
    pub user_code: String,
    pub device_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval: u64,
    #[serde(default)]
    pub message: String,
}

#[derive(Debug, Deserialize)]
struct MsToken {
    access_token: String,
    refresh_token: Option<String>,
}

#[derive(Debug, Deserialize)]
struct MsError {
    error: String,
    #[serde(default)]
    error_description: String,
}

/// Everything we keep after a successful sign-in.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MinecraftLogin {
    pub uuid: String,
    pub username: String,
    pub access_token: String,
    /// Unix seconds.
    pub expires_at: u64,
    pub ms_refresh_token: String,
    pub xuid: String,
    pub skin_url: Option<String>,
}

fn need_client_id(id: &str) -> Result<()> {
    if id.trim().is_empty() {
        return Err(Error::Auth(
            "No Azure client ID set. Add yours in Settings → Accounts (see README for how to get one).".into(),
        ));
    }
    Ok(())
}

pub async fn start_device_code(client: &reqwest::Client, client_id: &str) -> Result<DeviceCode> {
    need_client_id(client_id)?;
    let resp = client.post(MS_DEVICE).form(&[("client_id", client_id), ("scope", SCOPE)]).send().await?;
    if !resp.status().is_success() {
        let e: MsError = resp.json().await.unwrap_or(MsError { error: "unknown".into(), error_description: String::new() });
        return Err(Error::Auth(format!("Microsoft refused the request ({}). {}", e.error, first_line(&e.error_description))));
    }
    Ok(resp.json().await?)
}

fn first_line(s: &str) -> &str {
    s.lines().next().unwrap_or("")
}

/// Waits for the player to finish signing in, then completes the whole chain.
pub async fn poll_device_code(client: &reqwest::Client, client_id: &str, dc: &DeviceCode) -> Result<MinecraftLogin> {
    let mut interval = dc.interval.max(1);
    let deadline = std::time::Instant::now() + std::time::Duration::from_secs(dc.expires_in);
    loop {
        tokio::time::sleep(std::time::Duration::from_secs(interval)).await;
        if std::time::Instant::now() > deadline {
            return Err(Error::Auth("The sign-in code expired. Start again.".into()));
        }
        let resp = client
            .post(MS_TOKEN)
            .form(&[
                ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                ("client_id", client_id),
                ("device_code", dc.device_code.as_str()),
            ])
            .send()
            .await?;
        if resp.status().is_success() {
            let t: MsToken = resp.json().await?;
            let refresh = t.refresh_token.ok_or_else(|| Error::Auth("Microsoft returned no refresh token".into()))?;
            return minecraft_from_ms(client, &t.access_token, refresh).await;
        }
        let e: MsError = resp.json().await?;
        match e.error.as_str() {
            "authorization_pending" => {}
            "slow_down" => interval += 5,
            "authorization_declined" => return Err(Error::Auth("Sign-in was cancelled.".into())),
            "expired_token" => return Err(Error::Auth("The sign-in code expired. Start again.".into())),
            other => return Err(Error::Auth(format!("{other}: {}", first_line(&e.error_description)))),
        }
    }
}

/// Gets a fresh Minecraft token from a stored Microsoft refresh token.
pub async fn refresh(client: &reqwest::Client, client_id: &str, refresh_token: &str) -> Result<MinecraftLogin> {
    need_client_id(client_id)?;
    let resp = client
        .post(MS_TOKEN)
        .form(&[
            ("grant_type", "refresh_token"),
            ("client_id", client_id),
            ("refresh_token", refresh_token),
            ("scope", SCOPE),
        ])
        .send()
        .await?;
    if !resp.status().is_success() {
        return Err(Error::Auth("Your Microsoft session expired. Sign in again from Accounts.".into()));
    }
    let t: MsToken = resp.json().await?;
    let new_refresh = t.refresh_token.unwrap_or_else(|| refresh_token.to_string());
    minecraft_from_ms(client, &t.access_token, new_refresh).await
}

async fn minecraft_from_ms(client: &reqwest::Client, ms_token: &str, ms_refresh: String) -> Result<MinecraftLogin> {
    // Xbox Live
    let xbl: serde_json::Value = client
        .post("https://user.auth.xboxlive.com/user/authenticate")
        .json(&json!({
            "Properties": {"AuthMethod": "RPS", "SiteName": "user.auth.xboxlive.com", "RpsTicket": format!("d={ms_token}")},
            "RelyingParty": "http://auth.xboxlive.com",
            "TokenType": "JWT"
        }))
        .send()
        .await?
        .error_for_status()
        .map_err(|e| Error::Auth(format!("Xbox Live sign-in failed: {e}")))?
        .json()
        .await?;
    let xbl_token = xbl["Token"].as_str().ok_or_else(|| Error::Auth("Xbox Live returned no token".into()))?;

    // XSTS
    let resp = client
        .post("https://xsts.auth.xboxlive.com/xsts/authorize")
        .json(&json!({
            "Properties": {"SandboxId": "RETAIL", "UserTokens": [xbl_token]},
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT"
        }))
        .send()
        .await?;
    if resp.status().as_u16() == 401 {
        let v: serde_json::Value = resp.json().await.unwrap_or_default();
        let msg = match v["XErr"].as_u64() {
            Some(2148916233) => "This Microsoft account has no Xbox profile. Sign in at minecraft.net once to create one.",
            Some(2148916235) => "Xbox Live isn't available in your country.",
            Some(2148916236) | Some(2148916237) => "This account needs adult verification on xbox.com first.",
            Some(2148916238) => "This is a child account. An adult must add it to a Microsoft family first.",
            _ => "Xbox Live refused the sign-in.",
        };
        return Err(Error::Auth(msg.into()));
    }
    let xsts: serde_json::Value = resp.error_for_status()?.json().await?;
    let xsts_token = xsts["Token"].as_str().ok_or_else(|| Error::Auth("XSTS returned no token".into()))?;
    let uhs = xsts["DisplayClaims"]["xui"][0]["uhs"].as_str().unwrap_or_default();
    let xuid = xsts["DisplayClaims"]["xui"][0]["xid"].as_str().unwrap_or("0").to_string();

    // Minecraft
    let resp = client
        .post("https://api.minecraftservices.com/authentication/login_with_xbox")
        .json(&json!({ "identityToken": format!("XBL3.0 x={uhs};{xsts_token}") }))
        .send()
        .await?;
    if resp.status().as_u16() == 403 {
        return Err(Error::Auth(
            "Sign-in isn't available yet: Aurora is still waiting on Mojang to approve its Microsoft sign-in. Your account is fine; try again once it's approved.".into(),
        ));
    }
    let mc: serde_json::Value = resp.error_for_status()?.json().await?;
    let mc_token = mc["access_token"].as_str().ok_or_else(|| Error::Auth("Minecraft returned no token".into()))?.to_string();
    let expires_in = mc["expires_in"].as_u64().unwrap_or(86400);

    // Profile (404 = doesn't own the game)
    let resp = client
        .get("https://api.minecraftservices.com/minecraft/profile")
        .bearer_auth(&mc_token)
        .send()
        .await?;
    if resp.status().as_u16() == 404 {
        return Err(Error::Auth("This account doesn't own Minecraft: Java Edition.".into()));
    }
    let p: serde_json::Value = resp.error_for_status()?.json().await?;
    let skin_url = p["skins"]
        .as_array()
        .and_then(|s| s.iter().find(|x| x["state"] == "ACTIVE").or(s.first()))
        .and_then(|s| s["url"].as_str())
        .map(String::from);

    Ok(MinecraftLogin {
        uuid: p["id"].as_str().unwrap_or_default().to_string(),
        username: p["name"].as_str().unwrap_or_default().to_string(),
        access_token: mc_token,
        expires_at: crate::instances::now() + expires_in.saturating_sub(300),
        ms_refresh_token: ms_refresh,
        xuid,
        skin_url,
    })
}

/// Same UUID vanilla servers give offline players: v3 UUID of `OfflinePlayer:<name>`.
pub fn offline_uuid(name: &str) -> String {
    use md5::{Digest, Md5};
    let mut b: [u8; 16] = Md5::digest(format!("OfflinePlayer:{name}").as_bytes()).into();
    b[6] = (b[6] & 0x0f) | 0x30;
    b[8] = (b[8] & 0x3f) | 0x80;
    uuid::Uuid::from_bytes(b).simple().to_string()
}

pub fn valid_offline_name(name: &str) -> bool {
    (3..=16).contains(&name.len()) && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_')
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn offline_uuid_matches_vanilla() {
        // Known value for "Notch" in offline mode.
        assert_eq!(offline_uuid("Notch"), "b50ad385829d3141a2167e7d7539ba7f");
    }

    #[test]
    fn names() {
        assert!(valid_offline_name("Steve_01"));
        assert!(!valid_offline_name("ab"));
        assert!(!valid_offline_name("has space"));
    }
}
