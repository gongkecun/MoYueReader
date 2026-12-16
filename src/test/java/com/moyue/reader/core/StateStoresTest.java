package com.moyue.reader.core;

import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.model.ProgressEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StateStoresTest {
    @TempDir
    Path temp;

    @Test
    void settingsNormalizationRepairsBadValuesAndAutoText() throws Exception {
        AppSettings dirty = new AppSettings();
        dirty.setWindowWidth(100);
        dirty.setWindowHeight(50);
        dirty.setFontSize(99);
        dirty.setLineHeight(9.0);
        dirty.setBackgroundColor("#111315");
        dirty.setTextColor("oops");
        dirty.setAutoTextColor(true);
        dirty.setBossKeyCode(KeyEvent.VK_CONTROL);
        dirty.setBossModifiers(0);
        dirty.setBossKeyLabel("broken");
        AppSettings fixed = SettingsStore.normalize(dirty);
        assertEquals(1360, fixed.getWindowWidth());
        assertEquals(860, fixed.getWindowHeight());
        assertEquals(AppSettings.MAX_FONT_SIZE, fixed.getFontSize());
        assertEquals(1.8, fixed.getLineHeight(), 0.0001);
        assertEquals("#111315", fixed.getBackgroundColor());
        assertTrue(ThemeUtil.contrastRatio(ThemeUtil.parse("#111315", java.awt.Color.WHITE),
                ThemeUtil.parse(fixed.getTextColor(), java.awt.Color.BLACK)) >= 7.0);
        assertEquals(72, fixed.getBossKeyCode());
        assertEquals(3, fixed.getBossModifiers());
        assertEquals("Ctrl + Shift + H", fixed.getBossKeyLabel());

        SettingsStore store = new SettingsStore(temp.resolve("settings.json"));
        store.save(fixed);
        AppSettings loaded = store.load();
        assertEquals("#111315", loaded.getBackgroundColor());
        assertEquals(fixed.getTextColor(), loaded.getTextColor());
    }

    @Test
    void libraryPersistsRenameAndRemoval() throws Exception {
        Path file = temp.resolve("library.json");
        LibraryStore store = new LibraryStore(file);
        BookRecord a = record("a1", "旧书名", "a1.epub", BookFormat.EPUB);
        BookRecord b = record("b2", "第二本", "b2.txt", BookFormat.TXT);
        store.add(a);
        store.add(b);
        store.save();

        LibraryStore reloaded = new LibraryStore(file);
        assertEquals(2, reloaded.size());
        assertEquals("旧书名", reloaded.find("a1").getTitle());
        assertTrue(reloaded.rename("a1", "新书名"));
        reloaded.save();
        LibraryStore again = new LibraryStore(file);
        assertEquals("新书名", again.find("a1").getTitle());
        assertNotNull(again.remove("a1"));
        again.save();
        LibraryStore last = new LibraryStore(file);
        assertEquals(1, last.size());
        assertNull(last.find("a1"));
        List<BookRecord> all = last.all();
        assertEquals("第二本", all.get(0).getTitle());
        assertFalse(all.isEmpty());
    }

    @Test
    void progressRoundTrips() throws Exception {
        Path file = temp.resolve("progress.json");
        ProgressStore store = new ProgressStore(file);
        store.put("book-1", new ProgressEntry(1234, 2, "第二章", 0.42, 3600, 1700000000000L));
        store.save();
        ProgressStore reloaded = new ProgressStore(file);
        ProgressEntry entry = reloaded.get("book-1");
        assertNotNull(entry);
        assertEquals(1234, entry.getOffset());
        assertEquals(2, entry.getChapterIndex());
        assertEquals("第二章", entry.getChapterTitle());
        assertEquals(0.42, entry.getPercent(), 0.0001);
        assertEquals(3600, entry.getReadingSeconds());
        reloaded.remove("book-1");
        reloaded.save();
        assertNull(new ProgressStore(file).get("book-1"));
    }

    @Test
    void jsonFilesKeepBackupOfCorruptState() throws Exception {
        Path file = temp.resolve("state.json");
        Files.write(file, "{ not valid json".getBytes("UTF-8"));
        AppSettings loaded = new SettingsStore(file).load();
        assertNotNull(loaded);
        assertEquals(1360, loaded.getWindowWidth());
        try (java.util.stream.Stream<Path> list = Files.list(temp)) {
            assertTrue(list.anyMatch(p -> p.getFileName().toString().endsWith(".broken")));
        }
    }

    private static BookRecord record(String id, String title, String stored, BookFormat format) {
        BookRecord r = new BookRecord();
        r.setId(id);
        r.setTitle(title);
        r.setStoredFile(stored);
        r.setOriginalFileName(stored);
        r.setFormat(format);
        r.setCoverColor("#E6F0FA");
        r.setAddedAt(1000L);
        return r;
    }
}
