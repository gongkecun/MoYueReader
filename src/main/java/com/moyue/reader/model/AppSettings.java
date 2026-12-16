package com.moyue.reader.model;

/** All persistent user preferences. Boss key modifiers use the normalized bits in BossKey. */
public final class AppSettings {
    public static final int MIN_FONT_SIZE = 9;
    public static final int MAX_FONT_SIZE = 36;
    public static final double MIN_LINE_HEIGHT = 1.1;
    public static final double MAX_LINE_HEIGHT = 2.4;
    /** Smallest window the frame may be dragged to; small enough to show only a few characters. */
    public static final int MIN_WINDOW_WIDTH = 300;
    public static final int MAX_WINDOW_WIDTH = 6000;
    public static final int MIN_WINDOW_HEIGHT = 200;
    public static final int MAX_WINDOW_HEIGHT = 4000;

    private int schemaVersion = 1;
    private int windowWidth = 1360;
    private int windowHeight = 860;
    private boolean windowMaximized = false;

    private String fontFamily = "Microsoft YaHei";
    private int fontSize = 20;
    private double lineHeight = 1.8;

    private String backgroundColor = "#F7F3EA";
    private String textColor = "#2B2925";
    private boolean autoTextColor = true;

    private PageTurnMode pageTurnMode = PageTurnMode.PAGED;
    private boolean showReadingTime = true;

    private String bossKeyLabel = "Ctrl + Shift + H";
    private int bossKeyCode = 72; // H
    private int bossModifiers = 2 | 1; // CTRL | SHIFT
    private int bossNativeCode = -1;

    public static AppSettings defaults() {
        return new AppSettings();
    }

    public AppSettings copy() {
        AppSettings s = new AppSettings();
        s.schemaVersion = schemaVersion;
        s.windowWidth = windowWidth;
        s.windowHeight = windowHeight;
        s.windowMaximized = windowMaximized;
        s.fontFamily = fontFamily;
        s.fontSize = fontSize;
        s.lineHeight = lineHeight;
        s.backgroundColor = backgroundColor;
        s.textColor = textColor;
        s.autoTextColor = autoTextColor;
        s.pageTurnMode = pageTurnMode;
        s.showReadingTime = showReadingTime;
        s.bossKeyLabel = bossKeyLabel;
        s.bossKeyCode = bossKeyCode;
        s.bossModifiers = bossModifiers;
        s.bossNativeCode = bossNativeCode;
        return s;
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public void setSchemaVersion(int schemaVersion) {
        this.schemaVersion = schemaVersion;
    }

    public int getWindowWidth() {
        return windowWidth;
    }

    public void setWindowWidth(int windowWidth) {
        this.windowWidth = windowWidth;
    }

    public int getWindowHeight() {
        return windowHeight;
    }

    public void setWindowHeight(int windowHeight) {
        this.windowHeight = windowHeight;
    }

    public boolean isWindowMaximized() {
        return windowMaximized;
    }

    public void setWindowMaximized(boolean windowMaximized) {
        this.windowMaximized = windowMaximized;
    }

    public String getFontFamily() {
        return fontFamily;
    }

    public void setFontFamily(String fontFamily) {
        this.fontFamily = fontFamily;
    }

    public int getFontSize() {
        return fontSize;
    }

    public void setFontSize(int fontSize) {
        this.fontSize = fontSize;
    }

    public double getLineHeight() {
        return lineHeight;
    }

    public void setLineHeight(double lineHeight) {
        this.lineHeight = lineHeight;
    }

    public String getBackgroundColor() {
        return backgroundColor;
    }

    public void setBackgroundColor(String backgroundColor) {
        this.backgroundColor = backgroundColor;
    }

    public String getTextColor() {
        return textColor;
    }

    public void setTextColor(String textColor) {
        this.textColor = textColor;
    }

    public boolean isAutoTextColor() {
        return autoTextColor;
    }

    public void setAutoTextColor(boolean autoTextColor) {
        this.autoTextColor = autoTextColor;
    }

    public PageTurnMode getPageTurnMode() {
        return pageTurnMode;
    }

    public void setPageTurnMode(PageTurnMode pageTurnMode) {
        this.pageTurnMode = pageTurnMode;
    }

    public boolean isShowReadingTime() {
        return showReadingTime;
    }

    public void setShowReadingTime(boolean showReadingTime) {
        this.showReadingTime = showReadingTime;
    }

    public String getBossKeyLabel() {
        return bossKeyLabel;
    }

    public void setBossKeyLabel(String bossKeyLabel) {
        this.bossKeyLabel = bossKeyLabel;
    }

    public int getBossKeyCode() {
        return bossKeyCode;
    }

    public void setBossKeyCode(int bossKeyCode) {
        this.bossKeyCode = bossKeyCode;
    }

    public int getBossModifiers() {
        return bossModifiers;
    }

    public void setBossModifiers(int bossModifiers) {
        this.bossModifiers = bossModifiers;
    }

    public int getBossNativeCode() {
        return bossNativeCode;
    }

    public void setBossNativeCode(int bossNativeCode) {
        this.bossNativeCode = bossNativeCode;
    }
}
