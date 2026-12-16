package com.moyue.reader.core;

import org.junit.jupiter.api.Test;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossKeyTest {
    @Test
    void normalisesAndLabelsCombinations() {
        int mods = BossKey.normalizeAwtModifiers(InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);
        assertEquals(BossKey.MOD_CTRL | BossKey.MOD_SHIFT, mods);
        assertEquals("Ctrl + Shift + H", BossKey.label(KeyEvent.VK_H, mods));
        assertEquals("Ctrl + Shift + H", BossKey.label(KeyEvent.VK_H, mods | BossKey.MOD_SHIFT));
        assertEquals("F9", BossKey.label(KeyEvent.VK_F9, 0));
    }

    @Test
    void rejectsUnsafeSingleKeys() {
        assertFalse(BossKey.isUsableBossKey(KeyEvent.VK_CONTROL, 0));
        assertFalse(BossKey.isUsableBossKey(KeyEvent.VK_SHIFT, 0));
        assertFalse(BossKey.isUsableBossKey(KeyEvent.VK_ALT, 0));
        assertFalse(BossKey.isUsableBossKey(KeyEvent.VK_F4, BossKey.MOD_ALT));
        assertFalse(BossKey.isUsableBossKey(0, 0));
        assertTrue(BossKey.isUsableBossKey(KeyEvent.VK_F9, 0));
        assertTrue(BossKey.isUsableBossKey(KeyEvent.VK_BACK_QUOTE, 0));
        assertTrue(BossKey.isUsableBossKey(KeyEvent.VK_H, BossKey.MOD_CTRL | BossKey.MOD_SHIFT));
        assertTrue(BossKey.isUsableBossKey(KeyEvent.VK_F4, BossKey.MOD_CTRL));
    }

    @Test
    void matchesAwtAndNativeEvents() {
        int mods = BossKey.MOD_CTRL | BossKey.MOD_SHIFT;
        assertTrue(BossKey.matchesAwt(KeyEvent.VK_H, mods, KeyEvent.VK_H,
                InputEvent.CTRL_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK));
        assertFalse(BossKey.matchesAwt(KeyEvent.VK_H, mods, KeyEvent.VK_H, InputEvent.CTRL_DOWN_MASK));
        assertTrue(BossKey.matchesNative(35, mods, 35, mods));
        assertFalse(BossKey.matchesNative(35, mods, 35, BossKey.MOD_CTRL));
        assertFalse(BossKey.matchesNative(-1, 0, -1, 0));
    }
}
