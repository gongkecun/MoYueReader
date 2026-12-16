package com.moyue.reader.ui;

import com.moyue.reader.AppContext;
import com.moyue.reader.core.BossKey;
import com.moyue.reader.core.GlobalHotkeyManager;
import com.moyue.reader.core.ThemeUtil;
import com.moyue.reader.model.AppSettings;
import com.moyue.reader.model.SettingsTag;

import javax.swing.JComponent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.EnumSet;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Small custom controls used by the settings surface. */
final class SettingsWidgets {
    private SettingsWidgets() {
    }

    static Cursor hand() {
        return Cursor.getPredefinedCursor(Cursor.HAND_CURSOR);
    }

    /** Slim custom slider (integer values) with immediate drag feedback. */
    static final class MiniSlider extends JComponent {
        private final int min;
        private final int max;
        private int value;
        private IntConsumer onChange;
        private boolean hover;
        private boolean dragging;

        MiniSlider(int min, int max, int value) {
            this.min = min;
            this.max = Math.max(min + 1, max);
            this.value = Math.max(min, Math.min(this.max, value));
            setOpaque(false);
            setPreferredSize(new Dimension(Ui.s(150), Ui.s(28)));
            setMinimumSize(new Dimension(Ui.s(80), Ui.s(28)));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(28)));
            setCursor(hand());
            setFocusable(true);
            MouseAdapter m = new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    requestFocusInWindow();
                    dragging = true;
                    updateFromMouse(e.getX());
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragging) {
                        updateFromMouse(e.getX());
                    }
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    dragging = false;
                    repaint();
                }
            };
            addMouseListener(m);
            addMouseMotionListener(m);
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusGained(FocusEvent e) {
                    repaint();
                }

                @Override
                public void focusLost(FocusEvent e) {
                    repaint();
                }
            });
            addKeyListener(new java.awt.event.KeyAdapter() {
                @Override
                public void keyPressed(KeyEvent e) {
                    if (e.getKeyCode() == KeyEvent.VK_LEFT) {
                        setValueProgrammatic(value - 1, true);
                    } else if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                        setValueProgrammatic(value + 1, true);
                    }
                }
            });
        }

        void setOnChange(IntConsumer onChange) {
            this.onChange = onChange;
        }

        int getValue() {
            return value;
        }

        void setValue(int v) {
            int clamped = Math.max(min, Math.min(max, v));
            if (clamped != value) {
                value = clamped;
                repaint();
            }
        }

        private void setValueProgrammatic(int v, boolean notify) {
            int clamped = Math.max(min, Math.min(max, v));
            if (clamped != value) {
                value = clamped;
                repaint();
                if (notify && onChange != null) {
                    onChange.accept(value);
                }
            }
        }

        private void updateFromMouse(int mouseX) {
            int knobR = Ui.s(8);
            int left = knobR;
            int right = Math.max(left + 1, getWidth() - knobR);
            double ratio = Math.max(0.0, Math.min(1.0, (mouseX - left) / (double) (right - left)));
            int v = (int) Math.round(min + ratio * (max - min));
            setValueProgrammatic(v, true);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int knobR = Ui.s(dragging || hover ? 8 : 7);
                int left = Ui.s(9);
                int right = w - Ui.s(9);
                double ratio = (value - min) / (double) (max - min);
                int knobX = (int) Math.round(left + ratio * (right - left));
                int trackH = Ui.s(4);
                int trackY = h / 2 - trackH / 2;
                g.setColor(Ui.BORDER_STRONG);
                g.fillRoundRect(left, trackY, right - left, trackH, trackH, trackH);
                g.setColor(Ui.ACCENT);
                g.fillRoundRect(left, trackY, Math.max(0, knobX - left), trackH, trackH, trackH);
                if (isFocusOwner()) {
                    g.setColor(Ui.alpha(Ui.ACCENT, 0.22));
                    g.fill(new Ellipse2D.Double(knobX - knobR - Ui.s(3), h / 2.0 - knobR - Ui.s(3),
                            (knobR + Ui.s(3)) * 2.0, (knobR + Ui.s(3)) * 2.0));
                }
                g.setColor(new Color(0, 0, 0, 30));
                g.fill(new Ellipse2D.Double(knobX - knobR, h / 2.0 - knobR + Ui.s(1), knobR * 2.0, knobR * 2.0));
                g.setColor(Color.WHITE);
                g.fill(new Ellipse2D.Double(knobX - knobR, h / 2.0 - knobR, knobR * 2.0, knobR * 2.0));
                g.setColor(Ui.ACCENT);
                g.setStroke(new BasicStroke(Ui.sf(1.8f)));
                g.draw(new Ellipse2D.Double(knobX - knobR, h / 2.0 - knobR, knobR * 2.0, knobR * 2.0));
            } finally {
                g.dispose();
            }
        }
    }

    /** iOS-style toggle switch. */
    static final class SwitchToggle extends JComponent {
        private boolean selected;
        private Runnable onChange;
        private boolean hover;

        SwitchToggle(boolean selected) {
            this.selected = selected;
            setOpaque(false);
            Dimension d = new Dimension(Ui.s(44), Ui.s(24));
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setCursor(hand());
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.getButton() == MouseEvent.BUTTON1 && contains(e.getPoint())) {
                        SwitchToggle.this.selected = !SwitchToggle.this.selected;
                        repaint();
                        if (onChange != null) {
                            onChange.run();
                        }
                    }
                }
            });
        }

        void setOnChange(Runnable onChange) {
            this.onChange = onChange;
        }

        boolean isSelected() {
            return selected;
        }

        void setSelected(boolean selected) {
            if (this.selected != selected) {
                this.selected = selected;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int trackH = Ui.s(22);
                int y = (h - trackH) / 2;
                Color track = selected ? Ui.ACCENT : (hover ? new Color(0xC6, 0xBF, 0xB2) : new Color(0xD5, 0xCF, 0xC3));
                g.setColor(track);
                g.fillRoundRect(0, y, w, trackH, trackH, trackH);
                int knob = Ui.s(16);
                int kx = selected ? w - knob - Ui.s(3) : Ui.s(3);
                int ky = (h - knob) / 2;
                g.setColor(new Color(0, 0, 0, 28));
                g.fillOval(kx, ky + Ui.s(1), knob, knob);
                g.setColor(Color.WHITE);
                g.fillOval(kx, ky, knob, knob);
            } finally {
                g.dispose();
            }
        }
    }

    /** Theme preset swatch that previews background and ink together. */
    static final class ThemeSwatch extends JComponent {
        final ThemeUtil.Preset preset;
        private boolean selected;
        private boolean hover;

        ThemeSwatch(ThemeUtil.Preset preset) {
            this.preset = preset;
            setOpaque(false);
            Dimension d = new Dimension(Ui.s(94), Ui.s(62));
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setCursor(hand());
            setToolTipText(preset.name + " · " + preset.note + "（" + preset.background + " / " + preset.text + "）");
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        void setSelected(boolean selected) {
            if (this.selected != selected) {
                this.selected = selected;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(10);
                Color bg = ThemeUtil.parse(preset.background, Color.WHITE);
                Color ink = ThemeUtil.parse(preset.text, Ui.INK);
                g.setColor(bg);
                g.fillRoundRect(0, 0, w, h, arc, arc);
                if (selected) {
                    g.setColor(Ui.ACCENT);
                    g.setStroke(new BasicStroke(Ui.sf(2.4f)));
                    g.draw(new RoundRectangle2D.Double(Ui.sf(1.2f), Ui.sf(1.2f), w - Ui.sf(2.4f), h - Ui.sf(2.4f), arc, arc));
                } else {
                    g.setColor(hover ? Ui.BORDER_STRONG : Ui.alpha(Ui.mix(bg, ink, 0.2), 0.55));
                    g.setStroke(new BasicStroke(Ui.sf(1f)));
                    g.draw(new RoundRectangle2D.Double(Ui.sf(0.5f), Ui.sf(0.5f), w - Ui.sf(1f), h - Ui.sf(1f), arc, arc));
                }
                g.setColor(ink);
                g.setFont(Ui.serif(17f, Font.BOLD));
                g.drawString("Aa", Ui.s(10), Ui.s(27));
                g.setFont(Ui.font(11f, selected ? Font.BOLD : Font.PLAIN));
                g.setColor(Ui.alpha(ink, 0.82));
                g.drawString(preset.name, Ui.s(10), h - Ui.s(11));
                if (selected) {
                    int r = Ui.s(8);
                    int cx = w - r - Ui.s(5);
                    int cy = Ui.s(5);
                    g.setColor(Ui.ACCENT);
                    g.fillOval(cx, cy, r * 2, r * 2);
                    Icons.paint(g, "check", cx + r * 0.18, cy + r * 0.18, r * 1.64, Color.WHITE, 2.6f);
                }
            } finally {
                g.dispose();
            }
        }
    }

    /** Compact colour well showing a swatch and hex value. */
    static final class ColorWellButton extends JComponent {
        private String hex = "#FFFFFF";
        private boolean hover;

        ColorWellButton() {
            setOpaque(false);
            Dimension d = new Dimension(Ui.s(126), Ui.s(36));
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(d);
            setCursor(hand());
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        String getHex() {
            return hex;
        }

        void setHex(String hex) {
            if (hex != null && !hex.equals(this.hex)) {
                this.hex = hex;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(10);
                g.setColor(hover ? Ui.SURFACE_ALT : Color.WHITE);
                g.fillRoundRect(0, 0, w, h, arc, arc);
                g.setColor(hover ? Ui.BORDER_STRONG : Ui.BORDER);
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                int sw = Ui.s(20);
                Color c = ThemeUtil.parse(hex, Color.WHITE);
                g.setColor(Ui.alpha(Ui.INK, 0.12));
                g.fillRoundRect(Ui.s(9), (h - sw) / 2, sw, sw, Ui.s(6), Ui.s(6));
                g.setColor(c);
                g.fillRoundRect(Ui.s(9), (h - sw) / 2, sw, sw, Ui.s(6), Ui.s(6));
                g.setColor(Ui.alpha(Ui.INK, 0.16));
                g.drawRoundRect(Ui.s(9), (h - sw) / 2, sw - 1, sw - 1, Ui.s(6), Ui.s(6));
                g.setColor(Ui.INK);
                g.setFont(Ui.font(12f, Font.BOLD));
                FontMetrics fm = g.getFontMetrics();
                g.drawString(hex, Ui.s(36), (h - fm.getHeight()) / 2 + fm.getAscent());
                Icons.paint(g, "chevronDown", w - Ui.s(22), (h - Ui.s(11)) / 2.0, Ui.s(11), Ui.MUTED, 2.1f);
            } finally {
                g.dispose();
            }
        }
    }

    /** Radio card used for page-turn mode. */
    static final class OptionToggle extends JComponent {
        final String title;
        final String description;
        private boolean selected;
        private boolean hover;

        OptionToggle(String title, String description) {
            this.title = title;
            this.description = description;
            setOpaque(false);
            setCursor(hand());
            Dimension d = new Dimension(Ui.s(300), Ui.s(56));
            setPreferredSize(d);
            setMinimumSize(d);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(56)));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        void setSelected(boolean selected) {
            if (this.selected != selected) {
                this.selected = selected;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(11);
                g.setColor(selected ? Ui.ACCENT_SOFT : (hover ? Ui.SURFACE_ALT : Color.WHITE));
                g.fillRoundRect(0, 0, w, h, arc, arc);
                g.setColor(selected ? Ui.ACCENT_LINE : Ui.BORDER);
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                int r = Ui.s(8);
                int cx = Ui.s(14);
                int cy = h / 2 - r;
                g.setColor(selected ? Ui.ACCENT : new Color(0, 0, 0, 0));
                g.fillOval(cx, cy, r * 2, r * 2);
                g.setColor(selected ? Ui.ACCENT : Ui.BORDER_STRONG);
                g.setStroke(new BasicStroke(Ui.sf(1.6f)));
                g.drawOval(cx, cy, r * 2, r * 2);
                if (selected) {
                    int dot = Ui.s(6);
                    g.setColor(Color.WHITE);
                    g.fillOval(cx + (r * 2 - dot) / 2, cy + (r * 2 - dot) / 2, dot, dot);
                }
                int tx = cx + r * 2 + Ui.s(12);
                g.setFont(Ui.font(13.5f, Font.BOLD));
                g.setColor(Ui.INK);
                g.drawString(title, tx, h / 2 - Ui.s(3));
                g.setFont(Ui.font(11.5f, Font.PLAIN));
                g.setColor(Ui.MUTED);
                String desc = description;
                FontMetrics fm = g.getFontMetrics();
                while (fm.stringWidth(desc) > w - tx - Ui.s(12) && desc.length() > 4) {
                    desc = desc.substring(0, desc.length() - 2);
                }
                if (!desc.equals(description)) {
                    desc = desc + "…";
                }
                g.drawString(desc, tx, h / 2 + Ui.s(14));
            } finally {
                g.dispose();
            }
        }
    }

    /** Window size preset chip. */
    static final class WindowChip extends JComponent {
        final String title;
        final String subtitle;
        private boolean selected;
        private boolean hover;

        WindowChip(String title, String subtitle) {
            this.title = title;
            this.subtitle = subtitle;
            setOpaque(false);
            setCursor(hand());
            setPreferredSize(new Dimension(Ui.s(186), Ui.s(54)));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        void setSelected(boolean selected) {
            if (this.selected != selected) {
                this.selected = selected;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(11);
                g.setColor(selected ? Ui.ACCENT_SOFT : (hover ? Ui.SURFACE_ALT : Color.WHITE));
                g.fillRoundRect(0, 0, w, h, arc, arc);
                g.setColor(selected ? Ui.ACCENT : Ui.BORDER);
                g.setStroke(new BasicStroke(Ui.sf(selected ? 1.6f : 1f)));
                g.draw(new RoundRectangle2D.Double(Ui.sf(0.5f), Ui.sf(0.5f), w - Ui.sf(1f), h - Ui.sf(1f), arc, arc));
                g.setFont(Ui.font(13f, Font.BOLD));
                g.setColor(selected ? Ui.ACCENT_DEEP : Ui.INK);
                g.drawString(title, Ui.s(13), h / 2 - Ui.s(2));
                g.setFont(Ui.font(11f, Font.PLAIN));
                g.setColor(Ui.MUTED);
                g.drawString(subtitle, Ui.s(13), h / 2 + Ui.s(15));
                if (selected) {
                    int r = Ui.s(7);
                    g.setColor(Ui.ACCENT);
                    g.fillOval(w - r - Ui.s(11), h / 2 - r, r * 2, r * 2);
                    Icons.paint(g, "check", w - r - Ui.s(11) + r * 0.2, h / 2 - r + r * 0.2, r * 1.6, Color.WHITE, 2.6f);
                }
            } finally {
                g.dispose();
            }
        }
    }

    /** Live sample of the selected reading typography and colours. */
    static final class FontPreviewPanel extends JComponent {
        private AppSettings settings;

        FontPreviewPanel() {
            setOpaque(false);
            setPreferredSize(new Dimension(Ui.s(200), Ui.s(88)));
            setMinimumSize(new Dimension(Ui.s(120), Ui.s(88)));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(92)));
        }

        void update(AppSettings settings) {
            this.settings = settings.copy();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(11);
                Color bg = settings == null ? Color.WHITE : ThemeUtil.parse(settings.getBackgroundColor(), Color.WHITE);
                Color ink = settings == null ? Ui.INK : ThemeUtil.parse(settings.getTextColor(), Ui.INK);
                g.setColor(bg);
                g.fillRoundRect(0, 0, w, h, arc, arc);
                g.setColor(Ui.alpha(ink, 0.16));
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
                String family = Ui.resolveReadingFamily(settings == null ? Ui.uiFamily() : settings.getFontFamily());
                float size = Math.max(13f, Math.min(24f, (settings == null ? 18 : settings.getFontSize()) * 0.86f)) * Ui.scale();
                Font font = new Font(family, Font.PLAIN, Math.round(size));
                g.setFont(font);
                g.setColor(ink);
                FontMetrics fm = g.getFontMetrics();
                String title = "书页之间，自有天地。";
                String sub = "The quiet joy of reading.";
                int x = Ui.s(18);
                int y = h / 2 - Ui.s(2);
                if (fm.stringWidth(title) > w - Ui.s(36)) {
                    title = "书页之间，自有天地…";
                }
                g.drawString(title, x, y);
                Font small = Ui.font(11.5f, Font.PLAIN);
                g.setFont(small);
                g.setColor(Ui.alpha(ink, 0.55));
                g.drawString(sub, x, y + Ui.s(23));
            } finally {
                g.dispose();
            }
        }
    }

    /**
     * Boss key recorder. Displays the shortcut as keycaps, records the next combination when clicked
     * and immediately persists it through the shared settings context.
     */
    static final class KeyRecorder extends JComponent {
        private final AppContext ctx;
        private final Object origin;
        private boolean recording;
        private GlobalHotkeyManager.Hotkey hotkey;
        private boolean hover;

        KeyRecorder(AppContext ctx, Object origin, GlobalHotkeyManager.Hotkey hotkey) {
            this.ctx = ctx;
            this.origin = origin;
            this.hotkey = hotkey;
            setOpaque(false);
            setFocusable(true);
            setCursor(hand());
            setPreferredSize(new Dimension(Ui.s(300), Ui.s(60)));
            setMinimumSize(new Dimension(Ui.s(180), Ui.s(60)));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, Ui.s(60)));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (e.getButton() != MouseEvent.BUTTON1) {
                        return;
                    }
                    toggleRecording();
                }
            });
            addFocusListener(new FocusAdapter() {
                @Override
                public void focusLost(FocusEvent e) {
                    if (recording) {
                        GlobalHotkeyManager manager = manager();
                        if (manager != null) {
                            manager.cancelRecording();
                        } else {
                            recording = false;
                            repaint();
                        }
                    }
                }
            });
        }

        private GlobalHotkeyManager manager() {
            return ctx.getHotkeyManager();
        }

        void setHotkey(GlobalHotkeyManager.Hotkey hotkey) {
            this.hotkey = hotkey;
            if (!recording) {
                repaint();
            }
        }

        private void toggleRecording() {
            GlobalHotkeyManager manager = manager();
            if (manager == null) {
                return;
            }
            if (recording) {
                manager.cancelRecording();
                return;
            }
            recording = true;
            requestFocusInWindow();
            repaint();
            manager.beginRecording(new Consumer<GlobalHotkeyManager.Hotkey>() {
                @Override
                public void accept(final GlobalHotkeyManager.Hotkey captured) {
                    recording = false;
                    if (captured != null) {
                        hotkey = captured;
                        ctx.updateSettings(origin, EnumSet.of(SettingsTag.BOSS_KEY), new Consumer<AppSettings>() {
                            @Override
                            public void accept(AppSettings s) {
                                s.setBossKeyCode(captured.awtKeyCode);
                                s.setBossModifiers(captured.normalizedMods);
                                s.setBossNativeCode(captured.nativeRawCode);
                            }
                        });
                    }
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                Ui.enableQuality(g);
                int w = getWidth();
                int h = getHeight();
                int arc = Ui.s(12);
                g.setColor(recording ? Ui.ACCENT_SOFT : (hover ? Ui.SURFACE_ALT : Color.WHITE));
                g.fillRoundRect(0, 0, w, h, arc, arc);
                g.setStroke(new BasicStroke(Ui.sf(recording ? 1.8f : 1f)));
                g.setColor(recording ? Ui.ACCENT : (hover ? Ui.BORDER_STRONG : Ui.BORDER));
                g.draw(new RoundRectangle2D.Double(Ui.sf(0.5f), Ui.sf(0.5f), w - Ui.sf(1f), h - Ui.sf(1f), arc, arc));
                if (recording) {
                    g.setFont(Ui.font(14f, Font.BOLD));
                    g.setColor(Ui.ACCENT_DEEP);
                    g.drawString("请按下新的老板键…", Ui.s(16), h / 2 - Ui.s(2));
                    g.setFont(Ui.font(11.5f, Font.PLAIN));
                    g.setColor(Ui.MUTED);
                    g.drawString("支持单键或组合键，按 Esc 取消", Ui.s(16), h / 2 + Ui.s(17));
                } else if (hotkey != null) {
                    String[] parts = hotkey.label.split(" \\+ ");
                    int x = Ui.s(14);
                    int keyH = Ui.s(30);
                    int y = h / 2 - keyH / 2;
                    g.setFont(Ui.font(12.5f, Font.BOLD));
                    FontMetrics fm = g.getFontMetrics();
                    for (int i = 0; i < parts.length; i++) {
                        String part = parts[i];
                        if (i > 0) {
                            g.setColor(Ui.MUTED);
                            g.setFont(Ui.font(12f, Font.PLAIN));
                            g.drawString("+", x + Ui.s(3), h / 2 + Ui.s(4));
                            x += Ui.s(16);
                            g.setFont(Ui.font(12.5f, Font.BOLD));
                            fm = g.getFontMetrics();
                        }
                        int kw = Math.max(Ui.s(30), fm.stringWidth(part) + Ui.s(20));
                        int kArc = Ui.s(7);
                        g.setColor(new Color(0, 0, 0, 20));
                        g.fillRoundRect(x, y + Ui.s(2), kw, keyH, kArc, kArc);
                        g.setColor(Color.WHITE);
                        g.fillRoundRect(x, y, kw, keyH, kArc, kArc);
                        g.setColor(Ui.BORDER_STRONG);
                        g.setStroke(new BasicStroke(Ui.sf(1f)));
                        g.drawRoundRect(x, y, kw - 1, keyH - 1, kArc, kArc);
                        g.setColor(Ui.INK);
                        g.drawString(part, x + (kw - fm.stringWidth(part)) / 2, y + (keyH - fm.getHeight()) / 2 + fm.getAscent());
                        x += kw + Ui.s(7);
                        if (x > w - Ui.s(40)) {
                            break;
                        }
                    }
                    g.setFont(Ui.font(12f, Font.PLAIN));
                    g.setColor(Ui.MUTED);
                    String edit = "点击修改";
                    int ew = g.getFontMetrics().stringWidth(edit);
                    g.drawString(edit, w - ew - Ui.s(14), h / 2 + Ui.s(4));
                }
            } finally {
                g.dispose();
            }
        }
    }
}
