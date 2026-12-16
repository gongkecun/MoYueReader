package com.moyue.reader.ui;

import com.moyue.reader.core.ThemeUtil;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.AWTException;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;

/**
 * Full-screen eyedropper. Captures all monitors once, shows the frozen screenshot edge-to-edge and
 * lets the user move a magnifier, click to pick, or press Esc to cancel. Picked colours are read
 * from the captured screenshot, never from the overlay itself.
 */
public final class ScreenColorPicker {
    private ScreenColorPicker() {
    }

    public static Color pick(Component parent) {
        if (GraphicsEnvironment.isHeadless()) {
            return null;
        }
        Rectangle union = virtualScreenBounds();
        BufferedImage screenshot;
        try {
            Robot robot = new Robot();
            screenshot = robot.createScreenCapture(union);
        } catch (AWTException | RuntimeException | Error e) {
            AppDialogs.message(parent, "无法屏幕取色",
                    "当前系统环境不允许截取屏幕（可能是无图形桌面、Wayland 权限或远程会话限制）。<br>"
                            + "你仍然可以使用色板选择颜色。");
            return null;
        }
        if (screenshot == null) {
            return null;
        }
        PickerDialog dialog = new PickerDialog(screenshot, union);
        dialog.setVisible(true);
        return dialog.result;
    }

    private static Rectangle virtualScreenBounds() {
        Rectangle union = null;
        for (GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            Rectangle b = device.getDefaultConfiguration().getBounds();
            union = union == null ? new Rectangle(b) : union.union(b);
        }
        if (union == null) {
            union = new Rectangle(java.awt.Toolkit.getDefaultToolkit().getScreenSize());
        }
        return union;
    }

    private static final class PickerDialog extends JDialog {
        private Color result;
        private final PickerPanel panel;

