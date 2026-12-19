package com.readen.reader.data

import android.content.Context
import com.readen.reader.model.Assets
import com.readen.reader.model.AtlasEntity
import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode
import com.readen.reader.model.Block
import com.readen.reader.model.BookTheme
import com.readen.reader.model.Branch
import com.readen.reader.model.BranchSlot
import com.readen.reader.model.Choice
import com.readen.reader.model.Manifest
import com.readen.reader.model.MapAtlas
import com.readen.reader.model.MapUpdate
import com.readen.reader.model.NodeStyle
import com.readen.reader.model.Scene
import com.readen.reader.model.ThemeTilemap
import com.readen.reader.model.TileRect
import com.readen.reader.model.TimeGate
import com.readen.reader.model.TimeGateMode
import com.readen.reader.model.TocEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

data class LoadedBook(
    val manifest: Manifest,
    val scenesById: Map<String, Scene>,
    val rootDir: File,
    val toc: List<TocEntry> = emptyList(),
)

object ReadenPackageReader {

    fun normalizeRelPath(raw: String): String =
        raw.replace('\\', '/')
            .trim()
            .removePrefix("./")
            .trimStart('/')

    fun resolveAssetFile(rootDir: File, rawPath: String): File {
        val norm = normalizeRelPath(rawPath)
        val direct = File(rootDir, norm)
        if (direct.isFile) return direct
        if (!norm.startsWith("assets/")) {
            val underAssets = File(rootDir, "assets/$norm")
            if (underAssets.isFile) return underAssets
        } else {
            val stripped = File(rootDir, norm.removePrefix("assets/"))
            if (stripped.isFile) return stripped
        }
        return direct
    }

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
                    val cleanName = normalizeRelPath(entry.name)
                    val outFile = File(rootDir, cleanName)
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

