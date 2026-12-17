package com.moyue.reader.ui;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** Vector-drawn line icons on a 24x24 grid so they stay sharp at any DPI and on every OS. */
public final class Icons {
    private static final Shape BACK_ARROW = polyline(false, 15, 5, 8, 12, 15, 19);
    private static final Shape CHEVRON_RIGHT = polyline(false, 9, 5, 16, 12, 9, 19);
    private static final Shape CHEVRON_LEFT = polyline(false, 15, 5, 8, 12, 15, 19);
    private static final Shape CHEVRON_DOWN = polyline(false, 5, 9, 12, 16, 19, 9);
    private static final Shape CHECK_PATH = polyline(false, 5, 12.5, 10, 17.5, 19, 7);
    private static final Shape CLOCK_HANDS = polyline(false, 12, 7.5, 12, 12, 15.3, 14.2);
    private static final Shape TRASH_LID = polyline(false, 9, 7, 9.6, 4.5, 14.4, 4.5, 15, 7);
    private static final Shape TRASH_BODY = polyline(false, 6.5, 7, 7.6, 19.5, 16.4, 19.5, 17.5, 7);
    private static final Shape EDIT_BODY = polyline(true, 4.5, 19.5, 5.6, 14.8, 15.8, 4.6, 19.4, 8.2, 9.2, 18.4);
    private static final Shape EYEDROPPER_TIP = polyline(true, 4.2, 19.8, 5.6, 14.6, 14.8, 5.4, 18.6, 9.2, 9.4, 18.4);
    private static final Shape EYEDROPPER_COLLAR = new Line2D.Double(13.2, 7, 17, 10.8);
    private static final Shape EYEDROPPER_BULB = polyline(false, 15.8, 4.4, 17.4, 2.8, 21.2, 6.6, 19.6, 8.2);
    private static final Shape BOOK_OUTLINE = buildBookOutline();
    private static final Shape FULLSCREEN_TL = polyline(false, 4, 9, 4, 4, 9, 4);
    private static final Shape FULLSCREEN_TR = polyline(false, 15, 4, 20, 4, 20, 9);
    private static final Shape FULLSCREEN_BR = polyline(false, 20, 15, 20, 20, 15, 20);
    private static final Shape FULLSCREEN_BL = polyline(false, 9, 20, 4, 20, 4, 15);
    private static final Shape EYE_OUTLINE = buildEyeOutline();
    private static final Shape SPARK_PATH = polyline(true,
            12, 2.8, 13.9, 9.6, 20.7, 11.5, 13.9, 13.4, 12, 20.2, 10.1, 13.4, 3.3, 11.5, 10.1, 9.6);
    private static final Shape[] SETTINGS_TEETH = buildSettingsTeeth();

    private static final Shape SEARCH_RING = new Ellipse2D.Double(4, 4, 13, 13);
    private static final Shape SETTINGS_OUTER = new Ellipse2D.Double(8.2, 8.2, 7.6, 7.6);
    private static final Shape SETTINGS_INNER = new Ellipse2D.Double(10.8, 10.8, 2.4, 2.4);
    private static final Shape CLOCK_RING = new Ellipse2D.Double(3.5, 3.5, 17, 17);
    private static final Shape LIST_DOT_1 = new Ellipse2D.Double(4.2, 5.7, 1.6, 1.6);
    private static final Shape LIST_DOT_2 = new Ellipse2D.Double(4.2, 11.2, 1.6, 1.6);
    private static final Shape LIST_DOT_3 = new Ellipse2D.Double(4.2, 16.7, 1.6, 1.6);
    private static final Shape KEYBOARD_FRAME = new RoundRectangle2D.Double(2.5, 5.5, 19, 13, 3, 3);
    private static final Shape MONITOR_FRAME = new RoundRectangle2D.Double(3, 4.5, 18, 12.5, 2.5, 2.5);
    private static final Shape INFO_DOT = new Ellipse2D.Double(11.1, 7.2, 1.8, 1.8);
    private static final Shape EYE_PUPIL = new Ellipse2D.Double(8.8, 8.8, 6.4, 6.4);
    private static final Shape FALLBACK_CIRCLE = new Ellipse2D.Double(5, 5, 14, 14);

    private Icons() {
    }

