package com.readen.legacy;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class InlineTagParser {

    public static class ImageCue {
        public final String src;
        public final String captionOrLabel;
        public final boolean isSpoiler;

        public ImageCue(String src, String captionOrLabel, boolean isSpoiler) {
            this.src = src;
            this.captionOrLabel = captionOrLabel;
            this.isSpoiler = isSpoiler;
        }
    }

    public static class MapPair {
        public final String entityId;
        public final String assetState;

        public MapPair(String entityId, String assetState) {
            this.entityId = entityId;
            this.assetState = assetState;
        }
    }

    public static class ParsedTextBlock {
        public final String cleanText;
        public final String styleId;
        public final List<MapPair> mapUpdates;
        public final List<ReadenModels.AudioCue> audioCues;
        public final List<ImageCue> images;

        public ParsedTextBlock(
                String cleanText,
                String styleId,
                List<MapPair> mapUpdates,
                List<ReadenModels.AudioCue> audioCues,
                List<ImageCue> images) {
            this.cleanText = cleanText;
            this.styleId = styleId;
            this.mapUpdates = mapUpdates;
            this.audioCues = audioCues;
            this.images = images;
        }
    }

    private static final Pattern AT_TAG_PATTERN = Pattern.compile("@(style|map|audio)\\(([^)]*)\\)");

    private InlineTagParser() {}

    public static ParsedTextBlock parse(String raw) {
        if (raw == null) {
            return new ParsedTextBlock("", null,
                    new ArrayList<MapPair>(),
                    new ArrayList<ReadenModels.AudioCue>(),
                    new ArrayList<ImageCue>());
        }

        String styleId = null;
        List<MapPair> mapUpdates = new ArrayList<MapPair>();
        List<ReadenModels.AudioCue> audioCues = new ArrayList<ReadenModels.AudioCue>();
        List<ImageCue> images = new ArrayList<ImageCue>();

        // 1. Parse prior @style(...), @map(...), @audio(...)
        Matcher m = AT_TAG_PATTERN.matcher(raw);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String name = m.group(1);
            String[] parts = m.group(2).split(",");
            if ("style".equals(name) && parts.length >= 1) {
                String id = parts[0].trim();
                if (!id.isEmpty()) styleId = id;
            } else if ("map".equals(name) && parts.length >= 2) {
                String e = parts[0].trim();
                String s = parts[1].trim();
                if (!e.isEmpty() && !s.isEmpty()) mapUpdates.add(new MapPair(e, s));
            } else if ("audio".equals(name) && parts.length >= 2) {
                String src = parts[0].trim();
                String mode = parts[1].trim().toLowerCase();
                if (!src.isEmpty()) {
                    ReadenModels.AudioCue cue = new ReadenModels.AudioCue();
                    cue.src = src;
                    cue.mode = mode;
                    audioCues.add(cue);
                }
            }
            m.appendReplacement(sb, "");
        }
        m.appendTail(sb);
        String afterAt = sb.toString();

        // 2. Parse LaTeX-style \style{...}, \audio{...}{...}, \mapupdate{...}{...}, \img{...}, \spoilerimg{...}
        StringBuilder out = new StringBuilder(afterAt.length());
        int i = 0;
        int len = afterAt.length();
        while (i < len) {
            char ch = afterAt.charAt(i);
            if (ch == '\\' && i + 1 < len) {
                char next = afterAt.charAt(i + 1);
                if (next == '\\' || next == '{' || next == '}') {
                    out.append(next);
                    i += 2;
                    continue;
                }
                int nameStart = i + 1;
                int nameEnd = nameStart;
                while (nameEnd < len && Character.isLetter(afterAt.charAt(nameEnd))) {
                    nameEnd++;
                }
                if (nameEnd == nameStart) {
                    out.append(ch);
                    i++;
                    continue;
                }
                String macroName = afterAt.substring(nameStart, nameEnd);
                int cursor = nameEnd;
                List<String> args = new ArrayList<String>();
                while (cursor < len && afterAt.charAt(cursor) == '{') {
                    int depth = 1;
                    int argStart = cursor + 1;
                    cursor++;
                    while (cursor < len && depth > 0) {
                        char c = afterAt.charAt(cursor);
                        if (c == '\\' && cursor + 1 < len) {
                            cursor += 2;
                            continue;
                        }
                        if (c == '{') depth++;
                        else if (c == '}') depth--;
                        cursor++;
                    }
                    if (depth == 0) {
                        args.add(afterAt.substring(argStart, cursor - 1).trim());
                    } else {
                        break;
                    }
                }

                if ("style".equals(macroName) && !args.isEmpty() && !args.get(0).isEmpty()) {
                    styleId = args.get(0);
                } else if ("mapupdate".equals(macroName) && args.size() >= 2
                        && !args.get(0).isEmpty() && !args.get(1).isEmpty()) {
                    mapUpdates.add(new MapPair(args.get(0), args.get(1)));
                } else if ("audio".equals(macroName) && args.size() >= 2 && !args.get(0).isEmpty()) {
                    ReadenModels.AudioCue cue = new ReadenModels.AudioCue();
                    cue.src = args.get(0);
                    cue.mode = args.get(1).toLowerCase();
                    audioCues.add(cue);
                } else if (("img".equals(macroName) || "spoilerimg".equals(macroName))
                        && !args.isEmpty() && !args.get(0).isEmpty()) {
                    String cap = args.size() >= 2 && !args.get(1).isEmpty() ? args.get(1) : null;
                    images.add(new ImageCue(args.get(0), cap, "spoilerimg".equals(macroName)));
                } else if ("textbf".equals(macroName) && !args.isEmpty() && !args.get(0).isEmpty()) {
                    out.append("**").append(args.get(0)).append("**");
                } else if ("textit".equals(macroName) && !args.isEmpty() && !args.get(0).isEmpty()) {
                    out.append("*").append(args.get(0)).append("*");
                } else if ("underline".equals(macroName) && !args.isEmpty() && !args.get(0).isEmpty()) {
                    out.append("__").append(args.get(0)).append("__");
                } else if (("title".equals(macroName) || "name".equals(macroName))
                        && !args.isEmpty() && !args.get(0).isEmpty()) {
                    out.append("^").append(args.get(0)).append("^");
                }
                i = cursor;
            } else {
                out.append(ch);
                i++;
            }
        }

        String clean = out.toString().replaceAll(" {2,}", " ").trim();
        return new ParsedTextBlock(clean, styleId, mapUpdates, audioCues, images);
    }
}
