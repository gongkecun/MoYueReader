package com.moyue.reader.ui;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** Vector-drawn line icons on a 24x24 grid so they stay sharp at any DPI and on every OS. */
public final class Icons {
    private Icons() {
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
        g.draw(new java.awt.geom.Line2D.Double(x1, y1, x2, y2));
    }

    public static void paint(Graphics2D graphics, String name, double x, double y, double size, Color color, float weight) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.translate(x, y);
            double scale = size / 24.0;
            g.scale(scale, scale);
            g.setColor(color);
            g.setStroke(new BasicStroke(weight, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
            if ("back".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(15, 5);
                    lineTo(8, 12);
                    lineTo(15, 19);
                }});
                line(g, 8, 12, 21, 12);
            } else if ("chevronRight".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(9, 5);
                    lineTo(16, 12);
                    lineTo(9, 19);
                }});
            } else if ("chevronLeft".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(15, 5);
                    lineTo(8, 12);
                    lineTo(15, 19);
                }});
            } else if ("chevronDown".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(5, 9);
                    lineTo(12, 16);
                    lineTo(19, 9);
                }});
            } else if ("plus".equals(name)) {
                line(g, 12, 5, 12, 19);
                line(g, 5, 12, 19, 12);
            } else if ("minus".equals(name)) {
                line(g, 5, 12, 19, 12);
            } else if ("close".equals(name)) {
                line(g, 6, 6, 18, 18);
                line(g, 18, 6, 6, 18);
            } else if ("check".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(5, 12.5);
                    lineTo(10, 17.5);
                    lineTo(19, 7);
                }});
            } else if ("search".equals(name)) {
                g.draw(new Ellipse2D.Double(4, 4, 13, 13));
                line(g, 15.2, 15.2, 20, 20);
            } else if ("settings".equals(name)) {
                g.draw(new Ellipse2D.Double(8.2, 8.2, 7.6, 7.6));
                g.draw(new Ellipse2D.Double(10.8, 10.8, 2.4, 2.4));
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    g.draw(new java.awt.geom.Line2D.Double(12 + Math.cos(a) * 6.4, 12 + Math.sin(a) * 6.4,
                            12 + Math.cos(a) * 9.2, 12 + Math.sin(a) * 9.2));
                }
            } else if ("clock".equals(name)) {
                g.draw(new Ellipse2D.Double(3.5, 3.5, 17, 17));
                g.draw(new Path2D.Double() {{
                    moveTo(12, 7.5);
                    lineTo(12, 12);
                    lineTo(15.3, 14.2);
                }});
            } else if ("trash".equals(name)) {
                line(g, 4.5, 7, 19.5, 7);
                g.draw(new Path2D.Double() {{
                    moveTo(9, 7);
                    lineTo(9.6, 4.5);
                    lineTo(14.4, 4.5);
                    lineTo(15, 7);
                }});
                g.draw(new Path2D.Double() {{
                    moveTo(6.5, 7);
                    lineTo(7.6, 19.5);
                    lineTo(16.4, 19.5);
                    lineTo(17.5, 7);
                }});
                line(g, 10, 10.5, 10.4, 16);
                line(g, 14, 10.5, 13.6, 16);
            } else if ("edit".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(4.5, 19.5);
                    lineTo(5.6, 14.8);
                    lineTo(15.8, 4.6);
                    lineTo(19.4, 8.2);
                    lineTo(9.2, 18.4);
                    closePath();
                }});
                line(g, 13.6, 6.8, 17.2, 10.4);
            } else if ("list".equals(name)) {
                line(g, 9, 6.5, 20, 6.5);
                line(g, 9, 12, 20, 12);
                line(g, 9, 17.5, 20, 17.5);
                g.fill(new Ellipse2D.Double(4.2, 5.7, 1.6, 1.6));
                g.fill(new Ellipse2D.Double(4.2, 11.2, 1.6, 1.6));
                g.fill(new Ellipse2D.Double(4.2, 16.7, 1.6, 1.6));
            } else if ("eyedropper".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(4.2, 19.8);
                    lineTo(5.6, 14.6);
                    lineTo(14.8, 5.4);
                    lineTo(18.6, 9.2);
                    lineTo(9.4, 18.4);
                    closePath();
                }});
                g.draw(new Path2D.Double() {{
                    moveTo(13.2, 7);
                    lineTo(17, 10.8);
                }});
                g.draw(new Path2D.Double() {{
                    moveTo(15.8, 4.4);
                    lineTo(17.4, 2.8);
                    lineTo(21.2, 6.6);
                    lineTo(19.6, 8.2);
                }});
            } else if ("book".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(12, 6.5);
                    curveTo(9.5, 4.8, 6.2, 4.8, 3.5, 5.8);
                    lineTo(3.5, 18.7);
                    curveTo(6.2, 17.7, 9.5, 17.7, 12, 19.4);
                    curveTo(14.5, 17.7, 17.8, 17.7, 20.5, 18.7);
                    lineTo(20.5, 5.8);
                    curveTo(17.8, 4.8, 14.5, 4.8, 12, 6.5);
                    closePath();
                }});
                line(g, 12, 6.5, 12, 19.4);
            } else if ("keyboard".equals(name)) {
                g.draw(new RoundRectangle2D.Double(2.5, 5.5, 19, 13, 3, 3));
                line(g, 6.5, 10, 6.5, 10.01);
                line(g, 10, 10, 10, 10.01);
                line(g, 13.5, 10, 13.5, 10.01);
                line(g, 17, 10, 17, 10.01);
                line(g, 8, 14.5, 16, 14.5);
            } else if ("monitor".equals(name)) {
                g.draw(new RoundRectangle2D.Double(3, 4.5, 18, 12.5, 2.5, 2.5));
                line(g, 8.5, 20, 15.5, 20);
                line(g, 12, 17, 12, 20);
            } else if ("fullscreen".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(4, 9);
                    lineTo(4, 4);
                    lineTo(9, 4);
                }});
                g.draw(new Path2D.Double() {{
                    moveTo(15, 4);
                    lineTo(20, 4);
                    lineTo(20, 9);
                }});
                g.draw(new Path2D.Double() {{
                    moveTo(20, 15);
                    lineTo(20, 20);
                    lineTo(15, 20);
                }});
                g.draw(new Path2D.Double() {{
                    moveTo(9, 20);
                    lineTo(4, 20);
                    lineTo(4, 15);
                }});
            } else if ("info".equals(name)) {
                g.draw(new Ellipse2D.Double(3.5, 3.5, 17, 17));
                line(g, 12, 11, 12, 16.5);
                g.fill(new Ellipse2D.Double(11.1, 7.2, 1.8, 1.8));
            } else if ("eye".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(2.5, 12);
                    curveTo(6, 6.2, 18, 6.2, 21.5, 12);
                    curveTo(18, 17.8, 6, 17.8, 2.5, 12);
                    closePath();
                }});
                g.draw(new Ellipse2D.Double(8.8, 8.8, 6.4, 6.4));
            } else if ("spark".equals(name)) {
                g.draw(new Path2D.Double() {{
                    moveTo(12, 2.8);
                    lineTo(13.9, 9.6);
                    lineTo(20.7, 11.5);
                    lineTo(13.9, 13.4);
                    lineTo(12, 20.2);
                    lineTo(10.1, 13.4);
                    lineTo(3.3, 11.5);
                    lineTo(10.1, 9.6);
                    closePath();
                }});
            } else {
                g.draw(new Ellipse2D.Double(5, 5, 14, 14));
            }
        } finally {
            g.dispose();
        }
    }
}
