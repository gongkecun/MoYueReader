package com.moyue.reader.core;

import com.github.kwhat.jnativehook.GlobalScreen;
import com.github.kwhat.jnativehook.NativeInputEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyEvent;
import com.github.kwhat.jnativehook.keyboard.NativeKeyListener;
import com.moyue.reader.model.AppSettings;

import java.awt.KeyEventDispatcher;
import java.awt.event.KeyEvent;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Boss key service. Uses JNativeHook for a true system-wide hotkey (so the hidden window can be
 * restored with the same key) and falls back to an in-app KeyEventDispatcher if the native hook
 * cannot be registered on the current desktop. Supports single keys and arbitrary combinations.
 */
public final class GlobalHotkeyManager implements NativeKeyListener {
    public interface Handler {
        void onBossKeyTriggered();
    }

    public static final class Hotkey {
        public final int awtKeyCode;
        public final int normalizedMods;
        public final int nativeRawCode;
        public final String label;

        public Hotkey(int awtKeyCode, int normalizedMods, int nativeRawCode) {
            this.awtKeyCode = awtKeyCode;
            this.normalizedMods = normalizedMods & BossKey.ALL_MODS;
            this.nativeRawCode = nativeRawCode;
            this.label = BossKey.label(awtKeyCode, this.normalizedMods);
        }

        public static Hotkey fromSettings(AppSettings s) {
            return new Hotkey(s.getBossKeyCode(), s.getBossModifiers(), s.getBossNativeCode());
        }
    }

    private final Handler handler;
    private final KeyEventDispatcher awtDispatcher;
    private final Set<Integer> pressedNativeCodes = Collections.synchronizedSet(new HashSet<Integer>());
    private final AtomicBoolean recording = new AtomicBoolean(false);
    private volatile Hotkey hotkey;
    private volatile boolean nativeHookActive;
    private volatile int lastNativeRawCode = -1;
    private volatile long lastNativeTime = 0L;
    private volatile int pendingAwtKey = -1;
    private volatile int pendingMods = 0;
    private volatile Consumer<Hotkey> recordingCallback;
    private volatile Timer captureTimer;

