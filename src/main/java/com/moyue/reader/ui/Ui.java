package com.moyue.reader.ui;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.util.UIScale;
import com.moyue.reader.core.ThemeUtil;

import javax.swing.UIManager;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Graphics2D;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Shared visual language: palette, fonts, scale and rendering hints. */
public final class Ui {
    public static final Color BG = new Color(0xF3, 0xF0, 0xE9);
    public static final Color BG_DEEP = new Color(0xEA, 0xE5, 0xDB);
    public static final Color SURFACE = new Color(0xFF, 0xFD, 0xFA);
    public static final Color SURFACE_ALT = new Color(0xFA, 0xF7, 0xF1);
    public static final Color INK = new Color(0x26, 0x25, 0x20);
    public static final Color INK_SOFT = new Color(0x4B, 0x48, 0x40);
    public static final Color MUTED = new Color(0x82, 0x7C, 0x70);
    public static final Color FAINT = new Color(0xAC, 0xA6, 0x9A);
    public static final Color BORDER = new Color(0xE5, 0xDF, 0xD3);
    public static final Color BORDER_STRONG = new Color(0xD6, 0xCF, 0xC1);
    public static final Color ACCENT = new Color(0x3E, 0x6B, 0x5A);
    public static final Color ACCENT_HOVER = new Color(0x34, 0x5A, 0x4B);
    public static final Color ACCENT_DEEP = new Color(0x2A, 0x49, 0x3D);
    public static final Color ACCENT_SOFT = new Color(0xE7, 0xF0, 0xEB);
    public static final Color ACCENT_LINE = new Color(0xC9, 0xDB, 0xD2);
    public static final Color WARM = new Color(0xC9, 0x96, 0x58);
    public static final Color WARM_SOFT = new Color(0xF7, 0xEC, 0xDD);
    public static final Color DANGER = new Color(0xB3, 0x4A, 0x3E);
    public static final Color DANGER_SOFT = new Color(0xFA, 0xEB, 0xE8);

    private static float scale = 1f;
    private static String uiFamily = "SansSerif";
    private static String serifFamily = "Serif";
    private static String monoFamily = "Monospaced";
    private static Set<String> available = new HashSet<String>();
    private static final ConcurrentHashMap<String, Font> FONT_CACHE = new ConcurrentHashMap<String, Font>();

    private Ui() {
    }

    public static void install() {
        FlatLightLaf.setup();
        String[] names = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        available = new HashSet<String>(names.length * 2);
        for (String name : names) {
            available.add(name.toLowerCase(Locale.ROOT));
        }
        uiFamily = resolveUiFamily();
        serifFamily = resolveSerifFamily();
        monoFamily = resolveMonoFamily();
        scale = UIScale.scale(1f);
        FONT_CACHE.clear();

        UIManager.put("Component.arc", 12);
        UIManager.put("Button.arc", 12);
        UIManager.put("TextComponent.arc", 12);
        UIManager.put("ProgressBar.arc", 12);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.showButtons", false);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new java.awt.Insets(2, 2, 2, 2));
        UIManager.put("ScrollBar.track", new Color(0, 0, 0, 0));
        UIManager.put("ScrollBar.thumb", new Color(0xA9, 0xA2, 0x94, 130));
        UIManager.put("ScrollBar.hoverThumbColor", new Color(0x7E, 0x78, 0x6C, 170));
        UIManager.put("ScrollPane.border", javax.swing.BorderFactory.createEmptyBorder());
        UIManager.put("OptionPane.messageFont", new Font(uiFamily, Font.PLAIN, 14));
        UIManager.put("OptionPane.buttonFont", new Font(uiFamily, Font.PLAIN, 14));
        UIManager.put("ToolTip.font", new Font(uiFamily, Font.PLAIN, 12));
    }

    private static String firstAvailable(String... candidates) {
        for (String candidate : candidates) {
            if (available.contains(candidate.toLowerCase(Locale.ROOT))) {
                return candidate;
            }
        }
        return candidates[candidates.length - 1];
    }

    private static String resolveUiFamily() {
        return firstAvailable("Microsoft YaHei UI", "Microsoft YaHei", "PingFang SC", "Noto Sans CJK SC",
                "Source Han Sans CN", "Source Han Sans SC", "WenQuanYi Micro Hei", "SimHei", "SansSerif");
    }

    private static String resolveSerifFamily() {
        return firstAvailable("Source Han Serif CN", "Source Han Serif SC", "Noto Serif CJK SC", "Songti SC",
                "STSong", "SimSun", "AR PL UMing CN", "Serif");
    }

