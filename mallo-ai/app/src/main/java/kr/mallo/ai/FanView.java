package kr.mallo.ai;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Everything drawn behind the icons: the dark screen, the lines, the purple dot and its voice ring. */
@SuppressLint("ViewConstructor")
final class FanView extends View {
    final List<IconView> icons = new ArrayList<>();
    float shade;          // 0 clear, 1 dark
    float dotX, dotY;     // px
    float level;          // loudness, smoothed
    boolean listening;

    private final float d;
    private final int scrim;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chosenLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);

    FanView(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        scrim = c.getColor(R.color.scrim);
        int purple = c.getColor(R.color.purple);
        line.setColor(0xFFFFFFFF);
        line.setStrokeWidth(d);
        chosenLine.setColor(purple);
        chosenLine.setStrokeWidth(1.4f * d);
        dot.setColor(purple);
        ring.setColor(purple);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.2f * d);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        int alpha = Math.round((scrim >>> 24) * shade);
        canvas.drawColor((scrim & 0xFFFFFF) | alpha << 24);

        for (IconView icon : icons) {
            float reach = Math.max(0, Math.min(1, icon.out.x));
            if (reach < 0.02f) continue;
            line.setAlpha(Math.round(255 * 0.17f * reach * (1 - 0.5f * icon.dim)));
            canvas.drawLine(dotX, dotY, icon.cx, icon.cy, line);
            float on = Math.max(0, Math.min(1, icon.chosen.x));
            if (on > 0.01f) {
                canvas.drawLine(dotX, dotY, dotX + (icon.cx - dotX) * on, dotY + (icon.cy - dotY) * on, chosenLine);
            }
        }

        if (listening) {
            ring.setAlpha(Math.round(255 * (0.75f - 0.3f * level) * shade));
            canvas.drawCircle(dotX, dotY, (18.5f + 10f * level) * d, ring);
        }
        dot.setAlpha(listening ? 255 : 150);
        canvas.drawCircle(dotX, dotY, FanGeometry.DOT_RADIUS * d, dot);
    }
}
