import com.moyue.reader.AppContext;
import com.moyue.reader.core.AppPaths;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.SettingsTag;
import com.moyue.reader.ui.MainFrame;
import com.moyue.reader.ui.Ui;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.EnumSet;

public class QaFlow {
    static MainFrame frame;
    static Robot robot;

    static void edt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static void waitEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> { });
    }

    static void shot(String name) throws Exception {
        waitEdt();
        Rectangle b = frame.getBounds();
        BufferedImage img = robot.createScreenCapture(b);
        File out = new File("target/qa/" + name);
        ImageIO.write(img, "png", out);
        System.out.println("SHOT " + name + " frame=" + b + " visible=" + frame.isVisible());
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
        final AppContext ctx = new AppContext(new AppPaths(home));
        edt(() -> {
            frame = new MainFrame(ctx);
            frame.initialize();
            frame.setAlwaysOnTop(true);
            frame.toFront();
        });
        Thread.sleep(1000);
        final File[] files = {sample};
        edt(() -> frame.importFiles(java.util.Arrays.asList(files)));
        long deadline = System.currentTimeMillis() + 25000;
        while (ctx.books().isEmpty() && System.currentTimeMillis() < deadline) Thread.sleep(300);
        Thread.sleep(1200);

        Rectangle f = frame.getBounds();
        // Right-click the cover to open the shelf context menu.
        int bx = f.x + 170, by = f.y + 300;
        robot.mouseMove(bx - 20, by - 20);
        Thread.sleep(400);
        shot("flow-01-shelf.png");
        click(bx, by, InputEvent.BUTTON3_DOWN_MASK);
        Thread.sleep(600);
        shot("flow-02-context-menu.png");
        // Click the first menu item "查看所有章节".
        click(bx + 62, by + 22, InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(3000);
        // Hover a chapter row in the popup to show the typeset preview.
        robot.mouseMove(f.x + 430, f.y + 255);
        Thread.sleep(900);
        shot("flow-03-chapter-popup.png");
        robot.keyPress(KeyEvent.VK_ESCAPE);
        robot.keyRelease(KeyEvent.VK_ESCAPE);
        Thread.sleep(600);
        shot("flow-03b-after-esc.png");

        // Open the book with a left click.
        click(bx, by, InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(4200);
        shot("flow-04-reading.png");
        click(bx, by, InputEvent.BUTTON1_DOWN_MASK);
        Thread.sleep(3000);
        shot("flow-04b-reading-retry.png");
        robot.keyPress(KeyEvent.VK_RIGHT);
        robot.keyRelease(KeyEvent.VK_RIGHT);
        Thread.sleep(700);
        shot("flow-05-reading-next.png");

        // External window presets (same code path as the settings chips).
        final Object external = new Object();
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(1100);
            s.setWindowHeight(720);
        }));
        Thread.sleep(900);
        System.out.println("PRESET compact bounds=" + frame.getBounds());
        shot("flow-06-compact.png");
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> s.setWindowMaximized(true)));
        Thread.sleep(900);
        Rectangle maxBounds = frame.getBounds();
        System.out.println("PRESET max bounds=" + maxBounds);
        edt(() -> ctx.updateSettings(external, EnumSet.of(SettingsTag.WINDOW), s -> {
            s.setWindowMaximized(false);
            s.setWindowWidth(1360);
            s.setWindowHeight(860);
        }));
        Thread.sleep(900);
        System.out.println("PRESET restored bounds=" + frame.getBounds());
        AppSettings saved = ctx.settings();
        System.out.println("SETTINGS window=" + saved.getWindowWidth() + "x" + saved.getWindowHeight() + " max=" + saved.isWindowMaximized());

        // Real global boss key via synthetic OS key events.
        f = frame.getBounds();
        robot.mouseMove(f.x + f.width / 2, f.y + f.height / 2);
        Thread.sleep(300);
        robot.keyPress(KeyEvent.VK_CONTROL);
        robot.keyPress(KeyEvent.VK_SHIFT);
        robot.keyPress(KeyEvent.VK_H);
        robot.keyRelease(KeyEvent.VK_H);
        robot.keyRelease(KeyEvent.VK_SHIFT);
        robot.keyRelease(KeyEvent.VK_CONTROL);
        Thread.sleep(900);
        System.out.println("BOSS1 visible=" + frame.isVisible());
        robot.keyPress(KeyEvent.VK_CONTROL);
        robot.keyPress(KeyEvent.VK_SHIFT);
        robot.keyPress(KeyEvent.VK_H);
        robot.keyRelease(KeyEvent.VK_H);
        robot.keyRelease(KeyEvent.VK_SHIFT);
        robot.keyRelease(KeyEvent.VK_CONTROL);
        Thread.sleep(900);
        System.out.println("BOSS2 visible=" + frame.isVisible());
        shot("flow-07-after-boss.png");

        // Settings page after layout fixes.
        edt(() -> frame.showSettingsPage());
        Thread.sleep(1000);
        shot("flow-08-settings.png");
        robot.mouseMove(f.x + f.width / 2 - 100, f.y + f.height / 2);
        for (int i = 0; i < 24; i++) {
            robot.mouseWheel(3);
            Thread.sleep(45);
        }
        Thread.sleep(600);
        shot("flow-09-settings-bottom.png");

        System.out.println("QAFLOW DONE");
        edt(() -> frame.shutdown());
    }
}
