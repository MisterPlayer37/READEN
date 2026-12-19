package com.readen.legacy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ReadenModels {

    private ReadenModels() {}

    public static class Manifest {
        public String formatVersion;
        public String id;
        public String title;
        public String author;
        public String entryScene;
        public List<String> scenes = new ArrayList<String>();
        public Assets assets;
        public MapAtlas mapAtlas;
        public BookTheme theme;
        public String themeFile;
        public Map<String, NodeStyle> styles = new LinkedHashMap<String, NodeStyle>();
        public boolean compatLenient;
    }

    public static class Assets {
        public List<String> audio = new ArrayList<String>();
        public List<String> maps = new ArrayList<String>();
    }

    public static class MapAtlas {
        public String baseSvg;
        public Map<String, AtlasEntity> entities = new LinkedHashMap<String, AtlasEntity>();
    }

    public static class AtlasEntity {
        public float x;
        public float y;
        public Map<String, String> states = new LinkedHashMap<String, String>();
    }

    public static class BookTheme {
        public String id;
        public Map<String, String> palette = new LinkedHashMap<String, String>();
        public String fallbackStyle;
        public String fontFamily;
        public String fontFile;
        public ThemeTilemap tilemap;
    }

    public static class ThemeTilemap {
        public String src;
        public Map<String, TileRect> regions = new LinkedHashMap<String, TileRect>();
    }

    public static class TileRect {
        public int x;
        public int y;
        public int w;
        public int h;
    }

    public static class NodeStyle {
        public String tilemap;
        public String fontFile;
        public Map<String, String> palette = new LinkedHashMap<String, String>();
        public Map<String, TileRect> regions = new LinkedHashMap<String, TileRect>();
    }

    public static class Scene {
        public String id;
        public String title;
        public List<Block> blocks = new ArrayList<Block>();
        public String next;
        public List<Branch> branches = new ArrayList<Branch>();
        public String pageStyle;
        public MapUpdate mapUpdate;
        public List<String> setFlags = new ArrayList<String>();
        public List<Choice> choices = new ArrayList<Choice>();
        public boolean isEnding;
        public boolean isCover;
    }

    public static class TocEntry {
        public String id;
        public String title;
        public int order;
        public String kind;
        public String returnTarget;

        public TocEntry(String id, String title, int order, String kind, String returnTarget) {
            this.id = id;
            this.title = title;
            this.order = order;
            this.kind = kind;
            this.returnTarget = returnTarget;
        }
    }

    public static class Block {
        public String type; // "text", "audio", "map_update"
        public String text;
        public AudioCue audio;
        public String entityId;
        public String assetState;
    }

    public static class AudioCue {
        public String src;
        public String transcript;
        public String mode; // "ambient" | "voice" | "sfx"
    }

    public static class MapUpdate {
        public String mapId;
        public String location;
        public String stateLayer;
    }

    public static class Branch {
        public String label;
        public String target;
        public String slot; // "top" | "bottom" | "split" | null
        public List<String> requireFlags = new ArrayList<String>();
        public TimeGate timeGate;
    }

    public static class Choice {
        public String label;
        public String target;
        public List<String> requireFlags = new ArrayList<String>();
        public TimeGate timeGate;
    }

    public static class TimeGate {
        public String mode; // "story" | "real"
        public String after;
        public boolean freeModeAllowed;
    }
}
