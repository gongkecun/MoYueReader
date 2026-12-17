package com.moyue.reader.layout;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.Chapter;
import com.moyue.reader.model.Inline;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Lays out a whole book into flow atoms and two views over them: fixed pages and a continuous
 * flow. A forced line break at the anchor offset guarantees that, after a reflow, the anchor
 * character is the first visible character of the rebuilt page.
 */
public final class LayoutEngine {
    private static final double EPS = 0.25;

    private LayoutEngine() {
    }

    public static LayoutSet build(Book book, LayoutStyle style, double width, double height, int requestedAnchor) {
        return build(book, style, width, height, requestedAnchor, null);
    }

    /**
     * Builds a full-book layout, checking {@code cancelled} periodically so superseded background
     * reflows can abort quickly without wasting CPU or memory. Returns {@code null} if cancelled.
     */
    public static LayoutSet build(Book book, LayoutStyle style, double width, double height,
                                  int requestedAnchor, BooleanSupplier cancelled) {
        if (book == null) {
            throw new IllegalArgumentException("book == null");
        }
        return buildRange(book, style, width, height, requestedAnchor, 0, book.getChapters().size() - 1, true, cancelled);
    }

    /**
     * Lays out a single chapter only. The chapter browser uses it for hover previews so switching
     * chapters never pays for typesetting the whole book.
     */
    public static LayoutSet buildChapter(Book book, LayoutStyle style, double width, double height, int chapterIndex) {
        if (book == null) {
            throw new IllegalArgumentException("book == null");
        }
        if (book.getChapters().isEmpty()) {
            return buildRange(book, style, width, height, 0, 0, -1, true, null);
        }
        int idx = Math.max(0, Math.min(book.getChapters().size() - 1, chapterIndex));
        int anchor = book.getChapters().get(idx).getTitleOffset();
        return buildRange(book, style, width, height, anchor, idx, idx, false, null);
    }