    private static Path2D.Double polyline(boolean close, double... coords) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(coords[0], coords[1]);
        for (int i = 2; i < coords.length; i += 2) {
            path.lineTo(coords[i], coords[i + 1]);
        }
        if (close) {
            path.closePath();
        }
        return path;
    }

    private static Path2D.Double buildBookOutline() {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(12, 6.5);
        path.curveTo(9.5, 4.8, 6.2, 4.8, 3.5, 5.8);
        path.lineTo(3.5, 18.7);
        path.curveTo(6.2, 17.7, 9.5, 17.7, 12, 19.4);
        path.curveTo(14.5, 17.7, 17.8, 17.7, 20.5, 18.7);
        path.lineTo(20.5, 5.8);
        path.curveTo(17.8, 4.8, 14.5, 4.8, 12, 6.5);
        path.closePath();
        return path;
    }

    private static Path2D.Double buildEyeOutline() {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(2.5, 12);
        path.curveTo(6, 6.2, 18, 6.2, 21.5, 12);
        path.curveTo(18, 17.8, 6, 17.8, 2.5, 12);
        path.closePath();
        return path;
    }

    private static Shape[] buildSettingsTeeth() {
        Shape[] teeth = new Shape[8];
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            teeth[i] = new Line2D.Double(12 + Math.cos(a) * 6.4, 12 + Math.sin(a) * 6.4,
                    12 + Math.cos(a) * 9.2, 12 + Math.sin(a) * 9.2);
        }
        return teeth;
    }

    public static Icon of(final String name, final int logicalSize, final Color color) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Icons.paint((Graphics2D) g, name, x, y, logicalSize, color, 1.75f);
            }

            @Override
            public int getIconWidth() {
                return logicalSize;
            }

            @Override
            public int getIconHeight() {
                return logicalSize;
            }
        };
    }

    private static void line(Graphics2D g, double x1, double y1, double x2, double y2) {
        g.draw(new Line2D.Double(x1, y1, x2, y2));
    }

    public static void paint(Graphics2D graphics, String name, double x, double y, double size, Color color, float weight) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            double scale = size / 24.0;
            g.scale(scale, scale);
            g.setColor(color);
            g.setStroke(new BasicStroke(weight, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            if ("back".equals(name)) {
                g.draw(BACK_ARROW);
                line(g, 8, 12, 21, 12);
            } else if ("chevronRight".equals(name)) {
                g.draw(CHEVRON_RIGHT);
            } else if ("chevronLeft".equals(name)) {
                g.draw(CHEVRON_LEFT);
            } else if ("chevronDown".equals(name)) {
                g.draw(CHEVRON_DOWN);
            } else if ("plus".equals(name)) {
                line(g, 12, 5, 12, 19);
                line(g, 5, 12, 19, 12);
            } else if ("minus".equals(name)) {
                line(g, 5, 12, 19, 12);
            } else if ("close".equals(name)) {
                line(g, 6, 6, 18, 18);
                line(g, 18, 6, 6, 18);
            } else if ("check".equals(name)) {
                g.draw(CHECK_PATH);
            } else if ("search".equals(name)) {
                g.draw(SEARCH_RING);
                line(g, 15.2, 15.2, 20, 20);
            } else if ("settings".equals(name)) {
                g.draw(SETTINGS_OUTER);
                g.draw(SETTINGS_INNER);
                for (Shape tooth : SETTINGS_TEETH) {
                    g.draw(tooth);
                }
            } else if ("clock".equals(name)) {
                g.draw(CLOCK_RING);
                g.draw(CLOCK_HANDS);
            } else if ("trash".equals(name)) {
                line(g, 4.5, 7, 19.5, 7);
                g.draw(TRASH_LID);
                g.draw(TRASH_BODY);
                line(g, 10, 10.5, 10.4, 16);
                line(g, 14, 10.5, 13.6, 16);
            } else if ("edit".equals(name)) {
                g.draw(EDIT_BODY);
                line(g, 13.6, 6.8, 17.2, 10.4);
            } else if ("list".equals(name)) {
                line(g, 9, 6.5, 20, 6.5);
                line(g, 9, 12, 20, 12);
                line(g, 9, 17.5, 20, 17.5);
                g.fill(LIST_DOT_1);
                g.fill(LIST_DOT_2);
                g.fill(LIST_DOT_3);
            } else if ("eyedropper".equals(name)) {
                g.draw(EYEDROPPER_TIP);
                g.draw(EYEDROPPER_COLLAR);
                g.draw(EYEDROPPER_BULB);
            } else if ("book".equals(name)) {
                g.draw(BOOK_OUTLINE);
                line(g, 12, 6.5, 12, 19.4);
            } else if ("keyboard".equals(name)) {
                g.draw(KEYBOARD_FRAME);
                line(g, 6.5, 10, 6.5, 10.01);
                line(g, 10, 10, 10, 10.01);
                line(g, 13.5, 10, 13.5, 10.01);
                line(g, 17, 10, 17, 10.01);
                line(g, 8, 14.5, 16, 14.5);
            } else if ("monitor".equals(name)) {
                g.draw(MONITOR_FRAME);
                line(g, 8.5, 20, 15.5, 20);
                line(g, 12, 17, 12, 20);
            } else if ("fullscreen".equals(name)) {
                g.draw(FULLSCREEN_TL);
                g.draw(FULLSCREEN_TR);
                g.draw(FULLSCREEN_BR);
                g.draw(FULLSCREEN_BL);
            } else if ("info".equals(name)) {
                g.draw(CLOCK_RING);
                line(g, 12, 11, 12, 16.5);
                g.fill(INFO_DOT);
            } else if ("eye".equals(name)) {
                g.draw(EYE_OUTLINE);
                g.draw(EYE_PUPIL);
            } else if ("spark".equals(name)) {
                g.draw(SPARK_PATH);
            } else {
                g.draw(FALLBACK_CIRCLE);
            }
        } finally {
            g.dispose();
        }
    }
}
