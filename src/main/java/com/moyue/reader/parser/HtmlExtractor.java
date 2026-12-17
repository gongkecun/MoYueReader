package com.moyue.reader.parser;

import com.moyue.reader.core.AppLog;
import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;
import com.moyue.reader.model.Inline;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Converts semantic XHTML/HTML fragments into reader blocks. It keeps bold/italic/underline runs
 * and extracts images, while staying tolerant of malformed markup from real-world EPUB files.
 */
final class HtmlExtractor {
    interface ResourceLoader {
        byte[] load(String href) throws IOException;
    }

    static final class TopChunk {
        final Element element;
        final List<Block> blocks;

        TopChunk(Element element, List<Block> blocks) {
            this.element = element;
            this.blocks = blocks;
        }
    }

    private static final Set<String> DROP_TAGS = new HashSet<String>(Arrays.asList(
            "script", "style", "nav", "noscript", "template", "head", "link", "meta", "rt", "rp", "title"));
    private static final Set<String> BLOCK_TAGS = new HashSet<String>(Arrays.asList(
            "p", "div", "section", "article", "main", "header", "footer", "aside", "h1", "h2", "h3", "h4",
            "h5", "h6", "blockquote", "ul", "ol", "li", "pre", "hr", "table", "figure", "figcaption",
            "center", "dl", "dt", "dd", "address", "details", "summary", "form", "fieldset"));
    private static final Set<String> INLINE_SKIP = new HashSet<String>(Arrays.asList(
            "img", "image", "svg", "script", "style", "nav", "noscript", "template", "rt", "rp", "head",
            "link", "meta", "title", "audio", "video", "object", "iframe", "canvas"));
    private static final int MAX_IMAGE_BYTES = 20 * 1024 * 1024;

    private HtmlExtractor() {
    }

    /** Removes noise nodes from the body and converts each top-level child into index-aligned chunks. */
    static List<TopChunk> extractTopChunks(Element body, ResourceLoader loader, Map<String, byte[]> sink) {
        List<TopChunk> chunks = new ArrayList<TopChunk>();
        if (body == null) {
            return chunks;
        }
        for (String tag : DROP_TAGS) {
            for (Element drop : new ArrayList<Element>(body.getElementsByTag(tag))) {
                if (drop != body) {
                    drop.remove();
                }
            }
        }
        List<Element> children = new ArrayList<Element>(body.children());
        if (children.isEmpty()) {
            String text = normalizeInline(body.text());
            if (!text.isEmpty()) {
                List<Inline> runs = new ArrayList<Inline>();
                runs.add(new Inline(text, false, false, false));
                List<Block> blocks = new ArrayList<Block>();
                blocks.add(Block.text(BlockType.PARAGRAPH, 0, runs));
                Element wrapper = new Element(org.jsoup.parser.Tag.valueOf("div"), "");
                chunks.add(new TopChunk(wrapper, blocks));
            }
            return chunks;
        }
        for (Element child : children) {
            List<Block> blocks = parseElement(child, loader, null, sink);
            chunks.add(new TopChunk(child, blocks));
        }
        return chunks;
    }

