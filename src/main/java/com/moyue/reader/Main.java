package com.moyue.reader;

import com.moyue.reader.core.AppLog;
import com.moyue.reader.core.AppPaths;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.ui.MainFrame;
import com.moyue.reader.ui.Ui;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Application entry point. */
public final class Main {
    private Main() {
    }

    public static void main(final String[] args) {
        configureScaling();
        final AppPaths paths = AppPaths.fromSystem();
        try {
            paths.ensureDirectories();
            AppLog.init(paths.getLogFile());
        } catch (Exception e) {
            System.err.println("Cannot initialise " + paths.getHome() + ": " + e.getMessage());
        }
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                AppLog.error("Uncaught exception in thread " + t.getName(), e);
            }
        });
        AppLog.info("Starting " + AppInfo.NAME + " " + AppInfo.VERSION + " on Java "
                + System.getProperty("java.version") + " (" + System.getProperty("os.name") + " "
                + System.getProperty("os.arch") + ") home=" + paths.getHome());
        final List<File> startupFiles = collectStartupFiles(args);
        if (GraphicsEnvironment.isHeadless()) {
            AppLog.error("No graphical environment available; cannot start UI");
            System.err.println(AppInfo.NAME + " requires a graphical desktop environment.");
            System.exit(1);
        }
        try {
            Ui.install();
            final AppContext ctx = new AppContext(paths);
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    try {
                        MainFrame frame = new MainFrame(ctx);
                        frame.initialize();
                        if (!startupFiles.isEmpty()) {
                            frame.importFiles(startupFiles);
                        }
                    } catch (Throwable t) {
                        AppLog.error("Failed to start main window", t);
                        JOptionPane.showMessageDialog(null,
                                "启动失败：" + (t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()),
                                AppInfo.NAME, JOptionPane.ERROR_MESSAGE);
                        try {
                            ctx.shutdown();
                        } catch (RuntimeException ignored) {
                            // best effort
                        }
                        System.exit(1);
                    }
                }
            });
        } catch (Throwable t) {
            AppLog.error("Fatal error during startup", t);
            System.err.println(AppInfo.NAME + " failed to start: " + t);
            System.exit(1);
        }
    }

    /**
     * Java 8 does not scale Swing on HiDPI screens by itself. FlatLaf's user scale factor gives
     * crisp text and spacing on such systems when the app runs on a Java 8 runtime; Java 9+ is
     * already scaled by the JVM, so nothing is changed there unless the user sets flatlaf.uiScale.
     */
    private static void configureScaling() {
        try {
            if (System.getProperty("flatlaf.uiScale") != null) {
                return;
            }
            String spec = System.getProperty("java.specification.version", "");
            boolean java8 = spec.startsWith("1.");
            if (!java8 || GraphicsEnvironment.isHeadless()) {
                return;
            }
            int dpi = Toolkit.getDefaultToolkit().getScreenResolution();
            if (dpi >= 120) {
                float factor = Math.round(dpi / 96.0 * 4.0) / 4.0f;
                if (factor > 1.0f) {
                    System.setProperty("flatlaf.uiScale", String.valueOf(factor));
                }
            }
        } catch (Throwable ignored) {
            // Scaling hints are optional; never block startup because of them.
        }
    }

    private static List<File> collectStartupFiles(String[] args) {
        List<File> files = new ArrayList<File>();
        if (args != null) {
            for (String arg : args) {
                if (arg == null || arg.trim().isEmpty()) {
                    continue;
                }
                File file = new File(arg);
                if (file.isFile()) {
                    files.add(file);
                }
            }
        }
        String demo = System.getProperty("moyue.demo");
        if (demo != null && files.isEmpty()) {
            File demoFile = new File(demo);
            if (demoFile.isFile()) {
                files.add(demoFile);
            } else {
                File dir = (demo.trim().isEmpty() || "true".equalsIgnoreCase(demo.trim()))
                        ? new File("samples") : demoFile;
                File[] listed = dir.listFiles();
                if (listed != null) {
                    Arrays.sort(listed, new Comparator<File>() {
                        @Override
                        public int compare(File a, File b) {
                            return a.getName().compareToIgnoreCase(b.getName());
                        }
                    });
                    for (File file : listed) {
                        if (file.isFile() && BookFormat.fromFileName(file.getName()) != BookFormat.UNKNOWN) {
                            files.add(file);
                        }
                    }
                }
            }
        }
        return files;
    }
}
