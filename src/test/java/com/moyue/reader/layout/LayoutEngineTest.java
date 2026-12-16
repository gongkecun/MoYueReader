package com.moyue.reader.layout;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.Chapter;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayoutEngineTest {
    private static final String LINE = "山色空蒙雨亦奇，水光潋滟晴方好。欲把西湖比西子，淡妆浓抹总相宜。";

    private static Book makeBook() {
        Book book = new Book();
        book.setTitle("排版测试");
        book.setFormat(BookFormat.TXT);
        List<Chapter> chapters = new ArrayList<Chapter>();
        for (int c = 0; c < 2; c++) {
            List<Block> blocks = new ArrayList<Block>();
            blocks.add(Block.heading(c == 0 ? "第一章 山雨" : "第二章 归舟", 1));
            for (int p = 0; p < 14; p++) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 5; i++) {
                    sb.append(LINE);
                }
                blocks.add(Block.paragraph(sb.toString()));
            }
            chapters.add(new Chapter(c == 0 ? "第一章 山雨" : "第二章 归舟", blocks));
        }
        book.getChapters().addAll(chapters);
        book.assignOffsets();
        return book;
    }

    private static LayoutStyle style(int fontSize) {
        return new LayoutStyle("SansSerif", "Serif", fontSize, 1.8);
    }

    @Test
    void buildsPagesAndContinuousFlow() {
        Book book = makeBook();
        LayoutSet layout = LayoutEngine.build(book, style(20), 560, 780, 0);
        assertNotNull(layout);
        assertTrue(layout.getAtoms().size() > 10);
        assertTrue(layout.getPaged().getPageCount() >= 3, "pages=" + layout.getPaged().getPageCount());
        assertTrue(layout.getContinuous().getTotalHeight() > 780);
        assertEquals(0, layout.getRequestedAnchor());
        assertEquals(0, layout.getPaged().firstOffset(0));
        assertEquals(0, layout.chapterStartOffset(0));
        int secondTitle = book.getChapters().get(1).getTitleOffset();
        assertEquals(1, layout.chapterIndexForOffset(secondTitle));
        assertEquals(secondTitle, layout.chapterStartOffset(1));
        assertEquals(0, layout.chapterIndexForOffset(0));
    }

    @Test
    void anchorStaysFirstCharacterWhenFontGrowsAndColumnNarrows() {
        Book book = makeBook();
        LayoutSet base = LayoutEngine.build(book, style(20), 560, 780, 0);
        // Pick the first character of a middle page as the reading anchor.
        int anchor = base.getPaged().firstOffset(base.getPaged().getPageCount() / 2);
        assertTrue(anchor > 0, "expected a non-trivial anchor");

        LayoutSet biggerFont = LayoutEngine.build(book, style(28), 560, 780, anchor);
        assertPageStartsWith(biggerFont, anchor);
        assertTrue(biggerFont.getPaged().getPageCount() > base.getPaged().getPageCount());
        assertTrue(biggerFont.getContinuous().getTotalHeight() > base.getContinuous().getTotalHeight());

        LayoutSet narrower = LayoutEngine.build(book, style(20), 420, 780, anchor);
        assertPageStartsWith(narrower, anchor);
        assertTrue(narrower.getPaged().getPageCount() > base.getPaged().getPageCount());

        // The forced anchor atom must exist so that the page really starts with that character.
        boolean atomFound = false;
        for (LayoutAtom atom : narrower.getAtoms()) {
            if (atom.offsetStart == anchor) {
                atomFound = true;
                break;
            }
        }
        assertTrue(atomFound, "anchor atom missing after reflow");
    }

    @Test
    void anchorSurvivesRepeatedReflowsWithoutDrift() {
        Book book = makeBook();
        int anchor = book.getChapters().get(0).getBlocks().get(5).getStartOffset() + 37;
        int widths[] = {620, 500, 380, 480, 700};
        int sizes[] = {20, 22, 25, 19, 23};
        for (int i = 0; i < widths.length; i++) {
            LayoutSet layout = LayoutEngine.build(book, style(sizes[i]), widths[i], 720, anchor);
            assertEquals(anchor, layout.getRequestedAnchor());
            int page = layout.getPaged().pageForAnchor(anchor);
            assertEquals(anchor, layout.getPaged().firstOffset(page),
                    "anchor drifted for width=" + widths[i] + " fontSize=" + sizes[i]);
            assertEquals(anchor, layout.getPaged().firstOffset(layout.getPaged().pageForAnchor(anchor)));
            // Simulate the reader closing the loop: next rebuild uses the current page's first char.
            LayoutSet next = LayoutEngine.build(book, style(sizes[(i + 1) % sizes.length]),
                    widths[(i + 1) % widths.length], 720, anchor);
            assertEquals(anchor, next.getPaged().firstOffset(next.getPaged().pageForAnchor(anchor)));
        }
    }

    @Test
    void pageCountReactsToViewportHeightAndWordCount() {
        Book shortBook = makeBook();
        List<Block> few = new ArrayList<Block>();
        few.add(Block.paragraph(LINE + LINE));
        Book tiny = new Book();
        tiny.getChapters().add(new Chapter("短篇", few));
        tiny.assignOffsets();

        LayoutSet small = LayoutEngine.build(tiny, style(20), 560, 780, 0);
        LayoutSet longBook = LayoutEngine.build(shortBook, style(20), 560, 780, 0);
        assertEquals(1, small.getPaged().getPageCount());
        assertTrue(longBook.getPaged().getPageCount() > 1);

        LayoutSet shortViewport = LayoutEngine.build(shortBook, style(20), 560, 520, 0);
        assertTrue(shortViewport.getPaged().getPageCount() > longBook.getPaged().getPageCount());
    }

    @Test
    void emptyBookStillLaysOutPlaceholder() {
        Book empty = new Book();
        empty.assignOffsets();
        LayoutSet layout = LayoutEngine.build(empty, style(20), 500, 700, 0);
        assertFalse(layout.getAtoms().isEmpty());
        assertEquals(1, layout.getPaged().getPageCount());
        assertTrue(layout.getContinuous().getTotalHeight() >= 700);
    }

    private static void assertPageStartsWith(LayoutSet layout, int anchor) {
        int page = layout.getPaged().pageForAnchor(anchor);
        assertTrue(layout.getPaged().pageStartsWith(page, anchor),
                "page " + page + " starts with " + layout.getPaged().firstOffset(page) + " instead of " + anchor);
    }
}
