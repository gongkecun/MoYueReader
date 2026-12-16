package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.core.AppLog;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.ProgressEntry;
import com.moyue.reader.model.SettingsTag;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.text.JTextComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.FontMetrics;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Set;

/**
 * Hosts one open book: async parsing, the reading canvas, the animated live-settings drawer and
 * keyboard shortcuts. A new instance is created for every book opened from the bookshelf.
 */
public final class ReaderPanel extends JPanel {
    private static final int DRAWER_WIDTH_LOGICAL = 398;

    private final MainFrame frame;
    private final AppContext ctx;
    private final BookRecord record;
    private final int initialChapter;

    private ReadingCanvas canvas;
    private DrawerPanel drawer;
    private SettingsPanel drawerSettings;
    private Timer drawerTimer;
    private int drawerCurrentWidth;
    private int drawerTargetWidth;
    private boolean drawerOpen;
    private boolean loaded;
    private boolean closed;
    private boolean listenerAdded;
    private boolean keyDispatcherAdded;

    private final AppContext.SettingsListener settingsListener = new AppContext.SettingsListener() {
        @Override
        public void onSettingsChanged(com.moyue.reader.model.AppSettings settings, Set<SettingsTag> tags, Object origin) {
            if (!closed && canvas != null) {
                canvas.onSettingsChanged(tags);
            }
        }
    };

    private final KeyEventDispatcher keyDispatcher = new KeyEventDispatcher() {
        @Override
        public boolean dispatchKeyEvent(KeyEvent e) {
            return handleKey(e);
        }
    };

    public ReaderPanel(MainFrame frame, AppContext ctx, BookRecord record, int chapterIndex) {
        this.frame = frame;
        this.ctx = ctx;
        this.record = record;
        this.initialChapter = chapterIndex;
        setLayout(new BorderLayout());
        setBackground(Ui.BG);
        setOpaque(true);
        add(new LoadingView(), BorderLayout.CENTER);
        loadBook(chapterIndex);
    }

    private void loadBook(final int chapterIndex) {
        AppLog.info("Opening book id=" + record.getId() + " title=" + record.getTitle() + " chapter=" + chapterIndex);
        new SwingWorker<Book, Void>() {
            @Override
            protected Book doInBackground() throws Exception {
                return ctx.loadBook(record);
            }

            @Override
            protected void done() {
                if (closed) {
                    return;
                }
                try {
                    Book book = get();
                    showBook(book, chapterIndex);
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    AppLog.error("Failed to open book " + record.getTitle(), cause);
                    showError(cause.getMessage() == null ? "无法读取书籍内容" : cause.getMessage());
                }
            }
        }.execute();
    }

