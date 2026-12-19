package com.readen.reader.data

import android.content.Context
import com.readen.reader.model.Assets
import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode
import com.readen.reader.model.Block
import com.readen.reader.model.Choice
import com.readen.reader.model.Manifest
import com.readen.reader.model.MapUpdate
import com.readen.reader.model.Scene
import com.readen.reader.model.TimeGate
import com.readen.reader.model.TimeGateMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

data class LoadedBook(
    val manifest: Manifest,
    val scenesById: Map<String, Scene>,
    val rootDir: File,
)

object ReadenPackageReader {

    fun loadFromStream(context: Context, input: InputStream): LoadedBook {
        val rootDir = File(context.cacheDir, "readen_current")
        if (rootDir.exists()) {
            rootDir.deleteRecursively()
        }
        rootDir.mkdirs()

        val canonicalRoot = rootDir.canonicalPath
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val outFile = File(rootDir, entry.name)
                    val canonicalOut = outFile.canonicalPath
                    require(canonicalOut.startsWith("$canonicalRoot${File.separator}")) {
                        "Invalid zip entry path: ${entry.name}"
                    }
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { out -> zip.copyTo(out) }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val manifestFile = File(rootDir, "manifest.json")
        require(manifestFile.isFile) { "Missing manifest.json in .readen package" }
        val manifest = parseManifest(JSONObject(manifestFile.readText()))
        require(manifest.formatVersion == "0.1") {
            "Unsupported format_version: ${manifest.formatVersion}"
        }

        val scenesById = LinkedHashMap<String, Scene>()
        for (relPath in manifest.scenes) {
            val sceneFile = File(rootDir, relPath)
            require(sceneFile.isFile) { "Missing scene file: $relPath" }
            val scene = parseScene(JSONObject(sceneFile.readText()))
            scenesById[scene.id] = scene
        }
        require(scenesById.containsKey(manifest.entryScene)) {
            "Missing entry_scene: ${manifest.entryScene}"
        }

        return LoadedBook(manifest = manifest, scenesById = scenesById, rootDir = rootDir)
    }

    private fun parseManifest(json: JSONObject): Manifest {
        val assetsObj = json.optJSONObject("assets")
        val assets = assetsObj?.let {
            Assets(
                audio = it.optJSONArray("audio").toStringList(),
                maps = it.optJSONArray("maps").toStringList(),
            )
        }
        return Manifest(
            formatVersion = json.getString("format_version"),
            id = json.getString("id"),
            title = json.getString("title"),
            author = json.getString("author"),
            entryScene = json.getString("entry_scene"),
            scenes = json.getJSONArray("scenes").toStringList(),
            assets = assets,
        )
    }

    private fun parseScene(json: JSONObject): Scene {
        val blocksArray = json.getJSONArray("blocks")
        val blocks = buildList {
            for (i in 0 until blocksArray.length()) {
                val b = blocksArray.getJSONObject(i)
                when (b.getString("type")) {
                    "text" -> add(Block.Text(b.getString("text")))
                    "audio" -> add(
                        Block.Audio(
                            AudioCue(
                                src = b.getString("src"),
                                transcript = b.optStringOrNull("transcript"),
                                mode = when (b.getString("mode").lowercase()) {
                                    "ambient" -> AudioMode.AMBIENT
                                    "voice" -> AudioMode.VOICE
                                    else -> AudioMode.SFX
                                },
                            )
                        )
                    )
                }
            }
        }

        val mapObj = json.optJSONObject("map_update")
        val mapUpdate = mapObj?.let {
            MapUpdate(
                mapId = it.getString("map_id"),
                location = it.getString("location"),
                stateLayer = it.getString("state_layer"),
            )
        }

        val choicesArray = json.optJSONArray("choices")
        val choices = buildList {
            if (choicesArray != null) {
                for (i in 0 until choicesArray.length()) {
                    val c = choicesArray.getJSONObject(i)
                    val tgObj = c.optJSONObject("time_gate")
                    val timeGate = tgObj?.let {
                        TimeGate(
                            mode = if (it.getString("mode").lowercase() == "real") {
                                TimeGateMode.REAL
                            } else {
                                TimeGateMode.STORY
                            },
                            after = it.optStringOrNull("after"),
                            freeModeAllowed = it.getBoolean("free_mode_allowed"),
                        )
                    }
                    add(
                        Choice(
                            label = c.getString("label"),
                            target = c.getString("target"),
                            requireFlags = c.optJSONArray("require_flags").toStringList(),
                            timeGate = timeGate,
                        )
                    )
                }
            }
        }

        return Scene(
            id = json.getString("id"),
            title = json.getString("title"),
            blocks = blocks,
            mapUpdate = mapUpdate,
            setFlags = json.optJSONArray("set_flags").toStringList(),
            choices = choices,
            isEnding = json.optBoolean("is_ending", false),
        )
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { idx -> getString(idx) }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null
}
