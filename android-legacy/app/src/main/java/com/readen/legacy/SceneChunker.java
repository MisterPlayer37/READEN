package com.readen.legacy;

import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SceneChunker {

    public static final class SceneChunk {
        public final List<ReadenModels.Block> blocks;
        public final int startBlockIndex;
        public final boolean isOversized;

        public SceneChunk(List<ReadenModels.Block> blocks, int startBlockIndex, boolean isOversized) {
            this.blocks = blocks;
            this.startBlockIndex = startBlockIndex;
            this.isOversized = isOversized;
        }
    }

    public static final class LayoutConfig {
        public int usableWidthPx = 800;
        public int usableHeightPx = 1200;
        public int firstChunkHeaderPx = 140;
        public int continuationHeaderPx = 56;
        public int footerReservePx = 64;
        public int blockSpacingPx = 24;
        public int audioCueHeightPx = 110;
        public int inlineImageHeightPx = 400;
        public int spoilerButtonHeightPx = 96;
        public int mapBadgeHeightPx = 48;
        public boolean showAudioBlocks = true;
        public TextPaint textPaint = null;
        public float lineSpacingMult = 1.45f;
    }

    private SceneChunker() {}

    public static List<SceneChunk> partition(ReadenModels.Scene scene) {
        return partition(scene, new LayoutConfig());
    }

    public static List<SceneChunk> partition(ReadenModels.Scene scene, LayoutConfig cfg) {
        if (scene == null || scene.blocks.isEmpty()) {
            List<SceneChunk> single = new ArrayList<SceneChunk>();
            single.add(new SceneChunk(Collections.<ReadenModels.Block>emptyList(), 0, false));
            return single;
        }

        List<SceneChunk> chunks = new ArrayList<SceneChunk>();
        List<ReadenModels.Block> current = new ArrayList<ReadenModels.Block>();
        int currentStartIdx = 0;
        int currentHeightPx = 0;

        for (int i = 0; i < scene.blocks.size(); i++) {
            ReadenModels.Block block = scene.blocks.get(i);
            int blockHeight = estimateBlockHeightPx(block, cfg);
            int budget = budgetForChunk(chunks.isEmpty(), cfg);
            int spacing = current.isEmpty() ? 0 : cfg.blockSpacingPx;

            if (!current.isEmpty() && currentHeightPx + spacing + blockHeight > budget) {
                chunks.add(new SceneChunk(
                        current,
                        currentStartIdx,
                        current.size() == 1 && currentHeightPx > budget));
                current = new ArrayList<ReadenModels.Block>();
                currentStartIdx = i;
                currentHeightPx = 0;
            }

            if (!current.isEmpty()) {
                currentHeightPx += cfg.blockSpacingPx;
            }
            current.add(block);
            currentHeightPx += blockHeight;
        }

        if (!current.isEmpty()) {
            int budget = budgetForChunk(chunks.isEmpty(), cfg);
            chunks.add(new SceneChunk(
                    current,
                    currentStartIdx,
                    current.size() == 1 && currentHeightPx > budget));
        }

        if (chunks.isEmpty()) {
            chunks.add(new SceneChunk(Collections.<ReadenModels.Block>emptyList(), 0, false));
        }
        return chunks;
    }

    public static int findChunkForAnchor(List<SceneChunk> chunks, int anchorBlockIndex) {
        if (chunks == null || chunks.isEmpty()) return 0;
        int bestIdx = 0;
        for (int i = 0; i < chunks.size(); i++) {
            if (chunks.get(i).startBlockIndex <= anchorBlockIndex) {
                bestIdx = i;
            } else {
                break;
            }
        }
        return bestIdx;
    }

    private static int budgetForChunk(boolean isFirst, LayoutConfig cfg) {
        int header = isFirst ? cfg.firstChunkHeaderPx : cfg.continuationHeaderPx;
        return Math.max(180, cfg.usableHeightPx - header - cfg.footerReservePx);
    }

    private static int estimateBlockHeightPx(ReadenModels.Block block, LayoutConfig cfg) {
        if ("text".equals(block.type) && block.text != null) {
            InlineTagParser.ParsedTextBlock parsed = InlineTagParser.parse(block.text);
            int h = 0;
            if (!parsed.cleanText.isEmpty()) {
                CharSequence rich = RichTextParser.parse(parsed.cleanText, "sans");
                if (rich.length() > 0) {
                    h += measureTextPx(rich, cfg);
                }
            }
            if (cfg.showAudioBlocks && !parsed.audioCues.isEmpty()) {
                h += parsed.audioCues.size() * (cfg.audioCueHeightPx + cfg.blockSpacingPx);
            }
            for (InlineTagParser.ImageCue img : parsed.images) {
                h += (img.isSpoiler ? cfg.spoilerButtonHeightPx : cfg.inlineImageHeightPx) + cfg.blockSpacingPx;
            }
            return Math.max(1, h);
        } else if ("audio".equals(block.type)) {
            return cfg.showAudioBlocks ? cfg.audioCueHeightPx : 0;
        } else if ("map_update".equals(block.type)) {
            return cfg.mapBadgeHeightPx;
        }
        return 1;
    }

    private static int measureTextPx(CharSequence text, LayoutConfig cfg) {
        if (cfg.textPaint != null && cfg.usableWidthPx > 0) {
            StaticLayout layout = new StaticLayout(
                    text,
                    cfg.textPaint,
                    cfg.usableWidthPx,
                    Layout.Alignment.ALIGN_NORMAL,
                    cfg.lineSpacingMult,
                    0f,
                    true);
            return layout.getHeight();
        }
        int charsPerLine = Math.max(20, cfg.usableWidthPx / 24);
        int lines = Math.max(1, (text.length() + charsPerLine - 1) / charsPerLine);
        return lines * 56;
    }
}
