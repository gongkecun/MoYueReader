package com.moyue.reader.core;

import java.util.Random;

/** Persisted pastel cover colours, deliberately avoiding dark or saturated backgrounds. */
public final class PastelColors {
    private static final String[] PALETTE = new String[]{
            "#CFE6F5", // 浅天蓝
            "#F8D7E0", // 浅粉
            "#D8EBDD", // 浅薄荷
            "#E3DBF3", // 浅薰衣草
            "#F8E1C8", // 浅杏
            "#F5EDC8", // 浅奶黄
            "#D4E9E8", // 浅青
            "#F3D9CF", // 浅珊瑚
            "#DCE3F4", // 浅雾蓝
            "#EADFCF"  // 浅亚麻
    };

    private PastelColors() {
    }

    public static String[] palette() {
        return PALETTE.clone();
    }

    public static String randomPastel(Random random) {
        return PALETTE[random.nextInt(PALETTE.length)];
    }

    public static String pickDifferent(String previous, Random random) {
        for (int i = 0; i < 8; i++) {
            String candidate = randomPastel(random);
            if (!candidate.equalsIgnoreCase(previous)) {
                return candidate;
            }
        }
        return randomPastel(random);
    }
}