        return loadFromCacheDir(rootDir)
    }

    fun loadFromCache(context: Context): LoadedBook? {
        val rootDir = File(context.cacheDir, "readen_current")
        val manifestFile = File(rootDir, "manifest.json")
        if (!manifestFile.isFile) return null
        return runCatching { loadFromCacheDir(rootDir) }.getOrNull()
    }

    fun clearCache(context: Context) {
        val rootDir = File(context.cacheDir, "readen_current")
        if (rootDir.exists()) {
            rootDir.deleteRecursively()
        }
    }

    private fun loadFromCacheDir(rootDir: File): LoadedBook {
        val manifestFile = File(rootDir, "manifest.json")
        require(manifestFile.isFile) { "Missing manifest.json in .readen package" }
        var manifest = parseManifest(JSONObject(manifestFile.readText()))
        require(manifest.formatVersion in setOf("0.1", "0.2", "0.3")) {
            "Unsupported format_version: ${manifest.formatVersion}"
        }
        if (manifest.themeFile != null) {
            val themeFile = resolveAssetFile(rootDir, manifest.themeFile!!)
            require(themeFile.isFile) { "Missing theme_file: ${manifest.themeFile}" }
            manifest = manifest.copy(theme = parseTheme(JSONObject(themeFile.readText())))
        }

        val scenesById = LinkedHashMap<String, Scene>()
        for (relPath in manifest.scenes) {
            val sceneFile = File(rootDir, normalizeRelPath(relPath))
            require(sceneFile.isFile) { "Missing scene file: $relPath" }
            val scene = parseScene(JSONObject(sceneFile.readText()))
            scenesById[scene.id] = scene
        }
        require(scenesById.containsKey(manifest.entryScene)) {
            "Missing entry_scene: ${manifest.entryScene}"
        }

        val toc = loadOrBuildToc(rootDir, manifest, scenesById)
        return LoadedBook(manifest = manifest, scenesById = scenesById, rootDir = rootDir, toc = toc)
    }

    private fun loadOrBuildToc(
        rootDir: File,
        manifest: Manifest,
        scenesById: Map<String, Scene>,
    ): List<TocEntry> {
        val tocFile = File(rootDir, "toc.json")
        if (tocFile.isFile) {
            val parsed = runCatching {
                val arr = JSONObject(tocFile.readText()).getJSONArray("entries")
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    TocEntry(
                        id = o.getString("id"),
                        title = o.getString("title"),
                        order = o.getInt("order"),
                        kind = o.optString("kind", "trunk"),
                        returnTarget = o.optStringOrNull("return_target"),
                    )
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }

        val visited = HashSet<String>()
        val entries = mutableListOf<TocEntry>()
        val entry = scenesById[manifest.entryScene]
        var cursor = if (entry != null && (entry.isCover || entry.id == "cover")) {
            visited.add(entry.id)
            entry.next
        } else {
            manifest.entryScene
        }

        var currentOrder = mutableListOf<String>()
        while (cursor != null && visited.add(cursor)) {
            val s = scenesById[cursor] ?: break
            val isTerm = s.isEnding || (s.next == null && s.branches.isEmpty() && s.choices.isEmpty())
            entries.add(
                TocEntry(
                    id = s.id,
                    title = s.title,
                    order = 0,
                    kind = if (isTerm) "terminal" else "trunk",
                )
            )
            currentOrder.add(s.id)
            cursor = s.next
        }

        var order = 1
        while (currentOrder.isNotEmpty()) {
            val nextOrder = mutableListOf<String>()
            for (nid in currentOrder) {
                val s = scenesById[nid] ?: continue
                val targets = s.branches.map { it.target } + s.choices.map { it.target }
                for (t in targets) {
                    var bc: String? = t
                    while (bc != null && visited.add(bc)) {
                        val bs = scenesById[bc] ?: break
                        val nxt = bs.next
                        val (kind, ret) = when {
                            nxt != null && visited.contains(nxt) -> "convergent" to nxt
                            bs.isEnding || (nxt == null && bs.branches.isEmpty() && bs.choices.isEmpty()) -> "terminal" to null
                            else -> "branch" to null
                        }
                        entries.add(
                            TocEntry(
                                id = bs.id,
                                title = bs.title,
                                order = order,
                                kind = kind,
                                returnTarget = ret,
                            )
                        )
                        nextOrder.add(bs.id)
                        bc = nxt
                    }
                }
            }
            currentOrder = nextOrder
            order++
        }
        return entries
    }

    private fun parseManifest(json: JSONObject): Manifest {
        val assetsObj = json.optJSONObject("assets")
        val assets = assetsObj?.let {
            Assets(
                audio = it.optJSONArray("audio").toStringList(),
                maps = it.optJSONArray("maps").toStringList(),
            )
        }

        val atlasObj = json.optJSONObject("map_atlas")
        val mapAtlas = atlasObj?.let { atlas ->
            val entitiesObj = atlas.optJSONObject("entities")
            val entities = LinkedHashMap<String, AtlasEntity>()
            if (entitiesObj != null) {
                for (key in entitiesObj.keys()) {
                    val eObj = entitiesObj.getJSONObject(key)
                    val statesObj = eObj.optJSONObject("states")
                    val states = LinkedHashMap<String, String>()
                    if (statesObj != null) {
                        for (sKey in statesObj.keys()) {
                            states[sKey] = statesObj.getString(sKey)
                        }
                    }
                    entities[key] = AtlasEntity(
                        x = eObj.getDouble("x").toFloat(),
                        y = eObj.getDouble("y").toFloat(),
                        states = states,
                    )
                }
            }
            MapAtlas(
                baseSvg = atlas.getString("base_svg"),
                entities = entities,
            )
        }

        val themeObj = json.optJSONObject("theme")
        val theme = themeObj?.let { parseTheme(it) }

        val styles = LinkedHashMap<String, NodeStyle>()
        parseStylesInto(json.optJSONObject("styles"), styles)
        parseStylesInto(json.optJSONObject("tilemaps"), styles)

        return Manifest(
            formatVersion = json.getString("format_version"),
            id = json.getString("id"),
            title = json.getString("title"),
            author = json.getString("author"),
            entryScene = json.getString("entry_scene"),
            scenes = json.getJSONArray("scenes").toStringList(),
            assets = assets,
            mapAtlas = mapAtlas,
            theme = theme,
            themeFile = json.optStringOrNull("theme_file"),
            styles = styles,
        )
    }

    private fun parseStylesInto(obj: JSONObject?, out: MutableMap<String, NodeStyle>) {
        if (obj == null) return
        for (styleId in obj.keys()) {
            val sObj = obj.getJSONObject(styleId)
            val paletteObj = sObj.optJSONObject("palette")
            val palette = LinkedHashMap<String, String>()
            if (paletteObj != null) {
                for (pKey in paletteObj.keys()) {
                    palette[pKey] = paletteObj.getString(pKey)
                }
            }
            val regionsObj = sObj.optJSONObject("regions")
            val regions = LinkedHashMap<String, TileRect>()
            if (regionsObj != null) {
                for (rKey in regionsObj.keys()) {
                    val rObj = regionsObj.getJSONObject(rKey)
                    regions[rKey] = TileRect(
                        x = rObj.getInt("x"),
                        y = rObj.getInt("y"),
                        w = rObj.getInt("w"),
                        h = rObj.getInt("h"),
                    )
                }
            }
            out[styleId] = NodeStyle(
                tilemap = sObj.optStringOrNull("tilemap"),
                fontFile = sObj.optStringOrNull("font_file"),
                palette = palette,
                regions = regions,
            )
        }
    }

    internal fun parseTheme(t: JSONObject): BookTheme {
        val paletteObj = t.optJSONObject("palette")
        val palette = LinkedHashMap<String, String>()
        if (paletteObj != null) {
            for (pKey in paletteObj.keys()) {
                palette[pKey] = paletteObj.getString(pKey)
            }
        }
        val tilemapObj = t.optJSONObject("tilemap")
        val tilemap = tilemapObj?.let { tm ->
            val regionsObj = tm.optJSONObject("regions")
            val regions = LinkedHashMap<String, TileRect>()
            if (regionsObj != null) {
                for (rKey in regionsObj.keys()) {
                    val rObj = regionsObj.getJSONObject(rKey)
                    regions[rKey] = TileRect(
                        x = rObj.getInt("x"),
                        y = rObj.getInt("y"),
                        w = rObj.getInt("w"),
                        h = rObj.getInt("h"),
                    )
                }
            }
            ThemeTilemap(
                src = tm.getString("src"),
                regions = regions,
            )
        }
        return BookTheme(
            id = t.getString("id"),
            palette = palette,
            fallbackStyle = t.optStringOrNull("fallback_style"),
            fontFamily = t.optStringOrNull("font_family"),
            fontFile = t.optStringOrNull("font_file"),
            tilemap = tilemap,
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
                    "map_update" -> add(
                        Block.MapUpdate(
                            entityId = b.getString("entity_id"),
                            assetState = b.getString("asset_state"),
                        )
                    )
                }
            }
        }

        val branchesArray = json.optJSONArray("branches")
        val branches = buildList {
            if (branchesArray != null) {
                for (i in 0 until branchesArray.length()) {
                    val br = branchesArray.getJSONObject(i)
                    val slot = when (br.optStringOrNull("slot")?.lowercase()) {
                        "top" -> BranchSlot.TOP
                        "bottom" -> BranchSlot.BOTTOM
                        "split" -> BranchSlot.SPLIT
                        else -> null
                    }
                    add(
                        Branch(
                            label = br.getString("label"),
                            target = br.getString("target"),
                            slot = slot,
                            requireFlags = br.optJSONArray("require_flags").toStringList(),
                            timeGate = parseTimeGate(br.optJSONObject("time_gate")),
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
                    add(
                        Choice(
                            label = c.getString("label"),
                            target = c.getString("target"),
                            requireFlags = c.optJSONArray("require_flags").toStringList(),
                            timeGate = parseTimeGate(c.optJSONObject("time_gate")),
                        )
                    )
                }
            }
        }

        return Scene(
            id = json.getString("id"),
            title = json.getString("title"),
            blocks = blocks,
            next = json.optStringOrNull("next"),
            branches = branches,
            pageStyle = json.optStringOrNull("page_style"),
            mapUpdate = mapUpdate,
            setFlags = json.optJSONArray("set_flags").toStringList(),
            choices = choices,
            isEnding = json.optBoolean("is_ending", false),
            isCover = json.optBoolean("is_cover", false),
        )
    }

    private fun parseTimeGate(tgObj: JSONObject?): TimeGate? = tgObj?.let {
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

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return List(length()) { idx -> getString(idx) }
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null
}
