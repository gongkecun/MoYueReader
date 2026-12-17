package com.moyue.reader;

import com.moyue.reader.core.AppLog;
import com.moyue.reader.core.AppPaths;
import com.moyue.reader.core.BookImporter;
import com.moyue.reader.core.ChapterIndexCache;
import com.moyue.reader.core.LibraryStore;
import com.moyue.reader.core.ProgressStore;
import com.moyue.reader.core.SettingsStore;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.ProgressEntry;
import com.moyue.reader.model.SettingsTag;
import com.moyue.reader.parser.BookParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Application service hub: owns stores, current settings, change notifications and debounced saves.
 * UI components only mutate preferences through {@link #updateSettings}, which keeps every panel in sync.
 */
public final class AppContext {
    public interface SettingsListener {
        void onSettingsChanged(AppSettings settings, Set<SettingsTag> tags, Object origin);
    }

    private final AppPaths paths;
    private final SettingsStore settingsStore;
    private final LibraryStore libraryStore;
    private final ProgressStore progressStore;
    private final BookImporter importer;
    private final CopyOnWriteArrayList<SettingsListener> listeners = new CopyOnWriteArrayList<SettingsListener>();
    private final ScheduledExecutorService saver;
    private final Object saveLock = new Object();
    private final AtomicBoolean settingsDirty = new AtomicBoolean(false);
    private final AtomicBoolean progressDirty = new AtomicBoolean(false);
    private volatile AppSettings settings;
    private volatile com.moyue.reader.core.GlobalHotkeyManager hotkeyManager;
    private final Object bookLock = new Object();
    private final Map<Path, CachedDigest> md5Cache = new HashMap<Path, CachedDigest>();
    private String cachedBookMd5;
    private Book cachedBook;

    private static final class CachedDigest {
        final long size;
        final long lastModified;
        final String md5;

        CachedDigest(long size, long lastModified, String md5) {
            this.size = size;
            this.lastModified = lastModified;
            this.md5 = md5;
        }
    }

    public AppContext(AppPaths paths) throws IOException {
        this.paths = paths;
        paths.ensureDirectories();
        this.settingsStore = new SettingsStore(paths.getSettingsFile());
        this.libraryStore = new LibraryStore(paths.getLibraryFile());
        this.progressStore = new ProgressStore(paths.getProgressFile());
        this.importer = new BookImporter(paths, libraryStore, new java.util.Random());
        this.settings = SettingsStore.normalize(settingsStore.load());
        this.saver = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "moyue-state-saver");
                t.setDaemon(true);
                return t;
            }
        });
        saver.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                flushDirty();
            }
        }, 500, 500, TimeUnit.MILLISECONDS);
    }

    public com.moyue.reader.core.GlobalHotkeyManager getHotkeyManager() {
        return hotkeyManager;
    }

    public void setHotkeyManager(com.moyue.reader.core.GlobalHotkeyManager hotkeyManager) {
        this.hotkeyManager = hotkeyManager;
    }

    public AppPaths getPaths() {
        return paths;
    }

    public LibraryStore getLibrary() {
        return libraryStore;
    }

    public SettingsStore getSettingsStore() {
        return settingsStore;
    }

    public ProgressStore getProgressStore() {
        return progressStore;
    }

    public BookImporter getImporter() {
        return importer;
    }

    /** Current settings snapshot. Treat it as read-only; mutate only through updateSettings. */
    public AppSettings settings() {
        return settings;
    }

    public void addSettingsListener(SettingsListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeSettingsListener(SettingsListener listener) {
        listeners.remove(listener);
    }

    public void updateSettings(Object origin, Set<SettingsTag> tags, Consumer<AppSettings> mutator) {
        AppSettings copy = settings.copy();
        mutator.accept(copy);
        copy = SettingsStore.normalize(copy);
        settings = copy;
        settingsDirty.set(true);
        Set<SettingsTag> safeTags = tags == null ? Collections.<SettingsTag>emptySet() : EnumSet.copyOf(tags);
        for (SettingsListener listener : listeners) {
            try {
                listener.onSettingsChanged(copy, safeTags, origin);
            } catch (RuntimeException e) {
                AppLog.error("Settings listener failed", e);
            }
        }
    }

    public ProgressEntry getProgress(String bookId) {
        return progressStore.get(bookId);
    }

    public void saveProgress(String bookId, ProgressEntry entry) {
        if (bookId == null || entry == null) {
            return;
        }
        progressStore.put(bookId, entry);
        progressDirty.set(true);
    }

    public List<BookRecord> books() {
        return libraryStore.all();
    }

    public void renameBook(String id, String newTitle) throws IOException {
        String title = newTitle == null ? "" : newTitle.trim();
        if (title.isEmpty()) {
            throw new IOException("书名不能为空");
        }
        if (title.length() > 100) {
            throw new IOException("书名不能超过 100 个字符");
        }
        if (!libraryStore.rename(id, title)) {
            throw new IOException("未找到该书籍");
        }
        libraryStore.save();
        AppLog.info("Renamed book id=" + id + " to " + title);
    }

    public void deleteBook(BookRecord record) throws IOException {
        if (record == null) {
            return;
        }
        libraryStore.remove(record.getId());
        libraryStore.save();
        progressStore.remove(record.getId());
        progressDirty.set(true);
        Path stored = paths.getLibraryDir().resolve(record.getStoredFile()).normalize();
        String md5 = null;
        try {
            md5 = fileMd5(stored);
        } catch (IOException e) {
            AppLog.warn("Could not hash book before deletion: " + e.getMessage());
        }
        Files.deleteIfExists(stored);
        synchronized (bookLock) {
            md5Cache.remove(stored);
        }
        if (md5 != null) {
            try {
                Files.deleteIfExists(ChapterIndexCache.fileFor(paths.getCacheDir(), md5));
            } catch (IOException e) {
                AppLog.warn("Could not delete chapter index cache: " + e.getMessage());
            }
        }
        clearBookCache();
        if (record.getCoverImage() != null && !record.getCoverImage().trim().isEmpty()) {
            Path cover = paths.getCoversDir().resolve(record.getCoverImage()).normalize();
            Files.deleteIfExists(cover);
        }
        AppLog.info("Deleted book id=" + record.getId() + " title=" + record.getTitle());
    }

    public byte[] readCover(BookRecord record) {
        if (record == null || record.getCoverImage() == null) {
            return null;
        }
        try {
            Path file = paths.getCoversDir().resolve(record.getCoverImage()).normalize();
            if (!Files.isRegularFile(file)) {
                return null;
            }
            return Files.readAllBytes(file);
        } catch (IOException e) {
            return null;
        }
    }

    public Path bookPath(BookRecord record) {
        return paths.getLibraryDir().resolve(record.getStoredFile()).normalize();
    }

    public String bookMd5(BookRecord record) throws IOException {
        return fileMd5(bookPath(record));
    }

    /** Returns the MD5 digest for {@code file}, reusing a cached digest while size and mtime match. */
    private String fileMd5(Path file) throws IOException {
        Path key = file.toAbsolutePath().normalize();
        long size = Files.size(key);
        long mtime = Files.getLastModifiedTime(key).toMillis();
        synchronized (bookLock) {
            CachedDigest cached = md5Cache.get(key);
            if (cached != null && cached.size == size && cached.lastModified == mtime) {
                return cached.md5;
            }
        }
        String md5 = ChapterIndexCache.md5(key);
        synchronized (bookLock) {
            md5Cache.put(key, new CachedDigest(size, mtime, md5));
        }
        return md5;
    }

    /**
     * Chapter index for a book, served from the MD5-keyed cache under {@code cache/}. The file is
     * only parsed again when the cache is missing or the file content changed.
     */
    public ChapterIndexCache.Index chapterIndex(BookRecord record) throws IOException {
        Path file = bookPath(record);
        String md5 = fileMd5(file);
        Path cacheFile = ChapterIndexCache.fileFor(paths.getCacheDir(), md5);
        ChapterIndexCache.Index cached = ChapterIndexCache.load(cacheFile, md5);
        if (cached != null) {
            cached.fromCache = true;
            AppLog.info("Chapter index cache hit md5=" + md5 + " chapters=" + cached.chapters.size());
            return cached;
        }
        Book book = loadBook(record, md5);
        ChapterIndexCache.Index index = ChapterIndexCache.fromBook(book, md5, Files.size(file));
        ChapterIndexCache.save(cacheFile, index);
        AppLog.info("Chapter index cached md5=" + md5 + " chapters=" + index.chapters.size());
        return index;
    }

    /** Parses a book, reusing the most recently parsed copy while the file content is unchanged. */
    public Book loadBook(BookRecord record) throws IOException {
        return loadBook(record, null);
    }

    private Book loadBook(BookRecord record, String knownMd5) throws IOException {
        Path file = bookPath(record);
        String md5 = knownMd5 != null ? knownMd5 : fileMd5(file);
        synchronized (bookLock) {
            if (cachedBook != null && md5.equals(cachedBookMd5)) {
                return cachedBook;
            }
        }
        Book book = BookParser.parse(file, record.getTitle());
        synchronized (bookLock) {
            cachedBook = book;
            cachedBookMd5 = md5;
        }
        return book;
    }

    public void clearBookCache() {
        synchronized (bookLock) {
            cachedBook = null;
            cachedBookMd5 = null;
        }
    }

    /** Immediately writes dirty state; used before hiding via boss key and on application exit. */
    public void flushNow() {
        synchronized (saveLock) {
            try {
                settingsDirty.set(false);
                settingsStore.save(settings);
            } catch (IOException e) {
                settingsDirty.set(true);
                AppLog.warn("Failed to save settings: " + e.getMessage());
            }
            try {
                progressDirty.set(false);
                progressStore.save();
            } catch (IOException e) {
                progressDirty.set(true);
                AppLog.warn("Failed to save progress: " + e.getMessage());
            }
        }
    }

    private void flushDirty() {
        boolean needSettings = settingsDirty.get();
        boolean needProgress = progressDirty.get();
        if (!needSettings && !needProgress) {
            return;
        }
        synchronized (saveLock) {
            if (settingsDirty.compareAndSet(true, false)) {
                try {
                    settingsStore.save(settings);
                } catch (IOException e) {
                    settingsDirty.set(true);
                    AppLog.warn("Failed to save settings: " + e.getMessage());
                }
            }
            if (progressDirty.compareAndSet(true, false)) {
                try {
                    progressStore.save();
                } catch (IOException e) {
                    progressDirty.set(true);
                    AppLog.warn("Failed to save progress: " + e.getMessage());
                }
            }
        }
    }

    public void shutdown() {
        saver.shutdownNow();
        flushNow();
        AppLog.info("Application context shut down");
    }

    public List<String> bookTitlesForLog() {
        List<String> titles = new ArrayList<String>();
        for (BookRecord r : libraryStore.all()) {
            titles.add(r.getTitle());
        }
        return titles;
    }
}
