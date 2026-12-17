package com.moyue.reader.core;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Tiny dependency-free rolling file logger. Logs are always written as UTF-8 to logs/reader.log;
 * the file rotates to reader.log.1 when it exceeds 3 MB.
 */
public final class AppLog {
    private static final long MAX_BYTES = 3L * 1024L * 1024L;
    private static final Object LOCK = new Object();
    private static final SimpleDateFormat TIMESTAMP_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS");
    private static volatile Path logFile;

    private AppLog() {
    }

    public static void init(Path file) {
        synchronized (LOCK) {
            logFile = file;
            try {
                if (file != null) {
                    if (file.getParent() != null) {
                        Files.createDirectories(file.getParent());
                    }
                    rotateIfNeeded(file);
                }
            } catch (IOException e) {
                System.err.println("Unable to initialize log file: " + e.getMessage());
            }
        }
        info("Log initialized: " + file);
    }

    public static void info(String message) {
        write("INFO ", message, null);
    }

    public static void warn(String message) {
        write("WARN ", message, null);
    }

    public static void warn(String message, Throwable error) {
        write("WARN ", message, error);
    }

    public static void error(String message) {
        write("ERROR", message, null);
    }

    public static void error(String message, Throwable error) {
        write("ERROR", message, error);
    }

    private static void write(String level, String message, Throwable error) {
        Path file = logFile;
        String thread = Thread.currentThread().getName();
        Date now = new Date();
        String stackTrace = null;
        if (error != null) {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            stackTrace = sw.toString().trim();
        }
        synchronized (LOCK) {
            StringBuilder line = new StringBuilder(128);
            line.append(TIMESTAMP_FMT.format(now)).append(' ').append(level).append(" [").append(thread).append("] ")
                    .append(message == null ? "" : message);
            if (stackTrace != null) {
                line.append(System.lineSeparator()).append(stackTrace);
            }
            line.append(System.lineSeparator());
            if (file == null) {
                System.err.print(line.toString());
                return;
            }
            try {
                rotateIfNeeded(file);
                Files.write(file, line.toString().getBytes(StandardCharsets.UTF_8),
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                System.err.println("Unable to write log: " + e.getMessage());
            }
        }
    }

    private static void rotateIfNeeded(Path file) throws IOException {
        if (Files.exists(file) && Files.size(file) > MAX_BYTES) {
            Path backup = file.resolveSibling(file.getFileName().toString() + ".1");
            Files.deleteIfExists(backup);
            Files.move(file, backup);
        }
    }

    /** Kept for callers that need to create a log directory before init. */
    public static void touch(Path file) throws IOException {
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        try (BufferedWriter ignored = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            // ensure the file exists
        }
    }
}
