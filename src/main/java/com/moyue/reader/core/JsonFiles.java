package com.moyue.reader.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** UTF-8 JSON + atomic file replacement helpers. Broken files are backed up instead of crashing. */
public final class JsonFiles {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();

    private JsonFiles() {
    }

    public static String toPretty(Object value) {
        return GSON.toJson(value);
    }

    public static String toCompact(Object value) {
        return COMPACT.toJson(value);
    }

    public static <T> T read(Path file, Class<T> type) {
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length == 0) {
                return null;
            }
            return GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), type);
        } catch (IOException | JsonParseException e) {
            AppLog.warn("Failed to read JSON " + file + ": " + e.getMessage());
            backupBroken(file);
            return null;
        }
    }

    public static void writeAtomic(Path file, Object value) throws IOException {
        writeStringAtomic(file, toPretty(value));
    }

    public static void writeStringAtomic(Path file, String content) throws IOException {
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        Path tmp = file.resolveSibling(file.getFileName().toString() + ".tmp");
        Files.write(tmp, content.getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void backupBroken(Path file) {
        try {
            Path backup = file.resolveSibling(file.getFileName().toString() + ".broken");
            Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // best effort only
        }
    }
}
