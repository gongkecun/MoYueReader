package com.moyue.reader.parser;

import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HtmlParserTest {
    @TempDir
    Path temp;

    @Test
    void parsesStandaloneHtmlWithHeadingsAndFormatting() throws Exception {
        Path html = temp.resolve("notes.html");
        String doc = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>网页标题</title>"
                + "<style>p{color:red}</style><script>alert(1)</script></head><body>"
                + "<h1>第一部分</h1><p>普通文字，<b>加粗</b>与<i>斜体</i>。</p>"
                + "<blockquote>引用的一句话。</blockquote>"
                + "<h2>第二部分</h2><p>结尾段落。</p></body></html>";
        Files.write(html, doc.getBytes("UTF-8"));
        Book book = BookParser.parse(html, "网页笔记");
        assertEquals(BookFormat.HTML, book.getFormat());
        assertEquals("网页笔记", book.getTitle());
        assertFalse(book.getChapters().isEmpty());
        int paragraphs = 0;
        boolean boldFound = false;
        boolean quoteFound = false;
        for (com.moyue.reader.model.Chapter c : book.getChapters()) {
            paragraphs += c.getBlocks().size();
            for (com.moyue.reader.model.Block b : c.getBlocks()) {
                if (b.plainText().contains("普通文字")) {
                    boldFound = b.getInlines().stream().anyMatch(i -> i.isBold() && "加粗".equals(i.getText()));
                }
                if (b.plainText().contains("引用的一句话")) {
                    quoteFound = true;
                }
            }
        }
        assertTrue(paragraphs >= 3);
        assertTrue(boldFound);
        assertTrue(quoteFound);
        assertTrue(book.getEndOffset() > 0);
    }
}
