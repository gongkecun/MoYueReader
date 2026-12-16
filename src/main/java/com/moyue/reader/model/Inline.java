package com.moyue.reader.model;

/** One inline styled run inside a block. Character offsets are global within a book. */
public final class Inline {
    private String text;
    private boolean bold;
    private boolean italic;
    private boolean underline;
    private int startOffset;

    public Inline() {
    }

    public Inline(String text, boolean bold, boolean italic, boolean underline) {
        this.text = text == null ? "" : text;
        this.bold = bold;
        this.italic = italic;
        this.underline = underline;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public boolean isBold() {
        return bold;
    }

    public void setBold(boolean bold) {
        this.bold = bold;
    }

    public boolean isItalic() {
        return italic;
    }

    public void setItalic(boolean italic) {
        this.italic = italic;
    }

    public boolean isUnderline() {
        return underline;
    }

    public void setUnderline(boolean underline) {
        this.underline = underline;
    }

    public int getStartOffset() {
        return startOffset;
    }

    public void setStartOffset(int startOffset) {
        this.startOffset = startOffset;
    }
}
