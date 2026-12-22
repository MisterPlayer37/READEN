package com.readen.reader.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Typeface as AndroidTypeface
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.readen.reader.data.CatalogClient
import com.readen.reader.data.CatalogItem
import com.readen.reader.data.ImageCue
import com.readen.reader.data.InlineTagParser
import com.readen.reader.data.LibraryEntry
import com.readen.reader.data.LoadedBook
import com.readen.reader.data.LoadedCustomTheme
import com.readen.reader.data.ReadenPackageReader
import com.readen.reader.data.RichTextParser
import com.readen.reader.model.AudioCue
import com.readen.reader.model.AudioMode
import com.readen.reader.model.Block
import com.readen.reader.model.BookTheme
import com.readen.reader.model.Branch
import com.readen.reader.model.BranchSlot
import com.readen.reader.model.MapAtlas
import com.readen.reader.model.MapUpdate
import com.readen.reader.model.NodeStyle
import com.readen.reader.model.Scene
import com.readen.reader.model.TileRect
import com.readen.reader.model.TocEntry
import com.readen.reader.state.ChunkLayoutConfig
import com.readen.reader.state.ReaderPrefs
import com.readen.reader.state.ReaderState
import com.readen.reader.state.SceneChunker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private data class ResolvedPalette(
    val background: Color,
    val text: Color,
    val accent: Color,
    val audioBar: Color,
)

private fun parseColorOr(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(AndroidColor.parseColor(hex)) }.getOrElse { fallback }
}

private fun resolveBuiltInStyle(styleId: String?): NodeStyle? = when (styleId) {
    "paper" -> NodeStyle(
        palette = mapOf(
            "background" to "#FAF8F5",
            "text" to "#1A1A1A",
            "accent" to "#8A4B38",
            "audio_bar" to "#EDE8DF",
        )
    )
    "night" -> NodeStyle(
        palette = mapOf(
            "background" to "#14171C",
            "text" to "#E6E8EC",
            "accent" to "#81A1C1",
            "audio_bar" to "#21262E",
        )
    )
    "high_contrast" -> NodeStyle(
        palette = mapOf(
            "background" to "#000000",
            "text" to "#FFFFFF",
            "accent" to "#FFD600",
            "audio_bar" to "#1A1A1A",
        )
    )
    else -> null
}

private fun resolvePalette(nodeStyle: NodeStyle?, theme: BookTheme?): ResolvedPalette {
    val bg = parseColorOr(
        nodeStyle?.palette?.get("background") ?: theme?.palette?.get("background"),
        Color(0xFFFAF8F5),
    )
    val text = parseColorOr(
        nodeStyle?.palette?.get("text") ?: theme?.palette?.get("text"),
        Color(0xFF1A1A1A),
    )
    val accent = parseColorOr(
        nodeStyle?.palette?.get("accent") ?: theme?.palette?.get("accent"),
        Color(0xFF8A4B38),
    )
    val audioBar = parseColorOr(
        nodeStyle?.palette?.get("audio_bar")
            ?: nodeStyle?.palette?.get("surface")
            ?: theme?.palette?.get("audio_bar")
            ?: theme?.palette?.get("surface"),
        bg.copy(alpha = 0.85f),
    )
    return ResolvedPalette(background = bg, text = text, accent = accent, audioBar = audioBar)
}

private fun resolveFontFamily(key: String): FontFamily = when (key) {
    "serif" -> FontFamily.Serif
    "mono" -> FontFamily.Monospace
    else -> FontFamily.SansSerif
}

private data class SlicedThemeTiles(
    val background: ImageBitmap? = null,
    val branchTop: ImageBitmap? = null,
    val branchBottom: ImageBitmap? = null,
    val audioBar: ImageBitmap? = null,
    val frame: ImageBitmap? = null,
)

private fun sliceRegion(sheet: Bitmap?, regions: Map<String, TileRect>, name: String): ImageBitmap? {
    if (sheet == null) return null
    val r = regions[name] ?: return null
    if (r.w <= 0 || r.h <= 0) return null
    if (r.x < 0 || r.y < 0 || r.x + r.w > sheet.width || r.y + r.h > sheet.height) return null
    return runCatching { Bitmap.createBitmap(sheet, r.x, r.y, r.w, r.h).asImageBitmap() }.getOrNull()
}

