package com.moyue.reader.parser;

import com.moyue.reader.core.AppLog;
import com.moyue.reader.model.Block;
import com.moyue.reader.model.BlockType;
import com.moyue.reader.model.Book;
import com.moyue.reader.model.BookFormat;
import com.moyue.reader.model.Chapter;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * EPUB 2/3 parser: reads OPF metadata, spine, EPUB3 navigation or EPUB2 NCX, extracts formatted
 * chapters and embeds referenced images. XML parsing disables external entities and DTD loading.
 */
public final class EpubParser {
    private static final int MAX_ENTRY_BYTES = 40 * 1024 * 1024;
    private static final int MAX_COVER_BYTES = 30 * 1024 * 1024;
    private static final Set<String> BLOCK_CHILD_TAGS = new HashSet<String>(Arrays.asList(
            "p", "div", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6",
            "blockquote", "ul", "ol", "pre", "table", "figure", "hr"));

    private EpubParser() {
    }

    public static Book parse(Path file, String titleHint) throws IOException {
        ZipFile zip = null;
        try {
            zip = new ZipFile(file.toFile());
            final ZipFile zipFile = zip;
            Map<String, ZipEntry> entries = indexEntries(zipFile);
            byte[] containerBytes = readEntry(zip, entries, "META-INF/container.xml");
            if (containerBytes == null) {
                throw new IOException("不是有效的 EPUB：缺少 META-INF/container.xml");
            }
            org.w3c.dom.Document container = SecureXml.parse(new ByteArrayInputStream(containerBytes));
            org.w3c.dom.Element rootfile = SecureXml.firstDescendant(container.getDocumentElement(), "rootfile");
            if (rootfile == null || SecureXml.attr(rootfile, "full-path").isEmpty()) {
                throw new IOException("不是有效的 EPUB：container.xml 中缺少 rootfile");
            }
            String opfPath = PathUtil.normalize(PathUtil.decodePercent(SecureXml.attr(rootfile, "full-path")));
            byte[] opfBytes = readEntry(zip, entries, opfPath);
            if (opfBytes == null) {
                throw new IOException("EPUB 内容包缺失：" + opfPath);
            }
            org.w3c.dom.Document opf = SecureXml.parse(new ByteArrayInputStream(opfBytes));
            org.w3c.dom.Element packageEl = opf.getDocumentElement();

            Book book = new Book();
            book.setTitle(titleHint);
            book.setFormat(BookFormat.EPUB);

            // Metadata
            org.w3c.dom.Element metadata = SecureXml.firstDescendant(packageEl, "metadata");
            if (metadata != null) {
                List<org.w3c.dom.Element> titles = SecureXml.descendants(metadata, "title");
                for (org.w3c.dom.Element t : titles) {
                    String value = SecureXml.text(t);
                    if (!value.isEmpty()) {
                        if (titleHint == null || titleHint.trim().isEmpty()) {
                            book.setTitle(value);
                        }
                        break;
                    }
                }
                for (org.w3c.dom.Element c : SecureXml.descendants(metadata, "creator")) {
                    String value = SecureXml.text(c);
                    if (!value.isEmpty()) {
                        book.setAuthor(value);
                        break;
                    }
                }
            }

            // Manifest
            org.w3c.dom.Element manifest = SecureXml.firstDescendant(packageEl, "manifest");
            Map<String, ManifestItem> manifestById = new LinkedHashMap<String, ManifestItem>();
            if (manifest != null) {
                for (org.w3c.dom.Element itemEl : SecureXml.descendants(manifest, "item")) {
                    ManifestItem item = new ManifestItem();
                    item.id = SecureXml.attr(itemEl, "id");
                    item.path = PathUtil.resolve(opfPath, SecureXml.attr(itemEl, "href"));
                    item.mediaType = SecureXml.attr(itemEl, "media-type").toLowerCase(Locale.ROOT);
                    item.properties = SecureXml.attr(itemEl, "properties");
                    if (!item.id.isEmpty() && item.path != null) {
                        manifestById.put(item.id, item);
                    }
                }
            }

            // Spine
            org.w3c.dom.Element spineEl = SecureXml.firstDescendant(packageEl, "spine");
            String ncxId = spineEl == null ? "" : SecureXml.attr(spineEl, "toc");
            List<ManifestItem> spineItems = new ArrayList<ManifestItem>();
            Set<String> spinePaths = new HashSet<String>();
            if (spineEl != null) {
                for (org.w3c.dom.Element ref : SecureXml.descendants(spineEl, "itemref")) {
                    ManifestItem item = manifestById.get(SecureXml.attr(ref, "idref"));
                    if (item == null) {
                        continue;
                    }
                    String linear = SecureXml.attr(ref, "linear");
                    if ("no".equalsIgnoreCase(linear) && spineHasLinear(spineEl, manifestById)) {
                        continue;
                    }
                    if (spinePaths.add(item.path)) {
                        spineItems.add(item);
                    }
                }
            }

            // Explicit cover image
            ManifestItem coverItem = findCoverItem(manifestById, metadata);
            if (coverItem != null) {
                byte[] cover = readEntry(zip, entries, coverItem.path, MAX_COVER_BYTES);
                if (cover != null) {
                    book.setCoverBytes(cover);
                }
            }

            // Navigation (EPUB3 nav first, then NCX)
            List<TocEntry> toc = new ArrayList<TocEntry>();
            ManifestItem navItem = null;
            for (ManifestItem item : manifestById.values()) {
                if (hasToken(item.properties, "nav")) {
                    navItem = item;
                    break;
                }
            }
            if (navItem != null) {
                byte[] navBytes = readEntry(zip, entries, navItem.path);
                if (navBytes != null) {
                    toc = parseNav(navItem.path, navBytes);
                }
            }
            if (toc.isEmpty()) {
                ManifestItem ncxItem = manifestById.get(ncxId);
                if (ncxItem == null) {
                    for (ManifestItem item : manifestById.values()) {
                        if ("application/x-dtbncx+xml".equals(item.mediaType)) {
                            ncxItem = item;
                            break;
                        }
                    }
                }
                if (ncxItem != null) {
                    byte[] ncxBytes = readEntry(zip, entries, ncxItem.path);
                    if (ncxBytes != null) {
                        toc = parseNcx(ncxItem.path, ncxBytes);
                    }
                }
            }

            // Group TOC entries by spine document
            Map<String, List<TocEntry>> tocByDoc = new HashMap<String, List<TocEntry>>();
            Set<String> knownPaths = new HashSet<String>();
            for (ManifestItem item : spineItems) {
                knownPaths.add(item.path);
            }
            for (TocEntry entry : toc) {
                if (entry.path != null && knownPaths.contains(entry.path)) {
                    List<TocEntry> list = tocByDoc.get(entry.path);
                    if (list == null) {
                        list = new ArrayList<TocEntry>();
                        tocByDoc.put(entry.path, list);
                    }
                    list.add(entry);
                }
            }

            // Parse spine documents
            int spineIndex = 0;
            for (ManifestItem item : spineItems) {
                if (item.path.equals(navItem == null ? null : navItem.path)) {
                    continue;
                }
                if (!isHtmlDocument(item)) {
                    continue;
                }
                byte[] docBytes = readEntry(zip, entries, item.path);
                if (docBytes == null) {
                    continue;
                }
                List<TocEntry> docToc = tocByDoc.get(item.path);
                int tocCount = docToc == null ? 0 : docToc.size();
                Document jsoupDoc = Jsoup.parse(new ByteArrayInputStream(docBytes), null, "");
                Element body = jsoupDoc.body();
                if (body == null) {
                    continue;
                }
                if (tocCount > 1) {
                    flattenAnchoredWrappers(body);
                }
                final String docPath = item.path;
                HtmlExtractor.ResourceLoader loader = new HtmlExtractor.ResourceLoader() {
                    @Override
                    public byte[] load(String href) throws IOException {
                        String resolved = PathUtil.resolve(docPath, href);
                        if (resolved == null) {
                            return null;
                        }
                        return readEntry(zipFile, entries, resolved);
                    }
                };
                List<HtmlExtractor.TopChunk> chunks = HtmlExtractor.extractTopChunks(body, loader, book.getResources());
                List<Element> topElements = new ArrayList<Element>();
                List<List<Block>> blocksByTop = new ArrayList<List<Block>>();
                int nonEmpty = 0;
                for (HtmlExtractor.TopChunk chunk : chunks) {
                    topElements.add(chunk.element);
                    blocksByTop.add(chunk.blocks);
                    for (Block b : chunk.blocks) {
                        if (!b.isBlankText()) {
                            nonEmpty++;
                            break;
                        }
                    }
                }
                if (nonEmpty == 0) {
                    spineIndex++;
                    continue;
                }

                if (docToc == null || docToc.isEmpty()) {
                    List<Block> all = concat(blocksByTop, 0, blocksByTop.size());
                    String heading = ParserSupport.firstHeadingTitle(all);
                    String title;
                    if (heading != null) {
                        title = heading;
                        ParserSupport.removeDuplicateHeading(all, title);
                    } else if (containsImageOnly(all) && spineIndex == 0) {
                        title = "封面";
                    } else {
                        title = "正文 " + (spineIndex + 1);
                    }
                    if (!all.isEmpty()) {
                        book.getChapters().add(new Chapter(title, all));
                    }
                } else {
                    book.getChapters().addAll(buildChaptersForDoc(body, topElements, blocksByTop, docToc));
                }
                spineIndex++;
            }

            if (book.getChapters().isEmpty()) {
                throw new IOException("EPUB 中没有可阅读的正文内容");
            }
            book.assignOffsets();
            return book;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("EPUB 解析失败：" + e.getMessage(), e);
        } finally {
            closeQuietly(zip);
        }
    }

