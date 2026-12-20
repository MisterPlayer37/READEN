package com.readen.legacy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SceneChunker {

    public static final int DEFAULT_MAX_CHARS_PER_CHUNK = 1100;

    private SceneChunker() {}

    public static List<List<ReadenModels.Block>> partition(ReadenModels.Scene scene) {
        return partition(scene, DEFAULT_MAX_CHARS_PER_CHUNK);
    }

    public static List<List<ReadenModels.Block>> partition(
            ReadenModels.Scene scene,
            int maxCharsPerChunk) {
        if (scene == null || scene.blocks.isEmpty()) {
            List<List<ReadenModels.Block>> single = new ArrayList<List<ReadenModels.Block>>();
            single.add(Collections.<ReadenModels.Block>emptyList());
            return single;
        }

        List<List<ReadenModels.Block>> chunks = new ArrayList<List<ReadenModels.Block>>();
        List<ReadenModels.Block> current = new ArrayList<ReadenModels.Block>();
        int currentChars = 0;

        for (ReadenModels.Block block : scene.blocks) {
            int weight = 120;
            if ("text".equals(block.type) && block.text != null) {
                InlineTagParser.ParsedTextBlock parsed = InlineTagParser.parse(block.text);
                weight = parsed.cleanText.length() + parsed.images.size() * 240;
            }

            if (!current.isEmpty() && currentChars + weight > maxCharsPerChunk) {
                chunks.add(current);
                current = new ArrayList<ReadenModels.Block>();
                currentChars = 0;
            }
            current.add(block);
            currentChars += weight;
        }

        if (!current.isEmpty()) {
            chunks.add(current);
        }
        if (chunks.isEmpty()) {
            chunks.add(Collections.<ReadenModels.Block>emptyList());
        }
        return chunks;
    }
}
