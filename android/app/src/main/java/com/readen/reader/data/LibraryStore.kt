package com.readen.reader.data

import android.content.Context
import com.readen.reader.model.Block
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream

data class LibraryEntry(
    val id: String,
    val title: String,
    val author: String,
    val archivePath: String,
    val coverPath: String? = null,
    val totalScenes: Int,
    val lastSceneId: String,
    val visitedCount: Int,
) {
    val progressPercent: Int
        get() = if (totalScenes <= 0) 0 else ((visitedCount * 100) / totalScenes).coerceIn(0, 100)
}

class LibraryStore(private val context: Context) {
    private val libraryDir: File = File(context.filesDir, "library").apply { mkdirs() }
    private val indexFile: File = File(libraryDir, "index.json")

    fun listEntries(): List<LibraryEntry> {
        if (!indexFile.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                LibraryEntry(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    author = o.getString("author"),
                    archivePath = o.getString("archive_path"),
                    coverPath = if (o.has("cover_path") && !o.isNull("cover_path")) o.getString("cover_path") else null,
                    totalScenes = o.getInt("total_scenes"),
                    lastSceneId = o.getString("last_scene_id"),
                    visitedCount = o.getInt("visited_count"),
                )
            }
        }.getOrElse { emptyList() }
    }

    fun importFromStream(input: InputStream, existingVisitedCount: Int = 1, existingLastScene: String? = null): LoadedBook {
        val tempArchive = File(libraryDir, "import_tmp.readen")
        tempArchive.outputStream().use { out -> input.copyTo(out) }

        val loaded = tempArchive.inputStream().use { stream ->
            ReadenPackageReader.loadFromStream(context, stream)
        }

        val safeId = loaded.manifest.id.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destArchive = File(libraryDir, "$safeId.readen")
        if (destArchive.exists()) destArchive.delete()
        if (!tempArchive.renameTo(destArchive)) {
            tempArchive.copyTo(destArchive, overwrite = true)
            tempArchive.delete()
        }

        val coverSrc = findCoverImageRelPath(loaded)
        var coverDestPath: String? = null
        if (coverSrc != null) {
            val srcFile = ReadenPackageReader.resolveAssetFile(loaded.rootDir, coverSrc)
            if (srcFile.isFile) {
                val destCover = File(libraryDir, "${safeId}_cover.img")
                srcFile.copyTo(destCover, overwrite = true)
                coverDestPath = destCover.absolutePath
            }
        }

        val entry = LibraryEntry(
            id = loaded.manifest.id,
            title = loaded.manifest.title,
            author = loaded.manifest.author,
            archivePath = destArchive.absolutePath,
            coverPath = coverDestPath,
            totalScenes = loaded.scenesById.size,
            lastSceneId = existingLastScene ?: loaded.manifest.entryScene,
            visitedCount = existingVisitedCount.coerceAtLeast(1),
        )
        upsertEntry(entry)
        return loaded
    }

    fun updateProgress(bookId: String, lastSceneId: String, visitedCount: Int) {
        val list = listEntries().toMutableList()
        val idx = list.indexOfFirst { it.id == bookId }
        if (idx >= 0) {
            list[idx] = list[idx].copy(
                lastSceneId = lastSceneId,
                visitedCount = visitedCount,
            )
            saveEntries(list)
        }
    }

    fun remove(bookId: String) {
        val list = listEntries().toMutableList()
        val target = list.firstOrNull { it.id == bookId }
        if (target != null) {
            File(target.archivePath).delete()
            target.coverPath?.let { File(it).delete() }
            list.removeAll { it.id == bookId }
            saveEntries(list)
        }
    }

    private fun findCoverImageRelPath(loaded: LoadedBook): String? {
        val coverScene = loaded.scenesById["cover"]
            ?: loaded.scenesById.values.firstOrNull { it.isCover }
            ?: return null
        for (b in coverScene.blocks) {
            if (b is Block.Text) {
                val firstImg = InlineTagParser.parse(b.text).images.firstOrNull()
                if (firstImg != null) return firstImg.src
            }
        }
        return null
    }

    private fun upsertEntry(entry: LibraryEntry) {
        val list = listEntries().toMutableList()
        val idx = list.indexOfFirst { it.id == entry.id }
        if (idx >= 0) {
            list[idx] = entry
        } else {
            list.add(0, entry)
        }
        saveEntries(list)
    }

    private fun saveEntries(entries: List<LibraryEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("author", e.author)
                    put("archive_path", e.archivePath)
                    put("cover_path", e.coverPath)
                    put("total_scenes", e.totalScenes)
                    put("last_scene_id", e.lastSceneId)
                    put("visited_count", e.visitedCount)
                }
            )
        }
        indexFile.writeText(arr.toString())
    }
}