    private static boolean spineHasLinear(org.w3c.dom.Element spineEl, Map<String, ManifestItem> manifestById) {
        for (org.w3c.dom.Element ref : SecureXml.descendants(spineEl, "itemref")) {
            if (manifestById.containsKey(SecureXml.attr(ref, "idref"))
                    && !"no".equalsIgnoreCase(SecureXml.attr(ref, "linear"))) {
                return true;
            }
        }
        return false;
    }

    private static List<Chapter> buildChaptersForDoc(Element body, List<Element> topElements, List<List<Block>> blocksByTop,
                                                     List<TocEntry> tocEntries) {
        // Resolve each TOC entry to a top-level block index, then de-duplicate identical starts.
        final List<MappedToc> mapped = new ArrayList<MappedToc>();
        int order = 0;
        for (TocEntry e : tocEntries) {
            MappedToc m = new MappedToc();
            m.entry = e;
            m.order = order++;
            m.start = findTopIndex(body, topElements, e.fragment);
            mapped.add(m);
        }
        Collections.sort(mapped, new Comparator<MappedToc>() {
            @Override
            public int compare(MappedToc a, MappedToc b) {
                int c = Integer.compare(a.start, b.start);
                return c != 0 ? c : Integer.compare(a.order, b.order);
            }
        });
        List<MappedToc> unique = new ArrayList<MappedToc>();
        int lastStart = -1;
        for (MappedToc m : mapped) {
            if (m.start != lastStart) {
                unique.add(m);
                lastStart = m.start;
            }
        }
        List<Chapter> chapters = new ArrayList<Chapter>();
        for (int i = 0; i < unique.size(); i++) {
            MappedToc current = unique.get(i);
            int end = i + 1 < unique.size() ? unique.get(i + 1).start : blocksByTop.size();
            List<Block> blocks = concat(blocksByTop, current.start, Math.max(current.start, end));
            String title = ParserSupport.stripSpace(current.entry.title);
            if (title.isEmpty()) {
                String heading = ParserSupport.firstHeadingTitle(blocks);
                title = heading != null ? heading : "正文";
            }
            ParserSupport.removeDuplicateHeading(blocks, title);
            if (!blocks.isEmpty()) {
                chapters.add(new Chapter(title, blocks));
            }
        }
        if (chapters.isEmpty()) {
            // Anchor metadata can be stale; never lose the document's readable text.
            List<Block> all = concat(blocksByTop, 0, blocksByTop.size());
            if (!all.isEmpty()) {
                String heading = ParserSupport.firstHeadingTitle(all);
                String title = heading != null ? heading : ParserSupport.stripSpace(tocEntries.get(0).title);
                if (title.isEmpty()) {
                    title = "正文";
                }
                ParserSupport.removeDuplicateHeading(all, title);
                chapters.add(new Chapter(title, all));
            }
        }
        return chapters;
    }

