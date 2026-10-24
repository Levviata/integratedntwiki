package com.levviata.integratedntwiki.shell.desktop;

/** An axis-aligned rectangle (pixels, y down). The unit is whatever the caller's coordinate space uses. Pure. */
public record Box(int x, int y, int w, int h) {
    public Box {
        w = Math.max(0, w);
        h = Math.max(0, h);
    }

    public int right() { return x + w; }
    public int bottom() { return y + h; }
    public int centerX() { return x + w / 2; }
    public int centerY() { return y + h / 2; }
    public boolean isEmpty() { return w == 0 || h == 0; }
    public boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }

    public Box withSize(int nw, int nh) { return new Box(x, y, nw, nh); }
    public Box withOrigin(int nx, int ny) { return new Box(nx, ny, w, h); }

    /** Area of the overlap with {@code o} (0 when they do not touch). */
    public long overlap(Box o) {
        long ow = Math.min(right(), o.right()) - Math.max(x, o.x);
        long oh = Math.min(bottom(), o.bottom()) - Math.max(y, o.y);
        return ow > 0 && oh > 0 ? ow * oh : 0;
    }

    /** Squared distance from a point to this rectangle (0 inside). */
    public long distanceSq(int px, int py) {
        long dx = px < x ? x - px : Math.max(0, px - (right() - 1));
        long dy = py < y ? y - py : Math.max(0, py - (bottom() - 1));
        return dx * dx + dy * dy;
    }

    /** This rectangle moved (never resized) so it lies inside {@code area}; larger than the area: pinned to its top left. */
    public Box moveInside(Box area) {
        int nx = Math.max(area.x, Math.min(x, area.right() - w));
        int ny = Math.max(area.y, Math.min(y, area.bottom() - h));
        return new Box(nx, ny, w, h);
    }
}
