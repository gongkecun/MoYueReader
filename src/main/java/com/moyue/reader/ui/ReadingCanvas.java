package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.core.AppLog;
import com.moyue.reader.core.ThemeUtil;
import com.moyue.reader.layout.ContinuousLayout;
import com.moyue.reader.layout.LayoutAtom;
import com.moyue.reader.layout.LayoutEngine;
import com.moyue.reader.layout.LayoutSet;
import com.moyue.reader.layout.LayoutStyle;
import com.moyue.reader.layout.PagedLayout;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.PageTurnMode;
import com.moyue.reader.model.ProgressEntry;
import com.moyue.reader.model.SettingsTag;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Window;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The reading surface. Paints content, page-turn animation, smooth scrolling, footer info and
 * auto-hiding overlay controls in one component, and owns progress/reading-time persistence.
 */
public final class ReadingCanvas extends JComponent {
    public interface Host {
        void goBackToShelf();

        void toggleTocDrawer();

        void toggleSettingsDrawer();

        void dismissDrawers();
    }

    private static final int TURN_MS = 230;
    private static final int CLOCK_PERIOD_MS = 1000;

    private final AppContext ctx;
    private final BookRecord record;
    private final Book book;
    private final Host host;

    private LayoutSet layout;
    private PageTurnMode mode;
    private int initialAnchor;
    private int anchorOffset;
    private int currentPage;
    private long readingSeconds;

    // Smooth scrolling
    private double scrollY;
    private double targetScrollY;
    private Timer smoothTimer;

    // Paged turn animation
    private boolean turning;
    private int animFromPage = -1;
    private int animToPage = -1;
    private float animProgress;
    private long turnStartNanos;
    private Timer turnTimer;
    private double wheelAccumulator;

    // Metrics (pixels)
    private double contentX;
    private double contentY;
    private double contentW;
    private double contentH;
    private double footerH = Ui.s(38);

    // Resize / reflow
    private Timer reflowTimer;
    private Timer maskTimer;
    private float maskPhase;
    private volatile boolean disposed;
    private boolean reflowing;
    private boolean pendingReflow;
    private boolean layoutStale;
    private int activeBuilds;
    private volatile long reflowGeneration;
    private int layoutW;
    private int layoutH;

    // Cached theme colours to avoid reparsing hex on every frame
    private String cachedBgHex;
    private String cachedInkHex;
    private Color cachedBgColor = Color.WHITE;
    private Color cachedInkColor = Ui.INK;
    private Color cachedAccentColor = Ui.ACCENT;

    // Reading clock
    private Timer clockTimer;

    // Overlay controls
    private float controlsAlpha = 1f;
    private float controlsTarget = 1f;
    private boolean controlsLocked;
    private Timer controlsTimer;
    private Timer idleTimer;
    private int hoverControl = -1;
    private static final int HOVER_NONE = -1;
    private static final int HOVER_BACK = 1;
    private static final int HOVER_SETTINGS = 2;
    private static final int HOVER_PREV = 3;
    private static final int HOVER_NEXT = 4;
    private static final int HOVER_TOC = 5;
    private final Rectangle backRect = new Rectangle();
    private final Rectangle tocRect = new Rectangle();
    private final Rectangle settingsRect = new Rectangle();
    private final Rectangle prevRect = new Rectangle();
    private final Rectangle nextRect = new Rectangle();

