package com.moyue.reader.core;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** Boss-key normalization, labels and matching for both AWT and native hook events. */
public final class BossKey {
    public static final int MOD_SHIFT = 1;
    public static final int MOD_CTRL = 2;
    public static final int MOD_ALT = 4;
    public static final int MOD_META = 8;
    public static final int ALL_MODS = MOD_SHIFT | MOD_CTRL | MOD_ALT | MOD_META;

    private BossKey() {
    }

    public static int normalizeAwtModifiers(int modifiersEx) {
        int mods = 0;
        if ((modifiersEx & InputEvent.SHIFT_DOWN_MASK) != 0) {
            mods |= MOD_SHIFT;
        }
        if ((modifiersEx & InputEvent.CTRL_DOWN_MASK) != 0) {
            mods |= MOD_CTRL;
        }
        if ((modifiersEx & InputEvent.ALT_DOWN_MASK) != 0) {
            mods |= MOD_ALT;
        }
        if ((modifiersEx & InputEvent.META_DOWN_MASK) != 0) {
            mods |= MOD_META;
        }
        return mods;
    }

    public static boolean isModifierKey(int keyCode) {
        return keyCode == KeyEvent.VK_SHIFT || keyCode == KeyEvent.VK_CONTROL
                || keyCode == KeyEvent.VK_ALT || keyCode == KeyEvent.VK_ALT_GRAPH
                || keyCode == KeyEvent.VK_META;
    }

    public static boolean isUsableBossKey(int keyCode, int mods) {
        if (isModifierKey(keyCode) || keyCode <= 0) {
            return false;
        }
        // Alt+F4 closes windows at the OS level before Java ever receives it.
        if (keyCode == KeyEvent.VK_F4 && (mods & MOD_ALT) != 0) {
            return false;
        }
        // Plain Alt alone often triggers the system menu; allow it only with another modifier.
        if ((mods & MOD_ALT) != 0 && (mods & (MOD_CTRL | MOD_SHIFT | MOD_META)) == 0 && keyCode < KeyEvent.VK_F1) {
            return false;
        }
        return true;
    }

    public static String label(int keyCode, int mods) {
        List<String> parts = new ArrayList<String>();
        if ((mods & MOD_CTRL) != 0) {
            parts.add("Ctrl");
        }
        if ((mods & MOD_SHIFT) != 0) {
            parts.add("Shift");
        }
        if ((mods & MOD_ALT) != 0) {
            parts.add("Alt");
        }
        if ((mods & MOD_META) != 0) {
            parts.add("Meta");
        }
        parts.add(keyName(keyCode));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                sb.append(" + ");
            }
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    public static String keyName(int keyCode) {
        switch (keyCode) {
            case KeyEvent.VK_SPACE:
                return "Space";
            case KeyEvent.VK_ENTER:
                return "Enter";
            case KeyEvent.VK_ESCAPE:
                return "Esc";
            case KeyEvent.VK_TAB:
                return "Tab";
            case KeyEvent.VK_BACK_SPACE:
                return "Backspace";
            case KeyEvent.VK_BACK_QUOTE:
                return "`";
            case KeyEvent.VK_MINUS:
                return "-";
            case KeyEvent.VK_EQUALS:
                return "=";
            case KeyEvent.VK_OPEN_BRACKET:
                return "[";
            case KeyEvent.VK_CLOSE_BRACKET:
                return "]";
            case KeyEvent.VK_BACK_SLASH:
                return "\\";
            case KeyEvent.VK_SEMICOLON:
                return ";";
            case KeyEvent.VK_QUOTE:
                return "'";
            case KeyEvent.VK_COMMA:
                return ",";
            case KeyEvent.VK_PERIOD:
                return ".";
            case KeyEvent.VK_SLASH:
                return "/";
            case KeyEvent.VK_LEFT:
                return "←";
            case KeyEvent.VK_RIGHT:
                return "→";
            case KeyEvent.VK_UP:
                return "↑";
            case KeyEvent.VK_DOWN:
                return "↓";
            default:
                String text = KeyEvent.getKeyText(keyCode);
                return text == null || text.isEmpty() ? ("Key " + keyCode) : text;
        }
    }

    public static boolean matchesAwt(int expectedKeyCode, int expectedMods, int actualKeyCode, int actualModifiersEx) {
        return expectedKeyCode == actualKeyCode
                && (expectedMods & ALL_MODS) == (normalizeAwtModifiers(actualModifiersEx) & ALL_MODS);
    }

    public static boolean matchesNative(int expectedNativeCode, int expectedMods, int actualNativeCode, int actualNormalizedMods) {
        return expectedNativeCode > 0
                && expectedNativeCode == actualNativeCode
                && (expectedMods & ALL_MODS) == (actualNormalizedMods & ALL_MODS);
    }
}
