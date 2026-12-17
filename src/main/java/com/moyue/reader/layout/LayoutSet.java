package com.moyue.reader.layout;

import java.util.Arrays;
import java.util.List;

/** Result of one reflow: continuous flow, paged layout and the anchor page they were built around. */
public final class LayoutSet {
    private final List<LayoutAtom> atoms;
    private final PagedLayout paged;
    private final ContinuousLayout continuous;
    private final double width;
    private final double height;
    private final int requestedAnchor;
    /** Sorted chapter indices that have at least one atom, paired with their first atom offset. */
    private final int[] chapterIds;
    private final int[] chapterFirstOffsets;
    /** Sorted chapter indices / title offsets used for O(log C) chapter lookup by offset. */
    private final int[] titleChapterIds;
    private final int[] titleOffsets;

    LayoutSet(List<LayoutAtom> atoms, PagedLayout paged, ContinuousLayout continuous,
              double width, double height, int requestedAnchor) {
        this.atoms = atoms;
        this.paged = paged;
        this.continuous = continuous;
        this.width = width;
        this.height = height;
        this.requestedAnchor = requestedAnchor;

        int cap = Math.max(8, atoms.size() / 64);
        int[] chIds = new int[cap];
        int[] chOffsets = new int[cap];
        int chCount = 0;
        int lastChapter = Integer.MIN_VALUE;

        int[] tIds = new int[cap];
        int[] tOffsets = new int[cap];
        int tCount = 0;

        for (int i = 0; i < atoms.size(); i++) {
            LayoutAtom atom = atoms.get(i);
            int ci = atom.chapterIndex;
            if (ci != lastChapter) {
                if (chCount == chIds.length) {
                    chIds = Arrays.copyOf(chIds, chIds.length * 2);
                    chOffsets = Arrays.copyOf(chOffsets, chOffsets.length * 2);
                }
                chIds[chCount] = ci;
                chOffsets[chCount] = atom.offsetStart;
                chCount++;
                lastChapter = ci;
            }
            if (atom.role == LayoutAtom.ROLE_TITLE && (tCount == 0 || tIds[tCount - 1] != ci)) {
                if (tCount == tIds.length) {
                    tIds = Arrays.copyOf(tIds, tIds.length * 2);
                    tOffsets = Arrays.copyOf(tOffsets, tOffsets.length * 2);
                }
                tIds[tCount] = ci;
                tOffsets[tCount] = atom.offsetStart;
                tCount++;
            }
        }
        this.chapterIds = Arrays.copyOf(chIds, chCount);
        this.chapterFirstOffsets = Arrays.copyOf(chOffsets, chCount);
        this.titleChapterIds = Arrays.copyOf(tIds, tCount);
        this.titleOffsets = Arrays.copyOf(tOffsets, tCount);
    }

    public List<LayoutAtom> getAtoms() {
        return atoms;
    }

    public PagedLayout getPaged() {
        return paged;
    }

    public ContinuousLayout getContinuous() {
        return continuous;
    }

    public double getWidth() {
        return width;
    }

    public double getHeight() {
        return height;
    }

    public int getRequestedAnchor() {
        return requestedAnchor;
    }

    /** First offset of a chapter, or 0 when it has no atoms. O(log C). */
    public int chapterStartOffset(int chapterIndex) {
        int idx = Arrays.binarySearch(chapterIds, chapterIndex);
        return idx >= 0 ? chapterFirstOffsets[idx] : 0;
    }

    /** Chapter index covering the given global offset. O(log C). */
    public int chapterIndexForOffset(int offset) {
        if (atoms.isEmpty()) {
            return 0;
        }
        if (titleOffsets.length == 0) {
            return atoms.get(0).chapterIndex;
        }
        int lo = 0;
        int hi = titleOffsets.length - 1;
        int best = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (titleOffsets[mid] <= offset) {
                best = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return best >= 0 ? titleChapterIds[best] : atoms.get(0).chapterIndex;
    }

    /** Index of the atom matching or immediately preceding {@code offset}. O(log N). */
    public int atomIndexForOffset(int offset) {
        int size = atoms.size();
        if (size == 0) {
            return -1;
        }
        int lo = 0;
        int hi = size - 1;
        int best = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int start = atoms.get(mid).offsetStart;
            if (start == offset) {
                // Find the first atom with this exact offsetStart if multiple share it.
                while (mid > 0 && atoms.get(mid - 1).offsetStart == offset) {
                    mid--;
                }
                return mid;
            }
            if (start < offset) {
                best = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return best;
    }
}
