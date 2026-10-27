package com.levviata.integratedntwiki.compat;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/**
 * The cursors used only when the system's own cannot be read (not Windows, no JNA / foreign-function API, SDL absent): white shapes with a dark
 * outline and a soft shadow, in the proportions of the modern desktop cursors. Original artwork, drawn here so there is no third-party image
 * to license. Rendered four times larger and averaged down, which is what makes the edges smooth.
 */
final class DrawnCursors {
    private DrawnCursors() {}

    static final int SIZE = 32;
    private static final int SUPER = 4;

    /** A drawn cursor: ARGB pixels (top-down) and its hotspot. */
    static final class Drawn {
        final BufferedImage image;
        final int hotX, hotY;
        Drawn(BufferedImage image, int hotX, int hotY) { this.image = image; this.hotX = hotX; this.hotY = hotY; }
    }

    /** The drawn cursor for a GLFW standard shape id, or null for the shapes that are not drawn (the arrow, wait, progress, help). */
    static Drawn of(int shape) { return of(shape, false); }

    /** As {@link #of(int)}; {@code dark} swaps the colours (black shape, white edge) for use over a light page. */
    static Drawn of(int shape, boolean dark) {
        Shape body;
        float outline = 1.6f; // the dark edge's width; the thin text cursor gets a thinner one so it reads as white
        int hx = 16, hy = 16;
        switch (shape) {
            case 0x36002: body = iBeam(); outline = 0.8f; break;
            case 0x36003: body = crosshair(); break;
            case 0x36004: body = hand(); hx = 12; hy = 2; break;
            case 0x36005: body = arrows(true, false); break;
            case 0x36006: body = arrows(false, true); break;
            case 0x36007: body = diagonal(Math.PI / 4); break;
            case 0x36008: body = diagonal(-Math.PI / 4); break;
            case 0x36009: body = arrows(true, true); break;
            case 0x3600A: body = notAllowed(); break;
            default: return null;
        }
        return new Drawn(render(body, outline, dark), hx, hy);
    }

    // ---- shapes, in a 32 x 32 grid (y down)

    private static Shape iBeam() {
        Area a = new Area(new Rectangle2D.Float(14.6f, 6.5f, 2.8f, 19f));
        a.add(new Area(new RoundRectangle2D.Float(11f, 5f, 10f, 2.4f, 1.2f, 1.2f)));
        a.add(new Area(new RoundRectangle2D.Float(11f, 24.6f, 10f, 2.4f, 1.2f, 1.2f)));
        return a;
    }

    private static Shape crosshair() {
        Area a = new Area();
        a.add(new Area(new RoundRectangle2D.Float(14.8f, 4f, 2.4f, 9.5f, 1.2f, 1.2f)));
        a.add(new Area(new RoundRectangle2D.Float(14.8f, 18.5f, 2.4f, 9.5f, 1.2f, 1.2f)));
        a.add(new Area(new RoundRectangle2D.Float(4f, 14.8f, 9.5f, 2.4f, 1.2f, 1.2f)));
        a.add(new Area(new RoundRectangle2D.Float(18.5f, 14.8f, 9.5f, 2.4f, 1.2f, 1.2f)));
        a.add(new Area(new Rectangle2D.Float(13f, 14.8f, 6f, 2.4f))); // joins the four arms into one plus
        a.add(new Area(new Rectangle2D.Float(14.8f, 13f, 2.4f, 6f)));
        return a;
    }

    /** The pointing hand: four fingers (the index one raised), a palm and a thumb. */
    private static Shape hand() {
        Area a = new Area();
        a.add(new Area(new RoundRectangle2D.Float(10.2f, 2.5f, 4.8f, 17f, 4.8f, 4.8f)));   // index finger
        a.add(new Area(new RoundRectangle2D.Float(14.8f, 10.5f, 4.4f, 10f, 4.4f, 4.4f)));  // middle
        a.add(new Area(new RoundRectangle2D.Float(19f, 11.8f, 4.2f, 9f, 4.2f, 4.2f)));     // ring
        a.add(new Area(new RoundRectangle2D.Float(23f, 13.6f, 3.8f, 8f, 3.8f, 3.8f)));     // little
        a.add(new Area(new RoundRectangle2D.Float(7.2f, 16f, 19.6f, 12.5f, 7f, 7f)));      // palm
        Area thumb = new Area(new RoundRectangle2D.Float(3.8f, 15.4f, 10f, 4.6f, 4.6f, 4.6f));
        thumb.transform(AffineTransform.getRotateInstance(Math.toRadians(35), 8.8, 17.7));
        a.add(thumb);
        return a;
    }

