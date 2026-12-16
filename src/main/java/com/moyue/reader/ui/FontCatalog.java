package com.moyue.reader.ui;

import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Cross-platform reading font choices resolved to families installed on the current system. */
public final class FontCatalog {
    public static final class Option {
        public final String id;
        public final String label;
        public final String description;
        public final String family;

        Option(String id, String label, String description, String family) {
            this.id = id;
            this.label = label;
            this.description = description;
            this.family = family;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private static List<Option> options;

    private FontCatalog() {
    }

    public static synchronized List<Option> options() {
        if (options == null) {
            options = new ArrayList<Option>();
            options.add(new Option("sans", "现代黑体", "屏幕阅读清晰利落",
                    Ui.resolveReadingFamily("Microsoft YaHei")));
            options.add(new Option("serif", "典雅宋体", "纸书般的衬线质感",
                    Ui.resolveReadingFamily("SimSun")));
            options.add(new Option("kai", "手写楷体", "舒展温润，适合慢读",
                    Ui.resolveReadingFamily("KaiTi")));
            options.add(new Option("fangsong", "清秀仿宋", "笔画匀称，古雅清爽",
                    Ui.resolveReadingFamily("FangSong")));
            options.add(new Option("hei", "沉稳黑体", "笔画厚重，层次分明",
                    Ui.resolveReadingFamily("SimHei")));
            options.add(new Option("mono", "等宽字体", "适合代码与英文文本",
                    Ui.resolveReadingFamily("Consolas")));
            // De-duplicate families while preserving order and friendly labels.
            Map<String, Option> unique = new LinkedHashMap<String, Option>();
            for (Option option : options) {
                String key = option.family.toLowerCase(Locale.ROOT);
                if (!unique.containsKey(key)) {
                    unique.put(key, option);
                }
            }
            options = new ArrayList<Option>(unique.values());
        }
        return options;
    }

    public static String resolveFamily(String stored) {
        String family = Ui.resolveReadingFamily(stored);
        for (Option option : options()) {
            if (option.family.equalsIgnoreCase(family)) {
                return option.family;
            }
        }
        return family;
    }

    public static Option optionForFamily(String stored) {
        String family = resolveFamily(stored);
        for (Option option : options()) {
            if (option.family.equalsIgnoreCase(family)) {
                return option;
            }
        }
        return options().get(0);
    }

    public static Option findById(String id) {
        for (Option option : options()) {
            if (option.id.equals(id)) {
                return option;
            }
        }
        return options().get(0);
    }

    public static String previewFamily(String id) {
        return findById(id).family;
    }

    public static Font font(float size, int style, String id) {
        return new Font(previewFamily(id), style, Math.max(8, Math.round(size)));
    }
}
