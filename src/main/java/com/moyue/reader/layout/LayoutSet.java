package com.moyue.reader.layout;

import java.util.List;

/** Result of one reflow: continuous flow, paged layout and the anchor page they were built around. */
public final class LayoutSet {
    private final List<LayoutAtom> atoms;
    private final PagedLayout paged;
    private final ContinuousLayout continuous;
    private final double width;
    private final double height;
    private final int requestedAnchor;

    LayoutSet(List<LayoutAtom> atoms, PagedLayout paged, ContinuousLayout continuous,
              double width, double height, int requestedAnchor) {
        this.atoms = atoms;
        this.paged = paged;
        this.continuous = continuous;
        this.width = width;
        this.height = height;
        this.requestedAnchor = requestedAnchor;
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

    /** First offset of a chapter, or 0 when it has no atoms. */
    public int chapterStartOffset(int chapterIndex) {
        for (LayoutAtom atom : atoms) {
            if (atom.chapterIndex == chapterIndex) {
                return atom.offsetStart;
            }
        }
        return 0;
    }

    public int chapterIndexForOffset(int offset) {
        if (atoms.isEmpty()) {
            return 0;
        }
        int bestChapter = atoms.get(0).chapterIndex;
        for (LayoutAtom atom : atoms) {
            if (atom.chapterIndex != bestChapter && atom.role == LayoutAtom.ROLE_TITLE) {
                if (atom.offsetStart <= offset) {
                    bestChapter = atom.chapterIndex;
                } else {
                    break;
                }
            }
        }
        return bestChapter;
    }
}
