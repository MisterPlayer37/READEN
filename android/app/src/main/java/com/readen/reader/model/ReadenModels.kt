package com.readen.reader.model

data class Manifest(
    val formatVersion: String,
    val id: String,
    val title: String,
    val author: String,
    val entryScene: String,
    val scenes: List<String>,
    val assets: Assets? = null,
)

data class Assets(
    val audio: List<String> = emptyList(),
    val maps: List<String> = emptyList(),
)

data class Scene(
    val id: String,
    val title: String,
    val blocks: List<Block>,
    val mapUpdate: MapUpdate? = null,
    val setFlags: List<String> = emptyList(),
    val choices: List<Choice> = emptyList(),
    val isEnding: Boolean = false,
)

sealed interface Block {
    data class Text(val text: String) : Block
    data class Audio(val cue: AudioCue) : Block
}

data class AudioCue(
    val src: String,
    val transcript: String? = null,
    val mode: AudioMode,
)

enum class AudioMode {
    AMBIENT,
    VOICE,
    SFX,
}

data class MapUpdate(
    val mapId: String,
    val location: String,
    val stateLayer: String,
)

data class Choice(
    val label: String,
    val target: String,
    val requireFlags: List<String> = emptyList(),
    val timeGate: TimeGate? = null,
)

data class TimeGate(
    val mode: TimeGateMode,
    val after: String? = null,
    val freeModeAllowed: Boolean,
)

enum class TimeGateMode {
    STORY,
    REAL,
}
