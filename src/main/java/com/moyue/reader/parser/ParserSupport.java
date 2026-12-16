package com.moyue.reader.parser;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;

import java.util.List;
import java.util.Locale;

final class ParserSupport {
    private ParserSupport() {
    }

    static String stripSpace(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\u00A0', ' ').replace('\u3000', ' ').replaceAll("\\s+", " ").trim();
    }

    static String normalizeTitle(String value) {
        String s = stripSpace(value).toLowerCase(Locale.ROOT);
        return s.replaceAll("[\\s:：·•\\-—_、，,。.！!？?\"'“”‘’（）()《》<>\\[\\]【】]", "");
    }

    /** Removes a leading heading that merely repeats the chapter title supplied by the TOC. */
    static void removeDuplicateHeading(List<Block> blocks, String title) {
        if (blocks == null || blocks.isEmpty() || title == null) {
            return;
        }
        String wanted = normalizeTitle(title);
        if (wanted.isEmpty()) {
            return;
        }
        Block first = blocks.get(0);
        if (first.getType() == BlockType.HEADING) {
            String actual = normalizeTitle(first.plainText());
            if (!actual.isEmpty() && (actual.equals(wanted) || wanted.endsWith(actual) || actual.endsWith(wanted))) {
                blocks.remove(0);
            }
        }
    }

    static String firstHeadingTitle(List<Block> blocks) {
        for (Block block : blocks) {
            if (block.getType() == BlockType.HEADING) {
                String text = stripSpace(block.plainText());
                if (!text.isEmpty()) {
                    return text;
                }
            }
        }
        return null;
    }

    static String firstTextSnippet(List<Block> blocks, int maxChars) {
        StringBuilder sb = new StringBuilder();
        for (Block block : blocks) {
            if (block.getType() == BlockType.IMAGE || block.getType() == BlockType.RULE) {
                continue;
            }
            String text = block.plainText().trim();
            if (!text.isEmpty()) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(text);
                if (sb.length() >= maxChars) {
                    break;
                }
            }
        }
        if (sb.length() > maxChars) {
            return sb.substring(0, maxChars) + "…";
        }
        return sb.toString();
    }
}
