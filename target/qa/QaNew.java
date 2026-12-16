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
import java.awt.Point;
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

/** QA for small windows, drawer reflow, reflow mask, chapter preview/search and index cache. */
public class QaNew {
    static MainFrame frame;
    static Robot robot;
    static AppContext ctx;

    static void edt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static void shot(String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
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
        shot("new-01-reading.png");

        // Drawer open, then change the window size from "settings" while the drawer is open.
        ReaderPanel panel = reader();
        edt(panel::openDrawer);
        Thread.sleep(900);
        shot("new-02-drawer.png");
        final Object external = new Object();
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(320);
            s.setWindowHeight(220);
        }));
        Thread.sleep(350);
        shot("new-03-tiny-mask.png");
        waitReflow();
        Thread.sleep(300);
        shot("new-04-tiny-reflowed.png");
        System.out.println("STATE tiny drawer=" + panel.isDrawerOpen() + " " + canvas().debugState());

        edt(panel::closeDrawer);
        Thread.sleep(900);
        waitReflow();
        Thread.sleep(300);
        shot("new-05-tiny-nodrawer.png");
        System.out.println("STATE tiny closed " + canvas().debugState());

        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(1360);
            s.setWindowHeight(860);
        }));
        Thread.sleep(400);
        waitReflow();
        shot("new-06-restored.png");
        System.out.println("STATE restored " + canvas().debugState());

        // Smallest font for sneaking a read.
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.TYPOGRAPHY), s -> s.setFontSize(9)));
        Thread.sleep(60);
        shot("new-07-font-mask.png");
        waitReflow();
        shot("new-08-font-9.png");
        System.out.println("STATE font9 " + canvas().debugState());
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.TYPOGRAPHY), s -> s.setFontSize(20)));
        waitReflow();

        // Chapter browser: cached index, hover preview and search.
        edt(frame::showShelf);
        Thread.sleep(900);
        final Component invoker = frame.getContentPane();
        final Rectangle fb = frame.getBounds();
        edt(() -> ChapterPopup.showFor(invoker, ctx, record, fb.x + 60, fb.y + 60, new ChapterPopup.Callback() {
            @Override
            public void openChapter(BookRecord book, int chapterIndex) {
                System.out.println("OPEN chapter " + chapterIndex);
            }

            @Override
            public void notifyMessage(String message, boolean error) {
                System.out.println("MSG " + message);
            }
        }));
        Thread.sleep(3500);
        int px = fb.x + 60;
        int py = fb.y + 60;
        robot.mouseMove(px + 110, py + 235);
        Thread.sleep(900);
        shot("new-09-chapter-hover.png");
        click(px + 200, py + 73, InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(250);
        robot.keyPress(KeyEvent.VK_5);
        robot.keyRelease(KeyEvent.VK_5);
        Thread.sleep(700);
        shot("new-10-chapter-search.png");
        robot.keyPress(KeyEvent.VK_ESCAPE);
        robot.keyRelease(KeyEvent.VK_ESCAPE);
        Thread.sleep(600);

        // Second open should hit the MD5 chapter index cache.
        edt(() -> ChapterPopup.showFor(invoker, ctx, record, fb.x + 80, fb.y + 80, new ChapterPopup.Callback() {
            @Override
            public void openChapter(BookRecord book, int chapterIndex) {
            }

            @Override
            public void notifyMessage(String message, boolean error) {
            }
        }));
        Thread.sleep(2000);
        shot("new-11-chapter-cached.png");
        robot.keyPress(KeyEvent.VK_ESCAPE);
        robot.keyRelease(KeyEvent.VK_ESCAPE);
        Thread.sleep(500);

        // Drag the bottom-right corner far to the left to prove the new minimum size.
        Rectangle f = frame.getBounds();
        robot.mouseMove(f.x + f.width - 2, f.y + f.height - 2);
        Thread.sleep(150);
        robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
        for (int i = 1; i <= 12; i++) {
            robot.mouseMove(f.x + f.width - 2 - i * 90, f.y + f.height - 2 - i * 55);
            Thread.sleep(40);
        }
        robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(700);
        System.out.println("DRAG bounds=" + frame.getBounds());
        edt(frame::showShelf);
        Thread.sleep(600);
        shot("new-12-tiny-shelf.png");

        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(520);
            s.setWindowHeight(360);
        }));
        Thread.sleep(500);
        edt(frame::showSettingsPage);
        Thread.sleep(900);
        shot("new-13-settings-small.png");
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(1360);
            s.setWindowHeight(860);
        }));
        Thread.sleep(700);
        shot("new-14-settings.png");

        AppSettings saved = ctx.settings();
        System.out.println("SETTINGS window=" + saved.getWindowWidth() + "x" + saved.getWindowHeight()
                + " font=" + saved.getFontSize() + " line=" + saved.getLineHeight());
        System.out.println("QANEW DONE");
        edt(frame::shutdown);
    }
}
