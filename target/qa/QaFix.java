import com.moyue.reader.AppContext;
import com.moyue.reader.core.AppPaths;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.SettingsTag;
import com.moyue.reader.ui.ChapterPopup;
import com.moyue.reader.ui.MainFrame;
import com.moyue.reader.ui.ReadingCanvas;
import com.moyue.reader.ui.ReaderPanel;
import com.moyue.reader.ui.Ui;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumSet;

/** QA for: drawer must not reflow on open, reflow uses final width, chapter search stays clean. */
public class QaFix {
    static MainFrame frame;
    static Robot robot;
    static AppContext ctx;

    static void edt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static void shot(String name) throws Exception {
        edt(() -> { });
        Rectangle b = frame.getBounds();
        BufferedImage img = robot.createScreenCapture(b);
        ImageIO.write(img, "png", new File("target/qa/" + name));
        System.out.println("SHOT " + name + " frame=" + b);
    }

    static ReaderPanel reader() throws Exception {
        Field f = MainFrame.class.getDeclaredField("reader");
        f.setAccessible(true);
        return (ReaderPanel) f.get(frame);
    }

    static ReadingCanvas canvas() throws Exception {
        ReaderPanel panel = reader();
        return panel == null ? null : panel.getCanvas();
    }

    static void waitReflow() throws Exception {
        long deadline = System.currentTimeMillis() + 40000;
        while (System.currentTimeMillis() < deadline) {
            ReadingCanvas canvas = canvas();
            if (canvas != null && !canvas.isReflowing()) {
                Thread.sleep(160);
                if (!canvas.isReflowing()) {
                    return;
                }
            }
            Thread.sleep(120);
        }
        System.out.println("WARN reflow did not settle");
    }

    static void click(int x, int y, int mask) throws Exception {
        robot.mouseMove(x, y);
        Thread.sleep(120);
        robot.mousePress(mask);
        Thread.sleep(40);
        robot.mouseRelease(mask);
    }