    private static List<Block> parseElement(Element el, ResourceLoader loader, BlockType forcedType,
                                            Map<String, byte[]> sink) {
        List<Block> blocks = new ArrayList<Block>();
        String tag = el.tagName().toLowerCase(Locale.ROOT);
        if (DROP_TAGS.contains(tag)) {
            return blocks;
        }
        if (isHeadingTag(tag)) {
            int level = tag.charAt(1) - '0';
            List<Inline> runs = inlineRuns(el);
            if (!runs.isEmpty()) {
                blocks.add(Block.text(BlockType.HEADING, level, runs));
            }
            return blocks;
        }
        if ("hr".equals(tag)) {
            blocks.add(Block.rule());
            return blocks;
        }
        if ("img".equals(tag) || "image".equals(tag)) {
            addImageBlocks(el, loader, sink, blocks);
            return blocks;
        }
        if ("p".equals(tag) || "address".equals(tag) || "figcaption".equals(tag) || "summary".equals(tag)) {
            List<Inline> runs = inlineRuns(el);
            if (!runs.isEmpty()) {
                blocks.add(Block.text(forcedType == null ? BlockType.PARAGRAPH : forcedType, 0, runs));
            }
            addImageBlocks(el, loader, sink, blocks);
            return blocks;
        }
        if ("blockquote".equals(tag)) {
            List<Block> inner = parseContainerChildren(el, loader, BlockType.QUOTE, sink);
            if (inner.isEmpty()) {
                List<Inline> runs = inlineRuns(el);
                if (!runs.isEmpty()) {
                    blocks.add(Block.text(BlockType.QUOTE, 0, runs));
                }
            } else {
                blocks.addAll(inner);
            }
            return blocks;
        }
        if ("pre".equals(tag)) {
            String clean = el.wholeText().replace("\r\n", "\n").replace('\r', '\n').trim();
            if (!clean.isEmpty()) {
                for (String line : clean.split("\n")) {
                    String value = normalizeInline(line);
                    if (!value.isEmpty()) {
                        List<Inline> runs = new ArrayList<Inline>();
                        runs.add(new Inline(value, false, false, false));
                        blocks.add(Block.text(BlockType.QUOTE, 0, runs));
                    }
                }
            }
            return blocks;
        }
        if ("ul".equals(tag) || "ol".equals(tag)) {
            for (Element child : el.children()) {
                if ("li".equals(child.tagName().toLowerCase(Locale.ROOT))) {
                    addListItem(child, loader, sink, blocks);
                } else {
                    blocks.addAll(parseElement(child, loader, forcedType, sink));
                }
            }
            return blocks;
        }
        if ("li".equals(tag)) {
            addListItem(el, loader, sink, blocks);
            return blocks;
        }
        if ("table".equals(tag)) {
            String tableText = extractTableText(el);
            if (!tableText.isEmpty()) {
                List<Inline> runs = new ArrayList<Inline>();
                runs.add(new Inline(tableText, false, false, false));
                blocks.add(Block.text(forcedType == null ? BlockType.PARAGRAPH : forcedType, 0, runs));
            }
            return blocks;
        }
        if ("dl".equals(tag)) {
            for (Element child : el.children()) {
                String childTag = child.tagName().toLowerCase(Locale.ROOT);
                List<Inline> runs = inlineRuns(child);
                if (runs.isEmpty()) {
                    continue;
                }
                if ("dt".equals(childTag)) {
                    blocks.add(Block.text(BlockType.HEADING, 3, runs));
                } else {
                    blocks.add(Block.text(forcedType == null ? BlockType.PARAGRAPH : forcedType, 0, runs));
                }
            }
            return blocks;
        }
        return parseContainerChildren(el, loader, forcedType, sink);
    }

    /** Walks child nodes in order, grouping inline content between block children into paragraphs. */
    private static List<Block> parseContainerChildren(Element container, ResourceLoader loader, BlockType forcedType,
                                                      Map<String, byte[]> sink) {
        List<Block> blocks = new ArrayList<Block>();
        List<Node> inlineBuffer = new ArrayList<Node>();
        for (Node node : new ArrayList<Node>(container.childNodes())) {
            if (node instanceof Element) {
                Element child = (Element) node;
                String tag = child.tagName().toLowerCase(Locale.ROOT);
                if (DROP_TAGS.contains(tag)) {
                    continue;
                }
                if (isBlockLevel(child)) {
                    flushInlineBuffer(inlineBuffer, loader, forcedType, sink, blocks);
                    blocks.addAll(parseElement(child, loader, forcedType, sink));
                    continue;
                }
            }
            inlineBuffer.add(node);
        }
        flushInlineBuffer(inlineBuffer, loader, forcedType, sink, blocks);
        return blocks;
    }

    private static boolean isBlockLevel(Element el) {
        String tag = el.tagName().toLowerCase(Locale.ROOT);
        if (BLOCK_TAGS.contains(tag)) {
            return true;
        }
        return "svg".equals(tag) && !el.select("image, img").isEmpty();
    }

