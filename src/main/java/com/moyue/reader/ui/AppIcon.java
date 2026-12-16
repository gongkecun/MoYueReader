package com.moyue.reader.ui;

import com.moyue.reader.AppInfo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Generates the application icon at runtime so no binary asset is required. */
public final class AppIcon {
    private AppIcon() {
    }

    public static List<java.awt.Image> icons() {
        List<java.awt.Image> list = new ArrayList<java.awt.Image>();
        list.add(create(64));
        list.add(create(48));
        list.add(create(32));
        list.add(create(20));
        list.add(create(16));
        return list;
    }

    public static BufferedImage create(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            double arc = size * 0.24;
            g.setPaint(new GradientPaint(0, 0, new Color(0x4A, 0x7B, 0x68), size, size, new Color(0x25, 0x43, 0x37)));
            g.fill(new RoundRectangle2D.Double(0, 0, size, size, arc, arc));
            g.setColor(new Color(255, 255, 255, 34));
            g.fillOval((int) (size * 0.48), (int) (-size * 0.25), (int) (size * 1.05), (int) (size * 1.05));
            g.setColor(new Color(0xF1, 0xE8, 0xD8, 70));
            g.setStroke(new BasicStroke(Math.max(1f, size * 0.025f)));
            g.draw(new RoundRectangle2D.Double(size * 0.07, size * 0.07, size * 0.86, size * 0.86,
                    arc * 0.8, arc * 0.8));
            g.setColor(Color.WHITE);
            g.setFont(new Font(Ui.serifFamily(), Font.BOLD, Math.max(8, Math.round(size * 0.56f))));
            FontMetrics fm = g.getFontMetrics();
            String mark = size <= 24 ? "墨" : "墨";
            int tx = (size - fm.stringWidth(mark)) / 2;
            int ty = (size - fm.getHeight()) / 2 + fm.getAscent() - Math.round(size * 0.015f);
            g.drawString(mark, tx, ty);
        } finally {
            g.dispose();
        }
        return image;
    }
}
