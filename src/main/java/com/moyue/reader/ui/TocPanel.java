package com.moyue.reader.ui;

import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.Chapter;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.InputMethodEvent;
import java.awt.event.InputMethodListener;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * In-reader table of contents panel. Backed directly by the already-loaded {@link Book} so it
 * opens instantaneously without re-parsing, highlights the chapter currently being read, supports
 * IME-safe live search, and jumps directly to any chapter without triggering a reflow.
 */
final class TocPanel extends JPanel {
    interface Listener {
        void onChapterChosen(int chapterIndex);

        void onCloseRequested();
    }

    private static final class Entry {
        final int index;
        final String title;
        final String lowerTitle;
        final String numberText;
        final int charCount;

        Entry(int index, Chapter chapter) {
            this.index = index;
            String raw = chapter == null || chapter.getTitle() == null ? "" : chapter.getTitle().trim();
            this.title = raw.isEmpty() ? "正文" : raw;
            this.lowerTitle = this.title.toLowerCase(Locale.ROOT);
            this.numberText = String.valueOf(index + 1);
            this.charCount = chapter == null ? 0 : Math.max(0, chapter.getEndOffset() - chapter.getTitleOffset());
        }
    }

    private final List<Entry> allEntries;
    private final Listener listener;
    private final DefaultListModel<Entry> model = new DefaultListModel<Entry>();
    private final JList<Entry> list;
    private final JTextField searchField;
    private final JLabel countLabel;
    private final JLabel emptyHint;
    private final JScrollPane scrollPane;
    private final Timer filterTimer;

    private int currentChapterIndex = -1;
    private int hoveredRow = -1;
    private boolean composing;

    TocPanel(BookRecord record, Book book, Listener listener) {
        this.listener = listener;
        List<Chapter> chapters = book == null ? new ArrayList<Chapter>() : book.getChapters();
        this.allEntries = new ArrayList<Entry>(chapters.size());
        for (int i = 0; i < chapters.size(); i++) {
            allEntries.add(new Entry(i, chapters.get(i)));
        }

        setLayout(new BorderLayout());
        setOpaque(true);
        setBackground(Ui.BG);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);

