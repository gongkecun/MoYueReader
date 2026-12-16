package com.moyue.reader.core;

import com.google.gson.reflect.TypeToken;
import com.moyue.reader.model.ProgressEntry;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Per-book reading progress and accumulated foreground reading time. */
public final class ProgressStore {
    private static final Type MAP_TYPE = new TypeToken<Map<String, ProgressEntry>>() {
    }.getType();

    private final Path file;
    private final Map<String, ProgressEntry> entries = new HashMap<String, ProgressEntry>();

    public ProgressStore(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        try {
            if (!Files.isRegularFile(file)) {
                return;
            }
            String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            Map<String, ProgressEntry> loaded = JsonFiles.GSON.fromJson(json, MAP_TYPE);
            if (loaded != null) {
                for (Map.Entry<String, ProgressEntry> e : loaded.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        entries.put(e.getKey(), e.getValue());
                    }
                }
            }
        } catch (Exception e) {
            AppLog.warn("Failed to load reading progress: " + e.getMessage());
        }
    }

    public synchronized ProgressEntry get(String bookId) {
        ProgressEntry entry = entries.get(bookId);
        return entry == null ? null : copy(entry);
    }

    public synchronized void put(String bookId, ProgressEntry entry) {
        entries.put(bookId, copy(entry));
    }

    public synchronized void remove(String bookId) {
        entries.remove(bookId);
    }

    public synchronized void save() throws IOException {
        JsonFiles.writeAtomic(file, entries);
    }

    private static ProgressEntry copy(ProgressEntry e) {
        return new ProgressEntry(e.getOffset(), e.getChapterIndex(), e.getChapterTitle(), e.getPercent(),
                e.getReadingSeconds(), e.getUpdatedAt());
    }
}
