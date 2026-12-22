package com.readen.reader.data

import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode

data class ImageCue(
    val src: String,
    val captionOrLabel: String? = null,
    val isSpoiler: Boolean = false,
)

data class ParsedTextBlock(
    val cleanText: String,
    val styleId: String? = null,
    val mapUpdates: List<Pair<String, String>> = emptyList(),
    val audioCues: List<AudioCue> = emptyList(),
    val images: List<ImageCue> = emptyList(),
)

object InlineTagParser {
    private val atTagRegex = Regex("@(style|map|audio)\\(([^)]*)\\)")

    fun parse(raw: String): ParsedTextBlock {
        var styleId: String? = null
        val mapUpdates = mutableListOf<Pair<String, String>>()
        val audioCues = mutableListOf<AudioCue>()
        val images = mutableListOf<ImageCue>()

        // 1. Parse prior @style(...), @map(...), @audio(...) syntax
        val afterAt = atTagRegex.replace(raw) { match ->
            val name = match.groupValues[1]
            val args = match.groupValues[2].split(',').map { it.trim() }
            when (name) {
                "style" -> if (args.isNotEmpty() && args[0].isNotEmpty()) styleId = args[0]
                "map" -> if (args.size >= 2 && args[0].isNotEmpty() && args[1].isNotEmpty()) {
                    mapUpdates.add(args[0] to args[1])
                }
                "audio" -> if (args.size >= 2 && args[0].isNotEmpty()) {
                    audioCues.add(AudioCue(src = args[0], transcript = null, mode = parseAudioMode(args[1])))
                }
            }
            ""
        }

        // 2. Parse LaTeX-style \style{...}, \audio{...}{...}, \mapupdate{...}{...} and strip unknown macros
        val out = StringBuilder(afterAt.length)
        var i = 0
        while (i < afterAt.length) {
            val ch = afterAt[i]
            if (ch == '\\' && i + 1 < afterAt.length) {
                val next = afterAt[i + 1]
                if (next == '\\' || next == '{' || next == '}') {
                    out.append(next)
                    i += 2
                    continue
                }
                val nameStart = i + 1
                var nameEnd = nameStart
                while (nameEnd < afterAt.length && afterAt[nameEnd].isLetter()) {
                    nameEnd++
                }
                if (nameEnd == nameStart) {
                    out.append(ch)
                    i++
                    continue
                }
                val macroName = afterAt.substring(nameStart, nameEnd)
                var cursor = nameEnd
                val args = mutableListOf<String>()
                while (cursor < afterAt.length && afterAt[cursor] == '{') {
                    var depth = 1
                    val argStart = cursor + 1
                    cursor++
                    while (cursor < afterAt.length && depth > 0) {
                        if (afterAt[cursor] == '\\' && cursor + 1 < afterAt.length) {
                            cursor += 2
                            continue
                        }
                        if (afterAt[cursor] == '{') depth++
                        else if (afterAt[cursor] == '}') depth--
                        cursor++
                    }
                    if (depth == 0) {
                        args.add(afterAt.substring(argStart, cursor - 1).trim())
                    } else {
                        break
                    }
                }

                when (macroName) {
                    "style" -> if (args.isNotEmpty() && args[0].isNotEmpty()) styleId = args[0]
                    "mapupdate" -> if (args.size >= 2 && args[0].isNotEmpty() && args[1].isNotEmpty()) {
                        mapUpdates.add(args[0] to args[1])
                    }
                    "audio" -> if (args.size >= 2 && args[0].isNotEmpty()) {
                        audioCues.add(AudioCue(src = args[0], transcript = null, mode = parseAudioMode(args[1])))
                    }
                    "img", "spoilerimg" -> if (args.isNotEmpty() && args[0].isNotEmpty()) {
                        images.add(
                            ImageCue(
                                src = args[0],
                                captionOrLabel = args.getOrNull(1)?.takeIf { it.isNotEmpty() },
                                isSpoiler = macroName == "spoilerimg",
                            )
                        )
                    }
                    "textbf" -> if (args.isNotEmpty() && args[0].isNotEmpty()) out.append("**${args[0]}**")
                    "textit" -> if (args.isNotEmpty() && args[0].isNotEmpty()) out.append("*${args[0]}*")
                    "underline" -> if (args.isNotEmpty() && args[0].isNotEmpty()) out.append("__${args[0]}__")
                    "title", "name" -> if (args.isNotEmpty() && args[0].isNotEmpty()) out.append("^${args[0]}^")
                    // Unknown macro: safe no-op (stripped from prose)
                }
                i = cursor
            } else {
                out.append(ch)
                i++
            }
        }

        val clean = out.toString().replace(Regex(" {2,}"), " ").trim()
        return ParsedTextBlock(
            cleanText = clean,
            styleId = styleId,
            mapUpdates = mapUpdates,
            audioCues = audioCues,
            images = images,
        )
    }

    private fun parseAudioMode(raw: String): AudioMode = when (raw.lowercase()) {
        "ambient" -> AudioMode.AMBIENT
        "voice" -> AudioMode.VOICE
        else -> AudioMode.SFX
    }
}
