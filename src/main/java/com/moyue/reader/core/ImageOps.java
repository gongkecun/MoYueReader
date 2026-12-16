package com.moyue.reader.core;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Small image helpers used for cover import and for persisted cover PNG files. */
public final class ImageOps {
    private ImageOps() {
    }

    public static byte[] toPng(byte[] original, int maxWidth, int maxHeight) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(original));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                return null;
            }
            double scale = Math.min(1.0, Math.min(maxWidth / (double) image.getWidth(), maxHeight / (double) image.getHeight()));
            int targetW = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int targetH = Math.max(1, (int) Math.round(image.getHeight() * scale));
            BufferedImage output = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = output.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.drawImage(image, 0, 0, targetW, targetH, null);
            } finally {
                g.dispose();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(output, "png", out)) {
                return null;
            }
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            AppLog.warn("Cover conversion failed: " + e.getMessage());
            return null;
        }
    }

    public static boolean writeFile(Path file, byte[] bytes) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.write(file, bytes);
            return true;
        } catch (IOException e) {
            AppLog.warn("Failed to write image " + file + ": " + e.getMessage());
            return false;
        }
    }
}
