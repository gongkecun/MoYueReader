package com.moyue.reader.core;

import org.junit.jupiter.api.Test;

import java.awt.Color;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeUtilTest {
    @Test
    void parsesHexColoursIncludingShortForm() {
        assertEquals(new Color(0xF7, 0xF3, 0xEA), ThemeUtil.parse("#F7F3EA", Color.BLACK));
        assertEquals(new Color(0xAA, 0xBB, 0xCC), ThemeUtil.parse("#abc", Color.BLACK));
        assertEquals(Color.RED, ThemeUtil.parse("not-a-colour", Color.RED));
        assertEquals("#2B2925", ThemeUtil.toHex(new Color(0x2B, 0x29, 0x25)));
        assertTrue(ThemeUtil.isValidHex("#123456"));
        assertFalse(ThemeUtil.isValidHex("#12345"));
        assertFalse(ThemeUtil.isValidHex(null));
    }

    @Test
    void autoTextColourKeepsLightAndDarkBackgroundsReadable() {
        for (String bg : new String[]{"#FFFFFF", "#F7F3EA", "#CCE8CF", "#E6F0FA", "#FBEAF0"}) {
            Color background = ThemeUtil.parse(bg, Color.WHITE);
            Color text = ThemeUtil.parse(ThemeUtil.readableTextFor(bg), Color.WHITE);
            assertTrue(ThemeUtil.luminance(text) < ThemeUtil.luminance(background), "dark ink on " + bg);
            assertTrue(ThemeUtil.contrastRatio(background, text) >= 7.0, "contrast on " + bg);
        }
        for (String bg : new String[]{"#111315", "#1E2228", "#2B2A25"}) {
            Color background = ThemeUtil.parse(bg, Color.WHITE);
            Color text = ThemeUtil.parse(ThemeUtil.readableTextFor(bg), Color.WHITE);
            assertTrue(ThemeUtil.luminance(text) > ThemeUtil.luminance(background), "light ink on " + bg);
            assertTrue(ThemeUtil.contrastRatio(background, text) >= 7.0, "contrast on " + bg);
        }
    }

    @Test
    void presetsAreWellFormedAndReadable() {
        assertNotNull(ThemeUtil.PRESETS);
        assertTrue(ThemeUtil.PRESETS.length >= 8);
        assertNotNull(ThemeUtil.PRESETS[0].background);
        for (ThemeUtil.Preset preset : ThemeUtil.PRESETS) {
            Color bg = ThemeUtil.parse(preset.background, Color.WHITE);
            Color fg = ThemeUtil.parse(preset.text, Color.BLACK);
            assertTrue(ThemeUtil.contrastRatio(bg, fg) >= 4.5, preset.name);
        }
    }
}