        // Header
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(Ui.s(16), Ui.s(18), Ui.s(10), Ui.s(12)));

        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));

        JPanel titleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, Ui.s(8), 0));
        titleRow.setOpaque(false);
        JLabel title = new JLabel("章节目录");
        title.setFont(Ui.serif(19f, Font.BOLD));
        title.setForeground(Ui.INK);
        titleRow.add(title);

        countLabel = new JLabel("共 " + allEntries.size() + " 章");
        countLabel.setFont(Ui.font(11f, Font.BOLD));
        countLabel.setForeground(Ui.ACCENT);
        countLabel.setOpaque(true);
        countLabel.setBackground(Ui.ACCENT_SOFT);
        countLabel.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(7), Ui.s(2), Ui.s(7)));
        titleRow.add(countLabel);
        titleRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        String subTitle = record == null ? "" : record.getTitle();
        String author = book == null ? "" : book.getAuthor();
        if (author != null && !author.trim().isEmpty()) {
            subTitle = subTitle + "  ·  " + author.trim();
        }
        JLabel sub = new JLabel(subTitle);
        sub.setFont(Ui.font(11.5f, Font.PLAIN));
        sub.setForeground(Ui.MUTED);
        sub.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(2), 0, 0));
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);

        texts.add(titleRow);
        texts.add(sub);
        header.add(texts, BorderLayout.CENTER);

        PillButton close = PillButton.ghost(null, "close").square(32).iconSize(16);
        close.setToolTipText("收起目录 (Esc)");
        close.getAccessibleContext().setAccessibleName("收起目录");
        close.addActionListener(e -> {
            if (listener != null) {
                listener.onCloseRequested();
            }
        });
        JPanel closeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        closeWrap.setOpaque(false);
        closeWrap.add(close);
        header.add(closeWrap, BorderLayout.EAST);
        top.add(header, BorderLayout.NORTH);

        // Search row
        JPanel searchRow = new JPanel(new BorderLayout());
        searchRow.setOpaque(false);
        searchRow.setBorder(BorderFactory.createEmptyBorder(0, Ui.s(16), Ui.s(10), Ui.s(16)));

        searchField = new JTextField();
        searchField.setFont(Ui.font(12.5f, Font.PLAIN));
        searchField.setForeground(Ui.INK);
        searchField.setBackground(Ui.SURFACE);
        searchField.setCaretColor(Ui.ACCENT);
        searchField.setPreferredSize(new Dimension(Ui.s(180), Ui.s(34)));
        searchField.putClientProperty("JTextField.placeholderText", "搜索章节标题或序号");
        searchField.putClientProperty("JTextField.leadingIcon", Icons.of("search", Ui.s(14), Ui.MUTED));
        searchField.putClientProperty("JTextField.showClearButton", true);
        searchField.putClientProperty("JComponent.roundRect", true);

        filterTimer = new Timer(120, e -> applyFilter(false));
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
        searchField.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_DOWN) {
                    moveSelection(1);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_UP) {
                    moveSelection(-1);
                    e.consume();
                } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    activateSelected();
                    e.consume();
                }
            }
        });
        searchRow.add(searchField, BorderLayout.CENTER);
        top.add(searchRow, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        // Chapter list
        list = new JList<Entry>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new RowRenderer());
        list.setFixedCellHeight(Ui.s(44));
        list.setOpaque(false);
        list.setBackground(Ui.BG);
        list.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        list.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), Ui.s(12), Ui.s(12), Ui.s(10)));
        list.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int idx = rowAtPoint(e.getPoint());
                if (idx != hoveredRow) {
                    hoveredRow = idx;
                    list.repaint();
                }
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent e) {
                if (hoveredRow != -1) {
                    hoveredRow = -1;
                    list.repaint();
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) {
                    return;
                }
                int idx = rowAtPoint(e.getPoint());
                if (idx >= 0 && idx < model.size()) {
                    choose(model.get(idx).index);
                }
            }
        });
        list.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    activateSelected();
                    e.consume();
                }
            }
        });

        scrollPane = new JScrollPane(list);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.getVerticalScrollBar().setUnitIncrement(Ui.s(42));

        emptyHint = new JLabel("没有匹配的章节", JLabel.CENTER);
        emptyHint.setFont(Ui.font(12.5f, Font.PLAIN));
        emptyHint.setForeground(Ui.MUTED);
        emptyHint.setVisible(false);

        JPanel center = new JPanel(new BorderLayout());
        center.setOpaque(false);
        center.add(scrollPane, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        // Footer tip
        JLabel footerTip = new JLabel("点击章节立即跳转  ·  按 T 或 Esc 收起");
        footerTip.setFont(Ui.font(11f, Font.PLAIN));
        footerTip.setForeground(Ui.FAINT);
        footerTip.setBorder(BorderFactory.createEmptyBorder(Ui.s(8), Ui.s(18), Ui.s(12), Ui.s(16)));
        add(footerTip, BorderLayout.SOUTH);

        applyFilter(false);
    }

    /** Updates the active chapter highlight and scrolls it into view when opening the drawer. */
    void syncCurrentChapter(int chapterIndex) {
        this.currentChapterIndex = chapterIndex;
        if (searchField.getText() == null || searchField.getText().trim().isEmpty()) {
            selectAndScrollToChapter(chapterIndex);
        } else {
            list.repaint();
        }
    }

    void focusSearch() {
        searchField.requestFocusInWindow();
    }

    void dispose() {
        filterTimer.stop();
    }

    @Override
    public void removeNotify() {
        filterTimer.stop();
        super.removeNotify();
    }

    private void scheduleFilter() {
        if (composing) {
            return;
        }
        filterTimer.restart();
    }

    private void applyFilter(boolean scrollToCurrent) {
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String[] keywords = query.isEmpty() ? null : query.split("\\s+");

        model.clear();
        for (Entry entry : allEntries) {
            if (keywords == null || matches(entry, keywords)) {
                model.addElement(entry);
            }
        }
        hoveredRow = -1;
        if (keywords == null) {
            countLabel.setText("共 " + allEntries.size() + " 章");
        } else {
            countLabel.setText("找到 " + model.size() + " 章");
        }
        if (model.isEmpty()) {
            emptyHint.setText(allEntries.isEmpty() ? "这本书没有章节" : "没有匹配的章节");
            scrollPane.setViewportView(emptyHint);
            emptyHint.setVisible(true);
            return;
        }
        if (scrollPane.getViewport().getView() != list) {
            emptyHint.setVisible(false);
            scrollPane.setViewportView(list);
        }
        if (scrollToCurrent || keywords == null) {
            selectAndScrollToChapter(currentChapterIndex);
        } else {
            list.setSelectedIndex(0);
            list.ensureIndexIsVisible(0);
        }
    }

    private void selectAndScrollToChapter(int chapterIndex) {
        if (model.isEmpty()) {
            return;
        }
        int row = 0;
        if (chapterIndex >= 0) {
            for (int i = 0; i < model.size(); i++) {
                if (model.get(i).index == chapterIndex) {
                    row = i;
                    break;
                }
            }
        }
        list.setSelectedIndex(row);
        final int targetRow = row;
        SwingUtilities.invokeLater(new Runnable() {
            @Override
            public void run() {
                centerRowInView(targetRow);
            }
        });
    }

    private void centerRowInView(int row) {
        if (row < 0 || row >= model.size()) {
            return;
        }
        Rectangle cell = list.getCellBounds(row, row);
        if (cell == null) {
            return;
        }
        int viewH = scrollPane.getViewport().getHeight();
        if (viewH <= 0) {
            list.ensureIndexIsVisible(row);
            return;
        }
        int y = Math.max(0, cell.y - (viewH - cell.height) / 2);
        list.scrollRectToVisible(new Rectangle(0, y, Math.max(1, list.getWidth()), viewH));
    }

    private void moveSelection(int delta) {
        if (model.isEmpty()) {
            return;
        }
        int cur = list.getSelectedIndex();
        int next = cur < 0 ? 0 : Math.max(0, Math.min(model.size() - 1, cur + delta));
        list.setSelectedIndex(next);
        list.ensureIndexIsVisible(next);
    }

    private void activateSelected() {
        int idx = list.getSelectedIndex();
        if (idx < 0 && !model.isEmpty()) {
            idx = 0;
        }
        if (idx >= 0 && idx < model.size()) {
            choose(model.get(idx).index);
        }
    }

    private void choose(int chapterIndex) {
        if (listener != null) {
            listener.onChapterChosen(chapterIndex);
        }
    }

    private int rowAtPoint(java.awt.Point p) {
        int idx = list.locationToIndex(p);
        if (idx < 0) {
            return -1;
        }
        Rectangle bounds = list.getCellBounds(idx, idx);
        return bounds != null && bounds.contains(p) ? idx : -1;
    }

    private static boolean matches(Entry entry, String[] keywords) {
        for (String kw : keywords) {
            if (kw.isEmpty()) {
                continue;
            }
            if (!entry.lowerTitle.contains(kw) && !entry.numberText.equals(kw)) {
                return false;
            }
        }
        return true;
    }

    private final class RowRenderer extends JComponent implements ListCellRenderer<Entry> {
        private int chapterIndex;
        private String title = "";
        private int charCount;
        private boolean selected;
        private boolean current;
        private boolean hovered;

        RowRenderer() {
            setOpaque(false);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Entry> list, Entry value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            this.chapterIndex = value == null ? 0 : value.index;
            this.title = value == null ? "" : value.title;
            this.charCount = value == null ? 0 : value.charCount;
            this.selected = isSelected;
            this.current = value != null && value.index == currentChapterIndex;
            this.hovered = index == hoveredRow;
            return this;
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(Ui.s(180), Ui.s(44));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(9);
                if (current || selected) {
                    g.setColor(current ? Ui.ACCENT_SOFT : Ui.SURFACE);
                    g.fillRoundRect(0, Ui.s(2), w, h - Ui.s(4), arc, arc);
                    if (current) {
                        g.setColor(Ui.ACCENT);
                        g.fillRoundRect(Ui.s(2), Ui.s(11), Ui.s(3), h - Ui.s(22), Ui.s(3), Ui.s(3));
                    } else {
                        g.setColor(Ui.BORDER);
                        g.drawRoundRect(0, Ui.s(2), w - 1, h - Ui.s(4) - 1, arc, arc);
                    }
                } else if (hovered) {
                    g.setColor(Ui.alpha(Ui.SURFACE, 0.72));
                    g.fillRoundRect(0, Ui.s(2), w, h - Ui.s(4), arc, arc);
                }

                g.setFont(Ui.font(10.5f, Font.BOLD));
                g.setColor(current ? Ui.ACCENT : Ui.FAINT);
                String num = String.format("%02d", chapterIndex + 1);
                FontMetrics nfm = g.getFontMetrics();
                int numY = (h - nfm.getHeight()) / 2 + nfm.getAscent();
                g.drawString(num, Ui.s(12), numY);

                int textX = Ui.s(38);
                int rightUsed = Ui.s(10);
                if (current) {
                    String badge = "当前";
                    g.setFont(Ui.font(10f, Font.BOLD));
                    FontMetrics bfm = g.getFontMetrics();
                    int bw = bfm.stringWidth(badge) + Ui.s(10);
                    int bh = Ui.s(18);
                    int bx = w - bw - Ui.s(8);
                    int by = (h - bh) / 2;
                    g.setColor(Ui.ACCENT);
                    g.fillRoundRect(bx, by, bw, bh, bh, bh);
                    g.setColor(Ui.SURFACE);
                    g.drawString(badge, bx + Ui.s(5), by + (bh - bfm.getHeight()) / 2 + bfm.getAscent());
                    rightUsed = bw + Ui.s(14);
                } else if (charCount > 0 && w >= Ui.s(240)) {
                    String count = formatCount(charCount);
                    g.setFont(Ui.font(10.5f, Font.PLAIN));
                    FontMetrics cfm = g.getFontMetrics();
                    int cw = cfm.stringWidth(count);
                    g.setColor(Ui.FAINT);
                    g.drawString(count, w - cw - Ui.s(10), (h - cfm.getHeight()) / 2 + cfm.getAscent());
                    rightUsed = cw + Ui.s(16);
                }

                g.setFont(Ui.font(13f, current || selected ? Font.BOLD : Font.PLAIN));
                g.setColor(current ? Ui.ACCENT_DEEP : (selected ? Ui.INK : Ui.INK_SOFT));
                FontMetrics fm = g.getFontMetrics();
                int maxW = Math.max(Ui.s(24), w - textX - rightUsed);
                String draw = Ui.ellipsize(title, fm, maxW);
                g.drawString(draw, textX, (h - fm.getHeight()) / 2 + fm.getAscent());
            } finally {
                g.dispose();
            }
        }

        private String formatCount(int chars) {
            if (chars >= 10000) {
                return String.format(Locale.ROOT, "%.1f 万字", chars / 10000.0);
            }
            return chars + " 字";
        }
    }
}
