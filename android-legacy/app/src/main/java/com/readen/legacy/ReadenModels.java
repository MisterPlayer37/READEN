package com.readen.legacy;

import java.util.ArrayList;
import java.util.List;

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
    }

    public static class Assets {
        public List<String> audio = new ArrayList<String>();
        public List<String> maps = new ArrayList<String>();
    }

    public static class Scene {
        public String id;
        public String title;
        public List<Block> blocks = new ArrayList<Block>();
        public MapUpdate mapUpdate;
        public List<String> setFlags = new ArrayList<String>();
        public List<Choice> choices = new ArrayList<Choice>();
        public boolean isEnding;
    }

    public static class Block {
        public String type; // "text" or "audio"
        public String text;
        public AudioCue audio;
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
