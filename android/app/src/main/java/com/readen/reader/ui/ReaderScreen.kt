package com.readen.reader.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.readen.reader.data.LoadedBook
import com.readen.reader.data.ReadenPackageReader
import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode
import com.readen.reader.model.Block
import com.readen.reader.model.BookTheme
import com.readen.reader.model.Branch
import com.readen.reader.model.BranchSlot
import com.readen.reader.model.MapAtlas
import com.readen.reader.model.MapUpdate
import com.readen.reader.model.Scene
import com.readen.reader.state.ReaderPrefs
import com.readen.reader.state.ReaderState
import java.io.File
import kotlin.math.roundToInt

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

private fun resolveFontFamily(key: String): FontFamily = when (key) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

private data class SlicedThemeTiles(
    val background: ImageBitmap? = null,
    val button: ImageBitmap? = null,
    val frame: ImageBitmap? = null,
)

private fun loadSlicedTiles(bookRoot: File?, theme: BookTheme?): SlicedThemeTiles {
    val tm = theme?.tilemap ?: return SlicedThemeTiles()
    if (bookRoot == null) return SlicedThemeTiles()
    val file = ReadenPackageReader.resolveAssetFile(bookRoot, tm.src)
    if (!file.isFile) return SlicedThemeTiles()
    val sheet = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        ?: return SlicedThemeTiles()

    fun slice(name: String): ImageBitmap? {
        val r = tm.regions[name] ?: return null
        if (r.w <= 0 || r.h <= 0) return null
        if (r.x < 0 || r.y < 0 || r.x + r.w > sheet.width || r.y + r.h > sheet.height) return null
        return runCatching { Bitmap.createBitmap(sheet, r.x, r.y, r.w, r.h).asImageBitmap() }.getOrNull()
    }

    return SlicedThemeTiles(
        background = slice("background"),
        button = slice("button"),
        frame = slice("frame"),
    )
}

