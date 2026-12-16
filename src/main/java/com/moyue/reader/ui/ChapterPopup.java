package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.core.AppLog;
import com.moyue.reader.core.ChapterIndexCache;
import com.moyue.reader.core.ThemeUtil;
import com.moyue.reader.layout.LayoutAtom;
import com.moyue.reader.layout.LayoutEngine;
import com.moyue.reader.layout.LayoutSet;
import com.moyue.reader.layout.LayoutStyle;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookRecord;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.AWTEvent;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.GraphicsDevice;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.InputMethodEvent;
import java.awt.event.InputMethodListener;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.RoundRectangle2D;
import java.text.AttributedCharacterIterator;
import java.util.List;
import java.util.Locale;

/**
 * Fixed-size floating chapter browser. The chapter list is served from the MD5-keyed chapter
 * index cache so it opens instantly; hovering a row typesets just that chapter for the preview
 * on the right, and a search field filters the list.
 */
public final class ChapterPopup {
    public interface Callback {
        void openChapter(BookRecord book, int chapterIndex);

        void notifyMessage(String message, boolean error);
    }

    /** One row of the chapter list, backed by the cached index. */
    private static final class Entry {
        final int index;
        final String title;
        final int charCount;

        Entry(ChapterIndexCache.Item item) {
            this.index = item.index;
            this.title = item.title == null || item.title.trim().isEmpty() ? "正文" : item.title.trim();
            this.charCount = item.charCount;
        }

        @Override
        public String toString() {
            return title;
        }
    }

    private final AppContext ctx;
    private final BookRecord record;
    private final Callback callback;
    private final JWindow window;
    private final RootPanel root;
    private final AWTEventListener outsideListener;

    /** Only one browser may be open at a time; opening another closes the previous one. */
    private static ChapterPopup active;

    private ChapterIndexCache.Index index;
    private Book book;
    private boolean bookLoading;
    private JList<Entry> list;
    private DefaultListModel<Entry> model;
    private PreviewPanel preview;
    private JTextField searchField;
    private JLabel countLabel;
    private JLabel statusLabel;
    private Timer selectionTimer;
    private Timer filterTimer;
    private boolean composing;
    private int pendingChapter = -1;
    private String statusText = "";

