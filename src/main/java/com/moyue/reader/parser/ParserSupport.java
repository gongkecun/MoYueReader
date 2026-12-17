package com.moyue.reader.parser;

import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class ParserSupport {
    private static final Pattern TITLE_PUNCT = Pattern.compile(
            "[\\s:：·•\\-—_、，,。.！!？?\"'“”‘’（）()《》<>\\[\\]【】]");

    private ParserSupport() {
    }

    /** Collapses ASCII/CJK whitespace into single spaces and trims in a single pass without regex compilation. */
    static String stripSpace(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        int len = value.length();
        StringBuilder sb = null;
        int start = 0;
        while (start < len && isWhitespace(value.charAt(start))) {
            start++;
        }
        if (start >= len) {
            return "";
        }
        int end = len - 1;
        while (end > start && isWhitespace(value.charAt(end))) {
            end--;
        }
        boolean prevSpace = false;
        for (int i = start; i <= end; i++) {
            char c = value.charAt(i);
            if (isWhitespace(c)) {
                if (sb == null) {
                    if (c == ' ' && !prevSpace) {
                        prevSpace = true;
                        continue;
                    }
                    sb = new StringBuilder(end - start + 1);
                    sb.append(value, start, i);
                }
                if (!prevSpace) {
                    sb.append(' ');
                    prevSpace = true;
                }
            } else {
                if (sb != null) {
                    sb.append(c);
                }
                prevSpace = false;
            }
        }
        if (sb != null) {
            return sb.toString();
        }
        return (start == 0 && end == len - 1) ? value : value.substring(start, end + 1);
    }

    private static boolean isWhitespace(char c) {
        return c <= ' ' || c == '\u00A0' || c == '\u3000' || Character.isWhitespace(c);
    }

    static String normalizeTitle(String value) {
        String s = stripSpace(value).toLowerCase(Locale.ROOT);
        return TITLE_PUNCT.matcher(s).replaceAll("");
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
