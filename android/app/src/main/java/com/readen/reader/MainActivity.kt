package com.readen.reader

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.readen.reader.data.InlineTagParser
import com.readen.reader.data.LibraryEntry
import com.readen.reader.data.LibraryStore
import com.readen.reader.data.LoadedBook
import com.readen.reader.data.LoadedCustomTheme
import com.readen.reader.data.ReadenPackageReader
import com.readen.reader.data.ThemeStore
import com.readen.reader.model.Block
import com.readen.reader.model.MapUpdate
import com.readen.reader.state.ReaderNavigation
import com.readen.reader.state.ReaderPrefs
import com.readen.reader.state.ReaderState
import com.readen.reader.state.ReaderStateStore
import com.readen.reader.state.SceneChunker
import com.readen.reader.ui.AudioPlayerController
import com.readen.reader.ui.ReaderScreen
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var stateStore: ReaderStateStore
    private lateinit var libraryStore: LibraryStore
    private lateinit var themeStore: ThemeStore
    private var latestBook: LoadedBook? = null
    private var latestState: ReaderState? = null
    private var latestPrefs: ReaderPrefs = ReaderPrefs()
    private var pendingViewUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        stateStore = ReaderStateStore(applicationContext)
        libraryStore = LibraryStore(applicationContext)
        themeStore = ThemeStore(applicationContext)
        latestPrefs = stateStore.loadPrefs()

        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            pendingViewUri = intent.data
        }

        setContent {
            MaterialTheme {
                var book by remember { mutableStateOf<LoadedBook?>(null) }
                var state by remember { mutableStateOf<ReaderState?>(null) }
                var prefs by remember { mutableStateOf(latestPrefs) }
                var activeCustomTheme by remember {
                    mutableStateOf<LoadedCustomTheme?>(themeStore.loadTheme(latestPrefs.activeCustomThemeId))
                }
                var libraryEntries by remember { mutableStateOf(libraryStore.listEntries()) }
                var activeMap by remember { mutableStateOf<MapUpdate?>(null) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                val audioController = remember { AudioPlayerController() }

                DisposableEffect(Unit) {
                    onDispose { audioController.stop() }
                }

                fun syncRefs(b: LoadedBook?, s: ReaderState?, p: ReaderPrefs) {
                    latestBook = b
                    latestState = s
                    latestPrefs = p
                }

                fun enterScene(
                    loaded: LoadedBook,
                    targetId: String,
                    current: ReaderState,
                    pushHistory: Boolean,
                    chunkIndex: Int = 0,
                ): ReaderState {
                    val scene = loaded.scenesById[targetId] ?: return current
                    audioController.stop()
                    scene.mapUpdate?.let { activeMap = it }

                    val nextEntityStates = current.entityStates.toMutableMap()
                    for (block in scene.blocks) {
                        when (block) {
                            is Block.MapUpdate -> nextEntityStates[block.entityId] = block.assetState
                            is Block.Text -> {
                                for ((entityId, assetState) in InlineTagParser.parse(block.text).mapUpdates) {
                                    nextEntityStates[entityId] = assetState
                                }
                            }
                            is Block.Audio -> {}
                        }
                    }

                    val isTrunkNode = ReaderNavigation.isTrunkNode(scene.id, loaded.scenesById, loaded.toc)
                    val clampedChunk = chunkIndex.coerceAtLeast(0)

                    val prevChunksAligned = if (current.historyChunks.size == current.historyStack.size) {
                        current.historyChunks
                    } else {
                        List(current.historyStack.size) { idx ->
                            if (idx == current.historyStack.lastIndex) current.currentChunkIndex else -1
                        }
                    }

                    val (nextHistory, nextHistoryChunks) = if (pushHistory) {
                        val updatedTopChunks = prevChunksAligned.toMutableList().apply {
                            if (isNotEmpty()) this[lastIndex] = current.currentChunkIndex
                        }
                        if (isTrunkNode) {
                            val trunk = ReaderNavigation.alignHistoryForTarget(
                                targetId = scene.id,
                                currentHistory = current.historyStack,
                                entrySceneId = loaded.manifest.entryScene,
                                scenesById = loaded.scenesById,
                                toc = loaded.toc,
                            )
                            val trunkChunks = List(trunk.size) { idx ->
                                if (idx == trunk.lastIndex) clampedChunk else -1
                            }
                            trunk to trunkChunks
                        } else if (current.historyStack.lastOrNull() == scene.id) {
                            current.historyStack to updatedTopChunks
                        } else {
                            (current.historyStack + scene.id) to (updatedTopChunks + clampedChunk)
                        }
                    } else {
                        current.historyStack to prevChunksAligned
                    }

                    val (syncedBranchStack, syncedBranchChunks) = when {
                        isTrunkNode -> emptyList<String>() to emptyList<Int>()
                        current.branchStack.contains(scene.id) -> {
                            val keep = current.branchStack.indexOf(scene.id)
                            current.branchStack.take(keep) to current.branchChunkStack.take(keep)
                        }
                        else -> current.branchStack to current.branchChunkStack
                    }

                    val updated = current.copy(
                        currentSceneId = scene.id,
                        currentChunkIndex = clampedChunk,
                        historyStack = nextHistory,
                        historyChunks = nextHistoryChunks,
                        branchStack = syncedBranchStack,
                        branchChunkStack = syncedBranchChunks,
                        visitedScenes = current.visitedScenes + scene.id,
                        flags = current.flags + scene.setFlags,
                        entityStates = nextEntityStates,
                    )
                    stateStore.save(loaded.manifest.id, updated)
                    libraryStore.updateProgress(
                        loaded.manifest.id,
                        scene.id,
                        updated.visitedScenes.size,
                    )
                    libraryEntries = libraryStore.listEntries()
                    syncRefs(loaded, updated, prefs)
                    return updated
                }

                fun applyLoadedBook(loaded: LoadedBook) {
                    errorMessage = null
                    audioController.stop()
                    book = loaded
                    val restored = stateStore.load(loaded.manifest.id, loaded.manifest.entryScene)
                    val validSceneId = if (loaded.scenesById.containsKey(restored.currentSceneId)) {
                        restored.currentSceneId
                    } else {
                        loaded.manifest.entryScene
                    }
                    activeMap = loaded.scenesById[validSceneId]?.mapUpdate
                        ?: loaded.scenesById[loaded.manifest.entryScene]?.mapUpdate
                    val restoredChunk = if (validSceneId == restored.currentSceneId) restored.currentChunkIndex else 0
                    state = enterScene(loaded, validSceneId, restored, pushHistory = false, chunkIndex = restoredChunk)
                }

                fun openBook(uri: Uri) {
                    runCatching {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { stream ->
                            libraryStore.importFromStream(stream)
                        } ?: error("Unable to open selected file")
                    }.onSuccess { loaded ->
                        stateStore.saveLastBookUri(loaded.manifest.id)
                        libraryEntries = libraryStore.listEntries()
                        applyLoadedBook(loaded)
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Failed to load .readen package"
                    }
                }

                fun openLibraryEntry(entry: LibraryEntry) {
                    runCatching {
                        val file = File(entry.archivePath)
                        require(file.isFile) { "Arquivo não encontrado: ${entry.title}" }
                        file.inputStream().use { stream ->
                            ReadenPackageReader.loadFromStream(applicationContext, stream)
                        }
                    }.onSuccess { loaded ->
                        stateStore.saveLastBookUri(loaded.manifest.id)
                        applyLoadedBook(loaded)
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Erro ao abrir livro"
                    }
                }

                fun importThemeUri(uri: Uri) {
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { stream ->
                            themeStore.importFromStream(stream)
                        } ?: error("Unable to open selected .readentheme")
                    }.onSuccess { loadedTheme ->
                        errorMessage = null
                        activeCustomTheme = loadedTheme
                        val updatedPrefs = prefs.copy(
                            themeMode = "custom",
                            activeCustomThemeId = loadedTheme.theme.id,
                        )
                        prefs = updatedPrefs
                        stateStore.savePrefs(updatedPrefs)
                        syncRefs(book, state, updatedPrefs)
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Failed to load .readentheme package"
                    }
                }

                fun openIncomingUri(uri: Uri) {
                    val isThemeZip = runCatching {
                        var hasManifest = false
                        var hasTheme = false
                        contentResolver.openInputStream(uri)?.use { stream ->
                            java.util.zip.ZipInputStream(stream.buffered()).use { zip ->
                                var entry = zip.nextEntry
                                while (entry != null) {
                                    val name = entry.name.trimStart('/')
                                    if (name == "manifest.json") hasManifest = true
                                    if (name == "theme.json") hasTheme = true
                                    zip.closeEntry()
                                    entry = zip.nextEntry
                                }
                            }
                        }
                        !hasManifest && hasTheme
                    }.getOrDefault(false)

                    if (isThemeZip) {
                        importThemeUri(uri)
                    } else {
                        openBook(uri)
                    }
                }

                LaunchedEffect(pendingViewUri) {
                    val uri = pendingViewUri
                    if (uri != null) {
                        pendingViewUri = null
                        openIncomingUri(uri)
                    }
                }

                LaunchedEffect(Unit) {
                    if (pendingViewUri == null) {
                        val cached = ReadenPackageReader.loadFromCache(applicationContext)
                        if (cached != null) {
                            applyLoadedBook(cached)
                        }
                    }
                }

                val openDocLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        openBook(uri)
                    }
                }

                val openThemeLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        importThemeUri(uri)
                    }
                }

                val appVersion = remember {
                    runCatching {
                        packageManager.getPackageInfo(packageName, 0).versionName ?: BuildConfig.VERSION_NAME
                    }.getOrDefault(BuildConfig.VERSION_NAME)
                }

                ReaderScreen(
                    book = book,
                    state = state,
                    prefs = prefs,
                    activeCustomTheme = activeCustomTheme,
                    libraryEntries = libraryEntries,
                    activeMap = activeMap,
                    errorMessage = errorMessage,
                    appVersion = appVersion,
                    audioController = audioController,
                    isThemeInstalled = { id -> themeStore.loadTheme(id) != null },
                    onImportBookBytes = { bytes ->
                        val loaded = java.io.ByteArrayInputStream(bytes).use { stream ->
                            libraryStore.importFromStream(stream)
                        }
                        stateStore.saveLastBookUri(loaded.manifest.id)
                        libraryEntries = libraryStore.listEntries()
                        applyLoadedBook(loaded)
                    },
                    onImportThemeBytes = { bytes ->
                        val loadedTheme = java.io.ByteArrayInputStream(bytes).use { stream ->
                            themeStore.importFromStream(stream)
                        }
                        errorMessage = null
                        activeCustomTheme = loadedTheme
                        val updatedPrefs = prefs.copy(
                            themeMode = "custom",
                            activeCustomThemeId = loadedTheme.theme.id,
                        )
                        prefs = updatedPrefs
                        stateStore.savePrefs(updatedPrefs)
                        syncRefs(book, state, updatedPrefs)
                    },
                    onImportClick = {
                        openDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onImportThemeClick = {
                        openThemeLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onOpenLibraryEntry = { entry -> openLibraryEntry(entry) },
                    onRemoveLibraryEntry = { entry ->
                        libraryStore.remove(entry.id)
                        stateStore.clear(entry.id)
                        libraryEntries = libraryStore.listEntries()
                    },
                    onExitBook = {
                        audioController.stop()
                        stateStore.saveLastBookUri(null)
                        ReadenPackageReader.clearCache(applicationContext)
                        book = null
                        state = null
                        activeMap = null
                        errorMessage = null
                        libraryEntries = libraryStore.listEntries()
                        syncRefs(null, null, prefs)
                    },
                    onUpdatePrefs = { updated ->
                        prefs = updated
                        stateStore.savePrefs(updated)
                        syncRefs(book, state, updated)
                    },
                    onToggleFreeMode = { enabled ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        val updated = s.copy(freeMode = enabled)
                        state = updated
                        stateStore.save(b.manifest.id, updated)
                        syncRefs(b, updated, prefs)
                    },
                    onChunkChange = { chunkIdx ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        if (s.currentChunkIndex != chunkIdx) {
                            val updated = s.copy(currentChunkIndex = chunkIdx.coerceAtLeast(0))
                            state = updated
                            stateStore.save(b.manifest.id, updated)
                            syncRefs(b, updated, prefs)
                        }
                    },
                    onBack = {
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        val (prevId, nextState) = ReaderNavigation.stepBack(s) ?: return@ReaderScreen
                        val prevScene = b.scenesById[prevId]
                        val targetChunk = if (!prefs.continuousScroll) {
                            if (nextState.currentChunkIndex >= 0) {
                                nextState.currentChunkIndex
                            } else if (prevScene != null) {
                                (SceneChunker.partition(prevScene).size - 1).coerceAtLeast(0)
                            } else {
                                0
                            }
                        } else {
                            0
                        }
                        state = enterScene(b, prevId, nextState, pushHistory = false, chunkIndex = targetChunk)
                    },
                    onNext = { targetId ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        state = enterScene(b, targetId, s, pushHistory = true, chunkIndex = 0)
                    },
                    onSelectBranch = { branch ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        val pushed = s.copy(
                            branchStack = s.branchStack + s.currentSceneId,
                            branchChunkStack = s.branchChunkStack + s.currentChunkIndex,
                        )
                        state = enterScene(b, branch.target, pushed, pushHistory = true, chunkIndex = 0)
                    },
                    onReturnToTrunk = {
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        val (originId, nextState) = ReaderNavigation.returnToTrunk(
                            state = s,
                            entrySceneId = b.manifest.entryScene,
                            scenesById = b.scenesById,
                            toc = b.toc,
                        ) ?: return@ReaderScreen
                        state = enterScene(
                            b,
                            originId,
                            nextState,
                            pushHistory = false,
                            chunkIndex = nextState.currentChunkIndex.coerceAtLeast(0),
                        )
                    },
                    onJumpToScene = { targetId ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        state = enterScene(b, targetId, s, pushHistory = true)
                    },
                    onRestart = {
                        val b = book ?: return@ReaderScreen
                        stateStore.clear(b.manifest.id)
                        val fresh = ReaderState(
                            currentSceneId = b.manifest.entryScene,
                            historyStack = listOf(b.manifest.entryScene),
                            branchStack = emptyList(),
                            visitedScenes = emptySet(),
                            flags = emptySet(),
                            entityStates = emptyMap(),
                            freeMode = state?.freeMode ?: false,
                        )
                        activeMap = b.scenesById[b.manifest.entryScene]?.mapUpdate
                        state = enterScene(b, b.manifest.entryScene, fresh, pushHistory = false)
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            pendingViewUri = intent.data
        }
    }

    override fun onPause() {
        persistNow()
        super.onPause()
    }

    override fun onStop() {
        persistNow()
        super.onStop()
    }

    private fun persistNow() {
        if (!::stateStore.isInitialized) return
        stateStore.savePrefs(latestPrefs)
        val b = latestBook
        val s = latestState
        if (b != null && s != null) {
            stateStore.save(b.manifest.id, s)
        }
    }
}
