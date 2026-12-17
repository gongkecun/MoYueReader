package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.core.ThemeUtil;
import com.moyue.reader.model.BookRecord;

import javax.imageio.ImageIO;
import javax.swing.JComponent;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.ToolTipManager;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Responsive, fully custom-painted bookshelf. Covers are laid out flat on shelf planks; their size
 * and column count follow the viewport width. Hover lifts a book with a short eased animation.
 */
public final class BookshelfCanvas extends JComponent implements Scrollable {
    private static final double COVER_ASPECT = 0.68;

    private final BookshelfPanel owner;
    private final AppContext ctx;
    private List<BookRecord> books = new ArrayList<BookRecord>();
    private List<BookRecord> visible = new ArrayList<BookRecord>();
    private String filter = "";
    private final List<Rectangle> coverRects = new ArrayList<Rectangle>();
    private final List<Cell> cells = new ArrayList<Cell>();
    private final Map<String, CoverImage> coverCache = new HashMap<String, CoverImage>();
    private final Map<String, Integer> progressCache = new HashMap<String, Integer>();

    private float[] hoverAnim = new float[0];
    private Timer hoverTimer;
    private int hoverIndex = -1;
    private int pressedIndex = -1;
    private int pressX;
    private int pressY;
    private int layoutWidth;
    private boolean layoutDirty = true;
    private int columns = 1;
    private int contentX;
    private int contentW;
    private int coverW;
    private int coverH;
    private int gapX;
    private int firstRowTop;
    private int rowStride;
    private int contentHeight;

    public BookshelfCanvas(BookshelfPanel owner, AppContext ctx) {
        this.owner = owner;
        this.ctx = ctx;
        setOpaque(true);
        setBackground(Ui.BG);
        setFocusable(true);
        ToolTipManager.sharedInstance().registerComponent(this);
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(hitIndex(e.getX(), e.getY()));
            }

