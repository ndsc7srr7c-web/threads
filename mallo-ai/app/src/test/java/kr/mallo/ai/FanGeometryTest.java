package kr.mallo.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Pure arithmetic: which icon a finger is pointing at. */
public class FanGeometryTest {

    @Test public void pointingAtAnIconPicksIt() {
        for (int n = 1; n <= FanGeometry.MAX_APPS; n++) {
            for (boolean left : new boolean[] {false, true}) {
                for (int i = 0; i < n; i++) {
                    float x = FanGeometry.dx(i, n, left);
                    float y = FanGeometry.dy(i, n);
                    assertEquals("on the icon", i, FanGeometry.pick(x, y, n, left));
                    assertEquals("half way there", i, FanGeometry.pick(x * 0.5f, y * 0.5f, n, left));
                    assertEquals("a little past it", i, FanGeometry.pick(x * 1.5f, y * 1.5f, n, left));
                }
            }
        }
    }

    @Test public void backAtTheDotOrFarAwayPicksNothing() {
        assertEquals(-1, FanGeometry.pick(0, 0, 6, false));
        assertEquals(-1, FanGeometry.pick(-30, 0, 6, false));
        assertEquals(-1, FanGeometry.pick(-200, 0, 6, false));
        assertEquals(-1, FanGeometry.pick(-60, 0, 0, false));
    }

    @Test public void towardTheScreenEdgePicksNothing() {
        assertEquals(-1, FanGeometry.pick(60, 0, 6, false));
        assertEquals(-1, FanGeometry.pick(-60, 0, 6, true));
    }

    @Test public void iconsNeverOverlapAndStayOnScreen() {
        for (int n = 1; n <= FanGeometry.MAX_APPS; n++) {
            for (int i = 0; i < n; i++) {
                float right = FanGeometry.dx(i, n, false) + FanGeometry.ICON_RADIUS * IconView.CHOSEN_SCALE + 4;
                assertTrue("chosen icon is cut off by the edge", right <= FanGeometry.DOT_FROM_EDGE);
                if (i == 0) continue;
                double gap = Math.hypot(FanGeometry.dx(i, n, false) - FanGeometry.dx(i - 1, n, false),
                    FanGeometry.dy(i, n) - FanGeometry.dy(i - 1, n));
                assertTrue(n + " icons overlap: " + gap, gap >= 2 * FanGeometry.ICON_RADIUS);
            }
        }
    }

    /** Six apps, measured on the original recording: 99, 132, 164, 197, 227 and 259 degrees. */
    @Test public void sixAppsSitWhereTheOriginalPutsThem() {
        float[] measured = {99.2f, 131.9f, 164.4f, 197.2f, 227.4f, 259.1f};
        for (int i = 0; i < 6; i++) assertEquals(measured[i], FanGeometry.angle(i, 6), 2.0);
    }
}
