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
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class ReadenPackageReader {

    public static class LoadedBook {
        public final ReadenModels.Manifest manifest;
        public final Map<String, ReadenModels.Scene> scenesById;
        public final File rootDir;
        public final List<ReadenModels.TocEntry> toc;

        public LoadedBook(
                ReadenModels.Manifest manifest,
                Map<String, ReadenModels.Scene> scenesById,
                File rootDir,
                List<ReadenModels.TocEntry> toc) {
            this.manifest = manifest;
            this.scenesById = scenesById;
            this.rootDir = rootDir;
            this.toc = toc;
        }
    }

    private ReadenPackageReader() {}

    public static String normalizeRelPath(String raw) {
        String s = raw.replace('\\', '/').trim();
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    public static File resolveAssetFile(File rootDir, String rawPath) {
        String norm = normalizeRelPath(rawPath);
        File direct = new File(rootDir, norm);
        if (direct.isFile()) return direct;
        if (!norm.startsWith("assets/")) {
            File underAssets = new File(rootDir, "assets/" + norm);
            if (underAssets.isFile()) return underAssets;
        } else {
            File stripped = new File(rootDir, norm.substring("assets/".length()));
            if (stripped.isFile()) return stripped;
        }
        return direct;
    }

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
                    String cleanName = normalizeRelPath(entry.getName());
                    File outFile = new File(rootDir, cleanName);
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

        return loadFromCacheDir(rootDir);
    }

    public static LoadedBook loadFromCache(Context context) {
        File rootDir = new File(context.getCacheDir(), "readen_legacy_current");
        File manifestFile = new File(rootDir, "manifest.json");
        if (!manifestFile.isFile()) return null;
        try {
            return loadFromCacheDir(rootDir);
        } catch (Exception e) {
            return null;
        }
    }

    public static void clearCache(Context context) {
        File rootDir = new File(context.getCacheDir(), "readen_legacy_current");
        if (rootDir.exists()) {
            deleteRecursive(rootDir);
        }
    }

    private static LoadedBook loadFromCacheDir(File rootDir) throws Exception {
        File manifestFile = new File(rootDir, "manifest.json");
        if (!manifestFile.isFile()) {
            throw new IOException("Missing manifest.json in .readen package");
        }

        ReadenModels.Manifest manifest = parseManifest(new JSONObject(readFileText(manifestFile)));
        if (!"0.1".equals(manifest.formatVersion)
                && !"0.2".equals(manifest.formatVersion)
                && !"0.3".equals(manifest.formatVersion)) {
            throw new IOException("Unsupported format_version: " + manifest.formatVersion);
        }

        if (manifest.themeFile != null) {
            File themeFile = resolveAssetFile(rootDir, manifest.themeFile);
            if (!themeFile.isFile()) {
                throw new IOException("Missing theme_file: " + manifest.themeFile);
            }
            manifest.theme = parseTheme(new JSONObject(readFileText(themeFile)));
        }

        Map<String, ReadenModels.Scene> scenesById = new LinkedHashMap<String, ReadenModels.Scene>();
        for (String relPath : manifest.scenes) {
            File sceneFile = new File(rootDir, normalizeRelPath(relPath));
            if (!sceneFile.isFile()) {
                throw new IOException("Missing scene file: " + relPath);
            }
            ReadenModels.Scene scene = parseScene(new JSONObject(readFileText(sceneFile)));
            scenesById.put(scene.id, scene);
        }

        if (!scenesById.containsKey(manifest.entryScene)) {
            throw new IOException("Missing entry_scene: " + manifest.entryScene);
        }

        List<ReadenModels.TocEntry> toc = loadOrBuildToc(rootDir, manifest, scenesById);
        return new LoadedBook(manifest, scenesById, rootDir, toc);
    }

    private static List<ReadenModels.TocEntry> loadOrBuildToc(
            File rootDir,
            ReadenModels.Manifest manifest,
            Map<String, ReadenModels.Scene> scenesById) {
        File tocFile = new File(rootDir, "toc.json");
        if (tocFile.isFile()) {
            try {
                JSONArray arr = new JSONObject(readFileText(tocFile)).getJSONArray("entries");
                List<ReadenModels.TocEntry> out = new ArrayList<ReadenModels.TocEntry>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    out.add(new ReadenModels.TocEntry(
                            o.getString("id"),
                            o.getString("title"),
                            o.getInt("order"),
                            o.optString("kind", "trunk"),
                            optStringOrNull(o, "return_target")));
                }
                return out;
            } catch (Exception ignored) {
            }
        }

        Set<String> visited = new HashSet<String>();
        List<ReadenModels.TocEntry> entries = new ArrayList<ReadenModels.TocEntry>();
        ReadenModels.Scene entry = scenesById.get(manifest.entryScene);
        String cursor;
        if (entry != null && (entry.isCover || "cover".equals(entry.id))) {
            visited.add(entry.id);
            cursor = entry.next;
        } else {
            cursor = manifest.entryScene;
        }

        List<String> currentOrder = new ArrayList<String>();
        while (cursor != null && visited.add(cursor)) {
            ReadenModels.Scene s = scenesById.get(cursor);
            if (s == null) break;
            boolean isTerm = s.isEnding || (s.next == null && s.branches.isEmpty() && s.choices.isEmpty());
            entries.add(new ReadenModels.TocEntry(s.id, s.title, 0, isTerm ? "terminal" : "trunk", null));
            currentOrder.add(s.id);
            cursor = s.next;
        }

        int order = 1;
        while (!currentOrder.isEmpty()) {
            List<String> nextOrder = new ArrayList<String>();
            for (String nid : currentOrder) {
                ReadenModels.Scene s = scenesById.get(nid);
                if (s == null) continue;
                List<String> targets = new ArrayList<String>();
                for (ReadenModels.Branch b : s.branches) targets.add(b.target);
                for (ReadenModels.Choice c : s.choices) targets.add(c.target);
                for (String t : targets) {
                    String bc = t;
                    while (bc != null && visited.add(bc)) {
                        ReadenModels.Scene bs = scenesById.get(bc);
                        if (bs == null) break;
                        String kind = "branch";
                        String ret = null;
                        if (bs.next != null && visited.contains(bs.next)) {
                            kind = "convergent";
                            ret = bs.next;
                        } else if (bs.isEnding || (bs.next == null && bs.branches.isEmpty() && bs.choices.isEmpty())) {
                            kind = "terminal";
                        }
                        entries.add(new ReadenModels.TocEntry(bs.id, bs.title, order, kind, ret));
                        nextOrder.add(bs.id);
                        bc = bs.next;
                    }
                }
            }
            currentOrder = nextOrder;
            order++;
        }
        return entries;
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
        m.themeFile = optStringOrNull(json, "theme_file");
        m.compatLenient = json.optBoolean("compat_lenient", false);

        JSONObject assetsObj = json.optJSONObject("assets");
        if (assetsObj != null) {
            ReadenModels.Assets a = new ReadenModels.Assets();
            a.audio = toStringList(assetsObj.optJSONArray("audio"));
            a.maps = toStringList(assetsObj.optJSONArray("maps"));
            m.assets = a;
        }

        JSONObject atlasObj = json.optJSONObject("map_atlas");
        if (atlasObj != null) {
            ReadenModels.MapAtlas atlas = new ReadenModels.MapAtlas();
            atlas.baseSvg = atlasObj.getString("base_svg");
            JSONObject entitiesObj = atlasObj.optJSONObject("entities");
            if (entitiesObj != null) {
                Iterator<String> keys = entitiesObj.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    JSONObject eObj = entitiesObj.getJSONObject(key);
                    ReadenModels.AtlasEntity entity = new ReadenModels.AtlasEntity();
                    entity.x = (float) eObj.getDouble("x");
                    entity.y = (float) eObj.getDouble("y");
                    JSONObject statesObj = eObj.optJSONObject("states");
                    if (statesObj != null) {
                        Iterator<String> sKeys = statesObj.keys();
                        while (sKeys.hasNext()) {
                            String sKey = sKeys.next();
                            entity.states.put(sKey, statesObj.getString(sKey));
                        }
                    }
                    atlas.entities.put(key, entity);
                }
            }
            m.mapAtlas = atlas;
        }

        JSONObject themeObj = json.optJSONObject("theme");
        if (themeObj != null) {
            m.theme = parseTheme(themeObj);
        }

        parseStylesInto(json.optJSONObject("styles"), m.styles);
        parseStylesInto(json.optJSONObject("tilemaps"), m.styles);
        return m;
    }

    private static ReadenModels.BookTheme parseTheme(JSONObject t) throws Exception {
        ReadenModels.BookTheme theme = new ReadenModels.BookTheme();
        theme.id = t.getString("id");
        theme.fallbackStyle = optStringOrNull(t, "fallback_style");
        theme.fontFamily = optStringOrNull(t, "font_family");
        theme.fontFile = optStringOrNull(t, "font_file");
        JSONObject paletteObj = t.optJSONObject("palette");
        if (paletteObj != null) {
            Iterator<String> keys = paletteObj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                theme.palette.put(k, paletteObj.getString(k));
            }
        }
        JSONObject tmObj = t.optJSONObject("tilemap");
        if (tmObj != null) {
            ReadenModels.ThemeTilemap tm = new ReadenModels.ThemeTilemap();
            tm.src = tmObj.getString("src");
            parseRegionsInto(tmObj.optJSONObject("regions"), tm.regions);
            theme.tilemap = tm;
        }
        return theme;
    }

    private static void parseStylesInto(
            JSONObject obj,
            Map<String, ReadenModels.NodeStyle> out) throws Exception {
        if (obj == null) return;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String styleId = keys.next();
            JSONObject sObj = obj.getJSONObject(styleId);
            ReadenModels.NodeStyle ns = new ReadenModels.NodeStyle();
            ns.tilemap = optStringOrNull(sObj, "tilemap");
            ns.fontFile = optStringOrNull(sObj, "font_file");
            JSONObject paletteObj = sObj.optJSONObject("palette");
            if (paletteObj != null) {
                Iterator<String> pKeys = paletteObj.keys();
                while (pKeys.hasNext()) {
                    String pk = pKeys.next();
                    ns.palette.put(pk, paletteObj.getString(pk));
                }
            }
            parseRegionsInto(sObj.optJSONObject("regions"), ns.regions);
            out.put(styleId, ns);
        }
    }

    private static void parseRegionsInto(
            JSONObject obj,
            Map<String, ReadenModels.TileRect> out) throws Exception {
        if (obj == null) return;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String rKey = keys.next();
            JSONObject rObj = obj.getJSONObject(rKey);
            ReadenModels.TileRect rect = new ReadenModels.TileRect();
            rect.x = rObj.getInt("x");
            rect.y = rObj.getInt("y");
            rect.w = rObj.getInt("w");
            rect.h = rObj.getInt("h");
            out.put(rKey, rect);
        }
    }

    private static ReadenModels.Scene parseScene(JSONObject json) throws Exception {
        ReadenModels.Scene s = new ReadenModels.Scene();
        s.id = json.getString("id");
        s.title = json.getString("title");
        s.next = optStringOrNull(json, "next");
        s.pageStyle = optStringOrNull(json, "page_style");
        s.setFlags = toStringList(json.optJSONArray("set_flags"));
        s.isEnding = json.optBoolean("is_ending", false);
        s.isCover = json.optBoolean("is_cover", false);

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
                cue.transcript = optStringOrNull(bObj, "transcript");
                cue.mode = bObj.getString("mode");
                block.audio = cue;
            } else if ("map_update".equals(block.type)) {
                block.entityId = bObj.getString("entity_id");
                block.assetState = bObj.getString("asset_state");
            }
            s.blocks.add(block);
        }

        JSONArray branchesArr = json.optJSONArray("branches");
        if (branchesArr != null) {
            for (int i = 0; i < branchesArr.length(); i++) {
                JSONObject br = branchesArr.getJSONObject(i);
                ReadenModels.Branch b = new ReadenModels.Branch();
                b.label = br.getString("label");
                b.target = br.getString("target");
                b.slot = optStringOrNull(br, "slot");
                b.requireFlags = toStringList(br.optJSONArray("require_flags"));
                b.timeGate = parseTimeGate(br.optJSONObject("time_gate"));
                s.branches.add(b);
            }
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
                c.timeGate = parseTimeGate(cObj.optJSONObject("time_gate"));
                s.choices.add(c);
            }
        }
        return s;
    }

    private static ReadenModels.TimeGate parseTimeGate(JSONObject tgObj) throws Exception {
        if (tgObj == null) return null;
        ReadenModels.TimeGate tg = new ReadenModels.TimeGate();
        tg.mode = tgObj.getString("mode");
        tg.after = optStringOrNull(tgObj, "after");
        tg.freeModeAllowed = tgObj.getBoolean("free_mode_allowed");
        return tg;
    }

    private static List<String> toStringList(JSONArray arr) throws Exception {
        List<String> list = new ArrayList<String>();
        if (arr == null) return list;
        for (int i = 0; i < arr.length(); i++) {
            list.add(arr.getString(i));
        }
        return list;
    }

    private static String optStringOrNull(JSONObject obj, String key) {
        if (obj.has(key) && !obj.isNull(key)) {
            return obj.optString(key, null);
        }
        return null;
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
