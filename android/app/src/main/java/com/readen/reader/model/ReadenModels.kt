package com.readen.reader.model

data class Manifest(
    val formatVersion: String,
    val id: String,
    val title: String,
    val author: String,
    val entryScene: String,
    val scenes: List<String>,
    val assets: Assets? = null,
    val mapAtlas: MapAtlas? = null,
    val theme: BookTheme? = null,
    val themeFile: String? = null,
    val styles: Map<String, NodeStyle> = emptyMap(),
)

data class NodeStyle(
    val tilemap: String? = null,
    val fontFile: String? = null,
    val palette: Map<String, String> = emptyMap(),
    val regions: Map<String, TileRect> = emptyMap(),
)

data class Assets(
    val audio: List<String> = emptyList(),
    val maps: List<String> = emptyList(),
)

data class MapAtlas(
    val baseSvg: String,
    val entities: Map<String, AtlasEntity>,
)

data class AtlasEntity(
    val x: Float,
    val y: Float,
    val states: Map<String, String>,
)

data class BookTheme(
    val id: String,
    val palette: Map<String, String> = emptyMap(),
    val fallbackStyle: String? = null,
    val fontFamily: String? = null,
    val fontFile: String? = null,
    val tilemap: ThemeTilemap? = null,
)

data class ThemeTilemap(
    val src: String,
    val regions: Map<String, TileRect> = emptyMap(),
)

data class TileRect(
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
)

data class Scene(
    val id: String,
    val title: String,
    val blocks: List<Block>,
    val next: String? = null,
    val branches: List<Branch> = emptyList(),
    val pageStyle: String? = null,
    val mapUpdate: MapUpdate? = null,
    val setFlags: List<String> = emptyList(),
    val choices: List<Choice> = emptyList(),
    val isEnding: Boolean = false,
    val isCover: Boolean = false,
)

data class TocEntry(
    val id: String,
    val title: String,
    val order: Int,
    val kind: String = "trunk",
    val returnTarget: String? = null,
)

sealed interface Block {
    data class Text(val text: String) : Block
    data class Audio(val cue: AudioCue) : Block
    data class MapUpdate(val entityId: String, val assetState: String) : Block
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

data class Branch(
    val label: String,
    val target: String,
    val slot: BranchSlot? = null,
    val requireFlags: List<String> = emptyList(),
    val timeGate: TimeGate? = null,
)

enum class BranchSlot {
    TOP,
    BOTTOM,
    SPLIT,
}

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
