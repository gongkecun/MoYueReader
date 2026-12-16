package com.moyue.reader.layout;

import java.util.List;

/** Continuous vertical flow used by smooth wheel scrolling. */
public final class ContinuousLayout {
    private final List<LayoutAtom> atoms;
    private final double totalHeight;
    private final double viewportHeight;
    private final double pageHeightForCounter;

    ContinuousLayout(List<LayoutAtom> atoms, double totalHeight, double viewportHeight) {
        this.atoms = atoms;
        this.viewportHeight = Math.max(1.0, viewportHeight);
        this.totalHeight = Math.max(totalHeight, this.viewportHeight);
        this.pageHeightForCounter = this.viewportHeight;
    }

    public List<LayoutAtom> getAtoms() {
        return atoms;
    }

    public double getTotalHeight() {
        return totalHeight;
    }

    public double getViewportHeight() {
        return viewportHeight;
    }

    public double maxScrollY() {
        return Math.max(0.0, totalHeight - viewportHeight);
    }

    /** Index of the first atom whose bottom is still visible below the top edge. */
    public int firstVisibleIndex(double scrollY) {
        if (atoms.isEmpty()) {
            return -1;
        }
        int lo = 0;
        int hi = atoms.size() - 1;
        int result = atoms.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            LayoutAtom atom = atoms.get(mid);
            if (atom.flowY + atom.height > scrollY + 0.5) {
                result = mid;
                hi = mid - 1;
            } else {
                lo = mid + 1;
            }
        }
        return result;
    }

    public double topOf(int atomIndex) {
        if (atoms.isEmpty()) {
            return 0.0;
        }
        int idx = Math.max(0, Math.min(atoms.size() - 1, atomIndex));
        return atoms.get(idx).flowY;
    }

    public int getPageCount() {
        return Math.max(1, (int) Math.ceil(totalHeight / pageHeightForCounter));
    }

    public int pageForScroll(double scrollY) {
        double max = maxScrollY();
        if (scrollY >= max - 0.5) {
            return getPageCount();
        }
        int page = (int) Math.floor((Math.max(0.0, scrollY) + 0.5) / pageHeightForCounter) + 1;
        return Math.max(1, Math.min(getPageCount(), page));
    }
}
