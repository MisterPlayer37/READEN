package com.readen.reader.state

import com.readen.reader.data.InlineTagParser
import com.readen.reader.data.RichTextParser
import com.readen.reader.model.Block
import com.readen.reader.model.Scene

data class SceneChunk(
    val blocks: List<Block>,
    val startBlockIndex: Int,
    val isOversized: Boolean = false,
)

data class ChunkLayoutConfig(
    val usableWidthPx: Int = 900,
    val usableHeightPx: Int = 1400,
    val firstChunkHeaderPx: Int = 160,
    val continuationHeaderPx: Int = 64,
    val footerReservePx: Int = 72,
    val blockSpacingPx: Int = 28,
    val audioCueHeightPx: Int = 130,
    val inlineImageHeightPx: Int = 460,
    val spoilerButtonHeightPx: Int = 110,
    val mapBadgeHeightPx: Int = 56,
    val showAudioBlocks: Boolean = true,
)

object SceneChunker {

    fun partition(
        scene: Scene,
        config: ChunkLayoutConfig = ChunkLayoutConfig(),
        measureTextPx: (String) -> Int = { text ->
            val charsPerLine = (config.usableWidthPx / 24).coerceAtLeast(20)
            val lines = ((text.length + charsPerLine - 1) / charsPerLine).coerceAtLeast(1)
            lines * 56
        },
    ): List<SceneChunk> {
        if (scene.blocks.isEmpty()) {
            return listOf(SceneChunk(blocks = emptyList(), startBlockIndex = 0))
        }

        val chunks = mutableListOf<SceneChunk>()
        var currentBlocks = mutableListOf<Block>()
        var currentStartIdx = 0
        var currentHeightPx = 0

        fun budgetForChunk(isFirst: Boolean): Int {
            val header = if (isFirst) config.firstChunkHeaderPx else config.continuationHeaderPx
            return (config.usableHeightPx - header - config.footerReservePx).coerceAtLeast(180)
        }

        scene.blocks.forEachIndexed { index, block ->
            val blockHeight = estimateBlockHeightPx(block, config, measureTextPx)
            val budget = budgetForChunk(chunks.isEmpty())
            val spacing = if (currentBlocks.isEmpty()) 0 else config.blockSpacingPx

            if (currentBlocks.isNotEmpty() && currentHeightPx + spacing + blockHeight > budget) {
                chunks.add(
                    SceneChunk(
                        blocks = currentBlocks,
                        startBlockIndex = currentStartIdx,
                        isOversized = currentBlocks.size == 1 && currentHeightPx > budget,
                    )
                )
                currentBlocks = mutableListOf()
                currentStartIdx = index
                currentHeightPx = 0
            }

            if (currentBlocks.isNotEmpty()) {
                currentHeightPx += config.blockSpacingPx
            }
            currentBlocks.add(block)
            currentHeightPx += blockHeight
        }

        if (currentBlocks.isNotEmpty()) {
            val budget = budgetForChunk(chunks.isEmpty())
            chunks.add(
                SceneChunk(
                    blocks = currentBlocks,
                    startBlockIndex = currentStartIdx,
                    isOversized = currentBlocks.size == 1 && currentHeightPx > budget,
                )
            )
        }

        return if (chunks.isEmpty()) {
            listOf(SceneChunk(blocks = emptyList(), startBlockIndex = 0))
        } else {
            chunks
        }
    }

    fun findChunkForAnchor(chunks: List<SceneChunk>, anchorBlockIndex: Int): Int {
        if (chunks.isEmpty()) return 0
        var bestIdx = 0
        for (i in chunks.indices) {
            if (chunks[i].startBlockIndex <= anchorBlockIndex) {
                bestIdx = i
            } else {
                break
            }
        }
        return bestIdx
    }

    private fun estimateBlockHeightPx(
        block: Block,
        config: ChunkLayoutConfig,
        measureTextPx: (String) -> Int,
    ): Int = when (block) {
        is Block.Text -> {
            val parsed = InlineTagParser.parse(block.text)
            var h = 0
            if (parsed.cleanText.isNotEmpty()) {
                val displayPlain = RichTextParser.parse(parsed.cleanText).text
                if (displayPlain.isNotEmpty()) {
                    h += measureTextPx(displayPlain)
                }
            }
            if (config.showAudioBlocks && parsed.audioCues.isNotEmpty()) {
                h += parsed.audioCues.size * (config.audioCueHeightPx + config.blockSpacingPx)
            }
            for (img in parsed.images) {
                h += if (img.isSpoiler) {
                    config.spoilerButtonHeightPx + config.blockSpacingPx
                } else {
                    config.inlineImageHeightPx + config.blockSpacingPx
                }
            }
            h.coerceAtLeast(1)
        }
        is Block.Audio -> if (config.showAudioBlocks) config.audioCueHeightPx else 0
        is Block.MapUpdate -> config.mapBadgeHeightPx
    }
}