    private static LayoutSet buildRange(Book book, LayoutStyle style, double width, double height,
                                        int requestedAnchor, int fromChapter, int toChapter, boolean includeEnd,
                                        BooleanSupplier cancelled) {
        double w = Math.max(96.0, width);
        double h = Math.max(96.0, height);
        int lastOffset = Math.max(0, book.getEndOffset() - 1);
        int anchor = Math.max(0, Math.min(lastOffset, requestedAnchor));

        FontRenderContext frc = new FontRenderContext(null, true, true);
        double s = style.getFontSize();
        double maxImageHeight = h * 0.72;
        FontPool fonts = new FontPool(style.getFontFamily(), style.bodyFont(), style.titleFont());

        int from = Math.max(0, fromChapter);
        int to = Math.min(book.getChapters().size() - 1, toChapter);
        int estimatedBlocks = 16;
        for (int ci = from; ci <= to; ci++) {
            estimatedBlocks += book.getChapters().get(ci).getBlocks().size() + 1;
        }
        List<LayoutAtom> atoms = new ArrayList<LayoutAtom>(Math.min(262144, estimatedBlocks * 2));

        if (book.getChapters().isEmpty()) {
            addEmptyBookMark(atoms, book, style, w, s, frc);
        }

        for (int ci = from; ci <= to; ci++) {
            if (isCancelled(cancelled)) {
                return null;
            }
            Chapter chapter = book.getChapters().get(ci);
            String title = chapter.getTitle() == null || chapter.getTitle().trim().isEmpty()
                    ? "正文" : chapter.getTitle().trim();

            Font titleFont = fonts.titleFont;
            AttributedString titleAttr = new AttributedString(title);
            titleAttr.addAttribute(TextAttribute.FONT, titleFont, 0, title.length());
            if (!wrapAndAddText(atoms, titleAttr, chapter.getTitleOffset(), w,
                    0.0, 0.0, s * 1.46, LayoutAtom.ROLE_TITLE, ci,
                    ci == from ? s * 0.35 : s * 2.15, s * 1.25, false, true, true, s * 0.20,
                    anchor, frc, cancelled)) {
                return null;
            }

            List<Block> blocks = chapter.getBlocks();
            for (int bi = 0; bi < blocks.size(); bi++) {
                if ((bi & 31) == 0 && isCancelled(cancelled)) {
                    return null;
                }
                Block block = blocks.get(bi);
                if (block == null || block.isBlankText()) {
                    continue;
                }
                switch (block.getType()) {
                    case HEADING: {
                        int level = Math.max(1, Math.min(6, block.getLevel()));
                        double factor = level == 1 ? 1.34 : level == 2 ? 1.20 : level == 3 ? 1.08 : 1.0;
                        List<Inline> runs = block.getInlines();
                        AttributedString attr = buildAttributed(runs, fonts, s * factor, true, false);
                        if (attr == null) {
                            break;
                        }
                        double top = (level == 1 ? 1.15 : level == 2 ? 1.0 : 0.85) * s;
                        if (!wrapAndAddText(atoms, attr, runs.get(0).getStartOffset(), w,
                                0.0, 0.0, s * 1.48, LayoutAtom.ROLE_HEADING, ci,
                                top, s * 0.55, false, false, true, 0.0, anchor, frc, cancelled)) {
                            return null;
                        }
                        break;
                    }
                    case QUOTE: {
                        List<Inline> runs = block.getInlines();
                        AttributedString attr = buildAttributed(runs, fonts, s * 0.96, false, false);
                        if (attr == null) {
                            break;
                        }
                        if (!wrapAndAddText(atoms, attr, runs.get(0).getStartOffset(), w,
                                1.25 * s, 0.0, s * 1.72, LayoutAtom.ROLE_QUOTE, ci,
                                0.0, s * 0.85, false, false, false, 0.0, anchor, frc, cancelled)) {
                            return null;
                        }
                        break;
                    }
                    case LIST_ITEM: {
                        List<Inline> runs = block.getInlines();
                        AttributedString attr = buildAttributed(runs, fonts, s, false, false);
                        if (attr == null) {
                            break;
                        }
                        if (!wrapAndAddText(atoms, attr, runs.get(0).getStartOffset(), w,
                                1.55 * s, 0.0, s * 1.72, LayoutAtom.ROLE_LIST, ci,
                                0.0, s * 0.38, true, false, false, 0.0, anchor, frc, cancelled)) {
                            return null;
                        }
                        break;
                    }
                    case IMAGE:
                        addImageAtom(atoms, book, block, ci, w, maxImageHeight, s);
                        break;
                    case RULE:
                        addRuleAtom(atoms, block, ci, w, s);
                        break;
                    case PARAGRAPH:
                    default: {
                        List<Inline> runs = block.getInlines();
                        AttributedString attr = buildAttributed(runs, fonts, s, false, false);
                        if (attr == null) {
                            break;
                        }
                        if (!wrapAndAddText(atoms, attr, runs.get(0).getStartOffset(), w,
                                0.0, 2.0 * s, s * style.getLineHeight(), LayoutAtom.ROLE_BODY, ci,
                                0.0, s * 0.62, false, false, false, 0.0, anchor, frc, cancelled)) {
                            return null;
                        }
                        break;
                    }
                }
            }
        }

        if (isCancelled(cancelled)) {
            return null;
        }
        if (includeEnd) {
            addEndAtom(atoms, book, fonts, w, s, frc);
        }
        PagedLayout paged = packPages(atoms, w, h, anchor);
        ContinuousLayout continuous = buildContinuous(atoms, w, h, s);
        return new LayoutSet(atoms, paged, continuous, w, h, anchor);
    }

    private static boolean isCancelled(BooleanSupplier cancelled) {
        return cancelled != null && cancelled.getAsBoolean();
    }

    private static AttributedString buildAttributed(List<Inline> runs, FontPool fonts, double size,
                                                    boolean forceBold, boolean forceItalic) {
        if (runs == null || runs.isEmpty()) {
            return null;
        }
        int roundedSize = Math.max(6, (int) Math.round(size));
        if (runs.size() == 1) {
            Inline inline = runs.get(0);
            String text = inline.getText();
            if (text == null || text.trim().isEmpty()) {
                return null;
            }
            int fontStyle = 0;
            if (forceBold || inline.isBold()) {
                fontStyle |= Font.BOLD;
            }
            if (forceItalic || inline.isItalic()) {
                fontStyle |= Font.ITALIC;
            }
            AttributedString attr = new AttributedString(text);
            attr.addAttribute(TextAttribute.FONT, fonts.get(fontStyle, roundedSize), 0, text.length());
            if (inline.isUnderline()) {
                attr.addAttribute(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON, 0, text.length());
            }
            return attr;
        }
        StringBuilder full = new StringBuilder();
        for (int i = 0; i < runs.size(); i++) {
            String t = runs.get(i).getText();
            if (t != null) {
                full.append(t);
            }
        }
        String joined = full.toString();
        if (joined.trim().isEmpty()) {
            return null;
        }
        AttributedString attr = new AttributedString(joined);
        int pos = 0;
        for (int i = 0; i < runs.size(); i++) {
            Inline inline = runs.get(i);
            String text = inline.getText();
            int len = text == null ? 0 : text.length();
            if (len > 0) {
                int fontStyle = 0;
                if (forceBold || inline.isBold()) {
                    fontStyle |= Font.BOLD;
                }
                if (forceItalic || inline.isItalic()) {
                    fontStyle |= Font.ITALIC;
                }
                attr.addAttribute(TextAttribute.FONT, fonts.get(fontStyle, roundedSize), pos, pos + len);
                if (inline.isUnderline()) {
                    attr.addAttribute(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON, pos, pos + len);
                }
                pos += len;
            }
        }
        return attr;
    }

