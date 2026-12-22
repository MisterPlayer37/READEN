package com.readen.reader.state

import com.readen.reader.model.Scene
import com.readen.reader.model.TocEntry

object ReaderNavigation {

    fun isTrunkNode(sceneId: String, scenesById: Map<String, Scene>, toc: List<TocEntry>): Boolean {
        val scene = scenesById[sceneId]
        if (scene != null && (scene.isCover || scene.id == "cover")) return true
        return toc.any { it.id == sceneId && it.order == 0 }
    }

    fun trunkPathTo(
        targetId: String,
        entrySceneId: String,
        scenesById: Map<String, Scene>,
    ): List<String> {
        val path = mutableListOf<String>()
        val seen = HashSet<String>()
        var cursor: String? = entrySceneId
        while (cursor != null && seen.add(cursor)) {
            path.add(cursor)
            if (cursor == targetId) return path
            cursor = scenesById[cursor]?.next
        }
        return listOf(targetId)
    }

    fun alignHistoryForTarget(
        targetId: String,
        currentHistory: List<String>,
        entrySceneId: String,
        scenesById: Map<String, Scene>,
        toc: List<TocEntry>,
    ): List<String> {
        if (isTrunkNode(targetId, scenesById, toc)) {
            val idx = currentHistory.lastIndexOf(targetId)
            val trunk = trunkPathTo(targetId, entrySceneId, scenesById)
            return if (idx >= 0 && trunk.size <= 1) {
                currentHistory.subList(0, idx + 1).toList()
            } else {
                trunk
            }
        }
        val idx = currentHistory.lastIndexOf(targetId)
        return if (idx >= 0) {
            currentHistory.subList(0, idx + 1).toList()
        } else {
            currentHistory + targetId
        }
    }

    fun returnToTrunk(
        state: ReaderState,
        entrySceneId: String,
        scenesById: Map<String, Scene>,
        toc: List<TocEntry>,
    ): Pair<String, ReaderState>? {
        if (state.branchStack.isEmpty()) return null
        val origin = state.branchStack.first()
        val originChunk = state.branchChunkStack.firstOrNull() ?: -1
        val alignedHistory = alignHistoryForTarget(
            targetId = origin,
            currentHistory = state.historyStack,
            entrySceneId = entrySceneId,
            scenesById = scenesById,
            toc = toc,
        )
        val alignedChunks = List(alignedHistory.size) { idx ->
            if (idx == alignedHistory.lastIndex && originChunk >= 0) originChunk else -1
        }
        return origin to state.copy(
            currentSceneId = origin,
            currentChunkIndex = originChunk.coerceAtLeast(0),
            historyStack = alignedHistory,
            historyChunks = alignedChunks,
            branchStack = emptyList(),
            branchChunkStack = emptyList(),
        )
    }

    fun stepBack(state: ReaderState): Pair<String, ReaderState>? {
        if (state.historyStack.size <= 1) return null
        val popped = state.historyStack.dropLast(1)
        val prevId = popped.last()
        val poppedChunks = if (state.historyChunks.size == state.historyStack.size) {
            state.historyChunks.dropLast(1)
        } else {
            emptyList()
        }
        val prevChunk = poppedChunks.lastOrNull() ?: -1
        return prevId to state.copy(
            currentSceneId = prevId,
            currentChunkIndex = prevChunk,
            historyStack = popped,
            historyChunks = poppedChunks,
        )
    }
}
