package com.moyue.reader.core;

import java.awt.Color;

/** Colour parsing and readable foreground selection shared by settings, shelf covers and reader. */
public final class ThemeUtil {
    public static final class Preset {
        public final String name;
        public final String background;
        public final String text;
        public final String note;

        public Preset(String name, String background, String text, String note) {
            this.name = name;
            this.background = background;
            this.text = text;
            this.note = note;
        }
    }

    public static final Preset[] PRESETS = new Preset[]{
            new Preset("纸韵", "#F7F3EA", "#2B2925", "温暖纸白"),
            new Preset("纯白", "#FFFFFF", "#1F2328", "清爽明亮"),
            new Preset("护眼", "#CCE8CF", "#1F2E22", "淡绿护眼"),
            new Preset("暖杏", "#F6E7D8", "#3F2D22", "柔暖杏色"),
            new Preset("晴空", "#E6F0FA", "#1D2B3A", "淡天蓝"),
            new Preset("樱粉", "#FBEAF0", "#3D2731", "淡樱花粉"),
            new Preset("夜读", "#1E2228", "#D9DEE7", "深灰夜间"),
            new Preset("墨黑", "#111315", "#E6E1D8", "纯黑 OLED")
    };

    private ThemeUtil() {
    }

    public static boolean isValidHex(String value) {
        if (value == null) {
            return false;
        }
        String s = value.trim();
        return s.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})");
    }

    public static Color parse(String value, Color fallback) {
        if (!isValidHex(value)) {
            return fallback;
        }
        String s = value.trim().substring(1);
        if (s.length() == 3) {
            s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        }
        return new Color(Integer.parseInt(s, 16));
    }

    public static String toHex(Color color) {
        return String.format("#%02X%02X%02X", color.getRed(), color.getGreen(), color.getBlue());
    }

    public static double luminance(Color c) {
        return 0.2126 * channel(c.getRed()) + 0.7152 * channel(c.getGreen()) + 0.0722 * channel(c.getBlue());
    }

    private static double channel(int value) {
        double v = value / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    public static double contrastRatio(Color a, Color b) {
        double la = luminance(a);
        double lb = luminance(b);
        double hi = Math.max(la, lb);
        double lo = Math.min(la, lb);
        return (hi + 0.05) / (lo + 0.05);
    }

    /**
     * Default mapping: dark backgrounds get a soft paper-white ink, light backgrounds get a near-black
     * ink. The candidate with the higher WCAG contrast wins, so tinted backgrounds remain readable.
     */
    public static String readableTextFor(String backgroundHex) {
        Color bg = parse(backgroundHex, Color.WHITE);
        return readableTextFor(bg);
    }

    public static String readableTextFor(Color bg) {
        Color lightInk = new Color(0xF1, 0xEE, 0xE6);
        Color darkInk = new Color(0x24, 0x22, 0x1E);
        double lightContrast = contrastRatio(bg, lightInk);
        double darkContrast = contrastRatio(bg, darkInk);
        return lightContrast >= darkContrast ? toHex(lightInk) : toHex(darkInk);
    }

    public static Color alpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    public static Color mix(Color a, Color b, double ratio) {
        double r = Math.max(0, Math.min(1, ratio));
        return new Color(
                (int) Math.round(a.getRed() * (1 - r) + b.getRed() * r),
                (int) Math.round(a.getGreen() * (1 - r) + b.getGreen() * r),
                (int) Math.round(a.getBlue() * (1 - r) + b.getBlue() * r));
    }
}
