package com.readen.reader.state

import android.content.Context
import android.content.SharedPreferences

data class ReaderState(
    val currentSceneId: String,
    val visitedScenes: Set<String>,
    val flags: Set<String>,
    val freeMode: Boolean,
)

class ReaderStateStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("readen_reader_state", Context.MODE_PRIVATE)

    fun load(bookId: String, defaultEntryScene: String): ReaderState {
        val sceneId = prefs.getString(key(bookId, "scene"), defaultEntryScene) ?: defaultEntryScene
        val visited = prefs.getStringSet(key(bookId, "visited"), emptySet())?.toSet() ?: emptySet()
        val flags = prefs.getStringSet(key(bookId, "flags"), emptySet())?.toSet() ?: emptySet()
        val freeMode = prefs.getBoolean(key(bookId, "free_mode"), false)
        return ReaderState(
            currentSceneId = sceneId,
            visitedScenes = visited,
            flags = flags,
            freeMode = freeMode,
        )
    }

    fun save(bookId: String, state: ReaderState) {
        prefs.edit()
            .putString(key(bookId, "scene"), state.currentSceneId)
            .putStringSet(key(bookId, "visited"), state.visitedScenes)
            .putStringSet(key(bookId, "flags"), state.flags)
            .putBoolean(key(bookId, "free_mode"), state.freeMode)
            .apply()
    }

    fun clear(bookId: String) {
        prefs.edit()
            .remove(key(bookId, "scene"))
            .remove(key(bookId, "visited"))
            .remove(key(bookId, "flags"))
            .remove(key(bookId, "free_mode"))
            .apply()
    }

    private fun key(bookId: String, field: String): String = "${bookId}_$field"
}
