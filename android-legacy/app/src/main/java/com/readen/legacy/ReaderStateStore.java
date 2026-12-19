package com.readen.legacy;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

public class ReaderStateStore {

    public static class ReaderState {
        public String currentSceneId;
        public Set<String> visitedScenes;
        public Set<String> flags;
        public boolean freeMode;

        public ReaderState(
                String currentSceneId,
                Set<String> visitedScenes,
                Set<String> flags,
                boolean freeMode) {
            this.currentSceneId = currentSceneId;
            this.visitedScenes = new HashSet<String>(visitedScenes);
            this.flags = new HashSet<String>(flags);
            this.freeMode = freeMode;
        }
    }

    private final SharedPreferences prefs;

    public ReaderStateStore(Context context) {
        this.prefs = context.getSharedPreferences("readen_legacy_state", Context.MODE_PRIVATE);
    }

    public ReaderState load(String bookId, String defaultEntryScene) {
        String sceneId = prefs.getString(key(bookId, "scene"), defaultEntryScene);
        Set<String> visited = prefs.getStringSet(key(bookId, "visited"), new HashSet<String>());
        Set<String> flags = prefs.getStringSet(key(bookId, "flags"), new HashSet<String>());
        boolean freeMode = prefs.getBoolean(key(bookId, "free_mode"), false);
        return new ReaderState(
                sceneId != null ? sceneId : defaultEntryScene,
                visited != null ? visited : new HashSet<String>(),
                flags != null ? flags : new HashSet<String>(),
                freeMode);
    }

    public void save(String bookId, ReaderState state) {
        prefs.edit()
                .putString(key(bookId, "scene"), state.currentSceneId)
                .putStringSet(key(bookId, "visited"), new HashSet<String>(state.visitedScenes))
                .putStringSet(key(bookId, "flags"), new HashSet<String>(state.flags))
                .putBoolean(key(bookId, "free_mode"), state.freeMode)
                .apply();
    }

    public void clear(String bookId) {
        prefs.edit()
                .remove(key(bookId, "scene"))
                .remove(key(bookId, "visited"))
                .remove(key(bookId, "flags"))
                .remove(key(bookId, "free_mode"))
                .apply();
    }

    private static String key(String bookId, String field) {
        return bookId + "_" + field;
    }
}
