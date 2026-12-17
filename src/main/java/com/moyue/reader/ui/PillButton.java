package com.moyue.reader.ui;

import javax.swing.JButton;
import javax.swing.Timer;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Flat, rounded button with a small hover/press animation. Fully custom painted for consistent UI. */
public final class PillButton extends JButton {
    private Color fill;
    private Color hoverFill;
    private Color foreground;
    private Color borderColor;
    private String iconName;
    private int iconLogicalSize = 16;
    private int padLeft = 16;
    private int padRight = 16;
    private int padY = 9;
    private int radius = 10;
    private float fontSize = 13.5f;
    private boolean bold = false;
    private float hover;
    private float target;
    private Timer timer;
    private boolean square;
    private int squareLogicalSize = 36;

    public PillButton(String text, String iconName) {
        super(text == null ? "" : text);
        this.iconName = iconName;
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setOpaque(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setMargin(new Insets(0, 0, 0, 0));
        setBorder(javax.swing.BorderFactory.createEmptyBorder());
        setForeground(Ui.INK);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (isEnabled()) {
                    animateTo(1f);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                animateTo(0f);
            }
        });
    }

    public static PillButton primary(String text, String icon) {
        PillButton b = new PillButton(text, icon);
        b.fill = Ui.ACCENT;
        b.hoverFill = Ui.ACCENT_HOVER;
        b.foreground = Color.WHITE;
        b.bold = true;
        return b;
    }

    public static PillButton secondary(String text, String icon) {
        PillButton b = new PillButton(text, icon);
        b.fill = Ui.SURFACE;
        b.hoverFill = new Color(0xF3, 0xEF, 0xE7);
        b.foreground = Ui.INK;
        b.borderColor = Ui.BORDER_STRONG;
        return b;
    }

    public static PillButton ghost(String text, String icon) {
        PillButton b = new PillButton(text, icon);
        b.fill = new Color(0, 0, 0, 0);
        b.hoverFill = new Color(0xEA, 0xE5, 0xDB);
        b.foreground = Ui.INK_SOFT;
        return b;
    }

    public static PillButton danger(String text, String icon) {
        PillButton b = new PillButton(text, icon);
        b.fill = Ui.DANGER;
        b.hoverFill = new Color(0x99, 0x3D, 0x33);
        b.foreground = Color.WHITE;
        b.bold = true;
        return b;
    }

    public static PillButton dangerGhost(String text, String icon) {
        PillButton b = new PillButton(text, icon);
        b.fill = Ui.DANGER_SOFT;
        b.hoverFill = new Color(0xF6, 0xDD, 0xD8);
        b.foreground = Ui.DANGER;
        return b;
    }

    public static PillButton dark(String text, String icon) {
        PillButton b = new PillButton(text, icon);
        b.fill = new Color(0x2B, 0x2A, 0x25);
        b.hoverFill = new Color(0x3D, 0x3B, 0x34);
        b.foreground = new Color(0xFA, 0xF7, 0xF0);
        b.bold = true;
        return b;
    }

    public PillButton square(int logicalSize) {
        this.square = true;
        this.squareLogicalSize = Math.max(16, logicalSize);
        this.padLeft = 0;
        this.padRight = 0;
        this.padY = 0;
        Dimension d = new Dimension(Ui.s(this.squareLogicalSize), Ui.s(this.squareLogicalSize));
        setPreferredSize(d);
        setMinimumSize(d);
        return this;
    }

    public PillButton iconSize(int logicalSize) {
        this.iconLogicalSize = logicalSize;
        invalidate();
        return this;
    }

    public PillButton padding(int horizontal, int vertical) {
        this.padLeft = horizontal;
        this.padRight = horizontal;
        this.padY = vertical;
        invalidate();
        return this;
    }

    public PillButton font(float logicalSize, boolean bold) {
        this.fontSize = logicalSize;
        this.bold = bold;
        invalidate();
        return this;
    }

    public PillButton fill(Color fill, Color hover, Color foreground) {
        this.fill = fill;
        this.hoverFill = hover;
        this.foreground = foreground;
        return this;
    }

    public PillButton bordered(Color border) {
        this.borderColor = border;
        return this;
    }

    public PillButton radius(int logicalRadius) {
        this.radius = logicalRadius;
        return this;
    }

    private void animateTo(float value) {
        target = value;
        if (timer == null) {
            timer = new Timer(15, e -> {
                hover += (target - hover) * 0.28f;
                if (Math.abs(target - hover) < 0.02f) {
                    hover = target;
                    timer.stop();
                }
                repaint();
            });
        }
        if (!timer.isRunning()) {
            timer.start();
        }
    }

    @Override
    public void setEnabled(boolean b) {
        super.setEnabled(b);
        setCursor(b ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
        repaint();
    }

    @Override
    public Dimension getPreferredSize() {
        if (square) {
            return new Dimension(Ui.s(squareLogicalSize), Ui.s(squareLogicalSize));
        }
        Font font = getButtonFont();
        FontMetrics fm = getFontMetrics(font);
        String text = getText() == null ? "" : getText();
        int w = fm.stringWidth(text);
        int h = fm.getHeight();
        int icon = (iconName != null && !iconName.isEmpty()) ? Ui.s(iconLogicalSize) : 0;
        if (icon > 0 && !text.isEmpty()) {
            w += icon + Ui.s(6);
            h = Math.max(h, icon);
        } else if (icon > 0) {
            w = icon;
            h = icon;
        }
        return new Dimension(w + Ui.s(padLeft + padRight), h + Ui.s(padY * 2));
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    private Font getButtonFont() {
        return Ui.font(fontSize, bold ? Font.BOLD : Font.PLAIN);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            Ui.enableQuality(g);
            int w = getWidth();
            int h = getHeight();
            int arc = Ui.s(radius);
            Color base = fill == null ? new Color(0, 0, 0, 0) : fill;
            Color hoverCol = hoverFill == null ? base : hoverFill;
            double t = Math.max(0.0, Math.min(1.0, hover));
            int mixAlpha = (int) Math.round(base.getAlpha() * (1.0 - t) + hoverCol.getAlpha() * t);
            Color mixed = Ui.mix(base, hoverCol, t);
            if (!isEnabled() && mixAlpha > 0) {
                mixed = Ui.mix(mixed, Ui.SURFACE_ALT, 0.55);
            }
            Color current = new Color(mixed.getRed(), mixed.getGreen(), mixed.getBlue(),
                    isEnabled() ? mixAlpha : Math.min(mixAlpha, base.getAlpha() == 0 ? 0 : mixAlpha));
            int pressOffset = getModel().isArmed() && getModel().isPressed() ? Ui.s(1) : 0;
            g.translate(0, pressOffset);
            if (current.getAlpha() > 0) {
                g.setColor(current);
                g.fillRoundRect(0, 0, w, h, arc, arc);
            }
            if (borderColor != null && isEnabled()) {
                g.setColor(Ui.mix(borderColor, Ui.BORDER_STRONG, hover));
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            }
            if (isFocusOwner()) {
                g.setColor(Ui.alpha(Ui.ACCENT, 0.55));
                g.drawRoundRect(Ui.s(2), Ui.s(2), w - Ui.s(4) - 1, h - Ui.s(4) - 1, Math.max(4, arc - Ui.s(3)), Math.max(4, arc - Ui.s(3)));
            }
            Color fg = foreground == null ? Ui.INK : foreground;
            if (!isEnabled()) {
                fg = Ui.alpha(fg, 0.45);
            }
            Font font = getButtonFont();
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            String text = getText() == null ? "" : getText();
            int iconPx = Ui.s(iconLogicalSize);
            int iconW = iconName != null && !iconName.isEmpty() ? iconPx : 0;
            int textW = text.isEmpty() ? 0 : fm.stringWidth(text);
            int gap = iconW > 0 && textW > 0 ? Ui.s(6) : 0;
            int contentW = iconW + gap + textW;
            int x = (w - contentW) / 2;
            int baseY = (h - fm.getHeight()) / 2 + fm.getAscent();
            if (iconW > 0) {
                Icons.paint(g, iconName, x, (h - iconPx) / 2.0, iconPx, fg, 1.8f);
                x += iconW + gap;
            }
            if (!text.isEmpty()) {
                g.setColor(fg);
                g.drawString(text, x, baseY);
            }
        } finally {
            g.dispose();
        }
    }
}
