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
    #[serde(default)]
    pub theme_file: Option<String>,
    #[serde(default)]
    pub styles: BTreeMap<String, NodeStyle>,
    #[serde(default)]
    pub tilemaps: BTreeMap<String, NodeStyle>,
    #[serde(default)]
    pub compat_lenient: bool,
    #[serde(default)]
    pub cover: Option<CoverSpec>,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub companion_assets: Option<CompanionAssets>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct CompanionAssets {
    pub file: String,
    pub sha256: String,
    pub size_bytes: u64,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct CoverSpec {
    pub title: String,
    #[serde(default)]
    pub subtitle: Option<String>,
    #[serde(default)]
    pub author: Option<String>,
    #[serde(default)]
    pub image: Option<String>,
    #[serde(default)]
    pub style: Option<String>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct NodeStyle {
    #[serde(default)]
    pub tilemap: Option<String>,
    #[serde(default)]
    pub font_file: Option<String>,
    #[serde(default)]
    pub palette: BTreeMap<String, String>,
    #[serde(default)]
    pub regions: BTreeMap<String, TileRect>,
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
    #[serde(default)]
    pub font_family: Option<String>,
    #[serde(default)]
    pub font_file: Option<String>,
    #[serde(default)]
    pub tilemap: Option<TilemapSpec>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct TilemapSpec {
    pub src: String,
    #[serde(default)]
    pub regions: BTreeMap<String, TileRect>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct TileRect {
    pub x: u32,
    pub y: u32,
    pub w: u32,
    pub h: u32,
}
