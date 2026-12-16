package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.model.BookRecord;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GradientPaint;
import java.awt.GridBagLayout;
import java.awt.Rectangle;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.List;

/** Bookshelf page: header, search, responsive shelf and empty state. */
public final class BookshelfPanel extends JPanel {
    private final MainFrame frame;
    private final AppContext ctx;
    private final BookshelfCanvas canvas;
    private final JScrollPane shelfScroll;
    private final CardLayout bodyCards = new CardLayout();
    private final JPanel body;
    private JTextField searchField;
    private JLabel countLabel;
    private JLabel taglineLabel;
    private JPanel brandText;
    private JPanel headerPanel;
    private final EmptyShelfPanel emptyPanel;
    private PillButton importButton;
    private List<BookRecord> currentBooks;

    public BookshelfPanel(MainFrame frame, AppContext ctx) {
        this.frame = frame;
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(Ui.BG);
        setOpaque(true);

        add(buildHeader(), BorderLayout.NORTH);

        canvas = new BookshelfCanvas(this, ctx);
        shelfScroll = new JScrollPane(canvas);
        shelfScroll.setBorder(BorderFactory.createEmptyBorder());
        shelfScroll.setOpaque(false);
        shelfScroll.getViewport().setOpaque(false);
        shelfScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        shelfScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        shelfScroll.getVerticalScrollBar().setUnitIncrement(Ui.s(42));
        shelfScroll.getViewport().addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                canvas.onViewportWidth(shelfScroll.getViewport().getWidth());
            }
        });

        emptyPanel = new EmptyShelfPanel();
        JScrollPane emptyScroll = new JScrollPane(emptyPanel);
        emptyScroll.setBorder(BorderFactory.createEmptyBorder());
        emptyScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        emptyScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER);
        emptyScroll.getViewport().setBackground(Ui.BG);
        emptyScroll.getVerticalScrollBar().setUnitIncrement(Ui.s(40));

        body = new JPanel(bodyCards);
        body.setOpaque(false);
        body.add(shelfScroll, "shelf");
        body.add(emptyScroll, "empty");
        add(body, BorderLayout.CENTER);

        // Keep the initial body sized correctly once the panel gets its real width.
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                applyResponsive();
                if (currentBooks != null && !currentBooks.isEmpty()) {
                    canvas.onViewportWidth(shelfScroll.getViewport().getWidth());
                }
            }
        });
    }

    /** Hides secondary header parts when the window is too narrow to show them comfortably. */
    private void applyResponsive() {
        if (headerPanel == null) {
            return;
        }
        int logical = Math.round(getWidth() / (float) Math.max(0.5f, Ui.scale()));
        int side = logical < 520 ? 12 : logical < 760 ? 22 : 34;
        headerPanel.setBorder(BorderFactory.createEmptyBorder(logical < 520 ? Ui.s(12) : Ui.s(22),
                Ui.s(side), Ui.s(10), Ui.s(side)));
        if (countLabel != null) {
            countLabel.setVisible(logical >= 900);
        }
        if (searchField != null) {
            searchField.setVisible(logical >= 600);
            searchField.setPreferredSize(new Dimension(Ui.s(logical < 780 ? 132 : 196), Ui.s(38)));
        }
        if (taglineLabel != null) {
            taglineLabel.setVisible(logical >= 700);
        }
        if (brandText != null) {
            brandText.setVisible(logical >= 420);
        }
        headerPanel.revalidate();
    }

    /** The text field is read by the main frame after refresh so active search stays in sync. */
    public JTextField getSearchField() {
        return searchField;
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        headerPanel = header;
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(Ui.s(22), Ui.s(34), Ui.s(10), Ui.s(34)));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, Ui.s(12), 0));
        brand.setOpaque(false);
        brand.add(new BrandMark());
        brandText = new JPanel();
        brandText.setOpaque(false);
        brandText.setLayout(new BoxLayout(brandText, BoxLayout.Y_AXIS));
        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, Ui.s(8), 0));
        titleRow.setOpaque(false);
        JLabel name = new JLabel("墨阅");
        name.setFont(Ui.serif(26f, Font.BOLD));
        name.setForeground(Ui.INK);
        JLabel version = new JLabel("v" + com.moyue.reader.AppInfo.VERSION);
        version.setFont(Ui.font(10.5f, Font.BOLD));
        version.setForeground(Ui.ACCENT);
        version.setOpaque(true);
        version.setBackground(Ui.ACCENT_SOFT);
        version.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(7), Ui.s(2), Ui.s(7)));
        titleRow.add(name);
        titleRow.add(Box.createVerticalStrut(Ui.s(5)));
        titleRow.add(version);
        titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tagline = new JLabel("MOYUE READER  ·  安静地读一本书");
        taglineLabel = tagline;
        tagline.setFont(Ui.font(11.5f, Font.PLAIN));
        tagline.setForeground(Ui.MUTED);
        tagline.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(2), 0, 0));
        tagline.setAlignmentX(Component.LEFT_ALIGNMENT);
        brandText.add(titleRow);
        brandText.add(tagline);
        brand.add(brandText);
        header.add(brand, BorderLayout.WEST);

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, Ui.s(10), 0));
        tools.setOpaque(false);
        countLabel = new JLabel("共 0 本");
        countLabel.setFont(Ui.font(12.5f, Font.PLAIN));
        countLabel.setForeground(Ui.MUTED);
        countLabel.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, Ui.s(4)));

        searchField = new JTextField(12);
        searchField.setFont(Ui.font(13f, Font.PLAIN));
        searchField.setForeground(Ui.INK);
        searchField.setBackground(Ui.SURFACE);
        searchField.setCaretColor(Ui.ACCENT);
        searchField.setPreferredSize(new Dimension(Ui.s(196), Ui.s(38)));
        searchField.putClientProperty("JTextField.placeholderText", "搜索书架");
        searchField.putClientProperty("JTextField.leadingIcon", Icons.of("search", Ui.s(15), Ui.MUTED));
        searchField.putClientProperty("JTextField.showClearButton", true);
        searchField.putClientProperty("JComponent.roundRect", true);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filterChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filterChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filterChanged();
            }
        });

        importButton = PillButton.primary("导入书籍", "plus").padding(16, 9).font(13.5f, true);
        importButton.setPreferredSize(new Dimension(Ui.s(116), Ui.s(38)));
        importButton.addActionListener(e -> frame.chooseAndImport());
        importButton.setToolTipText("导入 EPUB、TXT 或 HTML 文件，也可以直接拖入窗口");

        PillButton settingsButton = PillButton.secondary(null, "settings").square(38).iconSize(18);
        settingsButton.getAccessibleContext().setAccessibleName("设置");
        settingsButton.setToolTipText("设置");
        settingsButton.addActionListener(e -> frame.showSettingsPage());

        tools.add(countLabel);
        tools.add(searchField);
        tools.add(importButton);
        tools.add(settingsButton);
        header.add(tools, BorderLayout.EAST);
        return header;
    }

    private void filterChanged() {
        if (currentBooks == null) {
            return;
        }
        String query = searchField.getText();
        canvas.setFilter(query);
        updateCount();
    }

    private void updateCount() {
        if (currentBooks == null) {
            return;
        }
        int total = currentBooks.size();
        if (total == 0) {
            countLabel.setText("共 0 本");
            return;
        }
        String query = searchField.getText() == null ? "" : searchField.getText().trim();
        if (query.isEmpty()) {
            countLabel.setText("共 " + total + " 本");
        } else {
            countLabel.setText("找到 " + canvas.visibleCount() + " 本");
        }
    }

    public void setImporting(boolean busy) {
        if (importButton != null) {
            importButton.setText(busy ? "正在导入…" : "导入书籍");
            importButton.setEnabled(!busy);
            importButton.revalidate();
            importButton.repaint();
        }
    }

    public void refresh() {
        currentBooks = ctx.books();
        boolean empty = currentBooks.isEmpty();
        searchField.setEnabled(!empty);
        if (empty) {
            searchField.setText("");
        }
        canvas.setBooks(currentBooks, searchField.getText());
        updateCount();
        bodyCards.show(body, empty ? "empty" : "shelf");
        if (!empty) {
            canvas.onViewportWidth(shelfScroll.getViewport().getWidth());
        }
        revalidate();
        repaint();
    }

    void openBook(BookRecord record) {
        frame.openBook(record, -1);
    }

    void showBookMenu(final BookRecord record, int x, int y, final Rectangle bookRect) {
        JPopupMenu menu = new JPopupMenu();
        menu.setBorder(BorderFactory.createEmptyBorder(Ui.s(6), Ui.s(6), Ui.s(6), Ui.s(6)));

        JMenuItem chapters = menuItem("查看所有章节", "list", false);
        chapters.addActionListener(e -> SwingUtilities.invokeLater(() -> showChapterPopup(record, bookRect)));
        JMenuItem rename = menuItem("重命名书籍", "edit", false);
        rename.addActionListener(e -> renameBook(record));
        JMenuItem delete = menuItem("删除书籍", "trash", true);
        delete.addActionListener(e -> deleteBook(record));

        menu.add(chapters);
        menu.add(rename);
        menu.add(delete);
        menu.show(canvas, x, y);
    }

    private JMenuItem menuItem(String text, String icon, boolean danger) {
        JMenuItem item = new JMenuItem(text, Icons.of(icon, Ui.s(16), danger ? Ui.DANGER : Ui.INK_SOFT));
        item.setFont(Ui.font(13.5f, Font.PLAIN));
        item.setForeground(danger ? Ui.DANGER : Ui.INK);
        item.setIconTextGap(Ui.s(10));
        item.setBorder(BorderFactory.createEmptyBorder(Ui.s(8), Ui.s(10), Ui.s(8), Ui.s(18)));
        return item;
    }

    private void showChapterPopup(BookRecord record, Rectangle bookRect) {
        if (!canvas.isShowing()) {
            return;
        }
        int popupW = Ui.s(640);
        int popupH = Ui.s(580);
        java.awt.Point loc = canvas.getLocationOnScreen();
        Rectangle screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int desiredScreenX = loc.x + bookRect.x + bookRect.width + Ui.s(14);
        if (desiredScreenX + popupW > screen.x + screen.width - Ui.s(8)) {
            desiredScreenX = loc.x + bookRect.x - popupW - Ui.s(14);
        }
        desiredScreenX = Math.max(screen.x + Ui.s(8), Math.min(screen.x + screen.width - popupW - Ui.s(8), desiredScreenX));
        int desiredScreenY = loc.y + bookRect.y - Ui.s(4);
        desiredScreenY = Math.max(screen.y + Ui.s(8), Math.min(screen.y + screen.height - popupH - Ui.s(8), desiredScreenY));
        ChapterPopup.showFor(canvas, ctx, record, desiredScreenX, desiredScreenY,
                new ChapterPopup.Callback() {
                    @Override
                    public void openChapter(BookRecord book, int chapterIndex) {
                        frame.openBook(book, chapterIndex);
                    }

                    @Override
                    public void notifyMessage(String message, boolean error) {
                        Toast.show(SwingUtilities.getWindowAncestor(BookshelfPanel.this), message, error);
                    }
                });
    }

    private void renameBook(final BookRecord record) {
        String value = AppDialogs.promptText(this, "重命名书籍", "输入新的书名，保存后会写入本地书库。",
                record.getTitle(), "保存");
        if (value == null || value.equals(record.getTitle())) {
            return;
        }
        try {
            ctx.renameBook(record.getId(), value);
            refresh();
            Toast.show(SwingUtilities.getWindowAncestor(this), "已重命名为《" + value + "》", false);
        } catch (Exception e) {
            AppDialogs.message(this, "重命名失败", e.getMessage());
        }
    }

    private void deleteBook(final BookRecord record) {
        boolean ok = AppDialogs.confirm(this, "删除书籍",
                "确定要删除《" + record.getTitle() + "》吗？<br><br>删除后，本地书籍文件、封面与阅读进度会一并移除，且无法恢复。",
                "删除", true);
        if (!ok) {
            return;
        }
        try {
            ctx.deleteBook(record);
            refresh();
            Toast.show(SwingUtilities.getWindowAncestor(this), "已删除《" + record.getTitle() + "》", false);
        } catch (Exception e) {
            AppDialogs.message(this, "删除失败", e.getMessage());
        }
    }

    /** A large friendly initial drop zone shown when the library has no books. */
    private final class EmptyShelfPanel extends JPanel implements Scrollable {
        EmptyShelfPanel() {
            super(new GridBagLayout());
            setOpaque(true);
            setBackground(Ui.BG);
            JPanel box = new JPanel();
            box.setOpaque(false);
            box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

            JPanel art = new JPanel() {
                @Override
                protected void paintComponent(Graphics g0) {
                    Graphics2D g = (Graphics2D) g0.create();
                    try {
                        Ui.enableQuality(g);
                        int w = getWidth();
                        int h = getHeight();
                        g.setColor(Ui.alpha(Ui.ACCENT, 0.08));
                        g.fillOval(0, 0, w, h);
                        g.setColor(Ui.alpha(Ui.WARM, 0.14));
                        g.fillOval(w - Ui.s(30), 0, Ui.s(30), Ui.s(30));
                        Icons.paint(g, "book", w / 2.0 - Ui.s(25), h / 2.0 - Ui.s(25), Ui.s(50), Ui.ACCENT, 1.55f);
                        Icons.paint(g, "spark", w - Ui.s(26), Ui.s(8), Ui.s(18), Ui.WARM, 1.6f);
                    } finally {
                        g.dispose();
                    }
                }
            };
            art.setOpaque(false);
            Dimension artSize = new Dimension(Ui.s(112), Ui.s(112));
            art.setPreferredSize(artSize);
            art.setMaximumSize(artSize);
            art.setAlignmentX(Component.CENTER_ALIGNMENT);

            JLabel title = new JLabel("书架还是空的");
            title.setFont(Ui.serif(25f, Font.BOLD));
            title.setForeground(Ui.INK);
            title.setAlignmentX(Component.CENTER_ALIGNMENT);
            title.setBorder(BorderFactory.createEmptyBorder(Ui.s(8), 0, Ui.s(10), 0));

            JLabel desc = new JLabel("<html><div style='text-align:center;line-height:1.65'>"
                    + "把 EPUB、TXT 或 HTML 文件拖到窗口中，或者点击下面的按钮，<br>把第一本书放上书架。</div></html>");
            desc.setFont(Ui.font(13.5f, Font.PLAIN));
            desc.setForeground(Ui.MUTED);
            desc.setHorizontalAlignment(SwingConstants.CENTER);
            desc.setAlignmentX(Component.CENTER_ALIGNMENT);

            PillButton importBtn = PillButton.primary("导入第一本书", "plus").padding(22, 11).font(14f, true);
            importBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
            importBtn.addActionListener(e -> frame.chooseAndImport());
            JPanel btnWrap = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
            btnWrap.setOpaque(false);
            btnWrap.setAlignmentX(Component.CENTER_ALIGNMENT);
            btnWrap.setBorder(BorderFactory.createEmptyBorder(Ui.s(24), 0, Ui.s(14), 0));
            btnWrap.add(importBtn);

            JLabel hint = new JLabel("支持 EPUB · TXT · HTML   书籍将复制到本地书库，原文件不受影响");
            hint.setFont(Ui.font(12f, Font.PLAIN));
            hint.setForeground(Ui.FAINT);
            hint.setAlignmentX(Component.CENTER_ALIGNMENT);

            box.add(art);
            box.add(title);
            box.add(desc);
            box.add(btnWrap);
            box.add(hint);
            add(box);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setPaint(new GradientPaint(0, 0, Ui.BG, 0, getHeight(), Ui.BG_DEEP));
                g2.fillRect(0, 0, getWidth(), getHeight());
            } finally {
                g2.dispose();
            }
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return new Dimension(Ui.s(900), Ui.s(560));
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Ui.s(36);
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return Ui.s(200);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return true;
        }
    }

    /** Rounded brand mark with the character "墨". */
    private static final class BrandMark extends JPanel {
        BrandMark() {
            setOpaque(false);
            Dimension d = new Dimension(Ui.s(44), Ui.s(44));
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int arc = Ui.s(13);
                g.setPaint(new GradientPaint(0, 0, Ui.ACCENT, w, getHeight(), Ui.ACCENT_DEEP));
                g.fillRoundRect(0, 0, w, w, arc, arc);
                g.setColor(Ui.alpha(Color.WHITE, 0.14));
                g.fillOval(w / 2, -w / 4, w, w);
                g.setColor(Color.WHITE);
                g.setFont(Ui.serif(23f, Font.BOLD));
                FontMetrics fm = g.getFontMetrics();
                String ch = "墨";
                int tx = (w - fm.stringWidth(ch)) / 2;
                int ty = (w - fm.getHeight()) / 2 + fm.getAscent();
                g.drawString(ch, tx, ty);
            } finally {
                g.dispose();
            }
        }
    }
}
