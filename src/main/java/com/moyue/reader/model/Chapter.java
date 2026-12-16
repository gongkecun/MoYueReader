package com.moyue.reader.model;

import java.util.ArrayList;
import java.util.List;

/** One readable chapter. Titles and blocks are produced by parsers and consumed by the layout engine. */
public final class Chapter {
    private String title = "";
    private List<Block> blocks = new ArrayList<Block>();
    private int titleOffset;
    private int endOffset;

    public Chapter() {
    }

    public Chapter(String title, List<Block> blocks) {
        this.title = title == null ? "" : title;
        this.blocks = blocks == null ? new ArrayList<Block>() : blocks;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title == null ? "" : title;
    }

    public List<Block> getBlocks() {
        return blocks;
    }

    public void setBlocks(List<Block> blocks) {
        this.blocks = blocks;
    }

    public int getTitleOffset() {
        return titleOffset;
    }

    public void setTitleOffset(int titleOffset) {
        this.titleOffset = titleOffset;
    }

    public int getEndOffset() {
        return endOffset;
    }

    public void setEndOffset(int endOffset) {
        this.endOffset = endOffset;
    }
}
