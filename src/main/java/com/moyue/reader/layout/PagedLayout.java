package com.moyue.reader.layout;

import java.util.ArrayList;
import java.util.List;

/** Pages produced by packing flow atoms into a fixed content viewport. */
public final class PagedLayout {
    public static final class Placed {
        public final LayoutAtom atom;
        public final double y;

        Placed(LayoutAtom atom, double y) {
            this.atom = atom;
            this.y = y;
        }
    }

    public static final class Page {
        final List<Placed> items = new ArrayList<Placed>();

        public List<Placed> getItems() {
            return items;
        }

        public int firstOffset() {
            return items.isEmpty() ? 0 : items.get(0).atom.offsetStart;
        }

        public int lastOffset() {
            if (items.isEmpty()) {
                return 0;
            }
            Placed last = items.get(items.size() - 1);
            return Math.max(last.atom.offsetStart, last.atom.offsetEnd - 1);
        }
    }

    private final List<Page> pages = new ArrayList<Page>();
    private final int pageCount;
    private final double pageHeight;
    private final double pageWidth;
    private final int anchorOffset;

    PagedLayout(List<Page> builtPages, double pageWidth, double pageHeight, int anchorOffset) {
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
        this.anchorOffset = anchorOffset;
        if (builtPages == null || builtPages.isEmpty()) {
            pages.add(new Page());
        } else {
            pages.addAll(builtPages);
        }
        this.pageCount = pages.size();
    }

    public int getPageCount() {
        return pageCount;
    }

    public double getPageHeight() {
        return pageHeight;
    }

    public double getPageWidth() {
        return pageWidth;
    }

    public Page getPage(int zeroBasedIndex) {
        int idx = Math.max(0, Math.min(pageCount - 1, zeroBasedIndex));
        return pages.get(idx);
    }

    public int firstOffset(int zeroBasedPage) {
        return getPage(zeroBasedPage).firstOffset();
    }

    /** Finds the page that starts with the anchor, falling back to the page containing its offset. O(log P). */
    public int pageForAnchor(int offset) {
        int lo = 0;
        int hi = pageCount - 1;
        int candidate = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int first = pages.get(mid).firstOffset();
            if (first == offset) {
                while (mid > 0 && pages.get(mid - 1).firstOffset() == offset) {
                    mid--;
                }
                return mid;
            }
            if (first < offset) {
                candidate = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        // Check whether candidate page actually contains the offset (it always will for monotonic layouts).
        Page page = pages.get(candidate);
        for (Placed placed : page.items) {
            LayoutAtom atom = placed.atom;
            if (offset >= atom.offsetStart && offset < atom.offsetEnd) {
                return candidate;
            }
        }
        return candidate;
    }

    public boolean pageStartsWith(int zeroBasedPage, int offset) {
        return zeroBasedPage >= 0 && zeroBasedPage < pageCount && pages.get(zeroBasedPage).firstOffset() == offset;
    }

    public int anchorOffset() {
        return anchorOffset;
    }
}
