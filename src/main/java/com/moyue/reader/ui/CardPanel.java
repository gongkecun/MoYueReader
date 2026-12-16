package com.moyue.reader.ui;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;

/** Rounded surface card with a subtle hairline border and optional soft drop shadow. */
public final class CardPanel extends JPanel {
    private Color fill = Ui.SURFACE;
    private Color border = Ui.BORDER;
    private int radius = 16;
    private boolean shadow = false;
    private int pad = 0;

    public CardPanel(LayoutManager layout) {
        super(layout);
        setOpaque(false);
    }

    public CardPanel fill(Color fill) {
        this.fill = fill;
        return this;
    }

    public CardPanel border(Color border) {
        this.border = border;
        return this;
    }

    public CardPanel radius(int radius) {
        this.radius = radius;
        return this;
    }

    public CardPanel shadow(boolean shadow) {
        this.shadow = shadow;
        return this;
    }

    public CardPanel padding(int pad) {
        this.pad = pad;
        return this;
    }

    @Override
    public javax.swing.border.Border getBorder() {
        if (pad > 0) {
            return javax.swing.BorderFactory.createEmptyBorder(Ui.s(pad), Ui.s(pad), Ui.s(pad), Ui.s(pad));
        }
        return super.getBorder();
    }

    @Override
    public java.awt.Insets getInsets() {
        if (pad > 0) {
            int p = Ui.s(pad);
            return new java.awt.Insets(p, p, p, p);
        }
        return super.getInsets();
    }

    @Override
    public java.awt.Insets getInsets(java.awt.Insets insets) {
        if (pad > 0) {
            int p = Ui.s(pad);
            insets.set(p, p, p, p);
            return insets;
        }
        return super.getInsets(insets);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            Ui.enableQuality(g);
            int w = getWidth();
            int h = getHeight();
            int arc = Ui.s(radius);
            if (shadow) {
                for (int i = Ui.s(5); i >= 1; i--) {
                    g.setColor(new Color(40, 34, 24, 5));
                    g.fillRoundRect(i, i + Ui.s(2), w - i * 2, h - i * 2, arc, arc);
                }
            }
            g.setColor(fill);
            g.fillRoundRect(0, 0, w, h, arc, arc);
            if (border != null) {
                g.setColor(border);
                g.drawRoundRect(0, 0, w - 1, h - 1, arc, arc);
            }
        } finally {
            g.dispose();
        }
    }
}
