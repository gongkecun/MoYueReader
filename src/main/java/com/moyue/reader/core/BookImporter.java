package com.moyue.reader.core;

import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.BookRecord;
import com.moyue.reader.parser.BookParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * Imports a book into the managed library: copies the source, validates it by parsing, extracts a
 * cover if present, or persists a random pastel cover colour when it has none.
 */
public final class BookImporter {
    private final AppPaths paths;
    private final LibraryStore library;
    private final Random random;

    public BookImporter(AppPaths paths, LibraryStore library, Random random) {
        this.paths = paths;
        this.library = library;
        this.random = random;
    }

    public synchronized BookRecord importBook(Path source) throws IOException {
        if (source == null || !Files.isRegularFile(source)) {
            throw new IOException("文件不存在或不可读取");
        }
        String originalName = source.getFileName().toString();
        BookFormat format = BookFormat.fromFileName(originalName);
        if (format == BookFormat.UNKNOWN) {
            throw new IOException("不支持的格式「" + extensionOf(originalName) + "」，仅支持 "
                    + BookFormat.supportedDescription());
        }
        if (Files.size(source) > 300L * 1024L * 1024L) {
            throw new IOException("文件超过 300 MB 上限");
        }
        String title = stripExtension(originalName);
        if (title.trim().isEmpty()) {
            title = "未命名";
        }
        if (title.length() > 120) {
            title = title.substring(0, 120);
        }

        String id = newId();
        String extension = extensionOf(originalName).toLowerCase(Locale.ROOT);
        if (!extension.matches("[a-z0-9]{1,8}")) {
            extension = "book";
        }
        String storedFile = id + "." + extension;
        Path target = paths.getLibraryDir().resolve(storedFile);
        Files.createDirectories(paths.getLibraryDir());
        Files.createDirectories(paths.getCoversDir());
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);

        Book parsed;
        try {
            parsed = BookParser.parse(target, title);
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(target);
            throw new IOException(e.getMessage() == null ? "无法解析该书籍" : e.getMessage(), e);
        }

        BookRecord record = new BookRecord();
        record.setId(id);
        record.setTitle(title);
        record.setStoredFile(storedFile);
        record.setOriginalFileName(originalName);
        record.setFormat(format);
        record.setAuthor(parsed.getAuthor());
        record.setAddedAt(System.currentTimeMillis());
        record.setCoverColor(PastelColors.randomPastel(random));

        if (parsed.getCoverBytes() != null) {
            byte[] png = ImageOps.toPng(parsed.getCoverBytes(), 720, 1080);
            if (png != null) {
                String coverName = id + ".png";
                if (ImageOps.writeFile(paths.getCoversDir().resolve(coverName), png)) {
                    record.setCoverImage(coverName);
                }
            }
        }

        library.add(record);
        library.save();
        AppLog.info("Imported book id=" + id + " title=" + title + " format=" + format
                + " chapters=" + parsed.getChapters().size() + " chars=" + parsed.getCharacterCount()
                + " cover=" + (record.getCoverImage() != null ? "image" : record.getCoverColor()));
        return record;
    }

    public static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 && dot + 1 < fileName.length() ? fileName.substring(dot + 1) : "";
    }

    private String newId() {
        for (int i = 0; i < 10; i++) {
            String id = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            if (library.find(id) == null
                    && !Files.exists(paths.getLibraryDir().resolve(id + ".epub"))
                    && !Files.exists(paths.getLibraryDir().resolve(id + ".txt"))
                    && !Files.exists(paths.getLibraryDir().resolve(id + ".html"))) {
                return id;
            }
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}
