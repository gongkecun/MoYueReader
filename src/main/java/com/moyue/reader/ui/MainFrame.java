package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.AppInfo;
import com.moyue.reader.core.AppLog;
import com.moyue.reader.core.GlobalHotkeyManager;
import com.moyue.reader.core.ThemeUtil;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.SettingsTag;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.MenuItem;
import java.awt.Point;
import java.awt.PopupMenu;
import java.awt.Rectangle;
import java.awt.SystemTray;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * The application window. Undecorated with a hand-painted title bar so it looks identical on
 * Windows, Kylin and UOS; owns the shelf/settings/reader page switching, window geometry
 * persistence, tray fallback and the global boss key lifecycle.
 */
public final class MainFrame extends JFrame implements GlobalHotkeyManager.Handler {
    private static final int EDGE_N = 1;
    private static final int EDGE_S = 2;
    private static final int EDGE_W = 4;
    private static final int EDGE_E = 8;

    private static final int MIN_WINDOW_W = AppSettings.MIN_WINDOW_WIDTH;
    private static final int MIN_WINDOW_H = AppSettings.MIN_WINDOW_HEIGHT;

    private final AppContext ctx;
    private final Object internalOrigin = new Object();
    private final Object settingsOrigin = new Object();

    private final JPanel frameRoot;
    private final TitleBar titleBar;
    private final JPanel contentHost;
    private final BookshelfPanel shelfPanel;
    private JPanel settingsPage;
    private ReaderPanel reader;

    private boolean initialized;
    private boolean shuttingDown;
    private boolean bossHidden;
    private boolean maximized;
    private boolean applyingWindowSettings;
    private boolean importing;
    private final List<Window> bossHiddenWindows = new ArrayList<Window>();
    private Rectangle normalBounds;
    private int frameMargin;

    private Timer windowSaveTimer;
    private TrayIcon trayIcon;
    private File lastChooserDir;

    // Window resize state
    private int resizeEdges;
    private Point resizeStartScreen;
    private Rectangle resizeStartBounds;

    // Title bar drag state
    private boolean dragActive;
    private int dragOffsetX;
    private int dragOffsetY;

    private final AppContext.SettingsListener settingsListener = new AppContext.SettingsListener() {
        @Override
        public void onSettingsChanged(AppSettings settings, java.util.Set<SettingsTag> tags, Object origin) {
            if (tags.contains(SettingsTag.WINDOW) && origin != internalOrigin) {
                applyWindowSettings(settings);
            }
            if (tags.contains(SettingsTag.BOSS_KEY)) {
                GlobalHotkeyManager manager = ctx.getHotkeyManager();
                if (manager != null) {
                    manager.updateHotkey(GlobalHotkeyManager.Hotkey.fromSettings(settings));
                }
            }
            if (tags.contains(SettingsTag.APPEARANCE) || tags.contains(SettingsTag.READING_INFO)) {
                applyChromeColors();
            }
        }
    };

    public MainFrame(AppContext ctx) {
        this.ctx = ctx;
        setUndecorated(true);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setTitle(AppInfo.NAME);
        setIconImages(AppIcon.icons());
        setMinimumSize(new Dimension(Ui.s(MIN_WINDOW_W), Ui.s(MIN_WINDOW_H)));

        frameMargin = Ui.s(3);
        frameRoot = new JPanel(new BorderLayout());
        frameRoot.setBackground(Ui.BORDER_STRONG);
        frameRoot.setOpaque(true);
        frameRoot.setFocusable(false);
        updateFrameBorder();

        titleBar = new TitleBar();
        contentHost = new JPanel(new BorderLayout());
        contentHost.setBackground(Ui.BG);
        contentHost.setOpaque(true);

        frameRoot.add(titleBar, BorderLayout.NORTH);
        frameRoot.add(contentHost, BorderLayout.CENTER);
        setContentPane(frameRoot);

        FileDropHandler dropHandler = new FileDropHandler(new java.util.function.Consumer<List<File>>() {
            @Override
            public void accept(List<File> files) {
                importFiles(files);
            }
        });
        setTransferHandler(dropHandler);
        frameRoot.setTransferHandler(dropHandler);

        shelfPanel = new BookshelfPanel(this, ctx);
        initWindowBounds();
        installRootResize();
        installFrameListeners();

        ctx.addSettingsListener(settingsListener);
        showShelfInternal();
        applyChromeColors();
    }

    // ------------------------------------------------------------------
    // Startup and boss key
    // ------------------------------------------------------------------

