package com.moyue.reader.parser;

import com.moyue.reader.core.TextDecoding;
import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.Chapter;
import com.moyue.reader.model.Inline;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Plain-text parser with UTF-8/UTF-16/GB18030 detection and conservative Chinese chapter detection. */
public final class TxtParser {
    private static final Pattern CHAPTER_PATTERN = Pattern.compile(
            "^\\s*(?:"
                    + "第[0-9０-９零〇一二两三四五六七八九十百千万]+[章节回卷部篇集幕](?:[\\s　:：·、.．—\\-].{0,40})?"
                    + "|卷[0-9０-９零〇一二三四五六七八九十百]+(?:[\\s　:：·、.．—\\-].{0,30})?"
                    + "|(?:序章|序言|前言|引子|楔子|尾声|后记|终章|完结感言|上架感言)(?:[\\s　:：·、.．—\\-].{0,30})?"
                    + "|番外(?:[\\s　:：·、.．—\\-].{0,30})?"
                    + "|(?:Chapter|CHAPTER)\\s+[0-9IVXLCDM]+(?:[\\s:：.\\-].{0,50})?"
                    + ")\\s*$");

    private TxtParser() {
    }

    public static Book parse(byte[] bytes, String titleHint) throws IOException {
        String raw = TextDecoding.normalizeText(TextDecoding.decode(bytes));
        if (raw.trim().isEmpty()) {
            throw new IOException("文本内容为空");
        }
        Book book = new Book();
        book.setTitle(titleHint);
        book.setFormat(BookFormat.TXT);

        String[] lines = raw.split("\n", -1);
        List<Integer> headingLines = new ArrayList<Integer>();
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (trimmed.length() > 0 && trimmed.length() <= 52 && CHAPTER_PATTERN.matcher(trimmed).matches()) {
                headingLines.add(i);
            }
        }

        if (headingLines.isEmpty()) {
            Chapter chapter = new Chapter(titleHint, paragraphsFromLines(lines, 0, lines.length));
            book.getChapters().add(chapter);
        } else {
            int firstHeading = headingLines.get(0);
            List<Block> preface = paragraphsFromLines(lines, 0, firstHeading);
            if (!preface.isEmpty()) {
                book.getChapters().add(new Chapter("前言", preface));
            }
            for (int h = 0; h < headingLines.size(); h++) {
                int lineIndex = headingLines.get(h);
                int next = h + 1 < headingLines.size() ? headingLines.get(h + 1) : lines.length;
                String chapterTitle = ParserSupport.stripSpace(lines[lineIndex]);
                List<Block> blocks = paragraphsFromLines(lines, lineIndex + 1, next);
                book.getChapters().add(new Chapter(chapterTitle, blocks));
            }
        }

        // A file consisting only of whitespace lines or chapter headings still needs readable content.
        if (book.getChapters().isEmpty()) {
            book.getChapters().add(new Chapter(titleHint, new ArrayList<Block>()));
        }
        book.assignOffsets();
        return book;
    }

    private static List<Block> paragraphsFromLines(String[] lines, int fromInclusive, int toExclusive) {
        List<Block> blocks = new ArrayList<Block>();
        for (int i = fromInclusive; i < toExclusive; i++) {
            String text = ParserSupport.stripSpace(lines[i]);
            if (!text.isEmpty()) {
                List<Inline> runs = new ArrayList<Inline>();
                runs.add(new Inline(text, false, false, false));
                blocks.add(Block.text(BlockType.PARAGRAPH, 0, runs));
            }
        }
        return blocks;
    }
}
