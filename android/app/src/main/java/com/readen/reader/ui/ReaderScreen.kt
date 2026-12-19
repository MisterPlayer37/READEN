package com.readen.reader.ui

import android.graphics.Color as AndroidColor
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.readen.reader.data.LoadedBook
import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode
import com.readen.reader.model.Block
import com.readen.reader.model.BookTheme
import com.readen.reader.model.Branch
import com.readen.reader.model.BranchSlot
import com.readen.reader.model.MapAtlas
import com.readen.reader.model.MapUpdate
import com.readen.reader.model.Scene
import com.readen.reader.state.ReaderState
import java.io.File

private data class ResolvedPalette(
    val background: Color,
    val text: Color,
    val accent: Color,
)

private fun parseColorOr(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(AndroidColor.parseColor(hex)) }.getOrElse { fallback }
}

private fun resolvePalette(theme: BookTheme?): ResolvedPalette = ResolvedPalette(
    background = parseColorOr(theme?.palette?.get("background"), Color(0xFFFAF8F5)),
    text = parseColorOr(theme?.palette?.get("text"), Color(0xFF1A1A1A)),
    accent = parseColorOr(theme?.palette?.get("accent"), Color(0xFF8A4B38)),
)

private val BlueZoneBg = Color(0xFFE3F2FD)
private val BlueZoneBorder = Color(0xFF1565C0)
private val PinkActionBg = Color(0xFFFCE4EC)
private val PinkActionFg = Color(0xFFAD1457)