    /** Creates the hotkey service, tray fallback and shows the window. Call on the EDT. */
    public void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        GlobalHotkeyManager manager = new GlobalHotkeyManager(this,
                GlobalHotkeyManager.Hotkey.fromSettings(ctx.settings()));
        ctx.setHotkeyManager(manager);
        manager.start();
        installTray();
        setVisible(true);
        toFront();
        AppLog.info("Main window shown bounds=" + getBounds() + " maximized=" + maximized
                + " scale=" + Ui.scale() + " systemTray=" + (trayIcon != null));
    }

    @Override
    public void onBossKeyTriggered() {
        toggleBossVisibility();
    }

    /** One-key hide/restore. Hides owned dialogs too so nothing private stays on screen. */
    public void toggleBossVisibility() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    toggleBossVisibility();
                }
            });
            return;
        }
        if (bossHidden) {
            restoreFromBoss();
        } else {
            hideForBoss();
        }
    }

    private void hideForBoss() {
        if (bossHidden) {
            return;
        }
        if (reader != null) {
            reader.flushOnBossHide();
        }
        bossHiddenWindows.clear();
        for (Window owned : getOwnedWindows()) {
            if (owned != this && owned.isVisible()) {
                bossHiddenWindows.add(owned);
                try {
                    owned.setVisible(false);
                } catch (RuntimeException e) {
                    AppLog.warn("Failed to hide owned window: " + e.getMessage());
                }
            }
        }
        ctx.flushNow();
        bossHidden = true;
        setVisible(false);
        AppLog.info("Boss key: hidden");
    }

    private void restoreFromBoss() {
        ownerShow();
    }

    /** Brings the main window back from boss-hide, tray or minimize. */
    public void ownerShow() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    ownerShow();
                }
            });
            return;
        }
        if (shuttingDown) {
            return;
        }
        boolean wasHidden = bossHidden;
        bossHidden = false;
        setVisible(true);
        if ((getExtendedState() & Frame.ICONIFIED) != 0) {
            setExtendedState(getExtendedState() & ~Frame.ICONIFIED);
        }
        toFront();
        requestFocus();
        if (reader != null) {
            reader.handleWindowFocus(true);
        }
        if (wasHidden && !bossHiddenWindows.isEmpty()) {
            List<Window> toRestore = new ArrayList<Window>(bossHiddenWindows);
            bossHiddenWindows.clear();
            for (Window owned : toRestore) {
                try {
                    if (owned.isDisplayable()) {
                        owned.setVisible(true);
                    }
                } catch (RuntimeException e) {
                    AppLog.warn("Failed to restore owned window: " + e.getMessage());
                }
            }
        }
        if (wasHidden) {
            AppLog.info("Boss key: restored");
        }
    }

    private void installTray() {
        trayIcon = null;
        if (!SystemTray.isSupported()) {
            return;
        }
        try {
            PopupMenu menu = new PopupMenu();
            MenuItem show = new MenuItem("显示墨阅");
            show.addActionListener(e -> SwingUtilities.invokeLater(() -> ownerShow()));
            MenuItem toggle = new MenuItem("隐藏 / 显示");
            toggle.addActionListener(e -> toggleBossVisibility());
            MenuItem quit = new MenuItem("退出墨阅");
            quit.addActionListener(e -> SwingUtilities.invokeLater(() -> shutdown()));
            menu.add(show);
            menu.add(toggle);
            menu.addSeparator();
            menu.add(quit);
            TrayIcon icon = new TrayIcon(AppIcon.create(48), AppInfo.NAME + " " + AppInfo.VERSION, menu);
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> SwingUtilities.invokeLater(() -> ownerShow()));
            SystemTray.getSystemTray().add(icon);
            trayIcon = icon;
        } catch (Throwable t) {
            trayIcon = null;
            AppLog.warn("System tray unavailable: " + t);
        }
    }

    private void removeTray() {
        if (trayIcon != null) {
            try {
                SystemTray.getSystemTray().remove(trayIcon);
            } catch (Throwable t) {
                AppLog.warn("Failed to remove tray icon: " + t.getMessage());
            }
            trayIcon = null;
        }
    }

    /** Flushes everything to disk and exits the process. */
    public void shutdown() {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    shutdown();
                }
            });
            return;
        }
        if (shuttingDown) {
            return;
        }
        shuttingDown = true;
        AppLog.info("Shutdown requested");
        try {
            if (reader != null) {
                reader.prepareToClose();
                reader = null;
            }
        } catch (RuntimeException e) {
            AppLog.error("Error while closing reader", e);
        }
        removeTray();
        GlobalHotkeyManager manager = ctx.getHotkeyManager();
        if (manager != null) {
            try {
                manager.shutdown();
            } catch (RuntimeException e) {
                AppLog.warn("Failed to stop hotkey service: " + e.getMessage());
            }
            ctx.setHotkeyManager(null);
        }
        try {
            ctx.shutdown();
        } catch (RuntimeException e) {
            AppLog.error("Failed to persist state on exit", e);
        }
        dispose();
        System.exit(0);
    }

    // ------------------------------------------------------------------
    // Page navigation
    // ------------------------------------------------------------------

    public void showShelf() {
        if (reader != null) {
            ReaderPanel old = reader;
            reader = null;
            old.prepareToClose();
        }
        showShelfInternal();
        applyChromeColors();
        AppLog.info("Showing bookshelf");
    }

    private void showShelfInternal() {
        contentHost.removeAll();
        contentHost.add(shelfPanel, BorderLayout.CENTER);
        shelfPanel.refresh();
        titleBar.setContext("书架");
        contentHost.revalidate();
        contentHost.repaint();
    }

    public void showSettingsPage() {
        if (reader != null) {
            ReaderPanel old = reader;
            reader = null;
            old.prepareToClose();
        }
        if (settingsPage == null) {
            settingsPage = buildSettingsPage();
        }
        contentHost.removeAll();
        contentHost.add(settingsPage, BorderLayout.CENTER);
        titleBar.setContext("设置");
        contentHost.revalidate();
        contentHost.repaint();
        applyChromeColors();
        AppLog.info("Showing settings page");
    }

    private JPanel buildSettingsPage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(true);
        page.setBackground(Ui.BG);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(Ui.s(18), Ui.s(34), Ui.s(4), Ui.s(34)));

        PillButton back = PillButton.ghost("返回书架", "back").padding(12, 7).font(12.5f, false);
        back.setToolTipText("返回书架");
        back.addActionListener(e -> showShelf());
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        backRow.setOpaque(false);
        backRow.add(back);

        JPanel texts = new JPanel();
        texts.setOpaque(false);
        texts.setLayout(new BoxLayout(texts, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("设置");
        title.setFont(Ui.serif(26f, Font.BOLD));
        title.setForeground(Ui.INK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        title.setBorder(BorderFactory.createEmptyBorder(Ui.s(10), 0, Ui.s(2), 0));
        JLabel sub = new JLabel("所有修改即时生效并自动保存到本地；阅读时也可以打开右侧设置抽屉随时微调。");
        sub.setFont(Ui.font(12.5f, Font.PLAIN));
        sub.setForeground(Ui.MUTED);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);
        texts.add(title);
        texts.add(sub);

        header.add(backRow, BorderLayout.NORTH);
        header.add(texts, BorderLayout.CENTER);
        page.add(header, BorderLayout.NORTH);
        page.add(new SettingsPanel(ctx, settingsOrigin, false), BorderLayout.CENTER);
        return page;
    }

    public void openBook(final BookRecord record, final int chapterIndex) {
        if (record == null) {
            return;
        }
        if (reader != null) {
            ReaderPanel old = reader;
            reader = null;
            old.prepareToClose();
        }
        ReaderPanel panel = new ReaderPanel(this, ctx, record, chapterIndex);
        reader = panel;
        contentHost.removeAll();
        contentHost.add(panel, BorderLayout.CENTER);
        titleBar.setContext(record.getTitle());
        contentHost.revalidate();
        contentHost.repaint();
        applyChromeColors();
    }

    // ------------------------------------------------------------------
    // Import
    // ------------------------------------------------------------------

    public void chooseAndImport() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择要导入的书籍");
        chooser.setMultiSelectionEnabled(true);
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setAcceptAllFileFilterUsed(true);
        FileNameExtensionFilter filter = new FileNameExtensionFilter("电子书 (*.epub, *.txt, *.html, *.htm)",
                "epub", "txt", "html", "htm");
        chooser.addChoosableFileFilter(filter);
        chooser.setFileFilter(filter);
        if (lastChooserDir != null && lastChooserDir.isDirectory()) {
            chooser.setCurrentDirectory(lastChooserDir);
        }
        int result = chooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            lastChooserDir = chooser.getCurrentDirectory();
            File[] selected = chooser.getSelectedFiles();
            if (selected != null && selected.length > 0) {
                importFiles(java.util.Arrays.asList(selected));
            }
        }
    }

    /** Imports dropped or chosen files in the background, then refreshes the shelf. */
    public void importFiles(final List<File> files) {
        if (files == null || files.isEmpty()) {
            return;
        }
        if (importing) {
            Toast.show(this, "正在导入，请稍候…", false);
            return;
        }
        importing = true;
        shelfPanel.setImporting(true);
        final List<File> input = new ArrayList<File>(files);
        new SwingWorker<ImportResult, Void>() {
            @Override
            protected ImportResult doInBackground() {
                ImportResult result = new ImportResult();
                for (File file : input) {
                    if (file == null) {
                        continue;
                    }
                    String name = file.getName();
                    if (!file.isFile()) {
                        result.errors.add("「" + name + "」不是可读取的文件");
                        continue;
                    }
                    if (BookFormat.fromFileName(name) == BookFormat.UNKNOWN) {
                        result.errors.add("「" + name + "」格式不支持");
                        continue;
                    }
                    try {
                        BookRecord record = ctx.getImporter().importBook(file.toPath());
                        result.imported++;
                        result.lastTitle = record.getTitle();
                    } catch (Exception e) {
                        String msg = e.getMessage() == null ? "解析失败" : e.getMessage();
                        result.errors.add("「" + name + "」" + msg);
                        AppLog.warn("Import failed for " + name + ": " + msg);
                    }
                }
                return result;
            }

            @Override
            protected void done() {
                importing = false;
                shelfPanel.setImporting(false);
                ImportResult result;
                try {
                    result = get();
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    AppLog.error("Import worker failed", cause);
                    Toast.show(MainFrame.this, "导入失败：" + (cause.getMessage() == null ? "未知错误" : cause.getMessage()), true);
                    return;
                }
                shelfPanel.refresh();
                if (result.imported > 0) {
                    String message;
                    if (result.imported == 1 && result.errors.isEmpty()) {
                        message = "已导入《" + result.lastTitle + "》";
                    } else {
                        message = "已导入 " + result.imported + " 本书";
                        if (!result.errors.isEmpty()) {
                            message += "，" + result.errors.size() + " 个未导入";
                        }
                    }
                    Toast.show(MainFrame.this, message, false);
                }
                if (!result.errors.isEmpty()) {
                    String first = result.errors.get(0);
                    if (result.imported == 0) {
                        StringBuilder detail = new StringBuilder("<html><div style='width:360px;line-height:1.6'>");
                        int shown = Math.min(4, result.errors.size());
                        for (int i = 0; i < shown; i++) {
                            if (i > 0) {
                                detail.append("<br>");
                            }
                            detail.append(escapeHtml(result.errors.get(i)));
                        }
                        if (result.errors.size() > shown) {
                            detail.append("<br>… 另有 ").append(result.errors.size() - shown).append(" 个文件未导入");
                        }
                        detail.append("</div></html>");
                        AppDialogs.message(MainFrame.this, "未能导入书籍", detail.toString());
                    } else {
                        Toast.show(MainFrame.this, "部分文件未导入：" + first, true);
                    }
                }
            }
        }.execute();
    }

    private static String escapeHtml(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static final class ImportResult {
        int imported;
        String lastTitle;
        final List<String> errors = new ArrayList<String>();
    }

    // ------------------------------------------------------------------
    // Window geometry
    // ------------------------------------------------------------------

    private void initWindowBounds() {
        AppSettings s = ctx.settings();
        Rectangle usable = currentUsableBounds();
        int w = Math.min(Ui.s(s.getWindowWidth()), usable.width);
        int h = Math.min(Ui.s(s.getWindowHeight()), usable.height);
        int x = usable.x + (usable.width - w) / 2;
        int y = usable.y + (usable.height - h) / 2;
        Rectangle bounds = new Rectangle(x, y, w, h);
        normalBounds = bounds;
        setBounds(bounds);
        if (s.isWindowMaximized()) {
            setMaximizedState(true, currentUsableBounds(), false);
        }
    }

    private Rectangle currentUsableBounds() {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            gc = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration();
        }
        Rectangle screen = gc.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        return new Rectangle(screen.x + insets.left, screen.y + insets.top,
                screen.width - insets.left - insets.right, screen.height - insets.top - insets.bottom);
    }

    private Rectangle defaultNormalBounds() {
        AppSettings s = ctx.settings();
        Rectangle usable = currentUsableBounds();
        int w = Math.min(Ui.s(s.getWindowWidth()), usable.width);
        int h = Math.min(Ui.s(s.getWindowHeight()), usable.height);
        return new Rectangle(usable.x + (usable.width - w) / 2, usable.y + (usable.height - h) / 2, w, h);
    }

    private void toggleMaximize() {
        if (maximized) {
            Rectangle target = normalBounds != null ? new Rectangle(normalBounds) : defaultNormalBounds();
            setMaximizedState(false, target, true);
        } else {
            normalBounds = getBounds();
            setMaximizedState(true, currentUsableBounds(), true);
        }
    }

    private void setMaximizedState(boolean max, Rectangle bounds, boolean persist) {
        maximized = max;
        frameMargin = max ? 0 : Ui.s(3);
        updateFrameBorder();
        titleBar.setMaximized(max);
        if (bounds != null) {
            setBounds(bounds);
        }
        applyChromeColors();
        if (persist) {
            persistWindowState();
        }
    }

    private void updateFrameBorder() {
        frameRoot.setBorder(BorderFactory.createEmptyBorder(frameMargin, frameMargin, frameMargin, frameMargin));
    }

    /** Applies a window-size preset chosen in any settings panel. */
    private void applyWindowSettings(AppSettings s) {
        if (applyingWindowSettings) {
            return;
        }
        applyingWindowSettings = true;
        try {
            if (windowSaveTimer != null) {
                windowSaveTimer.stop();
            }
            if (s.isWindowMaximized()) {
                if (!maximized) {
                    normalBounds = getBounds();
                    setMaximizedState(true, currentUsableBounds(), false);
                }
            } else {
                Rectangle usable = currentUsableBounds();
                int w = Math.min(Ui.s(s.getWindowWidth()), usable.width);
                int h = Math.min(Ui.s(s.getWindowHeight()), usable.height);
                Rectangle target = new Rectangle(usable.x + (usable.width - w) / 2,
                        usable.y + (usable.height - h) / 2, w, h);
                normalBounds = target;
                if (maximized) {
                    setMaximizedState(false, target, false);
                } else {
                    setBounds(target);
                }
            }
        } finally {
            applyingWindowSettings = false;
        }
    }

    private void scheduleWindowSave() {
        if (applyingWindowSettings) {
            return;
        }
        if (windowSaveTimer == null) {
            windowSaveTimer = new Timer(420, e -> persistWindowState());
            windowSaveTimer.setRepeats(false);
        }
        windowSaveTimer.restart();
    }

    private void persistWindowState() {
        if (shuttingDown) {
            return;
        }
        Rectangle ref = maximized && normalBounds != null ? normalBounds : getBounds();
        int logicalW = clamp(Math.round(ref.width / Ui.scale()), AppSettings.MIN_WINDOW_WIDTH, AppSettings.MAX_WINDOW_WIDTH);
        int logicalH = clamp(Math.round(ref.height / Ui.scale()), AppSettings.MIN_WINDOW_HEIGHT, AppSettings.MAX_WINDOW_HEIGHT);
        final boolean max = maximized;
        AppSettings current = ctx.settings();
        if (current.getWindowWidth() == logicalW && current.getWindowHeight() == logicalH
                && current.isWindowMaximized() == max) {
            return;
        }
        ctx.updateSettings(internalOrigin, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowWidth(logicalW);
            s.setWindowHeight(logicalH);
            s.setWindowMaximized(max);
        });
        AppLog.info("Window state saved: " + logicalW + "x" + logicalH + " maximized=" + max);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------
    // Root edge resizing (undecorated frame)
    // ------------------------------------------------------------------

    private void installRootResize() {
        MouseAdapter handler = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (e.getButton() != MouseEvent.BUTTON1 || maximized) {
                    return;
                }
                int edges = edgesAt(e.getX(), e.getY());
                if (edges != 0) {
                    resizeEdges = edges;
                    resizeStartScreen = e.getLocationOnScreen();
                    resizeStartBounds = getBounds();
                    frameRoot.setCursor(Cursor.getPredefinedCursor(cursorFor(edges)));
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (resizeEdges != 0) {
                    resizeEdges = 0;
                    frameRoot.setCursor(Cursor.getDefaultCursor());
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                if (resizeEdges == 0) {
                    frameRoot.setCursor(Cursor.getPredefinedCursor(cursorFor(edgesAt(e.getX(), e.getY()))));
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (resizeEdges == 0) {
                    frameRoot.setCursor(Cursor.getDefaultCursor());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (resizeEdges != 0) {
                    resizeTo(e);
                }
            }
        };
        frameRoot.addMouseListener(handler);
        frameRoot.addMouseMotionListener(handler);
    }

    private int edgesAt(int x, int y) {
        if (maximized) {
            return 0;
        }
        int w = frameRoot.getWidth();
        int h = frameRoot.getHeight();
        int hit = Math.max(frameMargin + 1, Ui.s(4));
        int edges = 0;
        if (x <= hit) {
            edges |= EDGE_W;
        } else if (x >= w - hit - 1) {
            edges |= EDGE_E;
        }
        if (y <= hit) {
            edges |= EDGE_N;
        } else if (y >= h - hit - 1) {
            edges |= EDGE_S;
        }
        return edges;
    }

    private void resizeTo(MouseEvent e) {
        Point now = e.getLocationOnScreen();
        int dx = now.x - resizeStartScreen.x;
        int dy = now.y - resizeStartScreen.y;
        int minW = Ui.s(MIN_WINDOW_W);
        int minH = Ui.s(MIN_WINDOW_H);
        Rectangle b = new Rectangle(resizeStartBounds);
        if ((resizeEdges & EDGE_W) != 0) {
            int newW = resizeStartBounds.width - dx;
            if (newW >= minW) {
                b.x = resizeStartBounds.x + dx;
                b.width = newW;
            } else {
                b.x = resizeStartBounds.x + resizeStartBounds.width - minW;
                b.width = minW;
            }
        }
        if ((resizeEdges & EDGE_E) != 0) {
            b.width = Math.max(minW, resizeStartBounds.width + dx);
        }
        if ((resizeEdges & EDGE_N) != 0) {
            int newH = resizeStartBounds.height - dy;
            if (newH >= minH) {
                b.y = resizeStartBounds.y + dy;
                b.height = newH;
            } else {
                b.y = resizeStartBounds.y + resizeStartBounds.height - minH;
                b.height = minH;
            }
        }
        if ((resizeEdges & EDGE_S) != 0) {
            b.height = Math.max(minH, resizeStartBounds.height + dy);
        }
        setBounds(b);
    }

    private static int cursorFor(int edges) {
        switch (edges) {
            case EDGE_W:
            case EDGE_E:
                return Cursor.W_RESIZE_CURSOR;
            case EDGE_N:
            case EDGE_S:
                return Cursor.N_RESIZE_CURSOR;
            case EDGE_W | EDGE_N:
            case EDGE_E | EDGE_S:
                return Cursor.NW_RESIZE_CURSOR;
            case EDGE_E | EDGE_N:
            case EDGE_W | EDGE_S:
                return Cursor.NE_RESIZE_CURSOR;
            default:
                return Cursor.DEFAULT_CURSOR;
        }
    }

    // ------------------------------------------------------------------
    // Title bar dragging
    // ------------------------------------------------------------------

    private void onTitlePressed(MouseEvent e) {
        if (e.getButton() != MouseEvent.BUTTON1) {
            return;
        }
        dragActive = true;
        dragOffsetX = e.getXOnScreen() - getX();
        dragOffsetY = e.getYOnScreen() - getY();
    }

    private void onTitleDragged(MouseEvent e) {
        if (!dragActive) {
            return;
        }
        int sx = e.getXOnScreen();
        int sy = e.getYOnScreen();
        if (maximized) {
            Rectangle nb = normalBounds != null ? new Rectangle(normalBounds) : defaultNormalBounds();
            double fraction = Math.max(0.04, Math.min(0.96, (sx - getX()) / (double) Math.max(1, getWidth())));
            setMaximizedState(false, nb, false);
            dragOffsetX = (int) Math.round(nb.width * fraction);
            dragOffsetY = Ui.s(22);
        }
        setLocation(sx - dragOffsetX, sy - dragOffsetY);
    }

    private void onTitleReleased(MouseEvent e) {
        dragActive = false;
    }

    private void onTitleClicked(MouseEvent e) {
        if (e.getButton() == MouseEvent.BUTTON1 && e.getClickCount() == 2) {
            toggleMaximize();
        }
    }

    private static void attachDrag(Component component, MouseAdapter listener) {
        component.addMouseListener(listener);
        component.addMouseMotionListener(listener);
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                attachDrag(child, listener);
            }
        }
    }

    // ------------------------------------------------------------------
    // Listeners and chrome colours
    // ------------------------------------------------------------------

    private void installFrameListeners() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }

            @Override
            public void windowGainedFocus(WindowEvent e) {
                if (reader != null) {
                    reader.handleWindowFocus(true);
                }
            }

            @Override
            public void windowLostFocus(WindowEvent e) {
                if (reader != null) {
                    reader.handleWindowFocus(false);
                }
            }

            @Override
            public void windowDeiconified(WindowEvent e) {
                if (reader != null) {
                    reader.handleWindowFocus(true);
                }
            }

            @Override
            public void windowIconified(WindowEvent e) {
                if (reader != null) {
                    reader.handleWindowFocus(false);
                    reader.flushOnBossHide();
                }
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (!applyingWindowSettings) {
                    scheduleWindowSave();
                }
            }
        });
    }

    private void applyChromeColors() {
        AppSettings s = ctx.settings();
        boolean reading = reader != null;
        Color bg = reading ? ThemeUtil.parse(s.getBackgroundColor(), Ui.BG) : Ui.BG;
        Color fg = reading ? ThemeUtil.parse(s.getTextColor(), Ui.INK) : Ui.INK;
        Color border = reading ? Ui.mix(bg, fg, 0.16) : Ui.BORDER_STRONG;
        frameRoot.setBackground(border);
        contentHost.setBackground(bg);
        titleBar.applyTheme(bg, fg);
    }

    // ------------------------------------------------------------------
    // Custom title bar
    // ------------------------------------------------------------------

    private final class TitleBar extends JPanel {
        private final JLabel brandLabel = new JLabel(AppInfo.NAME);
        private final JLabel dotLabel = new JLabel("·");
        private final JLabel contextLabel = new JLabel("");
        private final WindowButton minimizeButton;
        private final WindowButton maximizeButton;
        private final WindowButton closeButton;
        private Color bg = Ui.BG;
        private Color fg = Ui.INK;

        TitleBar() {
            setLayout(new BorderLayout());
            setOpaque(false);
            setPreferredSize(new Dimension(Ui.s(200), Ui.s(46)));

            JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, Ui.s(8), 0));
            left.setOpaque(false);
            left.setBorder(BorderFactory.createEmptyBorder(0, Ui.s(14), 0, 0));

            JLabel icon = new JLabel(new ImageIcon(AppIcon.create(Math.max(16, Ui.s(24)))));
            brandLabel.setFont(Ui.serif(16f, Font.BOLD));
            brandLabel.setForeground(Ui.alpha(Ui.INK, 0.92));
            dotLabel.setFont(Ui.font(14f, Font.PLAIN));
            dotLabel.setForeground(Ui.alpha(Ui.INK, 0.36));
            contextLabel.setFont(Ui.font(12.5f, Font.PLAIN));
            contextLabel.setForeground(Ui.alpha(Ui.INK, 0.58));
            left.add(icon);
            left.add(brandLabel);
            left.add(dotLabel);
            left.add(contextLabel);
            add(left, BorderLayout.WEST);

            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, Ui.s(2), 0));
            right.setOpaque(false);
            right.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, Ui.s(9)));
            minimizeButton = new WindowButton("min", "最小化", new Runnable() {
                @Override
                public void run() {
                    setExtendedState(getExtendedState() | Frame.ICONIFIED);
                }
            });
            maximizeButton = new WindowButton("max", "最大化", new Runnable() {
                @Override
                public void run() {
                    toggleMaximize();
                }
            });
            closeButton = new WindowButton("close", "关闭", new Runnable() {
                @Override
                public void run() {
                    shutdown();
                }
            });
            right.add(minimizeButton);
            right.add(maximizeButton);
            right.add(closeButton);
            add(right, BorderLayout.EAST);

            MouseAdapter drag = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    onTitlePressed(e);
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    onTitleDragged(e);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    onTitleReleased(e);
                }

                @Override
                public void mouseClicked(MouseEvent e) {
                    onTitleClicked(e);
                }
            };
            addMouseListener(drag);
            addMouseMotionListener(drag);
            attachDrag(left, drag);

            addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent e) {
                    applyResponsive();
                }
            });
        }

        /** Drops secondary labels when the window gets narrow so the buttons stay reachable. */
        private void applyResponsive() {
            int logical = Math.round(getWidth() / (float) Math.max(0.5f, Ui.scale()));
            boolean showBrand = logical >= 360;
            boolean showContext = logical >= 520;
            brandLabel.setVisible(showBrand);
            dotLabel.setVisible(showBrand && showContext);
            contextLabel.setVisible(showContext);
        }

        void setContext(String text) {
            String value = text == null ? "" : text;
            if (!value.equals(contextLabel.getText())) {
                contextLabel.setText(value);
                contextLabel.revalidate();
            }
        }

        void setMaximized(boolean max) {
            maximizeButton.setGlyph(max ? "restore" : "max");
            maximizeButton.setToolTipText(max ? "还原" : "最大化");
            repaint();
        }

        void applyTheme(Color background, Color foreground) {
            this.bg = background;
            this.fg = foreground;
            brandLabel.setForeground(Ui.alpha(foreground, 0.92));
            dotLabel.setForeground(Ui.alpha(foreground, 0.36));
            contextLabel.setForeground(Ui.alpha(foreground, 0.58));
            minimizeButton.repaint();
            maximizeButton.repaint();
            closeButton.repaint();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                g.setColor(bg);
                g.fillRect(0, 0, getWidth(), getHeight());
                g.setColor(Ui.alpha(fg, 0.08));
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            } finally {
                g.dispose();
            }
        }

        private final class WindowButton extends JComponent {
            private final String tooltip;
            private final Runnable action;
            private String glyph;
            private float hoverAlpha;
            private float hoverTarget;
            private Timer fadeTimer;

            WindowButton(String glyph, String tooltip, Runnable action) {
                this.glyph = glyph;
                this.tooltip = tooltip;
                this.action = action;
                setOpaque(false);
                setFocusable(false);
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                setToolTipText(tooltip);
                Dimension d = new Dimension(Ui.s(34), Ui.s(28));
                setPreferredSize(d);
                setMinimumSize(d);
                setMaximumSize(d);
                javax.accessibility.AccessibleContext accessible = getAccessibleContext();
                if (accessible != null) {
                    accessible.setAccessibleName(tooltip);
                }
                addMouseListener(new MouseAdapter() {
                    @Override
                    public void mouseEntered(MouseEvent e) {
                        animateTo(1f);
                    }

                    @Override
                    public void mouseExited(MouseEvent e) {
                        animateTo(0f);
                    }

                    @Override
                    public void mouseClicked(MouseEvent e) {
                        if (e.getButton() == MouseEvent.BUTTON1 && contains(e.getPoint())) {
                            WindowButton.this.action.run();
                        }
                    }
                });
            }

            void setGlyph(String glyph) {
                if (!glyph.equals(this.glyph)) {
                    this.glyph = glyph;
                    repaint();
                }
            }

            private void animateTo(float target) {
                this.hoverTarget = target;
                if (fadeTimer == null) {
                    fadeTimer = new Timer(15, e -> {
                        hoverAlpha += (hoverTarget - hoverAlpha) * 0.28f;
                        if (Math.abs(hoverTarget - hoverAlpha) < 0.012f) {
                            hoverAlpha = hoverTarget;
                            fadeTimer.stop();
                        }
                        repaint();
                    });
                }
                if (!fadeTimer.isRunning()) {
                    fadeTimer.start();
                }
            }

            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                try {
                    Ui.enableQuality(g);
                    int w = getWidth();
                    int h = getHeight();
                    int inset = Ui.s(3);
                    int arc = Ui.s(8);
                    float t = Math.max(0f, Math.min(1f, hoverAlpha));
                    boolean close = "close".equals(glyph);
                    Color glyphColor;
                    if (close) {
                        if (t > 0f) {
                            g.setColor(Ui.alpha(new Color(0xC2, 0x3D, 0x32), 0.92f * t));
                            g.fillRoundRect(inset, inset, w - inset * 2, h - inset * 2, arc, arc);
                        }
                        glyphColor = Ui.mix(Ui.alpha(fg, 0.66), Color.WHITE, t);
                    } else {
                        if (t > 0f) {
                            g.setColor(Ui.alpha(fg, 0.10f * t));
                            g.fillRoundRect(inset, inset, w - inset * 2, h - inset * 2, arc, arc);
                        }
                        glyphColor = Ui.alpha(fg, 0.62 + 0.28 * t);
                    }
                    double glyphSize = Ui.s(16);
                    paintGlyph(g, glyph, (w - glyphSize) / 2.0, (h - glyphSize) / 2.0, glyphSize, glyphColor);
                } finally {
                    g.dispose();
                }
            }

            private void paintGlyph(Graphics2D g, String kind, double x, double y, double size, Color color) {
                Graphics2D g2 = (Graphics2D) g.create();
                try {
                    g2.translate(x, y);
                    g2.scale(size / 16.0, size / 16.0);
                    g2.setColor(color);
                    g2.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL,
                            java.awt.RenderingHints.VALUE_STROKE_PURE);
                    if ("min".equals(kind)) {
                        g2.drawLine(3, 8, 13, 8);
                    } else if ("max".equals(kind)) {
                        g2.draw(new RoundRectangle2D.Double(3.5, 3.5, 9, 9, 1.8, 1.8));
                    } else if ("restore".equals(kind)) {
                        g2.drawLine(5, 3, 13, 3);
                        g2.drawLine(13, 3, 13, 11);
                        g2.draw(new RoundRectangle2D.Double(3, 5, 8, 8, 1.8, 1.8));
                    } else {
                        g2.draw(new java.awt.geom.Line2D.Double(3.5, 3.5, 12.5, 12.5));
                        g2.draw(new java.awt.geom.Line2D.Double(12.5, 3.5, 3.5, 12.5));
                    }
                } finally {
                    g2.dispose();
                }
            }
        }
    }
}