    private static void flushInlineBuffer(List<Node> buffer, ResourceLoader loader, BlockType forcedType,
                                          Map<String, byte[]> sink, List<Block> out) {
        if (buffer.isEmpty()) {
            return;
        }
        Element temp = new Element(org.jsoup.parser.Tag.valueOf("span"), "");
        for (Node node : buffer) {
            temp.appendChild(node.clone());
        }
        buffer.clear();
        List<Inline> runs = inlineRuns(temp);
        if (!runs.isEmpty()) {
            out.add(Block.text(forcedType == null ? BlockType.PARAGRAPH : forcedType, 0, runs));
        }
        addImageBlocks(temp, loader, sink, out);
    }

    private static void addListItem(Element li, ResourceLoader loader, Map<String, byte[]> sink, List<Block> out) {
        Element clone = li.clone();
        clone.select("ul, ol").remove();
        List<Inline> runs = inlineRuns(clone);
        if (!runs.isEmpty()) {
            out.add(Block.text(BlockType.LIST_ITEM, 0, runs));
        }
        addImageBlocks(clone, loader, sink, out);
        for (Element child : li.children()) {
            String tag = child.tagName().toLowerCase(Locale.ROOT);
            if ("ul".equals(tag) || "ol".equals(tag)) {
                for (Element nestedLi : child.children()) {
                    if ("li".equals(nestedLi.tagName().toLowerCase(Locale.ROOT))) {
                        addListItem(nestedLi, loader, sink, out);
                    }
                }
            }
        }
    }

