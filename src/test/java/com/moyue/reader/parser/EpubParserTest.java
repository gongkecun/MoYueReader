package com.moyue.reader.parser;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.Chapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EpubParserTest {
    @TempDir
    Path temp;

    @Test
    void parsesEpub3WithNavTocAndCoverAndInlineImage() throws Exception {
        Path epub = temp.resolve("sample.epub");
        byte[] coverPng = png(240, 320, new Color(0x3E, 0x6B, 0x5A));
        byte[] inlinePng = png(120, 80, new Color(0xC9, 0x96, 0x58));
        writeEpub(epub, coverPng, inlinePng);

        Book book = EpubParser.parse(epub, null);
        assertEquals(BookFormat.EPUB, book.getFormat());
        assertEquals("测试之书", book.getTitle());
        assertEquals("作者甲", book.getAuthor());
        assertNotNull(book.getCoverBytes());
        assertTrue(book.getCoverBytes().length > 0);

        assertEquals(3, book.getChapters().size());
        Chapter cover = book.getChapters().get(0);
        assertEquals("封面", cover.getTitle());
        assertTrue(cover.getBlocks().stream().anyMatch(b -> b.getType() == BlockType.IMAGE));
        Chapter first = book.getChapters().get(1);
        assertEquals("第一章 起风", first.getTitle());
        assertTrue(first.getBlocks().stream().anyMatch(b -> b.plainText().contains("山色空蒙雨亦奇")));
        assertTrue(first.getBlocks().stream().anyMatch(b -> b.getType() == BlockType.IMAGE));
        Block imageBlock = first.getBlocks().stream().filter(b -> b.getType() == BlockType.IMAGE).findFirst().orElse(null);
        assertNotNull(imageBlock);
        assertNotNull(imageBlock.getImagePath());
        assertNotNull(book.getResources().get(imageBlock.getImagePath()));
        assertNotNull(book.loadImage(imageBlock.getImagePath()));

        Chapter second = book.getChapters().get(2);
        assertEquals("第二章 落雨", second.getTitle());
        assertTrue(second.getBlocks().stream().anyMatch(b -> b.plainText().contains("竹外桃花三两枝")));
        assertTrue(book.getEndOffset() > 0);
        assertTrue(second.getTitleOffset() > first.getTitleOffset());
    }

    @Test
    void fallsBackToSpineOrderWhenNavIsMissing() throws Exception {
        Path epub = temp.resolve("no-nav.epub");
        writeMinimalEpub(epub);
        Book book = EpubParser.parse(epub, "兜底书名");
        assertEquals(BookFormat.EPUB, book.getFormat());
        assertEquals("兜底书名", book.getTitle());
        assertTrue(book.getChapters().size() >= 2);
        assertTrue(book.getChapters().stream().anyMatch(c -> c.getTitle().contains("第一章"))
                || book.getChapters().get(0).getBlocks().stream().anyMatch(b -> b.plainText().contains("甲")));
    }

    private static byte[] png(int w, int h, Color color) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.setColor(Color.WHITE);
        g.drawString("cover", w / 3, h / 2);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private void writeEpub(Path file, byte[] coverPng, byte[] inlinePng) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            putStored(zip, "mimetype", "application/epub+zip");
            put(zip, "META-INF/container.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\">\n"
                    + "  <rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles>\n"
                    + "</container>");
            put(zip, "OEBPS/content.opf", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"id\">\n"
                    + "  <metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n"
                    + "    <dc:title>测试之书</dc:title>\n"
                    + "    <dc:creator>作者甲</dc:creator>\n"
                    + "    <dc:language>zh-CN</dc:language>\n"
                    + "  </metadata>\n"
                    + "  <manifest>\n"
                    + "    <item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>\n"
                    + "    <item id=\"cover\" href=\"cover.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
                    + "    <item id=\"c1\" href=\"chapter1.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
                    + "    <item id=\"c2\" href=\"chapter2.xhtml\" media-type=\"application/xhtml+xml\"/>\n"
                    + "    <item id=\"cover-img\" href=\"images/cover.png\" media-type=\"image/png\" properties=\"cover-image\"/>\n"
                    + "    <item id=\"pic\" href=\"images/pic.png\" media-type=\"image/png\"/>\n"
                    + "  </manifest>\n"
                    + "  <spine>\n"
                    + "    <itemref idref=\"cover\"/>\n"
                    + "    <itemref idref=\"c1\"/>\n"
                    + "    <itemref idref=\"c2\"/>\n"
                    + "  </spine>\n"
                    + "</package>");
            put(zip, "OEBPS/nav.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">\n"
                    + "<head><title>目录</title></head><body>\n"
                    + "<nav epub:type=\"toc\"><ol>\n"
                    + "  <li><a href=\"chapter1.xhtml\">第一章 起风</a></li>\n"
                    + "  <li><a href=\"chapter2.xhtml\">第二章 落雨</a></li>\n"
                    + "</ol></nav>\n</body></html>");
            put(zip, "OEBPS/cover.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body>"
                    + "<div><img src=\"images/cover.png\" alt=\"封面\"/></div></body></html>");
            put(zip, "OEBPS/chapter1.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>第一章</title></head><body>\n"
                    + "<h1>第一章 起风</h1>\n"
                    + "<p>山色空蒙雨亦奇，水光潋滟晴方好。</p>\n"
                    + "<p>欲把西湖比西子，淡妆浓抹总相宜。</p>\n"
                    + "<div class=\"pic\"><img src=\"images/pic.png\" alt=\"西湖插图\"/></div>\n"
                    + "</body></html>");
            put(zip, "OEBPS/chapter2.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>第二章</title></head><body>\n"
                    + "<h1>第二章 落雨</h1>\n"
                    + "<p>竹外桃花三两枝，春江水暖鸭先知。</p>\n"
                    + "</body></html>");
            putBytes(zip, "OEBPS/images/cover.png", coverPng);
            putBytes(zip, "OEBPS/images/pic.png", inlinePng);
        }
    }

    private void writeMinimalEpub(Path file) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
            putStored(zip, "mimetype", "application/epub+zip");
            put(zip, "META-INF/container.xml", "<?xml version=\"1.0\"?><container version=\"1.0\" "
                    + "xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles>"
                    + "<rootfile full-path=\"content.opf\" media-type=\"application/oebps-package+xml\"/>"
                    + "</rootfiles></container>");
            put(zip, "content.opf", "<?xml version=\"1.0\"?><package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\">"
                    + "<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>无目录</dc:title></metadata>"
                    + "<manifest>"
                    + "<item id=\"a\" href=\"a.html\" media-type=\"application/xhtml+xml\"/>"
                    + "<item id=\"b\" href=\"b.html\" media-type=\"application/xhtml+xml\"/>"
                    + "</manifest><spine><itemref idref=\"a\"/><itemref idref=\"b\"/></spine></package>");
            put(zip, "a.html", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><h1>第一章 甲</h1><p>第一段文字内容。</p></body></html>");
            put(zip, "b.html", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><h1>第二章 乙</h1><p>第二段文字内容。</p></body></html>");
        }
    }

    private static void putStored(ZipOutputStream zip, String name, String content) throws IOException {
        byte[] data = content.getBytes(StandardCharsets.UTF_8);
        ZipEntry entry = new ZipEntry(name);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(data.length);
        entry.setCompressedSize(data.length);
        CRC32 crc = new CRC32();
        crc.update(data);
        entry.setCrc(crc.getValue());
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void putBytes(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }
}