            @Override
            public void mouseExited(MouseEvent e) {
                updateHover(-1);
            }

            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                int idx = hitIndex(e.getX(), e.getY());
                if (e.isPopupTrigger()) {
                    pressedIndex = -1;
                    if (idx >= 0) {
                        showMenu(idx, e.getX(), e.getY());
                    }
                    return;
                }
                if (MouseEvent.BUTTON1 == e.getButton() && idx >= 0) {
                    pressedIndex = idx;
                    pressX = e.getX();
                    pressY = e.getY();
                } else {
                    pressedIndex = -1;
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    int idx = hitIndex(e.getX(), e.getY());
                    if (idx >= 0) {
                        showMenu(idx, e.getX(), e.getY());
                    }
                    pressedIndex = -1;
                    return;
                }
                if (MouseEvent.BUTTON1 == e.getButton() && pressedIndex >= 0) {
                    int idx = pressedIndex;
                    pressedIndex = -1;
                    if (idx == hitIndex(e.getX(), e.getY()) && Math.abs(e.getX() - pressX) <= Ui.s(8)
                            && Math.abs(e.getY() - pressY) <= Ui.s(8) && idx < visible.size()) {
                        owner.openBook(visible.get(idx));
                    }
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (Math.abs(e.getX() - pressX) > Ui.s(8) || Math.abs(e.getY() - pressY) > Ui.s(8)) {
                    pressedIndex = -1;
                }
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void setBooks(List<BookRecord> all, String query) {
        this.books = all == null ? new ArrayList<BookRecord>() : new ArrayList<BookRecord>(all);
        this.filter = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        this.coverCache.clear();
        this.progressCache.clear();
        applyFilter();
    }

    public void setFilter(String query) {
        this.filter = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFilter();
    }

    public int visibleCount() {
        return visible.size();
    }

    private void applyFilter() {
        visible = new ArrayList<BookRecord>();
        for (BookRecord b : books) {
            if (filter.isEmpty() || b.getTitle().toLowerCase(Locale.ROOT).contains(filter)) {
                visible.add(b);
            }
        }
        hoverAnim = new float[visible.size()];
        hoverIndex = -1;
        pressedIndex = -1;
        layoutDirty = true;
        if (layoutWidth > 0) {
            layout(layoutWidth);
        }
        repaint();
    }

    public void onViewportWidth(int width) {
        if (width <= 0) {
            return;
        }
        if (width != layoutWidth) {
            layoutWidth = width;
            layoutDirty = true;
        }
        layout(layoutWidth);
        setPreferredSize(new Dimension(layoutWidth, Math.max(contentHeight, 10)));
        revalidate();
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        int w = layoutWidth > 0 ? layoutWidth : (getParent() != null ? getParent().getWidth() : Ui.s(900));
        if (layoutDirty || w != layoutWidth) {
            layoutWidth = w;
            layout(w);
        }
        return new Dimension(w, Math.max(contentHeight, 10));
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return Ui.s(46);
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return Math.max(Ui.s(80), visibleRect.height - Ui.s(70));
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        if (getParent() instanceof javax.swing.JViewport) {
            return getParent().getHeight() > getPreferredSize().height;
        }
        return false;
    }

    private void layout(int width) {
        layoutDirty = false;
        coverRects.clear();
        cells.clear();
        if (width <= 0) {
            contentHeight = 0;
            return;
        }
        int padX = Math.max(Ui.s(30), Math.min(Ui.s(84), (int) Math.round(width * 0.052)));
        int available = Math.max(100, width - padX * 2);
        int target = Ui.s(176);
        int minGap = Ui.s(22);
        int maxGap = Ui.s(44);
        int maxCover = Ui.s(214);
        columns = Math.max(1, (int) Math.floor((available + minGap) / (double) (target + minGap)));
        gapX = Math.max(minGap, Math.min(maxGap, (int) Math.round(available * 0.03)));
        coverW = (int) Math.floor((available - gapX * (columns - 1)) / (double) columns);
        if (coverW > maxCover) {
            coverW = maxCover;
        }
        coverW = Math.max(Ui.s(112), coverW);
        coverH = (int) Math.round(coverW / COVER_ASPECT);
        contentW = columns * coverW + (columns - 1) * gapX;
        contentX = Math.max(Ui.s(12), (width - contentW) / 2);
        firstRowTop = Ui.s(20);
        int titleBlock = Ui.s(92);
        rowStride = coverH + titleBlock + Ui.s(18);
        int rows = Math.max(1, (int) Math.ceil(visible.size() / (double) columns));
        contentHeight = firstRowTop + rows * rowStride + Ui.s(16);

        for (int i = 0; i < visible.size(); i++) {
            int row = i / columns;
            int col = i % columns;
            int x = contentX + col * (coverW + gapX);
            int y = firstRowTop + row * rowStride;
            Rectangle rect = new Rectangle(x, y, coverW, coverH);
            coverRects.add(rect);
            cells.add(new Cell(i, row, col, x, y));
        }
    }

    private int hitIndex(int x, int y) {
        for (int i = cells.size() - 1; i >= 0; i--) {
            Cell c = cells.get(i);
            if (x >= c.x && x <= c.x + coverW && y >= c.y - Ui.s(8) && y <= c.y + coverH + Ui.s(6)) {
                return i;
            }
        }
        return -1;
    }

    private void updateHover(int idx) {
        if (idx == hoverIndex) {
            return;
        }
        hoverIndex = idx;
        setCursor(idx >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
        if (hoverTimer == null) {
            hoverTimer = new Timer(15, e -> animateHover());
        }
        if (!hoverTimer.isRunning()) {
            hoverTimer.start();
        }
    }

    private void animateHover() {
        boolean active = false;
        for (int i = 0; i < hoverAnim.length; i++) {
            float target = i == hoverIndex ? 1f : 0f;
            float delta = target - hoverAnim[i];
            if (Math.abs(delta) < 0.02f) {
                hoverAnim[i] = target;
            } else {
                hoverAnim[i] += delta * 0.22f;
                active = true;
            }
        }
        if (!active) {
            hoverTimer.stop();
        }
        repaint();
    }

    private void showMenu(int index, int x, int y) {
        if (index < 0 || index >= visible.size()) {
            return;
        }
        Rectangle r = coverRects.get(index);
        owner.showBookMenu(visible.get(index), x, y, r);
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        int idx = hitIndex(event.getX(), event.getY());
        if (idx < 0 || idx >= visible.size()) {
            return null;
        }
        BookRecord b = visible.get(idx);
        return "<html><b>《" + escape(b.getTitle()) + "》</b><br>单击开始阅读 · 右键查看更多操作</html>";
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            Ui.enableQuality(g);
            int w = getWidth();
            int h = getHeight();
            if (layoutDirty || w != layoutWidth) {
                layoutWidth = w;
                layout(w);
            }
            g.setPaint(new GradientPaint(0, 0, Ui.BG, 0, Math.max(h, 1), Ui.BG_DEEP));
            g.fillRect(0, 0, w, h);

            if (visible.isEmpty()) {
                drawNoResults(g, w, h);
                return;
            }
            Rectangle clip = g.getClipBounds();
            int clipTop = clip == null ? 0 : clip.y - Ui.s(24);
            int clipBottom = clip == null ? h : clip.y + clip.height + Ui.s(24);
            drawShelves(g, clipTop, clipBottom);
            int firstRow = Math.max(0, (clipTop - firstRowTop) / Math.max(1, rowStride));
            int lastRow = Math.max(firstRow, (clipBottom - firstRowTop) / Math.max(1, rowStride));
            int startIdx = Math.max(0, firstRow * columns);
            int endIdx = Math.min(visible.size(), (lastRow + 1) * columns);
            for (int i = startIdx; i < endIdx; i++) {
                if (i != hoverIndex) {
                    drawBook(g, i, hoverAnim[i]);
                }
            }
            if (hoverIndex >= startIdx && hoverIndex < endIdx && hoverIndex < visible.size()) {
                drawBook(g, hoverIndex, hoverAnim[hoverIndex]);
            }
        } finally {
            g.dispose();
        }
    }

    private void drawNoResults(Graphics2D g, int w, int h) {
        int cy = Math.max(Ui.s(150), Math.min(h / 2, Ui.s(280)));
        g.setColor(Ui.alpha(Ui.ACCENT, 0.08));
        g.fillOval(w / 2 - Ui.s(36), cy - Ui.s(36), Ui.s(72), Ui.s(72));
        Icons.paint(g, "search", w / 2.0 - Ui.s(15), cy - Ui.s(15), Ui.s(30), Ui.ACCENT, 1.8f);
        g.setFont(Ui.font(16f, Font.BOLD));
        g.setColor(Ui.INK_SOFT);
        drawCentered(g, "没有找到匹配的书籍", w / 2, cy + Ui.s(46));
        g.setFont(Ui.font(12.5f, Font.PLAIN));
        g.setColor(Ui.MUTED);
        drawCentered(g, "换一个关键词试试，或清空搜索框查看全部藏书", w / 2, cy + Ui.s(70));
    }

    private void drawShelves(Graphics2D g, int clipTop, int clipBottom) {
        int rows = (int) Math.ceil(visible.size() / (double) columns);
        int x1 = Math.max(Ui.s(14), contentX - Ui.s(16));
        int x2 = Math.min(getWidth() - Ui.s(14), contentX + contentW + Ui.s(16));
        for (int row = 0; row < rows; row++) {
            int cellTop = firstRowTop + row * rowStride;
            int plankY = cellTop + coverH + Ui.s(7);
            if (plankY + Ui.s(16) < clipTop) {
                continue;
            }
            if (plankY > clipBottom) {
                break;
            }
            // Soft shadow under the plank
            g.setColor(new Color(95, 78, 52, 18));
            g.fillRoundRect(x1 + Ui.s(3), plankY + Ui.s(4), x2 - x1 - Ui.s(6), Ui.s(7), Ui.s(8), Ui.s(8));
            // Warm wooden ledge
            g.setPaint(new GradientPaint(x1, plankY, Ui.alpha(Ui.WARM, 0.05), (x1 + x2) / 2f, plankY,
                    Ui.alpha(new Color(0xBC, 0x96, 0x68), 0.55), true));
            g.fillRoundRect(x1, plankY, x2 - x1, Ui.s(5), Ui.s(5), Ui.s(5));
            g.setPaint(new GradientPaint(x1, plankY + Ui.s(5), Ui.alpha(Ui.WARM, 0.05),
                    (x1 + x2) / 2f, plankY + Ui.s(5), Ui.alpha(new Color(0x9F, 0x7B, 0x50), 0.28), true));
            g.fillRoundRect(x1 + Ui.s(8), plankY + Ui.s(5), x2 - x1 - Ui.s(16), Ui.s(2), Ui.s(2), Ui.s(2));
        }
    }

    private void drawBook(Graphics2D g, int index, float anim) {
        if (index < 0 || index >= cells.size()) {
            return;
        }
        BookRecord book = visible.get(index);
        Cell cell = cells.get(index);
        double lift = anim * Ui.s(8);
        int x = cell.x;
        int y = (int) Math.round(cell.y - lift);
        int arc = Ui.s(9);

        // Shadow under the cover
        for (int k = 3; k >= 1; k--) {
            g.setColor(new Color(45, 36, 22, (int) (20 + 10 * anim) / k));
            g.fillRoundRect(x + Ui.s(k * 2), y + coverH + Ui.s(k * 2), coverW, Ui.s(8), arc, arc);
        }

        ShapeClip:
        {
            java.awt.Shape oldClip = g.getClip();
            g.clip(new RoundRectangle2D.Double(x, y, coverW, coverH, arc, arc));
            BufferedImage image = coverImage(book, coverW, coverH);
            if (image != null) {
                g.drawImage(image, x, y, null);
            } else {
                drawGeneratedCover(g, book, x, y, coverW, coverH);
            }
            // Spine crease / light
            g.setPaint(new GradientPaint(x, 0, new Color(0, 0, 0, 34), x + Math.max(6, coverW * 0.075f), 0,
                    new Color(0, 0, 0, 0)));
            g.fillRect(x, y, Math.max(6, (int) (coverW * 0.075f)), coverH);
            g.setPaint(new GradientPaint(x + 2, 0, new Color(255, 255, 255, 28), x + Math.max(7, coverW * 0.045f), 0,
                    new Color(255, 255, 255, 0)));
            g.fillRect(x, y, Math.max(7, (int) (coverW * 0.045f)), coverH);
            g.setPaint(new GradientPaint(0, y + coverH * 0.78f, new Color(0, 0, 0, 0), 0, y + coverH,
                    new Color(20, 15, 8, 28)));
            g.fillRect(x, y, coverW, coverH);
            g.setClip(oldClip);
            // Hairline border
            g.setColor(new Color(35, 28, 18, 32));
            g.draw(new RoundRectangle2D.Double(x + 0.5, y + 0.5, coverW - 1, coverH - 1, arc, arc));
            if (anim > 0.05f) {
                g.setColor(Ui.alpha(Color.WHITE, 0.28 * anim));
                g.draw(new RoundRectangle2D.Double(x + 1.5, y + 1.5, coverW - 3, coverH - 3, arc, arc));
            }
        }

        // Title and meta
        int titleTop = cell.y + coverH + Ui.s(28);
        Font titleFont = Ui.font(14.5f, Font.BOLD);
        g.setFont(titleFont);
        FontMetrics fm = g.getFontMetrics();
        List<String> lines = wrap(book.getTitle(), fm, coverW + Ui.s(4), 2);
        g.setColor(Ui.INK);
        int ty = titleTop + fm.getAscent();
        for (String line : lines) {
            drawCentered(g, line, cell.x + coverW / 2, ty);
            ty += fm.getHeight();
        }
        String meta = metaText(book);
        g.setFont(Ui.font(11.5f, Font.PLAIN));
        g.setColor(Ui.MUTED);
        drawCentered(g, meta, cell.x + coverW / 2, cell.y + coverH + Ui.s(74));
    }

    private String metaText(BookRecord book) {
        Integer percent = progressCache.get(book.getId());
        if (percent == null) {
            com.moyue.reader.model.ProgressEntry entry = ctx.getProgress(book.getId());
            percent = entry == null || entry.getOffset() <= 0 ? 0 : (int) Math.max(0, Math.min(100, Math.round(entry.getPercent() * 100)));
            if (entry != null && entry.getReadingSeconds() > 0 && percent == 0) {
                percent = 1;
            }
            progressCache.put(book.getId(), percent);
        }
        String fmt = book.getFormat() == null ? "BOOK" : book.getFormat().label();
        return percent > 0 ? fmt + "  ·  已读 " + percent + "%" : fmt + "  ·  未读";
    }

    private static BufferedImage scaleCoverImage(BufferedImage image, int w, int h) {
        double targetAspect = w / (double) h;
        double imageAspect = image.getWidth() / (double) image.getHeight();
        int sx = 0;
        int sy = 0;
        int sw = image.getWidth();
        int sh = image.getHeight();
        if (imageAspect > targetAspect) {
            sw = (int) Math.round(image.getHeight() * targetAspect);
            sx = (image.getWidth() - sw) / 2;
        } else {
            sh = (int) Math.round(image.getWidth() / targetAspect);
            sy = (image.getHeight() - sh) / 2;
        }
        BufferedImage scaled = new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = scaled.createGraphics();
        try {
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.drawImage(image, 0, 0, w, h, sx, sy, sx + sw, sy + sh, null);
        } finally {
            g2.dispose();
        }
        return scaled;
    }

    private void drawGeneratedCover(Graphics2D g, BookRecord book, int x, int y, int w, int h) {
        Color base = ThemeUtil.parse(book.getCoverColor(), new Color(0xCF, 0xE6, 0xF5));
        Color darker = Ui.mix(base, Color.BLACK, 0.10);
        Color ink = Ui.mix(base, new Color(0x25, 0x24, 0x1F), 0.74);
        g.setPaint(new GradientPaint(x, y, base, x + w, y + h, darker));
        g.fillRect(x, y, w, h);

        // Soft abstract shapes borrowed from modern book cover design.
        g.setColor(Ui.alpha(Color.WHITE, 0.34));
        g.fillOval(x + (int) (w * 0.56), y - (int) (h * 0.07), (int) (w * 0.72), (int) (w * 0.72));
        g.setColor(Ui.alpha(ink, 0.07));
        g.fillOval(x - (int) (w * 0.30), y + (int) (h * 0.72), (int) (w * 0.78), (int) (w * 0.78));
        g.setColor(Ui.alpha(Color.WHITE, 0.25));
        g.fillOval(x + (int) (w * 0.72), y + (int) (h * 0.20), (int) (w * 0.085), (int) (w * 0.085));

        g.setColor(Ui.alpha(ink, 0.28));
        int frameInset = Ui.s(11);
        g.setStroke(new java.awt.BasicStroke(Ui.sf(1f)));
        g.drawRoundRect(x + frameInset, y + frameInset, w - frameInset * 2, h - frameInset * 2, Ui.s(3), Ui.s(3));

        int pad = Ui.s(18);
        g.setColor(Ui.alpha(ink, 0.72));
        g.setFont(Ui.font(9.5f, Font.BOLD));
        String label = (book.getFormat() == null ? "BOOK" : book.getFormat().label()) + "  ·  墨阅";
        g.drawString(label, x + pad, y + Ui.s(32));

        // Title:
        float titleLogical = Math.max(15f, Math.min(24f, (float) (w / Ui.scale() * 0.118)));
        Font titleFont = Ui.serif(titleLogical, Font.BOLD);
        g.setFont(titleFont);
        FontMetrics fm = g.getFontMetrics();
        List<String> titleLines = wrap(book.getTitle(), fm, w - pad * 2, 4);
        int lineH = (int) (fm.getHeight() * 0.98);
        int blockH = titleLines.size() * lineH;
        int startY = y + (int) (h * 0.46) - blockH / 2 + fm.getAscent();
        g.setColor(ink);
        for (int i = 0; i < titleLines.size(); i++) {
            drawCentered(g, titleLines.get(i), x + w / 2, startY + i * lineH);
        }

        // Footer mark
        g.setColor(Ui.alpha(ink, 0.38));
        int lineW = Ui.s(24);
        g.fillRoundRect(x + w / 2 - lineW / 2, y + h - Ui.s(54), lineW, Ui.s(2), Ui.s(2), Ui.s(2));
        g.setFont(Ui.font(9f, Font.PLAIN));
        g.setColor(Ui.alpha(ink, 0.58));
        drawCentered(g, "M O Y U E   R E A D E R", x + w / 2, y + h - Ui.s(30));
    }

    private BufferedImage coverImage(BookRecord book, int w, int h) {
        if (book.getCoverImage() == null || book.getCoverImage().trim().isEmpty()) {
            return null;
        }
        String key = book.getId() + "|" + book.getCoverImage();
        CoverImage cached = coverCache.get(key);
        if (cached == null) {
            cached = new CoverImage();
            byte[] bytes = ctx.readCover(book);
            if (bytes != null) {
                try {
                    cached.image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                } catch (Exception ignored) {
                    cached.image = null;
                }
            }
            coverCache.put(key, cached);
        }
        if (cached.image == null || w <= 0 || h <= 0) {
            return null;
        }
        if (cached.scaled == null || cached.scaledW != w || cached.scaledH != h) {
            cached.scaled = scaleCoverImage(cached.image, w, h);
            cached.scaledW = w;
            cached.scaledH = h;
        }
        return cached.scaled;
    }

    private static void drawCentered(Graphics2D g, String text, int centerX, int baselineY) {
        int width = g.getFontMetrics().stringWidth(text);
        g.drawString(text, centerX - width / 2, baselineY);
    }

    /** Greedy character wrap with ellipsis; returns at least one line (possibly empty only for empty input). */
    static List<String> wrap(String text, FontMetrics fm, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<String>();
        if (text == null) {
            text = "";
        }
        String remaining = text.trim();
        if (remaining.isEmpty()) {
            lines.add("");
            return lines;
        }
        while (!remaining.isEmpty() && lines.size() < maxLines) {
            int fit = 0;
            int width = 0;
            while (fit < remaining.length()) {
                int cp = remaining.codePointAt(fit);
                int charCount = Character.charCount(cp);
                String piece = remaining.substring(fit, fit + charCount);
                int pieceW = fm.stringWidth(piece);
                if (width + pieceW > maxWidth && fit > 0) {
                    break;
                }
                width += pieceW;
                fit += charCount;
            }
            if (fit <= 0) {
                fit = Math.min(remaining.length(), 1);
            }
            if (lines.size() == maxLines - 1 && fit < remaining.length()) {
                String last = remaining.substring(0, fit);
                while (!last.isEmpty() && fm.stringWidth(last + "…") > maxWidth) {
                    last = last.substring(0, last.length() - 1);
                }
                lines.add(last + "…");
                remaining = "";
            } else {
                lines.add(remaining.substring(0, fit));
                remaining = remaining.substring(fit);
            }
        }
        return lines;
    }

    private static final class Cell {
        final int index;
        final int row;
        final int col;
        final int x;
        final int y;

        Cell(int index, int row, int col, int x, int y) {
            this.index = index;
            this.row = row;
            this.col = col;
            this.x = x;
            this.y = y;
        }
    }

    private static final class CoverImage {
        BufferedImage image;
        BufferedImage scaled;
        int scaledW;
        int scaledH;
    }
}
