package com.moyue.reader.ui;

import com.moyue.reader.layout.LayoutAtom;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

/** Draws layout atoms with the active reading colours. Shared by the reader and chapter previews. */
final class AtomPainter {
    private AtomPainter() {
    }

    static void paintAtom(Graphics2D g, LayoutAtom atom, double x0, double y0, Color ink, Color background,
                          Color accent, float alpha) {
        if (atom == null) {
            return;
        }
        switch (atom.kind) {
            case TEXT:
            case END:
                paintText(g, atom, x0, y0, ink, accent, alpha);
                break;
            case IMAGE:
                paintImage(g, atom, x0, y0, ink, background, alpha);
                break;
            case RULE:
                paintRule(g, atom, x0, y0, ink, alpha);
                break;
            default:
                break;
        }
    }

    private static void paintText(Graphics2D g, LayoutAtom atom, double x0, double y0, Color ink, Color accent,
                                  float alpha) {
        boolean title = atom.role == LayoutAtom.ROLE_TITLE;
        boolean quote = atom.role == LayoutAtom.ROLE_QUOTE;
        boolean end = atom.role == LayoutAtom.ROLE_END;
        double a = alpha;
        if (end) {
            a *= 0.52f;
        } else if (quote) {
            a *= 0.88f;
        }

        if (title && (atom.marginTop > 0.01 || atom.pageTopInset > 0.01)) {
            // Short editorial rule above the chapter heading.
            double h = atom.height;
            double lineW = Math.min(34.0, Math.max(18.0, h * 0.72));
            double lineH = Math.max(1.6, h * 0.052);
            double cx = x0 + atom.textX + atom.textWidth / 2.0;
            double ry = y0 - h * 0.30;
            g.setColor(Ui.alpha(accent, 0.62 * a));
            g.fill(new RoundRectangle2D.Double(cx - lineW / 2.0, ry, lineW, lineH, lineH, lineH));
            double dot = lineH * 1.25;
            g.fill(new Ellipse2D.Double(cx + lineW / 2.0 + lineH * 1.3, ry + lineH / 2.0 - dot / 2.0, dot, dot));
        }

        if (atom.role == LayoutAtom.ROLE_LIST && atom.bullet) {
            double r = Math.max(1.8, atom.height * 0.062);
            double cx = x0 + atom.textX - Math.max(9.0, atom.height * 0.42);
            double cy = y0 + atom.baseline - atom.height * 0.13;
            g.setColor(Ui.alpha(accent, 0.85 * a));
            g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        }
        if (quote) {
            double barX = x0 + Math.max(2.0, atom.textX * 0.20);
            double barW = Math.max(2.2, atom.textX * 0.058);
            g.setColor(Ui.alpha(accent, 0.38 * a));
            g.fill(new RoundRectangle2D.Double(barX, y0 + atom.height * 0.04, barW,
                    Math.max(1.0, atom.height * 0.92), barW, barW));
        }
        if (atom.textLayout != null) {
            g.setColor(Ui.alpha(quote || end ? Ui.mix(ink, new Color(0x80, 0x80, 0x80), 0.12) : ink, a));
            atom.textLayout.draw(g, (float) (x0 + atom.textX), (float) (y0 + atom.baseline));
        }
    }

    private static void paintImage(Graphics2D g, LayoutAtom atom, double x0, double y0, Color ink, Color background,
                                   float alpha) {
        double ix = x0 + atom.imageX;
        double iy = y0;
        double iw = atom.imageWidth;
        double ih = atom.imageHeight;
        if (atom.image != null) {
            java.awt.Shape old = g.getClip();
            double arc = Math.max(4.0, Math.min(10.0, ih * 0.035));
            g.clip(new RoundRectangle2D.Double(ix, iy, iw, ih, arc, arc));
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(atom.image, (int) Math.round(ix), (int) Math.round(iy), (int) Math.round(iw),
                    (int) Math.round(ih), null);
            g.setClip(old);
            g.setColor(Ui.alpha(ink, 0.10 * alpha));
            g.setStroke(new BasicStroke(Math.max(1f, Ui.sf(1f))));
            g.draw(new RoundRectangle2D.Double(ix + 0.5, iy + 0.5, iw - 1, ih - 1, arc, arc));
        } else {
            Color fill = Ui.mix(background, ink, 0.055);
            g.setColor(Ui.alpha(fill, alpha));
            double arc = Math.max(6.0, Math.min(14.0, ih * 0.12));
            g.fill(new RoundRectangle2D.Double(ix, iy, iw, ih, arc, arc));
            g.setColor(Ui.alpha(ink, 0.16 * alpha));
            g.setStroke(new BasicStroke(Math.max(1f, Ui.sf(1f)), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                    1f, new float[]{5f, 5f}, 0f));
            g.draw(new RoundRectangle2D.Double(ix + 0.5, iy + 0.5, iw - 1, ih - 1, arc, arc));
            String text = atom.placeholderText == null ? "图片暂时无法显示" : atom.placeholderText;
            Font font = Ui.font(12.5f, Font.PLAIN);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            g.setColor(Ui.alpha(ink, 0.58 * alpha));
            g.drawString(text, (float) (ix + (iw - fm.stringWidth(text)) / 2.0),
                    (float) (iy + (ih + fm.getAscent() - fm.getDescent()) / 2.0));
        }
    }

    private static void paintRule(Graphics2D g, LayoutAtom atom, double x0, double y0, Color ink, float alpha) {
        double w = atom.ruleWidth;
        g.setColor(Ui.alpha(ink, 0.22 * alpha));
        double h = 1.5;
        g.fill(new RoundRectangle2D.Double(x0 + atom.imageX, y0, w, h, h, h));
    }
}
