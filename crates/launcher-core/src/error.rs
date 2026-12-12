use thiserror::Error;

#[derive(Debug, Error)]
pub enum Error {
    #[error("Network error: {0}")]
    Http(#[from] reqwest::Error),
    #[error("File error: {0}")]
    Io(#[from] std::io::Error),
    #[error("Couldn't read data: {0}")]
    Json(#[from] serde_json::Error),
    #[error("Couldn't read archive: {0}")]
    Zip(#[from] zip::result::ZipError),
    #[error("Downloaded file {path} is corrupt (hash mismatch). Try again.")]
    HashMismatch { path: String },
    #[error("Sign-in failed: {0}")]
    Auth(String),
    #[error("Modpack problem: {0}")]
    Modpack(String),
    #[error("{0}")]
    NotFound(String),
    #[error("{0}")]
    Other(String),
}

impl Error {
    pub fn other(msg: impl Into<String>) -> Self {
        Error::Other(msg.into())
    }
}

pub type Result<T> = std::result::Result<T, Error>;

// Lets Tauri commands return `Result<T, Error>` and show the message in the UI.
impl serde::Serialize for Error {
    fn serialize<S: serde::Serializer>(&self, s: S) -> std::result::Result<S::Ok, S::Error> {
        s.serialize_str(&self.to_string())
    }
}
