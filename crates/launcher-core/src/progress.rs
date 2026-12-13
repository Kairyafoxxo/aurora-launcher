use std::sync::Arc;

use serde::Serialize;

/// One progress update for a long job (install, import, download).
#[derive(Debug, Clone, Serialize)]
pub struct Progress {
    /// Stable id so the UI can update one bar instead of adding many.
    pub task: String,
    /// What is happening, written for the player ("Downloading libraries").
    pub label: String,
    pub done: u64,
    pub total: u64,
    pub finished: bool,
    /// Download speed in bytes per second, while downloading.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub speed: Option<u64>,
}

pub type ProgressFn = Arc<dyn Fn(Progress) + Send + Sync>;

#[derive(Clone)]
pub struct Reporter {
    task: String,
    f: ProgressFn,
}

impl Reporter {
    pub fn new(task: impl Into<String>, f: ProgressFn) -> Self {
        Self { task: task.into(), f }
    }

    pub fn noop() -> Self {
        Self::new("noop", Arc::new(|_| {}))
    }

    pub fn report(&self, label: &str, done: u64, total: u64) {
        (self.f)(Progress { task: self.task.clone(), label: label.to_string(), done, total, finished: false, speed: None });
    }

    pub fn report_speed(&self, label: &str, done: u64, total: u64, bytes_per_sec: u64) {
        (self.f)(Progress { task: self.task.clone(), label: label.to_string(), done, total, finished: false, speed: Some(bytes_per_sec) });
    }

    pub fn finish(&self, label: &str) {
        (self.f)(Progress { task: self.task.clone(), label: label.to_string(), done: 1, total: 1, finished: true, speed: None });
    }
}
