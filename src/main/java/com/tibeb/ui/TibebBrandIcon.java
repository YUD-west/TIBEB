package com.tibeb.ui;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java 2D geometric TIBEB emblem renderer and Windows .ico generator.
 * Uses only original geometric motifs in Forest Green, Heritage Gold, and Ivory.
 */
public final class TibebBrandIcon {

    private TibebBrandIcon() {
    }

    public static BufferedImage renderImage(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int pad = Math.max(1, size / 16);
            int inner = size - pad * 2;
            int arc = Math.max(4, size / 5);

            // Forest green tile
            g.setColor(TibebTheme.FOREST_GREEN);
            g.fillRoundRect(pad, pad, inner, inner, arc, arc);

            // Gold inner frame
            g.setColor(TibebTheme.HERITAGE_GOLD);
            g.setStroke(new BasicStroke(Math.max(1.5f, size / 24f)));
            int frameInset = Math.max(2, size / 10);
            g.drawRoundRect(pad + frameInset, pad + frameInset,
                    inner - frameInset * 2, inner - frameInset * 2, arc / 2, arc / 2);

            // Geometric Ethiopian tibeb diamond lattice
            double cx = size / 2.0;
            double cy = size / 2.0;
            double r = inner * 0.30;
            Path2D.Double diamond = new Path2D.Double();
            diamond.moveTo(cx, cy - r);
            diamond.lineTo(cx + r, cy);
            diamond.lineTo(cx, cy + r);
            diamond.lineTo(cx - r, cy);
            diamond.closePath();

            g.setColor(TibebTheme.IVORY);
            g.fill(diamond);

            g.setColor(TibebTheme.HERITAGE_GOLD);
            g.setStroke(new BasicStroke(Math.max(1.2f, size / 28f)));
            g.draw(diamond);

            if (size >= 32) {
                Font font = new Font("Segoe UI", Font.BOLD, Math.max(10, (int) (size * 0.30)));
                g.setFont(font);
                FontMetrics fm = g.getFontMetrics();
                String letter = "T";
                int tx = (int) (cx - fm.stringWidth(letter) / 2.0);
                int ty = (int) (cy + (fm.getAscent() - fm.getDescent()) / 2.0);
                g.setColor(TibebTheme.FOREST_GREEN);
                g.drawString(letter, tx, ty);
            } else {
                int dot = Math.max(3, size / 5);
                g.setColor(TibebTheme.FOREST_GREEN);
                g.fillOval((int) cx - dot / 2, (int) cy - dot / 2, dot, dot);
            }
        } finally {
            g.dispose();
        }
        return img;
    }

    public static List<BufferedImage> renderWindowIcons() {
        return List.of(
                renderImage(16),
                renderImage(32),
                renderImage(48),
                renderImage(64)
        );
    }

    /**
     * Writes a multi-resolution PNG-encoded Windows .ico file (16, 32, 48, 256 px)
     * compatible with jpackage and Inno Setup 6.
     */
    public static void exportWindowsIco(Path targetFile) throws IOException {
        int[] sizes = {16, 32, 48, 256};
        List<byte[]> payloads = new ArrayList<>(sizes.length);
        for (int size : sizes) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(renderImage(size), "png", baos);
            payloads.add(baos.toByteArray());
        }

        int headerSize = 6 + (16 * sizes.length);
        int totalSize = headerSize;
        for (byte[] p : payloads) {
            totalSize += p.length;
        }

        ByteBuffer buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) 0); // reserved
        buf.putShort((short) 1); // type = ICO
        buf.putShort((short) sizes.length);

        int offset = headerSize;
        for (int i = 0; i < sizes.length; i++) {
            int s = sizes[i];
            byte[] p = payloads.get(i);
            buf.put((byte) (s >= 256 ? 0 : s));
            buf.put((byte) (s >= 256 ? 0 : s));
            buf.put((byte) 0); // palette
            buf.put((byte) 0); // reserved
            buf.putShort((short) 1); // planes
            buf.putShort((short) 32); // bpp
            buf.putInt(p.length);
            buf.putInt(offset);
            offset += p.length;
        }
        for (byte[] p : payloads) {
            buf.put(p);
        }

        if (targetFile.getParent() != null) {
            Files.createDirectories(targetFile.getParent());
        }
        Files.write(targetFile, buf.array());
    }
}
