use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct Scene {
    pub id: String,
    pub title: String,
    pub blocks: Vec<Block>,
    #[serde(default)]
    pub map_update: Option<MapUpdate>,
    #[serde(default)]
    pub set_flags: Vec<String>,
    #[serde(default)]
    pub choices: Vec<Choice>,
    #[serde(default)]
    pub is_ending: Option<bool>,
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
