package com.readen.legacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_OPEN_READEN = 1001;

    private ReaderStateStore stateStore;
    private ReadenPackageReader.LoadedBook currentBook;
    private ReaderStateStore.ReaderState currentState;
    private ReadenModels.MapUpdate activeMap;

    private MediaPlayer mediaPlayer;
    private String playingSrc;

    private TextView txtBookTitle;
    private Button btnMap;
    private ToggleButton tglFreeMode;
    private Button btnOpen;
    private ScrollView scrollReader;
    private TextView txtEmptyState;
    private TextView txtSceneTitle;
    private LinearLayout containerBlocks;
    private View dividerChoices;
    private LinearLayout containerChoices;
    private LinearLayout cardEnding;
    private Button btnRestart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        stateStore = new ReaderStateStore(getApplicationContext());

        txtBookTitle = (TextView) findViewById(R.id.txtBookTitle);
        btnMap = (Button) findViewById(R.id.btnMap);
        tglFreeMode = (ToggleButton) findViewById(R.id.tglFreeMode);
        btnOpen = (Button) findViewById(R.id.btnOpen);
        scrollReader = (ScrollView) findViewById(R.id.scrollReader);
        txtEmptyState = (TextView) findViewById(R.id.txtEmptyState);
        txtSceneTitle = (TextView) findViewById(R.id.txtSceneTitle);
        containerBlocks = (LinearLayout) findViewById(R.id.containerBlocks);
        dividerChoices = findViewById(R.id.dividerChoices);
        containerChoices = (LinearLayout) findViewById(R.id.containerChoices);
        cardEnding = (LinearLayout) findViewById(R.id.cardEnding);
        btnRestart = (Button) findViewById(R.id.btnRestart);

        btnOpen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                launchFilePicker();
            }
        });

        btnMap.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMapDialog();
            }
        });

        tglFreeMode.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (currentBook != null && currentState != null && currentState.freeMode != isChecked) {
                    currentState.freeMode = isChecked;
                    stateStore.save(currentBook.manifest.id, currentState);
                    renderCurrentScene();
                }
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
                        new HashSet<String>(),
                        new HashSet<String>(),
                        keepFreeMode);
                activeMap = null;
                enterScene(currentBook.manifest.entryScene, fresh);
            }
        });
    }

    @Override
    protected void onDestroy() {
        stopAudio();
        super.onDestroy();
    }

    private void launchFilePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_OPEN_READEN);
        } catch (ActivityNotFoundException ex) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.addCategory(Intent.CATEGORY_OPENABLE);
            fallback.setType("*/*");
            startActivityForResult(Intent.createChooser(fallback, "Abrir .readen"), REQ_OPEN_READEN);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OPEN_READEN && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                loadPackage(uri);
            }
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
                loaded = ReadenPackageReader.loadFromStream(getApplicationContext(), stream);
            } finally {
                stream.close();
            }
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
            enterScene(sceneId, restored);
        } catch (Exception e) {
            Toast.makeText(this, "Erro: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void enterScene(String sceneId, ReaderStateStore.ReaderState state) {
        if (currentBook == null) return;
        ReadenModels.Scene scene = currentBook.scenesById.get(sceneId);
        if (scene == null) return;

        stopAudio();
        if (scene.mapUpdate != null) {
            activeMap = scene.mapUpdate;
        }
        state.currentSceneId = scene.id;
        state.visitedScenes.add(scene.id);
        state.flags.addAll(scene.setFlags);
        currentState = state;
        stateStore.save(currentBook.manifest.id, state);

        renderCurrentScene();
        scrollReader.post(new Runnable() {
            @Override
            public void run() {
                scrollReader.scrollTo(0, 0);
            }
        });
    }

    private void renderCurrentScene() {
        if (currentBook == null || currentState == null) return;
        ReadenModels.Scene scene = currentBook.scenesById.get(currentState.currentSceneId);
        if (scene == null) return;

        txtBookTitle.setText(currentBook.manifest.title);
        txtEmptyState.setVisibility(View.GONE);
        txtSceneTitle.setVisibility(View.VISIBLE);
        txtSceneTitle.setText(scene.title);

        btnMap.setVisibility(activeMap != null ? View.VISIBLE : View.GONE);
        tglFreeMode.setVisibility(View.VISIBLE);
        if (tglFreeMode.isChecked() != currentState.freeMode) {
            tglFreeMode.setChecked(currentState.freeMode);
        }

        containerBlocks.removeAllViews();
        for (ReadenModels.Block block : scene.blocks) {
            if ("text".equals(block.type) && block.text != null) {
                TextView tv = new TextView(this);
                tv.setText(block.text);
                tv.setTextColor(Color.parseColor("#1A1A1A"));
                tv.setTextSize(17f);
                tv.setLineSpacing(4f, 1.15f);
                tv.setPadding(0, 0, 0, dp(14));
                containerBlocks.addView(tv);
            } else if ("audio".equals(block.type) && block.audio != null) {
                addAudioCard(block.audio);
            }
        }

        containerChoices.removeAllViews();
        boolean hasChoices = !scene.choices.isEmpty();
        dividerChoices.setVisibility((hasChoices || scene.isEnding) ? View.VISIBLE : View.GONE);
        cardEnding.setVisibility(scene.isEnding ? View.VISIBLE : View.GONE);

        for (final ReadenModels.Choice choice : scene.choices) {
            addChoiceButton(choice);
        }
    }

    private void addAudioCard(final ReadenModels.AudioCue cue) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Color.parseColor("#EAE6DF"));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView label = new TextView(this);
        label.setText("Áudio (" + cue.mode + ")");
        label.setTextColor(Color.parseColor("#222222"));
        label.setTextSize(14f);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        label.setLayoutParams(labelLp);
        row.addView(label);

        final Button playBtn = new Button(this);
        final boolean isPlayingThis = cue.src.equals(playingSrc);
        playBtn.setText(isPlayingThis ? "Pausar" : "Tocar");
        playBtn.setMinHeight(dp(42));
        File audioFile = new File(currentBook.rootDir, cue.src);
        playBtn.setEnabled(audioFile.isFile());
        playBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAudio(cue);
                renderCurrentScene();
            }
        });
        row.addView(playBtn);
        card.addView(row);

        if (cue.transcript != null && !cue.transcript.trim().isEmpty()) {
            TextView tr = new TextView(this);
            tr.setText(cue.transcript);
            tr.setTextColor(Color.parseColor("#3A3A3A"));
            tr.setTextSize(14f);
            tr.setPadding(0, dp(8), 0, 0);
            card.addView(tr);
        }

        containerBlocks.addView(card);
    }

    private void addChoiceButton(final ReadenModels.Choice choice) {
        List<String> missingFlags = new ArrayList<String>();
        for (String req : choice.requireFlags) {
            if (!currentState.flags.contains(req)) {
                missingFlags.add(req);
            }
        }
        boolean timeLocked = choice.timeGate != null
                && !(currentState.freeMode && choice.timeGate.freeModeAllowed);
        boolean locked = !missingFlags.isEmpty() || timeLocked;

        Button btn = new Button(this);
        btn.setText(choice.label);
        btn.setEnabled(!locked);
        btn.setMinHeight(dp(48));
        btn.setTextSize(15f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        btn.setLayoutParams(lp);

        if (!locked) {
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    enterScene(choice.target, currentState);
                }
            });
        }
        containerChoices.addView(btn);

        if (locked) {
            StringBuilder reason = new StringBuilder();
            if (!missingFlags.isEmpty()) {
                reason.append("Requer: ");
                for (int i = 0; i < missingFlags.size(); i++) {
                    if (i > 0) reason.append(", ");
                    reason.append(missingFlags.get(i));
                }
            }
            if (timeLocked && choice.timeGate != null) {
                if (reason.length() > 0) reason.append(" • ");
                String detail = choice.timeGate.after != null
                        ? choice.timeGate.after
                        : choice.timeGate.mode;
                reason.append("Bloqueio temporal (").append(detail).append(") — ative Modo Livre");
            }
            TextView note = new TextView(this);
            note.setText(reason.toString());
            note.setTextColor(Color.parseColor("#666666"));
            note.setTextSize(12f);
            note.setPadding(dp(4), 0, 0, dp(8));
            containerChoices.addView(note);
        }
    }

    private void toggleAudio(ReadenModels.AudioCue cue) {
        if (cue.src.equals(playingSrc)) {
            stopAudio();
            return;
        }
        stopAudio();
        if (currentBook == null) return;
        File file = new File(currentBook.rootDir, cue.src);
        if (!file.isFile()) return;

        final boolean looping = "ambient".equalsIgnoreCase(cue.mode);
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setDataSource(file.getAbsolutePath());
            mp.setLooping(looping);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer player) {
                    if (!looping) {
                        playingSrc = null;
                        renderCurrentScene();
                    }
                }
            });
            mp.prepare();
            mp.start();
            mediaPlayer = mp;
            playingSrc = cue.src;
        } catch (Exception e) {
            Toast.makeText(this, "Erro de áudio: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void stopAudio() {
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
        if (currentBook == null || activeMap == null) return;
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_map, null);
        TextView txtLayer = (TextView) dialogView.findViewById(R.id.txtMapLayer);
        WebView webMap = (WebView) dialogView.findViewById(R.id.webMap);

        txtLayer.setText("Camada: " + activeMap.stateLayer);
        File mapFile = new File(currentBook.rootDir, activeMap.mapId);
        if (mapFile.isFile()) {
            try {
                String svg = ReadenPackageReader.readFileText(mapFile);
                webMap.loadDataWithBaseURL(null, svg, "image/svg+xml", "utf-8", null);
            } catch (Exception e) {
                txtLayer.setText("Erro ao ler mapa: " + e.getMessage());
            }
        } else {
            txtLayer.setText("Mapa não encontrado: " + activeMap.mapId);
        }

        new AlertDialog.Builder(this)
                .setTitle(activeMap.location)
                .setView(dialogView)
                .setPositiveButton("Fechar", null)
                .show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
