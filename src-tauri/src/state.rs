use std::collections::{HashMap, VecDeque};
use std::sync::{Arc, Mutex as StdMutex};

use launcher_core::accounts::AccountStore;
use launcher_core::paths::Paths;
use launcher_core::progress::{Progress, Reporter};
use launcher_core::reqwest::Client;
use launcher_core::settings::{self, Settings};
use tauri::{AppHandle, Emitter};
use tokio::sync::{oneshot, Mutex};

/// How many log lines are kept per instance for the Logs tab.
pub const LOG_LINES: usize = 3000;

pub struct Running {
    pub kill: Option<oneshot::Sender<()>>,
}

pub struct AppState {
    pub paths: Paths,
    pub http: Client,
    pub settings: StdMutex<Settings>,
    pub accounts: Mutex<AccountStore>,
    pub running: StdMutex<HashMap<String, Running>>,
    pub logs: StdMutex<HashMap<String, VecDeque<String>>>,
    pub login_task: StdMutex<Option<tokio::task::AbortHandle>>,
    /// Folders searched for the bundled Aurora Client mod jars.
    pub client_jars: StdMutex<Vec<std::path::PathBuf>>,
}

impl AppState {
    pub fn new() -> Self {
        let paths = Paths::new(Paths::default_root());
        let _ = paths.ensure();
        let settings = settings::load(&paths);
        let accounts = AccountStore::load(&paths);
        Self {
            http: launcher_core::http::client(),
            settings: StdMutex::new(settings),
            accounts: Mutex::new(accounts),
            running: StdMutex::new(HashMap::new()),
            logs: StdMutex::new(HashMap::new()),
            login_task: StdMutex::new(None),
            client_jars: StdMutex::new(vec![paths.root.join("client-jars")]),
            paths,
        }
    }

    pub fn settings(&self) -> Settings {
        self.settings.lock().unwrap().clone()
    }

    pub fn concurrency(&self) -> usize {
        self.settings().launcher.concurrent_downloads.clamp(1, 64)
    }

    pub fn is_running(&self, id: &str) -> bool {
        self.running.lock().unwrap().contains_key(id)
    }

    pub fn push_log(&self, id: &str, line: String) {
        let mut logs = self.logs.lock().unwrap();
        let buf = logs.entry(id.to_string()).or_default();
        if buf.len() >= LOG_LINES {
            buf.pop_front();
        }
        buf.push_back(line);
    }
}

/// A progress reporter that forwards to the UI as `progress` events.
pub fn reporter(app: &AppHandle, task: impl Into<String>) -> Reporter {
    let app = app.clone();
    Reporter::new(
        task,
        Arc::new(move |p: Progress| {
            let _ = app.emit("progress", p);
        }),
    )
}
