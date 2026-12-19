package com.readen.legacy;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class LibraryStore {

    public static class LibraryEntry {
        public String id;
        public String title;
        public String author;
        public String archivePath;
        public String coverPath;
        public int totalScenes;
        public String lastSceneId;
        public int visitedCount;

        public int progressPercent() {
            if (totalScenes <= 0) return 0;
            int pct = (visitedCount * 100) / totalScenes;
            return Math.max(0, Math.min(100, pct));
        }
    }

    private final Context context;
    private final File libraryDir;
    private final File indexFile;

    public LibraryStore(Context context) {
        this.context = context.getApplicationContext();
        this.libraryDir = new File(this.context.getFilesDir(), "library");
        if (!this.libraryDir.exists()) {
            this.libraryDir.mkdirs();
        }
        this.indexFile = new File(this.libraryDir, "index.json");
    }

    public List<LibraryEntry> listEntries() {
        List<LibraryEntry> out = new ArrayList<LibraryEntry>();
        if (!indexFile.isFile()) return out;
        try {
            JSONArray arr = new JSONArray(ReadenPackageReader.readFileText(indexFile));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                LibraryEntry e = new LibraryEntry();
                e.id = o.getString("id");
                e.title = o.getString("title");
                e.author = o.getString("author");
                e.archivePath = o.getString("archive_path");
                e.coverPath = (o.has("cover_path") && !o.isNull("cover_path"))
                        ? o.getString("cover_path")
                        : null;
                e.totalScenes = o.getInt("total_scenes");
                e.lastSceneId = o.getString("last_scene_id");
                e.visitedCount = o.getInt("visited_count");
                out.add(e);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public ReadenPackageReader.LoadedBook importFromStream(InputStream input) throws Exception {
        File tempArchive = new File(libraryDir, "import_tmp.readen");
        copyStreamToFile(input, tempArchive);

        FileInputStream fis = new FileInputStream(tempArchive);
        ReadenPackageReader.LoadedBook loaded;
        try {
            loaded = ReadenPackageReader.loadFromStream(context, fis);
        } finally {
            fis.close();
        }

        String safeId = loaded.manifest.id.replaceAll("[^A-Za-z0-9._-]", "_");
        File destArchive = new File(libraryDir, safeId + ".readen");
        if (destArchive.exists()) destArchive.delete();
        if (!tempArchive.renameTo(destArchive)) {
            copyFile(tempArchive, destArchive);
            tempArchive.delete();
        }

        String coverSrc = findCoverImageRelPath(loaded);
        String coverDestPath = null;
        if (coverSrc != null) {
            File srcFile = ReadenPackageReader.resolveAssetFile(loaded.rootDir, coverSrc);
            if (srcFile.isFile()) {
                File destCover = new File(libraryDir, safeId + "_cover.img");
                copyFile(srcFile, destCover);
                coverDestPath = destCover.getAbsolutePath();
            }
        }

        LibraryEntry entry = new LibraryEntry();
        entry.id = loaded.manifest.id;
        entry.title = loaded.manifest.title;
        entry.author = loaded.manifest.author;
        entry.archivePath = destArchive.getAbsolutePath();
        entry.coverPath = coverDestPath;
        entry.totalScenes = loaded.scenesById.size();
        entry.lastSceneId = loaded.manifest.entryScene;
        entry.visitedCount = 1;
        upsertEntry(entry);
        return loaded;
    }

    public void updateProgress(String bookId, String lastSceneId, int visitedCount) {
        List<LibraryEntry> list = listEntries();
        for (LibraryEntry e : list) {
            if (bookId.equals(e.id)) {
                e.lastSceneId = lastSceneId;
                e.visitedCount = Math.max(1, visitedCount);
                saveEntries(list);
                return;
            }
        }
    }

    public void remove(String bookId) {
        List<LibraryEntry> list = listEntries();
        List<LibraryEntry> kept = new ArrayList<LibraryEntry>();
        for (LibraryEntry e : list) {
            if (bookId.equals(e.id)) {
                if (e.archivePath != null) new File(e.archivePath).delete();
                if (e.coverPath != null) new File(e.coverPath).delete();
            } else {
                kept.add(e);
            }
        }
        saveEntries(kept);
    }

    private static String findCoverImageRelPath(ReadenPackageReader.LoadedBook loaded) {
        ReadenModels.Scene cover = loaded.scenesById.get("cover");
        if (cover == null) {
            for (ReadenModels.Scene s : loaded.scenesById.values()) {
                if (s.isCover) {
                    cover = s;
                    break;
                }
            }
        }
        if (cover == null) return null;
        for (ReadenModels.Block b : cover.blocks) {
            if ("text".equals(b.type) && b.text != null) {
                InlineTagParser.ParsedTextBlock parsed = InlineTagParser.parse(b.text);
                if (!parsed.images.isEmpty()) {
                    return parsed.images.get(0).src;
                }
            }
        }
        return null;
    }

    private void upsertEntry(LibraryEntry entry) {
        List<LibraryEntry> list = listEntries();
        List<LibraryEntry> updated = new ArrayList<LibraryEntry>();
        updated.add(entry);
        for (LibraryEntry e : list) {
            if (!entry.id.equals(e.id)) {
                updated.add(e);
            }
        }
        saveEntries(updated);
    }

    private void saveEntries(List<LibraryEntry> entries) {
        try {
            JSONArray arr = new JSONArray();
            for (LibraryEntry e : entries) {
                JSONObject o = new JSONObject();
                o.put("id", e.id);
                o.put("title", e.title);
                o.put("author", e.author);
                o.put("archive_path", e.archivePath);
                o.put("cover_path", e.coverPath);
                o.put("total_scenes", e.totalScenes);
                o.put("last_scene_id", e.lastSceneId);
                o.put("visited_count", e.visitedCount);
                arr.put(o);
            }
            FileOutputStream fos = new FileOutputStream(indexFile);
            try {
                fos.write(arr.toString().getBytes("UTF-8"));
            } finally {
                fos.close();
            }
        } catch (Exception ignored) {
        }
    }

    private static void copyFile(File src, File dst) throws IOException {
        FileInputStream fis = new FileInputStream(src);
        try {
            copyStreamToFile(fis, dst);
        } finally {
            fis.close();
        }
    }

    private static void copyStreamToFile(InputStream in, File dst) throws IOException {
        FileOutputStream out = new FileOutputStream(dst);
        byte[] buf = new byte[8192];
        try {
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        } finally {
            out.close();
        }
    }
}
