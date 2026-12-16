package com.moyue.reader.parser;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.Chapter;
import com.moyue.reader.model.Inline;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Single-file HTML/XHTML parser. Relative local images inside the same folder are embedded. */
public final class HtmlParser {
    private HtmlParser() {
    }

    public static Book parse(final Path sourceFile, final String titleHint, byte[] bytes) throws IOException {
        Document doc = Jsoup.parse(new ByteArrayInputStream(bytes), null, "");
        Element body = doc.body();
        if (body == null) {
            throw new IOException("HTML 文件没有正文");
        }
        final Path baseDir = sourceFile.toAbsolutePath().normalize().getParent();
        HtmlExtractor.ResourceLoader loader = new HtmlExtractor.ResourceLoader() {
            @Override
            public byte[] load(String href) throws IOException {
                if (baseDir == null) {
                    return null;
                }
                String clean = href;
                int hash = clean.indexOf('#');
                if (hash >= 0) {
                    clean = clean.substring(0, hash);
                }
                int query = clean.indexOf('?');
                if (query >= 0) {
                    clean = clean.substring(0, query);
                }
                if (clean.isEmpty()) {
                    return null;
                }
                String decoded = PathUtil.decodePercent(clean);
                Path candidate = baseDir.resolve(decoded.replace('\\', '/')).normalize();
                if (!candidate.startsWith(baseDir) || !Files.isRegularFile(candidate)) {
                    return null;
                }
                long size = Files.size(candidate);
                if (size > 20L * 1024L * 1024L) {
                    return null;
                }
                return Files.readAllBytes(candidate);
            }
        };

        Book book = new Book();
        book.setTitle(titleHint);
        book.setFormat(BookFormat.HTML);
        List<HtmlExtractor.TopChunk> chunks = HtmlExtractor.extractTopChunks(body, loader, book.getResources());
        List<Block> blocks = new ArrayList<Block>();
        for (HtmlExtractor.TopChunk chunk : chunks) {
            blocks.addAll(chunk.blocks);
        }
        if (blocks.isEmpty()) {
            String text = ParserSupport.stripSpace(body.text());
            if (!text.isEmpty()) {
                List<Inline> runs = new ArrayList<Inline>();
                runs.add(new Inline(text, false, false, false));
                blocks.add(Block.text(BlockType.PARAGRAPH, 0, runs));
            }
        }
        if (blocks.isEmpty()) {
            throw new IOException("HTML 文件没有可阅读内容");
        }
        String title = titleHint;
        String heading = ParserSupport.firstHeadingTitle(blocks);
        if (heading != null && titleHint == null && doc.title() != null) {
            title = doc.title();
        }
        ParserSupport.removeDuplicateHeading(blocks, title);
        book.getChapters().add(new Chapter(title, blocks));
        book.assignOffsets();
        return book;
    }

    @SuppressWarnings("unused")
    private static String extension(File file) {
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }
}