private val BlueZoneBg = Color(0xFFE3F2FD)
private val BlueZoneBorder = Color(0xFF1565C0)
private val PinkActionBg = Color(0xFFFCE4EC)
private val PinkActionFg = Color(0xFFAD1457)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: LoadedBook?,
    state: ReaderState?,
    prefs: ReaderPrefs,
    activeMap: MapUpdate?,
    errorMessage: String?,
    audioController: AudioPlayerController,
    onImportClick: () -> Unit,
    onExitBook: () -> Unit,
    onUpdatePrefs: (ReaderPrefs) -> Unit,
    onToggleFreeMode: (Boolean) -> Unit,
    onBack: () -> Unit,
    onNext: (String) -> Unit,
    onSelectBranch: (Branch) -> Unit,
    onRestart: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    var showAtlas by remember { mutableStateOf(false) }
    val palette = remember(book?.manifest?.theme) { resolvePalette(book?.manifest?.theme) }
    val tiles = remember(book?.rootDir, book?.manifest?.theme) {
        loadSlicedTiles(book?.rootDir, book?.manifest?.theme)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.background,
        contentColor = palette.text,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (tiles.background != null) {
                Image(
                    bitmap = tiles.background,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.35f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (book == null || state == null) {
                EmptyBookView(
                    textColor = palette.text,
                    errorMessage = errorMessage,
                    onImportClick = onImportClick,
                )
            } else {
                val scene = book.scenesById[state.currentSceneId]
                if (scene == null) {
                    EmptyBookView(
                        textColor = palette.text,
                        errorMessage = errorMessage,
                        onImportClick = onImportClick,
                    )
                } else {
                    NodeReaderBody(
                        book = book,
                        scene = scene,
                        state = state,
                        prefs = prefs,
                        palette = palette,
                        tiles = tiles,
                        errorMessage = errorMessage,
                        audioController = audioController,
                        onOpenMenu = { showMenu = true },
                        onBack = onBack,
                        onNext = onNext,
                        onSelectBranch = onSelectBranch,
                        onRestart = onRestart,
                    )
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

        if (showMenu) {
            ModalBottomSheet(
                onDismissRequest = { showMenu = false },
            ) {
                ReaderMenuSheet(
                    book = book,
                    state = state,
                    prefs = prefs,
                    activeMap = activeMap,
                    onUpdatePrefs = onUpdatePrefs,
                    onToggleFreeMode = onToggleFreeMode,
                    onOpenAtlas = {
                        showMenu = false
                        showAtlas = true
                    },
                    onImportClick = {
                        showMenu = false
                        onImportClick()
                    },
                    onExitBook = {
                        showMenu = false
                        onExitBook()
                    },
                )
            }
        }
    }
}

@Composable
private fun ReaderMenuSheet(
    book: LoadedBook?,
    state: ReaderState?,
    prefs: ReaderPrefs,
    activeMap: MapUpdate?,
    onUpdatePrefs: (ReaderPrefs) -> Unit,
    onToggleFreeMode: (Boolean) -> Unit,
    onOpenAtlas: () -> Unit,
    onImportClick: () -> Unit,
    onExitBook: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = book?.manifest?.title ?: "READEN",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        // Font size
        Column {
            Text(
                text = "Font Size: ${prefs.fontSizeSp.roundToInt()} sp",
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = prefs.fontSizeSp,
                onValueChange = { onUpdatePrefs(prefs.copy(fontSizeSp = it)) },
                valueRange = 14f..26f,
                steps = 11,
            )
        }

        // Font family
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Font Family",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("sans" to "Sans", "serif" to "Serif", "mono" to "Mono").forEach { (key, label) ->
                    FilterChip(
                        selected = prefs.fontFamily == key,
                        onClick = { onUpdatePrefs(prefs.copy(fontFamily = key)) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // Text alignment
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Alignment",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !prefs.justifyText,
                    onClick = { onUpdatePrefs(prefs.copy(justifyText = false)) },
                    label = { Text("Start") },
                )
                FilterChip(
                    selected = prefs.justifyText,
                    onClick = { onUpdatePrefs(prefs.copy(justifyText = true)) },
                    label = { Text("Justify") },
                )
            }
        }

        if (book != null && state != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Free Mode (bypass time gates)",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = state.freeMode,
                    onCheckedChange = onToggleFreeMode,
                )
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (book != null && (book.manifest.mapAtlas != null || activeMap != null)) {
                Button(
                    onClick = onOpenAtlas,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Open Atlas")
                }
            }
            OutlinedButton(
                onClick = onImportClick,
                modifier = Modifier.weight(1f),
            ) {
                Text("Import .readen")
            }
        }

        if (book != null) {
            TextButton(
                onClick = onExitBook,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Exit Book", color = PinkActionFg)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun NodeReaderBody(
    book: LoadedBook,
    scene: Scene,
    state: ReaderState,
    prefs: ReaderPrefs,
    palette: ResolvedPalette,
    tiles: SlicedThemeTiles,
    errorMessage: String?,
    audioController: AudioPlayerController,
    onOpenMenu: () -> Unit,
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
    val extraBranches = remember(branches, topBranch) {
        if (branches.size > 2) {
            branches.filter { it != topBranch }
        } else {
            emptyList()
        }
    }

    val canGoBack = state.historyStack.size > 1
    val nextTarget = scene.next
    val scrollState = rememberScrollState()
    var pullDownAccum by remember(scene.id) { mutableFloatStateOf(0f) }

    val nestedScrollConn = remember(scene.id) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (scrollState.value == 0 && available.y > 0f) {
                    pullDownAccum += available.y
                    if (pullDownAccum > 72f) {
                        pullDownAccum = 0f
                        onOpenMenu()
                    }
                } else {
                    pullDownAccum = 0f
                }
                return Offset.Zero
            }
        }
    }

    val cutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val fontFamily = remember(prefs.fontFamily, book.manifest.theme?.fontFamily) {
        val effective = if (prefs.fontFamily == "sans" && book.manifest.theme?.fontFamily != null) {
            book.manifest.theme.fontFamily
        } else {
            prefs.fontFamily
        }
        resolveFontFamily(effective)
    }
    val textAlign = if (prefs.justifyText) TextAlign.Justify else TextAlign.Start

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConn),
    ) {
        // Center reading area
        Column(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(scene.id) {
                    var dragY = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (scrollState.value == 0 && dragAmount > 0f) {
                                dragY += dragAmount
                                if (dragY > 72f) {
                                    dragY = 0f
                                    onOpenMenu()
                                }
                            }
                        },
                    )
                }
                .verticalScroll(scrollState)
                .padding(
                    start = 42.dp,
                    end = 42.dp,
                    top = cutoutTop + if (topBranch != null) 72.dp else 28.dp,
                    bottom = if (bottomBranch != null) 72.dp else 28.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Text(
                text = scene.title,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                color = if (!scene.pageStyle.isNullOrBlank()) palette.accent else palette.text,
            )

            val usePageHighlight = !scene.pageStyle.isNullOrBlank()
            val bodyWrapper: @Composable (@Composable () -> Unit) -> Unit = { inner ->
                if (usePageHighlight) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.accent.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f)),
                    ) {
                        Box {
                            if (tiles.frame != null) {
                                Image(
                                    bitmap = tiles.frame,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.25f,
                                    modifier = Modifier.matchParentSize(),
                                )
                            }
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                inner()
                            }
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
                                fontSize = prefs.fontSizeSp.sp,
                                fontFamily = fontFamily,
                                textAlign = textAlign,
                                lineHeight = (prefs.fontSizeSp * 1.45f).sp,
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
                                        file = ReadenPackageReader.resolveAssetFile(book.rootDir, block.cue.src),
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
                            isTopEdge = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (scene.isEnding) {
                EndingCard(accent = palette.accent, onRestart = onRestart)
            }
        }

        // Top edge blue branch zone (respecting display cutout)
        if (topBranch != null) {
            BranchZoneBar(
                branch = topBranch,
                flags = state.flags,
                freeMode = state.freeMode,
                buttonTile = tiles.button,
                onClick = { onSelectBranch(topBranch) },
                isTopEdge = true,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout),
            )
        }

        // Bottom edge blue branch zone
        if (bottomBranch != null) {
            BranchZoneBar(
                branch = bottomBranch,
                flags = state.flags,
                freeMode = state.freeMode,
                buttonTile = tiles.button,
                onClick = { onSelectBranch(bottomBranch) },
                isTopEdge = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
            )
        }

        // Left edge zone: linear back
        if (canGoBack) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(38.dp)
                    .fillMaxHeight(0.7f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "‹",
                    fontSize = 26.sp,
                    color = palette.text.copy(alpha = 0.3f),
                )
            }
        }

        // Right edge zone: linear forward (next)
        if (nextTarget != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(38.dp)
                    .fillMaxHeight(0.7f)
                    .clickable { onNext(nextTarget) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "›",
                    fontSize = 26.sp,
                    color = palette.text.copy(alpha = 0.3f),
                )
            }
        }
    }
}

