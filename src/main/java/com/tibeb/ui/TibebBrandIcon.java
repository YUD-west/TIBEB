package com.tibeb.ui;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Official TIBEB brand emblem renderer and Windows .ico generator.
 * Renders the bundled official emblem (/assets/tibeb-mark.png) with progressive
 * high-quality downscaling and falls back to pure Java 2D vector geometry if absent.
 */
public final class TibebBrandIcon {

    private static final String OFFICIAL_MARK_RESOURCE = "/assets/tibeb-mark.png";
    private static volatile BufferedImage cachedMark;
    private static volatile boolean markLookupDone;

    private TibebBrandIcon() {
    }

    private static BufferedImage loadOfficialMark() {
        if (!markLookupDone) {
            synchronized (TibebBrandIcon.class) {
                if (!markLookupDone) {
                    try (InputStream in = TibebBrandIcon.class.getResourceAsStream(OFFICIAL_MARK_RESOURCE)) {
                        if (in != null) {
                            cachedMark = ImageIO.read(in);
                        }
                    } catch (IOException ignored) {
                        cachedMark = null;
                    } finally {
                        markLookupDone = true;
                    }
                }
            }
        }
        return cachedMark;
    }

    public static BufferedImage renderImage(int size) {
        int target = Math.max(8, size);
        BufferedImage source = loadOfficialMark();
        if (source != null) {
            return scaleProgressive(source, target);
        }
        return renderFallbackImage(target);
    }

    private static BufferedImage scaleProgressive(BufferedImage src, int target) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w == target && h == target && src.getType() == BufferedImage.TYPE_INT_ARGB) {
            return src;
        }
        BufferedImage current = src;
        while (w / 2 >= target && h / 2 >= target) {
            w = Math.max(target, w / 2);
            h = Math.max(target, h / 2);
            BufferedImage step = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = step.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.drawImage(current, 0, 0, w, h, null);
            } finally {
                g.dispose();
            }
            current = step;
        }
        if (current.getWidth() == target && current.getHeight() == target && current.getType() == BufferedImage.TYPE_INT_ARGB) {
            return current;
        }
        BufferedImage out = new BufferedImage(target, target, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(current, 0, 0, target, target, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    private static BufferedImage renderFallbackImage(int size) {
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