    /**
     * Wraps a paragraph-like element with LineBreakMeasurer. If the forced anchor falls inside one of
     * the measured lines, that line is split at the anchor and the anchor starts a fresh line.
     * Returns {@code false} if aborted early via {@code cancelled}.
     */
    private static boolean wrapAndAddText(List<LayoutAtom> out, AttributedString attr,
                                          int globalStart, double width,
                                          double leftExtra, double firstIndent, double lineHeight,
                                          int role, int chapterIndex, double marginTop, double marginBottom,
                                          boolean bullet, boolean centered, boolean keepWithNext,
                                          double pageTopInset, int anchor, FontRenderContext frc,
                                          BooleanSupplier cancelled) {
        int len = attr.getIterator().getEndIndex();
        if (len == 0) {
            return true;
        }
        int localAnchor = -1;
        if (anchor > globalStart && anchor < globalStart + len) {
            localAnchor = anchor - globalStart;
        }
        LineBreakMeasurer measurer = new LineBreakMeasurer(attr.getIterator(), frc);
        int startIndex = out.size();
        int pos = 0;
        boolean first = true;
        int guard = 0;
        while (pos < len && guard++ < 500000) {
            if ((guard & 63) == 0 && isCancelled(cancelled)) {
                return false;
            }
            double indent = first ? firstIndent : 0.0;
            double available = centered ? width : width - leftExtra - indent;
            float maxAdvance = (float) Math.max(12.0, available);
            TextLayout natural = measurer.nextLayout(maxAdvance);
            int lineEnd = measurer.getPosition();
            if (natural == null || lineEnd <= pos) {
                int end = Math.min(len, pos + 1);
                TextLayout fallback = subLayout(attr, pos, end, frc);
                measurer.setPosition(end);
                out.add(makeTextAtom(fallback, globalStart + pos, globalStart + end, role, chapterIndex,
                        width, leftExtra, indent, lineHeight, first ? marginTop : 0.0,
                        first ? pageTopInset : 0.0, centered, keepWithNext, bullet && first));
                pos = end;
                first = false;
                continue;
            }
            if (localAnchor > pos && localAnchor < lineEnd) {
                TextLayout prefix = subLayout(attr, pos, localAnchor, frc);
                out.add(makeTextAtom(prefix, globalStart + pos, globalStart + localAnchor, role, chapterIndex,
                        width, leftExtra, indent, lineHeight, first ? marginTop : 0.0,
                        first ? pageTopInset : 0.0, centered, keepWithNext, bullet && first));
                measurer.setPosition(localAnchor);
                pos = localAnchor;
                first = false;
                continue;
            }
            out.add(makeTextAtom(natural, globalStart + pos, globalStart + lineEnd, role, chapterIndex,
                    width, leftExtra, indent, lineHeight, first ? marginTop : 0.0,
                    first ? pageTopInset : 0.0, centered, keepWithNext, bullet && first));
            pos = lineEnd;
            first = false;
        }
        if (out.size() > startIndex) {
            out.get(out.size() - 1).marginBottom = marginBottom;
        }
        return true;
    }

    private static TextLayout subLayout(AttributedString source, int start, int end, FontRenderContext frc) {
        AttributedString slice = new AttributedString(source.getIterator(), start, end);
        return new TextLayout(slice.getIterator(), frc);
    }

