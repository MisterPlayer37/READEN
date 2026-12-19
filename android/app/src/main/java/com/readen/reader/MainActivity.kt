package com.readen.reader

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.readen.reader.data.LoadedBook
import com.readen.reader.data.ReadenPackageReader
import com.readen.reader.model.Block
import com.readen.reader.model.MapUpdate
import com.readen.reader.state.ReaderState
import com.readen.reader.state.ReaderStateStore
import com.readen.reader.ui.AudioPlayerController
import com.readen.reader.ui.ReaderScreen

class MainActivity : ComponentActivity() {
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

        val stateStore = ReaderStateStore(applicationContext)

        setContent {
            MaterialTheme {
                var book by remember { mutableStateOf<LoadedBook?>(null) }
                var state by remember { mutableStateOf<ReaderState?>(null) }
                var prefs by remember { mutableStateOf(stateStore.loadPrefs()) }
                var activeMap by remember { mutableStateOf<MapUpdate?>(null) }
                var errorMessage by remember { mutableStateOf<String?>(null) }
                val audioController = remember { AudioPlayerController() }

                DisposableEffect(Unit) {
                    onDispose { audioController.stop() }
                }

                fun enterScene(
                    loaded: LoadedBook,
                    targetId: String,
                    current: ReaderState,
                    pushHistory: Boolean,
                ): ReaderState {
                    val scene = loaded.scenesById[targetId] ?: return current
                    audioController.stop()
                    scene.mapUpdate?.let { activeMap = it }

                    val nextEntityStates = current.entityStates.toMutableMap()
                    for (block in scene.blocks) {
                        if (block is Block.MapUpdate) {
                            nextEntityStates[block.entityId] = block.assetState
                        }
                    }

                    val nextHistory = if (pushHistory) {
                        if (current.historyStack.lastOrNull() == scene.id) {
                            current.historyStack
                        } else {
                            current.historyStack + scene.id
                        }
                    } else {
                        current.historyStack
                    }

                    val updated = current.copy(
                        currentSceneId = scene.id,
                        historyStack = nextHistory,
                        visitedScenes = current.visitedScenes + scene.id,
                        flags = current.flags + scene.setFlags,
                        entityStates = nextEntityStates,
                    )
                    stateStore.save(loaded.manifest.id, updated)
                    return updated
                }

                fun openBook(uri: Uri) {
                    runCatching {
                        contentResolver.openInputStream(uri)?.use { stream ->
                            ReadenPackageReader.loadFromStream(applicationContext, stream)
                        } ?: error("Unable to open selected file")
                    }.onSuccess { loaded ->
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
                        state = enterScene(loaded, validSceneId, restored, pushHistory = false)
                    }.onFailure { err ->
                        errorMessage = err.message ?: "Failed to load .readen package"
                    }
                }

                val openDocLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        openBook(uri)
                    }
                }

                ReaderScreen(
                    book = book,
                    state = state,
                    prefs = prefs,
                    activeMap = activeMap,
                    errorMessage = errorMessage,
                    audioController = audioController,
                    onImportClick = {
                        openDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    },
                    onExitBook = {
                        audioController.stop()
                        book = null
                        state = null
                        activeMap = null
                        errorMessage = null
                    },
                    onUpdatePrefs = { updated ->
                        prefs = updated
                        stateStore.savePrefs(updated)
                    },
                    onToggleFreeMode = { enabled ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        val updated = s.copy(freeMode = enabled)
                        state = updated
                        stateStore.save(b.manifest.id, updated)
                    },
                    onBack = {
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        if (s.historyStack.size > 1) {
                            val popped = s.historyStack.dropLast(1)
                            val prevId = popped.last()
                            state = enterScene(
                                b,
                                prevId,
                                s.copy(historyStack = popped),
                                pushHistory = false,
                            )
                        }
                    },
                    onNext = { targetId ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        state = enterScene(b, targetId, s, pushHistory = true)
                    },
                    onSelectBranch = { branch ->
                        val b = book ?: return@ReaderScreen
                        val s = state ?: return@ReaderScreen
                        state = enterScene(b, branch.target, s, pushHistory = true)
                    },
                    onRestart = {
                        val b = book ?: return@ReaderScreen
                        stateStore.clear(b.manifest.id)
                        val fresh = ReaderState(
                            currentSceneId = b.manifest.entryScene,
                            historyStack = listOf(b.manifest.entryScene),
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
}
