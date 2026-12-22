package com.readen.legacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_OPEN_READEN = 1001;
    private static final int REQ_OPEN_THEME = 1002;

    private ReaderStateStore stateStore;
    private LibraryStore libraryStore;
    private ThemeStore themeStore;
    private ReaderStateStore.ReaderPrefs prefs;
    private ThemeStore.LoadedCustomTheme activeCustomTheme;
    private ReadenPackageReader.LoadedBook currentBook;
    private ReaderStateStore.ReaderState currentState;
    private ReadenModels.MapUpdate activeMap;

    private MediaPlayer mediaPlayer;
    private String playingSrc;
    private boolean isMuted = false;
    private SeekBar activeSeekBar;
    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final Runnable progressRunnable = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && playingSrc != null) {
                try {
                    if (mediaPlayer.isPlaying() && activeSeekBar != null) {
                        int dur = mediaPlayer.getDuration();
                        if (dur > 0) {
                            activeSeekBar.setProgress((int) ((mediaPlayer.getCurrentPosition() * 100L) / dur));
                        }
                    }
                } catch (IllegalStateException ignored) {
                }
                progressHandler.postDelayed(this, 200);
            }
        }
    };

    private FrameLayout rootContainer;
    private ImageView imgBgTile;
    private ScrollView scrollReader;
    private LinearLayout emptyContainer;
    private TextView txtEmptyState;
    private LinearLayout containerLibrary;
    private Button btnOpenEmpty;
    private Button btnImportThemeEmpty;
    private TextView txtThemeStatus;
    private TextView txtSceneTitle;
    private LinearLayout containerBlocks;
    private LinearLayout cardEnding;
    private Button btnRestart;
    private FrameLayout topBranchZone;
    private LinearLayout bottomBranchZone;
    private TextView btnReturnTrunk;

    private FrameLayout onboardingOverlay;
    private SpotlightView spotlightView;
    private TextView txtOnboardTitle;
    private TextView txtOnboardStep;
    private TextView txtOnboardDesc;
    private Button btnOnboardSkip;
    private Button btnOnboardNext;
    private int onboardStepIndex = 0;

    private final List<View> protectedViews = new ArrayList<View>();
    private View firstAudioPillView = null;
    private int activeParagraphIdx = 0;
    private int anchorBlockIdx = 0;
    private List<SceneChunker.SceneChunk> currentChunks = null;

    private float downX;
    private float downY;
    private boolean downInTopZone = false;
    private long downTimeMs = 0L;
    private int touchSlop;
    private boolean menuOpen = false;

    private static final String[][] ONBOARD_STEPS = new String[][]{
            {"Go Back", "Tap left to go back"},
            {"Go Forward", "Tap right to go forward"},
            {"Reader Menu", "Swipe down for menu, Atlas, audio toggles, and font settings"},
            {"Story Branches", "Tap the styled top/bottom strip when a scene offers a branch"},
            {"Audio Player", "Compact audio player — tap without turning the page; hide or enable transcripts in the menu"}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyImmersiveFullscreen();

        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        stateStore = new ReaderStateStore(getApplicationContext());
        libraryStore = new LibraryStore(getApplicationContext());
        themeStore = new ThemeStore(getApplicationContext());
        prefs = stateStore.loadPrefs();
        activeCustomTheme = themeStore.loadTheme(prefs.activeCustomThemeId);

        rootContainer = (FrameLayout) findViewById(R.id.rootContainer);
        imgBgTile = (ImageView) findViewById(R.id.imgBgTile);
        scrollReader = (ScrollView) findViewById(R.id.scrollReader);
        emptyContainer = (LinearLayout) findViewById(R.id.emptyContainer);
        txtEmptyState = (TextView) findViewById(R.id.txtEmptyState);
        containerLibrary = (LinearLayout) findViewById(R.id.containerLibrary);
        btnOpenEmpty = (Button) findViewById(R.id.btnOpenEmpty);
        btnImportThemeEmpty = (Button) findViewById(R.id.btnImportThemeEmpty);
        txtThemeStatus = (TextView) findViewById(R.id.txtThemeStatus);

        btnImportThemeEmpty.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchFilePicker(REQ_OPEN_THEME);
            }
        });
        txtSceneTitle = (TextView) findViewById(R.id.txtSceneTitle);
        containerBlocks = (LinearLayout) findViewById(R.id.containerBlocks);
        cardEnding = (LinearLayout) findViewById(R.id.cardEnding);
        btnRestart = (Button) findViewById(R.id.btnRestart);
        topBranchZone = (FrameLayout) findViewById(R.id.topBranchZone);
        bottomBranchZone = (LinearLayout) findViewById(R.id.bottomBranchZone);
        btnReturnTrunk = (TextView) findViewById(R.id.btnReturnTrunk);
        btnReturnTrunk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentBook != null && currentState != null && !currentState.branchStack.isEmpty()) {
                    String origin = currentState.branchStack.get(0);
                    int originChunk = currentState.branchChunkStack.isEmpty()
                            ? 0
                            : Math.max(0, currentState.branchChunkStack.get(0));
                    currentState.branchStack.clear();
                    currentState.branchChunkStack.clear();
                    currentState.historyStack = buildTrunkPathTo(origin);
                    currentState.historyChunks = new ArrayList<Integer>(currentState.historyStack.size());
                    for (int k = 0; k < currentState.historyStack.size(); k++) {
                        currentState.historyChunks.add(
                                k == currentState.historyStack.size() - 1 ? originChunk : -1);
                    }
                    enterScene(origin, currentState, false, originChunk);
                }
            }
        });

        onboardingOverlay = (FrameLayout) findViewById(R.id.onboardingOverlay);
        spotlightView = (SpotlightView) findViewById(R.id.spotlightView);
        txtOnboardTitle = (TextView) findViewById(R.id.txtOnboardTitle);
        txtOnboardStep = (TextView) findViewById(R.id.txtOnboardStep);
        txtOnboardDesc = (TextView) findViewById(R.id.txtOnboardDesc);
        btnOnboardSkip = (Button) findViewById(R.id.btnOnboardSkip);
        btnOnboardNext = (Button) findViewById(R.id.btnOnboardNext);

        btnOpenEmpty.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchFilePicker(REQ_OPEN_READEN);
            }
        });

        btnRestart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (currentBook == null) return;
                boolean keepFreeMode = currentState != null && currentState.freeMode;
                stateStore.clear(currentBook.manifest.id);
                ReaderStateStore.ReaderState fresh = new ReaderStateStore.ReaderState(
                        currentBook.manifest.entryScene,
                        new ArrayList<String>(),
                        new ArrayList<String>(),
                        new HashSet<String>(),
                        new HashSet<String>(),
                        new LinkedHashMap<String, String>(),
                        keepFreeMode);
                activeMap = null;
                enterScene(currentBook.manifest.entryScene, fresh, false);
            }
        });

        btnOnboardSkip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishOnboarding();
            }
        });

        btnOnboardNext.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (onboardStepIndex >= ONBOARD_STEPS.length - 1) {
                    finishOnboarding();
                } else {
                    onboardStepIndex++;
                    renderOnboardingStep();
                }
            }
        });

        Intent launchIntent = getIntent();
        if (launchIntent != null && Intent.ACTION_VIEW.equals(launchIntent.getAction()) && launchIntent.getData() != null) {
            handleIncomingUri(launchIntent.getData());
        } else {
            restoreLastBook();
        }
        renderCurrentScene();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            handleIncomingUri(intent.getData());
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersiveFullscreen();
        }
    }

    @Override
    protected void onPause() {
        persistNow();
        super.onPause();
    }

    @Override
    protected void onStop() {
        persistNow();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        stopAudio();
        super.onDestroy();
    }

    private void applyImmersiveFullscreen() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    private void persistNow() {
        if (stateStore == null) return;
        stateStore.savePrefs(prefs);
        if (currentBook != null && currentState != null) {
            stateStore.save(currentBook.manifest.id, currentState);
        }
    }

    private void restoreLastBook() {
        ReadenPackageReader.LoadedBook cached = ReadenPackageReader.loadFromCache(getApplicationContext());
        if (cached != null) {
            applyLoadedBook(cached);
            return;
        }
        String lastUri = stateStore.loadLastBookUri();
        if (lastUri != null) {
            try {
                loadPackage(Uri.parse(lastUri));
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (currentBook != null
                && !menuOpen
                && onboardingOverlay.getVisibility() != View.VISIBLE) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = ev.getRawX();
                downY = ev.getRawY();
                downTimeMs = System.currentTimeMillis();
                int[] loc = new int[2];
                rootContainer.getLocationOnScreen(loc);
                float localDownY = downY - loc[1];
                downInTopZone = localDownY <= dp(64) + getStatusBarHeightPx();
            } else if (action == MotionEvent.ACTION_UP) {
                float upX = ev.getRawX();
                float upY = ev.getRawY();
                float dx = upX - downX;
                float dy = upY - downY;

                // Top-header swipe-down gesture (angular dominance dy > dx * 1.8) or top-band long-press fallback
                if (downInTopZone && dy > dp(48) && dy > Math.abs(dx) * 1.8f) {
                    showReaderMenu();
                    return true;
                }
                if (downInTopZone
                        && !isInsideProtectedView(upX, upY)
                        && Math.abs(dx) < touchSlop
                        && Math.abs(dy) < touchSlop
                        && (System.currentTimeMillis() - downTimeMs) >= 500L) {
                    showReaderMenu();
                    return true;
                }

                // Geometry-based linear tap routing (20% left back, 40% right forward)
                if (Math.abs(dx) < touchSlop && Math.abs(dy) < touchSlop) {
                    if (!isInsideProtectedView(upX, upY)) {
                        int width = rootContainer.getWidth();
                        if (width > 0) {
                            if (upX < width * 0.20f) {
                                goBack();
                            } else if (upX > width * 0.60f) {
                                goNext();
                            }
                        }
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private int getStatusBarHeightPx() {
        int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? getResources().getDimensionPixelSize(resId) : 0;
    }

    private boolean isInsideProtectedView(float rawX, float rawY) {
        if (isPointInside(rawX, rawY, topBranchZone)) return true;
        if (isPointInside(rawX, rawY, bottomBranchZone)) return true;
        for (View v : protectedViews) {
            if (isPointInside(rawX, rawY, v)) return true;
        }
        return false;
    }

    private static boolean isPointInside(float rawX, float rawY, View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return false;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return rawX >= loc[0]
                && rawX <= loc[0] + v.getWidth()
                && rawY >= loc[1]
                && rawY <= loc[1] + v.getHeight();
    }

    private void launchFilePicker(int reqCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, reqCode);
        } catch (ActivityNotFoundException ex) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("*/*");
            startActivityForResult(Intent.createChooser(fallback, "Abrir arquivo"), reqCode);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            if (requestCode == REQ_OPEN_READEN) {
                try {
                    getContentResolver().takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {
                }
                stateStore.saveLastBookUri(uri.toString());
                loadPackage(uri);
            } else if (requestCode == REQ_OPEN_THEME) {
                importThemeUri(uri);
            }
        }
    }

    private void handleIncomingUri(Uri uri) {
        boolean isThemeZip = false;
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream != null) {
                java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(new java.io.BufferedInputStream(stream));
                boolean hasManifest = false;
                boolean hasTheme = false;
                try {
                    java.util.zip.ZipEntry entry;
                    while ((entry = zip.getNextEntry()) != null) {
                        String n = entry.getName();
                        if ("manifest.json".equals(n)) hasManifest = true;
                        if ("theme.json".equals(n)) hasTheme = true;
                        zip.closeEntry();
                    }
                } finally {
                    zip.close();
                }
                isThemeZip = !hasManifest && hasTheme;
            }
        } catch (Exception ignored) {
        }
        if (isThemeZip) {
            importThemeUri(uri);
        } else {
            loadPackage(uri);
        }
    }

    private void importThemeUri(Uri uri) {
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream == null) {
                Toast.makeText(this, "Não foi possível abrir o tema.", Toast.LENGTH_LONG).show();
                return;
            }
            ThemeStore.LoadedCustomTheme loaded;
            try {
                loaded = themeStore.importFromStream(stream);
            } finally {
                stream.close();
            }
            activeCustomTheme = loaded;
            prefs.themeMode = "custom";
            prefs.activeCustomThemeId = loaded.theme.id;
            stateStore.savePrefs(prefs);
            Toast.makeText(this, "Tema ativo: " + loaded.theme.id, Toast.LENGTH_SHORT).show();
            renderCurrentScene();
        } catch (Exception e) {
            Toast.makeText(this, "Erro no tema: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void loadPackage(Uri uri) {
        stopAudio();
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream == null) {
                Toast.makeText(this, "Não foi possível abrir o arquivo.", Toast.LENGTH_LONG).show();
                return;
            }
            ReadenPackageReader.LoadedBook loaded;
            try {
                loaded = libraryStore.importFromStream(stream);
            } finally {
                stream.close();
            }
            stateStore.saveLastBookUri(loaded.manifest.id);
            applyLoadedBook(loaded);
        } catch (Exception e) {
            Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void openLibraryEntry(LibraryStore.LibraryEntry entry) {
        stopAudio();
        try {
            File f = new File(entry.archivePath);
            if (!f.isFile()) {
                Toast.makeText(this, "Arquivo não encontrado.", Toast.LENGTH_LONG).show();
                return;
            }
            FileInputStream fis = new FileInputStream(f);
            ReadenPackageReader.LoadedBook loaded;
            try {
                loaded = ReadenPackageReader.loadFromStream(getApplicationContext(), fis);
            } finally {
                fis.close();
            }
            stateStore.saveLastBookUri(loaded.manifest.id);
            applyLoadedBook(loaded);
        } catch (Exception e) {
            Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void applyLoadedBook(ReadenPackageReader.LoadedBook loaded) {
        currentBook = loaded;
        ReaderStateStore.ReaderState restored =
                stateStore.load(loaded.manifest.id, loaded.manifest.entryScene);
        String sceneId = loaded.scenesById.containsKey(restored.currentSceneId)
                ? restored.currentSceneId
                : loaded.manifest.entryScene;
        activeMap = null;
        ReadenModels.Scene initial = loaded.scenesById.get(sceneId);
        if (initial != null && initial.mapUpdate != null) {
            activeMap = initial.mapUpdate;
        } else {
            ReadenModels.Scene entry = loaded.scenesById.get(loaded.manifest.entryScene);
            if (entry != null) activeMap = entry.mapUpdate;
        }
        int restoredChunk = sceneId.equals(restored.currentSceneId) ? restored.currentChunkIndex : 0;
        enterScene(sceneId, restored, false, restoredChunk);
        if (!prefs.hasSeenOnboarding) {
            startOnboarding();
        }
    }

    private void enterScene(String sceneId, ReaderStateStore.ReaderState state, boolean pushHistory) {
        enterScene(sceneId, state, pushHistory, 0);
    }

    private void enterScene(
            String sceneId,
            ReaderStateStore.ReaderState state,
            boolean pushHistory,
            int chunkIndex) {
        if (currentBook == null) return;
        ReadenModels.Scene scene = currentBook.scenesById.get(sceneId);
        if (scene == null) return;

        stopAudio();
        activeParagraphIdx = 0;
        if (scene.mapUpdate != null) {
            activeMap = scene.mapUpdate;
        }
        for (ReadenModels.Block block : scene.blocks) {
            if ("map_update".equals(block.type) && block.entityId != null && block.assetState != null) {
                state.entityStates.put(block.entityId, block.assetState);
            } else if ("text".equals(block.type) && block.text != null) {
                InlineTagParser.ParsedTextBlock parsed = InlineTagParser.parse(block.text);
                for (InlineTagParser.MapPair mp : parsed.mapUpdates) {
                    state.entityStates.put(mp.entityId, mp.assetState);
                }
            }
        }

        boolean isTrunkNode = scene.isCover || "cover".equals(scene.id);
        if (!isTrunkNode && currentBook.toc != null) {
            for (ReadenModels.TocEntry te : currentBook.toc) {
                if (scene.id.equals(te.id) && te.order == 0) {
                    isTrunkNode = true;
                    break;
                }
            }
        }
        while (state.historyChunks.size() < state.historyStack.size()) {
            state.historyChunks.add(
                    state.historyChunks.size() == state.historyStack.size() - 1 ? state.currentChunkIndex : -1);
        }
        if (state.historyChunks.size() > state.historyStack.size()) {
            state.historyChunks = new ArrayList<Integer>(
                    state.historyChunks.subList(0, state.historyStack.size()));
        }

        if (pushHistory) {
            if (!state.historyChunks.isEmpty()) {
                state.historyChunks.set(state.historyChunks.size() - 1, state.currentChunkIndex);
            }
            if (isTrunkNode) {
                state.historyStack = buildTrunkPathTo(scene.id);
                state.historyChunks = new ArrayList<Integer>(state.historyStack.size());
                for (int k = 0; k < state.historyStack.size(); k++) {
                    state.historyChunks.add(
                            k == state.historyStack.size() - 1 ? Math.max(0, chunkIndex) : -1);
                }
            } else if (state.historyStack.isEmpty()
                    || !scene.id.equals(state.historyStack.get(state.historyStack.size() - 1))) {
                state.historyStack.add(scene.id);
                state.historyChunks.add(Math.max(0, chunkIndex));
            }
        }
        if (isTrunkNode) {
            state.branchStack.clear();
            state.branchChunkStack.clear();
        } else {
            int idx = state.branchStack.indexOf(scene.id);
            if (idx >= 0) {
                state.branchStack = new ArrayList<String>(state.branchStack.subList(0, idx));
                if (state.branchChunkStack.size() >= idx) {
                    state.branchChunkStack = new ArrayList<Integer>(state.branchChunkStack.subList(0, idx));
                }
            }
        }
        List<SceneChunker.SceneChunk> initialChunks = SceneChunker.partition(scene, buildChunkConfig(scene, Typeface.SANS_SERIF));
        int maxChunk = Math.max(0, initialChunks.size() - 1);
        state.currentChunkIndex = Math.max(0, Math.min(chunkIndex, maxChunk));
        anchorBlockIdx = initialChunks.get(state.currentChunkIndex).startBlockIndex;
        state.currentSceneId = scene.id;
        state.visitedScenes.add(scene.id);
        state.flags.addAll(scene.setFlags);
        currentState = state;
        stateStore.save(currentBook.manifest.id, state);
        libraryStore.updateProgress(currentBook.manifest.id, scene.id, state.visitedScenes.size());

        renderCurrentScene();
        scrollReader.post(new Runnable() {
            @Override
            public void run() {
                scrollReader.scrollTo(0, 0);
            }
        });
    }

    private List<String> buildTrunkPathTo(String targetId) {
        List<String> path = new ArrayList<String>();
        if (currentBook == null) {
            path.add(targetId);
            return path;
        }
        Set<String> seen = new HashSet<String>();
        String cursor = currentBook.manifest.entryScene;
        while (cursor != null && seen.add(cursor)) {
            path.add(cursor);
            if (targetId.equals(cursor)) return path;
            ReadenModels.Scene s = currentBook.scenesById.get(cursor);
            cursor = s != null ? s.next : null;
        }
        List<String> fallback = new ArrayList<String>();
        fallback.add(targetId);
        return fallback;
    }

    private SceneChunker.LayoutConfig buildChunkConfig(ReadenModels.Scene scene, Typeface tf) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int widthPx = rootContainer != null && rootContainer.getWidth() > 0
                ? rootContainer.getWidth()
                : dm.widthPixels;
        int heightPx = rootContainer != null && rootContainer.getHeight() > 0
                ? rootContainer.getHeight()
                : dm.heightPixels;
        int extraBottom = (scene != null && (scene.branches.size() > 1 || scene.choices.size() > 1)) ? dp(48) : 0;
        int usableW = Math.max(200, widthPx - dp(44));
        int usableH = Math.max(240, heightPx - dp(120) - extraBottom);

        TextPaint tp = new TextPaint();
        tp.setAntiAlias(true);
        tp.setTypeface(tf != null ? tf : Typeface.SANS_SERIF);
        tp.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, prefs.fontSizeSp, dm));

        SceneChunker.LayoutConfig cfg = new SceneChunker.LayoutConfig();
        cfg.usableWidthPx = usableW;
        cfg.usableHeightPx = usableH;
        cfg.firstChunkHeaderPx = dp(84);
        cfg.continuationHeaderPx = dp(34);
        cfg.footerReservePx = dp(scene != null && scene.isEnding ? 112 : 56);
        cfg.blockSpacingPx = dp(14);
        cfg.audioCueHeightPx = dp(56);
        cfg.inlineImageHeightPx = Math.min(dp(220), (int) (usableH * 0.45f));
        cfg.spoilerButtonHeightPx = dp(48);
        cfg.mapBadgeHeightPx = dp(28);
        cfg.showAudioBlocks = prefs.showAudioBlocks;
        cfg.textPaint = tp;
        cfg.lineSpacingMult = prefs.lineSpacingMult;
        return cfg;
    }

    private void goBack() {
        if (currentBook == null || currentState == null) return;
        if (!prefs.continuousScroll && currentState.currentChunkIndex > 0) {
            currentState.currentChunkIndex -= 1;
            if (currentChunks != null && currentState.currentChunkIndex < currentChunks.size()) {
                anchorBlockIdx = currentChunks.get(currentState.currentChunkIndex).startBlockIndex;
            }
            stateStore.save(currentBook.manifest.id, currentState);
            renderCurrentScene();
            scrollReader.post(new Runnable() {
                @Override
                public void run() {
                    scrollReader.scrollTo(0, 0);
                }
            });
            return;
        }
        if (currentState.historyStack.size() > 1) {
            currentState.historyStack.remove(currentState.historyStack.size() - 1);
            if (currentState.historyChunks.size() > currentState.historyStack.size()) {
                currentState.historyChunks.remove(currentState.historyChunks.size() - 1);
            }
            String prevId = currentState.historyStack.get(currentState.historyStack.size() - 1);
            int recordedChunk = !currentState.historyChunks.isEmpty()
                    ? currentState.historyChunks.get(currentState.historyChunks.size() - 1)
                    : -1;
            ReadenModels.Scene prevScene = currentBook.scenesById.get(prevId);
            int targetChunk;
            if (prefs.continuousScroll) {
                targetChunk = 0;
            } else if (recordedChunk >= 0) {
                targetChunk = recordedChunk;
            } else if (prevScene != null) {
                targetChunk = Math.max(0, SceneChunker.partition(prevScene, buildChunkConfig(prevScene, Typeface.SANS_SERIF)).size() - 1);
            } else {
                targetChunk = 0;
            }
            enterScene(prevId, currentState, false, targetChunk);
        }
    }

    private void goNext() {
        if (currentBook == null || currentState == null) return;
        ReadenModels.Scene scene = currentBook.scenesById.get(currentState.currentSceneId);
        if (scene == null) return;
        List<SceneChunker.SceneChunk> chunks = currentChunks != null
                ? currentChunks
                : SceneChunker.partition(scene, buildChunkConfig(scene, Typeface.SANS_SERIF));
        if (!prefs.continuousScroll && currentState.currentChunkIndex < chunks.size() - 1) {
            currentState.currentChunkIndex += 1;
            anchorBlockIdx = chunks.get(currentState.currentChunkIndex).startBlockIndex;
            stateStore.save(currentBook.manifest.id, currentState);
            renderCurrentScene();
            scrollReader.post(new Runnable() {
                @Override
                public void run() {
                    scrollReader.scrollTo(0, 0);
                }
            });
            return;
        }
        if (scene.next != null) {
            enterScene(scene.next, currentState, true, 0);
        }
    }

    private static ReadenModels.NodeStyle resolveBuiltInStyle(String styleId) {
        ReadenModels.NodeStyle ns = new ReadenModels.NodeStyle();
        if ("paper".equals(styleId)) {
            ns.palette.put("background", "#FAF8F5");
            ns.palette.put("text", "#1A1A1A");
            ns.palette.put("accent", "#8A4B38");
            ns.palette.put("audio_bar", "#EDE8DF");
            return ns;
        } else if ("night".equals(styleId)) {
            ns.palette.put("background", "#14171C");
            ns.palette.put("text", "#E6E8EC");
            ns.palette.put("accent", "#81A1C1");
            ns.palette.put("audio_bar", "#21262E");
            return ns;
        } else if ("high_contrast".equals(styleId)) {
            ns.palette.put("background", "#000000");
            ns.palette.put("text", "#FFFFFF");
            ns.palette.put("accent", "#FFD600");
            ns.palette.put("audio_bar", "#1A1A1A");
            return ns;
        }
        return null;
    }

    private static int parseColorOr(String hex, int fallback) {
        if (hex == null || hex.trim().isEmpty()) return fallback;
        try {
            return Color.parseColor(hex.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static Bitmap sliceTile(
            File rootDir,
            ReadenModels.NodeStyle nodeStyle,
            ReadenModels.BookTheme theme,
            String... names) {
        if (rootDir == null) return null;
        if (nodeStyle != null && nodeStyle.tilemap != null) {
            File f = ReadenPackageReader.resolveAssetFile(rootDir, nodeStyle.tilemap);
            Bitmap bmp = sliceFromSheet(f, nodeStyle.regions, names);
            if (bmp != null) return bmp;
        }
        if (theme != null && theme.tilemap != null && theme.tilemap.src != null) {
            File f = ReadenPackageReader.resolveAssetFile(rootDir, theme.tilemap.src);
            return sliceFromSheet(f, theme.tilemap.regions, names);
        }
        return null;
    }

    private static Bitmap sliceFromSheet(
            File sheetFile,
            Map<String, ReadenModels.TileRect> regions,
            String... names) {
        if (!sheetFile.isFile() || regions == null) return null;
        ReadenModels.TileRect rect = null;
        for (String n : names) {
            rect = regions.get(n);
            if (rect != null) break;
        }
        if (rect == null || rect.w <= 0 || rect.h <= 0) return null;
        Bitmap sheet = BitmapFactory.decodeFile(sheetFile.getAbsolutePath());
        if (sheet == null) return null;
        if (rect.x < 0 || rect.y < 0 || rect.x + rect.w > sheet.getWidth()
                || rect.y + rect.h > sheet.getHeight()) {
            return null;
        }
        return Bitmap.createBitmap(sheet, rect.x, rect.y, rect.w, rect.h);
    }

    private void renderCurrentScene() {
        protectedViews.clear();
        firstAudioPillView = null;

        if (currentBook == null || currentState == null) {
            emptyContainer.setVisibility(View.VISIBLE);
            txtSceneTitle.setVisibility(View.GONE);
            containerBlocks.removeAllViews();
            cardEnding.setVisibility(View.GONE);
            topBranchZone.setVisibility(View.GONE);
            bottomBranchZone.setVisibility(View.GONE);
            imgBgTile.setVisibility(View.GONE);
            rootContainer.setBackgroundColor(0xFFFAF8F5);
            if (txtThemeStatus != null) {
                String status = "custom".equals(prefs.themeMode) && activeCustomTheme != null
                        ? "Tema ativo: Personalizado (" + activeCustomTheme.theme.id + ")"
                        : "Tema ativo: Padrão do livro";
                txtThemeStatus.setText(status + " • v" + BuildConfig.VERSION_NAME);
            }
            renderLibraryShelf();
            return;
        }

        ReadenModels.Scene scene = currentBook.scenesById.get(currentState.currentSceneId);
        if (scene == null) return;

        boolean useCustomTheme = "custom".equals(prefs.themeMode) && activeCustomTheme != null;

        // Resolve \style -> manifest.theme -> app default (or custom .readentheme)
        String activeStyleId = null;
        if (!useCustomTheme) {
            for (ReadenModels.Block b : scene.blocks) {
                if ("text".equals(b.type) && b.text != null) {
                    String sid = InlineTagParser.parse(b.text).styleId;
                    if (sid != null) {
                        activeStyleId = sid;
                        break;
                    }
                }
            }
        }
        ReadenModels.NodeStyle nodeStyle = null;
        if (!useCustomTheme && activeStyleId != null) {
            nodeStyle = currentBook.manifest.styles.get(activeStyleId);
            if (nodeStyle == null) {
                nodeStyle = resolveBuiltInStyle(activeStyleId);
            }
        }
        ReadenModels.BookTheme theme = useCustomTheme ? activeCustomTheme.theme : currentBook.manifest.theme;
        File themeRootDir = useCustomTheme ? activeCustomTheme.rootDir : currentBook.rootDir;

        int bgColor = parseColorOr(
                nodeStyle != null && nodeStyle.palette.containsKey("background")
                        ? nodeStyle.palette.get("background")
                        : (theme != null ? theme.palette.get("background") : null),
                0xFFFAF8F5);
        int textColor = parseColorOr(
                nodeStyle != null && nodeStyle.palette.containsKey("text")
                        ? nodeStyle.palette.get("text")
                        : (theme != null ? theme.palette.get("text") : null),
                0xFF1A1A1A);
        int accentColor = parseColorOr(
                nodeStyle != null && nodeStyle.palette.containsKey("accent")
                        ? nodeStyle.palette.get("accent")
                        : (theme != null ? theme.palette.get("accent") : null),
                0xFF8A4B38);
        int audioBarColor = parseColorOr(
                nodeStyle != null && nodeStyle.palette.containsKey("audio_bar")
                        ? nodeStyle.palette.get("audio_bar")
                        : (theme != null ? theme.palette.get("audio_bar") : null),
                0xFFEAE6DF);

        rootContainer.setBackgroundColor(bgColor);
        Bitmap bgTile = sliceTile(themeRootDir, nodeStyle, theme, "bg", "background", "bg_canvas");
        if (bgTile != null) {
            imgBgTile.setImageBitmap(bgTile);
            imgBgTile.setVisibility(View.VISIBLE);
        } else {
            imgBgTile.setVisibility(View.GONE);
        }

        String effectiveFont = (prefs.useBookFont && "sans".equals(prefs.fontFamily) && theme != null && theme.fontFamily != null)
                ? theme.fontFamily
                : prefs.fontFamily;
        Typeface tf = Typeface.SANS_SERIF;
        if ("serif".equals(effectiveFont)) tf = Typeface.SERIF;
        else if ("mono".equals(effectiveFont)) tf = Typeface.MONOSPACE;

        if (prefs.useBookFont) {
            String fontPath = (nodeStyle != null && nodeStyle.fontFile != null)
                    ? nodeStyle.fontFile
                    : (theme != null ? theme.fontFile : null);
            if (fontPath != null) {
                File ff = ReadenPackageReader.resolveAssetFile(themeRootDir, fontPath);
                if (ff.isFile()) {
                    try {
                        tf = Typeface.createFromFile(ff);
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        List<SceneChunker.SceneChunk> chunks = SceneChunker.partition(scene, buildChunkConfig(scene, tf));
        currentChunks = chunks;
        int clampedChunkIdx = prefs.continuousScroll
                ? Math.max(0, Math.min(currentState.currentChunkIndex, chunks.size() - 1))
                : SceneChunker.findChunkForAnchor(chunks, anchorBlockIdx);
        clampedChunkIdx = Math.max(0, Math.min(clampedChunkIdx, chunks.size() - 1));
        if (currentState.currentChunkIndex != clampedChunkIdx) {
            currentState.currentChunkIndex = clampedChunkIdx;
            stateStore.save(currentBook.manifest.id, currentState);
        }
        SceneChunker.SceneChunk activeChunk = chunks.get(clampedChunkIdx);
        List<ReadenModels.Block> activeBlocks = prefs.continuousScroll
                ? scene.blocks
                : activeChunk.blocks;

        final boolean allowScroll = prefs.continuousScroll || activeChunk.isOversized;
        scrollReader.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return !allowScroll;
            }
        });
        if (!allowScroll) {
            scrollReader.scrollTo(0, 0);
        }

        boolean isCoverPage = scene.isCover || "cover".equals(scene.id);
        emptyContainer.setVisibility(View.GONE);
        txtSceneTitle.setVisibility(View.VISIBLE);
        txtSceneTitle.setText(scene.title);
        if (prefs.continuousScroll || clampedChunkIdx == 0) {
            txtSceneTitle.setTypeface(tf, Typeface.BOLD);
            txtSceneTitle.setTextSize(isCoverPage ? 28f : 22f);
            txtSceneTitle.setGravity(isCoverPage ? Gravity.CENTER_HORIZONTAL : Gravity.START);
            txtSceneTitle.setTextColor(scene.pageStyle != null ? accentColor : textColor);
        } else {
            txtSceneTitle.setTypeface(tf, Typeface.NORMAL);
            txtSceneTitle.setTextSize(13f);
            txtSceneTitle.setGravity(Gravity.START);
            txtSceneTitle.setTextColor(Color.argb(140, Color.red(textColor), Color.green(textColor), Color.blue(textColor)));
        }

        containerBlocks.removeAllViews();
        LinearLayout bodyTarget = containerBlocks;
        if (scene.pageStyle != null && !scene.pageStyle.trim().isEmpty()) {
            LinearLayout highlightBox = new LinearLayout(this);
            highlightBox.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(Color.argb(20, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            gd.setStroke(dp(1), Color.argb(100, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            gd.setCornerRadius(dp(10));
            highlightBox.setBackground(gd);
            highlightBox.setPadding(dp(14), dp(14), dp(14), dp(14));
            containerBlocks.addView(highlightBox);
            bodyTarget = highlightBox;
        }

        int textIdx = 0;
        for (ReadenModels.Block block : activeBlocks) {
            if ("text".equals(block.type) && block.text != null) {
                InlineTagParser.ParsedTextBlock parsed = InlineTagParser.parse(block.text);
                if (!parsed.cleanText.isEmpty()) {
                    final int myIdx = textIdx++;
                    TextView tv = new TextView(this);
                    tv.setText(RichTextParser.parse(parsed.cleanText, effectiveFont));
                    boolean dimmed = prefs.focusMode && myIdx != activeParagraphIdx;
                    tv.setTextColor(dimmed
                            ? Color.argb(90, Color.red(textColor), Color.green(textColor), Color.blue(textColor))
                            : textColor);
                    tv.setTextSize(prefs.fontSizeSp);
                    tv.setTypeface(tf);
                    tv.setLineSpacing(0f, prefs.lineSpacingMult);
                    tv.setGravity(prefs.justifyText ? Gravity.FILL_HORIZONTAL : Gravity.START);
                    tv.setPadding(0, 0, 0, dp(14));
                    if (prefs.focusMode) {
                        tv.setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                activeParagraphIdx = myIdx;
                                renderCurrentScene();
                            }
                        });
                    }
                    bodyTarget.addView(tv);
                }
                if (prefs.showAudioBlocks) {
                    for (ReadenModels.AudioCue inlineCue : parsed.audioCues) {
                        addSlimAudioPill(bodyTarget, inlineCue, audioBarColor, textColor, accentColor,
                                sliceTile(currentBook.rootDir, nodeStyle, theme, "audio_bar", "audio_bar_bg"));
                    }
                }
                for (InlineTagParser.ImageCue imgCue : parsed.images) {
                    if (imgCue.isSpoiler) {
                        addSpoilerImageButton(bodyTarget, imgCue, accentColor);
                    } else {
                        addInlineImage(bodyTarget, imgCue, textColor);
                    }
                }
            } else if ("audio".equals(block.type) && block.audio != null) {
                if (prefs.showAudioBlocks) {
                    addSlimAudioPill(bodyTarget, block.audio, audioBarColor, textColor, accentColor,
                            sliceTile(currentBook.rootDir, nodeStyle, theme, "audio_bar", "audio_bar_bg"));
                }
            } else if ("map_update".equals(block.type)) {
                TextView badge = new TextView(this);
                badge.setText("Atlas atualizado");
                badge.setTextColor(accentColor);
                badge.setTextSize(12f);
                badge.setPadding(0, 0, 0, dp(10));
                bodyTarget.addView(badge);
            }
        }

        if (!prefs.continuousScroll && chunks.size() > 1) {
            TextView chunkInfo = new TextView(this);
            chunkInfo.setText((clampedChunkIdx + 1) + " / " + chunks.size());
            chunkInfo.setTextColor(Color.argb(140, Color.red(textColor), Color.green(textColor), Color.blue(textColor)));
            chunkInfo.setTextSize(12f);
            chunkInfo.setGravity(Gravity.CENTER_HORIZONTAL);
            chunkInfo.setPadding(0, dp(8), 0, dp(8));
            containerBlocks.addView(chunkInfo);
        }

        cardEnding.setVisibility(
                (scene.isEnding && (prefs.continuousScroll || clampedChunkIdx == chunks.size() - 1))
                        ? View.VISIBLE
                        : View.GONE);
        if (scene.isEnding) {
            protectedViews.add(cardEnding);
        }

        boolean showBranches = prefs.continuousScroll || (clampedChunkIdx == chunks.size() - 1);
        renderBranchZones(scene, nodeStyle, theme, themeRootDir, showBranches);
        int bottomSafePad = bottomBranchZone.getVisibility() == View.VISIBLE ? dp(56) : dp(20);
        containerBlocks.setPadding(
                containerBlocks.getPaddingLeft(),
                containerBlocks.getPaddingTop(),
                containerBlocks.getPaddingRight(),
                bottomSafePad);
        if (currentState != null && !currentState.branchStack.isEmpty()) {
            GradientDrawable chipBg = new GradientDrawable();
            chipBg.setColor(Color.argb(40, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            chipBg.setStroke(dp(1), Color.argb(128, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            chipBg.setCornerRadius(dp(16));
            btnReturnTrunk.setBackground(chipBg);
            btnReturnTrunk.setTextColor(accentColor);
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) btnReturnTrunk.getLayoutParams();
            lp.bottomMargin = bottomBranchZone.getVisibility() == View.VISIBLE ? dp(54) : dp(14);
            btnReturnTrunk.setLayoutParams(lp);
            btnReturnTrunk.setVisibility(View.VISIBLE);
            protectedViews.add(btnReturnTrunk);
        } else {
            btnReturnTrunk.setVisibility(View.GONE);
        }
    }

    private void renderBranchZones(
            ReadenModels.Scene scene,
            ReadenModels.NodeStyle nodeStyle,
            ReadenModels.BookTheme theme,
            File themeRootDir,
            boolean showBranches) {
        List<ReadenModels.Branch> branches = new ArrayList<ReadenModels.Branch>();
        boolean isCoverPage = scene.isCover || "cover".equals(scene.id);
        if (showBranches && !isCoverPage) {
            if (!scene.branches.isEmpty()) {
                branches.addAll(scene.branches);
            } else {
                for (ReadenModels.Choice c : scene.choices) {
                    ReadenModels.Branch b = new ReadenModels.Branch();
                    b.label = c.label;
                    b.target = c.target;
                    b.requireFlags = c.requireFlags;
                    b.timeGate = c.timeGate;
                    branches.add(b);
                }
            }
        }

        topBranchZone.removeAllViews();
        bottomBranchZone.removeAllViews();

        if (branches.isEmpty()) {
            topBranchZone.setVisibility(View.GONE);
            bottomBranchZone.setVisibility(View.GONE);
            return;
        }

        ReadenModels.Branch topBranch = null;
        for (ReadenModels.Branch b : branches) {
            if ("top".equalsIgnoreCase(b.slot)) {
                topBranch = b;
                break;
            }
        }
        if (topBranch == null) topBranch = branches.get(0);

        Bitmap topTile = sliceTile(themeRootDir, nodeStyle, theme, "branch_top", "zone_branch_top", "button");
        topBranchZone.setVisibility(View.VISIBLE);
        topBranchZone.addView(createBranchZoneView(topBranch, "«", topTile));

        List<ReadenModels.Branch> bottomBranches = new ArrayList<ReadenModels.Branch>();
        for (ReadenModels.Branch b : branches) {
            if (b != topBranch) bottomBranches.add(b);
        }

        if (bottomBranches.isEmpty()) {
            bottomBranchZone.setVisibility(View.GONE);
        } else {
            Bitmap botTile = sliceTile(themeRootDir, nodeStyle, theme, "branch_bottom", "zone_branch_bottom", "branch_top", "button");
            bottomBranchZone.setVisibility(View.VISIBLE);
            for (ReadenModels.Branch b : bottomBranches) {
                View v = createBranchZoneView(b, "»", botTile);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                v.setLayoutParams(lp);
                bottomBranchZone.addView(v);
            }
        }
    }

    private View createBranchZoneView(final ReadenModels.Branch branch, String glyph, Bitmap tile) {
        boolean locked = isBranchLocked(branch);
        FrameLayout frame = new FrameLayout(this);
        frame.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        if (tile != null && !locked) {
            BitmapDrawable bd = new BitmapDrawable(getResources(), tile);
            bd.setAlpha(215);
            frame.setBackground(bd);
        } else {
            frame.setBackgroundColor(locked ? 0x70E3F2FD : 0xD9E3F2FD);
        }

        TextView tv = new TextView(this);
        tv.setText(locked ? "⊘" : glyph);
        tv.setTextColor(locked ? 0x661565C0 : 0xFF1565C0);
        tv.setTextSize(18f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        frame.addView(tv);

        if (!locked) {
            frame.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (currentState != null) {
                        currentState.branchStack.add(currentState.currentSceneId);
                        currentState.branchChunkStack.add(currentState.currentChunkIndex);
                    }
                    enterScene(branch.target, currentState, true);
                }
            });
        }
        return frame;
    }

    private boolean isBranchLocked(ReadenModels.Branch branch) {
        for (String req : branch.requireFlags) {
            if (!currentState.flags.contains(req)) return true;
        }
        if (branch.timeGate != null && !(currentState.freeMode && branch.timeGate.freeModeAllowed)) {
            return true;
        }
        return false;
    }

    private void addSlimAudioPill(
            LinearLayout parent,
            final ReadenModels.AudioCue cue,
            int barColor,
            int textColor,
            int accentColor,
            Bitmap barTile) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams wrapLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wrapLp.bottomMargin = dp(12);
        wrapper.setLayoutParams(wrapLp);

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(8), dp(4), dp(8), dp(4));

        if (barTile != null) {
            BitmapDrawable bd = new BitmapDrawable(getResources(), barTile);
            bd.setAlpha(150);
            pill.setBackground(bd);
        } else {
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(barColor);
            gd.setCornerRadius(dp(24));
            gd.setStroke(dp(1), Color.argb(90, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
            pill.setBackground(gd);
        }

        final File audioFile = ReadenPackageReader.resolveAssetFile(currentBook.rootDir, cue.src);
        boolean isPlayingThis = cue.src.equals(playingSrc);

        Button playBtn = new Button(this);
        playBtn.setText(isPlayingThis ? "❚❚" : "▶");
        playBtn.setTextColor(textColor);
        playBtn.setBackgroundColor(Color.TRANSPARENT);
        playBtn.setEnabled(audioFile.isFile());
        playBtn.setMinWidth(dp(42));
        playBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAudio(cue, audioFile);
                renderCurrentScene();
            }
        });
        pill.addView(playBtn);

        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(100);
        seekBar.setEnabled(isPlayingThis);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        seekBar.setLayoutParams(sbLp);
        if (isPlayingThis) {
            activeSeekBar = seekBar;
        }
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null && cue.src.equals(playingSrc)) {
                    try {
                        int dur = mediaPlayer.getDuration();
                        if (dur > 0) mediaPlayer.seekTo((dur * progress) / 100);
                    } catch (IllegalStateException ignored) {
                    }
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {}

            @Override
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        pill.addView(seekBar);

        Button muteBtn = new Button(this);
        muteBtn.setText(isMuted ? "🔇" : "🔊");
        muteBtn.setTextColor(textColor);
        muteBtn.setBackgroundColor(Color.TRANSPARENT);
        muteBtn.setMinWidth(dp(42));
        muteBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                isMuted = !isMuted;
                if (mediaPlayer != null) {
                    float vol = isMuted ? 0f : 1f;
                    try {
                        mediaPlayer.setVolume(vol, vol);
                    } catch (IllegalStateException ignored) {
                    }
                }
                renderCurrentScene();
            }
        });
        pill.addView(muteBtn);

        wrapper.addView(pill);
        if (prefs.showTranscripts && cue.transcript != null && !cue.transcript.trim().isEmpty()) {
            TextView tr = new TextView(this);
            tr.setText(cue.transcript);
            tr.setTextColor(textColor);
            tr.setTextSize(13f);
            tr.setPadding(dp(8), dp(4), dp(8), 0);
            wrapper.addView(tr);
        }

        parent.addView(wrapper);
        protectedViews.add(pill);
        if (firstAudioPillView == null) {
            firstAudioPillView = pill;
        }
    }

    private void addInlineImage(LinearLayout parent, InlineTagParser.ImageCue cue, int textColor) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        box.setLayoutParams(lp);

        File f = ReadenPackageReader.resolveAssetFile(currentBook.rootDir, cue.src);
        Bitmap bmp = f.isFile() ? BitmapFactory.decodeFile(f.getAbsolutePath()) : null;
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            box.addView(iv);
        } else {
            TextView missing = new TextView(this);
            missing.setText("[Imagem indisponível: " + cue.src + "]");
            missing.setTextColor(textColor);
            missing.setTextSize(13f);
            box.addView(missing);
        }

        if (cue.captionOrLabel != null) {
            TextView cap = new TextView(this);
            cap.setText(cue.captionOrLabel);
            cap.setTextColor(textColor);
            cap.setTextSize(12f);
            cap.setPadding(0, dp(4), 0, 0);
            box.addView(cap);
        }

        parent.addView(box);
        protectedViews.add(box);
    }

    private void addSpoilerImageButton(LinearLayout parent, final InlineTagParser.ImageCue cue, int accentColor) {
        Button btn = new Button(this);
        btn.setText(cue.captionOrLabel != null ? cue.captionOrLabel : "Ver imagem");
        btn.setTextColor(accentColor);
        btn.setMinHeight(dp(44));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSpoilerImageDialog(cue);
            }
        });
        parent.addView(btn);
        protectedViews.add(btn);
    }

    private void showSpoilerImageDialog(InlineTagParser.ImageCue cue) {
        File f = ReadenPackageReader.resolveAssetFile(currentBook.rootDir, cue.src);
        WebView web = new WebView(this);
        web.setBackgroundColor(0xFF1A1D24);
        web.getSettings().setBuiltInZoomControls(true);
        web.getSettings().setDisplayZoomControls(false);

        if (f.isFile()) {
            String html = "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=5,user-scalable=yes'/>"
                    + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#1a1d24;display:flex;align-items:center;justify-content:center;}"
                    + "img{max-width:100%;max-height:100%;object-fit:contain;}</style></head>"
                    + "<body><img src='" + f.getName() + "'/></body></html>";
            web.loadDataWithBaseURL("file://" + f.getParentFile().getAbsolutePath() + "/", html, "text/html", "utf-8", null);
        } else {
            web.loadData("<body style='background:#1a1d24;color:#fff;padding:24px;'>Imagem não encontrada: " + cue.src + "</body>", "text/html", "utf-8");
        }

        new AlertDialog.Builder(this)
                .setTitle(cue.captionOrLabel != null ? cue.captionOrLabel : "Imagem")
                .setView(web)
                .setPositiveButton("Fechar", null)
                .show();
    }

    private void showReaderMenu() {
        menuOpen = true;
        ScrollView menuScroll = new ScrollView(this);
        menuScroll.setVerticalScrollBarEnabled(true);
        menuScroll.setScrollbarFadingEnabled(false);
        menuScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(12), dp(18), dp(12));
        menuScroll.addView(panel, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));

        final TextView fontLabel = new TextView(this);
        fontLabel.setText("Tamanho da fonte: " + Math.round(prefs.fontSizeSp) + " sp");
        panel.addView(fontLabel);

        LinearLayout fontRow = new LinearLayout(this);
        Button btnDec = new Button(this);
        btnDec.setText("A-");
        btnDec.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.fontSizeSp = Math.max(14f, prefs.fontSizeSp - 1f);
                stateStore.savePrefs(prefs);
                fontLabel.setText("Tamanho da fonte: " + Math.round(prefs.fontSizeSp) + " sp");
                renderCurrentScene();
            }
        });
        Button btnInc = new Button(this);
        btnInc.setText("A+");
        btnInc.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.fontSizeSp = Math.min(26f, prefs.fontSizeSp + 1f);
                stateStore.savePrefs(prefs);
                fontLabel.setText("Tamanho da fonte: " + Math.round(prefs.fontSizeSp) + " sp");
                renderCurrentScene();
            }
        });
        fontRow.addView(btnDec);
        fontRow.addView(btnInc);
        panel.addView(fontRow);

        LinearLayout familyRow = new LinearLayout(this);
        final String[] families = new String[]{"sans", "serif", "legible"};
        final String[] familyLabels = new String[]{"SANS", "SERIF", "LEGIBLE"};
        for (int i = 0; i < families.length; i++) {
            final String fam = families[i];
            Button b = new Button(this);
            b.setText(familyLabels[i]);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs.fontFamily = fam;
                    stateStore.savePrefs(prefs);
                    renderCurrentScene();
                }
            });
            familyRow.addView(b);
        }
        panel.addView(familyRow);

        LinearLayout spacingRow = new LinearLayout(this);
        final float[] spacings = new float[]{1.2f, 1.45f, 1.7f};
        for (final float sp : spacings) {
            Button b = new Button(this);
            b.setText(sp + "x");
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs.lineSpacingMult = sp;
                    stateStore.savePrefs(prefs);
                    renderCurrentScene();
                }
            });
            spacingRow.addView(b);
        }
        panel.addView(spacingRow);

        CheckBox chkBookFont = new CheckBox(this);
        chkBookFont.setText("Usar fonte do livro");
        chkBookFont.setChecked(prefs.useBookFont);
        chkBookFont.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.useBookFont = isChecked;
                stateStore.savePrefs(prefs);
                renderCurrentScene();
            }
        });
        panel.addView(chkBookFont);

        CheckBox chkFocus = new CheckBox(this);
        chkFocus.setText("Foco por parágrafo");
        chkFocus.setChecked(prefs.focusMode);
        chkFocus.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.focusMode = isChecked;
                stateStore.savePrefs(prefs);
                renderCurrentScene();
            }
        });
        panel.addView(chkFocus);

        CheckBox chkContinuous = new CheckBox(this);
        chkContinuous.setText("Rolagem contínua");
        chkContinuous.setChecked(prefs.continuousScroll);
        chkContinuous.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.continuousScroll = isChecked;
                stateStore.savePrefs(prefs);
                renderCurrentScene();
            }
        });
        panel.addView(chkContinuous);

        CheckBox chkJustify = new CheckBox(this);
        chkJustify.setText("Texto justificado");
        chkJustify.setChecked(prefs.justifyText);
        chkJustify.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.justifyText = isChecked;
                stateStore.savePrefs(prefs);
                renderCurrentScene();
            }
        });
        panel.addView(chkJustify);

        CheckBox chkAudio = new CheckBox(this);
        chkAudio.setText("Mostrar áudio");
        chkAudio.setChecked(prefs.showAudioBlocks);
        chkAudio.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.showAudioBlocks = isChecked;
                stateStore.savePrefs(prefs);
                renderCurrentScene();
            }
        });
        panel.addView(chkAudio);

        CheckBox chkTranscript = new CheckBox(this);
        chkTranscript.setText("Mostrar transcrições");
        chkTranscript.setChecked(prefs.showTranscripts);
        chkTranscript.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                prefs.showTranscripts = isChecked;
                stateStore.savePrefs(prefs);
                renderCurrentScene();
            }
        });
        panel.addView(chkTranscript);

        if (currentState != null) {
            CheckBox chkFree = new CheckBox(this);
            chkFree.setText("Modo Livre (ignorar bloqueio temporal)");
            chkFree.setChecked(currentState.freeMode);
            chkFree.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    currentState.freeMode = isChecked;
                    stateStore.save(currentBook.manifest.id, currentState);
                    renderCurrentScene();
                }
            });
            panel.addView(chkFree);
        }

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(currentBook != null ? currentBook.manifest.title : "READEN")
                .setView(menuScroll)
                .setPositiveButton("Fechar", null)
                .setOnDismissListener(new DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(DialogInterface d) {
                        menuOpen = false;
                        applyImmersiveFullscreen();
                    }
                })
                .create();

        if (currentBook != null) {
            Button btnToc = new Button(this);
            btnToc.setText("Índice / TOC");
            btnToc.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showTocDialog();
                }
            });
            panel.addView(btnToc);
        }

        boolean hasAtlas = currentBook != null
                && ((currentBook.manifest.mapAtlas != null
                        && currentBook.manifest.mapAtlas.baseSvg != null
                        && !currentBook.manifest.mapAtlas.baseSvg.trim().isEmpty())
                    || activeMap != null);
        if (hasAtlas) {
            Button btnAtlas = new Button(this);
            btnAtlas.setText("Abrir Atlas");
            btnAtlas.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    showMapDialog();
                }
            });
            panel.addView(btnAtlas);
        }

        Button btnReplay = new Button(this);
        btnReplay.setText("Replay tutorial");
        btnReplay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                startOnboarding();
            }
        });
        panel.addView(btnReplay);

        Button btnOpenNew = new Button(this);
        btnOpenNew.setText("Abrir .readen");
        btnOpenNew.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                launchFilePicker(REQ_OPEN_READEN);
            }
        });
        panel.addView(btnOpenNew);

        final TextView themeModeLabel = new TextView(this);
        themeModeLabel.setText("custom".equals(prefs.themeMode) && activeCustomTheme != null
                ? "Tema: Personalizado (" + activeCustomTheme.theme.id + ")"
                : "Tema: Padrão do livro");
        panel.addView(themeModeLabel);

        LinearLayout themeModeRow = new LinearLayout(this);
        Button btnThemeBook = new Button(this);
        btnThemeBook.setText("Padrão do livro");
        btnThemeBook.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.themeMode = "book";
                stateStore.savePrefs(prefs);
                themeModeLabel.setText("Tema: Padrão do livro");
                renderCurrentScene();
            }
        });
        Button btnThemeCustom = new Button(this);
        btnThemeCustom.setText("Personalizado");
        btnThemeCustom.setEnabled(activeCustomTheme != null);
        btnThemeCustom.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (activeCustomTheme != null) {
                    prefs.themeMode = "custom";
                    stateStore.savePrefs(prefs);
                    themeModeLabel.setText("Tema: Personalizado (" + activeCustomTheme.theme.id + ")");
                    renderCurrentScene();
                }
            }
        });
        themeModeRow.addView(btnThemeBook);
        themeModeRow.addView(btnThemeCustom);
        panel.addView(themeModeRow);

        Button btnImportTheme = new Button(this);
        btnImportTheme.setText("Importar .readentheme");
        btnImportTheme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                launchFilePicker(REQ_OPEN_THEME);
            }
        });
        panel.addView(btnImportTheme);

        if (currentBook != null && currentState != null && !currentState.branchStack.isEmpty()) {
            Button btnTrunk = new Button(this);
            btnTrunk.setText("↩ Voltar ao tronco");
            btnTrunk.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    if (!currentState.branchStack.isEmpty()) {
                        String origin = currentState.branchStack.remove(currentState.branchStack.size() - 1);
                        enterScene(origin, currentState, true);
                    }
                }
            });
            panel.addView(btnTrunk);
        }

        Button btnExplore = new Button(this);
        btnExplore.setText("Explorar Biblioteca");
        btnExplore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                showExploreLibraryDialog();
            }
        });
        panel.addView(btnExplore);

        Button btnCheckUpdates = new Button(this);
        btnCheckUpdates.setText("Verificar atualizações");
        btnCheckUpdates.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
                triggerUpdateCheck();
            }
        });
        panel.addView(btnCheckUpdates);

        if (currentBook != null) {
            Button btnExit = new Button(this);
            btnExit.setText("Sair do livro");
            btnExit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    dialog.dismiss();
                    stopAudio();
                    stateStore.saveLastBookUri(null);
                    ReadenPackageReader.clearCache(getApplicationContext());
                    currentBook = null;
                    currentState = null;
                    activeMap = null;
                    renderCurrentScene();
                }
            });
            panel.addView(btnExit);
        }

        dialog.show();
    }

    private void triggerUpdateCheck() {
        String ver = BuildConfig.VERSION_NAME;
        try {
            String vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (vn != null && !vn.trim().isEmpty()) ver = vn;
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "Verificando atualizações...", Toast.LENGTH_SHORT).show();
        CatalogClient.checkLatestRelease(ver, new CatalogClient.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Atualizações do READEN")
                        .setMessage(result)
                        .setPositiveButton("Fechar", null)
                        .show();
            }

            @Override
            public void onError(String message) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Atualizações do READEN")
                        .setMessage(message)
                        .setPositiveButton("Fechar", null)
                        .show();
            }
        });
    }

    private void showExploreLibraryDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button btnTabBooks = new Button(this);
        btnTabBooks.setText("Livros");
        btnTabBooks.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final Button btnTabThemes = new Button(this);
        btnTabThemes.setText("Temas");
        btnTabThemes.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        tabRow.addView(btnTabBooks);
        tabRow.addView(btnTabThemes);
        root.addView(tabRow);

        final TextView txtStatus = new TextView(this);
        txtStatus.setPadding(0, dp(8), 0, dp(8));
        root.addView(txtStatus);

        ScrollView scroll = new ScrollView(this);
        final LinearLayout listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);
        root.addView(scroll);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Explorar Biblioteca")
                .setView(root)
                .setPositiveButton("Fechar", null)
                .create();

        final Runnable[] loaders = new Runnable[2];
        loaders[0] = new Runnable() {
            @Override
            public void run() {
                txtStatus.setText("Carregando catálogo de livros...");
                listBox.removeAllViews();
                CatalogClient.fetchCatalog(CatalogClient.BOOKS_CATALOG_URL, new CatalogClient.Callback<List<CatalogClient.CatalogItem>>() {
                    @Override
                    public void onSuccess(List<CatalogClient.CatalogItem> items) {
                        txtStatus.setText("Livros disponíveis (" + items.size() + ")");
                        populateCatalogList(listBox, items, true, txtStatus, dlg);
                    }

                    @Override
                    public void onError(String message) {
                        txtStatus.setText("Offline ou erro ao carregar livros: " + message);
                    }
                });
            }
        };
        loaders[1] = new Runnable() {
            @Override
            public void run() {
                txtStatus.setText("Carregando catálogo de temas...");
                listBox.removeAllViews();
                CatalogClient.fetchCatalog(CatalogClient.THEMES_CATALOG_URL, new CatalogClient.Callback<List<CatalogClient.CatalogItem>>() {
                    @Override
                    public void onSuccess(List<CatalogClient.CatalogItem> items) {
                        txtStatus.setText("Temas disponíveis (" + items.size() + ")");
                        populateCatalogList(listBox, items, false, txtStatus, dlg);
                    }

                    @Override
                    public void onError(String message) {
                        txtStatus.setText("Offline ou erro ao carregar temas: " + message);
                    }
                });
            }
        };

        btnTabBooks.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loaders[0].run();
            }
        });
        btnTabThemes.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loaders[1].run();
            }
        });

        dlg.show();
        loaders[0].run();
    }

    private void populateCatalogList(
            final LinearLayout listBox,
            List<CatalogClient.CatalogItem> items,
            final boolean isBook,
            final TextView txtStatus,
            final AlertDialog parentDlg) {
        listBox.removeAllViews();
        Set<String> installedIds = new HashSet<String>();
        if (isBook) {
            for (LibraryStore.LibraryEntry e : libraryStore.listEntries()) {
                installedIds.add(e.id);
            }
        }
        for (final CatalogClient.CatalogItem item : items) {
            final boolean installed = isBook
                    ? installedIds.contains(item.id)
                    : (themeStore.loadTheme(item.id) != null);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));

            TextView info = new TextView(this);
            info.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            info.setText(item.title + "\nv" + item.version + (installed ? " • Instalado" : ""));

            final Button btn = new Button(this);
            btn.setText(installed ? "Atualizar" : "Baixar");
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    btn.setEnabled(false);
                    txtStatus.setText("Baixando e verificando SHA-256...");
                    CatalogClient.downloadVerified(item.downloadUrl, item.sha256, new CatalogClient.Callback<byte[]>() {
                        @Override
                        public void onSuccess(byte[] bytes) {
                            try {
                                java.io.ByteArrayInputStream bais = new java.io.ByteArrayInputStream(bytes);
                                if (isBook) {
                                    ReadenPackageReader.LoadedBook loaded = libraryStore.importFromStream(bais);
                                    stateStore.saveLastBookUri(loaded.manifest.id);
                                    parentDlg.dismiss();
                                    applyLoadedBook(loaded);
                                } else {
                                    ThemeStore.LoadedCustomTheme lt = themeStore.importFromStream(bais);
                                    activeCustomTheme = lt;
                                    prefs.themeMode = "custom";
                                    prefs.activeCustomThemeId = lt.theme.id;
                                    stateStore.savePrefs(prefs);
                                    txtStatus.setText("Tema '" + item.title + "' instalado (SHA-256 OK).");
                                    btn.setText("Atualizar");
                                    btn.setEnabled(true);
                                    renderCurrentScene();
                                }
                            } catch (Exception ex) {
                                txtStatus.setText("Erro ao importar: " + ex.getMessage());
                                btn.setEnabled(true);
                            }
                        }

                        @Override
                        public void onError(String message) {
                            txtStatus.setText("Falha: " + message);
                            btn.setEnabled(true);
                        }
                    });
                }
            });
            row.addView(info);
            row.addView(btn);
            listBox.addView(row);
        }
    }

    private void renderLibraryShelf() {
        containerLibrary.removeAllViews();

        LinearLayout catalogRow = new LinearLayout(this);
        catalogRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        crLp.bottomMargin = dp(12);
        catalogRow.setLayoutParams(crLp);

        Button btnExploreShelf = new Button(this);
        btnExploreShelf.setText("Explorar Biblioteca");
        btnExploreShelf.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnExploreShelf.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showExploreLibraryDialog();
            }
        });
        Button btnUpdatesShelf = new Button(this);
        btnUpdatesShelf.setText("Atualizações");
        btnUpdatesShelf.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        btnUpdatesShelf.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                triggerUpdateCheck();
            }
        });
        catalogRow.addView(btnExploreShelf);
        catalogRow.addView(btnUpdatesShelf);
        containerLibrary.addView(catalogRow);

        List<LibraryStore.LibraryEntry> entries = libraryStore.listEntries();
        txtEmptyState.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);

        for (final LibraryStore.LibraryEntry entry : entries) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundColor(0xFFEAE6DF);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dp(10);
            card.setLayoutParams(cardLp);

            if (entry.coverPath != null) {
                File cf = new File(entry.coverPath);
                Bitmap bmp = cf.isFile() ? BitmapFactory.decodeFile(cf.getAbsolutePath()) : null;
                if (bmp != null) {
                    ImageView iv = new ImageView(this);
                    iv.setImageBitmap(bmp);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(48), dp(68));
                    ivLp.rightMargin = dp(12);
                    iv.setLayoutParams(ivLp);
                    card.addView(iv);
                }
            }

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView title = new TextView(this);
            title.setText(entry.title);
            title.setTextColor(0xFF111111);
            title.setTextSize(16f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            info.addView(title);

            TextView meta = new TextView(this);
            meta.setText(entry.author + " • " + entry.visitedCount + "/" + entry.totalScenes
                    + " (" + entry.progressPercent() + "%)");
            meta.setTextColor(0xFF555555);
            meta.setTextSize(13f);
            info.addView(meta);

            card.addView(info);

            Button btnDel = new Button(this);
            btnDel.setText("Remover");
            btnDel.setTextSize(11f);
            btnDel.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmRemoveEntry(entry);
                }
            });
            card.addView(btnDel);

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openLibraryEntry(entry);
                }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    confirmRemoveEntry(entry);
                    return true;
                }
            });

            containerLibrary.addView(card);
        }
    }

    private void confirmRemoveEntry(final LibraryStore.LibraryEntry entry) {
        new AlertDialog.Builder(this)
                .setTitle("Remover livro")
                .setMessage("Remover \"" + entry.title + "\" da estante?")
                .setPositiveButton("Remover", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        libraryStore.remove(entry.id);
                        stateStore.clear(entry.id);
                        renderCurrentScene();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showTocDialog() {
        if (currentBook == null) return;
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(12), dp(16), dp(12));
        sv.addView(list);

        final AlertDialog tocDialog = new AlertDialog.Builder(this)
                .setTitle(currentBook.manifest.title + " — Índice")
                .setView(sv)
                .setPositiveButton("Fechar", null)
                .create();

        if (currentBook.toc.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Nenhuma entrada no índice.");
            list.addView(empty);
        } else {
            int lastOrder = -1;
            for (final ReadenModels.TocEntry entry : currentBook.toc) {
                if (entry.order != lastOrder) {
                    lastOrder = entry.order;
                    TextView header = new TextView(this);
                    header.setText(entry.order == 0
                            ? "Linha Principal"
                            : "Ramificações — Ordem " + entry.order);
                    header.setTypeface(Typeface.DEFAULT_BOLD);
                    header.setTextColor(0xFF1565C0);
                    header.setPadding(0, dp(10), 0, dp(4));
                    list.addView(header);
                }
                Button item = new Button(this);
                String badge = "";
                if ("convergent".equals(entry.kind)) badge = "  [↩ Retorna]";
                else if ("terminal".equals(entry.kind)) badge = "  [■ Final]";
                else if ("orphan".equals(entry.kind)) badge = "  [○ Isolado]";
                item.setText(entry.title + badge);
                item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                item.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        tocDialog.dismiss();
                        enterScene(entry.id, currentState, true);
                    }
                });
                list.addView(item);
            }
        }
        tocDialog.show();
    }

    private void startOnboarding() {
        onboardStepIndex = 0;
        onboardingOverlay.setVisibility(View.VISIBLE);
        onboardingOverlay.post(new Runnable() {
            @Override
            public void run() {
                renderOnboardingStep();
            }
        });
    }

    private void renderOnboardingStep() {
        String[] step = ONBOARD_STEPS[onboardStepIndex];
        txtOnboardTitle.setText(step[0]);
        txtOnboardDesc.setText(step[1]);
        txtOnboardStep.setText((onboardStepIndex + 1) + " / " + ONBOARD_STEPS.length);
        btnOnboardNext.setText(onboardStepIndex == ONBOARD_STEPS.length - 1 ? "Finish" : "Next");

        float w = onboardingOverlay.getWidth();
        float h = onboardingOverlay.getHeight();
        if (w <= 0 || h <= 0) return;

        RectF rect;
        if (onboardStepIndex == 0) {
            rect = new RectF(0f, 0f, w * 0.20f, h);
        } else if (onboardStepIndex == 1) {
            rect = new RectF(w * 0.60f, 0f, w, h);
        } else if (onboardStepIndex == 2) {
            rect = new RectF(w * 0.24f, h * 0.22f, w * 0.76f, h * 0.62f);
        } else if (onboardStepIndex == 3) {
            rect = new RectF(dp(8), dp(4), w - dp(8), dp(50));
        } else {
            if (firstAudioPillView != null && firstAudioPillView.getVisibility() == View.VISIBLE) {
                int[] loc = new int[2];
                firstAudioPillView.getLocationInWindow(loc);
                rect = new RectF(loc[0], loc[1], loc[0] + firstAudioPillView.getWidth(), loc[1] + firstAudioPillView.getHeight());
            } else {
                rect = new RectF(dp(24), h * 0.42f, w - dp(24), h * 0.42f + dp(52));
            }
        }
        spotlightView.setHighlightRect(rect);
    }

    private void finishOnboarding() {
        onboardingOverlay.setVisibility(View.GONE);
        if (!prefs.hasSeenOnboarding) {
            prefs.hasSeenOnboarding = true;
            stateStore.savePrefs(prefs);
        }
    }

    private void toggleAudio(ReadenModels.AudioCue cue, File file) {
        if (cue.src.equals(playingSrc)) {
            stopAudio();
            return;
        }
        stopAudio();
        if (currentBook == null || !file.isFile()) return;

        final boolean looping = "ambient".equalsIgnoreCase(cue.mode);
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(file.getAbsolutePath());
            mp.setLooping(looping);
            float vol = isMuted ? 0f : 1f;
            mp.setVolume(vol, vol);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer player) {
                    if (!looping) {
                        playingSrc = null;
                        progressHandler.removeCallbacks(progressRunnable);
                        renderCurrentScene();
                    }
                }
            });
            mp.prepare();
            mp.start();
            mediaPlayer = mp;
            playingSrc = cue.src;
            progressHandler.post(progressRunnable);
        } catch (Exception e) {
            Toast.makeText(this, "Erro de áudio: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopAudio() {
        progressHandler.removeCallbacks(progressRunnable);
        activeSeekBar = null;
        if (mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) {
                    mediaPlayer.stop();
                }
            } catch (IllegalStateException ignored) {
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }
        playingSrc = null;
    }

    private void showMapDialog() {
        if (currentBook == null) return;
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_map, null);
        TextView txtLayer = (TextView) dialogView.findViewById(R.id.txtMapLayer);
        WebView webMap = (WebView) dialogView.findViewById(R.id.webMap);
        webMap.setBackgroundColor(0xFF1A1D24);
        webMap.getSettings().setBuiltInZoomControls(true);
        webMap.getSettings().setDisplayZoomControls(false);

        String title = activeMap != null ? activeMap.location : currentBook.manifest.title + " — Atlas";
        txtLayer.setText(activeMap != null ? "Camada: " + activeMap.stateLayer : "Atlas Vivo");

        String html = buildAtlasHtml();
        if (html != null) {
            webMap.loadDataWithBaseURL(
                    "file://" + currentBook.rootDir.getAbsolutePath() + "/",
                    html,
                    "text/html",
                    "utf-8",
                    null);
        } else {
            txtLayer.setText("Mapa não encontrado.");
        }

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(dialogView)
                .setPositiveButton("Fechar", null)
                .show();
    }

    private String buildAtlasHtml() {
        if (currentBook == null) return null;
        try {
            if (currentBook.manifest.mapAtlas != null) {
                ReadenModels.MapAtlas atlas = currentBook.manifest.mapAtlas;
                File baseFile = ReadenPackageReader.resolveAssetFile(currentBook.rootDir, atlas.baseSvg);
                if (!baseFile.isFile()) return null;
                String baseSvg = stripSvgXml(ReadenPackageReader.readFileText(baseFile))
                        .replaceFirst("(?i)<svg([^>]*)>", "<svg$1 width=\"100%\" height=\"100%\">");
                StringBuilder layers = new StringBuilder();
                for (Map.Entry<String, ReadenModels.AtlasEntity> entry : atlas.entities.entrySet()) {
                    String entityId = entry.getKey();
                    ReadenModels.AtlasEntity ent = entry.getValue();
                    String stateId = currentState != null ? currentState.entityStates.get(entityId) : null;
                    if (stateId == null && !ent.states.isEmpty()) {
                        stateId = ent.states.keySet().iterator().next();
                    }
                    String rel = stateId != null ? ent.states.get(stateId) : null;
                    if (rel == null) continue;
                    File ef = ReadenPackageReader.resolveAssetFile(currentBook.rootDir, rel);
                    if (!ef.isFile()) continue;
                    String inner = stripSvgXml(ReadenPackageReader.readFileText(ef))
                            .replaceFirst("(?is)^<svg[^>]*>", "")
                            .replaceFirst("(?is)</svg>\\s*$", "");
                    layers.append("<svg x=\"").append(ent.x - 20f)
                            .append("\" y=\"").append(ent.y - 20f)
                            .append("\" width=\"40\" height=\"40\" viewBox=\"0 0 40 40\">")
                            .append(inner).append("</svg>");
                }
                String combined = baseSvg.replaceFirst("(?i)</svg>", layers.toString() + "</svg>");
                return wrapAtlasHtml(combined);
            } else if (activeMap != null) {
                File mapFile = ReadenPackageReader.resolveAssetFile(currentBook.rootDir, activeMap.mapId);
                if (!mapFile.isFile()) return null;
                String svg = stripSvgXml(ReadenPackageReader.readFileText(mapFile))
                        .replaceFirst("(?i)<svg([^>]*)>", "<svg$1 width=\"100%\" height=\"100%\">");
                return wrapAtlasHtml(svg);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String stripSvgXml(String raw) {
        return raw.trim().replaceFirst("^<\\?xml[^>]*\\?>\\s*", "");
    }

    private static String wrapAtlasHtml(String svg) {
        return "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=5,user-scalable=yes'/>"
                + "<style>html,body{margin:0;padding:0;width:100%;height:100%;background:#1a1d24;overflow:hidden;}"
                + ".w{width:100%;height:100%;display:flex;align-items:center;justify-content:center;}svg{width:100%;height:100%;display:block;}</style></head>"
                + "<body><div class='w'>" + svg + "</div></body></html>";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