    private static String resolveMonoFamily() {
        return firstAvailable("JetBrains Mono", "Cascadia Mono", "Consolas", "Menlo", "DejaVu Sans Mono", "Monospaced");
    }

    public static boolean hasFamily(String family) {
        return family != null && (family.startsWith("SansSerif") || family.startsWith("Serif")
                || family.startsWith("Monospaced") || available.contains(family.toLowerCase(Locale.ROOT)));
    }

    public static float scale() {
        return scale <= 0 ? 1f : scale;
    }

    /** Scales a logical pixel value for Java 8 high-DPI environments where FlatLaf applies a user scale. */
    public static int s(int value) {
        return (int) Math.round(value * scale());
    }

    public static float sf(float value) {
        return value * scale();
    }

    public static String uiFamily() {
        return uiFamily;
    }

    public static String serifFamily() {
        return serifFamily;
    }

    public static String monoFamily() {
        return monoFamily;
    }

    /** UI font sizes are expressed in logical pixels and scaled once. */
    public static Font font(int logicalSize, int style) {
        return cachedFont(uiFamily, style, Math.max(8, Math.round(logicalSize * scale())));
    }

    public static Font font(float logicalSize, int style) {
        return cachedFont(uiFamily, style, Math.max(8, Math.round(logicalSize * scale())));
    }

    public static Font serif(float logicalSize, int style) {
        return cachedFont(serifFamily, style, Math.max(8, Math.round(logicalSize * scale())));
    }

    private static Font cachedFont(String family, int style, int pxSize) {
        String key = family + "|" + style + "|" + pxSize;
        Font cached = FONT_CACHE.get(key);
        if (cached == null) {
            cached = new Font(family, style, pxSize);
            FONT_CACHE.putIfAbsent(key, cached);
        }
        return cached;
    }

    /** Binary-search text truncation with ellipsis to avoid O(n^2) string allocations during painting. */
    public static String ellipsize(String text, FontMetrics fm, int maxWidth) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (maxWidth <= 0) {
            return "…";
        }
        if (fm.stringWidth(text) <= maxWidth) {
            return text;
        }
        String suffix = "…";
        int suffixW = fm.stringWidth(suffix);
        if (suffixW >= maxWidth) {
            return suffix;
        }
        int lo = 0;
        int hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (fm.stringWidth(text.substring(0, mid)) + suffixW <= maxWidth) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return text.substring(0, lo) + suffix;
    }

    public static Color alpha(Color color, double alpha) {
        int a = (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), a);
    }

    public static Color mix(Color a, Color b, double ratio) {
        return ThemeUtil.mix(a, b, ratio);
    }

    public static void enableQuality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    /** Resolves the stored reading font against fonts actually installed on this machine. */
    public static String resolveReadingFamily(String requested) {
        if (requested != null && hasFamily(requested)) {
            return requested;
        }
        if (requested == null) {
            return uiFamily;
        }
        String lower = requested.toLowerCase(Locale.ROOT);
        if (lower.contains("kai") || lower.contains("楷")) {
            return firstAvailable("KaiTi", "STKaiti", "Kaiti SC", "AR PL UKai CN", "FZKai-Z03", "Noto Serif CJK SC",
                    "SimSun", "Serif");
        }
        if (lower.contains("song") || lower.contains("simsun") || lower.contains("serif") || lower.contains("宋")) {
            return firstAvailable("SimSun", "Songti SC", "STSong", "Noto Serif CJK SC", "Source Han Serif CN",
                    "AR PL UMing CN", "Serif");
        }
        if (lower.contains("fang") || lower.contains("仿")) {
            return firstAvailable("FangSong", "STFangsong", "FangSong_GB2312", "KaiTi", "Noto Serif CJK SC", "Serif");
        }
        if (lower.contains("hei") || lower.contains("黑") || lower.contains("yahei") || lower.contains("sans")) {
            return firstAvailable("Microsoft YaHei", "Noto Sans CJK SC", "Source Han Sans CN", "WenQuanYi Micro Hei",
                    "WenQuanYi Zen Hei", "SimHei", "SansSerif");
        }
        if (lower.contains("mono") || lower.contains("consol")) {
            return monoFamily;
        }
        return uiFamily;
    }

    public static String[] availableFontInfo() {
        return new String[]{uiFamily, serifFamily, monoFamily, Arrays.toString(new String[]{String.valueOf(available.size())})};
    }
}
