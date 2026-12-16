package com.moyue.reader.core;

import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.PageTurnMode;

import java.io.IOException;
import java.nio.file.Path;

/** Persists and validates application settings. */
public final class SettingsStore {
    private final Path file;

    public SettingsStore(Path file) {
        this.file = file;
    }

    public AppSettings load() {
        AppSettings loaded = JsonFiles.read(file, AppSettings.class);
        AppSettings defaults = AppSettings.defaults();
        if (loaded == null) {
            return defaults;
        }
        return normalize(loaded);
    }

    public static AppSettings normalize(AppSettings s) {
        AppSettings d = AppSettings.defaults();
        if (s == null) {
            return d;
        }
        s.setSchemaVersion(1);
        if (s.getWindowWidth() < AppSettings.MIN_WINDOW_WIDTH || s.getWindowWidth() > AppSettings.MAX_WINDOW_WIDTH) {
            s.setWindowWidth(d.getWindowWidth());
        }
        if (s.getWindowHeight() < AppSettings.MIN_WINDOW_HEIGHT || s.getWindowHeight() > AppSettings.MAX_WINDOW_HEIGHT) {
            s.setWindowHeight(d.getWindowHeight());
        }
        if (s.getFontFamily() == null || s.getFontFamily().trim().isEmpty()) {
            s.setFontFamily(d.getFontFamily());
        }
        s.setFontSize(Math.max(AppSettings.MIN_FONT_SIZE, Math.min(AppSettings.MAX_FONT_SIZE, s.getFontSize())));
        if (Double.isNaN(s.getLineHeight()) || s.getLineHeight() < AppSettings.MIN_LINE_HEIGHT
                || s.getLineHeight() > AppSettings.MAX_LINE_HEIGHT) {
            s.setLineHeight(d.getLineHeight());
        }
        if (!ThemeUtil.isValidHex(s.getBackgroundColor())) {
            s.setBackgroundColor(d.getBackgroundColor());
        }
        if (!ThemeUtil.isValidHex(s.getTextColor())) {
            s.setTextColor(d.getTextColor());
        }
        if (s.isAutoTextColor()) {
            s.setTextColor(ThemeUtil.readableTextFor(s.getBackgroundColor()));
        }
        if (s.getPageTurnMode() == null) {
            s.setPageTurnMode(PageTurnMode.PAGED);
        }
        if (!BossKey.isUsableBossKey(s.getBossKeyCode(), s.getBossModifiers())) {
            s.setBossKeyCode(d.getBossKeyCode());
            s.setBossModifiers(d.getBossModifiers());
            s.setBossNativeCode(-1);
        }
        s.setBossModifiers(s.getBossModifiers() & BossKey.ALL_MODS);
        s.setBossKeyLabel(BossKey.label(s.getBossKeyCode(), s.getBossModifiers()));
        return s;
    }

    public synchronized void save(AppSettings settings) throws IOException {
        JsonFiles.writeAtomic(file, normalize(settings.copy()));
    }
}
