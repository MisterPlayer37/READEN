package com.readen.reader.data

import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode

data class ParsedTextBlock(
    val cleanText: String,
    val styleId: String? = null,
    val mapUpdates: List<Pair<String, String>> = emptyList(),
    val audioCues: List<AudioCue> = emptyList(),
)

object InlineTagParser {
    private val tagRegex = Regex("@(style|map|audio)\\(([^)]*)\\)")

    fun parse(raw: String): ParsedTextBlock {
        var styleId: String? = null
        val mapUpdates = mutableListOf<Pair<String, String>>()
        val audioCues = mutableListOf<AudioCue>()

        val stripped = tagRegex.replace(raw) { match ->
            val name = match.groupValues[1]
            val args = match.groupValues[2].split(',').map { it.trim() }
            when (name) {
                "style" -> if (args.isNotEmpty() && args[0].isNotEmpty()) styleId = args[0]
                "map" -> if (args.size >= 2 && args[0].isNotEmpty() && args[1].isNotEmpty()) {
                    mapUpdates.add(args[0] to args[1])
                }
                "audio" -> if (args.size >= 2 && args[0].isNotEmpty()) {
                    val mode = when (args[1].lowercase()) {
                        "ambient" -> AudioMode.AMBIENT
                        "voice" -> AudioMode.VOICE
                        else -> AudioMode.SFX
                    }
                    audioCues.add(AudioCue(src = args[0], transcript = null, mode = mode))
                }
            }
            ""
        }

        val clean = stripped.replace(Regex(" {2,}"), " ").trim()
        return ParsedTextBlock(
            cleanText = clean,
            styleId = styleId,
            mapUpdates = mapUpdates,
            audioCues = audioCues,
        )
    }
}
