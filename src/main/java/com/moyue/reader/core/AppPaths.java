package com.moyue.reader.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/** Resolves the application data directory. Override with -Dmoyue.home=/some/dir. */
public final class AppPaths {
    private final Path home;

    public AppPaths(Path home) {
        this.home = home.toAbsolutePath().normalize();
    }

    public static AppPaths fromSystem() {
        String custom = System.getProperty("moyue.home");
        Path home;
        if (custom != null && !custom.trim().isEmpty()) {
            home = Paths.get(custom.trim());
        } else {
            String userHome = System.getProperty("user.home", ".");
            home = Paths.get(userHome, ".moyue-reader");
        }
        return new AppPaths(home);
    }

    public Path getHome() {
        return home;
    }

    public Path getLibraryDir() {
        return home.resolve("library");
    }

    public Path getCoversDir() {
        return home.resolve("covers");
    }

    public Path getStateDir() {
        return home.resolve("state");
    }

    public Path getLogsDir() {
        return home.resolve("logs");
    }

    /** Derived data such as chapter indexes, keyed by the source file content hash. */
    public Path getCacheDir() {
        return home.resolve("cache");
    }

    public Path getLibraryFile() {
        return getStateDir().resolve("library.json");
    }

    public Path getSettingsFile() {
        return getStateDir().resolve("settings.json");
    }

    public Path getProgressFile() {
        return getStateDir().resolve("progress.json");
    }

    public Path getLogFile() {
        return getLogsDir().resolve("reader.log");
    }

    public void ensureDirectories() throws IOException {
        Files.createDirectories(getLibraryDir());
        Files.createDirectories(getCoversDir());
        Files.createDirectories(getStateDir());
        Files.createDirectories(getLogsDir());
        Files.createDirectories(getCacheDir());
    }

    public Path resolveStoredBook(BookRecordView record) {
        return getLibraryDir().resolve(record.getStoredFile()).normalize();
    }

    /** Minimal view used to keep path resolution independent from the model package. */
    public interface BookRecordView {
        String getStoredFile();
    }
}