private fun loadSlicedTiles(bookRoot: File?, nodeStyle: NodeStyle?, theme: BookTheme?): SlicedThemeTiles {
    if (bookRoot == null) return SlicedThemeTiles()

    val styleSheet = nodeStyle?.tilemap?.let { path ->
        val f = ReadenPackageReader.resolveAssetFile(bookRoot, path)
        if (f.isFile) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
    }
    val styleRegions = nodeStyle?.regions ?: emptyMap()

    val themeTm = theme?.tilemap
    val themeSheet = themeTm?.src?.let { path ->
        val f = ReadenPackageReader.resolveAssetFile(bookRoot, path)
        if (f.isFile) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
    }
    val themeRegions = themeTm?.regions ?: emptyMap()

    val bg = sliceRegion(styleSheet, styleRegions, "bg")
        ?: sliceRegion(styleSheet, styleRegions, "background")
        ?: sliceRegion(themeSheet, themeRegions, "background")
    val branchTop = sliceRegion(styleSheet, styleRegions, "branch_top")
        ?: sliceRegion(themeSheet, themeRegions, "button")
    val branchBottom = sliceRegion(styleSheet, styleRegions, "branch_bottom")
        ?: branchTop
    val audioBar = sliceRegion(styleSheet, styleRegions, "audio_bar")
    val frame = sliceRegion(styleSheet, styleRegions, "frame")
        ?: sliceRegion(themeSheet, themeRegions, "frame")

    return SlicedThemeTiles(
        background = bg,
        branchTop = branchTop,
        branchBottom = branchBottom,
        audioBar = audioBar,
        frame = frame,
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
    activeCustomTheme: LoadedCustomTheme?,
    libraryEntries: List<LibraryEntry>,
    activeMap: MapUpdate?,
    errorMessage: String?,
    appVersion: String = com.readen.reader.BuildConfig.VERSION_NAME,
    audioController: AudioPlayerController,
    isThemeInstalled: (String) -> Boolean = { false },
    onImportBookBytes: (ByteArray) -> Unit = {},
    onImportThemeBytes: (ByteArray) -> Unit = {},
    onImportClick: () -> Unit,
    onImportThemeClick: () -> Unit,
    onOpenLibraryEntry: (LibraryEntry) -> Unit,
    onRemoveLibraryEntry: (LibraryEntry) -> Unit,
    onExitBook: () -> Unit,
    onUpdatePrefs: (ReaderPrefs) -> Unit,
    onToggleFreeMode: (Boolean) -> Unit,
    onChunkChange: (Int) -> Unit,
    onBack: () -> Unit,
    onNext: (String) -> Unit,
    onSelectBranch: (Branch) -> Unit,
    onReturnToTrunk: () -> Unit,
    onJumpToScene: (String) -> Unit,
    onRestart: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    var showAtlas by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showExploreLibrary by remember { mutableStateOf(false) }
    var updateCheckMessage by remember { mutableStateOf<String?>(null) }
    var spoilerImage by remember { mutableStateOf<ImageCue?>(null) }
    var showOnboarding by remember { mutableStateOf(false) }
    var audioHighlightRect by remember { mutableStateOf<Rect?>(null) }
    val scope = rememberCoroutineScope()

    fun triggerUpdateCheck() {
        updateCheckMessage = "Verificando atualizações..."
        scope.launch {
            runCatching { CatalogClient.checkLatestRelease(appVersion) }
                .onSuccess { res ->
                    updateCheckMessage = if (res.hasUpdate) {
                        "Nova versão disponível: ${res.latestTag}\nVersão atual: ${res.currentVersion}\n\nBaixe em:\n${res.htmlUrl}"
                    } else {
                        "Você já está na versão mais recente (${res.currentVersion})."
                    }
                }
                .onFailure { err ->
                    updateCheckMessage = "Não foi possível verificar atualizações (offline ou erro de rede): ${err.message}"
                }
        }
    }

    LaunchedEffect(book?.manifest?.id, prefs.hasSeenOnboarding) {
        if (book != null && !prefs.hasSeenOnboarding) {
            showOnboarding = true
        }
    }

    val useCustomTheme = prefs.themeMode == "custom" && activeCustomTheme != null
    val currentScene = if (book != null && state != null) book.scenesById[state.currentSceneId] else null
    val activeStyleId = remember(currentScene, useCustomTheme) {
        if (useCustomTheme) null
        else currentScene?.blocks?.firstNotNullOfOrNull { block ->
            if (block is Block.Text) InlineTagParser.parse(block.text).styleId else null
        }
    }
    val activeNodeStyle = remember(book?.manifest, activeStyleId, useCustomTheme) {
        if (useCustomTheme) null
        else activeStyleId?.let { book?.manifest?.styles?.get(it) ?: resolveBuiltInStyle(it) }
    }
    val effectiveTheme = if (useCustomTheme) activeCustomTheme?.theme else book?.manifest?.theme
    val effectiveThemeRoot = if (useCustomTheme) activeCustomTheme?.rootDir else book?.rootDir
    val palette = remember(activeNodeStyle, effectiveTheme) {
        resolvePalette(activeNodeStyle, effectiveTheme)
    }
    val tiles = remember(book?.rootDir, effectiveThemeRoot, activeNodeStyle, effectiveTheme) {
        loadSlicedTiles(effectiveThemeRoot ?: book?.rootDir, activeNodeStyle, effectiveTheme)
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
                LibraryShelfView(
                    entries = libraryEntries,
                    prefs = prefs,
                    activeCustomTheme = activeCustomTheme,
                    textColor = palette.text,
                    accentColor = palette.accent,
                    errorMessage = errorMessage,
                    appVersion = appVersion,
                    onImportClick = onImportClick,
                    onImportThemeClick = onImportThemeClick,
                    onExploreLibrary = { showExploreLibrary = true },
                    onCheckUpdates = { triggerUpdateCheck() },
                    onOpenEntry = onOpenLibraryEntry,
                    onRemoveEntry = onRemoveLibraryEntry,
                )
            } else {
                val scene = book.scenesById[state.currentSceneId]
                if (scene == null) {
                    LibraryShelfView(
                        entries = libraryEntries,
                        prefs = prefs,
                        activeCustomTheme = activeCustomTheme,
                        textColor = palette.text,
                        accentColor = palette.accent,
                        errorMessage = errorMessage,
                        appVersion = appVersion,
                        onImportClick = onImportClick,
                        onImportThemeClick = onImportThemeClick,
                        onExploreLibrary = { showExploreLibrary = true },
                        onCheckUpdates = { triggerUpdateCheck() },
                        onOpenEntry = onOpenLibraryEntry,
                        onRemoveEntry = onRemoveLibraryEntry,
                    )
                } else {
                    NodeReaderBody(
                        book = book,
                        scene = scene,
                        state = state,
                        prefs = prefs,
                        activeCustomTheme = activeCustomTheme,
                        palette = palette,
                        tiles = tiles,
                        errorMessage = errorMessage,
                        audioController = audioController,
                        onOpenMenu = { showMenu = true },
                        onOpenSpoilerImage = { spoilerImage = it },
                        onAudioRectChanged = { audioHighlightRect = it },
                        onChunkChange = onChunkChange,
                        onBack = onBack,
                        onNext = onNext,
                        onSelectBranch = onSelectBranch,
                        onReturnToTrunk = onReturnToTrunk,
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

            if (showToc && book != null) {
                TocOverlay(
                    bookTitle = book.manifest.title,
                    toc = book.toc,
                    currentSceneId = state?.currentSceneId,
                    onSelectScene = { id ->
                        showToc = false
                        onJumpToScene(id)
                    },
                    onClose = { showToc = false },
                )
            }

            if (showExploreLibrary) {
                ExploreLibraryOverlay(
                    installedBookIds = libraryEntries.map { it.id }.toSet(),
                    isThemeInstalled = isThemeInstalled,
                    onImportBookBytes = { bytes ->
                        onImportBookBytes(bytes)
                        showExploreLibrary = false
                    },
                    onImportThemeBytes = { bytes ->
                        onImportThemeBytes(bytes)
                    },
                    onClose = { showExploreLibrary = false },
                )
            }

            if (updateCheckMessage != null) {
                AlertDialog(
                    onDismissRequest = { updateCheckMessage = null },
                    title = { Text("Atualizações do READEN") },
                    text = { Text(updateCheckMessage ?: "") },
                    confirmButton = {
                        TextButton(onClick = { updateCheckMessage = null }) {
                            Text("Fechar")
                        }
                    },
                )
            }

            val activeSpoiler = spoilerImage
            if (activeSpoiler != null && book != null) {
                SpoilerImageOverlay(
                    cue = activeSpoiler,
                    bookRoot = book.rootDir,
                    onClose = { spoilerImage = null },
                )
            }

            if (showOnboarding) {
                OnboardingOverlay(
                    audioHighlightRect = audioHighlightRect,
                    onDismiss = {
                        showOnboarding = false
                        if (!prefs.hasSeenOnboarding) {
                            onUpdatePrefs(prefs.copy(hasSeenOnboarding = true))
                        }
                    },
                )
            }
        }

        if (showMenu) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showMenu = false },
                sheetState = sheetState,
            ) {
                ReaderMenuSheet(
                    book = book,
                    state = state,
                    prefs = prefs,
                    activeCustomTheme = activeCustomTheme,
                    activeMap = activeMap,
                    onUpdatePrefs = onUpdatePrefs,
                    onToggleFreeMode = onToggleFreeMode,
                    onOpenAtlas = {
                        showMenu = false
                        showAtlas = true
                    },
                    onOpenToc = {
                        showMenu = false
                        showToc = true
                    },
                    onImportClick = {
                        showMenu = false
                        onImportClick()
                    },
                    onImportThemeClick = {
                        showMenu = false
                        onImportThemeClick()
                    },
                    onReplayTutorial = {
                        showMenu = false
                        showOnboarding = true
                    },
                    onExploreLibrary = {
                        showMenu = false
                        showExploreLibrary = true
                    },
                    onCheckUpdates = {
                        showMenu = false
                        triggerUpdateCheck()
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
    activeCustomTheme: LoadedCustomTheme?,
    activeMap: MapUpdate?,
    onUpdatePrefs: (ReaderPrefs) -> Unit,
    onToggleFreeMode: (Boolean) -> Unit,
    onOpenAtlas: () -> Unit,
    onOpenToc: () -> Unit,
    onImportClick: () -> Unit,
    onImportThemeClick: () -> Unit,
    onReplayTutorial: () -> Unit,
    onExploreLibrary: () -> Unit,
    onCheckUpdates: () -> Unit,
    onExitBook: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                listOf("sans" to "Sans", "serif" to "Serif", "legible" to "High-legibility").forEach { (key, label) ->
                    FilterChip(
                        selected = prefs.fontFamily == key,
                        onClick = { onUpdatePrefs(prefs.copy(fontFamily = key)) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // Line spacing
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Line Spacing",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1.2f to "1.2x", 1.45f to "1.45x", 1.7f to "1.7x").forEach { (mult, label) ->
                    FilterChip(
                        selected = kotlin.math.abs(prefs.lineSpacingMult - mult) < 0.05f,
                        onClick = { onUpdatePrefs(prefs.copy(lineSpacingMult = mult)) },
                        label = { Text(label) },
                    )
                }
            }
        }

        // Text alignment & Focus Mode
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

        // Theme mode selector (Padrão do livro / Personalizado)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Tema (${activeCustomTheme?.theme?.id ?: "nenhum importado"})",
                style = MaterialTheme.typography.labelLarge,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = prefs.themeMode != "custom" || activeCustomTheme == null,
                    onClick = { onUpdatePrefs(prefs.copy(themeMode = "book")) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        Text(
                            text = "Padrão do livro",
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
                FilterChip(
                    selected = prefs.themeMode == "custom" && activeCustomTheme != null,
                    onClick = {
                        if (activeCustomTheme != null) {
                            onUpdatePrefs(prefs.copy(themeMode = "custom"))
                        } else {
                            onImportThemeClick()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    label = {
                        Text(
                            text = "Personalizado",
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                )
                OutlinedButton(
                    onClick = onImportThemeClick,
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = ".readentheme",
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Usar fonte do livro",
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = prefs.useBookFont,
                onCheckedChange = { onUpdatePrefs(prefs.copy(useBookFont = it)) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Foco por parágrafo",
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = prefs.focusMode,
                onCheckedChange = { onUpdatePrefs(prefs.copy(focusMode = it)) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Rolagem contínua",
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = prefs.continuousScroll,
                onCheckedChange = { onUpdatePrefs(prefs.copy(continuousScroll = it)) },
            )
        }

        if (book != null && state != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Show Audio",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = prefs.showAudioBlocks,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(showAudioBlocks = it)) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Show Transcripts",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = prefs.showTranscripts,
                    onCheckedChange = { onUpdatePrefs(prefs.copy(showTranscripts = it)) },
                )
            }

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
        } // end scrollable settings Column

        HorizontalDivider()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (book != null) {
                    Button(
                        onClick = onOpenToc,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Índice",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val hasAtlas = book?.manifest?.mapAtlas?.baseSvg?.isNotBlank() == true || activeMap != null
                if (book != null && hasAtlas) {
                    Button(
                        onClick = onOpenAtlas,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Atlas",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onImportClick,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Import",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onExploreLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Explorar Biblioteca",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onCheckUpdates,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "Atualizações",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (book != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onReplayTutorial,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Replay tutorial",
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    TextButton(
                        onClick = onExitBook,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Exit Book",
                            color = PinkActionFg,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeReaderBody(
    book: LoadedBook,
    scene: Scene,
    state: ReaderState,
    prefs: ReaderPrefs,
    activeCustomTheme: LoadedCustomTheme?,
    palette: ResolvedPalette,
    tiles: SlicedThemeTiles,
    errorMessage: String?,
    audioController: AudioPlayerController,
    onOpenMenu: () -> Unit,
    onOpenSpoilerImage: (ImageCue) -> Unit,
    onAudioRectChanged: (Rect?) -> Unit,
    onChunkChange: (Int) -> Unit,
    onBack: () -> Unit,
    onNext: (String) -> Unit,
    onSelectBranch: (Branch) -> Unit,
    onReturnToTrunk: () -> Unit,
    onRestart: () -> Unit,
) {
    val isCoverPage = scene.isCover || scene.id == "cover"
    val branches = remember(scene) {
        if (isCoverPage) {
            emptyList()
        } else if (scene.branches.isNotEmpty()) {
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

    val nextTarget = scene.next
    val scrollState = rememberScrollState()
    var pullDownAccum by remember(scene.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(audioController.playingSrc) {
        while (audioController.playingSrc != null) {
            audioController.refreshProgress()
            delay(200)
        }
    }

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
    val useCustomTheme = prefs.themeMode == "custom" && activeCustomTheme != null
    val customFontPath = remember(scene.id, book.manifest, useCustomTheme, activeCustomTheme) {
        if (useCustomTheme) {
            activeCustomTheme?.theme?.fontFile
        } else {
            val styleId = scene.blocks.firstNotNullOfOrNull { b ->
                if (b is Block.Text) InlineTagParser.parse(b.text).styleId else null
            }
            val nodeStyle = styleId?.let { book.manifest.styles[it] }
            nodeStyle?.fontFile ?: book.manifest.theme?.fontFile
        }
    }
    val customFontRoot = if (useCustomTheme && activeCustomTheme != null) activeCustomTheme.rootDir else book.rootDir
    val fontFamily = remember(prefs.fontFamily, prefs.useBookFont, useCustomTheme, activeCustomTheme, book.manifest.theme?.fontFamily, customFontPath, customFontRoot) {
        if (prefs.useBookFont && customFontPath != null) {
            val f = ReadenPackageReader.resolveAssetFile(customFontRoot, customFontPath)
            val custom = if (f.isFile) {
                runCatching { FontFamily(AndroidTypeface.createFromFile(f)) }.getOrNull()
            } else {
                null
            }
            if (custom != null) return@remember custom
        }
        val themeFamily = if (useCustomTheme) activeCustomTheme?.theme?.fontFamily else book.manifest.theme?.fontFamily
        val effective = if (prefs.useBookFont && prefs.fontFamily == "sans" && themeFamily != null) {
            themeFamily
        } else {
            prefs.fontFamily
        }
        resolveFontFamily(effective)
    }
    val textAlign = if (prefs.justifyText) TextAlign.Justify else TextAlign.Start

    var rootTopLeft by remember(scene.id) { mutableStateOf(Offset.Zero) }
    val audioBounds = remember(scene.id) { mutableStateMapOf<String, Rect>() }
    val branchBounds = remember(scene.id) { mutableStateMapOf<String, Rect>() }
    val paragraphBounds = remember(scene.id) { mutableStateMapOf<Int, Rect>() }
    var activeParagraphIdx by remember(scene.id) { mutableIntStateOf(0) }

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val topTriggerBandPx = with(density) { (cutoutTop + 64.dp).toPx() }
    val swipeThresholdPx = with(density) { 48.dp.toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val topPadDp = cutoutTop + if (branches.isNotEmpty()) 58.dp else 24.dp
        val bottomPadDp = navBottom + 24.dp + if (branches.size > 1) 48.dp else 0.dp
        val usableWidthPx = with(density) {
            (constraints.maxWidth - 48.dp.roundToPx()).coerceAtLeast(200)
        }
        val usableHeightPx = with(density) {
            (constraints.maxHeight - topPadDp.roundToPx() - bottomPadDp.roundToPx()).coerceAtLeast(240)
        }
        val letterSp = if (prefs.fontFamily == "legible") 0.5.sp else 0.sp
        val bodyMeasureStyle = TextStyle(
            fontSize = prefs.fontSizeSp.sp,
            fontFamily = fontFamily,
            letterSpacing = letterSp,
            lineHeight = (prefs.fontSizeSp * prefs.lineSpacingMult).sp,
        )
        val chunkConfig = remember(
            usableWidthPx,
            usableHeightPx,
            prefs.showAudioBlocks,
            scene.isEnding,
            density,
        ) {
            with(density) {
                ChunkLayoutConfig(
                    usableWidthPx = usableWidthPx,
                    usableHeightPx = usableHeightPx,
                    firstChunkHeaderPx = 96.dp.roundToPx(),
                    continuationHeaderPx = 36.dp.roundToPx(),
                    footerReservePx = (if (scene.isEnding) 116.dp else 56.dp).roundToPx(),
                    blockSpacingPx = 14.dp.roundToPx(),
                    audioCueHeightPx = 56.dp.roundToPx(),
                    inlineImageHeightPx = 220.dp.roundToPx().coerceAtMost((usableHeightPx * 0.45f).toInt()),
                    spoilerButtonHeightPx = 48.dp.roundToPx(),
                    mapBadgeHeightPx = 28.dp.roundToPx(),
                    showAudioBlocks = prefs.showAudioBlocks,
                )
            }
        }
        val chunks = remember(
            scene.id,
            chunkConfig,
            prefs.fontSizeSp,
            prefs.lineSpacingMult,
            prefs.fontFamily,
            prefs.useBookFont,
            fontFamily,
        ) {
            SceneChunker.partition(scene, chunkConfig) { txt ->
                textMeasurer.measure(
                    text = txt,
                    style = bodyMeasureStyle,
                    constraints = Constraints(maxWidth = usableWidthPx),
                ).size.height
            }
        }
        val clampedChunkIdx = state.currentChunkIndex.coerceIn(0, (chunks.size - 1).coerceAtLeast(0))
        val activeChunk = chunks[clampedChunkIdx]
        val activeBlocks = if (prefs.continuousScroll) scene.blocks else activeChunk.blocks

        var anchorBlockIdx by remember(scene.id) {
            mutableIntStateOf(activeChunk.startBlockIndex)
        }
        LaunchedEffect(chunks, prefs.continuousScroll) {
            if (!prefs.continuousScroll) {
                val mapped = SceneChunker.findChunkForAnchor(chunks, anchorBlockIdx)
                if (mapped != clampedChunkIdx) {
                    onChunkChange(mapped)
                }
            }
        }
        LaunchedEffect(scene.id, clampedChunkIdx, prefs.continuousScroll) {
            scrollState.scrollTo(0)
        }

        val canGoBack = state.historyStack.size > 1 || (!prefs.continuousScroll && clampedChunkIdx > 0)
        val canGoNext = nextTarget != null || (!prefs.continuousScroll && clampedChunkIdx < chunks.size - 1)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConn)
                .onGloballyPositioned { rootTopLeft = it.positionInRoot() }
                .pointerInput(scene.id, topTriggerBandPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        if (down.position.y > topTriggerBandPx) {
                            while (true) {
                                val ev = awaitPointerEvent(PointerEventPass.Initial)
                                if (ev.changes.none { it.pressed }) break
                            }
                            return@awaitEachGesture
                        }
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (dy > swipeThresholdPx && dy > kotlin.math.abs(dx) * 1.8f) {
                                change.consume()
                                onOpenMenu()
                                break
                            }
                        }
                    }
                }
                .pointerInput(
                    scene.id,
                    canGoBack,
                    canGoNext,
                    clampedChunkIdx,
                    chunks.size,
                    prefs.continuousScroll,
                    nextTarget,
                    prefs.focusMode,
                ) {
                    detectTapGestures { offset ->
                        val rootTap = rootTopLeft + offset
                        val inProtected = audioBounds.values.any { it.contains(rootTap) } ||
                            branchBounds.values.any { it.contains(rootTap) }
                        if (!inProtected) {
                            if (offset.x < size.width * 0.20f && canGoBack) {
                                if (!prefs.continuousScroll && clampedChunkIdx > 0) {
                                    val prevChunk = clampedChunkIdx - 1
                                    anchorBlockIdx = chunks[prevChunk].startBlockIndex
                                    onChunkChange(prevChunk)
                                } else {
                                    onBack()
                                }
                            } else if (offset.x > size.width * 0.60f && canGoNext) {
                                if (!prefs.continuousScroll && clampedChunkIdx < chunks.size - 1) {
                                    val nextChunk = clampedChunkIdx + 1
                                    anchorBlockIdx = chunks[nextChunk].startBlockIndex
                                    onChunkChange(nextChunk)
                                } else if (nextTarget != null) {
                                    onNext(nextTarget)
                                }
                            } else if (prefs.focusMode) {
                                val hitIdx = paragraphBounds.entries.firstOrNull { it.value.contains(rootTap) }?.key
                                if (hitIdx != null) {
                                    activeParagraphIdx = hitIdx
                                }
                            }
                        }
                    }
                },
        ) {
            // Center reading area (scroll-free in Paged mode unless single oversized block)
            val allowScroll = prefs.continuousScroll || activeChunk.isOversized
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 24.dp,
                        end = 24.dp,
                        top = topPadDp,
                        bottom = bottomPadDp,
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .then(if (allowScroll) Modifier.verticalScroll(scrollState) else Modifier),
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

            if (prefs.continuousScroll || clampedChunkIdx == 0) {
                Text(
                    text = scene.title,
                    style = if (isCoverPage) {
                        MaterialTheme.typography.headlineLarge
                    } else {
                        MaterialTheme.typography.headlineSmall
                    },
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    textAlign = if (isCoverPage) TextAlign.Center else TextAlign.Start,
                    color = if (!scene.pageStyle.isNullOrBlank()) palette.accent else palette.text,
                    modifier = if (isCoverPage) Modifier.fillMaxWidth() else Modifier,
                )
            } else {
                Text(
                    text = scene.title,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = fontFamily,
                    color = palette.text.copy(alpha = 0.55f),
                )
            }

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
                var textIdx = 0
                for (block in activeBlocks) {
                    when (block) {
                        is Block.Text -> {
                            val parsed = remember(block.text) { InlineTagParser.parse(block.text) }
                            if (parsed.cleanText.isNotEmpty()) {
                                val myIdx = textIdx++
                                val dimmed = prefs.focusMode && myIdx != activeParagraphIdx
                                val letterSp = if (prefs.fontFamily == "legible") 0.5.sp else 0.sp
                                val richText = remember(parsed.cleanText, fontFamily) {
                                    RichTextParser.parse(parsed.cleanText, baseFontFamily = fontFamily)
                                }
                                Text(
                                    text = richText,
                                    fontSize = prefs.fontSizeSp.sp,
                                    fontFamily = fontFamily,
                                    letterSpacing = letterSp,
                                    textAlign = textAlign,
                                    lineHeight = (prefs.fontSizeSp * prefs.lineSpacingMult).sp,
                                    color = palette.text.copy(alpha = if (dimmed) 0.35f else 1f),
                                    modifier = Modifier.onGloballyPositioned {
                                        paragraphBounds[myIdx] = it.boundsInRoot()
                                    },
                                )
                            }
                            if (prefs.showAudioBlocks) {
                                parsed.audioCues.forEachIndexed { idx, inlineCue ->
                                    SlimAudioPill(
                                        cue = inlineCue,
                                        bookRoot = book.rootDir,
                                        palette = palette,
                                        audioBarTile = tiles.audioBar,
                                        audioController = audioController,
                                        showTranscript = prefs.showTranscripts,
                                        onBoundsChanged = { rect ->
                                            audioBounds["inline_${idx}_${inlineCue.src}"] = rect
                                            onAudioRectChanged(rect)
                                        },
                                    )
                                }
                            }
                            parsed.images.forEachIndexed { idx, imgCue ->
                                if (imgCue.isSpoiler) {
                                    OutlinedButton(
                                        onClick = { onOpenSpoilerImage(imgCue) },
                                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.6f)),
                                        modifier = Modifier.onGloballyPositioned {
                                            audioBounds["spoiler_${idx}_${imgCue.src}"] = it.boundsInRoot()
                                        },
                                    ) {
                                        Text(
                                            text = imgCue.captionOrLabel ?: "Ver imagem",
                                            color = palette.accent,
                                        )
                                    }
                                } else {
                                    InlineImageBlock(
                                        cue = imgCue,
                                        bookRoot = book.rootDir,
                                        textColor = palette.text,
                                        onBoundsChanged = { rect ->
                                            audioBounds["img_${idx}_${imgCue.src}"] = rect
                                        },
                                    )
                                }
                            }
                        }
                        is Block.Audio -> {
                            if (prefs.showAudioBlocks) {
                                SlimAudioPill(
                                    cue = block.cue,
                                    bookRoot = book.rootDir,
                                    palette = palette,
                                    audioBarTile = tiles.audioBar,
                                    audioController = audioController,
                                    showTranscript = prefs.showTranscripts,
                                    onBoundsChanged = { rect ->
                                        audioBounds["block_${block.cue.src}"] = rect
                                        onAudioRectChanged(rect)
                                    },
                                )
                            }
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

            if (scene.isEnding && (prefs.continuousScroll || clampedChunkIdx == chunks.size - 1)) {
                EndingCard(accent = palette.accent, onRestart = onRestart)
            }
                } // end body weight(1f) Column

            if (!prefs.continuousScroll && chunks.size > 1) {
                Text(
                    text = "${clampedChunkIdx + 1} / ${chunks.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.text.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
            } // end outer safe-padded Column

        // Full-width top/bottom branch touch zones (icon-only, respecting safe insets)
        val isLastChunk = clampedChunkIdx == chunks.size - 1
        val showBranches = branches.isNotEmpty() && (prefs.continuousScroll || isLastChunk)
        val topBranch = if (showBranches) {
            branches.firstOrNull { it.slot == BranchSlot.TOP } ?: branches.firstOrNull()
        } else {
            null
        }
        val bottomBranches = if (showBranches && branches.size > 1) {
            branches.filter { it != topBranch }
        } else {
            emptyList()
        }
        LaunchedEffect(showBranches, clampedChunkIdx) {
            if (!showBranches) {
                branchBounds.remove("top")
                branchBounds.keys.filter { it.startsWith("bot_") }.forEach { branchBounds.remove(it) }
            }
        }

        if (topBranch != null) {
            FullWidthBranchTouchZone(
                branch = topBranch,
                flags = state.flags,
                freeMode = state.freeMode,
                tile = tiles.branchTop,
                glyph = "«",
                onClick = { onSelectBranch(topBranch) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .onGloballyPositioned { branchBounds["top"] = it.boundsInRoot() },
            )
        }

        if (bottomBranches.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
            ) {
                bottomBranches.forEachIndexed { idx, branch ->
                    FullWidthBranchTouchZone(
                        branch = branch,
                        flags = state.flags,
                        freeMode = state.freeMode,
                        tile = tiles.branchBottom,
                        glyph = "»",
                        onClick = { onSelectBranch(branch) },
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned { branchBounds["bot_$idx"] = it.boundsInRoot() },
                    )
                }
            }
        }
        if (state.branchStack.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = palette.accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(
                        start = 14.dp,
                        bottom = if (bottomBranches.isNotEmpty()) 54.dp else 14.dp,
                    )
                    .onGloballyPositioned { branchBounds["return_trunk"] = it.boundsInRoot() }
                    .clickable(onClick = onReturnToTrunk),
            ) {
                Text(
                    text = "↩ Voltar ao tronco",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun FullWidthBranchTouchZone(
    branch: Branch,
    flags: Set<String>,
    freeMode: Boolean,
    tile: ImageBitmap? = null,
    glyph: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val missingFlags = branch.requireFlags.filterNot { flags.contains(it) }
    val timeLocked = branch.timeGate != null && !(freeMode && branch.timeGate.freeModeAllowed)
    val locked = missingFlags.isNotEmpty() || timeLocked
    val displayGlyph = if (locked) "⊘" else glyph

    Surface(
        color = if (locked) BlueZoneBg.copy(alpha = 0.45f) else BlueZoneBg.copy(alpha = 0.85f),
        border = BorderStroke(
            0.5.dp,
            if (locked) BlueZoneBorder.copy(alpha = 0.25f) else BlueZoneBorder.copy(alpha = 0.6f),
        ),
        modifier = modifier
            .height(44.dp)
            .then(if (!locked) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (tile != null && !locked) {
                Image(
                    bitmap = tile,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = 0.85f,
                    modifier = Modifier.matchParentSize(),
                )
            }
            Text(
                text = displayGlyph,
                color = if (locked) BlueZoneBorder.copy(alpha = 0.4f) else BlueZoneBorder,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryShelfView(
    entries: List<LibraryEntry>,
    prefs: ReaderPrefs,
    activeCustomTheme: LoadedCustomTheme?,
    textColor: Color,
    accentColor: Color,
    errorMessage: String?,
    appVersion: String = com.readen.reader.BuildConfig.VERSION_NAME,
    onImportClick: () -> Unit,
    onImportThemeClick: () -> Unit,
    onExploreLibrary: () -> Unit,
    onCheckUpdates: () -> Unit,
    onOpenEntry: (LibraryEntry) -> Unit,
    onRemoveEntry: (LibraryEntry) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<LibraryEntry?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.displayCutout)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "READEN",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = textColor,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onImportThemeClick) {
                    Text(".readentheme", fontSize = 12.sp)
                }
                Button(
                    onClick = onImportClick,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                ) {
                    Text("Importar .readen", fontSize = 12.sp)
                }
            }
        }

        val themeStatus = if (prefs.themeMode == "custom" && activeCustomTheme != null) {
            "Tema ativo: Personalizado (${activeCustomTheme.theme.id})"
        } else {
            "Tema ativo: Padrão do livro"
        }
        Text(
            text = "$themeStatus • v$appVersion",
            style = MaterialTheme.typography.labelMedium,
            color = accentColor,
            modifier = Modifier.padding(top = 6.dp),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onExploreLibrary,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Explorar Biblioteca",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onCheckUpdates,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Atualizações",
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (errorMessage != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Nenhum livro importado ainda.\nToque em \"Importar .readen\" para começar.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = textColor.copy(alpha = 0.7f),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (entry in entries) {
                    val coverBmp = remember(entry.coverPath) {
                        entry.coverPath?.let { p ->
                            val f = File(p)
                            if (f.isFile) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull() else null
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onOpenEntry(entry) },
                                onLongClick = { pendingDelete = entry },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = accentColor.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(78.dp),
                            ) {
                                if (coverBmp != null) {
                                    Image(
                                        bitmap = coverBmp,
                                        contentDescription = entry.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = entry.title.take(1).uppercase(),
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = accentColor,
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                )
                                Text(
                                    text = entry.author,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = textColor.copy(alpha = 0.7f),
                                )
                                Text(
                                    text = "${entry.visitedCount}/${entry.totalScenes} cenas (${entry.progressPercent}%)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accentColor,
                                )
                            }

                            TextButton(onClick = { pendingDelete = entry }) {
                                Text("Remover", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    val toDelete = pendingDelete
    if (toDelete != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remover livro") },
            text = { Text("Remover \"${toDelete.title}\" da estante?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onRemoveEntry(toDelete)
                    },
                ) {
                    Text("Remover")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun SlimAudioPill(
    cue: AudioCue,
    bookRoot: File,
    palette: ResolvedPalette,
    audioBarTile: ImageBitmap? = null,
    audioController: AudioPlayerController,
    showTranscript: Boolean,
    onBoundsChanged: (Rect) -> Unit = {},
) {
    val file = remember(cue.src, bookRoot) { ReadenPackageReader.resolveAssetFile(bookRoot, cue.src) }
    val exists = remember(file) { file.isFile }
    val isPlaying = audioController.playingSrc == cue.src
    val progress = if (isPlaying && audioController.durationMs > 0) {
        (audioController.positionMs.toFloat() / audioController.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val pillInteraction = remember { MutableInteractionSource() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = palette.audioBar,
            border = BorderStroke(0.5.dp, palette.accent.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) }
                .clickable(
                    interactionSource = pillInteraction,
                    indication = null,
                    onClick = {},
                ),
        ) {
            Box {
                if (audioBarTile != null) {
                    Image(
                        bitmap = audioBarTile,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.55f,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TextButton(
                        onClick = {
                            audioController.toggle(
                                file = file,
                                src = cue.src,
                                looping = cue.mode == AudioMode.AMBIENT,
                            )
                        },
                        enabled = exists,
                    ) {
                        Text(
                            text = if (isPlaying) "❚❚" else "▶",
                            fontSize = 14.sp,
                            color = palette.text,
                        )
                    }

                    Slider(
                        value = progress,
                        onValueChange = { if (isPlaying) audioController.seekTo(it) },
                        enabled = isPlaying && audioController.durationMs > 0,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = palette.text.copy(alpha = 0.25f),
                        ),
                        modifier = Modifier.weight(1f),
                    )

                    TextButton(onClick = { audioController.toggleMute() }) {
                        Text(
                            text = if (audioController.isMuted) "🔇" else "🔊",
                            fontSize = 14.sp,
                            color = palette.text,
                        )
                    }
                }
            }
        }

        if (showTranscript && !cue.transcript.isNullOrBlank()) {
            Text(
                text = cue.transcript,
                style = MaterialTheme.typography.bodySmall,
                color = palette.text.copy(alpha = 0.8f),
                modifier = Modifier.padding(horizontal = 8.dp),
            )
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

@Composable
private fun InlineImageBlock(
    cue: ImageCue,
    bookRoot: File,
    textColor: Color,
    onBoundsChanged: (Rect) -> Unit,
) {
    val bmp = remember(cue.src, bookRoot) {
        val f = ReadenPackageReader.resolveAssetFile(bookRoot, cue.src)
        if (f.isFile) runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull() else null
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { onBoundsChanged(it.boundsInRoot()) },
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = cue.captionOrLabel,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp)),
            )
        } else {
            Text(
                text = "[Imagem indisponível: ${cue.src}]",
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.65f),
            )
        }
        if (!cue.captionOrLabel.isNullOrBlank()) {
            Text(
                text = cue.captionOrLabel,
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun SpoilerImageOverlay(
    cue: ImageCue,
    bookRoot: File,
    onClose: () -> Unit,
) {
    val file = remember(cue.src, bookRoot) { ReadenPackageReader.resolveAssetFile(bookRoot, cue.src) }
    val bmp = remember(file) {
        if (file.isFile && !cue.src.endsWith(".svg", ignoreCase = true)) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }
    var scale by remember(cue.src) { mutableFloatStateOf(1f) }
    var offset by remember(cue.src) { mutableStateOf(Offset.Zero) }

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
                    text = cue.captionOrLabel ?: "Imagem",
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

            if (bmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .pointerInput(cue.src) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                scale = nextScale
                                offset = if (nextScale > 1f) offset + pan else Offset.Zero
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = bmp,
                        contentDescription = cue.captionOrLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Image not found: ${cue.src}",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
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

@Composable
private fun TocOverlay(
    bookTitle: String,
    toc: List<TocEntry>,
    currentSceneId: String?,
    onSelectScene: (String) -> Unit,
    onClose: () -> Unit,
) {
    val grouped = remember(toc) { toc.groupBy { it.order }.toSortedMap() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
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
                    text = "$bookTitle — Índice",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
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

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (grouped.isEmpty()) {
                    Text(
                        text = "Nenhuma entrada no índice.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    for ((order, items) in grouped) {
                        val header = if (order == 0) {
                            "Linha Principal"
                        } else {
                            "Ramificações — Ordem $order"
                        }
                        Text(
                            text = header,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        for (entry in items) {
                            val isCurrent = entry.id == currentSceneId
                            val badge = when (entry.kind) {
                                "convergent" -> "↩ Retorna"
                                "terminal" -> "■ Final"
                                "orphan" -> "○ Isolado"
                                else -> null
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectScene(entry.id) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (badge != null) {
                                        Text(
                                            text = badge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreLibraryOverlay(
    installedBookIds: Set<String>,
    isThemeInstalled: (String) -> Boolean,
    onImportBookBytes: (ByteArray) -> Unit,
    onImportThemeBytes: (ByteArray) -> Unit,
    onClose: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Books, 1 = Themes
    var books by remember { mutableStateOf<List<CatalogItem>?>(null) }
    var themes by remember { mutableStateOf<List<CatalogItem>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun loadActiveTab(force: Boolean = false) {
        val alreadyLoaded = if (selectedTab == 0) books != null else themes != null
        if (alreadyLoaded && !force) return
        loading = true
        errorMsg = null
        scope.launch {
            val url = if (selectedTab == 0) {
                CatalogClient.BOOKS_CATALOG_URL
            } else {
                CatalogClient.THEMES_CATALOG_URL
            }
            runCatching { CatalogClient.fetchCatalog(url) }
                .onSuccess { items ->
                    if (selectedTab == 0) books = items else themes = items
                    loading = false
                }
                .onFailure { err ->
                    errorMsg = "Falha ao carregar catálogo (offline ou rede indisponível): ${err.message}"
                    loading = false
                }
        }
    }

    LaunchedEffect(selectedTab) {
        loadActiveTab(force = false)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(32f),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Explorar Biblioteca",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { loadActiveTab(force = true) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Recarregar", maxLines = 1, softWrap = false)
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = PinkActionBg,
                        modifier = Modifier.clickable(onClick = onClose),
                    ) {
                        Text(
                            text = "Fechar",
                            color = PinkActionFg,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Livros", maxLines = 1, softWrap = false) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Temas", maxLines = 1, softWrap = false) },
                )
            }

            if (statusMsg != null) {
                Text(
                    text = statusMsg ?: "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (errorMsg != null) {
                Text(
                    text = errorMsg ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            if (loading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val items = (if (selectedTab == 0) books else themes).orEmpty()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items.forEach { item ->
                        val installed = if (selectedTab == 0) {
                            installedBookIds.contains(item.id)
                        } else {
                            isThemeInstalled(item.id)
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val sizeLabel = if (item.sizeBytes >= 1024) {
                                        "${item.sizeBytes / 1024} KB"
                                    } else {
                                        "${item.sizeBytes} B"
                                    }
                                    Text(
                                        text = "v${item.version} • $sizeLabel" +
                                            if (installed) " • Instalado" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    enabled = downloadingId == null,
                                    onClick = {
                                        downloadingId = item.id
                                        errorMsg = null
                                        statusMsg = "Baixando e verificando SHA-256..."
                                        scope.launch {
                                            runCatching {
                                                val bytes = CatalogClient.downloadVerified(
                                                    item.downloadUrl,
                                                    item.sha256,
                                                )
                                                if (selectedTab == 0) {
                                                    onImportBookBytes(bytes)
                                                } else {
                                                    onImportThemeBytes(bytes)
                                                }
                                            }.onSuccess {
                                                statusMsg = "'${item.title}' instalado com SHA-256 verificado."
                                                downloadingId = null
                                            }.onFailure { err ->
                                                errorMsg = err.message ?: "Erro ao baixar ${item.title}"
                                                statusMsg = null
                                                downloadingId = null
                                            }
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(
                                        text = if (downloadingId == item.id) {
                                            "..."
                                        } else if (installed) {
                                            "Atualizar"
                                        } else {
                                            "Baixar"
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
