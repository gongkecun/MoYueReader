package com.moyue.reader.model;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory representation of a parsed ebook. It is never serialized as a whole; only metadata and
 * reading progress are persisted.
 */
public final class Book {
    private static final int MAX_CACHED_IMAGES = 32;

    private String title = "";
    private String author = "";
    private BookFormat format = BookFormat.TXT;
    private final List<Chapter> chapters = new ArrayList<Chapter>();
    /** Image resources referenced by image blocks, keyed by normalized resource path. */
    private final Map<String, byte[]> resources = new HashMap<String, byte[]>();
    /** Extracted cover image bytes, if the source format contains an explicit cover. */
    private byte[] coverBytes;
    private int endOffset;
    /** Bounded access-order LRU cache of decoded images to cap heap usage on image-heavy EPUBs. */
    private final transient Map<String, BufferedImage> imageCache = new LinkedHashMap<String, BufferedImage>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > MAX_CACHED_IMAGES;
        }
    };

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title == null ? "" : title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author == null ? "" : author;
    }

    public BookFormat getFormat() {
        return format;
    }

    public void setFormat(BookFormat format) {
        this.format = format;
    }

    public List<Chapter> getChapters() {
        return chapters;
    }

    public Map<String, byte[]> getResources() {
        return resources;
    }

    public byte[] getCoverBytes() {
        return coverBytes;
    }

    public void setCoverBytes(byte[] coverBytes) {
        this.coverBytes = coverBytes;
    }

    public int getEndOffset() {
        return endOffset;
    }

    public int getCharacterCount() {
        return endOffset;
    }

    /** Assigns globally unique, contiguous character offsets used for progress and anchor preservation. */
    public void assignOffsets() {
        int cursor = 0;
        for (Chapter chapter : chapters) {
            chapter.setTitleOffset(cursor);
            cursor += Math.max(0, chapter.getTitle().length());
            if (chapter.getTitle().isEmpty()) {
                cursor += 1;
            }
            for (Block block : chapter.getBlocks()) {
                block.setStartOffset(cursor);
                if (block.getType() == BlockType.IMAGE || block.getType() == BlockType.RULE) {
                    cursor += 1;
                } else {
                    for (Inline inline : block.getInlines()) {
                        inline.setStartOffset(cursor);
                        cursor += inline.getText().length();
                    }
                }
                block.setEndOffset(cursor);
                if (block.getEndOffset() <= block.getStartOffset()) {
                    cursor += 1;
                    block.setEndOffset(cursor);
                }
            }
            chapter.setEndOffset(cursor);
        }
        endOffset = Math.max(1, cursor);
    }

    /** Loads and caches an image. Returns null when the resource is missing or unsupported. */
    public synchronized BufferedImage loadImage(String path) {
        if (path == null) {
            return null;
        }
        if (imageCache.containsKey(path)) {
            return imageCache.get(path);
        }
        byte[] bytes = resources.get(path);
        if (bytes == null) {
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image != null) {
                imageCache.put(path, image);
            }
            return image;
        } catch (IOException e) {
            return null;
        }
    }
}
