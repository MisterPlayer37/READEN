package com.readen.reader.state

import com.readen.reader.data.InlineTagParser
import com.readen.reader.model.Block
import com.readen.reader.model.Scene

object SceneChunker {
    const val DEFAULT_MAX_CHARS_PER_CHUNK = 1100

    fun partition(
        scene: Scene,
        maxCharsPerChunk: Int = DEFAULT_MAX_CHARS_PER_CHUNK,
    ): List<List<Block>> {
        if (scene.blocks.isEmpty()) return listOf(emptyList())

        val chunks = mutableListOf<MutableList<Block>>()
        var current = mutableListOf<Block>()
        var currentChars = 0

        for (block in scene.blocks) {
            val weight = when (block) {
                is Block.Text -> {
                    val parsed = InlineTagParser.parse(block.text)
                    val imgWeight = parsed.images.size * 240
                    parsed.cleanText.length + imgWeight
                }
                is Block.Audio -> 120
                is Block.MapUpdate -> 0
            }

            if (current.isNotEmpty() && currentChars + weight > maxCharsPerChunk) {
                chunks.add(current)
                current = mutableListOf()
                currentChars = 0
            }
            current.add(block)
            currentChars += weight
        }

        if (current.isNotEmpty()) {
            chunks.add(current)
        }
        return if (chunks.isEmpty()) listOf(emptyList()) else chunks
    }
}
