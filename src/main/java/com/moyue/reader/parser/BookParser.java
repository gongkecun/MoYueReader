package com.moyue.reader.parser;

import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Facade that dispatches an ebook file to the matching parser. */
public final class BookParser {
    private static final long MAX_FILE_BYTES = 300L * 1024L * 1024L;

    private BookParser() {
    }

    public static Book parse(Path file, String titleHint) throws IOException {
        if (file == null || !Files.isRegularFile(file)) {
            throw new IOException("文件不存在");
        }
        if (Files.size(file) > MAX_FILE_BYTES) {
            throw new IOException("文件超过 300 MB 上限，无法导入");
        }
        BookFormat format = BookFormat.fromFileName(file.getFileName().toString());
        switch (format) {
            case EPUB:
                return EpubParser.parse(file, titleHint);
            case TXT:
                return TxtParser.parse(Files.readAllBytes(file), titleHint);
            case HTML:
                return HtmlParser.parse(file, titleHint, Files.readAllBytes(file));
            default:
                throw new IOException("暂不支持该格式，仅支持 " + BookFormat.supportedDescription());
        }
    }
}
