package com.moyue.reader.model;

/** Persistent bookshelf record. The physical file is stored under a stable id-based name. */
public final class BookRecord {
    private String id;
    private String title;
    private String storedFile;
    private String originalFileName;
    private BookFormat format = BookFormat.TXT;
    /** Pastel cover colour used when the book has no cover image. Always persisted. */
    private String coverColor;
    /** Cover image file name under covers/, or null. */
    private String coverImage;
    private String author = "";
    private long addedAt;

    public BookRecord() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getStoredFile() {
        return storedFile;
    }

    public void setStoredFile(String storedFile) {
        this.storedFile = storedFile;
    }

    public String getOriginalFileName() {
        return originalFileName;
    }

    public void setOriginalFileName(String originalFileName) {
        this.originalFileName = originalFileName;
    }

    public BookFormat getFormat() {
        return format;
    }

    public void setFormat(BookFormat format) {
        this.format = format;
    }

    public String getCoverColor() {
        return coverColor;
    }

    public void setCoverColor(String coverColor) {
        this.coverColor = coverColor;
    }

    public String getCoverImage() {
        return coverImage;
    }

    public void setCoverImage(String coverImage) {
        this.coverImage = coverImage;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public long getAddedAt() {
        return addedAt;
    }

    public void setAddedAt(long addedAt) {
        this.addedAt = addedAt;
    }
}