    private static boolean containsImageOnly(List<Block> blocks) {
        boolean image = false;
        for (Block b : blocks) {
            if (b.getType() == BlockType.IMAGE) {
                image = true;
            } else if (!b.isBlankText() && b.getType() != BlockType.RULE) {
                return false;
            }
        }
        return image;
    }

    private static int findTopIndex(Element body, List<Element> topElements, String fragment) {
        if (fragment == null || fragment.isEmpty() || topElements.isEmpty()) {
            return 0;
        }
        Element target = null;
        try {
            target = body.getElementById(fragment);
        } catch (RuntimeException ignored) {
            // fall through to name anchors
        }
        if (target == null) {
            for (Element a : body.select("a[name]")) {
                if (fragment.equals(a.attr("name"))) {
                    target = a;
                    break;
                }
            }
        }
        if (target == null) {
            return 0;
        }
        org.jsoup.nodes.Node current = target;
        while (current != null && current.parent() != null && current.parent() != body) {
            current = current.parent();
        }
        if (current instanceof Element) {
            int idx = topElements.indexOf(current);
            if (idx >= 0) {
                return idx;
            }
        }
        return 0;
    }

    /**
     * When several TOC entries point into one document, wrappers such as a single chapter div would hide
     * anchor boundaries. We unwrap wrapper elements that contain block children and no direct text.
     */
    private static void flattenAnchoredWrappers(Element body) {
        for (int pass = 0; pass < 40; pass++) {
            boolean changed = false;
            for (Element child : new ArrayList<Element>(body.children())) {
                if (!isWrapperTag(child)) {
                    continue;
                }
                if (!hasNonWhitespaceDirectText(child) && hasBlockElementChild(child)) {
                    child.unwrap();
                    changed = true;
                }
            }
            if (!changed) {
                break;
            }
        }
    }

