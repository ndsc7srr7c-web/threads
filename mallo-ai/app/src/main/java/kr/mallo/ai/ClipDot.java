package kr.mallo.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The small ring that switches "send the clipboard too" on and off. */
final class ClipDot extends View {
    static final float SIZE = 16f;   // dp

    private final float d;
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean on;

    ClipDot(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.6f * d);
        fill.setColor(c.getColor(R.color.purple));
        setOn(false);
    }

    void setOn(boolean on) {
        this.on = on;
        ring.setColor(getContext().getColor(on ? R.color.purple : R.color.status));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float c = getWidth() / 2f;
        canvas.drawCircle(c, c, c - 1.2f * d, ring);
        if (on) canvas.drawCircle(c, c, c - 4f * d, fill);
    }
}