    public ReadingCanvas(AppContext ctx, BookRecord record, Book book, Host host,
                         int initialAnchor, long readingSeconds) {
        this.ctx = ctx;
        this.record = record;
        this.book = book;
        this.host = host;
        this.initialAnchor = Math.max(0, Math.min(Math.max(0, book.getEndOffset() - 1), initialAnchor));
        this.anchorOffset = this.initialAnchor;
        this.readingSeconds = Math.max(0, readingSeconds);
        this.mode = ctx.settings().getPageTurnMode();

        setOpaque(true);
        setBackground(Ui.BG);
        setFocusable(true);

        reflowTimer = new Timer(80, e -> requestReflow(true));
        reflowTimer.setRepeats(false);
        maskTimer = new Timer(60, e -> {
            maskPhase = (maskPhase + 16f) % 360f;
            repaint();
        });
        maskTimer.setRepeats(true);

        clockTimer = new Timer(CLOCK_PERIOD_MS, e -> onClockTick());
        clockTimer.start();
        idleTimer = new Timer(2400, e -> hideControls());
        idleTimer.setRepeats(false);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (disposed || getWidth() <= 0 || getHeight() <= 0) {
                    return;
                }
                if (layout == null && activeBuilds == 0) {
                    tryInitialize();
                } else {
                    layoutStale = true;
                    reflowTimer.restart();
                }
                repaint();
            }
        });
        installMouseHandlers();
    }

    private void installMouseHandlers() {
        MouseAdapter adapter = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                revealControls(true);
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                revealControls(true);
                updateHover(e.getX(), e.getY());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hoverControl = HOVER_NONE;
                setCursor(Cursor.getDefaultCursor());
                if (!controlsLocked) {
                    idleTimer.setInitialDelay(850);
                    idleTimer.restart();
                }
                repaint();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.isPopupTrigger() || e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                requestFocusInWindow();
                revealControls(true);
                if (layout == null) {
                    return;
                }
                updateHover(e.getX(), e.getY());
                if (controlsAlpha > 0.25f && hoverControl != HOVER_NONE) {
                    handleControl(hoverControl);
                    return;
                }
                if (controlsLocked) {
                    host.dismissDrawers();
                    return;
                }
                // Reading gesture: click the left or right edge of the text column to turn.
                if (e.getX() >= contentX && e.getX() <= contentX + contentW
                        && e.getY() >= contentY && e.getY() <= contentY + contentH) {
                    double ratio = (e.getX() - contentX) / contentW;
                    if (ratio < 0.20) {
                        turnPage(-1);
                    } else if (ratio > 0.80) {
                        turnPage(1);
                    }
                }
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                if (layout == null || reflowing) {
                    e.consume();
                    return;
                }
                revealControls(true);
                double rotation = e.getPreciseWheelRotation();
                if (Math.abs(rotation) < 0.0001) {
                    return;
                }
                if (mode == PageTurnMode.SMOOTH) {
                    wheelAccumulator = 0;
                    smoothScrollBy(rotation * Ui.s(106));
                } else {
                    wheelAccumulator += rotation;
                    if (Math.abs(wheelAccumulator) >= 0.9) {
                        int delta = wheelAccumulator > 0 ? 1 : -1;
                        wheelAccumulator = 0;
                        turnPage(delta);
                    }
                }
                e.consume();
            }
        };
        addMouseListener(adapter);
        addMouseMotionListener(adapter);
        addMouseWheelListener(adapter);
    }

    // ------------------------------------------------------------------
    // Initialization, reflow and persistence
    // ------------------------------------------------------------------

    private void tryInitialize() {
        if (disposed || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        if (layout == null && activeBuilds == 0) {
            requestReflow(true);
        }
        idleTimer.setInitialDelay(2400);
        idleTimer.restart();
        if (isShowing()) {
            requestFocusInWindow();
        }
    }

    private int effectiveAnchorForRebuild() {
        if (layout == null) {
            return initialAnchor;
        }
        return currentAnchorOffset();
    }

    /**
     * Marks the layout stale and starts a rebuild. Urgent requests (window or font changes) may
     * supersede a build that is still running so the user never waits for an outdated layout.
     */
    private void requestReflow(boolean urgent) {
        if (disposed) {
            return;
        }
        layoutStale = true;
        if (activeBuilds > 0) {
            pendingReflow = true;
            if (urgent && activeBuilds < 2) {
                startBuild();
            }
            return;
        }
        startBuild();
    }

    private void startBuild() {
        if (disposed || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        pendingReflow = false;
        layoutStale = false;
        computeMetrics();
        final AppSettings s = ctx.settings();
        final int fontSize = Math.max(6, Math.round(s.getFontSize() * Ui.scale()));
        final String family = Ui.resolveReadingFamily(s.getFontFamily());
        final LayoutStyle style = new LayoutStyle(family, Ui.serifFamily(), fontSize, s.getLineHeight());
        final int requested = effectiveAnchorForRebuild();
        final int clamped = Math.max(0, Math.min(Math.max(0, book.getEndOffset() - 1), requested));
        final double width = contentW;
        final double height = contentH;
        final int sizeW = getWidth();
        final int sizeH = getHeight();
        final long generation = ++reflowGeneration;
        activeBuilds++;
        reflowing = true;
        AppLog.info("Reflow start gen=" + generation + " size=" + sizeW + "x" + sizeH
                + " column=" + Math.round(width) + "x" + Math.round(height)
                + " font=" + fontSize + " anchor=" + clamped);
        if (!maskTimer.isRunning()) {
            maskTimer.start();
        }
        repaint();
        new SwingWorker<LayoutSet, Void>() {
            @Override
            protected LayoutSet doInBackground() {
                return LayoutEngine.build(book, style, width, height, clamped,
                        () -> disposed || generation != reflowGeneration);
            }

            @Override
            protected void done() {
                activeBuilds = Math.max(0, activeBuilds - 1);
                if (disposed) {
                    return;
                }
                LayoutSet result = null;
                try {
                    result = get();
                } catch (Exception e) {
                    AppLog.error("Reflow failed for " + record.getTitle(), e);
                }
                if (generation == reflowGeneration && result != null) {
                    applyLayout(result, sizeW, sizeH);
                }
                boolean stale = pendingReflow || layoutStale || sizeW != getWidth() || sizeH != getHeight();
                reflowing = activeBuilds > 0;
                if (!reflowing) {
                    maskTimer.stop();
                }
                if (stale) {
                    requestReflow(true);
                } else {
                    repaint();
                }
            }
        }.execute();
    }

    private void applyLayout(LayoutSet result, int sizeW, int sizeH) {
        finishTurnImmediately();
        stopSmoothTimer();
        layout = result;
        layoutW = sizeW;
        layoutH = sizeH;
        anchorOffset = layout.getRequestedAnchor();
        mode = ctx.settings().getPageTurnMode();
        wheelAccumulator = 0;
        if (mode == PageTurnMode.PAGED) {
            currentPage = layout.getPaged().pageForAnchor(anchorOffset);
            scrollY = targetScrollY = 0;
        } else {
            currentPage = 0;
            scrollY = targetScrollY = scrollForAnchor(anchorOffset);
        }
        updateControlRects();
        AppLog.info("Reflow applied pages=" + layout.getPaged().getPageCount() + " page=" + (currentPage + 1)
                + " anchor=" + anchorOffset);
        repaint();
    }

    /** Switches between paged and smooth mode without paying for a full rebuild. */
    private void applyModeChange() {
        if (layout == null) {
            return;
        }
        int anchor = currentAnchorOffset();
        finishTurnImmediately();
        stopSmoothTimer();
        mode = ctx.settings().getPageTurnMode();
        wheelAccumulator = 0;
        if (mode == PageTurnMode.PAGED) {
            currentPage = layout.getPaged().pageForAnchor(anchor);
            scrollY = targetScrollY = 0;
        } else {
            currentPage = 0;
            scrollY = targetScrollY = scrollForAnchor(anchor);
        }
        repaint();
    }

    private void computeMetrics() {
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());
        boolean tiny = h < Ui.s(280) || w < Ui.s(460);
        footerH = tiny ? Ui.s(24) : Ui.s(38);
        double top = tiny ? Ui.s(24) : Ui.s(44);
        double side = Math.max(Ui.s(22), Math.min(Ui.s(150), Math.round(w * 0.086)));
        contentX = Math.round(side);
        contentY = Math.round(top);
        contentW = Math.max(96.0, w - side * 2.0);
        contentH = Math.max(96.0, h - top - footerH - Ui.s(tiny ? 6 : 14));
    }

    private int currentAnchorOffset() {
        if (layout == null) {
            return anchorOffset;
        }
        if (mode == PageTurnMode.PAGED) {
            int page = turning && animToPage >= 0 ? animToPage : currentPage;
            return layout.getPaged().firstOffset(page);
        }
        ContinuousLayout flow = layout.getContinuous();
        int idx = flow.firstVisibleIndex(scrollY);
        if (idx < 0) {
            return anchorOffset;
        }
        return layout.getAtoms().get(idx).offsetStart;
    }

    private double scrollForAnchor(int anchor) {
        ContinuousLayout flow = layout.getContinuous();
        int idx = layout.atomIndexForOffset(anchor);
        if (idx < 0) {
            return 0.0;
        }
        return clamp(flow.topOf(idx), 0.0, flow.maxScrollY());
    }

    /** Returns the zero-based chapter index currently visible at the top of the viewport. */
    public int currentChapterIndex() {
        if (book == null || book.getChapters().isEmpty()) {
            return 0;
        }
        int offset = currentAnchorOffset();
        if (layout != null) {
            int idx = layout.chapterIndexForOffset(offset);
            return Math.max(0, Math.min(book.getChapters().size() - 1, idx));
        }
        List<com.moyue.reader.model.Chapter> chapters = book.getChapters();
        int best = 0;
        for (int i = 0; i < chapters.size(); i++) {
            if (chapters.get(i).getTitleOffset() <= offset) {
                best = i;
            } else {
                break;
            }
        }
        return best;
    }

    /** Jumps directly to the beginning of a chapter without triggering a full-book reflow. */
    public void jumpToChapter(int chapterIndex) {
        if (disposed || book == null || book.getChapters().isEmpty()) {
            return;
        }
        int idx = Math.max(0, Math.min(book.getChapters().size() - 1, chapterIndex));
        int titleOffset = book.getChapters().get(idx).getTitleOffset();
        if (layout == null) {
            initialAnchor = titleOffset;
            anchorOffset = titleOffset;
            requestReflow(true);
            return;
        }
        finishTurnImmediately();
        stopSmoothTimer();
        wheelAccumulator = 0;
        int targetOffset = layout.chapterStartOffset(idx);
        if (targetOffset == 0 && idx > 0) {
            targetOffset = titleOffset;
        }
        if (mode == PageTurnMode.PAGED) {
            currentPage = layout.getPaged().pageForAnchor(targetOffset);
            scrollY = targetScrollY = 0;
        } else {
            scrollY = targetScrollY = scrollForAnchor(targetOffset);
        }
        anchorOffset = targetOffset;
        persistProgress();
        repaint();
        AppLog.info("Jumped to chapter index=" + idx + " title=" + book.getChapters().get(idx).getTitle()
                + " offset=" + targetOffset);
    }

    /** Called when a settings change arrives. */
    public void onSettingsChanged(Set<SettingsTag> tags) {
        if (disposed) {
            return;
        }
        if (tags.contains(SettingsTag.TYPOGRAPHY)) {
            requestReflow(true);
        } else if (tags.contains(SettingsTag.PAGE_MODE)) {
            applyModeChange();
        } else if (tags.contains(SettingsTag.APPEARANCE) || tags.contains(SettingsTag.READING_INFO)) {
            repaint();
        }
    }

    public void flushProgress() {
        persistProgress();
    }

    public void dispose() {
        disposed = true;
        if (clockTimer != null) {
            clockTimer.stop();
        }
        if (idleTimer != null) {
            idleTimer.stop();
        }
        if (controlsTimer != null) {
            controlsTimer.stop();
        }
        if (reflowTimer != null) {
            reflowTimer.stop();
        }
        if (maskTimer != null) {
            maskTimer.stop();
        }
        if (turnTimer != null) {
            turnTimer.stop();
        }
        if (smoothTimer != null) {
            smoothTimer.stop();
        }
    }

    private void persistProgress() {
        if (layout == null || book == null) {
            return;
        }
        int offset = currentAnchorOffset();
        int chapterIndex = Math.max(0, Math.min(book.getChapters().size() - 1, layout.chapterIndexForOffset(offset)));
        String chapterTitle = book.getChapters().isEmpty() ? "" : book.getChapters().get(chapterIndex).getTitle();
        double percent = Math.max(0.0, Math.min(1.0, offset / (double) Math.max(1, book.getEndOffset() - 1)));
        ProgressEntry entry = new ProgressEntry(offset, chapterIndex, chapterTitle, percent, readingSeconds,
                System.currentTimeMillis());
        ctx.saveProgress(record.getId(), entry);
        anchorOffset = offset;
    }

    private void onClockTick() {
        if (disposed || !isShowing() || layout == null) {
            return;
        }
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null && window.isShowing() && window.isActive()) {
            readingSeconds++;
            if (readingSeconds % 15 == 0) {
                persistProgress();
            }
            int h = getHeight();
            int w = getWidth();
            repaint(0, Math.max(0, h - Ui.s(46)), w, Ui.s(48));
        }
    }

    // ------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------

    private boolean canTurn(int delta) {
        if (layout == null) {
            return false;
        }
        if (mode == PageTurnMode.PAGED) {
            int target = currentPage + delta;
            return target >= 0 && target < layout.getPaged().getPageCount();
        }
        double max = layout.getContinuous().maxScrollY();
        double target = clamp(targetScrollY + delta * contentH * 0.88, 0.0, max);
        return Math.abs(target - targetScrollY) > 0.5;
    }

    public void turnPage(int delta) {
        if (disposed || layout == null || delta == 0 || reflowing) {
            return;
        }
        revealControls(true);
        if (mode == PageTurnMode.SMOOTH) {
            smoothScrollBy(delta * contentH * 0.88);
            return;
        }
        finishTurnImmediately();
        int pageCount = layout.getPaged().getPageCount();
        int target = Math.max(0, Math.min(pageCount - 1, currentPage + delta));
        if (target == currentPage) {
            return;
        }
        int from = currentPage;
        currentPage = target;
        persistProgress();
        if (Math.abs(delta) != 1) {
            repaint();
            return;
        }
        animFromPage = from;
        animToPage = target;
        animProgress = 0f;
        turning = true;
        turnStartNanos = System.nanoTime();
        if (turnTimer == null) {
            turnTimer = new Timer(15, e -> tickTurn());
        }
        turnTimer.start();
    }

    private void tickTurn() {
        if (!turning) {
            turnTimer.stop();
            return;
        }
        float p = (System.nanoTime() - turnStartNanos) / (TURN_MS * 1_000_000f);
        if (p >= 1f) {
            finishTurnImmediately();
            return;
        }
        animProgress = p;
        repaint();
    }

    private void finishTurnImmediately() {
        if (turnTimer != null) {
            turnTimer.stop();
        }
        turning = false;
        animProgress = 0f;
        animFromPage = -1;
        animToPage = -1;
    }

    private void smoothScrollBy(double delta) {
        if (layout == null || reflowing) {
            return;
        }
        double max = layout.getContinuous().maxScrollY();
        targetScrollY = clamp(targetScrollY + delta, 0.0, max);
        if (smoothTimer == null) {
            smoothTimer = new Timer(16, e -> tickSmooth());
        }
        if (!smoothTimer.isRunning()) {
            smoothTimer.start();
        }
        repaint();
    }

    private void tickSmooth() {
        if (disposed || layout == null) {
            stopSmoothTimer();
            return;
        }
        double diff = targetScrollY - scrollY;
        if (Math.abs(diff) < 0.35) {
            scrollY = targetScrollY;
            stopSmoothTimer();
            persistProgress();
            repaint();
            return;
        }
        scrollY += diff * 0.21;
        repaint();
    }

    private void stopSmoothTimer() {
        if (smoothTimer != null) {
            smoothTimer.stop();
        }
    }

    /** Called by keyboard navigation in ReaderPanel. */
    public void keyScroll(double delta) {
        if (layout == null || reflowing) {
            return;
        }
        revealControls(true);
        if (mode == PageTurnMode.SMOOTH) {
            smoothScrollBy(delta);
        } else {
            turnPage(delta > 0 ? 1 : -1);
        }
    }

    // ------------------------------------------------------------------
    // Overlay controls
    // ------------------------------------------------------------------

    private void updateControlRects() {
        int w = getWidth();
        int btn = Ui.s(40);
        int top = Ui.s(10);
        backRect.setBounds(Ui.s(18), top, btn, btn);
        tocRect.setBounds(Ui.s(18) + btn + Ui.s(8), top, btn, btn);
        settingsRect.setBounds(Math.max(0, w - Ui.s(18) - btn), top, btn, btn);
        int arrow = Ui.s(46);
        int cy = (int) Math.round(contentY + contentH / 2.0 - arrow / 2.0);
        prevRect.setBounds(Ui.s(12), cy, arrow, arrow);
        nextRect.setBounds(Math.max(0, w - Ui.s(12) - arrow), cy, arrow, arrow);
    }

    private void revealControls(boolean restartIdle) {
        if (controlsLocked) {
            controlsTarget = 1f;
            controlsAlpha = Math.max(controlsAlpha, 0.99f);
            return;
        }
        controlsTarget = 1f;
        startControlsAnimation();
        if (restartIdle) {
            idleTimer.setInitialDelay(2400);
            idleTimer.restart();
        }
    }

    private void hideControls() {
        if (controlsLocked) {
            return;
        }
        controlsTarget = 0f;
        hoverControl = HOVER_NONE;
        setCursor(Cursor.getDefaultCursor());
        startControlsAnimation();
    }

    private void startControlsAnimation() {
        if (controlsTimer == null) {
            controlsTimer = new Timer(16, e -> {
                controlsAlpha += (controlsTarget - controlsAlpha) * 0.17f;
                if (Math.abs(controlsTarget - controlsAlpha) < 0.012f) {
                    controlsAlpha = controlsTarget;
                    controlsTimer.stop();
                }
                repaint();
            });
        }
        if (!controlsTimer.isRunning()) {
            controlsTimer.start();
        }
    }

    public void setControlsLocked(boolean locked) {
        this.controlsLocked = locked;
        if (locked) {
            idleTimer.stop();
            controlsTarget = 1f;
            startControlsAnimation();
        } else {
            idleTimer.setInitialDelay(1700);
            idleTimer.restart();
        }
        repaint();
    }

    public void onWindowActivated(boolean active) {
        if (disposed) {
            return;
        }
        if (!active) {
            idleTimer.stop();
            if (!controlsLocked) {
                controlsTarget = 0f;
                hoverControl = HOVER_NONE;
                startControlsAnimation();
            }
        } else {
            revealControls(true);
        }
    }

    private void updateHover(int x, int y) {
        int newHover = HOVER_NONE;
        if (controlsAlpha > 0.3f) {
            if (backRect.contains(x, y)) {
                newHover = HOVER_BACK;
            } else if (tocRect.contains(x, y)) {
                newHover = HOVER_TOC;
            } else if (settingsRect.contains(x, y)) {
                newHover = HOVER_SETTINGS;
            } else if (!controlsLocked && prevRect.contains(x, y) && canTurn(-1)) {
                newHover = HOVER_PREV;
            } else if (!controlsLocked && nextRect.contains(x, y) && canTurn(1)) {
                newHover = HOVER_NEXT;
            }
        }
        if (newHover != hoverControl) {
            hoverControl = newHover;
            repaint();
        }
        setCursor(hoverControl != HOVER_NONE ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
    }

    private void handleControl(int control) {
        if (control == HOVER_BACK) {
            host.goBackToShelf();
        } else if (control == HOVER_TOC) {
            host.toggleTocDrawer();
        } else if (control == HOVER_SETTINGS) {
            host.toggleSettingsDrawer();
        } else if (control == HOVER_PREV) {
            turnPage(-1);
        } else if (control == HOVER_NEXT) {
            turnPage(1);
        }
    }

    public void requestCanvasFocus() {
        requestFocusInWindow();
    }

    // ------------------------------------------------------------------
    // Painting
    // ------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            Ui.enableQuality(g);
            int w = getWidth();
            int h = getHeight();
            AppSettings s = ctx.settings();
            String bgHex = s.getBackgroundColor();
            String inkHex = s.getTextColor();
            if (!java.util.Objects.equals(bgHex, cachedBgHex) || !java.util.Objects.equals(inkHex, cachedInkHex)) {
                cachedBgHex = bgHex;
                cachedInkHex = inkHex;
                cachedBgColor = ThemeUtil.parse(bgHex, Color.WHITE);
                cachedInkColor = ThemeUtil.parse(inkHex, Ui.INK);
                cachedAccentColor = ThemeUtil.luminance(cachedBgColor) < 0.36
                        ? Ui.mix(cachedInkColor, cachedBgColor, 0.30) : Ui.ACCENT;
            }
            Color bg = cachedBgColor;
            Color ink = cachedInkColor;
            Color accent = cachedAccentColor;
            g.setColor(bg);
            g.fillRect(0, 0, w, h);

            if (!reflowing && layout != null && (layoutW != w || layoutH != h)) {
                requestReflow(true);
            }

            if (layout == null) {
                paintReflowMask(g, bg, ink, accent);
                return;
            }
            paintContent(g, bg, ink, accent);
            paintFooter(g, bg, ink, accent);
            paintControls(g, bg, ink, accent);
            if (reflowing) {
                paintReflowMask(g, bg, ink, accent);
            }
        } finally {
            g.dispose();
        }
    }

    /** Translucent veil shown while a reflow is running; input is ignored until it clears. */
    private void paintReflowMask(Graphics2D g, Color bg, Color ink, Color accent) {
        int w = getWidth();
        int h = getHeight();
        g.setColor(Ui.alpha(bg, 0.74));
        g.fillRect(0, 0, w, h);

        String text = "正在重新排版…";
        Font font = Ui.font(12.5f, Font.PLAIN);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int tw = fm.stringWidth(text);
        int bw = Math.min(w - Ui.s(8), tw + Ui.s(54));
        int bh = Ui.s(34);
        int bx = Math.max(Ui.s(4), (w - bw) / 2);
        int by = Math.max(Ui.s(4), (h - bh) / 2);
        Color pill = Ui.mix(bg, ink, 0.06);
        g.setColor(Ui.alpha(pill, 0.96));
        g.fill(new RoundRectangle2D.Double(bx, by, bw, bh, bh, bh));
        g.setColor(Ui.alpha(ink, 0.10));
        g.draw(new RoundRectangle2D.Double(bx + 0.5, by + 0.5, bw - 1, bh - 1, bh, bh));

        int r = Ui.s(8);
        double cx = bx + Ui.s(20);
        double cy = by + bh / 2.0;
        g.setStroke(new BasicStroke(Ui.sf(2f)));
        g.setColor(Ui.alpha(ink, 0.15));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(Ui.alpha(accent, 0.95));
        g.draw(new java.awt.geom.Arc2D.Double(cx - r, cy - r, r * 2, r * 2, maskPhase, 90,
                java.awt.geom.Arc2D.OPEN));
        g.setColor(Ui.alpha(ink, 0.72));
        g.drawString(text, bx + Ui.s(38), by + (bh - fm.getHeight()) / 2 + fm.getAscent());
    }

    private void paintContent(Graphics2D g, Color bg, Color ink, Color accent) {
        int w = getWidth();
        int h = getHeight();
        int cx = (int) Math.round(contentX);
        int cy = (int) Math.round(contentY);
        int cw = (int) Math.round(contentW);
        int ch = (int) Math.round(contentH);
        Shape oldClip = g.getClip();
        g.clipRect(cx, cy, cw, ch);
        if (mode == PageTurnMode.PAGED) {
            if (turning && animFromPage >= 0 && animToPage >= 0) {
                float p = easeInOutCubic(Math.max(0f, Math.min(1f, animProgress)));
                int dir = animToPage >= animFromPage ? 1 : -1;
                double oldX = -dir * p * cw;
                double newX = dir * (1f - p) * cw;
                paintPage(g, animFromPage, oldX, ink, bg, accent);
                // Soft shade on the outgoing page.
                g.setColor(new Color(0, 0, 0, (int) (16 * p)));
                g.fillRect(cx, cy, cw, ch);
                paintPage(g, animToPage, newX, ink, bg, accent);
                // Shadow along the leading edge of the incoming page.
                int edgeX = (int) Math.round(cx + newX);
                if (dir > 0) {
                    int shadowW = Ui.s(30);
                    int x0 = Math.max(cx, edgeX);
                    if (x0 < cx + cw) {
                        g.setPaint(new GradientPaint(x0, 0, new Color(0, 0, 0, 38), Math.min(cx + cw, x0 + shadowW), 0,
                                new Color(0, 0, 0, 0)));
                        g.fillRect(x0, cy, Math.min(shadowW, cx + cw - x0), ch);
                    }
                } else {
                    int shadowW = Ui.s(30);
                    int x1 = Math.min(cx + cw, edgeX + cw);
                    if (x1 > cx) {
                        int x0 = Math.max(cx, x1 - shadowW);
                        g.setPaint(new GradientPaint(x0, 0, new Color(0, 0, 0, 0), x1, 0, new Color(0, 0, 0, 38)));
                        g.fillRect(x0, cy, x1 - x0, ch);
                    }
                }
            } else {
                paintPage(g, currentPage, 0, ink, bg, accent);
            }
        } else {
            ContinuousLayout flow = layout.getContinuous();
            List<LayoutAtom> atoms = layout.getAtoms();
            int start = flow.firstVisibleIndex(scrollY);
            for (int i = Math.max(0, start); i < atoms.size(); i++) {
                LayoutAtom atom = atoms.get(i);
                double y = contentY + atom.flowY - scrollY;
                if (y > contentY + contentH + 40) {
                    break;
                }
                AtomPainter.paintAtom(g, atom, contentX, y, ink, bg, accent, 1f);
            }
            // Gentle fades at the clipped top and bottom edges.
            int fadeTop = Ui.s(14);
            g.setPaint(new GradientPaint(0, cy, bg, 0, cy + fadeTop, Ui.alpha(bg, 0.0)));
            g.fillRect(cx, cy, cw, fadeTop);
            int fadeBottom = Ui.s(22);
            g.setPaint(new GradientPaint(0, cy + ch - fadeBottom, Ui.alpha(bg, 0.0), 0, cy + ch, bg));
            g.fillRect(cx, cy + ch - fadeBottom, cw, fadeBottom);
        }
        g.setClip(oldClip);
    }

    private void paintPage(Graphics2D g, int pageIndex, double xOffset, Color ink, Color bg, Color accent) {
        PagedLayout paged = layout.getPaged();
        PagedLayout.Page page = paged.getPage(pageIndex);
        double x0 = contentX + xOffset;
        for (PagedLayout.Placed placed : page.getItems()) {
            AtomPainter.paintAtom(g, placed.atom, x0, contentY + placed.y, ink, bg, accent, 1f);
        }
    }

    private static float easeInOutCubic(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    private void paintFooter(Graphics2D g, Color bg, Color ink, Color accent) {
        int w = getWidth();
        int h = getHeight();
        int footerHeight = (int) Math.round(footerH);
        int footerTop = h - footerHeight;
        int cx = (int) Math.round(contentX);
        int cw = (int) Math.round(contentW);

        double progress;
        int pageNumber;
        int pageCount;
        if (mode == PageTurnMode.PAGED) {
            pageCount = layout.getPaged().getPageCount();
            pageNumber = Math.max(1, Math.min(pageCount, currentPage + 1));
            progress = pageCount <= 1 ? 1.0 : pageNumber / (double) pageCount;
        } else {
            ContinuousLayout flow = layout.getContinuous();
            pageCount = flow.getPageCount();
            pageNumber = flow.pageForScroll(scrollY);
            progress = flow.maxScrollY() <= 0.5 ? 1.0 : Math.max(0.0, Math.min(1.0, scrollY / flow.maxScrollY()));
        }

        // Hairline reading progress above the info row.
        int trackY = footerTop + Ui.s(1);
        int trackH = Ui.s(2);
        g.setColor(Ui.alpha(ink, 0.09));
        g.fillRoundRect(cx, trackY, cw, trackH, trackH, trackH);
        g.setColor(Ui.alpha(accent, 0.55));
        g.fillRoundRect(cx, trackY, Math.max(trackH, (int) Math.round(cw * progress)), trackH, trackH, trackH);
        g.setColor(Ui.alpha(accent, 0.70));
        int dot = Ui.s(5);
        int px = cx + (int) Math.round(cw * progress);
        g.fillOval(px - dot / 2, trackY + trackH / 2 - dot / 2, dot, dot);

        AppSettings s = ctx.settings();
        String text = "第 " + pageNumber + " / " + Math.max(1, pageCount) + " 页";
        if (s.isShowReadingTime()) {
            text += "   ·   已阅读 " + formatReadingTime(readingSeconds);
        }
        Font font = Ui.font(footerHeight < Ui.s(30) ? 10.5f : 12.2f, Font.PLAIN);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        g.setColor(Ui.alpha(ink, 0.58));
        int baseline = footerTop + (footerHeight - fm.getHeight()) / 2 + fm.getAscent() + Ui.s(2);
        g.drawString(Ui.ellipsize(text, fm, Math.max(Ui.s(40), w - Ui.s(12))),
                (w - Math.min(fm.stringWidth(text), Math.max(Ui.s(40), w - Ui.s(12)))) / 2, baseline);
    }

    static String formatReadingTime(long seconds) {
        long s = Math.max(0, seconds);
        long hours = s / 3600;
        long minutes = (s % 3600) / 60;
        long secs = s % 60;
        if (hours > 0) {
            return String.format(Locale.ROOT, "%d 小时 %02d 分", hours, minutes);
        }
        if (minutes > 0) {
            return String.format(Locale.ROOT, "%d 分 %02d 秒", minutes, secs);
        }
        return secs + " 秒";
    }

    private void paintControls(Graphics2D g, Color bg, Color ink, Color accent) {
        float alpha = Math.max(0f, Math.min(1f, controlsAlpha));
        if (alpha <= 0.012f) {
            return;
        }
        int w = getWidth();
        int h = getHeight();

        // Top centre book title
        if (w >= Ui.s(380)) {
            String title = book.getTitle() == null ? "" : book.getTitle();
            Font titleFont = Ui.font(12f, Font.PLAIN);
            g.setFont(titleFont);
            FontMetrics tfm = g.getFontMetrics();
            int maxTitleW = Math.max(Ui.s(60), w - Ui.s(260));
            String shown = Ui.ellipsize(title, tfm, maxTitleW);
            int titleY = Ui.s(10) + Ui.s(20) + (tfm.getAscent() - tfm.getDescent()) / 2;
            g.setColor(Ui.alpha(ink, 0.40 * alpha));
            g.drawString(shown, (w - tfm.stringWidth(shown)) / 2, titleY);
        }

        paintCircleButton(g, backRect, "back", HOVER_BACK, alpha, bg, ink);
        paintCircleButton(g, tocRect, "list", HOVER_TOC, alpha, bg, ink);
        paintCircleButton(g, settingsRect, "settings", HOVER_SETTINGS, alpha, bg, ink);
        paintArrowButton(g, prevRect, "chevronLeft", HOVER_PREV, -1, alpha, bg, ink);
        paintArrowButton(g, nextRect, "chevronRight", HOVER_NEXT, 1, alpha, bg, ink);

        // Contextual tooltip near the hovered control
        if (hoverControl != HOVER_NONE && alpha > 0.55f) {
            String tip;
            Rectangle anchor;
            if (hoverControl == HOVER_BACK) {
                tip = "返回书架  Esc";
                anchor = backRect;
            } else if (hoverControl == HOVER_TOC) {
                tip = "章节目录  T";
                anchor = tocRect;
            } else if (hoverControl == HOVER_SETTINGS) {
                tip = "阅读设置";
                anchor = settingsRect;
            } else if (hoverControl == HOVER_PREV) {
                tip = "上一页";
                anchor = prevRect;
            } else {
                tip = "下一页";
                anchor = nextRect;
            }
            paintTooltip(g, tip, anchor, alpha, bg, w, h);
        }
    }

    private void paintCircleButton(Graphics2D g, Rectangle rect, String icon, int hoverId, float alpha,
                                   Color bg, Color ink) {
        boolean hover = hoverControl == hoverId;
        Color fill = Ui.mix(bg, ink, hover ? 0.13 : 0.055);
        g.setColor(Ui.alpha(fill, (hover ? 0.95 : 0.80) * alpha));
        g.fill(new Ellipse2D.Double(rect.x, rect.y, rect.width, rect.height));
        g.setColor(Ui.alpha(ink, (hover ? 0.12 : 0.06) * alpha));
        g.setStroke(new BasicStroke(Ui.sf(1f)));
        g.draw(new Ellipse2D.Double(rect.x + 0.5, rect.y + 0.5, rect.width - 1, rect.height - 1));
        double iconSize = Ui.s(18);
        Icons.paint(g, icon, rect.x + (rect.width - iconSize) / 2.0, rect.y + (rect.height - iconSize) / 2.0,
                iconSize, Ui.alpha(ink, (hover ? 0.95 : 0.72) * alpha), 1.85f);
    }

    private void paintArrowButton(Graphics2D g, Rectangle rect, String icon, int hoverId, int delta, float alpha,
                                  Color bg, Color ink) {
        boolean enabled = canTurn(delta);
        boolean hover = enabled && hoverControl == hoverId;
        Color fill = Ui.mix(bg, ink, hover ? 0.11 : 0.045);
        double fillAlpha = (hover ? 0.90 : 0.52) * alpha;
        if (!enabled) {
            fillAlpha *= 0.40;
        }
        g.setColor(Ui.alpha(fill, fillAlpha));
        g.fill(new Ellipse2D.Double(rect.x, rect.y, rect.width, rect.height));
        g.setColor(Ui.alpha(ink, (hover ? 0.10 : 0.045) * alpha * (enabled ? 1.0 : 0.5)));
        g.setStroke(new BasicStroke(Ui.sf(1f)));
        g.draw(new Ellipse2D.Double(rect.x + 0.5, rect.y + 0.5, rect.width - 1, rect.height - 1));
        double iconSize = Ui.s(20);
        double iconAlpha = (enabled ? (hover ? 0.95 : 0.68) : 0.20) * alpha;
        Icons.paint(g, icon, rect.x + (rect.width - iconSize) / 2.0, rect.y + (rect.height - iconSize) / 2.0,
                iconSize, Ui.alpha(ink, iconAlpha), 1.9f);
    }

    private void paintTooltip(Graphics2D g, String text, Rectangle anchor, float alpha, Color bg, int w, int h) {
        Font font = Ui.font(11.2f, Font.PLAIN);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        int tw = fm.stringWidth(text);
        int bw = tw + Ui.s(18);
        int bh = Ui.s(26);
        int bx = anchor.x + anchor.width / 2 - bw / 2;
        int by = anchor.y + anchor.height + Ui.s(8);
        if (by + bh > h - Ui.s(46)) {
            by = anchor.y - bh - Ui.s(8);
        }
        bx = Math.max(Ui.s(8), Math.min(w - bw - Ui.s(8), bx));
        Color tipBg = Ui.mix(bg, Ui.INK, 0.88);
        g.setColor(Ui.alpha(tipBg, 0.94 * alpha));
        g.fillRoundRect(bx, by, bw, bh, bh, bh);
        Color tipFg = bg;
        g.setColor(Ui.alpha(tipFg, 0.96 * alpha));
        g.drawString(text, bx + (bw - tw) / 2, by + (bh - fm.getHeight()) / 2 + fm.getAscent());
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public boolean isReflowing() {
        return reflowing;
    }

    public String debugState() {
        if (layout == null) {
            return "uninitialized";
        }
        if (mode == PageTurnMode.PAGED) {
            return "PAGED page=" + (currentPage + 1) + "/" + layout.getPaged().getPageCount() + " anchor=" + currentAnchorOffset();
        }
        return "SMOOTH scroll=" + Math.round(scrollY) + " anchor=" + currentAnchorOffset();
    }
}
