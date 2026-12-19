use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Manifest {
    pub format_version: String,
    pub id: String,
    pub title: String,
    pub author: String,
    pub entry_scene: String,
    pub scenes: Vec<String>,
    #[serde(default)]
    pub assets: Option<Assets>,
}

#[derive(Debug, Clone, Default, Deserialize, Serialize)]
pub struct Assets {
    #[serde(default)]
    pub audio: Vec<String>,
    #[serde(default)]
    pub maps: Vec<String>,
}
