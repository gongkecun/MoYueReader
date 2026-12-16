package com.moyue.reader.model;

import java.util.ArrayList;
import java.util.List;

/** A logical content block extracted from an ebook document. */
public final class Block {
    private BlockType type = BlockType.PARAGRAPH;
    /** Heading level 1..6; 0 when not a heading. */
    private int level;
    private List<Inline> inlines = new ArrayList<Inline>();
    /** Resource path inside the book for IMAGE blocks. */
    private String imagePath;
    private String alt;
    /** First global character offset covered by this block. */
    private int startOffset;
    /** End global offset (exclusive). */
    private int endOffset;

    public Block() {
    }

    public static Block text(BlockType type, int level, List<Inline> inlines) {
        Block b = new Block();
        b.type = type;
        b.level = level;
        b.inlines = inlines == null ? new ArrayList<Inline>() : inlines;
        return b;
    }

    public static Block paragraph(String text) {
        List<Inline> runs = new ArrayList<Inline>();
        if (text != null && !text.isEmpty()) {
            runs.add(new Inline(text, false, false, false));
        }
        return text(BlockType.PARAGRAPH, 0, runs);
    }

    public static Block heading(String text, int level) {
        List<Inline> runs = new ArrayList<Inline>();
        if (text != null && !text.isEmpty()) {
            runs.add(new Inline(text, true, false, false));
        }
        return text(BlockType.HEADING, Math.max(1, Math.min(6, level)), runs);
    }

    public static Block image(String imagePath, String alt) {
        Block b = new Block();
        b.type = BlockType.IMAGE;
        b.imagePath = imagePath;
        b.alt = alt;
        return b;
    }

    public static Block rule() {
        Block b = new Block();
        b.type = BlockType.RULE;
        return b;
    }

    public BlockType getType() {
        return type;
    }

    public void setType(BlockType type) {
        this.type = type;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public List<Inline> getInlines() {
        return inlines;
    }

    public void setInlines(List<Inline> inlines) {
        this.inlines = inlines;
    }

    public String getImagePath() {
        return imagePath;
    }

    public void setImagePath(String imagePath) {
        this.imagePath = imagePath;
    }

    public String getAlt() {
        return alt;
    }

    public void setAlt(String alt) {
        this.alt = alt;
    }

    public int getStartOffset() {
        return startOffset;
    }

    public void setStartOffset(int startOffset) {
        this.startOffset = startOffset;
    }

    public int getEndOffset() {
        return endOffset;
    }

    public void setEndOffset(int endOffset) {
        this.endOffset = endOffset;
    }

    public String plainText() {
        StringBuilder sb = new StringBuilder();
        for (Inline inline : inlines) {
            sb.append(inline.getText());
        }
        return sb.toString();
    }

    public boolean isBlankText() {
        return type != BlockType.IMAGE && type != BlockType.RULE && plainText().trim().isEmpty();
    }
}
