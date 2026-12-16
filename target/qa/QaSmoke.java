import com.moyue.reader.AppContext;
import com.moyue.reader.core.AppPaths;
import com.moyue.reader.ui.MainFrame;
import com.moyue.reader.ui.Ui;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

public class QaSmoke {
    static MainFrame frame;
    static Robot robot;

    static void edt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }

    static void shot(String name) throws Exception {
        Rectangle b = frame.getBounds();
        BufferedImage img = robot.createScreenCapture(b);
        File out = new File("target/qa/" + name);
        ImageIO.write(img, "png", out);
        System.out.println("SHOT " + out.getAbsolutePath() + " " + img.getWidth() + "x" + img.getHeight());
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
        robot.setAutoDelay(20);
        Ui.install();
        final AppContext ctx = new AppContext(new AppPaths(home));
        edt(() -> {
            frame = new MainFrame(ctx);
            frame.initialize();
            frame.setAlwaysOnTop(true);
            frame.toFront();
        });
        Thread.sleep(1400);
        shot("qa-01-empty-shelf.png");

        final File[] files = {sample};
        edt(() -> frame.importFiles(java.util.Arrays.asList(files)));
        long deadline = System.currentTimeMillis() + 25000;
        while (ctx.books().isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(300);
        }
        Thread.sleep(1500);
        System.out.println("BOOKS=" + ctx.books().size());
        shot("qa-02-shelf-book.png");

        if (!ctx.books().isEmpty()) {
            edt(() -> frame.openBook(ctx.books().get(0), -1));
            Thread.sleep(4500);
            shot("qa-03-reading.png");

            Rectangle b = frame.getBounds();
            int cx = b.x + b.width - 3 - 18 - 20;
            int cy = b.y + 3 + 46 + 10 + 20;
            robot.mouseMove(cx, cy);
            Thread.sleep(150);
            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
            Thread.sleep(900);
            shot("qa-04-drawer.png");

            robot.keyPress(KeyEvent.VK_ESCAPE);
            robot.keyRelease(KeyEvent.VK_ESCAPE);
            Thread.sleep(700);
            // click somewhere neutral to refocus canvas
            robot.mouseMove(b.x + b.width / 2, b.y + b.height / 2);
            robot.keyPress(KeyEvent.VK_ESCAPE);
            robot.keyRelease(KeyEvent.VK_ESCAPE);
            Thread.sleep(900);
            shot("qa-05-shelf-again.png");
        }

        edt(() -> frame.showSettingsPage());
        Thread.sleep(1000);
        shot("qa-06-settings.png");

        final boolean[] v1 = new boolean[2];
        final boolean[] v2 = new boolean[2];
        edt(() -> frame.toggleBossVisibility());
        Thread.sleep(300);
        v1[0] = frame.isVisible();
        edt(() -> frame.toggleBossVisibility());
        Thread.sleep(500);
        v1[1] = frame.isVisible();
        System.out.println("BOSS hiddenVisible=" + v1[0] + " restoredVisible=" + v1[1]);
        shot("qa-07-restored.png");

        System.out.println("QA DONE");
        edt(() -> frame.shutdown());
    }
}
