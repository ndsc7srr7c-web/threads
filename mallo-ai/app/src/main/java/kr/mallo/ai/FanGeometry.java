package kr.mallo.ai;

/**
 * Where the app icons sit around the purple dot, and which one a finger is pointing at.
 * All lengths are dp. Screen axes: x to the right, y down.
 */
final class FanGeometry {
    static final int MAX_APPS = 7;

    static final float ICON_RADIUS = 20f;
    static final float DOT_RADIUS = 13f;
    static final float DOT_FROM_EDGE = 34f;
    static final float RADIUS = 88f;

    /** Closer to the dot than this, nothing is chosen (this is how you cancel). */
    static final float NEAR = 38f;
    /** Further away than this, nothing is chosen either. */
    static final float FAR = 172f;

    /** The clipboard dot, relative to the purple dot when the button is on the right edge. */
    static final float CLIP_DX = -85f;
    static final float CLIP_DY = -165f;

    private FanGeometry() {}

    /** Gap between neighbouring icons in degrees: up to 40, less when there are many. */
    static float step(int count) {
        return count < 2 ? 0f : Math.min(40f, 160f / (count - 1));
    }

    /** Angle of icon i in degrees for a button on the right edge; 90 is up, 180 is left. The first icon is on top. */
    static float angle(int i, int count) {
        float step = step(count);
        return 180f - step * (count - 1) / 2f + step * i;
    }

    static float dx(int i, int count, boolean left) {
        float x = RADIUS * (float) Math.cos(Math.toRadians(angle(i, count)));
        return left ? -x : x;
    }

    static float dy(int i, int count) {
        return -RADIUS * (float) Math.sin(Math.toRadians(angle(i, count)));
    }

    /** The icon a finger at (dx, dy) from the dot is pointing at, or -1. */
    static int pick(float dx, float dy, int count, boolean left) {
        double distance = Math.hypot(dx, dy);
        if (count == 0 || distance < NEAR || distance > FAR) return -1;
        double pointing = Math.toDegrees(Math.atan2(-dy, left ? -dx : dx));
        if (pointing < 0) pointing += 360;
        int best = -1;
        double bestGap = Double.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            double gap = Math.abs(pointing - angle(i, count));
            gap = Math.min(gap, 360 - gap);
            if (gap < bestGap) {
                bestGap = gap;
                best = i;
            }
        }
        // Between icons the nearer one wins; past the outermost ones there is a little tolerance.
        return bestGap <= step(count) / 2f + (count < 3 ? 45f : 16f) ? best : -1;
    }
}
