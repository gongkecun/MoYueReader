package com.moyue.reader.core;

import com.moyue.reader.model.Book;
import com.moyue.reader.model.Chapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Verifies the MD5-keyed chapter index cache used by the chapter browser. */
class ChapterIndexCacheTest {

    @Test
    void md5IsStableAndContentSensitive(@TempDir Path dir) throws Exception {
        Path a = dir.resolve("a.txt");
        Files.write(a, "hello".getBytes(StandardCharsets.UTF_8));
        String first = ChapterIndexCache.md5(a);
        assertEquals(32, first.length());
        assertEquals(first, ChapterIndexCache.md5(a));

        Path b = dir.resolve("b.txt");
        Files.write(b, "hello!".getBytes(StandardCharsets.UTF_8));
        assertNotEquals(first, ChapterIndexCache.md5(b));
    }

    @Test
    void indexRoundTripsAndIsKeyedByMd5(@TempDir Path dir) {
        Book book = new Book();
        book.setTitle("测试书");
        book.setAuthor("作者");
        book.getChapters().add(new Chapter("第一章", new ArrayList<com.moyue.reader.model.Block>()));
        book.getChapters().add(new Chapter("第二章", new ArrayList<com.moyue.reader.model.Block>()));
        book.assignOffsets();

        String md5 = "0123456789abcdef0123456789abcdef";
        ChapterIndexCache.Index index = ChapterIndexCache.fromBook(book, md5, 123L);
        Path file = ChapterIndexCache.fileFor(dir, md5);
        ChapterIndexCache.save(file, index);

        ChapterIndexCache.Index loaded = ChapterIndexCache.load(file, md5);
        assertNotNull(loaded);
        assertEquals(2, loaded.chapters.size());
        assertEquals("第二章", loaded.chapters.get(1).title);
        assertEquals(1, loaded.chapters.get(1).index);
        assertEquals(book.getChapters().get(1).getTitleOffset(), loaded.chapters.get(1).titleOffset);
        assertFalse(loaded.fromCache);

        assertNull(ChapterIndexCache.load(file, "ffffffffffffffffffffffffffffffff"));
        assertNull(ChapterIndexCache.load(dir.resolve("missing.json"), md5));
    }
}