    private ChapterPopup(Component invoker, AppContext ctx, BookRecord record, Callback callback) {
        this.ctx = ctx;
        this.record = record;
        this.callback = callback;
        Window owner = SwingUtilities.getWindowAncestor(invoker);
        this.window = new JWindow(owner);
        window.setFocusableWindowState(true);
        window.setLayout(new BorderLayout());
        int w = Ui.s(644);
        int h = Ui.s(584);
        root = new RootPanel();
        root.setOpaque(false);
        root.setPreferredSize(new Dimension(w, h));
        window.add(root, BorderLayout.CENTER);
        window.setSize(w + Ui.s(4), h + Ui.s(4));
        // A fully opaque window repaints cleanly. Per-pixel translucency left ghost copies of the
        // window behind when the IME repainted the search field, so rounded corners come from a
        // window shape instead.
        window.setBackground(Ui.SURFACE);
        try {
            GraphicsDevice device = window.getGraphicsConfiguration().getDevice();
            if (device.isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSPARENT)) {
                int side = Ui.s(18);
                window.setShape(new RoundRectangle2D.Double(0, 0, w + Ui.s(4), h + Ui.s(4), side, side));
            }
        } catch (RuntimeException ignored) {
            // Square corners are acceptable; correctness of painting is not negotiable.
        }
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0), "moyue.closePopup");
        root.getActionMap().put("moyue.closePopup", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                close();
            }
        });
        // Clicking anywhere outside closes the browser, like a popup.
        outsideListener = new AWTEventListener() {
            @Override
            public void eventDispatched(AWTEvent event) {
                if (event.getID() != MouseEvent.MOUSE_PRESSED || !window.isVisible()) {
                    return;
                }
                Component source = ((MouseEvent) event).getComponent();
                // A null source means a native window (for example an IME candidate list) was
                // clicked; those clicks must never dismiss the browser.
                if (source != null && !SwingUtilities.isDescendingFrom(source, window)) {
                    close();
                }
            }
        };
        buildShell();
    }

    /** Shows the browser at the given screen position. */
    public static ChapterPopup showFor(Component invoker, AppContext ctx, BookRecord record, int screenX, int screenY,
                                       Callback callback) {
        if (active != null) {
            active.close();
        }
        ChapterPopup browser = new ChapterPopup(invoker, ctx, record, callback);
        active = browser;
        browser.window.setLocation(screenX, screenY);
        browser.window.setVisible(true);
        browser.window.toFront();
        browser.window.requestFocusInWindow();
        Toolkit.getDefaultToolkit().addAWTEventListener(browser.outsideListener, AWTEvent.MOUSE_EVENT_MASK);
        browser.startLoading();
        return browser;
    }

    public boolean isVisible() {
        return window.isVisible();
    }

    /** Hides and disposes the browser window. */
    public void close() {
        if (!window.isVisible() && !window.isDisplayable()) {
            return;
        }
        if (filterTimer != null) {
            filterTimer.stop();
        }
        if (selectionTimer != null) {
            selectionTimer.stop();
        }
        Toolkit.getDefaultToolkit().removeAWTEventListener(outsideListener);
        if (active == this) {
            active = null;
        }
        window.setVisible(false);
        window.dispose();
    }

    // ------------------------------------------------------------------
    // Loading
    // ------------------------------------------------------------------

    private void startLoading() {
        final long started = System.currentTimeMillis();
        new SwingWorker<ChapterIndexCache.Index, Void>() {
            @Override
            protected ChapterIndexCache.Index doInBackground() throws Exception {
                return ctx.chapterIndex(record);
            }

            @Override
            protected void done() {
                if (!window.isVisible()) {
                    return;
                }
                try {
                    index = get();
                    long elapsed = System.currentTimeMillis() - started;
                    statusText = index.fromCache
                            ? "章节索引已缓存  ·  打开耗时 " + elapsed + " ms"
                            : "已建立章节索引缓存  ·  打开耗时 " + elapsed + " ms";
                    buildLoaded();
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    AppLog.warn("Failed to load chapters for popup: " + cause.getMessage());
                    buildError(cause.getMessage() == null ? "无法读取章节" : cause.getMessage());
                }
            }
        }.execute();
        loadBookAsync();
    }

    private void loadBookAsync() {
        if (book != null || bookLoading) {
            return;
        }
        bookLoading = true;
        new SwingWorker<Book, Void>() {
            @Override
            protected Book doInBackground() throws Exception {
                return ctx.loadBook(record);
            }

            @Override
            protected void done() {
                bookLoading = false;
                if (!window.isVisible()) {
                    return;
                }
                try {
                    book = get();
                    updatePreview();
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    AppLog.warn("Failed to parse book for chapter preview: " + cause.getMessage());
                    if (preview != null) {
                        preview.setMessage("章节内容载入失败");
                    }
                }
            }
        }.execute();
    }

    // ------------------------------------------------------------------
    // UI construction
    // ------------------------------------------------------------------

    private void buildShell() {
        root.removeAll();
        root.setLayout(new BorderLayout());
        root.add(buildHeader("章节目录", record.getTitle()), BorderLayout.NORTH);
        preview = new PreviewPanel();
        preview.setMessage("正在整理章节…");
        root.add(preview, BorderLayout.CENTER);
        statusLabel = new JLabel("正在读取章节索引…");
        statusLabel.setFont(Ui.font(11.5f, Font.PLAIN));
        statusLabel.setForeground(Ui.FAINT);
        JPanel footerWrap = new JPanel(new BorderLayout());
        footerWrap.setOpaque(false);
        footerWrap.setBorder(BorderFactory.createEmptyBorder(Ui.s(10), Ui.s(20), Ui.s(14), Ui.s(20)));
        footerWrap.add(statusLabel, BorderLayout.WEST);
        root.add(footerWrap, BorderLayout.SOUTH);
        root.revalidate();
        root.repaint();
    }

    private JPanel buildHeader(String titleText, String subText) {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(Ui.s(18), Ui.s(20), Ui.s(10), Ui.s(12)));
        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, Ui.s(8), 0));
        titleRow.setOpaque(false);
        JLabel title = new JLabel(titleText);
        title.setFont(Ui.serif(19f, Font.BOLD));
        title.setForeground(Ui.INK);
        titleRow.add(title);
        countLabel = new JLabel("载入中");
        countLabel.setFont(Ui.font(11.5f, Font.BOLD));
        countLabel.setForeground(Ui.ACCENT);
        countLabel.setOpaque(true);
        countLabel.setBackground(Ui.ACCENT_SOFT);
        countLabel.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(8), Ui.s(2), Ui.s(8)));
        titleRow.add(countLabel);
        titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel sub = new JLabel(subText == null ? "" : subText);
        sub.setFont(Ui.font(12.5f, Font.PLAIN));
        sub.setForeground(Ui.MUTED);
        sub.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(2), 0, 0));
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        texts.add(titleRow);
        texts.add(sub);
        header.add(texts, BorderLayout.CENTER);

        PillButton close = PillButton.ghost(null, "close").square(32).iconSize(16);
        close.setToolTipText("关闭");
        close.addActionListener(e -> close());
        JPanel closeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        closeWrap.setOpaque(false);
        closeWrap.add(close);
        header.add(closeWrap, BorderLayout.EAST);
        return header;
    }

    private JPanel buildSearchRow() {
        JPanel row = new JPanel(new BorderLayout(Ui.s(10), 0));
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, Ui.s(20), Ui.s(12), Ui.s(20)));
        searchField = new JTextField();
        searchField.setFont(Ui.font(13f, Font.PLAIN));
        searchField.setForeground(Ui.INK);
        searchField.setBackground(Ui.SURFACE);
        searchField.setCaretColor(Ui.ACCENT);
        searchField.setPreferredSize(new Dimension(Ui.s(240), Ui.s(36)));
        searchField.putClientProperty("JTextField.placeholderText", "搜索章节标题");
        searchField.putClientProperty("JTextField.leadingIcon", Icons.of("search", Ui.s(15), Ui.MUTED));
        searchField.putClientProperty("JTextField.showClearButton", true);
        searchField.putClientProperty("JComponent.roundRect", true);
        filterTimer = new Timer(140, e -> applyFilter());
        filterTimer.setRepeats(false);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                scheduleFilter();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                scheduleFilter();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                scheduleFilter();
            }
        });
        // While the IME is composing, the field holds raw pinyin. Filtering on that text would
        // rebuild the list on every keystroke and fight the input method, so wait for the commit.
        searchField.addInputMethodListener(new InputMethodListener() {
            @Override
            public void inputMethodTextChanged(InputMethodEvent e) {
                AttributedCharacterIterator text = e.getText();
                int total = text == null ? 0 : text.getEndIndex() - text.getBeginIndex();
                composing = total > e.getCommittedCharacterCount();
                if (!composing) {
                    scheduleFilter();
                }
            }

            @Override
            public void caretPositionChanged(InputMethodEvent e) {
            }
        });
        row.add(searchField, BorderLayout.CENTER);
        return row;
    }

    private void buildError(String message) {
        root.removeAll();
        root.setLayout(new BorderLayout());
        root.add(buildHeader("无法打开章节", record.getTitle()), BorderLayout.NORTH);
        JLabel label = new JLabel("<html><div style='text-align:center'>" + escape(message) + "</div></html>",
                SwingUtilities.CENTER);
        label.setFont(Ui.font(13.5f, Font.PLAIN));
        label.setForeground(Ui.DANGER);
        root.add(label, BorderLayout.CENTER);
        root.revalidate();
    }

    private void buildLoaded() {
        root.removeAll();
        root.setLayout(new BorderLayout());
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(buildHeader("章节目录", subtitle()), BorderLayout.NORTH);
        top.add(buildSearchRow(), BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(0, Ui.s(18), 0, Ui.s(18)));

        model = new DefaultListModel<Entry>();
        list = new JList<Entry>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new ChapterRow());
        list.setFixedCellHeight(Ui.s(46));
        list.setOpaque(false);
        list.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), 0, Ui.s(2), Ui.s(6)));
        list.setFont(Ui.font(13f, Font.PLAIN));

        JScrollPane listScroll = new JScrollPane(list);
        listScroll.setBorder(BorderFactory.createEmptyBorder());
        listScroll.setOpaque(false);
        listScroll.getViewport().setOpaque(false);
        listScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        listScroll.getVerticalScrollBar().setUnitIncrement(Ui.s(40));
        JPanel listWrap = new JPanel(new BorderLayout());
        listWrap.setOpaque(false);
        listWrap.setPreferredSize(new Dimension(Ui.s(214), Ui.s(400)));
        listWrap.add(listScroll, BorderLayout.CENTER);
        listWrap.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, Ui.s(12)));

        JPanel separator = new JPanel();
        separator.setBackground(Ui.BORDER);
        separator.setPreferredSize(new Dimension(Ui.s(1), Ui.s(400)));
        JPanel west = new JPanel(new BorderLayout(Ui.s(12), 0));
        west.setOpaque(false);
        west.add(listWrap, BorderLayout.CENTER);
        west.add(separator, BorderLayout.EAST);
        body.add(west, BorderLayout.WEST);

        JPanel previewWrap = new JPanel(new BorderLayout());
        previewWrap.setOpaque(false);
        previewWrap.setBorder(BorderFactory.createEmptyBorder(0, Ui.s(14), 0, 0));
        JPanel previewHead = new JPanel(new FlowLayout(FlowLayout.LEFT, Ui.s(6), 0));
        previewHead.setOpaque(false);
        previewHead.setBorder(BorderFactory.createEmptyBorder(0, Ui.s(2), Ui.s(7), 0));
        JLabel dot = new JLabel("●");
        dot.setFont(Ui.font(8f, Font.PLAIN));
        dot.setForeground(Ui.ACCENT);
        JLabel previewLabel = new JLabel("章节预览");
        previewLabel.setFont(Ui.font(11.5f, Font.BOLD));
        previewLabel.setForeground(Ui.MUTED);
        previewHead.add(dot);
        previewHead.add(previewLabel);
        previewWrap.add(previewHead, BorderLayout.NORTH);
        preview = new PreviewPanel();
        previewWrap.add(preview, BorderLayout.CENTER);
        body.add(previewWrap, BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createEmptyBorder(Ui.s(10), Ui.s(20), Ui.s(14), Ui.s(20)));
        JLabel tip = new JLabel("悬停查看排版预览  ·  点击章节即可从该章开始阅读");
        tip.setFont(Ui.font(11.5f, Font.PLAIN));
        tip.setForeground(Ui.FAINT);
        footer.add(tip, BorderLayout.WEST);
        statusLabel = new JLabel(statusText);
        statusLabel.setFont(Ui.font(11.5f, Font.PLAIN));
        statusLabel.setForeground(Ui.FAINT);
        footer.add(statusLabel, BorderLayout.EAST);
        root.add(footer, BorderLayout.SOUTH);

        selectionTimer = new Timer(40, e -> updatePreview());
        selectionTimer.setRepeats(false);

        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                selectionTimer.restart();
            }
        });
        list.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                selectAt(e.getPoint());
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                int idx = list.locationToIndex(e.getPoint());
                Rectangle bounds = idx < 0 ? null : list.getCellBounds(idx, idx);
                if (bounds != null && bounds.contains(e.getPoint())) {
                    openChapter(model.get(idx).index);
                }
            }
        });

        applyFilter();
        root.revalidate();
        window.validate();
        root.repaint();
        if (searchField != null) {
            SwingUtilities.invokeLater(searchField::requestFocusInWindow);
        }
    }

    private String subtitle() {
        String author = index == null ? record.getAuthor() : index.author;
        return record.getTitle() + (author == null || author.isEmpty() ? "" : "  ·  " + author);
    }

    private void selectAt(java.awt.Point point) {
        int idx = list.locationToIndex(point);
        if (idx < 0) {
            return;
        }
        Rectangle bounds = list.getCellBounds(idx, idx);
        if (bounds != null && bounds.contains(point) && list.getSelectedIndex() != idx) {
            list.setSelectedIndex(idx);
        }
    }

    // ------------------------------------------------------------------
    // Filtering and preview
    // ------------------------------------------------------------------

    private void scheduleFilter() {
        if (composing || filterTimer == null) {
            return;
        }
        filterTimer.restart();
    }

    private void applyFilter() {
        if (index == null || model == null) {
            return;
        }
        String query = searchField == null || searchField.getText() == null ? "" : searchField.getText().trim();
        String normalized = query.toLowerCase(Locale.ROOT);
        int previous = list.getSelectedIndex() >= 0 && list.getSelectedIndex() < model.size()
                ? model.get(list.getSelectedIndex()).index : -1;
        model.clear();
        for (ChapterIndexCache.Item item : index.chapters) {
            if (normalized.isEmpty() || matches(item, normalized)) {
                model.addElement(new Entry(item));
            }
        }
        if (countLabel != null) {
            countLabel.setText(normalized.isEmpty()
                    ? "共 " + index.chapters.size() + " 章"
                    : "找到 " + model.size() + " 章");
        }
        if (model.isEmpty()) {
            pendingChapter = -1;
            if (preview != null) {
                preview.setMessage(query.isEmpty() ? "这本书没有章节" : "没有匹配的章节");
            }
            return;
        }
        int select = 0;
        if (previous >= 0) {
            for (int i = 0; i < model.size(); i++) {
                if (model.get(i).index == previous) {
                    select = i;
                    break;
                }
            }
        }
        list.setSelectedIndex(select);
        updatePreview();
    }

    private static boolean matches(ChapterIndexCache.Item item, String normalizedQuery) {
        String title = item.title == null ? "" : item.title.toLowerCase(Locale.ROOT);
        String number = String.valueOf(item.index + 1);
        for (String keyword : normalizedQuery.split("\\s+")) {
            if (keyword.isEmpty()) {
                continue;
            }
            if (!title.contains(keyword) && !number.equals(keyword)) {
                return false;
            }
        }
        return true;
    }

    private void updatePreview() {
        if (list == null || preview == null || model == null) {
            return;
        }
        int idx = list.getSelectedIndex();
        if (idx < 0 || idx >= model.size()) {
            return;
        }
        pendingChapter = model.get(idx).index;
        if (book == null) {
            preview.setMessage("正在载入章节内容…");
            loadBookAsync();
            return;
        }
        preview.setChapter(book, pendingChapter);
    }

    private void openChapter(int chapterIndex) {
        close();
        callback.openChapter(record, chapterIndex);
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static final class RootPanel extends JPanel {
        RootPanel() {
            setOpaque(true);
            setBackground(Ui.SURFACE);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(16);
                // Clear the whole area first so partial repaints never leave stale pixels behind.
                g.setColor(Ui.SURFACE);
                g.fillRect(0, 0, w, h);
                g.setColor(Ui.BORDER_STRONG);
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            } finally {
                g.dispose();
            }
        }
    }

    private static final class ChapterRow extends JComponent implements ListCellRenderer<Entry> {
        private int index;
        private String title = "";
        private int charCount;
        private boolean selected;

        ChapterRow() {
            setOpaque(false);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> list, Entry value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            this.index = value == null ? 0 : value.index;
            this.title = value == null ? "" : value.title;
            this.charCount = value == null ? 0 : value.charCount;
            this.selected = isSelected;
            return this;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(Ui.s(190), Ui.s(46));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(9);
                if (selected) {
                    g.setColor(Ui.ACCENT_SOFT);
                    g.fillRoundRect(0, Ui.s(2), w, h - Ui.s(4), arc, arc);
                    g.setColor(Ui.ACCENT);
                    g.fillRoundRect(Ui.s(1), Ui.s(11), Ui.s(3), h - Ui.s(22), Ui.s(3), Ui.s(3));
                }
                g.setFont(Ui.font(10.5f, Font.BOLD));
                g.setColor(selected ? Ui.ACCENT : Ui.FAINT);
                String num = String.format("%02d", index + 1);
                g.drawString(num, Ui.s(14), h / 2 + Ui.s(4));

                int textX = Ui.s(40);
                int countW = 0;
                if (charCount > 0 && w > Ui.s(240)) {
                    String count = formatCount(charCount);
                    g.setFont(Ui.font(10.5f, Font.PLAIN));
                    FontMetrics cfm = g.getFontMetrics();
                    countW = cfm.stringWidth(count) + Ui.s(8);
                    g.setColor(Ui.FAINT);
                    g.drawString(count, w - countW - Ui.s(6), h / 2 + Ui.s(4));
                }
                g.setFont(Ui.font(13f, selected ? Font.BOLD : Font.PLAIN));
                g.setColor(selected ? Ui.INK : Ui.INK_SOFT);
                FontMetrics fm = g.getFontMetrics();
                int maxW = w - textX - Ui.s(10) - countW;
                String draw = ellipsize(title, fm, maxW);
                g.drawString(draw, textX, (h - fm.getHeight()) / 2 + fm.getAscent());
            } finally {
                g.dispose();
            }
        }

        private static String formatCount(int chars) {
            if (chars >= 10000) {
                return String.format(Locale.ROOT, "%.1f 万字", chars / 10000.0);
            }
            return chars + " 字";
        }

        private static String ellipsize(String text, FontMetrics fm, int maxWidth) {
            if (fm.stringWidth(text) <= maxWidth) {
                return text;
            }
            String suffix = "…";
            int end = text.length();
            while (end > 0 && fm.stringWidth(text.substring(0, end) + suffix) > maxWidth) {
                end--;
            }
            return text.substring(0, Math.max(0, end)) + suffix;
        }
    }

    private final class PreviewPanel extends JComponent {
        private Book currentBook;
        private int chapterIndex = -1;
        private LayoutSet layout;
        private double layoutInnerW;
        private double layoutInnerH;
        private String message = "";

        void setChapter(Book book, int index) {
            this.currentBook = book;
            this.chapterIndex = index;
            this.message = "";
            this.layout = null;
            repaint();
        }

        void setMessage(String message) {
            this.message = message == null ? "" : message;
            this.layout = null;
            repaint();
        }

        private void rebuildIfNeeded() {
            if (currentBook == null || chapterIndex < 0 || chapterIndex >= currentBook.getChapters().size()) {
                return;
            }
            int pad = Ui.s(20);
            double innerW = getWidth() - pad * 2.0;
            double innerH = getHeight() - pad * 2.0;
            if (innerW < 60 || innerH < 60) {
                return;
            }
            if (layout != null && Math.abs(innerW - layoutInnerW) < 0.5 && Math.abs(innerH - layoutInnerH) < 0.5) {
                return;
            }
            String family = Ui.resolveReadingFamily(ctx.settings().getFontFamily());
            float size = Math.max(11f, 14.2f * Ui.scale());
            LayoutStyle style = new LayoutStyle(family, Ui.serifFamily(), Math.round(size), 1.82);
            layout = LayoutEngine.buildChapter(currentBook, style, innerW, innerH, chapterIndex);
            layoutInnerW = innerW;
            layoutInnerH = innerH;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                rebuildIfNeeded();
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(12);
                Color bg = ThemeUtil.parse(ctx.settings().getBackgroundColor(), Color.WHITE);
                Color ink = ThemeUtil.parse(ctx.settings().getTextColor(), Ui.INK);
                Color accent = ThemeUtil.luminance(bg) < 0.35 ? Ui.mix(ink, bg, 0.35) : Ui.ACCENT;
                g.setColor(bg);
                g.fillRoundRect(0, 0, w, h, arc, arc);
                g.setColor(Ui.alpha(ink, 0.12));
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                if (layout == null || currentBook == null) {
                    if (!message.isEmpty()) {
                        g.setFont(Ui.font(12.5f, Font.PLAIN));
                        g.setColor(Ui.alpha(ink, 0.55));
                        FontMetrics fm = g.getFontMetrics();
                        g.drawString(message, Math.max(Ui.s(12), (w - fm.stringWidth(message)) / 2), h / 2);
                    }
                    return;
                }
                int pad = Ui.s(20);
                Shape old = g.getClip();
                g.clip(new RoundRectangle2D.Double(1, 1, w - 2, h - 2, arc, arc));
                g.clip(new Rectangle(pad - Ui.s(4), pad - Ui.s(4), w - pad * 2 + Ui.s(8), h - pad * 2 + Ui.s(8)));
                List<LayoutAtom> atoms = layout.getAtoms();
                double maxY = layoutInnerH + 80;
                for (LayoutAtom atom : atoms) {
                    if (atom.flowY > maxY) {
                        break;
                    }
                    AtomPainter.paintAtom(g, atom, pad, pad + atom.flowY, ink, bg, accent, 1f);
                }
                // Soft fade at the bottom edge signals that more content follows.
                int fadeH = Ui.s(38);
                g.setPaint(new GradientPaint(0, h - fadeH, Ui.alpha(bg, 0.0), 0, h - 2, bg));
                g.fillRect(1, h - fadeH, w - 2, fadeH - 2);
                g.setClip(old);
            } finally {
                g.dispose();
            }
        }
    }
}
