package com.moyue.reader.parser;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

/** Normalizes href/zip paths without touching the filesystem. */
final class PathUtil {
    private PathUtil() {
    }

    static String decodePercent(String value) {
        if (value == null || value.indexOf('%') < 0) {
            return value == null ? "" : value;
        }
        try {
            return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return value;
        }
    }

    static String fragment(String href) {
        if (href == null) {
            return "";
        }
        int hash = href.indexOf('#');
        if (hash < 0 || hash + 1 >= href.length()) {
            return "";
        }
        return decodePercent(href.substring(hash + 1)).trim();
    }

    static String stripFragmentAndQuery(String href) {
        if (href == null) {
            return "";
        }
        String s = href.trim();
        int hash = s.indexOf('#');
        if (hash >= 0) {
            s = s.substring(0, hash);
        }
        int query = s.indexOf('?');
        if (query >= 0) {
            s = s.substring(0, query);
        }
        return s;
    }

    /** Resolves a relative href against a base file path. Returns null for external URLs. */
    static String resolve(String baseFile, String href) {
        if (href == null) {
            return null;
        }
        String clean = href.trim();
        if (clean.isEmpty()) {
            return normalize(baseFile);
        }
        String lower = clean.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:")
                || lower.startsWith("data:") || lower.startsWith("javascript:")) {
            return null;
        }
        clean = decodePercent(stripFragmentAndQuery(clean));
        clean = clean.replace('\\', '/');
        String joined;
        if (clean.startsWith("/")) {
            joined = clean.substring(1);
        } else {
            String base = baseFile == null ? "" : normalize(baseFile);
            int slash = base.lastIndexOf('/');
            String dir = slash >= 0 ? base.substring(0, slash) : "";
            joined = dir.isEmpty() ? clean : dir + "/" + clean;
        }
        return normalize(joined);
    }

    static String normalize(String path) {
        if (path == null) {
            return "";
        }
        String s = path.replace('\\', '/');
        String[] parts = s.split("/");
        java.util.Deque<String> stack = new java.util.ArrayDeque<String>();
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!stack.isEmpty()) {
                    stack.removeLast();
                }
            } else {
                stack.addLast(part);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String part : stack) {
            if (sb.length() > 0) {
                sb.append('/');
            }
            sb.append(part);
        }
        return sb.toString();
    }

    static String parent(String filePath) {
        String normalized = normalize(filePath);
        int slash = normalized.lastIndexOf('/');
        return slash >= 0 ? normalized.substring(0, slash) : "";
    }
}
