package com.moyue.reader.parser;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.Chapter;
import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TxtParserTest {
    @Test
    void splitsChineseChaptersAndKeepsPreface() throws Exception {
        String text = "写在前面的话。\n\n"
                + "第一章 山雨\n\n山色空蒙雨亦奇。\n水光潋滟晴方好。\n\n"
                + "第二章 归舟\n\n欲把西湖比西子。\n淡妆浓抹总相宜。\n";
        Book book = TxtParser.parse(text.getBytes("UTF-8"), "测试文本");
        assertEquals(BookFormat.TXT, book.getFormat());
        assertEquals("测试文本", book.getTitle());
        assertEquals(3, book.getChapters().size());
        assertEquals("前言", book.getChapters().get(0).getTitle());
        Chapter first = book.getChapters().get(1);
        assertEquals("第一章 山雨", first.getTitle());
        assertEquals(2, first.getBlocks().size());
        assertEquals("山色空蒙雨亦奇。", first.getBlocks().get(0).plainText());
        Chapter second = book.getChapters().get(2);
        assertEquals("第二章 归舟", second.getTitle());
        assertEquals("欲把西湖比西子。", second.getBlocks().get(0).plainText());
        assertTrue(book.getEndOffset() > 0);
        assertTrue(second.getTitleOffset() > first.getTitleOffset());
        assertTrue(second.getBlocks().get(0).getStartOffset() >= second.getTitleOffset());
        int previousEnd = 0;
        for (Chapter chapter : book.getChapters()) {
            assertTrue(chapter.getTitleOffset() >= previousEnd);
            for (Block block : chapter.getBlocks()) {
                assertTrue(block.getStartOffset() >= chapter.getTitleOffset());
                assertTrue(block.getEndOffset() > block.getStartOffset());
            }
            previousEnd = chapter.getEndOffset();
        }
    }

    @Test
    void decodesGb18030Text() throws Exception {
        String text = "序章\n\n这是一个使用 GB18030 编码保存的文本文件。\n";
        if (!Charset.isSupported("GB18030")) {
            return;
        }
        Book book = TxtParser.parse(text.getBytes("GB18030"), "编码测试");
        assertEquals("序章", book.getChapters().get(0).getTitle());
        assertEquals("这是一个使用 GB18030 编码保存的文本文件。", book.getChapters().get(0).getBlocks().get(0).plainText());
    }

    @Test
    void createsSingleChapterWithoutHeadingsAndRejectsEmptyInput() throws Exception {
        Book book = TxtParser.parse("只有一段普通的文字，没有章节标题。".getBytes("UTF-8"), "无章节");
        assertEquals(1, book.getChapters().size());
        assertEquals("无章节", book.getChapters().get(0).getTitle());
        assertNotNull(book.getChapters().get(0).getBlocks().get(0).plainText());
        assertThrows(java.io.IOException.class, () -> TxtParser.parse("   \n\n  ".getBytes("UTF-8"), "空"));
    }

    @Test
    void chapterOffsetsAreUniqueAndMonotonic() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 5; i++) {
            sb.append("第").append(i).append("章 标题").append(i).append("\n\n这是第").append(i).append("章的正文内容。\n\n");
        }
        Book book = TxtParser.parse(sb.toString().getBytes("UTF-8"), "多章");
        assertEquals(5, book.getChapters().size());
        int last = -1;
        for (Chapter chapter : book.getChapters()) {
            assertTrue(chapter.getTitleOffset() > last);
            last = chapter.getTitleOffset();
        }
        assertEquals(book.getChapters().size(), book.getCharacterCount() > 0 ? book.getChapters().size() : -1);
    }
}