    private static LayoutAtom makeTextAtom(TextLayout layout, int offsetStart, int offsetEnd, int role,
                                           int chapterIndex, double width, double leftExtra, double firstIndent,
                                           double lineHeight, double marginTop, double pageTopInset,
                                           boolean centered, boolean keepNext, boolean bullet) {
        LayoutAtom atom = new LayoutAtom();
        atom.kind = LayoutAtom.Kind.TEXT;
        atom.role = role;
        atom.chapterIndex = chapterIndex;
        atom.offsetStart = offsetStart;
        atom.offsetEnd = Math.max(offsetStart + 1, offsetEnd);
        double ascent = layout.getAscent();
        double descent = layout.getDescent();
        double naturalHeight = ascent + descent;
        atom.height = Math.max(lineHeight, naturalHeight + 1.0);
        atom.baseline = (atom.height - naturalHeight) / 2.0 + ascent;
        atom.textLayout = layout;
        atom.textWidth = layout.getAdvance();
        if (centered) {
            atom.textX = Math.max(0.0, (width - atom.textWidth) / 2.0);
        } else if (bullet) {
            atom.textX = leftExtra;
        } else {
            atom.textX = leftExtra + firstIndent;
        }
        atom.marginTop = marginTop;
        atom.marginBottom = 0.0;
        atom.pageTopInset = pageTopInset;
        atom.keepWithNext = keepNext;
        atom.bullet = bullet;
        return atom;
    }

    private static void addImageAtom(List<LayoutAtom> out, Book book, Block block, int chapterIndex,
                                     double width, double maxImageHeight, double s) {
        BufferedImage image = book.loadImage(block.getImagePath());
        LayoutAtom atom = new LayoutAtom();
        atom.kind = LayoutAtom.Kind.IMAGE;
        atom.chapterIndex = chapterIndex;
        atom.offsetStart = block.getStartOffset();
        atom.offsetEnd = Math.max(block.getStartOffset() + 1, block.getEndOffset());
        atom.marginTop = 0.65 * s;
        atom.marginBottom = 1.25 * s;
        atom.pageTopInset = 0.0;
        atom.keepWithNext = false;
        if (image != null && image.getWidth() > 0 && image.getHeight() > 0) {
            double natW = image.getWidth();
            double natH = image.getHeight();
            double scale = Math.min(width / natW, maxImageHeight / natH);
            // Do not blow up small inline icons, but let moderately small covers fill the column.
            if (scale > 1.0 && natW < width * 0.45) {
                scale = Math.min(scale, 1.0);
            }
            scale = Math.max(0.01, scale);
            atom.image = image;
            atom.imageWidth = natW * scale;
            atom.imageHeight = natH * scale;
            atom.imageX = (width - atom.imageWidth) / 2.0;
            atom.height = atom.imageHeight;
        } else {
            double placeholderW = Math.min(width, Math.max(160.0, Math.min(360.0, width * 0.62)));
            double placeholderH = Math.min(Math.max(64.0, maxImageHeight * 0.5), 132.0);
            atom.image = null;
            atom.imageWidth = placeholderW;
            atom.imageHeight = placeholderH;
            atom.imageX = (width - placeholderW) / 2.0;
            atom.height = placeholderH;
            atom.placeholderText = block.getAlt() != null && !block.getAlt().trim().isEmpty()
                    ? "图片暂时无法显示 · " + block.getAlt().trim() : "图片暂时无法显示";
        }
        out.add(atom);
    }

    private static void addRuleAtom(List<LayoutAtom> out, Block block, int chapterIndex, double width, double s) {
        LayoutAtom atom = new LayoutAtom();
        atom.kind = LayoutAtom.Kind.RULE;
        atom.chapterIndex = chapterIndex;
        atom.offsetStart = block.getStartOffset();
        atom.offsetEnd = Math.max(block.getStartOffset() + 1, block.getEndOffset());
        atom.marginTop = 0.95 * s;
        atom.marginBottom = 1.05 * s;
        atom.pageTopInset = 0.0;
        atom.height = 1.5;
        atom.ruleWidth = Math.min(width * 0.22, 160.0);
        atom.imageX = (width - atom.ruleWidth) / 2.0;
        out.add(atom);
    }

    private static void addEndAtom(List<LayoutAtom> out, Book book, FontPool fonts, double width, double s,
                                   FontRenderContext frc) {
        String text = "·  全书完  ·";
        double size = Math.max(10.0, s * 0.82);
        Font font = fonts.get(Font.PLAIN, (int) Math.round(size));
        AttributedString attr = new AttributedString(text);
        attr.addAttribute(TextAttribute.FONT, font, 0, text.length());
        TextLayout layout = new TextLayout(attr.getIterator(), frc);
        LayoutAtom atom = new LayoutAtom();
        atom.kind = LayoutAtom.Kind.END;
        atom.role = LayoutAtom.ROLE_END;
        atom.chapterIndex = Math.max(0, book.getChapters().size() - 1);
        atom.offsetStart = book.getEndOffset();
        atom.offsetEnd = book.getEndOffset() + 1;
        atom.marginTop = s * 3.0;
        atom.marginBottom = s * 2.6;
        atom.pageTopInset = s * 1.6;
        double naturalHeight = layout.getAscent() + layout.getDescent();
        atom.height = Math.max(size * 1.5, naturalHeight + 1.0);
        atom.baseline = (atom.height - naturalHeight) / 2.0 + layout.getAscent();
        atom.textLayout = layout;
        atom.textWidth = layout.getAdvance();
        atom.textX = Math.max(0.0, (width - atom.textWidth) / 2.0);
        out.add(atom);
    }