    private void showBook(Book book, int chapterIndex) {
        ProgressEntry progress = ctx.getProgress(record.getId());
        int anchor = progress == null ? 0 : Math.max(0, progress.getOffset());
        long seconds = progress == null ? 0 : Math.max(0, progress.getReadingSeconds());
        if (chapterIndex >= 0 && chapterIndex < book.getChapters().size()) {
            anchor = book.getChapters().get(chapterIndex).getTitleOffset();
        }
        removeAll();
        setLayout(new BorderLayout());
        canvas = new ReadingCanvas(ctx, record, book, new ReadingCanvas.Host() {
            @Override
            public void goBackToShelf() {
                frame.showShelf();
            }

            @Override
            public void toggleSettingsDrawer() {
                toggleDrawer();
            }
        }, anchor, seconds);

        drawer = new DrawerPanel();
        drawer.setLayout(new BorderLayout());
        drawer.setBackground(Ui.BG);
        drawer.add(buildDrawerHeader(), BorderLayout.NORTH);
        drawerSettings = new SettingsPanel(ctx, this, true);
        drawer.add(drawerSettings, BorderLayout.CENTER);
        drawerCurrentWidth = 0;
        drawerTargetWidth = 0;
        drawerOpen = false;

        // The drawer is a child of the canvas and floats above it instead of squeezing it, so
        // opening the settings drawer never changes the reading surface size and therefore never
        // triggers a reflow. It has to be a child of the canvas rather than a sibling: the canvas
        // is opaque, which makes Swing treat it as a painting origin that repaints itself directly
        // and would paint straight over a sibling drawer.
        canvas.setLayout(null);
        canvas.add(drawer);
        canvas.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                layoutDrawer();
            }
        });
        add(canvas, BorderLayout.CENTER);
        loaded = true;
        installDrawerTimer();
        revalidate();
        repaint();
        AppLog.info("Opened book title=" + record.getTitle() + " chapters=" + book.getChapters().size()
                + " chars=" + book.getCharacterCount() + " resumeOffset=" + anchor);
    }

    private void showError(String message) {
        removeAll();
        setLayout(new BorderLayout());
        add(new ErrorView(message), BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private JPanel buildDrawerHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(Ui.s(16), Ui.s(18), Ui.s(10), Ui.s(12)));
        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new javax.swing.BoxLayout(texts, javax.swing.BoxLayout.Y_AXIS));
        javax.swing.JLabel title = new javax.swing.JLabel("阅读设置");
        title.setFont(Ui.serif(19f, Font.BOLD));
        title.setForeground(Ui.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        javax.swing.JLabel sub = new javax.swing.JLabel("即时生效  ·  当前页第一个字保持不动");
        sub.setFont(Ui.font(11.5f, Font.PLAIN));
        sub.setForeground(Ui.MUTED);
        sub.setBorder(BorderFactory.createEmptyBorder(Ui.s(2), 0, 0, 0));
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        texts.add(title);
        texts.add(sub);
        header.add(texts, BorderLayout.CENTER);

        PillButton close = PillButton.ghost(null, "close").square(32).iconSize(16);
        close.setToolTipText("收起设置 (Esc)");
        close.getAccessibleContext().setAccessibleName("收起设置");
        close.addActionListener(e -> closeDrawer());
        JPanel wrap = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 0, 0));
        wrap.setOpaque(false);
        wrap.add(close);
        header.add(wrap, BorderLayout.EAST);
        return header;
    }

    // ------------------------------------------------------------------
    // Drawer animation
    // ------------------------------------------------------------------

    private void installDrawerTimer() {
        drawerTimer = new Timer(15, e -> tickDrawer());
        drawerTimer.setRepeats(true);
    }

    public void toggleDrawer() {
        if (!loaded || canvas == null) {
            return;
        }
        if (drawerOpen) {
            closeDrawer();
        } else {
            openDrawer();
        }
    }

    public void openDrawer() {
        if (!loaded || canvas == null || drawerOpen) {
            return;
        }
        drawerOpen = true;
        canvas.setControlsLocked(true);
        drawerTargetWidth = drawerWidth();
        drawerTimer.start();
    }

    public void closeDrawer() {
        if (!loaded || canvas == null || !drawerOpen) {
            return;
        }
        drawerOpen = false;
        drawerTargetWidth = 0;
        drawerTimer.start();
    }

    /** The drawer never takes more than the window can spare, so tiny windows stay usable. */
    private int drawerWidth() {
        int full = Ui.s(DRAWER_WIDTH_LOGICAL);
        int available = canvas == null ? getWidth() : canvas.getWidth();
        if (available <= 0) {
            return full;
        }
        return Math.min(full, Math.max(available - Ui.s(120), Math.min(available, Ui.s(240))));
    }

    private void tickDrawer() {
        double diff = drawerTargetWidth - drawerCurrentWidth;
        if (Math.abs(diff) < 1.0) {
            drawerCurrentWidth = drawerTargetWidth;
            drawerTimer.stop();
            layoutDrawer();
            if (canvas != null) {
                if (drawerOpen) {
                    canvas.setControlsLocked(true);
                } else {
                    canvas.setControlsLocked(false);
                    canvas.requestCanvasFocus();
                }
            }
            return;
        }
        int step = (int) Math.round(diff * 0.24);
        if (step == 0) {
            // Rounding alone can stall two pixels away from the target; always make progress.
            step = diff > 0 ? 1 : -1;
        }
        drawerCurrentWidth += step;
        layoutDrawer();
    }

    /** Positions the drawer over the right edge of the canvas. */
    private void layoutDrawer() {
        if (canvas == null || drawer == null) {
            return;
        }
        int w = canvas.getWidth();
        int h = canvas.getHeight();
        int dw = Math.max(0, Math.min(drawerCurrentWidth, w));
        drawer.setBounds(w - dw, 0, dw, h);
        drawer.setVisible(dw > 0);
        drawer.revalidate();
        canvas.repaint();
    }

    // ------------------------------------------------------------------
    // Lifecycle, keys and focus
    // ------------------------------------------------------------------

    @Override
    public void addNotify() {
        super.addNotify();
        if (!listenerAdded) {
            ctx.addSettingsListener(settingsListener);
            listenerAdded = true;
        }
        if (!keyDispatcherAdded) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keyDispatcher);
            keyDispatcherAdded = true;
        }
    }

    @Override
    public void removeNotify() {
        if (listenerAdded) {
            ctx.removeSettingsListener(settingsListener);
            listenerAdded = false;
        }
        if (keyDispatcherAdded) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keyDispatcher);
            keyDispatcherAdded = false;
        }
        super.removeNotify();
    }

    private boolean handleKey(KeyEvent e) {
        if (closed || !isShowing() || canvas == null || e.getID() != KeyEvent.KEY_PRESSED) {
            return false;
        }
        Window window = SwingUtilities.getWindowAncestor(this);
        Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        if (window == null || active != window) {
            return false;
        }
        int code = e.getKeyCode();
        if (drawerOpen) {
            if (code == KeyEvent.VK_ESCAPE) {
                closeDrawer();
                e.consume();
                return true;
            }
            return false;
        }
        Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        if (focus instanceof JTextComponent || focus instanceof JComboBox || focus instanceof JSpinner) {
            return false;
        }
        if (code == KeyEvent.VK_ESCAPE) {
            e.consume();
            frame.showShelf();
            return true;
        }
        if (code == KeyEvent.VK_LEFT || code == KeyEvent.VK_PAGE_UP) {
            e.consume();
            canvas.turnPage(-1);
            return true;
        }
        if (code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_PAGE_DOWN) {
            e.consume();
            canvas.turnPage(1);
            return true;
        }
        if (code == KeyEvent.VK_SPACE) {
            e.consume();
            canvas.turnPage((e.getModifiersEx() & KeyEvent.SHIFT_DOWN_MASK) != 0 ? -1 : 1);
            return true;
        }
        if (code == KeyEvent.VK_DOWN) {
            e.consume();
            canvas.keyScroll(Ui.s(96));
            return true;
        }
        if (code == KeyEvent.VK_UP) {
            e.consume();
            canvas.keyScroll(-Ui.s(96));
            return true;
        }
        return false;
    }

    /** Saves the current position immediately (used right before a boss-key hide). */
    public void flushOnBossHide() {
        if (!closed && canvas != null) {
            canvas.flushProgress();
        }
    }

    public void handleWindowFocus(boolean active) {
        if (closed) {
            return;
        }
        if (!active && drawerOpen) {
            closeDrawer();
        }
        if (canvas != null) {
            canvas.onWindowActivated(active);
        }
    }

    /** Flushes progress and stops every timer; called before the panel is replaced or the app exits. */
    public void prepareToClose() {
        if (closed) {
            return;
        }
        closed = true;
        if (drawerTimer != null) {
            drawerTimer.stop();
        }
        if (canvas != null) {
            canvas.flushProgress();
            canvas.dispose();
        }
        if (listenerAdded) {
            ctx.removeSettingsListener(settingsListener);
            listenerAdded = false;
        }
        if (keyDispatcherAdded) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keyDispatcher);
            keyDispatcherAdded = false;
        }
    }

    public boolean isDrawerOpen() {
        return drawerOpen;
    }

    public ReadingCanvas getCanvas() {
        return canvas;
    }

    /** Right-hand settings panel that floats above the reading canvas. */
    private final class DrawerPanel extends JPanel {
        DrawerPanel() {
            setOpaque(true);
            setBorder(BorderFactory.createEmptyBorder(0, Ui.s(16), 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D g = (Graphics2D) g0.create();
            try {
                int h = getHeight();
                // Soft shadow on the left edge so the drawer reads as floating above the page.
                int shadowW = Ui.s(16);
                g.setPaint(new GradientPaint(0, 0, new Color(0, 0, 0, 26), shadowW, 0, new Color(0, 0, 0, 0)));
                g.fillRect(0, 0, shadowW, h);
                g.setColor(Ui.BORDER);
                g.fillRect(shadowW, 0, 1, h);
            } finally {
                g.dispose();
            }
        }
    }

    private final class LoadingView extends JPanel {
        private int phase;
        private final Timer spinner;

        LoadingView() {
            setOpaque(false);
            spinner = new Timer(90, new java.awt.event.ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    phase = (phase + 1) % 12;
                    repaint();
                }
            });
        }

        @Override
        public void addNotify() {
            super.addNotify();
            spinner.start();
        }

        @Override
        public void removeNotify() {
            spinner.stop();
            super.removeNotify();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                g.setPaint(new GradientPaint(0, 0, Ui.BG, 0, h, Ui.BG_DEEP));
                g.fillRect(0, 0, w, h);
                int cx = w / 2;
                int cy = h / 2 - Ui.s(40);
                g.setColor(Ui.alpha(Ui.ACCENT, 0.08));
                g.fillOval(cx - Ui.s(42), cy - Ui.s(42), Ui.s(84), Ui.s(84));
                Icons.paint(g, "book", cx - Ui.s(21), cy - Ui.s(21), Ui.s(42), Ui.ACCENT, 1.7f);
                // Small orbiting dots
                for (int i = 0; i < 3; i++) {
                    int active = phase / 4 % 3;
                    g.setColor(Ui.alpha(Ui.ACCENT, i == active ? 0.85 : 0.25));
                    g.fillOval(cx - Ui.s(14) + i * Ui.s(11), cy + Ui.s(56), Ui.s(5), Ui.s(5));
                }
                g.setFont(Ui.serif(19f, Font.BOLD));
                g.setColor(Ui.INK);
                String title = "正在翻开书页";
                FontMetrics fm = g.getFontMetrics();
                g.drawString(title, cx - fm.stringWidth(title) / 2, cy + Ui.s(104));
                g.setFont(Ui.font(12.5f, Font.PLAIN));
                g.setColor(Ui.MUTED);
                String sub = "《" + record.getTitle() + "》";
                fm = g.getFontMetrics();
                g.drawString(sub, cx - fm.stringWidth(sub) / 2, cy + Ui.s(126));
            } finally {
                g.dispose();
            }
        }
    }

    private final class ErrorView extends JPanel {
        private final String message;

        ErrorView(String message) {
            this.message = message;
            setLayout(new java.awt.GridBagLayout());
            setOpaque(true);
            setBackground(Ui.BG);
            JPanel box = new JPanel();
            box.setOpaque(false);
            box.setLayout(new javax.swing.BoxLayout(box, javax.swing.BoxLayout.Y_AXIS));
            javax.swing.JLabel title = new javax.swing.JLabel("这本书暂时打不开");
            title.setFont(Ui.serif(22f, Font.BOLD));
            title.setForeground(Ui.INK);
            title.setAlignmentX(Component.CENTER_ALIGNMENT);
            javax.swing.JLabel desc = new javax.swing.JLabel("<html><div style='text-align:center;width:360px;line-height:1.6'>"
                    + escape(message) + "<br><br>文件可能已损坏或被移动，请返回书架后重新导入。</div></html>");
            desc.setFont(Ui.font(13f, Font.PLAIN));
            desc.setForeground(Ui.MUTED);
            desc.setAlignmentX(Component.CENTER_ALIGNMENT);
            desc.setBorder(BorderFactory.createEmptyBorder(Ui.s(12), 0, Ui.s(18), 0));
            JPanel buttons = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, Ui.s(8), 0));
            buttons.setOpaque(false);
            buttons.setAlignmentX(Component.CENTER_ALIGNMENT);
            PillButton back = PillButton.primary("返回书架", "back");
            back.addActionListener(e -> frame.showShelf());
            PillButton retry = PillButton.secondary("重试", null);
            retry.addActionListener(e -> frame.openBook(record, initialChapter));
            buttons.add(back);
            buttons.add(retry);
            box.add(title);
            box.add(desc);
            box.add(buttons);
            add(box);
        }

        private String escape(String s) {
            return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }
}
