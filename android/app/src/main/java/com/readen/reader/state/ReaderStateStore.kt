package com.readen.reader.state

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ReaderState(
    val currentSceneId: String,
    val historyStack: List<String>,
    val visitedScenes: Set<String>,
    val flags: Set<String>,
    val entityStates: Map<String, String>,
    val freeMode: Boolean,
)

class ReaderStateStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("readen_reader_state", Context.MODE_PRIVATE)

    fun load(bookId: String, defaultEntryScene: String): ReaderState {
        val sceneId = prefs.getString(key(bookId, "scene"), defaultEntryScene) ?: defaultEntryScene
        val history = decodeHistory(prefs.getString(key(bookId, "history"), null), sceneId)
        val visited = prefs.getStringSet(key(bookId, "visited"), emptySet())?.toSet() ?: emptySet()
        val flags = prefs.getStringSet(key(bookId, "flags"), emptySet())?.toSet() ?: emptySet()
        val entityStates = decodeEntityStates(prefs.getString(key(bookId, "entities"), null))
        val freeMode = prefs.getBoolean(key(bookId, "free_mode"), false)
        return ReaderState(
            currentSceneId = sceneId,
            historyStack = history,
            visitedScenes = visited,
            flags = flags,
            entityStates = entityStates,
            freeMode = freeMode,
        )
    }

    fun save(bookId: String, state: ReaderState) {
        prefs.edit()
            .putString(key(bookId, "scene"), state.currentSceneId)
            .putString(key(bookId, "history"), JSONArray(state.historyStack).toString())
            .putStringSet(key(bookId, "visited"), state.visitedScenes)
            .putStringSet(key(bookId, "flags"), state.flags)
            .putString(key(bookId, "entities"), JSONObject(state.entityStates).toString())
            .putBoolean(key(bookId, "free_mode"), state.freeMode)
            .apply()
    }

    fun clear(bookId: String) {
        prefs.edit()
            .remove(key(bookId, "scene"))
            .remove(key(bookId, "history"))
            .remove(key(bookId, "visited"))
            .remove(key(bookId, "flags"))
            .remove(key(bookId, "entities"))
            .remove(key(bookId, "free_mode"))
            .apply()
    }

    private fun decodeHistory(raw: String?, fallbackScene: String): List<String> {
        if (raw.isNullOrBlank()) return listOf(fallbackScene)
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.getString(idx) }.ifEmpty { listOf(fallbackScene) }
        }.getOrElse { listOf(fallbackScene) }
    }

    private fun decodeEntityStates(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            for (k in obj.keys()) {
                map[k] = obj.getString(k)
            }
            map
        }.getOrElse { emptyMap() }
    }

    private fun key(bookId: String, field: String): String = "${bookId}_$field"
}