    public GlobalHotkeyManager(Handler handler, Hotkey initial) {
        this.handler = handler;
        this.hotkey = initial;
        this.awtDispatcher = new KeyEventDispatcher() {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                return handleAwtEvent(e);
            }
        };
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(awtDispatcher);
    }

    /** Attempts to register the system-wide native hook. Safe to call once; failures are logged. */
    public void start() {
        try {
            java.util.logging.Logger logger = java.util.logging.Logger.getLogger("com.github.kwhat.jnativehook");
            logger.setLevel(java.util.logging.Level.OFF);
            for (java.util.logging.Handler h : logger.getHandlers()) {
                logger.removeHandler(h);
            }
            GlobalScreen.registerNativeHook();
            GlobalScreen.addNativeKeyListener(this);
            nativeHookActive = true;
            AppLog.info("Global boss-key hook active on " + System.getProperty("os.name") + " / "
                    + System.getProperty("os.arch"));
        } catch (Throwable t) {
            nativeHookActive = false;
            AppLog.warn("Global boss-key hook unavailable; using in-app key handling: " + t);
        }
    }

    public boolean isNativeHookActive() {
        return nativeHookActive;
    }

    public void updateHotkey(Hotkey newHotkey) {
        this.hotkey = newHotkey;
    }

    public Hotkey currentHotkey() {
        return hotkey;
    }

    /** Starts capturing the next non-modifier key combination. Callback receives null when cancelled. */
    public void beginRecording(Consumer<Hotkey> callback) {
        if (captureTimer != null) {
            captureTimer.stop();
            captureTimer = null;
        }
        this.pendingAwtKey = -1;
        this.recordingCallback = callback;
        this.recording.set(true);
    }

    public void cancelRecording() {
        if (recording.compareAndSet(true, false)) {
            Consumer<Hotkey> cb = recordingCallback;
            recordingCallback = null;
            pendingAwtKey = -1;
            if (cb != null) {
                cb.accept(null);
            }
        }
    }

    public boolean isRecording() {
        return recording.get();
    }

    private boolean handleAwtEvent(KeyEvent e) {
        int id = e.getID();
        if (id != KeyEvent.KEY_PRESSED && id != KeyEvent.KEY_RELEASED) {
            return false;
        }
        if (recording.get()) {
            if (id == KeyEvent.KEY_RELEASED) {
                return true;
            }
            int keyCode = e.getKeyCode();
            int mods = BossKey.normalizeAwtModifiers(e.getModifiersEx());
            if (BossKey.isModifierKey(keyCode)) {
                return true;
            }
            if (keyCode == KeyEvent.VK_ESCAPE && mods == 0) {
                cancelRecording();
                return true;
            }
            if (!BossKey.isUsableBossKey(keyCode, mods)) {
                return true;
            }
            pendingAwtKey = keyCode;
            pendingMods = mods;
            // Give the native listener a few milliseconds to publish the platform key code.
            Timer timer = new Timer(nativeHookActive ? 70 : 0, ev -> finishCapture());
            timer.setRepeats(false);
            captureTimer = timer;
            timer.start();
            return true;
        }
        Hotkey current = hotkey;
        if (!nativeHookActive && current != null && id == KeyEvent.KEY_PRESSED
                && BossKey.matchesAwt(current.awtKeyCode, current.normalizedMods, e.getKeyCode(), e.getModifiersEx())) {
            trigger();
            return true;
        }
        return false;
    }

    private void finishCapture() {
        if (!recording.compareAndSet(true, false)) {
            return;
        }
        int awtKey = pendingAwtKey;
        int mods = pendingMods;
        pendingAwtKey = -1;
        int nativeRaw = -1;
        if (nativeHookActive && System.currentTimeMillis() - lastNativeTime <= 900L) {
            nativeRaw = lastNativeRawCode;
        }
        if (nativeRaw <= 0 && System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            nativeRaw = awtKey;
        }
        Hotkey captured = new Hotkey(awtKey, mods, nativeRaw);
        Consumer<Hotkey> cb = recordingCallback;
        recordingCallback = null;
        if (cb != null) {
            cb.accept(captured);
        }
    }

    private void trigger() {
        try {
            handler.onBossKeyTriggered();
        } catch (RuntimeException e) {
            AppLog.error("Boss key handler failed", e);
        }
    }

    @Override
    public void nativeKeyPressed(NativeKeyEvent e) {
        int raw = e.getRawCode();
        int mods = normalizeNativeModifiers(e.getModifiers());
        lastNativeRawCode = raw;
        lastNativeTime = System.currentTimeMillis();
        if (recording.get()) {
            return;
        }
        if (!pressedNativeCodes.add(raw)) {
            return; // auto-repeat while held
        }
        Hotkey current = hotkey;
        if (current == null) {
            return;
        }
        boolean matched;
        if (current.nativeRawCode > 0) {
            matched = BossKey.matchesNative(current.nativeRawCode, current.normalizedMods, raw, mods);
        } else {
            // Default/first-run hotkeys have no recorded platform raw code yet. JNativeHook reports
            // its own virtual key codes, so translate them to AWT key codes before comparing.
            int awtKey = nativeToAwtKey(e.getKeyCode());
            matched = awtKey > 0 && awtKey == current.awtKeyCode
                    && (current.normalizedMods & BossKey.ALL_MODS) == (mods & BossKey.ALL_MODS);
        }
        if (matched) {
            SwingUtilities.invokeLater(new Runnable() {
                @Override
                public void run() {
                    trigger();
                }
            });
        }
    }

    @Override
    public void nativeKeyReleased(NativeKeyEvent e) {
        pressedNativeCodes.remove(e.getRawCode());
    }

    @Override
    public void nativeKeyTyped(NativeKeyEvent e) {
        // not needed
    }


    /** Translates a JNativeHook virtual key code into the matching AWT key code. */
    static int nativeToAwtKey(int vc) {
        switch (vc) {
            case NativeKeyEvent.VC_ESCAPE: return KeyEvent.VK_ESCAPE;
            case NativeKeyEvent.VC_1: return KeyEvent.VK_1;
            case NativeKeyEvent.VC_2: return KeyEvent.VK_2;
            case NativeKeyEvent.VC_3: return KeyEvent.VK_3;
            case NativeKeyEvent.VC_4: return KeyEvent.VK_4;
            case NativeKeyEvent.VC_5: return KeyEvent.VK_5;
            case NativeKeyEvent.VC_6: return KeyEvent.VK_6;
            case NativeKeyEvent.VC_7: return KeyEvent.VK_7;
            case NativeKeyEvent.VC_8: return KeyEvent.VK_8;
            case NativeKeyEvent.VC_9: return KeyEvent.VK_9;
            case NativeKeyEvent.VC_0: return KeyEvent.VK_0;
            case NativeKeyEvent.VC_MINUS: return KeyEvent.VK_MINUS;
            case NativeKeyEvent.VC_EQUALS: return KeyEvent.VK_EQUALS;
            case NativeKeyEvent.VC_BACKSPACE: return KeyEvent.VK_BACK_SPACE;
            case NativeKeyEvent.VC_TAB: return KeyEvent.VK_TAB;
            case NativeKeyEvent.VC_Q: return KeyEvent.VK_Q;
            case NativeKeyEvent.VC_W: return KeyEvent.VK_W;
            case NativeKeyEvent.VC_E: return KeyEvent.VK_E;
            case NativeKeyEvent.VC_R: return KeyEvent.VK_R;
            case NativeKeyEvent.VC_T: return KeyEvent.VK_T;
            case NativeKeyEvent.VC_Y: return KeyEvent.VK_Y;
            case NativeKeyEvent.VC_U: return KeyEvent.VK_U;
            case NativeKeyEvent.VC_I: return KeyEvent.VK_I;
            case NativeKeyEvent.VC_O: return KeyEvent.VK_O;
            case NativeKeyEvent.VC_P: return KeyEvent.VK_P;
            case NativeKeyEvent.VC_OPEN_BRACKET: return KeyEvent.VK_OPEN_BRACKET;
            case NativeKeyEvent.VC_CLOSE_BRACKET: return KeyEvent.VK_CLOSE_BRACKET;
            case NativeKeyEvent.VC_ENTER: return KeyEvent.VK_ENTER;
            case NativeKeyEvent.VC_CONTROL: return KeyEvent.VK_CONTROL;
            case NativeKeyEvent.VC_A: return KeyEvent.VK_A;
            case NativeKeyEvent.VC_S: return KeyEvent.VK_S;
            case NativeKeyEvent.VC_D: return KeyEvent.VK_D;
            case NativeKeyEvent.VC_F: return KeyEvent.VK_F;
            case NativeKeyEvent.VC_G: return KeyEvent.VK_G;
            case NativeKeyEvent.VC_H: return KeyEvent.VK_H;
            case NativeKeyEvent.VC_J: return KeyEvent.VK_J;
            case NativeKeyEvent.VC_K: return KeyEvent.VK_K;
            case NativeKeyEvent.VC_L: return KeyEvent.VK_L;
            case NativeKeyEvent.VC_SEMICOLON: return KeyEvent.VK_SEMICOLON;
            case NativeKeyEvent.VC_QUOTE: return KeyEvent.VK_QUOTE;
            case NativeKeyEvent.VC_BACKQUOTE: return KeyEvent.VK_BACK_QUOTE;
            case NativeKeyEvent.VC_SHIFT: return KeyEvent.VK_SHIFT;
            case NativeKeyEvent.VC_BACK_SLASH: return KeyEvent.VK_BACK_SLASH;
            case NativeKeyEvent.VC_Z: return KeyEvent.VK_Z;
            case NativeKeyEvent.VC_X: return KeyEvent.VK_X;
            case NativeKeyEvent.VC_C: return KeyEvent.VK_C;
            case NativeKeyEvent.VC_V: return KeyEvent.VK_V;
            case NativeKeyEvent.VC_B: return KeyEvent.VK_B;
            case NativeKeyEvent.VC_N: return KeyEvent.VK_N;
            case NativeKeyEvent.VC_M: return KeyEvent.VK_M;
            case NativeKeyEvent.VC_COMMA: return KeyEvent.VK_COMMA;
            case NativeKeyEvent.VC_PERIOD: return KeyEvent.VK_PERIOD;
            case NativeKeyEvent.VC_SLASH: return KeyEvent.VK_SLASH;
            case NativeKeyEvent.VC_ALT: return KeyEvent.VK_ALT;
            case NativeKeyEvent.VC_SPACE: return KeyEvent.VK_SPACE;
            case NativeKeyEvent.VC_CAPS_LOCK: return KeyEvent.VK_CAPS_LOCK;
            case NativeKeyEvent.VC_F1: return KeyEvent.VK_F1;
            case NativeKeyEvent.VC_F2: return KeyEvent.VK_F2;
            case NativeKeyEvent.VC_F3: return KeyEvent.VK_F3;
            case NativeKeyEvent.VC_F4: return KeyEvent.VK_F4;
            case NativeKeyEvent.VC_F5: return KeyEvent.VK_F5;
            case NativeKeyEvent.VC_F6: return KeyEvent.VK_F6;
            case NativeKeyEvent.VC_F7: return KeyEvent.VK_F7;
            case NativeKeyEvent.VC_F8: return KeyEvent.VK_F8;
            case NativeKeyEvent.VC_F9: return KeyEvent.VK_F9;
            case NativeKeyEvent.VC_F10: return KeyEvent.VK_F10;
            case NativeKeyEvent.VC_F11: return KeyEvent.VK_F11;
            case NativeKeyEvent.VC_F12: return KeyEvent.VK_F12;
            case NativeKeyEvent.VC_F13: return KeyEvent.VK_F13;
            case NativeKeyEvent.VC_F14: return KeyEvent.VK_F14;
            case NativeKeyEvent.VC_F15: return KeyEvent.VK_F15;
            case NativeKeyEvent.VC_F16: return KeyEvent.VK_F16;
            case NativeKeyEvent.VC_F17: return KeyEvent.VK_F17;
            case NativeKeyEvent.VC_F18: return KeyEvent.VK_F18;
            case NativeKeyEvent.VC_F19: return KeyEvent.VK_F19;
            case NativeKeyEvent.VC_F20: return KeyEvent.VK_F20;
            case NativeKeyEvent.VC_F21: return KeyEvent.VK_F21;
            case NativeKeyEvent.VC_F22: return KeyEvent.VK_F22;
            case NativeKeyEvent.VC_F23: return KeyEvent.VK_F23;
            case NativeKeyEvent.VC_F24: return KeyEvent.VK_F24;
            case NativeKeyEvent.VC_NUM_LOCK: return KeyEvent.VK_NUM_LOCK;
            case NativeKeyEvent.VC_SCROLL_LOCK: return KeyEvent.VK_SCROLL_LOCK;
            case NativeKeyEvent.VC_PRINTSCREEN: return KeyEvent.VK_PRINTSCREEN;
            case NativeKeyEvent.VC_PAUSE: return KeyEvent.VK_PAUSE;
            case NativeKeyEvent.VC_INSERT: return KeyEvent.VK_INSERT;
            case NativeKeyEvent.VC_DELETE: return KeyEvent.VK_DELETE;
            case NativeKeyEvent.VC_HOME: return KeyEvent.VK_HOME;
            case NativeKeyEvent.VC_END: return KeyEvent.VK_END;
            case NativeKeyEvent.VC_PAGE_UP: return KeyEvent.VK_PAGE_UP;
            case NativeKeyEvent.VC_PAGE_DOWN: return KeyEvent.VK_PAGE_DOWN;
            case NativeKeyEvent.VC_UP: return KeyEvent.VK_UP;
            case NativeKeyEvent.VC_DOWN: return KeyEvent.VK_DOWN;
            case NativeKeyEvent.VC_LEFT: return KeyEvent.VK_LEFT;
            case NativeKeyEvent.VC_RIGHT: return KeyEvent.VK_RIGHT;
            case NativeKeyEvent.VC_META: return KeyEvent.VK_META;
            case NativeKeyEvent.VC_CONTEXT_MENU: return KeyEvent.VK_CONTEXT_MENU;
            case NativeKeyEvent.VC_UNDERSCORE: return KeyEvent.VK_UNDERSCORE;
            default:
                return -1;
        }
    }

    public static int normalizeNativeModifiers(int nativeMods) {
        int mods = 0;
        if ((nativeMods & NativeInputEvent.SHIFT_MASK) != 0) {
            mods |= BossKey.MOD_SHIFT;
        }
        if ((nativeMods & NativeInputEvent.CTRL_MASK) != 0) {
            mods |= BossKey.MOD_CTRL;
        }
        if ((nativeMods & NativeInputEvent.ALT_MASK) != 0) {
            mods |= BossKey.MOD_ALT;
        }
        if ((nativeMods & NativeInputEvent.META_MASK) != 0) {
            mods |= BossKey.MOD_META;
        }
        return mods;
    }

    public void shutdown() {
        if (captureTimer != null) {
            captureTimer.stop();
            captureTimer = null;
        }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(awtDispatcher);
        if (nativeHookActive) {
            try {
                GlobalScreen.removeNativeKeyListener(this);
                GlobalScreen.unregisterNativeHook();
            } catch (Throwable t) {
                AppLog.warn("Failed to unregister native hook: " + t.getMessage());
            }
            nativeHookActive = false;
        }
    }
}