        PickerDialog(BufferedImage screenshot, Rectangle bounds) {
            super((Window) null, "", ModalityType.APPLICATION_MODAL);
            setUndecorated(true);
            setAlwaysOnTop(true);
            setBounds(bounds);
            panel = new PickerPanel(this, screenshot, bounds);
            setContentPane(panel);
            getRootPane().registerKeyboardAction(new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    result = null;
                    dispose();
                }
            }, KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            addWindowListener(new WindowAdapter() {
                @Override
                public void windowOpened(WindowEvent e) {
                    panel.requestFocusInWindow();
                }
            });
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
        }
    }

    private static final class PickerPanel extends JComponent {
        private final PickerDialog dialog;
        private final BufferedImage shot;
        private final Rectangle screenBounds;
        private Point mouse = new Point(-1, -1);
        private Color hovered = Color.WHITE;

        PickerPanel(PickerDialog dialog, BufferedImage shot, Rectangle screenBounds) {
            this.dialog = dialog;
            this.shot = shot;
            this.screenBounds = screenBounds;
            setFocusable(true);
            MouseAdapter mouseAdapter = new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    updateMouse(e.getPoint());
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    updateMouse(e.getPoint());
                }

                @Override
                public void mousePressed(MouseEvent e) {
                    updateMouse(e.getPoint());
                    if (SwingUtilities.isRightMouseButton(e)) {
                        PickerPanel.this.dialog.result = null;
                        PickerPanel.this.dialog.dispose();
                    } else if (SwingUtilities.isLeftMouseButton(e)) {
                        PickerPanel.this.dialog.result = hovered;
                        PickerPanel.this.dialog.dispose();
                    }
                }
            };
            addMouseListener(mouseAdapter);
            addMouseMotionListener(mouseAdapter);
        }

        private void updateMouse(Point p) {
            mouse = p;
            hovered = colorAtPoint(shot, screenBounds, p);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            try {
                int w = getWidth();
                int h = getHeight();
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                        java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g.drawImage(shot, 0, 0, w, h, null);
                if (mouse.x < 0 || mouse.y < 0) {
                    drawHint(g, w, "移动鼠标取色  ·  单击确认  ·  Esc 或右键取消");
                    return;
                }
                // Crosshair lines
                g.setColor(new Color(255, 255, 255, 150));
                g.setStroke(new BasicStroke(1f));
                g.drawLine(0, mouse.y, w, mouse.y);
                g.drawLine(mouse.x, 0, mouse.x, h);
                g.setColor(new Color(0, 0, 0, 110));
                g.drawLine(0, mouse.y + 1, w, mouse.y + 1);
                g.drawLine(mouse.x + 1, 0, mouse.x + 1, h);

                int shotX = clamp((int) Math.floor(mouse.x * (shot.getWidth() / (double) Math.max(1, w))), 0, shot.getWidth() - 1);
                int shotY = clamp((int) Math.floor(mouse.y * (shot.getHeight() / (double) Math.max(1, h))), 0, shot.getHeight() - 1);
                drawLoupe(g, w, h, shotX, shotY);
                drawHint(g, w, "单击确认取色  ·  Esc 或右键取消");
            } finally {
                g.dispose();
            }
        }

        private void drawLoupe(Graphics2D g, int w, int h, int sx, int sy) {
            int grid = 9;
            int cell = Ui.s(14);
            int loupe = grid * cell;
            int boxW = loupe + Ui.s(20);
            int boxH = loupe + Ui.s(58);
            int lx = mouse.x + Ui.s(28);
            int ly = mouse.y + Ui.s(28);
            if (lx + boxW > w - Ui.s(10)) {
                lx = mouse.x - boxW - Ui.s(28);
            }
            if (ly + boxH > h - Ui.s(10)) {
                ly = mouse.y - boxH - Ui.s(28);
            }
            lx = Math.max(Ui.s(8), Math.min(w - boxW - Ui.s(8), lx));
            ly = Math.max(Ui.s(8), Math.min(h - boxH - Ui.s(8), ly));

            g.setColor(new Color(0, 0, 0, 60));
            g.fillRoundRect(lx + Ui.s(3), ly + Ui.s(4), boxW, boxH, Ui.s(16), Ui.s(16));
            g.setColor(new Color(0xFD, 0xFC, 0xF9));
            g.fillRoundRect(lx, ly, boxW, boxH, Ui.s(16), Ui.s(16));
            g.setColor(new Color(0xD8, 0xD2, 0xC6));
            g.drawRoundRect(lx, ly, boxW - 1, boxH - 1, Ui.s(16), Ui.s(16));

            int gx = lx + Ui.s(10);
            int gy = ly + Ui.s(10);
            int half = grid / 2;
            for (int row = 0; row < grid; row++) {
                for (int col = 0; col < grid; col++) {
                    int px = clamp(sx + col - half, 0, shot.getWidth() - 1);
                    int py = clamp(sy + row - half, 0, shot.getHeight() - 1);
                    g.setColor(new Color(shot.getRGB(px, py)));
                    g.fillRect(gx + col * cell, gy + row * cell, cell, cell);
                }
            }
            // Center cell marker
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(Ui.sf(2f)));
            g.drawRect(gx + half * cell + 1, gy + half * cell + 1, cell - 2, cell - 2);
            g.setColor(new Color(0, 0, 0, 180));
            g.setStroke(new BasicStroke(1f));
            g.drawRect(gx + half * cell, gy + half * cell, cell, cell);

            // Swatch + hex
            int sw = Ui.s(22);
            int cy = ly + Ui.s(10) + loupe + Ui.s(14);
            g.setColor(hovered);
            g.fillRoundRect(gx, cy, sw, sw, Ui.s(6), Ui.s(6));
            g.setColor(new Color(0, 0, 0, 45));
            g.drawRoundRect(gx, cy, sw, sw, Ui.s(6), Ui.s(6));
            g.setColor(new Color(0x25, 0x24, 0x1F));
            g.setFont(Ui.font(13f, Font.BOLD));
            FontMetrics fm = g.getFontMetrics();
            String hex = ThemeUtil.toHex(hovered).toUpperCase(java.util.Locale.ROOT);
            g.drawString(hex, gx + sw + Ui.s(10), cy + sw / 2 + (fm.getAscent() - fm.getDescent()) / 2);
        }

        private void drawHint(Graphics2D g, int w, String text) {
            Font font = Ui.font(12.5f, Font.BOLD);
            g.setFont(font);
            FontMetrics fm = g.getFontMetrics();
            int tw = fm.stringWidth(text);
            int bw = tw + Ui.s(32);
            int bh = Ui.s(34);
            int bx = (w - bw) / 2;
            int by = Ui.s(22);
            g.setColor(new Color(0x26, 0x25, 0x20, 220));
            g.fillRoundRect(bx, by, bw, bh, bh, bh);
            g.setColor(Color.WHITE);
            g.drawString(text, bx + Ui.s(16), by + (bh - fm.getHeight()) / 2 + fm.getAscent());
        }

        private static int clamp(int v, int lo, int hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        private static Color colorAtPoint(BufferedImage image, Rectangle bounds, Point p) {
            int iw = image.getWidth();
            int ih = image.getHeight();
            int ix = clamp((int) Math.floor((p.x + bounds.x - bounds.x) * (iw / (double) Math.max(1, bounds.width))), 0, iw - 1);
            int iy = clamp((int) Math.floor((p.y + bounds.y - bounds.y) * (ih / (double) Math.max(1, bounds.height))), 0, ih - 1);
            return new Color(image.getRGB(ix, iy));
        }
    }
}
