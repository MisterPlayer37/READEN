package com.readen.legacy;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ReadenPackageReader {

    public static class LoadedBook {
        public final ReadenModels.Manifest manifest;
        public final Map<String, ReadenModels.Scene> scenesById;
        public final File rootDir;

        public LoadedBook(
                ReadenModels.Manifest manifest,
                Map<String, ReadenModels.Scene> scenesById,
                File rootDir) {
            this.manifest = manifest;
            this.scenesById = scenesById;
            this.rootDir = rootDir;
        }
    }

    private ReadenPackageReader() {}

    public static LoadedBook loadFromStream(Context context, InputStream input) throws Exception {
        File rootDir = new File(context.getCacheDir(), "readen_legacy_current");
        if (rootDir.exists()) {
            deleteRecursive(rootDir);
        }
        if (!rootDir.mkdirs() && !rootDir.isDirectory()) {
            throw new IOException("Cannot create cache directory");
        }

        String canonicalRoot = rootDir.getCanonicalPath();
        byte[] buffer = new byte[8192];
        ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input));
        try {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    File outFile = new File(rootDir, entry.getName());
                    String canonicalOut = outFile.getCanonicalPath();
                    if (!canonicalOut.startsWith(canonicalRoot + File.separator)) {
                        throw new SecurityException("Invalid zip entry: " + entry.getName());
                    }
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    FileOutputStream fos = new FileOutputStream(outFile);
                    try {
                        int count;
                        while ((count = zip.read(buffer)) != -1) {
                            fos.write(buffer, 0, count);
                        }
                    } finally {
                        fos.close();
                    }
                }
                zip.closeEntry();
            }
        } finally {
            zip.close();
        }

        File manifestFile = new File(rootDir, "manifest.json");
        if (!manifestFile.isFile()) {
            throw new IOException("Missing manifest.json in .readen package");
        }

        ReadenModels.Manifest manifest = parseManifest(new JSONObject(readFileText(manifestFile)));
        if (!"0.1".equals(manifest.formatVersion)) {
            throw new IOException("Unsupported format_version: " + manifest.formatVersion);
        }

        Map<String, ReadenModels.Scene> scenesById = new LinkedHashMap<String, ReadenModels.Scene>();
        for (String relPath : manifest.scenes) {
            File sceneFile = new File(rootDir, relPath);
            if (!sceneFile.isFile()) {
                throw new IOException("Missing scene file: " + relPath);
            }
            ReadenModels.Scene scene = parseScene(new JSONObject(readFileText(sceneFile)));
            scenesById.put(scene.id, scene);
        }

        if (!scenesById.containsKey(manifest.entryScene)) {
            throw new IOException("Missing entry_scene: " + manifest.entryScene);
        }

        return new LoadedBook(manifest, scenesById, rootDir);
    }

    public static String readFileText(File file) throws IOException {
        FileInputStream fis = new FileInputStream(file);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        try {
            int n;
            while ((n = fis.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            return baos.toString("UTF-8");
        } finally {
            fis.close();
        }
    }

    private static ReadenModels.Manifest parseManifest(JSONObject json) throws Exception {
        ReadenModels.Manifest m = new ReadenModels.Manifest();
        m.formatVersion = json.getString("format_version");
        m.id = json.getString("id");
        m.title = json.getString("title");
        m.author = json.getString("author");
        m.entryScene = json.getString("entry_scene");
        m.scenes = toStringList(json.getJSONArray("scenes"));

        JSONObject assetsObj = json.optJSONObject("assets");
        if (assetsObj != null) {
            ReadenModels.Assets a = new ReadenModels.Assets();
            a.audio = toStringList(assetsObj.optJSONArray("audio"));
            a.maps = toStringList(assetsObj.optJSONArray("maps"));
            m.assets = a;
        }
        return m;
    }

    private static ReadenModels.Scene parseScene(JSONObject json) throws Exception {
        ReadenModels.Scene s = new ReadenModels.Scene();
        s.id = json.getString("id");
        s.title = json.getString("title");
        s.setFlags = toStringList(json.optJSONArray("set_flags"));
        s.isEnding = json.optBoolean("is_ending", false);

        JSONArray blocksArr = json.getJSONArray("blocks");
        for (int i = 0; i < blocksArr.length(); i++) {
            JSONObject bObj = blocksArr.getJSONObject(i);
            ReadenModels.Block block = new ReadenModels.Block();
            block.type = bObj.getString("type");
            if ("text".equals(block.type)) {
                block.text = bObj.getString("text");
            } else if ("audio".equals(block.type)) {
                ReadenModels.AudioCue cue = new ReadenModels.AudioCue();
                cue.src = bObj.getString("src");
                cue.transcript = bObj.isNull("transcript") ? null : bObj.optString("transcript", null);
                cue.mode = bObj.getString("mode");
                block.audio = cue;
            }
            s.blocks.add(block);
        }

        JSONObject mapObj = json.optJSONObject("map_update");
        if (mapObj != null) {
            ReadenModels.MapUpdate mu = new ReadenModels.MapUpdate();
            mu.mapId = mapObj.getString("map_id");
            mu.location = mapObj.getString("location");
            mu.stateLayer = mapObj.getString("state_layer");
            s.mapUpdate = mu;
        }

        JSONArray choicesArr = json.optJSONArray("choices");
        if (choicesArr != null) {
            for (int i = 0; i < choicesArr.length(); i++) {
                JSONObject cObj = choicesArr.getJSONObject(i);
                ReadenModels.Choice c = new ReadenModels.Choice();
                c.label = cObj.getString("label");
                c.target = cObj.getString("target");
                c.requireFlags = toStringList(cObj.optJSONArray("require_flags"));

                JSONObject tgObj = cObj.optJSONObject("time_gate");
                if (tgObj != null) {
                    ReadenModels.TimeGate tg = new ReadenModels.TimeGate();
                    tg.mode = tgObj.getString("mode");
                    tg.after = tgObj.isNull("after") ? null : tgObj.optString("after", null);
                    tg.freeModeAllowed = tgObj.getBoolean("free_mode_allowed");
                    c.timeGate = tg;
                }
                s.choices.add(c);
            }
        }
        return s;
    }

    private static List<String> toStringList(JSONArray arr) throws Exception {
        List<String> list = new ArrayList<String>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            list.add(arr.getString(i));
        }
        return list;
    }

    private static void deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        file.delete();
    }
}
