//! Stored accounts. Offline profiles unlock only after a Microsoft account
//! (one that owns the game) has been added, like Prism Launcher.

use serde::{Deserialize, Serialize};

use crate::auth::{self, MinecraftLogin};
use crate::paths::Paths;
use crate::{Error, Result};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum AccountKind {
    Microsoft { login: MinecraftLogin },
    Offline,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Account {
    pub uuid: String,
    pub username: String,
    pub kind: AccountKind,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct AccountStore {
    pub accounts: Vec<Account>,
    pub active: Option<String>,
}

/// What the UI sees: never includes tokens.
#[derive(Debug, Clone, Serialize)]
pub struct AccountView {
    pub uuid: String,
    pub username: String,
    pub kind: &'static str,
    pub active: bool,
    pub skin_url: Option<String>,
}

/// Values substituted into the game's arguments.
#[derive(Debug, Clone)]
pub struct LaunchAuth {
    pub username: String,
    pub uuid: String,
    pub access_token: String,
    pub user_type: String,
    pub xuid: String,
}

impl AccountStore {
    pub fn load(paths: &Paths) -> Self {
        std::fs::read(paths.accounts_file())
            .ok()
            .and_then(|b| serde_json::from_slice(&b).ok())
            .unwrap_or_default()
    }

    pub fn save(&self, paths: &Paths) -> Result<()> {
        std::fs::create_dir_all(&paths.root)?;
        let file = paths.accounts_file();
        let tmp = file.with_extension("tmp");
        std::fs::write(&tmp, serde_json::to_vec_pretty(self)?)?;
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            std::fs::set_permissions(&tmp, std::fs::Permissions::from_mode(0o600))?;
        }
        std::fs::rename(tmp, file)?;
        Ok(())
    }

    pub fn views(&self) -> Vec<AccountView> {
        self.accounts
            .iter()
            .map(|a| AccountView {
                uuid: a.uuid.clone(),
                username: a.username.clone(),
                kind: match a.kind {
                    AccountKind::Microsoft { .. } => "microsoft",
                    AccountKind::Offline => "offline",
                },
                active: self.active.as_deref() == Some(&a.uuid),
                skin_url: match &a.kind {
                    AccountKind::Microsoft { login } => login.skin_url.clone(),
                    AccountKind::Offline => None,
                },
            })
            .collect()
    }

    pub fn has_microsoft(&self) -> bool {
        self.accounts.iter().any(|a| matches!(a.kind, AccountKind::Microsoft { .. }))
    }

    pub fn upsert_microsoft(&mut self, login: MinecraftLogin) {
        let uuid = login.uuid.clone();
        let acc = Account { uuid: uuid.clone(), username: login.username.clone(), kind: AccountKind::Microsoft { login } };
        match self.accounts.iter_mut().find(|a| a.uuid == uuid) {
            Some(a) => *a = acc,
            None => self.accounts.push(acc),
        }
        self.active = Some(uuid);
    }

    pub fn add_offline(&mut self, name: &str) -> Result<()> {
        // Dev builds skip this so instances, mods and the client can be tested without signing in.
        if !crate::DEV_BUILD && !self.has_microsoft() {
            return Err(Error::Auth("Add a Microsoft account that owns Minecraft before creating offline profiles.".into()));
        }
        if !auth::valid_offline_name(name) {
            return Err(Error::other("Names must be 3–16 characters: letters, numbers and underscores."));
        }
        let uuid = auth::offline_uuid(name);
        if self.accounts.iter().any(|a| a.uuid == uuid) {
            return Err(Error::other(format!("{name} is already added.")));
        }
        self.accounts.push(Account { uuid: uuid.clone(), username: name.to_string(), kind: AccountKind::Offline });
        self.active = Some(uuid);
        Ok(())
    }

    pub fn remove(&mut self, uuid: &str) {
        self.accounts.retain(|a| a.uuid != uuid);
        // Removing the last Microsoft account locks offline profiles again.
        if !crate::DEV_BUILD && !self.has_microsoft() {
            self.accounts.retain(|a| !matches!(a.kind, AccountKind::Offline));
        }
        if self.active.as_deref() == Some(uuid) || !self.accounts.iter().any(|a| Some(&a.uuid) == self.active.as_ref()) {
            self.active = self.accounts.first().map(|a| a.uuid.clone());
        }
    }

    pub fn set_active(&mut self, uuid: &str) -> Result<()> {
        if !self.accounts.iter().any(|a| a.uuid == uuid) {
            return Err(Error::NotFound("Account not found".into()));
        }
        self.active = Some(uuid.to_string());
        Ok(())
    }

    /// Returns credentials for the active account, refreshing the Microsoft token if needed.
    /// Saves the store when a refresh happened.
    pub async fn launch_auth(&mut self, paths: &Paths, client: &reqwest::Client, client_id: &str) -> Result<LaunchAuth> {
        // Dev builds can play offline profiles without a Microsoft account (release builds can't).
        if !crate::DEV_BUILD && !self.has_microsoft() {
            return Err(Error::Auth("Sign in with a Microsoft account to play.".into()));
        }
        let uuid = self.active.clone().ok_or_else(|| Error::Auth("Pick an account first.".into()))?;
        let idx = self.accounts.iter().position(|a| a.uuid == uuid).ok_or_else(|| Error::Auth("Pick an account first.".into()))?;
        let acc = self.accounts[idx].clone();
        match acc.kind {
            AccountKind::Offline => Ok(LaunchAuth {
                username: acc.username,
                uuid: acc.uuid,
                access_token: "0".into(),
                user_type: "legacy".into(),
                xuid: "0".into(),
            }),
            AccountKind::Microsoft { login } => {
                let login = if login.expires_at <= crate::instances::now() {
                    let fresh = auth::refresh(client, client_id, &login.ms_refresh_token).await?;
                    self.upsert_microsoft(fresh.clone());
                    self.active = Some(uuid);
                    self.save(paths)?;
                    fresh
                } else {
                    login
                };
                Ok(LaunchAuth {
                    username: login.username,
                    uuid: login.uuid,
                    access_token: login.access_token,
                    user_type: "msa".into(),
                    xuid: login.xuid,
                })
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn ms() -> MinecraftLogin {
        MinecraftLogin {
            uuid: "abc".into(),
            username: "Real".into(),
            access_token: "t".into(),
            expires_at: u64::MAX,
            ms_refresh_token: "r".into(),
            xuid: "1".into(),
            skin_url: None,
        }
    }

    #[test]
    #[cfg(not(feature = "dev"))]
    fn offline_requires_microsoft() {
        let mut s = AccountStore::default();
        assert!(s.add_offline("Steve").is_err());
        s.upsert_microsoft(ms());
        s.add_offline("Steve").unwrap();
        assert_eq!(s.accounts.len(), 2);
        assert!(s.add_offline("Steve").is_err());
        let v = s.views();
        assert!(v.iter().any(|a| a.kind == "offline" && a.active));
        // Removing the Microsoft account removes offline profiles too.
        s.remove("abc");
        assert!(s.accounts.is_empty());
        assert!(s.active.is_none());
    }

    #[test]
    #[cfg(feature = "dev")]
    fn dev_builds_allow_offline_without_microsoft() {
        let mut s = AccountStore::default();
        s.add_offline("Steve").unwrap();
        assert_eq!(s.accounts.len(), 1);
        s.remove("nothing");
        assert_eq!(s.accounts.len(), 1);
    }

    #[tokio::test]
    #[cfg(feature = "dev")]
    async fn dev_builds_launch_offline_without_microsoft() {
        let mut s = AccountStore::default();
        s.add_offline("Steve").unwrap();
        let dir = tempfile::tempdir().unwrap();
        let auth = s.launch_auth(&Paths::new(dir.path()), &reqwest::Client::new(), "").await.unwrap();
        assert_eq!(auth.username, "Steve");
        assert_eq!(auth.user_type, "legacy");
    }

    #[tokio::test]
    #[cfg(not(feature = "dev"))]
    async fn release_builds_need_microsoft_to_launch() {
        let mut s = AccountStore::default();
        s.accounts.push(Account { uuid: "x".into(), username: "Steve".into(), kind: AccountKind::Offline });
        s.active = Some("x".into());
        let dir = tempfile::tempdir().unwrap();
        assert!(s.launch_auth(&Paths::new(dir.path()), &reqwest::Client::new(), "").await.is_err());
    }
}
