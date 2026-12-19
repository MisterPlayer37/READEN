package com.readen.reader.ui

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.readen.reader.data.LoadedBook
import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode
import com.readen.reader.model.Block
import com.readen.reader.model.Choice
import com.readen.reader.model.MapUpdate
import com.readen.reader.state.ReaderState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: LoadedBook?,
    state: ReaderState?,
    activeMap: MapUpdate?,
    errorMessage: String?,
    audioController: AudioPlayerController,
    onImportClick: () -> Unit,
    onToggleFreeMode: (Boolean) -> Unit,
    onSelectChoice: (Choice) -> Unit,
    onRestart: () -> Unit,
) {
    var showMap by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = book?.manifest?.title ?: "READEN",
                        maxLines = 1,
                    )
                },
                actions = {
                    if (book != null && state != null) {
                        if (activeMap != null) {
                            TextButton(onClick = { showMap = true }) {
                                Text("Map")
                            }
                        }
                        FilterChip(
                            selected = state.freeMode,
                            onClick = { onToggleFreeMode(!state.freeMode) },
                            label = { Text("Free Mode") },
                            modifier = Modifier.padding(end = 4.dp),
                        )
                    }
                    TextButton(onClick = onImportClick) {
                        Text("Import")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
        ) {
            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (book == null || state == null) {
                EmptyBookView(onImportClick = onImportClick)
            } else {
                val scene = book.scenesById[state.currentSceneId]
                if (scene == null) {
                    EmptyBookView(onImportClick = onImportClick)
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = scene.title,
                            style = MaterialTheme.typography.headlineSmall,
                        )

                        for (block in scene.blocks) {
                            when (block) {
                                is Block.Text -> {
                                    Text(
                                        text = block.text,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                                is Block.Audio -> {
                                    AudioCueCard(
                                        cue = block.cue,
                                        bookRoot = book.rootDir,
                                        isPlaying = audioController.playingSrc == block.cue.src,
                                        onTogglePlay = {
                                            audioController.toggle(
                                                file = File(book.rootDir, block.cue.src),
                                                src = block.cue.src,
                                                looping = block.cue.mode == AudioMode.AMBIENT,
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider()

                        if (scene.isEnding) {
                            EndingCard(onRestart = onRestart)
                        }

                        if (scene.choices.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (choice in scene.choices) {
                                    ChoiceRow(
                                        choice = choice,
                                        flags = state.flags,
                                        freeMode = state.freeMode,
                                        onClick = { onSelectChoice(choice) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMap && book != null && activeMap != null) {
        MapDialog(
            mapUpdate = activeMap,
            bookRoot = book.rootDir,
            onDismiss = { showMap = false },
        )
    }
}

@Composable
private fun EmptyBookView(onImportClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Import a .readen package to begin reading.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onImportClick) {
            Text("Import .readen")
        }
    }
}

@Composable
private fun AudioCueCard(
    cue: AudioCue,
    bookRoot: File,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
) {
    var showTranscript by remember(cue.src) { mutableStateOf(true) }
    val exists = remember(cue.src, bookRoot) { File(bookRoot, cue.src).isFile }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Audio (${cue.mode.name.lowercase()})",
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!cue.transcript.isNullOrBlank()) {
                        TextButton(onClick = { showTranscript = !showTranscript }) {
                            Text(if (showTranscript) "Hide text" else "Transcript")
                        }
                    }
                    OutlinedButton(
                        onClick = onTogglePlay,
                        enabled = exists,
                    ) {
                        Text(if (isPlaying) "Pause" else "Play")
                    }
                }
            }
            if (showTranscript && !cue.transcript.isNullOrBlank()) {
                Text(
                    text = cue.transcript,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    choice: Choice,
    flags: Set<String>,
    freeMode: Boolean,
    onClick: () -> Unit,
) {
    val missingFlags = choice.requireFlags.filterNot { flags.contains(it) }
    val timeLocked = choice.timeGate != null && !(freeMode && choice.timeGate.freeModeAllowed)
    val locked = missingFlags.isNotEmpty() || timeLocked

    val lockReason = buildList {
        if (missingFlags.isNotEmpty()) {
            add("Requires: ${missingFlags.joinToString(", ")}")
        }
        if (timeLocked && choice.timeGate != null) {
            val detail = choice.timeGate.after ?: choice.timeGate.mode.name.lowercase()
            add("Time gate ($detail) — enable Free Mode to bypass")
        }
    }.joinToString(" • ")

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = onClick,
            enabled = !locked,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = choice.label)
        }
        if (locked && lockReason.isNotEmpty()) {
            Text(
                text = lockReason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun EndingCard(onRestart: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Fim da leitura",
                style = MaterialTheme.typography.titleMedium,
            )
            Button(onClick = onRestart) {
                Text("Restart Story")
            }
        }
    }
}

@Composable
private fun MapDialog(
    mapUpdate: MapUpdate,
    bookRoot: File,
    onDismiss: () -> Unit,
) {
    val svgContent = remember(mapUpdate.mapId, bookRoot) {
        val file = File(bookRoot, mapUpdate.mapId)
        if (file.isFile) file.readText() else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(mapUpdate.location) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Layer: ${mapUpdate.stateLayer}",
                    style = MaterialTheme.typography.labelMedium,
                )
                if (svgContent != null) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.builtInZoomControls = false
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(
                                null,
                                svgContent,
                                "image/svg+xml",
                                "utf-8",
                                null,
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                    )
                } else {
                    Text("Map asset not found: ${mapUpdate.mapId}")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}
