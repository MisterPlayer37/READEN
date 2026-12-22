package com.readen.reader.state

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ReaderPrefs(
    val fontSizeSp: Float = 17f,
    val fontFamily: String = "sans", // "sans" | "serif" | "legible" | "mono"
    val lineSpacingMult: Float = 1.45f,
    val justifyText: Boolean = false,
    val focusMode: Boolean = false,
    val useBookFont: Boolean = true,
    val showAudioBlocks: Boolean = true,
    val showTranscripts: Boolean = false,
    val hasSeenOnboarding: Boolean = false,
    val themeMode: String = "book", // "book" | "custom"
    val activeCustomThemeId: String? = null,
    val continuousScroll: Boolean = false,
)

data class ReaderState(
    val currentSceneId: String,
    val currentChunkIndex: Int = 0,
    val historyStack: List<String>,
    val historyChunks: List<Int> = emptyList(),
    val branchStack: List<String> = emptyList(),
    val branchChunkStack: List<Int> = emptyList(),
    val visitedScenes: Set<String>,
    val flags: Set<String>,
    val entityStates: Map<String, String>,
    val freeMode: Boolean,
)

class ReaderStateStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("readen_reader_state", Context.MODE_PRIVATE)

    fun loadLastBookUri(): String? = prefs.getString("last_book_uri", null)

    fun saveLastBookUri(uri: String?) {
        prefs.edit().apply {
            if (uri == null) remove("last_book_uri") else putString("last_book_uri", uri)
        }.commit()
    }

    fun loadPrefs(): ReaderPrefs = ReaderPrefs(
        fontSizeSp = prefs.getFloat("pref_font_size", 17f).coerceIn(14f, 26f),
        fontFamily = prefs.getString("pref_font_family", "sans") ?: "sans",
        lineSpacingMult = prefs.getFloat("pref_line_spacing", 1.45f).coerceIn(1.1f, 2.0f),
        justifyText = prefs.getBoolean("pref_justify", false),
        focusMode = prefs.getBoolean("pref_focus_mode", false),
        useBookFont = prefs.getBoolean("pref_use_book_font", true),
        showAudioBlocks = prefs.getBoolean("pref_show_audio", true),
        showTranscripts = prefs.getBoolean("pref_show_transcripts", false),
        hasSeenOnboarding = prefs.getBoolean("pref_has_seen_onboarding", false),
        themeMode = prefs.getString("pref_theme_mode", "book") ?: "book",
        activeCustomThemeId = prefs.getString("pref_custom_theme_id", null),
        continuousScroll = prefs.getBoolean("pref_continuous_scroll", false),
    )

    fun savePrefs(readerPrefs: ReaderPrefs) {
        prefs.edit()
            .putFloat("pref_font_size", readerPrefs.fontSizeSp.coerceIn(14f, 26f))
            .putString("pref_font_family", readerPrefs.fontFamily)
            .putFloat("pref_line_spacing", readerPrefs.lineSpacingMult.coerceIn(1.1f, 2.0f))
            .putBoolean("pref_justify", readerPrefs.justifyText)
            .putBoolean("pref_focus_mode", readerPrefs.focusMode)
            .putBoolean("pref_use_book_font", readerPrefs.useBookFont)
            .putBoolean("pref_show_audio", readerPrefs.showAudioBlocks)
            .putBoolean("pref_show_transcripts", readerPrefs.showTranscripts)
            .putBoolean("pref_has_seen_onboarding", readerPrefs.hasSeenOnboarding)
            .putString("pref_theme_mode", readerPrefs.themeMode)
            .putBoolean("pref_continuous_scroll", readerPrefs.continuousScroll)
            .apply {
                if (readerPrefs.activeCustomThemeId == null) remove("pref_custom_theme_id")
                else putString("pref_custom_theme_id", readerPrefs.activeCustomThemeId)
            }
            .commit()
    }

    fun load(bookId: String, defaultEntryScene: String): ReaderState {
        val sceneId = prefs.getString(key(bookId, "scene"), defaultEntryScene) ?: defaultEntryScene
        val chunkIndex = prefs.getInt(key(bookId, "chunk_index"), 0).coerceAtLeast(0)
        val history = decodeHistory(prefs.getString(key(bookId, "history"), null), sceneId)
        val historyChunks = decodeIntList(prefs.getString(key(bookId, "history_chunks"), null))
        val branches = decodeStringList(prefs.getString(key(bookId, "branch_stack"), null))
        val branchChunks = decodeIntList(prefs.getString(key(bookId, "branch_chunk_stack"), null))
        val visited = prefs.getStringSet(key(bookId, "visited"), emptySet())?.toSet() ?: emptySet()
        val flags = prefs.getStringSet(key(bookId, "flags"), emptySet())?.toSet() ?: emptySet()
        val entityStates = decodeEntityStates(prefs.getString(key(bookId, "entities"), null))
        val freeMode = prefs.getBoolean(key(bookId, "free_mode"), false)
        return ReaderState(
            currentSceneId = sceneId,
            currentChunkIndex = chunkIndex,
            historyStack = history,
            historyChunks = historyChunks,
            branchStack = branches,
            branchChunkStack = branchChunks,
            visitedScenes = visited,
            flags = flags,
            entityStates = entityStates,
            freeMode = freeMode,
        )
    }

    fun save(bookId: String, state: ReaderState) {
        prefs.edit()
            .putString(key(bookId, "scene"), state.currentSceneId)
            .putInt(key(bookId, "chunk_index"), state.currentChunkIndex.coerceAtLeast(0))
            .putString(key(bookId, "history"), JSONArray(state.historyStack).toString())
            .putString(key(bookId, "history_chunks"), JSONArray(state.historyChunks).toString())
            .putString(key(bookId, "branch_stack"), JSONArray(state.branchStack).toString())
            .putString(key(bookId, "branch_chunk_stack"), JSONArray(state.branchChunkStack).toString())
            .putStringSet(key(bookId, "visited"), state.visitedScenes)
            .putStringSet(key(bookId, "flags"), state.flags)
            .putString(key(bookId, "entities"), JSONObject(state.entityStates).toString())
            .putBoolean(key(bookId, "free_mode"), state.freeMode)
            .commit()
    }

    fun clear(bookId: String) {
        prefs.edit()
            .remove(key(bookId, "scene"))
            .remove(key(bookId, "chunk_index"))
            .remove(key(bookId, "history"))
            .remove(key(bookId, "history_chunks"))
            .remove(key(bookId, "branch_stack"))
            .remove(key(bookId, "branch_chunk_stack"))
            .remove(key(bookId, "visited"))
            .remove(key(bookId, "flags"))
            .remove(key(bookId, "entities"))
            .remove(key(bookId, "free_mode"))
            .commit()
    }

    private fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.getString(idx) }
        }.getOrElse { emptyList() }
    }

    private fun decodeIntList(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.getInt(idx) }
        }.getOrElse { emptyList() }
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
