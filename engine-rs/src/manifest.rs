use std::collections::BTreeMap;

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
    #[serde(default)]
    pub map_atlas: Option<MapAtlas>,
    #[serde(default)]
    pub theme: Option<Theme>,
}

#[derive(Debug, Clone, Default, Deserialize, Serialize)]
pub struct Assets {
    #[serde(default)]
    pub audio: Vec<String>,
    #[serde(default)]
    pub maps: Vec<String>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct MapAtlas {
    pub base_svg: String,
    #[serde(default)]
    pub entities: BTreeMap<String, AtlasEntity>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct AtlasEntity {
    pub x: f64,
    pub y: f64,
    #[serde(default)]
    pub states: BTreeMap<String, String>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Theme {
    pub id: String,
    #[serde(default)]
    pub palette: BTreeMap<String, String>,
    #[serde(default)]
    pub fallback_style: Option<String>,
}
