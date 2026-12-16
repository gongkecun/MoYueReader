package com.moyue.reader.core;

import com.moyue.reader.model.Book;
import com.moyue.reader.model.Chapter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * Caches the chapter index of an imported book, keyed by the MD5 of the stored file.
 * Imported books rarely change afterwards, so the chapter browser can open instantly from the
 * cache instead of parsing the whole file again.
 */
public final class ChapterIndexCache {
    public static final int VERSION = 1;

    /** One chapter entry of the cached index. */
    public static final class Item {
        public int index;
        public String title = "";
        public int titleOffset;
        public int endOffset;
        public int charCount;
    }

    /** Serializable chapter index. */
    public static final class Index {
        public int version = VERSION;
        public String md5 = "";
        public String title = "";
        public String author = "";
        public int charCount;
        public long fileSize;
        public long createdAt;
        public List<Item> chapters = new ArrayList<Item>();
        /** Not persisted: tells the UI whether this index came from the cache. */
        public transient boolean fromCache;
    }

    private ChapterIndexCache() {
    }

    /** Streams the file through MD5; the digest is the cache key. */
    public static String md5(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] buffer = new byte[1 << 16];
            try (InputStream in = Files.newInputStream(file)) {
                int read;
                while ((read = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, read);
                }
            }
            StringBuilder sb = new StringBuilder(32);
            for (byte b : digest.digest()) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("当前环境不支持 MD5", e);
        }
    }

    public static Path fileFor(Path cacheDir, String md5) {
        return cacheDir.resolve("chapters-" + md5 + ".json");
    }

    /** Returns the cached index, or null when it is missing, outdated or written for another file. */
    public static Index load(Path file, String md5) {
        Index index = JsonFiles.read(file, Index.class);
        if (index == null || index.version != VERSION || index.chapters == null) {
            return null;
        }
        if (md5 == null || !md5.equals(index.md5)) {
            return null;
        }
        return index;
    }

    public static void save(Path file, Index index) {
        try {
            JsonFiles.writeAtomic(file, index);
        } catch (IOException e) {
            AppLog.warn("Failed to write chapter index cache " + file + ": " + e.getMessage());
        }
    }

    public static Index fromBook(Book book, String md5, long fileSize) {
        Index index = new Index();
        index.md5 = md5;
        index.title = book.getTitle();
        index.author = book.getAuthor();
        index.charCount = book.getCharacterCount();
        index.fileSize = fileSize;
        index.createdAt = System.currentTimeMillis();
        List<Chapter> chapters = book.getChapters();
        for (int i = 0; i < chapters.size(); i++) {
            Chapter chapter = chapters.get(i);
            Item item = new Item();
            item.index = i;
            item.title = chapter.getTitle() == null ? "" : chapter.getTitle();
            item.titleOffset = chapter.getTitleOffset();
            item.endOffset = chapter.getEndOffset();
            item.charCount = Math.max(0, chapter.getEndOffset() - chapter.getTitleOffset());
            index.chapters.add(item);
        }
        return index;
    }
}
