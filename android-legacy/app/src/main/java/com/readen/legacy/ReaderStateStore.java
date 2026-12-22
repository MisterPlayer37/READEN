package com.readen.legacy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReaderStateStore {

    public static class ReaderPrefs {
        public float fontSizeSp = 17f;
        public String fontFamily = "sans";
        public float lineSpacingMult = 1.45f;
        public boolean justifyText = false;
        public boolean focusMode = false;
        public boolean useBookFont = true;
        public boolean showAudioBlocks = true;
        public boolean showTranscripts = false;
        public boolean hasSeenOnboarding = false;
        public String themeMode = "book";
        public String activeCustomThemeId = null;
        public boolean continuousScroll = false;
    }

    public static class ReaderState {
        public String currentSceneId;
        public int currentChunkIndex;
        public List<String> historyStack;
        public List<Integer> historyChunks;
        public List<String> branchStack;
        public List<Integer> branchChunkStack;
        public Set<String> visitedScenes;
        public Set<String> flags;
        public Map<String, String> entityStates;
        public boolean freeMode;

        public ReaderState(
                String currentSceneId,
                List<String> historyStack,
                List<String> branchStack,
                Set<String> visitedScenes,
                Set<String> flags,
                Map<String, String> entityStates,
                boolean freeMode) {
            this.currentSceneId = currentSceneId;
            this.historyStack = new ArrayList<String>(historyStack);
            this.historyChunks = new ArrayList<Integer>();
            this.branchStack = new ArrayList<String>(branchStack);
            this.branchChunkStack = new ArrayList<Integer>();
            this.visitedScenes = new HashSet<String>(visitedScenes);
            this.flags = new HashSet<String>(flags);
            this.entityStates = new LinkedHashMap<String, String>(entityStates);
            this.freeMode = freeMode;
        }
    }

    private final SharedPreferences prefs;

    public ReaderStateStore(Context context) {
        this.prefs = context.getSharedPreferences("readen_legacy_state", Context.MODE_PRIVATE);
    }

    public String loadLastBookUri() {
        return prefs.getString("last_book_uri", null);
    }

    public void saveLastBookUri(String uri) {
        SharedPreferences.Editor ed = prefs.edit();
        if (uri == null) {
            ed.remove("last_book_uri");
        } else {
            ed.putString("last_book_uri", uri);
        }
        ed.commit();
    }

    public ReaderPrefs loadPrefs() {
        ReaderPrefs rp = new ReaderPrefs();
        rp.fontSizeSp = Math.max(14f, Math.min(26f, prefs.getFloat("pref_font_size", 17f)));
        rp.fontFamily = prefs.getString("pref_font_family", "sans");
        if (rp.fontFamily == null) rp.fontFamily = "sans";
        rp.lineSpacingMult = Math.max(1.1f, Math.min(2.0f, prefs.getFloat("pref_line_spacing", 1.45f)));
        rp.justifyText = prefs.getBoolean("pref_justify", false);
        rp.focusMode = prefs.getBoolean("pref_focus_mode", false);
        rp.useBookFont = prefs.getBoolean("pref_use_book_font", true);
        rp.showAudioBlocks = prefs.getBoolean("pref_show_audio", true);
        rp.showTranscripts = prefs.getBoolean("pref_show_transcripts", false);
        rp.hasSeenOnboarding = prefs.getBoolean("pref_has_seen_onboarding", false);
        rp.themeMode = prefs.getString("pref_theme_mode", "book");
        if (rp.themeMode == null) rp.themeMode = "book";
        rp.activeCustomThemeId = prefs.getString("pref_custom_theme_id", null);
        rp.continuousScroll = prefs.getBoolean("pref_continuous_scroll", false);
        return rp;
    }

    public void savePrefs(ReaderPrefs rp) {
        SharedPreferences.Editor ed = prefs.edit()
                .putFloat("pref_font_size", Math.max(14f, Math.min(26f, rp.fontSizeSp)))
                .putString("pref_font_family", rp.fontFamily)
                .putFloat("pref_line_spacing", Math.max(1.1f, Math.min(2.0f, rp.lineSpacingMult)))
                .putBoolean("pref_justify", rp.justifyText)
                .putBoolean("pref_focus_mode", rp.focusMode)
                .putBoolean("pref_use_book_font", rp.useBookFont)
                .putBoolean("pref_show_audio", rp.showAudioBlocks)
                .putBoolean("pref_show_transcripts", rp.showTranscripts)
                .putBoolean("pref_has_seen_onboarding", rp.hasSeenOnboarding)
                .putString("pref_theme_mode", rp.themeMode)
                .putBoolean("pref_continuous_scroll", rp.continuousScroll);
        if (rp.activeCustomThemeId == null) {
            ed.remove("pref_custom_theme_id");
        } else {
            ed.putString("pref_custom_theme_id", rp.activeCustomThemeId);
        }
        ed.commit();
    }

    public ReaderState load(String bookId, String defaultEntryScene) {
        String sceneId = prefs.getString(key(bookId, "scene"), defaultEntryScene);
        if (sceneId == null) sceneId = defaultEntryScene;
        List<String> history = decodeHistory(prefs.getString(key(bookId, "history"), null), sceneId);
        List<String> branches = decodeStringList(prefs.getString(key(bookId, "branch_stack"), null));
        Set<String> visited = prefs.getStringSet(key(bookId, "visited"), new HashSet<String>());
        Set<String> flags = prefs.getStringSet(key(bookId, "flags"), new HashSet<String>());
        Map<String, String> entities = decodeEntityStates(prefs.getString(key(bookId, "entities"), null));
        boolean freeMode = prefs.getBoolean(key(bookId, "free_mode"), false);
        int chunkIdx = Math.max(0, prefs.getInt(key(bookId, "chunk_index"), 0));
        ReaderState rs = new ReaderState(
                sceneId,
                history,
                branches,
                visited != null ? visited : new HashSet<String>(),
                flags != null ? flags : new HashSet<String>(),
                entities,
                freeMode);
        rs.currentChunkIndex = chunkIdx;
        rs.historyChunks = decodeIntList(prefs.getString(key(bookId, "history_chunks"), null));
        rs.branchChunkStack = decodeIntList(prefs.getString(key(bookId, "branch_chunk_stack"), null));
        return rs;
    }

    public void save(String bookId, ReaderState state) {
        prefs.edit()
                .putString(key(bookId, "scene"), state.currentSceneId)
                .putInt(key(bookId, "chunk_index"), Math.max(0, state.currentChunkIndex))
                .putString(key(bookId, "history"), new JSONArray(state.historyStack).toString())
                .putString(key(bookId, "history_chunks"), new JSONArray(state.historyChunks).toString())
                .putString(key(bookId, "branch_stack"), new JSONArray(state.branchStack).toString())
                .putString(key(bookId, "branch_chunk_stack"), new JSONArray(state.branchChunkStack).toString())
                .putStringSet(key(bookId, "visited"), new HashSet<String>(state.visitedScenes))
                .putStringSet(key(bookId, "flags"), new HashSet<String>(state.flags))
                .putString(key(bookId, "entities"), new JSONObject(state.entityStates).toString())
                .putBoolean(key(bookId, "free_mode"), state.freeMode)
                .commit();
    }

    public void clear(String bookId) {
        prefs.edit()
                .remove(key(bookId, "scene"))
                .remove(key(bookId, "chunk_index"))
                .remove(key(bookId, "history"))
                .remove(key(bookId, "history_chunks"))
                .remove(key(bookId, "branch_stack"))
                .remove(key(bookId, "branch_chunk_stack"))
                .remove(key(bookId, "visited"))
                .remove(key(bookId, "flags"))
                .remove(key(bookId, "entities"))
                .remove(key(bookId, "free_mode"))
                .commit();
    }

    private static List<Integer> decodeIntList(String raw) {
        List<Integer> out = new ArrayList<Integer>();
        if (raw != null && !raw.trim().isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    out.add(arr.getInt(i));
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    private static List<String> decodeStringList(String raw) {
        List<String> out = new ArrayList<String>();
        if (raw != null && !raw.trim().isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    out.add(arr.getString(i));
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    private static List<String> decodeHistory(String raw, String fallbackScene) {
        List<String> out = new ArrayList<String>();
        if (raw != null && !raw.trim().isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    out.add(arr.getString(i));
                }
            } catch (Exception ignored) {
            }
        }
        if (out.isEmpty()) out.add(fallbackScene);
        return out;
    }

    private static Map<String, String> decodeEntityStates(String raw) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        if (raw != null && !raw.trim().isEmpty()) {
            try {
                JSONObject obj = new JSONObject(raw);
                Iterator<String> keys = obj.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    map.put(k, obj.getString(k));
                }
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    private static String key(String bookId, String field) {
        return bookId + "_" + field;
    }
}