    private static void addEmptyBookMark(List<LayoutAtom> out, Book book, LayoutStyle style, double width,
                                         double s, FontRenderContext frc) {
        String text = "这本书还没有内容";
        Font font = style.bodyFont();
        AttributedString attr = new AttributedString(text);
        attr.addAttribute(TextAttribute.FONT, font, 0, text.length());
        TextLayout layout = new TextLayout(attr.getIterator(), frc);
        LayoutAtom atom = new LayoutAtom();
        atom.kind = LayoutAtom.Kind.TEXT;
        atom.role = LayoutAtom.ROLE_END;
        atom.offsetStart = 0;
        atom.offsetEnd = 1;
        atom.height = s * 1.8;
        atom.baseline = (atom.height - (layout.getAscent() + layout.getDescent())) / 2.0 + layout.getAscent();
        atom.textLayout = layout;
        atom.textWidth = layout.getAdvance();
        atom.textX = Math.max(0.0, (width - atom.textWidth) / 2.0);
        atom.marginTop = s * 2.0;
        atom.marginBottom = s * 2.0;
        out.add(atom);
    }

    private static PagedLayout packPages(List<LayoutAtom> atoms, double pageWidth, double pageHeight, int anchor) {
        List<PagedLayout.Page> pages = new ArrayList<PagedLayout.Page>();
        PagedLayout.Page current = new PagedLayout.Page();
        pages.add(current);
        double y = 0.0;

        for (int i = 0; i < atoms.size(); i++) {
            LayoutAtom atom = atoms.get(i);
            boolean needBreak = false;
            if (!current.items.isEmpty()) {
                if (atom.role == LayoutAtom.ROLE_TITLE) {
                    needBreak = true;
                } else if (atom.offsetStart == anchor) {
                    needBreak = true;
                } else {
                    double gap = atom.marginTop;
                    if (y + gap + atom.height > pageHeight + EPS) {
                        needBreak = true;
                    } else if (atom.keepWithNext && i + 1 < atoms.size()) {
                        LayoutAtom next = atoms.get(i + 1);
                        if (next.chapterIndex == atom.chapterIndex && next.offsetStart != anchor
                                && y + gap + atom.height + atom.marginBottom + next.marginTop + next.height
                                > pageHeight + EPS) {
                            needBreak = true;
                        }
                    }
                }
            }
            if (needBreak) {
                current = new PagedLayout.Page();
                pages.add(current);
                y = 0.0;
            }
            double gap = current.items.isEmpty() ? atom.pageTopInset : atom.marginTop;
            double top = y + gap;
            current.items.add(new PagedLayout.Placed(atom, top));
            y = top + atom.height + atom.marginBottom;
        }
        return new PagedLayout(pages, pageWidth, pageHeight, anchor);
    }

    private static ContinuousLayout buildContinuous(List<LayoutAtom> atoms, double width, double height, double s) {
        double y = 0.0;
        for (LayoutAtom atom : atoms) {
            y += atom.marginTop;
            atom.flowY = y;
            y += atom.height + atom.marginBottom;
        }
        double total = Math.max(height, y + s * 1.2);
        return new ContinuousLayout(atoms, total, height);
    }

    /** Reuses Font instances across paragraphs within one layout pass to cut allocation churn. */
    private static final class FontPool {
        final String family;
        final Font titleFont;
        private final int baseSize;
        private final Font[] baseStyles = new Font[4];
        private Map<Integer, Font> extras;

        FontPool(String family, Font bodyPlain, Font titleFont) {
            this.family = family;
            this.titleFont = titleFont;
            this.baseSize = bodyPlain.getSize();
            this.baseStyles[0] = bodyPlain;
        }

        Font get(int styleBits, int size) {
            int style = styleBits & 3;
            if (size == baseSize) {
                Font f = baseStyles[style];
                if (f == null) {
                    f = baseStyles[0].deriveFont(style);
                    baseStyles[style] = f;
                }
                return f;
            }
            if (extras == null) {
                extras = new HashMap<Integer, Font>(8);
            }
            int key = (size << 2) | style;
            Font f = extras.get(key);
            if (f == null) {
                f = new Font(family, style, size);
                extras.put(key, f);
            }
            return f;
        }
    }
}
