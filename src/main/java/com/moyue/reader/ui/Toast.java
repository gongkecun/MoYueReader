package com.moyue.reader.ui;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JWindow;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.GraphicsDevice;
import java.awt.Window;
import java.awt.geom.RoundRectangle2D;

/** Lightweight non-blocking notification pill at the bottom of the main window. */
public final class Toast {
    private static JWindow current;
    private static Timer currentTimer;

    private Toast() {
    }

    public static void show(final Window owner, final String message, final boolean error) {
        if (owner == null || message == null || message.trim().isEmpty()) {
            return;
        }
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> show(owner, message, error));
            return;
        }
        dismissCurrent();
        final Color fill = error ? new Color(0x8F, 0x3D, 0x34) : new Color(0x2B, 0x2A, 0x25);
        final boolean translucent = GraphicsEnvironmentSupport.isTranslucentSupported();
        boolean fadeEnabled = translucent;
        final JWindow window = new JWindow(owner);
        current = window;
        final int arc = Ui.s(22);
        JPanel panel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                Ui.enableQuality(g2);
                g2.setColor(fill);
                if (translucent) {
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), arc, arc);
                } else {
                    g2.fillRect(0, 0, getWidth(), getHeight());
                }
                g2.dispose();
            }
        };
        panel.setOpaque(!translucent);
        if (!translucent) {
            panel.setBackground(fill);
        }
        panel.setBorder(BorderFactory.createEmptyBorder(Ui.s(10), Ui.s(20), Ui.s(10), Ui.s(20)));
        JLabel label = new JLabel(message);
        label.setFont(Ui.font(13f, java.awt.Font.PLAIN));
        label.setForeground(Color.WHITE);
        panel.add(label, BorderLayout.CENTER);
        window.setContentPane(panel);
        if (translucent) {
            window.setBackground(new Color(0, 0, 0, 0));
        }
        window.pack();
        if (translucent) {
            try {
                window.setShape(new RoundRectangle2D.Double(0, 0, window.getWidth(), window.getHeight(), arc, arc));
            } catch (Throwable ignored) {
                // shape is cosmetic
            }
        }
        int x = owner.getX() + (owner.getWidth() - window.getWidth()) / 2;
        int y = owner.getY() + owner.getHeight() - window.getHeight() - Ui.s(46);
        window.setLocation(Math.max(0, x), Math.max(0, y));
        window.setAlwaysOnTop(true);
        if (fadeEnabled) {
            try {
                window.setOpacity(0f);
            } catch (Throwable ignored) {
                fadeEnabled = false;
            }
        }
        window.setVisible(true);
        final boolean fade = fadeEnabled;
        final int[] step = {0};
        final Timer timer = new Timer(24, null);
        currentTimer = timer;
        timer.addActionListener(e -> {
            step[0]++;
            if (fade) {
                try {
                    if (step[0] <= 8) {
                        window.setOpacity(Math.min(1f, step[0] / 8f));
                    } else if (step[0] > 80) {
                        window.setOpacity(Math.max(0f, 1f - (step[0] - 80) / 10f));
                    }
                } catch (Throwable ignored) {
                    // ignore opacity issues
                }
            }
            if (step[0] > 92) {
                timer.stop();
                if (currentTimer == timer) {
                    currentTimer = null;
                }
                if (current == window) {
                    current = null;
                }
                window.dispose();
            }
        });
        timer.start();
    }

    private static void dismissCurrent() {
        if (currentTimer != null) {
            currentTimer.stop();
            currentTimer = null;
        }
        if (current != null) {
            current.dispose();
            current = null;
        }
    }

    private static final class GraphicsEnvironmentSupport {
        static boolean isTranslucentSupported() {
            try {
                GraphicsDevice device = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
                return device.isWindowTranslucencySupported(java.awt.GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT);
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
