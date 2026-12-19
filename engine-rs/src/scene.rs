use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Scene {
    pub id: String,
    pub title: String,
    pub blocks: Vec<Block>,
    #[serde(default)]
    pub next: Option<String>,
    #[serde(default)]
    pub branches: Vec<Branch>,
    #[serde(default)]
    pub page_style: Option<String>,
    #[serde(default)]
    pub map_update: Option<MapUpdate>,
    #[serde(default)]
    pub set_flags: Vec<String>,
    #[serde(default)]
    pub choices: Vec<Choice>,
    #[serde(default)]
    pub is_ending: Option<bool>,
    #[serde(default)]
    pub is_cover: Option<bool>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum Block {
    Text {
        text: String,
    },
    Audio {
        src: String,
        #[serde(default)]
        transcript: Option<String>,
        mode: AudioMode,
    },
    MapUpdate {
        entity_id: String,
        asset_state: String,
    },
}

#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum AudioMode {
    Ambient,
    Voice,
    Sfx,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct MapUpdate {
    pub map_id: String,
    pub location: String,
    pub state_layer: String,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Branch {
    pub label: String,
    pub target: String,
    #[serde(default)]
    pub slot: Option<BranchSlot>,
    #[serde(default)]
    pub require_flags: Vec<String>,
    #[serde(default)]
    pub time_gate: Option<TimeGate>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum BranchSlot {
    Top,
    Bottom,
    Split,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Choice {
    pub label: String,
    pub target: String,
    #[serde(default)]
    pub require_flags: Vec<String>,
    #[serde(default)]
    pub time_gate: Option<TimeGate>,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct TimeGate {
    pub mode: TimeGateMode,
    #[serde(default)]
    pub after: Option<String>,
    pub free_mode_allowed: bool,
}

#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(rename_all = "snake_case")]
pub enum TimeGateMode {
    Story,
    Real,
}