@Composable
fun ReaderScreen(
    book: LoadedBook?,
    state: ReaderState?,
    activeMap: MapUpdate?,
    errorMessage: String?,
    audioController: AudioPlayerController,
    onImportClick: () -> Unit,
    onToggleFreeMode: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: (String) -> Unit,
    onSelectBranch: (Branch) -> Unit,
    onRestart: () -> Unit,
) {
    var showAtlas by remember { mutableStateOf(false) }
    val palette = remember(book?.manifest?.theme) { resolvePalette(book?.manifest?.theme) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background,
        contentColor = palette.text,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal top bar with pink top-corner actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = book?.manifest?.title ?: "READEN",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.text,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (book != null && state != null) {
                        FilterChip(
                            selected = state.freeMode,
                            onClick = { onToggleFreeMode(!state.freeMode) },
                            label = { Text("Free", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.accent.copy(alpha = 0.16f),
                                selectedLabelColor = palette.accent,
                            ),
                        )

                        val hasMap = book.manifest.mapAtlas != null || activeMap != null
                        if (hasMap) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = PinkActionBg,
                                modifier = Modifier.clickable { showAtlas = true },
                            ) {
                                Text(
                                    text = "Atlas",
                                    color = PinkActionFg,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PinkActionBg,
                        modifier = Modifier.clickable(onClick = onImportClick),
                    ) {
                        Text(
                            text = "Import",
                            color = PinkActionFg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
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
                EmptyBookView(textColor = palette.text, onImportClick = onImportClick)
            } else {
                val scene = book.scenesById[state.currentSceneId]
                if (scene == null) {
                    EmptyBookView(textColor = palette.text, onImportClick = onImportClick)
                } else {
                    NodeReaderBody(
                        book = book,
                        scene = scene,
                        state = state,
                        palette = palette,
                        audioController = audioController,
                        onBack = onBack,
                        onNext = onNext,
                        onSelectBranch = onSelectBranch,
                        onRestart = onRestart,
                    )
                }
            }
        }

        if (showAtlas && book != null && state != null) {
            LivingAtlasOverlay(
                book = book,
                activeMap = activeMap,
                entityStates = state.entityStates,
                onClose = { showAtlas = false },
            )
        }
    }
}

@Composable
private fun NodeReaderBody(
    book: LoadedBook,
    scene: Scene,
    state: ReaderState,
    palette: ResolvedPalette,
    audioController: AudioPlayerController,
    onBack: () -> Unit,
    onNext: (String) -> Unit,
    onSelectBranch: (Branch) -> Unit,
    onRestart: () -> Unit,
) {
    val branches = remember(scene) {
        if (scene.branches.isNotEmpty()) {
            scene.branches
        } else {
            scene.choices.map {
                Branch(
                    label = it.label,
                    target = it.target,
                    slot = null,
                    requireFlags = it.requireFlags,
                    timeGate = it.timeGate,
                )
            }
        }
    }

    val topBranch = remember(branches) {
        branches.firstOrNull { it.slot == BranchSlot.TOP }
            ?: branches.firstOrNull()
    }
    val bottomBranch = remember(branches, topBranch) {
        if (branches.size == 2) {
            branches.firstOrNull { it.slot == BranchSlot.BOTTOM }
                ?: branches.firstOrNull { it != topBranch }
        } else {
            null
        }
    }
    val extraBranches = remember(branches, topBranch, bottomBranch) {
        if (branches.size > 2) {
            branches.filter { it != topBranch }
        } else {
            emptyList()
        }
    }

    val canGoBack = state.historyStack.size > 1
    val nextTarget = scene.next

    Column(modifier = Modifier.fillMaxSize()) {
        // Top blue branch zone
        if (topBranch != null) {
            BranchZoneBar(
                branch = topBranch,
                flags = state.flags,
                freeMode = state.freeMode,
                onClick = { onSelectBranch(topBranch) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        // Center reading area flanked by Left (Back) and Right (Next) edge touch zones
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val usePageHighlight = !scene.pageStyle.isNullOrBlank()
            val contentModifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())

            Column(
                modifier = contentModifier,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (usePageHighlight) palette.accent else palette.text,
                )

                val bodyWrapper: @Composable (@Composable () -> Unit) -> Unit = { inner ->
                    if (usePageHighlight) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.accent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                inner()
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            inner()
                        }
                    }
                }

                bodyWrapper {
                    for (block in scene.blocks) {
                        when (block) {
                            is Block.Text -> {
                                Text(
                                    text = block.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = 25.sp,
                                    color = palette.text,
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
                            is Block.MapUpdate -> {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = palette.accent.copy(alpha = 0.12f),
                                ) {
                                    Text(
                                        text = "Atlas atualizado",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = palette.accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (extraBranches.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (branch in extraBranches) {
                            BranchZoneBar(
                                branch = branch,
                                flags = state.flags,
                                freeMode = state.freeMode,
                                onClick = { onSelectBranch(branch) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                if (scene.isEnding) {
                    EndingCard(accent = palette.accent, onRestart = onRestart)
                }
            }

            // Left edge zone: linear back
            if (canGoBack) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(38.dp)
                        .fillMaxHeight(0.75f)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "‹",
                        fontSize = 26.sp,
                        color = palette.text.copy(alpha = 0.35f),
                    )
                }
            }

            // Right edge zone: linear forward (next)
            if (nextTarget != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(38.dp)
                        .fillMaxHeight(0.75f)
                        .clickable { onNext(nextTarget) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "›",
                        fontSize = 26.sp,
                        color = palette.text.copy(alpha = 0.35f),
                    )
                }
            }
        }

        // Bottom blue branch zone
        if (bottomBranch != null) {
            BranchZoneBar(
                branch = bottomBranch,
                flags = state.flags,
                freeMode = state.freeMode,
                onClick = { onSelectBranch(bottomBranch) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun BranchZoneBar(
    branch: Branch,
    flags: Set<String>,
    freeMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val missingFlags = branch.requireFlags.filterNot { flags.contains(it) }
    val timeLocked = branch.timeGate != null && !(freeMode && branch.timeGate.freeModeAllowed)
    val locked = missingFlags.isNotEmpty() || timeLocked

    val lockReason = buildList {
        if (missingFlags.isNotEmpty()) {
            add("Requer: ${missingFlags.joinToString(", ")}")
        }
        if (timeLocked && branch.timeGate != null) {
            val detail = branch.timeGate.after ?: branch.timeGate.mode.name.lowercase()
            add("Tempo ($detail) — ative Free Mode")
        }
    }.joinToString(" • ")

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (locked) BlueZoneBg.copy(alpha = 0.45f) else BlueZoneBg,
        border = BorderStroke(
            1.dp,
            if (locked) BlueZoneBorder.copy(alpha = 0.35f) else BlueZoneBorder,
        ),
        modifier = modifier.then(
            if (!locked) Modifier.clickable(onClick = onClick) else Modifier
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(
                text = branch.label,
                color = if (locked) BlueZoneBorder.copy(alpha = 0.55f) else BlueZoneBorder,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
            )
            if (locked && lockReason.isNotEmpty()) {
                Text(
                    text = lockReason,
                    color = BlueZoneBorder.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun EmptyBookView(textColor: Color, onImportClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Import a .readen package to begin reading.",
            style = MaterialTheme.typography.bodyLarge,
            color = textColor,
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
private fun EndingCard(accent: Color, onRestart: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = accent.copy(alpha = 0.12f),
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
            Button(
                onClick = onRestart,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
            ) {
                Text("Restart Story")
            }
        }
    }
}

@Composable
private fun LivingAtlasOverlay(
    book: LoadedBook,
    activeMap: MapUpdate?,
    entityStates: Map<String, String>,
    onClose: () -> Unit,
) {
    val htmlContent = remember(book.manifest.mapAtlas, activeMap, entityStates) {
        buildAtlasHtml(book.rootDir, book.manifest.mapAtlas, activeMap, entityStates)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF1A1D24),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = activeMap?.location ?: "${book.manifest.title} — Atlas",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PinkActionBg,
                    modifier = Modifier.clickable(onClick = onClose),
                ) {
                    Text(
                        text = "Close",
                        color = PinkActionFg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }

            if (htmlContent != null) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setBackgroundColor(0xFF1A1D24.toInt())
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(
                            "file://${book.rootDir.absolutePath}/",
                            htmlContent,
                            "text/html",
                            "utf-8",
                            null,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No map atlas available.",
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

private fun stripSvgWrapper(rawSvg: String): String {
    val trimmed = rawSvg.trim().replace(Regex("^<\\?xml[^>]*\\?>\\s*"), "")
    return trimmed
}

private fun buildAtlasHtml(
    bookRoot: File,
    atlas: MapAtlas?,
    activeMap: MapUpdate?,
    entityStates: Map<String, String>,
): String? {
    if (atlas != null) {
        val baseFile = File(bookRoot, atlas.baseSvg)
        if (!baseFile.isFile) return null
        val baseSvg = stripSvgWrapper(baseFile.readText())

        val entityLayers = buildString {
            for ((entityId, entity) in atlas.entities) {
                val activeState = entityStates[entityId] ?: entity.states.keys.firstOrNull() ?: continue
                val relPath = entity.states[activeState] ?: continue
                val entityFile = File(bookRoot, relPath)
                if (!entityFile.isFile) continue
                val entitySvg = stripSvgWrapper(entityFile.readText())
                val x = entity.x - 20f
                val y = entity.y - 20f
                append("""<svg x="$x" y="$y" width="40" height="40" overflow="visible">$entitySvg</svg>""")
            }
        }

        val combined = if (baseSvg.contains("</svg>")) {
            baseSvg.replace("</svg>", "$entityLayers</svg>")
        } else {
            baseSvg
        }

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes" />
              <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #1a1d24; display: flex; align-items: center; justify-content: center; }
                svg { width: 100%; height: 100%; max-width: 100vw; max-height: 100vh; }
              </style>
            </head>
            <body>$combined</body>
            </html>
        """.trimIndent()
    }

    if (activeMap != null) {
        val mapFile = File(bookRoot, activeMap.mapId)
        if (!mapFile.isFile) return null
        val svg = stripSvgWrapper(mapFile.readText())
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes" />
              <style>
                html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #1a1d24; display: flex; align-items: center; justify-content: center; }
                svg { width: 100%; height: 100%; }
              </style>
            </head>
            <body>$svg</body>
            </html>
        """.trimIndent()
    }

    return null
}