    static void type(String text) throws Exception {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int code = KeyEvent.getExtendedKeyCodeForChar(ch);
            boolean shift = Character.isUpperCase(ch) || "!@#$%^&*()".indexOf(ch) >= 0;
            if (shift) {
                robot.keyPress(KeyEvent.VK_SHIFT);
            }
            robot.keyPress(code);
            robot.keyRelease(code);
            if (shift) {
                robot.keyRelease(KeyEvent.VK_SHIFT);
            }
            Thread.sleep(60);
        }
    }

    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            System.out.println("UNCAUGHT in " + t.getName() + ": " + e);
            e.printStackTrace(System.out);
        });
        Path home = Paths.get(args[0]);
        File sample = new File(args[1]);
        Files.createDirectories(home);
        robot = new Robot();
        robot.setAutoDelay(25);
        Ui.install();
        ctx = new AppContext(new AppPaths(home));
        edt(() -> {
            frame = new MainFrame(ctx);
            frame.initialize();
            frame.setAlwaysOnTop(true);
            frame.toFront();
        });
        Thread.sleep(1000);
        edt(() -> frame.importFiles(java.util.Arrays.asList(new File[]{sample})));
        long deadline = System.currentTimeMillis() + 25000;
        while (ctx.books().isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(300);
        }
        Thread.sleep(800);
        final BookRecord record = ctx.books().get(0);

        edt(() -> frame.openBook(record, -1));
        Thread.sleep(1200);
        waitReflow();
        Thread.sleep(500);

        // ---- 1. Opening the drawer must NOT reflow -------------------------------------------
        final ReaderPanel panel = reader();
        final ReadingCanvas cv = canvas();
        final String before = cv.debugState();
        final int widthBefore = cv.getWidth();
        edt(panel::openDrawer);
        boolean reflowedOnOpen = false;
        for (int i = 0; i < 30; i++) {
            Thread.sleep(50);
            if (cv.isReflowing()) {
                reflowedOnOpen = true;
            }
        }
        Thread.sleep(500);
        java.lang.reflect.Field df = ReaderPanel.class.getDeclaredField("drawer");
        df.setAccessible(true);
        java.lang.reflect.Field cf = ReaderPanel.class.getDeclaredField("drawerCurrentWidth");
        cf.setAccessible(true);
        java.awt.Component drawerComp = (java.awt.Component) df.get(panel);
        System.out.println("DEBUG drawerBounds=" + drawerComp.getBounds() + " visible=" + drawerComp.isVisible()
                + " showing=" + drawerComp.isShowing() + " curW=" + cf.get(panel)
                + " drawerParent=" + drawerComp.getParent().getClass().getSimpleName());
        java.awt.Point dp = drawerComp.getLocationOnScreen();
        System.out.println("PROBE drawerScreen=" + dp + " frame=" + frame.getBounds()
                + " children=" + ((java.awt.Container) drawerComp).getComponentCount()
                + " child0=" + ((java.awt.Container) drawerComp).getComponent(0).getBounds()
                + " child1=" + ((java.awt.Container) drawerComp).getComponent(1).getBounds()
                + " parent=" + drawerComp.getParent().getClass().getSimpleName());
        try {
            BufferedImage probe = robot.createScreenCapture(new Rectangle(dp.x + 40, dp.y + 120, 120, 120));
            System.out.println("PROBE size=" + probe.getWidth() + "x" + probe.getHeight()
                    + " px=" + Integer.toHexString(probe.getRGB(60, 60)));
        } catch (Exception ex) {
            System.out.println("PROBE failed " + ex);
        }
        BufferedImage dshot = robot.createScreenCapture(new Rectangle(dp.x, dp.y, drawerComp.getWidth(), drawerComp.getHeight()));
        ImageIO.write(dshot, "png", new File("target/qa/fix-00-drawer-zoom.png"));
        System.out.println("CHECK drawer-open reflow=" + reflowedOnOpen
                + " canvasWidthBefore=" + widthBefore + " canvasWidthNow=" + cv.getWidth()
                + " stateBefore=" + before + " stateNow=" + cv.debugState());
        shot("fix-01-drawer-open.png");

        // ---- 2. Window resized while the drawer is open reflows at the FINAL width ------------
        final Object external = new Object();
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(1100);
            s.setWindowHeight(720);
        }));
        Thread.sleep(400);
        waitReflow();
        Thread.sleep(300);
        System.out.println("CHECK resized-with-drawer canvasWidth=" + cv.getWidth()
                + " drawerOpen=" + panel.isDrawerOpen() + " state=" + cv.debugState());
        shot("fix-02-resized-with-drawer.png");

        edt(panel::closeDrawer);
        Thread.sleep(900);
        System.out.println("CHECK after-close canvasWidth=" + cv.getWidth() + " state=" + cv.debugState());
        shot("fix-03-drawer-closed.png");

        // ---- 3. Drawer content layout ----------------------------------------------------------
        edt(panel::openDrawer);
        Thread.sleep(900);
        Rectangle fb = frame.getBounds();
        robot.mouseMove(fb.x + fb.width - 120, fb.y + fb.height / 2);
        for (int i = 0; i < 10; i++) {
            robot.mouseWheel(3);
            Thread.sleep(50);
        }
        Thread.sleep(500);
        shot("fix-04-drawer-scroll1.png");
        for (int i = 0; i < 14; i++) {
            robot.mouseWheel(3);
            Thread.sleep(50);
        }
        Thread.sleep(500);
        shot("fix-05-drawer-scroll2.png");
        for (int i = 0; i < 20; i++) {
            robot.mouseWheel(3);
            Thread.sleep(50);
        }
        Thread.sleep(500);
        shot("fix-06-drawer-scroll3.png");
        edt(panel::closeDrawer);
        Thread.sleep(800);

        // ---- 4. Chapter search typing ----------------------------------------------------------
        edt(frame::showShelf);
        Thread.sleep(900);
        final Component invoker = frame.getContentPane();
        final Rectangle sb = frame.getBounds();
        edt(() -> ChapterPopup.showFor(invoker, ctx, record, sb.x + 60, sb.y + 60, new ChapterPopup.Callback() {
            @Override
            public void openChapter(BookRecord book, int chapterIndex) {
                System.out.println("OPEN chapter " + chapterIndex);
            }

            @Override
            public void notifyMessage(String message, boolean error) {
                System.out.println("MSG " + message);
            }
        }));
        Thread.sleep(3000);
        int px = sb.x + 60;
        int py = sb.y + 60;
        click(px + 200, py + 73, InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(300);
        type("5");
        Thread.sleep(600);
        shot("fix-07-search-ascii.png");
        type("abc");
        Thread.sleep(600);
        shot("fix-08-search-typed.png");
        for (int i = 0; i < 6; i++) {
            robot.keyPress(KeyEvent.VK_BACK_SPACE);
            robot.keyRelease(KeyEvent.VK_BACK_SPACE);
            Thread.sleep(60);
        }
        Thread.sleep(500);
        shot("fix-09-search-cleared.png");
        robot.keyPress(KeyEvent.VK_ESCAPE);
        robot.keyRelease(KeyEvent.VK_ESCAPE);
        Thread.sleep(600);

        AppSettings saved = ctx.settings();
        System.out.println("SETTINGS window=" + saved.getWindowWidth() + "x" + saved.getWindowHeight());
        System.out.println("QAFIX DONE");
        edt(frame::shutdown);
    }
}
