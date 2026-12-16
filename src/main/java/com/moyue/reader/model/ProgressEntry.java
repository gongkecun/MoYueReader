package com.moyue.reader.model;

/** Reading progress for one book. Offsets are resumable across font and window changes. */
public final class ProgressEntry {
    private int offset;
    private int chapterIndex;
    private String chapterTitle = "";
    private double percent;
    private long readingSeconds;
    private long updatedAt;

    public ProgressEntry() {
    }

    public ProgressEntry(int offset, int chapterIndex, String chapterTitle, double percent,
                         long readingSeconds, long updatedAt) {
        this.offset = offset;
        this.chapterIndex = chapterIndex;
        this.chapterTitle = chapterTitle == null ? "" : chapterTitle;
        this.percent = percent;
        this.readingSeconds = readingSeconds;
        this.updatedAt = updatedAt;
    }

    public int getOffset() {
        return offset;
    }

    public void setOffset(int offset) {
        this.offset = offset;
    }

    public int getChapterIndex() {
        return chapterIndex;
    }

    public void setChapterIndex(int chapterIndex) {
        this.chapterIndex = chapterIndex;
    }

    public String getChapterTitle() {
        return chapterTitle;
    }

    public void setChapterTitle(String chapterTitle) {
        this.chapterTitle = chapterTitle;
    }

    public double getPercent() {
        return percent;
    }

    public void setPercent(double percent) {
        this.percent = percent;
    }

    public long getReadingSeconds() {
        return readingSeconds;
    }

    public void setReadingSeconds(long readingSeconds) {
        this.readingSeconds = readingSeconds;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }
}
