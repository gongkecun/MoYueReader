package com.moyue.reader.model;

import java.util.Locale;

/** Supported ebook container formats. */
public enum BookFormat {
    EPUB("EPUB", "epub"),
    TXT("TXT", "txt", "text"),
    HTML("HTML", "html", "htm", "xhtml"),
    UNKNOWN("FILE");

    private final String label;
    private final String[] extensions;

    BookFormat(String label, String... extensions) {
        this.label = label;
        this.extensions = extensions;
    }

    public String label() {
        return label;
    }

    public static BookFormat fromFileName(String fileName) {
        if (fileName == null) {
            return UNKNOWN;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String ext = dot >= 0 ? lower.substring(dot + 1) : "";
        for (BookFormat format : values()) {
            for (String candidate : format.extensions) {
                if (candidate.equals(ext)) {
                    return format;
                }
            }
        }
        return UNKNOWN;
    }

    public static boolean isSupported(String fileName) {
        return fromFileName(fileName) != UNKNOWN;
    }

    public static String supportedDescription() {
        return "EPUB、TXT、HTML";
    }
}
