package com.moyue.reader.core;

import com.google.gson.reflect.TypeToken;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.BookRecord;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/** Persistent bookshelf catalog stored as JSON. All mutations are synchronized. */
public final class LibraryStore {
    private static final Type LIST_TYPE = new TypeToken<List<BookRecord>>() {
    }.getType();

    private final Path file;
    private final List<BookRecord> books = new ArrayList<BookRecord>();

    public LibraryStore(Path file) {
        this.file = file;
        load();
    }

    private void load() {
        try {
            if (!java.nio.file.Files.isRegularFile(file)) {
                return;
            }
            String json = new String(java.nio.file.Files.readAllBytes(file), java.nio.charset.StandardCharsets.UTF_8);
            List<BookRecord> loaded = JsonFiles.GSON.fromJson(json, LIST_TYPE);
            if (loaded == null) {
                return;
            }
            for (BookRecord record : loaded) {
                if (record == null || record.getId() == null || record.getId().trim().isEmpty()
                        || record.getStoredFile() == null || record.getStoredFile().trim().isEmpty()) {
                    continue;
                }
                if (record.getTitle() == null || record.getTitle().trim().isEmpty()) {
                    record.setTitle("未命名");
                }
                if (record.getCoverColor() == null || !ThemeUtil.isValidHex(record.getCoverColor())) {
                    record.setCoverColor(PastelColors.randomPastel(new java.util.Random(record.getId().hashCode())));
                }
                if (record.getFormat() == null) {
                    record.setFormat(BookFormat.fromFileName(record.getOriginalFileName() != null
                            ? record.getOriginalFileName() : record.getStoredFile()));
                }
                books.add(record);
            }
            sort();
        } catch (Exception e) {
            AppLog.warn("Failed to load library: " + e.getMessage());
        }
    }

    private void sort() {
        Collections.sort(books, new Comparator<BookRecord>() {
            @Override
            public int compare(BookRecord a, BookRecord b) {
                int c = Long.compare(b.getAddedAt(), a.getAddedAt());
                return c != 0 ? c : a.getId().compareTo(b.getId());
            }
        });
    }

    public synchronized List<BookRecord> all() {
        return new ArrayList<BookRecord>(books);
    }

    public synchronized BookRecord find(String id) {
        for (BookRecord record : books) {
            if (record.getId().equals(id)) {
                return record;
            }
        }
        return null;
    }

    public synchronized void add(BookRecord record) {
        books.add(record);
        sort();
    }

    public synchronized boolean rename(String id, String title) {
        BookRecord record = find(id);
        if (record == null) {
            return false;
        }
        record.setTitle(title);
        return true;
    }

    public synchronized BookRecord remove(String id) {
        Iterator<BookRecord> it = books.iterator();
        while (it.hasNext()) {
            BookRecord record = it.next();
            if (record.getId().equals(id)) {
                it.remove();
                return record;
            }
        }
        return null;
    }

    public synchronized int size() {
        return books.size();
    }

    public synchronized void save() throws IOException {
        JsonFiles.writeAtomic(file, books);
    }
}