    private static boolean isWrapperTag(Element el) {
        String tag = el.tagName().toLowerCase(Locale.ROOT);
        return "div".equals(tag) || "section".equals(tag) || "article".equals(tag) || "main".equals(tag)
                || "center".equals(tag) || "header".equals(tag) || "footer".equals(tag) || "aside".equals(tag);
    }

    private static boolean hasNonWhitespaceDirectText(Element el) {
        for (org.jsoup.nodes.Node n : el.childNodes()) {
            if (n instanceof org.jsoup.nodes.TextNode && !((org.jsoup.nodes.TextNode) n).text().trim().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasBlockElementChild(Element el) {
        for (Element child : el.children()) {
            String tag = child.tagName().toLowerCase(Locale.ROOT);
            if (BLOCK_CHILD_TAGS.contains(tag)) {
                return true;
            }
        }
        return false;
    }

    private static List<Block> concat(List<List<Block>> blocksByTop, int from, int to) {
        List<Block> result = new ArrayList<Block>();
        for (int i = Math.max(0, from); i < to && i < blocksByTop.size(); i++) {
            result.addAll(blocksByTop.get(i));
        }
        return result;
    }

    private static boolean isHtmlDocument(ManifestItem item) {
        String path = item.path.toLowerCase(Locale.ROOT);
        return "application/xhtml+xml".equals(item.mediaType) || "text/html".equals(item.mediaType)
                || path.endsWith(".xhtml") || path.endsWith(".html") || path.endsWith(".htm");
    }

    private static boolean hasToken(String properties, String token) {
        if (properties == null || properties.isEmpty()) {
            return false;
        }
        int len = properties.length();
        int tLen = token.length();
        int i = 0;
        while (i < len) {
            while (i < len && Character.isWhitespace(properties.charAt(i))) {
                i++;
            }
            int start = i;
            while (i < len && !Character.isWhitespace(properties.charAt(i))) {
                i++;
            }
            if (i - start == tLen && properties.regionMatches(start, token, 0, tLen)) {
                return true;
            }
        }
        return false;
    }

    private static ManifestItem findCoverItem(Map<String, ManifestItem> items, org.w3c.dom.Element metadata) {
        for (ManifestItem item : items.values()) {
            if (hasToken(item.properties, "cover-image") && item.mediaType.startsWith("image/")) {
                return item;
            }
        }
        if (metadata != null) {
            for (org.w3c.dom.Element meta : SecureXml.descendants(metadata, "meta")) {
                if ("cover".equalsIgnoreCase(SecureXml.attr(meta, "name"))) {
                    ManifestItem item = items.get(SecureXml.attr(meta, "content"));
                    if (item != null && item.mediaType.startsWith("image/")) {
                        return item;
                    }
                }
            }
        }
        for (ManifestItem item : items.values()) {
            String id = item.id.toLowerCase(Locale.ROOT);
            String path = item.path.toLowerCase(Locale.ROOT);
            if (item.mediaType.startsWith("image/") && (id.contains("cover") || path.contains("cover"))) {
                return item;
            }
        }
        return null;
    }

    private static List<TocEntry> parseNav(String navPath, byte[] bytes) {
        List<TocEntry> entries = new ArrayList<TocEntry>();
        try {
            Document doc = Jsoup.parse(new ByteArrayInputStream(bytes), null, "");
            Element tocNav = null;
            for (Element nav : doc.select("nav")) {
                String type = nav.attr("epub:type");
                if (type.isEmpty()) {
                    for (org.jsoup.nodes.Attribute attr : nav.attributes()) {
                        if (attr.getKey().toLowerCase(Locale.ROOT).endsWith(":type")) {
                            type = attr.getValue();
                            break;
                        }
                    }
                }
                if (type != null && type.toLowerCase(Locale.ROOT).contains("toc")) {
                    tocNav = nav;
                    break;
                }
            }
            if (tocNav == null) {
                tocNav = doc.selectFirst("nav");
            }
            if (tocNav == null) {
                return entries;
            }
            Element list = null;
            for (Element child : tocNav.children()) {
                String tag = child.tagName().toLowerCase(Locale.ROOT);
                if ("ol".equals(tag) || "ul".equals(tag)) {
                    list = child;
                    break;
                }
            }
            if (list != null) {
                walkNavList(navPath, list, 0, entries);
            }
        } catch (Exception e) {
            AppLog.warn("Failed to parse EPUB nav document: " + e.getMessage());
        }
        return entries;
    }

    private static void walkNavList(String navPath, Element list, int depth, List<TocEntry> entries) {
        if (depth > 12) {
            return;
        }
        for (Element li : list.children()) {
            if (!"li".equals(li.tagName().toLowerCase(Locale.ROOT))) {
                continue;
            }
            Element directLink = null;
            for (Element child : li.children()) {
                if ("a".equals(child.tagName().toLowerCase(Locale.ROOT)) && !child.attr("href").trim().isEmpty()) {
                    directLink = child;
                    break;
                }
            }
            if (directLink != null) {
                String href = directLink.attr("href");
                String resolved = PathUtil.resolve(navPath, href);
                String title = ParserSupport.stripSpace(directLink.text());
                if (resolved != null && !title.isEmpty()) {
                    TocEntry entry = new TocEntry();
                    entry.title = title;
                    entry.path = resolved;
                    entry.fragment = PathUtil.fragment(href);
                    entry.depth = depth;
                    entries.add(entry);
                }
            }
            for (Element child : li.children()) {
                String tag = child.tagName().toLowerCase(Locale.ROOT);
                if ("ol".equals(tag) || "ul".equals(tag)) {
                    walkNavList(navPath, child, depth + 1, entries);
                }
            }
        }
    }

    private static List<TocEntry> parseNcx(String ncxPath, byte[] bytes) {
        List<TocEntry> entries = new ArrayList<TocEntry>();
        try {
            org.w3c.dom.Document doc = SecureXml.parse(new ByteArrayInputStream(bytes));
            org.w3c.dom.Element navMap = SecureXml.firstDescendant(doc.getDocumentElement(), "navMap");
            if (navMap != null) {
                walkNcxPoints(ncxPath, navMap, 0, entries);
            }
        } catch (Exception e) {
            AppLog.warn("Failed to parse EPUB NCX: " + e.getMessage());
        }
        return entries;
    }

    private static void walkNcxPoints(String ncxPath, org.w3c.dom.Element parent, int depth, List<TocEntry> entries) {
        if (depth > 12) {
            return;
        }
        for (org.w3c.dom.Element point : SecureXml.directChildren(parent, "navPoint")) {
            String title = "";
            org.w3c.dom.Element label = SecureXml.directChildren(point, "navLabel").isEmpty()
                    ? null : SecureXml.directChildren(point, "navLabel").get(0);
            if (label != null) {
                org.w3c.dom.Element textEl = SecureXml.firstDescendant(label, "text");
                title = SecureXml.text(textEl);
            }
            List<org.w3c.dom.Element> contentList = SecureXml.directChildren(point, "content");
            if (!contentList.isEmpty() && !title.isEmpty()) {
                String src = SecureXml.attr(contentList.get(0), "src");
                String resolved = PathUtil.resolve(ncxPath, src);
                if (resolved != null) {
                    TocEntry entry = new TocEntry();
                    entry.title = title;
                    entry.path = resolved;
                    entry.fragment = PathUtil.fragment(src);
                    entry.depth = depth;
                    entries.add(entry);
                }
            }
            walkNcxPoints(ncxPath, point, depth + 1, entries);
        }
    }

    private static Map<String, ZipEntry> indexEntries(ZipFile zip) {
        Map<String, ZipEntry> map = new HashMap<String, ZipEntry>();
        Enumeration<? extends ZipEntry> en = zip.entries();
        while (en.hasMoreElements()) {
            ZipEntry entry = en.nextElement();
            if (entry.isDirectory()) {
                continue;
            }
            map.put(PathUtil.normalize(entry.getName()), entry);
            String decoded = PathUtil.normalize(PathUtil.decodePercent(entry.getName()));
            if (!map.containsKey(decoded)) {
                map.put(decoded, entry);
            }
        }
        return map;
    }

    private static byte[] readEntry(ZipFile zip, Map<String, ZipEntry> entries, String path) throws IOException {
        return readEntry(zip, entries, path, MAX_ENTRY_BYTES);
    }

    private static byte[] readEntry(ZipFile zip, Map<String, ZipEntry> entries, String path, int maxBytes) throws IOException {
        if (path == null) {
            return null;
        }
        String key = PathUtil.normalize(path);
        ZipEntry entry = entries.get(key);
        if (entry == null) {
            entry = entries.get(PathUtil.normalize(PathUtil.decodePercent(key)));
        }
        if (entry == null) {
            return null;
        }
        if (entry.getSize() > maxBytes) {
            AppLog.warn("Skip oversized EPUB entry: " + key);
            return null;
        }
        InputStream in = zip.getInputStream(entry);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) >= 0) {
                total += read;
                if (total > maxBytes) {
                    AppLog.warn("Skip oversized EPUB entry: " + key);
                    return null;
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (IOException ignored) {
                // nothing useful to do
            }
        }
    }

    private static final class ManifestItem {
        String id;
        String path;
        String mediaType;
        String properties;
    }

    private static final class TocEntry {
        String title;
        String path;
        String fragment;
        int depth;
    }

    private static final class MappedToc {
        TocEntry entry;
        int order;
        int start;
    }
}
