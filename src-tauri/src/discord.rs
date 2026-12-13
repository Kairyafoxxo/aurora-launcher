//! Discord Rich Presence: shows "Playing <instance>" on your Discord profile.
//! Runs on its own thread so a missing or slow Discord never holds up the launcher.

use std::sync::mpsc::{channel, RecvTimeoutError, Sender};
use std::sync::Mutex;
use std::time::Duration;

use discord_rich_presence::activity::{Activity, Assets, Timestamps};
use discord_rich_presence::{DiscordIpc, DiscordIpcClient};

enum Msg {
    /// App id, enabled.
    Configure(String, bool),
    Show { details: String, state: String, start: Option<i64> },
}

static TX: Mutex<Option<Sender<Msg>>> = Mutex::new(None);

fn send(m: Msg) {
    let mut tx = TX.lock().unwrap();
    if tx.is_none() {
        let (t, rx) = channel::<Msg>();
        std::thread::Builder::new()
            .name("discord-presence".into())
            .spawn(move || run(rx))
            .ok();
        *tx = Some(t);
    }
    if let Some(t) = tx.as_ref() {
        let _ = t.send(m);
    }
}

pub fn configure(app_id: &str, enabled: bool) {
    send(Msg::Configure(app_id.trim().to_string(), enabled));
}

pub fn in_launcher() {
    send(Msg::Show { details: "In the launcher".into(), state: String::new(), start: None });
}

pub fn playing(instance: &str, version_line: &str) {
    let start = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs() as i64).ok();
    send(Msg::Show { details: format!("Playing {instance}"), state: version_line.to_string(), start });
}

fn run(rx: std::sync::mpsc::Receiver<Msg>) {
    let mut app_id = String::new();
    let mut enabled = false;
    let mut client: Option<DiscordIpcClient> = None;
    let mut current: Option<(String, String, Option<i64>)> = None;
    let mut dirty = false;
    loop {
        match rx.recv_timeout(Duration::from_secs(15)) {
            Ok(Msg::Configure(id, on)) => {
                if id != app_id || on != enabled {
                    if let Some(mut c) = client.take() {
                        let _ = c.clear_activity();
                        let _ = c.close();
                    }
                    app_id = id;
                    enabled = on;
                }
                dirty = true;
            }
            Ok(Msg::Show { details, state, start }) => {
                current = Some((details, state, start));
                dirty = true;
            }
            Err(RecvTimeoutError::Timeout) => {
                // Retry now and then, in case Discord was opened after the launcher.
                if client.is_none() {
                    dirty = true;
                }
            }
            Err(RecvTimeoutError::Disconnected) => return,
        }
        if !dirty || !enabled || app_id.is_empty() {
            continue;
        }
        if client.is_none() {
            let mut c = DiscordIpcClient::new(&app_id);
            if c.connect().is_err() {
                continue; // Discord isn't running
            }
            client = Some(c);
        }
        if let (Some(c), Some((details, state, start))) = (client.as_mut(), current.as_ref()) {
            let mut a = Activity::new()
                .details(details.as_str())
                .assets(Assets::new().large_image("aurora").large_text("Aurora Launcher"));
            if !state.is_empty() {
                a = a.state(state.as_str());
            }
            if let Some(s) = start {
                a = a.timestamps(Timestamps::new().start(*s));
            }
            if c.set_activity(a).is_err() {
                client = None; // Discord closed; reconnect on the next try
                continue;
            }
        }
        dirty = false;
    }
}