    private static String extractTableText(Element table) {
        StringBuilder sb = new StringBuilder();
        for (Element tr : table.select("tr")) {
            StringBuilder row = new StringBuilder();
            for (Element cell : tr.children()) {
                String tag = cell.tagName().toLowerCase(Locale.ROOT);
                if ("td".equals(tag) || "th".equals(tag)) {
                    String value = normalizeInline(cell.text());
                    if (!value.isEmpty()) {
                        if (row.length() > 0) {
                            row.append("  ·  ");
                        }
                        row.append(value);
                    }
                }
            }
            if (row.length() > 0) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append(row);
            }
        }
        return sb.toString();
    }

    private static List<Inline> inlineRuns(Element root) {
        RunAccumulator acc = new RunAccumulator();
        collectInline(root, false, false, false, acc);
        return acc.finish();
    }

    private static void collectInline(Node node, boolean bold, boolean italic, boolean underline, RunAccumulator acc) {
        if (node instanceof TextNode) {
            acc.append(((TextNode) node).text(), bold, italic, underline);
            return;
        }
        if (!(node instanceof Element)) {
            return;
        }
        Element el = (Element) node;
        String tag = el.tagName().toLowerCase(Locale.ROOT);
        if (INLINE_SKIP.contains(tag)) {
            return;
        }
        if ("br".equals(tag)) {
            acc.append(" ", bold, italic, underline);
            return;
        }
        boolean b = bold;
        boolean i = italic;
        boolean u = underline;
        if ("b".equals(tag) || "strong".equals(tag)) {
            b = true;
        } else if ("i".equals(tag) || "em".equals(tag) || "cite".equals(tag) || "var".equals(tag)) {
            i = true;
        } else if ("u".equals(tag) || "ins".equals(tag)) {
            u = true;
        }
        String style = el.attr("style").toLowerCase(Locale.ROOT).replace(" ", "");
        if (style.contains("font-weight:bold") || style.contains("font-weight:700")
                || style.contains("font-weight:800") || style.contains("font-weight:900")
                || style.contains("font-weight:bolder")) {
            b = true;
        }
        if (style.contains("font-style:italic") || style.contains("font-style:oblique")) {
            i = true;
        }
        if (style.contains("text-decoration:underline") || style.contains("text-decoration-line:underline")) {
            u = true;
        }
        for (Node child : el.childNodes()) {
            collectInline(child, b, i, u, acc);
        }
    }

    private static void addImageBlocks(Element root, ResourceLoader loader, Map<String, byte[]> sink, List<Block> out) {
        for (Element img : root.select("img, image")) {
            String src = firstNonEmpty(img.attr("src"), img.attr("xlink:href"), img.attr("href"), img.attr("data-src"));
            if (src == null) {
                continue;
            }
            byte[] bytes;
            try {
                bytes = loadImageBytes(src, loader);
            } catch (Exception e) {
                AppLog.warn("Unable to load embedded image " + src + ": " + e.getMessage());
                continue;
            }
            if (bytes == null || bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
                continue;
            }
            String key = "img/" + Integer.toHexString(java.util.Arrays.hashCode(bytes)) + "-" + bytes.length + guessExtension(src);
            sink.put(key, bytes);
            out.add(Block.image(key, img.attr("alt")));
        }
    }

    private static byte[] loadImageBytes(String src, ResourceLoader loader) throws IOException {
        String value = src.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (value.startsWith("data:")) {
            int comma = value.indexOf(',');
            if (comma < 0) {
                return null;
            }
            String meta = value.substring(0, comma);
            String payload = value.substring(comma + 1);
            if (meta.toLowerCase(Locale.ROOT).contains(";base64")) {
                try {
                    return java.util.Base64.getMimeDecoder().decode(payload);
                } catch (IllegalArgumentException e) {
                    return null;
                }
            }
            return null;
        }
        if (value.startsWith("http://") || value.startsWith("https://") || value.startsWith("//")) {
            // Importing a book stays offline and deterministic; remote images are never fetched.
            return null;
        }
        return loader == null ? null : loader.load(value);
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v;
            }
        }
        return null;
    }

    private static String guessExtension(String src) {
        String s = src.toLowerCase(Locale.ROOT);
        int q = s.indexOf('?');
        if (q >= 0) {
            s = s.substring(0, q);
        }
        if (s.endsWith(".png")) {
            return ".png";
        }
        if (s.endsWith(".gif")) {
            return ".gif";
        }
        if (s.endsWith(".jpg") || s.endsWith(".jpeg")) {
            return ".jpg";
        }
        return ".img";
    }

    private static boolean isHeadingTag(String tag) {
        return tag.length() == 2 && tag.charAt(0) == 'h' && tag.charAt(1) >= '1' && tag.charAt(1) <= '6';
    }

    static String normalizeInline(String raw) {
        return ParserSupport.stripSpace(raw);
    }

    private static final class RunAccumulator {
        private final List<Inline> runs = new ArrayList<Inline>();
        private boolean bold;
        private boolean italic;
        private boolean underline;
        private boolean hasStyle;
        private final StringBuilder buffer = new StringBuilder();

        void append(String raw, boolean b, boolean i, boolean u) {
            String cleaned = normalizeInline(raw);
            if (cleaned.isEmpty()) {
                return;
            }
            if (hasStyle && (bold != b || italic != i || underline != u)) {
                flush();
            }
            bold = b;
            italic = i;
            underline = u;
            hasStyle = true;
            if (buffer.length() > 0) {
                buffer.append(' ');
            }
            buffer.append(cleaned);
        }

        void flush() {
            if (buffer.length() == 0) {
                return;
            }
            runs.add(new Inline(buffer.toString(), bold, italic, underline));
            buffer.setLength(0);
        }

        List<Inline> finish() {
            flush();
            if (runs.isEmpty()) {
                return runs;
            }
            Inline first = runs.get(0);
            String firstText = first.getText().replaceFirst("^\\s+", "");
            if (firstText.isEmpty()) {
                runs.remove(0);
            } else if (!firstText.equals(first.getText())) {
                runs.set(0, new Inline(firstText, first.isBold(), first.isItalic(), first.isUnderline()));
            }
            if (!runs.isEmpty()) {
                int lastIndex = runs.size() - 1;
                Inline last = runs.get(lastIndex);
                String lastText = last.getText().replaceFirst("\\s+$", "");
                if (lastText.isEmpty()) {
                    runs.remove(lastIndex);
                } else if (!lastText.equals(last.getText())) {
                    runs.set(lastIndex, new Inline(lastText, last.isBold(), last.isItalic(), last.isUnderline()));
                }
            }
            return runs;
        }
    }
}
