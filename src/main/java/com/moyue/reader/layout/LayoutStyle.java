package com.moyue.reader.layout;

import java.awt.Font;

/** Immutable text layout parameters derived from user settings and display scale. */
public final class LayoutStyle {
    private final String fontFamily;
    private final String titleFontFamily;
    private final int fontSize;
    private final double lineHeight;

    public LayoutStyle(String fontFamily, String titleFontFamily, int fontSize, double lineHeight) {
        this.fontFamily = fontFamily == null ? "SansSerif" : fontFamily;
        this.titleFontFamily = titleFontFamily == null ? "Serif" : titleFontFamily;
        this.fontSize = Math.max(8, fontSize);
        this.lineHeight = Math.max(1.15, Math.min(2.6, lineHeight));
    }

    public String getFontFamily() {
        return fontFamily;
    }

    public String getTitleFontFamily() {
        return titleFontFamily;
    }

    public int getFontSize() {
        return fontSize;
    }

    public double getLineHeight() {
        return lineHeight;
    }

    public Font bodyFont() {
        return new Font(fontFamily, Font.PLAIN, fontSize);
    }

    public Font titleFont() {
        return new Font(titleFontFamily, Font.BOLD, Math.max(10, Math.round(fontSize * 1.52f)));
    }
}