@Composable
private fun BranchZoneBar(
    branch: Branch,
    flags: Set<String>,
    freeMode: Boolean,
    buttonTile: ImageBitmap? = null,
    onClick: () -> Unit,
    isTopEdge: Boolean,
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

    val shape = if (isTopEdge) {
        RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)
    } else {
        RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    }

    Surface(
        shape = shape,
        color = if (locked) BlueZoneBg.copy(alpha = 0.7f) else BlueZoneBg,
        border = BorderStroke(
            1.dp,
            if (locked) BlueZoneBorder.copy(alpha = 0.3f) else BlueZoneBorder.copy(alpha = 0.75f),
        ),
        modifier = modifier.then(
            if (!locked) Modifier.clickable(onClick = onClick) else Modifier
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (buttonTile != null && !locked) {
                Image(
                    bitmap = buttonTile,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.45f,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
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
}

@Composable
private fun EmptyBookView(
    textColor: Color,
    errorMessage: String?,
    onImportClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (errorMessage != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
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
    val exists = remember(cue.src, bookRoot) {
        ReadenPackageReader.resolveAssetFile(bookRoot, cue.src).isFile
    }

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

private sealed interface AtlasBuildResult {
    data class Ready(val html: String) : AtlasBuildResult
    data class Missing(val message: String) : AtlasBuildResult
}

@Composable
private fun LivingAtlasOverlay(
    book: LoadedBook,
    activeMap: MapUpdate?,
    entityStates: Map<String, String>,
    onClose: () -> Unit,
) {
    val result = remember(book.manifest.mapAtlas, activeMap, entityStates) {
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
                    .windowInsetsPadding(WindowInsets.displayCutout)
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

            when (result) {
                is AtlasBuildResult.Ready -> {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(0xFF1A1D24.toInt())
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                            }
                        },
                        update = { webView ->
                            if (webView.tag != result.html) {
                                webView.tag = result.html
                                webView.loadDataWithBaseURL(
                                    "file://${book.rootDir.absolutePath}/",
                                    result.html,
                                    "text/html",
                                    "utf-8",
                                    null,
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
                is AtlasBuildResult.Missing -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = result.message,
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
    }
}

private fun stripSvgWrapper(rawSvg: String): String =
    rawSvg.trim().replace(Regex("^<\\?xml[^>]*\\?>\\s*"), "")

private fun extractSvgInner(rawSvg: String): String {
    val clean = stripSvgWrapper(rawSvg)
    return clean
        .replace(Regex("^<svg[^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("</svg>\\s*$", RegexOption.IGNORE_CASE), "")
}

private fun buildAtlasHtml(
    bookRoot: File,
    atlas: MapAtlas?,
    activeMap: MapUpdate?,
    entityStates: Map<String, String>,
): AtlasBuildResult {
    if (atlas != null) {
        val baseFile = ReadenPackageReader.resolveAssetFile(bookRoot, atlas.baseSvg)
        if (!baseFile.isFile) {
            return AtlasBuildResult.Missing("Atlas base SVG not found: ${atlas.baseSvg}")
        }
        val baseSvg = stripSvgWrapper(baseFile.readText())
            .replace(Regex("<svg([^>]*)>", RegexOption.IGNORE_CASE)) { m ->
                "<svg${m.groupValues[1]} width=\"100%\" height=\"100%\">"
            }

        val entityLayers = buildString {
            for ((entityId, entity) in atlas.entities) {
                val activeState = entityStates[entityId] ?: entity.states.keys.firstOrNull() ?: continue
                val relPath = entity.states[activeState] ?: continue
                val entityFile = ReadenPackageReader.resolveAssetFile(bookRoot, relPath)
                if (!entityFile.isFile) {
                    return AtlasBuildResult.Missing("Atlas entity SVG not found: $relPath")
                }
                val inner = extractSvgInner(entityFile.readText())
                val x = entity.x - 20f
                val y = entity.y - 20f
                append("""<svg x="$x" y="$y" width="40" height="40" viewBox="0 0 40 40">$inner</svg>""")
            }
        }

        val combined = if (baseSvg.contains("</svg>", ignoreCase = true)) {
            baseSvg.replace(Regex("</svg>", RegexOption.IGNORE_CASE), "$entityLayers</svg>")
        } else {
            baseSvg
        }

        return AtlasBuildResult.Ready(wrapAtlasHtml(combined))
    }

    if (activeMap != null) {
        val mapFile = ReadenPackageReader.resolveAssetFile(bookRoot, activeMap.mapId)
        if (!mapFile.isFile) {
            return AtlasBuildResult.Missing("Map SVG not found: ${activeMap.mapId}")
        }
        val svg = stripSvgWrapper(mapFile.readText())
            .replace(Regex("<svg([^>]*)>", RegexOption.IGNORE_CASE)) { m ->
                "<svg${m.groupValues[1]} width=\"100%\" height=\"100%\">"
            }
        return AtlasBuildResult.Ready(wrapAtlasHtml(svg))
    }

    return AtlasBuildResult.Missing("No map_atlas or map_update defined for this book.")
}

private fun wrapAtlasHtml(svgMarkup: String): String = """
    <!DOCTYPE html>
    <html>
    <head>
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes" />
      <style>
        html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #1a1d24; overflow: hidden; }
        .wrap { width: 100%; height: 100%; display: flex; align-items: center; justify-content: center; }
        svg { width: 100%; height: 100%; display: block; }
      </style>
    </head>
    <body><div class="wrap">$svgMarkup</div></body>
    </html>
""".trimIndent()