    /** Double-headed arrows through the middle: along x and / or y. */
    private static Shape arrows(boolean horizontal, boolean vertical) {
        Area a = new Area();
        if (horizontal) a.add(new Area(doubleArrow()));
        if (vertical) {
            Path2D.Float p = doubleArrow();
            p.transform(AffineTransform.getRotateInstance(Math.PI / 2, 16, 16));
            a.add(new Area(p));
        }
        return a;
    }

    private static Shape diagonal(double angle) {
        Path2D.Float p = doubleArrow();
        p.transform(AffineTransform.getRotateInstance(angle, 16, 16));
        return p;
    }

    /** A horizontal double arrow: a stem and a triangular head at each end. */
    private static Path2D.Float doubleArrow() {
        Path2D.Float p = new Path2D.Float();
        float c = 16f, stem = 1.3f, head = 5.6f, tip = 3f, neck = 9f;
        p.moveTo(tip, c);
        p.lineTo(neck, c - head);
        p.lineTo(neck, c - stem);
        p.lineTo(32 - neck, c - stem);
        p.lineTo(32 - neck, c - head);
        p.lineTo(32 - tip, c);
        p.lineTo(32 - neck, c + head);
        p.lineTo(32 - neck, c + stem);
        p.lineTo(neck, c + stem);
        p.lineTo(neck, c + head);
        p.closePath();
        return p;
    }

    private static Shape notAllowed() {
        Area ring = new Area(new Ellipse2D.Float(5f, 5f, 22f, 22f));
        ring.subtract(new Area(new Ellipse2D.Float(8.6f, 8.6f, 14.8f, 14.8f)));
        Area bar = new Area(new Rectangle2D.Float(8f, 14.6f, 16f, 2.8f));
        bar.transform(AffineTransform.getRotateInstance(-Math.PI / 4, 16, 16));
        bar.intersect(new Area(new Ellipse2D.Float(8f, 8f, 16f, 16f)));
        ring.add(bar);
        return ring;
    }

    // ---- rendering

    /** White fill, dark outline, soft shadow: drawn at SUPER times the size and averaged down. */
    private static BufferedImage render(Shape body, float outline, boolean dark) {
        int n = SIZE * SUPER;
        BufferedImage big = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = big.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.scale(SUPER, SUPER);
        g.setStroke(new BasicStroke(outline, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(dark ? Color.WHITE : Color.BLACK);
        g.draw(body);
        g.fill(body);
        g.setColor(dark ? Color.BLACK : Color.WHITE);
        g.fill(body);
        g.dispose();
        BufferedImage small = average(big);
        return withShadow(small);
    }

    /** SUPER x SUPER box average with premultiplied alpha, so no dark fringes at the edges. */
    private static BufferedImage average(BufferedImage big) {
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                long a = 0, r = 0, gr = 0, b = 0;
                for (int j = 0; j < SUPER; j++) {
                    for (int i = 0; i < SUPER; i++) {
                        int p = big.getRGB(x * SUPER + i, y * SUPER + j);
                        int pa = p >>> 24;
                        a += pa;
                        r += ((p >> 16) & 0xFF) * pa;
                        gr += ((p >> 8) & 0xFF) * pa;
                        b += (p & 0xFF) * pa;
                    }
                }
                int cnt = SUPER * SUPER;
                if (a == 0) { out.setRGB(x, y, 0); continue; }
                int alpha = (int) (a / cnt);
                out.setRGB(x, y, (alpha << 24) | ((int) (r / a) << 16) | ((int) (gr / a) << 8) | (int) (b / a));
            }
        }
        return out;
    }

    /** A soft dark shadow one pixel down and right of the shape, under it. */
    private static BufferedImage withShadow(BufferedImage shape) {
        float[] alpha = new float[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int sx = x - 1, sy = y - 1;
            alpha[y * SIZE + x] = sx < 0 || sy < 0 ? 0f : (shape.getRGB(sx, sy) >>> 24) / 255f;
        }
        float[] blurred = new float[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            float sum = 0f; int cnt = 0;
            for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
                int px = x + i, py = y + j;
                if (px >= 0 && py >= 0 && px < SIZE && py < SIZE) { sum += alpha[py * SIZE + px]; cnt++; }
            }
            blurred[y * SIZE + x] = sum / 9f;
        }
        BufferedImage out = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int s = shape.getRGB(x, y);
            float sa = (s >>> 24) / 255f;
            float sh = Math.min(1f, blurred[y * SIZE + x]) * 0.32f; // the shadow's own opacity
            float oa = sa + sh * (1f - sa);
            if (oa <= 0f) { out.setRGB(x, y, 0); continue; }
            float r = (((s >> 16) & 0xFF) * sa) / oa, gg = (((s >> 8) & 0xFF) * sa) / oa, b = ((s & 0xFF) * sa) / oa; // the shadow is black
            out.setRGB(x, y, ((int) (oa * 255 + 0.5f) << 24) | ((int) r << 16) | ((int) gg << 8) | (int) b);
        }
        return out;
    }
}
