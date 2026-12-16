package com.moyue.reader.layout;

import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;

/** One atomic flow element (a text line, an image, a rule or the closing mark) in reading order. */
public final class LayoutAtom {
    public enum Kind {TEXT, IMAGE, RULE, END}

    public static final int ROLE_BODY = 0;
    public static final int ROLE_TITLE = 1;
    public static final int ROLE_HEADING = 2;
    public static final int ROLE_QUOTE = 3;
    public static final int ROLE_LIST = 4;
    public static final int ROLE_END = 5;

    public Kind kind = Kind.TEXT;
    public int role = ROLE_BODY;
    public int chapterIndex;
    /** Global character offset of the first character / anchor represented by this atom. */
    public int offsetStart;
    public int offsetEnd;

    public double marginTop;
    public double marginBottom;
    /** Top spacing used when this atom is the first one on a page (paged mode). */
    public double pageTopInset;
    /** Leading gap that must be kept with the following atom (headings and titles). */
    public boolean keepWithNext;

    public double height;
    /** Absolute Y in the continuous flow (set when the flow layout is built). */
    public double flowY;

    // Text / end atoms
    public TextLayout textLayout;
    public double textX;
    public double baseline;
    public double textWidth;
    public boolean bullet;

    // Image atoms
    public BufferedImage image;
    public double imageX;
    public double imageWidth;
    public double imageHeight;
    public double imageWidthFraction;
    public String placeholderText;

    // Rule atoms
    public double ruleWidth;

    public boolean isTextual() {
        return kind == Kind.TEXT || kind == Kind.END;
    }
}
